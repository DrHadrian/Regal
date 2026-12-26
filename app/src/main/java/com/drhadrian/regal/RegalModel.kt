package com.drhadrian.regal

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.UUID
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class Tab { Albums, Tunes, Rate, Settings }

/** What lies on top of the tabs. */
sealed interface Page {
    data class OfAlbum(val id: String, val track: Int? = null) : Page
    data object Add : Page
    data object ByHand : Page
    data class Edit(val id: String) : Page
    data class OfMix(val id: String) : Page
    data class EditMix(val id: String?) : Page
    data class RecommendAlbum(val id: String) : Page
    data class RecommendMix(val id: String) : Page
}

/** Something to say at the bottom of the screen. */
data class Notice(val kind: Kind, val name: String = "", val undo: (() -> Unit)? = null, val id: Long = System.nanoTime()) {
    enum class Kind { Added, AlbumDeleted, MixDeleted, AddedToMix, BadPicture, Exported, ExportFailed, Imported, ImportFailed, Copied, ShareFailed, Offline, Busy, Server, NoTracks }
}

/** All state and every action. Knows nothing about Android's screens, so it is tested without a phone. */
class RegalModel(private val store: Store, val catalogue: Catalogue, private val io: CoroutineDispatcher = Dispatchers.IO, private val now: () -> Long = System::currentTimeMillis) : ViewModel() {
    var library by mutableStateOf(store.load())
        private set
    val covers get() = store.covers

    var tab by mutableStateOf(Tab.Albums)
        private set
    val pages = mutableStateListOf<Page>()
    var notice by mutableStateOf<Notice?>(null)
        private set

    private fun change(new: Library) {
        library = new
        store.save(new)
    }

    private fun change(id: String, edit: (Album) -> Album) = change(library.copy(albums = library.albums.map { if (it.id == id) edit(it) else it }))

    private fun say(kind: Notice.Kind, name: String = "", undo: (() -> Unit)? = null) {
        notice = Notice(kind, name, undo)
    }

    fun noticeSeen(seen: Notice) {
        if (notice?.id == seen.id) notice = null
    }

    // Getting around

    fun choose(next: Tab) {
        tab = next
        if (next == Tab.Rate) startRating()
    }

    fun open(page: Page) {
        if (page is Page.OfAlbum) change(page.id) { it.copy(opened = now()) }
        if (page is Page.EditMix) mixStart = null
        pages += page
    }

    fun back() {
        pages.removeLastOrNull()
    }

    // The shelf

    var grid by mutableStateOf(false)
    var genre by mutableStateOf<String?>(null)
    private val turnedBy = mutableStateMapOf<Shelf, String>()

    /** The sleeve that faces out: the one just tapped, else the one opened last. */
    fun turned(shelf: Shelf, albums: List<Album>): String? = turnedBy[shelf]?.takeIf { id -> albums.any { it.id == id } } ?: albums.maxByOrNull { it.opened }?.id

    fun turn(shelf: Shelf, id: String) {
        turnedBy[shelf] = id
    }

    // Rating

    fun rate(id: String, track: Int, vinyls: Int) = change(id) { album ->
        album.copy(tracks = album.tracks.mapIndexed { i, t -> if (i == track) t.copy(vinyls = if (t.vinyls == vinyls) 0 else vinyls.coerceIn(0, MOST)) else t })
    }

    /** A second tap on the same vinyl goes back to what the tracks suggest. */
    fun rateAlbum(id: String, vinyls: Int) = change(id) { it.copy(own = if (it.own == vinyls) null else vinyls.coerceIn(1, MOST)) }

    fun note(id: String, text: String) = change(id) { it.copy(note = text.trim()) }

    fun note(id: String, track: Int, text: String) = change(id) { album -> album.copy(tracks = album.tracks.mapIndexed { i, t -> if (i == track) t.copy(note = text.trim()) else t }) }

    /** The album in the Rate tab. It stays until it is left, also when its last song is rated. */
    var rating by mutableStateOf<String?>(null)
        private set
    var ratingTrack by mutableIntStateOf(0)
        private set
    val queue: List<Album> get() = library.albums.filter { it.toRate || it.id == rating }.sortedWith(compareBy<Album> { it.later }.then(ByArtist))

