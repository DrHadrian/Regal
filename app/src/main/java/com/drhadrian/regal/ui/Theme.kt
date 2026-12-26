package com.drhadrian.regal.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.drhadrian.regal.R

/** The shelf board, which Material has no role for. */
@Immutable
data class Wood(val front: Color, val top: Color)

val LocalWood = staticCompositionLocalOf { Wood(Dark.board, Dark.boardTop) }

@OptIn(ExperimentalTextApi::class)
private val Onest = FontFamily(
    listOf(400, 500, 700).map { Font(R.font.onest, FontWeight(it), variationSettings = FontVariation.Settings(FontVariation.weight(it))) },
)

/** The narrow face: only for what is printed on sleeves, and for figures. */
private val Barlow = FontFamily(Font(R.font.barlow_500, FontWeight.Medium), Font(R.font.barlow_600, FontWeight.SemiBold), Font(R.font.barlow_700, FontWeight.Bold))

object Printed {
    val count = TextStyle(fontFamily = Barlow, fontWeight = FontWeight.SemiBold, fontSize = 44.sp, lineHeight = 48.sp)
    val figure = TextStyle(fontFamily = Barlow, fontWeight = FontWeight.SemiBold, fontSize = 24.sp, lineHeight = 28.sp)

    /** Its size follows the sleeve, not the phone's text size: the name also stands beside it in normal text. */
    val sleeve = TextStyle(fontFamily = Barlow, fontWeight = FontWeight.Bold)
}

/** The only corners there are: sleeves, small parts, cards, and round. */
object Corner {
    val sleeve = RoundedCornerShape(2.dp)
    val part = RoundedCornerShape(8.dp)
    val card = RoundedCornerShape(16.dp)
}

private val Type = Typography().run {
    fun TextStyle.onest(size: Int, line: Int, weight: FontWeight, spacing: Double = 0.0) = copy(fontFamily = Onest, fontSize = size.sp, lineHeight = line.sp, fontWeight = weight, letterSpacing = spacing.sp)
    copy(
        headlineMedium = headlineMedium.onest(28, 36, FontWeight.Bold, -0.4),
        headlineSmall = headlineSmall.onest(22, 28, FontWeight.Bold),
        titleLarge = titleLarge.onest(22, 28, FontWeight.Bold),
        titleMedium = titleMedium.onest(16, 24, FontWeight.Bold),
        titleSmall = titleSmall.onest(14, 20, FontWeight.Bold),
        bodyLarge = bodyLarge.onest(16, 24, FontWeight.Normal),
        bodyMedium = bodyMedium.onest(14, 20, FontWeight.Normal),
        bodySmall = bodySmall.onest(12, 16, FontWeight.Normal),
        labelLarge = labelLarge.onest(14, 20, FontWeight.Bold),
        labelMedium = labelMedium.onest(12, 16, FontWeight.Medium),
        labelSmall = labelSmall.onest(12, 16, FontWeight.Medium),
    )
}

private val LightColors = lightColorScheme(
    primary = Light.accent, onPrimary = Light.onAccent, primaryContainer = Light.cont, onPrimaryContainer = Light.onCont,
    secondary = Light.accent, onSecondary = Light.onAccent, secondaryContainer = Light.cont, onSecondaryContainer = Light.onCont,
    tertiary = Light.accent, onTertiary = Light.onAccent, tertiaryContainer = Light.cont, onTertiaryContainer = Light.onCont,
    error = Light.error, onError = Light.paper,
    background = Light.paper, onBackground = Light.ink, surface = Light.paper, onSurface = Light.ink, surfaceVariant = Light.paper3, onSurfaceVariant = Light.ink2,
    surfaceContainerLowest = Light.paper, surfaceContainerLow = Light.paper2, surfaceContainer = Light.paper2, surfaceContainerHigh = Light.paper2, surfaceContainerHighest = Light.paper3,
    outline = Light.muted, outlineVariant = Light.rule, inverseSurface = Light.ink, inverseOnSurface = Light.paper, inversePrimary = Dark.accent, surfaceTint = Light.accent,
)

private val DarkColors = darkColorScheme(
    primary = Dark.accent, onPrimary = Dark.onAccent, primaryContainer = Dark.cont, onPrimaryContainer = Dark.onCont,
    secondary = Dark.accent, onSecondary = Dark.onAccent, secondaryContainer = Dark.cont, onSecondaryContainer = Dark.onCont,
    tertiary = Dark.accent, onTertiary = Dark.onAccent, tertiaryContainer = Dark.cont, onTertiaryContainer = Dark.onCont,
    error = Dark.error, onError = Dark.paper,
    background = Dark.paper, onBackground = Dark.ink, surface = Dark.paper, onSurface = Dark.ink, surfaceVariant = Dark.paper3, onSurfaceVariant = Dark.ink2,
    surfaceContainerLowest = Dark.paper, surfaceContainerLow = Dark.paper2, surfaceContainer = Dark.paper2, surfaceContainerHigh = Dark.paper2, surfaceContainerHighest = Dark.paper3,
    outline = Dark.muted, outlineVariant = Dark.rule, inverseSurface = Dark.ink, inverseOnSurface = Dark.paper, inversePrimary = Light.accent, surfaceTint = Dark.accent,
)

/** The phone's own colours are left out on purpose: the shelf always looks the same. */
@Composable
fun RegalTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalWood provides if (dark) Wood(Dark.board, Dark.boardTop) else Wood(Light.board, Light.boardTop)) {
        MaterialTheme(colorScheme = if (dark) DarkColors else LightColors, typography = Type, content = content)
    }
}
