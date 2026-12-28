package com.nanayawdev.launcher

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** The home screen is dark above and light below, or the other way round, so it needs two ink colours. */
@Immutable
data class Colours(
    val dark: Boolean, val ground: Color, val raised: Color, val line: Color,
    val text: Color, val quiet: Color, val below: Color,
)

val DarkColours = Colours(
    dark = true, ground = Color(0xFF1D1D1D), raised = Color(0xFF2A2A2A), line = Color(0xFF444444),
    text = Color(0xFFFFFFFF), quiet = Color(0xFFA6A6A6), below = Color(0xFF0A0A0A),
)
val LightColours = Colours(
    dark = false, ground = Color(0xFFE2E2E2), raised = Color(0xFFF3F3F3), line = Color(0xFFBDBDBD),
    text = Color(0xFF0A0A0A), quiet = Color(0xFF5C5C5C), below = Color(0xFFFFFFFF),
)
private val DarkAllOver = DarkColours.copy(below = DarkColours.text)
private val LightAllOver = LightColours.copy(below = LightColours.text)

/** Most of our wallpapers turn the opposite colour at the bottom. The rest, and people's own pictures, are the same [allOver]. */
fun coloursFor(dark: Boolean, allOver: Boolean) = when {
    allOver -> if (dark) DarkAllOver else LightAllOver
    else -> if (dark) DarkColours else LightColours
}

val LocalColours = staticCompositionLocalOf { DarkColours }

/** For the battery line. Everything else is in the phone's own font. */
val Narrow = FontFamily(Font(R.font.antonio, FontWeight.SemiBold, variationSettings = FontVariation.Settings(FontVariation.weight(600))))

@Composable
fun Words(
    text: String,
    modifier: Modifier = Modifier,
    size: TextUnit = 16.sp,
    colour: Color = LocalColours.current.text,
    weight: FontWeight = FontWeight.Normal,
    align: TextAlign = TextAlign.Start,
    lines: Int = Int.MAX_VALUE,
    font: FontFamily = FontFamily.Default,
    spacing: TextUnit = TextUnit.Unspecified,
) = BasicText(
    text, modifier, maxLines = lines, overflow = TextOverflow.Ellipsis,
    style = TextStyle(color = colour, fontSize = size, fontWeight = weight, fontFamily = font, letterSpacing = spacing, textAlign = align),
)

/** Android sends a picture that could still change to the graphics chip again and again. This makes one that can't. */
fun Bitmap.finished(): ImageBitmap = copy(Bitmap.Config.ARGB_8888, false).also { recycle() }.asImageBitmap()

private val pictures = HashMap<Pair<Int, Int>, ImageBitmap>()

/** An icon as a picture, drawn the first time it's needed. Drawing the lines again for every row made scrolling jerky. */
@Composable
private fun drawn(icon: Int, size: Dp): ImageBitmap {
    val context = LocalContext.current
    val pixels = with(LocalDensity.current) { size.roundToPx() }
    return pictures.getOrPut(icon to pixels) {
        val picture = Bitmap.createBitmap(pixels, pixels, Bitmap.Config.ARGB_8888)
        checkNotNull(context.getDrawable(icon)).apply { setBounds(0, 0, pixels, pixels) }.draw(Canvas(picture))
        picture.finished()
    }
}

@Composable
fun Glyph(id: Int, modifier: Modifier = Modifier, size: Dp = 22.dp, colour: Color = LocalColours.current.text, says: String? = null) =
    Image(drawn(id, size), says, modifier.size(size), colorFilter = ColorFilter.tint(colour))
