package com.drhadrian.ratings

import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import java.time.LocalDate
import kotlin.random.Random
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

enum class Tab { Home, Search, Diary, Library }

sealed interface Page {
    /** [from] says which picture was pressed, so the page can grow out of it. */
    data class Of(val id: String, val from: String? = null, val season: Int? = null) : Page

    /** All tracks of an album, or all episodes of a [season], to be rated at once. */
    data class All(val id: String, val season: Int?) : Page

    data object About : Page
}

/**
 * What the rating card is about, and what was changed on it so far.
 * @param entry the entry of the diary that is changed; null when a new one is written.
 */
data class Rating(
    val title: Title, val part: Part?, val value: Int, val day: LocalDate, val note: String, val entry: Long? = null, val sort: Sort = Sort.First, val touched: Boolean = false, val exact: Exact = Exact.Day,
    /** True when the day was picked from the calendar, which is remembered; false for today and yesterday, which is not. */
    val picked: Boolean? = null,
    /** While parts are rated one after the other: those that came before. */
    val trail: List<String>? = null,
) {
    val date: When get() = When(day, exact)
}

/** What comes after "Save and next": a part, or with null the album as a whole. */
data class Step(val part: Part?)

/**
 * All parts of an album or a season on one page.
 * @param whole the season itself; null for an album.
 * @param scores what was set on this page so far, by the part; the whole has the key null.
 * @param dated whether [date] was chosen here. Then it is also for the ratings that are there already.
 */
data class Batch(val title: Title, val season: Int?, val whole: Part?, val parts: List<Part>, val date: When, val scores: Map<String?, Int> = emptyMap(), val dated: Boolean = false) {
    val touched: Boolean get() = scores.isNotEmpty() || dated
}

/** The first score, a correction of one that exists, or another one after watching or hearing it again. */
enum class Sort { First, Change, Again }

enum class Word { Saved, Changed, NotSaved, Added, Removed, Seen, Heard, Picked }

/** What just happened, and the way back; for something that was picked by chance the way to another one, if there is any. */
class Message(val id: Long, val word: Word, val back: (() -> Unit)?)

/** The page of a series turns to the season that was rated last; [count] tells one time from the next. */
data class Turn(val title: String, val season: Int, val count: Int)

/** All state and every action, without Android screens, so it is tested without a phone. */
class AppModel(private val store: Store, private val catalogue: Catalogue, val today: () -> LocalDate = LocalDate::now, private val typing: Long = 350, private val random: Random = Random.Default) : ViewModel() {
    var library by mutableStateOf(store.load().seasoned())
        private set
    val overview by derivedStateOf { Overview(library) }

    // ---- where we are

    var tab by mutableStateOf(Tab.Home)
        private set
    val pages = mutableStateListOf<Page>()

    /** The right half of the library: what is kept for later. */
    var showsLater by mutableStateOf(false)

    // ---- sorting and filters

    /** They last until the app is closed; how a list is sorted is kept. */
    private val filters = mutableStateMapOf<Which, Filter>()
    private val kinds = mutableStateMapOf<Which, Kind>()

    /** The list whose card is open. */
    var sifting by mutableStateOf<Which?>(null)
        private set

    /** The two halves of the library show the same kind. */
    private fun ownerOf(which: Which) = if (which == Which.Later) Which.Library else which
    fun kind(which: Which): Kind? = kinds[ownerOf(which)]
    fun show(which: Which, kind: Kind?) {
        if (kind == null) kinds -= ownerOf(which) else kinds[ownerOf(which)] = kind
    }

    fun filter(which: Which): Filter = filters[which] ?: Filter()
    fun order(which: Which): Order = library.sorting[which] ?: which.usual
    fun filter(which: Which, change: (Filter) -> Filter) {
        filters[which] = change(filter(which))
    }

    fun sort(which: Which, order: Order) = keep(library.copy(sorting = if (order == which.usual) library.sorting - which else library.sorting + (which to order)))

