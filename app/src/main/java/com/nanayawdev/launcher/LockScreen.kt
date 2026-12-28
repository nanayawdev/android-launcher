package com.nanayawdev.launcher

import android.app.WallpaperManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.SharedPreferences
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import android.hardware.display.DisplayManager
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.util.DisplayMetrics
import android.view.Display
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.edit
import androidx.core.graphics.withTranslation
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import kotlin.math.max
import kotlin.math.min

/** How many of the last proverbs not to show again yet. */
private const val RECENT = 12

/**
 * Our background on the lock screen, with a proverb if they want one. The clock there stays the phone's own.
 * Android lets nobody else write on the lock screen, so the words are part of the picture.
 */
class LockScreen(private val context: Context, private val saved: SharedPreferences, private val apps: Apps) {
    private val wallpapers = WallpaperManager.getInstance(context)
    private val scope: CoroutineScope = MainScope()
    private val oneAtATime = Mutex()
    private var recent = saved.getString("recent", null).orEmpty().split(',').mapNotNull(String::toIntOrNull)

    var proverbs by mutableStateOf(saved.getBoolean("proverbs", false))
        private set

    /** Changes the proverb once the screen is off, when nobody sees it happen. */
    private val screenOff = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            // Someone picked another lock screen picture since: leave it alone.
            if (wallpapers.getWallpaperId(WallpaperManager.FLAG_LOCK) != saved.getInt("lock", -1)) return stop()
            // Keeps the phone awake until it's done.
            val waiting = goAsync()
            scope.launch {
                try { draw() } finally { waiting.finish() }
            }
        }
    }

    init {
        if (proverbs) listen()
    }

    private fun listen() = context.registerReceiver(screenOff, IntentFilter(Intent.ACTION_SCREEN_OFF))

    private fun stop() {
        proverbs = false
        saved.edit { putBoolean("proverbs", false) }
        context.unregisterReceiver(screenOff)
    }

    /** False when the lock screen can't be changed. */
    suspend fun useProverbs(on: Boolean): Boolean {
        if (on == proverbs) return true
        if (!on) {
            stop()
            return draw()
        }
        proverbs = true
        if (!draw()) {
            proverbs = false
            return false
        }
        saved.edit { putBoolean("proverbs", true) }
        listen()
        return true
    }

    /** For when the colours or the wallpaper change. Without proverbs the lock screen only changes when asked. */
    fun refresh() {
        if (proverbs) scope.launch { draw() }
    }

    suspend fun draw(): Boolean = oneAtATime.withLock {
        val colours = if (apps.dark) DarkColours else LightColours
        val own = apps.picture
        val words = if (proverbs) next() else null
        val id = withContext(Dispatchers.Default) {
            runCatching {
                // Handing over a picture has Android pack it as a PNG, which takes ten times the work of a JPEG.
                val packed = ByteArrayOutputStream()
                paint(colours, own, words).compress(Bitmap.CompressFormat.JPEG, 96, packed)
                wallpapers.setStream(packed.toByteArray().inputStream(), null, true, WallpaperManager.FLAG_LOCK)
            }.getOrDefault(0)
        }
        if (id != 0) saved.edit { putInt("lock", id) }
        id != 0
    }

    private fun next(): String {
        val all = context.resources.getStringArray(R.array.proverbs)
        val at = all.indices.filter { it !in recent }.random()
        recent = (recent + at).takeLast(RECENT)
        saved.edit { putString("recent", recent.joinToString(",")) }
        return all[at]
    }

    private fun paint(colours: Colours, own: OwnPicture?, words: String?): Bitmap {
        val screen = DisplayMetrics().also {
            @Suppress("DEPRECATION")
            context.getSystemService(DisplayManager::class.java).getDisplay(Display.DEFAULT_DISPLAY).getRealMetrics(it)
        }
        val wide = min(screen.widthPixels, screen.heightPixels)
        val tall = max(screen.widthPixels, screen.heightPixels)
        val background = if (own != null) BitmapFactory.decodeFile(pictureFile(context).path)
        else BitmapFactory.decodeResource(context.resources, apps.ours.picture(colours.dark), BitmapFactory.Options().apply { inScaled = false })
        val picture = Bitmap.createBitmap(wide, tall, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(picture)
        val brush = Paint(Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG)
        // Their own picture is only toned down when there are words to read on it.
        val look = if (own == null) apps.ours.look(colours) else mix(colours, if (words != null) own.showing(colours) else 1f)
        brush.colorFilter = ColorMatrixColorFilter(ColorMatrix(look))
        canvas.drawBitmap(background, null, Rect(0, 0, wide, tall), brush)
        if (words != null) write(canvas, words, colours.text.toArgb(), own == null && apps.ours.art, wide, tall)
        return picture
    }

    /** Just under the phone's own clock and badges, or under the drawing if there is one. */
    private fun write(canvas: Canvas, words: String, ink: Int, art: Boolean, wide: Int, tall: Int) {
        val unit = tall / 914f
        val (proverb, people) = words.split('|')
        fun block(text: String, size: Float, face: Typeface, gap: Float) = TextPaint(Paint.ANTI_ALIAS_FLAG).run {
            color = ink
            textSize = size * unit
            typeface = face
            letterSpacing = gap
            StaticLayout.Builder.obtain(text, 0, text.length, this, (wide - 88 * unit).toInt())
                .setAlignment(Layout.Alignment.ALIGN_CENTER).setBreakStrategy(Layout.BREAK_STRATEGY_BALANCED)
                .setLineSpacing(0f, 1.15f).build()
        }
        val said = block(proverb, 19f, Typeface.create("sans-serif-medium", Typeface.NORMAL), 0f)
        val from = block(context.getString(R.string.proverb_from, people.uppercase()), 12f, context.resources.getFont(R.font.antonio), .06f)
        val top = tall * if (art) .56f else .385f
        canvas.withTranslation(44 * unit, top) { said.draw(this) }
        canvas.withTranslation(44 * unit, top + said.height + 8 * unit) { from.draw(this) }
    }
}
