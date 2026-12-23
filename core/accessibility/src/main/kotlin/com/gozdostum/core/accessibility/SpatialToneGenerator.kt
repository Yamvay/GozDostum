package com.gozdostum.core.accessibility

import android.media.AudioManager
import android.media.ToneGenerator
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Generates short non-fatiguing acoustic cues for warm/cold lost object finder
 * and close obstacle proximity alerts.
 */
@Singleton
class SpatialToneGenerator @Inject constructor() {

    private var toneGenerator: ToneGenerator? = null

    private fun ensureGenerator(): ToneGenerator? {
        if (toneGenerator == null) {
            toneGenerator = runCatching {
                ToneGenerator(AudioManager.STREAM_ACCESSIBILITY, 80)
            }.getOrNull()
        }
        return toneGenerator
    }

    /**
     * @param warmth 0.0 (far/cold) to 1.0 (very close/centered)
     */
    fun playWarmthPing(warmth: Float) {
        val clamped = warmth.coerceIn(0f, 1f)
        val toneType = when {
            clamped >= 0.8f -> ToneGenerator.TONE_PROP_BEEP2
            clamped >= 0.45f -> ToneGenerator.TONE_PROP_ACK
            else -> ToneGenerator.TONE_PROP_BEEP
        }
        val durationMs = (50 + (clamped * 70)).toInt()
        runCatching { ensureGenerator()?.startTone(toneType, durationMs) }
    }

    fun playObstacleAlert(urgent: Boolean) {
        val tone = if (urgent) ToneGenerator.TONE_CDMA_ALERT_CALL_GUARD else ToneGenerator.TONE_PROP_NACK
        val duration = if (urgent) 180 else 90
        runCatching { ensureGenerator()?.startTone(tone, duration) }
    }

    fun release() {
        runCatching { toneGenerator?.release() }
        toneGenerator = null
    }
}
