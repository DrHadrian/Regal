package com.drhadrian.regal.ui

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.drhadrian.regal.Album
import com.drhadrian.regal.R
import com.drhadrian.regal.RegalModel
import com.drhadrian.regal.Song
import com.drhadrian.regal.clock
import kotlinx.coroutines.delay

/** A song with its vinyls. Opened, it is rated right where it stands; this is the only way songs are rated in the app. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TrackRow(model: RegalModel, album: Album, place: Int, open: Boolean, line: Boolean, onOpen: () -> Unit) {
    val track = album.tracks[place]
    var writing by remember { mutableStateOf(false) }
    var mixing by remember { mutableStateOf(false) }
    val quiet = MaterialTheme.colorScheme.onSurfaceVariant
    val view = remember { BringIntoViewRequester() }
    LaunchedEffect(open) {
        if (!open) return@LaunchedEffect
        // Once it has grown, so the vinyls are never below the edge.
        delay(350)
        view.bringIntoView()
    }
    Column(Modifier.fillMaxWidth().bringIntoViewRequester(view).animateContentSize()) {
        if (open) {
            // Eight wider at each side, so everything inside lines up with the other songs.
            Column(Modifier.padding(horizontal = Side - 8.dp, vertical = 4.dp).clip(Corner.card).background(MaterialTheme.colorScheme.surfaceContainer).padding(start = 8.dp, end = 8.dp, top = 8.dp, bottom = 12.dp)) {
                Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                    Number(track.number)
                    Column(Modifier.weight(1f)) {
                        Text(track.title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(word(track.vinyls), style = MaterialTheme.typography.labelLarge, color = if (track.vinyls > 0) MaterialTheme.colorScheme.primary else quiet)
                    }
                    Row {
                        Act(R.drawable.ic_mix, stringResource(R.string.add_to_mix), 20.dp) { mixing = true }
                        Act(R.drawable.ic_edit, stringResource(R.string.write_note), 20.dp) { writing = true }
                    }
                }
                RateVinyls(track.vinyls, Modifier.padding(top = 4.dp)) { model.rate(album.id, place, it) }
                if (track.note.isNotEmpty()) Text(track.note, Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodyMedium, color = quiet)
            }
        } else {
            Row(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onOpen).heightIn(min = 56.dp).padding(horizontal = Side, vertical = 6.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                Number(track.number)
                Column(Modifier.weight(1f)) {
                    Text(track.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (track.seconds > 0) Text(clock(track.seconds), style = MaterialTheme.typography.bodyMedium, color = quiet)
                }
                Vinyls(track.vinyls)
            }
            if (line) HorizontalDivider(Modifier.padding(horizontal = Side))
        }
    }
    if (writing) NoteDialog(track.title, track.note, { writing = false }) { model.note(album.id, place, it) }
    if (mixing) MixSheet(model, Song(album.id, place)) { mixing = false }
}

@Composable
private fun Number(number: String) = Text(number, Modifier.widthIn(min = 20.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.outline, maxLines = 1)

/** Which mix a song goes into. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MixSheet(model: RegalModel, song: Song, onDismiss: () -> Unit) {
    ModalBottomSheet(onDismiss, containerColor = MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.padding(bottom = 16.dp)) {
            Text(stringResource(R.string.add_to_mix), Modifier.padding(horizontal = Side, vertical = 8.dp), style = MaterialTheme.typography.titleLarge)
            model.mixes.forEach { mix ->
                val tunes = model.tunes(mix)
                Row(Modifier.fillMaxWidth().clickable(role = Role.Button) { model.addToMix(mix, song); onDismiss() }.padding(horizontal = Side, vertical = 8.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                    MixSleeve(mix.name, tunes, 48.dp)
                    Column(Modifier.weight(1f)) {
                        Text(mix.name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(pluralStringResource(R.plurals.songs, tunes.size, tunes.size), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            Row(Modifier.fillMaxWidth().clickable(role = Role.Button) { model.newMix(song); onDismiss() }.heightIn(min = 64.dp).padding(horizontal = Side), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                Column(Modifier.widthIn(min = 48.dp), horizontalAlignment = Alignment.CenterHorizontally) { Glyph(R.drawable.ic_plus) }
                Text(stringResource(R.string.new_mix), style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}
