package com.drhadrian.ratings.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.drhadrian.ratings.BuildConfig
import com.drhadrian.ratings.R

/** Where the data comes from: some of the sources ask to be named. */
@Composable
fun AboutScreen(onBack: () -> Unit) {
    val look = LocalLook.current
    val behind = rememberBehind()
    val links = LocalUriHandler.current
    val top = LocalEdge.current.top
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().behind(behind, look.page).verticalScroll(rememberScrollState()).padding(top = 100.dp + top, bottom = endOf(false))) {
            Label(stringResource(R.string.about_text), Type.body, Modifier.padding(horizontal = 16.dp), lines = 20)
            SectionTitle(stringResource(R.string.sources), Modifier.padding(start = 16.dp, top = 24.dp, end = 16.dp, bottom = 4.dp))
            val sources = listOfNotNull(
                Triple(R.string.source_music, R.string.source_music_text, "https://www.deezer.com"),
                Triple(R.string.source_series, R.string.source_series_text, "https://www.tvmaze.com"),
                Triple(R.string.source_tmdb, R.string.source_tmdb_text, "https://www.themoviedb.org").takeIf { BuildConfig.TMDB_TOKEN.isNotBlank() },
                Triple(R.string.source_films, R.string.source_films_text, "https://en.wikipedia.org"),
                Triple(R.string.source_font, R.string.source_font_text, "https://fonts.google.com/specimen/Roboto/about"),
            )
            sources.forEach { (name, text, link) ->
                Column(Modifier.pressRow { links.openUri(link) }.padding(start = 16.dp).divided().padding(end = 16.dp, top = 12.dp, bottom = 12.dp), Arrangement.spacedBy(0.dp)) {
                    Label(stringResource(name), Type.bodyMedium)
                    Label(stringResource(text), Type.caption, color = look.muted, lines = 6)
                }
            }
            Label(stringResource(R.string.version, BuildConfig.VERSION_NAME), Type.caption, Modifier.padding(16.dp), look.muted)
        }
        Header(behind, 92.dp, { Box(Modifier.padding(start = 48.dp)) { PageTitle(stringResource(R.string.about)) } }) { IconButton(R.drawable.ic_back, stringResource(R.string.back), onBack, Modifier.padding(start = 4.dp, top = 38.dp)) }
    }
}
