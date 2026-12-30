package com.drhadrian.ratings.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import com.drhadrian.ratings.AppModel
import com.drhadrian.ratings.Batch
import com.drhadrian.ratings.Kind
import com.drhadrian.ratings.R

/** All parts of an album or a season, one slider each, with one date for all of them. */
@Composable
fun AllScreen(model: AppModel) {
    // While the page leaves, it still shows what it was about.
    var last by remember { mutableStateOf<Batch?>(null) }
    model.batch?.let { last = it }
    val batch = last ?: return
    val look = LocalLook.current
    val behind = rememberBehind()
    val edge = LocalEdge.current
    val overview = model.overview
    val today = model.today()
    val view = LocalView.current
    var picking by remember { mutableStateOf(false) }
    val id = batch.title.id
    val scoreOf = { part: String? -> batch.scores[part] ?: overview.latest(id, part)?.score ?: overview.history(id, part).firstOrNull()?.score }
    val music = batch.title.kind == Kind.Music
    val name = if (music) stringResource(R.string.all_tracks) else if (batch.title.seasonNumbers.size > 1) seasonName(batch.season ?: 1) else stringResource(R.string.all_episodes)
    Box(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize().behind(behind, look.page), contentPadding = PaddingValues(top = 148.dp + edge.top, bottom = 104.dp + edge.bottom)) {
            item("whole") {
                val own = scoreOf(batch.whole?.id)
                val given = batch.parts.mapNotNull { scoreOf(it.id) }
                val average = if (given.isEmpty()) null else Math.round(given.average()).toInt()
                val about = if (music) batch.title.name else seasonName(batch.season ?: 1)
                // The average is only shown. It becomes a score when it is touched.
                PartRow(null, stringResource(if (own == null && average != null) R.string.on_average_of else R.string.as_a_whole, about), own ?: average, Type.bodySemibold, own == null) { model.setAll(batch.whole, it) }
            }
            items(batch.parts, { it.id }) { part -> PartRow(part.number, nameOf(part), scoreOf(part.id), Type.body) { model.setAll(part, it) } }
        }
        Header(behind, 144.dp, { PageTitle(name) }, { IconButton(R.drawable.ic_close, stringResource(R.string.close_unsaved), model::back) }) {
            Row(Modifier.padding(start = 16.dp, top = 88.dp, end = 16.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                val date = when_(batch.date, today)
                Press({ picking = true }, size = Modifier.heightIn(min = 40.dp), radius = Corner.panel, color = look.neutral, label = stringResource(R.string.change_day, date)) {
                    Row(Modifier.padding(start = 16.dp, end = 20.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                        Glyph(R.drawable.ic_diary, Modifier.size(20.dp))
                        Label(date, Type.labelMedium.fixed())
                    }
                }
                // Older ratings keep their own day until one is chosen here.
                val others = !batch.dated && (batch.parts + batch.whole).any { part -> overview.history(id, part?.id).firstOrNull()?.date?.same(batch.date) == false }
                Label(stringResource(if (others) R.string.for_new_below else R.string.for_all_below), Type.caption, color = look.muted)
            }
        }
        val count = model.changes(batch)
        val tint = LocalTint.current
        Box(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().glass(behind, look.bar, Soft(0.dp), Color.Unspecified)
                .drawBehind { drawRect(look.hairline, Offset.Zero, Size(size.width, 1.dp.toPx())) }.padding(start = 16.dp, top = 12.dp, end = 16.dp, bottom = 12.dp + edge.bottom),
        ) {
            Press({ view.confirm(); model.saveAll() }, Modifier.fillMaxWidth(), Modifier.fillMaxWidth().height(56.dp), Corner.inCard, color = if (count > 0) tint.container else look.neutral, enabled = count > 0) {
                Label(if (count > 0) pluralStringResource(R.plurals.save_ratings, count, count) else stringResource(R.string.save), Type.bodySemibold.fixed(), color = if (count > 0) tint.onContainer else look.text.copy(alpha = 0.38f))
            }
        }
    }
    if (picking) DatePicker(batch.date, today, { picking = false }, model::pickAll)
}

@Composable
private fun PartRow(number: Int?, name: String, score: Int?, style: TextStyle, faint: Boolean = false, onSet: (Int) -> Unit) {
    val look = LocalLook.current
    Column(Modifier.padding(start = 16.dp).divided().padding(top = 12.dp, end = 16.dp, bottom = 12.dp)) {
        Row(Modifier.heightIn(min = 24.dp), verticalAlignment = Alignment.CenterVertically) {
            if (number != null) Label("$number", Type.body, Modifier.width(32.dp), look.muted)
            Label(name, style, Modifier.weight(1f).padding(end = 16.dp))
            if (score != null) Number(score, Type.large, Modifier.alpha(if (faint) 0.5f else 1f)) else Glyph(R.drawable.ic_unrated, color = look.muted)
        }
        Slider(score, stringResource(R.string.score_for, name), Modifier.fillMaxWidth().alpha(if (faint) 0.5f else 1f), onSet, inList = true)
    }
}
