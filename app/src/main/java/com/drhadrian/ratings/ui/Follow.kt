package com.drhadrian.ratings.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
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
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

/** Where the selection is right now: 1.5 lies between the second and the third. */
@Stable
class Follower internal constructor(start: Float) {
    internal val place = Animatable(start)

    /** The one under the selection. */
    val nearest by derivedStateOf { place.value.roundToInt() }

    /** How much of the selection lies on [index], from 0 to 1. */
    fun on(index: Int): Float = (1 - abs(place.value - index)).coerceIn(0f, 1f)
}

/**
 * A row of equal choices with one selection that slides from one to the next.
 * A finger that moves over the row takes the selection along; letting go chooses. Tapping works as always.
 * @param radius the corner of the selection, [height] how high it is.
 */
@Composable
fun Following(count: Int, selected: Int, gap: Dp, height: Dp, radius: Dp, onChoose: (Int) -> Unit, modifier: Modifier = Modifier, item: @Composable RowScope.(Int, Follower) -> Unit) {
    val tint = LocalTint.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val follower = remember { Follower(selected.toFloat()) }
    var held by remember { mutableStateOf(false) }
    val grown by animateFloatAsState(if (held) 1f else 0f, Motion.press())
    val now by rememberUpdatedState(selected)
    val choose by rememberUpdatedState(onChoose)
    LaunchedEffect(selected, held) { if (!held) follower.place.animateTo(selected.toFloat(), Motion.press()) }
    Box(
        modifier.pointerInput(count) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                val at = { x: Float -> (x / size.width * count - 0.5f).coerceIn(0f, count - 1f) }
                val start = awaitHorizontalTouchSlopOrCancellation(down.id) { change, _ -> change.consume() } ?: return@awaitEachGesture
                var under = now
                held = true
                val move = { x: Float ->
                    val to = at(x)
                    if (to.roundToInt() != under) {
                        under = to.roundToInt()
                        view.choose()
                    }
                    // It is pulled along rather than nailed to the finger.
                    scope.launch { follower.place.animateTo(to, spring(0.8f, Spring.StiffnessMediumLow * 2)) }
                }
                move(start.position.x)
                val done = horizontalDrag(start.id) {
                    it.consume()
                    move(it.position.x)
                }
                if (done && under != now) choose(under)
                held = false
            }
        },
        Alignment.CenterStart,
    ) {
        Box(
            Modifier.matchParentSize().layout { measurable, room ->
                val space = gap.roundToPx()
                val width = (room.maxWidth - space * (count - 1)) / count
                val tall = height.roundToPx()
                val pill = measurable.measure(Constraints.fixed(width, tall))
                layout(room.maxWidth, room.maxHeight) { pill.placeWithLayer((follower.place.value * (width + space)).roundToInt(), (room.maxHeight - tall) / 2) {
                    scaleX = 1 + 0.08f * grown
                    scaleY = 1 + 0.08f * grown
                } }
            }.background(tint.container, Soft(radius)),
        )
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(gap), Alignment.CenterVertically) { repeat(count) { item(it, follower) } }
    }
}

/** What lies under the selection comes a little closer, like under a lens. */
fun Modifier.lens(follower: Follower, index: Int): Modifier = graphicsLayer {
    val by = 1 + 0.12f * follower.on(index)
    scaleX = by
    scaleY = by
}
