package com.drhadrian.regal.ui

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.drhadrian.regal.Album
import com.drhadrian.regal.ByArtist
import com.drhadrian.regal.MOST
import com.drhadrian.regal.Page
import com.drhadrian.regal.R
import com.drhadrian.regal.RegalModel
import com.drhadrian.regal.Shelf

@Composable
fun AlbumsScreen(model: RegalModel) {
    val all = model.library.albums
    Column(Modifier.fillMaxSize()) {
        Count(all.size, pluralStringResource(R.plurals.albums, all.size)) {
            if (all.isNotEmpty()) {
                if (model.grid) Act(R.drawable.ic_shelf, stringResource(R.string.show_shelf)) { model.grid = false }
                else Act(R.drawable.ic_grid, stringResource(R.string.show_grid)) { model.grid = true }
            }
            Act(R.drawable.ic_plus, stringResource(R.string.add_album)) { model.open(Page.Add) }
        }
        if (all.isEmpty()) {
            FirstShelf(model)
            return@Column
        }
        val genres = model.library.genres
        val genre = model.genre?.takeIf { it in genres }
        if (genres.size > 1) {
            Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = Side), Arrangement.spacedBy(8.dp)) {
                FilterChip(genre == null, { model.genre = null }, { Text(stringResource(R.string.all)) })
                genres.forEach { FilterChip(it == genre, { model.genre = it }, { Text(it) }) }
            }
        }
        val shown = if (genre == null) all else all.filter { it.genre == genre }
        if (model.grid) Grid(model, shown) else Shelves(model, shown)
    }
}

@Composable
private fun shelfName(shelf: Shelf): String = stringResource(
    when (shelf) {
        Shelf.Love -> R.string.shelf_love
        Shelf.Like -> R.string.shelf_like
        Shelf.NotForMe -> R.string.shelf_not_for_me
        Shelf.NotRated -> R.string.shelf_not_rated
    },
)

@Composable
private fun Shelves(model: RegalModel, albums: List<Album>) {
    val shelves = Shelf.entries.map { shelf -> shelf to albums.filter { it.vinyls in shelf.vinyls }.sortedWith(ByArtist) }.filter { it.second.isNotEmpty() }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = 8.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items(shelves, key = { it.first }) { (shelf, standing) ->
            val turned = model.turned(shelf, standing)
            Column {
                Row(Modifier.fillMaxWidth().heightIn(min = 32.dp).padding(horizontal = Side), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                    Heading(shelfName(shelf))
                    Text("${standing.size}", style = MaterialTheme.typography.bodyLarge)
                    val front = standing.find { it.id == turned }
                    // The name of the turned cover, to read without turning the head.
                    Text(front?.title.orEmpty(), Modifier.weight(1f).padding(start = 16.dp), style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.End)
                    if (front != null && front.vinyls > 0) Vinyls(front.vinyls, size = 12.dp, gap = 2.dp)
                }
                AlbumShelf(standing, turned, { model.turn(shelf, it.id) }, { model.open(Page.OfAlbum(it.id)) })
            }
        }
    }
}

/** Everything at a glance, by rating. */
@Composable
private fun Grid(model: RegalModel, albums: List<Album>) {
    val groups = (MOST downTo 0).map { n -> n to albums.filter { it.vinyls == n }.sortedWith(ByArtist) }.filter { it.second.isNotEmpty() }
    LazyVerticalGrid(
        GridCells.Adaptive(100.dp), Modifier.fillMaxSize(), contentPadding = PaddingValues(start = Side, end = Side, top = 8.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        groups.forEach { (vinyls, group) ->
            item(key = "group$vinyls", span = { GridItemSpan(maxLineSpan) }) {
                Row(Modifier.fillMaxWidth().heightIn(min = 32.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                    if (vinyls > 0) Vinyls(vinyls)
                    Heading(groupName(vinyls), Modifier.weight(1f))
                    Text("${group.size}", style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            items(group, key = { it.id }) { album ->
                Column(Modifier.clickable(role = Role.Button) { model.open(Page.OfAlbum(album.id)) }.semantics(mergeDescendants = true) {}) {
                    BoxWithConstraints { Sleeve(album, maxWidth) }
                    Text(album.title, Modifier.padding(top = 4.dp), style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
private fun groupName(vinyls: Int): String = stringResource(
    when (vinyls) {
        MOST -> R.string.group_5
        4 -> R.string.group_4
        3 -> R.string.group_3
        2 -> R.string.group_2
        1 -> R.string.group_1
        else -> R.string.shelf_not_rated
    },
)

/** The empty shelves say what they are for. */
@Composable
private fun FirstShelf(model: RegalModel) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(vertical = 8.dp), Arrangement.spacedBy(8.dp)) {
        listOf(R.string.shelf_love to R.string.love_empty, R.string.shelf_like to R.string.like_empty).forEach { (name, text) ->
            Column {
                Box(Modifier.heightIn(min = 32.dp).padding(horizontal = Side), Alignment.CenterStart) { Heading(stringResource(name)) }
                Box(Modifier.fillMaxWidth().height(Tall).padding(start = Side, end = Side, bottom = 12.dp), Alignment.BottomStart) {
                    Text(stringResource(text), Modifier.widthIn(max = 280.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Board()
            }
        }
        Column {
            Box(Modifier.heightIn(min = 32.dp).padding(horizontal = Side), Alignment.CenterStart) { Heading(stringResource(R.string.shelf_not_rated)) }
            Column(
                Modifier.padding(start = Side).size(Tall).border(1.dp, MaterialTheme.colorScheme.outline, Corner.sleeve).clickable(role = Role.Button) { model.open(Page.Add) }.padding(16.dp),
                Arrangement.SpaceBetween,
            ) {
                Glyph(R.drawable.ic_plus)
                Text(stringResource(R.string.add_first), style = MaterialTheme.typography.titleMedium)
            }
            Board()
        }
    }
}
