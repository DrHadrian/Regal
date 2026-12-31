package com.drhadrian.ratings.ui

import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import com.drhadrian.ratings.R

@Composable
fun Label(text: String, style: TextStyle, modifier: Modifier = Modifier, color: Color = LocalLook.current.text, lines: Int = 1, align: TextAlign = TextAlign.Unspecified) {
    BasicText(text, modifier, style.copy(color = color, textAlign = align), overflow = TextOverflow.Ellipsis, maxLines = lines)
}

/** Text in parts of a fixed size grows only up to [most] times with the phone's text size. */
@Composable
fun TextStyle.fixed(most: Float = 1.3f): TextStyle = with(LocalDensity.current) {
    // Android lets large text grow less than small text, so the limit is compared with what really comes out.
    val limit = (fontSize.value * most).dp
    if (fontSize.toDp() <= limit) return this@fixed
    copy(fontSize = limit.toSp(), lineHeight = (lineHeight.value * most).dp.toSp(), letterSpacing = if (letterSpacing.value == 0f) letterSpacing else letterSpacing * (limit / fontSize.toDp()))
}

@Composable
fun Glyph(@DrawableRes icon: Int, modifier: Modifier = Modifier, color: Color = LocalLook.current.text) {
    Image(painterResource(icon), null, modifier.defaultMinSize(24.dp, 24.dp), colorFilter = ColorFilter.tint(color))
}

/** The ring that shows where the keyboard is, just outside of [radius]. */
@Composable
fun Modifier.ring(focused: Boolean, radius: Dp): Modifier {
    if (!focused) return this
    val color = LocalLook.current.text
    return drawBehind {
        val out = 4.dp.toPx()
        translate(-out, -out) { drawOutline(Soft(radius + 4.dp).createOutline(Size(size.width + 2 * out, size.height + 2 * out), layoutDirection, this), color, style = Stroke(2.dp.toPx())) }
    }
}

/**
 * Everything that is pressed like a button: it gets squarer and smaller under the finger and springs back.
 * [size] is what is drawn; the area that reacts is at least 48 dp.
 */
@Composable
fun Press(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Modifier = Modifier,
    radius: Dp = Corner.inPanel,
    shape: ((Dp?) -> Soft)? = null,
    color: Color = Color.Transparent,
    label: String? = null,
    selected: Boolean? = null,
    enabled: Boolean = true,
    role: Role = Role.Button,
    content: @Composable BoxScope.() -> Unit,
) {
    val touch = remember { MutableInteractionSource() }
    val pressed by touch.collectIsPressedAsState()
    val focused by touch.collectIsFocusedAsState()
    val corner by animateDpAsState(if (pressed) Corner.pressed else radius, Motion.fast())
    val scale by animateFloatAsState(if (pressed) 0.95f else 1f, Motion.fast())
    val form = if (shape != null) shape(if (pressed) Corner.pressed else null).moving() else Soft(corner)
    val ground by animateColorAsState(color, Motion.color())
    Box(
        modifier.defaultMinSize(48.dp, 48.dp).clickable(touch, null, enabled, role = role, onClick = onClick).semantics {
            if (label != null) contentDescription = label
            if (selected != null) this.selected = selected
        },
        Alignment.Center,
    ) {
        Box(size.graphicsLayer { scaleX = scale; scaleY = scale }.ring(focused, radius).clip(form).background(ground).grain(touch), Alignment.Center, content = content)
    }
}

/** The same form, but each corner takes its time. */
@Composable
private fun Soft.moving(): Soft {
    val a by animateDpAsState(topStart, Motion.fast())
    val b by animateDpAsState(topEnd, Motion.fast())
    val c by animateDpAsState(bottomEnd, Motion.fast())
    val d by animateDpAsState(bottomStart, Motion.fast())
    return Soft(a, b, c, d)
}

/** Android's own answer to a touch: a wave of light with a fine grain, from where the finger is. It stays inside the shape it is put on. */
@Composable
fun Modifier.grain(touch: InteractionSource, color: Color = LocalLook.current.text): Modifier = indication(touch, ripple(color = color))