    fun startRating() {
        if (library.album(rating.orEmpty())?.toRate != true) rate(queue.firstOrNull { it.toRate }?.id)
    }

    fun rate(id: String?) {
        rating = id
        ratingTrack = library.album(id.orEmpty())?.tracks?.indexOfFirst { it.vinyls == 0 }?.coerceAtLeast(0) ?: 0
    }

    fun rateTrack(track: Int) {
        ratingTrack = track
    }

    /** The next song without vinyls, then the next album. */
    fun nextToRate() {
        val tracks = library.album(rating.orEmpty())?.tracks.orEmpty()
        val next = (ratingTrack + 1..tracks.lastIndex).firstOrNull { tracks[it].vinyls == 0 }
        if (next != null) ratingTrack = next else nextAlbum()
    }

    fun later() {
        val id = rating ?: return
        val following = following(id)
        change(id) { it.copy(later = now()) }
        rate(following)
    }

    private fun nextAlbum() {
        val id = rating ?: return
        rate(following(id))
    }

    private fun following(id: String): String? {
        val open = queue
        val here = open.indexOfFirst { it.id == id }
        return (open.drop(here + 1) + open.take(here + 1)).firstOrNull { it.toRate }?.id
    }

    // Adding and changing albums

    var search by mutableStateOf("")
        private set
    var results by mutableStateOf<List<Found>?>(null)
        private set
    var searching by mutableStateOf(false)
        private set
    var problem by mutableStateOf<Problem?>(null)
        private set
    val adding = mutableStateListOf<String>()
    private var searchJob: Job? = null

    /** Whether the slow, thorough search was asked as well. */
    var thorough by mutableStateOf(false)
        private set

    fun searchFor(text: String, wait: Long = 350) {
        search = text
        thorough = false
        if (text.isBlank()) {
            searchJob?.cancel()
            problem = null
            results = null
            searching = false
        } else {
            look(wait) { catalogue.search(text) }
        }
    }

    /** Asks the thorough database too and adds what the quick ones don't have. */
    fun searchMore() {
        val known = results.orEmpty()
        val text = search
        if (text.isBlank()) return
        thorough = true
        look(0) { known + catalogue.more(text, known) }
    }

    fun searchAgain() = if (thorough) searchMore() else searchFor(search, 0)

    private fun look(wait: Long, find: suspend () -> List<Found>) {
        searchJob?.cancel()
        problem = null
        searching = true
        searchJob = viewModelScope.launch {
            delay(wait)
            try {
                results = find()
            } catch (e: CatalogueException) {
                problem = e.problem
            }
            searching = false
        }
    }

    /** The album on the shelf, also when it came from another database. Within one database, equal names are different albums. */
    fun owned(found: Found): Album? = library.album(found.id) ?: library.albums.find { source(it.id) != source(found.id) && nameOf(it.title, it.artist) == nameOf(found.title, found.artist) }

    private fun source(id: String) = id.substringBefore(':', "")

    fun add(found: Found) {
        if (owned(found) != null || found.id in adding) return
        adding += found.id
        viewModelScope.launch {
            try {
                val details = catalogue.details(found)
                val kept = details.cover?.let { catalogue.cover(it) }?.let { bytes -> withContext(io) { store.keep(coverName(), bytes) } }
                val title = withoutRemaster(found.title)
                put(Album(found.id, title, found.artist, details.year, details.genre, details.tracks, cover = kept?.file, color = kept?.color ?: spineFor(title + found.artist), added = now()))
                say(Notice.Kind.Added, title)
            } catch (e: CatalogueException) {
                say(
                    when (e.problem) {
                        Problem.Offline -> Notice.Kind.Offline
                        Problem.Busy -> Notice.Kind.Busy
                        Problem.Server -> Notice.Kind.Server
                        Problem.NoTracks -> Notice.Kind.NoTracks
                    },
                    found.title,
                )
            } finally {
                adding -= found.id
            }
        }
    }

    private fun put(album: Album) = change(library.copy(albums = library.albums.filter { it.id != album.id } + album))