    /** Choosing the same once more turns it round. */
    fun sortBy(which: Which, by: By) = order(which).let { sort(which, if (it.by == by) it.copy(turned = !it.turned) else Order(by)) }

    fun reset(which: Which) {
        filters -= which
        if (order(which) != which.usual) sort(which, which.usual)
    }

    private val sieves = Which.entries.associateWith { derivedStateOf { Sieve(overview, it, kind(it), filter(it), order(it), today()) } }
    fun sieve(which: Which): Sieve = sieves.getValue(which).value

    fun sift(which: Which?) {
        if (which != null) message = null
        sifting = which
    }

    /** What chance has already picked; it comes again when everything had its turn. */
    private val picked = mutableSetOf<String>()

    /** Opens something from the list for later, by chance, out of what its filters leave. */
    fun surprise() {
        val ready = sieve(Which.Later).ready
        if (ready.isEmpty()) return
        val here = (pages.lastOrNull() as? Page.Of)?.id
        val new = ready.filter { it.id !in picked }.ifEmpty { picked.clear(); ready.filter { it.id != here }.ifEmpty { ready } }
        val one = new.random(random)
        picked += one.id
        sifting = null
        val follows = message?.word == Word.Picked && here != null
        if (follows) pages.removeLastOrNull()
        open(one, if (follows) null else "later")
        message = Message(next(), Word.Picked, if (ready.size > 1) ::surprise else null)
    }

    /** Whoever leaves the page, or does something with it, doesn't want another one. */
    private fun unpick() {
        if (message?.word == Word.Picked) message = null
    }

    fun choose(tab: Tab) {
        pages.clear()
        sifting = null
        unpick()
        if (tab == Tab.Search) newFirst = false
        this.tab = tab
    }

    /** The add button: the same search, but new titles come first and the keyboard is open. */
    fun add() {
        choose(Tab.Search)
        newFirst = true
        search("")
        adding++
    }

    fun back() {
        val page = pages.removeLastOrNull()
        unpick()
        if (page is Page.All) {
            val left = closeAll()
            if (left.isNotEmpty()) message = Message(next(), Word.NotSaved) { write(left) }
        }
    }

    fun openAbout() {
        pages += Page.About
    }

    /** The entry of the bar that is selected: a title that isn't saved belongs to the search. */
    val selected: Tab
        get() = when (val page = pages.lastOrNull()) {
            is Page.Of -> if (saved(page.id)) Tab.Library else Tab.Search
            is Page.All -> if (saved(page.id)) Tab.Library else Tab.Search
            else -> tab
        }

    // ---- titles

    /** Titles that were looked at but not saved. */
    private val looked = mutableStateMapOf<String, Title>()
    val loading = mutableStateMapOf<String, Boolean>()
    val problems = mutableStateMapOf<String, Problem>()

    fun known(id: String): Title? = overview.title(id) ?: looked[id]
    fun saved(id: String): Boolean = overview.title(id) != null

    fun open(title: Title, from: String? = null, season: Int? = null) {
        if (!saved(title.id)) looked.getOrPut(title.id) { title }
        unpick()
        if (turn?.title == title.id) turn = null
        pages += Page.Of(title.id, from, season)
        refresh(title.id)
    }

    /** Looks up what is still missing. Series go on, so they are looked up once a day. */
    fun refresh(id: String, again: Boolean = false) {
        val title = known(id) ?: return
        val now = today().toEpochDay()
        if (loading[id] == true || !again && title.checked != 0L && title.asked >= DETAILS && (title.kind != Kind.Series || title.checked >= now && title.seasons.isNotEmpty())) return
        loading[id] = true
        problems -= id
        viewModelScope.launch {
            try {
                val found = catalogue.details(title)
                update(id) { found.copy(checked = now, asked = DETAILS, seed = it.seed) }
            } catch (e: SourceException) {
                // What was looked up once is still good.
                if (again || title.checked == 0L) problems[id] = e.problem
            } finally {
                loading -= id
            }
        }
    }

    /** What was already asked for more since the app was opened. */
    private val tried = mutableSetOf<String>()
    private var catching: Job? = null

