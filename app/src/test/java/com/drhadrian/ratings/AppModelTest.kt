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

    @Test
    fun `a second score on the same day corrects the first, on another day both stay`() = test {
        val model = model()
        for ((value, day) in listOf(50 to today, 60 to today, 70 to today.minusDays(1))) {
            model.rate(film)
            model.set(value)
            model.setDay(day)
            model.save()
        }
        assertEquals(listOf(60, 70), model.overview.history("f").map { it.score })
    }

    @Test
    fun `something seen without a score is rated for that day`() = test {
        val model = model(Library(listOf(film), listOf(Entry(1, "f", day = today.toEpochDay() - 3))))
        model.rate(film)
        assertEquals(today.minusDays(3), model.rating!!.day)
        model.set(80)
        model.save()
        assertEquals(1, store.kept.entries.size)
        model.rate(film)
        assertEquals("the next one is new", today, model.rating!!.day)
        assertEquals(80, model.rating!!.value)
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
