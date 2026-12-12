package com.example.ymediaplayer

import android.app.Application
import android.content.ComponentCallbacks2
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.disk.DiskCache
import coil3.imageLoader
import coil3.memory.MemoryCache
import coil3.video.VideoFrameDecoder
import com.example.ymediaplayer.util.MediaStoreVideoFetcher
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import okio.Path.Companion.toPath

class YMediaApplication : Application(), SingletonImageLoader.Factory {

    companion object {
        lateinit var instance: YMediaApplication
            private set
    }

    private val appStartupScope = CoroutineScope(
        SupervisorJob() + Dispatchers.IO + CoroutineExceptionHandler { _, throwable ->
            android.util.Log.e("YMediaApplication", "Startup warmup failed", throwable)
        }
    )

    override fun onCreate() {
        super.onCreate()
        instance = this
        com.example.ymediaplayer.data.AppPreferences(this).resetPlayerBrightnessToSystem()
        runCatching { com.example.ymediaplayer.data.online.OnlineStreamResolver.initDeferred(this) }
        // Pre-warm Coil ImageLoader, SharedPreferences & disk caches off Main Thread in parallel with Activity creation
        appStartupScope.launch {
            runCatching { imageLoader }
            val prefs = getSharedPreferences("ymedia_prefs", MODE_PRIVATE)
            val startTab = prefs.getString("default_start_tab", "Video")
            when (startTab) {
                "MYCinema" -> {
                    runCatching { com.example.ymediaplayer.mycinema.data.MyCinemaRepository.preloadDiskCache() }
                    runCatching { com.example.ymediaplayer.data.VideoRepository(this@YMediaApplication).getCachedFolders() }
                }
                "Music" -> {
                    runCatching { com.example.ymediaplayer.data.VideoRepository(this@YMediaApplication).getCachedFolders() }
                    val audioGranted = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                        androidx.core.content.ContextCompat.checkSelfPermission(
                            this@YMediaApplication, android.Manifest.permission.READ_MEDIA_AUDIO
                        ) == android.content.pm.PackageManager.PERMISSION_GRANTED
                    } else {
                        androidx.core.content.ContextCompat.checkSelfPermission(
                            this@YMediaApplication, android.Manifest.permission.READ_EXTERNAL_STORAGE
                        ) == android.content.pm.PackageManager.PERMISSION_GRANTED
                    }
                    if (audioGranted) {
                        runCatching { com.example.ymediaplayer.data.MusicRepository(this@YMediaApplication).getMusicFiles() }
                    }
                }
                else -> {
                    runCatching { com.example.ymediaplayer.data.VideoRepository(this@YMediaApplication).getCachedFolders() }
                }
            }
        }
    }

    override fun newImageLoader(context: PlatformContext): ImageLoader {
        return ImageLoader.Builder(context)
            .components {
                add(MediaStoreVideoFetcher.Factory())
                add(VideoFrameDecoder.Factory())
            }
            .memoryCache {
                MemoryCache.Builder()
                    .maxSizePercent(context, 0.18)
                    .strongReferencesEnabled(true)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(context.filesDir.resolve("coil_disk_cache").absolutePath.toPath())
                    .maxSizeBytes(150L * 1024 * 1024)
                    .build()
            }
            .build()
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW ||
            level == ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN
        ) {
            runCatching { imageLoader.memoryCache?.clear() }
        }
    }

    override fun onLowMemory() {
        super.onLowMemory()
        runCatching { imageLoader.memoryCache?.clear() }
    }
}
