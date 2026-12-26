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

/** Reads answers in the form MusicBrainz documents them. */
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
        catalogue = Catalogue(base, base, pause = 1)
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

    @Test
    fun `finds albums with artist, year and the most common genre`() = runBlocking {
        answer = {
            json(
                """{"created":"x","count":1,"release-groups":[{"id":"g1","score":100,"title":"Low Tides","first-release-date":"1994-03-01","primary-type":"Album",
                "artist-credit":[{"name":"Mara","joinphrase":" & ","artist":{"id":"1","name":"Mara"}},{"name":"Joon","artist":{"id":"2","name":"Joon"}}],
                "tags":[{"count":1,"name":"rock"},{"count":4,"name":"dream pop"}]},{"id":"g2","title":"No date","first-release-date":"","artist-credit":[{"name":"X"}]}]}""",
            )
        }
        assertEquals(listOf(Found("g1", "Low Tides", "Mara & Joon", 1994, "Dream pop"), Found("g2", "No date", "X", null, null)), catalogue.search("low tides"))
        val query = asked.single().url.queryParameter("query").orEmpty()
        assertTrue(query, "(releasegroup:low OR artist:low) AND (releasegroup:tides OR releasegroup:tides*" in query)
        assertTrue(asked.single().headers["User-Agent"].orEmpty().startsWith("Regal/"))
    }

    @Test
    fun `special characters can't break the search`() = runBlocking {
        answer = { json("{}") }
        assertEquals(emptyList<Found>(), catalogue.search("AC/DC (live)"))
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
        assertEquals(listOf(Track("One", "A1", 201), Track("Two", "A2", 180), Track("Three", "B1", 0)), catalogue.tracks("g"))
    }

    @Test
    fun `two discs without sides are counted per disc`() = runBlocking {
        answer = { path ->
            if (path == "/ws/2/release") json("""{"releases":[{"id":"x","media":[{"track-count":1},{"track-count":1}]}]}""")
            else json("""{"id":"x","media":[{"tracks":[{"title":"One","number":"1","position":1}]},{"tracks":[{"title":"Two","number":"1","position":1}]}]}""")
        }
        assertEquals(listOf("1.1", "2.1"), catalogue.tracks("g").map { it.number })
    }

    @Test
    fun `asks again once when too busy`() = runBlocking {
        answer = { if (synchronized(asked) { asked.size } == 1) MockResponse(503) else json("{}") }
        assertEquals(emptyList<Found>(), catalogue.search("x"))
        assertEquals(2, asked.size)
    }

    @Test
    fun `says what went wrong`() {
        answer = { MockResponse(503) }
        assertEquals(Problem.Busy, problem { catalogue.search("x") })
        answer = { MockResponse(500) }
        assertEquals(Problem.Server, problem { catalogue.search("x") })
        answer = { json("<html>") }
        assertEquals(Problem.Server, problem { catalogue.search("x") })
        answer = { json("""{"releases":[]}""") }
        assertEquals(Problem.NoTracks, problem { catalogue.tracks("x") })
        server.close()
        assertEquals(Problem.Offline, problem { catalogue.search("x") })
    }

    @Test
    fun `an album without a cover is fine`() = runBlocking {
        assertNull(catalogue.cover("g"))
        answer = { json("picture") }
        assertEquals("picture", catalogue.cover("g")!!.decodeToString())
    }
}
