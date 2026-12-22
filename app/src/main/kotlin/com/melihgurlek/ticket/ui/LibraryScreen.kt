package com.melihgurlek.ticket.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridItemScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.melihgurlek.ticket.core.Shelf
import com.melihgurlek.ticket.core.continueKey
import com.melihgurlek.ticket.core.dayLabel
import com.melihgurlek.ticket.core.latest
import com.melihgurlek.ticket.data.Item
import java.time.LocalDate
import java.time.ZoneId

private enum class Filter(val label: String, val match: (Item) -> Boolean) {
    ALL("Everything", { true }),
    MOVIES("Movies", { it.isMovie }),
    SHOWS("Shows", { !it.isMovie && !it.title.isAnime }),
    ANIME("Anime", { it.title.isAnime }),
}

@Composable
fun LibraryScreen(model: TicketModel) {
    var picked by rememberSaveable { mutableStateOf(Shelf.WATCHING) }
    var filter by rememberSaveable { mutableStateOf(Filter.ALL) }
    // A movie is never half watched, so that tab would always be empty.
    val shelves = if (filter == Filter.MOVIES) Shelf.entries - Shelf.WATCHING else Shelf.entries
    val shelf = picked.takeIf { it in shelves } ?: Shelf.WATCHLIST
    val list = model.items.orEmpty().values.filter { it.shelf == shelf && filter.match(it) }.sortedByDescending { it.entry!!.activeAt }
    Column(Modifier.fillMaxSize()) {
        // Above the tabs, because it applies to all of them.
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 12.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Picker(filter.label, Filter.entries.map { it to it.label }, { filter = it }, Modifier.weight(1f, fill = false), Type.title)
            IconAction(Icons.settings, "Settings") { model.go(Screen.Settings) }
        }
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(start = 12.dp, end = 12.dp, bottom = 12.dp)) {
            shelves.forEach { s ->
                Tab(s.name.lowercase().replaceFirstChar(Char::uppercase), s == shelf) { picked = s }
            }
        }
        if (list.isEmpty()) Text(
            if (shelf == Shelf.DROPPED && filter == Filter.ALL) "Nothing dropped. To stop following something, open it, tap the three dots and choose Drop." else "Nothing here yet.",
            Modifier.padding(20.dp).alpha(.78f))
        else LazyVerticalGrid(
            // Each list starts at its own top.
            GridCells.Adaptive(100.dp), Modifier.fillMaxSize(), key(shelf, filter) { rememberLazyGridState() }, contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            val groups = when (shelf) {
                Shelf.WATCHING -> watchingGroups(list)
                Shelf.WATCHLIST -> watchlistGroups(list)
                else -> emptyList()
            }
            if (groups.isEmpty()) items(list, key = { it.id }) {
                val rating = it.entry!!.rating.takeIf { shelf == Shelf.FINISHED }
                Cover(model, it, rating?.let { r -> "★ $r" }, rating?.let { r -> "rated $r of 5" })
            }
            else for ((name, group) in groups) {
                if (group.isEmpty()) continue
                if (name.isNotEmpty()) item(key = name, span = { GridItemSpan(maxLineSpan) }) { Text(name, Modifier.padding(top = 6.dp).semantics { heading() }, style = Type.row) }
                items(group, key = { it.id }) { Cover(model, it, it.comes?.let { day -> dayLabel(day, it.progress.today) }) }
            }
        }
    }
}

/** The group says where a show stands, so posters only need a label for a coming day, or your rating. */
private fun watchingGroups(list: List<Item>): List<Pair<String, List<Item>>> {
    val zone = ZoneId.systemDefault()
    val (ready, caughtUp) = list.partition { it.waiting }
    val (dated, undated) = caughtUp.partition { it.comes != null }
    return listOf(
        // The same order as Continue.
        "Ready to watch" to ready.sortedByDescending { continueKey(it.entry!!.activeAt, it.progress.next, zone) },
        "Coming up" to dated.sortedBy { it.comes },
        "Caught up" to undated,
    )
}

/** No groups when everything can be watched. What came out since it was added moves to the front. */
private fun watchlistGroups(list: List<Item>): List<Pair<String, List<Item>>> {
    val zone = ZoneId.systemDefault()
    val (coming, rest) = list.partition { it.comes != null }
    val (undated, out) = rest.partition { !it.isMovie && it.progress.outCount == 0 }
    val ready = out.sortedByDescending { latest(it.entry!!.activeAt, it.title.released, zone) }
    if (coming.isEmpty() && undated.isEmpty()) return listOf("" to ready)
    return listOf("Ready to watch" to ready, "Coming up" to coming.sortedBy { it.comes }, "No date yet" to undated)
}

@Composable
private fun LazyGridItemScope.Cover(model: TicketModel, item: Item, label: String? = null, spoken: String? = label) = Column(
    Modifier.animateItem().clickable { model.go(Screen.Title(item.id)) }
        .clearAndSetSemantics { contentDescription = listOfNotNull(item.title.name, spoken).joinToString(", "); onClick { model.go(Screen.Title(item.id)); true } },
) {
    Poster(item.title.poster, item.title.name, Modifier.fillMaxWidth().aspectRatio(2 / 3f).clip(RoundedCornerShape(7.dp)))
    if (label != null) Text(label, Modifier.padding(top = 5.dp), style = Type.strong, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

/** One of a row of choices, underlined when it's the one shown. */
@Composable
fun Tab(name: String, on: Boolean, spoken: String = name, onClick: () -> Unit) = Box(
    Modifier.heightIn(min = 48.dp).clickable(role = Role.Tab, onClick = onClick).semantics { selected = on; contentDescription = spoken }.padding(horizontal = 8.dp)
        .drawBehind { if (on) drawRect(Color.White, Offset(0f, size.height - 3.dp.toPx()), Size(size.width, 3.dp.toPx())) },
    contentAlignment = Alignment.Center,
) {
    Text(name, Modifier.heightIn(min = 48.dp).wrapContentHeight().alpha(if (on) 1f else .65f).clearAndSetSemantics {},
        style = Type.nav.copy(fontWeight = FontWeight.W700), maxLines = 1)
}

@Composable
fun SettingsScreen(model: TicketModel) = Column(Modifier.fillMaxSize()) {
    Row(Modifier.padding(top = 4.dp, start = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        IconAction(Icons.back, "Back") { model.back() }
        Text("Settings", style = Type.title)
    }
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { it?.let(model::export) }
    val import = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { it?.let(model::import) }
    val any = model.items.orEmpty().values.any { it.entry != null }
    Spacer(Modifier.height(8.dp))
    SettingsRow("Export", if (any) "Save everything you've tracked to a file" else "Nothing to export yet", any && !model.filing) {
        export.launch("stub-${LocalDate.now()}.json")
    }
    // Any type: some file apps don't recognise .json and would grey it out.
    SettingsRow("Import", "Add what's in a file you exported. Nothing here is removed.", !model.filing) { import.launch(arrayOf("*/*")) }
    Text("This product uses TMDB and the TMDB APIs but is not endorsed, certified, or otherwise approved by TMDB.",
        Modifier.padding(20.dp).alpha(.78f))
}

@Composable
private fun SettingsRow(name: String, about: String, enabled: Boolean, onClick: () -> Unit) = Column(
    Modifier.fillMaxWidth().clickable(enabled, role = Role.Button, onClick = onClick).padding(horizontal = 20.dp, vertical = 14.dp)
        .alpha(if (enabled) 1f else .5f),
    Arrangement.spacedBy(3.dp),
) {
    Text(name, style = Type.row)
    Text(about, Modifier.alpha(.78f))
}
