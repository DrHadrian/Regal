package com.drhadrian.ratings.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.drhadrian.ratings.AppModel
import com.drhadrian.ratings.By
import com.drhadrian.ratings.Filter
import com.drhadrian.ratings.HIGHEST
import com.drhadrian.ratings.Kind
import com.drhadrian.ratings.Only
import com.drhadrian.ratings.Option
import com.drhadrian.ratings.Order
import com.drhadrian.ratings.R
import com.drhadrian.ratings.Which
import com.drhadrian.ratings.Years
import com.drhadrian.ratings.shown
import kotlin.math.abs
import kotlin.math.roundToInt

private val KINDS = listOf(null, Kind.Music, Kind.Film, Kind.Series)
private val LENGTHS = listOf(0, 45, 90, 120)

/** How far down the card is when it can't be seen, also above the buttons of an old phone. */
const val SHUT = 640f

/** The range moves by half points. */
private const val STEP = 5

@Composable
fun orderName(order: Order): String = stringResource(
    when (order.by) {
        By.Score -> if (order.turned) R.string.lowest_first else R.string.highest_first
        By.Length -> if (order.turned) R.string.longest_first else R.string.shortest_first
        By.Title -> if (order.turned) R.string.z_to_a else R.string.a_to_z
        By.Rated, By.Added, By.Released -> if (order.turned) R.string.oldest_first else R.string.newest_first
    },
)

@Composable
private fun byName(by: By): String = stringResource(
    when (by) {
        By.Score -> R.string.by_score
        By.Rated -> R.string.by_rated
        By.Added -> R.string.by_added
        By.Length -> R.string.by_length
        By.Released -> R.string.by_released
        By.Title -> R.string.by_title
    },
)

@Composable
private fun onlyName(only: Only): String = stringResource(
    when (only) {
        Only.OutNow -> R.string.out_now
        Only.Finished -> R.string.finished_series
        Only.Noted -> R.string.with_note
        Only.Again -> R.string.again
        Only.Unrated -> R.string.not_rated
    },
)

@Composable
private fun yearsName(years: Years): String = if (years.from == years.to) "${years.from}" else stringResource(R.string.decade, years.from)

/** "Any", "7.0 and up", "Up to 6.5", "7.0 to 9.0". */
@Composable
private fun scoresName(filter: Filter): String = when {
    filter.anyScore -> stringResource(R.string.any)
    filter.to == HIGHEST -> stringResource(R.string.and_up, shown(filter.from))
    filter.from == 0 -> stringResource(R.string.up_to, shown(filter.to))
    else -> stringResource(R.string.from_to, shown(filter.from), shown(filter.to))
}

@Composable
private fun lengthName(minutes: Int): String = if (minutes == 0) stringResource(R.string.any) else stringResource(R.string.up_to, shortTime(minutes))

/** "90 min" is quicker to understand than "1 h 30 min". */
@Composable
private fun shortTime(minutes: Int): String = if (minutes < 120) stringResource(R.string.minutes, minutes) else duration(minutes)

/** The second row of a heading: what kind of thing is shown, and the way to everything else. */
@Composable
fun KindRow(model: AppModel, which: Which) {
    val look = LocalLook.current
    val tint = LocalTint.current
    val used = model.filter(which).used
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, top = 88.dp, end = 12.dp), Arrangement.spacedBy(8.dp)) {
        // The buttons are 40 high and react on 48.
        Segments(listOf(R.string.all, R.string.music, R.string.films, R.string.series).map { stringResource(it) }, KINDS.indexOf(model.kind(which)), Modifier.weight(1f)) { model.show(which, KINDS[it]) }
        Press({ model.sift(which) }, size = Modifier.size(40.dp), radius = 20.dp, color = if (used) tint.container else look.neutral, label = stringResource(if (used) R.string.sort_filter_used else R.string.sort_filter)) {
            Glyph(R.drawable.ic_tune, Modifier.size(20.dp), if (used) tint.onContainer else look.text)
        }
    }
}

