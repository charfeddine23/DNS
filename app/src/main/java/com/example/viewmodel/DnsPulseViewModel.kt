package com.example.viewmodel

import android.app.Application
import android.content.Context
import android.net.VpnService
import androidx.compose.runtime.Immutable
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.BuildConfig
import com.example.R
import com.example.data.model.AppAuthenticatorConfig
import com.example.data.model.BiometricHardwareStatus
import com.example.data.model.DnsAnalyticsSnapshot
import com.example.data.model.DnsEngineMode
import com.example.data.model.DnsServerProfile
import com.example.data.model.InstalledAppItem
import com.example.data.model.PrivateDnsPreset
import com.example.data.preferences.PreferencesManager
import com.example.data.repository.AppAuthenticatorRepository
import com.example.data.repository.DnsAnalyticsRepository
import com.example.data.repository.DnsPresetData
import com.example.domain.usecase.BenchmarkDnsServersUseCase
import com.example.service.DnsVpnService
import com.example.service.ShizukuDnsBridgeService
import com.example.service.ShizukuStatus
import com.example.ui.components.LiquidGlassOpticsConfig
import com.example.ui.theme.AppAppearanceMode
import com.example.ui.theme.AppThemeStyle
import com.example.utils.BiometricHelper
import com.example.utils.GitHubReleaseInfo
import com.example.utils.LatencyTester
import com.example.utils.PrivateDnsController
import com.example.utils.PrivateDnsMode
import com.example.utils.PrivateDnsState
import com.example.utils.UpdateCheckResult
import com.example.utils.UpdateDownloadState
import com.example.utils.UpdateManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

@Immutable
data class HomeUiState(
    val engineMode: DnsEngineMode = DnsEngineMode.PRIVATE_DNS,
    val privateDnsState: PrivateDnsState = PrivateDnsState(PrivateDnsMode.Opportunistic, null, false),
    val privatePresets: List<PrivateDnsPreset> = DnsPresetData.defaultPrivateDnsPresets,
    val vpnServers: List<DnsServerProfile> = DnsPresetData.defaultVpnDnsServers,
    val selectedVpnServerId: String = "adguard_standard",
    val isVpnActive: Boolean = false,
    val activeVpnServerName: String = "Disconnected",
    val isPinging: Boolean = false,
    val livePingMs: Long? = null,
    val userMessage: String? = null,
    val shizukuStatus: ShizukuStatus = ShizukuStatus.NOT_AVAILABLE,
    val autoStartBoot: Boolean = false,
    val ambientGlow: Boolean = true,
    val simpleMode: Boolean = false,
    val fullScreenMode: Boolean = false,
    val liquidGlassMode: Boolean = false,
    val liquidGlassOptics: LiquidGlassOpticsConfig = LiquidGlassOpticsConfig(),
    val themeStyle: AppThemeStyle = AppThemeStyle.CHROMATIC_FROSTED_LIQUID,
    val appearanceMode: AppAppearanceMode = AppAppearanceMode.DARK,
    val updateState: UpdateDownloadState = UpdateDownloadState.Idle,
    val showUpdateDialog: Boolean = false,
    val analytics: DnsAnalyticsSnapshot = DnsAnalyticsSnapshot(),
    val authConfig: AppAuthenticatorConfig = AppAuthenticatorConfig(),
    val biometricStatus: BiometricHardwareStatus = BiometricHardwareStatus.UNAVAILABLE,
    val isAccessibilityGuardActive: Boolean = false,
    val installedApps: List<InstalledAppItem> = emptyList(),
    val isLoadingApps: Boolean = false
)

class DnsPulseViewModel(application: Application) : AndroidViewModel(application) {

    private val prefs = PreferencesManager(application)
    private val analyticsRepository = DnsAnalyticsRepository.getInstance(application)
    private val appAuthRepository = AppAuthenticatorRepository.getInstance(application)
    private val benchmarkDnsServers = BenchmarkDnsServersUseCase()
    val shizukuBridge: ShizukuDnsBridgeService = ShizukuDnsBridgeService.getInstance(application)

    private val _uiState = MutableStateFlow(HomeUiState())
    val uiState: StateFlow<HomeUiState> = _uiState.asStateFlow()
    val analyticsState: StateFlow<DnsAnalyticsSnapshot> = analyticsRepository.analyticsFlow

