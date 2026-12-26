package com.drhadrian.regal.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldColors
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.drhadrian.regal.MOST
import com.drhadrian.regal.R

/** The one margin at both sides of every screen. */
val Side = 16.dp

@Composable
fun Glyph(@DrawableRes id: Int, size: Dp = 24.dp, description: String? = null) = Icon(painterResource(id), description, Modifier.size(size))

@Composable
fun Act(@DrawableRes icon: Int, label: String, size: Dp = 24.dp, onClick: () -> Unit) = IconButton(onClick) { Glyph(icon, size, label) }

/** "22 albums", with the actions of the screen at the right. */
@Composable
fun Count(number: Int, label: String, actions: @Composable RowScope.() -> Unit = {}) {
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(start = Side, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(Modifier.weight(1f).semantics(mergeDescendants = true) { heading() }, Arrangement.spacedBy(8.dp)) {
            Text("$number", Modifier.alignByBaseline(), style = Printed.count)
            Text(label, Modifier.alignByBaseline(), style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        actions()
    }
}

/** The way back, an optional title, and the actions of the page. */
@Composable
fun Top(onBack: () -> Unit, title: String? = null, actions: @Composable RowScope.() -> Unit = {}) {
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Act(R.drawable.ic_back, stringResource(R.string.back), onClick = onBack)
        Text(title.orEmpty(), Modifier.weight(1f).padding(start = 4.dp).then(if (title == null) Modifier else Modifier.semantics { heading() }), style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
        actions()
    }
}

/** The thin board everything stands on. */
@Composable
fun Board(modifier: Modifier = Modifier) {
    val wood = LocalWood.current
    Column(modifier.fillMaxWidth().shadow(4.dp).height(12.dp).background(wood.front)) {
        Box(Modifier.fillMaxWidth().height(4.dp).background(wood.top))
    }
}

/** One little vinyl: filled, or an empty place for one. */
@Composable
private fun Vinyl(on: Boolean, size: Dp, ground: Color) {
    val color = MaterialTheme.colorScheme.primary
    val line = MaterialTheme.colorScheme.outline
    Canvas(Modifier.size(size)) {
        val r = this.size.minDimension / 2
        val large = size > 20.dp
        if (on) {
            drawCircle(color, r)
            if (large) for (groove in listOf(0.74f, 0.55f)) drawCircle(ground.copy(alpha = 0.5f), r * groove, style = Stroke(1.dp.toPx()))
            drawCircle(ground, r * if (large) 0.15f else 0.28f)
        } else {
            val width = (if (large) 1.5.dp else 1.25.dp).toPx()
            drawCircle(line, r - width / 2, style = Stroke(width))
            drawCircle(line, r * if (large) 0.15f else 0.22f)
        }
    }
}

@Composable
fun vinylsText(count: Int): String = if (count == 0) stringResource(R.string.word_0) else stringResource(R.string.vinyls_of, count)

/** What a number of vinyls means. */
@Composable
fun word(count: Int): String = stringResource(
    when (count) {
        1 -> R.string.word_1
        2 -> R.string.word_2
        3 -> R.string.word_3
        4 -> R.string.word_4
        5 -> R.string.word_5
        else -> R.string.word_0
    },
)

/** A rating to look at. */
@Composable
fun Vinyls(count: Int, modifier: Modifier = Modifier, size: Dp = 16.dp, gap: Dp = 4.dp, ground: Color = MaterialTheme.colorScheme.background) {
    val label = vinylsText(count)
    Row(modifier.semantics(mergeDescendants = true) { contentDescription = label }, Arrangement.spacedBy(gap)) {
        repeat(MOST) { Vinyl(it < count, size, ground) }
    }
}

/** A rating to give: five vinyls, large enough for a thumb. Tapping the same one again takes it back. */
@Composable
fun RateVinyls(count: Int, modifier: Modifier = Modifier, ground: Color = MaterialTheme.colorScheme.surfaceContainer, onRate: (Int) -> Unit) {
    val haptics = LocalHapticFeedback.current
    Row(modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
        for (n in 1..MOST) {
            val label = "${vinylsText(n)}, ${word(n)}"
            Box(
                Modifier.size(64.dp).clip(CircleShape).selectable(n == count, role = Role.RadioButton) {
                    haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                    onRate(n)
                }.semantics { contentDescription = label },
                Alignment.Center,
            ) { Vinyl(n <= count, 56.dp, ground) }
        }
    }
}

/** Facts in a row, divided by thin lines. */
@Composable
fun Figures(facts: List<Pair<String, String>>, modifier: Modifier = Modifier) {
    Row(modifier) {
        facts.forEachIndexed { i, (label, value) ->
            if (i > 0) {
                Spacer(Modifier.width(16.dp))
                Box(Modifier.width(1.dp).height(48.dp).background(MaterialTheme.colorScheme.outlineVariant))
                Spacer(Modifier.width(16.dp))
            }
            Column(Modifier.semantics(mergeDescendants = true) {}) {
                Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                Text(value, style = Printed.figure, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** A button in a joined pair: round on the outside, nearly square where they meet. */
@Composable
fun RowScope.JoinedButton(text: String, first: Boolean, modifier: Modifier = Modifier, @DrawableRes icon: Int? = null, main: Boolean = !first, enabled: Boolean = true, onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val shape = if (first) RoundedCornerShape(28.dp, 8.dp, 8.dp, 28.dp) else RoundedCornerShape(8.dp, 28.dp, 28.dp, 8.dp)
    Button(
        onClick, modifier.weight(1f).heightIn(min = 56.dp), enabled, shape,
        ButtonDefaults.buttonColors(containerColor = if (main) colors.primary else colors.surfaceContainerHighest, contentColor = if (main) colors.onPrimary else colors.onSurface),
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
    ) {
        if (icon != null) {
            Glyph(icon, 20.dp)
            Spacer(Modifier.width(8.dp))
        }
        Text(text, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** The two buttons at the bottom of a page. */
@Composable
fun Buttons(modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) = Row(modifier.fillMaxWidth().background(MaterialTheme.colorScheme.background).padding(start = Side, end = Side, top = 8.dp, bottom = 16.dp), Arrangement.spacedBy(4.dp), content = content)

@Composable
fun Heading(text: String, modifier: Modifier = Modifier) = Text(text, modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium)

/** Nothing here, or something went wrong, and what to do about it. */
@Composable
fun Message(title: String, modifier: Modifier = Modifier, body: String? = null, action: String? = null, onAction: () -> Unit = {}) {
    Column(modifier.fillMaxSize().padding(32.dp), Arrangement.spacedBy(8.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
        Text(title, Modifier.semantics { heading() }, style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        if (body != null) Text(body, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        if (action != null) TextButton(onAction) { Text(action) }
    }
}

@Composable
fun fieldColors(): TextFieldColors = TextFieldDefaults.colors()

/** One text to write: a note, or the line of a mix. */
@Composable
fun NoteDialog(title: String, text: String, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var written by rememberSaveable { mutableStateOf(text) }
    AlertDialog(
        onDismiss,
        title = { Text(title, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        text = { TextField(written, { written = it.take(2_000) }, Modifier.fillMaxWidth(), minLines = 3, colors = fieldColors()) },
        confirmButton = { TextButton({ onSave(written); onDismiss() }) { Text(stringResource(R.string.save)) } },
        dismissButton = { TextButton(onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}
