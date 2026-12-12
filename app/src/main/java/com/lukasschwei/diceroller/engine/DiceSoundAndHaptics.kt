package com.lukasschwei.diceroller.engine

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

/**
 * Throttled haptic feedback for 3D dice collisions and settling.
 */
class DiceSoundAndHaptics(context: Context) {

    @Volatile
    var hapticsEnabled: Boolean = true

    private val vibrator: Vibrator?
    private var lastHapticMs = 0L

    init {
        vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            vm?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    }

    fun playImpact(intensity: Float) {
        if (!hapticsEnabled) return
        val clamped = intensity.coerceIn(0.15f, 1f)
        val now = System.currentTimeMillis()
        if (now - lastHapticMs > 55L && clamped > 0.25f) {
            lastHapticMs = now
            vibrateImpact(clamped)
        }
    }

    fun playSettleChime() {
        if (hapticsEnabled) {
            vibrateImpact(0.35f, durationMs = 18L)
        }
    }

    private fun vibrateImpact(intensity: Float, durationMs: Long = 12L) {
        val vib = vibrator ?: return
        if (!vib.hasVibrator()) return
        val amp = (intensity * 140f).toInt().coerceIn(20, 180)
        runCatching {
            vib.vibrate(VibrationEffect.createOneShot(durationMs, amp))
        }
    }

    fun release() = Unit
}
