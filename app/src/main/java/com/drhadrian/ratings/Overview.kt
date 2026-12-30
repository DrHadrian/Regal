package com.drhadrian.ratings

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.TemporalAdjusters

/** What a score belongs to: a title, or one of its parts. */
data class Key(val title: String, val part: String? = null)

/** Something with a score, to compare with. */
data class Rated(val name: String, val picture: String?, val score: Int)

/**
 * One row of the diary: a single thing, or several parts of one title from the same day.
 * When only the month or the year is known, [day] is the first day of it.
 */
data class Row(val day: LocalDate, val title: Title, val entries: List<Pair<Entry, Part?>>, val exact: Exact = Exact.Day) {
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

/** A series or an album that is not finished: what comes next, and how far its season or the album is. */
data class Watching(val title: Title, val next: Part, val seen: Int, val total: Int)

/** Something finished without a score; [part] is the season of a series. */
data class Waiting(val title: Title, val part: Part?, val entry: Entry)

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

    /** A series as a whole has the average of its seasons. */
    fun score(title: String, part: String? = null): Int? = scores[Key(title, part)]?.score ?: if (part == null) average(title) else null
    private fun average(title: String): Int? = seasonScores(title).let { if (it.isEmpty()) null else Math.round(it.average()).toInt() }

    /** The latest score of every season that has one. */
    fun seasonScores(title: String): List<Int> = byTitle[title].orEmpty().map { it.part }.distinct().filter(::isSeason).mapNotNull { scores[Key(title, it)]?.score }

    /** The average of those [parts] that have a score. */
    fun average(title: Title, parts: List<Part>): Int? = parts.mapNotNull { scores[Key(title.id, it.id)]?.score }.let { if (it.isEmpty()) null else Math.round(it.average()).toInt() }

    fun seen(title: String, part: String? = null): Boolean = Key(title, part) in seen

    /** Whether anything of it was watched, heard or rated. */
    fun known(title: String): Boolean = title in byTitle

    /** The latest entry of a title or part, with or without a score. */
    fun latest(title: String, part: String? = null): Entry? = byTitle[title]?.find { it.part == part }

    /** All scores a title or a season was given, newest first. */
    fun history(title: String, part: String? = null): List<Entry> = byTitle[title].orEmpty().filter { it.part == part && it.score != null }

    /** The season something was written down for last. */
    fun lastSeason(title: Title): Int? = byTitle[title.id].orEmpty().firstNotNullOfOrNull { title.part(it.part)?.season }

    /** The season a series is about right now: the one that goes on, the last one, or the first. */
    fun season(title: Title, today: LocalDate): Int = (if (known(title.id)) next(title, today)?.season?.takeIf { it == lastSeason(title) } else null) ?: lastSeason(title) ?: title.seasonNumbers.first()

    /** All rated and seen titles: highest score first, those without one last. */
    val shelf: List<Title> = byTitle.keys.mapNotNull(titles::get).sortedWith(compareByDescending<Title> { score(it.id) ?: -1 }.thenBy { it.name.lowercase() })

    /** Newest first. */
    val wishes: List<LaterRow> = library.later.sortedByDescending { it.day }.mapNotNull { wish -> titles[wish.title]?.let { LaterRow(it, wish) } }

    /** The diary, newest day first. Several parts of a title from one day are one row. What has no day stands at the end of its month, or of its year. */
    val diary: List<Row> = newest.groupBy { it.date.from to it.exact }.entries.sortedWith(compareByDescending<Map.Entry<Pair<LocalDate, Exact>, List<Entry>>> { it.key.first }.thenBy { it.key.second }).flatMap { (date, entries) ->
        val (day, exact) = date
        val rows = LinkedHashMap<String, MutableList<Pair<Entry, Part?>>>()
        for (entry in entries) {
            val title = titles[entry.title] ?: continue
            val key = if (entry.part == null) "${entry.title} own" else if (isSeason(entry.part)) "${entry.title} seasons" else entry.title
            rows.getOrPut(key) { mutableListOf() } += entry to title.part(entry.part)
        }
        rows.values.map { found ->
            Row(day, titles.getValue(found.first().first.title), found.sortedWith(compareBy({ it.second?.season ?: 0 }, { it.second?.number ?: 0 })), exact)
        }
    }

    /** Titles and seasons are compared with each other, and episodes with tracks. */
    private fun whole(part: String?) = part == null || isSeason(part)

