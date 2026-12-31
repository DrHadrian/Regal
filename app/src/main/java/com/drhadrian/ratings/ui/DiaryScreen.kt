package com.drhadrian.ratings.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.drhadrian.ratings.AppModel
import com.drhadrian.ratings.Entry
import com.drhadrian.ratings.Exact
import com.drhadrian.ratings.Kind
import com.drhadrian.ratings.Part
import com.drhadrian.ratings.R
import com.drhadrian.ratings.Row as Happened
import com.drhadrian.ratings.Title
import com.drhadrian.ratings.Which
import com.drhadrian.ratings.shown
import java.time.LocalDate
import java.time.YearMonth

@Composable
fun DiaryScreen(model: AppModel) {
    val look = LocalLook.current
    val behind = rememberBehind()
    var calendar by rememberSaveable { mutableStateOf(false) }
    val sieve = model.sieve(Which.Diary)
    val rows = sieve.diary
    // Without a single entry there is nothing to filter, either.
    val blank = model.overview.diary.isEmpty()
    val used = sieve.filter.used
    val tags = rememberTagRow(used)
    val list = rememberLazyListState()
    val month = rememberLazyListState()
    var before by remember { mutableStateOf(sieve.filter) }
    LaunchedEffect(sieve.filter) {
        if (before != sieve.filter) {
            list.requestScrollToItem(0)
            month.requestScrollToItem(0)
        }
        before = sieve.filter
    }
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().behind(behind, look.page)) {
            when {
                blank || rows.isEmpty() && !used -> Empty(stringResource(R.string.empty_diary), stringResource(R.string.empty_diary_text), Modifier.padding(top = (if (blank) 100 else 152).dp + LocalEdge.current.top), stringResource(R.string.add_something), model::add)
                else -> AnimatedContent(calendar, transitionSpec = { Moves.through() }) { if (it) Calendar(model, rows, month, tags) else DiaryList(model, rows, list, tags) }
            }
        }
        Header(behind, if (blank) 92.dp else 144.dp, if (blank) null else if (calendar) month else if (rows.isEmpty()) null else list, { PageTitle(stringResource(R.string.diary)) }, {
            if (!blank) IconButton(if (calendar) R.drawable.ic_list else R.drawable.ic_grid, stringResource(if (calendar) R.string.show_list else R.string.show_calendar), { calendar = !calendar })
        }, below = if (blank) null else { { KindRow(model, Which.Diary) } })
    }
}

@Composable
private fun DiaryList(model: AppModel, rows: List<Happened>, list: LazyListState, tags: MutableTransitionState<Boolean>) {
    val today = model.today()
    LazyColumn(Modifier.fillMaxSize(), list, contentPadding = PaddingValues(top = 152.dp + LocalEdge.current.top, bottom = endOf(false))) {
        if (tags.needsRoom) item("tags") { TagRow(model, Which.Diary, tags, bottom = 16.dp) }
        if (rows.isEmpty()) item("nothing") { Box(Modifier.animateItem()) { NothingFound() } }
        itemsIndexed(rows, { _, row -> "${row.day} ${row.title.id} ${row.single.id}" }) { i, row ->
            val before = rows.getOrNull(i - 1)
            val month = YearMonth.from(row.day)
            val rough = row.exact != Exact.Day
            val top = if (i == 0) 0.dp else 24.dp
            val heading = Modifier.padding(start = 16.dp, top = top, end = 16.dp, bottom = 4.dp)
            Column(Modifier.animateItem()) {
                if (row.exact == Exact.Year) {
                    if (before?.exact != Exact.Year || before.day != row.day) SectionTitle(stringResource(R.string.some_time_in, "${row.day.year}"), heading)
                } else {
                    if (before == null || before.exact == Exact.Year || YearMonth.from(before.day) != month) SectionTitle(monthName(month, today), heading)
                    if (rough && (before?.exact != Exact.Month || before.day != row.day)) SomeTime(month)
                }
                HappenedRow(model, row, row.day.takeIf { !rough && (before?.day != it || before.exact != Exact.Day) })
            }
        }
    }
}

