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
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

enum class Tab { Home, Search, Diary, Library }

sealed interface Page {
    /** [from] says which picture was pressed, so the page can grow out of it. */
    data class Of(val id: String, val from: String? = null, val season: Int? = null) : Page

    data object About : Page
}

/**
 * What the rating card is about, and what was changed on it so far.
 * @param entry the entry of the diary that is changed; null when a new one is written.
 */
data class Rating(val title: Title, val part: Part?, val value: Int, val day: LocalDate, val note: String, val entry: Long? = null, val sort: Sort = Sort.First, val touched: Boolean = false)

/** The first score, a correction of one that exists, or another one after watching or hearing it again. */
enum class Sort { First, Change, Again }

enum class Word { Saved, Changed, NotSaved, Added, Removed, Seen, Heard }

/** What just happened, and the way back. */
class Message(val id: Long, val word: Word, val back: () -> Unit)

/** All state and every action, without Android screens, so it is tested without a phone. */
class AppModel(private val store: Store, private val catalogue: Catalogue, val today: () -> LocalDate = LocalDate::now, private val typing: Long = 350) : ViewModel() {
    var library by mutableStateOf(store.load().seasoned())
        private set
    val overview by derivedStateOf { Overview(library) }

    // ---- where we are

    var tab by mutableStateOf(Tab.Home)
        private set
    val pages = mutableStateListOf<Page>()

    /** The right half of the library: what is kept for later. */
    var showsLater by mutableStateOf(false)

    fun choose(tab: Tab) {
        pages.clear()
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
        pages.removeLastOrNull()
    }

    fun openAbout() {
        pages += Page.About
    }

    /** The entry of the bar that is selected: a title that isn't saved belongs to the search. */
    val selected: Tab
        get() = when (val page = pages.lastOrNull()) {
            is Page.Of -> if (saved(page.id)) Tab.Library else Tab.Search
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
        pages += Page.Of(title.id, from, season)
        refresh(title.id)
    }

    /** Looks up what is still missing. Series go on, so they are looked up once a day. */
    fun refresh(id: String, again: Boolean = false) {
        val title = known(id) ?: return
        val now = today().toEpochDay()
        if (loading[id] == true || !again && title.checked != 0L && (title.kind != Kind.Series || title.checked >= now && title.seasons.isNotEmpty())) return
        loading[id] = true
        problems -= id
        viewModelScope.launch {
            try {
                val found = catalogue.details(title)
                update(id) { found.copy(checked = now, seed = it.seed) }
            } catch (e: SourceException) {
                // What was looked up once is still good.
                if (again || title.checked == 0L) problems[id] = e.problem
            } finally {
                loading -= id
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
        // Its page stays open even when the title leaves the library.
        looked[title.id] = latest
        keep(change(library.with(latest)).tidied())
        message = Message(next(), word) {
            // What was looked up meanwhile stays.
            val fresh = library.titles.associateBy { it.id }
            keep(before.copy(titles = before.titles.map { fresh[it.id] ?: it }))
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
        val about = part ?: seasonOf(title)
        val old = if (again) null else entry ?: overview.latest(title.id, about?.id)
        val best = overview.score(title.id, about?.id)
        val sort = if (again && best != null) Sort.Again else if (old?.score != null) Sort.Change else if (best != null) Sort.Again else Sort.First
        message = null
        rating = Rating(known(title.id) ?: title, about, old?.score ?: best ?: START, old?.let { LocalDate.ofEpochDay(it.day) } ?: today(), old?.note.orEmpty(), old?.id, sort)
    }

    /** A series is always rated by the season; [title] alone means the one it is about right now. */
    private fun seasonOf(title: Title): Part? = if (title.kind == Kind.Series) title.season(overview.season(title, today())) else null

    fun set(value: Int) = draft { it.copy(value = value.coerceIn(0, HIGHEST)) }
    fun setDay(day: LocalDate) = draft { it.copy(day = minOf(day, today())) }
    fun setNote(note: String) = draft { it.copy(note = note) }

    private fun draft(change: (Rating) -> Rating) {
        rating = rating?.let { change(it).copy(touched = true) }
    }

    /** Swiping an untouched card away saves nothing; the button always saves. */
    fun save(always: Boolean = true) {
        val draft = rating ?: return
        rating = null
        if (always || draft.touched) write(draft)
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
            val entry = (old ?: Entry(next(), draft.title.id, draft.part?.id, day)).copy(day = day, score = draft.value, note = draft.note.trim())
            library.copy(entries = if (old == null) library.entries + entry else library.entries.map { if (it.id == old.id) entry else it }, later = library.later.filter { it.title != draft.title.id })
        }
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
