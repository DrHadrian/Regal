package com.drhadrian.regal.ui

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.drhadrian.regal.Page
import com.drhadrian.regal.R
import com.drhadrian.regal.RegalModel
import com.drhadrian.regal.Tune
import com.drhadrian.regal.clock

/** The mixes on their shelf, and every song with five vinyls. */
@Composable
fun TunesScreen(model: RegalModel) {
    val tunes = model.library.favourites
    val mixes = model.mixes
    var turned by rememberSaveable { mutableStateOf<String?>(null) }
    Column(Modifier.fillMaxSize()) {
        Count(tunes.size, pluralStringResource(R.plurals.favourites, tunes.size))
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = 8.dp, bottom = 16.dp)) {
            item(key = "mixes") {
                Row(Modifier.heightIn(min = 32.dp).padding(horizontal = Side), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                    Heading(stringResource(R.string.mixes))
                    if (mixes.isNotEmpty()) Text("${mixes.size}", style = MaterialTheme.typography.bodyLarge)
                }
                MixShelf(mixes.map { it to model.tunes(it) }, turned?.takeIf { id -> mixes.any { it.id == id } } ?: mixes.firstOrNull()?.id, { turned = it.id }, { model.open(Page.OfMix(it.id)) }) {
                    item(key = "new") {
                        Box(Modifier.padding(start = if (mixes.isEmpty()) 0.dp else 8.dp)) {
                            Column(
                                Modifier.width(if (mixes.isEmpty()) Tall else 72.dp).height(Tall).border(1.dp, MaterialTheme.colorScheme.outline, Corner.sleeve).clickable(role = Role.Button) { model.open(Page.EditMix(null)) }.padding(12.dp),
                                Arrangement.SpaceBetween,
                            ) {
                                Glyph(R.drawable.ic_plus)
                                Text(stringResource(R.string.new_mix), style = MaterialTheme.typography.titleMedium)
                            }
                        }
                    }
                }
            }
            if (tunes.isEmpty()) {
                item(key = "none") {
                    Column(Modifier.fillMaxWidth().padding(horizontal = Side, vertical = 24.dp), Arrangement.spacedBy(4.dp)) {
                        Heading(stringResource(R.string.tunes_empty))
                        Text(stringResource(R.string.tunes_empty_body), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            } else {
                item(key = "gap") { Box(Modifier.height(12.dp)) }
            }
            itemsIndexed(tunes, key = { _, it -> "${it.song.album}/${it.song.track}" }) { i, tune ->
                TuneRow(tune, i < tunes.lastIndex, { model.open(Page.OfAlbum(tune.album.id, tune.song.track)) }) { Length(tune) }
            }
        }
    }
}

@Composable
fun Length(tune: Tune) {
    if (tune.track.seconds > 0) Text(clock(tune.track.seconds), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** A song with the cover of its album. */
@Composable
fun TuneRow(tune: Tune, line: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, end: @Composable RowScope.() -> Unit) {
    Column(modifier) {
        Row(Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).heightIn(min = 64.dp).padding(horizontal = Side, vertical = 8.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Sleeve(tune.album, 48.dp)
            Column(Modifier.weight(1f)) {
                Text(tune.track.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(tune.album.artist, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            end()
        }
        if (line) HorizontalDivider(Modifier.padding(horizontal = Side))
    }
}
