package com.melihgurlek.ticket.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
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
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.melihgurlek.ticket.core.Episode
import com.melihgurlek.ticket.core.Listing
import com.melihgurlek.ticket.core.Shelf
import com.melihgurlek.ticket.core.pastLabel
import com.melihgurlek.ticket.data.Item
import java.time.format.DateTimeFormatter
import java.util.Locale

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
    val behind = remember(p, shown) { episodes.filter { p.isBehind(it) } }
    val foldable = behind.size > 1 && behind.size < episodes.size
    val hide = foldable && !showOld
    val rows = remember(p, shown, hide) { episodes.filter { !(hide && p.isBehind(it)) } }

    Column(Modifier.fillMaxSize()) {
        val scrolled by remember { derivedStateOf { list.firstVisibleItemIndex > 0 || list.firstVisibleItemScrollOffset > 160 } }
        val name = animateFloatAsState(if (scrolled) 1f else 0f, label = "name")
        Row(Modifier.fillMaxWidth().background(background).padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            IconAction(Icons.back, "Back") { model.back() }
            Text(item.title.name, Modifier.weight(1f).graphicsLayer { alpha = name.value }.clearAndSetSemantics {}, style = Type.nav, maxLines = 1, overflow = TextOverflow.Ellipsis)
            IconAction(Icons.more, "More for ${item.title.name}") { sheet = menu(model, item, { writing = true }) { sheet = it } }
        }
        LazyColumn(Modifier.fillMaxSize(), list, contentPadding = PaddingValues(bottom = 24.dp)) {
            item {
                if (item.isMovie) MovieHead(model, item, shade) else ShowHead(model, item)
            }
            item.title.overview?.takeIf { !item.isMovie && p.watched.isEmpty() }?.let { item { Overview(it, Modifier.padding(horizontal = 20.dp).padding(top = 14.dp)) } }
            if (item.entry != null && (writing || item.entry.note != null)) item { Note(item) { model.note(item, it) } }
            if (!item.isMovie) {
                item {
                    if (p.next != null) Stub(item, shade, { model.tear(item).also { if (it) season = DEFAULT } }, Modifier.padding(horizontal = 20.dp).padding(top = 18.dp))
                    else Text(when {
                        item.shelf == Shelf.FINISHED || p.finished -> "Finished"
                        p.outCount == 0 -> item.comes?.let { comesLabel(it, p.today) } ?: "Not out yet"
                        item.shelf != Shelf.WATCHING -> "Caught up"
                        else -> "Caught up. It returns to Continue when the next episode is out."
                    }, Modifier.padding(20.dp), style = Type.strong.copy(fontWeight = FontWeight.W700))
                }
                if (p.seasons.size > 1) item { Seasons(item, shown) { season = it; showOld = false } }
                item { SeasonHead(model, item, shown, episodes, showOld.takeIf { foldable }) { showOld = !showOld } }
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

@Composable
private fun Seasons(item: Item, shown: Int, onPick: (Int) -> Unit) {
    val p = item.progress
    val keys = p.seasons.keys.filter { it > 0 } + p.seasons.keys.filter { it == 0 }
    val at = keys.indexOf(shown).coerceAtLeast(0)
    // One before the current season, so it's clear there are earlier ones.
    val strip = rememberLazyListState((at - 1).coerceAtLeast(0))
    LaunchedEffect(at) { strip.animateScrollToItem((at - 1).coerceAtLeast(0)) }
    LazyRow(Modifier.fillMaxWidth().padding(top = 12.dp), strip, contentPadding = PaddingValues(horizontal = 12.dp)) {
        items(keys, key = { it }) { n -> Tab(p.seasonTab(n), n == shown, p.seasonLabel(n, nameOf(item, n))) { onPick(n) } }
    }
}

private fun nameOf(item: Item, season: Int) = item.seasons.find { it.number == season }?.name?.ifBlank { null } ?: "Season $season"

/**
 * One row: how much of the season is watched, which also folds those episodes away, and a button for the
 * rest. [open] is null when there is nothing to fold.
 */
@Composable
private fun SeasonHead(model: TicketModel, item: Item, season: Int, episodes: List<Episode>, open: Boolean?, onFold: () -> Unit) {
    val p = item.progress
    val last = episodes.lastOrNull { season > 0 && it.isOut(p.today) && !p.isBehind(it) }
    val rest = last?.let(p::upTo).orEmpty()
    val seen = episodes.count { it.id in p.watched }
    Column(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 4.dp)) {
        // The button goes to its own line when the text is large.
        FlowRow(Modifier.fillMaxWidth().padding(horizontal = 12.dp), Arrangement.SpaceBetween, itemVerticalAlignment = Alignment.CenterVertically) {
            Row(
                Modifier.then(if (open == null) Modifier else Modifier.clickable(role = Role.Button, onClick = onFold)
                    .semantics { contentDescription = if (open) "Hide $seen watched" else "Show $seen watched" })
                    .heightIn(min = 48.dp).padding(horizontal = 8.dp),
                Arrangement.spacedBy(4.dp), Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f, fill = false)) {
                    if (p.continuous && season > 0) Text(nameOf(item, season), style = Type.strong)
                    Text("$seen of ${episodes.count { it.isOut(p.today) }} watched", Modifier.alpha(.78f))
                }
                if (open != null) Icon(Icons.down, null, Modifier.size(18.dp).rotate(if (open) 180f else 0f).alpha(.78f))
            }
            if (rest.size > 1) Box(
                Modifier.clickable(role = Role.Button) { model.markTo(item, last!!) }.heightIn(min = 48.dp).padding(horizontal = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(when {
                    rest.any { it.season != season } -> "Mark up to here"
                    p.seasons.keys.count { it > 0 } == 1 -> "Mark all watched"
                    else -> "Mark season watched"
                }, style = Type.strong)
            }
        }
        // Only until the first mark; after that it's known.
        if (p.watched.isEmpty() && rest.size > 1) Text("Seen some? Tap the last one you watched.",
            Modifier.padding(horizontal = 20.dp).padding(bottom = 6.dp).alpha(.78f))
    }
}

fun kindOf(item: Item) = when {
    item.isMovie -> "Movie"
    item.title.isAnime -> "Anime"
    else -> "Show"
} + (item.title.year?.let { " from $it" } ?: "")

@Composable
private fun ShowHead(model: TicketModel, item: Item) = Row(Modifier.padding(horizontal = 20.dp), Arrangement.spacedBy(18.dp)) {
    Poster(item.title.poster, item.title.name, Modifier.size(116.dp, 174.dp).clip(RoundedCornerShape(9.dp)))
    Column {
        Text(item.title.name, style = Type.title)
        Text("${kindOf(item)}\n${item.progress.watchedCount} of ${item.progress.outCount} watched" +
            item.lastWatched?.let { "\nLast watched ${midSentence(pastLabel(it, item.progress.today))}" }.orEmpty(), Modifier.padding(top = 6.dp).alpha(.78f))
        if (item.progress.watchedCount > 0) Stars(model, item)
    }
}

@Composable
private fun MovieHead(model: TicketModel, item: Item, shade: Shade) = Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
    Column(Modifier.width(280.dp)) {
        Poster(item.title.poster, item.title.name, Modifier.fillMaxWidth().aspectRatio(2 / 3f).clip(RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp)))
        Stub(item, shade, { model.tear(item) })
        Text(item.title.name, Modifier.padding(top = 18.dp), style = Type.title)
        Text(kindOf(item) + item.lastWatched?.let { "\nWatched ${midSentence(pastLabel(it, item.progress.today))}" }.orEmpty(), Modifier.padding(top = 4.dp).alpha(.78f))
        if (item.movieWatched) Stars(model, item)
        else item.title.overview?.let { Overview(it, Modifier.padding(top = 10.dp)) }
    }
}

