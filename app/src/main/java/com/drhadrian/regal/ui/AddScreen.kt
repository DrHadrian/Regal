package com.drhadrian.regal.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.drhadrian.regal.Album
import com.drhadrian.regal.Found
import com.drhadrian.regal.Kind
import com.drhadrian.regal.Page
import com.drhadrian.regal.Problem
import com.drhadrian.regal.R
import com.drhadrian.regal.RegalModel

/** Looks an album up and puts it on the shelf with one tap. */
@Composable
fun AddScreen(model: RegalModel) {
    val focus = remember { FocusRequester() }
    val keyboard = LocalFocusManager.current
    // The keyboard opens by itself only while there is nothing to look at yet.
    LaunchedEffect(Unit) { if (model.search.isEmpty()) focus.requestFocus() }
    Column(Modifier.fillMaxSize().imePadding()) {
        Top(model::back, stringResource(R.string.add_album))
        TextField(
            model.search, { model.searchFor(it) }, Modifier.fillMaxWidth().padding(horizontal = Side, vertical = 8.dp).focusRequester(focus),
            placeholder = { Text(stringResource(R.string.search_albums)) }, leadingIcon = { Glyph(R.drawable.ic_search) },
            trailingIcon = { if (model.search.isNotEmpty()) Act(R.drawable.ic_cross, stringResource(R.string.clear)) { model.searchFor("") } },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = { model.searchFor(model.search, 0); keyboard.clearFocus() }),
            singleLine = true, colors = fieldColors(),
        )
        Box(Modifier.fillMaxWidth().heightIn(min = 4.dp)) { if (model.searching) LinearProgressIndicator(Modifier.fillMaxWidth()) }
        val results = model.results
        val problem = model.problem
        when {
            problem != null -> Message(problemTitle(problem), body = problemBody(problem), action = stringResource(R.string.again)) { model.searchAgain() }
            results == null -> Column(Modifier.padding(horizontal = Side, vertical = 8.dp)) {
                Text(stringResource(R.string.search_hint), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                ByHand(model)
            }
            results.isEmpty() && model.searching -> Unit
            results.isEmpty() && !model.thorough -> Message(stringResource(R.string.search_none), body = stringResource(R.string.search_more_body), action = stringResource(R.string.search_more), onAction = model::searchMore)
            results.isEmpty() -> Message(stringResource(R.string.search_none), body = stringResource(R.string.search_none_body), action = stringResource(R.string.by_hand)) { model.open(Page.ByHand) }
            else -> LazyColumn(Modifier.fillMaxSize()) {
                items(results, key = { it.id }) { ResultRow(model, it) }
                item(key = "by hand") {
                    Column(Modifier.padding(horizontal = Side)) { if (model.thorough) ByHand(model) else More(model) }
                }
            }
        }
    }
}

@Composable
private fun More(model: RegalModel) {
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(R.string.not_in_list), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        TextButton(model::searchMore, enabled = !model.searching) { Text(stringResource(R.string.search_more)) }
    }
}

@Composable
private fun ByHand(model: RegalModel) {
    Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(R.string.not_in_list), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        TextButton({ model.open(Page.ByHand) }) { Text(stringResource(R.string.by_hand)) }
    }
}