/** Above everything of a month whose day nobody knows. */
@Composable
private fun SomeTime(month: YearMonth) = Label(stringResource(R.string.some_time_in, monthName(month, month.atDay(1))), Type.labelMedium, Modifier.padding(start = 16.dp, top = 12.dp, end = 16.dp).semantics { heading() }, LocalLook.current.muted)

/** One row of the diary, from what happened. */
@Composable
private fun HappenedRow(model: AppModel, row: Happened, date: LocalDate?, showDate: Boolean = true) {
    val title = row.title
    val score = row.score
    val part = row.part
    val from = "diary ${row.single.id}"
    if (row.group) {
        val count = pluralStringResource(if (title.kind == Kind.Music) R.plurals.tracks else if (part?.isSeason == true) R.plurals.seasons else R.plurals.episodes, row.entries.size, row.entries.size)
        DiaryRow(
            title.picture, title.name, if (score == null) count else stringResource(R.string.average, count, shown(score)), "", {}, date, showDate, true,
            parts = { row.entries.forEach { (entry, one) -> PartLine(model, title, one, entry) } },
        ) {}
    } else {
        val second = when {
            part == null && score == null && title.kind != Kind.Film -> stringResource(R.string.finished, kindName(title.kind))
            part?.isSeason == true -> if (score == null) stringResource(R.string.finished, seasonName(part.season)) else stringResource(R.string.series_season, part.season)
            part == null -> underline(title, model.overview)
            title.kind == Kind.Series -> stringResource(R.string.of_series, title.name, part.number)
            else -> title.name
        }
        DiaryRow(part?.takeIf { it.isSeason }?.picture ?: title.picture, part?.takeIf { !it.isSeason }?.let { nameOf(it) } ?: title.name, second, row.single.note, { model.open(title, from, part?.season?.takeIf { title.kind == Kind.Series }) }, date, showDate, shared = "$from ${title.id}") {
            ScoreOrCircle(aboutName(title, part), score) { model.rate(title, part, row.single) }
        }
    }
}

@Composable
private fun PartLine(model: AppModel, title: Title, part: Part?, entry: Entry) {
    if (part == null) return
    Row(Modifier.pressRow { model.rate(title, part, entry) }.fillMaxWidth().heightIn(min = 48.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
        Label(nameOf(part), Type.body, Modifier.weight(1f))
        val score = entry.score
        if (score != null) Number(score, Type.medium) else Glyph(R.drawable.ic_unrated, color = LocalLook.current.muted)
    }
}

/**
 * Picture, two lines, a note of one line that opens with a tap, and something at the end.
 * A [group] opens its [parts] instead.
 */
@Composable
fun DiaryRow(
    picture: String?, name: String, second: String, note: String, onClick: () -> Unit, date: LocalDate? = null, showDate: Boolean = false, group: Boolean = false, shared: String? = null,
    parts: @Composable () -> Unit = {}, end: @Composable () -> Unit,
) {
    val look = LocalLook.current
    var open by rememberSaveable { mutableStateOf(false) }
    val noted = note.isNotBlank()
    val space: Dp = if (noted) 12.dp else 14.dp
    val turn by animateFloatAsState(if (open) 180f else 0f, Motion.fast())
    val state = stringResource(if (open) R.string.open else R.string.closed)
    Row(Modifier.pressRow { if (group) open = !open else onClick() }.then(if (group) Modifier.semantics { stateDescription = state } else Modifier).fillMaxWidth().padding(start = 16.dp)) {
        if (showDate) {
            // Only the first row of a day says which day it is.
            Column(Modifier.width(32.dp).padding(top = space)) {
                if (date != null) {
                    Label("${date.dayOfMonth}", Type.bodySemibold.fixed())
                    Label(weekday(date), Type.caption.fixed(), color = look.muted)
                }
            }
            Box(Modifier.width(12.dp))
        }
        Picture(picture, name, Modifier.padding(top = if (noted) 12.dp else 8.dp).shared(shared, Corner.inPanel).size(56.dp), Corner.inPanel)
        Column(Modifier.padding(start = 16.dp).weight(1f).heightIn(min = if (noted) 88.dp else 72.dp).divided().animateContentSize(Motion.move()).padding(end = 16.dp, top = space, bottom = space)) {
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Label(name, Type.bodyMedium)
                    Label(second, Type.caption, color = look.muted)
                }
                if (group) Glyph(R.drawable.ic_expand, Modifier.graphicsLayer { rotationZ = turn }, look.muted) else Box(Modifier.height(44.dp).wrapContentSize(unbounded = true)) { end() }
            }
            if (noted) {
                val label = stringResource(if (open) R.string.shorten_note else R.string.whole_note)
                Label(note, Type.caption, Modifier.clickable(remember { MutableInteractionSource() }, null, onClickLabel = label) { open = !open }.fillMaxWidth(), lines = if (open) 20 else 1)
            }
            if (group) AnimatedVisibility(open, enter = fadeIn(Motion.color()), exit = fadeOut(Motion.color())) { Column(Modifier.padding(top = 8.dp)) { parts() } }
        }
    }
}

