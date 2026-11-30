package com.example.ymediaplayer.data.online

import android.content.Context
import android.content.SharedPreferences
import android.os.SystemClock
import android.util.Log
import com.metrolist.innertubex.InnerTube
import com.metrolist.innertubex.InnerTubeLogLevel
import com.metrolist.innertubex.InnerTubeLogger
import com.metrolist.innertubex.cipher.PlayerConfigRepository
import com.metrolist.innertubex.cipher.RemotePlayerConfigStore
import com.metrolist.innertubex.cipher.YouTubeCipherService
import com.metrolist.innertubex.extraction.AudioQuality
import com.metrolist.innertubex.extraction.ContentHints
import com.metrolist.innertubex.extraction.InnerTubeExtractor
import com.metrolist.innertubex.extraction.PoTokenResult
import com.metrolist.innertubex.extraction.TokenProvider
import com.metrolist.innertubex.extraction.TokenProviderCapabilities
import com.metrolist.innertubex.extraction.YtConfigParserImpl
import com.metrolist.innertubex.extraction.generateClientPlaybackNonce
import com.metrolist.innertubex.models.YouTubeLocale
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.ConnectionPool
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.schabi.newpipe.extractor.MediaFormat
import org.schabi.newpipe.extractor.NewPipe
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.downloader.Downloader
import org.schabi.newpipe.extractor.downloader.Request as NpRequest
import org.schabi.newpipe.extractor.downloader.Response as NpResponse
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException
import org.schabi.newpipe.extractor.stream.AudioStream
import org.schabi.newpipe.extractor.stream.DeliveryMethod
import java.io.File
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

data class ResolvedOnlineStream(
    val url: String,
    val headers: Map<String, String>,
    val kbps: Int = 0,
    val sourceLabel: String = "",
    val profileId: String? = null,
    val resolvedAtMs: Long = SystemClock.elapsedRealtime()
)

/**
 * Resolves `ytmusic://track/<videoId>` and `jiosaavn://track/<id>` URIs into
 * directly playable HTTPS stream URLs with matching client headers.
 *
 * YouTube resolution uses InnerTubeX (with Zemer cipher tiers & QuickJS EJS)
 * first, and falls back to NewPipeExtractor when InnerTubeX exhausts clients.
 */
object OnlineStreamResolver {
    private const val TAG = "OnlineStreamResolver"
    private const val PLAYER_CONFIG_URL =
        "https://raw.githubusercontent.com/ZemerTeam/zemer-cipher/master/library/src/main/assets/player_configs.json"
    private const val URL_TTL_MS = 20 * 60 * 1000L
    private const val EXCLUDE_MS = 10 * 60 * 1000L
    private const val MAX_REMEMBERED = 48
    private const val KEPT_PLAYERS = 3
    private const val NEXT_ENDPOINT = "/youtubei/v1/next"
    private const val EMPTY_NEXT_RESPONSE =
        """{"responseContext":{},"contents":{},"currentVideoEndpoint":{},"trackingParams":""}"""

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var prefs: SharedPreferences? = null

    @Volatile
    private var playerDir: File? = null

    @Volatile
    private var prewarmStarted = false

    @Volatile
    private var newPipeReady = false

    val sharedMediaHttpClient: OkHttpClient = OkHttpClient.Builder()
        .cache(null)
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .callTimeout(30, TimeUnit.SECONDS)
        .connectionPool(ConnectionPool(6, 45, TimeUnit.SECONDS))
        .build()

    private val extractorHttpClient: OkHttpClient by lazy {
        sharedMediaHttpClient.newBuilder()
            .connectionPool(ConnectionPool(4, 30, TimeUnit.SECONDS))
            .pingInterval(5, TimeUnit.SECONDS)
            .callTimeout(7, TimeUnit.SECONDS)
            .build()
    }

    private val ktorHttp by lazy {
        HttpClient(OkHttp) {
            engine { preconfigured = sharedMediaHttpClient }
            install(ContentNegotiation) {
                json(Json { ignoreUnknownKeys = true; explicitNulls = false; encodeDefaults = true })
            }
            install(HttpTimeout) {
                requestTimeoutMillis = 25_000
                connectTimeoutMillis = 12_000
                socketTimeoutMillis = 18_000
            }
            expectSuccess = false
        }
    }

    private val logger = InnerTubeLogger { event ->
        if (event.level != InnerTubeLogLevel.DEBUG) {
            Log.d(TAG, "ITX ${event.tag}: ${event.message}")
        }
    }

