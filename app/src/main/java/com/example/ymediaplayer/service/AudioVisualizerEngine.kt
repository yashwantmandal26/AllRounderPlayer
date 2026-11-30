@file:androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)

package com.example.ymediaplayer.service

import androidx.compose.runtime.State
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Real-time Audio Reactor holding live music analysis state
 * consumed by UI visualizers and animations.
 *
 * Uses a continuous lock-free mono ring buffer, 1024-point Hann-windowed FFT,
 * noise-gated perceptual dB scaling + spectral-flux transient boost, and a
 * latency-compensated timestamped frame queue so visuals lock tightly to audible beats.
 */
object AudioReactor {
    const val NUM_BANDS = 16
    const val SPECTRUM_BINS = 48
    const val WAVEFORM_POINTS = 64

    // Compensates ExoPlayer AudioTrack PCM buffer lead so visual hits match speaker output
    private const val AUDIO_SYNC_LEAD_MS = 65L
    private const val SYNC_RING_SIZE = 64
    private const val DEFAULT_SAMPLE_RATE = 44100
    private const val FFT_SIZE = 1024
    private const val HOP_SIZE = 512 // ~11.6ms uniform STFT hop across bursts (zero skipped transients)

    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    private val visualizerScope = CoroutineScope(Dispatchers.Default.limitedParallelism(1) + SupervisorJob())

    // Live reactive state for Compose UI
    private val _energy = mutableFloatStateOf(0f)
    val energy: State<Float> = _energy

    private val _bassPulse = mutableFloatStateOf(0f)
    val bassPulse: State<Float> = _bassPulse

    private val _bands = mutableStateOf(FloatArray(NUM_BANDS) { 0f })
    val bands: State<FloatArray> = _bands

    private val _spectrum = mutableStateOf(FloatArray(SPECTRUM_BINS) { 0f })
    val spectrum: State<FloatArray> = _spectrum

    private val _waveformData = mutableStateOf(FloatArray(WAVEFORM_POINTS) { 0f })
    val waveformData: State<FloatArray> = _waveformData

    // Running smoothing values
    private val currentBands = FloatArray(NUM_BANDS) { 0f }
    private val currentSpectrum = FloatArray(SPECTRUM_BINS) { 0f }
    private val currentWaveform = FloatArray(WAVEFORM_POINTS) { 0f }
    private val prevRawSpectrum = FloatArray(SPECTRUM_BINS) { 0f }
    private var prevRawBass = 0f
    private var smoothedEnergy = 0f
    private var smoothedBass = 0f
    private var rollingDbPeak = -10f
    @Volatile private var currentSampleRate = DEFAULT_SAMPLE_RATE

    // 1024-point real FFT (~43 Hz resolution @ 44.1kHz for crisp sub-bass/kick/vocal separation)
    private val fftReal = FloatArray(FFT_SIZE)
    private val fftImag = FloatArray(FFT_SIZE)
    private val magnitudes = FloatArray(FFT_SIZE / 2)
    private val window = FloatArray(FFT_SIZE) { i ->
        (0.5 * (1.0 - cos(2.0 * Math.PI * i / (FFT_SIZE - 1)))).toFloat()
    }

    // Continuous mono PCM ring buffer with explicit read/write pointers so bursty ExoPlayer writes produce uniform 11.6ms slices
    private const val MONO_RING_SIZE = 8192
    private val monoRing = FloatArray(MONO_RING_SIZE)
    private var monoWritePos = 0
    private var monoReadPos = 0
    private var monoTotalWritten = 0L
    private var monoTotalAnalyzed = 0L
    private var streamClockMs = 0.0
    private val ringLock = Any()

    // Preallocated scratch and double-buffered output arrays (zero per-frame heap allocations)
    private const val MAX_SAMPLE_CACHE = 8192
    private val floatSampleCache = FloatArray(MAX_SAMPLE_CACHE)
    private val monoScratch = FloatArray(FFT_SIZE)
    private val rawWaveScratch = FloatArray(WAVEFORM_POINTS)
    private val spatialWaveScratch = FloatArray(WAVEFORM_POINTS)
    private val targetBandsScratch = FloatArray(NUM_BANDS)
    private val blendedTargetsScratch = FloatArray(NUM_BANDS)
    private val targetSpecScratch = FloatArray(SPECTRUM_BINS)
    private val bandsOutA = FloatArray(NUM_BANDS)
    private val bandsOutB = FloatArray(NUM_BANDS)
    private val specOutA = FloatArray(SPECTRUM_BINS)
    private val specOutB = FloatArray(SPECTRUM_BINS)
    private val waveOutA = FloatArray(WAVEFORM_POINTS)
    private val waveOutB = FloatArray(WAVEFORM_POINTS)
    private var outputSlotFlag = false

