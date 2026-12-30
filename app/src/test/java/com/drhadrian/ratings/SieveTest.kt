package com.drhadrian.ratings

import java.time.LocalDate
import java.time.YearMonth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/** Sorting and filters, without a screen. */
class SieveTest {
    private val today = LocalDate.of(2026, 12, 28)
    private fun day(text: String) = LocalDate.parse(text).toEpochDay()

    private val titles = listOf(
        Title("a", Kind.Music, "Low Tide", "Mara", 2019, minutes = 37, genres = listOf("Folk", "Indie")),
        Title("f", Kind.Film, "north", year = 2026, minutes = 117, genres = listOf("Drama")),
        Title("s", Kind.Series, "Shift", year = 2024, episode = 52, over = true, genres = listOf("Drama", "Mystery"), parts = listOf(Part("s1", "Lamp", 1, 1))),
        Title("x", Kind.Film, "Map", released = day("2027-01-15"), genres = listOf("Drama")),
        Title("o", Kind.Film, "Old one"),
    )
    private val overview = Overview(
        Library(
            titles,
            listOf(
                Entry(1, "a", day = day("2026-11-02"), score = 80), Entry(2, "f", day = day("2026-12-05"), score = 92, note = "Cold"), Entry(3, "a", day = day("2026-12-20"), score = 85),
                Entry(4, "s", seasonId(1), day("2025-12-31"), 60, exact = Exact.Year), Entry(5, "o", day = day("2026-12-05")),
            ),
            listOf(Wish("s", day("2026-12-28")), Wish("a", day("2026-12-03")), Wish("x", day("2026-12-02")), Wish("o", day("2026-10-02"))),
        ),
    )

    private fun sieve(which: Which, filter: Filter = Filter(), order: Order = which.usual, kind: Kind? = null) = Sieve(overview, which, kind, filter, order, today)
    private fun library(filter: Filter = Filter(), order: Order = Which.Library.usual) = sieve(Which.Library, filter, order).library.map { group -> group.heading to group.rows.joinToString("") { it.id } }
    private fun later(filter: Filter = Filter(), order: Order = Which.Later.usual) = sieve(Which.Later, filter, order).later.map { group -> group.heading to group.rows.joinToString("") { it.title.id } }

    @Test
    fun `the library is sorted by score, by the day it was rated, by age and by name`() {
        assertEquals(listOf(null to "faso"), library())
        assertEquals("what has no score is last both ways", listOf(null to "safo"), library(order = Order(By.Score, true)))
        val december = Heading.InMonth(YearMonth.of(2026, 12))
        assertEquals(listOf(december to "afo", Heading.InYear(2025) to "s"), library(order = Order(By.Rated)))
        assertEquals(listOf(Heading.InYear(2025) to "s", december to "foa"), library(order = Order(By.Rated, true)))
        assertEquals(listOf(Heading.Decade(2020) to "fs", Heading.Decade(2010) to "a", Heading.NoDate to "o"), library(order = Order(By.Released)))
        assertEquals("capital letters don't matter", listOf(null to "afos"), library(order = Order(By.Title)))
    }

    @Test
    fun `later is sorted by the length of one evening, and what nobody knows is last`() {
        assertEquals(listOf("s", "ax", "o"), later().map { it.second })
        assertEquals(listOf(null to "asxo"), later(order = Order(By.Length)))
        assertEquals(listOf(null to "saxo"), later(order = Order(By.Length, true)))
        assertEquals(listOf(Heading.NotOut to "x", Heading.Decade(2020) to "s", Heading.Decade(2010) to "a", Heading.NoDate to "o"), later(order = Order(By.Released)))
    }

    @Test
    fun `filters of one sort add up, different ones narrow down`() {
        assertEquals("a score is needed", listOf(null to "a"), library(Filter(from = 70, to = 90)))
        assertEquals(listOf(null to "fas"), library(Filter(genres = setOf("Folk", "Drama"))))
        assertEquals(listOf(null to "f"), library(Filter(from = 70, genres = setOf("Drama"))))
        assertEquals(listOf(null to "fs"), library(Filter(years = setOf(Years(2026), Years(2020, 2029)))))
        assertEquals("an episode counts, and an unknown length doesn't", listOf("s", "a"), later(Filter(minutes = 90)).map { it.second })
        assertEquals(listOf("s"), later(Filter(only = setOf(Only.OutNow, Only.Finished))).map { it.second })
        val diary = { only: Only -> sieve(Which.Diary, Filter(only = setOf(only))).diary.map { it.title.id } }
        assertEquals(listOf("f"), diary(Only.Noted))
        assertEquals("the second time", listOf(3L), sieve(Which.Diary, Filter(only = setOf(Only.Again))).diary.map { it.single.id })
        assertEquals(listOf("o"), diary(Only.Unrated))
        assertEquals(listOf("s"), sieve(Which.Diary, Filter(years = setOf(Years(2025)))).diary.map { it.title.id })
    }

    @Test
    fun `the card only offers what is there, and what would leave nothing can't be pressed`() {
        val all = sieve(Which.Library)
        assertEquals("the most frequent first", listOf("Drama", "Folk", "Indie", "Mystery"), all.genres.map { it.value })
        assertEquals(listOf(Years(2026), Years(2020, 2029), Years(2010, 2019)), all.years.map { it.value })
        val drama = sieve(Which.Library, Filter(from = 90, genres = setOf("Drama")))
        assertEquals(mapOf("Drama" to true, "Folk" to false, "Indie" to false, "Mystery" to false), drama.genres.associate { it.value to it.open })
        val music = sieve(Which.Later, Filter(genres = setOf("Drama"), minutes = 45), kind = Kind.Music)
        assertEquals("what is chosen can always be taken away", true, music.genres.single { it.value == "Drama" }.let { it.on && it.open })
        assertEquals("nothing is unreleased here, and an album has no end", emptyList<Only>(), music.only.map { it.value })
        assertEquals(0, music.count)
        assertFalse(music.empty)
        assertEquals(listOf(Only.OutNow, Only.Finished), sieve(Which.Later).only.map { it.value })
        assertEquals(listOf(Years(2026), Years(2025)), sieve(Which.Diary).years.map { it.value })
        assertEquals("one year is no choice", 0, sieve(Which.Diary, kind = Kind.Music).years.size)
    }

    @Test
    fun `sorting survives being saved, and an older file knows nothing of it`() {
        val kept = Library(sorting = mapOf(Which.Later to Order(By.Length, true)))
        assertEquals(kept, AppJson.decodeFromString(Library.serializer(), AppJson.encodeToString(Library.serializer(), kept)))
        assertEquals(Library(), AppJson.decodeFromString(Library.serializer(), "{}"))
    }

    @Test
    fun `genres have one word for the same thing`() {
        assertEquals(listOf("Sci-Fi", "Drama", "Hip-Hop", "Bossa Nova"), genresOf(listOf("Science-Fiction", "Drama", "Science Fiction", "Rap/Hip Hop", "Bossa Nova", "TV Movie", " ")))
    }
}
