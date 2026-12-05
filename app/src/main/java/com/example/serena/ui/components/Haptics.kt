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
