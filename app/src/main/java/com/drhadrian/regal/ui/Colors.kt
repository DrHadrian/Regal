package com.drhadrian.regal.ui

import androidx.compose.ui.graphics.Color

/** All colours of the app. LookTest checks that every text on them can be read. */
internal object Light {
    val paper = Color(0xFFF7F5F3)
    val paper2 = Color(0xFFEDE8E3)
    val paper3 = Color(0xFFDFD7CF)
    val ink = Color(0xFF231A14)
    val ink2 = Color(0xFF4D4037)
    val muted = Color(0xFF6A5C51)
    val rule = Color(0xFFD5CBC1)
    val accent = Color(0xFFA4481D)
    val onAccent = Color(0xFFFFFFFF)
    val cont = Color(0xFFF2D3C0)
    val onCont = Color(0xFF742F0F)
    val error = Color(0xFFA32A1C)
    val board = Color(0xFFB58C66)
    val boardTop = Color(0xFFD2AE8A)
}

internal object Dark {
    val paper = Color(0xFF261D17)
    val paper2 = Color(0xFF33281F)
    val paper3 = Color(0xFF45372C)
    val ink = Color(0xFFF4EBE1)
    val ink2 = Color(0xFFD3C5B7)
    val muted = Color(0xFFB0A192)
    val rule = Color(0xFF4C3D31)
    val accent = Color(0xFFEE9A66)
    val onAccent = Color(0xFF2A1206)
    val cont = Color(0xFF6A3F28)
    val onCont = Color(0xFFFFD6BB)
    val error = Color(0xFFFFA08E)
    val board = Color(0xFF6B4730)
    val boardTop = Color(0xFF94694A)
}

/** Light from the top left on the edge of a sleeve. */
internal val EdgeLight = Color(0x1AFFFFFF)
internal val EdgeShade = Color(0x2E000000)

/** The paper and the ink of the sleeves that mixes get. */
internal val MixPaper = Color(0xFFEFE8D8)
internal val MixInk = Color(0xFF2A1D14)
