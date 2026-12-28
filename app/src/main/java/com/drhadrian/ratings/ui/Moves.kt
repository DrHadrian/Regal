@file:OptIn(ExperimentalSharedTransitionApi::class)

package com.drhadrian.ratings.ui

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.TweenSpec
import androidx.compose.animation.core.animateDp
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Material's patterns for going from one thing to the next. With animations turned off on the phone, everything jumps. */
object Moves {
    /** Material's "emphasized" curve, close enough as one piece. */
    private val emphasized = CubicBezierEasing(0.2f, 0f, 0f, 1f)
    const val GROW = 450

    fun <T> grow(): TweenSpec<T> = tween(GROW, easing = emphasized)

    /** Fade through: between things that have nothing to do with each other, like the entries of the bar. */
    fun through(): ContentTransform = fadeIn(tween(210, 90)) + scaleIn(tween(300, 90, emphasized), 0.94f) togetherWith fadeOut(tween(90, easing = LinearEasing))

    /** Shared axis: between neighbours, like two months, or deeper and back. */
    fun beside(forward: Boolean): ContentTransform {
        // About 30 dp on a phone.
        val way = { width: Int -> width / 14 * if (forward) 1 else -1 }
        return slideInHorizontally(tween(300, easing = emphasized)) { way(it) } + fadeIn(tween(210, 90)) togetherWith slideOutHorizontally(tween(300, easing = emphasized)) { -way(it) } + fadeOut(tween(90, easing = LinearEasing))
    }

    /** The page grows out of the picture that was pressed, and goes back into it. Only one of the two is ever half clear, so their texts don't mix. */
    fun growOut(deeper: Boolean): ContentTransform = if (deeper) fadeIn(tween(160, 90)) togetherWith fadeOut(tween(50, 250)) else EnterTransition.None togetherWith fadeOut(tween(110))

    /** A number that went up comes from below. */
    fun roll(up: Boolean): ContentTransform =
        slideInVertically(tween(300, easing = emphasized)) { if (up) it / 2 else -it / 2 } + fadeIn(tween(210, 60)) togetherWith slideOutVertically(tween(300, easing = emphasized)) { if (up) -it / 2 else it / 2 } + fadeOut(tween(120))
}

/** Where pictures travel from page to page. */
val LocalJourney = compositionLocalOf<SharedTransitionScope?> { null }

/** The page something is on, while pages change. */
val LocalStage = compositionLocalOf<AnimatedVisibilityScope?> { null }

/** Two things with the same [key] on two pages turn into each other. [radius] is the corner here. Without a key it is just itself. */
@Composable
fun Modifier.shared(key: String?, radius: Dp): Modifier {
    val journey = LocalJourney.current
    val stage = LocalStage.current
    if (key == null || journey == null || stage == null) return this
    // The corner opens up while the picture grows into a page without corners.
    val corner by stage.transition.animateDp({ Moves.grow() }) { if (it == EnterExitState.Visible) radius else if (radius == 0.dp) Corner.panel else radius }
    return with(journey) {
        this@shared.sharedBounds(
            rememberSharedContentState(key), stage, enter = fadeIn(tween(150)), exit = fadeOut(tween(150, 150)), boundsTransform = { _, _ -> Moves.grow() },
            resizeMode = SharedTransitionScope.ResizeMode.scaleToBounds(ContentScale.Crop), clipInOverlayDuringTransition = OverlayClip(Soft(corner)),
        )
    }
}
