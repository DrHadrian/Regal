package com.drhadrian.ratings.ui

import androidx.activity.BackEventCompat
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import com.drhadrian.ratings.AppModel
import com.drhadrian.ratings.Page
import com.drhadrian.ratings.R
import com.drhadrian.ratings.Tab
import kotlin.math.abs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/** Everything on the screen, from back to front: page, add button, bar with its message, rating card. */
@Composable
fun Root(model: AppModel) {
    val look = LocalLook.current
    val density = LocalDensity.current
    val status = with(density) { WindowInsets.statusBars.getTop(this).toDp() }
    val navigation = with(density) { WindowInsets.navigationBars.getBottom(this).toDp() }
    // Titles begin 40 below the edge; the clock fits in there unless the camera makes the phone's bar higher.
    val edge = Edge((status - 32.dp).coerceAtLeast(0.dp), navigation)
    val page = model.pages.lastOrNull()
    val title = (page as? Page.Of)?.let { model.known(it.id) }
    // A title that can't be found any more, for example after the app was away for long, closes its page.
    LaunchedEffect(page, title == null) { if (page is Page.Of && title == null) model.back() }

    CompositionLocalProvider(LocalEdge provides edge) {
        Box(Modifier.fillMaxSize().background(look.page), Alignment.TopCenter) {
            Tinted(if (title != null) tintFor(model, title) else look.app) {
                val below = rememberBehind()
                var hidden by remember { mutableStateOf(false) }
                Box(Modifier.widthIn(max = 599.dp).fillMaxSize()) {
                    Box(Modifier.fillMaxSize().behind(below, look.page)) {
                        val content = rememberBehind()
                        val add = page == null && (model.tab == Tab.Home || model.tab == Tab.Library)
                        LaunchedEffect(model.tab, page, model.showsLater) { hidden = false }
                        Box(Modifier.fillMaxSize().behind(content, look.page).nestedScroll(watching(model) { hidden = it })) {
                            Pages(model)
                            if (add) AddButton(hidden, model.message != null) { model.add() }
                        }
                        MessageStrip(content, model.message, model::forget)
                        NavigationBar(content, model.selected, model.message != null) { model.choose(it) }
                        if (model.rating != null) Veil(look.scrim, stringResource(R.string.close_unsaved), model::cancel)
                    }
                    RatingCard(model, below)
                }
            }
        }
    }
}

/** Reading on hides the add button and, after a while, the message; scrolling back shows the button again. */
@Composable
private fun watching(model: AppModel, onHide: (Boolean) -> Unit): NestedScrollConnection {
    val density = LocalDensity.current
    val hide by rememberUpdatedState(onHide)
    return remember(model) {
        object : NestedScrollConnection {
            var way = 0f
            var since = 0f
            var told = 0L

            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                val by = consumed.y / density.density
                if (by == 0f) return Offset.Zero
                if (by > 0 != way > 0) way = 0f
                way += by
                if (abs(way) > 8) hide(way < 0)
                val message = model.message
                if (message != null) {
                    if (message.id != told) {
                        told = message.id
                        since = 0f
                    }
                    since += by
                    if (abs(since) > 40) model.forget(message)
                }
                return Offset.Zero
            }
        }
    }
}

/** The page on top, and while going back the one below it. */
@Composable
private fun Pages(model: AppModel) {
    val look = LocalLook.current
    val holder = rememberSaveableStateHolder()
    val scope = rememberCoroutineScope()
    val back = remember { Animatable(0f) }
    var side by remember { mutableFloatStateOf(1f) }
    val depth = model.pages.size
    PredictiveBackHandler(depth > 0) { events ->
        try {
            events.collect {
                side = if (it.swipeEdge == BackEventCompat.EDGE_RIGHT) -1f else 1f
                back.snapTo(it.progress)
            }
            model.back()
            back.snapTo(0f)
        } catch (e: CancellationException) {
            scope.launch { back.animateTo(0f, Motion.press()) }
            throw e
        }
    }
    PredictiveBackHandler(depth == 0 && model.tab != Tab.Home) { events ->
        events.collect { }
        model.choose(Tab.Home)
    }
    val going = back.value > 0 && depth > 0
    Box(Modifier.fillMaxSize()) {
        if (depth == 0 || going) {
            val under = model.pages.getOrNull(depth - 2)
            Box(Modifier.fillMaxSize().alpha(if (going) 0.55f else 1f)) {
                if (depth == 0 || under == null) holder.SaveableStateProvider(model.tab.name) { TabPage(model, model.tab) } else holder.SaveableStateProvider("${depth - 2} $under") { PageOf(model, under) }
            }
        }
        val top = model.pages.lastOrNull()
        if (top != null) {
            val key = "${depth - 1} $top"
            val moved = if (going) Modifier.graphicsLayer {
                translationX = side * 28.dp.toPx() * back.value
                scaleX = 1 - 0.1f * back.value
                scaleY = scaleX
            }.dropShadow(Soft(Corner.screen), Shadow(40.dp, Black.copy(alpha = 0.3f), offset = DpOffset(0.dp, 8.dp))).graphicsLayer { shape = Soft(Corner.screen * back.value); clip = true } else Modifier
            Box(moved.fillMaxSize().background(look.page)) { holder.SaveableStateProvider(key) { PageOf(model, top) } }
        }
    }
}

@Composable
private fun TabPage(model: AppModel, tab: Tab) = when (tab) {
    Tab.Home -> HomeScreen(model)
    Tab.Search -> SearchScreen(model)
    Tab.Diary -> DiaryScreen(model)
    Tab.Library -> LibraryScreen(model)
}

@Composable
private fun PageOf(model: AppModel, page: Page) = when (page) {
    is Page.Of -> model.known(page.id)?.let { DetailScreen(model, it) } ?: Unit
    Page.About -> AboutScreen(model::back)
}
