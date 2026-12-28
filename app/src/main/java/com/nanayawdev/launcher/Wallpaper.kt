package com.nanayawdev.launcher

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.graphics.Rect
import android.net.Uri
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Our wallpapers. Most are grey, and a tint makes another one without another file. One with a [night] picture is in
 * full colour, the same shade all over, with a drawing in its upper half. Add new ones at the end.
 */
enum class Ours(
    val title: Int, private val day: Int, private val red: Float = 1f, private val green: Float = 1f, private val blue: Float = 1f,
    private val night: Int? = null,
) {
    Fold(R.string.default_wallpaper, R.drawable.background),
    Dunes(R.string.dunes, R.drawable.dunes),
    Moonrise(R.string.moonrise, R.drawable.moonrise),
    Clay(R.string.clay, R.drawable.dunes, 1.05f, .89f, .79f),
    Night(R.string.night, R.drawable.moonrise, .83f, .92f, 1.08f),
    Forest(R.string.forest, R.drawable.background, .87f, 1f, .89f),
    Summit(R.string.summit, R.drawable.summit),
    Calabash(R.string.calabash, R.drawable.calabash, night = R.drawable.calabash_dark);

    val art get() = night != null

    fun picture(dark: Boolean) = if (dark && night != null) night else day

    /** Light above and dark below when the colours are light, with only [showing] of it left in the plain ground. */
    fun look(colours: Colours, showing: Float = 1f) = mix(colours, showing, !colours.dark && !art, red, green, blue)
}

/** Leaves only [showing] of a picture, mixed into the plain ground, and [turned] so that dark is light if asked. */
fun mix(colours: Colours, showing: Float, turned: Boolean = false, red: Float = 1f, green: Float = 1f, blue: Float = 1f): FloatArray {
    val ground = colours.ground.red * 255 * (1 - showing)
    val part = if (turned) -showing else showing
    val base = if (turned) 255 * showing else 0f
    return floatArrayOf(
        part * red, 0f, 0f, 0f, ground + base * red,
        0f, part * green, 0f, 0f, ground + base * green,
        0f, 0f, part * blue, 0f, ground + base * blue,
        0f, 0f, 0f, 1f, 0f,
    )
}

/** Someone's own picture, with how dark and how bright it gets, from 0 to 1. */
class OwnPicture(val image: ImageBitmap, val darkest: Float, val brightest: Float) {
    /** How much of it can show before the clock and icons on top get hard to read. */
    fun showing(colours: Colours): Float {
        val ground = colours.ground.red
        val room = if (colours.dark) (.45f - ground) / (brightest - ground).coerceAtLeast(.01f) else (ground - .5f) / (ground - darkest).coerceAtLeast(.01f)
        return if (room <= 0) 1f else room.coerceAtMost(1f)
    }
}

fun pictureFile(context: Context) = File(context.filesDir, "wallpaper.jpg")

fun forgetPicture(context: Context) = pictureFile(context).delete()

/** Keeps a copy cut to the screen's shape and size, so a big photo takes no more memory than it must. */
suspend fun keepPicture(context: Context, from: Uri, wide: Int, tall: Int): Boolean = withContext(Dispatchers.IO) {
    runCatching {
        val picture = ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, from)) { decoder, info, _ ->
            val scale = max(wide / info.size.width.toFloat(), tall / info.size.height.toFloat())
            val w = (info.size.width * scale).roundToInt().coerceAtLeast(wide)
            val h = (info.size.height * scale).roundToInt().coerceAtLeast(tall)
            decoder.setTargetSize(w, h)
            decoder.crop = Rect((w - wide) / 2, (h - tall) / 2, (w - wide) / 2 + wide, (h - tall) / 2 + tall)
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        }
        // Written beside the old one first, so a full phone can't leave half a picture.
        val fresh = File(context.filesDir, "wallpaper.new")
        val written = fresh.outputStream().use { picture.compress(Bitmap.CompressFormat.JPEG, 92, it) }
        written && fresh.renameTo(pictureFile(context))
    }.getOrDefault(false)
}

suspend fun readPicture(context: Context): OwnPicture? = withContext(Dispatchers.IO) {
    runCatching {
        val source = ImageDecoder.createSource(pictureFile(context))
        val small = ImageDecoder.decodeBitmap(source) { decoder, _, _ ->
            decoder.setTargetSize(18, 40)
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        }
        val light = (0 until small.width * small.height).map { small.getColor(it % small.width, it / small.width).run { .3f * red() + .59f * green() + .11f * blue() } }.sorted()
        OwnPicture(ImageDecoder.decodeBitmap(source).asImageBitmap(), light[light.size / 50], light[light.size - 1 - light.size / 50])
    }.getOrNull()
}

