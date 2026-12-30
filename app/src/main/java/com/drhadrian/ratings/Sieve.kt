package com.drhadrian.ratings

import java.time.LocalDate
import java.time.YearMonth
import kotlinx.serialization.Serializable

/** The lists that can be sorted and filtered, each one on its own. */
@Serializable
enum class Which(val sorts: List<By>) {
    Library(listOf(By.Score, By.Rated, By.Released, By.Title)),
    Later(listOf(By.Added, By.Length, By.Released, By.Title)),

    /** A diary is always in the order of its days. */
    Diary(emptyList()),
    ;

    val usual: Order get() = Order(sorts.firstOrNull() ?: By.Rated)
}

@Serializable
enum class By { Score, Rated, Added, Length, Released, Title }

/** Each way of sorting begins with what is wanted most: the best, the newest, the shortest, A. [turned] is the other way round. */
@Serializable
data class Order(val by: By, val turned: Boolean = false)

/** Things that are so or not. */
enum class Only { OutNow, Finished, Noted, Again, Unrated }

/** One year, or the ten of a decade. */
data class Years(val from: Int, val to: Int = from) {
    operator fun contains(year: Int) = year in from..to
}

/** What a list is narrowed to. Of genres and years one is enough; everything else has to be so. */
data class Filter(val from: Int = 0, val to: Int = HIGHEST, val minutes: Int = 0, val genres: Set<String> = emptySet(), val only: Set<Only> = emptySet(), val years: Set<Years> = emptySet()) {
    val anyScore: Boolean get() = from == 0 && to == HIGHEST
    val used: Boolean get() = this != Filter()

    internal fun lets(one: Traits): Boolean =
        (anyScore || one.score != null && one.score in from..to) && (minutes == 0 || one.minutes in 1..minutes) &&
            (genres.isEmpty() || one.genres.any { it in genres }) && only.all { it in one.only } && (years.isEmpty() || one.year != null && years.any { one.year in it })
}

/** What a filter can know of one row. */
internal class Traits(val kind: Kind, val score: Int?, val minutes: Int, val genres: List<String>, val year: Int?, val only: Set<Only>)

/** What stands above some rows of a sorted list. */
sealed interface Heading {
    data class InMonth(val month: YearMonth) : Heading

    /** When only the year is known. */
    data class InYear(val year: Int) : Heading
    data class Decade(val start: Int) : Heading
    data class Added(val section: Section) : Heading
    data object NotOut : Heading
    data object NoDate : Heading
}

data class Group<T>(val heading: Heading?, val rows: List<T>)

/** Something to choose on the card. What would leave nothing at all is not [open]. */
data class Option<T>(val value: T, val on: Boolean, val open: Boolean)

/** One evening's worth: a film, an album, or one episode; 0 when nobody knows. */
val Title.sitting: Int get() = if (kind == Kind.Series) episode else minutes

private val Title.firstYear: Int? get() = year ?: released?.let { LocalDate.ofEpochDay(it).year }
private val Title.firstDay: Long? get() = released ?: year?.let { LocalDate.of(it, 1, 1).toEpochDay() }

/** One of the lists as it was sorted and narrowed, and what else could be chosen. */
class Sieve(private val overview: Overview, val which: Which, val kind: Kind?, val filter: Filter, val order: Order, private val today: LocalDate) {
    /** All rows of this kind, before anything is taken away. */
    private val all: List<Pair<Any, Traits>> = when (which) {
        Which.Library -> overview.shelf.map { it to Traits(it.kind, overview.score(it.id), 0, it.genres, it.firstYear, emptySet()) }
        Which.Later -> overview.wishes.map { row -> row to row.title.let { Traits(it.kind, null, it.sitting, it.genres, it.firstYear, setOfNotNull(Only.OutNow.takeIf { _ -> it.isOut(today) }, Only.Finished.takeIf { _ -> it.kind == Kind.Series && it.over })) } }
        Which.Diary -> overview.diary.map { row ->
            val entries = row.entries.map { it.first }
            row to Traits(row.title.kind, row.score, 0, emptyList(), row.day.year, setOfNotNull(Only.Noted.takeIf { entries.any { it.note.isNotBlank() } }, Only.Again.takeIf { entries.any { it.id in overview.again } }, Only.Unrated.takeIf { entries.any { it.score == null } }))
        }
    }.filter { kind == null || it.second.kind == kind }

