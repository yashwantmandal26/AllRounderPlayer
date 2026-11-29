package com.example.ymediaplayer.player

import android.content.Context
import android.media.*
import android.net.Uri
import androidx.media3.common.C
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.tanh

internal fun hermite4(y0: Float, y1: Float, y2: Float, y3: Float, t: Float): Float {
    val c0 = y1
    val c1 = 0.5f * (y2 - y0)
    val c2 = y0 - 2.5f * y1 + 2.0f * y2 - 0.5f * y3
    val c3 = 0.5f * (y3 - y0) + 1.5f * (y1 - y2)
    return ((c3 * t + c2) * t + c1) * t + c0
}

/**
 * Shared rolling timeline-indexed PCM16 capture buffer fed by ExoPlayer's AudioProcessor
 * pipeline so DJ vinyl scratching works instantaneously (including backward playback)
 * for online streams (YouTube Music, JioSaavn) and FFmpeg-decoded tracks as well as local audio.
 */
internal object LiveScratchPcmRing {
    private const val MAX_SECONDS = 24
    private const val MAX_RATE = 48_000
    private const val MAX_CHANNELS = 2
    private const val CAPACITY_FRAMES = MAX_SECONDS * MAX_RATE

    private val lock = Any()
    private val samples = ShortArray(CAPACITY_FRAMES * MAX_CHANNELS)

    @Volatile private var trackUri: String = ""
    @Volatile var sampleRate: Int = 44_100
        private set
    @Volatile var channels: Int = 2
        private set
    @Volatile private var playbackSpeed: Float = 1f
    @Volatile private var writeFramePos: Double = 0.0
    @Volatile private var validMinFrame: Long = 0L
    @Volatile private var validMaxFrame: Long = -1L

    fun onTrackChanged(uri: Uri?, startPosMs: Long = 0L) {
        val next = uri?.toString().orEmpty()
        synchronized(lock) {
            if (next != trackUri) {
                trackUri = next
                playbackSpeed = 1f
                resetSpanLocked(startPosMs)
            }
        }
    }

    fun onSeek(posMs: Long) {
        synchronized(lock) {
            val targetFrame = (posMs.coerceAtLeast(0L) * sampleRate) / 1000.0
            val targetLong = targetFrame.toLong()
            if (validMaxFrame >= validMinFrame &&
                targetLong in (validMinFrame - sampleRate)..(validMaxFrame + sampleRate)
            ) {
                writeFramePos = targetFrame
            } else {
                resetSpanLocked(posMs)
            }
        }
    }

    fun onPlaybackParameters(speed: Float) {
        playbackSpeed = speed.coerceIn(0.25f, 4.0f)
    }

    fun pushPcm(buffer: ByteBuffer, channelCount: Int, rate: Int, encoding: Int) {
        if (trackUri.isBlank() || channelCount !in 1..2 || rate <= 0) return
        val clampedRate = rate.coerceAtMost(MAX_RATE)
        val bytesPerSample = when (encoding) {
            C.ENCODING_PCM_FLOAT -> 4
            C.ENCODING_PCM_16BIT -> 2
            else -> return
        }
        val frameBytes = bytesPerSample * channelCount
        val remaining = buffer.remaining()
        val frames = remaining / frameBytes
        if (frames <= 0) return

        synchronized(lock) {
            if (sampleRate != clampedRate || channels != channelCount) {
                val curMs = if (sampleRate > 0) (writeFramePos * 1000.0 / sampleRate).toLong() else 0L
                sampleRate = clampedRate
                channels = channelCount
                resetSpanLocked(curMs)
            }

            val dup = buffer.duplicate().order(ByteOrder.LITTLE_ENDIAN)
            dup.position(buffer.position())

            val stepFrames = playbackSpeed.toDouble()
            val frameStart = writeFramePos.toLong()
            if (validMaxFrame < validMinFrame) {
                validMinFrame = frameStart
            }

            var fIdx = frameStart
            for (f in 0 until frames) {
                val slot = ((fIdx % CAPACITY_FRAMES) + CAPACITY_FRAMES) % CAPACITY_FRAMES
                val baseOut = (slot * channels).toInt()
                for (ch in 0 until channels) {
                    val sample: Short = if (bytesPerSample == 4) {
                        val fl = dup.float.coerceIn(-1f, 1f)
                        (fl * 32767f).toInt().toShort()
                    } else {
                        dup.short
                    }
                    samples[baseOut + ch] = sample
                }
                fIdx++
            }
            writeFramePos += frames * stepFrames
            val endWritten = fIdx - 1
            if (endWritten > validMaxFrame) {
                validMaxFrame = endWritten
            }
            val oldestAllowed = (validMaxFrame - CAPACITY_FRAMES + 64).coerceAtLeast(0L)
            if (validMinFrame < oldestAllowed) {
                validMinFrame = oldestAllowed
            }
        }
    }

