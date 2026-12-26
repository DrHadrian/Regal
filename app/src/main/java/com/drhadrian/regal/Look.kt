package com.drhadrian.regal

import kotlin.math.pow

/** The two inks on a spine: whichever can be read better. */
private const val CREAM = 0xFFF7EFE6.toInt()
private const val DARK = 0xFF1D140E.toInt()

/** For albums without a cover. */
private val SPINES = listOf(0xFFB4522A, 0xFF0E4A52, 0xFF5B1F3A, 0xFF2B5A9A, 0xFF2F6B4A, 0xFFE09A55, 0xFF22335E, 0xFFD3AE7E).map { it.toInt() }

fun spineFor(text: String): Int = SPINES[Math.floorMod(text.hashCode(), SPINES.size)]

data class Spine(val ground: Int, val ink: Int)

/** A spine in this colour whose lettering can always be read (contrast 4.5 or more). */
fun spine(color: Int): Spine {
    var ground = color or (0xFF shl 24)
    val ink = if (contrast(CREAM, ground) >= contrast(DARK, ground)) CREAM else DARK
    while (contrast(ink, ground) < 4.5) ground = toward(ground, if (ink == CREAM) 0 else 255)
    return Spine(ground, ink)
}

private fun toward(color: Int, end: Int): Int {
    val part = { shift: Int -> val v = color ushr shift and 0xFF; (v + (end - v) * 0.08 + if (end > v) 0.999 else 0.0).toInt().coerceIn(0, 255) shl shift }
    return (0xFF shl 24) or part(16) or part(8) or part(0)
}

/** The colour of a song on a mix, always a little apart from the paper of the sleeve. */
fun stripe(color: Int, paper: Int): Int {
    var stripe = color or (0xFF shl 24)
    while (contrast(stripe, paper) < 1.3) stripe = toward(stripe, 0)
    return stripe
}

fun contrast(a: Int, b: Int): Double {
    val (light, dark) = listOf(luminance(a), luminance(b)).sortedDescending()
    return (light + 0.05) / (dark + 0.05)
}

private fun luminance(color: Int): Double {
    val (r, g, b) = listOf(16, 8, 0).map { (color ushr it and 0xFF) / 255.0 }.map { if (it <= 0.04045) it / 12.92 else ((it + 0.055) / 1.055).pow(2.4) }
    return 0.2126 * r + 0.7152 * g + 0.0722 * b
}

/** The colour a cover is remembered by: a common one, and rather a strong one than a grey one. */
fun mainColor(pixels: IntArray): Int {
    class Bucket { var weight = 0.0; var r = 0L; var g = 0L; var b = 0L; var n = 0 }
    val buckets = HashMap<Int, Bucket>()
    for (pixel in pixels) {
        val r = pixel ushr 16 and 0xFF
        val g = pixel ushr 8 and 0xFF
        val b = pixel and 0xFF
        val high = maxOf(r, g, b)
        val saturation = if (high == 0) 0.0 else (high - minOf(r, g, b)).toDouble() / high
        buckets.getOrPut((r shr 5 shl 6) or (g shr 5 shl 3) or (b shr 5)) { Bucket() }.apply {
            weight += 1 + 1.5 * saturation * high / 255
            this.r += r; this.g += g; this.b += b; n++
        }
    }
    val best = buckets.values.maxByOrNull { it.weight } ?: return SPINES[0]
    return (0xFF shl 24) or ((best.r / best.n).toInt() shl 16) or ((best.g / best.n).toInt() shl 8) or (best.b / best.n).toInt()
}

/** How wide a spine stands on the shelf, in dp: the longer the album, the wider. */
fun spineWidth(seconds: Int): Int = when {
    seconds < 45 * 60 -> 40
    seconds < 60 * 60 -> 44
    seconds < 75 * 60 -> 48
    else -> 52
}
