package com.drhadrian.ratings.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import coil3.SingletonImageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.request.allowHardware
import coil3.size.Size
import coil3.toBitmap
import com.drhadrian.ratings.AppModel
import com.drhadrian.ratings.Kind
import com.drhadrian.ratings.Part
import com.drhadrian.ratings.R
import com.drhadrian.ratings.Tab
import com.drhadrian.ratings.Title
import com.drhadrian.ratings.fourOf
import com.drhadrian.ratings.isOut
import com.drhadrian.ratings.seedOf
import com.drhadrian.ratings.shown
import java.time.LocalDate

/** The tint of a title. It comes from its picture and is worked out once. */
@Composable
fun tintFor(model: AppModel, title: Title?): Tint {
    val look = LocalLook.current
    val context = LocalContext.current
    val id = title?.id
    LaunchedEffect(id, title?.picture, title?.seed == null) {
        if (title == null || title.picture == null || title.seed != null) return@LaunchedEffect
        val request = ImageRequest.Builder(context).data(title.picture).size(Size(64, 64)).allowHardware(false).build()
        val result = SingletonImageLoader.get(context).execute(request) as? SuccessResult ?: return@LaunchedEffect
        val bitmap = result.image.toBitmap()
        val pixels = IntArray(bitmap.width * bitmap.height)
        bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
        seedOf(pixels, bitmap.width)?.let { model.learn(title.id, it) }
    }
    val seed = title?.seed
    return remember(seed, look) { if (seed == null) look.app else tintOf(fourOf(seed, look.dark)) }
}

@Composable
fun DetailScreen(model: AppModel, title: Title, from: String? = null, first: Int? = null) {
    val look = LocalLook.current
    val behind = rememberBehind()
    val overview = model.overview
    val today = model.today()
    val upNext = if (title.kind == Kind.Series) overview.next(title, today) else null
    val seasons = title.seasonNumbers
    // After "Rate all" it is the season that was rated last.
    val turn = model.turn?.takeIf { it.title == title.id }
    var chosen by key(turn?.count ?: 0) { rememberSaveable { mutableStateOf(turn?.season ?: first) } }
    val season = chosen?.takeIf { it in seasons } ?: overview.season(title, today)
    // A series is rated by the season, so everything on this page is about the chosen one.
    val part = if (title.kind == Kind.Series) title.season(season) else null
    var menu by remember { mutableStateOf(false) }
    val history = overview.history(title.id, part?.id)
    val wish = overview.wish(title.id)
    var writing by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().behind(behind, look.page)) {
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = endOf(false))) {
                item("hero") { Hero(model, title, part, from) }
                if (wish != null && (writing || wish.note.isNotBlank())) item("reason") { Reason(wish.note, writing, { writing = true }) { model.setReason(title, it); writing = false } }
                if (title.parts.isEmpty() && model.loading[title.id] == true && title.kind != Kind.Film) item("waiting") {
                    if (title.kind == Kind.Music) Waiting(5, Modifier.padding(top = 8.dp), Rows.Tracks) else Column {
                        EpisodesTitle(emptyList(), 1, null) {}
                        Waiting(4, kind = Rows.Episodes)
                    }
                }
                model.problems[title.id]?.let { problem ->
                    item("problem") { Empty(stringResource(R.string.no_details), problemText(problem), Modifier.padding(top = 24.dp), stringResource(R.string.try_again)) { model.refresh(title.id, true) } }
                }
                if (title.kind == Kind.Music && title.parts.isNotEmpty()) {
                    item("space") { Gap(8) }
                    val nextTrack = overview.nextTrack(title)
                    items(title.parts, { "part ${it.id}" }) { TrackRow(model, title, it, it == nextTrack) }
                } else if (title.parts.isNotEmpty()) {
                    item("episodes") { EpisodesTitle(seasons, season, { model.rateAll(title, season) }.takeIf { model.line(title, season).isNotEmpty() }) { chosen = it } }
                    items(title.parts.filter { it.season == season }, { "part ${it.id}" }) { Box(Modifier.animateItem()) { EpisodeRow(model, title, it, it == upNext, today) } }
                }
                if (history.isNotEmpty()) {
                    item("history") {
                        Row(Modifier.animateItem().padding(top = if (title.kind == Kind.Film) 20.dp else 18.dp, end = 16.dp, bottom = 4.dp).heightIn(min = 40.dp), verticalAlignment = Alignment.CenterVertically) {
                            SectionTitle(stringResource(R.string.your_ratings), Modifier.weight(1f).padding(start = 16.dp))
                            // Changing a rating and rating something once more are two different things.
                            Press({ model.rate(title, part, again = true) }, Modifier.height(40.dp), Modifier.heightIn(min = 40.dp), Corner.panel, color = look.neutral) { Label(stringResource(R.string.rate_again), Type.label, Modifier.padding(horizontal = 16.dp)) }
                        }
                    }
                    items(history, { "rating ${it.id}" }) { entry ->
                        LineRow(Modifier.animateItem().padding(start = 16.dp).pressRow { model.rate(title, part, entry) }) {
                            Label(when_(entry.date, today), Type.body, Modifier.weight(1f))
                            entry.score?.let { Number(it, Type.medium) }
                        }
                    }
                }
                item("about") { About(title, part, overview.seasonScores(title.id), title.kind == Kind.Film && history.isEmpty()) }
            }
        }
        val top = 36.dp + LocalEdge.current.top
        Round(R.drawable.ic_back, stringResource(R.string.back), behind, Modifier.align(Alignment.TopStart).padding(start = 16.dp, top = top), model::back)
        Round(R.drawable.ic_more, stringResource(R.string.more), behind, Modifier.align(Alignment.TopEnd).padding(top = top, end = 16.dp)) { menu = !menu }
        if (menu) {
            BackHandler { menu = false }
            Veil(Color.Transparent, stringResource(R.string.close)) { menu = false }
        }
        // Material's menus open from the corner of their button.
        AnimatedVisibility(
            menu, Modifier.align(Alignment.TopEnd).padding(top = top + 56.dp, end = 16.dp), scaleIn(Motion.fast(), 0.8f, TransformOrigin(1f, 0f)) + fadeIn(Motion.color()), scaleOut(Motion.color(), 0.8f, TransformOrigin(1f, 0f)) + fadeOut(Motion.color()),
        ) { Menu(model, title, part, upNext, behind, Modifier, { writing = true }) { menu = false } }
    }
}

