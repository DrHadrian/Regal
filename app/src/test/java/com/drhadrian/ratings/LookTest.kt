package com.drhadrian.ratings

import com.drhadrian.ratings.ui.Corner
import com.drhadrian.ratings.ui.Frost
import com.drhadrian.ratings.ui.Look
import com.drhadrian.ratings.ui.lookFor
import com.drhadrian.ratings.ui.luma
import com.drhadrian.ratings.ui.veil
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.toArgb
import java.io.File
import kotlin.math.roundToInt
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Keeps the app in the look of the design system. When its tokens change, copy the new ones to src/test/resources and follow them. */
class LookTest {
    private val ui = File("src/main/java/com/drhadrian/ratings/ui")
    private val tokens = Json.parseToJsonElement(File("src/test/resources/tokens.json").readText()).jsonObject

    private fun JsonObject.text(name: String) = (getValue(name) as JsonPrimitive).content

    /** "#161618@0.07", as it is written in the tokens. */
    private fun written(color: Color): String {
        val rgb = "#%06X".format(color.copy(alpha = 1f).toArgb() and 0xFFFFFF)
        return if (color.alpha == 1f) rgb else "$rgb@${(color.alpha * 100).roundToInt() / 100.0}"
    }

    @Test
    fun `colours and glass are those of the design system`() {
        for ((mode, dark) in listOf("light" to false, "dark" to true)) {
            val want = tokens.getValue(mode).jsonObject
            val look: Look = lookFor(dark)
            val glass = { name: String, frost: Frost, own: String -> listOf("glass.$name.fill" to written(frost.fill), "glass.$name.blur" to frost.blur.value.roundToInt().toString(), "glass.${own}saturation" to frost.saturation.toString(), "glass.${own}brightness" to frost.brightness.toString()) }
            val have = listOf(
                "color.background.page" to look.page, "color.surface.raised" to look.raised, "color.fill.neutral" to look.neutral, "color.fill.track" to look.track, "color.text.default" to look.text,
                "color.text.muted" to look.muted, "color.outline.hairline" to look.hairline, "color.outline.divider" to look.divider, "color.scrim.card" to look.scrim, "color.tint.accent" to look.app.accent,
                "color.tint.on-accent" to look.app.onAccent, "color.tint.container" to look.app.container, "color.tint.on-container" to look.app.onContainer, "glass.chip.outline" to look.chipLine, "glass.seam.fill" to look.seam,
            ).map { it.first to written(it.second) } + glass("panel", look.panel, "") + glass("header", look.header, "") + glass("bar", look.bar, "") + glass("card", look.card, "") + glass("chip", look.chip, "chip.")
            for ((name, value) in have) assertEquals("$mode $name", want.text(name).uppercase().replace("@0.10", "@0.1"), value.uppercase())
        }
    }

    @Test
    fun `corners get smaller by half of the space around them`() {
        assertEquals(listOf(40f, 32f, 28f, 28f, 24f), listOf(Corner.screen, Corner.panel, Corner.inCard, Corner.onPicture, Corner.inPanel).map { it.value })
        assertEquals("page margin 16", Corner.screen.value - 8, Corner.panel.value)
        assertEquals("card margin 24", Corner.screen.value - 12, Corner.inCard.value)
        assertEquals("8 on a picture", Corner.panel.value - 4, Corner.onPicture.value)
        assertEquals("16 in a panel", Corner.panel.value - 8, Corner.inPanel.value)
        assertEquals("a strip has 12 around its button", Corner.strip.value - 6, Corner.inStrip.value)
        assertEquals("4 in a day", listOf(Corner.small.value - 2, Corner.inSmall.value - 2), listOf(Corner.inSmall.value, Corner.onSmall.value))
    }

    @Test
    fun `the window has the colour of the page`() {
        val page = { folder: String -> Regex("""name="page">(#\w+)<""").find(File("src/main/res/$folder/colors.xml").readText())!!.groupValues[1] }
        assertEquals(written(lookFor(false).page), page("values"))
        assertEquals(written(lookFor(true).page), page("values-night"))
    }

    private fun lines(but: Set<String>) = ui.walk().filter { it.extension == "kt" && it.name !in but }.flatMap { file -> file.readLines().mapIndexed { i, line -> "${file.name}:${i + 1}" to line } }

