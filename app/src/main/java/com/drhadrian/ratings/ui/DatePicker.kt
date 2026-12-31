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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import com.drhadrian.ratings.Exact
import com.drhadrian.ratings.R
import com.drhadrian.ratings.When
import java.time.LocalDate
import java.time.Month
import java.time.YearMonth
import java.time.format.TextStyle
import java.util.Locale

/** What the dialog shows: the days of a month, the months of a year, or years. */
private data class Leaf(val exact: Exact, val years: Boolean, val month: YearMonth)

/**
 * A calendar. Above it stands how much of the date is known: whoever forgot the day picks a month or a year instead.
 * The name of the month opens all years, so nobody has to go back month by month.
 */
@Composable
fun DatePicker(date: When, today: LocalDate, onClose: () -> Unit, onPick: (When) -> Unit) {
    val look = LocalLook.current
    val view = LocalView.current
    val now = YearMonth.from(today)
    var chosen by remember { mutableStateOf(date) }
    var leaf by remember { mutableStateOf(Leaf(date.exact, false, YearMonth.from(date.day))) }
    val month = leaf.month
    // Of a year only the year is told, so its list needs no way back to the months.
    val lists = leaf.years || leaf.exact == Exact.Year
    val step = if (leaf.exact == Exact.Month) 12L else 1L
    val words = when (chosen.exact) {
        Exact.Day -> shortDate(chosen.day, today)
        Exact.Month -> monthWords(chosen.day.year, chosen.day.month)
        Exact.Year -> "${chosen.day.year}"
    }
    val go = { to: YearMonth ->
        view.choose()
        leaf = leaf.copy(years = false, month = minOf(to, now))
    }
    Dialog(onClose, DialogProperties(usePlatformDefaultWidth = false)) {
        // Android would darken the page twice as much.
        val window = (LocalView.current.parent as? DialogWindowProvider)?.window
        SideEffect { window?.setDimAmount(0.32f) }
        Column(Modifier.padding(16.dp).widthIn(max = 360.dp).fillMaxWidth().clip(Soft(Corner.panel)).background(look.raised).verticalScroll(rememberScrollState()).padding(top = 20.dp, bottom = 16.dp)) {
            Label(stringResource(R.string.when_was_it), Type.labelMedium, Modifier.padding(horizontal = 24.dp), look.muted)
            Label(words, Type.display.fixed(1.1f), Modifier.padding(start = 24.dp, top = 4.dp, end = 24.dp).semantics { heading() })
            Segments(listOf(R.string.day, R.string.month, R.string.year).map { stringResource(it) }, leaf.exact.ordinal, Modifier.padding(start = 16.dp, top = 12.dp, end = 16.dp)) {
                val exact = Exact.entries[it]
                if (exact != leaf.exact) {
                    // What is on the page is meant; a day is only meant once it is tapped.
                    if (exact != Exact.Day) chosen = When.of(month.year, month.monthValue.takeIf { exact == Exact.Month }, null, today)
                    leaf = Leaf(exact, false, month)
                }
            }
            Row(Modifier.padding(start = 16.dp, top = 8.dp, end = 4.dp).fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                if (lists) {
                    Label(stringResource(R.string.which_year), Type.title.fixed(1.1f), Modifier.weight(1f))
                } else {
                    val name = if (leaf.exact == Exact.Month) "${month.year}" else monthWords(month.year, month.month)
                    Box(Modifier.weight(1f)) {
                        // The ground that is pressed reaches further out, so the text stays in line.
                        Press({ leaf = leaf.copy(years = true) }, Modifier.offset(x = (-12).dp), Modifier.heightIn(min = 48.dp), label = stringResource(R.string.choose_year, name)) {
                            Row(Modifier.padding(horizontal = 12.dp), Arrangement.spacedBy(4.dp), Alignment.CenterVertically) {
                                Label(name, Type.title.fixed(1.1f), Modifier.weight(1f, false))
                                Glyph(R.drawable.ic_down, Modifier.size(20.dp), look.muted)
                            }
                        }
                    }
                    val earlier = if (leaf.exact == Exact.Month) month.year > FIRST else month > YearMonth.of(FIRST, 1)
                    val later = if (leaf.exact == Exact.Month) month.year < now.year else month < now
                    IconButton(R.drawable.ic_left, stringResource(if (leaf.exact == Exact.Month) R.string.earlier_year else R.string.earlier_month), { go(month.minusMonths(step)) }, enabled = earlier)
                    IconButton(R.drawable.ic_right, stringResource(if (leaf.exact == Exact.Month) R.string.later_year else R.string.later_month), { go(month.plusMonths(step)) }, enabled = later)
                }
            }
            AnimatedContent(
                leaf, Modifier.height(328.dp),
                transitionSpec = { if (targetState.exact == initialState.exact && targetState.years == initialState.years) Moves.beside(targetState.month > initialState.month) else Moves.through() },
                contentKey = { if (it.years || it.exact == Exact.Year) "years" else if (it.exact == Exact.Month) "${it.month.year}" else "${it.month}" },
            ) { one ->
                Box(Modifier.padding(start = 16.dp, top = if (one.exact == Exact.Day && !one.years) 4.dp else 8.dp, end = 16.dp)) {
                    when {
                        one.exact == Exact.Year -> Grid((today.year downTo FIRST).toList(), { "$it" }, { it == chosen.day.year }, { true }) {
                            view.choose()
                            chosen = When.of(it, null, null, today)
                            leaf = leaf.copy(month = minOf(month.withYear(it), now))
                        }
                        one.years -> Grid((today.year downTo FIRST).toList(), { "$it" }, { it == one.month.year }, { true }) { go(month.withYear(it)) }
                        one.exact == Exact.Month -> Grid((1..12).toList(), { shortMonth(Month.of(it)) }, { chosen.exact == Exact.Month && YearMonth.from(chosen.day) == one.month.withMonth(it) }, { one.month.withMonth(it) <= now }) {
                            view.choose()
                            chosen = When.of(one.month.year, it, null, today)
                            leaf = leaf.copy(month = one.month.withMonth(it))
                        }
                        else -> Days(one.month, chosen.day.dayOfMonth.takeIf { chosen.exact == Exact.Day && YearMonth.from(chosen.day) == one.month }, today) {
                            view.choose()
                            chosen = When(one.month.atDay(it))
                        }
                    }
                }
            }
            Row(Modifier.padding(start = 24.dp, end = 16.dp).fillMaxWidth(), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
                val tip = when (leaf.exact) {
                    Exact.Day -> R.string.forgot_day
                    Exact.Month -> R.string.any_day_month
                    Exact.Year -> R.string.any_day_year
                }
                Label(stringResource(tip), Type.caption, Modifier.weight(1f), look.muted, lines = 2)
                TintButton(stringResource(R.string.choose), { onPick(chosen); onClose() })
            }
        }
    }
}