/** The filters in use, above the list. A tap takes one away. */
@Composable
private fun Tags(model: AppModel, which: Which, modifier: Modifier = Modifier) {
    val filter = model.filter(which)
    val now = buildList<Triple<Any, String, (Filter) -> Filter>> {
        if (!filter.anyScore) add(Triple("score", scoresName(filter)) { it.copy(from = 0, to = HIGHEST) })
        if (filter.minutes > 0) add(Triple("length", lengthName(filter.minutes)) { it.copy(minutes = 0) })
        for (one in filter.genres) add(Triple("genre $one", one) { it.copy(genres = it.genres - one) })
        for (one in filter.only) add(Triple(one, onlyName(one)) { it.copy(only = it.only - one) })
        for (one in filter.years) add(Triple(one, yearsName(one)) { it.copy(years = it.years - one) })
    }
    // A tag that goes makes room little by little, so it is still there for a moment.
    val shown = remember { mutableStateListOf<Shown>().apply { now.forEach { add(Shown(it.first, it.second, it.third, true)) } } }
    LaunchedEffect(now.map { it.first to it.second }) {
        // The last one goes together with its whole row.
        if (now.isEmpty()) return@LaunchedEffect
        shown.removeAll { it.there.isIdle && !it.there.currentState }
        shown.forEach { old -> old.there.targetState = now.any { it.first == old.key } }
        now.forEachIndexed { i, (key, name, without) ->
            val old = shown.find { it.key == key }
            if (old != null) old.name = name else shown.add((if (i == 0) 0 else shown.indexOfFirst { it.key == now[i - 1].first } + 1), Shown(key, name, without, false))
        }
    }
    Row(modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(start = 16.dp, end = 8.dp)) {
        shown.forEach { tag ->
            key(tag.key) {
                AnimatedVisibility(tag.there, enter = expandHorizontally(Motion.move()) + fadeIn(Motion.color()), exit = shrinkHorizontally(Motion.move()) + fadeOut(Motion.color())) {
                    Box(Modifier.padding(end = 8.dp)) { Tag(tag.name) { model.filter(which, tag.without) } }
                }
            }
        }
    }
}

/** A tag that is there, is coming or is going. */
private class Shown(val key: Any, name: String, val without: (Filter) -> Filter, atOnce: Boolean) {
    var name by mutableStateOf(name)
    val there = MutableTransitionState(atOnce).apply { targetState = true }
}

/** Whether the filters in use have a row above the list. It stays in the list until it has closed, so that nothing jumps. */
@Composable
fun rememberTagRow(used: Boolean): MutableTransitionState<Boolean> = remember { MutableTransitionState(used) }.apply { targetState = used }

val MutableTransitionState<Boolean>.needsRoom: Boolean get() = currentState || targetState

/** The row with the filters in use: what is below moves aside for it and closes up behind it. [top] and [bottom] belong to it and go with it. */
@Composable
fun TagRow(model: AppModel, which: Which, there: MutableTransitionState<Boolean>, modifier: Modifier = Modifier, top: Dp = 0.dp, bottom: Dp = 0.dp) {
    Box(modifier) {
        AnimatedVisibility(there, enter = expandVertically(Motion.move()) + fadeIn(Motion.color()), exit = shrinkVertically(Motion.move()) + fadeOut(Motion.color())) { Tags(model, which, Modifier.padding(top = top, bottom = bottom)) }
    }
}

@Composable
private fun Tag(name: String, onTake: () -> Unit) {
    val tint = LocalTint.current
    val view = LocalView.current
    Press({ view.toggle(false); onTake() }, Modifier.height(40.dp), Modifier.height(40.dp), 20.dp, color = tint.container, label = stringResource(R.string.take_away, name)) {
        Row(Modifier.padding(start = 16.dp, end = 12.dp), Arrangement.spacedBy(4.dp), Alignment.CenterVertically) {
            Label(name, Type.label.fixed(), color = tint.onContainer)
            Glyph(R.drawable.ic_take_away, Modifier.size(20.dp), tint.onContainer)
        }
    }
}

/** What a list says when its filters leave nothing. */
@Composable
fun NothingFound() = Empty(stringResource(R.string.nothing_found_here), stringResource(R.string.nothing_found_here_text))

