package com.drhadrian.ratings

import java.text.Normalizer
import java.time.LocalDate
import java.time.format.DateTimeParseException
import java.util.Locale
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope

/** A database for one kind of title. */
interface Source {
    /** Every id begins with this, so it is known where a title came from. */
    val prefix: String

    /** The best matches first; only what a list needs. */
    suspend fun search(text: String): List<Title>

    /** Everything about one title. */
    suspend fun details(title: Title): Title
}

data class Found(val titles: List<Title>, val problem: Problem? = null)

/** Asks all databases at once. Where there are two for one kind, the second only helps when the first has nothing. */
class Catalogue(private val sources: List<List<Source>>) {
    /** Never throws: what one database can't answer, the others still can. The problem is only told when nobody answered. */
    suspend fun search(text: String): Found = coroutineScope {
        val answers = sources.map { group -> async { first(group, text.trim()) } }.awaitAll()
        val lists = answers.map { it.titles }
        // One of each kind in turn, so no kind pushes the others down.
        val mixed = (0 until (lists.maxOfOrNull { it.size } ?: 0)).flatMap { i -> lists.mapNotNull { it.getOrNull(i) } }
        val sorted = mixed.distinctBy { it.id }.distinctBy { listOf(plain(it.name), plain(it.by), it.kind, it.year) }.sortedBy { rank(it.name, text) }.take(40)
        Found(sorted, if (sorted.isEmpty()) answers.firstNotNullOfOrNull { it.problem }.takeIf { answers.all { it.problem != null } } else null)
    }

    private suspend fun first(group: List<Source>, text: String): Found {
        var problem: Problem? = null
        for (source in group) {
            try {
                val found = source.search(text)
                if (found.isNotEmpty()) return Found(found.take(20))
            } catch (e: SourceException) {
                problem = problem ?: e.problem
            }
        }
        return Found(emptyList(), problem)
    }

    /** @throws SourceException */
    suspend fun details(title: Title): Title {
        val group = sources.find { group -> group.any { title.id.startsWith(it.prefix) } } ?: return title
        val own = group.first { title.id.startsWith(it.prefix) }
        val full = own.details(title)
        return if (title.kind == Kind.Film && full.minutes == 0 && own !== group.first()) helped(full, group.first()) else full
    }

    /** A film that was found where little is known gets what is missing from the better database, if that knows the same film. */
    private suspend fun helped(film: Title, better: Source): Title = try {
        val same = better.search(film.name).find { plain(it.name) == plain(film.name) && it.year != null && film.year != null && it.year - film.year in -1..1 }
        if (same == null) film else better.details(same).let { film.copy(by = film.by.ifBlank { it.by }, released = it.released ?: film.released, minutes = it.minutes, genres = it.genres) }
    } catch (_: SourceException) {
        film
    }
}

/** To compare names: only letters and digits, without accents. */
fun plain(text: String): String = Normalizer.normalize(text, Normalizer.Form.NFD).lowercase(Locale.ROOT).filter { it.isLetterOrDigit() }

/** Exactly what was typed comes first, then what begins with it, then what contains it. */
private fun rank(name: String, text: String): Int {
    val a = plain(name)
    val b = plain(text)
    return if (a == b) 0 else if (a.startsWith(b)) 1 else if (b in a) 2 else 3
}

/** A date like 1994-03-01 as a day, or null. */
internal fun dayOf(date: String?): Long? = try {
    if (date == null || date.length < 10) null else LocalDate.parse(date.take(10)).toEpochDay()
} catch (_: DateTimeParseException) {
    null
}

/** The year of a date, also when only the year is known. */
internal fun yearOf(date: String?): Int? = date?.take(4)?.toIntOrNull()?.takeIf { it > 0 }
