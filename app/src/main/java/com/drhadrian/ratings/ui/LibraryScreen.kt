package com.drhadrian.ratings.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridItemScope
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.drhadrian.ratings.AppModel
import com.drhadrian.ratings.Kind
import com.drhadrian.ratings.LaterRow
import com.drhadrian.ratings.R
import com.drhadrian.ratings.Title
import com.drhadrian.ratings.Which
import com.drhadrian.ratings.isOut
import java.time.LocalDate
import kotlinx.coroutines.launch

/** How far each list was scrolled; it stays when the page changes between them. */
private class Lists(val grid: LazyGridState, val list: LazyListState, val laterGrid: LazyGridState, val laterList: LazyListState)

@Composable
fun LibraryScreen(model: AppModel) {
    val look = LocalLook.current
    val behind = rememberBehind()
    var grid by rememberSaveable { mutableStateOf(true) }
    var laterGrid by rememberSaveable { mutableStateOf(false) }
    val later = model.showsLater
    val shown = if (later) laterGrid else grid
    val which = if (later) Which.Later else Which.Library
    val sieve = model.sieve(which)
    val now by rememberUpdatedState(later)
    val view = LocalView.current
    val lists = Lists(rememberLazyGridState(), rememberLazyListState(), rememberLazyGridState(), rememberLazyListState())
    FromTheTop(model, Which.Library, lists.grid, lists.list)
    FromTheTop(model, Which.Later, lists.laterGrid, lists.laterList)
    Box(Modifier.fillMaxSize()) {
        // A swipe to the side changes between the two halves.
        Box(
            Modifier.fillMaxSize().behind(behind, look.page).pointerInput(Unit) {
                var way = 0f
                detectHorizontalDragGestures(onDragStart = { way = 0f }, onDragEnd = { val to = if (way < -60.dp.toPx()) true else if (way > 60.dp.toPx()) false else now; if (to != now) { view.choose(); model.showsLater = to } }) { _, by -> way += by }
            },
        ) {
            AnimatedContent(later, transitionSpec = { Moves.beside(targetState) }) { second ->
                Box(Modifier.fillMaxSize()) { if (second) Later(model, laterGrid, lists) else Rated(model, grid, lists) }
            }
        }
        Header(
            behind, 144.dp, if (sieve.count == 0) null else if (later) (if (laterGrid) lists.laterGrid else lists.laterList) else if (grid) lists.grid else lists.list, { TwoTitles(stringResource(R.string.library), stringResource(R.string.later), later) { model.showsLater = it } },
            { IconButton(if (shown) R.drawable.ic_list else R.drawable.ic_grid, stringResource(if (shown) R.string.show_list else R.string.show_grid), { if (later) laterGrid = !laterGrid else grid = !grid }) },
        ) { KindRow(model, which) }
    }
}

/** The space a grid has below everything also comes below the row of tags; so that this row can close to nothing, it brings the space above itself. */
@Composable
private fun edges(tags: Boolean) = PaddingValues(start = 16.dp, top = (if (tags) 136 else 152).dp + LocalEdge.current.top, end = 16.dp, bottom = endOf(true))

@Composable
private fun BoxScope.Nothing(title: String, text: String, button: String?, onClick: () -> Unit) = Empty(title, text, Modifier.align(Alignment.TopStart).padding(top = 152.dp + LocalEdge.current.top), button, onClick)