    private var updateCheckJob: Job? = null
    private var apkDownloadJob: Job? = null
    private var loadAppsJob: Job? = null
    private var pingAllJob: Job? = null
    private var opticsSaveJob: Job? = null
    private var lastAutoCheckAtMs: Long = 0L

    init {
        refreshSystemPrivateDnsState()
        refreshAuthenticatorEnvironment()
        observeVpnService()
        observeShizukuStatus()
        observeAuthenticatorConfig()
        loadPreferences()
        loadInstalledApps()
        viewModelScope.launch(Dispatchers.IO) {
            kotlinx.coroutines.delay(150L)
            pingAllServers()
        }
    }

    private fun observeAuthenticatorConfig() {
        viewModelScope.launch {
            appAuthRepository.configFlow.collect { config ->
                _uiState.update { state ->
                    val updatedApps = state.installedApps.map { app ->
                        app.copy(
                            isLocked = app.packageName in config.protectedPackages,
                            customRelockTimeoutSeconds = config.appRelockTimeouts[app.packageName]
                        )
                    }
                    state.copy(authConfig = config, installedApps = updatedApps)
                }
            }
        }
    }

    fun refreshAuthenticatorEnvironment() {
        val context = getApplication<Application>()
        val hw = BiometricHelper.checkHardwareStatus(context)
        val accessibilityEnabled = AppAuthenticatorRepository.isAccessibilityServiceEnabled(context)
        _uiState.update {
            if (it.biometricStatus == hw && it.isAccessibilityGuardActive == accessibilityEnabled) {
                it
            } else {
                it.copy(
                    biometricStatus = hw,
                    isAccessibilityGuardActive = accessibilityEnabled
                )
            }
        }
    }

    fun loadInstalledApps(forceReload: Boolean = false) {
        if (!forceReload && _uiState.value.installedApps.isNotEmpty()) return
        if (loadAppsJob?.isActive == true) return
        loadAppsJob = viewModelScope.launch {
            _uiState.update { it.copy(isLoadingApps = true) }
            val apps = try {
                appAuthRepository.loadLaunchableApps(getApplication())
            } catch (_: Exception) {
                emptyList()
            }
            _uiState.update { it.copy(installedApps = apps, isLoadingApps = false) }
        }
    }

    fun setMasterAppGuardEnabled(enabled: Boolean) {
        appAuthRepository.setMasterGuardEnabled(enabled)
    }

    fun toggleAppFingerprintLock(packageName: String, enabled: Boolean) {
        appAuthRepository.toggleAppLock(packageName, enabled)
    }

    fun setAppRelockTimeoutSeconds(packageName: String, seconds: Int) {
        appAuthRepository.setAppRelockTimeoutSeconds(packageName, seconds)
    }

    fun resetAnalytics() {
        analyticsRepository.resetAnalytics()
    }

    private fun loadPreferences() {
        viewModelScope.launch {
            prefs.allPreferencesFlow.collect { allPrefs ->
                _uiState.update { state ->
                    state.copy(
                        engineMode = allPrefs.engineMode,
                        selectedVpnServerId = allPrefs.lastVpnServerId,
                        autoStartBoot = allPrefs.autoStartBoot,
                        ambientGlow = allPrefs.glowIntensity,
                        themeStyle = allPrefs.themeStyle,
                        appearanceMode = allPrefs.appearanceMode,
                        simpleMode = allPrefs.simpleMode,
                        fullScreenMode = allPrefs.fullScreenMode,
                        liquidGlassMode = allPrefs.liquidGlassMode,
                        liquidGlassOptics = if (opticsSaveJob?.isActive == true) {
                            state.liquidGlassOptics
                        } else {
                            allPrefs.liquidGlassOptics
                        }
                    )
                }
            }
        }
    }

    private fun observeShizukuStatus() {
        viewModelScope.launch {
            shizukuBridge.shizukuStatus.collect { status ->
                _uiState.update { it.copy(shizukuStatus = status) }
                refreshSystemPrivateDnsState()
            }
        }
    }

    private fun observeVpnService() {
        viewModelScope.launch {
            DnsVpnService.isRunning.collect { running ->
                _uiState.update { it.copy(isVpnActive = running) }
                refreshSystemPrivateDnsState()
            }
        }
        viewModelScope.launch {
            DnsVpnService.activeServerName.collect { name ->
                _uiState.update { it.copy(activeVpnServerName = name) }
            }
        }
    }

    fun refreshSystemPrivateDnsState() {
        val state = PrivateDnsController.getPrivateDnsState(getApplication())
        shizukuBridge.checkStatus()
        _uiState.update { it.copy(privateDnsState = state) }
    }

