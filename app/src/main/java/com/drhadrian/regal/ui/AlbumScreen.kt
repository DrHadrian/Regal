package com.drhadrian.regal.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.drhadrian.regal.Album
import com.drhadrian.regal.Page
import com.drhadrian.regal.R
import com.drhadrian.regal.RegalModel
import com.drhadrian.regal.clock

@Composable
fun AlbumScreen(model: RegalModel, album: Album, first: Int?) {
    val sides = album.sides
    var side by rememberSaveable(album.id) { mutableIntStateOf(sides.indexOf(album.tracks.getOrNull(first ?: 0)?.side).coerceAtLeast(0)) }
    var open by rememberSaveable(album.id) { mutableIntStateOf(first ?: -1) }
    val shown = album.tracks.indices.filter { sides.isEmpty() || album.tracks[it].side == sides.getOrNull(side) }

    fun next(from: Int) {
        val following = from + 1
        open = if (following > album.tracks.lastIndex) -1 else following
        if (open >= 0 && sides.isNotEmpty()) side = sides.indexOf(album.tracks[open].side).coerceAtLeast(0)
    }

    Column(Modifier.fillMaxSize()) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
            Top(model::back) { AlbumMenu(model, album) }
            Row(Modifier.fillMaxWidth().padding(start = Side, end = Side, top = 8.dp), Arrangement.spacedBy(16.dp), Alignment.Bottom) {
                Sleeve(album, Tall)
                Column(Modifier.weight(1f).padding(bottom = 12.dp)) {
                    Text(album.title, Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineMedium, maxLines = 3, overflow = TextOverflow.Ellipsis)
                    Text(album.artist, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
            Board()
            AlbumRating(model, album)
            val facts = buildList {
                album.year?.let { add(stringResource(R.string.released) to "$it") }
                if (album.seconds > 0) add(stringResource(R.string.length) to clock(album.seconds))
                album.genre?.let { add(stringResource(R.string.genre) to it) }
            }
            if (facts.isNotEmpty()) Figures(facts, Modifier.padding(horizontal = Side, vertical = 4.dp))
            if (sides.isNotEmpty()) Sides(album, sides, side) { side = it; open = -1 }
            shown.forEachIndexed { i, place -> TrackRow(model, album, place, place == open, i < shown.lastIndex && shown[i + 1] != open) { open = place } }
            AlbumNote(model, album)
        }
        Buttons {
            if (open >= 0) {
                JoinedButton(stringResource(R.string.done), true) { open = -1 }
                JoinedButton(stringResource(R.string.next_song), false) { next(open) }
            } else {
                JoinedButton(stringResource(R.string.recommend), true, icon = R.drawable.ic_share) { model.open(Page.RecommendAlbum(album.id)) }
                JoinedButton(stringResource(R.string.rate), false, icon = R.drawable.ic_disc, enabled = album.tracks.isNotEmpty()) { next(album.tracks.indexOfFirst { it.vinyls == 0 }.coerceAtLeast(0) - 1) }
            }
        }
    }
}

/** The rating leads the page. Tapping it opens the five vinyls, as with a song. */
@Composable
private fun AlbumRating(model: RegalModel, album: Album) {
    var open by rememberSaveable(album.id) { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().animateContentSize()) {
        Row(Modifier.fillMaxWidth().clickable(onClickLabel = stringResource(R.string.rate), role = Role.Button) { open = !open }.heightIn(min = 56.dp).padding(horizontal = Side), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            if (!open) Vinyls(album.vinyls, size = 24.dp)
            Column(Modifier.weight(1f), horizontalAlignment = if (open) Alignment.Start else Alignment.End) {
                Text(word(album.vinyls), style = MaterialTheme.typography.titleMedium)
                if (album.own == null && album.suggested != null) Text(stringResource(R.string.from_songs), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (open) RateVinyls(album.vinyls, Modifier.padding(start = Side - 4.dp, end = Side - 4.dp, bottom = 8.dp), MaterialTheme.colorScheme.background) { model.rateAlbum(album.id, it) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Sides(album: Album, sides: List<String>, chosen: Int, onChoose: (Int) -> Unit) {
    PrimaryTabRow(chosen.coerceIn(sides.indices)) {
        sides.forEachIndexed { i, side ->
            val seconds = album.tracks.filter { it.side == side }.sumOf { it.seconds }
            Tab(i == chosen, { onChoose(i) }, selectedContentColor = MaterialTheme.colorScheme.onSurface, unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant, text = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.side, side), style = MaterialTheme.typography.labelLarge, maxLines = 1)
                    if (seconds > 0 && sides.size < 3) Text(clock(seconds), style = MaterialTheme.typography.bodyMedium, maxLines = 1)
                }
            })
        }
    }
}

@Composable
private fun AlbumNote(model: RegalModel, album: Album) {
    var writing by rememberSaveable { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().clickable(onClickLabel = stringResource(R.string.write_note), role = Role.Button) { writing = true }.padding(horizontal = Side, vertical = 16.dp)) {
        Text(stringResource(R.string.my_note), style = MaterialTheme.typography.titleSmall)
        Text(album.note.ifEmpty { stringResource(R.string.note_empty) }, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    if (writing) NoteDialog(stringResource(R.string.my_note), album.note, { writing = false }) { model.note(album.id, it) }
}

@Composable
private fun AlbumMenu(model: RegalModel, album: Album) {
    var open by rememberSaveable { mutableStateOf(false) }
    val resolver = LocalContext.current.applicationContext.contentResolver
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) model.changeCover(album.id) { resolver.openInputStream(uri)?.use { it.readBytes() } }
    }
    Box {
        Act(R.drawable.ic_more, stringResource(R.string.more)) { open = true }
        DropdownMenu(open, { open = false }) {
            DropdownMenuItem({ Text(stringResource(R.string.change_cover)) }, { open = false; pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) })
            DropdownMenuItem({ Text(stringResource(R.string.edit_album)) }, { open = false; model.open(Page.Edit(album.id)) })
            DropdownMenuItem({ Text(stringResource(R.string.delete_album), color = MaterialTheme.colorScheme.error) }, { open = false; model.delete(album) })
        }
    }
}
