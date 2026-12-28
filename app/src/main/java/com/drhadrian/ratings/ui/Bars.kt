package com.drhadrian.ratings.ui

import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.drhadrian.ratings.Message
import com.drhadrian.ratings.R
import com.drhadrian.ratings.Tab
import com.drhadrian.ratings.Word
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** The free space a list needs below its last item. */
@Composable
fun endOf(addButton: Boolean): Dp = (if (addButton) 176.dp else 112.dp) + LocalEdge.current.bottom

/** Icons only; the selected one fills its whole share of the bar. */
@Composable
fun BoxScope.NavigationBar(behind: Behind, selected: Tab, joined: Boolean, onChoose: (Tab) -> Unit) {
    val look = LocalLook.current
    val tint = LocalTint.current
    val view = LocalView.current
    val corner by animateDpAsState(if (joined) Corner.joined else 0.dp, Motion.corner())
    val line = look.hairline
    Box(
        Modifier.align(Alignment.BottomCenter).fillMaxWidth().glass(behind, look.bar, Soft(corner, corner, 0.dp, 0.dp), Color.Unspecified)
            .drawBehind { drawRect(line, Offset.Zero, Size(size.width, 1.dp.toPx())) }.padding(bottom = LocalEdge.current.bottom),
    ) {
        Following(Tab.entries.size, selected.ordinal, 8.dp, 48.dp, Corner.inPanel, { onChoose(Tab.entries[it]) }, Modifier.padding(horizontal = 16.dp).fillMaxWidth().height(72.dp)) { i, follower ->
            val tab = Tab.entries[i]
            val on = i == follower.nearest
            val (icon, name) = when (tab) {
                Tab.Home -> (if (on) R.drawable.ic_home_on else R.drawable.ic_home) to R.string.home
                Tab.Search -> R.drawable.ic_search to R.string.search
                Tab.Diary -> R.drawable.ic_diary to R.string.diary
                Tab.Library -> (if (on) R.drawable.ic_library_on else R.drawable.ic_library) to R.string.library
            }
            val ink by animateColorAsState(if (on) tint.onContainer else look.text, Motion.color())
            Press({ if (tab != selected) view.choose(); onChoose(tab) }, Modifier.weight(1f).height(72.dp), Modifier.fillMaxWidth().height(48.dp), label = stringResource(name), selected = tab == selected, role = Role.Tab) {
                Crossfade(icon, Modifier.lens(follower, i), Motion.color()) { Glyph(it, color = ink) }
            }
        }
    }
}

/** The one solid button. It lies below the bar, so when it hides it slides behind the glass. */
@Composable
fun BoxScope.AddButton(hidden: Boolean, raised: Boolean, onClick: () -> Unit) {
    val tint = LocalTint.current
    val edge = LocalEdge.current
    val shift by animateDpAsState(if (hidden) 160.dp + edge.bottom else if (raised) (-60).dp else 0.dp, Motion.press())
    val shadow = Black.copy(alpha = 0.18f)
    Press(
        onClick, Modifier.align(Alignment.BottomEnd).padding(end = 16.dp, bottom = 84.dp + edge.bottom).offset { IntOffset(0, shift.roundToPx()) }.dropShadow(Soft(Corner.panel), Shadow(16.dp, shadow, offset = DpOffset(0.dp, 4.dp))),
        Modifier.size(64.dp), Corner.panel, color = tint.accent, label = stringResource(R.string.add_something),
    ) { Glyph(R.drawable.ic_add, Modifier.size(28.dp), tint.onAccent) }
}

/** One word and the way back, joined to the top of the bar. It leaves by itself, or when it is swiped down. */
@Composable
fun BoxScope.MessageStrip(behind: Behind, message: Message?, onGone: (Message) -> Unit) {
    // While it leaves it still shows what it said.
    var last by remember { mutableStateOf<Message?>(null) }
    if (message != null) last = message
    val now = last ?: return
    val look = LocalLook.current
    val edge = LocalEdge.current
    val gone by rememberUpdatedState(onGone)
    val rise = remember(now.id) { Animatable(28f) }
    val clear = remember { Animatable(0f) }
    val view = LocalView.current
    // People who need more time get it from the phone's accessibility settings.
    val patience = LocalContext.current.getSystemService(android.view.accessibility.AccessibilityManager::class.java)?.getRecommendedTimeoutMillis(5_000, android.view.accessibility.AccessibilityManager.FLAG_CONTENT_CONTROLS or android.view.accessibility.AccessibilityManager.FLAG_CONTENT_TEXT) ?: 5_000
    val here = message != null
    LaunchedEffect(now.id, here) {
        if (here) {
            launch { clear.animateTo(1f, Motion.color()) }
            rise.animateTo(0f, Motion.rise())
        } else {
            launch { rise.animateTo(28f, Motion.color()) }
            clear.animateTo(0f, Motion.color())
            last = null
        }
    }
    LaunchedEffect(now.id, here) {
        delay(patience.toLong())
        if (here) gone(now)
    }
    val seam = Frost(look.seam, 24.dp, 1f, 1f)
    // The gap to the bar is frosted as well, so no text shows through it.
    Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 72.dp + edge.bottom).fillMaxWidth().height(12.dp).graphicsLayer { alpha = clear.value }.glass(behind, seam, Soft(0.dp), Color.Unspecified))
    BoxWithConstraints(
        Modifier.align(Alignment.BottomCenter).padding(bottom = 76.dp + edge.bottom).fillMaxWidth().graphicsLayer { translationY = rise.value.dp.toPx(); alpha = clear.value }
            .glass(behind, look.bar, Soft(Corner.strip, Corner.strip, Corner.joined, Corner.joined), moved = { rise.value })
            .pointerInput(now.id) {
                var way = 0f
                detectVerticalDragGestures(onDragStart = { way = 0f }, onDragEnd = { if (way > 12.dp.toPx()) gone(now) }) { _, by -> way += by }
            }.semantics { liveRegion = LiveRegionMode.Polite },
    ) {
        val button = (maxWidth - 32.dp - 24.dp) / 4
        val saved = now.word != Word.NotSaved && now.word != Word.Removed
        Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(horizontal = 16.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            if (saved) Glyph(R.drawable.ic_done, Modifier.size(20.dp))
            Label(
                stringResource(
                    when (now.word) {
                        Word.Saved -> R.string.saved
                        Word.Changed -> R.string.changed
                        Word.NotSaved -> R.string.not_saved
                        Word.Added -> R.string.added
                        Word.Removed -> R.string.removed
                        Word.Seen -> R.string.seen
                        Word.Heard -> R.string.heard
                    },
                ),
                Type.bodyMedium, Modifier.weight(1f),
            )
            val tint = LocalTint.current
            Press({ view.takeBack(); gone(now); now.back() }, size = Modifier.width(button).heightIn(min = 32.dp), radius = Corner.inStrip, color = tint.container) {
                Label(stringResource(if (now.word == Word.NotSaved) R.string.save else R.string.undo), Type.label, color = tint.onContainer)
            }
        }
    }
}