/** Sorting and filters of one list. Everything acts at once, so the card only has to be closed. */
@Composable
fun BoxScope.FilterCard(model: AppModel, behind: Behind, shift: Animatable<Float, AnimationVector1D>) {
    val now = model.sifting
    // While it leaves it still shows what it was about.
    var last by remember { mutableStateOf<Which?>(null) }
    if (now != null) last = now
    val which = last ?: return
    val open = now != null
    LaunchedEffect(open) {
        if (open) {
            shift.animateTo(0f, Motion.move())
        } else {
            shift.animateTo(SHUT, Motion.move())
            last = null
        }
    }
    BackHandler(open) { model.sift(null) }
    val look = LocalLook.current
    val pane = stringResource(R.string.sort_filter)
    Tinted(look.onCard) {
        Box(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().graphicsLayer { translationY = shift.value.dp.toPx() }
                .glass(behind, look.card, Soft(Corner.screen, Corner.screen, 0.dp, 0.dp), moved = { shift.value })
                .semantics { paneTitle = pane }.pulledDown(shift) { model.sift(null) },
        ) {
            Box(Modifier.align(Alignment.TopCenter).padding(top = 12.dp).size(40.dp, 4.dp).clip(Soft(Corner.hairline)).background(look.text.copy(alpha = 0.45f)))
            Column(Modifier.fillMaxWidth().padding(top = 36.dp, bottom = 24.dp + LocalEdge.current.bottom)) { Sections(model, which) }
        }
    }
}

@Composable
private fun Sections(model: AppModel, which: Which) {
    val view = LocalView.current
    val sieve = model.sieve(which)
    val filter = sieve.filter
    val order = sieve.order
    val change = { to: (Filter) -> Filter -> model.filter(which, to) }
    if (which.sorts.isNotEmpty()) {
        Head(stringResource(R.string.sort_by)) { Turning(order) { view.choose(); model.sort(which, order.copy(turned = !order.turned)) } }
        // The one that is chosen turns round with another tap.
        Segments(which.sorts.map { byName(it) }, which.sorts.indexOf(order.by), ROW) { i ->
            if (which.sorts[i] == order.by) view.choose()
            model.sortBy(which, which.sorts[i])
        }
    }
    if (which == Which.Library) {
        Head(stringResource(R.string.by_score)) { Label(scoresName(filter), Type.medium.fixed()) }
        Range(filter.from, filter.to, ROW) { from, to -> change { it.copy(from = from, to = to) } }
    }
    if (which == Which.Later) {
        Head(stringResource(R.string.by_length)) { Label(lengthName(filter.minutes), Type.medium.fixed()) }
        Segments(LENGTHS.map { if (it == 0) stringResource(R.string.any) else shortTime(it) }, LENGTHS.indexOf(filter.minutes), ROW) { i -> change { it.copy(minutes = LENGTHS[i]) } }
    }
    Toggles(stringResource(R.string.genre), sieve.genres, { it }) { one, on -> change { it.copy(genres = if (on) it.genres + one else it.genres - one) } }
    Toggles(stringResource(R.string.only), sieve.only, { onlyName(it) }) { one, on -> change { it.copy(only = if (on) it.only + one else it.only - one) } }
    Toggles(stringResource(if (which == Which.Diary) R.string.year else R.string.by_released), sieve.years, { yearsName(it) }) { one, on -> change { it.copy(years = if (on) it.years + one else it.years - one) } }
    Buttons(model, which, sieve.count, filter.used || order != which.usual)
}

/** Below each heading: what is 40 high reacts on 48, and the next heading follows 24 below what can be seen. */
private val ROW = Modifier.padding(start = 24.dp, top = 8.dp, end = 24.dp, bottom = 20.dp)

