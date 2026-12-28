package com.drhadrian.ratings

import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

private class MemoryStore(var kept: Library = Library()) : Store {
    override fun load() = kept
    override fun save(library: Library) {
        kept = library
    }
}

/** A database that knows one film and counts how often it is asked. */
private class Pretend(var problem: Problem? = null) : Source {
    override val prefix = ""
    val asked = mutableListOf<String>()
    override suspend fun search(text: String): List<Title> {
        asked += text
        problem?.let { throw SourceException(it) }
        return listOf(Title("n", Kind.Film, "North Window", year = 2026), Title("f", Kind.Film, "North", year = 2025))
    }

    override suspend fun details(title: Title): Title {
        asked += title.id
        problem?.let { throw SourceException(it) }
        return title.copy(about = "About ${title.name}")
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
class AppModelTest {
    private val main = StandardTestDispatcher()
    private val today = LocalDate.of(2026, 12, 28)
    private val film = Title("f", Kind.Film, "North", year = 2025)
    private val series = Title("s", Kind.Series, "Shift", parts = listOf(Part("s1", "Lamp", 1, 1), Part("s2", "Fog", 2, 1)))
    private val store = MemoryStore()
    private val source = Pretend()

    @Before
    fun start() = Dispatchers.setMain(main)

    @After
    fun stop() = Dispatchers.resetMain()

    private fun test(block: suspend TestScope.() -> Unit) = runTest(main) { block() }
    private fun model(library: Library = Library()) = AppModel(store.also { it.kept = library }, Catalogue(listOf(listOf(source))), { today })

    @Test
    fun `rating saves at once and can be taken back`() = test {
        val model = model()
        model.rate(film)
        assertEquals(START, model.rating!!.value)
        model.set(87)
        model.setNote(" cold ")
        model.save()
        assertNull(model.rating)
        assertEquals(listOf(87 to "cold"), store.kept.entries.map { it.score to it.note })
        assertEquals(Word.Saved, model.message!!.word)
        model.message!!.back()
        assertEquals(Library(), store.kept)
        assertFalse(model.saved("f"))
    }

    @Test
    fun `an untouched card that is swiped away changes nothing, but the button saves`() = test {
        val model = model()
        model.rate(film)
        model.save(always = false)
        assertNull(model.message)
        assertEquals(Library(), store.kept)
        model.rate(film)
        model.cancel()
        assertNull(model.message)
        model.rate(film)
        model.save()
        assertEquals(START, model.overview.score("f"))
    }

    @Test
    fun `closing keeps the old score and offers to save after all`() = test {
        val model = model()
        model.rate(film)
        model.set(50)
        model.cancel()
        assertEquals(Word.NotSaved, model.message!!.word)
        assertNull(model.overview.score("f"))
        model.message!!.back()
        assertEquals(50, model.overview.score("f"))
        assertEquals(Word.Saved, model.message!!.word)
    }

    @Test
    fun `scores stay between 0 and 10, and days are never ahead`() = test {
        val model = model()
        model.rate(film)
        model.set(130)
        assertEquals(100, model.rating!!.value)
        model.set(-4)
        assertEquals(0, model.rating!!.value)
        model.setDay(today.plusDays(3))
        assertEquals(today, model.rating!!.day)
    }

    private fun AppModel.give(value: Int, day: LocalDate = rating!!.day) {
        set(value)
        setDay(day)
        save()
    }

    @Test
    fun `changing a rating never writes a second one, not even with another day`() = test {
        val model = model()
        model.rate(film)
        assertEquals(Sort.First, model.rating!!.sort)
        model.setNote("cold")
        model.give(50)
        model.rate(film)
        assertEquals(Sort.Change, model.rating!!.sort)
        assertEquals("cold", model.rating!!.note)
        model.give(50, today.minusDays(4))
        assertEquals(Word.Changed, model.message!!.word)
        assertEquals(listOf(today.toEpochDay() - 4), store.kept.entries.map { it.day })
        model.rate(film)
        assertEquals("the card shows the day of the rating", today.minusDays(4), model.rating!!.day)
        model.give(60)
        assertEquals(listOf(60 to today.toEpochDay() - 4), store.kept.entries.map { it.score to it.day })
        model.message!!.back()
        assertEquals(50, model.overview.score("f"))
    }

    @Test
    fun `rating again keeps the old one, also on the same day, and any of them can be changed or removed`() = test {
        val model = model()
        model.rate(film)
        model.give(50, today.minusDays(9))
        model.rate(film, again = true)
        assertEquals(listOf<Any?>(Sort.Again, today, "", 50), model.rating!!.let { listOf(it.sort, it.day, it.note, it.value) })
        model.give(70)
        model.rate(film, again = true)
        model.give(80)
        assertEquals(listOf(80, 70, 50), model.overview.history("f").map { it.score })
        model.rate(film, entry = model.overview.history("f").last())
        model.give(40)
        assertEquals(listOf(80, 70, 40), model.overview.history("f").map { it.score })
        model.rate(film, entry = model.overview.history("f")[1])
        model.removeEntry()
        assertEquals(listOf(80, 40), model.overview.history("f").map { it.score })
        assertEquals(Word.Removed, model.message!!.word)
        model.message!!.back()
        assertEquals(3, store.kept.entries.size)
    }

    @Test
    fun `something seen without a score is rated for that day`() = test {
        val model = model(Library(listOf(film), listOf(Entry(1, "f", day = today.toEpochDay() - 3))))
        model.rate(film)
        assertEquals(Sort.First, model.rating!!.sort)
        assertEquals(today.minusDays(3), model.rating!!.day)
        model.give(80)
        assertEquals(1, store.kept.entries.size)
        // Seen once more: that is a new entry, and its score belongs to it.
        model.tick(film)
        model.rate(film)
        assertEquals(Sort.Again to 80, model.rating!!.sort to model.rating!!.value)
        model.give(90)
        assertEquals(listOf(90, 80), model.overview.history("f").map { it.score })
    }

    @Test
    fun `later is kept until it is seen, and every step can be taken back`() = test {
        val model = model()
        model.wish(film)
        assertEquals(Word.Added, model.message!!.word)
        model.setReason(film, " Ada ")
        assertEquals("Ada", model.overview.wish("f")!!.note)
        model.tick(film)
        assertEquals(Word.Seen, model.message!!.word)
        assertNull(model.overview.wish("f"))
        assertTrue(model.overview.seen("f"))
        model.message!!.back()
        assertEquals("Ada", model.overview.wish("f")!!.note)
        model.wish(film)
        assertEquals(Library(), store.kept)
    }

    @Test
    fun `ticking twice takes it back`() = test {
        val model = model()
        model.tick(series, series.parts[0])
        assertTrue(model.overview.seen("s", "s1"))
        model.tick(series, series.parts[0])
        assertFalse(model.overview.seen("s", "s1"))
    }

    @Test
    fun `a series is rated and ticked off by the season`() = test {
        val two = series.copy(parts = series.parts + Part("s3", "New", 1, 2))
        val model = model()
        model.tick(two, two.parts[0])
        model.rate(two)
        assertEquals("the one that is being watched", seasonId(1), model.rating!!.part!!.id)
        model.give(80)
        model.rate(two, two.season(2))
        model.give(90)
        assertEquals(85, model.overview.score("s"))
        model.removeScore(two, two.season(2))
        assertEquals(80, model.overview.score("s"))
        model.remove(two)
        model.wish(two)
        model.tick(two)
        assertEquals("the whole series means all its seasons", listOf(seasonId(1), seasonId(2)), store.kept.entries.map { it.part })
        assertEquals(emptyList<Watching>(), model.overview.watching(today))
        model.tick(two)
        assertEquals(emptyList<Entry>(), store.kept.entries)
    }

    @Test
    fun `removing the score keeps the diary, removing the title keeps nothing`() = test {
        val model = model(Library(listOf(film), listOf(Entry(1, "f", day = 20000, score = 80))))
        model.open(film)
        model.removeScore(film)
        assertNull(model.overview.score("f"))
        assertEquals(1, model.overview.diary.size)
        model.remove(film)
        assertEquals(Library(), store.kept)
        assertEquals("its page stays open", "North", model.known("f")!!.name)
        assertEquals(Tab.Search, model.selected)
        model.message!!.back()
        assertEquals(1, store.kept.entries.size)
    }

    @Test
    fun `a page looks up what is missing once, and undo keeps it`() = test {
        val model = model()
        model.open(film)
        assertEquals(Tab.Search, model.selected)
        advanceUntilIdle()
        assertEquals("About North", model.known("f")!!.about)
        assertEquals("only looking saves nothing", Library(), store.kept)
        model.rate(model.known("f")!!)
        model.save()
        assertEquals("About North", store.kept.titles.single().about)
        assertEquals(Tab.Library, model.selected)
        model.refresh("f")
        advanceUntilIdle()
        assertEquals(1, source.asked.size)
        model.refresh("f", again = true)
        advanceUntilIdle()
        assertEquals(2, source.asked.size)
    }

    @Test
    fun `without a connection the page says so and can try again`() = test {
        val model = model()
        source.problem = Problem.Offline
        model.open(film)
        advanceUntilIdle()
        assertEquals(Problem.Offline, model.problems["f"])
        source.problem = null
        model.refresh("f")
        advanceUntilIdle()
        assertNull(model.problems["f"])
        assertEquals("About North", model.known("f")!!.about)
    }

    @Test
    fun `search waits for the typing to end and tells own from new`() = test {
        val model = model(Library(listOf(film), listOf(Entry(1, "f", day = 20000, score = 80))))
        model.add()
        assertEquals(Tab.Search, model.tab)
        assertTrue(model.newFirst)
        model.search("n")
        advanceTimeBy(100)
        model.search("no")
        assertEquals("own ones are there at once", listOf("f"), model.mine.map { it.id })
        advanceUntilIdle()
        assertEquals(listOf("no"), source.asked)
        assertEquals(listOf("n"), model.fresh.map { it.id })
        assertFalse(model.searching)
        model.wish(model.fresh.single())
        assertEquals("a kept title stays in its place", listOf("n") to listOf("f"), model.fresh.map { it.id } to model.mine.map { it.id })
        model.wish(model.fresh.single())
        source.problem = Problem.Busy
        model.search("nor")
        advanceUntilIdle()
        assertEquals(Problem.Busy, model.found.problem)
        source.problem = null
        model.searchAgain()
        advanceUntilIdle()
        assertEquals(1, model.fresh.size)
        model.search("")
        assertEquals(Found(emptyList()), model.found)
    }
}
