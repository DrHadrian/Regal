package com.drhadrian.ratings.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LoadingIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import com.drhadrian.ratings.AppModel
import com.drhadrian.ratings.Problem
import com.drhadrian.ratings.R
import com.drhadrian.ratings.Title
import kotlinx.coroutines.delay

@Composable
fun problemText(problem: Problem): String = stringResource(
    when (problem) {
        Problem.Offline -> R.string.offline
        Problem.Busy -> R.string.busy
        Problem.Server -> R.string.server
    },
)

@Composable
fun SearchScreen(model: AppModel) {
    val look = LocalLook.current
    val behind = rememberBehind()
    val focus = LocalFocusManager.current
    val list = rememberLazyListState()
    // Scrolling closes the keyboard.
    LaunchedEffect(list.isScrollInProgress) { if (list.isScrollInProgress) focus.clearFocus() }
    LaunchedEffect(model.query) { list.scrollToItem(0) }
    val typed = model.query.isNotBlank()
    val mine = model.mine
    val fresh = model.fresh
    val problem = model.found.problem
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().behind(behind, look.page)) {
            LazyColumn(Modifier.fillMaxSize(), list, PaddingValues(top = 176.dp + LocalEdge.current.top, bottom = endOf(false))) {
                if (!typed) {
                    val recent = model.recent
                    if (recent.isEmpty()) item { Empty(stringResource(R.string.empty_search), stringResource(R.string.empty_search_text)) } else group(R.string.recent, recent, false, model)
                } else {
                    val new: LazyListScope.(Boolean) -> Unit = { later ->
                        when {
                            fresh.isNotEmpty() -> group(R.string.new_titles, fresh, later, model)
                            model.searching -> item("waiting") { Waiting(if (mine.isEmpty()) 5 else 2, Modifier.padding(top = if (later) 24.dp else 0.dp)) }
                            problem != null -> item("problem") { Empty(stringResource(R.string.no_search), problemText(problem), Modifier.padding(top = if (later) 24.dp else 0.dp), stringResource(R.string.try_again), model::searchAgain) }
                        }
                    }
                    if (model.newFirst) new(false)
                    if (mine.isNotEmpty()) group(R.string.in_library, mine, model.newFirst && (fresh.isNotEmpty() || model.searching || problem != null), model)
                    if (!model.newFirst) new(mine.isNotEmpty())
                    if (mine.isEmpty() && fresh.isEmpty() && !model.searching && problem == null) item { Empty(stringResource(R.string.nothing_found), stringResource(R.string.nothing_found_text)) }
                }
            }
        }
        Header(behind, 168.dp, list, { PageTitle(stringResource(R.string.search)) }) { Field(model, Modifier.padding(start = 16.dp, top = 96.dp, end = 16.dp)) }
    }
}

/** Own things are named shortly, new ones with their kind. */
private fun LazyListScope.group(name: Int, titles: List<Title>, later: Boolean, model: AppModel) {
    item("group $name") { SectionTitle(stringResource(name), Modifier.padding(start = 16.dp, top = if (later) 24.dp else 0.dp, end = 16.dp, bottom = 8.dp)) }
    items(titles, { it.id }) { title -> TitleRow(title, if (model.overview.wish(title.id) != null && name == R.string.in_library) stringResource(R.string.in_later, kindName(title.kind)) else if (name == R.string.new_titles) introduced(title) else underline(title, model.overview), { model.open(title, "search $name") }, Modifier.animateItem(), "search $name") { End(title, model) } }
}

/** Own things show their score; everything else can be kept for later. */
@Composable
private fun End(title: Title, model: AppModel) {
    val overview = model.overview
    val score = overview.score(title.id)
    val look = LocalLook.current
    val view = LocalView.current
    val out = outOn(title, model.today())
    if (score != null || overview.known(title.id)) {
        ScoreOrCircle(title.name, score) { model.rate(title) }
    } else {
        val kept = overview.wish(title.id) != null
        if (out != null) Label(out, Type.label, color = look.muted)
        IconButton(
            if (kept) R.drawable.ic_library_on else R.drawable.ic_library, stringResource(if (kept) R.string.no_longer_later else R.string.keep_for_later, title.name), { view.toggle(!kept); model.wish(title) },
            Modifier.offset(x = 12.dp), if (kept) LocalTint.current.accent else look.muted,
        )
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun Field(model: AppModel, modifier: Modifier) {
    val look = LocalLook.current
    val focus = LocalFocusManager.current
    val here = remember { FocusRequester() }
    var value by remember { mutableStateOf(TextFieldValue(model.query, TextRange(model.query.length))) }
    if (value.text != model.query) value = TextFieldValue(model.query, TextRange(model.query.length))
    // The add button opens the keyboard, the search icon doesn't.
    var handled by rememberSaveable { mutableIntStateOf(0) }
    LaunchedEffect(model.adding) {
        if (model.newFirst && model.adding != handled) {
            // The page may just be coming back.
            withFrameNanos { }
            here.requestFocus()
        }
        handled = model.adding
    }
    var slow by remember { mutableStateOf(false) }
    LaunchedEffect(model.searching) {
        slow = false
        if (model.searching) {
            delay(1_000)
            slow = true
        }
    }
    val label = stringResource(R.string.search_label)
    var focused by remember { mutableStateOf(false) }
    BasicTextField(
        value, { value = it; model.search(it.text) }, modifier.ring(focused, 28.dp).focusRequester(here).onFocusChanged { focused = it.isFocused }.semantics { contentDescription = label }, textStyle = Type.body.copy(color = look.text), singleLine = true,
        cursorBrush = SolidColor(LocalTint.current.accent), keyboardOptions = KeyboardOptions(KeyboardCapitalization.Words, autoCorrectEnabled = false, imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = { focus.clearFocus() }),
    ) { text ->
        Box(Modifier.fillMaxWidth().heightIn(min = 56.dp).clip(Soft(Corner.panel)).background(look.neutral)) {
            Box(Modifier.align(Alignment.CenterStart).padding(start = 20.dp).size(24.dp)) {
                if (slow) LoadingIndicator(Modifier.requiredSize(32.dp), LocalTint.current.accent) else Glyph(R.drawable.ic_search, color = look.muted)
            }
            Box(Modifier.align(Alignment.CenterStart).padding(horizontal = 56.dp)) {
                if (value.text.isEmpty()) Label(stringResource(R.string.search_hint), Type.body, color = look.muted)
                text()
            }
            if (value.text.isNotEmpty()) IconButton(R.drawable.ic_close, stringResource(R.string.clear), { model.search(""); here.requestFocus() }, Modifier.align(Alignment.CenterEnd).padding(end = 4.dp), look.muted, 20.dp)
        }
    }
}