/** A tile under the finger only gets a little smaller. Its picture shows the [grain] of the same [touch], but not the text below it. */
@Composable
fun Modifier.pressCard(onClick: () -> Unit, touch: MutableInteractionSource = remember { MutableInteractionSource() }): Modifier {
    val pressed by touch.collectIsPressedAsState()
    val focused by touch.collectIsFocusedAsState()
    val scale by animateFloatAsState(if (pressed) 0.97f else 1f, Motion.fast())
    return graphicsLayer { scaleX = scale; scaleY = scale }.ring(focused, Corner.panel).clickable(touch, null, role = Role.Button, onClick = onClick)
}

/** A row under the finger moves aside and fades. */
@Composable
fun Modifier.pressRow(onClick: () -> Unit): Modifier {
    val touch = remember { MutableInteractionSource() }
    val pressed by touch.collectIsPressedAsState()
    val focused by touch.collectIsFocusedAsState()
    val shift by animateDpAsState(if (pressed) 6.dp else 0.dp, Motion.fast())
    val fade by animateFloatAsState(if (pressed) 0.7f else 1f, Motion.color())
    return clickable(touch, ripple(color = LocalLook.current.text), role = Role.Button, onClick = onClick).graphicsLayer { translationX = shift.toPx(); alpha = fade }.ring(focused, Corner.pressed)
}

/** A tinted button with a word. */
@Composable
fun TintButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, height: Dp = 48.dp, padding: Dp = 24.dp, radius: Dp = Corner.inPanel, style: TextStyle = Type.bodySemibold, fill: Boolean = false, label: String? = null) {
    val tint = LocalTint.current
    val size = Modifier.heightIn(min = height).then(if (fill) Modifier.fillMaxWidth() else Modifier)
    Press(onClick, modifier, size, radius, color = tint.container, label = label) { Label(text, style, Modifier.padding(horizontal = padding, vertical = 4.dp), tint.onContainer) }
}

/** The small button in rows and on the raised card. */
@Composable
fun SmallButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, label: String? = null) = TintButton(text, onClick, modifier, 40.dp, 20.dp, style = Type.label, label = label)

/** Something to switch on, beside the main button. Once it is on, it shrinks to its icon, so there is only one large button in the tint. */
@Composable
fun SwitchButton(text: String, @DrawableRes icon: Int, on: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val look = LocalLook.current
    val tint = LocalTint.current
    val ink by animateColorAsState(if (on) tint.onContainer else look.text, Motion.color())
    val start by animateDpAsState(if (on) 14.dp else 12.dp, Motion.color())
    val end by animateDpAsState(if (on) 14.dp else 16.dp, Motion.color())
    Press(onClick, modifier, Modifier.heightIn(min = 48.dp), Corner.inPanel, color = if (on) tint.container else look.neutral, label = text, selected = on) {
        Row(Modifier.padding(start = start, end = end), verticalAlignment = Alignment.CenterVertically) {
            Glyph(icon, Modifier.size(20.dp), ink)
            AnimatedVisibility(!on, Modifier.weight(1f, false), enter = expandHorizontally(Motion.move()) + fadeIn(Motion.color()), exit = shrinkHorizontally(Motion.move()) + fadeOut(Motion.color())) {
                Label(text, Type.labelMedium.fixed(1.1f), Modifier.padding(start = 8.dp), ink)
            }
        }
    }
}

/** Optional extras are grey. A toggle that is on gets the tint. */
@Composable
fun GreyButton(text: String, @DrawableRes icon: Int, onClick: () -> Unit, modifier: Modifier = Modifier, on: Boolean? = null, start: Dp = 16.dp, end: Dp = 20.dp, radius: Dp = Corner.panel, label: String? = null, style: TextStyle = Type.labelMedium.fixed()) {
    val look = LocalLook.current
    val tint = LocalTint.current
    val ink = if (on == true) tint.onContainer else look.text
    Press(onClick, modifier, Modifier.heightIn(min = 48.dp), radius, color = if (on == true) tint.container else look.neutral, label = label, selected = on) {
        Row(Modifier.padding(start = start, end = end), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            Glyph(icon, Modifier.size(20.dp), ink)
            Label(text, style, Modifier.weight(1f, false), ink)
        }
    }
}

