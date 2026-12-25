package com.melihgurlek.ticket.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.melihgurlek.ticket.R
import com.melihgurlek.ticket.core.Tint
import com.melihgurlek.ticket.data.Item

/** The screen colour and the paper of the stub. Both come from the poster. */
@Immutable
data class Shade(val screen: Color, val paper: Color)

val Neutral = Shade(Color(0xFF20272B), Color(0xFFEDF0F1))
val Ink = Color(0xFF1C2429)

fun shadeOf(item: Item?): Shade {
    val t = item?.title?.tint?.let(Tint::unpack) ?: return Neutral
    return Shade(Color.hsl(t.hue % 360, t.saturation, .19f), Color.hsl(t.hue % 360, t.saturation * .7f, .94f))
}

@OptIn(ExperimentalTextApi::class)
private val Schibsted = FontFamily(listOf(400, 500, 600, 700, 800).map {
    Font(R.font.schibsted, FontWeight(it), variationSettings = FontVariation.Settings(FontVariation.weight(it)))
})

private val Body = TextStyle(fontFamily = Schibsted, fontSize = 16.sp, lineHeight = 21.sp)

object Type {
    val body = Body
    val strong = Body.copy(fontWeight = FontWeight.W600)
    val nav = Body.copy(fontSize = 17.sp, fontWeight = FontWeight.W600)
    val row = Body.copy(fontSize = 18.sp, lineHeight = 21.sp, fontWeight = FontWeight.W700)
    val title = Body.copy(fontSize = 26.sp, lineHeight = 29.sp, fontWeight = FontWeight.W700, letterSpacing = (-.5).sp)
    val stub = Body.copy(fontSize = 31.sp, lineHeight = 34.sp, fontWeight = FontWeight.W700, letterSpacing = (-.8).sp)
    val stamp = Body.copy(fontSize = 27.sp, lineHeight = 30.sp, fontWeight = FontWeight.W700, letterSpacing = 2.sp)
    val stubName = Body.copy(lineHeight = 19.sp, fontWeight = FontWeight.W500)
}

@Composable
fun TicketTheme(content: @Composable () -> Unit) = MaterialTheme(
    colorScheme = darkColorScheme(primary = Color.White, background = Neutral.screen, surface = Neutral.screen),
    typography = Typography(bodyLarge = Body, bodyMedium = Body, labelLarge = Type.strong),
    content = content,
)

object Icons {
    private fun icon(vararg paths: Pair<String, Float>) = ImageVector.Builder(
        defaultWidth = 26.dp, defaultHeight = 26.dp, viewportWidth = 26f, viewportHeight = 26f,
    ).apply {
        paths.forEach { (d, width) ->
            addPath(addPathNodes(d), stroke = SolidColor(Color.White), strokeLineWidth = width,
                strokeLineCap = StrokeCap.Round, strokeLineJoin = StrokeJoin.Round)
        }
    }.build()

    private fun circle(x: Float, y: Float, r: Float) = "M${x - r} ${y}a$r $r 0 1 0 ${2 * r} 0a$r $r 0 1 0 ${-2 * r} 0"

    val search = icon(circle(11f, 11f, 7.5f) to 2.7f, "M17 17l6 6" to 2.7f)
    val back = icon("M16 5l-8 8 8 8" to 2.7f)
    val check = icon("M5 14l5.5 5.5L21 7.5" to 2.7f)
    val more = icon("M13 6v.01M13 13v.01M13 20v.01" to 4f)
    val down = icon("M7 10l6 6 6-6" to 2.7f)
    val settings = icon("M11.0 5.7L11.4 2.5L14.6 2.5L15.0 5.7L16.8 6.4L19.3 4.5L21.5 6.7L19.6 9.2L20.3 11.0L23.5 11.4L23.5 14.6L20.3 15.0L19.6 16.8L21.5 19.3L19.3 21.5L16.8 19.6L15.0 20.3L14.6 23.5L11.4 23.5L11.0 20.3L9.2 19.6L6.7 21.5L4.5 19.3L6.4 16.8L5.7 15.0L2.5 14.6L2.5 11.4L5.7 11.0L6.4 9.2L4.5 6.7L6.7 4.5L9.2 6.4z" to 2.3f, circle(13f, 13f, 3.2f) to 2.3f)
    val star = ImageVector.Builder(defaultWidth = 26.dp, defaultHeight = 26.dp, viewportWidth = 26f, viewportHeight = 26f).apply {
        addPath(addPathNodes("M13 2.5l3.2 6.9 7.5.9-5.5 5.2 1.4 7.4L13 19.2l-6.6 3.7 1.4-7.4L2.3 10.3l7.5-.9z"), fill = SolidColor(Color.White))
    }.build()
}
