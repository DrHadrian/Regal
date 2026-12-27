package com.drhadrian.ratings.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.drhadrian.ratings.R
import com.drhadrian.ratings.hsl
import com.drhadrian.ratings.hueOf
import com.drhadrian.ratings.inkLightness
import com.drhadrian.ratings.shown

/** The colour of a score as a number on the plain page. */
fun inkOf(score: Int, dark: Boolean): Color = hueOf(score).let { Color(hsl(it, if (dark) 62 else 68, inkLightness(it, dark))) }

/** The light in the corner of a title panel. */
fun DrawScope.panelGlow(score: Int, dark: Boolean) {
    val color = Color(hsl(hueOf(score), 42, if (dark) 50 else 45))
    light(color.copy(alpha = if (dark) 0.52f else 0.46f), color.copy(alpha = 0f), Offset(size.width, 0f), Size(size.width * 0.44f, size.height * 0.92f))
}

/** The light behind the large number on the rating card. */
fun DrawScope.halo(score: Int, dark: Boolean) {
    val color = Color(hsl(hueOf(score), 48, if (dark) 50 else 45))
    light(color.copy(alpha = 0.5f), color.copy(alpha = 0f), Offset(size.width * 0.5f, size.height * 0.42f), Size(size.width * 0.58f, size.height * 0.62f))
}

private fun DrawScope.chipGlow(score: Int, dark: Boolean) {
    val color = if (dark) Color(hsl(hueOf(score), 42, 33)) else Color(hsl(hueOf(score), 40, 62))
    light(color.copy(alpha = 0.9f), color.copy(alpha = if (dark) 0.3f else 0.35f), Offset(size.width, size.height), Size(size.width * 1.2f, size.height * 1.5f))
}

/** The two ends of the coloured part of the slider. */
fun fillOf(score: Int, dark: Boolean): Pair<Color, Color> = Color(hsl(hueOf(score), 56, if (dark) 62 else 38)).let { it.copy(alpha = 0.42f) to it.copy(alpha = 0.94f) }

@Composable
@ReadOnlyComposable
fun spoken(score: Int): String = stringResource(R.string.score_spoken, shown(score))

/** A score in a list: a plain coloured number. */
@Composable
fun Number(score: Int, style: TextStyle, modifier: Modifier = Modifier) {
    val said = spoken(score)
    Label(shown(score), style, modifier.widthIn(min = 32.dp).semantics { contentDescription = said }, inkOf(score, LocalLook.current.dark), align = TextAlign.End)
}

enum class ChipSize { Small, Large }

/** A score on a picture. [behind] is the picture. Without a score it is plain glass with some words. */
@Composable
fun Chip(behind: Behind, size: ChipSize, modifier: Modifier = Modifier, score: Int? = null, text: String = score?.let(::shown).orEmpty()) {
    val look = LocalLook.current
    val said = score?.let { spoken(it) } ?: text
    val glass = Modifier.glass(behind, look.chip, Soft(Corner.onPicture), look.chipLine) { if (score != null) chipGlow(score, look.dark) }
    val shape = if (size == ChipSize.Large) Modifier.defaultMinSize(68.dp, 40.dp).then(glass).padding(horizontal = 12.dp) else Modifier.defaultMinSize(48.dp, 28.dp).then(glass).padding(horizontal = 8.dp)
    Box(modifier.semantics(mergeDescendants = true) { contentDescription = said }.then(shape), Alignment.Center) { Label(text, if (size == ChipSize.Large) Type.large else Type.medium) }
}

/** The small chip on a day of the calendar. There can be thirty of them, so it is drawn without a blur of its own. */
@Composable
fun DayChip(score: Int?, modifier: Modifier = Modifier) {
    val look = LocalLook.current
    val shape = Soft(Corner.onSmall)
    val base = if (look.dark) look.page.copy(alpha = 0.78f) else White.copy(alpha = 0.78f)
    Box(modifier.width(36.dp).height(20.dp).clip(shape).background(base).drawBehind { if (score != null) chipGlow(score, look.dark) }.hairline(shape, look.chipLine), Alignment.Center) {
        if (score != null) Label(shown(score), Type.day.fixed()) else Glyph(R.drawable.ic_unrated, Modifier.size(16.dp), look.text)
    }
}
