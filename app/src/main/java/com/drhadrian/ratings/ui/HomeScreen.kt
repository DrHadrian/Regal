package com.drhadrian.ratings.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.drhadrian.ratings.AppModel
import com.drhadrian.ratings.Entry
import com.drhadrian.ratings.Part
import com.drhadrian.ratings.R
import com.drhadrian.ratings.Tab
import com.drhadrian.ratings.Title
import com.drhadrian.ratings.Watching
import java.time.LocalDate
import java.time.YearMonth
import kotlinx.coroutines.delay

@Composable
fun HomeScreen(model: AppModel) {
    val look = LocalLook.current
    val behind = rememberBehind()
    val list = rememberLazyListState()
    val overview = model.overview
    val today = model.today()
    val suggestion = overview.unrated(today)
    val watching = overview.watching(today)
    val listening = overview.listening()
    val best = overview.best(today.year)
    val month = YearMonth.from(today)
    val monthly = overview.rated(month)
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().behind(behind, look.page)) {
            LazyColumn(Modifier.fillMaxSize(), list, contentPadding = PaddingValues(top = 100.dp + LocalEdge.current.top, bottom = endOf(true)), verticalArrangement = Arrangement.spacedBy(24.dp)) {
                if (suggestion == null && watching.isEmpty() && listening.isEmpty() && best.isEmpty() && monthly.isEmpty()) {
                    item { Empty(stringResource(R.string.empty_home), stringResource(R.string.empty_home_text), button = stringResource(R.string.add_something), onClick = model::add) }
                }
                suggestion?.let { (title, part, entry) ->
                    item("suggestion") { Rising(0) { Suggestion(title, aboutName(title, part), whenFinished(entry, today), { model.open(title, "suggestion", part?.season) }) { model.rate(title, part) } } }
                }
                if (watching.isNotEmpty()) {
                    item("watching") {
                        Rising(0) {
                            Group(stringResource(R.string.still_watching), { model.choose(Tab.Library) }) {
                                LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    items(watching, { it.title.id }) { GoingCard(it, 256.dp, 308.dp) { model.open(it.title, "going", it.next.season) } }
                                }
                            }
                        }
                    }
                }
                if (listening.isNotEmpty()) {
                    item("listening") {
                        Rising(1) {
                            Group(stringResource(R.string.still_listening), { model.choose(Tab.Library) }) {
                                LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    items(listening, { it.title.id }) { GoingCard(it, 208.dp, 208.dp) { model.open(it.title, "going") } }
                                }
                            }
                        }
                    }
                }
                if (best.isNotEmpty()) item("best") { Rising(1) { Group(stringResource(R.string.best_this_year), { model.choose(Tab.Library) }) { TileRow(best, model, "best") } } }
                if (monthly.isNotEmpty()) item("month") { Rising(2) { Group(stringResource(R.string.rated_in, monthName(month, today)), { model.choose(Tab.Diary) }) { TileRow(monthly, model, "month") } } }
            }
        }
        Header(behind, 92.dp, list, { PageTitle(stringResource(R.string.home)) }, { IconButton(R.drawable.ic_profile, stringResource(R.string.about_app), model::openAbout) })
    }
}

/** An entry's number is the time it was written down. */
@Composable
private fun whenFinished(entry: Entry, today: LocalDate): String = when (val day = LocalDate.ofEpochDay(entry.day)) {
    today -> stringResource(if (System.currentTimeMillis() - entry.id < 60 * 60 * 1000) R.string.finished_now else R.string.finished_today)
    today.minusDays(1) -> stringResource(R.string.finished_yesterday)
    else -> stringResource(R.string.finished_on, shortDate(day, today))
}

/** Groups rise a little when the page opens for the first time, one after the other. */
@Composable
private fun Rising(turn: Int, content: @Composable () -> Unit) {
    var done by rememberSaveable { mutableStateOf(false) }
    val rise = remember { Animatable(if (done) 0f else 28f) }
    LaunchedEffect(Unit) {
        delay(turn * 60L)
        rise.animateTo(0f, Motion.move())
        done = true
    }
    Box(Modifier.graphicsLayer { translationY = rise.value.dp.toPx() }) { content() }
}

@Composable
private fun Group(name: String, onClick: (() -> Unit)? = null, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionTitle(name, Modifier.padding(horizontal = 16.dp), onClick)
        content()
    }
}

