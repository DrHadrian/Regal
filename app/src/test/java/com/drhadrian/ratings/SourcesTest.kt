package com.drhadrian.ratings

import java.time.LocalDate
import kotlinx.coroutines.runBlocking
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Reads answers in the form the databases give them. */
class SourcesTest {
    private val server = MockWebServer()
    private val asked = mutableListOf<RecordedRequest>()
    private var answer: (String) -> MockResponse = { MockResponse(404) }
    private lateinit var base: String
    private val web = Web()

    @Before
    fun start() {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                synchronized(asked) { asked += request }
                return answer(request.url.encodedPath)
            }
        }
        server.start()
        base = server.url("/").toString().trimEnd('/')
    }

    @After
    fun stop() = server.close()

    private fun json(body: String) = MockResponse(body = body)
    private fun day(text: String) = LocalDate.parse(text).toEpochDay()

    private val deezer = """{"data":[{"id":1,"title":"Low Tides","cover_xl":"https://c/1000.jpg","cover_medium":"https://c/250.jpg","nb_tracks":2,"record_type":"album","artist":{"id":1,"name":"Mara"},"type":"album"}],"total":1}"""
    private val apple = """{"resultCount":1,"results":[{"wrapperType":"collection","collectionType":"Album","collectionId":9,"artistName":"Mara","collectionName":"Shallow - EP","artworkUrl100":"https://a/image/100x100bb.jpg","trackCount":4,"releaseDate":"1996-01-01T08:00:00Z","primaryGenreName":"Indie"}]}"""

    @Test
    fun `an album from Deezer comes with tracks, label and date`() = runBlocking {
        answer = { path ->
            when (path) {
                "/search/album" -> json(deezer)
                "/album/1" -> json("""{"id":1,"title":"Low Tides","release_date":"1994-03-01","label":"Pier Nine","cover_xl":"https://c/1000.jpg","genres":{"data":[{"id":1,"name":"Indie Rock"},{"id":2,"name":"Rap/Hip Hop"},{"id":3,"name":"Indie Pop"}]}}""")
                "/album/1/tracks" -> json("""{"data":[{"id":5,"title":"One (2004 Remaster)","duration":201,"track_position":1,"disk_number":1},{"title":"Two","duration":180,"track_position":2,"disk_number":1}],"total":2}""")
                else -> MockResponse(404)
            }
        }
        val source = Deezer(web, base, 1)
        val found = source.search("low").single()
        assertEquals(listOf("Low Tides", "Mara"), listOf(found.name, found.by))
        assertEquals("low", asked.last().url.queryParameter("q"))
        val full = source.details(found)
        assertEquals(listOf("One", "Two"), full.parts.map { it.name })
        assertEquals(listOf(1, 2), full.parts.map { it.number })
        assertEquals(listOf<Any?>("Pier Nine", day("1994-03-01"), 1994, 6), listOf(full.label, full.released, full.year, full.minutes))
        assertEquals(found.id, full.id)
        assertEquals("one word for each", listOf("Indie", "Hip-Hop"), full.genres)
    }

    @Test
    fun `Apple helps when Deezer has nothing, is too busy or broken`() = runBlocking {
        val catalogue = Catalogue(listOf(listOf(Deezer(web, "$base/deezer", 1), Apple(web, "$base/apple", 1))))
        for (bad in listOf("""{"data":[],"total":0}""", """{"error":{"type":"Exception","message":"Quota limit exceeded","code":4}}""", """{"error":{"code":600}}""", "<html>")) {
            answer = { path -> json(if (path.startsWith("/deezer")) bad else apple) }
            assertEquals(bad, listOf("Mara" to 1996), catalogue.search("shallow").titles.map { it.by to it.year })
        }
    }

    @Test
    fun `an album from Apple comes with its tracks in order`() = runBlocking {
        answer = {
            json(
                """{"results":[{"wrapperType":"collection","collectionId":9,"collectionName":"Shallow","artistName":"Mara","artworkUrl100":"https://a/100x100bb.jpg","releaseDate":"1996-01-01T08:00:00Z","primaryGenreName":"Hip-Hop/Rap"},
                {"wrapperType":"track","kind":"song","trackId":2,"trackName":"Two","trackNumber":2,"discNumber":1,"trackTimeMillis":180900},{"wrapperType":"track","kind":"song","trackId":1,"trackName":"One - Remastered 2011","trackNumber":1,"discNumber":1,"trackTimeMillis":201500}]}""",
            )
        }
        val full = Apple(web, base, 1).details(Title("apple:9", Kind.Music, "Shallow", "Mara"))
        assertEquals(listOf("One", "Two") to listOf("Hip-Hop"), full.parts.map { it.name } to full.genres)
    }

    @Test
    fun `a series from TVmaze comes with its episodes, without specials`() = runBlocking {
        answer = { path ->
            val show = """"id":82,"name":"Shift","premiered":"2024-10-09","summary":"<p>Three <b>keepers</b> &amp; a lamp.</p>","image":{"medium":"m","original":"o"},"network":null,"webChannel":{"id":1,"name":"Kanal"},"type":"Animation","genres":["Drama","Science-Fiction"],"status":"Ended","runtime":null,"averageRuntime":52"""
            json(if (path == "/search/shows") """[{"score":0.9,"show":{$show}}]""" else """{$show,"_embedded":{"seasons":[{"id":9,"number":1,"name":"","episodeOrder":8,"premiereDate":"2024-10-09","image":{"medium":"sm","original":"so"},"summary":"<p>The first.</p>"}],"episodes":[{"id":1,"name":"Lamp","season":1,"number":1,"airdate":"2024-10-09","image":{"medium":"e"}},{"id":2,"name":"Behind","season":1,"number":null,"airdate":""},{"id":3,"name":"Fog","season":1,"number":2,"airdate":"","image":null}]}}""")
        }
        val source = TvMaze(web, base, 1)
        val found = source.search("shift").single()
        assertEquals(Title("tvmaze:82", Kind.Series, "Shift", "Kanal", 2024, day("2024-10-09"), about = "Three keepers & a lamp.", picture = "o", episode = 52, genres = listOf("Drama", "Sci-Fi", "Animation"), over = true), found)
        assertEquals(listOf(Part("1", "Lamp", 1, 1, "e", day("2024-10-09")), Part("3", "Fog", 2, 1)), source.details(found.copy(seed = Seed(1.0, 2.0, 3.0))).also { assertEquals(Seed(1.0, 2.0, 3.0) to listOf(Season(1, "so", day("2024-10-09"), "The first.")), it.seed to it.seasons) }.parts)
    }

    @Test
    fun `a film from TMDB comes with director and length`() = runBlocking {
        answer = { path ->
            val film = """"id":7,"title":"North","release_date":"2025-02-20","poster_path":"/p.jpg","overview":"Two sisters.""""
            json(if (path == "/3/search/movie") """{"results":[{$film},{"id":8,"title":"No date","release_date":""}]}""" else """{$film,"runtime":117,"genres":[{"id":18,"name":"Drama"},{"id":878,"name":"Science Fiction"}],"credits":{"crew":[{"job":"Editor","name":"X"},{"job":"Director","name":"Sana Holm"}]}}""")
        }
        val source = Tmdb(web, base, "secret", 1)
        val found = source.search("north")
        assertEquals("Bearer secret", asked.last().headers["Authorization"])
        assertNull(found[1].year)
        val full = source.details(found[0])
        assertEquals(listOf<Any?>("Sana Holm", 117, 2025, "Two sisters.", listOf("Drama", "Sci-Fi")), listOf(full.by, full.minutes, full.year, full.about, full.genres))
    }

    @Test
    fun `Wikipedia's films are told from everything else by their description`() = runBlocking {
        answer = {
            json(
                """{"batchcomplete":true,"query":{"pages":[
                {"pageid":3,"ns":0,"title":"Parasite (2019 film)","index":2,"description":"2019 South Korean film directed by Bong Joon-ho","extract":"Parasite is a   film.\nMore.","thumbnail":{"source":"https://u/p.jpg","width":1,"height":1}},
                {"pageid":1,"title":"The Matrix","index":1,"description":"1999 film by the Wachowskis"},
                {"pageid":5,"title":"Film","index":3,"description":"Visual art of moving images"},
                {"pageid":6,"title":"Old","index":4,"description":"1951 film"},{"pageid":7,"title":"Nothing","index":5}]}}""",
            )
        }
        val found = Wikipedia(web, base, 1).search("matri")
        assertEquals(listOf("The Matrix", "Parasite", "Old"), found.map { it.name })
        assertEquals(listOf("the Wachowskis", "Bong Joon-ho", ""), found.map { it.by })
        assertEquals(listOf(1999, 2019, 1951), found.map { it.year })
        assertEquals("Parasite is a film.", found[1].about)
        assertTrue(asked.last().url.queryParameter("gsrsearch")!!.startsWith("matri*"))
    }

    @Test
    fun `what one database can't answer the others still can, and only silence is a problem`() = runBlocking {
        val catalogue = Catalogue(listOf(listOf(Deezer(web, "$base/deezer", 1)), listOf(TvMaze(web, "$base/tv", 1))))
        answer = { path -> if (path.startsWith("/deezer")) json(deezer) else MockResponse(500) }
        assertEquals(Found(catalogue.search("low").titles), catalogue.search("low"))
        assertEquals(1, catalogue.search("low").titles.size)
        answer = { MockResponse(500) }
        assertEquals(Problem.Server, catalogue.search("low").problem)
        answer = { path -> json(if (path.startsWith("/deezer")) """{"data":[]}""" else "[]") }
        assertEquals(Found(emptyList()), catalogue.search("low"))
        server.close()
        assertEquals(Problem.Offline, catalogue.search("low").problem)
    }

    @Test
    fun `an exact name comes first`() = runBlocking {
        answer = { json("""[{"show":{"id":1,"name":"The Long Shift"}},{"show":{"id":2,"name":"Shift Work"}},{"show":{"id":3,"name":"Shíft"}}]""") }
        assertEquals(listOf("Shíft", "Shift Work", "The Long Shift"), Catalogue(listOf(listOf(TvMaze(web, base, 1)))).search("shift").titles.map { it.name })
    }

    @Test
    fun `a film from Wikipedia learns its length from TMDB, but only from the same film`() = runBlocking {
        answer = { path ->
            json(if (path == "/3/search/movie") """{"results":[{"id":8,"title":"North","release_date":"1994-02-20"},{"id":7,"title":"North","release_date":"2025-02-20"}]}""" else """{"id":${path.substringAfterLast('/')},"title":"North","release_date":"2025-02-20","runtime":117,"genres":[{"name":"Drama"}]}""")
        }
        val catalogue = Catalogue(listOf(listOf(Tmdb(web, base, "secret", 1), Wikipedia(web, base, 1))))
        val film = Title("wikipedia:3", Kind.Film, "North", "Sana Holm", 2025, about = "Two sisters.")
        val full = catalogue.details(film)
        assertEquals(film.copy(minutes = 117, genres = listOf("Drama"), released = day("2025-02-20")), full)
        assertEquals("another one", film.copy(year = 2011), catalogue.details(film.copy(year = 2011)))
        answer = { MockResponse(500) }
        assertEquals("nothing is lost", film, catalogue.details(film))
    }
}