@Composable
private fun Head(text: String, end: @Composable () -> Unit = {}) {
    Row(Modifier.fillMaxWidth().heightIn(min = 28.dp).padding(horizontal = 24.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        Label(text, Type.title.fixed(), Modifier.semantics { heading() })
        end()
    }
}

/** Which way round it is sorted, in words. A tap turns it. */
@Composable
private fun Turning(order: Order, onTurn: () -> Unit) {
    val turn by animateFloatAsState(if (order.turned) 180f else 0f, Motion.fast())
    // Its area reaches into the margin, so that the arrow stands at the edge.
    Press(onTurn, Modifier.offset(x = 12.dp).height(28.dp).requiredHeight(48.dp)) {
        Row(Modifier.padding(horizontal = 12.dp), Arrangement.spacedBy(4.dp), Alignment.CenterVertically) {
            Label(orderName(order), Type.medium.fixed())
            Glyph(R.drawable.ic_order, Modifier.offset(x = 4.dp).size(20.dp).graphicsLayer { rotationZ = turn })
        }
    }
}

/** Several of them, or none. The row goes on beyond the edge of the card. */
@Composable
private fun <T> Toggles(name: String, options: List<Option<T>>, words: @Composable (T) -> String, onToggle: (T, Boolean) -> Unit) {
    if (options.isEmpty()) return
    Head(name)
    Row(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 20.dp).horizontalScroll(rememberScrollState()).padding(horizontal = 24.dp), Arrangement.spacedBy(8.dp)) {
        options.forEach { option -> Toggle(words(option.value), option.on, option.open) { onToggle(option.value, !option.on) } }
    }
}

@Composable
private fun Toggle(name: String, on: Boolean, open: Boolean, onClick: () -> Unit) {
    val look = LocalLook.current
    val tint = LocalTint.current
    val view = LocalView.current
    val clear by animateFloatAsState(if (open) 1f else 0.38f, Motion.color())
    val ink = if (on) tint.onContainer else look.text
    Press({ view.toggle(!on); onClick() }, Modifier.alpha(clear), Modifier.height(40.dp), 20.dp, color = if (on) tint.container else look.neutral, selected = on, enabled = open, role = Role.Checkbox) {
        Row(Modifier.padding(start = if (on) 12.dp else 16.dp, end = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            AnimatedVisibility(on, enter = expandHorizontally(Motion.fast()) + fadeIn(Motion.color()), exit = shrinkHorizontally(Motion.fast()) + fadeOut(Motion.color())) { Glyph(R.drawable.ic_done, Modifier.padding(end = 8.dp).size(20.dp), ink) }
            Label(name, Type.labelMedium.fixed(), color = ink)
        }
    }
}

@Composable
private fun Buttons(model: AppModel, which: Which, count: Int, dirty: Boolean) {
    val look = LocalLook.current
    val tint = LocalTint.current
    val view = LocalView.current
    val end = Corner.inCard
    val high = Modifier.fillMaxWidth().height(56.dp)
    Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp)) {
        AnimatedVisibility(dirty, enter = expandHorizontally(Motion.move()) + fadeIn(Motion.color()), exit = shrinkHorizontally(Motion.move()) + fadeOut(Motion.color())) {
            Press({ view.takeBack(); model.reset(which) }, Modifier.padding(end = 4.dp), Modifier.height(56.dp), end, joined(0, 1, end, false), look.neutral) { Label(stringResource(R.string.reset), Type.bodySemibold.fixed(), Modifier.padding(horizontal = 24.dp)) }
        }
        val words = pluralStringResource(if (which == Which.Diary) R.plurals.show_entries else R.plurals.show_titles, count, count)
        val more = which == Which.Later
        // One set of buttons for one thing: what is joined to a neighbour has the small corners there.
        val place = if (dirty) 1 else 0
        Press({ model.sift(null) }, Modifier.weight(1f), high, end, joined(place, place + if (more) 1 else 0, end, false), tint.container) { Label(words, Type.bodySemibold.fixed(), color = tint.onContainer) }
        if (more) Press({ if (count > 0) { view.confirm(); model.surprise() } }, Modifier.padding(start = 4.dp), Modifier.size(56.dp), end, joined(1, 1, end, false), tint.container, stringResource(R.string.surprise)) { Glyph(R.drawable.ic_shuffle, color = tint.onContainer) }
    }
}

