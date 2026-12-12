@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.example.ymediaplayer.player

import android.content.Context
import android.net.Uri
import android.os.SystemClock
import android.provider.MediaStore
import androidx.media3.common.C
import androidx.media3.common.PlaybackException
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSourceException
import androidx.media3.datasource.DataSpec
import com.example.ymediaplayer.data.ActiveDownloadScanner
import java.io.EOFException
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.io.RandomAccessFile

object GrowingDownloadHelper {

    data class FrontierEvent(
        val filePath: String,
        val byteOffset: Long,
        val timestampMs: Long = SystemClock.elapsedRealtime()
    )

    @Volatile
    var lastFrontierEvent: FrontierEvent? = null
        private set

    internal fun recordFrontierReached(filePath: String, byteOffset: Long) {
        lastFrontierEvent = FrontierEvent(filePath = filePath, byteOffset = byteOffset)
    }

    internal fun clearFrontierForPath(filePath: String) {
        if (lastFrontierEvent?.filePath == filePath) {
            lastFrontierEvent = null
        }
    }

    fun resolveLocalFilePath(context: Context, uri: Uri): String? {
        val scheme = uri.scheme?.lowercase()
        if (scheme == null || scheme == "file") {
            return uri.path?.takeIf { it.isNotBlank() }
        }
        if (scheme == "content" && uri.authority == MediaStore.AUTHORITY) {
            return runCatching {
                context.contentResolver.query(
                    uri,
                    arrayOf(MediaStore.MediaColumns.DATA),
                    null,
                    null,
                    null
                )?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val idx = cursor.getColumnIndex(MediaStore.MediaColumns.DATA)
                        if (idx >= 0) cursor.getString(idx)?.takeIf { it.isNotBlank() } else null
                    } else null
                }
            }.getOrNull()
        }
        return null
    }

    fun resolvePlayableFile(context: Context, uri: Uri): File? {
        val rawPath = resolveLocalFilePath(context, uri) ?: return null
        val resolved = ActiveDownloadScanner.resolveCurrentOrFinalizedFile(rawPath)
        return if (resolved.exists() && resolved.isFile && resolved.canRead()) resolved else null
    }

    fun shouldUseGrowingDataSource(context: Context, uri: Uri): Boolean {
        val rawPath = resolveLocalFilePath(context, uri) ?: return false
        val resolved = ActiveDownloadScanner.resolveCurrentOrFinalizedFile(rawPath)
        if (!resolved.exists() || !resolved.isFile || !resolved.canRead()) return false
        if (ActiveDownloadScanner.hasActiveDownloadNaming(rawPath)) return true
        return ActiveDownloadScanner.isActiveDownloadFile(resolved)
    }

    fun isGrowingDownloadUrl(context: Context, url: String): Boolean {
        if (url.isBlank()) return false
        val uri = if (url.startsWith("/")) Uri.fromFile(File(url)) else runCatching { Uri.parse(url) }.getOrNull() ?: return false
        return shouldUseGrowingDataSource(context, uri)
    }
}

/**
 * Custom Media3 DataSource for videos that are actively downloading on local storage
 * (e.g. `.crdownload`, `.part`, `.pending-*`, or recently-modified browser downloads).
 *
 * - Exposes [C.LENGTH_UNSET] while the download is active so ExoPlayer continues reading
 *   past the initial byte count as new bytes arrive on disk.
 * - Seamlessly follows atomic browser renames (e.g. `.mkv.crdownload` -> `.mkv`).
 * - Waits smoothly for incoming bytes at the download frontier and ends cleanly with
 *   [C.RESULT_END_OF_INPUT] (instead of crashing) if the download pauses or stalls.
 */
