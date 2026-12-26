package com.drhadrian.regal

import java.util.Locale
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl

/** The iTunes search. It allows about 20 requests a minute, so it is only asked when Deezer can't help. */
class Apple(private val web: Web, private val base: String, private val pause: Long) : Source {
    override val prefix = "apple:"

    override suspend fun search(text: String): List<Found> {
        val url = "$base/search".toHttpUrl().newBuilder().addQueryParameter("term", text).addQueryParameter("entity", "album").addQueryParameter("limit", "50").country().build()
        return web.read(url, Results.serializer(), pause).results.filter { it.album != 0L && it.albumTitle.isNotEmpty() }.map { result ->
            val kind = if (result.albumTitle.endsWith(SINGLE)) Kind.Single else if (result.albumTitle.endsWith(EP)) Kind.EP else Kind.Album
            Found("$prefix${result.album}", result.albumTitle.removeSuffix(SINGLE).removeSuffix(EP), result.artist, year(result.date), result.genre, kind, result.songs, result.cover?.let { sized(it, 200) })
        }
    }

    override suspend fun details(found: Found): Details {
        val url = "$base/lookup".toHttpUrl().newBuilder().addQueryParameter("id", found.id.removePrefix(prefix)).addQueryParameter("entity", "song").addQueryParameter("limit", "200").country().build()
        val results = web.read(url, Results.serializer(), pause).results
        val songs = results.filter { it.type == "track" && it.title.isNotEmpty() }.sortedWith(compareBy({ it.disc }, { it.position }))
        if (songs.isEmpty()) throw CatalogueException(Problem.NoTracks)
        val discs = songs.maxOf { it.disc }
        return Details(songs.map { Track(withoutRemaster(it.title), number(it.disc, it.position, discs), (it.length / 1000).toInt()) }, found.year, found.genre, results.firstNotNullOfOrNull { it.cover }?.let { sized(it, 600) })
    }

    /** What is on sale differs between countries. */
    private fun HttpUrl.Builder.country() = apply { Locale.getDefault().country.takeIf { it.length == 2 }?.let { addQueryParameter("country", it) } }

    private fun year(date: String) = date.take(4).toIntOrNull()

    /** The size is part of a picture's address. */
    private fun sized(address: String, size: Int) = address.replace(Regex("""/\d+x\d+([^/]*)$"""), "/${size}x$size$1")

    private companion object {
        const val SINGLE = " - Single"
        const val EP = " - EP"
    }

    @Serializable private data class Results(val results: List<Result> = emptyList())

    @Serializable private data class Result(
        @SerialName("wrapperType") val type: String = "", @SerialName("collectionId") val album: Long = 0, @SerialName("collectionName") val albumTitle: String = "",
        @SerialName("artistName") val artist: String = "", @SerialName("trackName") val title: String = "", @SerialName("releaseDate") val date: String = "",
        @SerialName("primaryGenreName") val genre: String? = null, @SerialName("artworkUrl100") val cover: String? = null, @SerialName("trackCount") val songs: Int = 0,
        @SerialName("trackNumber") val position: Int = 0, @SerialName("discNumber") val disc: Int = 1, @SerialName("trackTimeMillis") val length: Long = 0,
    )
}
