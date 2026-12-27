package com.drhadrian.ratings.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.TweenSpec
import androidx.compose.animation.core.tween
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.drhadrian.ratings.Four
import com.drhadrian.ratings.R
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin

/** Everything that can be pressed or is selected; on the page of a title it comes from its picture. */
@Immutable
data class Tint(val accent: Color, val onAccent: Color, val container: Color, val onContainer: Color)

fun tintOf(four: Four) = Tint(Color(four.accent), Color(four.onAccent), Color(four.container), Color(four.onContainer))

/** Frosted glass: what lies behind is blurred, its colour and brightness changed, and [fill] laid on top. */
@Immutable
data class Frost(val fill: Color, val blur: Dp, val saturation: Float, val brightness: Float)

@Immutable
data class Look(
    val dark: Boolean,
    val page: Color,
    val raised: Color,
    /** Optional extras and unselected parts. */
    val neutral: Color,
    val track: Color,
    val text: Color,
    /** Second lines. Not on glass. */
    val muted: Color,
    val hairline: Color,
    val divider: Color,
    val scrim: Color,
    val panel: Frost,
    val header: Frost,
    val bar: Frost,
    val card: Frost,
    val chip: Frost,
    val chipLine: Color,
    val seam: Color,
    val app: Tint,
)

private val LightLook = Look(
    dark = false, page = Light.page, raised = Light.raised, neutral = Light.text.copy(alpha = 0.07f), track = Light.text.copy(alpha = 0.14f), text = Light.text, muted = Light.muted,
    hairline = Light.text.copy(alpha = 0.08f), divider = Light.divider, scrim = Light.text.copy(alpha = 0.12f),
    panel = Frost(Light.glass.copy(alpha = 0.44f), 24.dp, 1.6f, 1.12f), header = Frost(Light.glass.copy(alpha = 0.46f), 24.dp, 1.6f, 1.12f),
    bar = Frost(Light.glass.copy(alpha = 0.34f), 24.dp, 1.6f, 1.12f), card = Frost(Light.glass.copy(alpha = 0.46f), 28.dp, 1.6f, 1.12f),
    chip = Frost(Light.glass.copy(alpha = 0.5f), 7.dp, 0.55f, 1.3f), chipLine = White.copy(alpha = 0.6f), seam = Light.glass.copy(alpha = 0.5f),
    app = Tint(Light.accent, Light.onAccent, Light.container, Light.onContainer),
)

private val DarkLook = Look(
    dark = true, page = Dark.page, raised = Dark.raised, neutral = White.copy(alpha = 0.1f), track = White.copy(alpha = 0.18f), text = Dark.text, muted = Dark.muted,
    hairline = White.copy(alpha = 0.1f), divider = Dark.divider, scrim = Black.copy(alpha = 0.2f),
    panel = Frost(Dark.panel.copy(alpha = 0.4f), 24.dp, 1.6f, 0.72f), header = Frost(Dark.page.copy(alpha = 0.42f), 24.dp, 1.6f, 0.72f),
    bar = Frost(Dark.bar.copy(alpha = 0.36f), 24.dp, 1.6f, 0.72f), card = Frost(Dark.raised.copy(alpha = 0.44f), 28.dp, 1.6f, 0.72f),
    chip = Frost(Dark.page.copy(alpha = 0.4f), 7.dp, 0.55f, 0.6f), chipLine = White.copy(alpha = 0.26f), seam = Dark.page.copy(alpha = 0.5f),
    app = Tint(Dark.accent, Dark.onAccent, Dark.container, Dark.onContainer),
)

internal fun lookFor(dark: Boolean) = if (dark) DarkLook else LightLook

val LocalLook = staticCompositionLocalOf { LightLook }
val LocalTint = staticCompositionLocalOf { LightLook.app }

/** The room the phone's own bars need: [top] is what goes beyond the free space above every title, [bottom] lies below our bar. */
@Immutable
data class Edge(val top: Dp, val bottom: Dp)

val LocalEdge = staticCompositionLocalOf { Edge(0.dp, 0.dp) }

@OptIn(ExperimentalTextApi::class)
private val Roboto = FontFamily(listOf(400, 500, 600, 700).map { Font(R.font.roboto, FontWeight(it), variationSettings = FontVariation.Settings(FontVariation.weight(it))) })

/** The text sizes of the design system. Figures are equally wide, so values don't jump. */
object Type {
    private fun style(size: Int, line: Int, weight: Int, spacing: Double = 0.0) = TextStyle(
        fontFamily = Roboto, fontSize = size.sp, lineHeight = line.sp, fontWeight = FontWeight(weight), letterSpacing = spacing.sp, fontFeatureSettings = "tnum",
        platformStyle = PlatformTextStyle(includeFontPadding = false), lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None),
    )

    val display = style(36, 44, 700, -0.36)
    val title = style(22, 28, 700, -0.22)
    val body = style(16, 24, 400)
    val bodyMedium = style(16, 24, 500)
    val bodySemibold = style(16, 24, 600)
    val label = style(14, 20, 600)
    val labelMedium = style(14, 20, 500)
    val caption = style(14, 20, 400)
    val hint = style(12, 16, 600)
    val hintRegular = style(12, 16, 400)
    val hero = style(136, 152, 700, -6.8)
    val panel = style(44, 60, 700, -0.88)
    val large = style(22, 28, 700, -0.22)
    val medium = style(16, 24, 700)
    val small = style(14, 20, 700)
    val day = style(12, 20, 700)
}