/** A round corner on glass, over the picture. */
@Composable
fun Round(icon: Int, label: String, behind: Behind, modifier: Modifier, onClick: () -> Unit) {
    val look = LocalLook.current
    val touch = remember { MutableInteractionSource() }
    val pressed by touch.collectIsPressedAsState()
    val corner by animateDpAsState(if (pressed) Corner.pressed else Corner.inPanel, Motion.fast())
    val scale by animateFloatAsState(if (pressed) 0.95f else 1f, Motion.fast())
    Box(modifier.size(48.dp).graphicsLayer { scaleX = scale; scaleY = scale }.glass(behind, look.panel, Soft(corner)).clickable(touch, ripple(color = look.text), role = Role.Button, onClick = onClick).semantics { contentDescription = label }, Alignment.Center) { Glyph(icon) }
}

@Composable
private fun Menu(model: AppModel, title: Title, part: Part?, upNext: Part?, behind: Behind, modifier: Modifier, onWrite: () -> Unit, onClose: () -> Unit) {
    val look = LocalLook.current
    val overview = model.overview
    val shadow = Shadow(16.dp, Black.copy(alpha = 0.14f), offset = DpOffset(0.dp, 4.dp))
    Column(modifier.dropShadow(Soft(Corner.panel), shadow).width(232.dp).glass(behind, look.panel, Soft(Corner.panel)).padding(vertical = 8.dp)) {
        val entry = @Composable { icon: Int, text: Int, action: () -> Unit ->
            val touch = remember { MutableInteractionSource() }
            Row(
                Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(touch, ripple(color = look.text), role = Role.Button) { onClose(); action() }.padding(horizontal = 16.dp),
                Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
            ) {
                Glyph(icon)
                Label(stringResource(text), Type.bodyMedium)
            }
        }
        if (model.saved(title.id)) entry(R.drawable.ic_library, R.string.show_in_library) { model.showsLater = overview.wish(title.id) != null; model.choose(Tab.Library) }
        if (overview.wish(title.id) != null) entry(R.drawable.ic_edit, R.string.write_reason, onWrite)
        if (upNext != null) entry(R.drawable.ic_done, R.string.next_seen) { model.tick(title, upNext) }
        if (title.kind != Kind.Film && model.line(title, part?.season).isNotEmpty()) entry(R.drawable.ic_list, if (title.kind == Kind.Music) R.string.rate_all_tracks else R.string.rate_all_episodes) { model.rateAll(title, part?.season) }
        if (overview.own(title.id, part?.id) != null) entry(R.drawable.ic_add, R.string.rate_again) { model.rate(title, part, again = true) }
        if (overview.own(title.id, part?.id) != null) entry(R.drawable.ic_delete, R.string.remove_score) { model.removeScore(title, part) }
        if (model.saved(title.id)) entry(R.drawable.ic_delete, R.string.remove_title) { model.remove(title) }
        entry(R.drawable.ic_search, R.string.look_up_again) { model.refresh(title.id, true) }
    }
}

