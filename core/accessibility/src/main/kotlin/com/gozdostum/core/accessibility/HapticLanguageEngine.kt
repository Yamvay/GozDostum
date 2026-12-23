package com.gozdostum.core.accessibility

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

enum class HapticPattern {
    TAB_SWITCH,
    LOCKED_SUCCESS,
    OBJECT_WARM_PING,
    OBSTACLE_CAUTION,
    OBSTACLE_URGENT,
    ERROR_FALLBACK,
    SOS_ALERT
}

/**
 * Standardized tactile vocabulary for GözDostum so blind users can recognize
 * navigation, lock-on, proximity, obstacle severity, and SOS states without audio.
 */
@Singleton
class HapticLanguageEngine @Inject constructor(
    @ApplicationContext private val context: Context
) {
    @Volatile
    var intensityScale: Float = 1.0f

    @Volatile
    var enabled: Boolean = true

    private val vibrator: Vibrator? by lazy {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            vm?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    }

    fun play(pattern: HapticPattern) {
        if (!enabled) return
        val v = vibrator ?: return
        if (!v.hasVibrator()) return

        val amp = (220 * intensityScale).toInt().coerceIn(40, 255)
        val lightAmp = (120 * intensityScale).toInt().coerceIn(30, 255)

        val effect = when (pattern) {
            HapticPattern.TAB_SWITCH ->
                VibrationEffect.createOneShot(28L, lightAmp)

            HapticPattern.LOCKED_SUCCESS ->
                VibrationEffect.createWaveform(
                    longArrayOf(0, 40, 55, 45),
                    intArrayOf(0, amp, 0, amp),
                    -1
                )

            HapticPattern.OBJECT_WARM_PING ->
                VibrationEffect.createOneShot(22L, lightAmp)

            HapticPattern.OBSTACLE_CAUTION ->
                VibrationEffect.createWaveform(
                    longArrayOf(0, 60, 70, 60),
                    intArrayOf(0, lightAmp, 0, amp),
                    -1
                )

            HapticPattern.OBSTACLE_URGENT ->
                VibrationEffect.createWaveform(
                    longArrayOf(0, 90, 45, 90, 45, 130),
                    intArrayOf(0, 255, 0, 255, 0, 255),
                    -1
                )

            HapticPattern.ERROR_FALLBACK ->
                VibrationEffect.createOneShot(240L, lightAmp)

            HapticPattern.SOS_ALERT ->
                VibrationEffect.createWaveform(
                    longArrayOf(0, 80, 60, 80, 60, 80, 120, 220, 60, 220, 60, 220),
                    intArrayOf(0, 255, 0, 255, 0, 255, 0, 255, 0, 255, 0, 255),
                    -1
                )
        }

        runCatching { v.vibrate(effect) }
    }

    fun cancel() {
        runCatching { vibrator?.cancel() }
    }
}
