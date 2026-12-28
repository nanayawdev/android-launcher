package com.nanayawdev.launcher

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Which of a digit's 5 by 7 round dots are lit. Rounder than the ones on the dot clock. */
private val digitDots = listOf(
    "01110 10001 10001 10001 10001 10001 01110",
    "00100 01100 00100 00100 00100 00100 01110",
    "01110 10001 00001 00110 01000 10000 11111",
    "01110 10001 00001 00110 00001 10001 01110",
    "10001 10001 10001 01111 00001 00001 00001",
    "11111 10000 10000 11110 00001 10001 01110",
    "01110 10000 10000 11110 10001 10001 01110",
    "11111 00001 00001 00010 00100 00100 00100",
    "01110 10001 10001 01110 10001 10001 01110",
    "01110 10001 10001 01111 00001 00001 01110",
).map { it.split(' ') }

/**
 * A watch face: the hour above the minutes, and twelve marks around them. Two bright dots point at the hour and four
 * at the minute. It's black in light colours too, as a watch would be. Drawn once a minute.
 */
@Composable
fun WatchClock(digits: String, modifier: Modifier) = Spacer(
    modifier.drawWithCache {
        val radius = size.minDimension / 2
        val step = radius * .062f
        val picture = Bitmap.createBitmap(size.width.toInt(), size.height.toInt(), Bitmap.Config.ARGB_8888)
        val canvas = Canvas(picture).apply { translate(size.width / 2, size.height / 2) }
        fun ink(colour: Int, strength: Int = 255) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = colour
            alpha = strength
        }

        canvas.drawCircle(0f, 0f, radius - 1, ink(Color.rgb(10, 10, 10)))
        // Light falling across the glass.
        canvas.save()
        canvas.clipPath(Path().apply { addCircle(0f, 0f, radius - 1, Path.Direction.CW) })
        canvas.drawPath(
            Path().apply {
                moveTo(radius * .62f, -radius)
                lineTo(-radius, radius * 1.05f)
                lineTo(-radius, -radius)
                close()
            },
            ink(Color.WHITE, 16),
        )
        canvas.restore()
        val rim = radius * .012f
        canvas.drawCircle(0f, 0f, radius - 1 - rim / 2, ink(Color.WHITE, 46).apply {
            style = Paint.Style.STROKE
            strokeWidth = rim
        })

        val lit = ink(Color.WHITE)
        val dot = step * .5f
        listOf(-5f to 0, 1f to 1).forEach { (x, place) ->
            listOf(-7.25f to 0, 1.25f to 2).forEach { (y, line) ->
                digitDots[digits[line + place].digitToInt()].forEachIndexed { row, dots ->
                    dots.forEachIndexed { column, on -> if (on == '1') canvas.drawCircle((x + column) * step, (y + row) * step, dot, lit) }
                }
            }
        }

        // Marks and pointers go round clockwise from the top, 60 places to a turn.
        fun around(place: Int, far: Float, size: Float, paint: Paint) {
            val turn = place * 2 * PI.toFloat() / 60
            canvas.drawCircle(sin(turn) * far, -cos(turn) * far, size, paint)
        }
        val hour = digits.take(2).toInt() % 12 * 5
        val minute = digits.takeLast(2).toInt()
        val edge = radius * .84f
        val faint = ink(Color.WHITE, 70)
        // A mark right beside a pointer would look like a smudge on it.
        val beside = listOf(minute, (minute + 1) % 60, (minute + 59) % 60, hour)
        for (place in 0 until 60 step 5) if (place !in beside) around(place, edge, radius * .029f, faint)
        val apart = step * .92f
        repeat(2) { around(hour, edge - it * apart, dot, lit) }
        repeat(4) { around(minute, edge - it * apart, dot, lit) }

        val image = picture.finished()
        onDrawBehind { drawImage(image) }
    },
)