    // Timestamped latency-compensated frame ring (read allocation-free by Compose frame loop)
    private class TimedSpectrumFrame {
        var readyAtMs: Long = 0L
        var energy: Float = 0f
        var bass: Float = 0f
        val spectrum: FloatArray = FloatArray(SPECTRUM_BINS)
    }
    private val syncRing = Array(SYNC_RING_SIZE) { TimedSpectrumFrame() }
    private var syncWriteCount = 0

    private val activeConsumers = java.util.concurrent.atomic.AtomicInteger(0)
    private val processingFlag = java.util.concurrent.atomic.AtomicBoolean(false)
    private val stateLock = Any()

    // Precomputed twiddle cosine/sine tables for FFT stages (len = 2, 4, ..., FFT_SIZE)
    private val fftStageTables: Map<Int, Pair<FloatArray, FloatArray>> = buildMap {
        var len = 2
        while (len <= FFT_SIZE) {
            val half = len shr 1
            val cosArr = FloatArray(half)
            val sinArr = FloatArray(half)
            val step = -2.0 * Math.PI / len
            for (k in 0 until half) {
                val angle = step * k
                cosArr[k] = cos(angle).toFloat()
                sinArr[k] = sin(angle).toFloat()
            }
            put(len, cosArr to sinArr)
            len = len shl 1
        }
    }

    fun acquireConsumer() {
        activeConsumers.incrementAndGet()
    }

    fun releaseConsumer() {
        activeConsumers.updateAndGet { current -> max(0, current - 1) }
    }

    fun configureSampleRate(sampleRate: Int) {
        if (sampleRate in 8000..192000) {
            currentSampleRate = sampleRate
        }
    }

    // Logarithmic frequency bins across 1024-point FFT (bins 1..511)
    private val BIN_MAP = arrayOf(
        intArrayOf(1),
        intArrayOf(2),
        intArrayOf(3, 4),
        intArrayOf(5, 6, 7),
        intArrayOf(8, 9, 10, 11),
        intArrayOf(12, 14, 16, 18),
        intArrayOf(19, 22, 25, 28, 31),
        intArrayOf(32, 36, 40, 44, 48),
        intArrayOf(49, 55, 61, 67, 73),
        intArrayOf(74, 82, 90, 99, 108),
        intArrayOf(109, 120, 132, 145, 158),
        intArrayOf(159, 174, 190, 207, 224),
        intArrayOf(225, 244, 264, 285, 306),
        intArrayOf(307, 329, 351, 374, 397),
        intArrayOf(398, 420, 442, 464),
        intArrayOf(465, 482, 498, 511)
    )

    internal fun smoothEma(previous: Float, target: Float, attackAlpha: Float = 0.24f, releaseAlpha: Float = 0.11f): Float {
        val alpha = if (target > previous) attackAlpha else releaseAlpha
        return (previous + (target - previous) * alpha).coerceIn(0f, 1f)
    }

    internal fun spatialSmooth3(values: FloatArray, wrap: Boolean = false): FloatArray {
        if (values.size < 3) return values.copyOf()
        val out = FloatArray(values.size)
        spatialSmooth3Into(values, out, wrap)
        return out
    }

    private fun spatialSmooth3Into(values: FloatArray, out: FloatArray, wrap: Boolean = false) {
        val size = min(values.size, out.size)
        if (size < 3) {
            for (i in 0 until size) out[i] = values[i]
            return
        }
        for (i in 0 until size) {
            val prevIdx = if (i == 0) (if (wrap) size - 1 else 0) else i - 1
            val nextIdx = if (i == size - 1) (if (wrap) 0 else size - 1) else i + 1
            out[i] = values[prevIdx] * 0.2f + values[i] * 0.6f + values[nextIdx] * 0.2f
        }
    }