@Composable
private fun ResultRow(model: RegalModel, found: Found) {
    val owned = model.owned(found)
    val adding = found.id in model.adding
    val label = stringResource(R.string.add_named, found.title)
    Column {
        Row(
            // An album that is there already opens instead.
            Modifier.fillMaxWidth().clickable(enabled = !adding, onClickLabel = if (owned != null) stringResource(R.string.open) else label, role = Role.Button) { if (owned != null) model.open(Page.OfAlbum(owned.id)) else model.add(found) }
                .heightIn(min = 72.dp).padding(horizontal = Side, vertical = 8.dp),
            Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
        ) {
            AsyncImage(found.thumbnail, null, Modifier.size(56.dp).clip(Corner.sleeve).background(MaterialTheme.colorScheme.surfaceContainerHighest), contentScale = ContentScale.Crop)
            Column(Modifier.weight(1f)) {
                Text(found.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(about(found), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            val busy = stringResource(R.string.adding)
            when {
                owned != null -> Text(stringResource(R.string.added), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                adding -> CircularProgressIndicator(Modifier.size(24.dp).semantics { contentDescription = busy }, strokeWidth = 2.dp)
                else -> Glyph(R.drawable.ic_plus)
            }
        }
        HorizontalDivider(Modifier.padding(horizontal = Side))
    }
}

/** Enough to tell two editions apart: the artist, what it is, and the year or the number of songs. */
@Composable
private fun about(found: Found): String {
    val kind = when (found.kind) {
        Kind.Album -> null
        Kind.EP -> stringResource(R.string.kind_ep)
        Kind.Single -> stringResource(R.string.kind_single)
    }
    val size = found.year?.toString() ?: if (found.songs > 0) pluralStringResource(R.plurals.songs, found.songs, found.songs) else null
    return listOfNotNull(found.artist, kind, size).joinToString(", ")
}

@Composable
private fun problemTitle(problem: Problem) = stringResource(
    when (problem) {
        Problem.Offline -> R.string.problem_offline
        Problem.Busy -> R.string.problem_busy
        Problem.Server, Problem.NoTracks -> R.string.problem_server
    },
)

@Composable
private fun problemBody(problem: Problem) = stringResource(
    when (problem) {
        Problem.Offline -> R.string.problem_offline_body
        Problem.Busy -> R.string.problem_busy_body
        Problem.Server, Problem.NoTracks -> R.string.problem_server_body
    },
)

/** An album written down by hand, or the details of one that is there. */
@Composable
fun DetailsScreen(model: RegalModel, album: Album?) {
    var title by rememberSaveable { mutableStateOf(album?.title.orEmpty()) }
    var artist by rememberSaveable { mutableStateOf(album?.artist.orEmpty()) }
    var year by rememberSaveable { mutableStateOf(album?.year?.toString().orEmpty()) }
    var genre by rememberSaveable { mutableStateOf(album?.genre.orEmpty()) }
    var songs by rememberSaveable { mutableStateOf("") }
    val words = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Next)
    Column(Modifier.fillMaxSize().imePadding()) {
        Top(model::back, stringResource(if (album == null) R.string.by_hand else R.string.edit_album))
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = Side, vertical = 8.dp), Arrangement.spacedBy(12.dp)) {
            TextField(title, { title = it.take(200) }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.field_title)) }, keyboardOptions = words, singleLine = true, colors = fieldColors())
            TextField(artist, { artist = it.take(200) }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.field_artist)) }, keyboardOptions = words, singleLine = true, colors = fieldColors())
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                TextField(
                    year, { text -> year = text.filter { it in '0'..'9' }.take(4) }, Modifier.weight(1f), label = { Text(stringResource(R.string.field_year)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next), singleLine = true, colors = fieldColors(),
                )
                TextField(genre, { genre = it.take(40) }, Modifier.weight(2f), label = { Text(stringResource(R.string.genre)) }, keyboardOptions = words, singleLine = true, colors = fieldColors())
            }
            if (album == null) TextField(songs, { songs = it.take(20_000) }, Modifier.fillMaxWidth(), label = { Text(stringResource(R.string.field_songs)) }, keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words), minLines = 6, colors = fieldColors())
        }
        Buttons {
            JoinedButton(stringResource(R.string.cancel), true) { model.back() }
            JoinedButton(stringResource(R.string.save), false, enabled = title.isNotBlank() && artist.isNotBlank()) {
                if (album == null) {
                    val id = model.addByHand(title, artist, year.toIntOrNull(), genre, songs)
                    model.back()
                    model.open(Page.OfAlbum(id))
                } else {
                    model.edit(album.id, title, artist, year.toIntOrNull(), genre)
                    model.back()
                }
            }
        }
    }
}