    fun hasFramesFor(uri: Uri?): Boolean {
        val u = uri?.toString().orEmpty()
        return u.isNotBlank() && u == trackUri && validMaxFrame > validMinFrame + 32
    }

    fun sampleHermite(uri: Uri?, ms: Double, channel: Int): Float? {
        if (uri?.toString().orEmpty() != trackUri) return null
        val maxF = validMaxFrame
        val minF = validMinFrame
        if (maxF <= minF + 3L) return null
        val r = sampleRate.coerceAtLeast(1)
        val chCount = channels.coerceIn(1, MAX_CHANNELS)
        val ch = channel.coerceIn(0, chCount - 1)
        val framePos = ms * r / 1000.0
        val i0 = framePos.toLong()
        if (i0 < minF || i0 > maxF) return null

        val frac = (framePos - i0).toFloat().coerceIn(0f, 1f)
        fun readAt(frame: Long): Float {
            val clamped = frame.coerceIn(minF, maxF)
            val slot = ((clamped % CAPACITY_FRAMES) + CAPACITY_FRAMES) % CAPACITY_FRAMES
            return samples[(slot * chCount + ch).toInt()].toFloat()
        }
        return hermite4(readAt(i0 - 1), readAt(i0), readAt(i0 + 1), readAt(i0 + 2), frac)
    }

    fun reset() {
        synchronized(lock) {
            trackUri = ""
            validMinFrame = 0L
            validMaxFrame = -1L
            writeFramePos = 0.0
        }
    }

    private fun resetSpanLocked(startPosMs: Long) {
        val startFrame = (startPosMs.coerceAtLeast(0L) * sampleRate) / 1000.0
        writeFramePos = startFrame
        validMinFrame = startFrame.toLong()
        validMaxFrame = startFrame.toLong() - 1L
    }
}

/**
 * Low-latency DJ turntable scratch synthesizer & bidirectional PCM scrubber.
 * Reads decoded PCM windows (local MediaExtractor OR live ExoPlayer ring buffer for
 * YouTube Music / JioSaavn / FFmpeg tracks) with Hermite interpolation + analog vinyl
 * stylus resonance for realistic "ik-jik" forward & backward scratches.
 */
internal class VinylScratchAudio(private val context: Context, private val uri: Uri) : AutoCloseable {
    /** Optional diagnostic tap, invoked before the PCM block is submitted to AudioTrack. */
    internal var onPcmBlock: ((ShortArray) -> Unit)? = null
    internal var outputVolume: Float = 1f

    private data class Window(val samples: ShortArray, val rate: Int, val channels: Int, val startMs: Double) {
        val frames get() = samples.size / channels
        fun frame(ms: Double) = (ms - startMs) * rate / 1000.0
        fun contains(ms: Long, margin: Int = 0) = frame(ms.toDouble()) in
            (if (startMs < 1.0) 0.0 else margin.toDouble())..(frames - margin - 2).toDouble()

        fun sampleHermite(ms: Double, channel: Int): Float? {
            val f = frame(ms)
            val i0 = f.toInt()
            if (i0 < 1 || i0 >= frames - 2) return null
            val ch = channel.coerceIn(0, channels - 1)
            val frac = (f - i0).toFloat().coerceIn(0f, 1f)
            fun at(idx: Int): Float = samples[idx.coerceIn(0, frames - 1) * channels + ch].toFloat()
            return hermite4(at(i0 - 1), at(i0), at(i0 + 1), at(i0 + 2), frac)
        }
    }

    @Volatile private var window: Window? = null
    @Volatile private var targetMs = 0.0
    @Volatile private var closed = false
    private val active = AtomicBoolean(false)
    private var worker: Thread? = null
    private var session: AtomicBoolean? = null

