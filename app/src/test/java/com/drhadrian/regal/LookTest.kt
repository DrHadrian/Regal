package com.drhadrian.regal

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Keeps the app in one look: one set of colours, text sizes and corners. */
class LookTest {
    private val ui = File("src/main/java/com/drhadrian/regal/ui")
    private val res = File("src/main/res")
    private val colors = File(ui, "Colors.kt").readText()

    private fun ours(mode: String) = Regex("val (\\w+) = Color\\(0xFF(\\w{6})\\)").findAll(colors.substringAfter("internal object $mode").substringBefore("\n}")).associate { it.groupValues[1] to it.groupValues[2].toInt(16) }

    @Test
    fun `all text can be read`() {
        val pairs = listOf("ink", "ink2", "muted", "accent", "error").flatMap { text -> listOf("paper", "paper2").map { text to it } } +
            listOf("ink" to "paper3", "ink2" to "paper3", "onAccent" to "accent", "onCont" to "cont", "paper" to "ink", "paper" to "error")
        for (mode in listOf("Light", "Dark")) for ((text, ground) in pairs) {
            val value = contrast(ours(mode).getValue(text), ours(mode).getValue(ground))
            assertTrue("$mode: $text on $ground is $value", value >= 4.5)
        }
    }

    @Test
    fun `every spine can be read`() {
        for (r in 0..255 step 15) for (g in 0..255 step 15) for (b in 0..255 step 15) {
            val spine = spine((r shl 16) or (g shl 8) or b)
            assertTrue("$r $g $b on a mix", contrast(stripe((r shl 16) or (g shl 8) or b, 0xEFE8D8), 0xEFE8D8) >= 1.3)
            assertTrue("$r $g $b", contrast(spine.ink, spine.ground) >= 4.5)
        }
    }

    @Test
    fun `the window has the colour of the theme`() {
        val paper = { folder: String -> Regex("""name="paper">#(\w+)<""").find(File(res, "$folder/colors.xml").readText())!!.groupValues[1].toInt(16) }
        assertEquals(ours("Light").getValue("paper"), paper("values"))
        assertEquals(ours("Dark").getValue("paper"), paper("values-night"))
    }

    @Test
    fun `no screen brings colours, sizes, fonts, corners or shadows of its own`() {
        val rules = listOf(
            Regex("""Color\(0x|Color\.(?!Transparent\b|Unspecified\b)[A-Z]""") to "a colour; use MaterialTheme.colorScheme",
            Regex("""\b\d+(\.\d+)?\.sp\b""") to "a text size; use MaterialTheme.typography or Printed",
            Regex("""FontFamily\(|FontFamily\.[A-Z]""") to "a font; use the theme",
            Regex("""dynamic(Light|Dark)ColorScheme""") to "the phone's own colours",
        )
        val shared = Regex("""\.shadow\(|Brush\.|RoundedCornerShape\(\d""") to "a shadow, gradient or corner; use Board, Sleeve or Corner"
        val found = ui.walk().filter { it.extension == "kt" && it.name !in setOf("Colors.kt", "Theme.kt") }.flatMap { file ->
            val all = if (file.name in setOf("Parts.kt", "Sleeves.kt")) rules else rules + shared
            file.readLines().withIndex().flatMap { (i, line) -> all.filter { it.first.containsMatchIn(line) }.map { "${file.name}:${i + 1} ${it.second}" } }
        }.toList()
        assertEquals(emptyList<String>(), found)
    }

    @Test
    fun `no text is written into a screen`() {
        val found = ui.walk().filter { it.extension == "kt" }.flatMap { file ->
            file.readLines().withIndex().filter { (_, line) -> Regex("""\bText\(\s*"[^"$]*[a-zA-Z]{2}""").containsMatchIn(line) }.map { "${file.name}:${it.index + 1}" }
        }.toList()
        assertEquals(emptyList<String>(), found)
    }

    @Test
    fun `German and English say the same things`() {
        val all = { folder: String -> Regex("""<(string|plurals) name="(\w+)"([^>]*)>([\s\S]*?)</\1>""").findAll(File(res, "$folder/strings.xml").readText()).toList() }
        val en = all("values").filter { "translatable=\"false\"" !in it.groupValues[3] }.associate { it.groupValues[2] to it.groupValues[4] }
        val de = all("values-de").associate { it.groupValues[2] to it.groupValues[4] }
        assertEquals(en.keys.sorted(), de.keys.sorted())
        val holes = { text: String -> Regex("""%(\d+\$)?[sd]""").findAll(text).map { it.value }.toSortedSet() }
        for ((key, text) in en) assertEquals(key, holes(text), holes(de.getValue(key)))
        assertEquals("German says du", emptyList<String>(), de.filterValues { Regex("""\b(Sie|Ihnen|Ihre?n?)\b""").containsMatchIn(it) }.keys.toList())
    }
}
