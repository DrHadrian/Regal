package com.drhadrian.ratings.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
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
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDefaults
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DatePickerState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SelectableDates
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.inset
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.drhadrian.ratings.AppModel
import com.drhadrian.ratings.HIGHEST
import com.drhadrian.ratings.Key
import com.drhadrian.ratings.R
import com.drhadrian.ratings.Rated
import com.drhadrian.ratings.Rating
import com.drhadrian.ratings.Sort
import com.drhadrian.ratings.shown
import com.drhadrian.ratings.typed
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.Locale
import kotlin.math.roundToInt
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
            shift.animateTo(0f, Motion.cardIn())
        } else {
            shift.animateTo(CLOSED, Motion.cardOut())
            last = null
        }
    }
    BackHandler(open) { model.cancel() }
    val name = rating.part?.let { nameOf(it) } ?: rating.title.name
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
    val scope = rememberCoroutineScope()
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
                .pointerInput(Unit) { detectTapGestures { } }
                .pointerInput(Unit) {
                    var way = 0f
                    var began = 0L
                    var last = 0L
                    var ready = false
                    val back = {
                        dragged = false
                        scope.launch { shift.animateTo(0f, Motion.cardIn()) }
                        Unit
                    }
                    detectVerticalDragGestures(
                        onDragStart = { way = 0f; began = 0L; ready = false; dragged = true },
                        onDragCancel = back,
                        onDragEnd = {
                            val fast = way > 40 && way / (last - began).coerceAtLeast(1) > 0.6f
                            if (way > 120 || fast) { dragged = false; save(false) } else back()
                        },
                    ) { change, by ->
                        change.consume()
                        if (began == 0L) began = change.previousUptimeMillis
                        last = change.uptimeMillis
                        way += by / density.density
                        val far = way > 120
                        if (far != ready) {
                            ready = far
                            view.threshold(far)
                        }
                        scope.launch { shift.snapTo(way.coerceAtLeast(0f)) }
                    }
                },
        ) { Content(model, rating, name, dragged, { shift.value }, { save(true) }) }
    }
}