private const val FIRST = 1950

private fun fullMonth(month: Month): String = month.getDisplayName(TextStyle.FULL, Locale.ENGLISH)
private fun shortMonth(month: Month): String = month.getDisplayName(TextStyle.SHORT, Locale.ENGLISH)
private fun monthWords(year: Int, month: Month): String = "${fullMonth(month)} $year"

/** Years or months, three in a row. They are joined, because it is always exactly one, and the chosen one is round. */
@Composable
private fun Grid(all: List<Int>, name: (Int) -> String, on: (Int) -> Boolean, possible: (Int) -> Boolean, onChoose: (Int) -> Unit) {
    val look = LocalLook.current
    val tint = LocalTint.current
    LazyVerticalGrid(GridCells.Fixed(3), Modifier.height(292.dp), rememberLazyGridState((all.indexOfFirst(on) - 3).coerceAtLeast(0)), verticalArrangement = Arrangement.spacedBy(4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        itemsIndexed(all) { i, one ->
            val chosen = on(one)
            val can = possible(one)
            val ink = if (chosen) tint.onContainer else look.text
            val round = Corner.inPanel
            val last = all.lastIndex
            val shape = { pressed: Dp? ->
                val corner = { outside: Boolean -> pressed ?: if (chosen || outside) round else Corner.joined }
                Soft(corner(i == 0), corner(i == 2), corner(i == last), corner(i == last - last % 3))
            }
            Press({ onChoose(one) }, Modifier.fillMaxWidth(), Modifier.fillMaxWidth().height(68.dp), round, shape, if (chosen) tint.container else look.neutral, selected = chosen, enabled = can) {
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
        // The days are 44 in a place of 48, so they stand 2 further down than their row.
        Row(Modifier.padding(bottom = 6.dp)) { (0L..6L).forEach { Box(Modifier.weight(1f), Alignment.Center) { Label(weekday(monday.plusDays(it)), Type.hintRegular.fixed(1.1f), color = look.muted) } } }
        generateSequence(monday) { it.plusWeeks(1) }.takeWhile { it <= month.atEndOfMonth() }.forEach { week ->
            Row {
                (0L..6L).map(week::plusDays).forEach { date ->
                    if (YearMonth.from(date) != month) {
                        Box(Modifier.weight(1f).height(48.dp))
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
    Press(onClick, modifier.height(48.dp), Modifier.size(44.dp), Corner.inStrip, color = if (on) tint.container else Color.Transparent, label = longDate(date), selected = on, enabled = can) {
        Label("${date.dayOfMonth}", (if (on) Type.bodySemibold else Type.body).fixed(1.1f), color = if (can) ink else ink.copy(alpha = 0.38f))
    }
}
