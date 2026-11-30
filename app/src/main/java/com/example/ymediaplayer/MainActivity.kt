package com.example.ymediaplayer

import androidx.lifecycle.compose.currentStateAsState
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.launch
import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.ui.NavDisplay
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.runtime.CompositionLocalProvider
import com.example.ymediaplayer.player.VideoPlaybackManager
import com.example.ymediaplayer.theme.LocalThemeController
import com.example.ymediaplayer.theme.ThemeMode
import com.example.ymediaplayer.theme.YMediaPlayerTheme
import com.example.ymediaplayer.theme.rememberThemeController
import com.example.ymediaplayer.ui.FolderDetailScreen
import com.example.ymediaplayer.ui.FolderListScreen
import com.example.ymediaplayer.ui.InAppMiniPlayer
import com.example.ymediaplayer.ui.LocalObservedRefreshRate
import com.example.ymediaplayer.ui.VideoPlayerScreen
import com.example.ymediaplayer.ui.SettingsScreen
import com.example.ymediaplayer.ui.rememberAdaptiveLayout
import com.example.ymediaplayer.ui.smoothFrameRate
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import java.net.URLDecoder
import java.net.URLEncoder

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PermMedia
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.zIndex
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ymediaplayer.theme.LocalAppColors

class MainActivity : ComponentActivity() {

    companion object {
        const val EXTRA_OPEN_VIDEO_URL = "EXTRA_OPEN_VIDEO_URL"
        val openMusicTrigger = mutableStateOf(false)
        val openSettingsTrigger = mutableStateOf(false)
        val openVideoUrl = mutableStateOf<String?>(null)
        val openCinemaDeepLink = mutableStateOf<Pair<String, Int>?>(null)
        var onUserLeaveHintListener: (() -> Unit)? = null
    }

    private var videoPermissionGranted by mutableStateOf(false)
    private var audioPermissionGranted by mutableStateOf(false)
    private var hasPromptedPermissions by mutableStateOf(false)