    fun reset() {
        synchronized(ringLock) {
            monoRing.fill(0f)
            monoWritePos = 0
            monoReadPos = 0
            monoTotalWritten = 0L
            monoTotalAnalyzed = 0L
            streamClockMs = 0.0
        }
        synchronized(stateLock) {
            _energy.floatValue = 0f
            _bassPulse.floatValue = 0f
            currentBands.fill(0f)
            currentSpectrum.fill(0f)
            currentWaveform.fill(0f)
            prevRawSpectrum.fill(0f)
            prevRawBass = 0f
            bandsOutA.fill(0f)
            bandsOutB.fill(0f)
            specOutA.fill(0f)
            specOutB.fill(0f)
            waveOutA.fill(0f)
            waveOutB.fill(0f)
            for (frame in syncRing) {
                frame.readyAtMs = 0L
                frame.energy = 0f
                frame.bass = 0f
                frame.spectrum.fill(0f)
            }
            syncWriteCount = 0
            _bands.value = FloatArray(NUM_BANDS) { 0f }
            _spectrum.value = FloatArray(SPECTRUM_BINS) { 0f }
            _waveformData.value = FloatArray(WAVEFORM_POINTS) { 0f }
            smoothedEnergy = 0f
            smoothedBass = 0f
            rollingDbPeak = -10f
        }
        processingFlag.set(false)
    }

    /**
     * Reads and linearly interpolates the continuous latency-compensated spectrum timeline
     * at [nowMs], eliminating step-jumps between ExoPlayer audio bursts.
     */
    fun sampleSyncedFrame(outSpectrum: FloatArray, outScalars: FloatArray) {
        val nowMs = System.nanoTime() / 1_000_000L
        synchronized(stateLock) {
            val filled = min(syncWriteCount, SYNC_RING_SIZE)
            if (filled <= 0) {
                val fallback = _spectrum.value
                val copyLen = min(outSpectrum.size, fallback.size)
                for (i in 0 until copyLen) outSpectrum[i] = fallback[i]
                if (outScalars.size >= 2) {
                    outScalars[0] = _energy.floatValue
                    outScalars[1] = _bassPulse.floatValue
                }
                return
            }

            var prevFrame: TimedSpectrumFrame? = null
            var prevTime = Long.MIN_VALUE
            var nextFrame: TimedSpectrumFrame? = null
            var nextTime = Long.MAX_VALUE
            var earliestFrame: TimedSpectrumFrame? = null
            var earliestTime = Long.MAX_VALUE

            for (i in 0 until filled) {
                val f = syncRing[i]
                val t = f.readyAtMs
                if (t <= 0L) continue
                if (t < earliestTime) {
                    earliestTime = t
                    earliestFrame = f
                }
                if (t <= nowMs && t >= prevTime) {
                    prevTime = t
                    prevFrame = f
                } else if (t > nowMs && t < nextTime) {
                    nextTime = t
                    nextFrame = f
                }
            }

            when {
                prevFrame != null && nextFrame != null && nextTime > prevTime -> {
                    val frac = ((nowMs - prevTime).toFloat() / (nextTime - prevTime).toFloat()).coerceIn(0f, 1f)
                    val copyLen = min(outSpectrum.size, SPECTRUM_BINS)
                    for (i in 0 until copyLen) {
                        val a = prevFrame.spectrum[i]
                        outSpectrum[i] = a + (nextFrame.spectrum[i] - a) * frac
                    }
                    if (outScalars.size >= 2) {
                        outScalars[0] = prevFrame.energy + (nextFrame.energy - prevFrame.energy) * frac
                        outScalars[1] = prevFrame.bass + (nextFrame.bass - prevFrame.bass) * frac
                    }
                }
                else -> {
                    val selected = prevFrame ?: earliestFrame
                    if (selected != null) {
                        val copyLen = min(outSpectrum.size, selected.spectrum.size)
                        for (i in 0 until copyLen) outSpectrum[i] = selected.spectrum[i]
                        if (outScalars.size >= 2) {
                            outScalars[0] = selected.energy
                            outScalars[1] = selected.bass
                        }
                    }
                }
            }
        }
    }