    /** Looks up what a filter wants to know and isn't there yet: titles that were never opened, or saved before the app asked for it. Slowly, and without a word when it fails. */
    fun catchUp() {
        if (catching?.isActive == true) return
        catching = viewModelScope.launch {
            while (true) {
                val title = library.titles.find { it.id !in tried && loading[it.id] != true && (it.asked < DETAILS || it.kind == Kind.Film && it.minutes == 0 && it.genres.isEmpty()) } ?: break
                tried += title.id
                try {
                    val found = catalogue.details(title)
                    update(title.id) { found.copy(checked = today().toEpochDay(), asked = DETAILS, seed = it.seed) }
                } catch (e: SourceException) {
                    if (e.problem == Problem.Offline) {
                        tried -= title.id
                        break
                    }
                }
                // The databases allow about two requests a second.
                delay(700)
            }
        }
    }

    /** The colour of its picture is worked out when its page is first seen. */
    fun learn(id: String, seed: Seed) = update(id) { it.copy(seed = seed) }

    private fun update(id: String, change: (Title) -> Title) {
        looked[id]?.let { looked[id] = change(it) }
        overview.title(id)?.let { keep(library.with(change(it))) }
    }

    private fun keep(changed: Library) {
        library = changed
        store.save(changed)
    }

    // ---- messages

    var message by mutableStateOf<Message?>(null)
        private set
    private var last = 0L

    private fun next(): Long {
        last = maxOf(System.currentTimeMillis(), last + 1, (library.entries.maxOfOrNull { it.id } ?: 0) + 1)
        return last
    }

    fun forget(message: Message? = this.message) {
        if (this.message == message) this.message = null
    }

    /** Changes the library in a way that can be taken back. */
    private fun change(word: Word, title: Title, change: (Library) -> Library) {
        val before = library
        val latest = known(title.id) ?: title
        // What is new should be seen, whatever its list was narrowed to.
        if (word == Word.Added || !saved(title.id)) filters.clear()
        // Its page stays open even when the title leaves the library.
        looked[title.id] = latest
        keep(change(library.with(latest)).tidied())
        message = Message(next(), word) {
            // What was looked up meanwhile stays.
            val fresh = library.titles.associateBy { it.id }
            keep(before.copy(titles = before.titles.map { fresh[it.id] ?: it }, sorting = library.sorting))
        }
    }

    // ---- rating

    var rating by mutableStateOf<Rating?>(null)
        private set

    /**
     * Opens the card for [entry], or for the latest entry when there is one: whoever presses "Change" wants to change it.
     * Only [again] writes a new one next to the old ones.
     */
    fun rate(title: Title, part: Part? = null, entry: Entry? = null, again: Boolean = false) {
        message = null
        rating = card(title, part ?: seasonOf(title), entry, again)
    }

    private fun card(title: Title, about: Part?, entry: Entry? = null, again: Boolean = false): Rating {
        val old = if (again) null else entry ?: overview.latest(title.id, about?.id)
        val best = overview.own(title.id, about?.id)
        val sort = if (again && best != null) Sort.Again else if (old?.score != null) Sort.Change else if (best != null) Sort.Again else Sort.First
        val date = old?.date ?: remembered(title)
        return Rating(known(title.id) ?: title, about, old?.score ?: best ?: overview.score(title.id, about?.id) ?: START, date.day, old?.note.orEmpty(), old?.id, sort, exact = date.exact)
    }

    private fun remembered(title: Title): When = library.dates[title.id]?.date ?: When(today())

    /** The parts that can be rated together with [part]: those of its season, or of its album. */
    fun line(title: Title, season: Int?): List<Part> = title.parts.filter { (title.kind != Kind.Series || it.season == season) && it.isOut(today()) }

