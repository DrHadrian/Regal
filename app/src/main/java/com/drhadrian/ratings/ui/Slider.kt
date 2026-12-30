package com.drhadrian.ratings.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.drhadrian.ratings.HIGHEST
import com.drhadrian.ratings.R
import com.drhadrian.ratings.shown
import kotlin.math.roundToInt

/**
 * Sets a score by feel. Without a [value] it is an empty line that waits for the first touch.
 * @param inList a finger that moves up or down scrolls the list; only sideways, or a tap, sets the score.
 */
@Composable
fun Slider(value: Int?, label: String, modifier: Modifier, onChange: (Int) -> Unit, inList: Boolean = false) {
    val look = LocalLook.current
    val view = LocalView.current
    val focus = LocalFocusManager.current
    var held by remember { mutableStateOf(false) }
    val handle by animateFloatAsState(if (held) 0.5f else 1f, Motion.color())
    val current by rememberUpdatedState(value)
    val change by rememberUpdatedState { new: Int ->
        if (new != current) {
            view.step(new)
            onChange(new)
        }
    }
    fun PointerInputScope.at(x: Float): Int = 8.dp.toPx().let { end -> ((x - end) / (size.width - 2 * end) * HIGHEST).roundToInt().coerceIn(0, HIGHEST) }
    val touch = if (inList) {
        Modifier.pointerInput(Unit) { detectTapGestures { change(at(it.x)) } }.pointerInput(Unit) {
            detectHorizontalDragGestures({ held = true; change(at(it.x)) }, { held = false }, { held = false }) { finger, _ ->
                finger.consume()
                change(at(finger.position.x))
            }
        }
    } else {
        Modifier.pointerInput(Unit) {
            awaitEachGesture {
                val down = awaitFirstDown()
                down.consume()
                focus.clearFocus()
                held = true
                change(at(down.position.x))
                drag(down.id) {
                    it.consume()
                    change(at(it.position.x))
                }
                held = false
            }
        }
    }
    val said = if (value == null) stringResource(R.string.no_score) else shown(value)
    Box(
        modifier.height(48.dp)
            .semantics {
                contentDescription = label
                stateDescription = said
                progressBarRangeInfo = ProgressBarRangeInfo((value ?: 0) / 10f, 0f..10f, 99)
                setProgress { change((it * 10).roundToInt().coerceIn(0, HIGHEST)); true }
            }
            .then(touch)
            .drawBehind {
                val gap = 6.dp.toPx()
                val width = 4.dp.toPx()
                val top = 12.dp.toPx()
                val track = 24.dp.toPx()
                if (value == null) {
                    translate(0f, top) { drawOutline(Soft(12.dp).createOutline(Size(size.width, track), layoutDirection, this), look.neutral) }
                    return@drawBehind
                }
                val x = gap + value / 100f * (size.width - 2 * gap - width)
                val filled = Size((x - gap).coerceAtLeast(width), track)
                val rest = Size((size.width - x - width - gap).coerceAtLeast(width), track)
                val (from, to) = fillOf(value, look.dark)
                translate(0f, top) {
                    val left = Soft(12.dp, 2.dp, 2.dp, 12.dp).createOutline(filled, layoutDirection, this)
                    drawOutline(left, look.neutral)
                    drawOutline(left, Brush.horizontalGradient(listOf(from, to), 0f, filled.width))
                }
                translate(size.width - rest.width, top) { drawOutline(Soft(2.dp, 12.dp, 12.dp, 2.dp).createOutline(rest, layoutDirection, this), look.track) }
                if (!inList && value <= 90) drawCircle(look.text.copy(alpha = 0.6f), 2.dp.toPx(), Offset(size.width - 12.dp.toPx(), size.height / 2))
                val thick = width * handle
                val rect = Rect(Offset(x + (width - thick) / 2, 4.dp.toPx()), Size(thick, 40.dp.toPx()))
                drawRoundRect(look.text, rect.topLeft, rect.size, CornerRadius(thick / 2))
            },
    )
}