    @Test
    fun `no screen brings colours, text sizes, fonts or round corners of its own`() {
        val rules = listOf(
            Regex("""Color\(0x|Color\.(?!Transparent\b|Unspecified\b)[A-Z]""") to "a colour; use LocalLook or LocalTint",
            Regex("""\b\d+(\.\d+)?\.sp\b""") to "a text size; use Type",
            Regex("""FontFamily\(|FontFamily\.[A-Z]""") to "a font; use Type",
            Regex("""dynamic(Light|Dark)ColorScheme""") to "the phone's own colours",
            Regex("""RoundedCornerShape|CircleShape""") to "a corner without the soft curve; use Soft",
        )
        val found = lines(setOf("Colors.kt", "Theme.kt")).flatMap { (place, line) -> rules.filter { it.first.containsMatchIn(line) }.map { "$place ${it.second}" } }.toList()
        assertEquals(emptyList<String>(), found)
    }

    @Test
    fun `no text is written into a screen`() {
        val found = lines(emptySet()).filter { (_, line) -> Regex("""\b(Label|TintButton|SmallButton|GreyButton|Empty|SectionTitle|PageTitle)\(\s*"[^"$]*[a-zA-Z]{2}""").containsMatchIn(line) }.map { it.first }.toList()
        assertEquals(emptyList<String>(), found)
    }

    @Test
    fun `every score can be read on the plain page`() {
        for (dark in listOf(false, true)) for (score in 0..HIGHEST) {
            val ink = hueOf(score).let { hsl(it, if (dark) 62 else 68, inkLightness(it, dark)) }
            val value = contrast(ink, lookFor(dark).page.toArgb())
            assertTrue("$score $dark: $value", value >= 4.5)
        }
    }

    @Test
    fun `text on glass can be read over every colour, and most pictures stay as they are`() {
        val steps = (0..255 step 15).map { it / 255f }
        for (dark in listOf(false, true)) {
            val look = lookFor(dark)
            for ((name, frost) in listOf("panel" to look.panel, "header" to look.header, "bar" to look.bar, "card" to look.card)) {
                val (slope, start) = veil(frost.limit!!, dark)
                for (red in steps) for (green in steps) for (blue in steps) {
                    val grey = luma(Color(red, green, blue))
                    val part = { one: Float -> ((grey + frost.saturation * (one - grey)) * frost.brightness).coerceIn(0f, 1f) }
                    val seen = Color(part(red), part(green), part(blue))
                    val over = Color(if (dark) 0f else 1f, if (dark) 0f else 1f, if (dark) 0f else 1f, (slope * luma(seen) + start).coerceIn(0f, 1f))
                    val glass = frost.fill.compositeOver(over.compositeOver(seen))
                    for ((where, ground) in listOf("plain" to glass, "field" to look.neutral.compositeOver(glass))) {
                        val value = contrast(look.text.toArgb(), ground.toArgb())
                        assertTrue("$name $where over $red $green $blue, dark $dark: $value", value >= 4.5)
                    }
                }
                // The colour of a button is worked out without the screen, but from the same glass.
                if (dark && name == "panel") for (red in steps) for (blue in steps) {
                    val grey = luma(Color(red, 0.5f, blue))
                    val part = { one: Float -> ((grey + frost.saturation * (one - grey)) * frost.brightness).coerceIn(0f, 1f) }
                    val seen = Color(part(red), part(0.5f), part(blue))
                    val glass = frost.fill.compositeOver(Color(0f, 0f, 0f, (slope * luma(seen) + start).coerceIn(0f, 1f)).compositeOver(seen))
                    assertEquals(lch(glass.toArgb()).lightness, lch(underGlass(Color(red, 0.5f, blue).toArgb())).lightness, 0.6)
                }
                // The teal of an album in the design keeps its colour in white.
                if (!dark && name == "panel") assertTrue(slope * luma(Color(0.14f, 0.29f, 0.29f)) * frost.brightness + start <= 0f)
            }
        }
    }

    @Test
    fun `the orange on dark glass stands out from the grey beside it`() {
        val look = lookFor(true)
        val grey = look.neutral.compositeOver(look.card.fill.copy(alpha = 1f)).toArgb()
        assertTrue(lch(look.onCard.container.toArgb()).lightness - lch(grey).lightness > 0)
        assertTrue(contrast(look.onCard.container.toArgb(), look.onCard.onContainer.toArgb()) >= 4.5)
    }
}
