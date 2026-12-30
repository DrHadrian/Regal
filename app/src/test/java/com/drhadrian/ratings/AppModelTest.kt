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
        model.message!!.back!!()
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
        model.message!!.back!!()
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
        model.message!!.back!!()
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
        model.message!!.back!!()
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
        model.message!!.back!!()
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
        model.message!!.back!!()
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

    private val long = Title("l", Kind.Series, "Long", parts = List(3) { Part("l${it + 1}", "Part ${it + 1}", it + 1, 1) } + Part("l4", "Tomorrow", 4, 1, released = today.toEpochDay() + 1) + Part("m1", "New", 1, 2))
    private val february = When.of(2024, 2, null, today)

    @Test
    fun `save and next goes through the season on one day, and ends with the season itself`() = test {
        val model = model()
        model.rate(long, long.parts[0])
        model.pick(february)
        model.set(80)
        model.saveAndNext()
        assertEquals(listOf<Any?>("l2", Exact.Month, START, Sort.First), model.rating!!.let { listOf(it.part!!.id, it.exact, it.value, it.sort) })
        assertNull("no message covers the card", model.message)
        model.set(60)
        model.saveAndNext()
        model.previous()
        assertEquals("back to change it", listOf<Any?>("l2", 60, Sort.Change), model.rating!!.let { listOf(it.part!!.id, it.value, it.sort) })
        model.set(90)
        model.saveAndNext()
        assertEquals("l3", model.rating!!.part!!.id)
        model.set(70)
        model.saveAndNext()
        assertEquals("what isn't out is left out, and the season begins with the average", listOf<Any?>(seasonId(1), 80), model.rating!!.let { listOf(it.part!!.id, it.value) })
        assertNull(model.following(model.rating!!))
        model.set(80)
        model.save()
        assertEquals(List(4) { february.stamp() }, store.kept.entries.map { it.date.stamp() })
        assertEquals(listOf(80, 90, 70, 80), store.kept.entries.map { it.score })
    }

    @Test
    fun `an album goes on to the album, and correcting one rating goes nowhere`() = test {
        val album = Title("a", Kind.Music, "Low", parts = listOf(Part("a1", "One", 1), Part("a2", "Two", 2)))
        val model = model()
        model.rate(album, album.parts[1])
        assertEquals(Step(null), model.following(model.rating!!))
        model.saveAndNext()
        assertNull(model.rating!!.part)
        model.save(always = false)
        assertNull("an untouched card saves nothing", model.overview.own("a"))
        model.rate(album, album.parts[1])
        assertNull(model.following(model.rating!!))
        model.cancel()
        model.rate(film)
        assertNull(model.following(model.rating!!))
    }

    @Test
    fun `a picked day is remembered for its series until another one is chosen`() = test {
        val model = model()
        model.rate(long, long.parts[0])
        model.pick(february)
        model.save()
        model.rate(long, long.parts[1])
        assertTrue(model.rating!!.date.same(february))
        model.cancel()
        model.rate(film)
        assertEquals("only there", today, model.rating!!.day)
        model.pick(february)
        model.save()
        model.rate(film, again = true)
        assertEquals("a film begins today", When(today), model.rating!!.date)
        model.cancel()
        model.rate(long, long.parts[1])
        model.setDay(today)
        model.save()
        model.rate(long, long.parts[2])
        assertEquals("today ends it", When(today), model.rating!!.date)
        model.cancel()
        model.remove(long)
        assertEquals(emptyMap<String, Stamp>(), store.kept.dates)
    }

    @Test
    fun `rating all at once writes only what was touched, and one step takes it back`() = test {
        val model = model()
        model.open(long)
        model.rateAll(long, 1)
        assertEquals(listOf("l1", "l2", "l3"), model.batch!!.parts.map { it.id })
        assertEquals(0, model.changes(model.batch!!))
        model.pickAll(february)
        model.setAll(long.parts[0], 80)
        model.setAll(long.parts[2], 60)
        assertEquals(2, model.changes(model.batch!!))
        model.saveAll()
        assertEquals(listOf<Any?>(Page.Of("l")), model.pages.toList())
        assertEquals(listOf("l1" to 80, "l3" to 60), store.kept.entries.map { it.part to it.score })
        assertNull("the average is worked out, not given", model.overview.own("l", seasonId(1)))
        assertEquals(70, model.overview.score("l", seasonId(1)))
        model.message!!.back!!()
        assertEquals(Library(), store.kept)
    }

    @Test
    fun `rating all corrects what is there, and moves it only when a day is chosen`() = test {
        val old = today.toEpochDay() - 9
        val model = model(Library(listOf(long), listOf(Entry(1, "l", "l1", old, 80, "cold"), Entry(2, "l", "l2", old))))
        model.rateAll(long, 1)
        assertEquals("the day of what is there", When(today.minusDays(9)), model.batch!!.date)
        model.setAll(long.parts[0], 90)
        model.setAll(long.season(1), 85)
        model.saveAll()
        assertEquals(listOf(90 to "cold", null to "", 85 to ""), store.kept.entries.map { it.score to it.note })
        assertEquals(List(3) { old }, store.kept.entries.map { it.day })
        model.rateAll(long, 1)
        model.pickAll(february)
        assertEquals(2, model.changes(model.batch!!))
        model.back()
        assertEquals("leaving asks nothing and loses nothing", Word.NotSaved, model.message!!.word)
        assertEquals(old, store.kept.entries.first().day)
        model.message!!.back!!()
        assertEquals("what has no score is left alone", listOf(Exact.Month, Exact.Day, Exact.Month), store.kept.entries.map { it.exact })
    }

    @Test
    fun `an average counts until there is a score of its own, and comes back when that goes`() = test {
        val album = Title("a", Kind.Music, "Low", parts = listOf(Part("a1", "One", 1), Part("a2", "Two", 2)))
        val model = model()
        model.rate(album, album.parts[0])
        model.set(80)
        model.save()
        model.rate(album)
        assertEquals("the card begins with it", 80 to Sort.First, model.rating!!.let { it.value to it.sort })
        model.save()
        assertNull("and leaves it alone", model.overview.own("a"))
        model.rate(album, album.parts[1])
        model.set(60)
        model.save()
        assertEquals("it follows its tracks", 70, model.overview.score("a"))
        model.rate(album)
        model.set(95)
        model.save()
        assertEquals(95, model.overview.score("a"))
        model.rate(album)
        assertEquals(Sort.Change, model.rating!!.sort)
        model.cancel()
        model.removeScore(album)
        assertEquals(70, model.overview.score("a"))
    }

    private val both = Title("b", Kind.Series, "Both", parts = listOf(Part("b1", "One", 1, 1), Part("b2", "Two", 2, 1), Part("c1", "New", 1, 2), Part("c2", "Newer", 2, 2)))

    @Test
    fun `rating all keeps every season until one step saves them, and one step takes them back`() = test {
        val model = model()
        model.rateAll(both, 1)
        model.setAll(both.parts[0], 80)
        model.seasonOfAll(2)
        assertEquals(listOf("c1", "c2"), model.batch!!.parts.map { it.id })
        assertEquals("what is set aside still counts", 1, model.allChanges)
        model.setAll(both.parts[2], 60)
        model.setAll(both.season(2), 65)
        assertEquals(3, model.allChanges)
        model.seasonOfAll(1)
        assertEquals("still there", mapOf<String?, Int>("b1" to 80), model.batch!!.scores)
        assertEquals(3, model.allChanges)
        model.saveAll()
        assertNull(model.batch)
        assertEquals(0, model.allChanges)
        assertEquals(emptyList<Page>(), model.pages.toList())
        assertEquals(mapOf("b1" to 80, "c1" to 60, seasonId(2) to 65), store.kept.entries.associate { it.part to it.score })
        assertEquals("each has an id of its own", 3, store.kept.entries.map { it.id }.distinct().size)
        model.message!!.back!!()
        assertEquals(Library(), store.kept)
    }

    @Test
    fun `every season of the page has its own day`() = test {
        val day = today.toEpochDay()
        val march = When.of(2025, 3, null, today)
        val model = model(Library(listOf(both), listOf(Entry(1, "b", "b1", day - 9, 80), Entry(2, "b", "c1", day - 5, 70), Entry(3, "b", "c2", day - 3, 70))))
        model.rateAll(both, 2)
        assertEquals("its ratings have different days", When(today), model.batch!!.date)
        model.seasonOfAll(1)
        assertEquals("the day of what is there", When(today.minusDays(9)), model.batch!!.date)
        model.pickAll(february)
        model.seasonOfAll(2)
        assertEquals("the day picked for the other season", february to false, model.batch!!.let { it.date to it.dated })
        assertEquals("which moves nothing here", 1, model.allChanges)
        model.setAll(both.season(2), 75)
        model.saveAll()
        assertEquals(listOf(february.stamp(), Stamp(day - 5), Stamp(day - 3), february.stamp()), store.kept.entries.map { it.date.stamp() })
        assertEquals("the only one that was picked", february.stamp(), store.kept.dates["b"])
        model.rateAll(both, 1)
        model.pickAll(february)
        model.seasonOfAll(2)
        model.pickAll(march)
        model.seasonOfAll(1)
        assertTrue("each keeps its own", model.batch!!.date.same(february))
        model.seasonOfAll(2)
        model.saveAll()
        assertEquals("the one shown last", march.stamp(), store.kept.dates["b"])
        assertEquals(listOf(Exact.Month to 2, Exact.Month to 3), listOf("b1", "c1").map { part -> model.overview.latest("b", part)!!.date.let { it.exact to it.day.monthValue } })
    }

    @Test
    fun `leaving offers to save a season that isn't shown any more`() = test {
        val model = model()
        model.rateAll(both, 1)
        model.setAll(both.parts[1], 90)
        model.seasonOfAll(2)
        model.back()
        assertEquals(Word.NotSaved, model.message!!.word)
        assertEquals(Library(), store.kept)
        model.message!!.back!!()
        assertEquals(listOf("b2" to 90), store.kept.entries.map { it.part to it.score })
        model.forget()
        model.rateAll(both, 1)
        model.seasonOfAll(2)
        assertEquals("nothing is left of the last time", 0, model.allChanges)
        model.back()
        assertNull("only looking around", model.message)
    }

    private fun titles(vararg names: String) = names.mapIndexed { i, name -> Title("t$i", Kind.Film, name, year = 2020, minutes = 100, genres = listOf("Drama"), asked = DETAILS, checked = 1) }

    @Test
    fun `how a list is sorted is kept, what it is narrowed to is not`() = test {
        val model = model(Library(titles("One", "Two"), listOf(Entry(1, "t0", day = 1, score = 50), Entry(2, "t1", day = 2, score = 90))))
        model.filter(Which.Library) { it.copy(from = 70) }
        model.sortBy(Which.Library, By.Title)
        assertEquals(listOf("Two"), model.sieve(Which.Library).library.flatMap { it.rows }.map { it.name })
        val next = AppModel(store, Catalogue(listOf(listOf(source))), { today })
        assertEquals(Order(By.Title), next.order(Which.Library))
        assertEquals(Filter(), next.filter(Which.Library))
        assertEquals("each list has its own", Order(By.Added), next.order(Which.Later))
        next.sortBy(Which.Library, By.Title)
        assertEquals(Order(By.Title, true), next.order(Which.Library))
        next.reset(Which.Library)
        assertEquals("nothing is left of it", emptyMap<Which, Order>(), store.kept.sorting)
    }

    @Test
    fun `something new is never hidden by a filter, and taking it back keeps the sorting`() = test {
        val model = model(Library(titles("One"), listOf(Entry(1, "t0", day = 1, score = 50))))
        model.filter(Which.Library) { it.copy(from = 40) }
        model.rate(model.overview.title("t0")!!)
        model.set(60)
        model.save()
        assertTrue("a change of what was there leaves it alone", model.filter(Which.Library).used)
        model.rate(film)
        model.save()
        assertFalse(model.filter(Which.Library).used)
        model.sortBy(Which.Library, By.Rated)
        model.message!!.back!!()
        assertEquals(Order(By.Rated), model.order(Which.Library))
        assertEquals(1, store.kept.titles.size)
    }

    @Test
    fun `chance shows everything once before anything comes again`() = test {
        val names = titles("One", "Two", "Three")
        val model = model(Library(names + film.copy(released = today.toEpochDay() + 9), later = (names + film).map { Wish(it.id, 5) }))
        val seen = mutableListOf<String>()
        model.sift(Which.Later)
        model.surprise()
        assertNull(model.sifting)
        seen += (model.pages.single() as Page.Of).id
        repeat(5) { model.message!!.back!!(); seen += (model.pages.single() as Page.Of).id }
        assertEquals("what isn't out yet doesn't come", setOf("t0", "t1", "t2"), seen.toSet())
        assertEquals(3, seen.take(3).toSet().size)
        assertEquals(3, seen.drop(3).toSet().size)
        assertTrue("never twice in a row", seen.zipWithNext().all { it.first != it.second })
        model.back()
        assertNull(model.message)
        model.filter(Which.Later) { it.copy(minutes = 45) }
        model.surprise()
        assertEquals("nothing fits, nothing happens", 0, model.pages.size)
    }

    @Test
    fun `titles from before learn what the filters want to know, once`() = test {
        val old = film.copy(checked = 5)
        val model = model(Library(listOf(old) + titles("One"), listOf(Entry(1, "f", day = 1, score = 50))))
        model.catchUp()
        advanceUntilIdle()
        assertEquals(listOf("f"), source.asked)
        assertEquals(DETAILS, model.overview.title("f")!!.asked)
        model.catchUp()
        advanceUntilIdle()
        assertEquals("not again and again", 1, source.asked.size)
        source.problem = Problem.Offline
        val later = AppModel(store.also { it.kept = Library(listOf(old), listOf(Entry(1, "f", day = 1))) }, Catalogue(listOf(listOf(source))), { today })
        later.catchUp()
        advanceUntilIdle()
        assertEquals("without a word", 0, later.problems.size)
        source.problem = null
        later.catchUp()
        advanceUntilIdle()
        assertEquals("and tried again later", DETAILS, later.overview.title("f")!!.asked)
    }

    @Test
    fun `the page turns to the season that was rated last`() = test {
        val model = model()
        model.open(both, season = 1)
        model.rateAll(both, 1)
        model.setAll(both.parts[0], 80)
        model.seasonOfAll(2)
        model.saveAll()
        assertEquals("season 2 was only looked at", 1, model.turn?.season)
        model.rateAll(both, 1)
        model.seasonOfAll(2)
        model.setAll(both.parts[2], 80)
        model.saveAll()
        assertEquals(2, model.turn?.season)
        model.open(both, season = 1)
        assertNull("another way to the page decides for itself", model.turn)
    }
}