    private val playerConfigRepo = object : PlayerConfigRepository {
        override val enabled: Boolean get() = prefs != null
        override val sourceUrl: String = PLAYER_CONFIG_URL
        override val defaultSourceUrl: String = PLAYER_CONFIG_URL
        override var cachedJson: String
            get() = prefs?.getString("json", null).orEmpty()
            set(value) { prefs?.edit()?.putString("json", value)?.apply() }
        override var cachedAtMs: Long
            get() = prefs?.getLong("cached_at_ms", 0L) ?: 0L
            set(value) { prefs?.edit()?.putLong("cached_at_ms", value)?.apply() }
        override var cachedSourceUrl: String
            get() = prefs?.getString("source_url", null).orEmpty()
            set(value) { prefs?.edit()?.putString("source_url", value)?.apply() }
        override var cachedEtag: String
            get() = prefs?.getString("etag", null).orEmpty()
            set(value) { prefs?.edit()?.putString("etag", value)?.apply() }
    }

    private val noPoTokenProvider = object : TokenProvider {
        override val capabilities = TokenProviderCapabilities(providers = emptySet(), usesWebView = false)
        override suspend fun getPoToken(videoId: String, visitorData: String, cookie: String?): PoTokenResult? = null
        override suspend fun close() = Unit
    }

    private val innerTube by lazy { InnerTube(ktorHttp, logger = logger) }
    private val remoteStore by lazy { RemotePlayerConfigStore(ktorHttp, playerConfigRepo, logger) }
    private val cipherService by lazy { YouTubeCipherService(ktorHttp, remoteStore, logger) }
    private val extractor by lazy {
        InnerTubeExtractor(
            configParser = YtConfigParserImpl(ktorHttp, innerTube, remoteStore, logger),
            cipherService = cipherService,
            innerTube = innerTube,
            tokenProvider = noPoTokenProvider,
            logger = logger
        )
    }

    private val ytCache = ConcurrentHashMap<String, ResolvedOnlineStream>()
    private val saavnCache = ConcurrentHashMap<String, ResolvedOnlineStream>()
    private val inflightYt = ConcurrentHashMap<String, Deferred<ResolvedOnlineStream>>()
    private val excludedClients = ConcurrentHashMap<String, ConcurrentHashMap<String, Long>>()
    private val extractionGate = Mutex()

    @Volatile
    private var playerCacheConfigured = false

    /** Stores Application context without performing startup disk I/O or network prewarming. */
    fun initDeferred(context: Context) {
        if (appContext == null) {
            appContext = context.applicationContext
        }
    }

    private fun ensurePrefsAndDir(): Boolean {
        val ctx = appContext ?: return false
        if (prefs == null) {
            synchronized(this) {
                if (prefs == null) {
                    prefs = ctx.getSharedPreferences("innertubex_player_config", Context.MODE_PRIVATE)
                    playerDir = File(ctx.filesDir, "innertubex_players").apply { mkdirs() }
                }
            }
        }
        return true
    }

    private suspend fun ensureInitialized(triggerPrewarm: Boolean = false) {
        if (!ensurePrefsAndDir()) return
        if (!playerCacheConfigured) {
            cipherService.setPreprocessedPlayerCache(::readPlayer, ::writePlayer)
            playerCacheConfigured = true
        }
        if (triggerPrewarm && !prewarmStarted) {
            prewarmStarted = true
            scope.launch {
                runCatching {
                    innerTube.visitorData = YouTubeInnertubeClient.ensureVisitorData()
                    innerTube.locale = YouTubeLocale(gl = "IN", hl = "en")
                    extractor.prewarm()
                }.onFailure {
                    if (it !is CancellationException) {
                        Log.w(TAG, "InnerTubeX prewarm skipped: ${it.message}")
                    }
                }
            }
        }
    }

    fun init(context: Context) {
        initDeferred(context)
        ensurePrefsAndDir()
        if (!playerCacheConfigured) {
            scope.launch {
                runCatching { ensureInitialized(triggerPrewarm = false) }
            }
        }
    }

    fun cacheSaavnStream(trackId: String, stream: SaavnResolvedStream) {
        if (stream.url.isBlank()) return
        if (saavnCache.size >= MAX_REMEMBERED) saavnCache.clear()
        saavnCache[trackId] = ResolvedOnlineStream(
            url = stream.url,
            headers = emptyMap(),
            kbps = stream.kbps ?: 0,
            sourceLabel = "JioSaavn"
        )
    }

    suspend fun resolveForDownload(trackUri: android.net.Uri): ResolvedOnlineStream {
        JioSaavnClient.extractTrackId(trackUri)?.let { id ->
            return resolveJioSaavn(id)
        }
        val videoId = YouTubeInnertubeClient.extractVideoId(trackUri)
            ?: throw IOException("Unsupported online audio URI: $trackUri")
        val primary = resolveYouTube(videoId)
        // Prefer M4A (AAC in MP4 container) for offline files so MediaStore and players classify & tag cleanly.
        if (!primary.url.contains("mime=audio%2Fmp4", ignoreCase = true) &&
            !primary.url.contains("mime=audio/mp4", ignoreCase = true)
        ) {
            val m4a = runCatching { extractWithNewPipe(videoId, preferM4a = true) }.getOrNull()
            if (m4a != null && probeStream(m4a)) {
                return m4a
            }
        }
        return primary
    }