@Composable
private fun BoxScope.Content(model: AppModel, rating: Rating, name: String, dragged: Boolean, shift: () -> Float, onSave: () -> Unit) {
    val look = LocalLook.current
    val today = model.today()
    val view = LocalView.current
    var mode by remember(rating.title.id, rating.part?.id) { mutableStateOf(Mode.Plain) }
    var picking by remember { mutableStateOf(false) }
    val (lower, higher) = remember(model.overview, rating.value, rating.title.id, rating.part?.id) { model.overview.neighbours(rating.value, Key(rating.title.id, rating.part?.id)) }

    Box(Modifier.align(Alignment.TopCenter).padding(top = 12.dp).size(40.dp, 4.dp).clip(Soft(Corner.hairline)).background(look.text.copy(alpha = 0.45f)))
    Hint(rating, dragged, shift)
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
    Box(Modifier.align(Alignment.TopCenter).padding(start = 24.dp, top = 232.dp, end = 24.dp).fillMaxWidth().height(48.dp), Alignment.Center) {
        AnimatedContent(mode, transitionSpec = { Moves.through() using SizeTransform(false) }, contentAlignment = Alignment.Center) { now -> when (now) {
            Mode.Plain -> Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                val day = when_(rating.day, today)
                GreyButton(day, R.drawable.ic_diary, { mode = Mode.Day }, label = stringResource(R.string.change_day, day))
                GreyButton(rating.note.ifBlank { stringResource(R.string.add_note) }, R.drawable.ic_edit, { mode = Mode.Note }, Modifier.weight(1f, false), label = if (rating.note.isBlank()) null else stringResource(R.string.change_note, rating.note))
            }
            Mode.Day -> Segments(listOf(R.string.today, R.string.yesterday, R.string.other_day).map { stringResource(it) }, null, height = 48.dp) {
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
    Press(onSave, Modifier.align(Alignment.TopCenter).padding(start = 24.dp, top = 376.dp, end = 24.dp).fillMaxWidth(), Modifier.fillMaxWidth().height(56.dp), Corner.inCard, color = tint.container) {
        Label(
            stringResource(
                when (rating.sort) {
                    Sort.First -> R.string.save
                    Sort.Change -> R.string.save_change
                    Sort.Again -> R.string.save_again
                },
            ),
            Type.bodySemibold, color = tint.onContainer,
        )
    }
    IconButton(R.drawable.ic_close, stringResource(R.string.close_unsaved), model::cancel, Modifier.align(Alignment.TopEnd).padding(top = 8.dp, end = 8.dp), look.text.copy(alpha = 0.5f))
    if (rating.sort == Sort.Change) IconButton(R.drawable.ic_delete, stringResource(R.string.remove_rating), { view.takeBack(); model.removeEntry() }, Modifier.align(Alignment.TopStart).padding(start = 8.dp, top = 8.dp), look.text.copy(alpha = 0.5f))
    if (picking) DayPicker(rating.day, today, { picking = false }, model::setDay)
}

/** It explains once and goes; while the card is dragged it is clear. Otherwise it says what is being done when there already is a rating. */
@Composable
private fun BoxScope.Hint(rating: Rating, dragged: Boolean, shift: () -> Float) {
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
    val text = when {
        touched && far -> R.string.let_go
        touched && (dragged || !quiet) -> R.string.swipe_to_save
        rating.sort == Sort.Change -> R.string.changing
        rating.sort == Sort.Again -> R.string.another
        else -> null
    }
    val alpha by animateFloatAsState(if (dragged) 1f else 0.65f, Motion.hint())
    Crossfade(text, Modifier.align(Alignment.TopCenter).padding(top = 22.dp).alpha(alpha), Motion.hint()) { if (it != null) Label(stringResource(it), Type.hintRegular) }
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
            jump.animateTo(1.05f, Motion.value())
            jump.animateTo(1f, Motion.value())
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

@Composable
private fun Slider(value: Int, label: String, modifier: Modifier, onChange: (Int) -> Unit) {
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
    val said = shown(value)
    Box(
        modifier.height(48.dp)
            .semantics {
                contentDescription = label
                stateDescription = said
                progressBarRangeInfo = ProgressBarRangeInfo(value / 10f, 0f..10f, 99)
                setProgress { change((it * 10).roundToInt().coerceIn(0, HIGHEST)); true }
            }
            .pointerInput(Unit) {
                val end = 8.dp.toPx()
                val at = { x: Float -> ((x - end) / (size.width - 2 * end) * HIGHEST).roundToInt().coerceIn(0, HIGHEST) }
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
            .drawBehind {
                val gap = 6.dp.toPx()
                val width = 4.dp.toPx()
                val x = gap + value / 100f * (size.width - 2 * gap - width)
                val top = 12.dp.toPx()
                val track = 24.dp.toPx()
                val filled = Size((x - gap).coerceAtLeast(width), track)
                val rest = Size((size.width - x - width - gap).coerceAtLeast(width), track)
                val (from, to) = fillOf(value, look.dark)
                translate(0f, top) {
                    val left = Soft(12.dp, 2.dp, 2.dp, 12.dp).createOutline(filled, layoutDirection, this)
                    drawOutline(left, look.neutral)
                    drawOutline(left, Brush.horizontalGradient(listOf(from, to), 0f, filled.width))
                }
                translate(size.width - rest.width, top) { drawOutline(Soft(2.dp, 12.dp, 12.dp, 2.dp).createOutline(rest, layoutDirection, this), look.track) }
                if (value <= 90) drawCircle(look.text.copy(alpha = 0.6f), 2.dp.toPx(), Offset(size.width - 12.dp.toPx(), size.height / 2))
                val thick = width * handle
                val rect = Rect(Offset(x + (width - thick) / 2, 4.dp.toPx()), Size(thick, 40.dp.toPx()))
                drawRoundRect(look.text, rect.topLeft, rect.size, CornerRadius(thick / 2))
            },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DayPicker(day: LocalDate, today: LocalDate, onClose: () -> Unit, onPick: (LocalDate) -> Unit) {
    val state = remember {
        DatePickerState(
            Locale.ENGLISH, initialSelectedDateMillis = day.atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli(), yearRange = 1950..today.year,
            selectableDates = object : SelectableDates {
                override fun isSelectableDate(utcTimeMillis: Long) = Instant.ofEpochMilli(utcTimeMillis).atZone(ZoneOffset.UTC).toLocalDate() <= today
                override fun isSelectableYear(year: Int) = year <= today.year
            },
        )
    }
    val colors = DatePickerDefaults.colors(containerColor = LocalLook.current.raised)
    DatePickerDialog(
        onClose, {
            SmallButton(stringResource(R.string.choose), {
                state.selectedDateMillis?.let { onPick(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()) }
                onClose()
            }, Modifier.padding(end = 12.dp, bottom = 8.dp))
        }, shape = Soft(Corner.panel), colors = colors,
    ) { DatePicker(state, showModeToggle = false, colors = colors) }
}
