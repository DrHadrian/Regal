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
        for (hue in 0..345 step 15) for (chroma in listOf(18.0, 30.0, 45.0)) for (ground in listOf(5.0, 25.0, 32.0, 33.0, 38.0, 42.0, 95.0)) for (dark in listOf(false, true)) {
            val four = fourOf(Seed(hue.toDouble(), chroma, ground, ground), dark)
            assertTrue("button $hue $chroma $ground $dark ${contrast(four.container, four.onContainer)}", contrast(four.container, four.onContainer) >= 4.5)
            assertTrue("solid $hue $chroma $ground $dark", contrast(four.accent, four.onAccent) >= 4.5)
        }
    }

    @Test
    fun `in near black the button stands out from glass over a picture of its own colour`() {
        for (hue in 0..345 step 15) for (lightness in 20..90 step 10) for (edge in listOf(0, 30)) {
            val one = color(lightness.toDouble(), 45.0, hue.toDouble())
            val night = color(15.0, 20.0, 280.0)
            // Dark corners beside the colour must not pull the button down.
            val seed = seedOf(IntArray(1000) { if (it % 100 < edge) night else one }, 100) ?: continue
            val button = lch(fourOf(seed, true).container).lightness
            val glass = lch(underGlass(one)).lightness
            assertTrue("$hue $lightness $edge: $button on $glass", button - glass >= 7)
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
        assertEquals("Low Tide" to "North", names(80, Key("s", seasonId(1))))
        assertEquals("the same score is below", "North" to null, names(90, Key("s", seasonId(1))))
        assertEquals(null to "Low Tide", names(10, Key("s", seasonId(1))))
        assertEquals("not itself, but a season with all its episodes", "Shift" to "North", names(80, Key("a")))
        assertEquals("episodes with episodes", null to "Lamp", names(10, Key("s", "s2")))
    }

    @Test
    fun `a series goes on with the next episode that is out`() {
        assertEquals(emptyList<Watching>(), of().watching(today))
        val one = of(Entry(1, "s", "s1", day(3)), Entry(2, "s", "s2", day(1), 80)).watching(today).single()
        assertEquals("Dawn", one.next.name)
        assertEquals("counted in its season", 1 to 3, one.seen to one.total)
        assertEquals("the last one isn't out", emptyList<Watching>(), of(Entry(1, "s", "s3", day(1))).watching(today))
        assertEquals("a score for its season doesn't end it", "Fog", of(Entry(1, "s", "s1", day(3)), Entry(2, "s", seasonId(1), day(1), 80)).watching(today).single().next.name)
        assertEquals("ticked off", 0, of(Entry(1, "s", "s1", day(3)), Entry(2, "s", seasonId(1), day(1)), Entry(3, "s", seasonId(2), day(1))).watching(today).size)
        assertEquals("one season done, the next one begun", "Dawn", of(Entry(1, "s", seasonId(1), day(3)), Entry(2, "s", "s2", day(1))).watching(today).single().next.name)
    }

    @Test
    fun `seasons are rated one by one, and the series has their average`() {
        val overview = of(Entry(1, "s", seasonId(1), day(9), 70), Entry(2, "s", seasonId(2), day(3), 60), Entry(3, "s", seasonId(2), day(1), 85), Entry(4, "s", "s1", day(9), 10))
        assertEquals(listOf(70, 85, 78), listOf(overview.score("s", seasonId(1)), overview.score("s", seasonId(2)), overview.score("s")))
        assertEquals(listOf(85, 60), overview.history("s", seasonId(2)).map { it.score })
        assertEquals(2, overview.lastSeason(series))
        assertEquals("its own row, not among the episodes", listOf(1, 1, 1, 1), overview.diary.map { it.entries.size })
        assertEquals("Shift", of(Entry(1, "s", seasonId(1), day(1), 80)).neighbours(90, Key("a")).first?.name)
        val season = series.copy(seasons = listOf(Season(2, "poster", 500, "About two"))).part(seasonId(2))!!
        assertEquals(listOf<Any?>("poster", 500L, 2, true), listOf(season.picture, season.released, season.season, season.isSeason))
    }

    @Test
    fun `old scores for a whole series go to the season that was watched`() {
        val old = Library(listOf(film, series), listOf(Entry(1, "f", day = 5, score = 50), Entry(2, "s", "s2", 5), Entry(3, "s", null, 6, 80), Entry(4, "s", null, 2, 70)))
        assertEquals(listOf(null, "s2", seasonId(2), seasonId(1)), old.seasoned().entries.map { it.part })
        assertEquals("only once", old.seasoned(), old.seasoned().seasoned())
    }

    @Test
    fun `what was finished lately and has no score is suggested`() {
        assertEquals("f", of(Entry(1, "f", day = day(1))).unrated(today)?.title?.id)
        assertNull("too long ago", of(Entry(1, "f", day = day(20))).unrated(today))
        assertNull("rated", of(Entry(1, "f", day = day(3), score = 80), Entry(2, "f", day = day(1))).unrated(today))
        assertNull("one track isn't the album", of(Entry(1, "a", "a2", day(1))).unrated(today))
        assertEquals("the last episode ends its season", seasonId(1), of(Entry(1, "s", "s1", day(1))).unrated(today)?.part?.id)
        assertEquals("all tracks are", "a", of(Entry(1, "a", "a1", day(1)), Entry(2, "a", "a2", day(1))).unrated(today)?.title?.id)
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

    @Test
    fun `a month or a year without a day stands at the end of it, and is stored like any other date`() {
        val rough = { year: Int, month: Int?, day: Int? -> When.of(year, month, day, today).stamp() }
        val entry = { id: Long, title: String, stamp: Stamp -> Entry(id, title, day = stamp.day, score = 50, exact = stamp.exact) }
        val all = of(
            entry(1, "f", rough(2024, null, null)), entry(2, "a", rough(2024, 2, null)), entry(3, "f", rough(2024, 2, 1)), entry(4, "a", rough(2024, 1, 1)), entry(5, "f", rough(2024, 3, 9)), entry(6, "a", rough(2023, 12, 30)),
        )
        assertEquals(listOf("2024-03-09 Day", "2024-02-01 Day", "2024-02-01 Month", "2024-01-01 Day", "2024-01-01 Year", "2023-12-30 Day"), all.diary.map { "${it.day} ${it.exact}" })
        assertEquals("nothing is ahead", today, When.of(2026, null, null, today).day)
        assertEquals("no month is told for a year", emptyList<Title>(), Overview(Library(listOf(film), listOf(entry(1, "f", rough(2026, null, null))))).rated(YearMonth.from(today)))
        assertEquals("what isn't from now isn't suggested", null, Overview(Library(listOf(film), listOf(Entry(1, "f", day = today.toEpochDay(), exact = Exact.Year)))).unrated(today))
        val library = Library(listOf(film), listOf(entry(1, "f", rough(2024, 2, null))), dates = mapOf("f" to rough(2024, 2, null)))
        assertEquals(library, AppJson.decodeFromString(Library.serializer(), AppJson.encodeToString(Library.serializer(), library)))
        assertEquals("ratings from before are whole days", Exact.Day, AppJson.decodeFromString(Library.serializer(), """{"entries":[{"id":1,"title":"f","day":20000,"score":80}]}""").entries.single().exact)
    }

    @Test
    fun `an album goes on until its last track, or until it is rated itself`() {
        val long = album.copy(parts = listOf("One", "Two", "Three", "Four").mapIndexed { i, name -> Part("a${i + 1}", name, i + 1) })
        val with = { entries: List<Entry> -> Overview(Library(listOf(long, film, series), entries)) }
        val one = Entry(1, "a", "a1", day(3), 80)
        val three = Entry(2, "a", "a3", day(1), 70)
        assertEquals(emptyList<Watching>(), with(emptyList()).listening())
        assertEquals(listOf<Any>("Four", 2, 4), with(listOf(one, three)).listening().single().let { listOf(it.next.name, it.seen, it.total) })
        assertEquals("what was skipped comes last", "Two", with(listOf(one, three, Entry(3, "a", "a4", day(0), 70))).listening().single().next.name)
        assertEquals("rated itself", 0, with(listOf(one, three, Entry(3, "a", null, day(0), 70))).listening().size)
        assertEquals("all of it", 0, with((1..4).map { Entry(it.toLong(), "a", "a$it", day(1), 70) }).listening().size)
        assertEquals("series have their own row", 0, with(listOf(Entry(1, "s", "s1", day(1)))).listening().size)
    }

    @Test
    fun `averages stand beside other scores once they are complete`() {
        val day = day(1)
        val begun = of(Entry(1, "f", null, day, 90), Entry(2, "a", "a1", day, 80))
        assertEquals("it shows from the first track on", 80, begun.score("a"))
        assertEquals(listOf("North"), begun.best(today.year).map { it.name })
        assertNull(begun.neighbours(50, Key("s", seasonId(1))).second?.takeIf { it.name == "Low Tide" })
        val done = of(Entry(1, "f", null, day, 90), Entry(2, "a", "a1", day, 80), Entry(3, "a", "a2", day, 60))
        assertEquals(listOf("North", "Low Tide"), done.best(today.year).map { it.name })
        assertEquals("Low Tide" to 70, done.neighbours(50, Key("s", seasonId(1))).second!!.let { it.name to it.score })
        val seasons = of(Entry(1, "s", "s1", day, 80), Entry(2, "s", seasonId(2), day, 60), Entry(3, "s", "s2", day, 90))
        assertEquals("a season's own score goes first", listOf(80, 60, 70), listOf(seasons.score("s", seasonId(1)), seasons.score("s", seasonId(2)), seasons.score("s")))
    }
}
