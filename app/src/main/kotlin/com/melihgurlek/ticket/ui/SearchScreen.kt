package com.melihgurlek.ticket.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.melihgurlek.ticket.core.Kind
import com.melihgurlek.ticket.core.Shelf
import com.melihgurlek.ticket.core.dayLabel
import com.melihgurlek.ticket.data.Item
import com.melihgurlek.ticket.data.SearchResult

@Composable
fun SearchScreen(model: TicketModel) {
    val box = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(model.searches) { if (model.query.isEmpty()) { box.requestFocus(); keyboard?.show() } }
    Column(Modifier.fillMaxSize()) {
        BasicTextField(
            model.query, model::type,
            Modifier.padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 8.dp).fillMaxWidth().focusRequester(box).semantics { contentDescription = "Search" },
            textStyle = Type.body.copy(fontSize = 18.sp, color = Ink), singleLine = true, cursorBrush = SolidColor(Ink),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions { model.look(); keyboard?.hide() },
            decorationBox = { field ->
                Box(Modifier.heightIn(min = 56.dp).background(Neutral.paper, RoundedCornerShape(12.dp)).padding(horizontal = 18.dp), Alignment.CenterStart) {
                    if (model.query.isEmpty()) Text("Your titles, or something new", color = Ink.copy(alpha = .7f), fontSize = 18.sp)
                    field()
                }
            },
        )
        val mine = remember(model.items, model.query) { model.mine() }
        val f = model.found
        // Titles already shown above aren't repeated.
        val rest = (f as? Found.Results)?.list.orEmpty().filter { r -> mine.none { it.title.kind == r.kind && it.title.sourceId == r.sourceId } }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 20.dp)) {
            if (mine.isNotEmpty()) {
                item(key = "mine") { Heading("In your library") }
                items(mine, key = { "mine${it.id}" }) { Mine(it) { keyboard?.hide(); model.go(Screen.Title(it.id)) } }
            }
            when (f) {
                Found.Idle -> {}
                Found.Looking -> item(key = "state") { Text("Searching", Modifier.padding(20.dp).alpha(.78f)) }
                is Found.Failed -> item(key = "state") {
                    Column(Modifier.padding(horizontal = 20.dp, vertical = 12.dp), Arrangement.spacedBy(12.dp)) {
                        Text(if (f.offline) "Finding new titles needs a connection. Everything you've added still works."
                            else "TMDB isn't answering right now. Everything you've added still works.")
                        PaperButton("Try again") { model.look() }
                    }
                }
                is Found.Results -> {
                    if (f.list.isEmpty() && mine.isEmpty()) item(key = "state") { Text("No match. Check the spelling or try the original title.", Modifier.padding(20.dp)) }
                    if (mine.isNotEmpty() && rest.isNotEmpty()) item(key = "rest") { Heading("Not in your library") }
                    items(rest, key = { "${it.kind}${it.sourceId}" }) { Result(model, it) { keyboard?.hide() } }
                }
            }
        }
    }
}

@Composable
private fun Heading(text: String) = Text(text, Modifier.padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 5.dp).semantics { heading() }, style = Type.strong)

@Composable
private fun Mine(item: Item, onOpen: () -> Unit) = Row(
    Modifier.fillMaxWidth().clickable(onClick = onOpen).padding(horizontal = 20.dp, vertical = 7.dp),
    horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically,
) {
    // The size Library uses, so it's there offline.
    Poster(item.title.poster, item.title.name, Modifier.size(56.dp, 84.dp).clip(RoundedCornerShape(5.dp)), showName = false)
    Column(Modifier.weight(1f)) {
        Text(item.title.name, style = Type.row, maxLines = 3, overflow = TextOverflow.Ellipsis)
        val p = item.progress
        Text(kindOf(item) + "\n" + when (item.shelf) {
            Shelf.WATCHING -> p.next?.let { "Next: ${p.label(it)}" } ?: p.returns?.let { "Next episode: ${dayLabel(it, p.today)}" } ?: "Caught up"
            else -> shelfName(item.shelf) + item.comes?.let { ", ${comesLabel(it, p.today).lowercase1()}" }.orEmpty()
        }, Modifier.alpha(.78f))
    }
}

private fun String.lowercase1() = replaceFirstChar(Char::lowercase)

private fun shelfName(s: Shelf?) = when (s) {
    Shelf.WATCHLIST -> "On your watchlist"
    Shelf.FINISHED -> "Finished"
    Shelf.DROPPED -> "Dropped"
    Shelf.WATCHING -> "Watching"
    null -> ""
}

@Composable
private fun Result(model: TicketModel, r: SearchResult, onUse: () -> Unit) {
    val known = model.itemOf(r)
    Row(
        Modifier.fillMaxWidth().clickable { onUse(); model.open(r) }.padding(horizontal = 20.dp, vertical = 7.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        Poster(r.poster, r.name, Modifier.size(56.dp, 84.dp).clip(RoundedCornerShape(5.dp)), width = 185, showName = false)
        Column(Modifier.weight(1f)) {
            Text(r.name, style = Type.row, maxLines = 3, overflow = TextOverflow.Ellipsis)
            val kind = if (r.kind == Kind.MOVIE) "Movie" else if (r.isAnime) "Anime" else "Show"
            Text(if (r.year == null) kind else "$kind from ${r.year}", Modifier.alpha(.78f))
        }
        when {
            model.busyResult == r -> CircularProgressIndicator(Modifier.padding(horizontal = 26.dp).size(24.dp), color = Color.White, strokeWidth = 2.5.dp)
            known?.shelf != null -> Text(when (known.shelf) {
                Shelf.WATCHLIST -> "On list"
                Shelf.WATCHING -> "Watching"
                Shelf.FINISHED -> "Finished"
                Shelf.DROPPED -> "Dropped"
            }, Modifier.alpha(.78f))
            else -> PaperButton("Add", "Add ${r.name}") { onUse(); model.add(r) }
        }
    }
}

@Composable
fun PaperButton(text: String, spoken: String = text, onClick: () -> Unit) = Box(
    Modifier.clip(RoundedCornerShape(12.dp)).background(Neutral.paper).clickable(role = Role.Button, onClick = onClick)
        .semantics { contentDescription = spoken }.defaultMinSize(76.dp, 48.dp).padding(horizontal = 18.dp),
    contentAlignment = Alignment.Center,
) { Text(text, color = Neutral.screen, style = Type.strong.copy(fontWeight = FontWeight.W700)) }
