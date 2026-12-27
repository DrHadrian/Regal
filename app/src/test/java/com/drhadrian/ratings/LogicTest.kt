package com.drhadrian.ratings

import java.time.LocalDate
import java.time.YearMonth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Numbers, colours, and what is worked out from a library. */
class LogicTest {
    private val today = LocalDate.of(2026, 12, 28)
    private fun day(ago: Long) = today.minusDays(ago).toEpochDay()
    private fun hex(color: Int) = "#%06X".format(color and 0xFFFFFF)

    private val album = Title("a", Kind.Music, "Low Tide", parts = listOf(Part("a1", "One", 1), Part("a2", "Two", 2)))
    private val film = Title("f", Kind.Film, "North")
    private val series = Title("s", Kind.Series, "Shift", parts = listOf(Part("s1", "Lamp", 1, 1), Part("s2", "Fog", 1, 2), Part("s3", "Dawn", 2, 2), Part("s4", "Later", 3, 2, released = today.toEpochDay() + 5)))

    private fun of(vararg entries: Entry) = Overview(Library(listOf(album, film, series), entries.toList()))

    @Test
    fun `scores are shown with one decimal, and the highest without`() {
        assertEquals(listOf("0.0", "0.4", "8.7", "9.0", "10"), listOf(0, 4, 87, 90, 100).map(::shown))
    }

    @Test
    fun `typed scores are read, also with a comma, and nonsense is not`() {
        assertEquals(listOf(87, 87, 80, 80, 100, 100, 5), listOf("8.7", "8,7", "8", "8.", "10", "10.0", "0.5").map(::typed))
        assertEquals(List(7) { null }, listOf("", ".", "11", "10.1", "8.77", "-1", "a").map(::typed))
    }

    @Test
    fun `the colours of the scores are those of the design system`() {
        val ink = { score: Int, dark: Boolean -> hex(hueOf(score).let { hsl(it, if (dark) 62 else 68, inkLightness(it, dark)) }) }
        val wanted = mapOf(0 to ("#BC2424" to "#E28383"), 45 to ("#BC2424" to "#E28383"), 61 to ("#89681A" to "#E2C583"), 72 to ("#597817" to "#C4E283"), 81 to ("#277C18" to "#91E283"), 87 to ("#18812F" to "#83E298"), 90 to ("#198546" to "#83E2AB"), 100 to ("#198546" to "#83E2AB"))
        for ((score, colors) in wanted) assertEquals("$score", colors, ink(score, false) to ink(score, true))
    }

    @Test
    fun `every tint can be read, whatever the picture`() {
        for (hue in 0..345 step 15) for (chroma in listOf(18.0, 30.0, 45.0)) for (ground in listOf(5.0, 50.0, 95.0)) for (dark in listOf(false, true)) {
            val four = fourOf(Seed(hue.toDouble(), chroma, ground), dark)
            assertTrue("button $hue $chroma $ground $dark ${contrast(four.container, four.onContainer)}", contrast(four.container, four.onContainer) >= 4.5)
            assertTrue("solid $hue $chroma $ground $dark", contrast(four.accent, four.onAccent) >= 4.5)
        }
    }

    @Test
    fun `the tint is the colour that covers the most, and a grey picture has none`() {
        val blue = 0xFF2255AA.toInt()
        val red = 0xFFCC3322.toInt()
        val grey = 0xFF808080.toInt()
        val seed = seedOf(IntArray(100) { if (it < 60) grey else if (it < 90) blue else red }, 10)!!
        assertEquals(lch(blue).hue, seed.hue, 1.0)
        assertNull(seedOf(IntArray(100) { grey }, 10))
        assertNull(seedOf(IntArray(100) { if (it < 3) red else grey }, 10))
        assertNull(seedOf(IntArray(0), 0))
    }

    @Test
    fun `the latest score counts, and old ones stay`() {
        val overview = of(Entry(1, "a", day = day(30), score = 70), Entry(2, "a", day = day(2), score = 87), Entry(3, "a", day = day(0)))
        assertEquals(87, overview.score("a"))
        assertEquals(listOf(87, 70), overview.history("a").map { it.score })
        assertNull(overview.score("f"))
        assertEquals(listOf("a"), overview.shelf.map { it.id })
    }

    @Test
    fun `the shelf begins with the best and ends with what has no score`() {
        assertEquals(listOf("f", "a", "s"), of(Entry(1, "s", day = day(1)), Entry(2, "a", day = day(1), score = 60), Entry(3, "f", day = day(1), score = 90)).shelf.map { it.id })
    }

