package com.drhadrian.regal.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.runtime.toMutableStateList
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.drhadrian.regal.MOST
import com.drhadrian.regal.Mix
import com.drhadrian.regal.Page
import com.drhadrian.regal.R
import com.drhadrian.regal.RegalModel
import com.drhadrian.regal.Song
import com.drhadrian.regal.Tune
import kotlin.math.roundToInt

@Composable
fun songsText(tunes: List<Tune>): String {
    val songs = pluralStringResource(R.plurals.songs, tunes.size, tunes.size)
    val seconds = tunes.sumOf { it.track.seconds }
    return if (seconds == 0) songs else stringResource(R.string.songs_minutes, songs, (seconds / 60.0).roundToInt().coerceAtLeast(1))
}

/** A finished mix. */
@Composable
fun MixScreen(model: RegalModel, mix: Mix) {
    val tunes = model.tunes(mix)
    var writing by rememberSaveable { mutableStateOf(false) }
    var menu by rememberSaveable { mutableStateOf(false) }
    Column(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.weight(1f)) {
            item {
                Top(model::back) {
                    Box {
                        Act(R.drawable.ic_more, stringResource(R.string.more)) { menu = true }
                        DropdownMenu(menu, { menu = false }) {
                            DropdownMenuItem({ Text(stringResource(R.string.delete_mix), color = MaterialTheme.colorScheme.error) }, { menu = false; model.deleteMix(mix) })
                        }
                    }
                }
                Row(Modifier.fillMaxWidth().padding(start = Side, end = Side, top = 8.dp), Arrangement.spacedBy(16.dp), Alignment.Bottom) {
                    MixSleeve(mix.name, tunes, Tall)
                    Column(Modifier.weight(1f).padding(bottom = 12.dp)) {
                        Text(mix.name, Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineMedium, maxLines = 3, overflow = TextOverflow.Ellipsis)
                        Text(songsText(tunes), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Board()
                Text(
                    mix.line.ifEmpty { stringResource(R.string.line_empty) },
                    Modifier.fillMaxWidth().clickable(onClickLabel = stringResource(R.string.write_note), role = Role.Button) { writing = true }.padding(horizontal = Side, vertical = 16.dp),
                    style = MaterialTheme.typography.bodyLarge, color = if (mix.line.isEmpty()) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                )
            }
            itemsIndexed(tunes) { i, tune -> TuneRow(tune, i < tunes.lastIndex, { model.open(Page.OfAlbum(tune.album.id, tune.song.track)) }) { Length(tune) } }
        }
        Buttons {
            JoinedButton(stringResource(R.string.change), true, icon = R.drawable.ic_edit) { model.open(Page.EditMix(mix.id)) }
            JoinedButton(stringResource(R.string.recommend), false, icon = R.drawable.ic_share, enabled = tunes.isNotEmpty()) { model.open(Page.RecommendMix(mix.id)) }
        }
    }
    if (writing) NoteDialog(mix.name, mix.line, { writing = false }) { model.mixLine(mix.id, it) }
}

/** So that turning the phone does not empty a mix that is being put together. */
private val SongsSaver: Saver<SnapshotStateList<Song>, Any> = listSaver(
    save = { songs -> songs.map { "${it.track}/${it.album}" } },
    restore = { kept -> kept.map { Song(it.substringAfter('/'), it.substringBefore('/').toInt()) }.toMutableStateList() },
)

/** Tap songs and the sleeve grows with every one. */
@Composable
fun EditMixScreen(model: RegalModel, mix: Mix?) {
    val start = remember { mix?.songs ?: listOfNotNull(model.mixStart) }
    val chosen = rememberSaveable(saver = SongsSaver) { start.toMutableStateList() }
    var name by rememberSaveable { mutableStateOf(mix?.name.orEmpty()) }
    var everything by rememberSaveable { mutableStateOf(false) }
    var search by rememberSaveable { mutableStateOf("") }
    val library = model.library
    val tunes = chosen.mapNotNull(library::tune)
    val fallback = stringResource(R.string.mix_fallback)
    val keyboard = LocalFocusManager.current

    // The favourites, and whatever is already in the mix.
    val offered = if (!everything) library.tunes.filter { it.track.vinyls == MOST || it.song in start }
    else library.tunes.filter { tune -> search.isBlank() || listOf(tune.track.title, tune.album.title, tune.album.artist).any { it.contains(search.trim(), ignoreCase = true) } }

    Column(Modifier.fillMaxSize().imePadding()) {
        Top(model::back, stringResource(if (mix == null) R.string.new_mix else R.string.change_mix))
        Row(Modifier.fillMaxWidth().padding(start = Side, end = Side, top = 8.dp), Arrangement.spacedBy(16.dp), Alignment.Bottom) {
            MixSleeve(name.ifBlank { fallback }, tunes, Tall)
            Column(Modifier.weight(1f).padding(bottom = 12.dp), Arrangement.spacedBy(8.dp)) {
                TextField(name, { name = it.take(60) }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.name)) }, singleLine = true, colors = fieldColors())
                Text(if (tunes.isEmpty()) stringResource(R.string.mix_start) else songsText(tunes), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Board()
        if (everything) TextField(search, { search = it }, Modifier.fillMaxWidth().padding(start = Side, end = Side, top = 12.dp), placeholder = { Text(stringResource(R.string.search_songs)) }, leadingIcon = { Glyph(R.drawable.ic_search) }, singleLine = true, colors = fieldColors())
        else Heading(stringResource(R.string.your_favourites), Modifier.padding(start = Side, end = Side, top = 16.dp, bottom = 4.dp))
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = 8.dp)) {
            if (offered.isEmpty()) {
                item { Text(stringResource(if (everything) R.string.nothing_found else R.string.tunes_empty_body), Modifier.padding(Side), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
            itemsIndexed(offered, key = { _, it -> "${it.song.album}/${it.song.track}" }) { i, tune ->
                val place = chosen.indexOf(tune.song)
                TuneRow(tune, i < offered.lastIndex, { keyboard.clearFocus(); if (place >= 0) chosen.remove(tune.song) else chosen.add(tune.song) }, Modifier.semantics { selected = place >= 0 }) { Place(place) }
            }
        }
        Buttons {
            JoinedButton(stringResource(if (everything) R.string.only_favourites else R.string.more_songs), true, icon = if (everything) null else R.drawable.ic_search) { everything = !everything }
            JoinedButton(stringResource(R.string.save_mix), false, enabled = chosen.isNotEmpty()) {
                val id = model.saveMix(mix?.id, name.ifBlank { fallback }, mix?.line.orEmpty(), chosen.toList())
                model.back()
                if (mix == null) model.open(Page.OfMix(id))
            }
        }
    }
}

/** The place of a song in the mix, or a plus. */
@Composable
private fun Place(place: Int) {
    val colors = MaterialTheme.colorScheme
    if (place >= 0) Box(Modifier.size(32.dp).background(colors.primary, CircleShape), Alignment.Center) { Text("${place + 1}", style = MaterialTheme.typography.titleMedium, color = colors.onPrimary) }
    else Box(Modifier.size(32.dp).border(1.dp, colors.outline, CircleShape), Alignment.Center) { Glyph(R.drawable.ic_plus, 16.dp) }
}
