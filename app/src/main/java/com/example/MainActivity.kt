package com.example

import android.content.res.Configuration
import android.os.Bundle
import android.view.KeyEvent
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import android.view.WindowManager
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Button
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import com.example.core.data.PreferencesRepository
import com.example.core.security.NexAppLock
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.core.ai.configureAppCheck
import com.example.feature.ai.AiScreen
import com.example.feature.camera.CameraScreen
import com.example.feature.gallery.GalleryScreen
import com.example.feature.modes.ModesScreen
import com.example.feature.settings.SettingsScreen
import com.example.feature.studio.NexCamViewModel
import com.example.feature.studio.StudioScreen
import com.example.ui.theme.LocalLocalizedContext
import com.example.ui.theme.NexCamTheme
import com.example.ui.theme.NexGlassNavBar
import com.example.ui.theme.NexNavItem
import com.example.ui.theme.nexString
import java.util.Locale

private object NexRoutes {
    const val CAMERA = "camera"
    const val MODES = "modes"
    const val STUDIO = "studio"
    const val GALLERY = "gallery"
    const val AI = "ai"
    const val SETTINGS = "settings"
}

private data class NavDestinationItem(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

private enum class LockState { CHECKING, LOCKED, OPEN }

/** How long the app may stay in the background before the lock asks again. */
private const val LOCK_GRACE_MS = 15_000L

class MainActivity : FragmentActivity() {
    private var volumeShutterHandler: (() -> Unit)? = null
    private val lockState = mutableStateOf(LockState.CHECKING)
    private var appLockEnabled = false
    private var promptShowing = false
    private var stoppedAtMs = 0L

    private fun applySecureFlag(enabled: Boolean) {
        if (enabled) window.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE)
        else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
    }

    private fun promptUnlock() {
        if (promptShowing) return
        if (!NexAppLock.canAuthenticate(this)) {
            // No fingerprint / face / screen lock any more: never lock the user out of their own photos.
            lockState.value = LockState.OPEN
            return
        }
        promptShowing = true
        NexAppLock.authenticate(
            activity = this,
            title = "Unlock NexCam",
            onSuccess = { promptShowing = false; lockState.value = LockState.OPEN },
            onFailure = { promptShowing = false; lockState.value = LockState.LOCKED }
        )
    }

    override fun onStop() {
        super.onStop()
        if (appLockEnabled && lockState.value == LockState.OPEN) stoppedAtMs = System.currentTimeMillis()
    }

    override fun onStart() {
        super.onStart()
        if (appLockEnabled && stoppedAtMs > 0L && lockState.value == LockState.OPEN &&
            System.currentTimeMillis() - stoppedAtMs > LOCK_GRACE_MS
        ) {
            lockState.value = LockState.LOCKED
            promptUnlock()
        }
        stoppedAtMs = 0L
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Decide the first lock state before showing any content.
        lifecycleScope.launch {
            val p = runCatching { PreferencesRepository(applicationContext).preferences.first() }.getOrNull()
            appLockEnabled = p?.appLockEnabled == true
            applySecureFlag(p?.screenshotProtection == true)
            if (appLockEnabled) {
                lockState.value = LockState.LOCKED
                promptUnlock()
            } else {
                lockState.value = LockState.OPEN
            }
        }

        // STEP 1: Mandatory Firebase App Check wiring before any UI or ViewModel
        configureAppCheck(this, intent)

        enableEdgeToEdge()
        setContent {
            val vm: NexCamViewModel = viewModel()
            val prefs by vm.userPreferences.collectAsStateWithLifecycle()
            val capReport by vm.capabilityManager.report.collectAsStateWithLifecycle()
            val lock by lockState

            LaunchedEffect(prefs.screenshotProtection) { applySecureFlag(prefs.screenshotProtection) }
            LaunchedEffect(prefs.appLockEnabled) { appLockEnabled = prefs.appLockEnabled }

            Box(modifier = Modifier.fillMaxSize()) {
                NexCamAppRoot(
                    viewModel = vm,
                    languageCode = prefs.appLanguageCode,
                    darkSecondary = prefs.darkThemeForSecondaryScreens,
                    reducedEffects = prefs.reducedEffectsMode || capReport.isThermalThrottled || capReport.isLowRamDevice,
                    onRegisterVolumeShutter = { handler -> volumeShutterHandler = handler }
                )
                if (lock != LockState.OPEN) {
                    Box(
                        modifier = Modifier.fillMaxSize().background(Color.Black).testTag("app_lock_overlay"),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Icon(Icons.Filled.Lock, contentDescription = null, tint = Color.White)
                            Text("NexCam", color = Color.White, style = MaterialTheme.typography.titleLarge)
                            if (lock == LockState.LOCKED) {
                                Text("Locked", color = Color.White.copy(alpha = 0.7f))
                                Button(onClick = { promptUnlock() }) { Text("Unlock") }
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        val handler = volumeShutterHandler
        if (handler != null && (keyCode == KeyEvent.KEYCODE_VOLUME_DOWN || keyCode == KeyEvent.KEYCODE_VOLUME_UP ||
                keyCode == KeyEvent.KEYCODE_CAMERA || keyCode == KeyEvent.KEYCODE_HEADSETHOOK)) {
            // Holding the key repeats onKeyDown; only the first press may trigger the shutter.
            if ((event?.repeatCount ?: 0) == 0) handler.invoke()
            return true
        }
        return super.onKeyDown(keyCode, event)
    }
}

@Composable
fun NexCamAppRoot(
    viewModel: NexCamViewModel,
    languageCode: String,
    darkSecondary: Boolean,
    reducedEffects: Boolean,
    onRegisterVolumeShutter: ((() -> Unit)?) -> Unit = {}
) {
    val baseContext = LocalContext.current
    val baseConfig = LocalConfiguration.current
    val localizedContext = remember(languageCode, baseContext, baseConfig) {
        runCatching {
            val safeLang = if (languageCode == "bn") "bn" else "en"
            val locale = Locale.forLanguageTag(safeLang)
            val config = Configuration(baseConfig).apply { setLocale(locale) }
            baseContext.createConfigurationContext(config)
        }.getOrDefault(baseContext)
    }

    CompositionLocalProvider(LocalLocalizedContext provides localizedContext) {
        val navController = rememberNavController()
        val backStack by navController.currentBackStackEntryAsState()
        val currentRoute = backStack?.destination?.route ?: NexRoutes.CAMERA
        val useDark = currentRoute == NexRoutes.CAMERA || darkSecondary
        val isWideScreen = baseConfig.screenWidthDp >= 640

        val shutterAction: (() -> Unit)? = if (currentRoute == NexRoutes.CAMERA) {
            { viewModel.cameraController.triggerShutter { uri, _ -> viewModel.onMediaCaptured(uri) } }
        } else {
            null
        }
        SideEffect { onRegisterVolumeShutter(shutterAction) }

        val destinations = remember {
            listOf(
                NavDestinationItem(NexRoutes.CAMERA, R.string.nav_camera, Icons.Filled.CameraAlt, Icons.Outlined.CameraAlt),
                NavDestinationItem(NexRoutes.MODES, R.string.nav_modes, Icons.Filled.GridView, Icons.Outlined.GridView),
                NavDestinationItem(NexRoutes.STUDIO, R.string.nav_studio, Icons.Filled.Tune, Icons.Outlined.Tune),
                NavDestinationItem(NexRoutes.GALLERY, R.string.nav_gallery, Icons.Filled.PhotoLibrary, Icons.Outlined.PhotoLibrary),
                NavDestinationItem(NexRoutes.AI, R.string.nav_ai, Icons.Filled.AutoAwesome, Icons.Outlined.AutoAwesome),
                NavDestinationItem(NexRoutes.SETTINGS, R.string.nav_settings, Icons.Filled.Settings, Icons.Outlined.Settings)
            )
        }

        fun navigateTo(route: String) {
            navController.navigate(route) {
                popUpTo(NexRoutes.CAMERA) { saveState = true }
                launchSingleTop = true
                restoreState = true
            }
        }

        NexCamTheme(darkTheme = useDark, reducedEffects = reducedEffects) {
            Scaffold(
                contentWindowInsets = WindowInsets.navigationBars,
                bottomBar = {
                    if (!isWideScreen) {
                        val navItems = destinations.map { d ->
                            NexNavItem(d.route, nexString(d.labelRes), d.selectedIcon, d.unselectedIcon)
                        }
                        NexGlassNavBar(
                            items = navItems,
                            selectedRoute = currentRoute,
                            onSelect = { navigateTo(it) },
                            modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 6.dp)
                        )
                    }
                }
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    if (isWideScreen) {
                        NavigationRail(containerColor = MaterialTheme.colorScheme.surface) {
                            destinations.forEach { dest ->
                                val selected = currentRoute == dest.route
                                val label = nexString(dest.labelRes)
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { navigateTo(dest.route) },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                            contentDescription = label
                                        )
                                    },
                                    label = { Text(label, maxLines = 1) }
                                )
                            }
                        }
                    }

                    Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                        NavHost(
                            navController = navController,
                            startDestination = NexRoutes.CAMERA,
                            // The stock 700ms cross-fade makes tab switches feel sluggish.
                            enterTransition = { fadeIn(tween(180)) },
                            exitTransition = { fadeOut(tween(120)) },
                            popEnterTransition = { fadeIn(tween(180)) },
                            popExitTransition = { fadeOut(tween(120)) }
                        ) {
                            composable(NexRoutes.CAMERA) {
                                CameraScreen(
                                    viewModel = viewModel,
                                    onOpenModes = { navigateTo(NexRoutes.MODES) },
                                    onOpenGallery = { navigateTo(NexRoutes.GALLERY) },
                                    onOpenAiAssistant = { navigateTo(NexRoutes.AI) }
                                )
                            }
                            composable(NexRoutes.MODES) {
                                ModesScreen(
                                    viewModel = viewModel,
                                    onModeActivated = { navigateTo(NexRoutes.CAMERA) }
                                )
                            }
                            composable(NexRoutes.STUDIO) {
                                StudioScreen(viewModel = viewModel)
                            }
                            composable(NexRoutes.GALLERY) {
                                GalleryScreen(
                                    viewModel = viewModel,
                                    onEditPhotoInStudio = { uri ->
                                        viewModel.openPhotoInStudio(uri)
                                        navigateTo(NexRoutes.STUDIO)
                                    },
                                    onEditVideoInStudio = { uri ->
                                        viewModel.openVideoInStudio(uri)
                                        navigateTo(NexRoutes.STUDIO)
                                    },
                                    onOpenInAi = { uri ->
                                        viewModel.selectPhotoForAi(uri)
                                        navigateTo(NexRoutes.AI)
                                    }
                                )
                            }
                            composable(NexRoutes.AI) {
                                AiScreen(
                                    viewModel = viewModel,
                                    onApplySuggestedModeAndOpenCamera = { navigateTo(NexRoutes.CAMERA) }
                                )
                            }
                            composable(NexRoutes.SETTINGS) {
                                SettingsScreen(
                                    viewModel = viewModel,
                                    onLanguageChanged = { /* state flow updates localizedContext automatically */ }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
