package com.drhadrian.regal.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.drhadrian.regal.Notice
import com.drhadrian.regal.Page
import com.drhadrian.regal.R
import com.drhadrian.regal.RegalModel
import com.drhadrian.regal.Tab
import kotlinx.coroutines.withTimeoutOrNull

private val Tabs = listOf(
    Triple(Tab.Albums, R.drawable.ic_shelf, R.string.tab_albums),
    Triple(Tab.Tunes, R.drawable.ic_note, R.string.tab_tunes),
    Triple(Tab.Rate, R.drawable.ic_disc, R.string.tab_rate),
    Triple(Tab.Settings, R.drawable.ic_settings, R.string.tab_settings),
)

@Composable
fun Root(model: RegalModel) {
    val snackbar = remember { SnackbarHostState() }
    Notices(model, snackbar)
    BackHandler(model.pages.isNotEmpty() || model.tab != Tab.Albums) { if (model.pages.isNotEmpty()) model.back() else model.choose(Tab.Albums) }

    CompositionLocalProvider(LocalCovers provides model.covers) {
        Scaffold(
            // Above the buttons: undo must never be in their way.
            snackbarHost = { SnackbarHost(snackbar, Modifier.padding(bottom = if (hasButtons(model)) 80.dp else 0.dp)) },
            bottomBar = {
                if (model.pages.isEmpty()) NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainer) {
                    Tabs.forEach { (tab, icon, label) ->
                        NavigationBarItem(model.tab == tab, { model.choose(tab) }, icon = { Glyph(icon) }, label = { Text(stringResource(label)) })
                    }
                }
            },
        ) { inner ->
            // On tablets and unfolded phones everything stays at a readable width.
            Box(Modifier.fillMaxSize().padding(inner).consumeWindowInsets(inner), Alignment.TopCenter) {
                Box(Modifier.widthIn(max = 640.dp).fillMaxSize()) { Screens(model) }
            }
        }
    }
}

/** Every screen keeps its place while something lies on top of it, and starts afresh once it was closed. */
@Composable
private fun Screens(model: RegalModel) {
    val holder = rememberSaveableStateHolder()
    val kept = rememberSaveable { ArrayList<String>() }
    val page = model.pages.lastOrNull()
    val key = if (page == null) model.tab.name else "${model.pages.lastIndex} $page"
    if (page != null && key !in kept) kept += key
    LaunchedEffect(model.pages.toList()) {
        val open = model.pages.mapIndexed { i, it -> "$i $it" }.toSet()
        kept.filter { it !in open }.forEach(holder::removeState)
        kept.retainAll(open)
    }
    holder.SaveableStateProvider(key) {
        if (page != null) {
            OnTop(model, page)
        } else {
            when (model.tab) {
                Tab.Albums -> AlbumsScreen(model)
                Tab.Tunes -> TunesScreen(model)
                Tab.Rate -> RateScreen(model)
                Tab.Settings -> SettingsScreen(model)
            }
        }
    }
}

@Composable
private fun OnTop(model: RegalModel, page: Page) {
    val library = model.library
    when (page) {
        is Page.OfAlbum -> library.album(page.id)?.let { AlbumScreen(model, it, page.track) }
        is Page.Edit -> library.album(page.id)?.let { DetailsScreen(model, it) }
        is Page.RecommendAlbum -> library.album(page.id)?.let { RecommendAlbumScreen(model, it) }
        is Page.OfMix -> library.mixes.find { it.id == page.id }?.let { MixScreen(model, it) }
        is Page.RecommendMix -> library.mixes.find { it.id == page.id }?.let { RecommendMixScreen(model, it) }
        is Page.EditMix -> EditMixScreen(model, library.mixes.find { it.id == page.id })
        Page.Add -> AddScreen(model)
        Page.ByHand -> DetailsScreen(model, null)
    }
}

/** Whether two buttons stand at the bottom of the screen. */
private fun hasButtons(model: RegalModel): Boolean = when (model.pages.lastOrNull()) {
    null -> model.tab == Tab.Rate && model.rating != null
    Page.Add -> false
    else -> true
}

/** Says what just happened, with a few seconds to take it back. */
@Composable
private fun Notices(model: RegalModel, snackbar: SnackbarHostState) {
    val notice = model.notice ?: return
    val text = when (notice.kind) {
        Notice.Kind.Added -> stringResource(R.string.notice_added, notice.name)
        Notice.Kind.AlbumDeleted, Notice.Kind.MixDeleted -> stringResource(R.string.notice_album_deleted, notice.name)
        Notice.Kind.AddedToMix -> stringResource(R.string.notice_added_to_mix, notice.name)
        Notice.Kind.BadPicture -> stringResource(R.string.notice_bad_picture)
        Notice.Kind.Exported -> stringResource(R.string.notice_exported)
        Notice.Kind.ExportFailed -> stringResource(R.string.notice_export_failed)
        Notice.Kind.Imported -> stringResource(R.string.notice_imported)
        Notice.Kind.ImportFailed -> stringResource(R.string.notice_import_failed)
        Notice.Kind.Copied -> stringResource(R.string.notice_copied)
        Notice.Kind.ShareFailed -> stringResource(R.string.notice_share_failed)
        Notice.Kind.Offline -> stringResource(R.string.notice_offline, notice.name)
        Notice.Kind.Busy -> stringResource(R.string.notice_busy, notice.name)
        Notice.Kind.Server -> stringResource(R.string.notice_server, notice.name)
        Notice.Kind.NoTracks -> stringResource(R.string.notice_no_tracks, notice.name)
    }
    val label = stringResource(R.string.undo)
    LaunchedEffect(notice.id) {
        val undo = notice.undo
        if (undo != null) {
            val result = withTimeoutOrNull(8_000L) { snackbar.showSnackbar(text, label, duration = SnackbarDuration.Indefinite) }
            if (result == SnackbarResult.ActionPerformed) undo()
        } else {
            snackbar.showSnackbar(text)
        }
        model.noticeSeen(notice)
    }
}
