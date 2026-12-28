package com.drhadrian.ratings.ui

import android.view.View
import androidx.core.view.HapticFeedbackConstantsCompat
import androidx.core.view.ViewCompat

/**
 * What can be felt, and for what. Google and Apple agree on the rule: one meaning for each feeling, and nothing for plain buttons and pages.
 * The phone's own setting for touch feedback decides whether anything is felt; older phones get the nearest feeling they have.
 */
private fun View.feel(constant: Int) {
    ViewCompat.performHapticFeedback(this, constant)
}

/** A step of the slider; whole numbers are a little stronger. */
fun View.step(value: Int) = feel(if (value % 10 == 0) HapticFeedbackConstantsCompat.CONTEXT_CLICK else HapticFeedbackConstantsCompat.CLOCK_TICK)

/** One of a few choices: an entry of the bar, a filter, a day, a month, a season. */
fun View.choose() = feel(HapticFeedbackConstantsCompat.SEGMENT_TICK)

/** Something is on now, or off. */
fun View.toggle(on: Boolean) = feel(if (on) HapticFeedbackConstantsCompat.TOGGLE_ON else HapticFeedbackConstantsCompat.TOGGLE_OFF)

/** A swipe has gone far enough that letting go does something, or has gone back. */
fun View.threshold(far: Boolean) = feel(if (far) HapticFeedbackConstantsCompat.GESTURE_THRESHOLD_ACTIVATE else HapticFeedbackConstantsCompat.GESTURE_THRESHOLD_DEACTIVATE)

/** Something was saved. */
fun View.confirm() = feel(HapticFeedbackConstantsCompat.CONFIRM)

/** Something was taken away, or taken back. */
fun View.takeBack() = feel(HapticFeedbackConstantsCompat.CONTEXT_CLICK)