@Composable
private fun Calendar(model: AppModel, rows: List<Happened>, list: LazyListState, tags: MutableTransitionState<Boolean>) {
    val look = LocalLook.current
    val today = model.today()
    val byDay = remember(rows) { rows.filter { it.exact == Exact.Day }.groupBy { it.day } }
    val rough = remember(rows) { rows.filter { it.exact == Exact.Month }.groupBy { YearMonth.from(it.day) } }
    val first = YearMonth.from(rows.lastOrNull()?.day ?: today)
    val last = YearMonth.from(today)
    var chosen by rememberSaveable { mutableStateOf(today.toString()) }
    val day = LocalDate.parse(chosen)
    val month = YearMonth.from(day)
    val view = LocalView.current
    // Changing the month selects the newest day on which something happened.
    val move = { to: YearMonth -> chosen = (byDay.keys.filter { YearMonth.from(it) == to }.maxOrNull() ?: if (to == last) today else to.atDay(1)).toString() }
    LazyColumn(Modifier.fillMaxSize(), list, contentPadding = PaddingValues(top = 142.dp + LocalEdge.current.top, bottom = endOf(false))) {
        if (tags.needsRoom) item("tags") { TagRow(model, Which.Diary, tags, top = 10.dp, bottom = 6.dp) }
        item("month") {
            Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                SectionTitle(monthName(month, today), Modifier.weight(1f))
                IconButton(R.drawable.ic_left, stringResource(R.string.earlier_month), { view.choose(); move(month.minusMonths(1)) }, enabled = month > first)
                IconButton(R.drawable.ic_right, stringResource(R.string.later_month), { view.choose(); move(month.plusMonths(1)) }, enabled = month < last)
            }
        }
        item("days") {
            AnimatedContent(month, transitionSpec = { Moves.beside(targetState > initialState) }) { shown -> Month(shown, today, byDay, day) { view.choose(); chosen = it.toString() } }
        }
        item("chosen") {
            SectionTitle(dayTitle(day, today), Modifier.padding(start = 16.dp, top = 20.dp, end = 16.dp, bottom = 4.dp))
            if (byDay[day] == null) Label(stringResource(R.string.empty_day), Type.caption, Modifier.padding(horizontal = 16.dp), look.muted)
        }
        val here = byDay[day].orEmpty()
        itemsIndexed(here, { _, row -> "${row.day} ${row.title.id} ${row.single.id}" }) { _, row -> Box(Modifier.animateItem()) { HappenedRow(model, row, null, showDate = false) } }
        // What belongs to this month but to no day of it.
        val some = rough[month].orEmpty()
        if (some.isNotEmpty()) item("some time") { SomeTime(month) }
        itemsIndexed(some, { _, row -> "month ${row.title.id} ${row.single.id}" }) { _, row -> HappenedRow(model, row, null, showDate = false) }
    }
}