    private val requiredPermissions: Array<String>
        get() = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            arrayOf(
                Manifest.permission.READ_MEDIA_VIDEO,
                Manifest.permission.READ_MEDIA_AUDIO,
                *if (Build.VERSION.SDK_INT >= 34) arrayOf(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED) else emptyArray(),
                Manifest.permission.POST_NOTIFICATIONS
            )
        } else {
            arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
        }

    private val permissionResultLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { _ ->
        updatePermissionState()
    }

    private fun updatePermissionState() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            videoPermissionGranted = ContextCompat.checkSelfPermission(
                this, Manifest.permission.READ_MEDIA_VIDEO
            ) == PackageManager.PERMISSION_GRANTED || (Build.VERSION.SDK_INT >= 34 &&
                ContextCompat.checkSelfPermission(this, Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED) == PackageManager.PERMISSION_GRANTED)
            audioPermissionGranted = ContextCompat.checkSelfPermission(
                this, Manifest.permission.READ_MEDIA_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            val storageGranted = ContextCompat.checkSelfPermission(
                this, Manifest.permission.READ_EXTERNAL_STORAGE
            ) == PackageManager.PERMISSION_GRANTED
            videoPermissionGranted = storageGranted
            audioPermissionGranted = storageGranted
        }
    }

    private fun requestPermissions() {
        hasPromptedPermissions = true
        permissionResultLauncher.launch(requiredPermissions)
    }

    private fun openAppSettings() {
        val intent = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts("package", packageName, null)
        )
        startActivity(intent)
    }

    override fun onResume() {
        super.onResume()
        updatePermissionState()
        lifecycleScope.launch { com.example.ymediaplayer.update.UpdateManager.resumePendingInstall(this@MainActivity) }
        // Ensure app screens follow the phone's native brightness & persisted orientation setting
        val lp = window.attributes
        if (lp.screenBrightness != WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE) {
            lp.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
            window.attributes = lp
        }
        val targetOrientation = com.example.ymediaplayer.ui.VideoOrientationPolicy.resolveAppScreenOrientation(
            com.example.ymediaplayer.data.AppPreferences(this).isAppLandscapeOrientationEnabled()
        )
        if (requestedOrientation != targetOrientation) {
            requestedOrientation = targetOrientation
        }
    }

    override fun onKeyDown(keyCode: Int, event: android.view.KeyEvent?): Boolean {
        if (keyCode == android.view.KeyEvent.KEYCODE_VOLUME_UP &&
            com.example.ymediaplayer.player.AudioOutputController.isActivelyUsingEarphones(this)
        ) {
            val am = getSystemService(android.content.Context.AUDIO_SERVICE) as? android.media.AudioManager
            if (am != null) {
                val maxVol = am.getStreamMaxVolume(android.media.AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                val curVol = am.getStreamVolume(android.media.AudioManager.STREAM_MUSIC)
                val curRatio = (curVol.toFloat() / maxVol.toFloat()).coerceIn(0f, 1f)
                if (curRatio > com.example.ymediaplayer.player.EarphoneVolumeGuard.SAFE_RATIO + 0.01f) {
                    com.example.ymediaplayer.player.EarphoneVolumeGuard.markAlreadyAboveSafe()
                }
                val nextRatio = ((curVol + 1).toFloat() / maxVol.toFloat()).coerceIn(0f, 1f)
                val decision = com.example.ymediaplayer.player.EarphoneVolumeGuard.evaluateVolumeChange(
                    requestedRatio = nextRatio,
                    earphonesActive = true,
                    isContinuousDrag = false
                )
                if (decision.triggeredWarning) {
                    val safeStep = kotlin.math.round(decision.allowedRatio * maxVol).toInt().coerceIn(0, maxVol)
                    am.setStreamVolume(android.media.AudioManager.STREAM_MUSIC, safeStep, android.media.AudioManager.FLAG_SHOW_UI)
                    com.example.ymediaplayer.player.AudioOutputController.triggerHighVolumeWarning()
                    return true
                }
            }
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        onUserLeaveHintListener?.invoke()
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleCinemaDeepLink(intent)
        if (intent.getBooleanExtra(com.example.ymediaplayer.service.MusicService.EXTRA_OPEN_MUSIC_PLAYER, false)) {
            openMusicTrigger.value = true
        }
        if (intent.getBooleanExtra("OPEN_SETTINGS", false)) {
            openSettingsTrigger.value = true
        }
        if (intent.getBooleanExtra("open_update_dialog", false)) {
            com.example.ymediaplayer.update.UpdateManager.openUpdateDialog()
        }
        val videoUrlExtra = intent.getStringExtra(EXTRA_OPEN_VIDEO_URL)
        if (!videoUrlExtra.isNullOrEmpty()) {
            openVideoUrl.value = videoUrlExtra
        }
    }

    private fun handleCinemaDeepLink(intent: android.content.Intent?) {
        val uri = intent?.data ?: return
        val scheme = uri.scheme?.lowercase()
        val host = uri.host?.lowercase()
        val path = uri.path ?: ""
        if ((scheme == "https" || scheme == "http") && (host == "www.themoviedb.org" || host == "themoviedb.org")) {
            val segments = path.trim('/').split('/')
            if (segments.size >= 2) {
                val type = if (segments[0].equals("tv", ignoreCase = true)) "tv" else "movie"
                val id = segments[1].substringBefore('-').toIntOrNull()
                if (id != null) {
                    openCinemaDeepLink.value = Pair(type, id)
                }
            }
        } else if (scheme == "ymedia" && host == "cinema") {
            val type = uri.getQueryParameter("type") ?: "movie"
            val id = uri.getQueryParameter("id")?.toIntOrNull()
            if (id != null) {
                openCinemaDeepLink.value = Pair(type, id)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (savedInstanceState == null) {
            com.example.ymediaplayer.ui.HomeVideoScrollMemory.reset()
        }
        handleCinemaDeepLink(intent)
        
        if (intent?.getBooleanExtra(com.example.ymediaplayer.service.MusicService.EXTRA_OPEN_MUSIC_PLAYER, false) == true) {
            openMusicTrigger.value = true
        }
        if (intent?.getBooleanExtra("OPEN_SETTINGS", false) == true) {
            openSettingsTrigger.value = true
        }
        if (intent?.getBooleanExtra("open_update_dialog", false) == true) {
            com.example.ymediaplayer.update.UpdateManager.openUpdateDialog()
        }
        val videoUrlExtra = intent?.getStringExtra(EXTRA_OPEN_VIDEO_URL)
        if (!videoUrlExtra.isNullOrEmpty()) {
            openVideoUrl.value = videoUrlExtra
        }

        // Playback screens manage KEEP_SCREEN_ON only while it is useful.
        val initialLp = window.attributes
        initialLp.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
        window.attributes = initialLp
        enableEdgeToEdge()
        requestedOrientation = com.example.ymediaplayer.ui.VideoOrientationPolicy.resolveAppScreenOrientation(
            com.example.ymediaplayer.data.AppPreferences(this).isAppLandscapeOrientationEnabled()
        )

        updatePermissionState()

        val hasDirectLaunchTarget =
            openMusicTrigger.value ||
            !openVideoUrl.value.isNullOrEmpty() ||
            openSettingsTrigger.value ||
            openCinemaDeepLink.value != null
        com.example.ymediaplayer.ui.AppLaunchCoordinator.beginLaunch(
            isConfigRecreated = savedInstanceState != null,
            hasDirectLaunchTarget = hasDirectLaunchTarget
        )

        setContent {
            AppRoot {
                if (videoPermissionGranted || audioPermissionGranted) {
                    MainApp(
                        hasVideoPermission = videoPermissionGranted,
                        hasAudioPermission = audioPermissionGranted,
                        onRequestPermissions = { requestPermissions() }
                    )
                } else {
                    LaunchedEffect(Unit) {
                        com.example.ymediaplayer.ui.AppLaunchCoordinator.markHomeContentReady()
                    }
                    if (!hasPromptedPermissions) {
                        LaunchedEffect(Unit) {
                            requestPermissions()
                        }
                    }
                    PermissionFallbackScreen(
                        onRequestPermissions = { requestPermissions() },
                        onOpenSettings = { openAppSettings() }
                    )
                }
            }
        }
    }
}

/**
 * Provides the persisted [ThemeController] and applies [YMediaPlayerTheme] with the
 * currently selected mode, so the whole app reacts to the light/dark switch.
 */
@Composable
fun AppRoot(
    observeRefreshRate: Boolean = true,
    content: @Composable () -> Unit
) {
    val themeController = rememberThemeController()
    val observedRefreshRate = if (observeRefreshRate) {
        com.example.ymediaplayer.ui.rememberObservedUiRefreshRate()
    } else {
        60f
    }
    CompositionLocalProvider(
        LocalThemeController provides themeController,
        com.example.ymediaplayer.ui.LocalObservedRefreshRate provides observedRefreshRate
    ) {
        YMediaPlayerTheme(
            themeMode = themeController.mode,
            colorTheme = themeController.colorTheme
        ) {
            val appColors = com.example.ymediaplayer.theme.LocalAppColors.current
            val highVolNonce by com.example.ymediaplayer.player.AudioOutputController.highVolumeWarningNonce
            var showHighVolumeBanner by remember { mutableStateOf(false) }
            LaunchedEffect(highVolNonce) {
                if (highVolNonce > 0L) {
                    showHighVolumeBanner = true
                    kotlinx.coroutines.delay(2600L)
                    showHighVolumeBanner = false
                    com.example.ymediaplayer.player.AudioOutputController.clearHighVolumeWarning()
                } else {
                    showHighVolumeBanner = false
                }
            }
            Box(modifier = Modifier.fillMaxSize()) {
                content()
                com.example.ymediaplayer.ui.AppLaunchSplashOverlay()
                com.example.ymediaplayer.ui.AppHeartBurstOverlay()
                AnimatedVisibility(
                    visible = showHighVolumeBanner,
                    enter = slideInVertically(initialOffsetY = { -it }) + fadeIn(tween(180)),
                    exit = slideOutVertically(targetOffsetY = { -it }) + fadeOut(tween(180)),
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .statusBarsPadding()
                        .padding(top = 56.dp, start = 20.dp, end = 20.dp)
                        .zIndex(9999f)
                ) {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = appColors.cardBg,
                        border = BorderStroke(1.2.dp, appColors.accentBlue.copy(alpha = 0.72f)),
                        shadowElevation = 14.dp
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.VolumeUp,
                                contentDescription = null,
                                tint = appColors.accentBlue,
                                modifier = Modifier.size(21.dp)
                            )
                            Spacer(Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = "High Volume (60%)",
                                    color = appColors.textPrimary,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = "Paused at 60% for earphone safety · Press Vol+ again to go higher",
                                    color = appColors.textSecondary,
                                    fontSize = 11.5.sp,
                                    lineHeight = 15.sp
                                )
                            }
                        }
                    }
                }
            }
            val lifecycleState by androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle.currentStateAsState()
            val update = com.example.ymediaplayer.update.UpdateManager.availableUpdate.value
            if (lifecycleState == androidx.lifecycle.Lifecycle.State.RESUMED && update != null &&
                com.example.ymediaplayer.update.UpdateManager.showUpdateDialog.value) {
                val context = androidx.compose.ui.platform.LocalContext.current
                com.example.ymediaplayer.ui.UpdateDialog(update,
                    onDismiss = { com.example.ymediaplayer.update.UpdateManager.dismissUpdate(context) })
            }
        }
    }
}

