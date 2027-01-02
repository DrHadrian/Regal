package com.drhadrian.ratings

import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cbrt
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.serialization.Serializable

/** A colour as people see it: lightness 0 to 100, strength, and hue in degrees. */
data class Lch(val lightness: Double, val chroma: Double, val hue: Double)

/**
 * What is remembered of a picture: its main colour, how light it is where the title panel lies, and how light the panel's dark glass gets there.
 * [glass] is missing in what versions before 0.4.5 have saved.
 */
@Serializable
data class Seed(val hue: Double, val chroma: Double, val ground: Double, val glass: Double? = null)

/** The four colours of everything that can be pressed or is selected, as ARGB. */
data class Four(val accent: Int, val onAccent: Int, val container: Int, val onContainer: Int)

private fun linear(v: Double) = if (v <= 0.04045) v / 12.92 else ((v + 0.055) / 1.055).pow(2.4)
private fun curved(v: Double) = if (v <= 0.0031308) v * 12.92 else 1.055 * v.pow(1 / 2.4) - 0.055
private fun f(t: Double) = if (t > 216.0 / 24389) cbrt(t) else (24389.0 / 27 * t + 16) / 116
private fun inverse(t: Double) = if (t > 6.0 / 29) t * t * t else (116 * t - 16) * 27 / 24389

private const val WHITE_X = 0.95047
private const val WHITE_Z = 1.08883

fun lch(color: Int): Lch {
    val r = linear((color shr 16 and 0xFF) / 255.0)
    val g = linear((color shr 8 and 0xFF) / 255.0)
    val b = linear((color and 0xFF) / 255.0)
    val x = f((0.4124564 * r + 0.3575761 * g + 0.1804375 * b) / WHITE_X)
    val y = f(0.2126729 * r + 0.7151522 * g + 0.0721750 * b)
    val z = f((0.0193339 * r + 0.1191920 * g + 0.9503041 * b) / WHITE_Z)
    val a = 500 * (x - y)
    val bb = 200 * (y - z)
    return Lch(116 * y - 16, hypot(a, bb), (atan2(bb, a) * 180 / PI + 360) % 360)
}

/** The colour, or the strongest one with this lightness and hue that a screen can show. */
fun color(lightness: Double, chroma: Double, hue: Double): Int {
    var strength = chroma
    while (true) {
        val rgb = rgb(lightness, strength, hue)
        if (strength <= 0 || rgb.all { it > -0.0005 && it < 1.0005 }) {
            val part = { v: Double -> (v.coerceIn(0.0, 1.0) * 255).roundToInt() }
            return (0xFF shl 24) or (part(rgb[0]) shl 16) or (part(rgb[1]) shl 8) or part(rgb[2])
        }
        strength -= 0.5
    }
}

private fun rgb(lightness: Double, chroma: Double, hue: Double): List<Double> {
    val angle = hue * PI / 180
    val fy = (lightness + 16) / 116
    val x = inverse(fy + chroma * cos(angle) / 500) * WHITE_X
    val y = inverse(fy)
    val z = inverse(fy - chroma * sin(angle) / 200) * WHITE_Z
    return listOf(
        curved(3.2404542 * x - 1.5371385 * y - 0.4985314 * z),
        curved(-0.9692660 * x + 1.8760108 * y + 0.0415560 * z),
        curved(0.0556434 * x - 0.2040259 * y + 1.0572252 * z),
    )
}

/**
 * Finds the main colour of a picture: of all colours that are neither grey nor nearly black or white, the hue that covers the most.
 * [pixels] are its rows, [width] pixels each.
 */
fun seedOf(pixels: IntArray, width: Int): Seed? {
    if (pixels.isEmpty() || width <= 0) return null
    val colors = pixels.map(::lch)
    // The title panel lies over the lower part.
    val below = pixels.drop(pixels.size * 6 / 10)
    val ground = colors.drop(colors.size * 6 / 10).map { it.lightness }.average()
    // The brighter half counts: a button that stands out there stands out everywhere.
    val glass = below.map { lch(underGlass(it)).lightness }.sortedDescending().let { it.take((it.size + 1) / 2) }.average()
    val strong = colors.filter { it.chroma >= 12 && it.lightness in 15.0..85.0 }
    val hues = 36
    val slices = strong.groupBy { (it.hue / 360 * hues).toInt() % hues }
    val around = { i: Int -> listOf(i - 1, i, i + 1).flatMap { slices[Math.floorMod(it, hues)].orEmpty() } }
    val main = (0 until hues).map(around).maxByOrNull { it.size }.orEmpty()
    if (main.size < colors.size * 0.05) return null
    val x = main.sumOf { it.chroma * cos(it.hue * PI / 180) } / main.size
    val y = main.sumOf { it.chroma * sin(it.hue * PI / 180) } / main.size
    return Seed((atan2(y, x) * 180 / PI + 360) % 360, hypot(x, y).coerceIn(18.0, 45.0), ground, glass)
}

