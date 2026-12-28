package com.drhadrian.ratings.ui

import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.sqrt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * Where the selection lies, counted in entries: 1 to 2 is the second one. Its two edges are springs of their own.
 *
 * Under a finger it sticks to its entry like a drop: the edge towards the finger is pulled out, the other one stays glued.
 * Pulled far enough it lets go, snaps to the next entry and swings there for a moment.
 */
@Stable
internal class Selection(start: Int, private val count: Int) {
    var left by mutableFloatStateOf(start.toFloat())
        private set
    var right by mutableFloatStateOf(start + 1f)
        private set

    /** The entry it sticks to. */
    var on = start
        private set
    private var toLeft = left
    private var toRight = right
    private var leftSpeed = 0f
    private var rightSpeed = 0f
    private var moving: Job? = null
    private var held = false

    /** The finger is [at] an entry; 1.5 lies between the second and the third. */
    fun hold(at: Float, scope: CoroutineScope) {
        while (at > on + LETS_GO && on < count - 1) on++
        while (at < on - LETS_GO && on > 0) on--
        val pull = (at - on).coerceIn(-1f, 1f)
        // At the ends of the row there is nowhere to go, so it gives way only a little.
        val soft = if (pull < 0 && on == 0 || pull > 0 && on == count - 1) 0.15f else 1f
        toLeft = on + pull * soft * if (pull < 0) FOLLOWS else GLUED
        toRight = on + 1 + pull * soft * if (pull > 0) FOLLOWS else GLUED
        if (!held || moving?.isActive != true) {
            held = true
            moving?.cancel()
            moving = scope.launch { swing() }
        }
    }

    /** Both edges swing towards where they are pulled, and keep their speed when that changes. Once they are there, this ends until the finger moves again. */
    private suspend fun swing() {
        var before = withFrameNanos { it }
        while (true) {
            val now = withFrameNanos { it }
            var rest = ((now - before) / 1e9f).coerceAtMost(0.05f)
            before = now
            var a = left
            var b = right
            while (rest > 0) {
                val step = minOf(rest, 0.002f)
                rest -= step
                leftSpeed += (STIFF * (toLeft - a) - DAMP * leftSpeed) * step
                rightSpeed += (STIFF * (toRight - b) - DAMP * rightSpeed) * step
                a += leftSpeed * step
                b += rightSpeed * step
            }
            left = a.coerceAtLeast(-EDGE)
            right = b.coerceIn(left + 0.5f, count + EDGE)
            if (abs(toLeft - a) + abs(toRight - b) < 0.002f && abs(leftSpeed) + abs(rightSpeed) < 0.02f) {
                leftSpeed = 0f
                rightSpeed = 0f
                return
            }
        }
    }

    /** It goes to an entry by itself. The edge in front is a little earlier than the one behind. What it still has of the finger's speed, it takes along. */
    fun settle(to: Int, scope: CoroutineScope) {
        moving?.cancel()
        if (!held) {
            leftSpeed = 0f
            rightSpeed = 0f
        }
        held = false
        on = to
        val forward = to > left
        moving = scope.launch {
            launch { animate(left, to.toFloat(), leftSpeed, if (forward) BEHIND else FRONT) { value, _ -> left = value.coerceAtLeast(-EDGE) } }
            launch { animate(right, to + 1f, rightSpeed, if (forward) FRONT else BEHIND) { value, _ -> right = value.coerceAtMost(count + EDGE) } }
        }
    }

    private companion object {
        /** How far the finger goes beyond the middle of an entry until the selection lets go of it. */
        const val LETS_GO = 0.6f

        /** How much of the pull the edge towards the finger takes, and how much the glued one. */
        const val FOLLOWS = 0.6f
        const val GLUED = 0.08f

        /** Damping ratio 0.5: it swings over once, clearly, and is quiet again after a fifth of a second. */
        const val STIFF = 1100f
        val DAMP = 2 * 0.5f * sqrt(STIFF)
        const val EDGE = 0.05f
        val FRONT = spring(0.62f, 950f, 0.0005f)
        val BEHIND = spring(0.7f, 700f, 0.0005f)
    }
}

/** One of several equal choices. */
internal class Choice(val name: String, val content: @Composable BoxScope.(selected: Boolean) -> Unit)

/**
 * A row of equal choices in which the selected one itself moves.
 *
 * As in Apple's controls, it can be pulled along with the finger, and what it covers changes its colour exactly as far as it is covered.
 * As in Material's connected buttons, the others are parts of the same row: with a [ground] they make room for it and close up behind it.
 * What it is moved to is chosen at once. Nothing else lights up under the finger, because the selection is the answer to the touch.
 */
