package com.drhadrian.ratings.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.inset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.drhadrian.ratings.AppModel
import com.drhadrian.ratings.Key
import com.drhadrian.ratings.R
import com.drhadrian.ratings.Rated
import com.drhadrian.ratings.Rating
import com.drhadrian.ratings.Sort
import com.drhadrian.ratings.shown
import com.drhadrian.ratings.typed
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** What the row below the sentence shows. */
private enum class Mode { Plain, Day, Note }

const val CLOSED = 560f

/** The card that rises over every page. [behind] is everything below it, with the bars; [shift] how far it is down, for everybody who moves with it. */
@Composable
fun BoxScope.RatingCard(model: AppModel, behind: Behind, shift: Animatable<Float, AnimationVector1D>) {
    val now = model.rating
    // While it leaves it still shows what it was about.
    var last by remember { mutableStateOf<Rating?>(null) }
    if (now != null) last = now
    val rating = last ?: return
    val open = now != null
    LaunchedEffect(open) {
        if (open) {
            shift.animateTo(0f, Motion.move())
        } else {
            shift.animateTo(CLOSED, Motion.move())
            last = null
        }
    }
    BackHandler(open) { model.cancel() }
    val name = aboutName(rating.title, rating.part)
    val pane = stringResource(R.string.score_for, name)
    val look = LocalLook.current
    val edge = LocalEdge.current
    val density = LocalDensity.current
    val keyboard = with(density) { WindowInsets.ime.getBottom(this).toDp() }
    // The number and the note stay above the keyboard.
    val lift = (keyboard - edge.bottom - 152.dp).coerceAtLeast(0.dp)
    val card = 456.dp + edge.bottom
    val shape = Soft(Corner.screen, Corner.screen, 0.dp, 0.dp)
    var dragged by remember { mutableStateOf(false) }
    val view = LocalView.current
    val save by rememberUpdatedState { always: Boolean ->
        if (always || model.rating?.touched == true) view.confirm()
        model.save(always)
    }
    Tinted(tintFor(model, rating.title)) {
        Box(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(card).offset(y = -lift).graphicsLayer { translationY = shift.value.dp.toPx() }
                .glass(behind, look.card, shape, moved = { shift.value })
                .drawBehind { clipRect(bottom = 280.dp.toPx()) { inset(0f, 0f, 0f, size.height - 280.dp.toPx()) { halo(rating.value, look.dark) } } }
                .semantics { paneTitle = pane }
                .pulledDown(shift, { dragged = it }) { save(false) },
        ) { Content(model, rating, name, dragged, { shift.value }, { save(true) }) }
    }
}

/** A card that follows the finger down and is [onGone] when let go far enough or fast enough. */
@Composable
fun Modifier.pulledDown(shift: Animatable<Float, AnimationVector1D>, onDrag: (Boolean) -> Unit = {}, onGone: () -> Unit): Modifier {
    val scope = rememberCoroutineScope()
    val view = LocalView.current
    val dragged by rememberUpdatedState(onDrag)
    val gone by rememberUpdatedState(onGone)
    return pointerInput(Unit) { detectTapGestures { } }.pointerInput(Unit) {
        var way = 0f
        var began = 0L
        var last = 0L
        var ready = false
        val back = {
            dragged(false)
            scope.launch { shift.animateTo(0f, Motion.move()) }
            Unit
        }
        detectVerticalDragGestures(
            onDragStart = { way = 0f; began = 0L; ready = false; dragged(true) },
            onDragCancel = back,
            onDragEnd = {
                val fast = way > 40 && way / (last - began).coerceAtLeast(1) > 0.6f
                if (way > 120 || fast) { dragged(false); gone() } else back()
            },
        ) { change, by ->
            change.consume()
            if (began == 0L) began = change.previousUptimeMillis
            last = change.uptimeMillis
            way += by / density
            val far = way > 120
            if (far != ready) {
                ready = far
                view.threshold(far)
            }
            scope.launch { shift.snapTo(way.coerceAtLeast(0f)) }
        }
    }
}

