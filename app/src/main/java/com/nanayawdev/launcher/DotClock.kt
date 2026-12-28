package com.nanayawdev.launcher

import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Paint
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.toArgb
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay

/** Which of a sign's 5 by 7 dots are lit, row by row. */
private val signs = mapOf(
    '0' to "01110 10001 10011 10101 11001 10001 01110",
    '1' to "00100 01100 00100 00100 00100 00100 01110",
    '2' to "01110 10001 00001 00010 00100 01000 11111",
    '3' to "11111 00010 00100 00010 00001 10001 01110",
    '4' to "00010 00110 01010 10010 11111 00010 00010",
    '5' to "11111 10000 11110 00001 00001 10001 01110",
    '6' to "00110 01000 10000 11110 10001 10001 01110",
    '7' to "11111 00001 00010 00100 01000 01000 01000",
    '8' to "01110 10001 10001 01110 10001 10001 01110",
    '9' to "01110 10001 10001 01111 00001 00010 01100",
    'A' to "01110 10001 10001 11111 10001 10001 10001",
    'P' to "11110 10001 10001 11110 10000 10000 10000",
    'M' to "10001 11011 10101 10101 10001 10001 10001",
).mapValues { it.value.split(' ') }

// Everything is measured in dots of the big digits.
private const val WIDE = 27f
private const val SMALL = .34f
private const val DIGITS_TOP = 3.3f
private const val TALL = DIGITS_TOP + 7

/** On for half a second, off for half, but only while the screen is showing. Phones set to no animations keep it on. */
@Composable
private fun rememberBlink(): State<Boolean> {
    val on = remember { mutableStateOf(true) }
    val owner = LocalLifecycleOwner.current
    val still = noAnimations()
    LaunchedEffect(owner, still) {
        on.value = true
        if (!still) owner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                val now = System.currentTimeMillis() % 1000
                on.value = now < 500
                delay(500 - now % 500)
            }
        }
    }
    return on
}

/** The time in glowing dots, with AM or PM above it. It's drawn once a minute; only the two dots in the middle blink. */
@Composable
fun DotClock(digits: String, afternoon: Boolean, modifier: Modifier = Modifier) {
    val colours = LocalColours.current
    val blink by rememberBlink()
    Spacer(
        modifier.fillMaxWidth().aspectRatio(WIDE / TALL).drawWithCache {
            val step = size.width / WIDE
            val edge = step.toInt() + 1
            fun paper(width: Float) = Bitmap.createBitmap(width.toInt() + 2 * edge, size.height.toInt() + 2 * edge, Bitmap.Config.ARGB_8888)
            fun Bitmap.canvas() = Canvas(this).apply { translate(edge.toFloat(), edge.toFloat()) }
            val picture = paper(size.width)
            var canvas = picture.canvas()
            val lit = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = colours.text.toArgb() }
            val unlit = Paint(lit).apply { alpha = if (colours.dark) 22 else 16 }

            fun dot(x: Float, y: Float, step: Float, on: Boolean) {
                val side = step * .82f
                fun draw(paint: Paint) = canvas.drawRoundRect(x, y, x + side, y + side, step * .16f, step * .16f, paint)
                if (on) draw(Paint(lit).apply {
                    alpha = if (colours.dark) 150 else 60
                    maskFilter = BlurMaskFilter(step * .38f, BlurMaskFilter.Blur.NORMAL)
                })
                draw(if (on) lit else unlit)
            }
            fun sign(sign: Char, x: Float, y: Float, step: Float) = signs.getValue(sign).forEachIndexed { row, dots ->
                dots.forEachIndexed { column, on -> dot(x + column * step, y + row * step, step, on == '1') }
            }

            val small = step * SMALL
            sign(if (afternoon) 'P' else 'A', 0f, 0f, small)
            sign('M', 6 * small, 0f, small)
            val top = DIGITS_TOP * step
            listOf(0, 6, 16, 22).forEachIndexed { i, column -> sign(digits[i], column * step, top, step) }
            fun middle(x: Float, on: Boolean) = listOf(1, 5).forEach { dot(x, top + it * step, step, on) }
            middle(13 * step, false)
            val middleLit = paper(step)
            canvas = middleLit.canvas()
            middle(0f, true)

            val image = picture.finished()
            val imageLit = middleLit.finished()
            onDrawBehind {
                drawImage(image, Offset(-edge.toFloat(), -edge.toFloat()))
                if (blink) drawImage(imageLit, Offset(13 * step - edge, -edge.toFloat()))
            }
        },
    )
}