@Composable
fun MainApp(
    hasVideoPermission: Boolean,
    hasAudioPermission: Boolean,
    onRequestPermissions: () -> Unit
) {
    val backStack = rememberNavBackStack(FolderList)
    val context = androidx.compose.ui.platform.LocalContext.current
    val window = (context as? ComponentActivity)?.window
    val insetsController = window?.let { WindowCompat.getInsetsController(it, it.decorView) }
    val appColors = com.example.ymediaplayer.theme.LocalAppColors.current
    val appPreferences = remember { com.example.ymediaplayer.data.AppPreferences(context) }
    val landscapePrefRevision = appPreferences.lastProgressUpdate.longValue
    val allowAppLandscape = remember(landscapePrefRevision) {
        appPreferences.isAppLandscapeOrientationEnabled()
    }
    LaunchedEffect(allowAppLandscape) {
        (context as? ComponentActivity)?.requestedOrientation =
            com.example.ymediaplayer.ui.VideoOrientationPolicy.resolveAppScreenOrientation(allowAppLandscape)
    }
    val lifecycleState by androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    var showOnlineMusicUpdateBanner by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        val shouldShow = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            val lastSeen = appPreferences.getLastSeenAppVersionCode()
            val show = if (lastSeen >= BuildConfig.VERSION_CODE) {
                false
            } else {
                val prefs = context.getSharedPreferences("ymedia_prefs", android.content.Context.MODE_PRIVATE)
                val hasExistingUserPrefs = prefs.all.keys.any { it != "last_seen_app_version_code" }
                val pkgInfo = runCatching { context.packageManager.getPackageInfo(context.packageName, 0) }.getOrNull()
                val firstInstallMs = pkgInfo?.firstInstallTime ?: 0L
                val lastUpdateMs = pkgInfo?.lastUpdateTime ?: 0L
                shouldShowOnlineMusicPostUpdateBanner(
                    lastSeenVersionCode = lastSeen,
                    currentVersionCode = BuildConfig.VERSION_CODE,
                    firstInstallTimeMs = firstInstallMs,
                    lastUpdateTimeMs = lastUpdateMs,
                    hasExistingUserPrefs = hasExistingUserPrefs
                )
            }
            if (lastSeen != BuildConfig.VERSION_CODE) {
                appPreferences.setLastSeenAppVersionCode(BuildConfig.VERSION_CODE)
            }
            show
        }
        if (shouldShow) {
            showOnlineMusicUpdateBanner = true
            kotlinx.coroutines.delay(9500L)
            showOnlineMusicUpdateBanner = false
        }
    }

    LaunchedEffect(lifecycleState) {
        if (lifecycleState == androidx.lifecycle.Lifecycle.State.RESUMED) {
            kotlinx.coroutines.delay(1500L)
            com.example.ymediaplayer.update.UpdateManager.checkForUpdates(context, appPreferences, isManual = false)
        }
    }

    LaunchedEffect(MainActivity.openMusicTrigger.value) {
        if (MainActivity.openMusicTrigger.value) {
            while (backStack.size > 1) {
                backStack.removeLastOrNull()
            }
        }
    }

    LaunchedEffect(MainActivity.openVideoUrl.value) {
        val target = MainActivity.openVideoUrl.value
        if (!target.isNullOrEmpty()) {
            com.example.ymediaplayer.service.MusicService.pauseMusic()
            com.example.ymediaplayer.ui.VideoPlayerActivity.finishPipIfActive()
            com.example.ymediaplayer.player.VideoPlaybackManager.releasePlayer()
            com.example.ymediaplayer.data.VideoRepository.getCachedVideoDimensions(target)?.let { (w, h) ->
                VideoPlaybackManager.setInitialDimensions(w, h)
            }
            val intent = Intent(context, com.example.ymediaplayer.ui.VideoPlayerActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or Intent.FLAG_ACTIVITY_SINGLE_TOP
                putExtra(com.example.ymediaplayer.ui.VideoPlayerActivity.EXTRA_VIDEO_URL, target)
            }
            context.startActivity(intent)
            MainActivity.openVideoUrl.value = null
        }
    }

    LaunchedEffect(MainActivity.openSettingsTrigger.value) {
        if (MainActivity.openSettingsTrigger.value) {
            backStack.add(com.example.ymediaplayer.Settings())
            MainActivity.openSettingsTrigger.value = false
        }
    }

    Box(modifier = Modifier.fillMaxSize().smoothFrameRate(LocalObservedRefreshRate.current)) {
        NavDisplay(
            backStack = backStack,
            onBack = { if (backStack.size > 1) backStack.removeLastOrNull() },
            transitionSpec = {
                (slideInHorizontally(
                    initialOffsetX = { fullWidth -> (fullWidth * 0.15f).toInt() },
                    animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing)
                ) + fadeIn(animationSpec = tween(durationMillis = 200))).togetherWith(
                    slideOutHorizontally(
                        targetOffsetX = { fullWidth -> -(fullWidth * 0.08f).toInt() },
                        animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing)
                    ) + fadeOut(animationSpec = tween(durationMillis = 180))
                )
            },
            popTransitionSpec = {
                (slideInHorizontally(
                    initialOffsetX = { fullWidth -> -(fullWidth * 0.08f).toInt() },
                    animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing)
                ) + fadeIn(animationSpec = tween(durationMillis = 180))).togetherWith(
                    slideOutHorizontally(
                        targetOffsetX = { fullWidth -> (fullWidth * 0.15f).toInt() },
                        animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing)
                    ) + fadeOut(animationSpec = tween(durationMillis = 200))
                )
            },
            entryProvider = entryProvider {
                entry<FolderList> {
                    LaunchedEffect(Unit) {
                        insetsController?.show(WindowInsetsCompat.Type.systemBars())
                        val act = context as? ComponentActivity
                        val lp = act?.window?.attributes
                        if (lp != null && lp.screenBrightness != WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE) {
                            lp.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
                            act.window?.attributes = lp
                        }
                        MainActivity.onUserLeaveHintListener = null
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            try {
                                act?.setPictureInPictureParams(
                                    android.app.PictureInPictureParams.Builder()
                                        .setAutoEnterEnabled(false)
                                        .build()
                                    )
                            } catch (_: Exception) {}
                        }
                    }
                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        color = appColors.baseBackground
                    ) {
                        FolderListScreen(
                            hasVideoPermission = hasVideoPermission,
                            hasAudioPermission = hasAudioPermission,
                            onRequestPermissions = onRequestPermissions,
                            onFolderClick = { id, name ->
                                backStack.add(FolderDetail(id, name))
                            },
                            onVideoClick = { uri -> 
                                com.example.ymediaplayer.service.MusicService.pauseMusic()
                                com.example.ymediaplayer.ui.VideoPlayerActivity.finishPipIfActive()
                                com.example.ymediaplayer.player.VideoPlaybackManager.releasePlayer()
                                com.example.ymediaplayer.data.VideoRepository.getCachedVideoDimensions(uri)?.let { (w, h) ->
                                    VideoPlaybackManager.setInitialDimensions(w, h)
                                }
                                val intent = Intent(context, com.example.ymediaplayer.ui.VideoPlayerActivity::class.java).apply {
                                    flags = Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or Intent.FLAG_ACTIVITY_SINGLE_TOP
                                    putExtra(com.example.ymediaplayer.ui.VideoPlayerActivity.EXTRA_VIDEO_URL, uri)
                                }
                                context.startActivity(intent)
                            },
                            onOpenSettings = { cat ->
                                backStack.add(com.example.ymediaplayer.Settings(initialCategory = cat))
                            }
                        )
                    }
                }
                entry<FolderDetail> { navKey ->
                    LaunchedEffect(Unit) {
                        insetsController?.show(WindowInsetsCompat.Type.systemBars())
                        val act = context as? ComponentActivity
                        val lp = act?.window?.attributes
                        if (lp != null && lp.screenBrightness != WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE) {
                            lp.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
                            act.window?.attributes = lp
                        }
                        MainActivity.onUserLeaveHintListener = null
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            try {
                                act?.setPictureInPictureParams(
                                    android.app.PictureInPictureParams.Builder()
                                        .setAutoEnterEnabled(false)
                                        .build()
                                    )
                            } catch (_: Exception) {}
                        }
                    }
                    FolderDetailScreen(
                        folderId = navKey.folderId,
                        folderName = navKey.folderName,
                        onBack = { if (backStack.size > 1) backStack.removeLastOrNull() },
                        onVideoClick = { uri ->
                            com.example.ymediaplayer.service.MusicService.pauseMusic()
                            com.example.ymediaplayer.ui.VideoPlayerActivity.finishPipIfActive()
                            com.example.ymediaplayer.player.VideoPlaybackManager.releasePlayer()
                            com.example.ymediaplayer.data.VideoRepository.getCachedVideoDimensions(uri)?.let { (w, h) ->
                                VideoPlaybackManager.setInitialDimensions(w, h)
                            }
                            val intent = Intent(context, com.example.ymediaplayer.ui.VideoPlayerActivity::class.java).apply {
                                flags = Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or Intent.FLAG_ACTIVITY_SINGLE_TOP
                                putExtra(com.example.ymediaplayer.ui.VideoPlayerActivity.EXTRA_VIDEO_URL, uri)
                            }
                            context.startActivity(intent)
                        }
                    )
                }
                entry<VideoPlayer> { navKey ->
                    val decodedUri = try { URLDecoder.decode(navKey.videoUri, "UTF-8") } catch (_: Exception) { navKey.videoUri }
                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        color = Color.Black
                    ) {
                        VideoPlayerScreen(
                            videoUrl = decodedUri,
                            onBack = { if (backStack.size > 1) backStack.removeLastOrNull() },
                            onOpenSettings = { backStack.add(com.example.ymediaplayer.Settings()) }
                        )
                    }
                }
                entry<com.example.ymediaplayer.Settings> { navKey ->
                    LaunchedEffect(Unit) {
                        insetsController?.show(WindowInsetsCompat.Type.systemBars())
                        MainActivity.onUserLeaveHintListener = null
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            val act = context as? ComponentActivity
                            try {
                                act?.setPictureInPictureParams(
                                    android.app.PictureInPictureParams.Builder()
                                        .setAutoEnterEnabled(false)
                                        .build()
                                    )
                            } catch (_: Exception) {}
                        }
                    }
                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        color = appColors.baseBackground
                    ) {
                        SettingsScreen(
                            initialCategory = navKey.initialCategory,
                            onBack = { if (backStack.size > 1) backStack.removeLastOrNull() }
                        )
                    }
                }
            }
        )


        AnimatedVisibility(
            visible = showOnlineMusicUpdateBanner,
            enter = slideInVertically(initialOffsetY = { -it }) + fadeIn(tween(220)),
            exit = slideOutVertically(targetOffsetY = { -it }) + fadeOut(tween(180)),
            modifier = Modifier
                .align(Alignment.TopCenter)
                .statusBarsPadding()
                .padding(top = 12.dp, start = 16.dp, end = 16.dp)
                .zIndex(999f)
                .testTag("post_update_online_music_banner")
        ) {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = appColors.cardBgElevated,
                border = BorderStroke(1.2.dp, appColors.accentBlue.copy(alpha = 0.65f)),
                shadowElevation = 14.dp
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 14.dp, end = 8.dp, top = 11.dp, bottom = 11.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(appColors.accentBlue.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MusicNote,
                            contentDescription = null,
                            tint = appColors.accentBlue,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "New Online Music in v${BuildConfig.VERSION_NAME}",
                            color = appColors.textPrimary,
                            fontSize = 13.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Stream & download songs right in the Music tab, plus Background Play in Video Player.",
                            color = appColors.textSecondary,
                            fontSize = 11.5.sp,
                            lineHeight = 15.sp
                        )
                    }
                    TextButton(
                        onClick = {
                            showOnlineMusicUpdateBanner = false
                            MainActivity.openMusicTrigger.value = true
                        },
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text(
                            text = "Explore",
                            color = appColors.accentBlue,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    IconButton(
                        onClick = { showOnlineMusicUpdateBanner = false },
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Dismiss update notice",
                            tint = appColors.textSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
        }
    }
}