    /** One song a line. */
    fun addByHand(title: String, artist: String, year: Int?, genre: String, songs: String): String {
        val tracks = songs.lines().map { it.trim() }.filter { it.isNotEmpty() }.mapIndexed { i, song -> Track(song, "${i + 1}") }
        val id = UUID.randomUUID().toString()
        put(Album(id, title.trim(), artist.trim(), year, genre.trim().ifEmpty { null }, tracks, color = spineFor(title.trim() + artist.trim()), added = now()))
        return id
    }

    fun edit(id: String, title: String, artist: String, year: Int?, genre: String) = change(id) { it.copy(title = title.trim(), artist = artist.trim(), year = year, genre = genre.trim().ifEmpty { null }) }

    fun changeCover(id: String, read: () -> ByteArray?) {
        viewModelScope.launch {
            val kept = withContext(io) {
                try {
                    read()?.let { store.keep(coverName(), it) }
                } catch (_: IOException) {
                    null
                }
            }
            if (kept == null) say(Notice.Kind.BadPicture) else change(id) { it.copy(cover = kept.file, color = kept.color) }
        }
    }

    private fun coverName() = "${UUID.randomUUID()}.jpg"

    fun delete(album: Album) {
        val before = library
        pages.removeAll { it is Page.OfAlbum && it.id == album.id }
        if (rating == album.id) rate(following(album.id).takeIf { it != album.id })
        change(library.copy(albums = library.albums.filter { it.id != album.id }, mixes = library.mixes.map { mix -> mix.copy(songs = mix.songs.filter { it.album != album.id }) }))
        say(Notice.Kind.AlbumDeleted, album.title) {
            // Only what the deletion took away comes back; anything changed since then stays.
            val mixes = library.mixes.map { mix -> before.mixes.find { it.id == mix.id && it.changed == mix.changed } ?: mix }
            change(library.copy(albums = library.albums.filter { it.id != album.id } + album, mixes = mixes))
        }
    }

    // Mixes

    val mixes: List<Mix> get() = library.mixes.sortedByDescending { it.changed }

    fun tunes(mix: Mix): List<Tune> = mix.songs.mapNotNull(library::tune)

    fun saveMix(id: String?, name: String, line: String, songs: List<Song>): String {
        val mix = Mix(id ?: UUID.randomUUID().toString(), name.trim(), line.trim(), songs, now())
        change(library.copy(mixes = library.mixes.filter { it.id != mix.id } + mix))
        return mix.id
    }

    fun mixLine(id: String, line: String) = change(library.copy(mixes = library.mixes.map { if (it.id == id) it.copy(line = line.trim()) else it }))

    fun addToMix(mix: Mix, song: Song) {
        if (song !in mix.songs) saveMix(mix.id, mix.name, mix.line, mix.songs + song)
        say(Notice.Kind.AddedToMix, mix.name)
    }

    /** The song a new mix begins with, when it was started from a song. */
    var mixStart: Song? = null
        private set

    fun newMix(song: Song?) {
        mixStart = song
        pages += Page.EditMix(null)
    }

    fun deleteMix(mix: Mix) {
        pages.removeAll { it is Page.OfMix && it.id == mix.id }
        change(library.copy(mixes = library.mixes.filter { it.id != mix.id }))
        say(Notice.Kind.MixDeleted, mix.name) { change(library.copy(mixes = library.mixes.filter { it.id != mix.id } + mix)) }
    }

    fun copied() = say(Notice.Kind.Copied)

    fun shareFailed() = say(Notice.Kind.ShareFailed)

    // Moving to another phone

    fun export(open: () -> OutputStream?) {
        val now = library
        viewModelScope.launch {
            val done = withContext(io) {
                try {
                    open()?.use { store.export(now, it) } != null
                } catch (_: IOException) {
                    false
                }
            }
            say(if (done) Notice.Kind.Exported else Notice.Kind.ExportFailed)
        }
    }

    fun restore(open: () -> InputStream?) {
        viewModelScope.launch {
            val new = withContext(io) {
                try {
                    open()?.use { store.restore(it) }
                } catch (_: IOException) {
                    null
                }
            }
            if (new == null) {
                say(Notice.Kind.ImportFailed)
            } else {
                rating = null
                turnedBy.clear()
                genre = null
                change(new)
                say(Notice.Kind.Imported)
            }
        }
    }
}
