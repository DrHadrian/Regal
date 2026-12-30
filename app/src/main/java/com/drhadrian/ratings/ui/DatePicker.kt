package com.drhadrian.ratings.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.drhadrian.ratings.Exact
import com.drhadrian.ratings.R
import com.drhadrian.ratings.When
import java.time.LocalDate
import java.time.Month
import java.time.YearMonth
import java.time.format.TextStyle
import java.util.Locale

/**
 * First the year, then the month, then the day. It can end after any of them: nobody has to know the day of something from years ago.
 * [date] is where it begins; from today it begins with nothing.
 */
@Composable
fun DatePicker(date: When, today: LocalDate, onClose: () -> Unit, onPick: (When) -> Unit) {
    val look = LocalLook.current
    val view = LocalView.current
    val known = date.exact != Exact.Day || date.day < today.minusDays(1)
    var year by remember { mutableStateOf(date.day.year.takeIf { known }) }
    var month by remember { mutableStateOf(date.day.monthValue.takeIf { known && date.exact != Exact.Year }) }
    var day by remember { mutableStateOf(date.day.dayOfMonth.takeIf { known && date.exact == Exact.Day }) }
    var step by remember { mutableStateOf(if (!known) 0 else if (date.exact == Exact.Year) 1 else 2) }
    val chosen = year?.let { When.of(it, month, day, today) }
    val words = when {
        chosen == null -> stringResource(R.string.no_date)
        chosen.exact == Exact.Month -> monthWords(chosen.day.year, chosen.day.month)
        else -> if (chosen.exact == Exact.Year) "$year" else shortDate(chosen.day, today)
    }
    Dialog(onClose, DialogProperties(usePlatformDefaultWidth = false)) {
        Column(Modifier.padding(16.dp).widthIn(max = 360.dp).fillMaxWidth().clip(Soft(Corner.panel)).background(look.raised).verticalScroll(rememberScrollState()).padding(top = 20.dp, bottom = 16.dp)) {
            Label(stringResource(R.string.when_was_it), Type.labelMedium, Modifier.padding(horizontal = 24.dp), look.muted)
            Label(words, Type.display.fixed(1.1f), Modifier.padding(start = 24.dp, top = 4.dp, end = 24.dp).semantics { heading() }, if (chosen == null) look.muted else look.text)
            Segments(
                listOf(year?.toString() ?: stringResource(R.string.year), month?.let { shortMonth(Month.of(it)) } ?: stringResource(R.string.month), day?.toString() ?: stringResource(R.string.day)), step,
                Modifier.padding(start = 16.dp, top = 12.dp, end = 16.dp),
            ) { if (it == 0 || it == 1 && year != null || month != null) step = it }
            AnimatedContent(step, transitionSpec = { Moves.beside(targetState > initialState) }) { now ->
                Column(Modifier.padding(start = 16.dp, top = 8.dp, end = 16.dp).height(348.dp)) {
                    val name = if (now == 0 || year == null) stringResource(R.string.which_year) else if (now == 1 || month == null) "$year" else monthWords(year!!, Month.of(month!!))
                    Box(Modifier.heightIn(min = 48.dp), Alignment.CenterStart) { Label(name, Type.title.fixed(1.1f)) }
                    when (now) {
                        0 -> Grid((today.year downTo 1950).toList(), { "$it" }, { it == year }, { true }) {
                            view.choose()
                            if (it != year) {
                                month = null
                                day = null
                            }
                            year = it
                            step = 1
                        }
                        1 -> Grid((1..12).toList(), { fullMonth(Month.of(it)) }, { it == month }, { YearMonth.of(year ?: today.year, it) <= YearMonth.from(today) }) {
                            view.choose()
                            if (it != month) day = null
                            month = it
                            step = 2
                        }
                        else -> Days(YearMonth.of(year ?: today.year, month ?: 1), day, today) { view.choose(); day = it }
                    }
                }
            }
            Row(Modifier.padding(start = 24.dp, end = 16.dp).fillMaxWidth(), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
                Label(stringResource(if (step == 0) R.string.year_is_enough else if (step == 1) R.string.month_is_enough else R.string.day_can_wait), Type.caption, Modifier.weight(1f), look.muted, lines = 2)
                val tint = LocalTint.current
                Press({ chosen?.let(onPick); onClose() }, size = Modifier.heightIn(min = 48.dp), color = if (chosen != null) tint.container else look.neutral, enabled = chosen != null) {
                    Label(stringResource(R.string.choose), Type.bodySemibold.fixed(1.1f), Modifier.padding(horizontal = 24.dp), if (chosen != null) tint.onContainer else look.text.copy(alpha = 0.38f))
                }
            }
        }
    }
}