@Composable
private fun Suggestion(title: Title, name: String, text: String, onOpen: () -> Unit, onRate: () -> Unit) {
    val touch = remember { MutableInteractionSource() }
    val look = LocalLook.current
    Row(
        Modifier.padding(horizontal = 16.dp).pressCard(onOpen, touch).fillMaxWidth().heightIn(min = 72.dp).clip(Soft(Corner.panel)).background(look.raised).grain(touch).padding(start = 8.dp, top = 8.dp, bottom = 8.dp, end = 16.dp),
        Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
    ) {
        Picture(title.picture, title.name, Modifier.shared("suggestion ${title.id}", Corner.onPicture).size(56.dp), Corner.onPicture)
        Column(Modifier.weight(1f)) {
            Label(name, Type.bodySemibold)
            Label(text, Type.caption, color = look.muted)
        }
        SmallButton(stringResource(R.string.rate), onRate, label = stringResource(R.string.rate_name, title.name))
    }
}

/** Something under way: upright for a series, and a whole cover for an album. */
@Composable
private fun GoingCard(watching: Watching, width: Dp, height: Dp, onClick: () -> Unit) {
    val touch = remember { MutableInteractionSource() }
    val look = LocalLook.current
    val behind = rememberBehind()
    Box(Modifier.pressCard(onClick, touch).shared("going ${watching.title.id}", Corner.panel).size(width, height).clip(Soft(Corner.panel)).grain(touch)) {
        Box(Modifier.fillMaxSize().behind(behind, look.raised)) { Picture(watching.title.picture, watching.title.name, Modifier.fillMaxSize()) }
        Column(Modifier.align(Alignment.BottomCenter).padding(8.dp).fillMaxWidth().glass(behind, look.panel, Soft(Corner.onPicture)).padding(start = 16.dp, top = 10.dp, end = 16.dp, bottom = 11.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Label(watching.title.name, Type.bodySemibold)
                    Label(stringResource(R.string.next, nameOf(watching.next)), Type.caption)
                }
                Label(stringResource(R.string.of, watching.seen, watching.total), Type.label)
            }
            Wave(watching.seen.toFloat() / watching.total, Modifier.padding(top = 5.dp).fillMaxWidth())
        }
    }
}

/** Some episodes have no name of their own yet. */
@Composable
fun nameOf(part: Part): String = if (part.isSeason) seasonName(part.season) else part.name.ifBlank { stringResource(R.string.episode, part.number) }

@Composable
private fun TileRow(titles: List<Title>, model: AppModel, from: String) {
    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        items(titles, { it.id }) { title ->
            val touch = remember { MutableInteractionSource() }
            Column(Modifier.animateItem().pressCard({ model.open(title, from) }, touch).width(144.dp)) {
                Cover(title, model.overview.score(title.id), ChipSize.Small, Modifier.size(144.dp), from = from, touch = touch)
                Label(title.name, Type.labelMedium, Modifier.padding(top = 8.dp))
                Label(underline(title, model.overview), Type.caption, color = LocalLook.current.muted)
            }
        }
    }
}

/** A picture with the score in its corner. */
@Composable
fun Cover(title: Title, score: Int?, chip: ChipSize, modifier: Modifier = Modifier, words: String? = null, from: String? = null, touch: InteractionSource? = null) {
    val behind = rememberBehind()
    Box(Modifier.shared(from?.let { "$it ${title.id}" }, Corner.panel).then(modifier).clip(Soft(Corner.panel)).then(if (touch == null) Modifier else Modifier.grain(touch))) {
        Box(Modifier.fillMaxSize().behind(behind, LocalLook.current.raised)) { Picture(title.picture, title.name, Modifier.fillMaxSize()) }
        if (score != null) Chip(behind, chip, Modifier.align(Alignment.BottomEnd).padding(8.dp), score)
        if (words != null) Chip(behind, ChipSize.Small, Modifier.align(Alignment.BottomEnd).padding(8.dp), text = words)
    }
}

/** A large tile for grids of two columns. */
@Composable
fun Tile(title: Title, second: String, score: Int?, modifier: Modifier = Modifier, words: String? = null, from: String? = null, onClick: () -> Unit) {
    val touch = remember { MutableInteractionSource() }
    Column(modifier.pressCard(onClick, touch)) {
        Cover(title, score, ChipSize.Large, Modifier.fillMaxWidth().aspectRatio(1f), words, from, touch)
        Label(title.name, Type.bodySemibold, Modifier.padding(top = 8.dp))
        Label(second, Type.caption, color = LocalLook.current.muted)
    }
}

/** Free space with a fixed height. */
@Composable
fun Gap(height: Int) = Box(Modifier.height(height.dp))