    fun setEngineMode(mode: DnsEngineMode) {
        viewModelScope.launch {
            prefs.setEngineMode(mode)
            _uiState.value = _uiState.value.copy(engineMode = mode)
        }
    }

    fun setAutoStartBoot(enabled: Boolean) {
        viewModelScope.launch {
            prefs.setAutoStartBoot(enabled)
            _uiState.value = _uiState.value.copy(autoStartBoot = enabled)
        }
    }

    fun setAmbientGlow(enabled: Boolean) {
        viewModelScope.launch {
            prefs.setGlowIntensity(enabled)
            _uiState.value = _uiState.value.copy(ambientGlow = enabled)
        }
    }

    fun setThemeStyle(style: AppThemeStyle) {
        viewModelScope.launch {
            prefs.setThemeStyle(style)
            _uiState.value = _uiState.value.copy(themeStyle = style)
        }
    }

    fun setAppearanceMode(mode: AppAppearanceMode) {
        viewModelScope.launch {
            prefs.setAppearanceMode(mode)
            _uiState.value = _uiState.value.copy(appearanceMode = mode)
        }
    }

    fun setSimpleMode(enabled: Boolean) {
        viewModelScope.launch {
            prefs.setSimpleMode(enabled)
            _uiState.value = _uiState.value.copy(simpleMode = enabled)
        }
    }

    fun setFullScreenMode(enabled: Boolean) {
        viewModelScope.launch {
            prefs.setFullScreenMode(enabled)
            _uiState.value = _uiState.value.copy(fullScreenMode = enabled)
        }
    }

    fun setLiquidGlassMode(enabled: Boolean) {
        viewModelScope.launch {
            prefs.setLiquidGlassMode(enabled)
            if (enabled && _uiState.value.simpleMode) {
                prefs.setSimpleMode(false)
                _uiState.value = _uiState.value.copy(
                    liquidGlassMode = true,
                    simpleMode = false
                )
            } else {
                _uiState.value = _uiState.value.copy(liquidGlassMode = enabled)
            }
        }
    }

    fun setLiquidGlassOptics(optics: LiquidGlassOpticsConfig) {
        _uiState.update { it.copy(liquidGlassOptics = optics) }
        opticsSaveJob?.cancel()
        opticsSaveJob = viewModelScope.launch {
            kotlinx.coroutines.delay(120L)
            prefs.setLiquidGlassOptics(optics)
        }
    }

    fun selectVpnServer(serverId: String) {
        viewModelScope.launch {
            prefs.setLastVpnServerId(serverId)
            _uiState.value = _uiState.value.copy(selectedVpnServerId = serverId)
            // If VPN currently running, restart with new server
            if (_uiState.value.isVpnActive) {
                val server = _uiState.value.vpnServers.firstOrNull { it.id == serverId }
                if (server != null) {
                    DnsVpnService.startVpn(
                        context = getApplication(),
                        serverName = server.name,
                        primaryIpv4 = server.primaryIpv4,
                        secondaryIpv4 = server.secondaryIpv4,
                        primaryIpv6 = server.primaryIpv6,
                        secondaryIpv6 = server.secondaryIpv6
                    )
                }
            }
        }
    }

    /**
     * Selects and activates the server that settled at Index 0 of InteractiveStackedDnsServers.
     */
    fun activateServerFromDeck(
        server: DnsServerProfile,
        context: Context,
        onVpnPermissionRequired: (android.content.Intent) -> Unit,
        onPrivateDnsFallback: (String) -> Unit
    ) {
        viewModelScope.launch {
            prefs.setLastVpnServerId(server.id)
            _uiState.value = _uiState.value.copy(selectedVpnServerId = server.id)
            measureActivePing(server.primaryIpv4)

            if (_uiState.value.engineMode == DnsEngineMode.LOCAL_VPN) {
                val prepareIntent = try {
                    VpnService.prepare(context)
                } catch (_: Exception) {
                    null
                }
                if (prepareIntent != null) {
                    onVpnPermissionRequired(prepareIntent)
                } else {
                    DnsVpnService.startVpn(
                        context = context,
                        serverName = server.name,
                        primaryIpv4 = server.primaryIpv4,
                        secondaryIpv4 = server.secondaryIpv4,
                        primaryIpv6 = server.primaryIpv6,
                        secondaryIpv6 = server.secondaryIpv6
                    )
                }
            } else if (server.dotHostname.isNotBlank()) {
                val matchingPreset = _uiState.value.privatePresets.firstOrNull {
                    it.hostname.equals(server.dotHostname, ignoreCase = true)
                } ?: PrivateDnsPreset(
                    id = server.id,
                    name = server.name,
                    tag = "Stack Selection",
                    hostname = server.dotHostname,
                    description = server.description,
                    isAdGuardShield = server.dotHostname.equals("dns.adguard.com", ignoreCase = true)
                )
                activatePrivateDnsPreset(matchingPreset, onPrivateDnsFallback)
            }
        }
    }