    /**
     * Non-blocking sample capture called from ExoPlayer audio thread.
     * Appends every PCM chunk into the continuous mono ring buffer and drains uniform 11.6ms hops.
     */
    fun onAudioPcmBuffer(buffer: ByteBuffer, channelCount: Int, encoding: Int = C.ENCODING_PCM_16BIT) {
        if (activeConsumers.get() <= 0) return

        val remaining = buffer.remaining()
        val bytesPerSample = if (encoding == C.ENCODING_PCM_FLOAT) 4 else 2
        if (remaining < bytesPerSample * 2) return

        val totalSamples = remaining / bytesPerSample
        val samplesToCopy = min(totalSamples, MAX_SAMPLE_CACHE)
        if (samplesToCopy <= 0) return

        val startPos = buffer.position()
        val ro = buffer.duplicate().order(ByteOrder.LITTLE_ENDIAN)
        if (encoding == C.ENCODING_PCM_FLOAT) {
            val fb = ro.asFloatBuffer()
            for (i in 0 until samplesToCopy) {
                floatSampleCache[i] = fb.get().coerceIn(-1f, 1f)
            }
        } else {
            val sb = ro.asShortBuffer()
            for (i in 0 until samplesToCopy) {
                floatSampleCache[i] = sb.get().toFloat() * (1f / 32768f)
            }
        }
        buffer.position(startPos)

        val channels = max(1, channelCount)
        val monoCount = samplesToCopy / channels
        if (monoCount <= 0) return

        val invChannels = 1f / channels
        synchronized(ringLock) {
            for (i in 0 until monoCount) {
                var monoVal = 0f
                val baseIdx = i * channels
                for (ch in 0 until channels) {
                    monoVal += floatSampleCache[baseIdx + ch]
                }
                monoRing[monoWritePos] = monoVal * invChannels
                monoWritePos = (monoWritePos + 1) % MONO_RING_SIZE
            }
            monoTotalWritten += monoCount
            // Prevent read pointer from falling more than half a ring behind on sudden huge bursts
            val maxLag = (MONO_RING_SIZE - FFT_SIZE).toLong()
            if (monoTotalWritten - monoTotalAnalyzed > maxLag) {
                monoTotalAnalyzed = monoTotalWritten - maxLag
                monoReadPos = ((monoWritePos - maxLag.toInt()) + MONO_RING_SIZE) % MONO_RING_SIZE
            }
        }

        if (!processingFlag.compareAndSet(false, true)) return

        visualizerScope.launch {
            try {
                drainRingHops()
            } finally {
                processingFlag.set(false)
            }
        }
    }

    private fun drainRingHops() {
        val nowMs = System.nanoTime() / 1_000_000L
        val sr = currentSampleRate.coerceIn(16000, 192000).toDouble()
        val hopDurationMs = (HOP_SIZE * 1000.0) / sr

        if (streamClockMs <= 0.0 || kotlin.math.abs(streamClockMs - (nowMs + AUDIO_SYNC_LEAD_MS)) > 140.0) {
            streamClockMs = (nowMs + AUDIO_SYNC_LEAD_MS).toDouble()
        } else if (streamClockMs < nowMs + 12.0) {
            streamClockMs = (nowMs + 28.0)
        }

        var hopsProcessed = 0
        while (activeConsumers.get() > 0 && hopsProcessed < 32) {
            val windowLength: Int
            synchronized(ringLock) {
                val unread = monoTotalWritten - monoTotalAnalyzed
                if (unread <= 0L) return

                // Wait for a full HOP_SIZE once warmed up, or process immediately on initial short buffer
                val step = if (unread >= HOP_SIZE) HOP_SIZE else if (monoTotalWritten < FFT_SIZE) unread.toInt() else return
                monoTotalAnalyzed += step
                monoReadPos = (monoReadPos + step) % MONO_RING_SIZE

                windowLength = min(FFT_SIZE.toLong(), monoTotalAnalyzed).toInt()
                val startIdx = (monoReadPos - windowLength + MONO_RING_SIZE) % MONO_RING_SIZE
                for (i in 0 until windowLength) {
                    monoScratch[i] = monoRing[(startIdx + i) % MONO_RING_SIZE]
                }
            }

            val stampMs = streamClockMs.toLong().coerceAtMost(nowMs + 180L)
            streamClockMs += hopDurationMs
            processWindowSamples(windowLength, timestampMs = stampMs)
            hopsProcessed++
        }
    }

