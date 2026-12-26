package com.drhadrian.regal.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.drhadrian.regal.Page
import com.drhadrian.regal.R
import com.drhadrian.regal.RegalModel
import com.drhadrian.regal.Tab

/** What still waits for vinyls: the shelf with one sleeve turned out, and its songs below. */
@Composable
fun RateScreen(model: RegalModel) {
    val queue = model.queue
    // An album that was added or brought back while this tab was empty.
    LaunchedEffect(queue.size) { if (model.rating == null) model.startRating() }
    val album = queue.find { it.id == model.rating }
    if (album == null) {
        if (model.library.albums.isEmpty()) Message(stringResource(R.string.rate_nothing), body = stringResource(R.string.rate_nothing_body), action = stringResource(R.string.add_album)) { model.open(Page.Add) }
        else Message(stringResource(R.string.rate_done), body = stringResource(R.string.rate_done_body), action = stringResource(R.string.to_shelf)) { model.choose(Tab.Albums) }
        return
    }
    val list = rememberLazyListState()
    LaunchedEffect(album.id, model.ratingTrack) { list.animateScrollToItem(if (model.ratingTrack < 2) 0 else model.ratingTrack) }
    Column(Modifier.fillMaxSize()) {
        Count(queue.size, pluralStringResource(R.plurals.albums_to_rate, queue.size))
        AlbumShelf(queue, album.id, { model.rate(it.id) }, { model.open(Page.OfAlbum(it.id)) }, Modifier.padding(top = 8.dp))
        LazyColumn(Modifier.weight(1f).fillMaxWidth(), list) {
            item(key = "head") {
                Column(Modifier.padding(start = Side, end = Side, top = 12.dp, bottom = 4.dp)) {
                    Text(album.title, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(
                        if (album.tracks.isEmpty()) album.artist else stringResource(R.string.song_of, album.artist, model.ratingTrack + 1, album.tracks.size),
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            // An album entered without its songs is rated as a whole.
            if (album.tracks.isEmpty()) item { RateVinyls(album.vinyls, Modifier.padding(horizontal = Side - 4.dp, vertical = 8.dp), MaterialTheme.colorScheme.background) { model.rateAlbum(album.id, it) } }
            itemsIndexed(album.tracks) { i, _ -> TrackRow(model, album, i, i == model.ratingTrack, i < album.tracks.lastIndex && i + 1 != model.ratingTrack) { model.rateTrack(i) } }
        }
        Buttons {
            JoinedButton(stringResource(R.string.later), true) { model.later() }
            JoinedButton(stringResource(if (album.tracks.drop(model.ratingTrack + 1).any { it.vinyls == 0 }) R.string.next_song else R.string.next_album), false) { model.nextToRate() }
        }
    }
}