    /** The best next to [value]: the one just below or the same, and the one just above. */
    fun neighbours(value: Int, key: Key): Pair<Rated?, Rated?> {
        val others = scores.entries.filter { whole(it.key.part) == whole(key.part) && it.key != key }.mapNotNull { (other, entry) ->
            val title = titles[other.title] ?: return@mapNotNull null
            Rated(title.part(other.part)?.takeIf { !it.isSeason }?.name ?: title.name, title.picture, entry.score ?: return@mapNotNull null)
        }.sortedWith(compareBy({ it.score }, { it.name }))
        return others.lastOrNull { it.score <= value } to others.firstOrNull { it.score > value }
    }

    /** The episode after the last one seen, as long as it is out. */
    fun next(title: Title, today: LocalDate): Part? {
        val done = title.seasonNumbers.filter { done(title, it) }
        val last = title.parts.indexOfLast { it.season in done || seen(title.id, it.id) }
        return title.parts.drop(last + 1).firstOrNull()?.takeIf { it.isOut(today) }
    }

    /**
     * A season is done when it was ticked off, or rated without noting any episode.
     * One that is rated while its episodes are noted goes on.
     */
    fun done(title: Title, season: Int): Boolean {
        val entry = latest(title.id, seasonId(season)) ?: return false
        return entry.score == null || title.parts.none { it.season == season && seen(title.id, it.id) }
    }

    /** How many episodes of a season were seen, and how many it has. */
    fun progress(title: Title, season: Int): Pair<Int, Int> = title.parts.filter { it.season == season }.let { parts -> parts.count { seen(title.id, it.id) } to parts.size }

    /** Series that were begun and go on, the last one watched first. */
    fun watching(today: LocalDate): List<Watching> = byTitle.keys.mapNotNull(titles::get).filter { it.kind == Kind.Series }.mapNotNull { title ->
        val begun = title.parts.any { seen(title.id, it.id) }
        val next = if (begun) next(title, today) else null
        next?.let { progress(title, it.season).let { (seen, total) -> Watching(title, next, seen, total) } }
    }

    /** How many tracks of an album were heard, and how many it has. */
    fun heard(album: Title): Pair<Int, Int> = album.parts.count { seen(album.id, it.id) } to album.parts.size

    /** The next track of an album that was begun. It is over with its last track, or once the album itself was rated or ticked off. */
    fun nextTrack(album: Title): Part? {
        val last = album.parts.indexOfLast { seen(album.id, it.id) }
        if (album.kind != Kind.Music || last < 0 || seen(album.id)) return null
        // What was skipped comes after the end.
        return (album.parts.drop(last + 1) + album.parts.take(last)).firstOrNull { !seen(album.id, it.id) }
    }

    /** Albums that were begun and go on, the last one heard first. */
    fun listening(): List<Watching> = byTitle.keys.mapNotNull(titles::get).mapNotNull { album ->
        nextTrack(album)?.let { next -> heard(album).let { (heard, total) -> Watching(album, next, heard, total) } }
    }

    /** What was finished in the last two weeks and still has no score. */
    fun unrated(today: LocalDate): Waiting? = newest.asSequence().takeWhile { it.day > today.toEpochDay() - 14 }.filter { it.exact == Exact.Day }.firstNotNullOfOrNull { entry ->
        val title = titles[entry.title] ?: return@firstNotNullOfOrNull null
        val part = title.part(entry.part)
        // With its last track or episode, the album or season is finished.
        val siblings = title.parts.filter { title.kind != Kind.Series || it.season == part?.season }
        if (part != null && !part.isSeason && (siblings.lastOrNull()?.id != part.id || siblings.any { !seen(title.id, it.id) })) return@firstNotNullOfOrNull null
        val about = if (title.kind == Kind.Series) title.season(part?.season ?: title.seasonNumbers.first()) else null
        if (score(title.id, about?.id) == null) Waiting(title, about, entry) else null
    }

    /** Every rated title once, with its newest score. */
    private val rated: List<Pair<Title, Entry>> = newest.filter { it.score != null && whole(it.part) }.distinctBy { it.title }.mapNotNull { entry -> titles[entry.title]?.let { it to entry } }

    fun best(year: Int): List<Title> = rated.filter { LocalDate.ofEpochDay(it.second.day).year == year }.map { it.first }.sortedWith(compareByDescending<Title> { score(it.id) }.thenBy { it.name }).take(12)

    fun rated(month: YearMonth): List<Title> = rated.filter { it.second.exact != Exact.Year && YearMonth.from(LocalDate.ofEpochDay(it.second.day)) == month }.map { it.first }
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
