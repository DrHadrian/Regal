package com.drhadrian.ratings.ui

import androidx.activity.BackEventCompat
import androidx.activity.compose.PredictiveBackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.SeekableTransitionState
import androidx.compose.animation.core.rememberTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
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
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.drhadrian.ratings.AppModel
import com.drhadrian.ratings.Page
import com.drhadrian.ratings.R
import com.drhadrian.ratings.Tab
import kotlin.math.abs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** The add button grows from its own place. */
private val AT_BUTTON = TransformOrigin(0.88f, 0.88f)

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
    val title = when (page) {
        is Page.Of -> model.known(page.id)
        is Page.All -> model.known(page.id)
        else -> null
    }
    // A filter can only find what is known.
    LaunchedEffect(model.library.titles.size) { model.catchUp() }
    // A title that can't be found any more, for example after the app was away for long, closes its page.
    LaunchedEffect(page, title == null) { if (page is Page.Of && title == null) model.back() }

    CompositionLocalProvider(LocalEdge provides edge) {
        Box(Modifier.fillMaxSize().background(look.page), Alignment.TopCenter) {
            Tinted(if (title != null) tintFor(model, title) else look.app) {
                val below = rememberBehind()
                val card = remember { Animatable(CLOSED) }
                val sheet = remember { Animatable(SHUT) }
                var hidden by remember { mutableStateOf(false) }
                Box(Modifier.widthIn(max = 599.dp).fillMaxSize()) {
                    Box(Modifier.fillMaxSize().behind(below, look.page)) {
                        val content = rememberBehind()
                        val add = page == null && (model.tab == Tab.Home || model.tab == Tab.Library)
                        LaunchedEffect(model.tab, page, model.showsLater) { hidden = false }
                        Box(Modifier.fillMaxSize().behind(content, look.page).nestedScroll(watching(model) { hidden = it })) {
                            CompositionLocalProvider(LocalReading provides hidden) { Pages(model) }
                            AnimatedVisibility(add, Modifier.matchParentSize(), scaleIn(Motion.fast(), 0.4f, AT_BUTTON) + fadeIn(Motion.color()), scaleOut(Motion.color(), 0.4f, AT_BUTTON) + fadeOut(Motion.color())) {
                                Box(Modifier.fillMaxSize()) { AddButton(hidden, model.message != null) { model.add() } }
                            }
                        }
                        MessageStrip(content, model.message, model::forget)
                        // Rating many things at once has a bar of its own.
                        AnimatedVisibility(page !is Page.All, Modifier.matchParentSize(), fadeIn(tween(150)), fadeOut(tween(100))) {
                            Box(Modifier.fillMaxSize()) { NavigationBar(content, model.selected, model.message != null) { model.choose(it) } }
                        }
                        // It gets lighter as the card is pulled down.
                        if (model.rating != null || card.value < CLOSED) Veil(look.scrim, stringResource(R.string.close_unsaved), { (1 - card.value / 500).coerceIn(0f, 1f) }, model::cancel)
                        if (model.sifting != null || sheet.value < SHUT) Veil(look.scrim, stringResource(R.string.close), { (1 - sheet.value / 500).coerceIn(0f, 1f) }) { model.sift(null) }
                    }
                    RatingCard(model, below, card)
                    FilterCard(model, below, sheet)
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

/** Where we are: a main page, or [depth] pages further in. */
private data class Place(val tab: Tab, val depth: Int, val page: Page?) {
    val key: String get() = if (page == null) "tabs" else "$depth $page"
}

private fun placeOf(model: AppModel, depth: Int = model.pages.size) = Place(model.tab, depth, model.pages.getOrNull(depth - 1))

/**
 * Main pages fade through each other, and a title grows out of its picture and goes back into it.
 * The back gesture shrinks the page and shows what lies below, as long as the finger moves.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
private fun Pages(model: AppModel) {
    val look = LocalLook.current
    val holder = rememberSaveableStateHolder()
    val scope = rememberCoroutineScope()
    val back = remember { Animatable(0f) }
    var side by remember { mutableFloatStateOf(1f) }
    // The page that is being pulled away, until it is gone.
    var pulled by remember { mutableStateOf<Place?>(null) }
    val place = placeOf(model)
    val state = remember { SeekableTransitionState(place) }
    LaunchedEffect(place) {
        if (state.currentState != place || state.targetState != place) state.animateTo(place)
        pulled = null
        back.snapTo(0f)
    }
    PredictiveBackHandler(place.depth > 0) { events ->
        try {
            events.collect {
                if (pulled == null) {
                    pulled = place
                    state.seekTo(0f, placeOf(model, place.depth - 1))
                }
                side = if (it.swipeEdge == BackEventCompat.EDGE_RIGHT) -1f else 1f
                back.snapTo(it.progress)
            }
            model.back()
        } catch (e: CancellationException) {
            scope.launch {
                back.animateTo(0f, Motion.move())
                state.snapTo(place)
                pulled = null
            }
            throw e
        }
    }
    PredictiveBackHandler(place.depth == 0 && place.tab != Tab.Home) { events ->
        events.collect { }
        model.choose(Tab.Home)
    }
    SharedTransitionLayout(Modifier.fillMaxSize()) {
        rememberTransition(state).AnimatedContent(
            Modifier.fillMaxSize(),
            transitionSpec = {
                // One picked title after the other lies equally deep.
                val deeper = targetState.depth >= initialState.depth
                val change = when {
                    pulled != null -> EnterTransition.None togetherWith fadeOut(tween(200))
                    initialState.tab != targetState.tab -> Moves.beside(targetState.tab > initialState.tab)
                    ((if (deeper) targetState else initialState).page as? Page.Of)?.from != null -> Moves.growOut(deeper)
                    else -> Moves.beside(deeper)
                }
                // The deeper page always lies on top.
                change.apply { targetContentZIndex = targetState.depth.toFloat() }
            },
            contentKey = { it.key },
        ) { shown ->
            val moves = shown.key == pulled?.key
            val pushed = if (moves) Modifier.graphicsLayer {
                translationX = side * 28.dp.toPx() * back.value
                scaleX = 1 - 0.1f * back.value
                scaleY = scaleX
            }.dropShadow(Soft(Corner.screen), Shadow(40.dp, Black.copy(alpha = 0.3f), offset = DpOffset(0.dp, 8.dp))).graphicsLayer { shape = Soft(Corner.screen * back.value); clip = true } else Modifier
            val below = if (pulled != null && !moves) Modifier.graphicsLayer { alpha = if (state.fraction > 0) 0.55f + 0.45f * state.fraction else 0.55f } else Modifier
            // While a finger moves the page, its picture belongs to it and doesn't travel on its own.
            CompositionLocalProvider(LocalJourney provides if (pulled == null) this@SharedTransitionLayout else null, LocalStage provides this) {
                Box(pushed.then(below).fillMaxSize().background(look.page)) {
                    holder.SaveableStateProvider(shown.key) { if (shown.page == null) TabPages(model) else PageOf(model, shown.page) }
                }
            }
        }
    }
}

/**
 * The main pages. Once they were seen, or the app has a moment, they stay built, so changing between them only moves and fades them:
 * the selection of the bar can run over all of them without a pause.
 */
@Composable
private fun TabPages(model: AppModel) {
    val tab = model.tab
    val holder = rememberSaveableStateHolder()
    val built = remember { mutableStateListOf(tab) }
    if (tab !in built) built += tab
    LaunchedEffect(Unit) {
        Tab.entries.forEach {
            delay(500)
            if (it !in built) built += it
        }
    }
    var shown by remember { mutableStateOf(tab) }
    var before by remember { mutableStateOf<Tab?>(null) }
    if (shown != tab) {
        before = shown
        shown = tab
    }
    // New ones for every change, so that the page isn't there for a moment before it comes.
    val there = remember(tab) { Animatable(if (before == null) 1f else 0f) }
    val clear = remember(tab) { Animatable(if (before == null) 1f else 0f) }
    LaunchedEffect(tab) {
        if (before == null) return@LaunchedEffect
        launch { clear.animateTo(1f, tween(170)) }
        there.animateTo(1f, Motion.move())
        before = null
    }
    val stage = LocalStage.current
    built.forEach { one ->
        key(one) {
            val here = one == tab
            val way = if ((before ?: tab) < tab) 1 else -1
            Box(
                Modifier.fillMaxSize().zIndex(if (here) 1f else 0f).layout { measurable, room ->
                    val page = measurable.measure(room)
                    // What isn't seen isn't drawn.
                    layout(page.width, page.height) {
                        if (here || one == before) page.placeWithLayer(0, 0) {
                            translationX = 40.dp.toPx() * way * if (here) 1 - there.value else -there.value
                            // First the old one goes, then the new one comes.
                            alpha = if (here) ((clear.value - 0.3f) / 0.7f).coerceIn(0f, 1f) else (1 - clear.value / 0.35f).coerceIn(0f, 1f)
                        }
                    }
                }.then(if (here) Modifier else Modifier.clearAndSetSemantics { }),
            ) { CompositionLocalProvider(LocalStage provides if (here) stage else null) { holder.SaveableStateProvider(one.name) { TabPage(model, one) } } }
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
    is Page.Of -> model.known(page.id)?.let { DetailScreen(model, it, page.from, page.season) } ?: Unit
    is Page.All -> AllScreen(model)
    Page.About -> AboutScreen(model::back)
}
