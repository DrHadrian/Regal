package com.drhadrian.regal

import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resumeWithException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.SerializationException
import kotlinx.serialization.Serializable
import okhttp3.Call
import okhttp3.Callback
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response

enum class Problem { Offline, Busy, Server, NoTracks }

class CatalogueException(val problem: Problem) : IOException(problem.name)

/** An album in the search results. */
data class Found(val id: String, val title: String, val artist: String, val year: Int?, val genre: String?)

/** Looks albums up in MusicBrainz and gets covers from the Cover Art Archive. Both are free and need no account. */
class Catalogue(private val base: String = "https://musicbrainz.org", private val art: String = "https://coverartarchive.org", private val pause: Long = 1_100) {
    private val client = OkHttpClient.Builder().callTimeout(25, TimeUnit.SECONDS).build()
    private val turn = Mutex()
    private var last = 0L

    suspend fun search(text: String): List<Found> {
        val words = text.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (words.isEmpty()) return emptyList()
        // Every word is in the title or in the artist's name; the last one may still be half typed.
        val query = words.mapIndexed { i, word ->
            val w = escape(word)
            if (i == words.lastIndex) "(releasegroup:$w OR releasegroup:$w* OR artist:$w OR artist:$w*)" else "(releasegroup:$w OR artist:$w)"
        }.joinToString(" AND ") + " AND primarytype:(album OR ep)"
        val url = "$base/ws/2/release-group".toHttpUrl().newBuilder().addQueryParameter("query", query).addQueryParameter("limit", "25").addQueryParameter("fmt", "json").build()
        return read(url, Groups.serializer()).groups.map { group ->
            Found(group.id, group.title, name(group.artists), year(group.date), group.tags.filter { it.count > 0 }.maxByOrNull { it.count }?.name?.replaceFirstChar { it.uppercaseChar() })
        }
    }

    /** The songs, from the edition most people know: official, with the usual number of songs, and the oldest of those. */
    suspend fun tracks(id: String): List<Track> {
        val list = "$base/ws/2/release".toHttpUrl().newBuilder().addQueryParameter("release-group", id).addQueryParameter("inc", "media").addQueryParameter("status", "official").addQueryParameter("limit", "100").addQueryParameter("fmt", "json").build()
        val releases = read(list, Releases.serializer()).releases.filter { it.count > 0 }
        val usual = releases.groupingBy { it.count }.eachCount().maxByOrNull { it.value }?.key ?: throw CatalogueException(Problem.NoTracks)
        val release = releases.filter { it.count == usual }.minByOrNull { it.date.ifEmpty { "9999" } } ?: throw CatalogueException(Problem.NoTracks)
        val one = "$base/ws/2/release/${release.id}".toHttpUrl().newBuilder().addQueryParameter("inc", "recordings").addQueryParameter("fmt", "json").build()
        val media = read(one, Release.serializer()).media.filter { it.tracks.isNotEmpty() }
        if (media.isEmpty()) throw CatalogueException(Problem.NoTracks)
        val lettered = media.all { medium -> medium.tracks.all { LETTERED.matches(it.number) } }
        return media.flatMapIndexed { disc, medium ->
            medium.tracks.map { track ->
                val number = if (lettered) track.number else if (media.size > 1) "${disc + 1}.${track.position}" else "${track.position}"
                Track(track.title, number, ((track.length ?: track.recording?.length ?: 0) / 1000).toInt())
            }
        }
    }

    /** The front cover, or null when nobody has uploaded one. */
    suspend fun cover(id: String): ByteArray? = withContext(Dispatchers.IO) {
        try {
            client.newCall(request("$art/release-group/$id/front-500".toHttpUrl())).await().use { if (it.isSuccessful) it.body.bytes() else null }
        } catch (_: IOException) {
            null
        }
    }

    fun thumbnail(id: String): String = "$art/release-group/$id/front-250"

    private suspend fun <T> read(url: HttpUrl, type: kotlinx.serialization.KSerializer<T>): T = turn.withLock {
        // MusicBrainz allows one request a second.
        delay((last + pause - now()).coerceIn(0, pause))
        try {
            var body = fetch(url)
            if (body == null) {
                delay(2 * pause)
                body = fetch(url) ?: throw CatalogueException(Problem.Busy)
            }
            RegalJson.decodeFromString(type, body)
        } catch (_: SerializationException) {
            throw CatalogueException(Problem.Server)
        } finally {
            last = now()
        }
    }

    /** Null means: too many requests, ask again in a moment. */
    private suspend fun fetch(url: HttpUrl): String? = withContext(Dispatchers.IO) {
        try {
            client.newCall(request(url)).await().use { response ->
                when {
                    response.isSuccessful -> response.body.string()
                    response.code == 503 || response.code == 429 -> null
                    else -> throw CatalogueException(Problem.Server)
                }
            }
        } catch (e: CatalogueException) {
            throw e
        } catch (_: IOException) {
            throw CatalogueException(Problem.Offline)
        }
    }

    /** Stops the request as soon as nobody waits for it any more, for example because the search changed. */
    private suspend fun Call.await(): Response = suspendCancellableCoroutine { waiting ->
        waiting.invokeOnCancellation { cancel() }
        enqueue(object : Callback {
            override fun onFailure(call: Call, e: IOException) = waiting.resumeWithException(e)
            override fun onResponse(call: Call, response: Response) = waiting.resume(response) { _, unused, _ -> unused.close() }
        })
    }

    private fun request(url: HttpUrl) = Request.Builder().url(url).header("User-Agent", "Regal/${BuildConfig.VERSION_NAME} (https://github.com/DrHadrian/regal)").build()

    private fun now() = System.nanoTime() / 1_000_000

    private companion object {
        val LETTERED = Regex("[A-Z]\\d*")
        val SPECIAL = Regex("""[+\-&|!(){}\[\]^"~*?:\\/]""")

        fun escape(word: String) = SPECIAL.replace(word.lowercase()) { "\\" + it.value }
        fun name(artists: List<Credit>) = artists.joinToString("") { it.name + it.join }
        fun year(date: String) = date.take(4).toIntOrNull()
    }

    @Serializable private data class Groups(@SerialName("release-groups") val groups: List<Group> = emptyList())

    @Serializable private data class Group(
        val id: String, val title: String, @SerialName("first-release-date") val date: String = "",
        @SerialName("artist-credit") val artists: List<Credit> = emptyList(), val tags: List<Tag> = emptyList(),
    )

    @Serializable private data class Credit(val name: String = "", @SerialName("joinphrase") val join: String = "")

    @Serializable private data class Tag(val name: String, val count: Int = 0)

    @Serializable private data class Releases(val releases: List<Release> = emptyList())

    @Serializable private data class Release(val id: String, val date: String = "", val media: List<Medium> = emptyList()) {
        val count: Int get() = media.sumOf { it.count }
    }

    @Serializable private data class Medium(@SerialName("track-count") val count: Int = 0, val tracks: List<Entry> = emptyList())

    @Serializable private data class Entry(val title: String = "", val number: String = "", val position: Int = 0, val length: Long? = null, val recording: Recording? = null)

    @Serializable private data class Recording(val length: Long? = null)
}
