package com.example.service

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.ConnectivityManager
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.system.ErrnoException
import android.system.Os
import android.system.OsConstants
import android.system.StructPollfd
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.edit
import com.example.MainActivity
import com.example.data.repository.DnsAnalyticsRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.nio.ByteBuffer
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

class DnsVpnService : VpnService() {

    private class TcpDnsFlow(
        val key: String,
        val isIpv6: Boolean,
        val clientIp: ByteArray,
        val clientPort: Int,
        val serverIp: ByteArray,
        val serverPort: Int,
        initialClientNextSeq: Long,
        initialServerSeq: Long
    ) {
        val lock = Any()
        var clientNextSeq: Long = initialClientNextSeq
        var serverSeq: Long = initialServerSeq
        var lastActivityMs: Long = SystemClock.elapsedRealtime()
        val rxBuffer = ByteArrayOutputStream()
    }

    private class TunnelSession(
        val generation: Long,
        val pfd: ParcelFileDescriptor,
        val wakeReadPfd: ParcelFileDescriptor?,
        val wakeWritePfd: ParcelFileDescriptor?
    ) {
        val writeLock = Any()
        val closed = AtomicBoolean(false)
        val tcpFlows = ConcurrentHashMap<String, TcpDnsFlow>()

        fun wake() {
            val writePfd = wakeWritePfd ?: return
            if (closed.get()) return
            try {
                Os.write(writePfd.fileDescriptor, ByteBuffer.wrap(byteArrayOf(1)))
            } catch (_: Throwable) {
                try {
                    FileOutputStream(writePfd.fileDescriptor).write(1)
                } catch (_: Throwable) {}
            }
        }

        fun writePacket(packet: ByteArray) {
            if (closed.get()) return
            synchronized(writeLock) {
                if (closed.get()) return
                try {
                    if (pfd.fileDescriptor.valid()) {
                        FileOutputStream(pfd.fileDescriptor).write(packet)
                    }
                } catch (_: Throwable) {}
            }
        }

        fun closeOnce() {
            if (!closed.compareAndSet(false, true)) return
            tcpFlows.clear()
            synchronized(writeLock) {
                try {
                    wakeWritePfd?.close()
                } catch (_: Throwable) {}
                try {
                    wakeReadPfd?.close()
                } catch (_: Throwable) {}
                try {
                    pfd.close()
                } catch (e: Throwable) {
                    Log.w(TAG, "Ignored error closing vpnInterface", e)
                }
            }
        }
    }

    @Volatile
    private var activeSession: TunnelSession? = null
    @Volatile
    private var currentServerKey: String? = null
    @Volatile
    private var isInForeground: Boolean = false
    private val tunnelGeneration = AtomicLong(0L)
    private val tunnelMutex = Mutex()
    internal var tunnelDispatcher: kotlinx.coroutines.CoroutineDispatcher = Dispatchers.IO
    private val serviceScope: CoroutineScope by lazy {
        CoroutineScope(tunnelDispatcher + SupervisorJob())
    }
    @OptIn(ExperimentalCoroutinesApi::class)
    private val dnsForwardDispatcher = Dispatchers.IO.limitedParallelism(24)
    private val forwardConcurrencyGate = Semaphore(permits = 48)
    @Volatile
    private var tunnelJob: Job? = null
    private val analyticsRepo: DnsAnalyticsRepository by lazy {
        DnsAnalyticsRepository.getInstance(applicationContext)
    }

    data class PersistedVpnConfig(
        val serverName: String,
        val primaryIpv4: String,
        val secondaryIpv4: String,
        val primaryIpv6: String,
        val secondaryIpv6: String
    ) {
        fun key(): String = "$serverName|$primaryIpv4|$secondaryIpv4|$primaryIpv6|$secondaryIpv6"
    }