internal fun shouldShowOnlineMusicPostUpdateBanner(
    lastSeenVersionCode: Int,
    currentVersionCode: Int,
    firstInstallTimeMs: Long,
    lastUpdateTimeMs: Long,
    hasExistingUserPrefs: Boolean
): Boolean {
    if (currentVersionCode <= 0 || lastSeenVersionCode >= currentVersionCode) return false
    if (lastSeenVersionCode in 1 until currentVersionCode) return true
    return lastUpdateTimeMs > firstInstallTimeMs + 5_000L || hasExistingUserPrefs
}

@Composable
fun PermissionFallbackScreen(
    onRequestPermissions: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val appColors = LocalAppColors.current
    val adaptive = rememberAdaptiveLayout()
    Surface(
        modifier = Modifier.fillMaxSize(),
        color = appColors.baseBackground
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = adaptive.horizontalGutter, vertical = 24.dp),
            contentAlignment = Alignment.Center
        ) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier
                    .widthIn(max = 460.dp)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .clip(RoundedCornerShape(24.dp))
                    .background(appColors.glassBg)
                    .border(1.dp, appColors.glassBorder, RoundedCornerShape(24.dp))
                    .padding(if (adaptive.isCompactNarrow) 22.dp else 32.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(72.dp)
                        .clip(CircleShape)
                        .background(appColors.accentBlue.copy(alpha = 0.15f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PermMedia,
                        contentDescription = "Permission Required",
                        tint = appColors.accentBlue,
                        modifier = Modifier.size(36.dp)
                    )
                }

                Spacer(Modifier.height(20.dp))

                Text(
                    text = "Permission Required",
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = appColors.textPrimary,
                    textAlign = TextAlign.Center
                )

                Spacer(Modifier.height(10.dp))

                Text(
                    text = "AllRounder Media Player needs access to your media files to display and play videos and audio stored on your device.",
                    fontSize = 14.sp,
                    color = appColors.textSecondary,
                    textAlign = TextAlign.Center,
                    lineHeight = 20.sp
                )

                Spacer(Modifier.height(28.dp))

                Button(
                    onClick = onRequestPermissions,
                    colors = ButtonDefaults.buttonColors(containerColor = appColors.accentBlue),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) {
                    Text(
                        "Grant Permission",
                        color = appColors.onAccent,
                        fontWeight = FontWeight.SemiBold
                    )
                }

                Spacer(Modifier.height(12.dp))

                OutlinedButton(
                    onClick = onOpenSettings,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = appColors.accentBlue),
                    border = BorderStroke(1.dp, appColors.accentBlue.copy(alpha = 0.6f)),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) {
                    Text(
                        "Open Settings",
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}
