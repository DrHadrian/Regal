package com.drhadrian.regal

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

private class MemoryStore(var kept: Library, override val covers: File = File("none")) : Store {
    override fun load() = kept
    override fun save(library: Library) {
        kept = library
    }
    override fun keep(name: String, bytes: ByteArray): Kept? = if (bytes.isEmpty()) null else Kept(name, 1)
    override fun export(library: Library, out: OutputStream) = Backup.write(library, covers, out)
    override fun restore(source: InputStream) = Backup.read(source, covers)
}

@OptIn(ExperimentalCoroutinesApi::class)
class RegalModelTest {
    private val main = UnconfinedTestDispatcher()
    private var time = 100L

    @Before
    fun start() = Dispatchers.setMain(main)

    @After
    fun stop() = Dispatchers.resetMain()

    private fun album(id: String, vararg vinyls: Int, own: Int? = null) = Album(id, "Album $id", "Artist $id", 1990, "Rock", vinyls.mapIndexed { i, v -> Track("Song $i", "${i + 1}", 200, v) }, own, color = 0, added = 1)

    private fun model(vararg albums: Album, store: MemoryStore = MemoryStore(Library(albums = albums.toList()))) = RegalModel(store, Catalogue(), main) { time++ }

    @Test
    fun `an album is suggested its rating once half its songs have one`() {
        assertNull(album("a", 5, 0, 0).suggested)
        assertEquals(4, album("a", 5, 3, 0).suggested)
        assertEquals(4, album("a", 5, 3, 0).vinyls)
        assertEquals(1, album("a", 5, 3, 0, own = 1).vinyls)
        assertEquals(0, album("a").vinyls)
    }

    @Test
    fun `tapping the same vinyl takes the rating back`() {
        val model = model(album("a", 0, 0))
        model.rate("a", 0, 4)
        assertEquals(4, model.library.album("a")!!.tracks[0].vinyls)
        model.rate("a", 0, 4)
        assertEquals(0, model.library.album("a")!!.tracks[0].vinyls)
        model.rateAlbum("a", 5)
        assertEquals(5, model.library.album("a")!!.vinyls)
        model.rateAlbum("a", 5)
        assertNull(model.library.album("a")!!.own)
    }

    @Test
    fun `everything is saved at once`() {
        val store = MemoryStore(Library(albums = listOf(album("a", 0))))
        val model = model(store = store)
        model.rate("a", 0, 3)
        model.note("a", " mine ")
        assertEquals(model.library, store.kept)
        assertEquals("mine", store.kept.albums[0].note)
    }

    @Test
    fun `rating goes song by song, then to the next album, then ends`() {
        val model = model(album("a", 0, 3, 0), album("b", 0), album("c", 5))
        model.choose(Tab.Rate)
        assertEquals("a" to 0, model.rating to model.ratingTrack)
        model.rate("a", 0, 5)
        model.nextToRate()
        assertEquals("a" to 2, model.rating to model.ratingTrack)
        model.rate("a", 2, 5)
        assertEquals("stays until it is left", "a", model.rating)
        model.nextToRate()
        assertEquals("b" to 0, model.rating to model.ratingTrack)
        model.rate("b", 0, 2)
        model.nextToRate()
        assertNull(model.rating)
        assertTrue(model.queue.isEmpty())
    }

    @Test
    fun `later puts an album to the end`() {
        val model = model(album("a", 0), album("b", 0))
        model.choose(Tab.Rate)
        model.later()
        assertEquals("b", model.rating)
        assertEquals(listOf("b", "a"), model.queue.map { it.id })
        model.later()
        assertEquals("a", model.rating)
    }

    @Test
    fun `later with a single album keeps it`() {
        val model = model(album("a", 0))
        model.choose(Tab.Rate)
        model.later()
        assertEquals("a", model.rating)
    }

    @Test
    fun `a deleted album comes back with its songs in the mixes`() {
        val model = model(album("a", 5), album("b", 5))
        val mix = model.saveMix(null, "Evening", "", listOf(Song("a", 0), Song("b", 0)))
        model.open(Page.OfAlbum("a"))
        model.delete(model.library.album("a")!!)
        assertTrue(model.pages.isEmpty())
        assertEquals(1, model.tunes(model.library.mixes.single()).size)
        model.rate("b", 0, 3)
        model.notice!!.undo!!()
        assertEquals(setOf("a", "b"), model.library.albums.map { it.id }.toSet())
        assertEquals("what changed since then stays", 3, model.library.album("b")!!.tracks[0].vinyls)
        assertEquals(2, model.library.mixes.single { it.id == mix }.songs.size)
    }

    @Test
    fun `deleting the album that is being rated goes on with another`() {
        val model = model(album("a", 0), album("b", 0))
        model.choose(Tab.Rate)
        model.delete(model.library.album("a")!!)
        assertEquals("b", model.rating)
        model.delete(model.library.album("b")!!)
        assertNull(model.rating)
    }

