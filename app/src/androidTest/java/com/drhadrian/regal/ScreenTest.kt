package com.drhadrian.regal

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.drhadrian.regal.ui.RegalTheme
import com.drhadrian.regal.ui.Root
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import mockwebserver3.Dispatcher
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.RecordedRequest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

private class MemoryStore(private val start: Library, override val covers: File) : Store {
    override fun load() = start
    override fun save(library: Library) = Unit
    override fun keep(name: String, bytes: ByteArray): Kept? = null
    override fun export(library: Library, out: OutputStream) = Backup.write(library, covers, out)
    override fun restore(source: InputStream) = Backup.read(source, covers)
}

/** The real screens on a real Android, with invented albums and a pretend MusicBrainz. */
@RunWith(AndroidJUnit4::class)
class ScreenTest {
    @get:Rule
    val screen = createComposeRule()

    private val server = MockWebServer()
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val covers = File(instrumentation.targetContext.cacheDir, "test-covers").apply { mkdirs() }

    @Before
    fun start() {
        server.dispatcher = object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse = when (request.url.encodedPath) {
                "/deezer/search/album" -> MockResponse(body = """{"data":[{"id":1,"title":"Paper Boats","nb_tracks":2,"record_type":"album","artist":{"name":"Lena Moor"}},{"id":2,"title":"Paper Boats and other very long titles nobody can read at once","nb_tracks":5,"record_type":"ep","artist":{"name":"Somebody Else"}}]}""")
                "/deezer/album/1" -> MockResponse(body = """{"release_date":"2003-05-01"}""")
                "/deezer/album/1/tracks" -> MockResponse(body = """{"data":[{"title":"Harbour","duration":200,"track_position":1,"disk_number":1},{"title":"Slow Water","duration":240,"track_position":2,"disk_number":1}]}""")
                "/ws/2/release-group" -> MockResponse(body = """{"release-groups":[{"id":"new","title":"Paper Boats","first-release-date":"2003","artist-credit":[{"name":"Lena Moor"}]},{"id":"rare","primary-type":"EP","first-release-date":"1987","title":"Paper Boats, the demo tape","artist-credit":[{"name":"Somebody Else"}]}]}""")
                "/ws/2/release" -> MockResponse(body = """{"releases":[{"id":"r","date":"2003","media":[{"track-count":2}]}]}""")
                "/ws/2/release/r" -> MockResponse(body = """{"id":"r","media":[{"tracks":[{"title":"Harbour","number":"1","position":1,"length":200000},{"title":"Slow Water","number":"2","position":2,"length":240000}]}]}""")
                else -> MockResponse(404)
            }
        }
        server.start()
    }

    @After
    fun stop() = server.close()

    private val songs = listOf("First Light", "Harbour Lights", "Two Rooms", "The Long Way Round", "Salt", "Window Seat", "Night Bus", "Closing Time")

    /** Album, artist, year, genre, and the vinyls of its songs. */
    private val shelf = listOf(
        listOf("ferry", "Last Ferry", "Mara Lund", "1994", "Indie", "55455454"), listOf("amber", "Amber Rooms", "Odd Harbour", "1978", "Jazz", "54445455"),
        listOf("tides", "Low Tides", "Joon Park", "2011", "Indie", "44444444"), listOf("winter", "Winter Lines", "The Quiet Hours", "1986", "Folk", "44544454"),
        listOf("green", "Green Room", "Delia Marsh", "1969", "Jazz", "54554545"), listOf("wires", "Wires", "Kollektiv Nord", "2004", "Electronic", "45444544"),
        listOf("velvet", "Velvet Static", "Night Desk", "1991", "Rock", "44445444"), listOf("tram", "Tram 4", "Halle West", "2016", "Electronic", "33333333"),
        listOf("kiosk", "Kiosk", "Pauline & the Late Shift", "1982", "Rock", "33323333"), listOf("copper", "Copper", "Ada Finch", "1973", "Folk", "22322232"),
        listOf("garden", "Garden Party", "Small Hours", "1999", "Indie", "33333233"), listOf("hours", "Hours", "Milo Reyes", "2020", "Rock", "11111111"),
        listOf("balcony", "Balcony Songs", "Inga Holm", "2008", "Folk", "54000000"), listOf("minsk", "Minsk, 6 a.m.", "Radio Vostok", "1988", "Electronic", "00000000"),
        listOf("parallel", "Parallel Lives of an Extraordinarily Long Album Title", "An Orchestra With a Very Long Name", "1997", "Rock", "00000000"),
    )

    private fun library(): Library {
        val albums = shelf.mapIndexed { i, (key, title, artist, year, genre) ->
            val bytes = instrumentation.context.assets.open("covers/$key.jpg").use { it.readBytes() }
            File(covers, "$key.jpg").writeBytes(bytes)
            val small = Bitmap.createScaledBitmap(BitmapFactory.decodeByteArray(bytes, 0, bytes.size), 32, 32, true)
            val pixels = IntArray(32 * 32).also { small.getPixels(it, 0, 32, 0, 0, 32, 32) }
            val tracks = songs.mapIndexed { n, song -> Track(song, if (n < 4) "A${n + 1}" else "B${n - 3}", 180 + 17 * ((n * 7 + i) % 9) + 20 * i, shelf[i][5][n].digitToInt()) }
            Album(key, title, artist, year.toInt(), genre, tracks, cover = "$key.jpg", color = mainColor(pixels), added = i.toLong(), note = if (key == "ferry") "For the last train home." else "")
        }
        val mix = { name: String, all: List<Pair<String, Int>> -> Mix(name, name, "", all.map { Song(it.first, it.second) }, 1) }
        return Library(
            albums = albums,
            mixes = listOf(
                mix("Sunday, slow", listOf("ferry" to 0, "amber" to 0, "green" to 2, "winter" to 2, "velvet" to 4)).copy(changed = 3),
                mix("Night drive", listOf("wires" to 1, "ferry" to 3, "green" to 0)).copy(changed = 2), mix("For Jonas", listOf("amber" to 6, "ferry" to 1)),
            ),
        )
    }

    private fun open(dark: Boolean = true, library: Library = library()): RegalModel {
        val base = server.url("/").toString().trimEnd('/')
        val model = RegalModel(MemoryStore(library, covers), Catalogue("$base/deezer", "$base/apple", base, base, pause = 1))
        screen.setContent { RegalTheme(dark) { Root(model) } }
        return model
    }

    private fun appears(text: String) = screen.waitUntil(10_000) { screen.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty() }

    private fun tap(text: String) = screen.onAllNodesWithText(text).onFirst().performClick()

    private fun shot(name: String) {
        // Covers load on their own time.
        screen.waitForIdle()
        Thread.sleep(700)
        val folder = File(instrumentation.targetContext.getExternalFilesDir(null), "shots").apply { mkdirs() }
        // Pictures are for looking at; a phone that can't take one must not fail the test.
        runCatching { File(folder, "$name.png").outputStream().use { screen.onAllNodes(isRoot()).onFirst().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it) } }
    }

    @Test
    fun aSpineTurnsAndThenOpens() {
        val model = open()
        appears("albums")
        shot("shelf-dark")
        screen.onNodeWithContentDescription("Low Tides by Joon Park", substring = true).performClick()
        assertEquals("tides", model.turned(Shelf.Love, model.library.shelf(Shelf.Love)))
        screen.waitForIdle()
        screen.onNodeWithContentDescription("Low Tides by Joon Park", substring = true).performClick()
        assertEquals(Page.OfAlbum("tides"), model.pages.last())
        appears("Released")
        shot("album-dark")
        tap("Two Rooms")
        appears("I love it")
        screen.onNodeWithContentDescription("2 of 5 vinyls, It's okay").performClick()
        assertEquals(2, model.library.album("tides")!!.tracks[2].vinyls)
        shot("album-rating-dark")
        tap("Next song")
        appears("The Long Way Round")
        tap("Next song")
        screen.onNodeWithText("Side B").assertIsSelected()
    }

    @Test
    fun theShelfInTheLightAndTheGrid() {
        open(dark = false)
        shot("shelf-light")
        screen.onNodeWithContentDescription("Show as covers").performClick()
        appears("Favourites")
        shot("grid-light")
        tap("Folk")
        shot("grid-folk")
    }

    @Test
    fun ratingRunsThroughTheSongs() {
        val model = open()
        tap("Rate")
        appears("albums to rate")
        assertEquals("parallel" to 0, model.rating to model.ratingTrack)
        screen.onNodeWithContentDescription("5 of 5 vinyls, A favourite").performClick()
        shot("rate-dark")
        tap("Next song")
        assertEquals(1, model.ratingTrack)
        tap("Later")
        appears("song 3 of 8")
    }

    @Test
    fun aMixIsPutTogether() {
        val model = open()
        tap("Tunes")
        appears("favourite tunes")
        shot("tunes-dark")
        screen.onNodeWithText("New mix").performClick()
        appears("Tap songs to add them")
        screen.onAllNodes(hasSetTextAction()).onFirst().performTextInput("Rainy")
        tap("Inga Holm")
        tap("Night Desk")
        appears("2 songs")
        shot("mix-new-dark")
        tap("Save mix")
        appears("Change")
        assertEquals(2, model.library.mixes.single { it.name == "Rainy" }.songs.size)
        shot("mix-dark")
        tap("Recommend")
        appears("Send picture")
        shot("mix-recommend-dark")
    }

    @Test
    fun anAlbumIsFoundAndAdded() {
        val model = open(dark = false, library = Library())
        appears("Add your first album")
        shot("first-light")
        screen.onNodeWithText("Add your first album").performScrollTo().performClick()
        screen.onAllNodes(hasSetTextAction()).onFirst().performTextInput("paper boats")
        appears("Lena Moor")
        tap("Search more")
        appears("the demo tape")
        shot("add-light")
        tap("Paper Boats")
        appears("is on your shelf")
        assertEquals(listOf("Harbour", "Slow Water"), model.library.album("deezer:1")!!.tracks.map { it.title })
        screen.onNodeWithContentDescription("Back").performClick()
        // Without a cover the sleeve carries the name.
        screen.waitUntil(5_000) { screen.onAllNodesWithContentDescription("Paper Boats by Lena Moor", substring = true).fetchSemanticsNodes().isNotEmpty() }
        shot("no-cover-light")
    }

    /** The app itself, from edge to edge and with its real storage. */
    @Test
    fun theAppStarts() {
        val start = Intent(instrumentation.targetContext, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val activity = instrumentation.startActivitySync(start)
        Thread.sleep(2_000)
        val folder = File(instrumentation.targetContext.getExternalFilesDir(null), "shots").apply { mkdirs() }
        File(folder, "real-start.png").outputStream().use { instrumentation.uiAutomation.takeScreenshot().compress(Bitmap.CompressFormat.PNG, 100, it) }
        assertTrue(!activity.isFinishing)
        instrumentation.runOnMainSync { activity.finish() }
    }

    /** What is written to the phone is there again after a restart. */
    @Test
    fun thePhoneKeepsTheAlbums() {
        val library = library()
        PhoneStore(instrumentation.targetContext).save(library)
        val deadline = System.currentTimeMillis() + 5_000
        var read = Library()
        while (read != library && System.currentTimeMillis() < deadline) {
            Thread.sleep(100)
            read = PhoneStore(instrumentation.targetContext).load()
        }
        File(instrumentation.targetContext.filesDir, "library.json").delete()
        assertEquals(library, read)
    }

    @Test
    fun offlineSaysSo() {
        open(library = Library())
        server.close()
        screen.onNodeWithContentDescription("Add album").performClick()
        screen.onAllNodes(hasSetTextAction()).onFirst().performTextInput("x")
        appears("No connection")
        shot("offline-dark")
    }

    @Test
    fun recommendingAndDeleting() {
        val model = open(dark = false)
        screen.runOnIdle { model.open(Page.OfAlbum("ferry")) }
        appears("Recommend")
        tap("Recommend")
        appears("Start with these")
        shot("recommend-light")
        screen.runOnIdle { model.back() }
        shot("album-light")
        screen.onNodeWithContentDescription("More").performClick()
        tap("Delete album")
        appears("Last Ferry deleted")
        assertTrue(model.library.album("ferry") == null)
        tap("Undo")
        screen.waitUntil(5_000) { model.library.album("ferry") != null }
        tap("Settings")
        appears("Save to a file")
        shot("settings-light")
    }
}
