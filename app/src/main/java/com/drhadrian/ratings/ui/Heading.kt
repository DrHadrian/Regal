package com.drhadrian.ratings.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.drhadrian.ratings.R
import kotlin.math.roundToInt
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Whether someone is reading on, so that what isn't needed for that makes room: the add button and the second row of a heading. */
val LocalReading = compositionLocalOf { false }

/** The heading is small after this much scrolling. */
private val SMALL_AFTER = 48.dp

/** Where a page comes to rest when it is let go while the heading is changing: a little further, so no line stays half covered. */
private val REST = 56.dp

/** How much lower the small heading is, and how far its title and its second row go up. */
private val LOWER = 20.dp
private val TITLE_UP = 14.dp
private val ROW_AWAY = 16.dp

/** The title goes from 36 to 28. */
private const val TITLE_LESS = 8f / 36f

/** The height of a heading with nothing but a title. */
private val TITLE_ONLY = 92.dp

/** How far down a page is, in pixels. Far away from the top it is only known to be a lot. */
private fun ScrollableState.down(): Int = when (this) {
    is ScrollState -> value
    is LazyListState -> layoutInfo.visibleItemsInfo.let { items -> if (items.isEmpty()) before(firstVisibleItemIndex, firstVisibleItemScrollOffset) else items.first().let { if (it.index == 0) -it.offset else FAR } }
    is LazyGridState -> layoutInfo.visibleItemsInfo.let { items -> if (items.isEmpty()) before(firstVisibleItemIndex, firstVisibleItemScrollOffset) else items.first().let { if (it.index == 0) -it.offset.y else FAR } }
    else -> 0
}

private const val FAR = 100_000

/** A list that comes back knows its place before it is laid out. */
private fun before(item: Int, offset: Int) = if (item == 0) offset else FAR

/**
 * The top of a main page. At the very top of the page nothing of it can be seen but its title; scrolling brings the glass in and makes it smaller.
 * @param page what scrolls behind it, or null if there is nothing to scroll.
 * @param below a second row. It leaves while reading on and comes back when scrolling up.
 */
@Composable
fun BoxScope.Header(behind: Behind, height: Dp, page: ScrollableState?, title: @Composable () -> Unit, action: @Composable () -> Unit = {}, onBack: (() -> Unit)? = null, below: (@Composable BoxScope.() -> Unit)? = null) {
    val top = LocalEdge.current.top
    val density = LocalDensity.current
    val until = with(density) { SMALL_AFTER.toPx() }
    val rest = with(density) { REST.toPx() }
    val small = { of: ScrollableState? -> if (of == null) 0f else (of.down() / until).coerceIn(0f, 1f) }
    // Another list on the same page has its own place, so the heading goes there by itself. Under the finger it follows exactly.
    var last by remember { mutableStateOf(page) }
    val gap = remember { Animatable(0f) }
    LaunchedEffect(page) {
        if (last !== page) {
            val from = small(last) + gap.value - small(page)
            gap.snapTo(from)
            last = page
            gap.animateTo(0f, Motion.move())
        }
    }
    val now = { (small(last) + gap.value).coerceIn(0f, 1f) }
    LaunchedEffect(page) {
        if (page == null) return@LaunchedEffect
        var wait: Job? = null
        snapshotFlow { page.isScrollInProgress }.collect { moving ->
            // The way to its place of rest is a movement as well, and mustn't stop itself.
            if (moving) return@collect
            wait?.cancel()
            wait = launch {
                delay(60)
                val down = page.down()
                // A page that ends before it gets there goes back to its beginning.
                if (!page.isScrollInProgress && down > 0 && down < rest) page.animateScrollBy(if (down < rest / 2 || !page.canScrollForward) -down.toFloat() else rest - down, Motion.quiet())
            }
        }
    }
    val reading = LocalReading.current
    val far by remember(page) { derivedStateOf { page != null && page.down() >= rest } }
    val away = below != null && reading && far
    val leaving by animateFloatAsState(if (away) 1f else 0f, Motion.move())
    val clear by animateFloatAsState(if (away) 0f else 1f, Motion.color())
    Box(
        Modifier.align(Alignment.TopCenter).fillMaxWidth().glass(behind, LocalLook.current.header, Soft(0.dp), Color.Unspecified, shown = now)
            .layout { what, limits ->
                val all = what.measure(limits)
                val row = if (below == null) 0f else (all.height - (TITLE_ONLY + top).toPx()).coerceAtLeast(0f)
                layout(all.width, (all.height - LOWER.toPx() * now() - row * leaving).roundToInt()) { all.place(0, 0) }
            }.heightIn(min = height + top).padding(top = top),
    ) {
        val up = Modifier.graphicsLayer { translationY = -TITLE_UP.toPx() * now() }
        if (onBack != null) Box(up) { IconButton(R.drawable.ic_back, stringResource(R.string.back), onBack, Modifier.padding(start = 4.dp, top = 38.dp)) }
        Box(
            Modifier.padding(start = if (onBack != null) 64.dp else 16.dp, top = 40.dp, end = 56.dp).graphicsLayer {
                val k = now()
                transformOrigin = TransformOrigin(0f, 0.5f)
                translationY = -TITLE_UP.toPx() * k
                scaleX = 1 - TITLE_LESS * k
                scaleY = scaleX
            },
        ) { title() }
        Box(Modifier.align(Alignment.TopEnd).then(up).padding(top = 38.dp, end = 4.dp)) { action() }
        if (below != null) {
            val gone by remember { derivedStateOf { clear < 0.01f } }
            Box(
                Modifier.fillMaxWidth().layout { what, limits ->
                    val row = what.measure(limits)
                    // Out of sight it can't be pressed or read out, but it keeps what was typed.
                    layout(row.width, row.height) { if (!gone) row.place(0, 0) }
                }.graphicsLayer { translationY = -LOWER.toPx() * now() - ROW_AWAY.toPx() * leaving; alpha = clear },
            ) { below() }
        }
    }
}