    @Test
    fun `a song is in a mix only once`() {
        val model = model(album("a", 5, 5))
        model.saveMix(null, "Evening", "", listOf(Song("a", 0)))
        model.addToMix(model.mixes.single(), Song("a", 0))
        model.addToMix(model.mixes.single(), Song("a", 1))
        assertEquals(listOf(Song("a", 0), Song("a", 1)), model.mixes.single().songs)
    }

    @Test
    fun `an album from another database is recognised`() {
        val model = model(album("mb"), album("deezer:5"))
        assertEquals("mb", model.owned(Found("deezer:1", "album MB (Remastered)", "Artist mb"))?.id)
        assertNull(model.owned(Found("deezer:1", "Other", "Artist mb")))
        assertNull("two albums with one name", model.owned(Found("deezer:9", "Album deezer:5", "Artist deezer:5")))
        assertEquals("deezer:5", model.owned(Found("deezer:5", "x", "y"))?.id)
    }

    @Test
    fun `an album by hand gets its songs from the lines`() {
        val model = model()
        val id = model.addByHand(" Title ", "Artist", 1999, "", "One\n\n  Two \n")
        val album = model.library.album(id)!!
        assertEquals("Title", album.title)
        assertNull(album.genre)
        assertEquals(listOf("One" to "1", "Two" to "2"), album.tracks.map { it.title to it.number })
    }

    @Test
    fun `sides are only shown where the album has them`() {
        fun numbered(vararg n: String) = Album("x", "", "", tracks = n.map { Track("", it) }, color = 0)
        assertEquals(listOf("A", "B"), numbered("A1", "A2", "B1").sides)
        assertEquals(emptyList<String>(), numbered("1", "2").sides)
        assertEquals(emptyList<String>(), numbered("A1", "2").sides)
        assertEquals(listOf("A", "B"), numbered("A", "B").sides)
    }

    @Test
    fun `the backup brings everything back, covers too`() {
        val from = File.createTempFile("from", "").apply { delete(); mkdirs() }
        val to = File.createTempFile("into", "").apply { delete(); mkdirs() }
        File(from, "x.jpg").writeBytes(byteArrayOf(1, 2, 3))
        val library = Library(albums = listOf(album("a", 5, 0).copy(cover = "x.jpg", note = "Größe")), mixes = listOf(Mix("m", "Evening", "", listOf(Song("a", 0)))))
        val file = ByteArrayOutputStream().also { Backup.write(library, from, it) }.toByteArray()
        assertEquals(library, Backup.read(ByteArrayInputStream(file), to))
        assertEquals(listOf<Byte>(1, 2, 3), File(to, "x.jpg").readBytes().toList())
    }

    @Test
    fun `a wrong file changes nothing`() {
        val model = model(album("a", 5))
        model.restore { ByteArrayInputStream("hello".toByteArray()) }
        assertEquals(Notice.Kind.ImportFailed, model.notice!!.kind)
        model.restore { throw IOException() }
        assertEquals(1, model.library.albums.size)
    }

    @Test
    fun `a backup can't point to other files on the phone`() {
        val folder = File.createTempFile("into", "").apply { delete(); mkdirs() }
        val library = Library(albums = listOf(album("a").copy(cover = "../secret"), album("a")))
        val file = ByteArrayOutputStream().also { Backup.write(library, folder, it) }.toByteArray()
        val read = Backup.read(ByteArrayInputStream(file), folder)
        assertEquals(1, read.albums.size)
        assertNull(read.albums[0].cover)
    }

    @Test
    fun `an older app can read what a newer one wrote`() {
        val text = """{"version":9,"new":1,"albums":[{"id":"a","title":"T","artist":"A","color":5,"mood":"calm","tracks":[{"title":"S","number":"1","lyrics":"no"}]}]}"""
        assertEquals("S", RegalJson.decodeFromString(Library.serializer(), text).albums[0].tracks[0].title)
    }

    @Test
    fun `a recommendation names the best songs with a link each`() {
        val album = album("a", 3, 4, 5, 5, 5)
        assertEquals(listOf("Song 2", "Song 3", "Song 4"), Recommend.best(album).map { it.title })
        val text = Recommend.album(album, "I love it", listOf("Listen!"), "Start with these")
        assertTrue(text, text.startsWith("Album a, Artist a, 1990\nI love it\nListen!\n\nStart with these:\nSong 2\nhttps://www.youtube.com/results?search_query=Artist+a+Song+2"))
        assertFalse(Recommend.link("A&B", "x?y=1").substringAfter("search_query=").contains(Regex("[&?=]")))
    }

    @Test
    fun `lengths and names`() {
        assertEquals("4:05", clock(245))
        assertEquals("1:02:10", clock(3730))
        assertEquals(listOf("Beta", "The Cat", "Delta"), listOf("Delta", "The Cat", "Beta").map { Album(it, it, it, color = 0) }.sortedWith(ByArtist).map { it.artist })
    }
}
