package com.drhadrian.regal

import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

internal val RegalJson = Json {
    ignoreUnknownKeys = true
    explicitNulls = false
    coerceInputValues = true
}

/** The most vinyls a song or an album can get. */
const val MOST = 5

@Serializable
data class Track(
    val title: String,
    /** As printed on the album: "A2" where it has sides, "2" where it has none. */
    val number: String,
    val seconds: Int = 0,
    /** 0 means not rated yet. */
    val vinyls: Int = 0,
    val note: String = "",
) {
    val side: String? get() = SIDE.matchEntire(number)?.groupValues?.get(1)

    internal companion object {
        private val SIDE = Regex("([A-Z])\\d*")
    }
}

@Serializable
data class Album(
    val id: String,
    val title: String,
    val artist: String,
    val year: Int? = null,
    val genre: String? = null,
    val tracks: List<Track> = emptyList(),
    /** The rating given by hand; without one the tracks suggest it. */
    val own: Int? = null,
    val note: String = "",
    /** The file with the cover, if there is one; it changes its name with every new picture. */
    val cover: String? = null,
    /** The colour of the spine. */
    val color: Int,
    val added: Long = 0,
    val opened: Long = 0,
    /** When it was put off in the Rate tab. */
    val later: Long = 0,
) {
    /** The average of the tracks, once at least half of them are rated. */
    val suggested: Int?
        get() {
            val rated = tracks.filter { it.vinyls > 0 }
            return if (rated.isEmpty() || rated.size * 2 < tracks.size) null else rated.map { it.vinyls }.average().roundToInt()
        }

    val vinyls: Int get() = own ?: suggested ?: 0
    val seconds: Int get() = tracks.sumOf { it.seconds }
    val toRate: Boolean get() = own == null && (tracks.isEmpty() || tracks.any { it.vinyls == 0 })

    /** The sides, only where the album really has them. */
    val sides: List<String>
        get() {
            val sides = tracks.map { it.side ?: return emptyList() }.distinct()
            return if (sides.size in 2..4) sides else emptyList()
        }
}

/** A song of an album, by its place on it. */
@Serializable
data class Song(val album: String, val track: Int)

@Serializable
data class Mix(val id: String, val name: String, val line: String = "", val songs: List<Song> = emptyList(), val changed: Long = 0)

@Serializable
data class Library(val version: Int = 1, val albums: List<Album> = emptyList(), val mixes: List<Mix> = emptyList()) {
    fun album(id: String): Album? = albums.find { it.id == id }

    fun tune(song: Song): Tune? = album(song.album)?.let { album -> album.tracks.getOrNull(song.track)?.let { Tune(song, album, it) } }

    /** Every song with five vinyls, the newest albums first. */
    val favourites: List<Tune>
        get() = tunes.filter { it.track.vinyls == MOST }

    val tunes: List<Tune>
        get() = albums.sortedByDescending { it.added }.flatMap { album -> album.tracks.mapIndexed { i, track -> Tune(Song(album.id, i), album, track) } }

    fun shelf(shelf: Shelf): List<Album> = albums.filter { it.vinyls in shelf.vinyls }.sortedWith(ByArtist)

    /** The genres of at least one album, the most common first. */
    val genres: List<String>
        get() = albums.mapNotNull { it.genre }.groupingBy { it }.eachCount().entries.sortedWith(compareByDescending<Map.Entry<String, Int>> { it.value }.thenBy { it.key }).map { it.key }
}

data class Tune(val song: Song, val album: Album, val track: Track)

enum class Shelf(val vinyls: IntRange) { Love(4..5), Like(2..3), NotForMe(1..1), NotRated(0..0) }

/** As on a shelf at home: by artist without "The", then by year. */
val ByArtist: Comparator<Album> = compareBy<Album> { it.artist.lowercase(Locale.ROOT).removePrefix("the ").removePrefix("die ") }.thenBy { it.year ?: Int.MAX_VALUE }.thenBy { it.title.lowercase(Locale.ROOT) }

/** 42:53, or 1:02:10 for more than an hour. */
fun clock(seconds: Int): String {
    val h = seconds / 3600
    val m = seconds / 60 % 60
    val s = seconds % 60
    return if (h > 0) String.format(Locale.ROOT, "%d:%02d:%02d", h, m, s) else String.format(Locale.ROOT, "%d:%02d", m, s)
}