/** Corners: inner = outer - thickness / 2, beginning with the screen (design system, "Shape"). */
object Corner {
    val screen = 40.dp
    val panel = 32.dp
    val inCard = 28.dp
    val onPicture = 28.dp
    val inPanel = 24.dp
    val strip = 28.dp
    val inStrip = 22.dp
    val joined = 8.dp
    val hairline = 2.dp
    val pressed = 12.dp

    /** The second beginning, for a day in the calendar. */
    val small = 16.dp
    val inSmall = 14.dp
    val onSmall = 12.dp
}

/** The soft corner curve: a superellipse with the exponent 2^1.5. Radii that don't fit shrink together, as in CSS. */
@Immutable
data class Soft(val topStart: Dp, val topEnd: Dp = topStart, val bottomEnd: Dp = topStart, val bottomStart: Dp = topStart) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val rtl = layoutDirection == LayoutDirection.Rtl
        var (a, b, c, d) = with(density) { listOf(topStart, topEnd, bottomEnd, bottomStart).map { it.toPx().coerceAtLeast(0f) } }
        if (rtl) {
            a = b.also { b = a }
            c = d.also { d = c }
        }
        if (a <= 0 && b <= 0 && c <= 0 && d <= 0 || size.minDimension <= 0) return Outline.Rectangle(androidx.compose.ui.geometry.Rect(0f, 0f, size.width, size.height))
        val fit = minOf(1f, size.width / maxOf(a + b, c + d, 1f), size.height / maxOf(a + d, b + c, 1f))
        a *= fit
        b *= fit
        c *= fit
        d *= fit
        val w = size.width
        val h = size.height
        val path = Path()
        // Clockwise; every point lies r * (1 - u) from one edge and r * (1 - v) from the other.
        path.moveTo(0f, a)
        CURVE.forEach { (u, v) -> path.lineTo(a * (1 - u), a * (1 - v)) }
        CURVE.forEach { (u, v) -> path.lineTo(w - b * (1 - v), b * (1 - u)) }
        CURVE.forEach { (u, v) -> path.lineTo(w - c * (1 - u), h - c * (1 - v)) }
        CURVE.forEach { (u, v) -> path.lineTo(d * (1 - v), h - d * (1 - u)) }
        path.close()
        return Outline.Generic(path)
    }

    private companion object {
        val POWER = 2 / 2.0.pow(1.5)

        /** From (1, 0) to (0, 1): how far a point is out, seen from the middle of the corner. */
        val CURVE = (0..24).map { i ->
            val angle = i / 24.0 * PI / 2
            cos(angle).coerceAtLeast(0.0).pow(POWER).toFloat() to sin(angle).pow(POWER).toFloat()
        }
    }
}

/** How things move: they overshoot once and settle. Fades never overshoot. With animations turned off, everything jumps. */
object Motion {
    private val bounce = CubicBezierEasing(0.3f, 1.7f, 0.5f, 1f)
    private val sheetIn = CubicBezierEasing(0.2f, 1.2f, 0.4f, 1f)
    private val leave = CubicBezierEasing(0.42f, 0f, 1f, 1f)
    private val fade = CubicBezierEasing(0.25f, 0.1f, 0.25f, 1f)

    fun <T> press(): TweenSpec<T> = tween(350, easing = bounce)
    fun <T> pressCard(): TweenSpec<T> = tween(400, easing = bounce)
    fun <T> color(): TweenSpec<T> = tween(200, easing = fade)
    fun <T> hint(): TweenSpec<T> = tween(250, easing = fade)
    fun <T> value(): TweenSpec<T> = tween(300, easing = bounce)
    fun <T> cardIn(): TweenSpec<T> = tween(450, easing = sheetIn)
    fun <T> cardOut(): TweenSpec<T> = tween(300, easing = leave)
    fun <T> rise(delay: Int = 0): TweenSpec<T> = tween(550, delay, bounce)
    fun <T> corner(): TweenSpec<T> = tween(300, easing = fade)
}

/** The phone's own colours are left out on purpose: the tint comes from the pictures. Material's roles are only filled for its date picker. */
@Composable
fun RatingsTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    val look = lookFor(dark)
    val tint = look.app
    val base = if (dark) darkColorScheme() else lightColorScheme()
    val scheme = base.copy(
        primary = tint.accent, onPrimary = tint.onAccent, primaryContainer = tint.container, onPrimaryContainer = tint.onContainer,
        secondary = tint.accent, onSecondary = tint.onAccent, secondaryContainer = tint.container, onSecondaryContainer = tint.onContainer,
        background = look.page, onBackground = look.text, surface = look.page, onSurface = look.text, surfaceVariant = look.raised, onSurfaceVariant = look.muted,
        surfaceContainerLowest = look.page, surfaceContainerLow = look.raised, surfaceContainer = look.raised, surfaceContainerHigh = look.raised, surfaceContainerHighest = look.raised,
        outline = look.muted, outlineVariant = look.divider,
    )
    CompositionLocalProvider(LocalLook provides look, LocalTint provides tint) { MaterialTheme(colorScheme = scheme, content = content) }
}

/** Gives a page its own tint and lets it blend over. */
@Composable
fun Tinted(tint: Tint, content: @Composable () -> Unit) {
    val accent by animateColorAsState(tint.accent, Motion.color())
    val onAccent by animateColorAsState(tint.onAccent, Motion.color())
    val container by animateColorAsState(tint.container, Motion.color())
    val onContainer by animateColorAsState(tint.onContainer, Motion.color())
    CompositionLocalProvider(LocalTint provides Tint(accent, onAccent, container, onContainer), content = content)
}
