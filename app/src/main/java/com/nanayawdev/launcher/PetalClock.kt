package com.nanayawdev.launcher

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.sin

// All measured against the clock's radius.
private const val INSIDE = .37f
private const val SHORT = .60f
private const val CORNER = .035f
private const val GAP = .012f

/**
 * Twelve petals for the hours, with this hour's lit up. The short ones inside light up one by one, every five minutes,
 * and the minutes are in the middle. Drawn once a minute.
 */
@Composable
fun PetalClock(digits: String, modifier: Modifier) {
    val dark = LocalColours.current.dark
    Spacer(
        modifier.drawWithCache {
            val radius = size.minDimension / 2
            val picture = Bitmap.createBitmap(size.width.toInt(), size.height.toInt(), Bitmap.Config.ARGB_8888)
            val canvas = Canvas(picture).apply { translate(size.width / 2, size.height / 2) }
            val hour = digits.take(2).toInt() % 12
            val minute = digits.takeLast(2).toInt()

            val petal = (if (dark) 0xFF383734 else 0xFFC6C2BA).toInt()
            val waiting = (if (dark) 0xFF55534E else 0xFFB0ABA2).toInt()
            val lit = (if (dark) 0xFFE9E3DA else 0xFF22211E).toInt()
            val onPetal = (if (dark) 0xFFB9B5AD else 0xFF4A4843).toInt()
            val onLit = (if (dark) 0xFF141310 else 0xFFF4F0E9).toInt()

            /** From [from] to [to], drawn a little small and then thickened with a round pen, which rounds its corners. */
            fun petal(place: Int, from: Float, to: Float, colour: Int) {
                val near = (from + CORNER) * radius
                val far = (to - CORNER) * radius
                val side = (GAP + CORNER) * radius
                val middle = place * 30f - 90
                fun half(at: Float) = 15 - Math.toDegrees(asin(side / at).toDouble()).toFloat()
                val path = Path().apply {
                    arcTo(-far, -far, far, far, middle - half(far), 2 * half(far), true)
                    arcTo(-near, -near, near, near, middle + half(near), -2 * half(near), false)
                    close()
                }
                canvas.drawPath(path, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = colour
                    style = Paint.Style.FILL_AND_STROKE
                    strokeWidth = 2 * CORNER * radius
                    strokeJoin = Paint.Join.ROUND
                })
            }

            fun write(text: String, x: Float, y: Float, tall: Float, colour: Int) {
                val pen = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = colour
                    textSize = tall * radius
                    typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
                    textAlign = Paint.Align.CENTER
                }
                canvas.drawText(text, x, y - (pen.ascent() + pen.descent()) / 2, pen)
            }

            for (place in 0 until 12) {
                val now = place == hour
                petal(place, INSIDE, 1f, if (now) lit else petal)
                if (!now) petal(place, INSIDE, SHORT, if (place * 5 < minute) lit else waiting)
                val turn = Math.toRadians(place * 30.0)
                val far = radius * if (now) .79f else .80f
                write(if (place == 0) "12" else "$place", sin(turn).toFloat() * far, -cos(turn).toFloat() * far, if (now) .23f else .135f, if (now) onLit else onPetal)
            }
            canvas.drawCircle(0f, 0f, radius * .30f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = lit })
            write(digits.takeLast(2), 0f, 0f, .32f, onLit)

            val image = picture.finished()
            onDrawBehind { drawImage(image) }
        },
    )
}
