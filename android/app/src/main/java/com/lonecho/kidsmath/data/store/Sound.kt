package com.lonecho.kidsmath.data.store

import android.content.Context
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

/** 音效 + 轻震动（ToneGenerator 系统提示音，无需音频文件）。 */
object Sound {
    private var tone: ToneGenerator? = null
    private var enabled = true

    fun init(context: Context) {
        enabled = context.getSharedPreferences("kids_math_settings", Context.MODE_PRIVATE).getBoolean("sound_on", true)
        if (tone == null) {
            try {
                tone = ToneGenerator(AudioManager.STREAM_MUSIC, 60)
            } catch (_: Exception) {
            }
        }
    }

    fun isEnabled(): Boolean = enabled

    fun correct(context: Context) {
        if (enabled) try { tone?.startTone(ToneGenerator.TONE_PROP_ACK, 120) } catch (_: Exception) {}
        vibrate(context, 15)
    }

    fun wrong(context: Context) {
        if (enabled) try { tone?.startTone(ToneGenerator.TONE_PROP_NACK, 180) } catch (_: Exception) {}
        vibrate(context, 60)
    }

    fun finish(context: Context) {
        if (enabled) try { tone?.startTone(ToneGenerator.TONE_CDMA_ALERT_CALL_GUARD, 200) } catch (_: Exception) {}
    }

    private fun vibrate(context: Context, ms: Long) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                vm?.defaultVibrator?.vibrate(VibrationEffect.createOneShot(ms, 80))
            } else {
                @Suppress("DEPRECATION")
                val v = context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
                v?.vibrate(VibrationEffect.createOneShot(ms, 80))
            }
        } catch (_: Exception) {
        }
    }
}