@Composable
internal fun Following(choices: List<Choice>, selected: Int, gap: Dp, height: Dp, radius: Dp, onChoose: (Int) -> Unit, modifier: Modifier = Modifier, ground: Color = Color.Unspecified) {
    val tint = LocalTint.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val count = choices.size
    val selection = remember(count) { Selection(selected, count) }
    var held by remember { mutableStateOf(false) }
    val choose by rememberUpdatedState(onChoose)
    val now by rememberUpdatedState(selected)
    LaunchedEffect(selected, held) { if (!held) selection.settle(selected, scope) }
    // Like every button of Material, it is a little squarer while it is held.
    val corner by animateDpAsState(if (held) radius * 0.7f else radius, Motion.move())

    fun DrawScope.pill(): Pair<Float, Outline> {
        val space = gap.toPx()
        val step = (size.width + space) / count
        val from = selection.left * step
        return from to Soft(corner).createOutline(Size((selection.right * step - space - from).coerceAtLeast(0f), height.toPx()), layoutDirection, this)
    }

    Box(
        // A layer of its own: while it moves, neither the page nor the glass below it is drawn again.
        modifier.graphicsLayer { }.pointerInput(count) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                val start = awaitHorizontalTouchSlopOrCancellation(down.id) { change, _ -> change.consume() } ?: return@awaitEachGesture
                val entry = { x: Float -> x / size.width * count - 0.5f }
                var under = now
                // Taken where it lies, it keeps its distance to the finger. Taken from elsewhere, it comes to the finger.
                val touched = entry(down.position.x)
                val distance = if (abs(touched - now) <= 0.5f) touched - now else 0f
                val move = { x: Float ->
                    selection.hold(entry(x) - distance, scope)
                    if (selection.on != under) {
                        under = selection.on
                        view.choose()
                        choose(under)
                    }
                }
                held = true
                move(start.position.x)
                horizontalDrag(start.id) {
                    it.consume()
                    move(it.position.x)
                }
                held = false
            }
        },
        Alignment.Center,
    ) {
        Row(
            Modifier.matchParentSize().drawBehind {
                val (from, pill) = pill()
                val top = (size.height - height.toPx()) / 2
                if (ground != Color.Unspecified) ground(count, gap.toPx(), height.toPx(), radius, from, from + pill.bounds.width, top, ground)
                translate(from, top) { drawOutline(pill, tint.container) }
            },
            Arrangement.spacedBy(gap), Alignment.CenterVertically,
        ) {
            choices.forEachIndexed { i, choice ->
                val touch = remember { MutableInteractionSource() }
                val focused by touch.collectIsFocusedAsState()
                Box(
                    Modifier.weight(1f).fillMaxHeight().clickable(touch, null, role = Role.Tab) { if (i != selected) view.choose(); onChoose(i) }
                        .semantics { contentDescription = choice.name; this.selected = i == selected }.ring(focused, radius),
                    Alignment.Center,
                ) { with(choice) { content(false) } }
            }
        }
        // The same row in the colours of the selection, to be seen only where the selection is.
        Row(
            Modifier.matchParentSize().clearAndSetSemantics { }.drawWithContent {
                val (from, pill) = pill()
                val path = Path().apply { addOutline(pill); translate(Offset(from, (size.height - height.toPx()) / 2)) }
                clipPath(path) { this@drawWithContent.drawContent() }
            },
            Arrangement.spacedBy(gap), Alignment.CenterVertically,
        ) { choices.forEach { Box(Modifier.weight(1f), Alignment.Center) { with(it) { content(true) } } } }
    }
}

/** The choices that aren't selected. Each one ends [space] before the selection, wherever that is. */
private fun DrawScope.ground(count: Int, space: Float, height: Float, radius: Dp, from: Float, to: Float, top: Float, color: Color) {
    val step = (size.width + space) / count
    for (i in 0 until count) {
        val start = i * step
        val end = start + step - space
        // What is left of it before and behind the selection.
        for ((a, b) in listOf(start to minOf(end, from - space), maxOf(start, to + space) to end)) {
            val whole = Rect(a, 0f, b, height)
            if (whole.width <= 0.5f) continue
            val left = if (i == 0 && a == start) radius else Corner.joined
            val right = if (i == count - 1 && b == end) radius else Corner.joined
            val shape = Soft(left, right, right, left).createOutline(whole.size, layoutDirection, this)
            // The last bit doesn't end as a line.
            translate(a, top) { drawOutline(shape, color, (whole.width / 10.dp.toPx()).coerceAtMost(1f)) }
            if (from >= end || to <= start) break
        }
    }
}
