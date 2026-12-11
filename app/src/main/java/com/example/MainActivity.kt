package com.example

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.VpnService
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.WindowManager
import android.widget.Toast
import androidx.fragment.app.FragmentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBarsIgnoringVisibility
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsIgnoringVisibility
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.outlined.Analytics
import androidx.compose.material.icons.outlined.Fingerprint
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.DnsEngineMode
import com.example.ui.components.BreathingAtmosphere
import com.example.ui.components.GlassCard
import com.example.ui.components.LiquidGlassBackdropState
import com.example.ui.components.LiquidGlassSurface
import com.example.ui.components.LocalLiquidGlassBackdrop
import com.example.ui.components.UpdateDialog
import com.example.ui.components.liquidGlassBackdrop
import com.example.ui.components.rememberLiquidGlassBackdropState
import com.example.ui.screens.AnalyticsScreen
import com.example.ui.screens.AuthenticatorScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.LiquidGlassLabScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.AppThemeStyle
import com.example.ui.theme.DarkSurfaceElevated
import com.example.ui.theme.DeepVoidBlack
import com.example.ui.theme.DnsPulseTheme
import com.example.ui.theme.ElectricCyan
import com.example.ui.theme.EmeraldMint
import com.example.ui.theme.HoloViolet
import com.example.ui.theme.LocalAppThemeStyle
import com.example.ui.theme.LocalBottomDockClearance
import com.example.ui.theme.LocalIsDarkTheme
import com.example.ui.theme.LocalLiquidGlassMode
import com.example.ui.theme.LocalLiquidGlassOptics
import com.example.ui.theme.LocalPageActive
import com.example.ui.theme.LocalSimpleMode
import com.example.ui.theme.NeuBaseDark
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.utils.PrivateDnsController
import com.example.utils.PrivateDnsMode
import com.example.utils.UpdateDownloadState
import com.example.utils.UpdateManager
import com.example.viewmodel.DnsPulseViewModel
import java.io.File

