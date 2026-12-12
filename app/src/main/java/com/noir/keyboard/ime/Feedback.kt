package com.noir.keyboard.ime

import android.content.Context
import android.media.AudioManager
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import com.noir.keyboard.core.settings.KeyboardConfig
import com.noir.keyboard.ime.keyboard.KeyCode

/** Звук и вибрация при нажатии с учётом громкости и силы из настроек. */
class Feedback(context: Context) {
    private val audio: AudioManager? = context.getSystemService(AudioManager::class.java)
    private val vibrator: Vibrator? =
        if (Build.VERSION.SDK_INT >= 31) context.getSystemService(VibratorManager::class.java)?.defaultVibrator
        else context.getSystemService(Vibrator::class.java)

    fun perform(code: KeyCode, cfg: KeyboardConfig) {
        playSound(code, cfg.sound, cfg.soundVolume)
        vibrate(cfg.vibrate, cfg.vibrationStrength)
    }

    fun playSound(code: KeyCode, enabled: Boolean, volume: Int) {
        if (!enabled || volume <= 0) return
        val fx = when (code) {
            KeyCode.DELETE -> AudioManager.FX_KEYPRESS_DELETE
            KeyCode.SPACE -> AudioManager.FX_KEYPRESS_SPACEBAR
            KeyCode.ENTER -> AudioManager.FX_KEYPRESS_RETURN
            else -> AudioManager.FX_KEYPRESS_STANDARD
        }
        audio?.playSoundEffect(fx, (volume / 100f).coerceIn(0.01f, 1f))
    }

    fun vibrate(enabled: Boolean, strength: Int) {
        if (!enabled || strength <= 0) return
        val v = vibrator ?: return
        if (!v.hasVibrator()) return
        val duration = (6 + strength * 0.24).toLong()
        val amplitude = if (v.hasAmplitudeControl()) (strength * 2.55).toInt().coerceIn(1, 255)
        else VibrationEffect.DEFAULT_AMPLITUDE
        try {
            v.vibrate(VibrationEffect.createOneShot(duration, amplitude))
        } catch (_: Exception) {
        }
    }
}