/** The frosted top of a main page. Content scrolls behind it. */
@Composable
fun BoxScope.Header(behind: Behind, height: Dp, title: @Composable () -> Unit, action: @Composable () -> Unit = {}, below: @Composable BoxScope.() -> Unit = {}) {
    val top = LocalEdge.current.top
    Box(Modifier.align(Alignment.TopCenter).fillMaxWidth().glass(behind, LocalLook.current.header, Soft(0.dp), Color.Unspecified).heightIn(min = height + top).padding(top = top)) {
        Box(Modifier.padding(start = 16.dp, top = 40.dp, end = 56.dp)) { title() }
        Box(Modifier.align(Alignment.TopEnd).padding(top = 38.dp, end = 4.dp)) { action() }
        below()
    }
}

@Composable
fun PageTitle(text: String) = Label(text, Type.display.fixed(), Modifier.semantics { heading() })

/** Two halves of one page, side by side. */
@Composable
fun TwoTitles(first: String, second: String, secondOn: Boolean, onChoose: (Boolean) -> Unit) {
    val look = LocalLook.current
    val view = LocalView.current
    Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
        listOf(first to false, second to true).forEach { (name, isSecond) ->
            val on = isSecond == secondOn
            val color by animateColorAsState(if (on) look.text else look.muted, Motion.color())
            Box(Modifier.clickable(remember { MutableInteractionSource() }, null, role = Role.Tab) { if (!on) view.choose(); onChoose(isSecond) }.semantics { this[androidx.compose.ui.semantics.SemanticsProperties.Selected] = on; heading() }) { Label(name, Type.display.fixed(1.1f), color = color) }
        }
    }
}

/** A few joined choices. The selected one is round and tinted, and the selection follows a finger that moves over them. */
@Composable
fun Segments(names: List<String>, selected: Int, modifier: Modifier = Modifier, onChoose: (Int) -> Unit) {
    val look = LocalLook.current
    val tint = LocalTint.current
    val view = LocalView.current
    Following(names.size, selected, 4.dp, 40.dp, 20.dp, onChoose, modifier.fillMaxWidth()) { i, follower ->
        val on = i == follower.nearest
        val ink by animateColorAsState(if (on) tint.onContainer else look.text, Motion.color())
        Press({ if (i != selected) view.choose(); onChoose(i) }, Modifier.weight(1f), Modifier.fillMaxWidth().heightIn(min = 40.dp), 20.dp, joined(i, names.lastIndex, 20.dp, on), selected = i == selected) {
            // The grey makes room for the selection.
            Box(Modifier.matchParentSize().drawBehind { drawRect(look.neutral, alpha = 1 - follower.on(i)) })
            Label(names[i], Type.label.fixed(), Modifier.padding(horizontal = 4.dp), ink)
        }
    }
}

/** The same without a selection: a tap is all it takes. */
@Composable
fun Choose(names: List<String>, onChoose: (Int) -> Unit) {
    val look = LocalLook.current
    val view = LocalView.current
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(4.dp)) {
        names.forEachIndexed { i, name ->
            Press({ view.choose(); onChoose(i) }, Modifier.weight(1f), Modifier.fillMaxWidth().heightIn(min = 48.dp), 24.dp, joined(i, names.lastIndex, 24.dp, false), look.neutral) { Label(name, Type.labelMedium.fixed(), Modifier.padding(horizontal = 4.dp)) }
        }
    }
}

/** Joined parts are only round at the ends of the row, and where they are selected. */
private fun joined(i: Int, last: Int, end: Dp, on: Boolean): (Dp?) -> Soft = { pressed ->
    val left = pressed ?: if (on || i == 0) end else Corner.joined
    val right = pressed ?: if (on || i == last) end else Corner.joined
    Soft(left, right, right, left)
}

/** A plain cover over everything below, for menus and the rating card. */
@Composable
fun BoxScope.Veil(color: Color, label: String, shown: () -> Float = { 1f }, onClick: () -> Unit) {
    Box(Modifier.matchParentSize().graphicsLayer { alpha = shown() }.background(color).clickable(remember { MutableInteractionSource() }, null, onClickLabel = label, onClick = onClick))
}
