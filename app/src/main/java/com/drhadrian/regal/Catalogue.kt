package com.drhadrian.regal

import java.io.IOException
import java.text.Normalizer
import java.util.Locale

enum class Problem { Offline, Busy, Server, NoTracks }

class CatalogueException(val problem: Problem) : IOException(problem.name)

enum class Kind { Album, EP, Single }

/** An album in the search results. The year or the number of songs may be unknown. */
data class Found(val id: String, val title: String, val artist: String, val year: Int? = null, val genre: String? = null, val kind: Kind = Kind.Album, val songs: Int = 0, val thumbnail: String? = null)

/** What is only looked up once an album is added. */
data class Details(val tracks: List<Track>, val year: Int?, val genre: String?, val cover: String?)

/** A music database. */
interface Source {
    /** Every id begins with this, so it is known where an album came from. */
    val prefix: String

    suspend fun search(text: String): List<Found>

    suspend fun details(found: Found): Details
}

/** Deezer first because it is quick, Apple when Deezer has nothing or doesn't answer, and MusicBrainz when asked for more. */
class Catalogue(
    deezer: String = "https://api.deezer.com",
    apple: String = "https://itunes.apple.com",
    musicBrainz: String = "https://musicbrainz.org",
    covers: String = "https://coverartarchive.org",
    pause: Long = 1_100,
) {
    private val web = Web()
    private val first = Deezer(web, deezer, pause)
    private val second = Apple(web, apple, pause)
    private val thorough = MusicBrainz(web, musicBrainz, covers, pause)

    suspend fun search(text: String): List<Found> {
        if (text.isBlank()) return emptyList()
        var problem: CatalogueException? = null
        for (source in listOf(first, second)) {
            try {
                val found = source.search(text.trim())
                if (found.isNotEmpty()) return sorted(found)
            } catch (e: CatalogueException) {
                problem = problem ?: e
            }
        }
        // Only when neither gave an answer; "nothing found" from one of them is an answer.
        throw problem ?: return emptyList()
    }

    /** What MusicBrainz knows beyond what is already in the list. Slow, but it also has what was never streamed. */
    suspend fun more(text: String, known: List<Found>): List<Found> {
        val names = known.map { nameOf(it.title, it.artist) }.toSet()
        return sorted(thorough.search(text.trim())).filter { nameOf(it.title, it.artist) !in names }
    }

    suspend fun details(found: Found): Details = (listOf(first, second).find { found.id.startsWith(it.prefix) } ?: thorough).details(found)

    suspend fun cover(address: String): ByteArray? = web.picture(address)

    /** Singles come last: they are rarely what is meant, and there are many. The same album is listed only once. */
    private fun sorted(found: List<Found>) = found.distinctBy { it.id }.distinctBy { listOf(nameOf(it.title, it.artist), it.kind, it.songs, it.year) }.sortedBy { it.kind == Kind.Single }
}

private val REMASTER = Regex("""\s+(?:[(\[][^()\[\]]*\bremaster(?:ed)?\b[^()\[\]]*[)\]]|-\s[^-]*\bremaster(?:ed)?\b.*)$""", RegexOption.IGNORE_CASE)

/** "Dreams (2004 Remaster)" and "Dreams - 2004 Remaster" are just "Dreams". */
fun withoutRemaster(title: String): String = REMASTER.replace(title, "").ifBlank { title }

/** To recognise the same album in another database: only letters and digits, without accents. */
fun nameOf(title: String, artist: String): String =
    Normalizer.normalize(withoutRemaster(title) + "|" + artist, Normalizer.Form.NFD).lowercase(Locale.ROOT).filter { it.isLetterOrDigit() || it == '|' }

/** Counted per disc where it has several, else just counted. */
internal fun number(disc: Int, position: Int, discs: Int): String = if (discs > 1) "$disc.$position" else "$position"
