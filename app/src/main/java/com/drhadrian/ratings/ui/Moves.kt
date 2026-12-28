@file:OptIn(ExperimentalSharedTransitionApi::class)

package com.drhadrian.ratings.ui

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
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

/** Material's patterns for going from one thing to the next. What moves has the springs of [Motion]; one text always fades out before the next comes. */
object Moves {
    fun <T> grow(): FiniteAnimationSpec<T> = Motion.move()
    private fun <T> gone(): FiniteAnimationSpec<T> = tween(70, easing = LinearEasing)
    private fun <T> there(): FiniteAnimationSpec<T> = tween(150, 50, LinearOutSlowInEasing)

    /** Fade through: between things that have nothing to do with each other. */
    fun through(): ContentTransform = fadeIn(there()) + scaleIn(Motion.move(), 0.92f) togetherWith fadeOut(gone())

    /** Shared axis: between neighbours, like the entries of the bar or two months, or deeper and back. */
    fun beside(forward: Boolean): ContentTransform {
        // About 40 dp on a phone.
        val way = { width: Int -> width / 10 * if (forward) 1 else -1 }
        return slideInHorizontally(Motion.move()) { way(it) } + fadeIn(there()) togetherWith slideOutHorizontally(Motion.move()) { -way(it) } + fadeOut(gone())
    }

    /** The page grows out of the picture that was pressed, and goes back into it. Only one of the two is ever half clear, so their texts don't mix. */
    fun growOut(deeper: Boolean): ContentTransform = if (deeper) fadeIn(tween(90, 60)) togetherWith fadeOut(tween(50, 250)) else EnterTransition.None togetherWith fadeOut(tween(110))

    /** A number that went up comes from below. */
    fun roll(up: Boolean): ContentTransform =
        slideInVertically(Motion.fast()) { if (up) it / 2 else -it / 2 } + fadeIn(there()) togetherWith slideOutVertically(Motion.move()) { if (up) -it / 2 else it / 2 } + fadeOut(gone())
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