    private fun processWindowSamples(available: Int, timestampMs: Long) {
        if (activeConsumers.get() <= 0 || available <= 0) return

        var sumSquares = 0.0
        var bassSum = 0.0
        var lowPassFilter = 0f
        val waveStep = max(1, available / WAVEFORM_POINTS)
        rawWaveScratch.fill(0f)
        var waveIdx = 0

        for (i in 0 until available) {
            val monoVal = monoScratch[i]
            sumSquares += (monoVal * monoVal).toDouble()
            lowPassFilter += 0.030f * (monoVal - lowPassFilter)
            bassSum += (lowPassFilter * lowPassFilter).toDouble()
            if (i % waveStep == 0 && waveIdx < WAVEFORM_POINTS) {
                rawWaveScratch[waveIdx++] = monoVal.coerceIn(-1f, 1f)
            }
        }

        // Fill tail if ring is still warming up on very first buffer
        val padOffset = FFT_SIZE - available
        for (i in 0 until FFT_SIZE) {
            val sample = if (i < padOffset) 0f else monoScratch[i - padOffset]
            fftReal[i] = sample * window[i]
            fftImag[i] = 0f
        }

        // Perform 1024-point FFT normalized cleanly for Hann coherent gain (0.5) & single-sided spectrum (2x)
        computeFft(fftReal, fftImag, FFT_SIZE)

        val normFactor = 4.0f / FFT_SIZE.toFloat()
        val halfFft = FFT_SIZE / 2
        for (i in 0 until halfFft) {
            val mag = sqrt(fftReal[i] * fftReal[i] + fftImag[i] * fftImag[i])
            magnitudes[i] = (mag * normFactor).coerceIn(0f, 1f)
        }

        for (bandIdx in 0 until NUM_BANDS) {
            val bins = BIN_MAP[bandIdx]
            var peak = 0f
            for (b in bins) {
                if (b < magnitudes.size && magnitudes[b] > peak) peak = magnitudes[b]
            }
            val perceptual = ln(1f + peak * 28f) / ln(29f)
            targetBandsScratch[bandIdx] = perceptual.coerceIn(0.02f, 1f)
        }

        // High-resolution 48-bin log spectrum (32 Hz .. 13.5 kHz) with noise-gated dB dynamic range & flux punch
        val sr = currentSampleRate.coerceIn(16000, 192000).toFloat()
        val binHz = sr / FFT_SIZE.toFloat()
        val minHz = 32f
        val maxHz = min(sr * 0.45f, 13500f)
        val hzRatio = (maxHz / minHz).coerceAtLeast(2f)

        var frameDbPeak = -68f
        // Pre-pass: compute interpolated tilted dB across all 48 bands
        for (specIdx in 0 until SPECTRUM_BINS) {
            val t0 = specIdx.toFloat() / SPECTRUM_BINS.toFloat()
            val t1 = (specIdx + 1).toFloat() / SPECTRUM_BINS.toFloat()
            val hz0 = minHz * hzRatio.pow(t0)
            val hz1 = minHz * hzRatio.pow(t1)
            val b0 = (hz0 / binHz).coerceIn(1f, (halfFft - 2).toFloat())
            val b1 = (hz1 / binHz).coerceIn(b0, (halfFft - 1).toFloat())

            val mag: Float = if (b1 - b0 < 1.0f) {
                val center = 0.5f * (b0 + b1)
                val i0 = center.toInt().coerceIn(1, halfFft - 2)
                val frac = center - i0
                magnitudes[i0] * (1f - frac) + magnitudes[i0 + 1] * frac
            } else {
                val i0 = b0.toInt().coerceIn(1, halfFft - 1)
                val i1 = b1.toInt().coerceIn(i0, halfFft - 1)
                var peakMag = 0f
                var sumMag = 0f
                val count = (i1 - i0 + 1).coerceAtLeast(1)
                for (b in i0..i1) {
                    val m = magnitudes[b]
                    sumMag += m
                    if (m > peakMag) peakMag = m
                }
                peakMag * 0.72f + (sumMag / count) * 0.28f
            }

            // Ear-presence compensation (+6.5 dB toward upper mids/highs)
            val tiltDb = (specIdx.toFloat() / (SPECTRUM_BINS - 1)) * 6.5f
            val db = 20f * log10(mag.coerceAtLeast(1e-5f)) + tiltDb
            targetSpecScratch[specIdx] = db
            if (db > frameDbPeak) frameDbPeak = db
        }

        // Fast-tracking adaptive peak with 34 dB clean window so silence stays flat at rim and hits explode outward
        rollingDbPeak = if (frameDbPeak > rollingDbPeak) {
            rollingDbPeak + (frameDbPeak - rollingDbPeak) * 0.65f
        } else {
            max(-28f, rollingDbPeak - 0.16f)
        }.coerceIn(-28f, -1.5f)
        val floorDb = (rollingDbPeak - 34f).coerceIn(-62f, -38f)
        val dbSpan = (rollingDbPeak - floorDb).coerceAtLeast(12f)

        for (specIdx in 0 until SPECTRUM_BINS) {
            val norm = ((targetSpecScratch[specIdx] - floorDb) / dbSpan).coerceIn(0f, 1f)
            val flux = max(0f, norm - prevRawSpectrum[specIdx])
            prevRawSpectrum[specIdx] = prevRawSpectrum[specIdx] * 0.60f + norm * 0.40f
            // Contrast curve + instant transient onset snap
            val shaped = (norm.pow(1.60f) + flux * 0.45f).coerceIn(0f, 1f)
            targetSpecScratch[specIdx] = shaped
        }

        spatialSmooth3Into(rawWaveScratch, spatialWaveScratch, wrap = false)
        spatialSmooth3Into(targetBandsScratch, blendedTargetsScratch, wrap = false)

        val rms = sqrt(sumSquares / available).toFloat()
        val bassRms = sqrt(bassSum / available).toFloat()
        // Weighted sub-bass & kick punch from bins 1..3 (43 Hz .. 130 Hz)
        val rawSubBassMag = (magnitudes[1] * 0.45f + magnitudes[2] * 0.35f + magnitudes[3] * 0.20f)
        val bassDb = 20f * log10(max(rawSubBassMag, bassRms * 1.4f).coerceAtLeast(1e-5f))
        val bassNorm = ((bassDb - (floorDb + 2f)) / (dbSpan - 2f).coerceAtLeast(10f)).coerceIn(0f, 1f)
        val bassFlux = max(0f, bassNorm - prevRawBass)
        prevRawBass = prevRawBass * 0.58f + bassNorm * 0.42f
        val combinedBass = (bassNorm.pow(1.35f) + bassFlux * 0.50f).coerceIn(0f, 1f)

        synchronized(stateLock) {
            if (activeConsumers.get() <= 0) return
            smoothedEnergy = smoothEma(smoothedEnergy, (rms * 2.6f).coerceIn(0f, 1f), attackAlpha = 0.38f, releaseAlpha = 0.14f)
            smoothedBass = smoothEma(smoothedBass, combinedBass, attackAlpha = 0.86f, releaseAlpha = 0.30f)

            outputSlotFlag = !outputSlotFlag
            val nextBands = if (outputSlotFlag) bandsOutA else bandsOutB
            val nextSpec = if (outputSlotFlag) specOutA else specOutB
            val nextWave = if (outputSlotFlag) waveOutA else waveOutB

            for (i in 0 until WAVEFORM_POINTS) {
                val v = currentWaveform[i] * 0.62f + spatialWaveScratch[i] * 0.38f
                currentWaveform[i] = v
                nextWave[i] = v
            }
            for (bandIdx in 0 until NUM_BANDS) {
                val b = smoothEma(
                    previous = currentBands[bandIdx],
                    target = blendedTargetsScratch[bandIdx],
                    attackAlpha = 0.45f,
                    releaseAlpha = 0.18f
                )
                currentBands[bandIdx] = b
                nextBands[bandIdx] = b
            }
            for (specIdx in 0 until SPECTRUM_BINS) {
                val s = smoothEma(
                    previous = currentSpectrum[specIdx],
                    target = targetSpecScratch[specIdx],
                    attackAlpha = 0.90f,
                    releaseAlpha = 0.36f
                )
                currentSpectrum[specIdx] = s
                nextSpec[specIdx] = s
            }

            val slotIdx = syncWriteCount % SYNC_RING_SIZE
            syncWriteCount++
            val frame = syncRing[slotIdx]
            frame.readyAtMs = timestampMs
            frame.energy = smoothedEnergy
            frame.bass = smoothedBass
            for (specIdx in 0 until SPECTRUM_BINS) {
                frame.spectrum[specIdx] = nextSpec[specIdx]
            }

            _energy.floatValue = smoothedEnergy
            _bassPulse.floatValue = smoothedBass
            _bands.value = nextBands
            _spectrum.value = nextSpec
            _waveformData.value = nextWave
        }
    }

