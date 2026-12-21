package com.melihgurlek.ticket.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.melihgurlek.ticket.core.Shelf
import com.melihgurlek.ticket.data.Item

private enum class Filter(val label: String, val match: (Item) -> Boolean) {
    ALL("Everything", { true }),
    MOVIES("Movies", { it.isMovie }),
    SHOWS("Shows", { !it.isMovie && !it.title.isAnime }),
    ANIME("Anime", { it.title.isAnime }),
}

@Composable
fun LibraryScreen(model: TicketModel) {
    var shelf by rememberSaveable { mutableStateOf(Shelf.WATCHING) }
    var filter by rememberSaveable { mutableStateOf(Filter.ALL) }
    val list = model.items.orEmpty().values.filter { it.shelf == shelf && filter.match(it) }.sortedByDescending { it.entry!!.activeAt }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(start = 12.dp, end = 12.dp, top = 16.dp)) {
            Shelf.entries.forEach { s ->
                val on = s == shelf
                Box(
                    Modifier.heightIn(min = 48.dp).clickable(role = Role.Tab) { shelf = s }.semantics { selected = on }.padding(horizontal = 8.dp)
                        .drawBehind { if (on) drawRect(Color.White, Offset(0f, size.height - 3.dp.toPx()), Size(size.width, 3.dp.toPx())) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(s.name.lowercase().replaceFirstChar(Char::uppercase), Modifier.heightIn(min = 48.dp).wrapContentHeight().alpha(if (on) 1f else .65f),
                        style = Type.nav.copy(fontWeight = FontWeight.W700))
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 4.dp, bottom = 4.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Picker(filter.label, Filter.entries.map { it to it.label }, { filter = it })
            IconAction(Icons.settings, "Settings") { model.go(Screen.Settings) }
        }
        if (list.isEmpty()) Text("Nothing here yet.", Modifier.padding(20.dp).alpha(.78f))
        else LazyVerticalGrid(
            GridCells.Adaptive(100.dp), Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            items(list, key = { it.id }) { item ->
                Column(Modifier.animateItem().clickable { model.go(Screen.Title(item.id)) }.semantics(mergeDescendants = true) { contentDescription = item.title.name }) {
                    Poster(item.title.poster, item.title.name, Modifier.fillMaxWidth().aspectRatio(2 / 3f).clip(RoundedCornerShape(7.dp)))
                    if (shelf == Shelf.WATCHING) Text(item.progress.next?.let(item.progress::label) ?: "Caught up", Modifier.padding(top = 5.dp),
                        style = Type.strong, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
fun SettingsScreen(model: TicketModel) = Column(Modifier.fillMaxSize()) {
    Row(Modifier.padding(top = 4.dp, start = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        IconAction(Icons.back, "Back") { model.back() }
        Text("Settings", style = Type.title)
    }
    Text("This product uses TMDB and the TMDB APIs but is not endorsed, certified, or otherwise approved by TMDB.",
        Modifier.padding(20.dp).alpha(.78f))
}
