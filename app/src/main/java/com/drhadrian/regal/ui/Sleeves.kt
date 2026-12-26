package com.drhadrian.regal.ui

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.drhadrian.regal.Album
import com.drhadrian.regal.Mix
import com.drhadrian.regal.R
import com.drhadrian.regal.Tune
import com.drhadrian.regal.spine
import com.drhadrian.regal.spineWidth
import com.drhadrian.regal.stripe
import java.io.File

/** How tall a sleeve stands. */
val Tall = 152.dp

/** The folder with the covers. */
val LocalCovers = staticCompositionLocalOf<File?> { null }

@Composable
private fun Dp.print(): TextUnit = with(LocalDensity.current) { toSp() }

/** Turned by a quarter, reading from top to bottom as on a real spine. */
private fun Modifier.sideways() = layout { measurable, constraints ->
    val text = measurable.measure(Constraints(maxWidth = constraints.maxHeight, maxHeight = constraints.maxWidth))
    layout(text.height, text.width) {
        text.placeWithLayer(text.height, 0) {
            transformOrigin = TransformOrigin(0f, 0f)
            rotationZ = 90f
        }
    }
}

/** A cover. An album without one gets a plain sleeve with its name. */
@Composable
fun Sleeve(album: Album, size: Dp, modifier: Modifier = Modifier) {
    val colors = remember(album.color) { spine(album.color) }
    val label = stringResource(R.string.by, album.title, album.artist)
    Box(modifier.size(size).clip(Corner.sleeve).background(Color(colors.ground)).clearAndSetSemantics { contentDescription = label }) {
        val folder = LocalCovers.current
        if (album.cover != null && folder != null) {
            AsyncImage(File(folder, album.cover), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        } else {
            Column(Modifier.fillMaxSize().padding(size / 13), Arrangement.SpaceBetween) {
                Text(album.title, color = Color(colors.ink), style = Printed.sleeve, fontSize = (size / 7).print(), lineHeight = (size / 6.4f).print(), maxLines = 3, overflow = TextOverflow.Ellipsis)
                Text(album.artist, color = Color(colors.ink), style = Printed.sleeve, fontWeight = FontWeight.Medium, fontSize = (size / 11).print(), lineHeight = (size / 9).print(), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** A little light at the left and shade at the right, so a spine looks round. */
@Composable
private fun Edge() = Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(0f to EdgeLight, 0.12f to Color.Transparent, 0.78f to Color.Transparent, 1f to EdgeShade)))

@Composable
private fun AlbumSpine(album: Album, onClick: () -> Unit) {
    val colors = remember(album.color) { spine(album.color) }
    val ink = Color(colors.ink)
    val label = "${stringResource(R.string.by, album.title, album.artist)}, ${vinylsText(album.vinyls)}"
    Box(
        Modifier.width(spineWidth(album.seconds).dp).height(Tall).clip(Corner.sleeve).background(Color(colors.ground))
            .clickable(onClickLabel = stringResource(R.string.turn), role = Role.Button, onClick = onClick).clearAndSetSemantics { contentDescription = label },
    ) {
        Box(Modifier.fillMaxSize().padding(top = 12.dp, bottom = if (album.vinyls > 0) 24.dp else 12.dp), Alignment.TopCenter) {
            Column(Modifier.sideways()) {
                Text(album.title, color = ink, style = Printed.sleeve, fontSize = 16.dp.print(), lineHeight = 16.dp.print(), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(album.artist, color = ink, style = Printed.sleeve, fontWeight = FontWeight.Medium, fontSize = 14.dp.print(), lineHeight = 16.dp.print(), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Row(Modifier.align(Alignment.BottomCenter).padding(bottom = 12.dp), Arrangement.spacedBy(2.dp)) {
            repeat(album.vinyls) { Box(Modifier.size(4.dp).background(ink, CircleShape)) }
        }
        Edge()
    }
}

/** An album on the shelf: its spine, or its cover once it is turned to the front. */
@Composable
private fun Standing(album: Album, turned: Boolean, onTurn: () -> Unit, onOpen: () -> Unit) {
    val width by animateDpAsState(if (turned) Tall else spineWidth(album.seconds).dp, label = "turn")
    Box(Modifier.width(width).height(Tall).clip(Corner.sleeve)) {
        Crossfade(turned, label = "side") { front ->
            if (front) Sleeve(album, Tall, Modifier.clickable(onClickLabel = stringResource(R.string.open), role = Role.Button, onClick = onOpen)) else AlbumSpine(album, onTurn)
        }
    }
}

/** Albums on a board. Tapping a spine turns the cover to the front, tapping the cover opens the album. */
@Composable
fun AlbumShelf(albums: List<Album>, turned: String?, onTurn: (Album) -> Unit, onOpen: (Album) -> Unit, modifier: Modifier = Modifier) {
    val state = rememberLazyListState()
    val place = albums.indexOfFirst { it.id == turned }
    val tall = with(LocalDensity.current) { (Tall + Side).roundToPx() }
    // The cover that was turned out is never half behind the edge.
    LaunchedEffect(turned) {
        if (place < 0) return@LaunchedEffect
        val shown = state.layoutInfo.visibleItemsInfo.find { it.index == place }
        if (shown == null) {
            state.scrollToItem(place)
        } else {
            val over = shown.offset + tall - state.layoutInfo.viewportEndOffset
            if (over > 0) state.animateScrollBy(over.toFloat()) else if (shown.offset < 0) state.animateScrollBy(shown.offset.toFloat())
        }
    }
    Column(modifier) {
        LazyRow(Modifier.fillMaxWidth().height(Tall), state, PaddingValues(horizontal = Side)) {
            items(albums, key = { it.id }) { album -> Standing(album, album.id == turned, { onTurn(album) }, { onOpen(album) }) }
        }
        Board()
    }
}

/** The sleeve of a mix draws itself: one stripe for each song, in its album's colour, as wide as the song is long. */
@Composable
fun MixSleeve(name: String, tunes: List<Tune>, size: Dp, modifier: Modifier = Modifier) {
    val label = stringResource(R.string.mix_named, name)
    Column(modifier.size(size).clip(Corner.sleeve).background(MixPaper).clearAndSetSemantics { contentDescription = label }) {
        Box(Modifier.fillMaxWidth().height(size * 0.24f).padding(horizontal = size * 0.08f), Alignment.CenterStart) {
            Text(name, color = MixInk, style = Printed.sleeve, fontSize = (size / 7).print(), lineHeight = (size / 6).print(), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Column(Modifier.fillMaxWidth().weight(1f), Arrangement.spacedBy(2.dp)) {
            tunes.forEach { Box(Modifier.fillMaxWidth().weight(length(it).toFloat()).background(Color(stripe(it.album.color, MixPaper.toArgb())))) }
        }
    }
}

/** Songs without a known length count as an ordinary one. */
private fun length(tune: Tune): Int = if (tune.track.seconds > 0) tune.track.seconds.coerceIn(60, 1_200) else 210

@Composable
private fun MixSpine(name: String, tunes: List<Tune>, modifier: Modifier, onClick: () -> Unit) {
    val label = stringResource(R.string.mix_named, name)
    Box(
        modifier.width(40.dp).height(Tall).clip(Corner.sleeve).background(MixPaper)
            .clickable(onClickLabel = stringResource(R.string.turn), role = Role.Button, onClick = onClick).clearAndSetSemantics { contentDescription = label },
    ) {
        val stripes = tunes.take(6)
        Box(Modifier.fillMaxSize().padding(top = 12.dp, bottom = 16.dp + 6.dp * stripes.size), Alignment.TopCenter) {
            Text(name, Modifier.sideways(), color = MixInk, style = Printed.sleeve, fontSize = 16.dp.print(), lineHeight = 16.dp.print(), maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Column(Modifier.align(Alignment.BottomCenter).padding(bottom = 12.dp), Arrangement.spacedBy(2.dp)) {
            stripes.forEach { Box(Modifier.fillMaxWidth().height(4.dp).background(Color(stripe(it.album.color, MixPaper.toArgb())))) }
        }
        Edge()
    }
}

/** The mixes on a board; the last one leans against the others. */
@Composable
fun MixShelf(mixes: List<Pair<Mix, List<Tune>>>, turned: String?, onTurn: (Mix) -> Unit, onOpen: (Mix) -> Unit, modifier: Modifier = Modifier, end: LazyListScope.() -> Unit) {
    Column(modifier) {
        LazyRow(Modifier.fillMaxWidth().height(Tall), contentPadding = PaddingValues(horizontal = Side)) {
            items(mixes, key = { it.first.id }) { (mix, tunes) ->
                val front = mix.id == turned
                val width by animateDpAsState(if (front) Tall else 40.dp, label = "turn")
                val leans = !front && mixes.size > 1 && mix.id == mixes.last().first.id
                Box(Modifier.padding(end = if (leans) 16.dp else 0.dp).width(width).height(Tall)) {
                    Crossfade(front, label = "side") {
                        if (it) MixSleeve(mix.name, tunes, Tall, Modifier.clickable(onClickLabel = stringResource(R.string.open), role = Role.Button) { onOpen(mix) })
                        else MixSpine(mix.name, tunes, if (leans) Modifier.leaning() else Modifier) { onTurn(mix) }
                    }
                }
            }
            end()
        }
        Board()
    }
}

private fun Modifier.leaning() = layout { measurable, constraints ->
    val spine = measurable.measure(constraints)
    layout(spine.width, spine.height) {
        spine.placeWithLayer(0, 0) {
            transformOrigin = TransformOrigin(0f, 0f)
            rotationZ = -5f
        }
    }
}
