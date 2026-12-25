package com.melihgurlek.ticket.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PageSize
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.max
import androidx.compose.ui.unit.min
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** How long "Caught up" is shown once the last stub has fallen. */
private const val HOLD_MS = 900L

private val Top = RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp)

@Composable
fun ContinueScreen(model: TicketModel) {
    if (model.items == null) return
    val list = model.continuing()
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val stub = stubHeight()
        val art = min(456.dp, maxHeight - stub - 144.dp).coerceAtLeast(150.dp)
        val width = min(max(art * 2 / 3, 264.dp), maxWidth - 48.dp)
        // The last show leaving fades into the empty screen; opening the app to it doesn't.
        val empty = remember { Animatable(1f) }
        if (list.isEmpty()) {
            LaunchedEffect(Unit) { empty.animateTo(1f, tween(200)) }
            Column(Modifier.graphicsLayer { alpha = empty.value }.align(Alignment.TopCenter).padding(top = 20.dp).width(width)) { NothingYet(model, Modifier.height(art)) }
            return@BoxWithConstraints
        }
        val pager = rememberPagerState { list.size }
        val scope = rememberCoroutineScope()
        val at = pager.currentPage.coerceIn(list.indices)
        LaunchedEffect(list[at].id) { model.current = list[at].id }
        LaunchedEffect(model.focus, list.map { it.id }) {
            val i = list.indexOfFirst { it.id == model.focus }
            if (i >= 0) { pager.scrollToPage(i); model.focus = null }
        }
        // After its last stub a show stays long enough to read why, then Continue turns to the next one.
        val spent = list.find { !it.waiting }?.id
        val finished = list.any { !it.waiting && it.progress.finished }
        LaunchedEffect(spent) {
            if (spent == null) {
                empty.snapTo(1f) // Undo can come halfway through the fade.
                return@LaunchedEffect
            }
            try {
                delay(TEAR_MS + HOLD_MS + if (finished) STAMP_MS + 200 else 0)
                val i = list.indexOfFirst { it.id == spent }
                if (list.size == 1) empty.animateTo(0f, tween(200))
                else if (pager.currentPage == i) pager.animateScrollToPage(if (i < list.lastIndex) i + 1 else i - 1)
            } finally {
                model.left(spent) // Also when a swipe takes over.
            }
        }
        // As tall as the screen, so a falling stub isn't cut off.
        HorizontalPager(
            pager, Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = (maxWidth - width) / 2, end = (maxWidth - width) / 2, top = 20.dp),
            pageSize = PageSize.Fixed(width), pageSpacing = 14.dp, verticalAlignment = Alignment.Top,
            key = { list[it].id },
        ) { page ->
            val item = list.getOrNull(page) ?: return@HorizontalPager
            Column(Modifier.fillMaxHeight().graphicsLayer { alpha = if (list.size == 1) empty.value else 1f }) {
                Poster(item.title.poster, item.title.name, Modifier.fillMaxWidth().height(art).clip(Top)
                    .clickable { model.go(Screen.Title(item.id)) }.semantics { contentDescription = "Open ${item.title.name}" })
                Stub(item, shadeOf(item), { model.tear(item) })
            }
        }
        if (list.size > 1) {
            val strip = rememberLazyListState()
            val half = with(LocalDensity.current) { ((maxWidth - 58.dp) / 2).roundToPx() }
            LaunchedEffect(at, list.size) { strip.animateScrollToItem(at, -half) }
            LazyRow(
                Modifier.align(Alignment.TopCenter).padding(top = 20.dp + art + stub + 20.dp).height(88.dp), strip,
                contentPadding = PaddingValues(horizontal = 24.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically,
            ) {
                itemsIndexed(list, key = { _, it -> it.id }) { i, item ->
                    val on = i == at
                    val w by animateDpAsState(if (on) 58.dp else 48.dp, label = "thumb")
                    val a by animateFloatAsState(if (on) 1f else .6f, label = "thumb")
                    Poster(item.title.poster, item.title.name, Modifier.animateItem().size(w, w * 1.5f).alpha(a).clip(RoundedCornerShape(5.dp))
                        .clickable { scope.launch { pager.animateScrollToPage(i) } }
                        .semantics { contentDescription = "Go to ${item.title.name}" }, showName = false)
                }
            }
        }
    }
}

@Composable
private fun NothingYet(model: TicketModel, art: Modifier) {
    Column(
        art.fillMaxWidth().background(Color.White.copy(alpha = .08f), Top).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.Bottom),
    ) {
        Text("Nothing in progress", style = Type.title)
        Text("Find a show and tap the last episode you saw. The next one will wait here.", Modifier.alpha(.78f))
    }
    Box(Modifier.height(stubHeight())) {
        StubFace("Find a show", "", Icons.search, Neutral, Modifier.stubClick { model.newSearch() })
    }
}