    @Test
    fun `the diary joins episodes of a day, but not the title itself`() {
        val rows = of(Entry(1, "s", "s2", day(1), 91), Entry(2, "s", "s1", day(1), 93), Entry(3, "s", null, day(1), 80), Entry(4, "f", day = day(0))).diary
        assertEquals(listOf("f", "s", "s"), rows.map { it.title.id })
        val group = rows.single { it.group }
        assertEquals(listOf("Lamp", "Fog"), group.entries.map { it.second?.name })
        assertEquals(92, group.score)
        assertNull(rows[0].score)
    }

    @Test
    fun `a score is placed between its neighbours of the same sort`() {
        val overview = of(Entry(1, "a", day = day(1), score = 60), Entry(2, "f", day = day(1), score = 90), Entry(3, "s", "s1", day(1), 75))
        val names = { value: Int, key: Key -> overview.neighbours(value, key).let { it.first?.name to it.second?.name } }
        assertEquals("Low Tide" to "North", names(80, Key("s")))
        assertEquals("the same score is below", "North" to null, names(90, Key("s")))
        assertEquals(null to "Low Tide", names(10, Key("s")))
        assertEquals("not itself", null to "North", names(80, Key("a")))
        assertEquals("episodes with episodes", null to "Lamp", names(10, Key("s", "s2")))
    }

    @Test
    fun `a series goes on with the next episode that is out`() {
        assertEquals(emptyList<Watching>(), of().watching(today))
        val one = of(Entry(1, "s", "s1", day(3)), Entry(2, "s", "s2", day(1), 80)).watching(today).single()
        assertEquals("Dawn", one.next.name)
        assertEquals("counted in its season", 1 to 3, one.seen to one.total)
        assertEquals("the last one isn't out", emptyList<Watching>(), of(Entry(1, "s", "s3", day(1))).watching(today))
        assertEquals("a score for the whole doesn't end it", 1, of(Entry(1, "s", "s1", day(3)), Entry(2, "s", null, day(1), 80)).watching(today).size)
        assertEquals("ticked off", 0, of(Entry(1, "s", "s1", day(3)), Entry(2, "s", null, day(1))).watching(today).size)
        assertEquals("and begun again", 1, of(Entry(1, "s", null, day(3)), Entry(2, "s", "s1", day(1))).watching(today).size)
    }

    @Test
    fun `what was finished lately and has no score is suggested`() {
        assertEquals("f", of(Entry(1, "f", day = day(1))).unrated(today)?.first?.id)
        assertNull("too long ago", of(Entry(1, "f", day = day(20))).unrated(today))
        assertNull("rated", of(Entry(1, "f", day = day(3), score = 80), Entry(2, "f", day = day(1))).unrated(today))
        assertNull("one track isn't the album", of(Entry(1, "a", "a2", day(1))).unrated(today))
        assertEquals("all tracks are", "a", of(Entry(1, "a", "a1", day(1)), Entry(2, "a", "a2", day(1))).unrated(today)?.first?.id)
    }

    @Test
    fun `home shows the best of the year and the newest of the month`() {
        val overview = of(Entry(1, "a", day = day(1), score = 60), Entry(2, "f", day = day(9), score = 90), Entry(3, "s", null, day(400), 100))
        assertEquals(listOf("f", "a"), overview.best(2026).map { it.id })
        assertEquals(listOf("a", "f"), overview.rated(YearMonth.of(2026, 12)).map { it.id })
    }

    @Test
    fun `later is told apart by week and month`() {
        // 28 December 2026 is a Monday.
        assertEquals(listOf(Since.ThisWeek, Since.ThisMonth, Since.ThisMonth, Since.Month), listOf(0L, 1L, 27L, 28L).map { sectionOf(day(it), today).since })
        assertEquals("a week over the new year", Since.ThisWeek, sectionOf(LocalDate.of(2026, 12, 31).toEpochDay(), LocalDate.of(2027, 1, 1)).since)
    }

    @Test
    fun `a library survives being written down, also when a newer version adds things`() {
        val library = Library(listOf(album.copy(seed = Seed(1.0, 2.0, 3.0))), listOf(Entry(1, "a", "a1", 5, 87, "note")), listOf(Wish("a", 3, "why")))
        val text = AppJson.encodeToString(Library.serializer(), library)
        assertEquals(library, AppJson.decodeFromString(Library.serializer(), text))
        assertEquals(library, AppJson.decodeFromString(Library.serializer(), text.replaceFirst("{", """{"future":[1],""")))
    }
}
