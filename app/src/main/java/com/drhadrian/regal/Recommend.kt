package com.drhadrian.regal

import java.net.URLEncoder

/** The words that go with a recommendation. The links open a search, so they work without an account anywhere. */
object Recommend {
    /** Up to three songs to begin with: the best rated ones, in the order of the album. */
    fun best(album: Album): List<Track> = album.tracks.withIndex().filter { it.value.vinyls >= 4 }.sortedByDescending { it.value.vinyls }.take(3).sortedBy { it.index }.map { it.value }

    fun album(album: Album, rating: String?, said: List<String>, start: String): String = buildList {
        add(listOfNotNull(album.title, album.artist, album.year?.toString()).joinToString(", "))
        if (rating != null) add(rating)
        addAll(said)
        val best = best(album)
        if (best.isEmpty()) {
            add(link(album.artist, album.title))
        } else {
            add("")
            add("$start:")
            best.forEach { add("${it.title}\n${link(album.artist, it.title)}") }
        }
    }.joinToString("\n")

    fun mix(name: String, line: String, tunes: List<Tune>): String = buildList {
        add(name)
        if (line.isNotEmpty()) add(line)
        add("")
        tunes.forEachIndexed { i, tune -> add("${i + 1}. ${tune.track.title}, ${tune.album.artist}\n${link(tune.album.artist, tune.track.title)}") }
    }.joinToString("\n")

    fun link(artist: String, title: String): String = "https://www.youtube.com/results?search_query=" + URLEncoder.encode("$artist $title", "UTF-8")
}