    suspend fun prepare(positionMs: Long) = withContext(Dispatchers.IO) {
        val cached = window
        if (closed || cached?.contains(positionMs, cached.rate * 4) == true) return@withContext
        val scheme = uri.scheme.orEmpty().lowercase()
        // Virtual schemes (ytmusic://, jiosaavn://) are served seamlessly via LiveScratchPcmRing.
        if (scheme != "content" && scheme != "file" && scheme != "android.resource") return@withContext

        val extractor = MediaExtractor()
        var decoder: MediaCodec? = null
        try {
            extractor.setDataSource(context, uri, null)
            val index = (0 until extractor.trackCount).firstOrNull {
                extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
            } ?: return@withContext
            extractor.selectTrack(index)
            val format = extractor.getTrackFormat(index)
            val mime = format.getString(MediaFormat.KEY_MIME) ?: return@withContext
            val startUs = (positionMs - 12_000L).coerceAtLeast(0L) * 1000L
            val endUs = startUs + 24_000_000L
            extractor.seekTo(startUs, MediaExtractor.SEEK_TO_PREVIOUS_SYNC)
            val codec = MediaCodec.createDecoderByType(mime)
            decoder = codec
            format.setInteger(MediaFormat.KEY_PCM_ENCODING, AudioFormat.ENCODING_PCM_16BIT)
            codec.configure(format, null, null, 0)
            codec.start()
            var rate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
            var channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            var firstMs: Double? = null
            var inputEnded = false
            var outputEnded = false
            var idle = 0
            val bytes = ByteArrayOutputStream()
            val info = MediaCodec.BufferInfo()
            while (!outputEnded && !closed && idle < 300) {
                currentCoroutineContext().ensureActive()
                if (!inputEnded) {
                    val input = codec.dequeueInputBuffer(5_000)
                    if (input >= 0) {
                        val buffer = codec.getInputBuffer(input)!!
                        val size = extractor.readSampleData(buffer, 0)
                        val time = extractor.sampleTime
                        if (size < 0 || time > endUs + 1_000_000) {
                            codec.queueInputBuffer(input, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputEnded = true
                        } else {
                            codec.queueInputBuffer(input, 0, size, time, 0)
                            extractor.advance()
                        }
                    }
                }
                val output = codec.dequeueOutputBuffer(info, 5_000)
                when {
                    output == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val decoded = codec.outputFormat
                        rate = decoded.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                        channels = decoded.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                        if (channels !in 1..2 || (decoded.containsKey(MediaFormat.KEY_PCM_ENCODING) &&
                            decoded.getInteger(MediaFormat.KEY_PCM_ENCODING) != AudioFormat.ENCODING_PCM_16BIT)
                        ) return@withContext
                    }
                    output >= 0 -> {
                        idle = 0
                        val frameBytes = channels * 2
                        val skipFrames = ((startUs - info.presentationTimeUs).coerceAtLeast(0) * rate / 1_000_000L)
                            .coerceAtMost((info.size / frameBytes).toLong()).toInt()
                        val keepFrames = ((endUs - info.presentationTimeUs).coerceAtLeast(0) * rate / 1_000_000L)
                            .coerceAtMost((info.size / frameBytes).toLong()).toInt() - skipFrames
                        if (keepFrames > 0) {
                            val buffer = codec.getOutputBuffer(output)!!
                            buffer.position(info.offset + skipFrames * frameBytes)
                            val part = ByteArray(keepFrames * frameBytes)
                            buffer.get(part)
                            if (firstMs == null) firstMs = info.presentationTimeUs / 1000.0 + skipFrames * 1000.0 / rate
                            bytes.write(part)
                        }
                        outputEnded = info.presentationTimeUs >= endUs || info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
                        codec.releaseOutputBuffer(output, false)
                    }
                    else -> idle++
                }
            }
            if (!closed && firstMs != null && bytes.size() >= channels * 4) {
                val raw = bytes.toByteArray()
                val samples = ShortArray(raw.size / 2)
                ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(samples)
                window = Window(samples, rate, channels, firstMs)
            }
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // LiveScratchPcmRing or analog vinyl stylus synthesis serves fallback smoothly.
        } finally {
            runCatching { decoder?.stop() }
            runCatching { decoder?.release() }
            extractor.release()
        }
    }

