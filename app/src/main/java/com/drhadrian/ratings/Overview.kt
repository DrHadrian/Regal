package com.drhadrian.ratings

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.TemporalAdjusters

/** What a score belongs to: a title, or one of its parts. */
data class Key(val title: String, val part: String? = null)

/** Something with a score, to compare with. */
data class Rated(val name: String, val picture: String?, val score: Int)

/** One row of the diary: a single thing, or several parts of one title from the same day. */
data class Row(val day: LocalDate, val title: Title, val entries: List<Pair<Entry, Part?>>) {
    val group: Boolean get() = entries.size > 1
    val single: Entry get() = entries.first().first
    val part: Part? get() = entries.first().second

    /** The score, or the average of those parts that have one. */
    val score: Int?
        get() {
            val scores = entries.mapNotNull { it.first.score }
            return if (scores.isEmpty()) null else Math.round(scores.average()).toInt()
        }
}

/** A series that is not finished: what comes next, and how far its season is. */
data class Watching(val title: Title, val next: Part, val seen: Int, val total: Int)

data class LaterRow(val title: Title, val wish: Wish)

/** Everything the screens want to know about a library, worked out only once. */
class Overview(val library: Library) {
    private val titles = library.titles.associateBy { it.id }
    private val newest = library.entries.sortedWith(compareByDescending<Entry> { it.day }.thenByDescending { it.id })
    private val byTitle = newest.groupBy { it.title }
    private val later = library.later.associateBy { it.title }

    /** The latest score of everything that has one. */
    private val scores: Map<Key, Entry> = HashMap<Key, Entry>().apply { newest.forEach { if (it.score != null) putIfAbsent(Key(it.title, it.part), it) } }
    private val seen: Set<Key> = library.entries.mapTo(HashSet()) { Key(it.title, it.part) }

    fun title(id: String): Title? = titles[id]
    fun wish(id: String): Wish? = later[id]
    fun score(title: String, part: String? = null): Int? = scores[Key(title, part)]?.score
    fun seen(title: String, part: String? = null): Boolean = Key(title, part) in seen

    /** Whether anything of it was watched, heard or rated. */
    fun known(title: String): Boolean = title in byTitle

    /** The latest entry of a title or part, with or without a score. */
    fun latest(title: String, part: String? = null): Entry? = byTitle[title]?.find { it.part == part }

    /** All scores a title was given, newest first. */
    fun history(title: String): List<Entry> = byTitle[title].orEmpty().filter { it.part == null && it.score != null }

    /** All rated and seen titles: highest score first, those without one last. */
    val shelf: List<Title> = byTitle.keys.mapNotNull(titles::get).sortedWith(compareByDescending<Title> { score(it.id) ?: -1 }.thenBy { it.name.lowercase() })

    /** Newest first. */
    val wishes: List<LaterRow> = library.later.sortedByDescending { it.day }.mapNotNull { wish -> titles[wish.title]?.let { LaterRow(it, wish) } }

    /** The diary, newest day first. Several parts of a title from one day are one row. */
    val diary: List<Row> = newest.groupBy { it.day }.flatMap { (day, entries) ->
        val rows = LinkedHashMap<String, MutableList<Pair<Entry, Part?>>>()
        for (entry in entries) {
            val title = titles[entry.title] ?: continue
            val key = if (entry.part == null) "${entry.title} own" else entry.title
            rows.getOrPut(key) { mutableListOf() } += entry to title.part(entry.part)
        }
        rows.values.map { found ->
            Row(LocalDate.ofEpochDay(day), titles.getValue(found.first().first.title), found.sortedWith(compareBy({ it.second?.season ?: 0 }, { it.second?.number ?: 0 })))
        }
    }

    /** The best next to [value]: the one just below or the same, and the one just above. */
    fun neighbours(value: Int, key: Key): Pair<Rated?, Rated?> {
        val others = scores.entries.filter { (it.key.part == null) == (key.part == null) && it.key != key }.mapNotNull { (other, entry) ->
            val title = titles[other.title] ?: return@mapNotNull null
            Rated(title.part(other.part)?.name ?: title.name, title.picture, entry.score ?: return@mapNotNull null)
        }.sortedWith(compareBy({ it.score }, { it.name }))
        return others.lastOrNull { it.score <= value } to others.firstOrNull { it.score > value }
    }

    /** The episode after the last one seen, as long as it is out. */
    fun next(title: Title, today: LocalDate): Part? {
        val last = title.parts.indexOfLast { seen(title.id, it.id) }
        return title.parts.drop(last + 1).firstOrNull()?.takeIf { it.isOut(today) }
    }

    /** A series that was last ticked off as a whole is finished, however many episodes were noted. */
    fun finished(title: Title): Boolean = byTitle[title.id]?.firstOrNull()?.let { it.part == null && it.score == null } == true

    /** How many episodes of a season were seen, and how many it has. */
    fun progress(title: Title, season: Int): Pair<Int, Int> = title.parts.filter { it.season == season }.let { parts -> parts.count { seen(title.id, it.id) } to parts.size }

    /** Series that were begun and go on, the last one watched first. */
    fun watching(today: LocalDate): List<Watching> = byTitle.keys.mapNotNull(titles::get).filter { it.kind == Kind.Series && !finished(it) }.mapNotNull { title ->
        val begun = title.parts.any { seen(title.id, it.id) }
        val next = if (begun) next(title, today) else null
        next?.let { progress(title, it.season).let { (seen, total) -> Watching(title, next, seen, total) } }
    }

    /** What was finished in the last two weeks and still has no score. */
    fun unrated(today: LocalDate): Pair<Title, Entry>? = newest.asSequence().takeWhile { it.day > today.toEpochDay() - 14 }.firstNotNullOfOrNull { entry ->
        val title = titles[entry.title] ?: return@firstNotNullOfOrNull null
        val finished = entry.part == null || title.parts.lastOrNull()?.id == entry.part && title.parts.all { seen(title.id, it.id) }
        if (finished && score(title.id) == null) title to entry else null
    }

    private val rated: List<Pair<Title, Entry>> = scores.values.filter { it.part == null }.mapNotNull { entry -> titles[entry.title]?.let { it to entry } }

    fun best(year: Int): List<Title> = rated.filter { LocalDate.ofEpochDay(it.second.day).year == year }.sortedWith(compareByDescending<Pair<Title, Entry>> { it.second.score }.thenBy { it.first.name }).take(12).map { it.first }

    fun rated(month: YearMonth): List<Title> = rated.filter { YearMonth.from(LocalDate.ofEpochDay(it.second.day)) == month }.sortedWith(compareByDescending<Pair<Title, Entry>> { it.second.day }.thenByDescending { it.second.id }).map { it.first }
}

fun Part.isOut(today: LocalDate): Boolean = released == null || released <= today.toEpochDay()

fun Title.isOut(today: LocalDate): Boolean = released == null || released <= today.toEpochDay()

/** The parts of the list for later. */
enum class Since { ThisWeek, ThisMonth, Month }

data class Section(val since: Since, val month: YearMonth)

fun sectionOf(day: Long, today: LocalDate): Section {
    val date = LocalDate.ofEpochDay(day)
    val monday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    val month = YearMonth.from(date)
    return Section(if (date >= monday) Since.ThisWeek else if (month == YearMonth.from(today)) Since.ThisMonth else Since.Month, if (date >= monday) YearMonth.from(today) else month)
}