/** Why it is kept for later. A tap changes it. */
@Composable
private fun Reason(note: String, writing: Boolean, onWrite: () -> Unit, onDone: (String) -> Unit) {
    val place = Modifier.padding(start = 16.dp, top = 24.dp, end = 16.dp)
    if (writing) {
        var text by rememberSaveable { mutableStateOf(note) }
        NoteField(text, { text = it }, stringResource(R.string.reason_hint), place, focus = true) { onDone(text) }
    } else {
        Label(note, Type.body, place.clickable(remember { MutableInteractionSource() }, null, onClickLabel = stringResource(R.string.write_reason), onClick = onWrite).fillMaxWidth(), lines = 6)
    }
}

@Composable
private fun Hero(model: AppModel, title: Title, part: Part?, from: String?) {
    val behind = rememberBehind()
    val height = 440.dp + LocalEdge.current.top
    BoxWithConstraints(Modifier.shared(from?.let { "$it ${title.id}" }, 0.dp).fillMaxWidth().height(height)) {
        val wide = maxWidth
        Box(Modifier.fillMaxSize().clipToBounds().behind(behind, LocalLook.current.raised)) {
            if (title.kind == Kind.Music) {
                // A square cover fills the width and stands on the lower edge.
                val side = maxOf(512.dp, wide, height)
                Picture(title.picture, title.name, Modifier.standing(side))
            } else {
                Crossfade(part?.picture ?: title.picture, animationSpec = Moves.grow()) { Picture(it, title.name, Modifier.fillMaxSize()) }
            }
        }
        Panel(model, title, part, behind)
    }
}

/** A square larger than its place: centred sideways, and standing on the lower edge. */
private fun Modifier.standing(side: Dp): Modifier = layout { measurable, place ->
    val length = side.roundToPx()
    val square = measurable.measure(Constraints.fixed(length, length))
    layout(place.maxWidth, place.maxHeight) { square.place((place.maxWidth - length) / 2, place.maxHeight - length) }
}

