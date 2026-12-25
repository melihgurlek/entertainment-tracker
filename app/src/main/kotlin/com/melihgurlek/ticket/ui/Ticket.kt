package com.melihgurlek.ticket.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.melihgurlek.ticket.core.Shelf
import com.melihgurlek.ticket.core.dayLabel
import com.melihgurlek.ticket.data.Item
import com.melihgurlek.ticket.data.Tmdb
import java.time.LocalDate
import java.util.Locale
import kotlinx.coroutines.launch

/** Rounded at the bottom, with a bite out of each top corner where it meets the poster. */
private object StubShape : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val r = with(density) { 14.dp.toPx() }
        val bite = with(density) { 11.dp.toPx() }
        val body = Path().apply {
            addRoundRect(RoundRect(Rect(Offset.Zero, size), CornerRadius.Zero, CornerRadius.Zero, CornerRadius(r), CornerRadius(r)))
        }
        val bites = Path().apply {
            addOval(Rect(Offset.Zero, bite))
            addOval(Rect(Offset(size.width, 0f), bite))
        }
        return Outline.Generic(Path.combine(PathOperation.Difference, body, bites))
    }
}

private data class StubText(val label: String, val name: String, val done: Boolean = false, val out: Boolean = true, val stamped: Boolean = false)

private fun stubText(item: Item): StubText {
    if (item.isMovie) {
        if (item.movieWatched) return StubText("Watched", "", done = true)
        item.comes?.let { return StubText(comesLabel(it, item.progress.today), "", out = false) }
        val m = item.title.runtime ?: return StubText("Not watched", "")
        return StubText(if (m < 60) "${m}m" else "${m / 60}h ${m % 60}m", "")
    }
    val p = item.progress
    p.next?.let { return StubText(p.label(it), it.name) }
    // Under the last stub: why there is no other one.
    val comes = item.comes?.let { comesLabel(it, p.today) }
    return when {
        item.shelf == Shelf.FINISHED || p.finished -> StubText("Finished", "", out = false, stamped = true)
        p.outCount == 0 -> StubText(comes ?: "Not out yet", "", out = false)
        else -> StubText("Caught up", comes?.let { "Next episode ${it.replaceFirstChar { c -> c.lowercase() }}" } ?: "No date for the next one yet", out = false, stamped = true)
    }
}

/** "Out tomorrow", "Out Friday", "Out 12 Jan". */
fun comesLabel(day: LocalDate, today: LocalDate) = "Out " + dayLabel(day, today).let { if (it == "Tomorrow") "tomorrow" else it }

@Composable
fun stubHeight(): Dp = 104.dp * LocalDensity.current.fontScale.coerceIn(1f, 1.6f)

/** Tap to tear it off. The next episode is already underneath, or "Caught up" after the last one. */
@Composable
fun Stub(item: Item, shade: Shade, onTear: () -> Boolean, modifier: Modifier = Modifier) {
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val fall = remember(item.id) { Animatable(0f) }
    var falling by remember(item.id) { mutableStateOf<StubText?>(null) }
    val now = stubText(item)
    val latest by rememberUpdatedState(now)
    // 0 is a stamp still in the air, 1 is on the paper.
    val press = remember(item.id) { Animatable(1f) }
    val tear: () -> Unit = {
        if (onTear()) {
            haptics.performHapticFeedback(HapticFeedbackType.Confirm)
            falling = now
            scope.launch {
                fall.snapTo(0f)
                press.snapTo(0f)
                fall.animateTo(1f, tween(TEAR_MS, easing = CubicBezierEasing(.45f, 0f, .85f, .55f)))
                falling = null
                if (latest.stamped) {
                    press.animateTo(1f, tween(STAMP_MS, easing = CubicBezierEasing(.6f, 0f, 1f, .6f)))
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                } else press.snapTo(1f)
            }
        }
    }
    val spoken = when {
        !now.out -> listOf(item.title.name, now.label, now.name).filter { it.isNotEmpty() }.joinToString()
        !item.isMovie -> "Mark ${item.title.name}, ${now.label} watched"
        now.done -> "${item.title.name}, watched. Unmark"
        else -> "Mark ${item.title.name} watched"
    }
    Box(modifier.fillMaxWidth().height(stubHeight())) {
        if (now.stamped) StampFace(now.label, now.name, shade, { press.value }, Modifier.clip(StubShape).clearAndSetSemantics { contentDescription = spoken })
        else if (!now.out) StubFace(now.label, now.name, null, shade, Modifier.clip(StubShape).clearAndSetSemantics { contentDescription = spoken })
        else StubFace(now.label, now.name, Icons.check, shade, Modifier
            .clip(StubShape)
            .clickable(onClick = tear)
            .clearAndSetSemantics {
                contentDescription = spoken
                role = Role.Button
                onClick { tear(); true }
            }, outlined = !now.done)
        falling?.let {
            // Filled as it falls: this one is watched now.
            StubFace(it.label, it.name, Icons.check, shade, Modifier
                .graphicsLayer {
                    val t = fall.value
                    transformOrigin = TransformOrigin(0f, 0f)
                    rotationZ = 13f * t
                    translationX = 24.dp.toPx() * t * t
                    translationY = 5.dp.toPx() * (t * 5).coerceAtMost(1f) + 300.dp.toPx() * t * t
                    alpha = 1f - ((t - .55f) / .45f).coerceIn(0f, 1f)
                }
                .clip(StubShape)
                .clearAndSetSemantics {})
        }
    }
}