@Composable
private fun BoxScope.Rated(model: AppModel, grid: Boolean, lists: Lists) {
    val sieve = model.sieve(Which.Library)
    val tags = rememberTagRow(sieve.filter.used)
    val today = model.today()
    if (sieve.empty && !sieve.filter.used) return Nothing(stringResource(R.string.empty_library), stringResource(R.string.empty_library_text), stringResource(R.string.add_something), model::add)
    if (grid) {
        LazyVerticalGrid(GridCells.Fixed(2), Modifier.fillMaxSize(), lists.grid, contentPadding = edges(tags.needsRoom), verticalArrangement = Arrangement.spacedBy(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (tags.needsRoom) wide("tags") { TagRow(model, Which.Library, tags, Modifier.beyond(16.dp), top = 16.dp) }
            if (sieve.count == 0) wide("nothing") { Box(Modifier.animateItem().beyond(16.dp)) { NothingFound() } }
            sieve.library.forEachIndexed { i, group ->
                // The grid already has 16 between everything; a heading has 24 above and 12 below it.
                if (group.heading != null) wide("${group.heading}") { SectionTitle(headingName(group.heading, today), Modifier.animateItem().closer(4.dp).padding(top = if (i == 0) 0.dp else 8.dp)) }
                items(group.rows, { it.id }) { title -> Tile(title, underline(title, model.overview), model.overview.score(title.id), Modifier.animateItem(), from = "library") { model.open(title, "library") } }
            }
        }
    } else {
        LazyColumn(Modifier.fillMaxSize(), lists.list, contentPadding = PaddingValues(top = 148.dp + LocalEdge.current.top, bottom = endOf(true))) {
            if (tags.needsRoom) item("tags") { TagRow(model, Which.Library, tags, top = 4.dp, bottom = 12.dp) }
            if (sieve.count == 0) item("nothing") { Box(Modifier.animateItem().padding(top = 4.dp)) { NothingFound() } }
            sieve.library.forEachIndexed { i, group ->
                if (group.heading != null) item("${group.heading}") { SectionTitle(headingName(group.heading, today), Modifier.animateItem().padding(start = 16.dp, top = if (i == 0) 4.dp else 24.dp, end = 16.dp, bottom = 4.dp)) }
                items(group.rows, { it.id }) { title -> TitleRow(title, underline(title, model.overview), { model.open(title, "library") }, Modifier.animateItem(), "library") { ScoreOrCircle(title.name, model.overview.score(title.id)) { model.rate(title) } } }
            }
        }
    }
}

@Composable
fun ScoreOrCircle(name: String, score: Int?, onRate: () -> Unit) {
    // The circle's area is wider than what is drawn, so it reaches into the margin.
    AnimatedContent(score, transitionSpec = { fadeIn(Motion.color()) + scaleIn(Motion.fast(), 0.6f) togetherWith fadeOut(Motion.color()) using SizeTransform(false) }, contentAlignment = Alignment.CenterEnd) {
        if (it != null) Number(it, Type.large) else Unrated(name, onRate, Modifier.offset(x = 12.dp))
    }
}

/** A square picture, two lines, and something at the end. */
@Composable
fun TitleRow(title: Title, second: String, onClick: () -> Unit, modifier: Modifier = Modifier, from: String? = null, end: @Composable () -> Unit) {
    Row(modifier.pressRow(onClick).fillMaxWidth().padding(start = 16.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
        Picture(title.picture, title.name, Modifier.shared(from?.let { "$it ${title.id}" }, Corner.inPanel).size(56.dp), Corner.inPanel)
        Row(Modifier.weight(1f).heightIn(min = 72.dp).divided().padding(end = 16.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
                Label(title.name, Type.bodyMedium)
                Label(second, Type.caption, color = LocalLook.current.muted)
            }
            end()
        }
    }
}

@Composable
private fun BoxScope.Later(model: AppModel, grid: Boolean, lists: Lists) {
    val sieve = model.sieve(Which.Later)
    val tags = rememberTagRow(sieve.filter.used)
    val today = model.today()
    if (sieve.empty && !sieve.filter.used) return Nothing(stringResource(R.string.empty_later), stringResource(R.string.empty_later_text), stringResource(R.string.find_something), model::add)
    if (grid) {
        LazyVerticalGrid(GridCells.Fixed(2), Modifier.fillMaxSize(), lists.laterGrid, contentPadding = edges(tags.needsRoom), verticalArrangement = Arrangement.spacedBy(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (tags.needsRoom) wide("tags") { TagRow(model, Which.Later, tags, Modifier.beyond(16.dp), top = 16.dp) }
            if (sieve.count == 0) wide("nothing") { Box(Modifier.animateItem().beyond(16.dp)) { NothingFound() } }
            items(sieve.later.flatMap { it.rows }, { it.title.id }) { row -> Tile(row.title, measured(row.title), null, Modifier.animateItem(), outOn(row.title, today), "later") { model.open(row.title, "later") } }
        }
    } else {
        LazyColumn(Modifier.fillMaxSize(), lists.laterList, contentPadding = PaddingValues(top = 152.dp + LocalEdge.current.top, bottom = endOf(true))) {
            if (tags.needsRoom) item("tags") { TagRow(model, Which.Later, tags, bottom = 16.dp) }
            if (sieve.count == 0) item("nothing") { Box(Modifier.animateItem()) { NothingFound() } }
            sieve.later.forEachIndexed { i, (heading, some) ->
                if (heading != null) item("$heading") { SectionTitle(headingName(heading, today), Modifier.animateItem().padding(start = 16.dp, top = if (i == 0) 0.dp else 24.dp, end = 16.dp, bottom = 4.dp)) }
                items(some, { it.title.id }) { row -> LaterEntry(model, row, today, Modifier.animateItem()) }
            }
        }
    }
}

/** A list that was sorted or narrowed anew is read from its beginning. */
@Composable
private fun FromTheTop(model: AppModel, which: Which, grid: LazyGridState, list: LazyListState) {
    val now = model.filter(which) to model.order(which)
    var before by remember { mutableStateOf(now) }
    LaunchedEffect(now) {
        if (now == before) return@LaunchedEffect
        before = now
        grid.requestScrollToItem(0)
        list.requestScrollToItem(0)
    }
}

/** Something in a grid that takes a whole row. */
private fun LazyGridScope.wide(key: String, content: @Composable LazyGridItemScope.() -> Unit) = item(key, { GridItemSpan(maxLineSpan) }, content = content)

/** Reaches over the margin of what it stands in, on both sides. */
private fun Modifier.beyond(margin: Dp): Modifier = layout { what, limits ->
    val more = margin.roundToPx()
    val all = what.measure(limits.copy(minWidth = limits.maxWidth + 2 * more, maxWidth = limits.maxWidth + 2 * more))
    layout(limits.maxWidth, all.height) { all.place(-more, 0) }
}

/** What follows comes a little closer than everything else. */
private fun Modifier.closer(by: Dp): Modifier = layout { what, limits ->
    val all = what.measure(limits)
    layout(all.width, (all.height - by.roundToPx()).coerceAtLeast(0)) { all.place(0, 0) }
}

/** "Out 15 Jan" as long as it isn't out. */
@Composable
fun outOn(title: Title, today: LocalDate): String? = title.released?.takeIf { !title.isOut(today) }?.let { stringResource(R.string.out, shortDate(LocalDate.ofEpochDay(it), today)) }

/** Swiping it to the left ticks it off; the page of the title has a button for the same. */
@Composable
private fun LaterEntry(model: AppModel, row: LaterRow, today: LocalDate, modifier: Modifier = Modifier) {
    val word = stringResource(if (row.title.kind == Kind.Music) R.string.heard else R.string.seen)
    val out = outOn(row.title, today)
    Swiped(word, { model.tick(row.title) }, modifier, enabled = out == null, onRight = { model.showsLater = false }) {
        DiaryRow(
            row.title.picture, row.title.name, measured(row.title), row.wish.note, { model.open(row.title, "later") }, shared = "later ${row.title.id}",
            end = { if (out != null) Label(out, Type.label, color = LocalLook.current.muted) else Unrated(row.title.name, { model.rate(row.title) }, Modifier.offset(x = 12.dp)) },
        )
    }
}

/** A row that uncovers a word behind it while it is pulled to the left, and does it when let go far enough. */
@Composable
fun Swiped(word: String, onDone: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, onRight: () -> Unit = {}, content: @Composable () -> Unit) {
    val look = LocalLook.current
    val tint = LocalTint.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val shift = remember { Animatable(0f) }
    val done by rememberUpdatedState(onDone)
    val right by rememberUpdatedState(onRight)
    val action = if (enabled) Modifier.semantics { customActions = listOf(CustomAccessibilityAction(word) { onDone(); true }) } else Modifier
    Box(
        modifier.fillMaxWidth().then(action).pointerInput(enabled) {
            var way = 0f
            var ready = false
            detectHorizontalDragGestures(
                onDragStart = { way = 0f; ready = false },
                onDragCancel = { scope.launch { shift.animateTo(0f, Motion.move()) } },
                onDragEnd = {
                    val far = enabled && way < -120.dp.toPx()
                    if (way > 60.dp.toPx()) right()
                    if (far) view.confirm()
                    scope.launch { shift.animateTo(0f, Motion.move()) }
                    if (far) done()
                },
            ) { change, by ->
                change.consume()
                way += by
                val far = enabled && way < -120.dp.toPx()
                if (far != ready) {
                    ready = far
                    view.threshold(far)
                }
                if (enabled) scope.launch { shift.snapTo(way.coerceAtMost(0f)) }
            }
        },
    ) {
        if (shift.value < 0) {
            Row(Modifier.matchParentSize().background(tint.container), Arrangement.End, Alignment.CenterVertically) {
                val wide = with(androidx.compose.ui.platform.LocalDensity.current) { (-shift.value).toDp() }
                Box(Modifier.size(wide, 72.dp), Alignment.Center) {
                    if (wide > 72.dp) Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Glyph(R.drawable.ic_done, Modifier.size(20.dp), tint.onContainer)
                        Label(word, Type.label, color = tint.onContainer)
                    }
                }
            }
        }
        Box(Modifier.offset { IntOffset(shift.value.toInt(), 0) }.background(look.page)) { content() }
    }
}
