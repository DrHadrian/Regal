package com.drhadrian.ratings

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test

/** Asks the real databases, so a change on their side is noticed. Only runs when CI is started by hand or a commit says [live]. */
class LiveTest {
    private val web = Web()

    @Before
    fun onlyWhenAsked() = assumeTrue(System.getenv("LIVE") == "true")

    private fun look(source: Source, text: String, needsParts: Boolean, needsBy: Boolean = true, needsGenres: Boolean = true) = runBlocking {
        val found = source.search(text)
        println("LIVE ${source.prefix} ${found.size}: ${found.take(4).map { "${it.name} / ${it.by} / ${it.year}" }}")
        val full = source.details(found.first())
        println("LIVE ${source.prefix} genres ${full.genres}, ${full.minutes} min, episode ${full.episode}, over ${full.over}")
        println("LIVE ${source.prefix} $full".take(700))
        if (needsGenres) assertTrue("genres", full.genres.isNotEmpty())
        if (needsGenres) assertTrue("length", full.sitting > 0)
        assertTrue("name", plain(text) in plain(full.name))
        assertTrue("picture", full.picture.orEmpty().startsWith("https://"))
        assertTrue("year", full.year != null)
        if (needsBy) assertTrue("by", full.by.isNotBlank())
        if (needsParts) assertTrue("parts", full.parts.size > 5)
    }

    @Test
    fun deezer() = look(Deezer(web, "https://api.deezer.com", 1_100), "OK Computer", true)

    @Test
    fun apple() = look(Apple(web, "https://itunes.apple.com", 1_100), "OK Computer", true)

    @Test
    fun tvmaze() = look(TvMaze(web, "https://api.tvmaze.com", 1_100), "Severance", true)

    @Test
    fun wikipedia() = look(Wikipedia(web, "https://en.wikipedia.org", 1_100), "Parasite", false, needsGenres = false)

    @Test
    fun wikipediaWhileTyping() = look(Wikipedia(web, "https://en.wikipedia.org", 1_100), "incept", false, needsGenres = false)

    @Test
    fun tmdb() {
        assumeTrue("needs the key", BuildConfig.TMDB_TOKEN.isNotBlank())
        look(Tmdb(web, "https://api.themoviedb.org", BuildConfig.TMDB_TOKEN, 1_100), "Parasite", false)
    }

    @Test
    fun aSeriesThatIsOver() = look(TvMaze(web, "https://api.tvmaze.com", 1_100), "Breaking Bad", true)
}