@Composable
private fun BoxScope.Panel(model: AppModel, title: Title, part: Part?, behind: Behind) {
    val look = LocalLook.current
    val overview = model.overview
    val today = model.today()
    val score = overview.score(title.id, part?.id)
    val (seen, total) = if (part != null) overview.progress(title, part.season) else overview.heard(title)
    // An album only counts its tracks while it isn't finished.
    val sofar = seen > 0 && (part != null || overview.nextTrack(title) != null)
    val year = part?.released?.let { "${LocalDate.ofEpochDay(it).year}" }
    val line = if (sofar && part == null) heardText(underline(title, overview), seen, total) else if (sofar) progressText(seen, total) else if (part != null && year != null && title.seasonNumbers.size > 1) stringResource(R.string.season_year, part.season, year) else underline(title, overview)
    Box(Modifier.align(Alignment.BottomCenter).padding(16.dp).fillMaxWidth().heightIn(min = 152.dp).glass(behind, look.panel, Soft(Corner.panel)) { if (score != null) panelGlow(score, look.dark) }) {
        Column(Modifier.padding(start = 20.dp, top = 20.dp, end = 16.dp, bottom = 16.dp)) {
            Label(title.name, Type.title, Modifier.padding(end = if (score != null) 96.dp else 4.dp).semantics { heading() })
            Gap(2)
            Label(line, Type.labelMedium, Modifier.padding(end = if (score != null) 96.dp else 4.dp))
            Box(Modifier.height(18.dp)) { if (sofar) Wave(seen.toFloat() / total, Modifier.padding(top = 4.dp).width(200.dp)) }
            if (score != null) {
                Row(Modifier.heightIn(min = 48.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
                    val entry = overview.history(title.id, part?.id).firstOrNull()
                    val count = overview.judged(title, part?.season).size
                    val average = pluralStringResource(if (title.kind == Kind.Music) R.plurals.tracks else R.plurals.episodes, count, count)
                    Label(entry?.note?.ifBlank { null } ?: if (entry != null) ratedWhen(entry.date, today) else stringResource(R.string.average_of, average), Type.caption, Modifier.weight(1f), lines = 2)
                    TintButton(stringResource(if (entry != null) R.string.change else R.string.rate), { model.rate(title, part, entry) })
                }
            } else {
                Choices(model, title, part, outOn(if (part == null) title else title.copy(released = part.released), today))
            }
        }
        if (score != null) {
            Press({ model.rate(title, part, overview.history(title.id, part?.id).firstOrNull()) }, Modifier.align(Alignment.TopEnd).padding(top = 12.dp, end = 8.dp), label = stringResource(R.string.change_score, shown(score))) {
                AnimatedContent(score, transitionSpec = { Moves.roll(targetState > initialState) using SizeTransform(false) }) { Label(shown(it), Type.panel.fixed(1.1f), Modifier.padding(horizontal = 12.dp)) }
            }
        }
    }
}

/** Without a score: keep it, tick it off, or rate it. What isn't out yet can only be kept. */
@Composable
private fun Choices(model: AppModel, title: Title, part: Part?, out: String?) {
    val overview = model.overview
    val view = LocalView.current
    BoxWithConstraints {
        val gap = if (maxWidth < 320.dp) 8.dp else 16.dp
        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), Arrangement.spacedBy(gap), Alignment.CenterVertically) {
            Row(Modifier.weight(1f), Arrangement.spacedBy(gap), Alignment.CenterVertically) {
                val seen = overview.latest(title.id, part?.id)?.let { it.score == null } == true
                GreyButton(stringResource(R.string.later), if (overview.wish(title.id) != null) R.drawable.ic_library_on else R.drawable.ic_library, { view.toggle(overview.wish(title.id) == null); model.wish(title) }, Modifier.weight(1f, false), overview.wish(title.id) != null, 12.dp, 16.dp, Corner.inPanel, style = Type.labelMedium.fixed(1.1f))
                if (out == null) GreyButton(stringResource(if (title.kind == Kind.Music) R.string.heard else R.string.seen), R.drawable.ic_done, { view.toggle(!seen); model.tick(title, part) }, Modifier.weight(1f, false), seen, 12.dp, 16.dp, Corner.inPanel, style = Type.labelMedium.fixed(1.1f))
            }
            if (out == null) TintButton(stringResource(R.string.rate), { model.rate(title, part) }) else Label(out, Type.labelMedium, Modifier.padding(end = 4.dp))
        }
    }
}

/** "Five of eight episodes seen". */
@Composable
private fun progressText(seen: Int, total: Int): String {
    val words = stringArrayResource(R.array.numbers)
    val first = words.getOrNull(seen)?.replaceFirstChar { it.uppercase() } ?: "$seen"
    val second = words.getOrNull(total) ?: "$total"
    return if (seen == total) stringResource(R.string.all_seen, second) else if (words.getOrNull(total) == null) stringResource(R.string.seen_of, "$seen", "$total") else stringResource(R.string.seen_of, first, second)
}

