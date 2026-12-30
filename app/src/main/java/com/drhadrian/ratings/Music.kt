package com.drhadrian.ratings

import java.util.Locale
import kotlinx.coroutines.delay
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl

private val REMASTER = Regex("""\s+(?:[(\[][^()\[\]]*\bremaster(?:ed)?\b[^()\[\]]*[)\]]|-\s[^-]*\bremaster(?:ed)?\b.*)$""", RegexOption.IGNORE_CASE)

/** "Dreams (2004 Remaster)" and "Dreams - 2004 Remaster" are just "Dreams". */
internal fun withoutRemaster(name: String): String = REMASTER.replace(name, "").ifBlank { name }

/** The open part of Deezer's interface; it needs no account. */
class Deezer(private val web: Web, private val base: String, private val pause: Long) : Source {
    override val prefix = "deezer:"

    override suspend fun search(text: String): List<Title> {
        val url = "$base/search/album".toHttpUrl().newBuilder().addQueryParameter("q", text).addQueryParameter("limit", "50").build()
        // Singles are rarely what is meant, and there are many.
        return read(url, Albums.serializer(), Albums::error).data.sortedBy { it.type == "single" }.map { Title("$prefix${it.id}", Kind.Music, withoutRemaster(it.title), it.artist?.name.orEmpty(), picture = it.large ?: it.medium) }
    }

    override suspend fun details(title: Title): Title {
        val id = title.id.removePrefix(prefix)
        val album = read("$base/album/$id".toHttpUrl(), One.serializer(), One::error)
        val songs = read("$base/album/$id/tracks".toHttpUrl().newBuilder().addQueryParameter("limit", "500").build(), Songs.serializer(), Songs::error).data
        return title.copy(
            year = yearOf(album.date), released = dayOf(album.date), label = album.label, picture = album.large ?: title.picture,
            minutes = Math.round(songs.sumOf { it.seconds } / 60.0).toInt(), genres = genresOf(album.genres.data.map { it.name }),
            parts = songs.mapIndexed { i, song -> Part("${i + 1}", withoutRemaster(song.title), i + 1) },
        )
    }

    /** Deezer answers "200 OK" to everything and says inside what went wrong. */
    private suspend fun <T> read(url: HttpUrl, type: KSerializer<T>, error: (T) -> Failure?): T {
        repeat(2) { attempt ->
            val answer = web.read(url, type, pause)
            val failure = error(answer) ?: return answer
            if (failure.code != TOO_MANY) throw SourceException(Problem.Server)
            if (attempt == 0) delay(pause)
        }
        throw SourceException(Problem.Busy)
    }

    private companion object {
        const val TOO_MANY = 4
    }

    @Serializable private data class Failure(val code: Int = 0)

    @Serializable private data class Albums(val data: List<Album> = emptyList(), val error: Failure? = null)

    @Serializable private data class Album(
        val id: Long, val title: String, val artist: Artist? = null, @SerialName("record_type") val type: String = "",
        @SerialName("cover_xl") val large: String? = null, @SerialName("cover_medium") val medium: String? = null,
    )

    @Serializable private data class Artist(val name: String = "")

    @Serializable private data class One(@SerialName("release_date") val date: String = "", val label: String = "", @SerialName("cover_xl") val large: String? = null, val genres: Genres = Genres(), val error: Failure? = null)

    @Serializable private data class Genres(val data: List<Artist> = emptyList())

    @Serializable private data class Songs(val data: List<Song> = emptyList(), val error: Failure? = null)

    @Serializable private data class Song(val title: String = "", @SerialName("duration") val seconds: Int = 0)
}

/** The iTunes search. It allows about 20 requests a minute, so it is only asked when Deezer can't help. It no longer finds films. */
class Apple(private val web: Web, private val base: String, private val pause: Long) : Source {
    override val prefix = "apple:"

    override suspend fun search(text: String): List<Title> {
        val url = "$base/search".toHttpUrl().newBuilder().addQueryParameter("term", text).addQueryParameter("entity", "album").addQueryParameter("limit", "50").country().build()
        return web.read(url, Results.serializer(), pause).results.filter { it.album != 0L && it.name.isNotEmpty() }.sortedBy { it.name.endsWith(SINGLE) }.map {
            Title("$prefix${it.album}", Kind.Music, withoutRemaster(it.name.removeSuffix(SINGLE).removeSuffix(EP)), it.artist, yearOf(it.date), dayOf(it.date), picture = it.cover?.let(::large))
        }
    }

    override suspend fun details(title: Title): Title {
        val url = "$base/lookup".toHttpUrl().newBuilder().addQueryParameter("id", title.id.removePrefix(prefix)).addQueryParameter("entity", "song").addQueryParameter("limit", "200").country().build()
        val answer = web.read(url, Results.serializer(), pause).results
        val songs = answer.filter { it.type == "track" && it.song.isNotEmpty() }.sortedWith(compareBy({ it.disc }, { it.position }))
        return title.copy(minutes = Math.round(songs.sumOf { it.millis } / 60_000.0).toInt(), genres = genresOf(answer.map { it.genre }), parts = songs.mapIndexed { i, it -> Part("${i + 1}", withoutRemaster(it.song), i + 1) })
    }

    /** What is on sale differs between countries. */
    private fun HttpUrl.Builder.country() = apply { Locale.getDefault().country.takeIf { it.length == 2 }?.let { addQueryParameter("country", it) } }

    /** The size is part of a picture's address. */
    private fun large(address: String) = address.replace(Regex("""/\d+x\d+([^/]*)$"""), "/1000x1000$1")

    private companion object {
        const val SINGLE = " - Single"
        const val EP = " - EP"
    }

    @Serializable private data class Results(val results: List<Result> = emptyList())

    @Serializable private data class Result(
        @SerialName("wrapperType") val type: String = "", @SerialName("collectionId") val album: Long = 0, @SerialName("collectionName") val name: String = "",
        @SerialName("artistName") val artist: String = "", @SerialName("trackName") val song: String = "", @SerialName("releaseDate") val date: String = "",
        @SerialName("artworkUrl100") val cover: String? = null, @SerialName("trackNumber") val position: Int = 0, @SerialName("discNumber") val disc: Int = 1,
        @SerialName("trackTimeMillis") val millis: Long = 0, @SerialName("primaryGenreName") val genre: String = "",
    )
}
