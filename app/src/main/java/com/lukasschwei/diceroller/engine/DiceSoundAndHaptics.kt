package com.lukasschwei.diceroller.engine

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import java.util.concurrent.Executors
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

/**
 * Procedural dice impact clack synthesizer and throttled haptic feedback.
 */
class DiceSoundAndHaptics(context: Context) {

    @Volatile
    var soundEnabled: Boolean = true

    @Volatile
    var hapticsEnabled: Boolean = true

    private val audioExecutor = Executors.newSingleThreadExecutor()
    private val sampleRate = 22050
    private val variants: List<ShortArray>
    private val vibrator: Vibrator?
    private var lastHapticMs = 0L

    init {
        variants = listOf(920f, 1140f, 1360f, 1620f).mapIndexed { idx, freq ->
            buildClackSample(baseFreq = freq, seed = 42 + idx)
        }
        vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            vm?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    }

    fun playImpact(intensity: Float) {
        val clamped = intensity.coerceIn(0.15f, 1f)
        if (soundEnabled) {
            val sample = variants[Random.nextInt(variants.size)]
            audioExecutor.execute {
                playPcmSample(sample, clamped)
            }
        }
        if (hapticsEnabled) {
            val now = System.currentTimeMillis()
            if (now - lastHapticMs > 55L && clamped > 0.25f) {
                lastHapticMs = now
                vibrateImpact(clamped)
            }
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

    private fun playPcmSample(pcm: ShortArray, gain: Float) {
        val scaled = ShortArray(pcm.size) { i ->
            (pcm[i] * gain * 0.55f).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
        val minBuf = AudioTrack.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(scaled.size * 2)

        val track = runCatching {
            AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_GAME)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(sampleRate)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build()
                )
                .setBufferSizeInBytes(minBuf)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .build()
        }.getOrNull() ?: return

        runCatching {
            track.write(scaled, 0, scaled.size)
            track.play()
            Thread.sleep(45L)
            track.stop()
        }
        runCatching { track.release() }
    }

    private fun buildClackSample(baseFreq: Float, seed: Int): ShortArray {
        val rng = Random(seed)
        val count = (sampleRate * 0.036f).toInt()
        return ShortArray(count) { i ->
            val t = i.toFloat() / sampleRate.toFloat()
            val env = exp(-t * 155f)
            val tone = sin(2f * PI.toFloat() * baseFreq * t) * 0.65f +
                sin(2f * PI.toFloat() * (baseFreq * 1.72f) * t) * 0.35f
            val clickNoise = (rng.nextFloat() * 2f - 1f) * exp(-t * 280f) * 0.55f
            val sample = ((tone * env + clickNoise) * Short.MAX_VALUE * 0.7f).toInt()
            sample.coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt()).toShort()
        }
    }

    fun release() {
        audioExecutor.shutdownNow()
    }
}
