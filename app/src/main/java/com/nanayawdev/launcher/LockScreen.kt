package com.nanayawdev.launcher

import android.app.WallpaperManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.Rect
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Turns the background round: light above, dark below. */
val TurnedRound = floatArrayOf(-1f, 0f, 0f, 0f, 255f, 0f, -1f, 0f, 0f, 255f, 0f, 0f, -1f, 0f, 255f, 0f, 0f, 0f, 1f, 0f)

/** Puts the home screen's background on the lock screen, and says whether that worked. The clock there stays the phone's own. */
suspend fun setLockScreen(context: Context, dark: Boolean, wide: Int, tall: Int): Boolean = withContext(Dispatchers.Default) {
    runCatching {
        val background = BitmapFactory.decodeResource(context.resources, R.drawable.background, BitmapFactory.Options().apply { inScaled = false })
        val picture = Bitmap.createBitmap(wide, tall, Bitmap.Config.ARGB_8888)
        val paint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG)
        if (!dark) paint.colorFilter = ColorMatrixColorFilter(ColorMatrix(TurnedRound))
        Canvas(picture).drawBitmap(background, null, Rect(0, 0, wide, tall), paint)
        WallpaperManager.getInstance(context).setBitmap(picture, null, true, WallpaperManager.FLAG_LOCK) != 0
    }.getOrDefault(false)
}