/** The ticket after its last episode, with [label] stamped across it. */
@Composable
private fun StampFace(label: String, name: String, shade: Shade, press: () -> Float, modifier: Modifier) = Box(modifier) {
    StubFace("", "", null, shade)
    Column(Modifier.align(Alignment.Center).padding(horizontal = 14.dp), Arrangement.spacedBy(9.dp), Alignment.CenterHorizontally) {
        BasicText(
            label.uppercase(Locale.ENGLISH),
            Modifier.graphicsLayer {
                val t = press()
                rotationZ = if (name.isEmpty()) -5f else -3f
                scaleX = 2.2f - 1.2f * t
                scaleY = scaleX
                alpha = (t * 3).coerceAtMost(1f)
            }.border(3.dp, shade.screen, RoundedCornerShape(7.dp)).padding(horizontal = 14.dp, vertical = if (name.isEmpty()) 6.dp else 3.dp),
            style = Type.stamp.copy(color = shade.screen), maxLines = 1, softWrap = false,
            autoSize = TextAutoSize.StepBased(minFontSize = 12.sp, maxFontSize = 27.sp, stepSize = 1.sp),
        )
        if (name.isNotEmpty()) Text(name, color = shade.screen, style = Type.stubName, textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
fun StubFace(label: String, name: String, icon: ImageVector?, shade: Shade, modifier: Modifier = Modifier, outlined: Boolean = false) {
    Row(
        modifier.fillMaxSize().background(shade.paper).drawBehind {
            // Perforation along the tear line.
            var x = 18.dp.toPx()
            while (x < size.width - 14.dp.toPx()) {
                drawCircle(shade.screen, 2.5.dp.toPx(), Offset(x, 0f))
                x += 12.dp.toPx()
            }
        }.padding(start = 18.dp, end = 14.dp, top = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            BasicText(label, style = Type.stub.copy(color = shade.screen), maxLines = 1, softWrap = false,
                autoSize = TextAutoSize.StepBased(minFontSize = 18.sp, maxFontSize = 31.sp, stepSize = 1.sp))
            if (name.isNotEmpty()) Text(name, Modifier.padding(top = 3.dp), color = shade.screen, style = Type.stubName,
                maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        if (icon == null) return@Row
        val circle = Modifier.size(52.dp)
        Box(
            if (outlined) circle.border(2.5.dp, shade.screen, CircleShape) else circle.background(shade.screen, CircleShape),
            contentAlignment = Alignment.Center,
        ) { Icon(icon, null, tint = if (outlined) shade.screen else shade.paper) }
    }
}

/** Falls back to the title itself when there is no poster, or it can't be loaded. */
@Composable
fun Poster(path: String?, name: String, modifier: Modifier = Modifier, width: Int = 500, showName: Boolean = true) {
    Box(modifier.background(Color.White.copy(alpha = .08f)), contentAlignment = Alignment.BottomStart) {
        var failed by remember(path) { mutableStateOf(path == null) }
        if (failed) {
            if (showName) Text(name, Modifier.padding(10.dp), style = Type.strong, maxLines = 5, overflow = TextOverflow.Ellipsis)
        } else AsyncImage(Tmdb.poster(path!!, width), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, onError = { failed = true })
    }
}

fun Modifier.stubClick(onClick: () -> Unit) = clip(StubShape).clickable(role = Role.Button, onClick = onClick)
