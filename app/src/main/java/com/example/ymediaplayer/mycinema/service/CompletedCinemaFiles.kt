package com.example.ymediaplayer.mycinema.service

import android.content.Context
import com.example.ymediaplayer.data.AppPreferences
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.io.File

private val cinemaVideoExtensions = setOf("mp4", "mkv", "avi", "webm", "mov", "ts", "m4v")

private val completedRevision = MutableStateFlow(0)
internal val completedCinemaRevision = completedRevision.asStateFlow()

internal fun notifyCompletedCinemaChanged() {
    completedRevision.update { it + 1 }
}

/** Both MYCinema views use the persisted completion marker for the actual file path. */
internal suspend fun completedCinemaFiles(
    context: Context,
    downloads: Collection<TorrentDownloadState>
): List<File> {
    val preferences = AppPreferences(context)
    val roots = listOfNotNull(TorrentEngine.getDownloadDir(context), TorrentEngine.getLegacyDownloadDir(context))
        .distinctBy { it.absolutePath }
    val finished = downloads.filter { !it.isStream && it.status == TorrentDownloadState.Status.FINISHED }
        .mapNotNull { it.savePath }.mapTo(HashSet()) { File(it).absolutePath }
    val incomplete = downloads.filter { it.status != TorrentDownloadState.Status.FINISHED }
        .mapNotNull { it.savePath }.mapTo(HashSet()) { File(it).absolutePath }
    val coroutine = currentCoroutineContext()
    return roots.asSequence().filter { it.isDirectory }.flatMap { it.walkTopDown() }
        .filter { file ->
            coroutine.ensureActive()
            file.isFile && file.extension.lowercase() in cinemaVideoExtensions &&
                file.absolutePath !in incomplete &&
                (file.absolutePath in finished || preferences.isCinemaDownloadCompleted(file.absolutePath)) &&
                TorrentEngine.getActiveTorrent(file.absolutePath) == null &&
                !TorrentEngine.isSparseUncompletedFile(file, checkPartsFile = false)
        }
        .distinctBy { runCatching { it.canonicalPath }.getOrDefault(it.absolutePath) }
        .sortedByDescending { it.lastModified() }
        .toList()
}