    /** What is still without a score after the part on the card; at the end that is the season or the album itself. */
    fun following(rating: Rating): Step? {
        val part = rating.part?.takeIf { !it.isSeason } ?: return null
        // Correcting one rating is only that.
        if (rating.sort == Sort.Change && rating.trail == null) return null
        val line = line(rating.title, part.season)
        val left = line.drop(line.indexOfFirst { it.id == part.id } + 1).firstOrNull { overview.score(rating.title.id, it.id) == null }
        if (left != null) return Step(left)
        val whole = if (rating.title.kind == Kind.Series) rating.title.season(part.season) else null
        return if (overview.own(rating.title.id, whole?.id) == null) Step(whole) else null
    }

    /** The card stays open and goes on with the next part, on the same day. */
    fun saveAndNext() {
        val draft = rating ?: return
        val step = following(draft) ?: return save()
        write(draft)
        message = null
        val next = card(draft.title, step.part)
        // What was ticked off on a day of its own keeps it, unless a day was picked for all of them.
        val date = if (next.entry == null || draft.picked == true) draft.date else next.date
        rating = next.copy(day = date.day, exact = date.exact, picked = draft.picked, trail = draft.trail.orEmpty() + listOfNotNull(draft.part?.id))
    }

    /** Back to the part before. What was changed on the card is saved. */
    fun previous() {
        val draft = rating ?: return
        val part = draft.title.part(draft.trail?.lastOrNull()) ?: return
        if (draft.touched) write(draft)
        message = null
        rating = card(draft.title, part).copy(trail = draft.trail?.dropLast(1))
    }

    /** A series is always rated by the season; [title] alone means the one it is about right now. */
    private fun seasonOf(title: Title): Part? = if (title.kind == Kind.Series) title.season(overview.season(title, today())) else null

    fun set(value: Int) = draft { it.copy(value = value.coerceIn(0, HIGHEST)) }
    fun setDay(day: LocalDate) = draft { it.copy(day = minOf(day, today()), exact = Exact.Day, picked = false) }

    /** A day from the calendar, or only a month or a year. */
    fun pick(date: When) = draft { it.copy(day = minOf(date.day, today()), exact = date.exact, picked = true) }
    fun setNote(note: String) = draft { it.copy(note = note) }

    private fun draft(change: (Rating) -> Rating) {
        rating = rating?.let { change(it).copy(touched = true) }
    }

    /**
     * Swiping an untouched card away saves nothing; the button always saves.
     * Only an average that wasn't touched stays an average, and goes on following its parts.
     */
    fun save(always: Boolean = true) {
        val draft = rating ?: return
        rating = null
        val average = draft.sort == Sort.First && overview.score(draft.title.id, draft.part?.id) != null
        if (draft.touched || always && !average) write(draft)
    }

    fun cancel() {
        val draft = rating ?: return
        rating = null
        if (draft.touched) message = Message(next(), Word.NotSaved) { write(draft) }
    }

    private fun write(draft: Rating) {
        val day = draft.day.toEpochDay()
        change(if (draft.sort == Sort.Change) Word.Changed else Word.Saved, draft.title) { library ->
            val old = library.entries.find { it.id == draft.entry }
            val entry = (old ?: Entry(next(), draft.title.id, draft.part?.id, day)).copy(day = day, exact = draft.exact, score = draft.value, note = draft.note.trim())
            library.copy(entries = if (old == null) library.entries + entry else library.entries.map { if (it.id == old.id) entry else it }, later = library.later.filter { it.title != draft.title.id }, dates = library.dates.with(draft.title, draft.date, draft.picked))
        }
    }

    /** A film is watched at once, so only what has parts keeps the day that was picked. */
    private fun Map<String, Stamp>.with(title: Title, date: When, picked: Boolean?): Map<String, Stamp> =
        if (title.kind == Kind.Film || picked == null) this else if (picked) this + (title.id to date.stamp()) else this - title.id

    // ---- many at once

    var batch by mutableStateOf<Batch?>(null)
        private set

    /** The other seasons of the series that something was set for while the page is open, the last one shown at the end. */
    private var aside by mutableStateOf<List<Batch>>(emptyList())

    var turn by mutableStateOf<Turn?>(null)
        private set
    private var turns = 0