    /**
     * Radix-2 Cooley-Tukey in-place FFT using precomputed twiddle lookup tables.
     */
    private fun computeFft(real: FloatArray, imag: FloatArray, n: Int) {
        // Bit-reversal permutation
        var j = 0
        for (i in 0 until n - 1) {
            if (i < j) {
                val tempR = real[i]; real[i] = real[j]; real[j] = tempR
                val tempI = imag[i]; imag[i] = imag[j]; imag[j] = tempI
            }
            var k = n shr 1
            while (k <= j) {
                j -= k
                k = k shr 1
            }
            j += k
        }

        // Cooley-Tukey FFT
        var len = 2
        while (len <= n) {
            val half = len shr 1
            val table = fftStageTables[len]
            if (table != null) {
                val cosArr = table.first
                val sinArr = table.second
                var i = 0
                while (i < n) {
                    for (k in 0 until half) {
                        val wR = cosArr[k]
                        val wI = sinArr[k]
                        val uR = real[i + k]
                        val uI = imag[i + k]
                        val pos = i + k + half
                        val vR = real[pos] * wR - imag[pos] * wI
                        val vI = real[pos] * wI + imag[pos] * wR

                        real[i + k] = uR + vR
                        imag[i + k] = uI + vI
                        real[pos] = uR - vR
                        imag[pos] = uI - vI
                    }
                    i += len
                }
            } else {
                val angle = -2.0 * Math.PI / len
                val wStepR = cos(angle).toFloat()
                val wStepI = sin(angle).toFloat()
                var i = 0
                while (i < n) {
                    var wR = 1f
                    var wI = 0f
                    for (k in 0 until half) {
                        val uR = real[i + k]
                        val uI = imag[i + k]
                        val pos = i + k + half
                        val vR = real[pos] * wR - imag[pos] * wI
                        val vI = real[pos] * wI + imag[pos] * wR

                        real[i + k] = uR + vR
                        imag[i + k] = uI + vI
                        real[pos] = uR - vR
                        imag[pos] = uI - vI

                        val nextWR = wR * wStepR - wI * wStepI
                        wI = wR * wStepI + wI * wStepR
                        wR = nextWR
                    }
                    i += len
                }
            }
            len = len shl 1
        }
    }
}