private fun fullMonth(month: Month): String = month.getDisplayName(TextStyle.FULL, Locale.ENGLISH)
private fun shortMonth(month: Month): String = month.getDisplayName(TextStyle.SHORT, Locale.ENGLISH)
private fun monthWords(year: Int, month: Month): String = "${fullMonth(month)} $year"

/** Years or months, three in a row. */
@Composable
private fun Grid(all: List<Int>, name: (Int) -> String, on: (Int) -> Boolean, possible: (Int) -> Boolean, onChoose: (Int) -> Unit) {
    val look = LocalLook.current
    val tint = LocalTint.current
    LazyVerticalGrid(GridCells.Fixed(3), Modifier.height(292.dp), rememberLazyGridState((all.indexOfFirst(on) - 3).coerceAtLeast(0)), verticalArrangement = Arrangement.spacedBy(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        items(all) { one ->
            val chosen = on(one)
            val can = possible(one)
            val ink = if (chosen) tint.onContainer else look.text
            Press({ onChoose(one) }, Modifier.fillMaxWidth(), Modifier.fillMaxWidth().height(64.dp), color = if (chosen) tint.container else look.neutral, selected = chosen, enabled = can) {
                Label(name(one), Type.bodySemibold.fixed(1.1f), Modifier.padding(horizontal = 4.dp), if (can) ink else ink.copy(alpha = 0.38f))
            }
        }
    }
}

/** A month like in the diary: the week begins on Monday. */
@Composable
private fun Days(month: YearMonth, chosen: Int?, today: LocalDate, onChoose: (Int) -> Unit) {
    val look = LocalLook.current
    val monday = month.atDay(1).let { it.minusDays((it.dayOfWeek.value - 1).toLong()) }
    Column {
        Row { (0L..6L).forEach { Box(Modifier.weight(1f), Alignment.Center) { Label(weekday(monday.plusDays(it)), Type.hintRegular.fixed(1.1f), color = look.muted) } } }
        generateSequence(monday) { it.plusWeeks(1) }.takeWhile { it <= month.atEndOfMonth() }.forEach { week ->
            Row {
                (0L..6L).map(week::plusDays).forEach { date ->
                    if (YearMonth.from(date) != month) {
                        Box(Modifier.weight(1f).height(46.dp))
                    } else {
                        Day(date, date.dayOfMonth == chosen, date <= today, Modifier.weight(1f)) { onChoose(date.dayOfMonth) }
                    }
                }
            }
        }
    }
}

@Composable
private fun Day(date: LocalDate, on: Boolean, can: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val tint = LocalTint.current
    val ink = if (on) tint.onContainer else LocalLook.current.text
    Press(onClick, modifier.height(46.dp), Modifier.size(44.dp), Corner.inStrip, color = if (on) tint.container else Color.Transparent, label = longDate(date), selected = on, enabled = can) {
        Label("${date.dayOfMonth}", (if (on) Type.bodySemibold else Type.body).fixed(1.1f), color = if (can) ink else ink.copy(alpha = 0.38f))
    }
}