    suspend fun resolveYouTube(videoId: String, forceRefresh: Boolean = false): ResolvedOnlineStream {
        withContext(Dispatchers.IO) { ensureInitialized(triggerPrewarm = false) }
        ensureNewPipe()
        if (!forceRefresh) {
            ytCache[videoId]?.takeIf {
                SystemClock.elapsedRealtime() - it.resolvedAtMs < URL_TTL_MS
            }?.let { return it }
        } else {
            ytCache.remove(videoId)
        }

        val resolved = coalescedYouTubeResolve(videoId)
        rememberYt(videoId, resolved)
        return resolved
    }

    suspend fun resolveJioSaavn(trackId: String, forceRefresh: Boolean = false): ResolvedOnlineStream {
        if (!forceRefresh) {
            saavnCache[trackId]?.takeIf {
                SystemClock.elapsedRealtime() - it.resolvedAtMs < URL_TTL_MS
            }?.let { return it }
        }
        val fetched = JioSaavnClient.getStreamUrl(trackId)
            ?: throw IOException("JioSaavn stream unavailable for $trackId")
        val resolved = ResolvedOnlineStream(
            url = fetched.url,
            headers = emptyMap(),
            kbps = fetched.kbps ?: 0,
            sourceLabel = "JioSaavn"
        )
        if (saavnCache.size >= MAX_REMEMBERED) saavnCache.clear()
        saavnCache[trackId] = resolved
        return resolved
    }

    fun onYouTubeStreamRefused(videoId: String, stream: ResolvedOnlineStream?) {
        ytCache.remove(videoId)
        val profileId = stream?.profileId
        if (!profileId.isNullOrBlank()) {
            excludedClients.getOrPut(videoId) { ConcurrentHashMap() }[profileId] =
                SystemClock.elapsedRealtime() + EXCLUDE_MS
        }
        scope.launch { runCatching { cipherService.refreshAfterStreamRejection() } }
    }

    private suspend fun coalescedYouTubeResolve(videoId: String): ResolvedOnlineStream {
        while (true) {
            var isOwner = false
            val deferred = inflightYt.computeIfAbsent(videoId) {
                isOwner = true
                scope.async(start = CoroutineStart.LAZY) {
                    try {
                        resolveYouTubeUncached(videoId)
                    } finally {
                        inflightYt.remove(videoId)
                    }
                }
            }
            if (isOwner) deferred.start()
            try {
                return deferred.await()
            } catch (e: CancellationException) {
                if (isOwner || !currentCoroutineContext().isActive) throw e
                currentCoroutineContext().ensureActive()
            }
        }
    }

    private suspend fun resolveYouTubeUncached(videoId: String): ResolvedOnlineStream {
        // Tier 1: InnerTubeX client catalog
        val itxStream = runCatching {
            innerTube.visitorData = YouTubeInnertubeClient.ensureVisitorData()
            innerTube.locale = YouTubeLocale(gl = "IN", hl = "en")
            extractor.extract(
                videoId = videoId,
                hints = ContentHints()
                    .withStreamCapabilities(allowHls = false, allowSabr = false, allowBoundedRange = true),
                excludedClients = excludedFor(videoId),
                audioQuality = AudioQuality.AUTO,
                clientPlaybackNonce = generateClientPlaybackNonce()
            )
        }.onFailure {
            if (it is CancellationException) throw it
            Log.w(TAG, "InnerTubeX extract failed for $videoId: ${it.message}")
        }.getOrNull()

        if (itxStream != null && itxStream.sabrBootstrap == null && itxStream.audioUrl.isNotBlank()) {
            val headers = itxStream.headers.ifEmpty { PlayerClient.forStreamUrl(itxStream.audioUrl).mediaHeaders() }
            val candidate = ResolvedOnlineStream(
                url = itxStream.audioUrl,
                headers = headers,
                kbps = (itxStream.bitrate ?: 0) / 1000,
                sourceLabel = itxStream.clientName,
                profileId = itxStream.profileId
            )
            if (probeStream(candidate)) {
                return candidate
            }
            excludedClients.getOrPut(videoId) { ConcurrentHashMap() }[itxStream.profileId] =
                SystemClock.elapsedRealtime() + EXCLUDE_MS
        }

        // Tier 2: NewPipeExtractor failsafe
        val npStream = extractWithNewPipe(videoId)
        if (probeStream(npStream)) {
            return npStream
        }
        throw IOException("Could not resolve playable YouTube stream for $videoId")
    }

