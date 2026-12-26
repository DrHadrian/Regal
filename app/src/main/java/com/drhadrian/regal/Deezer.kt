package com.drhadrian.regal

import kotlinx.coroutines.delay
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl

/** The open part of Deezer's interface; it needs no account. */
class Deezer(private val web: Web, private val base: String, private val pause: Long) : Source {
    override val prefix = "deezer:"

    override suspend fun search(text: String): List<Found> {
        val url = "$base/search/album".toHttpUrl().newBuilder().addQueryParameter("q", text).addQueryParameter("limit", "50").build()
        return read(url, Albums.serializer(), Albums::error).data.map { album ->
            val kind = when (album.type) {
                "single" -> Kind.Single
                "ep" -> Kind.EP
                else -> Kind.Album
            }
            Found("$prefix${album.id}", album.title, album.artist?.name.orEmpty(), kind = kind, songs = album.songs, thumbnail = album.small)
        }
    }

    override suspend fun details(found: Found): Details {
        val id = found.id.removePrefix(prefix)
        val album = read("$base/album/$id".toHttpUrl(), One.serializer(), One::error)
        val songs = read("$base/album/$id/tracks".toHttpUrl().newBuilder().addQueryParameter("limit", "500").build(), Songs.serializer(), Songs::error).data
        if (songs.isEmpty()) throw CatalogueException(Problem.NoTracks)
        val discs = songs.maxOf { it.disc }
        return Details(
            songs.mapIndexed { i, song -> Track(withoutRemaster(song.title), number(song.disc, if (song.position > 0) song.position else i + 1, discs), song.seconds) },
            album.date.take(4).toIntOrNull()?.takeIf { it > 0 }, album.genres?.data?.firstOrNull()?.name, album.large ?: album.medium,
        )
    }

    /** Deezer answers "200 OK" to everything and says inside what went wrong. */
    private suspend fun <T> read(url: HttpUrl, type: KSerializer<T>, error: (T) -> Failure?): T {
        repeat(2) { attempt ->
            val answer = web.read(url, type, pause)
            val failure = error(answer) ?: return answer
            if (failure.code != TOO_MANY) throw CatalogueException(if (failure.code == NO_DATA) Problem.NoTracks else Problem.Server)
            if (attempt == 0) delay(pause)
        }
        throw CatalogueException(Problem.Busy)
    }

    private companion object {
        const val TOO_MANY = 4
        const val NO_DATA = 800
    }

    @Serializable private data class Failure(val code: Int = 0)

    @Serializable private data class Albums(val data: List<Entry> = emptyList(), val error: Failure? = null)

    @Serializable private data class Entry(
        val id: Long, val title: String, val artist: Artist? = null, @SerialName("record_type") val type: String = "",
        @SerialName("nb_tracks") val songs: Int = 0, @SerialName("cover_medium") val small: String? = null,
    )

    @Serializable private data class Artist(val name: String = "")

    @Serializable private data class One(
        @SerialName("release_date") val date: String = "", val genres: Genres? = null,
        @SerialName("cover_xl") val large: String? = null, @SerialName("cover_big") val medium: String? = null, val error: Failure? = null,
    )

    @Serializable private data class Genres(val data: List<Genre> = emptyList())

    @Serializable private data class Genre(val name: String = "")

    @Serializable private data class Songs(val data: List<Song> = emptyList(), val error: Failure? = null)

    @Serializable private data class Song(val title: String = "", @SerialName("duration") val seconds: Int = 0, @SerialName("track_position") val position: Int = 0, @SerialName("disk_number") val disc: Int = 1)
}
