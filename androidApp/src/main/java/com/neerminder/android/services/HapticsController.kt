package com.neerminder.android.services

import android.content.Context
import android.os.VibrationEffect
import android.os.VibratorManager

object HapticsController {

    private fun vibrator(context: Context) =
        (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)?.defaultVibrator

    fun playPourSplash(context: Context, enabled: Boolean) {
        if (!enabled) return
        val v = vibrator(context) ?: return
        val effect = VibrationEffect.createWaveform(longArrayOf(0, 22, 48, 35), intArrayOf(0, 120, 0, 200), -1)
        runCatching { v.vibrate(effect) }
    }

    fun playGoalCelebration(context: Context, enabled: Boolean) {
        if (!enabled) return
        val v = vibrator(context) ?: return
        val effect = VibrationEffect.createWaveform(longArrayOf(0, 30, 50, 40, 50, 70), intArrayOf(0, 160, 0, 200, 0, 255), -1)
        runCatching { v.vibrate(effect) }
    }

    fun playOverhydrationWarning(context: Context, enabled: Boolean) {
        if (!enabled) return
        val v = vibrator(context) ?: return
        val effect = VibrationEffect.createWaveform(longArrayOf(0, 80, 60, 80), intArrayOf(0, 220, 0, 220), -1)
        runCatching { v.vibrate(effect) }
    }

    fun playLightTap(context: Context, enabled: Boolean) {
        if (!enabled) return
        val v = vibrator(context) ?: return
        runCatching { v.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_CLICK)) }
    }
}