    fun begin(positionMs: Long): Boolean {
        if (closed || active.get()) return false
        targetMs = positionMs.toDouble()
        active.set(true)
        val running = AtomicBoolean(true)
        session = running

        val pcm = window
        val outRate = pcm?.rate ?: if (LiveScratchPcmRing.hasFramesFor(uri)) LiveScratchPcmRing.sampleRate else 44_100
        val outChannels = pcm?.channels ?: if (LiveScratchPcmRing.hasFramesFor(uri)) LiveScratchPcmRing.channels else 2

        worker = Thread({
            android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_AUDIO)
            var track: AudioTrack? = null
            try {
                val mask = if (outChannels == 1) AudioFormat.CHANNEL_OUT_MONO else AudioFormat.CHANNEL_OUT_STEREO
                val minBytes = AudioTrack.getMinBufferSize(outRate, mask, AudioFormat.ENCODING_PCM_16BIT)
                    .coerceAtLeast(1024 * outChannels)
                track = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                            .build()
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setSampleRate(outRate)
                            .setChannelMask(mask)
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .build()
                    )
                    .setBufferSizeInBytes(minBytes)
                    .setTransferMode(AudioTrack.MODE_STREAM)
                    .build()
                track.setBufferSizeInFrames((outRate / 120).coerceAtLeast(256))
                track.setVolume(outputVolume.coerceIn(0f, 1f))
                track.play()

                var cursorMs = positionMs.toDouble()
                var speed = 0.0
                var prevSpeed = 0.0
                var gain = 0.0
                var directionChirpEnv = 0.0
                var needlePhase = 0.0
                var lpState = FloatArray(outChannels)
                var noiseSeed = 0x5A391D21
                val msPerOutputSample = 1000.0 / outRate
                val blockFrames = 256
                val block = ShortArray(blockFrames * outChannels)

                while (running.get() && !closed) {
                    val target = targetMs
                    val desiredSpeed = ((target - cursorMs) / 9.0).coerceIn(-10.0, 10.0)
                    val audioWin = window

                    for (frame in 0 until blockFrames) {
                        prevSpeed = speed
                        // Slipmat inertia: crisp responsiveness when reversing direction
                        speed += (desiredSpeed - speed) * 0.028

                        // Detect zero-crossing direction reversal -> analog "ik-jik" needle bite transient
                        if ((speed > 0.12 && prevSpeed <= 0.12) || (speed < -0.12 && prevSpeed >= -0.12)) {
                            directionChirpEnv = 1.0
                        } else {
                            directionChirpEnv *= 0.992
                        }

                        val absSpeed = abs(speed)
                        val targetGain = if (absSpeed < 0.03) 0.0 else (absSpeed / 0.14).pow(0.72).coerceIn(0.0, 1.0)
                        val envRate = if (targetGain > gain) 0.085 else 0.016
                        gain += (targetGain - gain) * envRate

                        // Analog vinyl stylus needle resonance pitch tracks finger angular velocity
                        val carrierHz = 115.0 + absSpeed * 145.0 + directionChirpEnv * 260.0
                        val phaseStep = (2.0 * PI * carrierHz / outRate) * (if (speed >= 0.0) 1.0 else -1.0)
                        needlePhase = (needlePhase + phaseStep) % (2.0 * PI)

                        noiseSeed = noiseSeed * 1664525 + 1013904223
                        val white = ((noiseSeed ushr 16) and 0xFFFF) / 32768f - 1f
                        val grit = (sin(needlePhase) * 0.55 + sin(needlePhase * 2.02) * 0.25 + white * 0.22).toFloat()

                        for (ch in 0 until outChannels) {
                            val liveSample = LiveScratchPcmRing.sampleHermite(uri, cursorMs, ch)
                            val winSample = audioWin?.sampleHermite(cursorMs, ch)
                            val songSample = winSample ?: liveSample

                            val mixed: Float = if (songSample != null) {
                                // Blend genuine song reverse/forward PCM with subtle stylus needle chirp
                                val chirpBlend = (0.045f + 0.075f * directionChirpEnv.toFloat()) * 4200f
                                val raw = songSample * 1.05f + grit * chirpBlend
                                // Gentle anti-alias warmth at >2.5x scrub speeds
                                val cutoff = (1.0f / (1f + (absSpeed.toFloat() * 0.16f))).coerceIn(0.28f, 1.0f)
                                lpState[ch] = lpState[ch] + (raw - lpState[ch]) * cutoff
                                lpState[ch]
                            } else {
                                // Pure vinyl stylus groove feedback when scrubbing far outside buffered audio
                                grit * (5400f + directionChirpEnv.toFloat() * 3200f)
                            }

                            val scaled = (mixed / 32768f) * gain.toFloat()
                            val warm = tanh((scaled * 1.15f).toDouble()).toFloat() * 31500f
                            block[frame * outChannels + ch] = warm.toInt()
                                .coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
                        }

                        cursorMs = (cursorMs + speed * msPerOutputSample).coerceAtLeast(0.0)
                    }
                    onPcmBlock?.invoke(block.copyOf())
                    if (track.write(block, 0, block.size, AudioTrack.WRITE_BLOCKING) < 0) break
                }
            } catch (_: Exception) {
                // Audio route changes may invalidate the preview track.
            } finally {
                runCatching { track?.pause() }
                runCatching { track?.flush() }
                runCatching { track?.release() }
            }
        }, "VinylScratch").apply { start() }
        return true
    }

    fun move(positionMs: Long) {
        targetMs = positionMs.toDouble().coerceAtLeast(0.0)
    }

    fun constrain(positionMs: Long): Long = positionMs.coerceAtLeast(0L)

    fun end() {
        session?.set(false)
        active.set(false)
        worker?.join(150)
        worker = null
    }

    override fun close() {
        closed = true
        end()
        window = null
    }
}