    companion object {
        private const val TAG = "DnsVpnService"
        const val ACTION_START = "com.pulse.dnspulse.action.START"
        const val ACTION_STOP = "com.pulse.dnspulse.action.STOP"
        const val EXTRA_PRIMARY_IPV4 = "extra_primary_ipv4"
        const val EXTRA_SECONDARY_IPV4 = "extra_secondary_ipv4"
        const val EXTRA_PRIMARY_IPV6 = "extra_primary_ipv6"
        const val EXTRA_SECONDARY_IPV6 = "extra_secondary_ipv6"
        const val EXTRA_SERVER_NAME = "extra_server_name"

        private const val TUN_MTU = 1500
        private const val TUN_CLIENT_IPV4 = "10.233.1.2"
        private const val TUN_VIRTUAL_DNS_IPV4 = "10.233.1.1"
        private const val TUN_CLIENT_IPV6 = "fd00:233::2"
        private const val TUN_VIRTUAL_DNS_IPV6 = "fd00:233::1"
        private const val DEFAULT_UPSTREAM_IPV4 = "94.140.14.14"
        private const val UDP_DNS_RECEIVE_BUFFER_BYTES = 4096
        private const val MAX_IPV4_UDP_DNS_PAYLOAD = TUN_MTU - 20 - 8
        private const val MAX_IPV6_UDP_DNS_PAYLOAD = TUN_MTU - 40 - 8
        private const val TCP_DNS_SEGMENT_MSS = 1360
        private const val TCP_FLOW_IDLE_TIMEOUT_MS = 15_000L

        private const val NOTIFICATION_CHANNEL_ID = "dns_pulse_vpn_channel"
        private const val NOTIFICATION_ID = 1001
        private const val KEEP_ALIVE_REQUEST_CODE = 1002
        private const val KEEP_ALIVE_DELAY_MS = 800L
        private const val DNS_SOCKET_TIMEOUT_MS = 1800

        private const val VPN_PREFS_NAME = "dns_pulse_vpn_state"
        private const val KEY_SHOULD_STAY_ACTIVE = "should_stay_active"
        private const val KEY_SERVER_NAME = "server_name"
        private const val KEY_PRIMARY_IPV4 = "primary_ipv4"
        private const val KEY_SECONDARY_IPV4 = "secondary_ipv4"
        private const val KEY_PRIMARY_IPV6 = "primary_ipv6"
        private const val KEY_SECONDARY_IPV6 = "secondary_ipv6"

        @Volatile
        private var activeInstance: DnsVpnService? = null

        private val _isRunning = MutableStateFlow(false)
        val isRunning = _isRunning.asStateFlow()

        private val _activeServerName = MutableStateFlow("Disconnected")
        val activeServerName = _activeServerName.asStateFlow()

        internal fun persistActiveConfig(
            context: Context,
            active: Boolean,
            config: PersistedVpnConfig
        ) {
            context.applicationContext
                .getSharedPreferences(VPN_PREFS_NAME, Context.MODE_PRIVATE)
                .edit {
                    putBoolean(KEY_SHOULD_STAY_ACTIVE, active)
                    putString(KEY_SERVER_NAME, config.serverName)
                    putString(KEY_PRIMARY_IPV4, config.primaryIpv4)
                    putString(KEY_SECONDARY_IPV4, config.secondaryIpv4)
                    putString(KEY_PRIMARY_IPV6, config.primaryIpv6)
                    putString(KEY_SECONDARY_IPV6, config.secondaryIpv6)
                }
        }

        internal fun setShouldStayActive(context: Context, active: Boolean) {
            context.applicationContext
                .getSharedPreferences(VPN_PREFS_NAME, Context.MODE_PRIVATE)
                .edit {
                    putBoolean(KEY_SHOULD_STAY_ACTIVE, active)
                }
        }

        fun isShouldStayActive(context: Context): Boolean {
            return context.applicationContext
                .getSharedPreferences(VPN_PREFS_NAME, Context.MODE_PRIVATE)
                .getBoolean(KEY_SHOULD_STAY_ACTIVE, false)
        }

        fun restoreLastKnownConfig(context: Context): PersistedVpnConfig {
            val prefs = context.applicationContext.getSharedPreferences(VPN_PREFS_NAME, Context.MODE_PRIVATE)
            return PersistedVpnConfig(
                serverName = prefs.getString(KEY_SERVER_NAME, null)?.takeIf { it.isNotBlank() } ?: "AdGuard DNS",
                primaryIpv4 = prefs.getString(KEY_PRIMARY_IPV4, null)?.takeIf { it.isNotBlank() } ?: DEFAULT_UPSTREAM_IPV4,
                secondaryIpv4 = prefs.getString(KEY_SECONDARY_IPV4, null).orEmpty(),
                primaryIpv6 = prefs.getString(KEY_PRIMARY_IPV6, null).orEmpty(),
                secondaryIpv6 = prefs.getString(KEY_SECONDARY_IPV6, null).orEmpty()
            )
        }

        private fun buildStartIntent(context: Context, config: PersistedVpnConfig): Intent {
            return Intent(context, DnsVpnService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_SERVER_NAME, config.serverName)
                putExtra(EXTRA_PRIMARY_IPV4, config.primaryIpv4)
                putExtra(EXTRA_SECONDARY_IPV4, config.secondaryIpv4)
                putExtra(EXTRA_PRIMARY_IPV6, config.primaryIpv6)
                putExtra(EXTRA_SECONDARY_IPV6, config.secondaryIpv6)
            }
        }