    /**
     * Activates a DoT preset using direct WRITE_SECURE_SETTINGS or Shizuku bridge,
     * falling back to clipboard + settings if neither elevated permission is active.
     */
    fun activatePrivateDnsPreset(preset: PrivateDnsPreset, onFallbackRequired: (String) -> Unit) {
        val context = getApplication<Application>()
        viewModelScope.launch {
            // 1. Try standard WRITE_SECURE_SETTINGS in-process
            val directSuccess = PrivateDnsController.setPrivateDnsDirectly(context, preset.hostname)
            if (directSuccess) {
                refreshSystemPrivateDnsState()
                measureActivePing(preset.hostname)
                return@launch
            }

            // 2. Try Shizuku API Bridge Service
            if (shizukuBridge.checkStatus() == ShizukuStatus.AUTHORIZED) {
                val shizukuResult = shizukuBridge.setPrivateDns(preset.hostname)
                if (shizukuResult.success) {
                    refreshSystemPrivateDnsState()
                    measureActivePing(preset.hostname)
                    return@launch
                }
            }

            // 3. Fallback: Copy to clipboard and launch Settings
            onFallbackRequired(preset.hostname)
        }
    }

    fun disablePrivateDns(onFallbackRequired: () -> Unit) {
        val context = getApplication<Application>()
        viewModelScope.launch {
            // 1. Direct in-process check
            val directSuccess = PrivateDnsController.disablePrivateDnsDirectly(context)
            if (directSuccess) {
                refreshSystemPrivateDnsState()
                return@launch
            }

            // 2. Shizuku API bridge
            if (shizukuBridge.checkStatus() == ShizukuStatus.AUTHORIZED) {
                val shizukuResult = shizukuBridge.disablePrivateDns()
                if (shizukuResult.success) {
                    refreshSystemPrivateDnsState()
                    return@launch
                }
            }

            // 3. Fallback
            onFallbackRequired()
        }
    }

    fun startVpn(context: Context) {
        val server = _uiState.value.vpnServers.firstOrNull { it.id == _uiState.value.selectedVpnServerId }
            ?: _uiState.value.vpnServers.first()
        DnsVpnService.startVpn(
            context = context,
            serverName = server.name,
            primaryIpv4 = server.primaryIpv4,
            secondaryIpv4 = server.secondaryIpv4,
            primaryIpv6 = server.primaryIpv6,
            secondaryIpv6 = server.secondaryIpv6
        )
        measureActivePing(server.primaryIpv4)
    }

    fun stopVpn(context: Context) {
        DnsVpnService.stopVpn(context)
        _uiState.value = _uiState.value.copy(
            isVpnActive = false,
            activeVpnServerName = "Disconnected"
        )
    }

    fun clearUserMessage() {
        _uiState.value = _uiState.value.copy(userMessage = null)
    }

    fun measureActivePing(target: String) {
        viewModelScope.launch {
            val ping = LatencyTester.pingDnsServer(target)
            if (ping > 0) {
                _uiState.value = _uiState.value.copy(livePingMs = ping)
            }
        }
    }

    fun pingAllServers() {
        pingAllJob?.cancel()
        var currentJob: Job? = null
        currentJob = viewModelScope.launch(context = Dispatchers.IO, start = CoroutineStart.LAZY) {
            _uiState.update { it.copy(isPinging = true) }
            try {
                val result = benchmarkDnsServers(_uiState.value.vpnServers)
                _uiState.update { state ->
                    state.copy(
                        vpnServers = result.updatedServers,
                        livePingMs = result.fastestLatencyMs ?: state.livePingMs
                    )
                }
            } finally {
                if (pingAllJob === currentJob) {
                    _uiState.update { it.copy(isPinging = false) }
                }
            }
        }
        pingAllJob = currentJob
        currentJob.start()
    }

