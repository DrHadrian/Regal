package com.drhadrian.ratings.ui

import androidx.compose.ui.graphics.Color

/** The colours of the design system. LookTest compares them with its tokens; nothing else in the app has a colour of its own. */
internal object Light {
    val page = Color(0xFFFFFFFF)
    val raised = Color(0xFFF3F3F5)
    val text = Color(0xFF161618)
    val muted = Color(0xFF62626A)
    val divider = Color(0xFFE3E3E7)
    val accent = Color(0xFFB93A12)
    val onAccent = Color(0xFFFFFFFF)
    val container = Color(0xFFFBE3DA)
    val onContainer = Color(0xFF7A2408)
    val glass = Color(0xFFFFFFFF)
}

internal object Dark {
    val page = Color(0xFF111113)
    val raised = Color(0xFF1D1D20)
    val text = Color(0xFFFFFFFF)
    val muted = Color(0xFFB4B4BA)
    val divider = Color(0xFF2E2E33)
    val accent = Color(0xFFFF9A76)
    val onAccent = Color(0xFF3B1003)
    val container = Color(0xFF4A2417)
    val onContainer = Color(0xFFFFD9CB)

    /** One step lighter, for the glass of a card, on which the other one can hardly be seen. */
    val containerOnCard = Color(0xFF5F2E1D)
    val panel = Color(0xFF242428)
    val bar = Color(0xFF18181C)
}

internal val Black = Color(0xFF000000)
internal val White = Color(0xFFFFFFFF)
