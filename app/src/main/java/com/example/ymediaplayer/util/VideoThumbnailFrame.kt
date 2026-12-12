package com.example.ymediaplayer.util

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build

internal object VideoThumbnailFrame {
    fun timeMicros(durationMs: Long): Long =
        if (durationMs in 1..3000) (durationMs / 2) * 1000 else 3_000_000L

    fun extract(context: Context, uri: Uri): Bitmap? {
        val retriever = MediaMetadataRetriever()
        return try {
            var opened = false
            if (uri.scheme == "file" || uri.scheme == null) {
                val rawPath = uri.path
                if (!rawPath.isNullOrBlank()) {
                    val file = com.example.ymediaplayer.data.ActiveDownloadScanner.resolveCurrentOrFinalizedFile(rawPath)
                    if (file.exists() && file.isFile) {
                        // Use FileDescriptor when available so temp extensions like `.crdownload` / `.part` decode cleanly
                        runCatching {
                            java.io.FileInputStream(file).use { fis ->
                                retriever.setDataSource(fis.fd)
                                opened = true
                            }
                        }
                    }
                }
            }
            if (!opened) {
                retriever.setDataSource(context, uri)
            }
            val duration = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            val time = timeMicros(duration)
            fun frame(timeUs: Long, option: Int): Bitmap? {
                val bmp = if (Build.VERSION.SDK_INT >= 27) {
                    retriever.getScaledFrameAtTime(timeUs, option, 360, 240)
                } else {
                    retriever.getFrameAtTime(timeUs, option)
                }
                if (bmp != null && Build.VERSION.SDK_INT < 27 && (bmp.width > 480 || bmp.height > 480)) {
                    val scale = 360f / maxOf(bmp.width, bmp.height).toFloat()
                    val w = (bmp.width * scale).toInt().coerceAtLeast(1)
                    val h = (bmp.height * scale).toInt().coerceAtLeast(1)
                    val scaled = runCatching { Bitmap.createScaledBitmap(bmp, w, h, true) }.getOrNull()
                    if (scaled != null && scaled !== bmp) {
                        bmp.recycle()
                        return scaled
                    }
                }
                return bmp
            }
            // Prefer the actual frame at 3 seconds over an earlier keyframe, and fall back to frame 0 for early partial downloads.
            (try { frame(time, MediaMetadataRetriever.OPTION_CLOSEST) } catch (_: Throwable) { null })
                ?: (try { frame(time, MediaMetadataRetriever.OPTION_CLOSEST_SYNC) } catch (_: Throwable) { null })
                ?: frame(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
        } catch (_: Throwable) { null }
        finally { try { retriever.release() } catch (_: Throwable) {} }
    }
}
