package com.drhadrian.ratings.ui

import android.graphics.Bitmap
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.RenderEffect
import android.graphics.Shader
import androidx.compose.foundation.background
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.neverEqualPolicy
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.random.Random

/** What lies behind a pane of glass, and where. */
@Stable
class Behind(internal val layer: GraphicsLayer) {
    internal var place by mutableStateOf<LayoutCoordinates?>(null, neverEqualPolicy())
}

@Composable
fun rememberBehind(): Behind {
    val layer = rememberGraphicsLayer()
    return remember(layer) { Behind(layer) }
}

/** Marks what glass above it lets through. It needs a background of its own, and the glass must not be inside it. */
fun Modifier.behind(behind: Behind, page: Color): Modifier = this
    .onGloballyPositioned { behind.place = it }
    .graphicsLayer { }
    .drawWithContent {
        behind.layer.record { this@drawWithContent.drawContent() }
        drawLayer(behind.layer)
    }
    .background(page)

/**
 * A pane of frosted glass. The order is fixed: blur, colour, brightness, veil, fill, [glow], hairline.
 * @param line the hairline inside the edge; [Color.Unspecified] for none.
 * @param shown how much of it there is; without any, what lies behind is simply seen.
 * @param moved reads whatever moves this pane without laying it out again, so that what lies behind stays in its place.
 */
@Composable
fun Modifier.glass(behind: Behind, frost: Frost, shape: Shape, line: Color = LocalLook.current.hairline, moved: () -> Unit = {}, shown: () -> Float = { 1f }, glow: DrawScope.() -> Unit = {}): Modifier {
    val pane = rememberGraphicsLayer()
    val density = LocalDensity.current
    val dark = LocalLook.current.dark
    val effect = remember(frost, density, dark) { with(density) { frostEffect(frost.blur.toPx(), frost, dark).asComposeRenderEffect() } }
    var here by remember { mutableStateOf<LayoutCoordinates?>(null, neverEqualPolicy()) }
    return this
        .onGloballyPositioned { here = it }
        .clip(shape)
        .drawBehind {
            moved()
            val part = shown()
            if (part <= 0f) return@drawBehind
            val from = behind.place?.takeIf { it.isAttached }
            // In this pane's own measure, also while a page grows or shrinks.
            val shift = if (from == null) Offset.Zero else here?.takeIf { it.isAttached }?.localPositionOf(from, Offset.Zero) ?: Offset.Zero
            pane.renderEffect = effect
            pane.alpha = part
            pane.record { translate(shift.x, shift.y) { drawLayer(behind.layer) } }
            drawLayer(pane)
            drawRect(frost.fill, alpha = part)
            glow()
            // Real frosted glass is never quite even. This also keeps the soft light from showing steps.
            drawRect(GRAIN, alpha = 0.045f * part, blendMode = BlendMode.Overlay)
        }
        .hairline(shape, line)
}

/** One line of one dp just inside the edge. */
fun Modifier.hairline(shape: Shape, color: Color, width: Dp = 1.dp): Modifier = if (color == Color.Unspecified) this else drawBehind {
    // Half of the line lies outside and is cut off by the shape.
    drawOutline(shape.createOutline(size, layoutDirection, this), color, style = Stroke(width.toPx() * 2))
}

/** A fine, even noise, always the same. */
private val GRAIN: Brush by lazy {
    val side = 128
    val random = Random(7)
    val pixels = IntArray(side * side) { if (random.nextBoolean()) White.toArgb() else Black.toArgb() }
    val noise = Bitmap.createBitmap(pixels, side, side, Bitmap.Config.ARGB_8888)
    ShaderBrush(ImageShader(noise.asImageBitmap(), TileMode.Repeated, TileMode.Repeated))
}

private fun frostEffect(sigma: Float, frost: Frost, dark: Boolean): RenderEffect {
    val matrix = ColorMatrix().apply {
        setSaturation(frost.saturation)
        postConcat(ColorMatrix().apply { setScale(frost.brightness, frost.brightness, frost.brightness, 1f) })
    }
    // Android wants a radius, the design has the standard deviation.
    val radius = ((sigma - 0.5f) / 0.57735f).coerceAtLeast(0.1f)
    val pane = RenderEffect.createColorFilterEffect(ColorMatrixColorFilter(matrix), RenderEffect.createBlurEffect(radius, radius, Shader.TileMode.CLAMP))
    val limit = frost.limit ?: return pane
    // White or black, and the denser the further the brightness is beyond the limit.
    val (slope, start) = veil(limit, dark)
    val tone = if (dark) 0f else 255f
    val veil = ColorMatrix(floatArrayOf(0f, 0f, 0f, 0f, tone, 0f, 0f, 0f, 0f, tone, 0f, 0f, 0f, 0f, tone, slope * LUMA_RED, slope * LUMA_GREEN, slope * LUMA_BLUE, 0f, start * 255))
    return RenderEffect.createBlendModeEffect(pane, RenderEffect.createColorFilterEffect(ColorMatrixColorFilter(veil), pane), android.graphics.BlendMode.SRC_ATOP)
}

/** The veil's density is the first number times the brightness, plus the second. */
internal fun veil(limit: Float, dark: Boolean): Pair<Float, Float> = if (dark) 1 / limit to -1f else -1 / (1 - limit) to limit / (1 - limit)

/** Light that fades from [inner] at [center] to [outer] at the edge of an ellipse, and stays [outer] beyond. */
fun DrawScope.light(inner: Color, outer: Color, center: Offset, radius: Size) {
    if (radius.width <= 0 || radius.height <= 0) return
    withTransform({
        translate(center.x, center.y)
        scale(radius.width, radius.height, Offset.Zero)
    }) {
        drawRect(Brush.radialGradient(listOf(inner, outer), Offset.Zero, 1f), Offset(-20f, -20f), Size(40f, 40f))
    }
}
