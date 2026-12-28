package com.drhadrian.ratings.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sign
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/**
 * The selection has two edges that move on their own, like a drop that sticks to its place: the one in front goes first, the other one is pulled after it.
 * Places are counted in entries, so an untouched selection of the second one reaches from 1 to 2.
 */
@Stable
class Follower internal constructor(start: Int, private val count: Int) {
    internal val left = Animatable(start.toFloat(), Float.VectorConverter, 0.001f)
    internal val right = Animatable(start + 1f, Float.VectorConverter, 0.001f)

    /** The one the selection sticks to. */
    var nearest by mutableIntStateOf(start)
        internal set

    /** How far it is stretched beyond its size. */
    internal val stretch: Float get() = (right.value - left.value - 1).coerceIn(0f, 1f)

    /** How much of [index] the selection covers, from 0 to 1. */
    fun on(index: Int): Float = (minOf(right.value, index + 1f) - maxOf(left.value, index.toFloat())).coerceIn(0f, 1f)

    internal suspend fun move(toLeft: Float, toRight: Float) = coroutineScope {
        val forward = toLeft + toRight > left.value + right.value
        launch { left.animateTo(toLeft.coerceIn(0f, count - 1f), if (forward) TRAILING else LEADING) }
        launch { right.animateTo(toRight.coerceIn(1f, count.toFloat()), if (forward) LEADING else TRAILING) }
    }

    internal suspend fun rest(at: Int) = move(at.toFloat(), at + 1f)

    /** A finger at [finger] pulls it: less and less, the further it goes, and the edge behind hardly moves. */
    internal suspend fun pull(finger: Float) {
        val away = finger - nearest - 0.5f
        val by = sign(away) * 0.42f * (1 - exp(-2.4f * abs(away)))
        if (by > 0) move(nearest + by * 0.2f, nearest + 1 + by) else move(nearest + by, nearest + 1 + by * 0.2f)
    }

    private companion object {
        val LEADING = spring(0.85f, 900f, 0.001f)
        val TRAILING = spring(0.9f, 300f, 0.001f)
    }
}

/** How far beyond the middle between two entries a finger goes before the selection lets go of its place. */
private const val STICKS = 0.62f

/**
 * A row of equal choices with one selection that glues itself from one to the next.
 * A finger that moves over the row pulls the selection along, and what it lands on is chosen at once. Tapping works as always.
 * @param radius the corner of the selection, [height] how high it is.
 */
@Composable
fun Following(count: Int, selected: Int, gap: Dp, height: Dp, radius: Dp, onChoose: (Int) -> Unit, modifier: Modifier = Modifier, item: @Composable RowScope.(Int, Follower) -> Unit) {
    val tint = LocalTint.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val follower = remember { Follower(selected, count) }
    var held by remember { mutableStateOf(false) }
    val choose by rememberUpdatedState(onChoose)
    LaunchedEffect(selected, held) {
        if (!held) {
            follower.nearest = selected
            follower.rest(selected)
        }
    }
    Box(
        modifier.pointerInput(count) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                val start = awaitHorizontalTouchSlopOrCancellation(down.id) { change, _ -> change.consume() } ?: return@awaitEachGesture
                held = true
                var pulling: Job? = null
                val move = { x: Float ->
                    val finger = (x / size.width * count).coerceIn(0f, count.toFloat())
                    if (abs(finger - follower.nearest - 0.5f) > STICKS) {
                        follower.nearest = finger.toInt().coerceIn(0, count - 1)
                        view.choose()
                        choose(follower.nearest)
                    }
                    pulling?.cancel()
                    pulling = scope.launch { follower.pull(finger) }
                }
                move(start.position.x)
                horizontalDrag(start.id) {
                    it.consume()
                    move(it.position.x)
                }
                pulling?.cancel()
                held = false
            }
        },
        Alignment.CenterStart,
    ) {
        Box(
            Modifier.matchParentSize().drawBehind {
                val space = gap.toPx()
                val step = (size.width + space) / count
                val from = follower.left.value * step
                val to = follower.right.value * step - space
                // Stretched, it gets a little thinner and its corners a little squarer, as if there was only so much of it.
                val tall = height.toPx() * (1 - 0.14f * follower.stretch)
                val corner = radius * (1 - 0.35f * follower.stretch)
                translate(from, (size.height - tall) / 2) { drawOutline(Soft(corner).createOutline(Size(to - from, tall), layoutDirection, this), tint.container) }
            },
        )
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(gap), Alignment.CenterVertically) { repeat(count) { item(it, follower) } }
    }
}

/** What lies under the selection comes a little closer, like under a lens. */
fun Modifier.lens(follower: Follower, index: Int): Modifier = graphicsLayer {
    val by = 1 + 0.08f * follower.on(index)
    scaleX = by
    scaleY = by
}
