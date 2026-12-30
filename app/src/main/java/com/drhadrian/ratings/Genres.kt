package com.drhadrian.ratings

import java.util.Locale

/** Every database has its own words for the same thing; here they get one. */
private val ONE_WORD: Map<String, String> = mapOf(
    "Sci-Fi" to listOf("science-fiction", "science fiction", "sci-fi", "sci-fi & fantasy"),
    "Hip-Hop" to listOf("rap/hip hop", "hip-hop/rap", "hip hop/rap", "hip-hop", "hip hop", "rap"),
    "Electronic" to listOf("electro", "electronic", "techno/house", "house", "techno", "trance", "electronica"),
    "R&B" to listOf("r&b", "r&b/soul", "soul & funk", "soul", "funk", "contemporary r&b"),
    "Songwriter" to listOf("singer/songwriter", "singer & songwriter"),
    "Indie" to listOf("indie", "indie pop", "indie rock", "indie pop/folk", "indie rock/rock pop"),
    "Soundtrack" to listOf("films/games", "film scores", "tv soundtracks", "game scores", "soundtrack", "original score"),
    "Latin" to listOf("latin music", "latin", "latino"),
    "Kids" to listOf("children", "kids", "children's music", "kids & family"),
    "Alternative" to listOf("alternative", "alternative rock", "alternative & punk"),
).flatMap { (word, others) -> others.map { it to word } }.toMap()

/** Say nothing about what something is like. */
private val NOTHING_SAID = setOf("tv movie", "adult", "other", "music", "all")

/** The genres in the words of this app, each one once. */
internal fun genresOf(names: List<String>): List<String> =
    names.map { it.trim() }.filter { it.isNotEmpty() && it.lowercase(Locale.ROOT) !in NOTHING_SAID }.map { ONE_WORD[it.lowercase(Locale.ROOT)] ?: it }.distinct()