/** An icon on its own; the area that reacts is 48 dp. */
@Composable
fun IconButton(@DrawableRes icon: Int, label: String, onClick: () -> Unit, modifier: Modifier = Modifier, color: Color = LocalLook.current.text, size: Dp = 24.dp, enabled: Boolean = true, selected: Boolean? = null) {
    Press(onClick, modifier.size(48.dp), Modifier.size(48.dp), label = label, enabled = enabled, selected = selected) { Glyph(icon, Modifier.size(size), if (enabled) color else color.copy(alpha = 0.38f)) }
}

/** Nothing was rated yet; pressing it opens the rating card. */
@Composable
fun Unrated(name: String, onClick: () -> Unit, modifier: Modifier = Modifier) = IconButton(R.drawable.ic_unrated, androidx.compose.ui.res.stringResource(R.string.rate_it, name), onClick, modifier, LocalLook.current.muted)

/** A picture that fills its place. While it loads the place is grey; without one it shows the first letter. */
@Composable
fun Picture(url: String?, name: String, modifier: Modifier = Modifier, radius: Dp = 0.dp, focus: Alignment = BiasAlignment(0f, -0.1f)) {
    val look = LocalLook.current
    var missing by remember(url) { mutableStateOf(url == null) }
    val shape = Soft(radius)
    Box((if (radius > 0.dp) modifier.clip(shape) else modifier.clipToBounds()).background(look.neutral), Alignment.Center) {
        if (missing) Label(name.trim().firstOrNull { it.isLetterOrDigit() }?.uppercase() ?: "", Type.title, color = look.muted)
        if (url != null) AsyncImage(url, null, Modifier.fillMaxSize(), onError = { missing = true }, onSuccess = { missing = false }, alignment = focus, contentScale = ContentScale.Crop)
    }
}

/** The name of a group on a page; with [onClick] it opens the whole list. */
@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null) {
    val look = LocalLook.current
    if (onClick == null) {
        Label(text, Type.title, modifier.semantics { heading() })
    } else {
        Row(modifier.clickable(remember { MutableInteractionSource() }, null, role = Role.Button, onClick = onClick).semantics { heading() }, Arrangement.spacedBy(4.dp), Alignment.CenterVertically) {
            Label(text, Type.title, Modifier.weight(1f, false))
            Glyph(R.drawable.ic_right, Modifier.size(20.dp), look.muted)
        }
    }
}

/** The line under a row; it runs from the text to the edge of the screen. */
@Composable
fun Modifier.divided(): Modifier {
    val color = LocalLook.current.divider
    return drawBehind { drawRect(color, Offset(0f, size.height - 1.dp.toPx()), Size(size.width, 1.dp.toPx())) }
}

/** One line with something at the end: tracks, facts, and earlier ratings. */
@Composable
fun LineRow(modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) {
    Row(modifier.fillMaxWidth().heightIn(min = 56.dp).divided().padding(end = 16.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically, content = content)
}

/** How much of something is done: the wave moves, the rest is a straight line. */
@Composable
fun Wave(share: Float, modifier: Modifier = Modifier) {
    val look = LocalLook.current
    val phase by rememberInfiniteTransition().animateFloat(0f, 1f, infiniteRepeatable(tween(2400, easing = LinearEasing), RepeatMode.Restart))
    Canvas(modifier.height(10.dp).clipToBounds()) {
        val length = 32.dp.toPx()
        val done = size.width * share.coerceIn(0f, 1f)
        val middle = size.height / 2
        if (done > 0) {
            // Built from half waves, one more at each side, so that moving it by one length never shows an end.
            val path = Path().apply {
                var x = -length
                moveTo(x, middle)
                var up = true
                while (x < done + length) {
                    quadraticTo(x + length / 4, middle + (if (up) -6 else 6).dp.toPx(), x + length / 2, middle)
                    x += length / 2
                    up = !up
                }
            }
            drawContext.canvas.save()
            drawContext.canvas.clipRect(0f, 0f, done, size.height)
            translate(phase * length, 0f) { drawPath(path, look.text, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)) }
            drawContext.canvas.restore()
        }
        val start = if (done > 0) done + 4.dp.toPx() else 0f
        if (start < size.width) drawRoundRect(look.track, Offset(start, middle - 2.dp.toPx()), Size(size.width - start, 4.dp.toPx()), androidx.compose.ui.geometry.CornerRadius(2.dp.toPx()))
    }
}

