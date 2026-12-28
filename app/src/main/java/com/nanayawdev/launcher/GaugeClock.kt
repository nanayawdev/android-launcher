package com.nanayawdev.launcher

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.toArgb
import kotlin.math.cos
import kotlin.math.sin

// Degrees clockwise from the right. The gap is at the bottom.
private const val START = 108f
private const val TURN = 324f

private const val LAST_TEN = 50
private val space = Regex("[\\s\\u00A0\\u202F]+")

/** A dial that fills up as the hour goes by, with its last ten minutes in red and the time in the middle. Drawn once a minute. */
@Composable
fun GaugeClock(now: Now, modifier: Modifier) {
    val colours = LocalColours.current
    Spacer(
        modifier.drawWithCache {
            val radius = size.minDimension / 2
            val picture = Bitmap.createBitmap(size.width.toInt(), size.height.toInt(), Bitmap.Config.ARGB_8888)
            val canvas = Canvas(picture).apply { translate(size.width / 2, size.height / 2) }
            val minute = now.digits.takeLast(2).toInt()
            val white = colours.text.toArgb()
            val orange = (if (colours.dark) 0xFFFF7043 else 0xFFE2551F).toInt()
            val red = (if (colours.dark) 0xFFF0483E else 0xFFC62828).toInt()

            fun pen(colour: Int, thick: Float) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = colour
                style = Paint.Style.STROKE
                strokeWidth = radius * thick
            }
            fun angle(minutes: Int) = START + TURN * minutes / 60
            val rim = radius * .975f
            fun arc(from: Int, to: Int, paint: Paint) {
                if (to > from) canvas.drawArc(-rim, -rim, rim, rim, angle(from), angle(to) - angle(from), false, paint)
            }
            arc(minute, LAST_TEN, pen(white, .008f))
            arc(maxOf(minute, LAST_TEN), 60, pen(red, .008f))
            arc(0, minute, pen(orange, .036f))

            val label = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = white
                textSize = radius * .105f
                typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                textAlign = Paint.Align.CENTER
            }
            fun write(text: String, x: Float, y: Float, paint: Paint) = canvas.drawText(text, x, y - (paint.ascent() + paint.descent()) / 2, paint)

            for (mark in 0..60) {
                val turn = Math.toRadians(angle(mark).toDouble())
                val x = cos(turn).toFloat()
                val y = sin(turn).toFloat()
                val long = mark % 10 == 0
                val from = radius * .915f
                val to = radius * if (long) .755f else .84f
                canvas.drawLine(x * from, y * from, x * to, y * to, pen(if (mark >= LAST_TEN) red else white, if (long) .016f else .009f))
                if (long) write("%02d".format(mark), x * radius * .655f, y * radius * .655f, label)
            }

            // The time the way the phone writes it, with any AM or PM small below.
            val (time, half) = now.time.split(space).partition { part -> part.any(Char::isDigit) }
            val big = Paint(label).apply { textSize = radius * .39f }
            write(time.joinToString(" "), 0f, 0f, big)
            if (half.isNotEmpty()) write(half.joinToString(" "), 0f, radius * .30f, Paint(label).apply { textSize = radius * .13f })

            val image = picture.finished()
            onDrawBehind { drawImage(image) }
        },
    )
}
