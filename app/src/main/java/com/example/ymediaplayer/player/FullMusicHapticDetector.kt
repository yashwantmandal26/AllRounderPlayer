package com.example.ymediaplayer.player

/** Bass-sensitive beats plus full-band percussion and sustained audio envelopes. */
internal class MusicHapticDetector : PcmHapticDetector {
    private val bass = BassHapticDetector()
    private val spectrum = HapticDetector(impactCooldownUs = 100_000L)
    private var lastImpactUs = Long.MIN_VALUE / 2
    override val needsTimestamp get() = bass.needsTimestamp || spectrum.needsTimestamp
    override var signal: HapticSignal? = null
        private set
    override var impactTimeUs = 0L
        private set

    override fun configure(sampleRate: Int, channelCount: Int) {
        bass.configure(sampleRate, channelCount)
        spectrum.configure(sampleRate, channelCount)
        reset()
    }

    override fun reset() {
        bass.reset(); spectrum.reset()
        signal = null; impactTimeUs = 0L; lastImpactUs = Long.MIN_VALUE / 2
    }

    override fun setSensitivity(value: Float) {
        bass.setSensitivity(value); spectrum.setSensitivity(value)
    }

    override fun sample(value: Double, channel: Int, timeUs: Long): CinemaImpact? {
        val bassHit = bass.sample(value, channel, timeUs)
        val fullHit = spectrum.sample(value, channel, timeUs)
        // Let the sensitive bass path own low-frequency impacts. Otherwise one kick can
        // be emitted twice by detectors with different confirmation window lengths.
        val candidate = when {
            bassHit != null -> bass
            fullHit != null && (spectrum.signal?.texture == true ||
                fullHit == CinemaImpact.TICK || fullHit == CinemaImpact.TAP) -> spectrum
            else -> return null
        }
        val envelope = candidate.signal ?: return null
        if (!envelope.texture) {
            if (candidate.impactTimeUs - lastImpactUs < 100_000L) return null
            lastImpactUs = candidate.impactTimeUs
        }
        signal = if (candidate === bass) {
            val impact = when (envelope.amplitudes.max()) {
                in 0..119 -> CinemaImpact.SOFT_THUMP
                in 120..179 -> CinemaImpact.THUMP
                else -> CinemaImpact.HEAVY_THUMP
            }
            HapticSignal(impact, envelope.shape, envelope.timingsMs, envelope.amplitudes)
        } else envelope
        impactTimeUs = candidate.impactTimeUs
        return signal?.impact
    }
}