private fun midSentence(day: String) = if (day == "Today" || day == "Yesterday") day.lowercase() else day

/** What it's about, until it's started. Three lines; a tap shows the rest. */
@Composable
private fun Overview(text: String, modifier: Modifier) {
    var open by rememberSaveable { mutableStateOf(false) }
    Text(text, modifier.clickable(onClickLabel = if (open) "Show less" else "Show all") { open = !open }.alpha(.78f),
        maxLines = if (open) Int.MAX_VALUE else 3, overflow = TextOverflow.Ellipsis)
}

@Composable
private fun Stars(model: TicketModel, item: Item) = Row(Modifier.padding(top = 4.dp).offset(x = (-8).dp).widthIn(max = 240.dp)) {
    val rating = item.entry?.rating ?: 0
    for (i in 1..5) Box(
        Modifier.weight(1f).height(48.dp).clickable(role = Role.Button) { model.rate(item, i) }
            .semantics { contentDescription = "Rate $i of 5"; if (i == rating) stateDescription = "Your rating. Tap to clear" },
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

private val Day = DateTimeFormatter.ofPattern("d MMMM", Locale.ENGLISH)
private val DayYear = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.ENGLISH)

@Composable
private fun EpisodeRow(item: Item, e: Episode, onClick: () -> Unit) {
    val p = item.progress
    val out = e.isOut(p.today)
    val watched = e.id in p.watched
    val text = if (out) e.name else e.airDate?.let { "Out ${it.format(if (it.year == p.today.year) Day else DayYear)}" } ?: "Not out yet"
    val spoken = when {
        !out -> "${p.label(e)}, $text"
        watched -> "${p.label(e)}, watched${item.watchedOn[e.id]?.let { " ${midSentence(pastLabel(it, p.today))}" }.orEmpty()}. Change"
        e.season == 0 || e == p.next || p.isBehind(e) -> "Mark ${p.label(e)} watched"
        else -> "Mark up to ${p.label(e)} watched"
    }
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable(enabled = out, onClick = onClick)
            .clearAndSetSemantics { contentDescription = spoken; if (out) onClick { onClick(); true } }
            .alpha(if (out && !watched) 1f else .64f).padding(horizontal = 20.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("${e.number}", Modifier.widthIn(min = 44.dp).alpha(.8f), style = Type.strong)
        Text(text, Modifier.weight(1f), style = if (e == p.next) Type.strong else Type.body)
        if (watched) item.watchedOn[e.id]?.let { Text(pastLabel(it, p.today)) }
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
