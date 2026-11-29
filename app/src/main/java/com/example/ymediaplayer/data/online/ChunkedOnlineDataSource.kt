package com.example.ymediaplayer.data.online

import android.content.Context
import android.net.Uri
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.TransferListener
import androidx.media3.datasource.okhttp.OkHttpDataSource
import kotlinx.coroutines.runBlocking
import java.io.IOException

/**
 * Media3 [DataSource] that resolves `ytmusic://track/<videoId>` and
 * `jiosaavn://track/<id>` URIs lazily on ExoPlayer's loader thread, attaches
 * client-matched headers, and fetches googlevideo streams in bounded `Range`
 * chunks (512KB–1MB) to bypass continuous-GET bandwidth throttling.
 */
@UnstableApi
class ChunkedOnlineDataSource(
    private val context: Context,
    private val httpFactory: OkHttpDataSource.Factory
) : DataSource {

    private val localAndDirectUpstream: DataSource by lazy {
        DefaultDataSource.Factory(context, httpFactory).createDataSource()
    }
    private val listeners = mutableListOf<TransferListener>()

    private var activeUpstream: DataSource? = null
    private var activeSpec: DataSpec? = null
    private var position = 0L
    private var bytesRemaining = 0L
    private var chunkRemaining = 0L
    private var chunkOpen = false
    private var passthrough = true
    private var rangeBytes = DEFAULT_CHUNK_BYTES

    override fun addTransferListener(transferListener: TransferListener) {
        listeners.add(transferListener)
        localAndDirectUpstream.addTransferListener(transferListener)
    }

    override fun open(dataSpec: DataSpec): Long {
        val uri = dataSpec.uri
        if (YouTubeInnertubeClient.isYouTubeMusicUri(uri)) {
            val videoId = YouTubeInnertubeClient.extractVideoId(uri)
                ?: throw IOException("Invalid YouTube Music track URI: $uri")
            return openYouTube(videoId, dataSpec)
        }
        if (JioSaavnClient.isJioSaavnUri(uri)) {
            val trackId = JioSaavnClient.extractTrackId(uri)
                ?: throw IOException("Invalid JioSaavn track URI: $uri")
            val resolved = runBlocking { OnlineStreamResolver.resolveJioSaavn(trackId) }
            val resolvedSpec = dataSpec.buildUpon().setUri(Uri.parse(resolved.url)).build()
            return openPassthrough(localAndDirectUpstream, resolvedSpec)
        }
        return openPassthrough(localAndDirectUpstream, dataSpec)
    }

    private fun openYouTube(videoId: String, originalSpec: DataSpec): Long {
        OnlineStreamResolver.init(context)
        var resolved = runBlocking { OnlineStreamResolver.resolveYouTube(videoId) }
        return try {
            openResolvedYouTube(resolved, originalSpec)
        } catch (e: HttpDataSource.InvalidResponseCodeException) {
            if (e.responseCode == 403 || e.responseCode == 410) {
                closeActiveChunk()
                OnlineStreamResolver.onYouTubeStreamRefused(videoId, resolved)
                resolved = runBlocking { OnlineStreamResolver.resolveYouTube(videoId, forceRefresh = true) }
                openResolvedYouTube(resolved, originalSpec)
            } else {
                throw e
            }
        }
    }

    private fun openResolvedYouTube(resolved: ResolvedOnlineStream, originalSpec: DataSpec): Long {
        val resolvedUri = Uri.parse(resolved.url)
        val headers = resolved.headers.ifEmpty { PlayerClient.forStreamUrl(resolved.url).mediaHeaders() }
        val clientHttp = httpFactory.createDataSource().apply {
            headers.forEach { (k, v) -> setRequestProperty(k, v) }
            listeners.forEach(::addTransferListener)
        }
        val baseSpec = originalSpec.buildUpon().setUri(resolvedUri).build()
        val totalLength = resolvedUri.getQueryParameter("clen")?.toLongOrNull()

        if (totalLength == null || totalLength <= 0L) {
            return openPassthrough(clientHttp, baseSpec)
        }

        passthrough = false
        activeUpstream = clientHttp
        activeSpec = baseSpec
        position = originalSpec.position
        val end = if (originalSpec.length == C.LENGTH_UNSET.toLong()) {
            totalLength
        } else {
            minOf(totalLength, position + originalSpec.length)
        }
        bytesRemaining = (end - position).coerceAtLeast(0L)
        rangeBytes = minOf(DEFAULT_CHUNK_BYTES, PlayerClient.rangeBytesFor(resolved.url))
        if (bytesRemaining > 0L) {
            openNextChunk()
        }
        return bytesRemaining
    }

    private fun openPassthrough(source: DataSource, spec: DataSpec): Long {
        passthrough = true
        activeUpstream = source
        activeSpec = spec
        chunkOpen = true
        return source.open(spec)
    }

    private fun openNextChunk() {
        val upstream = activeUpstream ?: return
        val base = activeSpec ?: return
        val length = minOf(rangeBytes, bytesRemaining)
        val chunkSpec = base.buildUpon()
            .setPosition(position)
            .setLength(length)
            .build()
        upstream.open(chunkSpec)
        chunkRemaining = length
        chunkOpen = true
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        val upstream = activeUpstream ?: return C.RESULT_END_OF_INPUT
        if (passthrough) return upstream.read(buffer, offset, length)
        if (bytesRemaining == 0L) return C.RESULT_END_OF_INPUT

        repeat(MAX_EMPTY_RANGES) {
            if (chunkRemaining == 0L) {
                closeActiveChunk()
                openNextChunk()
            }
            val toRead = minOf(length.toLong(), chunkRemaining).toInt()
            val read = upstream.read(buffer, offset, toRead)
            if (read != C.RESULT_END_OF_INPUT) {
                position += read
                chunkRemaining -= read
                bytesRemaining -= read
                return read
            }
            chunkRemaining = 0L
        }
        return C.RESULT_END_OF_INPUT
    }

    private fun closeActiveChunk() {
        if (chunkOpen) {
            runCatching { activeUpstream?.close() }
            chunkOpen = false
        }
    }

    override fun getUri(): Uri? = activeUpstream?.uri ?: activeSpec?.uri

    override fun getResponseHeaders(): Map<String, List<String>> =
        activeUpstream?.responseHeaders ?: emptyMap()

    override fun close() {
        closeActiveChunk()
        activeUpstream = null
        activeSpec = null
        bytesRemaining = 0L
        chunkRemaining = 0L
    }

    class Factory(context: Context) : DataSource.Factory {
        private val appContext = context.applicationContext
        private val httpFactory = OkHttpDataSource.Factory(OnlineStreamResolver.sharedMediaHttpClient)

        override fun createDataSource(): DataSource =
            ChunkedOnlineDataSource(appContext, httpFactory)
    }

    private companion object {
        const val DEFAULT_CHUNK_BYTES = 1024L * 1024L
        const val MAX_EMPTY_RANGES = 3
    }
}
