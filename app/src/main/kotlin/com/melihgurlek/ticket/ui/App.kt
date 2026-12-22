package com.melihgurlek.ticket.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.ModalBottomSheetProperties
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun App(model: TicketModel) = TicketTheme {
    val screen = model.screen
    val items = model.items.orEmpty()
    val shade = when (screen) {
        is Screen.Title -> shadeOf(items[screen.id])
        Screen.Continue -> shadeOf(items[model.current].takeIf { model.continuing().isNotEmpty() })
        else -> Neutral
    }
    val background by animateColorAsState(shade.screen, tween(400), label = "screen")
    val holder = rememberSaveableStateHolder()
    BackHandler(model.stack.size > 1) { model.back() }

    CompositionLocalProvider(LocalContentColor provides Color.White) {
        Column(Modifier.fillMaxSize().background(background).systemBarsPadding().imePadding()) {
            Box(Modifier.weight(1f).fillMaxWidth()) {
                if (screen != null) AnimatedContent(screen, transitionSpec = { fadeIn(tween(160)) togetherWith fadeOut(tween(90)) }, label = "screen") { s ->
                    holder.SaveableStateProvider(s.toString()) {
                        when (s) {
                            Screen.Continue -> ContinueScreen(model)
                            Screen.Library -> LibraryScreen(model)
                            Screen.Search -> SearchScreen(model)
                            Screen.Settings -> SettingsScreen(model)
                            is Screen.Title -> items[s.id]?.let { TitleScreen(model, it, background) }
                        }
                    }
                }
                SnackBar(model, Modifier.align(Alignment.BottomCenter))
            }
            if (!WindowInsets.isImeVisible) NavBar(model)
        }
    }
}

@Composable
private fun NavBar(model: TicketModel) = Row(
    Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(start = 14.dp, end = 12.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    for ((to, name) in listOf(Screen.Continue to "Continue", Screen.Library to "Library")) {
        val on = model.screen == to
        Box(
            Modifier.heightIn(min = 48.dp).clickable(role = Role.Tab) { model.go(to) }.semantics { selected = on }.padding(horizontal = 14.dp),
            contentAlignment = Alignment.Center,
        ) { Text(name, Modifier.alpha(if (on) 1f else .7f), style = Type.nav) }
    }
    Spacer(Modifier.weight(1f))
    IconAction(Icons.search, "Search") { model.newSearch() }
}

@Composable
private fun SnackBar(model: TicketModel, modifier: Modifier) {
    val snack = model.snack
    var last by remember { mutableStateOf(snack) }
    if (snack != null) last = snack
    val access = LocalAccessibilityManager.current
    LaunchedEffect(snack) {
        if (snack == null) return@LaunchedEffect
        // Longer for someone who has asked Android for more time.
        delay(access?.calculateRecommendedTimeoutMillis(6000, containsText = true, containsControls = snack.undo != null) ?: 6000)
        model.dismiss(snack)
    }
    AnimatedVisibility(snack != null, modifier, slideInVertically { it * 2 } + fadeIn(), slideOutVertically { it * 2 } + fadeOut()) {
        val s = last ?: return@AnimatedVisibility
        Row(
            Modifier.padding(horizontal = 20.dp, vertical = 8.dp).fillMaxWidth().heightIn(min = 56.dp)
                .background(Color.White, RoundedCornerShape(12.dp)).padding(start = 20.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(s.text, Modifier.weight(1f).padding(vertical = 8.dp).semantics { liveRegion = LiveRegionMode.Polite }, color = Ink,
                style = Type.strong, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (s.rate != null) SnackButton("Rate") { model.openToRate(s) }
            if (s.undo != null) SnackButton("Undo") { model.undo(s) }
        }
    }
}

@Composable
private fun SnackButton(name: String, onClick: () -> Unit) = Box(
    Modifier.heightIn(min = 48.dp).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 14.dp),
    contentAlignment = Alignment.Center,
) { Text(name, color = Ink, style = Type.strong.copy(fontWeight = FontWeight.W800)) }

@Composable
fun IconAction(icon: ImageVector, name: String, onClick: () -> Unit) =
    IconButton(onClick, Modifier.size(48.dp)) { Icon(icon, name, tint = Color.White) }

/** A line of text that opens a short list. */
@Composable
fun <T> Picker(value: String, options: List<Pair<T, String>>, onPick: (T) -> Unit, modifier: Modifier = Modifier, style: TextStyle = Type.strong) {
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        Row(
            Modifier.heightIn(min = 48.dp).clickable(role = Role.DropdownList) { open = true }.padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(value, Modifier.weight(1f, fill = false), style = style, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Icon(Icons.down, null, Modifier.padding(start = 4.dp).size(18.dp))
        }
        DropdownMenu(open, { open = false }, containerColor = Color.White) {
            options.forEach { (key, name) ->
                DropdownMenuItem({ Text(name, color = Ink) }, { open = false; onPick(key) })
            }
        }
    }
}

class SheetContent(val title: String, val actions: List<Pair<String, () -> Unit>>)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Sheet(content: SheetContent, onClose: () -> Unit) = ModalBottomSheet(
    onClose, containerColor = Color.White, dragHandle = null,
    // The status bar stays over the dark screen, the navigation bar over the white sheet.
    properties = ModalBottomSheetProperties(isAppearanceLightStatusBars = false, isAppearanceLightNavigationBars = true),
) {
    Column(Modifier.padding(top = 18.dp, bottom = 12.dp)) {
        Text(content.title, Modifier.padding(horizontal = 24.dp, vertical = 6.dp), color = Ink, style = Type.strong.copy(fontWeight = FontWeight.W700))
        content.actions.forEach { (name, run) ->
            Box(
                Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable(role = Role.Button) { onClose(); run() }.padding(horizontal = 24.dp),
                contentAlignment = Alignment.CenterStart,
            ) { Text(name, color = Ink, style = Type.nav.copy(fontWeight = FontWeight.W500)) }
        }
    }
}
