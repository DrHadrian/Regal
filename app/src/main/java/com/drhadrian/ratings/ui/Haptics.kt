package com.drhadrian.ratings.ui

import android.view.HapticFeedbackConstants
import android.view.View

// The phone's own setting for touch feedback decides whether anything is felt.

/** A step of the slider; whole numbers are a little stronger. */
fun View.step(value: Int) {
    performHapticFeedback(if (value % 10 == 0) HapticFeedbackConstants.CONTEXT_CLICK else HapticFeedbackConstants.CLOCK_TICK)
}

/** Something was saved. */
fun View.confirm() {
    performHapticFeedback(HapticFeedbackConstants.CONFIRM)
}