    /** Whether there is anything to filter. */
    val empty: Boolean get() = all.isEmpty()

    private val left = all.filter { filter.lets(it.second) }.map { it.first }
    val count: Int get() = left.size

    /** What a filter would leave. */
    private fun leaves(filter: Filter) = all.any { filter.lets(it.second) }

    val library: List<Group<Title>> by lazy {
        val titles = left.filterIsInstance<Title>()
        when (order.by) {
            By.Rated -> titles.sorted { overview.rated(it.id)?.date?.from?.toEpochDay() }.groups { overview.rated(it.id)?.date.let { date -> if (date == null) Heading.NoDate else if (date.exact == Exact.Year) Heading.InYear(date.day.year) else Heading.InMonth(YearMonth.from(date.day)) } }
            By.Released -> titles.sorted { it.firstDay }.groups(::released)
            By.Title -> titles.named { it.name }.groups { null }
            else -> titles.sorted { overview.score(it.id)?.toLong() }.groups { null }
        }
    }

    val later: List<Group<LaterRow>> by lazy {
        val rows = left.filterIsInstance<LaterRow>()
        when (order.by) {
            By.Length -> rows.sorted(up = true) { row -> row.title.sitting.takeIf { it > 0 }?.toLong() }.groups { null }
            By.Released -> rows.sorted { it.title.firstDay }.groups { released(it.title) }
            By.Title -> rows.named { it.title.name }.groups { null }
            else -> (if (order.turned) rows.asReversed() else rows).groups { Heading.Added(sectionOf(it.wish.day, today)) }
        }
    }

    val diary: List<Row> get() = left.filterIsInstance<Row>()

    private fun released(title: Title): Heading = if (!title.isOut(today)) Heading.NotOut else title.firstYear?.let { Heading.Decade(it / 10 * 10) } ?: Heading.NoDate

    /** The largest first, unless [up] or turned round. What isn't known is always last; what is the same stays as it was. */
    private fun <T> List<T>.sorted(up: Boolean = false, by: (T) -> Long?): List<T> {
        val (known, unknown) = partition { by(it) != null }
        return (if (up != order.turned) known.sortedBy { by(it) } else known.sortedByDescending { by(it) }) + unknown
    }

    private fun <T> List<T>.named(by: (T) -> String): List<T> = sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER, by)).let { if (order.turned) it.asReversed() else it }

    private fun <T> List<T>.groups(heading: (T) -> Heading?): List<Group<T>> = groupBy(heading).map { Group(it.key, it.value) }

    // ---- what can be chosen

    /** The most frequent first. What is chosen always stays, or it couldn't be taken away here. */
    val genres: List<Option<String>> by lazy {
        val counts = all.flatMap { it.second.genres }.groupingBy { it }.eachCount()
        (counts.entries.sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key }).map { it.key } + filter.genres).distinct().map { option(it, it in filter.genres, filter.copy(genres = setOf(it))) }
    }

    val only: List<Option<Only>> by lazy {
        val offered = when (which) {
            Which.Library -> emptyList()
            // Only what can make a difference.
            Which.Later -> listOfNotNull(Only.OutNow.takeIf { all.any { Only.OutNow !in it.second.only } }, Only.Finished.takeIf { all.any { it.second.kind == Kind.Series } })
            Which.Diary -> listOf(Only.Noted, Only.Again, Only.Unrated)
        }
        (offered + filter.only).distinct().map { option(it, it in filter.only, filter.copy(only = filter.only + it)) }
    }

    val years: List<Option<Years>> by lazy {
        val there = all.mapNotNull { it.second.year }.distinct().sortedDescending()
        val offered = when (which) {
            Which.Library -> there.filter { it == today.year }.map { Years(it) } + there.map { it / 10 * 10 }.distinct().map { Years(it, it + 9) }
            Which.Later -> emptyList()
            Which.Diary -> there.map { Years(it) }
        }
        // One year alone is no choice.
        (if (offered.size > 1) offered + filter.years else filter.years.toList()).distinct().map { option(it, it in filter.years, filter.copy(years = setOf(it))) }
    }

    private fun <T> option(value: T, on: Boolean, then: Filter) = Option(value, on, on || leaves(then))

    /** What can be watched or heard tonight. */
    val ready: List<Title> get() = left.filterIsInstance<LaterRow>().map { it.title }.filter { it.isOut(today) }
}