@Composable
private fun BoxScope.Content(model: AppModel, rating: Rating, name: String, dragged: Boolean, shift: () -> Float, onSave: () -> Unit) {
    val look = LocalLook.current
    val today = model.today()
    val view = LocalView.current
    var mode by remember(rating.title.id, rating.part?.id) { mutableStateOf(Mode.Plain) }
    var picking by remember { mutableStateOf(false) }
    val step = model.following(rating)

    Box(Modifier.align(Alignment.TopCenter).padding(top = 12.dp).size(40.dp, 4.dp).clip(Soft(Corner.hairline)).background(look.text.copy(alpha = 0.45f)))
    // The next part comes from the side, like the next page of a book, while the card stays.
    AnimatedContent(
        rating, Modifier.align(Alignment.TopCenter).fillMaxWidth().height(212.dp), contentKey = { if (it.trail == null) "card" else it.part?.id ?: "whole" },
        transitionSpec = { Moves.beside((targetState.trail?.size ?: 0) >= (initialState.trail?.size ?: 0)) using SizeTransform(false) },
    ) { one -> Box(Modifier.fillMaxSize()) { Judged(model, one, dragged, shift) } }
    Box(Modifier.align(Alignment.TopCenter).padding(start = 24.dp, top = 232.dp, end = 24.dp).fillMaxWidth().height(48.dp), Alignment.Center) {
        AnimatedContent(mode, transitionSpec = { Moves.through() using SizeTransform(false) }, contentAlignment = Alignment.Center) { now -> when (now) {
            Mode.Plain -> Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                val day = when_(rating.date, today)
                GreyButton(day, R.drawable.ic_diary, { mode = Mode.Day }, label = stringResource(R.string.change_day, day))
                GreyButton(rating.note.ifBlank { stringResource(R.string.add_note) }, R.drawable.ic_edit, { mode = Mode.Note }, Modifier.weight(1f, false), label = if (rating.note.isBlank()) null else stringResource(R.string.change_note, rating.note))
            }
            Mode.Day -> Choose(listOf(R.string.today, R.string.yesterday, R.string.other_day).map { stringResource(it) }) {
                when (it) {
                    0 -> model.setDay(today)
                    1 -> model.setDay(today.minusDays(1))
                    else -> picking = true
                }
                mode = Mode.Plain
            }
            Mode.Note -> NoteField(rating.note, model::setNote, stringResource(R.string.note_hint), focus = true) { mode = Mode.Plain }
        } }
    }
    Row(Modifier.align(Alignment.TopCenter).padding(start = 24.dp, top = 304.dp, end = 24.dp).fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
        Step(R.drawable.ic_minus, stringResource(R.string.lower)) { model.set(rating.value - 1); view.step(rating.value - 1) }
        Slider(rating.value, stringResource(R.string.score_for, name), Modifier.weight(1f), model::set)
        Step(R.drawable.ic_add, stringResource(R.string.higher)) { model.set(rating.value + 1); view.step(rating.value + 1) }
    }
    val tint = LocalTint.current
    Row(Modifier.align(Alignment.TopCenter).padding(start = 24.dp, top = 376.dp, end = 24.dp).fillMaxWidth(), Arrangement.spacedBy(4.dp)) {
        val end = Corner.inCard
        val words = if (step != null || rating.sort == Sort.First) R.string.save else if (rating.sort == Sort.Change) R.string.save_change else R.string.save_again
        Press(onSave, Modifier.weight(1f), Modifier.fillMaxWidth().height(56.dp), end, if (step == null) null else joined(0, 1, end, false), tint.container) { Label(stringResource(words), Type.bodySemibold.fixed(), color = tint.onContainer) }
        if (step != null) Press({ view.confirm(); model.saveAndNext() }, Modifier.weight(2f), Modifier.fillMaxWidth().height(56.dp), end, joined(1, 1, end, false), tint.container) { Label(stringResource(R.string.save_next), Type.bodySemibold.fixed(), color = tint.onContainer) }
    }
    IconButton(R.drawable.ic_close, stringResource(R.string.close_unsaved), model::cancel, Modifier.align(Alignment.TopEnd).padding(top = 8.dp, end = 8.dp), look.text.copy(alpha = 0.5f))
    if (!rating.trail.isNullOrEmpty()) IconButton(R.drawable.ic_left, stringResource(R.string.one_before), model::previous, Modifier.align(Alignment.TopStart).padding(start = 8.dp, top = 8.dp), look.text.copy(alpha = 0.5f))
    else if (rating.sort == Sort.Change) IconButton(R.drawable.ic_delete, stringResource(R.string.remove_rating), { view.takeBack(); model.removeEntry() }, Modifier.align(Alignment.TopStart).padding(start = 8.dp, top = 8.dp), look.text.copy(alpha = 0.5f))
    if (picking) DatePicker(rating.date, today, { picking = false }, model::pick)
}

/** The score and what it is compared with. */
@Composable
private fun BoxScope.Judged(model: AppModel, rating: Rating, dragged: Boolean, shift: () -> Float) {
    val (lower, higher) = remember(model.overview, rating.value, rating.title.id, rating.part?.id) { model.overview.neighbours(rating.value, Key(rating.title.id, rating.part?.id)) }
    Hint(model, rating, dragged, shift)
    if (lower != null) Neighbour(lower, Modifier.align(Alignment.TopStart).padding(start = 24.dp, top = 76.dp))
    if (higher != null) Neighbour(higher, Modifier.align(Alignment.TopEnd).padding(end = 24.dp, top = 76.dp))
    HeroNumber(rating.value, model::set, Modifier.align(Alignment.TopCenter).padding(top = 36.dp).size(236.dp, 152.dp))
    Label(
        when {
            lower != null && higher != null -> stringResource(R.string.between, lower.name, higher.name)
            lower != null -> stringResource(R.string.new_best)
            higher != null -> stringResource(R.string.lowest)
            else -> stringResource(R.string.first_score)
        },
        Type.labelMedium, Modifier.align(Alignment.TopCenter).padding(start = 16.dp, top = 188.dp, end = 16.dp).fillMaxWidth(), align = TextAlign.Center,
    )
}