/** The weeks of a month, under the names of the days. */
@Composable
private fun Month(month: YearMonth, today: LocalDate, byDay: Map<LocalDate, List<Happened>>, chosen: LocalDate, onChoose: (LocalDate) -> Unit) {
    val look = LocalLook.current
    Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 4.dp), Arrangement.spacedBy(4.dp)) {
        val monday = month.atDay(1).let { it.minusDays((it.dayOfWeek.value - 1).toLong()) }
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            (0L..6L).forEach { Box(Modifier.weight(1f), Alignment.Center) { Label(weekday(monday.plusDays(it)), Type.hintRegular.fixed(), color = look.muted) } }
        }
        generateSequence(monday) { it.plusWeeks(1) }.takeWhile { it <= month.atEndOfMonth() }.forEach { week ->
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                (0L..6L).map(week::plusDays).forEach { date ->
                    if (YearMonth.from(date) == month) Day(date, byDay[date].orEmpty(), date == chosen, date > today, week > today, Modifier.weight(1f)) { onChoose(date) } else Box(Modifier.weight(1f))
                }
            }
        }
    }
}

/** A day: its number, and an upright card with the first thing that happened. Two more look out behind it. */
@Composable
private fun Day(date: LocalDate, rows: List<Happened>, selected: Boolean, ahead: Boolean, weekAhead: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val look = LocalLook.current
    val tint = LocalTint.current
    val spoken = (listOf(longDate(date)) + rows.map { it.title.name }).joinToString(", ")
    if (weekAhead) return Box(modifier.height(24.dp), Alignment.TopCenter) { Label("${date.dayOfMonth}", Type.hintRegular.fixed(), Modifier.padding(top = 4.dp), look.muted) }
    val ground = if (selected) tint.container else look.page
    Press(onClick, modifier, Modifier.fillMaxWidth().height(104.dp), Corner.small, color = if (selected) tint.container else Color.Transparent, label = spoken, selected = selected, enabled = !ahead) {
        val ink = if (selected) tint.onContainer else if (rows.isEmpty()) look.muted else look.text
        Label("${date.dayOfMonth}", (if (selected || rows.isNotEmpty()) Type.hint else Type.hintRegular).fixed(), Modifier.align(Alignment.TopCenter).padding(top = 4.dp), ink)
        if (rows.isEmpty()) {
            if (!ahead) Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 32.dp).size(8.dp).clip(Soft(4.dp)).background(look.track))
        } else {
            Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 4.dp).size(44.dp, 64.dp)) {
                rows.getOrNull(2)?.let { Card(it, 32.dp, 10.dp, Modifier.offset(6.dp, (-10).dp)) }
                rows.getOrNull(1)?.let { Card(it, 38.dp, 12.dp, Modifier.offset(3.dp, (-5).dp), ground) }
                Card(rows[0], 44.dp, Corner.inSmall, Modifier, ground)
                DayChip(rows[0].score, Modifier.align(Alignment.BottomCenter).padding(bottom = 4.dp))
            }
        }
    }
}

/** The picture is larger than its card, so what matters in it can be seen. A line of the [ground] parts it from the card behind it. */
@Composable
private fun Card(row: Happened, width: Dp, radius: Dp, modifier: Modifier, ground: Color? = null) {
    val shape = Soft(radius)
    Box(modifier.size(width, 64.dp)) {
        if (ground != null) Box(Modifier.align(Alignment.Center).requiredSize(width + 2.dp, 66.dp).background(ground, Soft(radius + 1.dp)))
        Box(Modifier.fillMaxSize().clip(shape), Alignment.Center) {
            // Covers are square, posters upright.
            Picture(row.title.picture, row.title.name, Modifier.offset(y = (-2).dp).requiredSize(if (row.title.kind == Kind.Music) 84.dp else 56.dp, 84.dp))
            Box(Modifier.fillMaxSize().hairline(shape, LocalLook.current.hairline))
        }
    }
}
