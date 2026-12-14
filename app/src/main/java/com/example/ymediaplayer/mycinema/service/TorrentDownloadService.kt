package com.example.ymediaplayer.mycinema.service

import android.app.*
import android.content.Context
import android.content.Intent
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import com.example.ymediaplayer.MainActivity
import com.example.ymediaplayer.R
import com.example.ymediaplayer.ui.VideoPlayerActivity
import kotlinx.coroutines.*
import java.io.File

class TorrentDownloadService : Service() {

    companion object {
        const val CHANNEL_ID = "mycinema_download_channel"
        const val NOTIFICATION_ID = 9021

        const val ACTION_START = "ACTION_START"
        const val ACTION_PAUSE = "ACTION_PAUSE"
        const val ACTION_RESUME = "ACTION_RESUME"
        private const val ACTION_RETRY = "ACTION_RETRY"
        const val ACTION_CANCEL = "ACTION_CANCEL"

        const val EXTRA_HASH = "EXTRA_HASH"
        const val EXTRA_TITLE = "EXTRA_TITLE"

        fun start(context: Context, hash: String, title: String) {
            sendRequest(context, hash, title, ACTION_START)
        }

        fun resume(context: Context, hash: String, title: String) {
            sendRequest(context, hash, title, ACTION_RESUME)
        }

        fun retry(context: Context, hash: String, title: String) {
            sendRequest(context, hash, title, ACTION_RETRY)
        }

        private fun sendRequest(context: Context, hash: String, title: String, requestAction: String) {
            val intent = Intent(context, TorrentDownloadService::class.java).apply {
                action = requestAction
                putExtra(EXTRA_HASH, hash)
                putExtra(EXTRA_TITLE, title)
            }
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
            } catch (e: Exception) {
                if (requestAction == ACTION_RETRY) {
                    com.example.ymediaplayer.ui.AppToast.showLong(context, "Couldn't start retry. Try again.")
                } else {
                    TorrentEngine.pause(hash)
                    com.example.ymediaplayer.ui.AppToast.showLong(context, "Download paused: ${e.message ?: "background service unavailable"}")
                }
            }
        }
    }

    private val serviceScope = CoroutineScope(
        Dispatchers.Main + SupervisorJob() + CoroutineExceptionHandler { _, throwable ->
            android.util.Log.e("TorrentDownloadService", "Service coroutine failure", throwable)
        }
    )
    private var tickerJob: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private val notifiedFinishedHashes = mutableSetOf<String>()

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    private fun acquireWakeLock() {
        try {
            if (wakeLock == null) {
                val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
                wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "YMediaPlayer:TorrentDownloadWakeLock").apply {
                    setReferenceCounted(false)
                    acquire(8 * 3600 * 1000L) // 8 hours max
                }
            }
        } catch (_: Exception) {}
    }

    private fun releaseWakeLock() {
        try {
            if (wakeLock?.isHeld == true) {
                wakeLock?.release()
            }
        } catch (_: Exception) {}
        wakeLock = null
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action ?: run { stopSelf(startId); return START_NOT_STICKY }
        val hash = intent.getStringExtra(EXTRA_HASH) ?: ""
        val title = intent.getStringExtra(EXTRA_TITLE) ?: "Movie Download"

        when (action) {
            ACTION_START, ACTION_RESUME, ACTION_RETRY -> {
                acquireWakeLock()
                try {
                    startForeground(NOTIFICATION_ID, buildInitialNotification(title))
                } catch (_: Exception) {
                    TorrentEngine.downloads.value.values.filter { it.isActiveDownload }.forEach { TorrentEngine.pause(it.id) }
                    releaseWakeLock()
                    stopSelf()
                    return START_NOT_STICKY
                }
                if (action == ACTION_RESUME && hash.isNotBlank()) TorrentEngine.resume(hash)
                if (action == ACTION_RETRY && hash.isNotBlank()) {
                    serviceScope.launch(Dispatchers.IO) { TorrentEngine.retryDownload(this@TorrentDownloadService, hash) }
                }
                startTicker()
            }
            ACTION_PAUSE -> {
                if (hash.isNotBlank()) TorrentEngine.pause(hash)
            }
            ACTION_CANCEL -> {
                if (hash.isNotBlank()) TorrentEngine.cancel(hash)
                val remaining = TorrentEngine.downloads.value.values.any { it.isActiveDownload }
                if (!remaining) {
                    releaseWakeLock()
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    stopSelf()
                }
            }
        }

        return START_NOT_STICKY
    }

    private fun startTicker() {
        tickerJob?.cancel()
        tickerJob = serviceScope.launch {
            while (isActive) {
                delay(1000)
                try {
                    withContext(Dispatchers.IO) {
                        val prefs = com.example.ymediaplayer.data.AppPreferences(this@TorrentDownloadService)
                        if (prefs.isWifiOnlyDownloadEnabled() && !TorrentEngine.isConnectedToWifi(this@TorrentDownloadService)) {
                            TorrentEngine.downloads.value.values.filter { it.isActiveDownload }.forEach { TorrentEngine.pause(it.id) }
                        }
                        TorrentEngine.updateProgressTicks()
                    }
                    val activeList = TorrentEngine.downloads.value.values.filter { !it.isStream }.toList()

                    // Check for any newly finished downloads and notify immediately
                    for (d in activeList) {
                        if (d.status == TorrentDownloadState.Status.FINISHED && !notifiedFinishedHashes.contains(d.id)) {
                            notifiedFinishedHashes.add(d.id)
                            val path = d.savePath ?: TorrentEngine.getFilePath(this@TorrentDownloadService, d.id)
                            if (path != null) {
                                MediaScannerConnection.scanFile(this@TorrentDownloadService, arrayOf(path), null) { _, _ -> }
                                showCompletedNotification(d.title, path)
                                com.example.ymediaplayer.data.VideoRepository.invalidateCache()
                            }
                        }
                    }

                    val downloading = selectDownloadForNotification(activeList)

                    if (downloading != null) {
                        val notification = buildProgressNotification(downloading)
                        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                        manager?.notify(NOTIFICATION_ID, notification)
                    }
                    if (activeList.none { it.isActiveDownload }) {
                        releaseWakeLock()
                        // Keep a paused notification with a working Resume action,
                        // but release the foreground-service budget and CPU lock.
                        stopForeground(if (downloading != null) STOP_FOREGROUND_DETACH else STOP_FOREGROUND_REMOVE)
                        stopSelf()
                        break
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (t: Throwable) {
                    android.util.Log.e("TorrentDownloadService", "Ticker tick failed", t)
                }
            }
        }
    }

    private fun buildInitialNotification(title: String): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("🍿 MYCinema: $title")
            .setContentText("Connecting to peers & starting download...")
            .setSmallIcon(R.drawable.ic_notif_app)
            .setContentIntent(pendingIntent)
            .setProgress(100, 0, true)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .build()
    }

    private fun buildProgressNotification(download: TorrentDownloadState): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        // Pause / Resume Action
        val isPaused = download.status == TorrentDownloadState.Status.PAUSED
        val toggleAction = if (isPaused) ACTION_RESUME else ACTION_PAUSE
        val toggleIntent = Intent(this, TorrentDownloadService::class.java).apply {
            action = toggleAction
            putExtra(EXTRA_HASH, download.id)
        }
        val togglePending = if (isPaused && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            PendingIntent.getForegroundService(this, download.id.hashCode(), toggleIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        } else PendingIntent.getService(this, download.id.hashCode(), toggleIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

        // Cancel Action
        val cancelIntent = Intent(this, TorrentDownloadService::class.java).apply {
            action = ACTION_CANCEL
            putExtra(EXTRA_HASH, download.id)
        }
        val cancelPending = PendingIntent.getService(
            this,
            (download.id.hashCode() and 0xFFFF) + 1,
            cancelIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val speedText = "⬇ ${download.speedFormatted}"
        val sizeText = download.sizeFormatted
        val etaText = download.etaFormatted
        val shortContent = if (isPaused) "Paused • $sizeText (${download.progressPercent}%)"
            else "$speedText • $sizeText (${download.progressPercent}%)"
        val subText = "$etaText • ${download.seeds} seeds"

        val bigText = "Speed: $speedText (${download.seeds} seeds)\n" +
                "Progress: $sizeText (${download.progressPercent}%)\n" +
                "Time Left: $etaText"

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("🍿 MYCinema: ${download.title}")
            .setContentText(shortContent)
            .setSubText(subText)
            .setStyle(NotificationCompat.BigTextStyle().bigText(bigText))
            .setSmallIcon(R.drawable.ic_notif_app)
            .setContentIntent(pendingIntent)
            .setProgress(100, download.progressPercent, false)
            .setOngoing(!isPaused)
            .setOnlyAlertOnce(true)
            .addAction(
                if (isPaused) android.R.drawable.ic_media_play else android.R.drawable.ic_media_pause,
                if (isPaused) "Resume" else "Pause",
                togglePending
            )
            .addAction(
                android.R.drawable.ic_menu_close_clear_cancel,
                "Cancel",
                cancelPending
            )
            .build()
    }

    private fun showCompletedNotification(title: String, filePath: String) {
        val playIntent = Intent(this, VideoPlayerActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(VideoPlayerActivity.EXTRA_VIDEO_URL, filePath)
        }
        val requestCode = (filePath.hashCode() and 0xFFFF) + 200
        val playPending = PendingIntent.getActivity(
            this,
            requestCode,
            playIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("🍿 Download Complete!")
            .setContentText("\"$title\" is ready for offline playback")
            .setSmallIcon(R.drawable.ic_notif_app)
            .setContentIntent(playPending)
            .setAutoCancel(true)
            .addAction(android.R.drawable.ic_media_play, "Play Movie", playPending)
            .build()

        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val notifId = NOTIFICATION_ID + 1 + (filePath.hashCode().coerceAtLeast(0) % 500)
        manager.notify(notifId, notification)
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "MYCinema Downloads",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Shows live download speed, ETA, and progress from MYCinema"
            }
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.createNotificationChannel(channel)
        }
    }

    override fun onDestroy() {
        TorrentEngine.downloads.value.values.filter { it.isActiveDownload }.forEach { TorrentEngine.pause(it.id) }
        tickerJob?.cancel()
        serviceScope.cancel()
        releaseWakeLock()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onTimeout(startId: Int, fgsType: Int) {
        TorrentEngine.downloads.value.values.filter { it.isActiveDownload }.forEach { TorrentEngine.pause(it.id) }
        releaseWakeLock()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }
}