/** It explains once and goes; while the card is dragged it is clear. Otherwise it says what is being done when there already is a rating. */
@Composable
private fun BoxScope.Hint(model: AppModel, rating: Rating, dragged: Boolean, shift: () -> Float) {
    val touched = rating.touched
    var quiet by remember { mutableStateOf(false) }
    LaunchedEffect(touched) {
        quiet = false
        if (touched) {
            delay(2_500)
            quiet = true
        }
    }
    val far = dragged && shift() > 120
    val part = rating.part
    val named = part != null && !part.isSeason || rating.trail != null
    // Which one of many it is matters more than the hint, so there it only comes with the finger.
    val hint = when {
        touched && far -> R.string.let_go
        touched && (dragged || !quiet && !named) -> R.string.swipe_to_save
        else -> null
    }
    // Of many parts it says which one; there is no page behind the card that would.
    val about = when {
        part != null && rating.trail != null && part.isSeason -> stringResource(R.string.as_a_whole, seasonName(part.season))
        part == null && rating.trail != null -> stringResource(R.string.as_a_whole, rating.title.name)
        part != null && !part.isSeason && rating.sort == Sort.Change && rating.trail == null -> stringResource(R.string.changing_part, nameOf(part))
        part != null && !part.isSeason -> model.line(rating.title, part.season).let { stringResource(R.string.part_of, it.indexOfFirst { one -> one.id == part.id } + 1, it.size, nameOf(part)) }
        rating.sort == Sort.Change -> stringResource(R.string.changing)
        rating.sort == Sort.Again -> stringResource(R.string.another)
        else -> null
    }
    val shown = hint?.let { stringResource(it) } ?: about
    val alpha by animateFloatAsState(if (dragged || named && hint == null) 1f else 0.65f, Motion.quiet())
    Crossfade(shown to (named && hint == null), Modifier.align(Alignment.TopCenter).padding(start = 60.dp, top = if (named) 20.dp else 22.dp, end = 60.dp).alpha(alpha), Motion.quiet()) { (text, strong) ->
        if (text != null) Label(text, (if (strong) Type.label else Type.hintRegular).fixed(1.1f), align = TextAlign.Center)
    }
}

@Composable
private fun Neighbour(rated: Rated, modifier: Modifier) {
    val said = "${rated.name}, ${shown(rated.score)}"
    Column(modifier.semantics(mergeDescendants = true) { contentDescription = said }.width(56.dp), Arrangement.spacedBy(4.dp), Alignment.CenterHorizontally) {
        Picture(rated.picture, rated.name, Modifier.size(56.dp), Corner.inPanel)
        Label(shown(rated.score), Type.small.fixed())
    }
}

/** The number itself can be typed over. */
@Composable
private fun HeroNumber(value: Int, onChange: (Int) -> Unit, modifier: Modifier) {
    val look = LocalLook.current
    val focus = LocalFocusManager.current
    val label = stringResource(R.string.type_score)
    var typing by remember { mutableStateOf<TextFieldValue?>(null) }
    var before by remember { mutableStateOf(value) }
    val jump = remember { Animatable(1f) }
    LaunchedEffect(value) {
        if (before != value && typing == null) {
            jump.animateTo(1.05f, Motion.fast())
            jump.animateTo(1f, Motion.fast())
        }
        before = value
    }
    BasicTextField(
        typing ?: TextFieldValue(shown(value)),
        { new ->
            val text = new.text.trim()
            val score = typed(text)
            if (typing != null && (score != null || text.isEmpty())) {
                typing = new.copy(text = text)
                if (score != null && score != value) onChange(score)
            }
        },
        modifier.graphicsLayer { scaleX = jump.value; scaleY = jump.value }.onFocusChanged {
            if (it.isFocused && typing == null) shown(value).let { text -> typing = TextFieldValue(text, TextRange(0, text.length)) }
            if (!it.isFocused) typing = null
        }.semantics { contentDescription = label },
        textStyle = Type.hero.fixed(1f).copy(color = look.text, textAlign = TextAlign.Center), singleLine = true, cursorBrush = SolidColor(LocalTint.current.accent),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done), keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }),
    )
}

@Composable
private fun Step(icon: Int, label: String, onClick: () -> Unit) {
    val tint = LocalTint.current
    val focus = LocalFocusManager.current
    Press({ focus.clearFocus(); onClick() }, size = Modifier.size(40.dp), radius = 20.dp, color = tint.container, label = label) { Glyph(icon, Modifier.size(20.dp), tint.onContainer) }
}
