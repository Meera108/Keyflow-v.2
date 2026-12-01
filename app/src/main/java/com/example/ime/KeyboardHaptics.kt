package com.example.ime

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.HapticFeedbackConstants
import android.view.View

object KeyboardHaptics {

    fun vibrateKey(
        context: Context,
        view: View?,
        enabled: Boolean,
        strengthMs: Int
    ) {
        if (!enabled || strengthMs <= 0) return
        val duration = strengthMs.coerceIn(4, 60).toLong()

        val vibrator = resolveVibrator(context)
        if (vibrator != null && vibrator.hasVibrator()) {
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    val amplitude = if (vibrator.hasAmplitudeControl()) {
                        // Scale amplitude smoothly from soft (50) to full (255) across 4..60ms
                        (40 + ((duration - 4) * 215 / 56)).toInt().coerceIn(40, 255)
                    } else {
                        VibrationEffect.DEFAULT_AMPLITUDE
                    }
                    vibrator.vibrate(VibrationEffect.createOneShot(duration, amplitude))
                } else {
                    @Suppress("DEPRECATION")
                    vibrator.vibrate(duration)
                }
                return
            } catch (_: Throwable) {
                // Fall back to view haptic feedback if hardware vibrator fails
            }
        }

        view?.performHapticFeedback(
            HapticFeedbackConstants.KEYBOARD_TAP,
            HapticFeedbackConstants.FLAG_IGNORE_VIEW_SETTING
        )
    }

    private fun resolveVibrator(context: Context): Vibrator? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val manager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            manager?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    }
}
