package com.drhadrian.ratings

import java.time.LocalDate
import java.time.YearMonth
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

internal val AppJson = Json {
    ignoreUnknownKeys = true
    explicitNulls = false
    coerceInputValues = true
}

/** Scores are counted in tenths, so 8.7 is 87 and nothing is ever rounded by accident. */
const val HIGHEST = 100

/** Where the slider stands for something that has no score yet. */
const val START = 70

@Serializable
enum class Kind { Music, Film, Series }

/** A track or an episode. Days are counted since 1 January 1970, like everywhere in this app. */
@Serializable
data class Part(
    val id: String,
    val name: String,
    val number: Int = 0,
    val season: Int = 0,
    val picture: String? = null,
    val released: Long? = null,
) {
    /** A whole season is rated like an episode or a track: it is a part, too. */
    val isSeason: Boolean get() = isSeason(id)
}

private const val SEASON = "season "
fun seasonId(number: Int): String = "$SEASON$number"
fun isSeason(part: String?): Boolean = part != null && part.startsWith(SEASON)

/** What is known of a season besides its episodes. */
@Serializable
data class Season(val number: Int, val picture: String? = null, val released: Long? = null, val about: String = "")

/** Goes up when the databases are asked for something more: 1 is genres, the length of episodes and whether a series is over. */
const val DETAILS = 1

/** An album, a film or a series. */
@Serializable
data class Title(
    val id: String,
    val kind: Kind,
    val name: String,
    /** Artist, director or network. */
    val by: String = "",
    val year: Int? = null,
    val released: Long? = null,
    val minutes: Int = 0,
    val label: String = "",
    val about: String = "",
    val picture: String? = null,
    val parts: List<Part> = emptyList(),
    val seasons: List<Season> = emptyList(),
    /** The day its details were looked up; 0 means never. */
    val checked: Long = 0,
    /** How much was asked for then; less than [DETAILS] means that this app wants to know more by now. */
    val asked: Int = 0,
    /** What the page of this title takes its tint from. */
    val seed: Seed? = null,
    /** One episode of a series, on average. */
    val episode: Int = 0,
    val genres: List<String> = emptyList(),
    /** No more episodes will come. */
    val over: Boolean = false,
) {
    fun part(id: String?): Part? = if (id == null) null else if (isSeason(id)) id.removePrefix(SEASON).toIntOrNull()?.let(::season) else parts.find { it.id == id }

    /** The numbers of its seasons. A series whose episodes aren't known yet has one. */
    val seasonNumbers: List<Int> get() = parts.map { it.season }.distinct().ifEmpty { listOf(1) }

    fun season(number: Int): Part = seasons.find { it.number == number }.let { known ->
        Part(seasonId(number), "", 0, number, known?.picture, known?.released ?: parts.firstOrNull { it.season == number }?.released)
    }
}

/** How much of a date is known. */
@Serializable
enum class Exact { Day, Month, Year }

/** When something happened. Of a month or a year [day] is the last day it can have been, so later things still come later. */
data class When(val day: LocalDate, val exact: Exact = Exact.Day) {
    /** The first day it can have been. */
    val from: LocalDate
        get() = when (exact) {
            Exact.Day -> day
            Exact.Month -> day.withDayOfMonth(1)
            Exact.Year -> day.withDayOfYear(1)
        }

    fun same(other: When): Boolean = exact == other.exact && from == other.from

    companion object {
        /** Whatever is known of a date; nothing is ever ahead of [today]. */
        fun of(year: Int, month: Int?, day: Int?, today: LocalDate): When = when {
            month == null -> When(minOf(LocalDate.of(year, 12, 31), today), Exact.Year)
            day == null -> When(minOf(YearMonth.of(year, month).atEndOfMonth(), today), Exact.Month)
            else -> When(minOf(LocalDate.of(year, month, day), today))
        }
    }
}

/** The same, as it is stored. */
@Serializable
data class Stamp(val day: Long, val exact: Exact = Exact.Day) {
    val date: When get() = When(LocalDate.ofEpochDay(day), exact)
}

fun When.stamp() = Stamp(day.toEpochDay(), exact)

/** One thing watched or heard on one day, with or without a score. */
@Serializable
data class Entry(
    /** When it was written down; later ones are larger. */
    val id: Long,
    val title: String,
    val part: String? = null,
    val day: Long,
    val score: Int? = null,
    val note: String = "",
    /** Whether [day] is meant, or only its month or its year. */
    val exact: Exact = Exact.Day,
) {
    val date: When get() = When(LocalDate.ofEpochDay(day), exact)
}

/** Something for later. */
@Serializable
data class Wish(val title: String, val day: Long, val note: String = "")

@Serializable
data class Library(
    val titles: List<Title> = emptyList(),
    val entries: List<Entry> = emptyList(),
    val later: List<Wish> = emptyList(),
    /** The day that was picked last for a series or an album; its next rating begins there, until another one is chosen. */
    val dates: Map<String, Stamp> = emptyMap(),
    /** How each list is sorted, unless it is as it always was. */
    val sorting: Map<Which, Order> = emptyMap(),
) {
    /** Adds the title, or brings it up to date. */
    fun with(title: Title): Library = if (titles.any { it.id == title.id }) copy(titles = titles.map { if (it.id == title.id) title else it }) else copy(titles = titles + title)

    /** Series used to be rated as a whole. Such a score belongs to the season that was watched then. */
    fun seasoned(): Library {
        val series = titles.filter { it.kind == Kind.Series }.associateBy { it.id }
        return if (entries.none { it.part == null && it.title in series }) this else copy(
            entries = entries.map { entry ->
                val title = series[entry.title]
                if (title == null || entry.part != null) return@map entry
                val watched = entries.filter { it.title == title.id && it.day <= entry.day }.mapNotNull { title.part(it.part)?.season }
                entry.copy(part = seasonId(watched.maxOrNull() ?: title.seasonNumbers.first()))
            },
        )
    }

    /** Nothing stays that nobody asked for: titles without an entry and without a wish go. */
    fun tidied(): Library {
        val used = entries.mapTo(HashSet()) { it.title } + later.map { it.title }
        return if (titles.all { it.id in used } && dates.keys.all { it in used }) this else copy(titles = titles.filter { it.id in used }, dates = dates.filterKeys { it in used })
    }
}

/** "8.7", and "10" for the highest. */
fun shown(score: Int): String = if (score >= HIGHEST) "10" else "${score / 10}.${score % 10}"

/** Reads what somebody typed: a comma works too, at most one decimal, at most 10. Null when it is no score. */
fun typed(text: String): Int? {
    if (!Regex("""\d{1,2}([.,]\d?)?""").matches(text)) return null
    val parts = text.split('.', ',')
    val score = parts[0].toInt() * 10 + (parts.getOrNull(1)?.toIntOrNull() ?: 0)
    return score.takeIf { it <= HIGHEST }
}
