package com.example.ymediaplayer.util

import android.content.ContentResolver
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.util.Size
import java.io.ByteArrayOutputStream

/**
 * Utility for resolving and compressing album art (music) and video frame thumbnails (video)
 * into high quality byte arrays suitable for Media3 [androidx.media3.common.MediaMetadata.setArtworkData].
 *
 * Handles Scoped Storage on Android 10+ (API 29+) including Android 13-15 where legacy
 * content://media/external/audio/albumart URIs fail.
 */
object MediaArtworkHelper {

    private const val MAX_ARTWORK_DIMENSION = 720
    private const val JPEG_QUALITY = 92

    private fun calculateInSampleSize(rawWidth: Int, rawHeight: Int, maxDim: Int): Int {
        var inSampleSize = 1
        while (rawWidth / inSampleSize > maxDim * 2 || rawHeight / inSampleSize > maxDim * 2) {
            inSampleSize *= 2
        }
        return inSampleSize
    }

    private fun decodeSampledBytes(bytes: ByteArray, maxDim: Int = MAX_ARTWORK_DIMENSION): Bitmap? {
        if (bytes.isEmpty()) return null
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        val opts = BitmapFactory.Options().apply {
            inSampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight, maxDim)
        }
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)
    }

    private fun decodeSampledFile(path: String, maxDim: Int = MAX_ARTWORK_DIMENSION): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(path, bounds)
        val opts = BitmapFactory.Options().apply {
            inSampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight, maxDim)
        }
        return BitmapFactory.decodeFile(path, opts)
    }

    private const val MAX_ARTWORK_STREAM_BYTES = 10 * 1024 * 1024

    private fun decodeSampledStream(stream: java.io.InputStream, maxDim: Int = MAX_ARTWORK_DIMENSION): Bitmap? {
        val baos = ByteArrayOutputStream()
        val buf = ByteArray(8192)
        var total = 0
        while (true) {
            val read = stream.read(buf)
            if (read <= 0) break
            total += read
            if (total > MAX_ARTWORK_STREAM_BYTES) return null
            baos.write(buf, 0, read)
        }
        return decodeSampledBytes(baos.toByteArray(), maxDim)
    }

    /**
     * Resolves artwork bytes for audio playback.
     * Tries:
     * 1. MediaStore thumbnail via [ContentResolver.loadThumbnail] on API 29+ using [songUri]
     * 2. Embedded ID3 APIC picture via [MediaMetadataRetriever] from [songUri]
     * 3. Remote HTTPS artwork URL or Legacy [albumArtUri] stream decode
     */
    fun getAudioArtworkBytes(
        context: Context,
        songUri: Uri?,
        albumArtUri: Uri? = null
    ): ByteArray? {
        val bmp = getAudioArtworkBitmap(context, songUri, albumArtUri) ?: return null
        return compressToJpegBytes(bmp)
    }

    /**
     * Resolves and returns a bounded Bitmap directly for audio playback without an extra
     * JPEG encode/decode round-trip.
     */
    fun getAudioArtworkBitmap(
        context: Context,
        songUri: Uri?,
        albumArtUri: Uri? = null
    ): Bitmap? {
        val cr = context.contentResolver

        // Strategy 1: Android 10+ ContentResolver.loadThumbnail from the audio track Uri
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && songUri != null) {
            try {
                cr.loadThumbnail(songUri, Size(MAX_ARTWORK_DIMENSION, MAX_ARTWORK_DIMENSION), null)
                    ?.let { return it }
            } catch (_: Throwable) {}
        }

        // Strategy 2: Extract embedded artwork via MediaMetadataRetriever from the actual audio file Uri
        if (songUri != null) {
            val mmr = MediaMetadataRetriever()
            try {
                mmr.setDataSource(context, songUri)
                val rawBytes = mmr.embeddedPicture
                if (rawBytes != null && rawBytes.isNotEmpty()) {
                    decodeSampledBytes(rawBytes)?.let { return it }
                }
            } catch (_: Throwable) {
            } finally {
                try { mmr.release() } catch (_: Exception) {}
            }
        }

        // Strategy 3: Remote HTTPS artwork URL (for online YouTube Music / JioSaavn / Audius tracks)
        if (albumArtUri != null && (albumArtUri.scheme == "https" || albumArtUri.scheme == "http")) {
            try {
                val conn = java.net.URL(albumArtUri.toString()).openConnection().apply {
                    connectTimeout = 4000
                    readTimeout = 4000
                }
                conn.getInputStream().use { stream ->
                    decodeSampledStream(stream)?.let { return it }
                }
            } catch (_: Throwable) {}
        }

        // Strategy 4: Open albumArtUri stream (legacy MediaStore album art or file URI)
        if (albumArtUri != null) {
            try {
                cr.openInputStream(albumArtUri)?.use { stream ->
                    decodeSampledStream(stream)?.let { return it }
                }
            } catch (_: Throwable) {}
        }

        return null
    }

    /**
     * Resolves video thumbnail for video playback.
     * Tries:
     * 1. Scaled frame at three seconds (midpoint for shorter clips)
     * 2. Closest keyframe if exact-frame decoding is unavailable
     */
    fun getVideoThumbnailBytes(context: Context, videoUri: Uri?): ByteArray? {
        if (videoUri == null) return null
        VideoThumbnailFrame.extract(context, videoUri)?.let { frame ->
            return compressToJpegBytes(frame)
        }

        return null
    }

    /**
     * Resolves a Bitmap for video / movie playback (e.g. for notification largeIcon).
     * Supports online movie posters, local poster files, and video keyframes.
     */
    fun getVideoThumbnailBitmap(context: Context, videoUri: Uri?, posterUrl: String? = null): Bitmap? {
        if (!posterUrl.isNullOrBlank()) {
            try {
                if (posterUrl.startsWith("http://") || posterUrl.startsWith("https://")) {
                    val url = java.net.URL(posterUrl)
                    val conn = url.openConnection()
                    conn.connectTimeout = 3000
                    conn.readTimeout = 3000
                    conn.getInputStream().use { stream ->
                        decodeSampledStream(stream)?.let { return it }
                    }
                } else if (posterUrl.startsWith("/")) {
                    decodeSampledFile(posterUrl)?.let { return it }
                } else {
                    context.contentResolver.openInputStream(Uri.parse(posterUrl))?.use { stream ->
                        decodeSampledStream(stream)?.let { return it }
                    }
                }
            } catch (_: Throwable) {}
        }

        if (videoUri != null) {
            try {
                return VideoThumbnailFrame.extract(context, videoUri)
            } catch (_: Throwable) {}
        }
        return null
    }

    fun compressToJpegBytes(bitmap: Bitmap): ByteArray {
        if (bitmap.isRecycled || bitmap.width <= 0 || bitmap.height <= 0) return ByteArray(0)
        val workingBitmap = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && bitmap.config == Bitmap.Config.HARDWARE) {
            bitmap.copy(Bitmap.Config.ARGB_8888, false) ?: return ByteArray(0)
        } else {
            bitmap
        }
        val scaled = if (workingBitmap.width > MAX_ARTWORK_DIMENSION || workingBitmap.height > MAX_ARTWORK_DIMENSION) {
            val ratio = MAX_ARTWORK_DIMENSION.toFloat() / maxOf(workingBitmap.width, workingBitmap.height)
            val w = (workingBitmap.width * ratio).toInt().coerceAtLeast(1)
            val h = (workingBitmap.height * ratio).toInt().coerceAtLeast(1)
            Bitmap.createScaledBitmap(workingBitmap, w, h, true)
        } else {
            workingBitmap
        }

        val baos = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, baos)
        return baos.toByteArray()
    }
}