/** "Mara Veld, three of eight tracks heard". */
@Composable
private fun heardText(by: String, heard: Int, total: Int): String {
    val words = stringArrayResource(R.array.numbers)
    // Two words or two figures, never one of each.
    return if (words.getOrNull(total) == null) stringResource(R.string.heard_of, by, "$heard", "$total") else stringResource(R.string.heard_of, by, words[heard], words[total])
}

@Composable
private fun TrackRow(model: AppModel, title: Title, part: Part, next: Boolean) {
    val look = LocalLook.current
    val score = model.overview.score(title.id, part.id)
    Row(Modifier.pressRow { model.rate(title, part) }.fillMaxWidth().padding(start = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        Label("${part.number}", Type.body, Modifier.width(32.dp), look.muted)
        LineRow {
            Label(part.name, Type.body, Modifier.weight(1f).padding(end = 16.dp))
            if (score != null) Number(score, Type.medium) else if (model.overview.seen(title.id, part.id)) Glyph(R.drawable.ic_unrated, color = look.muted) else if (next) SmallButton(stringResource(R.string.rate), { model.rate(title, part) }, Modifier.height(40.dp), label = stringResource(R.string.rate_name, part.name))
        }
    }
}

@Composable
private fun EpisodesTitle(seasons: List<Int>, season: Int, onAll: (() -> Unit)?, onChoose: (Int) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val view = LocalView.current
    Row(Modifier.padding(start = 16.dp, top = 20.dp, end = 16.dp, bottom = 4.dp).fillMaxWidth().heightIn(min = 40.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        SectionTitle(stringResource(R.string.episodes_title), Modifier.weight(1f))
        if (onAll != null) Press(onAll, Modifier.height(40.dp), Modifier.heightIn(min = 40.dp), Corner.panel, color = LocalLook.current.neutral) { Label(stringResource(R.string.rate_all), Type.label.fixed(1.1f), Modifier.padding(horizontal = 16.dp)) }
        if (seasons.size > 1) {
            Box {
                Press({ open = true }, Modifier.height(40.dp), Modifier.heightIn(min = 40.dp), Corner.panel, color = LocalLook.current.neutral) {
                    Row(Modifier.padding(start = 16.dp, end = 12.dp), Arrangement.spacedBy(4.dp), Alignment.CenterVertically) {
                        Label(seasonName(season), Type.label.fixed(1.1f))
                        Glyph(R.drawable.ic_down, Modifier.size(20.dp))
                    }
                }
                SeasonMenu(open, seasons, season, { open = false }) { open = false; view.choose(); onChoose(it) }
            }
        }
    }
}

/**
 * It floats in a window of its own, where nothing lies behind that could be blurred, so it is plain.
 * @param atStart it opens from the corner where its button begins, not from where it ends.
 */
@Composable
internal fun SeasonMenu(open: Boolean, seasons: List<Int>, season: Int, onClose: () -> Unit, atStart: Boolean = false, onChoose: (Int) -> Unit) {
    val look = LocalLook.current
    val tint = LocalTint.current
    val shadow = Shadow(16.dp, Black.copy(alpha = 0.14f), offset = DpOffset(0.dp, 4.dp))
    val state = remember { MutableTransitionState(false) }
    state.targetState = open
    if (state.isIdle && !state.currentState && !open) return
    val corner = TransformOrigin(if (atStart) 0f else 1f, 0f)
    Popup(if (atStart) Alignment.TopStart else Alignment.TopEnd, onDismissRequest = onClose, properties = PopupProperties(focusable = true)) { AnimatedVisibility(
        state, Modifier.padding(24.dp).offset(x = if (atStart) (-24).dp else 24.dp, y = (-24).dp), scaleIn(Motion.fast(), 0.7f, corner) + fadeIn(Motion.color()), scaleOut(Motion.color(), 0.8f, corner) + fadeOut(Motion.color()),
    ) {
        Column(Modifier.dropShadow(Soft(Corner.panel), shadow).background(look.raised, Soft(Corner.panel)).hairline(Soft(Corner.panel), look.hairline).width(168.dp).heightIn(max = 320.dp).verticalScroll(rememberScrollState()).padding(8.dp)) {
            seasons.forEach { Press({ onChoose(it) }, Modifier.fillMaxWidth(), Modifier.fillMaxWidth().heightIn(min = 48.dp), color = if (it == season) tint.container else Color.Transparent, selected = it == season) { Label(seasonName(it), Type.bodyMedium, color = if (it == season) tint.onContainer else look.text) } }
        }
    } }
}

/** Seen episodes show their score, the next one the button; swiping to the left ticks one off. */
@Composable
private fun EpisodeRow(model: AppModel, title: Title, part: Part, next: Boolean, today: LocalDate) {
    val look = LocalLook.current
    val seen = model.overview.seen(title.id, part.id)
    val score = model.overview.score(title.id, part.id)
    val out = part.isOut(today)
    val released = part.released
    // Whoever ticked off the whole season has seen this one, too.
    val known = seen || model.overview.done(title, part.season)
    Swiped(stringResource(R.string.seen), { model.tick(title, part) }, enabled = out && !known) {
        val row = if (out) Modifier.pressRow { model.rate(title, part) } else Modifier
        Row(row.fillMaxWidth().padding(start = 16.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
            Picture(part.picture ?: title.picture, part.name, Modifier.size(100.dp, 56.dp), Corner.inPanel)
            Row(Modifier.weight(1f).heightIn(min = 80.dp).divided().padding(end = 16.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
                Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
                    Label(nameOf(part), Type.bodyMedium)
                    Label(
                        when {
                            known -> stringResource(R.string.seen)
                            !out && released != null -> stringResource(R.string.out, shortDate(LocalDate.ofEpochDay(released), today))
                            next -> stringResource(R.string.up_next)
                            else -> stringResource(R.string.not_seen)
                        },
                        Type.caption, color = look.muted,
                    )
                }
                if (score != null) Number(score, Type.medium) else if (seen) Unrated(nameOf(part), { model.rate(title, part) }, Modifier.offset(x = 12.dp)) else if (next) SmallButton(stringResource(R.string.rate), { model.rate(title, part) }, label = stringResource(R.string.rate_name, nameOf(part)))
            }
        }
    }
}

@Composable
private fun DetailTitle(text: String, first: Boolean) = SectionTitle(text, Modifier.padding(start = 16.dp, top = if (first) 26.dp else 24.dp, end = 16.dp, bottom = 10.dp))

@Composable
private fun About(title: Title, season: Part?, scores: List<Int>, first: Boolean) {
    val date = if (season != null) season.released ?: title.released.takeIf { title.seasonNumbers.first() == season.season } else title.released
    val released = date?.let { longDate(LocalDate.ofEpochDay(it)) } ?: if (season == null || title.seasonNumbers.size == 1) title.year?.toString() else null
    val text = title.seasons.find { it.number == season?.season }?.about?.ifBlank { null } ?: title.about
    val rows = listOf(
        when (title.kind) {
            Kind.Music -> R.string.label to title.label
            Kind.Film -> R.string.director to title.by
            Kind.Series -> R.string.network to title.by
        },
        R.string.length to (if (season == null) lengthOf(title) else lengthOf(title, season.season)).orEmpty(), R.string.released to released.orEmpty(),
        // The library shows a series with the average of its seasons.
        R.string.all_seasons to if (scores.size > 1) stringResource(R.string.on_average, shown(Math.round(scores.average()).toInt())) else "",
    ).filter { it.second.isNotBlank() }
    if (text.isBlank() && rows.isEmpty()) return
    Column {
        DetailTitle(stringResource(R.string.about), first)
        if (text.isNotBlank()) Label(text, Type.body, Modifier.padding(end = 16.dp, start = 16.dp, bottom = 12.dp), lines = Int.MAX_VALUE)
        rows.forEach { (name, words) ->
            LineRow(Modifier.padding(start = 16.dp).semantics(mergeDescendants = true) { }) {
                Label(stringResource(name), Type.body, Modifier.width(112.dp), LocalLook.current.muted)
                Label(words, Type.body, Modifier.weight(1f))
            }
        }
    }
}