    fun rateAll(title: Title, season: Int?) {
        val new = batchOf(known(title.id) ?: title, season)
        message = null
        aside = emptyList()
        batch = new
        pages += Page.All(title.id, new.season)
    }

    /** The page goes on with another season. What was set for the one before is kept until everything is saved. */
    fun seasonOfAll(season: Int) {
        val left = batch ?: return
        if (left.season == null || left.season == season) return
        val kept = if (left.touched) aside + left else aside
        batch = kept.find { it.season == season } ?: batchOf(left.title, season, kept.lastOrNull { it.dated }?.date)
        aside = kept.filter { it.season != season }
    }

    /** @param picked the day that was chosen for another season on the same page. */
    private fun batchOf(title: Title, season: Int?, picked: When? = null): Batch {
        val whole = if (title.kind == Kind.Series) title.season(season ?: title.seasonNumbers.first()) else null
        val parts = line(title, whole?.season)
        // When all that is there has the same day, that is the day of this page.
        val there = (parts + whole).mapNotNull { overview.history(title.id, it?.id).firstOrNull()?.date }
        val date = there.firstOrNull()?.takeIf { one -> there.all { it.same(one) } } ?: picked ?: remembered(title)
        return Batch(title, whole?.season, whole, parts, date)
    }

    fun setAll(part: Part?, value: Int) {
        batch = batch?.let { it.copy(scores = it.scores + (part?.id to value.coerceIn(0, HIGHEST))) }
    }

    fun pickAll(date: When) {
        batch = batch?.copy(date = date, dated = true)
    }

    /** The ratings that saving would write or change. */
    fun changes(batch: Batch): Int = (batch.parts.map { it.id } + batch.whole?.id).count { it in batch.scores || batch.dated && overview.score(batch.title.id, it) != null && overview.latest(batch.title.id, it)?.score != null }

    /** The same for all seasons of the page together. */
    val allChanges: Int get() = (aside + listOfNotNull(batch)).sumOf { changes(it) }

    fun saveAll() {
        if (batch == null) return
        pages.removeLastOrNull()
        val done = closeAll()
        if (done.isEmpty()) return
        done.last().let { last -> if (last.season != null) turn = Turn(last.title.id, last.season, ++turns) }
        write(done)
    }

    /** Ends the page and gives back what was set on it, the season that was shown at the end. */
    private fun closeAll(): List<Batch> {
        val all = aside + listOfNotNull(batch)
        batch = null
        aside = emptyList()
        return all.filter { it.touched }
    }

    /** All seasons of one page are one step, which is also taken back at once. */
    private fun write(batches: List<Batch>) = change(Word.Saved, batches.first().title) { library ->
        val title = batches.first().title
        val id = title.id
        val entries = library.entries.associateByTo(LinkedHashMap()) { it.id }
        for (batch in batches) for (part in batch.parts.map { it.id } + batch.whole?.id) {
            val stamp = batch.date.stamp()
            val value = batch.scores[part]
            val old = overview.latest(id, part)
            val rated = old?.score != null
            // Without a score nothing changes. A rating that was there keeps its day, unless a day was chosen on this page.
            if (value == null && !(batch.dated && rated)) continue
            val entry = old ?: Entry(next(), id, part, stamp.day)
            val moved = if (batch.dated || old == null) entry.copy(day = stamp.day, exact = stamp.exact) else entry
            entries[entry.id] = moved.copy(score = value ?: entry.score)
        }
        val dated = batches.lastOrNull { it.dated }
        library.copy(entries = entries.values.toList(), later = library.later.filter { it.title != id }, dates = if (dated == null) library.dates else library.dates.with(title, dated.date, true))
    }

    /** Takes the entry on the card out of the diary. */
    fun removeEntry() {
        val draft = rating ?: return
        rating = null
        change(Word.Removed, draft.title) { it.copy(entries = it.entries.filter { entry -> entry.id != draft.entry }) }
    }

    // ---- seen, later, remove