        private fun cancelKeepAliveAlarm(context: Context) {
            try {
                val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
                val intent = Intent(context, DnsVpnService::class.java).apply { action = ACTION_START }
                val pi = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    PendingIntent.getForegroundService(
                        context,
                        KEEP_ALIVE_REQUEST_CODE,
                        intent,
                        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_NO_CREATE
                    )
                } else {
                    PendingIntent.getService(
                        context,
                        KEEP_ALIVE_REQUEST_CODE,
                        intent,
                        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_NO_CREATE
                    )
                }
                if (pi != null) {
                    alarmManager.cancel(pi)
                    pi.cancel()
                }
            } catch (_: Throwable) {}
        }

        fun startVpn(
            context: Context,
            serverName: String,
            primaryIpv4: String,
            secondaryIpv4: String = "",
            primaryIpv6: String = "",
            secondaryIpv6: String = ""
        ) {
            val config = PersistedVpnConfig(
                serverName = serverName.ifBlank { "Vortex Dns" },
                primaryIpv4 = primaryIpv4.trim().ifBlank { DEFAULT_UPSTREAM_IPV4 },
                secondaryIpv4 = secondaryIpv4.trim(),
                primaryIpv6 = primaryIpv6.trim(),
                secondaryIpv6 = secondaryIpv6.trim()
            )
            persistActiveConfig(context = context, active = true, config = config)
            launchForegroundService(context, buildStartIntent(context, config))
        }

        private fun launchForegroundService(context: Context, intent: Intent) {
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
            } catch (e: Throwable) {
                Log.e(TAG, "Unable to start DnsVpnService", e)
                setShouldStayActive(context, false)
                _isRunning.value = false
                _activeServerName.value = "Disconnected"
            }
        }

        fun stopVpn(context: Context) {
            setShouldStayActive(context, false)
            cancelKeepAliveAlarm(context.applicationContext)

            _isRunning.value = false
            _activeServerName.value = "Disconnected"

            val instance = activeInstance
            if (instance != null) {
                instance.requestShutdown()
            } else {
                try {
                    val stopIntent = Intent(context, DnsVpnService::class.java).apply {
                        action = ACTION_STOP
                    }
                    context.startService(stopIntent)
                } catch (_: Throwable) {
                    try {
                        context.stopService(Intent(context, DnsVpnService::class.java))
                    } catch (e: Throwable) {
                        Log.w(TAG, "stopService fallback", e)
                    }
                }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        activeInstance = this
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        activeInstance = this
        val isStickyRetry = (flags and START_FLAG_RETRY) != 0

        return when (intent?.action) {
            ACTION_STOP -> {
                ensureForegroundBeforeStopOnOreo()
                requestShutdown()
                START_NOT_STICKY
            }
            ACTION_START -> {
                val rawName = intent.getStringExtra(EXTRA_SERVER_NAME)
                    ?.replace(Regex("[\\r\\n\\t\\p{Cntrl}]"), "")
                    ?.trim()
                    ?.take(64)
                    ?.takeIf { it.isNotBlank() }
                    ?: "Vortex Dns"
                val rawPrimary4 = intent.getStringExtra(EXTRA_PRIMARY_IPV4)?.trim().orEmpty()
                val rawSecondary4 = intent.getStringExtra(EXTRA_SECONDARY_IPV4)?.trim().orEmpty()
                val rawPrimary6 = intent.getStringExtra(EXTRA_PRIMARY_IPV6)?.trim().orEmpty()
                val rawSecondary6 = intent.getStringExtra(EXTRA_SECONDARY_IPV6)?.trim().orEmpty()
                val config = PersistedVpnConfig(
                    serverName = rawName,
                    primaryIpv4 = rawPrimary4.takeIf { isLiteralIpv4(it) } ?: DEFAULT_UPSTREAM_IPV4,
                    secondaryIpv4 = rawSecondary4.takeIf { isLiteralIpv4(it) }.orEmpty(),
                    primaryIpv6 = rawPrimary6.takeIf { isLiteralIpv6Syntax(it) }.orEmpty(),
                    secondaryIpv6 = rawSecondary6.takeIf { isLiteralIpv6Syntax(it) }.orEmpty()
                )
                startOrMaintainTunnel(config)
            }
            else -> {
                // START_STICKY restarts deliver a null intent (or START_FLAG_RETRY without action).
                // Restore persisted VPN tunnel config automatically if it was active before process kill.
                if (isShouldStayActive(this) || (isStickyRetry && isShouldStayActive(this))) {
                    startOrMaintainTunnel(restoreLastKnownConfig(this))
                } else {
                    ensureForegroundBeforeStopOnOreo()
                    stopForegroundCompat()
                    stopSelf()
                    START_NOT_STICKY
                }
            }
        }
    }

    private fun ensureForegroundBeforeStopOnOreo() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !isInForeground) {
            try {
                startForegroundCompat(buildNotification("Vortex Dns"))
            } catch (_: Throwable) {}
        }
    }

    private fun startOrMaintainTunnel(config: PersistedVpnConfig): Int {
        persistActiveConfig(context = this, active = true, config = config)

        try {
            startForegroundCompat(buildNotification(config.serverName))
        } catch (e: Throwable) {
            Log.e(TAG, "Failed to enter foreground mode", e)
            setShouldStayActive(this, false)
            _isRunning.value = false
            _activeServerName.value = "Disconnected"
            stopSelf()
            return START_NOT_STICKY
        }

        // Maintain existing tunnel without packet interruption if already running on same server
        val existingSession = activeSession
        if (existingSession != null && !existingSession.closed.get() && _isRunning.value && currentServerKey == config.key()) {
            return START_STICKY
        }

        currentServerKey = config.key()
        val generation = tunnelGeneration.incrementAndGet()
        val previousJob = tunnelJob
        activeSession?.wake()
        previousJob?.cancel()

        tunnelJob = serviceScope.launch {
            tunnelMutex.withLock {
                if (tunnelGeneration.get() != generation || !currentCoroutineContext().isActive) {
                    return@withLock
                }
                if (previousJob != null) {
                    withTimeoutOrNull(800L) {
                        previousJob.join()
                    }
                }
                // Guarantee previous session resources are closed before opening a new TUN interface
                activeSession?.let { oldSession ->
                    oldSession.closeOnce()
                    if (activeSession === oldSession) {
                        activeSession = null
                    }
                }
                connectVpnAsync(config, generation)
            }
        }
        return START_STICKY
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        super.onTaskRemoved(rootIntent)
        if (!isShouldStayActive(this)) return

        val config = restoreLastKnownConfig(this)
        val restartIntent = buildStartIntent(applicationContext, config)

        // If tunnel interface was dropped during task removal, explicitly re-launch immediately
        val currentSession = activeSession
        if (currentSession == null || currentSession.closed.get() || !_isRunning.value) {
            launchForegroundService(applicationContext, restartIntent)
        }

        // Schedule Doze-tolerant AlarmManager revival in case OEM ROM kills the process post-swipe
        try {
            val pi = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                PendingIntent.getForegroundService(
                    applicationContext,
                    KEEP_ALIVE_REQUEST_CODE,
                    restartIntent,
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
                )
            } else {
                PendingIntent.getService(
                    applicationContext,
                    KEEP_ALIVE_REQUEST_CODE,
                    restartIntent,
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
                )
            }
            val alarmManager = getSystemService(Context.ALARM_SERVICE) as? AlarmManager
            val triggerAt = SystemClock.elapsedRealtime() + KEEP_ALIVE_DELAY_MS
            alarmManager?.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, triggerAt, pi)
        } catch (e: Throwable) {
            Log.w(TAG, "onTaskRemoved keep-alive schedule skipped", e)
        }
    }

    internal fun requestShutdown() {
        setShouldStayActive(this, false)
        cancelKeepAliveAlarm(this)
        currentServerKey = null
        tunnelGeneration.incrementAndGet()
        disconnectVpn(waitAsync = false)
        stopForegroundCompat()
        stopSelf()
        try {
            applicationContext.stopService(Intent(applicationContext, DnsVpnService::class.java))
        } catch (_: Throwable) {}
    }

    private fun startForegroundCompat(notification: Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
        isInForeground = true
    }

    private fun stopForegroundCompat() {
        isInForeground = false
        try {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } catch (e: Throwable) {
            Log.w(TAG, "stopForegroundCompat ignored", e)
        }
    }

    private suspend fun connectVpnAsync(config: PersistedVpnConfig, generation: Long) {
        if (tunnelGeneration.get() != generation || !currentCoroutineContext().isActive) return

        val upstreamIpv4Targets = resolveLiteralIpv4List(
            config.primaryIpv4,
            config.secondaryIpv4,
            DEFAULT_UPSTREAM_IPV4
        )
        val upstreamIpv6Targets = resolveLiteralIpv6List(
            config.primaryIpv6,
            config.secondaryIpv6
        )

        var session: TunnelSession? = null
        try {
            val builder = Builder().apply {
                setSession("Vortex Dns (${config.serverName})")
                setMtu(TUN_MTU)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    setMetered(false)
                }
                addAddress(TUN_CLIENT_IPV4, 30)
                // Virtual local TUN DNS endpoint avoids routing collisions with HTTPS/DoT to real DNS IPs
                // and prevents IPv6-only DNS blackhole stalls on IPv4-only Wi-Fi/mobile networks.
                addDnsServer(TUN_VIRTUAL_DNS_IPV4)
                addRoute(TUN_VIRTUAL_DNS_IPV4, 32)

                // Capture OS IPv6 DNS queries on a virtual ULA TUN DNS endpoint so dual-stack / IPv6
                // networks cannot leak DNS traffic directly to ISP resolvers outside the ad-blocking tunnel.
                addAddress(TUN_CLIENT_IPV6, 126)
                addDnsServer(TUN_VIRTUAL_DNS_IPV6)
                addRoute(TUN_VIRTUAL_DNS_IPV6, 128)

                try {
                    addDisallowedApplication(packageName)
                } catch (e: Throwable) {
                    Log.w(TAG, "Cannot disallow self package", e)
                }
            }

            val established = builder.establish()
            if (established == null) {
                Log.e(TAG, "Failed to establish VPN interface (null)")
                setShouldStayActive(this, false)
                cancelKeepAliveAlarm(this)
                currentServerKey = null
                _isRunning.value = false
                _activeServerName.value = "Disconnected"
                stopForegroundCompat()
                stopSelf()
                return
            }

            val pipe = try {
                ParcelFileDescriptor.createPipe()
            } catch (_: Throwable) {
                null
            }

            session = TunnelSession(
                generation = generation,
                pfd = established,
                wakeReadPfd = pipe?.get(0),
                wakeWritePfd = pipe?.get(1)
            )

            if (tunnelGeneration.get() != generation || !currentCoroutineContext().isActive) {
                session.closeOnce()
                return
            }

            activeSession = session
            _isRunning.value = true
            _activeServerName.value = config.serverName

            runDnsTunnelLoop(session, upstreamIpv4Targets, upstreamIpv6Targets)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            Log.e(TAG, "Error establishing/running VPN", e)
            if (tunnelGeneration.get() == generation) {
                _isRunning.value = false
                _activeServerName.value = "Disconnected"
                stopForegroundCompat()
                stopSelf()
            }
        } finally {
            withContext(NonCancellable) {
                session?.let { s ->
                    if (activeSession === s) {
                        activeSession = null
                    }
                    s.closeOnce()
                }
            }
        }
    }

    private suspend fun runDnsTunnelLoop(
        session: TunnelSession,
        upstreamIpv4Targets: List<InetAddress>,
        upstreamIpv6Targets: List<InetAddress>
    ) {
        val pfd = session.pfd
        val wakeReadPfd = session.wakeReadPfd
        val inStream = FileInputStream(pfd.fileDescriptor)
        val packet = ByteArray(32767)

        try {
            if (wakeReadPfd != null) {
                val tunPoll = StructPollfd().apply {
                    fd = pfd.fileDescriptor
                    events = OsConstants.POLLIN.toShort()
                }
                val wakePoll = StructPollfd().apply {
                    fd = wakeReadPfd.fileDescriptor
                    events = OsConstants.POLLIN.toShort()
                }
                val pollFds = arrayOf(tunPoll, wakePoll)

                while (
                    currentCoroutineContext().isActive &&
                    tunnelGeneration.get() == session.generation &&
                    !session.closed.get()
                ) {
                    tunPoll.revents = 0
                    wakePoll.revents = 0
                    val ready = try {
                        Os.poll(pollFds, -1)
                    } catch (e: ErrnoException) {
                        if (e.errno == OsConstants.EINTR) continue
                        break
                    } catch (_: Throwable) {
                        break
                    }

                    if (
                        !currentCoroutineContext().isActive ||
                        tunnelGeneration.get() != session.generation ||
                        session.closed.get()
                    ) {
                        break
                    }

                    val wakeEvents = wakePoll.revents.toInt()
                    if ((wakeEvents and (OsConstants.POLLIN or OsConstants.POLLHUP or OsConstants.POLLERR)) != 0) {
                        break
                    }

                    val tunEvents = tunPoll.revents.toInt()
                    if ((tunEvents and (OsConstants.POLLERR or OsConstants.POLLHUP or OsConstants.POLLNVAL)) != 0) {
                        break
                    }

                    if (ready > 0 && (tunEvents and OsConstants.POLLIN) != 0) {
                        val length = try {
                            inStream.read(packet)
                        } catch (e: ErrnoException) {
                            if (e.errno == OsConstants.EINTR || e.errno == OsConstants.EAGAIN) continue
                            break
                        } catch (_: Throwable) {
                            break
                        }
                        if (length <= 0) continue
                        dispatchDnsPacket(packet, length, session, upstreamIpv4Targets, upstreamIpv6Targets)
                    }
                }
            } else {
                while (
                    currentCoroutineContext().isActive &&
                    tunnelGeneration.get() == session.generation &&
                    !session.closed.get()
                ) {
                    val length = try {
                        inStream.read(packet)
                    } catch (e: ErrnoException) {
                        if (e.errno == OsConstants.EINTR || e.errno == OsConstants.EAGAIN) continue
                        break
                    } catch (_: Throwable) {
                        break
                    }
                    if (length <= 0) continue
                    dispatchDnsPacket(packet, length, session, upstreamIpv4Targets, upstreamIpv6Targets)
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            Log.d(TAG, "Tunnel loop ended", e)
        }
    }

    private fun dispatchDnsPacket(
        packet: ByteArray,
        length: Int,
        session: TunnelSession,
        upstreamIpv4Targets: List<InetAddress>,
        upstreamIpv6Targets: List<InetAddress>
    ) {
        if (length < 28 || length > packet.size) return
        val version = (packet[0].toInt() and 0xF0) ushr 4
        when (version) {
            4 -> handleIpv4Packet(packet, length, session, upstreamIpv4Targets)
            6 -> handleIpv6Packet(packet, length, session, upstreamIpv6Targets, upstreamIpv4Targets)
        }
    }

    private fun handleIpv4Packet(
        packet: ByteArray,
        length: Int,
        session: TunnelSession,
        upstreamIpv4Targets: List<InetAddress>
    ) {
        if (length < 28) return
        val ihl = (packet[0].toInt() and 0x0F) * 4
        if (ihl < 20 || length < ihl + 8) return
        val protocol = packet[9].toInt() and 0xFF
        val srcIp = packet.copyOfRange(12, 16)
        val dstIp = packet.copyOfRange(16, 20)

        when (protocol) {
            17 -> handleUdpDnsPacket(
                isIpv6 = false,
                packet = packet,
                length = length,
                transportOffset = ihl,
                srcIp = srcIp,
                dstIp = dstIp,
                session = session,
                targets = upstreamIpv4Targets
            )
            6 -> handleTcpDnsPacket(
                isIpv6 = false,
                packet = packet,
                length = length,
                transportOffset = ihl,
                srcIp = srcIp,
                dstIp = dstIp,
                session = session,
                targets = upstreamIpv4Targets
            )
        }
    }

    private fun handleIpv6Packet(
        packet: ByteArray,
        length: Int,
        session: TunnelSession,
        upstreamIpv6Targets: List<InetAddress>,
        upstreamIpv4Targets: List<InetAddress>
    ) {
        if (length < 48) return
        var nextHeader = packet[6].toInt() and 0xFF
        var offset = 40
        var hops = 0

        // Walk IPv6 extension headers safely to locate the upper-layer UDP/TCP header
        while (hops < 6 && offset < length) {
            when (nextHeader) {
                0, 43, 60 -> { // Hop-by-Hop, Routing, Destination Options
                    if (offset + 2 > length) return
                    val hdrNext = packet[offset].toInt() and 0xFF
                    val hdrLen = ((packet[offset + 1].toInt() and 0xFF) + 1) * 8
                    if (hdrLen < 8 || offset + hdrLen > length) return
                    nextHeader = hdrNext
                    offset += hdrLen
                }
                44 -> { // Fragment header (fixed 8 bytes)
                    if (offset + 8 > length) return
                    nextHeader = packet[offset].toInt() and 0xFF
                    offset += 8
                }
                51 -> { // Authentication Header
                    if (offset + 2 > length) return
                    val hdrNext = packet[offset].toInt() and 0xFF
                    val hdrLen = ((packet[offset + 1].toInt() and 0xFF) + 2) * 4
                    if (hdrLen < 8 || offset + hdrLen > length) return
                    nextHeader = hdrNext
                    offset += hdrLen
                }
                else -> break
            }
            hops++
        }

        val srcIp = packet.copyOfRange(8, 24)
        val dstIp = packet.copyOfRange(24, 40)
        val targets = upstreamIpv6Targets + upstreamIpv4Targets

        when (nextHeader) {
            17 -> handleUdpDnsPacket(
                isIpv6 = true,
                packet = packet,
                length = length,
                transportOffset = offset,
                srcIp = srcIp,
                dstIp = dstIp,
                session = session,
                targets = targets
            )
            6 -> handleTcpDnsPacket(
                isIpv6 = true,
                packet = packet,
                length = length,
                transportOffset = offset,
                srcIp = srcIp,
                dstIp = dstIp,
                session = session,
                targets = targets
            )
        }
    }

    private fun handleUdpDnsPacket(
        isIpv6: Boolean,
        packet: ByteArray,
        length: Int,
        transportOffset: Int,
        srcIp: ByteArray,
        dstIp: ByteArray,
        session: TunnelSession,
        targets: List<InetAddress>
    ) {
        if (length < transportOffset + 8) return
        val dstPort = ((packet[transportOffset + 2].toInt() and 0xFF) shl 8) or
            (packet[transportOffset + 3].toInt() and 0xFF)
        if (dstPort != 53) return

        val srcPort = ((packet[transportOffset].toInt() and 0xFF) shl 8) or
            (packet[transportOffset + 1].toInt() and 0xFF)
        val payloadOffset = transportOffset + 8
        if (length - payloadOffset <= 0) return

        if (!forwardConcurrencyGate.tryAcquire()) {
            return
        }

        val dnsQuery = packet.copyOfRange(payloadOffset, length)
        val maxMtuPayload = if (isIpv6) MAX_IPV6_UDP_DNS_PAYLOAD else MAX_IPV4_UDP_DNS_PAYLOAD
        serviceScope.launch(dnsForwardDispatcher) {
            try {
                if (session.closed.get() || tunnelGeneration.get() != session.generation) return@launch
                val startedAtMs = SystemClock.elapsedRealtime()
                val responseData = forwardDnsUdp(dnsQuery, targets) ?: return@launch
                val rttMs = (SystemClock.elapsedRealtime() - startedAtMs).coerceAtLeast(0L)
                runCatching {
                    DnsWireParser.analyzeTransaction(dnsQuery, responseData)?.let { analysis ->
                        analyticsRepo.recordQuery(analysis, rttMs)
                    }
                }
                if (session.closed.get() || tunnelGeneration.get() != session.generation) return@launch

                val finalPayload = if (responseData.size > maxMtuPayload) {
                    DnsPacketBuilder.buildTruncatedDnsResponse(dnsQuery, responseData) ?: return@launch
                } else {
                    responseData
                }

                val responsePacket = if (isIpv6) {
                    DnsPacketBuilder.buildIpv6UdpResponse(
                        clientIp = srcIp,
                        clientPort = srcPort,
                        serverIp = dstIp,
                        serverPort = 53,
                        dnsPayload = finalPayload
                    )
                } else {
                    DnsPacketBuilder.buildIpv4UdpResponse(
                        clientIp = srcIp,
                        clientPort = srcPort,
                        serverIp = dstIp,
                        serverPort = 53,
                        dnsPayload = finalPayload
                    )
                }
                session.writePacket(responsePacket)
            } finally {
                forwardConcurrencyGate.release()
            }
        }
    }

    private fun handleTcpDnsPacket(
        isIpv6: Boolean,
        packet: ByteArray,
        length: Int,
        transportOffset: Int,
        srcIp: ByteArray,
        dstIp: ByteArray,
        session: TunnelSession,
        targets: List<InetAddress>
    ) {
        if (length < transportOffset + 20) return
        val dstPort = ((packet[transportOffset + 2].toInt() and 0xFF) shl 8) or
            (packet[transportOffset + 3].toInt() and 0xFF)
        if (dstPort != 53) return

        val srcPort = ((packet[transportOffset].toInt() and 0xFF) shl 8) or
            (packet[transportOffset + 1].toInt() and 0xFF)
        val dataOffset = ((packet[transportOffset + 12].toInt() and 0xF0) ushr 4) * 4
        if (dataOffset < 20 || length < transportOffset + dataOffset) return

        val clientSeq = readUInt32(packet, transportOffset + 4)
        val flags = packet[transportOffset + 13].toInt() and 0x3F
        val isSyn = (flags and 0x02) != 0
        val isAck = (flags and 0x10) != 0
        val isFin = (flags and 0x01) != 0
        val isRst = (flags and 0x04) != 0

        val nowMs = SystemClock.elapsedRealtime()
        pruneStaleTcpFlows(session, nowMs)

        val flowKey = "${if (isIpv6) 6 else 4}:${srcIp.contentHashCode()}:$srcPort:${dstIp.contentHashCode()}:53"

        if (isRst) {
            session.tcpFlows.remove(flowKey)
            return
        }

        if (isSyn && !isAck) {
            val initialServerSeq = ((nowMs and 0x0FFFFFFFL) + srcPort).coerceAtLeast(1000L)
            val flow = TcpDnsFlow(
                key = flowKey,
                isIpv6 = isIpv6,
                clientIp = srcIp,
                clientPort = srcPort,
                serverIp = dstIp,
                serverPort = 53,
                initialClientNextSeq = (clientSeq + 1L) and 0xFFFFFFFFL,
                initialServerSeq = (initialServerSeq + 1L) and 0xFFFFFFFFL
            )
            session.tcpFlows[flowKey] = flow
            val synAck = buildTcpPacketForFlow(
                flow = flow,
                seqNum = initialServerSeq,
                ackNum = flow.clientNextSeq,
                flags = 0x12 // SYN + ACK
            )
            session.writePacket(synAck)
            return
        }

        val flow = session.tcpFlows[flowKey] ?: return
        val payloadOffset = transportOffset + dataOffset
        val payloadLen = (length - payloadOffset).coerceAtLeast(0)
        val queriesToDispatch = ArrayList<ByteArray>(1)
        var ackPacket: ByteArray? = null
        var finAckPacket: ByteArray? = null

        synchronized(flow.lock) {
            flow.lastActivityMs = nowMs
            if (payloadLen > 0) {
                if (clientSeq == flow.clientNextSeq) {
                    flow.rxBuffer.write(packet, payloadOffset, payloadLen)
                    flow.clientNextSeq = (flow.clientNextSeq + payloadLen) and 0xFFFFFFFFL
                }
                ackPacket = buildTcpPacketForFlow(
                    flow = flow,
                    seqNum = flow.serverSeq,
                    ackNum = flow.clientNextSeq,
                    flags = 0x10 // ACK
                )

                val buffered = flow.rxBuffer.toByteArray()
                var consumed = 0
                while (consumed + 2 <= buffered.size) {
                    val dnsLen = ((buffered[consumed].toInt() and 0xFF) shl 8) or
                        (buffered[consumed + 1].toInt() and 0xFF)
                    if (dnsLen <= 0 || dnsLen > 16384) {
                        session.tcpFlows.remove(flowKey)
                        break
                    }
                    if (consumed + 2 + dnsLen <= buffered.size) {
                        queriesToDispatch.add(buffered.copyOfRange(consumed + 2, consumed + 2 + dnsLen))
                        consumed += 2 + dnsLen
                    } else {
                        break
                    }
                }
                if (consumed > 0) {
                    flow.rxBuffer.reset()
                    if (consumed < buffered.size) {
                        flow.rxBuffer.write(buffered, consumed, buffered.size - consumed)
                    }
                }
            }

            if (isFin) {
                flow.clientNextSeq = (flow.clientNextSeq + 1L) and 0xFFFFFFFFL
                finAckPacket = buildTcpPacketForFlow(
                    flow = flow,
                    seqNum = flow.serverSeq,
                    ackNum = flow.clientNextSeq,
                    flags = 0x11 // FIN + ACK
                )
                flow.serverSeq = (flow.serverSeq + 1L) and 0xFFFFFFFFL
                session.tcpFlows.remove(flowKey)
            }
        }

        ackPacket?.let { session.writePacket(it) }
        finAckPacket?.let { session.writePacket(it) }

        for (dnsQuery in queriesToDispatch) {
            if (!forwardConcurrencyGate.tryAcquire()) continue
            serviceScope.launch(dnsForwardDispatcher) {
                try {
                    if (session.closed.get() || tunnelGeneration.get() != session.generation) return@launch
                    val startedAtMs = SystemClock.elapsedRealtime()
                    val responseData = forwardDnsTcp(dnsQuery, targets) ?: return@launch
                    val rttMs = (SystemClock.elapsedRealtime() - startedAtMs).coerceAtLeast(0L)
                    runCatching {
                        DnsWireParser.analyzeTransaction(dnsQuery, responseData)?.let { analysis ->
                            analyticsRepo.recordQuery(analysis, rttMs)
                        }
                    }
                    if (session.closed.get() || tunnelGeneration.get() != session.generation) return@launch

                    val framedResponse = ByteArray(2 + responseData.size)
                    framedResponse[0] = ((responseData.size ushr 8) and 0xFF).toByte()
                    framedResponse[1] = (responseData.size and 0xFF).toByte()
                    System.arraycopy(responseData, 0, framedResponse, 2, responseData.size)

                    var offset = 0
                    while (offset < framedResponse.size) {
                        val chunkEnd = (offset + TCP_DNS_SEGMENT_MSS).coerceAtMost(framedResponse.size)
                        val chunk = framedResponse.copyOfRange(offset, chunkEnd)
                        val isLastChunk = chunkEnd == framedResponse.size
                        val segment = synchronized(flow.lock) {
                            val seg = buildTcpPacketForFlow(
                                flow = flow,
                                seqNum = flow.serverSeq,
                                ackNum = flow.clientNextSeq,
                                flags = if (isLastChunk) 0x18 else 0x10, // PSH+ACK or ACK
                                payload = chunk
                            )
                            flow.serverSeq = (flow.serverSeq + chunk.size) and 0xFFFFFFFFL
                            flow.lastActivityMs = SystemClock.elapsedRealtime()
                            seg
                        }
                        session.writePacket(segment)
                        offset = chunkEnd
                    }
                } finally {
                    forwardConcurrencyGate.release()
                }
            }
        }
    }

    private fun buildTcpPacketForFlow(
        flow: TcpDnsFlow,
        seqNum: Long,
        ackNum: Long,
        flags: Int,
        payload: ByteArray = ByteArray(0)
    ): ByteArray {
        return if (flow.isIpv6) {
            DnsPacketBuilder.buildIpv6TcpPacket(
                clientIp = flow.clientIp,
                clientPort = flow.clientPort,
                serverIp = flow.serverIp,
                serverPort = flow.serverPort,
                seqNum = seqNum,
                ackNum = ackNum,
                flags = flags,
                payload = payload
            )
        } else {
            DnsPacketBuilder.buildIpv4TcpPacket(
                clientIp = flow.clientIp,
                clientPort = flow.clientPort,
                serverIp = flow.serverIp,
                serverPort = flow.serverPort,
                seqNum = seqNum,
                ackNum = ackNum,
                flags = flags,
                payload = payload
            )
        }
    }

    private fun pruneStaleTcpFlows(session: TunnelSession, nowMs: Long) {
        if (session.tcpFlows.size <= 32) return
        val iterator = session.tcpFlows.entries.iterator()
        while (iterator.hasNext()) {
            val entry = iterator.next()
            if (nowMs - entry.value.lastActivityMs > TCP_FLOW_IDLE_TIMEOUT_MS) {
                iterator.remove()
            }
        }
    }

    private fun readUInt32(buf: ByteArray, offset: Int): Long {
        return ((buf[offset].toLong() and 0xFFL) shl 24) or
            ((buf[offset + 1].toLong() and 0xFFL) shl 16) or
            ((buf[offset + 2].toLong() and 0xFFL) shl 8) or
            (buf[offset + 3].toLong() and 0xFFL)
    }

    private fun forwardDnsUdp(
        dnsQuery: ByteArray,
        targets: List<InetAddress>
    ): ByteArray? {
        for (address in targets) {
            val response = try {
                forwardToAddress(dnsQuery, address)
            } catch (_: Throwable) {
                null
            }
            if (response != null) return response
        }
        return null
    }

    private fun forwardDnsTcp(
        dnsQuery: ByteArray,
        targets: List<InetAddress>
    ): ByteArray? {
        for (address in targets) {
            val response = try {
                forwardTcpToAddress(dnsQuery, address)
            } catch (_: Throwable) {
                null
            }
            if (response != null) return response
        }
        return null
    }

    private fun forwardToAddress(dnsQuery: ByteArray, address: InetAddress): ByteArray? {
        DatagramSocket().use { socket ->
            if (!protect(socket)) {
                try {
                    val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                    cm?.activeNetwork?.bindSocket(socket)
                } catch (_: Throwable) {}
                Log.w(TAG, "protect(socket) returned false")
            }
            socket.soTimeout = DNS_SOCKET_TIMEOUT_MS
            socket.send(DatagramPacket(dnsQuery, dnsQuery.size, address, 53))

            val respBuffer = ByteArray(UDP_DNS_RECEIVE_BUFFER_BYTES)
            val inPacket = DatagramPacket(respBuffer, respBuffer.size)
            socket.receive(inPacket)
            if (inPacket.length <= 0) return null
            return respBuffer.copyOfRange(0, inPacket.length)
        }
    }

    private fun forwardTcpToAddress(dnsQuery: ByteArray, address: InetAddress): ByteArray? {
        Socket().use { socket ->
            if (!protect(socket)) {
                try {
                    val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                    cm?.activeNetwork?.bindSocket(socket)
                } catch (_: Throwable) {}
            }
            socket.soTimeout = DNS_SOCKET_TIMEOUT_MS
            socket.connect(InetSocketAddress(address, 53), DNS_SOCKET_TIMEOUT_MS)
            val out = socket.getOutputStream()
            val framed = ByteArray(2 + dnsQuery.size)
            framed[0] = ((dnsQuery.size ushr 8) and 0xFF).toByte()
            framed[1] = (dnsQuery.size and 0xFF).toByte()
            System.arraycopy(dnsQuery, 0, framed, 2, dnsQuery.size)
            out.write(framed)
            out.flush()

            val dataIn = DataInputStream(socket.getInputStream())
            val respLen = dataIn.readUnsignedShort()
            if (respLen <= 0 || respLen > 32768) return null
            val resp = ByteArray(respLen)
            dataIn.readFully(resp)
            return resp
        }
    }

    private fun resolveLiteralIpv4List(vararg candidates: String): List<InetAddress> {
        val out = LinkedHashSet<InetAddress>()
        for (raw in candidates) {
            val trimmed = raw.trim()
            if (trimmed.isBlank() || !isLiteralIpv4(trimmed)) continue
            runCatching { InetAddress.getByName(trimmed) }
                .getOrNull()
                ?.takeIf { it is Inet4Address }
                ?.let { out.add(it) }
        }
        if (out.isEmpty()) {
            runCatching { InetAddress.getByName(DEFAULT_UPSTREAM_IPV4) }
                .getOrNull()
                ?.let { out.add(it) }
        }
        return out.toList()
    }

    private fun resolveLiteralIpv6List(vararg candidates: String): List<InetAddress> {
        val out = LinkedHashSet<InetAddress>()
        for (raw in candidates) {
            val trimmed = raw.trim()
            if (!isLiteralIpv6Syntax(trimmed)) continue
            runCatching { InetAddress.getByName(trimmed) }
                .getOrNull()
                ?.takeIf { it is Inet6Address }
                ?.let { out.add(it) }
        }
        return out.toList()
    }

    private fun isLiteralIpv6Syntax(host: String): Boolean {
        if (host.isBlank() || host.length > 45 || !host.contains(':')) return false
        return host.all { ch ->
            ch in '0'..'9' || ch in 'a'..'f' || ch in 'A'..'F' || ch == ':' || ch == '.'
        }
    }

    private fun isLiteralIpv4(host: String): Boolean {
        val parts = host.split('.')
        if (parts.size != 4) return false
        return parts.all { part ->
            val v = part.toIntOrNull()
            v != null && v in 0..255
        }
    }

    private fun disconnectVpn(waitAsync: Boolean = true) {
        _isRunning.value = false
        _activeServerName.value = "Disconnected"
        val jobToStop = tunnelJob
        tunnelJob = null
        val currentSession = activeSession
        currentSession?.wake()
        jobToStop?.cancel()
        if (!waitAsync) {
            currentSession?.closeOnce()
            if (activeSession === currentSession) {
                activeSession = null
            }
            return
        }
        serviceScope.launch {
            tunnelMutex.withLock {
                if (jobToStop != null) {
                    withTimeoutOrNull(800L) {
                        jobToStop.join()
                    }
                }
                activeSession?.let { s ->
                    s.closeOnce()
                    if (activeSession === s) {
                        activeSession = null
                    }
                }
            }
        }
    }

    override fun onDestroy() {
        if (activeInstance === this) {
            activeInstance = null
        }
        try {
            analyticsRepo.flushNow()
        } catch (_: Throwable) {}
        _isRunning.value = false
        _activeServerName.value = "Disconnected"
        tunnelGeneration.incrementAndGet()
        activeSession?.wake()
        tunnelJob?.cancel()
        tunnelJob = null
        activeSession?.closeOnce()
        activeSession = null
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onRevoke() {
        requestShutdown()
        super.onRevoke()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                NOTIFICATION_CHANNEL_ID,
                "Vortex Dns Active Protection",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Shows live status of active Vortex Dns VPN tunnel"
                setShowBadge(false)
            }
            getSystemService(NotificationManager::class.java)?.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(serverName: String): Notification {
        val launchIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            launchIntent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val stopIntent = Intent(this, DnsVpnService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPendingIntent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            PendingIntent.getForegroundService(
                this,
                1,
                stopIntent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
        } else {
            PendingIntent.getService(
                this,
                1,
                stopIntent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )
        }

        return NotificationCompat.Builder(this, NOTIFICATION_CHANNEL_ID)
            .setContentTitle("Vortex Dns Protection Active")
            .setContentText("Routing DNS queries via $serverName")
            .setSmallIcon(android.R.drawable.ic_lock_idle_lock)
            .setOngoing(true)
            .setContentIntent(pendingIntent)
            .addAction(
                android.R.drawable.ic_menu_close_clear_cancel,
                "Disconnect",
                stopPendingIntent
            )
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }
}
