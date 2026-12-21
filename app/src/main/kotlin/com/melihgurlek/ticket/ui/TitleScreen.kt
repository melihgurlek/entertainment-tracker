package com.melihgurlek.ticket.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.melihgurlek.ticket.core.Episode
import com.melihgurlek.ticket.core.Listing
import com.melihgurlek.ticket.core.Shelf
import com.melihgurlek.ticket.data.Item
import java.time.format.DateTimeFormatter

private const val DEFAULT = -1

@Composable
fun TitleScreen(model: TicketModel, item: Item, background: Color) {
    val p = item.progress
    val list = rememberLazyListState()
    var season by rememberSaveable { mutableIntStateOf(DEFAULT) }
    var showOld by rememberSaveable { mutableStateOf(false) }
    var writing by rememberSaveable { mutableStateOf(false) }
    var sheet by remember { mutableStateOf<SheetContent?>(null) }
    val shade = shadeOf(item)

    val shown = season.takeIf { it in p.seasons } ?: p.next?.season ?: p.regular.lastOrNull()?.season ?: 0
    val episodes = p.seasons[shown].orEmpty()
    val behind = episodes.filter { p.isBehind(it) }
    val hide = !showOld && behind.size > 1 && behind.size < episodes.size
    val rows = episodes.filter { it != p.next && !(hide && p.isBehind(it)) }

    Column(Modifier.fillMaxSize()) {
        val scrolled by remember { derivedStateOf { list.firstVisibleItemIndex > 0 || list.firstVisibleItemScrollOffset > 160 } }
        val name by animateFloatAsState(if (scrolled) 1f else 0f, label = "name")
        Row(Modifier.fillMaxWidth().background(background).padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconAction(Icons.back, "Back") { model.back() }
            Text(item.title.name, Modifier.weight(1f).alpha(name).clearAndSetSemantics {}, style = Type.nav, maxLines = 1, overflow = TextOverflow.Ellipsis)
            IconAction(Icons.more, "More for ${item.title.name}") { sheet = menu(model, item, { writing = true }) { sheet = it } }
        }
        LazyColumn(Modifier.fillMaxSize(), list, contentPadding = PaddingValues(bottom = 24.dp)) {
            item {
                if (item.isMovie) MovieHead(model, item, shade) else ShowHead(model, item)
            }
            if (item.entry != null && (writing || item.entry.note != null)) item { Note(item) { model.note(item, it) } }
            if (!item.isMovie) {
                item {
                    if (p.next != null) Stub(item, shade, { model.tear(item).also { if (it) season = DEFAULT } }, Modifier.padding(horizontal = 20.dp).padding(top = 18.dp))
                    else Text(when {
                        item.shelf == Shelf.FINISHED -> "Finished"
                        p.outCount == 0 -> "Not out yet."
                        else -> "Caught up. It returns to Continue when the next episode is out."
                    }, Modifier.padding(20.dp), style = Type.strong.copy(fontWeight = FontWeight.W700))
                }
                if (p.seasons.size > 1) item {
                    fun label(n: Int) = p.seasonLabel(n, item.seasons.find { it.number == n }?.name?.ifBlank { null } ?: "Season $n")
                    val keys = p.seasons.keys.filter { it > 0 } + p.seasons.keys.filter { it == 0 }
                    Picker(label(shown), keys.map { it to label(it) }, { season = it; showOld = false }, Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp))
                } else item { Spacer(Modifier.height(12.dp)) }
                if (hide) item {
                    Box(Modifier.fillMaxWidth().heightIn(min = 52.dp).clickable(role = Role.Button) { showOld = true }.padding(horizontal = 20.dp), Alignment.CenterStart) {
                        Text("Show ${behind.size} watched", style = Type.strong)
                    }
                }
                items(rows, key = { it.id }) { e ->
                    EpisodeRow(item, e) {
                        when {
                            e.id !in p.watched -> model.markTo(item, e)
                            e.season == 0 || p.from(e).size == 1 -> model.unmark(item, listOf(e))
                            else -> sheet = SheetContent(p.label(e), listOf(
                                "Unmark only this one" to { model.unmark(item, listOf(e)) },
                                "Go back to ${p.label(e)}" to { model.unmark(item, p.from(e)) },
                            ))
                        }
                    }
                }
            }
        }
    }
    sheet?.let { s -> Sheet(s) { if (sheet === s) sheet = null } }
}

private fun kindOf(item: Item) = when {
    item.isMovie -> "Movie"
    item.title.isAnime -> "Anime"
    else -> "Show"
} + (item.title.year?.let { " from $it" } ?: "")

@Composable
private fun ShowHead(model: TicketModel, item: Item) = Row(Modifier.padding(horizontal = 20.dp), Arrangement.spacedBy(18.dp)) {
    Poster(item.title.poster, item.title.name, Modifier.size(116.dp, 174.dp).clip(RoundedCornerShape(9.dp)))
    Column {
        Text(item.title.name, style = Type.title)
        Text("${kindOf(item)}\n${item.progress.watchedCount} of ${item.progress.outCount} watched", Modifier.padding(top = 6.dp).alpha(.78f))
        if (item.progress.watchedCount > 0) Stars(model, item)
    }
}