/** Two handles on one line: from the lowest to the highest score. A touch takes the handle that is nearer. */
@Composable
private fun Range(from: Int, to: Int, modifier: Modifier, onChange: (Int, Int) -> Unit) {
    val look = LocalLook.current
    val view = LocalView.current
    var held by remember { mutableIntStateOf(-1) }
    val first by animateFloatAsState(if (held == 0) 0.5f else 1f, Motion.color())
    val second by animateFloatAsState(if (held == 1) 0.5f else 1f, Motion.color())
    val low by rememberUpdatedState(from)
    val high by rememberUpdatedState(to)
    val set by rememberUpdatedState { handle: Int, value: Int ->
        val new = if (handle == 0) value.coerceIn(0, high - STEP) else value.coerceIn(low + STEP, HIGHEST)
        if (new != if (handle == 0) low else high) {
            view.step(new)
            if (handle == 0) onChange(new, high) else onChange(low, new)
        }
    }
    val (soft, _) = fillOf(from, look.dark)
    val (middle, _) = fillOf((from + to) / 2, look.dark)
    val (_, strong) = fillOf(to, look.dark)
    val any = from == 0 && to == HIGHEST
    Box(
        modifier.fillMaxWidth().height(48.dp).pointerInput(Unit) {
            val at = { x: Float -> 2.dp.toPx().let { end -> ((x - end) / (size.width - 2 * end) * HIGHEST / STEP).roundToInt() * STEP } }
            awaitEachGesture {
                val down = awaitFirstDown()
                down.consume()
                val exact = down.position.x / size.width * HIGHEST
                val handle = if (abs(exact - low) <= abs(exact - high)) 0 else 1
                held = handle
                set(handle, at(down.position.x))
                drag(down.id) {
                    it.consume()
                    set(handle, at(it.position.x))
                }
                held = -1
            }
        }.drawBehind {
            val gap = 6.dp.toPx()
            val thick = 4.dp.toPx()
            val high24 = 24.dp.toPx()
            val a = from / 100f * (size.width - thick)
            val b = to / 100f * (size.width - thick)
            translate(0f, 12.dp.toPx()) {
                if (a > gap) drawOutline(Soft(12.dp, 2.dp, 2.dp, 12.dp).createOutline(Size(a - gap, high24), layoutDirection, this), look.track)
                val end = b + thick + gap
                if (end < size.width) translate(end, 0f) { drawOutline(Soft(2.dp, 12.dp, 12.dp, 2.dp).createOutline(Size(size.width - end, high24), layoutDirection, this), look.track) }
                val start = a + thick + gap
                val bar = Size((b - gap - start).coerceAtLeast(thick), high24)
                translate(start, 0f) {
                    val shape = Soft(2.dp).createOutline(bar, layoutDirection, this)
                    if (any) drawOutline(shape, look.track) else {
                        drawOutline(shape, look.neutral)
                        drawOutline(shape, Brush.horizontalGradient(listOf(soft, middle.copy(alpha = 0.68f), strong), 0f, bar.width))
                    }
                }
            }
            for ((x, width) in listOf(a to first, b to second)) drawRoundRect(look.text, Offset(x + thick * (1 - width) / 2, 4.dp.toPx()), Size(thick * width, 40.dp.toPx()), CornerRadius(thick * width / 2))
        },
    ) {
        // Without looking, the two handles are two sliders.
        Row(Modifier.matchParentSize()) {
            Handle(stringResource(R.string.lowest_score), from) { set(0, it) }
            Handle(stringResource(R.string.highest_score), to) { set(1, it) }
        }
    }
}

@Composable
private fun RowScope.Handle(name: String, value: Int, onSet: (Int) -> Unit) = Box(
    Modifier.weight(1f).fillMaxHeight().semantics {
        contentDescription = name
        stateDescription = shown(value)
        progressBarRangeInfo = ProgressBarRangeInfo(value / 10f, 0f..10f, HIGHEST / STEP - 1)
        setProgress { onSet((it * 10 / STEP).roundToInt() * STEP); true }
    },
)
