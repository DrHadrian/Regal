package com.drhadrian.regal

import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl

/** MusicBrainz and the Cover Art Archive: slow, one request a second, but they know rare records, and the sides of vinyls. */
class MusicBrainz(private val web: Web, private val base: String, private val art: String, private val pause: Long) : Source {
    /** Its ids were there first and have no prefix. */
    override val prefix = ""
    private val turn = Mutex()
    private var last = 0L

    override suspend fun search(text: String): List<Found> {
        val words = text.split(Regex("\\s+")).filter { it.isNotEmpty() }
        // Every word is in the title or in the artist's name; long ones may have a typo.
        val query = words.joinToString(" AND ") { word ->
            val w = escape(word)
            val like = if (word.length > 4 && word.all { it.isLetter() }) " OR releasegroup:$w~ OR artist:$w~" else ""
            "(releasegroup:$w OR artist:$w$like)"
        } + " AND primarytype:(album OR ep OR single)"
        val url = "$base/ws/2/release-group".toHttpUrl().newBuilder().addQueryParameter("query", query).addQueryParameter("limit", "50").addQueryParameter("fmt", "json").build()
        return read(url, Groups.serializer()).groups.map { group ->
            val kind = when (group.type.lowercase()) {
                "ep" -> Kind.EP
                "single" -> Kind.Single
                else -> Kind.Album
            }
            val genre = group.tags.filter { it.count > 0 }.maxByOrNull { it.count }?.name?.replaceFirstChar { it.uppercaseChar() }
            Found(group.id, group.title, name(group.artists), year(group.date), genre, kind, thumbnail = "$art/release-group/${group.id}/front-250")
        }
    }

    override suspend fun details(found: Found) = Details(tracks(found.id), found.year, found.genre, "$art/release-group/${found.id}/front-500")

    /** The songs, from the edition most people know: official, with the usual number of songs, and the oldest of those. */
    private suspend fun tracks(id: String): List<Track> {
        // Small records often have no edition that is marked as official.
        val releases = editions(id, "official").ifEmpty { editions(id, null) }
        val usual = releases.groupingBy { it.count }.eachCount().maxByOrNull { it.value }?.key ?: throw CatalogueException(Problem.NoTracks)
        val release = releases.filter { it.count == usual }.minByOrNull { it.date.ifEmpty { "9999" } } ?: throw CatalogueException(Problem.NoTracks)
        val one = "$base/ws/2/release/${release.id}".toHttpUrl().newBuilder().addQueryParameter("inc", "recordings").addQueryParameter("fmt", "json").build()
        val media = read(one, Release.serializer()).media.filter { it.tracks.isNotEmpty() }
        if (media.isEmpty()) throw CatalogueException(Problem.NoTracks)
        val lettered = media.all { medium -> medium.tracks.all { LETTERED.matches(it.number) } }
        return media.flatMapIndexed { disc, medium ->
            medium.tracks.map { track -> Track(track.title, if (lettered) track.number else number(disc + 1, track.position, media.size), ((track.length ?: track.recording?.length ?: 0) / 1000).toInt()) }
        }
    }

    private suspend fun editions(id: String, status: String?): List<Release> {
        val url = "$base/ws/2/release".toHttpUrl().newBuilder().addQueryParameter("release-group", id).addQueryParameter("inc", "media").addQueryParameter("limit", "100").addQueryParameter("fmt", "json")
        if (status != null) url.addQueryParameter("status", status)
        return read(url.build(), Releases.serializer()).releases.filter { it.count > 0 }
    }

    /** One request a second is the rule. */
    private suspend fun <T> read(url: HttpUrl, type: KSerializer<T>): T = turn.withLock {
        delay((last + pause - now()).coerceIn(0, pause))
        try {
            web.read(url, type, 2 * pause)
        } finally {
            last = now()
        }
    }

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
        @SerialName("primary-type") val type: String = "",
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