    fun autoSelectFastestServer() {
        viewModelScope.launch {
            val fastest = _uiState.value.vpnServers.filter { it.latencyMs != null && it.latencyMs > 0 }
                .minByOrNull { it.latencyMs ?: Long.MAX_VALUE }
            if (fastest != null) {
                selectVpnServer(fastest.id)
            } else {
                pingAllServers()
            }
        }
    }

    fun checkForUpdatesOnAppEnter() {
        val currentState = _uiState.value
        if (updateCheckJob?.isActive == true) return
        if (currentState.updateState is UpdateDownloadState.Downloading ||
            currentState.updateState is UpdateDownloadState.ReadyToInstall ||
            currentState.updateState is UpdateDownloadState.SignatureMismatch
        ) {
            return
        }
        if (currentState.showUpdateDialog && currentState.updateState is UpdateDownloadState.Available) {
            return
        }
        val now = System.currentTimeMillis()
        if (now - lastAutoCheckAtMs < 1_500L) return
        lastAutoCheckAtMs = now
        checkForUpdates(isManual = false)
    }

    fun checkForUpdates(isManual: Boolean = false) {
        if (!isManual && updateCheckJob?.isActive == true) return
        if (isManual) {
            updateCheckJob?.cancel()
        }

        updateCheckJob = viewModelScope.launch {
            if (isManual) {
                _uiState.value = _uiState.value.copy(
                    updateState = UpdateDownloadState.Checking,
                    showUpdateDialog = true
                )
            }

            when (val result = UpdateManager.checkForUpdate(BuildConfig.VERSION_NAME)) {
                is UpdateCheckResult.UpdateAvailable -> {
                    _uiState.value = _uiState.value.copy(
                        updateState = UpdateDownloadState.Available(result.release),
                        showUpdateDialog = true
                    )
                }
                is UpdateCheckResult.UpToDate -> {
                    val latestNote = result.latestTag?.let { " • GitHub: $it" }.orEmpty()
                    _uiState.value = _uiState.value.copy(
                        updateState = UpdateDownloadState.Idle,
                        showUpdateDialog = false,
                        userMessage = if (isManual) "Up to date (Installed: v${BuildConfig.VERSION_NAME}$latestNote)" else _uiState.value.userMessage
                    )
                }
                is UpdateCheckResult.Error -> {
                    if (isManual) {
                        _uiState.value = _uiState.value.copy(
                            updateState = UpdateDownloadState.Error(result.message),
                            showUpdateDialog = true
                        )
                    }
                }
            }
        }
    }