private data class NavTabSpec(
    val index: Int,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

class MainActivity : FragmentActivity() {

    companion object {
        private const val VPN_REQUEST_CODE = 100
        private const val INSTALL_APPS_REQUEST_CODE = 101
        private const val NOTIFICATION_PERMISSION_REQUEST_CODE = 102
    }

    private val viewModel: DnsPulseViewModel by viewModels()
    private var isFullScreenEnabled: Boolean = false
    private var pendingApkInstall: File? = null
    private var pendingVpnPrepareIntent: Intent? = null
    private var pendingVpnStartAfterNotificationPrompt: Boolean = false
    private var hasPromptedNotificationsThisSession: Boolean = false

    private fun needsNotificationPermission(): Boolean {
        return Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
    }

    fun startVpnWithPermissionCheck(prepareIntent: Intent? = null) {
        if (needsNotificationPermission() && !hasPromptedNotificationsThisSession) {
            hasPromptedNotificationsThisSession = true
            pendingVpnPrepareIntent = prepareIntent
            pendingVpnStartAfterNotificationPrompt = true
            ActivityCompat.requestPermissions(
                this,
                arrayOf(Manifest.permission.POST_NOTIFICATIONS),
                NOTIFICATION_PERMISSION_REQUEST_CODE
            )
            return
        }
        launchVpnPermissionOrService(prepareIntent)
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == NOTIFICATION_PERMISSION_REQUEST_CODE && pendingVpnStartAfterNotificationPrompt) {
            val savedIntent = pendingVpnPrepareIntent
            pendingVpnStartAfterNotificationPrompt = false
            pendingVpnPrepareIntent = null
            launchVpnPermissionOrService(savedIntent)
        }
    }

    private fun launchVpnPermissionOrService(prepareIntent: Intent? = null) {
        val intent = prepareIntent ?: try {
            VpnService.prepare(this)
        } catch (e: Exception) {
            Toast.makeText(
                this,
                "VPN permission unavailable: ${e.localizedMessage}",
                Toast.LENGTH_SHORT
            ).show()
            return
        }

        if (intent != null) {
            try {
                @Suppress("DEPRECATION")
                startActivityForResult(intent, VPN_REQUEST_CODE)
            } catch (e: Exception) {
                Toast.makeText(
                    this,
                    "VPN permission dialog unavailable: ${e.localizedMessage}",
                    Toast.LENGTH_SHORT
                ).show()
            }
        } else {
            viewModel.startVpn(this)
        }
    }

    @Suppress("DEPRECATION")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        when (requestCode) {
            VPN_REQUEST_CODE -> {
                if (resultCode == RESULT_OK) {
                    viewModel.startVpn(this)
                }
            }
            INSTALL_APPS_REQUEST_CODE -> {
                val file = pendingApkInstall
                if (file != null && UpdateManager.canInstallPackages(this)) {
                    UpdateManager.triggerApkInstall(this, file)
                    pendingApkInstall = null
                }
            }
        }
    }

    private fun applyFullScreenWindowState(enabled: Boolean) {
        isFullScreenEnabled = enabled
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            }
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        if (enabled) {
            controller.hide(WindowInsetsCompat.Type.systemBars())
        } else {
            controller.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    private fun configureHighRefreshRate() {
        try {
            val activeDisplay = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                display
            } else {
                @Suppress("DEPRECATION")
                windowManager.defaultDisplay
            } ?: return

            val currentMode = activeDisplay.mode
            val highRefreshModes = activeDisplay.supportedModes
                .filter { mode ->
                    mode.physicalWidth == currentMode.physicalWidth &&
                        mode.physicalHeight == currentMode.physicalHeight &&
                        mode.refreshRate >= 59.5f
                }

            val targetMode = highRefreshModes.maxByOrNull { it.refreshRate }

            window.attributes = window.attributes.apply {
                if (targetMode != null) {
                    preferredDisplayModeId = targetMode.modeId
                    preferredRefreshRate = targetMode.refreshRate
                } else {
                    preferredRefreshRate = 120f
                }
            }
        } catch (_: Exception) {
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            configureHighRefreshRate()
            if (isFullScreenEnabled) {
                applyFullScreenWindowState(true)
            }
        }
    }

    @OptIn(ExperimentalLayoutApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        configureHighRefreshRate()

        setContent {
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()

            LaunchedEffect(uiState.fullScreenMode) {
                applyFullScreenWindowState(uiState.fullScreenMode)
            }

            DnsPulseTheme(
                themeStyle = uiState.themeStyle,
                appearanceMode = uiState.appearanceMode,
                simpleMode = uiState.simpleMode,
                liquidGlassMode = uiState.liquidGlassMode,
                liquidGlassOptics = uiState.liquidGlassOptics
            ) {
                val isDarkTheme = LocalIsDarkTheme.current
                LaunchedEffect(isDarkTheme) {
                    val controller = WindowCompat.getInsetsController(window, window.decorView)
                    controller.isAppearanceLightStatusBars = !isDarkTheme
                    controller.isAppearanceLightNavigationBars = !isDarkTheme
                }
                val snackbarHostState = remember { SnackbarHostState() }
                var selectedTab by rememberSaveable { mutableIntStateOf(0) }
                var showLiquidGlassLab by rememberSaveable { mutableStateOf(false) }
                val saveableStateHolder = rememberSaveableStateHolder()
                val currentSimpleMode by rememberUpdatedState(uiState.simpleMode)
                val atmosphereBackdropState = rememberLiquidGlassBackdropState()
                val navBarBackdropState = rememberLiquidGlassBackdropState()
                val isLiveGlassActive = uiState.liquidGlassMode && !uiState.simpleMode && !showLiquidGlassLab

                LaunchedEffect(isLiveGlassActive) {
                    if (isLiveGlassActive) {
                        while (true) {
                            navBarBackdropState.notifyBackdropMoved()
                            kotlinx.coroutines.delay(33L)
                        }
                    }
                }

                val smoothNavEasing = remember { CubicBezierEasing(0.22f, 1.0f, 0.36f, 1.0f) }
                val smoothPagePosition by animateFloatAsState(
                    targetValue = selectedTab.toFloat(),
                    animationSpec = tween(
                        durationMillis = if (currentSimpleMode) 260 else 440,
                        easing = if (currentSimpleMode) FastOutSlowInEasing else smoothNavEasing
                    ),
                    label = "smooth_page_position"
                )

                val navigateToTab: (Int) -> Unit = remember {
                    { targetPage ->
                        if (targetPage != selectedTab) {
                            selectedTab = targetPage
                        }
                    }
                }

                // Pressing back from Analytics, Authenticator, or Settings smoothly returns to Shield
                BackHandler(enabled = selectedTab != 0 && !showLiquidGlassLab) {
                    navigateToTab(0)
                }
                BackHandler(enabled = showLiquidGlassLab) {
                    showLiquidGlassLab = false
                }

                val onRequestVpnStartStable: (Intent?) -> Unit = remember {
                    { prepareIntent -> startVpnWithPermissionCheck(prepareIntent) }
                }

                val triggerApkInstallFlow: (File) -> Unit = remember {
                    { apkFile ->
                        val liveUpdateState = viewModel.uiState.value.updateState
                        val activeRelease = (liveUpdateState as? UpdateDownloadState.ReadyToInstall)?.release
                            ?: (liveUpdateState as? UpdateDownloadState.SignatureMismatch)?.release
                        when (val check = UpdateManager.verifyApkForDirectUpdate(this@MainActivity, apkFile)) {
                            is UpdateManager.ApkCompatibilityResult.SignatureMismatch -> {
                                if (activeRelease != null) {
                                    viewModel.reportSignatureMismatch(apkFile, activeRelease, check)
                                } else {
                                    Toast.makeText(
                                        this@MainActivity,
                                        check.reason,
                                        Toast.LENGTH_LONG
                                    ).show()
                                }
                            }
                            is UpdateManager.ApkCompatibilityResult.Incompatible -> {
                                if (activeRelease != null) {
                                    viewModel.reportInstallIncompatibility(activeRelease, check.reason)
                                } else {
                                    Toast.makeText(
                                        this@MainActivity,
                                        check.reason,
                                        Toast.LENGTH_LONG
                                    ).show()
                                }
                            }
                            is UpdateManager.ApkCompatibilityResult.Compatible -> {
                                if (UpdateManager.canInstallPackages(this@MainActivity)) {
                                    val launched = UpdateManager.triggerApkInstall(this@MainActivity, apkFile)
                                    if (!launched) {
                                        Toast.makeText(
                                            this@MainActivity,
                                            "Unable to launch package installer.",
                                            Toast.LENGTH_LONG
                                        ).show()
                                    }
                                } else {
                                    pendingApkInstall = apkFile
                                    Toast.makeText(
                                        this@MainActivity,
                                        "Please allow \"Install unknown apps\" for Vortex Dns to update.",
                                        Toast.LENGTH_LONG
                                    ).show()
                                    try {
                                        @Suppress("DEPRECATION")
                                        startActivityForResult(
                                            UpdateManager.buildManageUnknownSourcesIntent(this@MainActivity),
                                            INSTALL_APPS_REQUEST_CODE
                                        )
                                    } catch (e: Exception) {
                                        Toast.makeText(
                                            this@MainActivity,
                                            "Unable to open install settings: ${e.localizedMessage}",
                                            Toast.LENGTH_LONG
                                        ).show()
                                    }
                                }
                            }
                        }
                    }
                }

                LaunchedEffect(uiState.userMessage) {
                    uiState.userMessage?.let { msg ->
                        snackbarHostState.showSnackbar(msg)
                        viewModel.clearUserMessage()
                    }
                }

                LaunchedEffect(uiState.updateState) {
                    val state = uiState.updateState
                    if (state is UpdateDownloadState.ReadyToInstall) {
                        triggerApkInstallFlow(state.apkFile)
                    }
                }

                val isDoTActive = uiState.privateDnsState.mode is PrivateDnsMode.Strict
                val isAdGuardDoT = isDoTActive &&
                    uiState.privateDnsState.hostname.equals("dns.adguard.com", ignoreCase = true)
                val isProtected = if (uiState.engineMode == DnsEngineMode.PRIVATE_DNS) {
                    isDoTActive
                } else {
                    uiState.isVpnActive
                }
                val onFallbackRequiredStable = remember {
                    { hostname: String ->
                        val intent = PrivateDnsController.copyToClipboardAndGetSettingsIntent(
                            this@MainActivity,
                            hostname
                        )
                        Toast.makeText(
                            this@MainActivity,
                            "Copied \"$hostname\"! Paste it under Private DNS provider.",
                            Toast.LENGTH_LONG
                        ).show()
                        try {
                            startActivity(intent)
                        } catch (_: Exception) {
                            startActivity(Intent(Settings.ACTION_SETTINGS))
                        }
                        Unit
                    }
                }
                val onLaunchWirelessSettingsStable = remember {
                    {
                        try {
                            startActivity(Intent(Settings.ACTION_WIRELESS_SETTINGS))
                        } catch (_: Exception) {
                            startActivity(Intent(Settings.ACTION_SETTINGS))
                        }
                        Unit
                    }
                }
                val onNavigateToShieldStable = remember(navigateToTab) {
                    { navigateToTab(0) }
                }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(DeepVoidBlack)
                ) {
                    val stableSafeInsets = WindowInsets.systemBarsIgnoringVisibility
                        .union(WindowInsets.displayCutout)
                        .union(WindowInsets.ime)
                    val stableNavInsets = WindowInsets.navigationBarsIgnoringVisibility

                    // Combined backdrop recorded for FloatingPulseNavBar (background + scrolling pages, never including the nav bar itself)
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .then(
                                if (isLiveGlassActive) Modifier.liquidGlassBackdrop(navBarBackdropState)
                                else Modifier
                            )
                    ) {
                        // Full-bleed living, breathing cyber atmosphere behind all pages (omitted in Simple Mode)
                        if (!uiState.simpleMode) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .then(
                                        if (isLiveGlassActive) Modifier.liquidGlassBackdrop(atmosphereBackdropState)
                                        else Modifier
                                    )
                            ) {
                                BreathingAtmosphere(
                                    isProtected = isProtected,
                                    isAdGuardShield = isAdGuardDoT,
                                    ambientGlowEnabled = uiState.ambientGlow,
                                    pageOffsetFractionProvider = { smoothPagePosition },
                                    backdropState = if (isLiveGlassActive) atmosphereBackdropState else null
                                )
                            }
                        }

                        // Keep UI titles, containers, and controls fixed in place even when system bars hide in Full Screen
                        CompositionLocalProvider(
                            LocalLiquidGlassBackdrop provides if (isLiveGlassActive) atmosphereBackdropState else null
                        ) {
                            Scaffold(
                                modifier = Modifier.fillMaxSize(),
                                containerColor = Color.Transparent,
                                contentWindowInsets = stableSafeInsets
                            ) { innerPadding ->
                                val originalLayoutDirection = LocalLayoutDirection.current
                                val bottomDockClearance = innerPadding.calculateBottomPadding() + 106.dp

                                CompositionLocalProvider(
                                    LocalLayoutDirection provides LayoutDirection.Ltr,
                                    LocalBottomDockClearance provides bottomDockClearance
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(
                                                top = innerPadding.calculateTopPadding(),
                                                start = innerPadding.calculateStartPadding(LayoutDirection.Ltr),
                                                end = innerPadding.calculateEndPadding(LayoutDirection.Ltr)
                                            )
                                    ) {
                                        // Hardware-accelerated directional cross-dissolve synchronized with floating dock glide
                                        AnimatedContent(
                                            targetState = selectedTab,
                                            transitionSpec = {
                                                val direction = if (targetState > initialState) 1 else -1
                                                val spec = if (currentSimpleMode) {
                                                    fadeIn(
                                                        animationSpec = tween(
                                                            durationMillis = 220,
                                                            delayMillis = 30,
                                                            easing = LinearOutSlowInEasing
                                                        )
                                                    ) togetherWith fadeOut(
                                                        animationSpec = tween(
                                                            durationMillis = 130,
                                                            easing = FastOutLinearInEasing
                                                        )
                                                    )
                                                } else {
                                                    val enter = fadeIn(
                                                        animationSpec = tween(
                                                            durationMillis = 340,
                                                            delayMillis = 45,
                                                            easing = LinearOutSlowInEasing
                                                        )
                                                    ) + slideInHorizontally(
                                                        animationSpec = tween(
                                                            durationMillis = 440,
                                                            easing = smoothNavEasing
                                                        )
                                                    ) { fullWidth -> direction * (fullWidth / 10) }

                                                    val exit = fadeOut(
                                                        animationSpec = tween(
                                                            durationMillis = 180,
                                                            easing = FastOutLinearInEasing
                                                        )
                                                    ) + slideOutHorizontally(
                                                        animationSpec = tween(
                                                            durationMillis = 240,
                                                            easing = FastOutLinearInEasing
                                                        )
                                                    ) { fullWidth -> -direction * (fullWidth / 14) }

                                                    enter togetherWith exit
                                                }
                                                spec using SizeTransform(clip = false)
                                            },
                                            modifier = Modifier
                                                .fillMaxSize()
                                                .clipToBounds(),
                                            label = "main_tab_navigation"
                                        ) { page ->
                                            val isCurrentTarget = selectedTab == page
                                            CompositionLocalProvider(
                                                LocalLayoutDirection provides originalLayoutDirection,
                                                LocalPageActive provides isCurrentTarget
                                            ) {
                                                Box(modifier = Modifier.fillMaxSize()) {
                                                    saveableStateHolder.SaveableStateProvider(key = page) {
                                                        when (page) {
                                                            0 -> HomeScreen(
                                                                uiState = uiState,
                                                                viewModel = viewModel,
                                                                onFallbackRequired = onFallbackRequiredStable,
                                                                onLaunchWirelessSettings = onLaunchWirelessSettingsStable,
                                                                onRequestVpnStart = onRequestVpnStartStable
                                                            )
                                                            1 -> AnalyticsScreen(
                                                                uiState = uiState,
                                                                viewModel = viewModel,
                                                                onNavigateToShield = onNavigateToShieldStable
                                                            )
                                                            2 -> AuthenticatorScreen(
                                                                uiState = uiState,
                                                                viewModel = viewModel
                                                            )
                                                            3 -> SettingsScreen(
                                                                uiState = uiState,
                                                                viewModel = viewModel,
                                                                onLaunchWirelessSettings = onLaunchWirelessSettingsStable,
                                                                onOpenLiquidGlassLab = { showLiquidGlassLab = true }
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // Floating Glass Slide Dock & SnackbarHost sit outside navBarBackdropState so they refract scrolling pages underneath cleanly
                    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .windowInsetsPadding(stableSafeInsets.only(WindowInsetsSides.Horizontal))
                        ) {
                            SnackbarHost(
                                hostState = snackbarHostState,
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .windowInsetsPadding(stableNavInsets)
                                    .padding(start = 12.dp, end = 12.dp, bottom = 98.dp)
                            )

                            FloatingPulseNavBar(
                                selectedTabProvider = { selectedTab },
                                continuousPagePositionProvider = { smoothPagePosition },
                                activeAccent = if (isProtected && isAdGuardDoT) EmeraldMint else ElectricCyan,
                                navBackdropState = if (isLiveGlassActive) navBarBackdropState else null,
                                onSelectPage = navigateToTab,
                                modifier = Modifier
                                    .align(Alignment.BottomCenter)
                                    .windowInsetsPadding(stableNavInsets)
                                    .padding(horizontal = 10.dp, vertical = 14.dp)
                            )
                        }
                    }

                    AnimatedVisibility(
                        visible = showLiquidGlassLab,
                        enter = fadeIn(tween(220)) + slideInVertically(tween(240)) { it / 14 },
                        exit = fadeOut(tween(180)) + slideOutVertically(tween(200)) { it / 14 }
                    ) {
                        LiquidGlassLabScreen(
                            onBack = { showLiquidGlassLab = false },
                            optics = uiState.liquidGlassOptics,
                            onOpticsChange = { viewModel.setLiquidGlassOptics(it) },
                            isGlassModeEnabled = uiState.liquidGlassMode && !uiState.simpleMode,
                            onToggleGlassMode = { viewModel.setLiquidGlassMode(it) }
                        )
                    }

                    if (uiState.showUpdateDialog && uiState.updateState != UpdateDownloadState.Idle) {
                        UpdateDialog(
                            updateState = uiState.updateState,
                            onStartDownload = { release -> viewModel.startApkDownload(release) },
                            onInstallApk = triggerApkInstallFlow,
                            onExportAndUninstall = { apkFile, release ->
                                viewModel.exportApkAndUninstall(this@MainActivity, apkFile, release)
                            },
                            onOpenBrowserDownload = { release ->
                                viewModel.openUpdateInBrowser(this@MainActivity, release.apkDownloadUrl)
                            },
                            onRetryCheck = { viewModel.checkForUpdates(isManual = true) },
                            onDismiss = { viewModel.dismissUpdateDialog() }
                        )
                    }
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        viewModel.checkForUpdatesOnAppEnter()
    }

    override fun onResume() {
        super.onResume()
        configureHighRefreshRate()
        viewModel.refreshSystemPrivateDnsState()
        viewModel.refreshAuthenticatorEnvironment()
    }
}

@Composable
private fun FloatingPulseNavBar(
    selectedTabProvider: () -> Int,
    continuousPagePositionProvider: () -> Float,
    activeAccent: Color,
    navBackdropState: LiquidGlassBackdropState? = null,
    onSelectPage: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val tabs = remember {
        listOf(
            NavTabSpec(0, R.string.nav_shield, Icons.Filled.Home, Icons.Outlined.Home, "nav_item_home"),
            NavTabSpec(1, R.string.nav_analytics, Icons.Filled.Analytics, Icons.Outlined.Analytics, "nav_item_analytics"),
            NavTabSpec(2, R.string.nav_authenticator, Icons.Filled.Fingerprint, Icons.Outlined.Fingerprint, "nav_item_authenticator"),
            NavTabSpec(3, R.string.nav_settings, Icons.Filled.Settings, Icons.Outlined.Settings, "nav_item_settings")
        )
    }

    val currentPage by remember { derivedStateOf(selectedTabProvider) }
    val themeStyle = LocalAppThemeStyle.current
    val simpleMode = LocalSimpleMode.current
    val liquidGlassMode = LocalLiquidGlassMode.current
    val labOptics = LocalLiquidGlassOptics.current
    val isDarkTheme = LocalIsDarkTheme.current

    val resolvedAccent = when {
        liquidGlassMode && !simpleMode -> labOptics.accentColor
        !simpleMode && themeStyle == AppThemeStyle.HOLOGRAPHIC_LIQUID_GLASS && activeAccent == ElectricCyan -> HoloViolet
        else -> activeAccent
    }
    val animatedAccent = if (simpleMode) {
        resolvedAccent
    } else {
        val animated by animateColorAsState(
            targetValue = resolvedAccent,
            animationSpec = tween(400),
            label = "nav_accent"
        )
        animated
    }

    val innerCornerDp = if (liquidGlassMode && !simpleMode) {
        (labOptics.cornerRadiusDp - 5f).coerceAtLeast(6f).dp
    } else {
        23.dp
    }

    val navBarInnerContent: @Composable () -> Unit = {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(5.dp)
                .clip(RoundedCornerShape(innerCornerDp))
        ) {
            val tabWidth = maxWidth / tabs.size
            val slotWidthPx = constraints.maxWidth.toFloat() / tabs.size
            val maxIndex = (tabs.size - 1).toFloat()

            // Real-time GPU-translated sliding indicator capsule (0 layout passes, 0 recompositions)
            Box(
                modifier = Modifier
                    .width(tabWidth)
                    .fillMaxHeight()
                    .graphicsLayer {
                        translationX = slotWidthPx * continuousPagePositionProvider().coerceIn(0f, maxIndex)
                    }
                    .clip(RoundedCornerShape(innerCornerDp))
                    .background(
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                animatedAccent.copy(alpha = if (simpleMode) 0.16f else 0.24f),
                                animatedAccent.copy(alpha = if (simpleMode) 0.08f else 0.09f)
                            )
                        )
                    )
                    .border(
                        width = 1.dp,
                        color = animatedAccent.copy(alpha = 0.45f),
                        shape = RoundedCornerShape(innerCornerDp)
                    )
            )

            val tabNavEasing = remember { CubicBezierEasing(0.22f, 1.0f, 0.36f, 1.0f) }
            val tabShape = remember(innerCornerDp) { RoundedCornerShape(innerCornerDp) }
            Row(
                modifier = Modifier.fillMaxSize(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                tabs.forEach { tab ->
                    val isSelected = currentPage == tab.index
                    val interactionSource = remember(tab.index) { MutableInteractionSource() }
                    val onTabClick = remember(tab.index, onSelectPage) {
                        { onSelectPage(tab.index) }
                    }
                    val iconScaleState = if (simpleMode) {
                        remember { androidx.compose.runtime.mutableFloatStateOf(1f) }
                    } else {
                        animateFloatAsState(
                            targetValue = if (isSelected) 1.12f else 1f,
                            animationSpec = tween(
                                durationMillis = 360,
                                easing = tabNavEasing
                            ),
                            label = "tab_icon_scale_${tab.index}"
                        )
                    }
                    val iconTint = if (simpleMode) {
                        if (isSelected) animatedAccent else TextSecondary
                    } else {
                        val animatedTint by animateColorAsState(
                            targetValue = if (isSelected) animatedAccent else TextSecondary,
                            animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing),
                            label = "tab_tint_${tab.index}"
                        )
                        animatedTint
                    }
                    val labelColor = if (simpleMode) {
                        if (isSelected) TextPrimary else TextSecondary
                    } else {
                        val animatedLabel by animateColorAsState(
                            targetValue = if (isSelected) TextPrimary else TextSecondary,
                            animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing),
                            label = "tab_label_${tab.index}"
                        )
                        animatedLabel
                    }

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .clip(tabShape)
                            .clickable(
                                interactionSource = interactionSource,
                                indication = ripple(bounded = true, color = animatedAccent),
                                onClick = onTabClick
                            )
                            .testTag(tab.testTag),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        val tabLabel = stringResource(tab.labelRes)
                        Icon(
                            imageVector = if (isSelected) tab.selectedIcon else tab.unselectedIcon,
                            contentDescription = tabLabel,
                            tint = iconTint,
                            modifier = Modifier
                                .size(21.dp)
                                .graphicsLayer {
                                    val s = iconScaleState.value
                                    scaleX = s
                                    scaleY = s
                                }
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = tabLabel,
                            color = labelColor,
                            fontSize = 9.sp,
                            letterSpacing = (-0.2).sp,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                        )
                    }
                }
            }
        }
    }

    if (liquidGlassMode && !simpleMode) {
        LiquidGlassSurface(
            modifier = modifier
                .fillMaxWidth()
                .widthIn(max = 540.dp)
                .height(66.dp)
                .testTag("main_bottom_nav"),
            optics = labOptics,
            backdropState = navBackdropState,
            enableLiveBackdrop = navBackdropState != null,
            isDarkSurface = isDarkTheme
        ) {
            navBarInnerContent()
        }
    } else {
        GlassCard(
            modifier = modifier
                .fillMaxWidth()
                .widthIn(max = 540.dp)
                .height(66.dp)
                .testTag("main_bottom_nav"),
            cornerRadius = 28.dp,
            borderColor = animatedAccent.copy(alpha = 0.48f),
            backgroundColor = if (!simpleMode && themeStyle == AppThemeStyle.NEUMORPHISM) {
                NeuBaseDark
            } else {
                DarkSurfaceElevated
            },
            breathingGlow = false
        ) {
            navBarInnerContent()
        }
    }
}