    private fun word(title: Title) = if (title.kind == Kind.Music) Word.Heard else Word.Seen

    /** Ticks something off without a score, or takes that back. A series as a whole means every season that is out. */
    fun tick(title: Title, part: Part? = null) {
        val parts = if (part == null && title.kind == Kind.Series) title.seasonNumbers.map(title::season).filter { it.isOut(today()) }.ifEmpty { listOf(title.season(title.seasonNumbers.first())) } else listOf(part)
        val ticked = parts.mapNotNull { overview.latest(title.id, it?.id) }.filter { it.score == null }
        if (ticked.size == parts.size) {
            change(Word.Removed, title) { it.copy(entries = it.entries - ticked.toSet()) }
        } else {
            val day = today().toEpochDay()
            val new = parts.filter { one -> ticked.none { it.part == one?.id } }.map { Entry(next(), title.id, it?.id, day) }
            change(word(title), title) { it.copy(entries = it.entries + new, later = it.later.filter { wish -> wish.title != title.id }) }
        }
    }

    fun wish(title: Title) {
        if (overview.wish(title.id) != null) {
            change(Word.Removed, title) { it.copy(later = it.later.filter { wish -> wish.title != title.id }) }
        } else {
            change(Word.Added, title) { it.copy(later = it.later + Wish(title.id, today().toEpochDay())) }
        }
    }

    /** Why it is on the list. */
    fun setReason(title: Title, note: String) = keep(library.copy(later = library.later.map { if (it.title == title.id) it.copy(note = note.trim()) else it }))

    /** The diary still knows that it was seen. */
    fun removeScore(title: Title, part: Part? = null) = change(Word.Removed, title) { it.copy(entries = it.entries.map { entry -> if (entry.title == title.id && entry.part == part?.id) entry.copy(score = null) else entry }) }

    fun remove(title: Title) = change(Word.Removed, title) { it.copy(entries = it.entries.filter { entry -> entry.title != title.id }, later = it.later.filter { wish -> wish.title != title.id }) }

    // ---- search

    var query by mutableStateOf("")
        private set
    var newFirst by mutableStateOf(false)
        private set

    /** Counts how often the add button was pressed, so the field knows when to open the keyboard. */
    var adding by mutableStateOf(0)
        private set
    var found by mutableStateOf(Found(emptyList()))
        private set
    var searching by mutableStateOf(false)
        private set
    private var job: Job? = null

    /** What is new: found, and not in the library when it was found. A title that is kept for later meanwhile stays in its place. */
    var fresh by mutableStateOf<List<Title>>(emptyList())
        private set

    /** What is typed, found in the own library. */
    val mine: List<Title>
        get() {
            val text = plain(query)
            if (text.isEmpty()) return emptyList()
            val above = fresh.mapTo(HashSet()) { it.id }
            return (overview.shelf + overview.wishes.map { it.title }).distinctBy { it.id }.filter { it.id !in above && (text in plain(it.name) || text in plain(it.by)) }
        }

    private fun notOwn(titles: List<Title>): List<Title> {
        val own = library.titles.mapTo(HashSet()) { it.id }
        val names = library.titles.mapTo(HashSet()) { Triple(plain(it.name), it.kind, it.year) }
        return titles.filter { it.id !in own && (it.year == null || Triple(plain(it.name), it.kind, it.year) !in names) }
    }

    /** The last things that were watched, heard or rated. */
    val recent: List<Title> get() = overview.diary.map { it.title }.distinctBy { it.id }.take(12)

    fun search(text: String) {
        if (text == query && found.problem == null) return
        query = text
        job?.cancel()
        if (text.isBlank()) {
            found = Found(emptyList())
            fresh = emptyList()
            searching = false
            return
        }
        searching = true
        job = viewModelScope.launch {
            // Not for every letter.
            delay(typing)
            found = catalogue.search(text)
            fresh = notOwn(found.titles)
            searching = false
        }
    }

    fun searchAgain() {
        val text = query
        query = ""
        search(text)
    }
}
