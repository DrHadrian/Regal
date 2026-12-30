package com.drhadrian.ratings

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import okhttp3.HttpUrl.Companion.toHttpUrl

/** TVmaze: series with all their episodes, no account needed. Its data is under CC BY-SA, so the app names it. */
class TvMaze(private val web: Web, private val base: String, private val pause: Long) : Source {
    override val prefix = "tvmaze:"

    override suspend fun search(text: String): List<Title> {
        val url = "$base/search/shows".toHttpUrl().newBuilder().addQueryParameter("q", text).build()
        return web.read(url, kotlinx.serialization.builtins.ListSerializer(Hit.serializer()), pause).map { title(it.show) }
    }

    override suspend fun details(title: Title): Title {
        val url = "$base/shows/${title.id.removePrefix(prefix)}".toHttpUrl().newBuilder().addQueryParameter("embed[]", "episodes").addQueryParameter("embed[]", "seasons").build()
        val show = web.read(url, Show.serializer(), pause)
        // Specials have no number and belong to no season.
        val episodes = show.embedded?.episodes.orEmpty().filter { it.number != null }
        val seasons = show.embedded?.seasons.orEmpty().mapNotNull { season -> season.number?.let { Season(it, season.image?.original ?: season.image?.medium, dayOf(season.premiered), plainText(season.summary.orEmpty())) } }
        return title(show).copy(seed = title.seed, seasons = seasons, parts = episodes.map { Part("${it.id}", it.name, it.number ?: 0, it.season, it.image?.medium, dayOf(it.date)) })
    }

    private fun title(show: Show) = Title(
        "$prefix${show.id}", Kind.Series, show.name, (show.network ?: show.web)?.name.orEmpty(), yearOf(show.premiered), dayOf(show.premiered),
        about = plainText(show.summary.orEmpty()), picture = show.image?.original ?: show.image?.medium,
        episode = show.usual ?: show.runtime ?: 0, over = show.status == "Ended",
        // What kind of programme it is stands somewhere else, and only some of these are what people look for.
        genres = genresOf(show.genres + listOf(show.type).filter { it in KINDS }),
    )

    private companion object {
        val KINDS = setOf("Animation", "Documentary", "Reality")
    }

    @Serializable private data class Hit(val show: Show)

    @Serializable private data class Show(
        val id: Long, val name: String, val premiered: String? = null, val summary: String? = null, val image: Image? = null, val network: Channel? = null,
        @SerialName("webChannel") val web: Channel? = null, @SerialName("_embedded") val embedded: Embedded? = null,
        val genres: List<String> = emptyList(), val type: String = "", val status: String = "", val runtime: Int? = null, @SerialName("averageRuntime") val usual: Int? = null,
    )

    @Serializable private data class Image(val medium: String? = null, val original: String? = null)

    @Serializable private data class Channel(val name: String = "")

    @Serializable private data class Embedded(val episodes: List<Episode> = emptyList(), val seasons: List<One> = emptyList())

    @Serializable private data class One(val number: Int? = null, @SerialName("premiereDate") val premiered: String? = null, val summary: String? = null, val image: Image? = null)

    @Serializable private data class Episode(val id: Long, val name: String = "", val season: Int = 0, val number: Int? = null, @SerialName("airdate") val date: String? = null, val image: Image? = null)
}

/** The Movie Database: the best one for films, but it wants a free key (README, "Films"). */
class Tmdb(private val web: Web, private val base: String, private val token: String, private val pause: Long) : Source {
    override val prefix = "tmdb:"

    override suspend fun search(text: String): List<Title> {
        val url = "$base/3/search/movie".toHttpUrl().newBuilder().addQueryParameter("query", text).addQueryParameter("language", "en-US").build()
        return web.read(url, Results.serializer(), pause, token).results.map { title(it) }
    }

    override suspend fun details(title: Title): Title {
        val url = "$base/3/movie/${title.id.removePrefix(prefix)}".toHttpUrl().newBuilder().addQueryParameter("append_to_response", "credits").addQueryParameter("language", "en-US").build()
        val film = web.read(url, Film.serializer(), pause, token)
        return title(film).copy(by = film.credits?.crew.orEmpty().filter { it.job == "Director" }.joinToString(", ") { it.name }, minutes = film.runtime ?: 0, genres = genresOf(film.genres.map { it.name }), seed = title.seed)
    }