@Composable
private fun MovieHead(model: TicketModel, item: Item, shade: Shade) = Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
    Column(Modifier.width(280.dp)) {
        Poster(item.title.poster, item.title.name, Modifier.fillMaxWidth().aspectRatio(2 / 3f).clip(RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp)))
        Stub(item, shade, { model.tear(item) })
        Text(item.title.name, Modifier.padding(top = 18.dp), style = Type.title)
        Text(kindOf(item), Modifier.padding(top = 4.dp).alpha(.78f))
        if (item.movieWatched) Stars(model, item)
    }
}

@Composable
private fun Stars(model: TicketModel, item: Item) = Row(Modifier.padding(top = 4.dp).offset(x = (-6).dp)) {
    val rating = item.entry?.rating ?: 0
    for (i in 1..5) Box(
        Modifier.size(38.dp, 48.dp).clickable(role = Role.Button) { model.rate(item, i) }.semantics { contentDescription = "Rate $i of 5" },
        contentAlignment = Alignment.Center,
    ) { Icon(Icons.star, null, Modifier.alpha(if (i <= rating) 1f else .35f)) }
}

@Composable
private fun Note(item: Item, onChange: (String) -> Unit) {
    var text by rememberSaveable { mutableStateOf(item.entry?.note.orEmpty()) }
    BasicTextField(
        text, { text = it; onChange(it) },
        Modifier.padding(horizontal = 20.dp).padding(top = 14.dp).fillMaxWidth().semantics { contentDescription = "Private note" },
        textStyle = Type.body.copy(color = Color.White), cursorBrush = SolidColor(Color.White),
        decorationBox = { field ->
            Box(Modifier.heightIn(min = 76.dp).background(Color.White.copy(alpha = .12f), RoundedCornerShape(12.dp)).padding(horizontal = 14.dp, vertical = 12.dp)) {
                if (text.isEmpty()) Text("Private note", Modifier.alpha(.8f))
                field()
            }
        },
    )
}

private val Day = DateTimeFormatter.ofPattern("d MMMM")
private val DayYear = DateTimeFormatter.ofPattern("d MMMM yyyy")

@Composable
private fun EpisodeRow(item: Item, e: Episode, onClick: () -> Unit) {
    val p = item.progress
    val out = e.isOut(p.today)
    val watched = e.id in p.watched
    val text = if (out) e.name else e.airDate?.let { "Out ${it.format(if (it.year == p.today.year) Day else DayYear)}" } ?: "Not out yet"
    val spoken = when {
        !out -> "${p.label(e)}, $text"
        watched -> "${p.label(e)}, watched. Change"
        e.season == 0 || p.isBehind(e) -> "Mark ${p.label(e)} watched"
        else -> "Mark up to ${p.label(e)} watched"
    }
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable(enabled = out, onClick = onClick)
            .clearAndSetSemantics { contentDescription = spoken; if (out) onClick { onClick(); true } }
            .alpha(if (out && !watched) 1f else .64f).padding(horizontal = 20.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("${e.number}", Modifier.widthIn(min = 44.dp).alpha(.8f), style = Type.strong)
        Text(text, Modifier.weight(1f))
        Box(Modifier.size(24.dp)) { if (watched) Icon(Icons.check, null, Modifier.size(22.dp)) }
    }
}

private fun menu(model: TicketModel, item: Item, write: () -> Unit, ask: (SheetContent) -> Unit): SheetContent {
    val shelf = item.shelf
    val actions = buildList<Pair<String, () -> Unit>> {
        if (shelf == null) add("Add to Watchlist" to { model.move(item, Listing.WATCHLIST, "Added to Watchlist") })
        else {
            if (item.entry?.note == null) add("Add a private note" to write)
            if (shelf != Shelf.WATCHLIST && !item.movieWatched) add("Move to Watchlist" to { model.move(item, Listing.WATCHLIST, "Moved to Watchlist") })
            if (shelf == Shelf.DROPPED) add("Pick it up again" to { model.move(item, if (item.isMovie) Listing.WATCHLIST else Listing.WATCHING, "Picked up again") })
            else add("Drop" to { model.move(item, Listing.DROPPED, "Dropped") })
            add("Remove" to {
                val n = item.progress.watched.size
                if (n == 0) model.remove(item) else ask(SheetContent(
                    if (item.isMovie) "Remove ${item.title.name} and its watched mark?"
                    else "Remove ${item.title.name} and $n watched ${if (n == 1) "episode" else "episodes"}?",
                    listOf("Remove" to { model.remove(item) }, "Keep" to {}),
                ))
            })
        }
    }
    return SheetContent(item.title.name, actions)
}
