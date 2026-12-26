package com.drhadrian.regal

import kotlinx.coroutines.runBlocking
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test

/** Reads answers in the form the databases give them. */
class CatalogueTest {
    private val server = MockWebServer()
    private val asked = mutableListOf<RecordedRequest>()
    private var answer: (String) -> MockResponse = { MockResponse(404) }
    private lateinit var catalogue: Catalogue

    @Before
    fun start() {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                synchronized(asked) { asked += request }
                return answer(request.url.encodedPath)
            }
        }
        server.start()
        val base = server.url("/").toString().trimEnd('/')
        catalogue = Catalogue("$base/deezer", "$base/apple", base, base, pause = 1)
    }

    @After
    fun stop() = server.close()

    private fun json(body: String) = MockResponse(body = body)

    private fun problem(block: suspend () -> Unit): Problem = runBlocking {
        try {
            block()
            fail("nothing went wrong")
            error("")
        } catch (e: CatalogueException) {
            e.problem
        }
    }

    private suspend fun rare(text: String) = catalogue.more(text, emptyList())

    private suspend fun tracks() = catalogue.details(Found("g", "", "")).tracks

    private val deezer = """{"data":[
        {"id":7,"title":"Dreams","record_type":"single","nb_tracks":1,"artist":{"id":1,"name":"Mara"},"type":"album"},
        {"id":1,"title":"Low Tides","link":"x","cover_medium":"https://c/250.jpg","genre_id":85,"nb_tracks":11,"record_type":"album","explicit_lyrics":false,"artist":{"id":1,"name":"Mara"},"type":"album"},
        {"id":2,"title":"Low Tides","nb_tracks":11,"record_type":"album","explicit_lyrics":true,"artist":{"id":1,"name":"Mara"}},
        {"id":3,"title":"Shallow","nb_tracks":4,"record_type":"ep","cover_medium":null,"artist":{"id":1,"name":"Mara"}}],"total":4}"""

    @Test
    fun `Deezer comes first, singles last, and nothing twice`() = runBlocking {
        answer = { json(deezer) }
        assertEquals(
            listOf(Found("deezer:1", "Low Tides", "Mara", kind = Kind.Album, songs = 11, thumbnail = "https://c/250.jpg"), Found("deezer:3", "Shallow", "Mara", kind = Kind.EP, songs = 4), Found("deezer:7", "Dreams", "Mara", kind = Kind.Single, songs = 1)),
            catalogue.search(" mara "),
        )
        assertEquals("mara", asked.single().url.queryParameter("q"))
    }

    @Test
    fun `an album from Deezer comes with songs, year, genre and cover`() = runBlocking {
        answer = { path ->
            when (path) {
                "/deezer/album/1" -> json("""{"id":1,"title":"x","release_date":"1994-03-01","genres":{"data":[{"id":85,"name":"Alternative"}]},"cover_big":"b","cover_xl":"xl","tracks":{"data":[]}}""")
                "/deezer/album/1/tracks" -> json("""{"data":[{"id":5,"title":"One (2004 Remaster)","duration":201,"track_position":1,"disk_number":1},{"title":"Two","duration":180,"track_position":2,"disk_number":1}],"total":2}""")
                else -> MockResponse(404)
            }
        }
        assertEquals(Details(listOf(Track("One", "1", 201), Track("Two", "2", 180)), 1994, "Alternative", "xl"), catalogue.details(Found("deezer:1", "", "")))
    }

    private val apple = """{"resultCount":2,"results":[{"wrapperType":"collection","collectionType":"Album","collectionId":9,"artistName":"Mara","collectionName":"Shallow - EP","artworkUrl100":"https://a/image/100x100bb.jpg","trackCount":4,"releaseDate":"1996-01-01T08:00:00Z","primaryGenreName":"Indie"}]}"""

    @Test
    fun `Apple helps when Deezer has nothing, is too busy or broken`() = runBlocking {
        val want = listOf(Found("apple:9", "Shallow", "Mara", 1996, "Indie", Kind.EP, 4, "https://a/image/200x200bb.jpg"))
        for (bad in listOf("""{"data":[],"total":0}""", """{"error":{"type":"Exception","message":"Quota limit exceeded","code":4}}""", """{"error":{"code":600}}""", "<html>")) {
            answer = { path -> json(if (path.startsWith("/deezer")) bad else apple) }
            assertEquals(bad, want, catalogue.search("shallow"))
        }
        answer = { path -> if (path.startsWith("/deezer")) MockResponse(500) else json(apple) }
        assertEquals(want, catalogue.search("shallow"))
    }

    @Test
    fun `an album from Apple comes with its songs in order`() = runBlocking {
        answer = {
            json(
                """{"results":[{"wrapperType":"collection","collectionId":9,"collectionName":"Shallow","artworkUrl100":"https://a/100x100bb.jpg"},
                {"wrapperType":"track","kind":"song","trackName":"Two","trackNumber":1,"discNumber":2,"trackTimeMillis":180900},{"wrapperType":"track","trackName":"One - Remastered 2011","trackNumber":1,"discNumber":1,"trackTimeMillis":201500}]}""",
            )
        }
        assertEquals(Details(listOf(Track("One", "1.1", 201), Track("Two", "2.1", 180)), 1996, "Indie", "https://a/600x600bb.jpg"), catalogue.details(Found("apple:9", "", "", 1996, "Indie")))
    }

    @Test
    fun `nothing found is no problem, no answer at all is one`() {
        answer = { json("{}") }
        assertEquals(emptyList<Found>(), runBlocking { catalogue.search("x") })
        answer = { path -> if (path.startsWith("/deezer")) MockResponse(503) else MockResponse(500) }
        assertEquals(Problem.Busy, problem { catalogue.search("x") })
    }

    @Test
    fun `more leaves out what is in the list already`() = runBlocking {
        answer = { json("""{"release-groups":[{"id":"g1","title":"Low Tides","artist-credit":[{"name":"Mära"}]},{"id":"g2","title":"Demo","primary-type":"EP","artist-credit":[{"name":"Mara"}]}]}""") }
        assertEquals(listOf("g2"), catalogue.more("mara", listOf(Found("deezer:1", "Low Tides (Remastered)", "Mara"))).map { it.id })
    }

    @Test
    fun `only remasters are cut from a title`() {
        assertEquals("Dreams", withoutRemaster("Dreams - 2004 Remaster"))
        assertEquals("Dreams", withoutRemaster("Dreams [Remastered 2011]"))
        assertEquals("Dreams (Live)", withoutRemaster("Dreams (Live)"))
        assertEquals("Remastered", withoutRemaster("Remastered"))
        assertEquals("Blue - Green", withoutRemaster("Blue - Green"))
    }

    @Test
    fun `finds albums with artist, year and the most common genre`() = runBlocking {
        answer = {
            json(
                """{"created":"x","count":1,"release-groups":[{"id":"g1","score":100,"title":"Low Tides","first-release-date":"1994-03-01","primary-type":"Album",
                "artist-credit":[{"name":"Mara","joinphrase":" & ","artist":{"id":"1","name":"Mara"}},{"name":"Joon","artist":{"id":"2","name":"Joon"}}],
                "tags":[{"count":1,"name":"rock"},{"count":4,"name":"dream pop"}]},{"id":"g2","title":"No date","first-release-date":"","artist-credit":[{"name":"X"}]}]}""",
            )
        }
        assertEquals(listOf(Found("g1", "Low Tides", "Mara & Joon", 1994, "Dream pop"), Found("g2", "No date", "X")), rare("low tides").map { it.copy(thumbnail = null) })
        val query = asked.single().url.queryParameter("query").orEmpty()
        assertTrue(query, "(releasegroup:low OR artist:low) AND (releasegroup:tides OR artist:tides OR releasegroup:tides~" in query)
        assertTrue(asked.single().headers["User-Agent"].orEmpty().startsWith("Regal/"))
    }

    @Test
    fun `special characters can't break the search`() = runBlocking {
        answer = { json("{}") }
        assertEquals(emptyList<Found>(), rare("AC/DC (live)"))
        assertTrue("releasegroup:ac\\/dc" in asked.single().url.queryParameter("query").orEmpty())
    }

    private val releases = """{"release-count":3,"releases":[
        {"id":"deluxe","date":"1990","media":[{"track-count":5}]},
        {"id":"cd","date":"1994-05","media":[{"track-count":3,"format":"CD"}]},
        {"id":"lp","date":"1994-03","media":[{"track-count":3,"format":null}]}]}"""

    @Test
    fun `takes the songs from the oldest usual edition, with its sides`() = runBlocking {
        answer = { path ->
            when (path) {
                "/ws/2/release" -> json(releases)
                "/ws/2/release/lp" -> json("""{"id":"lp","media":[{"track-count":3,"tracks":[{"title":"One","number":"A1","position":1,"length":201500},{"title":"Two","number":"A2","position":2,"length":null,"recording":{"length":180000}},{"title":"Three","number":"B1","position":3,"length":null}]}]}""")
                else -> MockResponse(404)
            }
        }
        assertEquals(listOf(Track("One", "A1", 201), Track("Two", "A2", 180), Track("Three", "B1", 0)), tracks())
    }

    @Test
    fun `two discs without sides are counted per disc`() = runBlocking {
        answer = { path ->
            if (path == "/ws/2/release") json("""{"releases":[{"id":"x","media":[{"track-count":1},{"track-count":1}]}]}""")
            else json("""{"id":"x","media":[{"tracks":[{"title":"One","number":"1","position":1}]},{"tracks":[{"title":"Two","number":"1","position":1}]}]}""")
        }
        assertEquals(listOf("1.1", "2.1"), tracks().map { it.number })
    }

    @Test
    fun `asks again once when too busy`() = runBlocking {
        answer = { if (synchronized(asked) { asked.size } == 1) MockResponse(503) else json("{}") }
        assertEquals(emptyList<Found>(), rare("x"))
        assertEquals(2, asked.size)
    }

    @Test
    fun `says what went wrong`() {
        answer = { MockResponse(503) }
        assertEquals(Problem.Busy, problem { rare("x") })
        answer = { MockResponse(500) }
        assertEquals(Problem.Server, problem { rare("x") })
        answer = { json("<html>") }
        assertEquals(Problem.Server, problem { rare("x") })
        answer = { json("""{"releases":[]}""") }
        assertEquals(Problem.NoTracks, problem { tracks() })
        server.close()
        assertEquals(Problem.Offline, problem { rare("x") })
    }

    @Test
    fun `an album without a cover is fine`() = runBlocking {
        assertNull(catalogue.cover(server.url("/cover").toString()))
        answer = { json("picture") }
        assertEquals("picture", catalogue.cover(server.url("/cover").toString())!!.decodeToString())
    }
}