    private fun title(film: Film) = Title("$prefix${film.id}", Kind.Film, film.title, year = yearOf(film.date), released = dayOf(film.date), about = film.overview, picture = film.poster?.let { "$PICTURES$it" })

    private companion object {
        const val PICTURES = "https://image.tmdb.org/t/p/w780"
    }

    @Serializable private data class Results(val results: List<Film> = emptyList())

    @Serializable private data class Film(
        val id: Long, val title: String = "", @SerialName("release_date") val date: String? = null, @SerialName("poster_path") val poster: String? = null,
        val overview: String = "", val runtime: Int? = null, val credits: Credits? = null, val genres: List<Genre> = emptyList(),
    )

    @Serializable private data class Genre(val name: String = "")

    @Serializable private data class Credits(val crew: List<Person> = emptyList())

    @Serializable private data class Person(val job: String = "", val name: String = "")
}

/** Films from the English Wikipedia: works without any key. The short description of an article says that it is a film, from when and by whom. */
class Wikipedia(private val web: Web, private val base: String, private val pause: Long) : Source {
    override val prefix = "wikipedia:"

    override suspend fun search(text: String): List<Title> {
        val words = text.split(Regex("\\s+")).map { word -> word.filter { it.isLetterOrDigit() || it == '\'' || it == '-' } }.filter { it.isNotEmpty() }
        if (words.isEmpty()) return emptyList()
        // The last word may not be finished yet.
        val asked = words.dropLast(1).joinToString("") { "$it " } + words.last().let { if (it.length > 2) "$it*" else it }
        val url = "$base/w/api.php".toHttpUrl().newBuilder()
            .addQueryParameter("action", "query").addQueryParameter("format", "json").addQueryParameter("formatversion", "2")
            .addQueryParameter("generator", "search").addQueryParameter("gsrsearch", "$asked film").addQueryParameter("gsrlimit", "20")
            .addQueryParameter("prop", "description|pageimages|extracts")
            .addQueryParameter("piprop", "thumbnail").addQueryParameter("pithumbsize", "800").addQueryParameter("pilicense", "any").addQueryParameter("pilimit", "20")
            .addQueryParameter("exintro", "1").addQueryParameter("explaintext", "1").addQueryParameter("exlimit", "20").build()
        return web.read(url, Answer.serializer(), pause).query?.pages.orEmpty().sortedBy { it.index }.mapNotNull { page ->
            val said = FILM.matchEntire(page.description.orEmpty()) ?: return@mapNotNull null
            Title(
                "$prefix${page.id}", Kind.Film, BRACKETS.replace(page.title, ""), said.groupValues[2].trim(), said.groupValues[1].toInt(),
                about = page.extract.substringBefore('\n').replace(SPACES, " ").trim(), picture = page.thumbnail?.source?.substringBefore("?utm"),
            )
        }
    }

    /** The search already said everything. */
    override suspend fun details(title: Title): Title = title

    private companion object {
        /** "1999 film by the Wachowskis", "2019 South Korean film directed by Bong Joon-ho", "1995 film". */
        val FILM = Regex("""(\d{4}) (?:[^,;]*\s)?film(?: (?:directed )?by (.+))?""")
        val SPACES = Regex("""\s+""")
        val BRACKETS = Regex("""\s\([^)]*film\)$""")
    }

    @Serializable private data class Answer(val query: Query? = null)

    @Serializable private data class Query(val pages: List<Page> = emptyList())

    @Serializable private data class Page(
        @SerialName("pageid") val id: Long, val title: String, val index: Int = 0, val description: String? = null, val extract: String = "", val thumbnail: Thumbnail? = null,
    )

    @Serializable private data class Thumbnail(val source: String)
}

private val TAGS = Regex("<[^>]+>")
private val ENTITIES = mapOf("&nbsp;" to " ", "&quot;" to "\"", "&#39;" to "'", "&apos;" to "'", "&lt;" to "<", "&gt;" to ">", "&amp;" to "&")

/** Text out of a piece of web page. */
internal fun plainText(html: String): String = ENTITIES.entries.fold(TAGS.replace(html, "")) { text, (from, to) -> text.replace(from, to) }.trim()