    fun startApkDownload(release: GitHubReleaseInfo) {
        val context = getApplication<Application>()
        apkDownloadJob?.cancel()
        apkDownloadJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    updateState = UpdateDownloadState.Downloading(
                        release = release,
                        progressPercent = 0,
                        downloadedBytes = 0L,
                        totalBytes = release.apkSizeBytes,
                        speedBytesPerSec = 0L
                    )
                )
            }

            var speedWindowStartMs = System.currentTimeMillis()
            var speedWindowStartBytes = 0L
            var smoothedSpeedBytesPerSec = 0L

            try {
                val downloadResult = UpdateManager.downloadApk(context, release) { percent, downloaded, total ->
                    val now = System.currentTimeMillis()
                    val elapsedMs = now - speedWindowStartMs
                    if (elapsedMs >= 450L && downloaded >= speedWindowStartBytes) {
                        val instantSpeed = ((downloaded - speedWindowStartBytes) * 1000L) / elapsedMs.coerceAtLeast(1L)
                        smoothedSpeedBytesPerSec = if (smoothedSpeedBytesPerSec == 0L) {
                            instantSpeed
                        } else {
                            (smoothedSpeedBytesPerSec * 3L + instantSpeed) / 4L
                        }
                        speedWindowStartMs = now
                        speedWindowStartBytes = downloaded
                    }
                    _uiState.update { state ->
                        if (state.updateState is UpdateDownloadState.Downloading) {
                            state.copy(
                                updateState = UpdateDownloadState.Downloading(
                                    release = release,
                                    progressPercent = percent,
                                    downloadedBytes = downloaded,
                                    totalBytes = total,
                                    speedBytesPerSec = smoothedSpeedBytesPerSec
                                )
                            )
                        } else {
                            state
                        }
                    }
                }

                downloadResult
                    .onSuccess { apkFile ->
                        val compatibility = withContext(Dispatchers.IO) {
                            UpdateManager.verifyApkForDirectUpdate(context, apkFile)
                        }
                        when (compatibility) {
                            is UpdateManager.ApkCompatibilityResult.Compatible -> {
                                _uiState.update {
                                    it.copy(
                                        updateState = UpdateDownloadState.ReadyToInstall(apkFile, release)
                                    )
                                }
                            }
                            is UpdateManager.ApkCompatibilityResult.SignatureMismatch -> {
                                _uiState.update {
                                    it.copy(
                                        updateState = UpdateDownloadState.SignatureMismatch(
                                            apkFile = apkFile,
                                            release = release,
                                            reason = compatibility.reason,
                                            installedCertShort = compatibility.installedCertShort,
                                            archiveCertShort = compatibility.archiveCertShort
                                        )
                                    )
                                }
                            }
                            is UpdateManager.ApkCompatibilityResult.Incompatible -> {
                                _uiState.update {
                                    it.copy(
                                        updateState = UpdateDownloadState.Error(
                                            message = compatibility.reason,
                                            release = release
                                        )
                                    )
                                }
                            }
                        }
                    }
                    .onFailure { error ->
                        _uiState.update {
                            it.copy(
                                updateState = UpdateDownloadState.Error(
                                    message = error.localizedMessage ?: "تعذر تحميل ملف التحديث",
                                    release = release
                                )
                            )
                        }
                    }
            } catch (_: CancellationException) {
                // Download was intentionally cancelled or replaced by a retry
            }
        }
    }

    fun reportSignatureMismatch(
        apkFile: File,
        release: GitHubReleaseInfo,
        mismatch: UpdateManager.ApkCompatibilityResult.SignatureMismatch
    ) {
        _uiState.update {
            it.copy(
                showUpdateDialog = true,
                updateState = UpdateDownloadState.SignatureMismatch(
                    apkFile = apkFile,
                    release = release,
                    reason = mismatch.reason,
                    installedCertShort = mismatch.installedCertShort,
                    archiveCertShort = mismatch.archiveCertShort
                )
            )
        }
    }

    fun reportInstallIncompatibility(release: GitHubReleaseInfo, reason: String) {
        _uiState.update {
            it.copy(
                showUpdateDialog = true,
                updateState = UpdateDownloadState.Error(
                    message = reason,
                    release = release
                )
            )
        }
    }

    fun exportApkAndUninstall(context: Context, apkFile: File, release: GitHubReleaseInfo) {
        viewModelScope.launch {
            val exportResult = UpdateManager.exportApkToDownloads(
                context = context,
                apkFile = apkFile,
                displayFileName = release.apkAssetName
            )
            exportResult
                .onSuccess { exportedUri ->
                    if (exportedUri != null) {
                        _uiState.update {
                            it.copy(
                                userMessage = context.getString(
                                    R.string.update_saved_to_downloads_msg,
                                    UpdateManager.sanitizeApkFileName(release.apkAssetName)
                                )
                            )
                        }
                    } else {
                        // Android 9 and below: open browser download before uninstalling so no storage permission is needed
                        UpdateManager.openReleaseInBrowser(context, release.apkDownloadUrl)
                    }
                    UpdateManager.launchUninstallCurrentApp(context)
                }
                .onFailure {
                    // Fall back to opening the release download in browser, then prompt uninstall
                    UpdateManager.openReleaseInBrowser(context, release.apkDownloadUrl)
                    UpdateManager.launchUninstallCurrentApp(context)
                }
        }
    }

    fun openUpdateInBrowser(context: Context, url: String) {
        if (!UpdateManager.openReleaseInBrowser(context, url)) {
            _uiState.update {
                it.copy(userMessage = context.getString(R.string.update_browser_error))
            }
        }
    }

    fun dismissUpdateDialog() {
        apkDownloadJob?.cancel()
        apkDownloadJob = null
        _uiState.update { state ->
            state.copy(
                showUpdateDialog = false,
                updateState = if (state.updateState is UpdateDownloadState.Available ||
                    state.updateState is UpdateDownloadState.Downloading ||
                    state.updateState is UpdateDownloadState.Error ||
                    state.updateState is UpdateDownloadState.Checking ||
                    state.updateState is UpdateDownloadState.SignatureMismatch
                ) UpdateDownloadState.Idle else state.updateState
            )
        }
    }

    override fun onCleared() {
        super.onCleared()
        shizukuBridge.cleanUp()
    }
}