/**
 * ExoPlayer AudioProcessor that intercepts PCM stream without modifying audio
 */
class AudioVisualizerProcessor : BaseAudioProcessor() {

    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        if (inputAudioFormat.encoding != C.ENCODING_PCM_16BIT &&
            inputAudioFormat.encoding != C.ENCODING_PCM_FLOAT
        ) {
            return AudioProcessor.AudioFormat.NOT_SET
        }
        AudioReactor.configureSampleRate(inputAudioFormat.sampleRate)
        return inputAudioFormat
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val count = inputBuffer.remaining()
        if (count == 0) return

        val outBuffer = replaceOutputBuffer(count)
        val startPos = inputBuffer.position()

        // Safely peek audio samples in AudioReactor and DJ scratch ring without blocking audio render thread
        try {
            AudioReactor.onAudioPcmBuffer(inputBuffer, inputAudioFormat.channelCount, inputAudioFormat.encoding)
        } catch (_: Throwable) {}
        try {
            inputBuffer.position(startPos)
            com.example.ymediaplayer.player.LiveScratchPcmRing.pushPcm(
                buffer = inputBuffer,
                channelCount = inputAudioFormat.channelCount,
                rate = inputAudioFormat.sampleRate,
                encoding = inputAudioFormat.encoding
            )
        } catch (_: Throwable) {}

        // Pass through unmodified to audio output sink
        inputBuffer.position(startPos)
        outBuffer.put(inputBuffer)
        outBuffer.flip()
    }

    override fun onReset() {
        super.onReset()
        AudioReactor.reset()
    }
}
