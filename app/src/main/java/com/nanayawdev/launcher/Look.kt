package com.nanayawdev.launcher

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Immutable
class Colours(val ground: Color, val tile: Color, val line: Color, val text: Color, val quiet: Color, val accent: Color)

val DarkColours = Colours(
    ground = Color(0xFF101211), tile = Color(0xFF1E2220), line = Color(0xFF343936),
    text = Color(0xFFF2F3F1), quiet = Color(0xFFA3A8A4), accent = Color(0xFF7FD6A8),
)
val LightColours = Colours(
    ground = Color(0xFFF6F7F5), tile = Color(0xFFE6E9E5), line = Color(0xFFCDD2CD),
    text = Color(0xFF151816), quiet = Color(0xFF5A615C), accent = Color(0xFF0B6B47),
)
val LocalColours = staticCompositionLocalOf { DarkColours }

private val tileShape = RoundedCornerShape(16.dp)

@Composable
fun Words(
    text: String,
    modifier: Modifier = Modifier,
    size: TextUnit = 16.sp,
    colour: Color = LocalColours.current.text,
    weight: FontWeight = FontWeight.Normal,
    align: TextAlign = TextAlign.Start,
    lines: Int = Int.MAX_VALUE,
) = BasicText(
    text, modifier, maxLines = lines, overflow = TextOverflow.Ellipsis,
    style = TextStyle(color = colour, fontSize = size, fontWeight = weight, textAlign = align),
)

@Composable
fun Glyph(id: Int, modifier: Modifier = Modifier, size: Dp = 22.dp, colour: Color = LocalColours.current.text, says: String? = null) =
    Image(painterResource(id), says, modifier.size(size), colorFilter = ColorFilter.tint(colour))

/** The square with an app's icon in it. */
@Composable
fun AppIcon(app: InstalledApp, own: OwnIcon?, modifier: Modifier = Modifier) {
    val colours = LocalColours.current
    Box(modifier.size(52.dp).clip(tileShape).background(colours.tile), Alignment.Center) {
        if (app.glyph != null) {
            Glyph(app.glyph, size = 26.dp)
        } else if (own != null) {
            Image(own.image, null, Modifier.fillMaxSize(), colorFilter = if (own.flat) ColorFilter.tint(colours.text) else null)
        }
    }
}