    private suspend fun extractWithNewPipe(
        videoId: String,
        preferM4a: Boolean = false
    ): ResolvedOnlineStream = extractionGate.withLock {
        withContext(Dispatchers.IO) {
            val extractor = ServiceList.YouTube.getStreamExtractor("https://www.youtube.com/watch?v=$videoId")
            extractor.fetchPage()
            val candidates = extractor.audioStreams.filter {
                !it.content.isNullOrBlank() && it.deliveryMethod == DeliveryMethod.PROGRESSIVE_HTTP
            }
            val chosen = pickBestAudioStream(candidates, preferM4a = preferM4a)
                ?: throw IOException("No progressive audio streams found for $videoId")
            val headers = PlayerClient.forStreamUrl(chosen.content).mediaHeaders()
            ResolvedOnlineStream(
                url = chosen.content,
                headers = headers,
                kbps = chosen.averageBitrate,
                sourceLabel = "NewPipe"
            )
        }
    }

    private fun pickBestAudioStream(streams: List<AudioStream>, preferM4a: Boolean = false): AudioStream? {
        if (streams.isEmpty()) return null
        val opus = streams.filter { it.format == MediaFormat.WEBMA_OPUS }.maxByOrNull { it.averageBitrate }
        val m4a = streams.filter { it.format == MediaFormat.M4A }.maxByOrNull { it.averageBitrate }
        return if (preferM4a) (m4a ?: opus) else (opus ?: m4a) ?: streams.maxByOrNull { it.averageBitrate }
    }

    private suspend fun probeStream(stream: ResolvedOnlineStream): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val builder = Request.Builder()
                .url(stream.url)
                .header("Range", "bytes=0-1")
            stream.headers.forEach { (k, v) -> builder.header(k, v) }
            sharedMediaHttpClient.newCall(builder.build()).execute().use { resp ->
                resp.code == 200 || resp.code == 206
            }
        }.getOrDefault(false)
    }

    private fun ensureNewPipe() {
        if (newPipeReady) return
        synchronized(this) {
            if (!newPipeReady) {
                NewPipe.init(NewPipeDownloader())
                newPipeReady = true
            }
        }
    }

    private fun excludedFor(videoId: String): Set<String> {
        val entries = excludedClients[videoId] ?: return emptySet()
        val now = SystemClock.elapsedRealtime()
        entries.entries.removeAll { it.value <= now }
        return entries.keys.toSet()
    }

    private fun rememberYt(videoId: String, stream: ResolvedOnlineStream) {
        if (ytCache.size >= MAX_REMEMBERED) {
            val cutoff = SystemClock.elapsedRealtime() - URL_TTL_MS
            ytCache.entries.removeAll { it.value.resolvedAtMs < cutoff }
            if (ytCache.size >= MAX_REMEMBERED) ytCache.clear()
        }
        ytCache[videoId] = stream
    }

    private fun readPlayer(key: String): String? =
        playerDir?.let { File(it, key) }?.takeIf { it.isFile }?.readText()

    private fun writePlayer(key: String, value: String?) {
        val dir = playerDir ?: return
        val file = File(dir, key)
        if (value == null) {
            file.delete()
            return
        }
        val tmp = File(dir, "$key.tmp")
        tmp.writeText(value)
        tmp.renameTo(file)
        dir.listFiles()?.filter { !it.name.endsWith(".tmp") }
            ?.sortedByDescending { it.lastModified() }
            ?.drop(KEPT_PLAYERS)?.forEach { it.delete() }
    }

    private class NewPipeDownloader : Downloader() {
        override fun execute(request: NpRequest): NpResponse {
            if (NEXT_ENDPOINT in request.url()) {
                return NpResponse(200, "OK", emptyMap(), EMPTY_NEXT_RESPONSE, request.url())
            }
            val builder = Request.Builder()
                .method(request.httpMethod(), request.dataToSend()?.toRequestBody())
                .url(request.url())
            var hasUserAgent = false
            request.headers().forEach { (name, values) ->
                if (name.equals("User-Agent", ignoreCase = true) && values.isNotEmpty()) {
                    hasUserAgent = true
                }
                when {
                    values.size > 1 -> {
                        builder.removeHeader(name)
                        values.forEach { builder.addHeader(name, it) }
                    }
                    values.size == 1 -> builder.header(name, values[0])
                }
            }
            if (!hasUserAgent) {
                builder.header(
                    "User-Agent",
                    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 " +
                        "(KHTML, like Gecko) Chrome/141.0.0.0 Safari/537.36"
                )
            }
            extractorHttpClient.newCall(builder.build()).execute().use { response ->
                if (response.code == 429) {
                    throw ReCaptchaException("reCaptcha Challenge requested", request.url())
                }
                return NpResponse(
                    response.code,
                    response.message,
                    response.headers.toMultimap(),
                    response.body.string(),
                    response.request.url.toString()
                )
            }
        }
    }
}
