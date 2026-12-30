package com.drhadrian.ratings.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.drhadrian.ratings.Exact
import com.drhadrian.ratings.Heading
import com.drhadrian.ratings.Kind
import com.drhadrian.ratings.Overview
import com.drhadrian.ratings.Part
import com.drhadrian.ratings.R
import com.drhadrian.ratings.Section
import com.drhadrian.ratings.Since
import com.drhadrian.ratings.Title
import com.drhadrian.ratings.When
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

// The app speaks English, so its dates do too, whatever language the phone has.
private val DAY = DateTimeFormatter.ofPattern("d MMM", Locale.ENGLISH)
private val DAY_YEAR = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH)
private val LONG = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.ENGLISH)
private val WEEKDAY = DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale.ENGLISH)

/** The year is only told when it could be mistaken: for past days of other years, and for what is far ahead. */
fun shortDate(day: LocalDate, today: LocalDate): String = day.format(if (day.year == today.year || day > today && day < today.plusMonths(10)) DAY else DAY_YEAR)
fun longDate(day: LocalDate): String = day.format(LONG)
fun weekday(day: LocalDate): String = day.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.ENGLISH).take(3)
fun monthName(month: YearMonth, today: LocalDate): String = month.month.getDisplayName(TextStyle.FULL, Locale.ENGLISH) + if (month.year == today.year) "" else " ${month.year}"

/** "Today", "Yesterday", "20 Dec". */
@Composable
fun when_(day: LocalDate, today: LocalDate): String = when (day) {
    today -> stringResource(R.string.today)
    today.minusDays(1) -> stringResource(R.string.yesterday)
    else -> shortDate(day, today)
}

/** The same, and "February 2024" or "2024" when nobody knows better. */
@Composable
fun when_(date: When, today: LocalDate): String = when (date.exact) {
    Exact.Day -> when_(date.day, today)
    Exact.Month -> monthName(YearMonth.from(date.day), today)
    Exact.Year -> "${date.day.year}"
}

/** "Rated yesterday", "Rated on 20 Dec", "Rated in 2024". */
@Composable
fun ratedWhen(date: When, today: LocalDate): String = when {
    date.exact != Exact.Day -> stringResource(R.string.rated_in, when_(date, today))
    date.day == today -> stringResource(R.string.rated_today)
    date.day == today.minusDays(1) -> stringResource(R.string.rated_yesterday)
    else -> stringResource(R.string.rated_on, shortDate(date.day, today))
}

/** "Today" or "Sunday, 20 December". */
@Composable
fun dayTitle(day: LocalDate, today: LocalDate): String = if (day == today) stringResource(R.string.today) else day.format(WEEKDAY)

@Composable
fun kindName(kind: Kind): String = stringResource(
    when (kind) {
        Kind.Music -> R.string.album
        Kind.Film -> R.string.film
        Kind.Series -> R.string.one_series
    },
)

/** The second line of a title: the artist, "Film, 2025", or for a series that was begun "Series, season 2". */
@Composable
fun underline(title: Title, overview: Overview): String {
    val season = if (title.kind == Kind.Series) overview.lastSeason(title) else null
    // Next to the average of several seasons it says how many those are.
    val rated = overview.seasonScores(title.id).size
    if (rated > 1) return listOf(kindName(title.kind), pluralStringResource(R.plurals.seasons, rated, rated)).joinToString(", ")
    return if (season != null) stringResource(R.string.series_season, season) else plainLine(title)
}

@Composable
private fun plainLine(title: Title): String = if (title.kind == Kind.Music && title.by.isNotBlank()) title.by else listOfNotNull(kindName(title.kind), title.year?.toString()).joinToString(", ")

/** The same for titles from the search, where the kind matters more: "Album, Ilse Brandt". */
@Composable
fun introduced(title: Title): String = listOfNotNull(kindName(title.kind), title.by.takeIf { title.kind == Kind.Music && it.isNotBlank() } ?: title.year?.toString()).joinToString(", ")

/** "Film, 1 h 52 min", "Album, 11 tracks, 46 min", "Series, 8 episodes of 52 min". */
@Composable
fun measured(title: Title): String {
    val length = lengthOf(title)
    // Whether there is time for one tonight depends on how long one episode is.
    val whole = if (length != null && title.parts.isNotEmpty() && title.episode > 0) stringResource(R.string.episodes_of, length, duration(title.episode)) else length
    return listOfNotNull(kindName(title.kind), whole).joinToString(", ")
}

@Composable
fun lengthOf(title: Title): String? {
    val time = title.minutes.takeIf { it > 0 }?.let { duration(it) }
    val seasons = title.parts.map { it.season }.distinct().size
    return when (title.kind) {
        Kind.Film -> time
        Kind.Music -> listOfNotNull(title.parts.size.takeIf { it > 0 }?.let { pluralStringResource(R.plurals.tracks, it, it) }, time).joinToString(", ").ifEmpty { null }
        Kind.Series -> listOfNotNull(seasons.takeIf { it > 1 }?.let { pluralStringResource(R.plurals.seasons, it, it) }, title.parts.size.takeIf { it > 0 }?.let { pluralStringResource(R.plurals.episodes, it, it) }).joinToString(", ").ifEmpty { null }
    }
}

/** A season on its own: "8 episodes". */
@Composable
fun lengthOf(title: Title, season: Int): String? = title.parts.count { it.season == season }.takeIf { it > 0 }?.let { pluralStringResource(R.plurals.episodes, it, it) }

@Composable
fun seasonName(season: Int): String = if (season == 0) stringResource(R.string.specials) else stringResource(R.string.season, season)

/** What the rating card is about: "Lamp Oil", or "Lighthouse Shift, season 2". */
@Composable
fun aboutName(title: Title, part: Part?): String = if (part == null) title.name else if (!part.isSeason) nameOf(part) else if (title.seasonNumbers.size > 1) stringResource(R.string.title_season, title.name, part.season) else title.name

@Composable
fun duration(minutes: Int): String = if (minutes < 60) stringResource(R.string.minutes, minutes) else if (minutes % 60 == 0) stringResource(R.string.hours, minutes / 60) else stringResource(R.string.hours_minutes, minutes / 60, minutes % 60)

/** Above the rows of a sorted list: "December", "2010s", "Not out yet". */
@Composable
fun headingName(heading: Heading, today: LocalDate): String = when (heading) {
    is Heading.InMonth -> monthName(heading.month, today)
    is Heading.InYear -> stringResource(R.string.some_time_in, "${heading.year}")
    is Heading.Decade -> stringResource(R.string.decade, heading.start)
    is Heading.Added -> sectionName(heading.section, today)
    Heading.NotOut -> stringResource(R.string.not_out_yet)
    Heading.NoDate -> stringResource(R.string.no_date)
}

@Composable
fun sectionName(section: Section, today: LocalDate): String = when (section.since) {
    Since.ThisWeek -> stringResource(R.string.this_week)
    Since.ThisMonth -> stringResource(R.string.earlier_in, monthName(section.month, today))
    Since.Month -> monthName(section.month, today)
}