/** One line of text in a grey field. */
@Composable
fun NoteField(value: String, onChange: (String) -> Unit, placeholder: String, modifier: Modifier = Modifier, focus: Boolean = false, onDone: () -> Unit = {}) {
    val look = LocalLook.current
    val here = remember { FocusRequester() }
    var had by remember { mutableStateOf(false) }
    var focused by remember { mutableStateOf(false) }
    val manager = LocalFocusManager.current
    val keys = LocalSoftwareKeyboardController.current
    if (focus) LaunchedEffect(Unit) { here.requestFocus() }
    BasicTextField(
        value, { if (it.length <= 280) onChange(it.replace('\n', ' ')) },
        modifier.ring(focused, 24.dp).focusRequester(here).onFocusChanged {
            if (had && !it.isFocused) onDone()
            had = it.isFocused
            focused = it.isFocused
        }.semantics { contentDescription = placeholder },
        textStyle = Type.body.copy(color = look.text), singleLine = true, cursorBrush = SolidColor(LocalTint.current.accent),
        keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences, imeAction = ImeAction.Done), keyboardActions = KeyboardActions(onDone = { keys?.hide(); manager.clearFocus() }),
    ) { field ->
        Box(Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(Soft(Corner.panel)).background(look.neutral).padding(horizontal = 20.dp, vertical = 12.dp), Alignment.CenterStart) {
            if (value.isEmpty()) Label(placeholder, Type.body, color = look.muted)
            field()
        }
    }
}

/** What a page says when there is nothing: what will be here, and how to begin. */
@Composable
fun Empty(title: String, text: String, modifier: Modifier = Modifier, button: String? = null, onClick: () -> Unit = {}) {
    androidx.compose.foundation.layout.Column(modifier.fillMaxWidth().padding(horizontal = 16.dp), Arrangement.spacedBy(4.dp)) {
        Label(title, Type.title, Modifier.semantics { heading() }, lines = 3)
        Label(text, Type.caption, color = LocalLook.current.muted, lines = 6)
        if (button != null) TintButton(button, onClick, Modifier.padding(top = 12.dp))
    }
}

/** The rows that are being waited for: titles with a cover, tracks without a picture, episodes with a wide one. */
enum class Rows(val height: Dp, val picture: Dp) { Titles(72.dp, 56.dp), Tracks(56.dp, 0.dp), Episodes(80.dp, 100.dp) }

/** Grey shapes where rows will be, as large as the rows themselves, so nothing moves when they come. */
@Composable
fun Waiting(rows: Int, modifier: Modifier = Modifier, kind: Rows = Rows.Titles) {
    val look = LocalLook.current
    val breath by rememberInfiniteTransition().animateFloat(1f, 0.45f, infiniteRepeatable(tween(900), RepeatMode.Reverse))
    androidx.compose.foundation.layout.Column(modifier.graphicsLayer { alpha = breath }) {
        repeat(rows) {
            Row(Modifier.fillMaxWidth().height(kind.height).padding(horizontal = 16.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
                if (kind.picture > 0.dp) Box(Modifier.size(kind.picture, 56.dp).clip(Soft(Corner.inPanel)).background(look.neutral))
                androidx.compose.foundation.layout.Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.width(160.dp).height(14.dp).clip(Soft(Corner.hairline)).background(look.neutral))
                    if (kind != Rows.Tracks) Box(Modifier.width(96.dp).height(12.dp).clip(Soft(Corner.hairline)).background(look.neutral))
                }
            }
        }
    }
}