class GrowingDownloadDataSource(
    private val context: Context,
    private val rawFilePath: String
) : BaseDataSource(/* isNetwork = */ false) {

    private var activeFile: File? = null
    private var raf: RandomAccessFile? = null
    private var uri: Uri? = null
    private var bytesRemaining: Long = 0L
    private var currentPosition: Long = 0L
    private var treatAsGrowing: Boolean = false

    @Volatile
    private var opened: Boolean = false

    override fun open(dataSpec: DataSpec): Long {
        uri = dataSpec.uri
        transferInitializing(dataSpec)

        val resolved = ActiveDownloadScanner.resolveCurrentOrFinalizedFile(rawFilePath)
        if (!resolved.exists() || !resolved.isFile) {
            throw FileNotFoundException("Download file not found: $rawFilePath")
        }

        val isTempNaming = ActiveDownloadScanner.hasActiveDownloadNaming(resolved.name)
        val isRecent = ActiveDownloadScanner.isRecentlyModified(resolved)
        treatAsGrowing = isTempNaming || isRecent

        val openedRaf = RandomAccessFile(resolved, "r")
        activeFile = resolved
        raf = openedRaf
        currentPosition = dataSpec.position

        var currentLen = resolved.length()
        if (currentPosition > currentLen) {
            if (treatAsGrowing && (currentPosition - currentLen) <= NEAR_FRONTIER_WAIT_BYTES) {
                val deadline = SystemClock.elapsedRealtime() + NEAR_FRONTIER_WAIT_MS
                while (SystemClock.elapsedRealtime() < deadline) {
                    val refreshed = refreshActiveFile()
                    currentLen = refreshed.length()
                    if (currentLen >= currentPosition) break
                    sleepSafely(60L)
                }
            }
            if (currentPosition > currentLen) {
                closeInternal()
                throw DataSourceException(PlaybackException.ERROR_CODE_IO_READ_POSITION_OUT_OF_RANGE)
            }
        }

        openedRaf.seek(currentPosition)
        GrowingDownloadHelper.clearFrontierForPath(rawFilePath)

        bytesRemaining = when {
            dataSpec.length != C.LENGTH_UNSET.toLong() -> dataSpec.length
            treatAsGrowing -> C.LENGTH_UNSET.toLong()
            else -> (currentLen - currentPosition).coerceAtLeast(0L)
        }

        opened = true
        transferStarted(dataSpec)
        return bytesRemaining
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        if (bytesRemaining == 0L) return C.RESULT_END_OF_INPUT

        val currentRaf = raf ?: throw IOException("GrowingDownloadDataSource is not opened")
        val maxRead = if (bytesRemaining == C.LENGTH_UNSET.toLong()) {
            length
        } else {
            minOf(length.toLong(), bytesRemaining).toInt()
        }
        if (maxRead <= 0) return C.RESULT_END_OF_INPUT

        var bytesRead = currentRaf.read(buffer, offset, maxRead)
        if (bytesRead <= 0 && treatAsGrowing) {
            bytesRead = waitAndReadGrowingBytes(buffer, offset, maxRead)
        }

        if (bytesRead <= 0) {
            if (treatAsGrowing) {
                GrowingDownloadHelper.recordFrontierReached(rawFilePath, currentPosition)
            }
            return C.RESULT_END_OF_INPUT
        }

        currentPosition += bytesRead
        if (bytesRemaining != C.LENGTH_UNSET.toLong()) {
            bytesRemaining -= bytesRead
        }
        bytesTransferred(bytesRead)
        return bytesRead
    }

    private fun waitAndReadGrowingBytes(buffer: ByteArray, offset: Int, maxRead: Int): Int {
        var current = refreshActiveFile()
        var currentRaf = raf ?: return -1

        // Re-check immediately after possible rename/reopen
        currentRaf.seek(currentPosition)
        val immediate = currentRaf.read(buffer, offset, maxRead)
        if (immediate > 0) return immediate

        var lastKnownLength = current.length()
        var lastActivityMs = SystemClock.elapsedRealtime()
        val isActivelyWritingRightNow = ActiveDownloadScanner.isRecentlyModified(current)
        // If download wasn't modified in the last 20s (e.g. user paused in browser), do a brief check then end cleanly
        val maxStallMs = if (isActivelyWritingRightNow) ACTIVE_DOWNLOAD_STALL_TIMEOUT_MS else PAUSED_DOWNLOAD_PROBE_MS

        while (opened) {
            current = refreshActiveFile()
            currentRaf = raf ?: return -1
            val newLen = current.length()
            val stillTemp = ActiveDownloadScanner.hasActiveDownloadNaming(current.name)

            if (newLen > currentPosition) {
                currentRaf.seek(currentPosition)
                val readNow = currentRaf.read(buffer, offset, maxRead)
                if (readNow > 0) return readNow
            }

            // If file was finalized (no longer temp AND not modified recently) and we read all bytes, finish cleanly
            if (!stillTemp && !ActiveDownloadScanner.isRecentlyModified(current) && newLen <= currentPosition) {
                return -1
            }

            val now = SystemClock.elapsedRealtime()
            if (newLen > lastKnownLength) {
                lastKnownLength = newLen
                lastActivityMs = now
            }
            if (now - lastActivityMs >= maxStallMs) {
                return -1
            }

            sleepSafely(POLL_INTERVAL_MS)
        }
        return -1
    }

    private fun refreshActiveFile(): File {
        val current = activeFile
        if (current != null && current.exists()) {
            return current
        }
        val resolved = ActiveDownloadScanner.resolveCurrentOrFinalizedFile(rawFilePath)
        if (resolved.exists() && resolved != current) {
            runCatching { raf?.close() }
            val newRaf = RandomAccessFile(resolved, "r")
            newRaf.seek(currentPosition.coerceAtMost(resolved.length()))
            raf = newRaf
            activeFile = resolved
        }
        return activeFile ?: resolved
    }

    private fun sleepSafely(ms: Long) {
        try {
            Thread.sleep(ms)
        } catch (_: InterruptedException) {
            Thread.currentThread().interrupt()
            throw java.io.InterruptedIOException("GrowingDownloadDataSource interrupted")
        }
    }

    override fun getUri(): Uri? = uri

    override fun close() {
        uri = null
        val wasOpened = opened
        opened = false
        closeInternal()
        if (wasOpened) {
            transferEnded()
        }
    }

    private fun closeInternal() {
        runCatching { raf?.close() }
        raf = null
        activeFile = null
    }

    companion object {
        private const val POLL_INTERVAL_MS = 80L
        private const val ACTIVE_DOWNLOAD_STALL_TIMEOUT_MS = 7_500L
        private const val PAUSED_DOWNLOAD_PROBE_MS = 350L
        private const val NEAR_FRONTIER_WAIT_BYTES = 512L * 1024L
        private const val NEAR_FRONTIER_WAIT_MS = 4_000L
    }
}
