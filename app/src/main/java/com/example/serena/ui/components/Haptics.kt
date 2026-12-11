package com.example.serena.ui.components

import android.os.Build
import android.view.HapticFeedbackConstants
import android.view.View

/** Vibración mínima, como las apps bien hechas: un "tic" suave al tocar y un "listo" al confirmar. */
fun View.hapticTick() {
    performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
}

fun View.hapticConfirm() {
    if (Build.VERSION.SDK_INT >= 30) performHapticFeedback(HapticFeedbackConstants.CONFIRM)
    else performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
}

/**
 * Vibra al ritmo del temblor de Seri durante un bloqueo, hasta que se llame a cancel().
 * Es un golpecito corto cada 170 ms (igual que el temblor de Seri). Devuelve una función para parar.
 */
fun startBlockVibration(context: android.content.Context): () -> Unit {
    val vibrator: android.os.Vibrator? = if (Build.VERSION.SDK_INT >= 31) {
        (context.getSystemService(android.content.Context.VIBRATOR_MANAGER_SERVICE) as? android.os.VibratorManager)?.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        context.getSystemService(android.content.Context.VIBRATOR_SERVICE) as? android.os.Vibrator
    }
    if (vibrator == null || !vibrator.hasVibrator()) return {}
    if (Build.VERSION.SDK_INT >= 26) {
        vibrator.vibrate(android.os.VibrationEffect.createWaveform(longArrayOf(0, 40, 130), intArrayOf(0, 120, 0), 0))
    } else {
        @Suppress("DEPRECATION")
        vibrator.vibrate(longArrayOf(0, 40, 130), 0)
    }
    return { vibrator.cancel() }
}