/** A colour as it is seen through the title panel in near black: stronger, darker, veiled where it is too bright, and with the panel's own colour on top. */
fun underGlass(color: Int): Int {
    val parts = listOf(color shr 16 and 0xFF, color shr 8 and 0xFF, color and 0xFF).map { it / 255.0 }
    val bright = { all: List<Double> -> 0.213 * all[0] + 0.715 * all[1] + 0.072 * all[2] }
    val grey = bright(parts)
    val seen = parts.map { ((grey + 1.6 * (it - grey)) * 0.72).coerceIn(0.0, 1.0) }
    val own = listOf(0x24, 0x24, 0x28).map { it / 255.0 }
    val limit = (90 / 255.0 - bright(own) * 0.4) / 0.6
    val veil = ((bright(seen) - limit) / limit).coerceIn(0.0, 1.0)
    return seen.zip(own) { one, fill -> ((one * (1 - veil) * 0.6 + fill * 0.4) * 255).roundToInt() }.let { (r, g, b) -> (0xFF shl 24) or (r shl 16) or (g shl 8) or b }
}

/** Works out the four colours for a page (design system, "Take a tint from a picture"). */
fun fourOf(seed: Seed, dark: Boolean): Four {
    val c = seed.chroma
    if (!dark) return Four(color(40.0, c, seed.hue), 0xFFFFFFFF.toInt(), color(91.0, c * 0.5, seed.hue), color(20.0, c * 0.65, seed.hue))
    // On dark glass over a light or similar picture the button would vanish, so it is lifted.
    val glass = seed.glass ?: (seed.ground * 0.72 * 0.6 + 15 * 0.4)
    val lifted = (glass + 9).coerceIn(25.0, 49.0)
    // On the lightest buttons the words have to be white, or nearly.
    return Four(color(82.0, c * 0.95, seed.hue), color(17.0, c * 0.65, seed.hue), color(lifted, c * 0.75, seed.hue), if (lifted > 41) color(99.0, c * 0.05, seed.hue) else color(91.0, c * 0.6, seed.hue))
}

/** The hue of a score: red up to 4.5, green from 9 on. */
fun hueOf(score: Int): Int {
    val t = ((score / 10.0 - 4.5) / 4.5).coerceIn(0.0, 1.0)
    return (t.pow(1.2) * 145).roundToInt()
}

/** Lightness in percent of a coloured number on the plain page. */
fun inkLightness(hue: Int, dark: Boolean): Int = when {
    dark -> 70
    hue < 60 -> (44 - hue / 60.0 * 17).roundToInt()
    else -> (27 + (hue - 60) / 85.0 * 4).roundToInt()
}

/** Hue, saturation and lightness as CSS counts them. */
fun hsl(hue: Int, saturation: Int, lightness: Int): Int {
    val s = saturation / 100.0
    val l = lightness / 100.0
    val a = s * minOf(l, 1 - l)
    val part = { n: Int ->
        val k = (n + hue / 30.0) % 12
        ((l - a * maxOf(-1.0, minOf(k - 3, 9 - k, 1.0))) * 255).roundToInt()
    }
    return (0xFF shl 24) or (part(0) shl 16) or (part(8) shl 8) or part(4)
}

fun contrast(a: Int, b: Int): Double {
    val light = { c: Int -> 0.2126729 * linear((c shr 16 and 0xFF) / 255.0) + 0.7151522 * linear((c shr 8 and 0xFF) / 255.0) + 0.0721750 * linear((c and 0xFF) / 255.0) }
    val (high, low) = listOf(light(a), light(b)).sortedDescending()
    return (high + 0.05) / (low + 0.05)
}
