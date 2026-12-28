package com.nanayawdev.launcher

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.coerceAtMost
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

private val STEP = 76.dp // from one app to the next
private val LINE = 84.dp // from the curved line to the edge of the screen
private val GAP = 20.dp // from the line to the icons
private val PILL_WIDE = 68.dp
private val PILL_TALL = 50.dp
private val PULL = 72.dp // how far the letters come out
private val ASIDE = 62.dp // how far the apps move over for them
private val HAIR = .6.dp // as thin as a line can be and still show
private const val SPREAD = 1.7f // how many letters on each side come along
private const val BIGGEST = 2.5f
private val LETTER = 11.sp
private const val DEGREES = 180 / PI.toFloat()

private fun letterOf(app: InstalledApp) = app.plainName.firstOrNull()?.takeIf(Char::isLetter)?.uppercaseChar() ?: '#'

/** Every letter that has apps, with the place of its first one. */
private fun firstOfEach(apps: List<InstalledApp>) = apps.withIndex().groupBy { letterOf(it.value) }.map { (letter, group) -> letter to group.first().index }

/** A letter as a picture, at [scale] times its size. Stretching one is far less work than drawing the letter at every size on the way. */
private fun letterPicture(letter: Char, bold: Boolean, scale: Float, density: Density): ImageBitmap = with(density) {
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = LETTER.toPx() * scale
        textAlign = Paint.Align.CENTER
        typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        color = android.graphics.Color.WHITE
    }
    val side = (paint.textSize * 1.4f).roundToInt()
    val picture = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)
    Canvas(picture).drawText(letter.toString(), side / 2f, (side - paint.ascent() - paint.descent()) / 2, paint)
    picture.finished()
}

/** Which app is in the middle, with the part of the way to the next one. The list's own start is in the middle too. */
private fun LazyListState.middle(step: Float) = firstVisibleItemIndex + firstVisibleItemScrollOffset / step

/** The apps on a big wheel that turns behind the right edge, with the alphabet along its rim. */
@Composable
fun Wheel(
    apps: List<InstalledApp>, list: LazyListState,
    onOpen: (InstalledApp) -> Unit, onMenu: (InstalledApp) -> Unit, modifier: Modifier = Modifier,
) = BoxWithConstraints(modifier) {
    val colours = LocalColours.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val radius = with(density) { (maxWidth * 1.27f).coerceAtMost(640.dp).toPx() }
    val step = with(density) { STEP.toPx() }
    val line = with(density) { LINE.toPx() }
    val half = constraints.maxHeight / 2f
    // The wheel's own middle, off the screen.
    val hub = Offset(constraints.maxWidth - line + radius, half)

    val places = remember(apps) { firstOfEach(apps) }
    val pull = remember { Animatable(0f) }
    val thumb = remember { Animatable(0f) }
    var chosen by remember { mutableStateOf<Char?>(null) }
    val current by remember(apps) { derivedStateOf { chosen ?: apps.getOrNull(list.middle(step).roundToInt())?.let(::letterOf) } }
    // The letters fill as much of the rim as is on the screen.
    val sweep = min(.5f, asin(((half - with(density) { 14.dp.toPx() }) / radius).coerceIn(.05f, 1f)))

    val scrub = if (places.isEmpty()) Modifier else Modifier.pointerInput(places, hub, sweep) {
        awaitEachGesture {
            // Looked at before the apps get it, and taken only from inside the rim or right at the edge.
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            val inside = hypot(down.position.x - hub.x, down.position.y - hub.y) < radius || down.position.x > size.width - 32.dp.toPx()
            if (!inside) return@awaitEachGesture
            fun go(y: Float, first: Boolean = false) {
                val along = (asin(((y - hub.y) / radius).coerceIn(-1f, 1f)) / sweep + 1) / 2 * places.size - .5f
                val at = along.coerceIn(0f, places.size - 1f)
                scope.launch { if (first && pull.value < .1f) thumb.snapTo(at) else thumb.animateTo(at, spring(.6f, 900f)) }
                val (letter, index) = places[at.roundToInt()]
                if (letter == chosen) return
                chosen = letter
                scope.launch { list.scrollToItem(index) }
            }
            down.consume()
            go(down.position.y, first = true)
            scope.launch { pull.animateTo(1f, spring(.5f, 500f)) }
            do {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                event.changes.forEach { it.consume() }
                event.changes.firstOrNull()?.let { go(it.position.y) }
            } while (event.changes.any { it.pressed })
            chosen = null
            scope.launch { pull.animateTo(0f, spring(.38f, 320f)) }
        }
    }

    Box(Modifier.fillMaxSize().clipToBounds().then(scrub)) {
        // The rim.
        Canvas(Modifier.fillMaxSize()) {
            val gap = 16.dp.toPx() / radius * DEGREES
            val corner = Offset(hub.x - radius, hub.y - radius)
            for (start in listOf(180 + gap, 180 - gap - 70)) {
                drawArc(colours.text.copy(alpha = .3f), start, 70f, false, corner, Size(radius * 2, radius * 2), style = Stroke(HAIR.toPx()))
            }
        }

        val around = with(density) { (half - step / 2).coerceAtLeast(0f).toDp() }
        LazyColumn(
            Modifier.fillMaxSize().graphicsLayer { translationX = -ASIDE.toPx() * pull.value },
            list, PaddingValues(vertical = around), flingBehavior = rememberSnapFlingBehavior(list),
        ) {
            itemsIndexed(apps, key = { _, app -> app.key }, contentType = { _, _ -> 0 }) { i, app ->
                Box(
                    Modifier.fillMaxWidth().height(STEP).graphicsLayer {
                        // The list puts apps straight below each other; this turns them round the hub instead.
                        val away = (i - list.middle(step)) * step
                        translationY = -away
                        rotationZ = -away / radius * DEGREES
                        transformOrigin = TransformOrigin(hub.x / size.width, .5f)
                    },
                    Alignment.CenterEnd,
                ) {
                    Spoke(app, onOpen, onMenu, Modifier.graphicsLayer {
                        val away = abs(i - list.middle(step))
                        val near = (1 - away).coerceIn(0f, 1f)
                        val far = (away * step / (half - step * .7f)).coerceIn(0f, 1f)
                        alpha = (1 - far * far * far) * (.78f + .22f * near)
                        scaleX = .86f + .14f * near
                        scaleY = scaleX
                        transformOrigin = TransformOrigin(1f, .5f)
                        // Kept as a picture, so turning it doesn't mean drawing its letters again.
                        compositingStrategy = CompositingStrategy.Offscreen
                    })
                }
            }
        }

        // The frame that the app in the middle sits in, and its pointer.
        Canvas(Modifier.fillMaxSize().graphicsLayer { translationX = -ASIDE.toPx() * pull.value }) {
            if (apps.isEmpty()) return@Canvas
            // Set right on the screen's own dots, or some sides of so thin a line would look fainter than others.
            fun onDots(at: Float) = at.roundToInt() + .5f
            val left = onDots(size.width - line - (GAP + PILL_WIDE).toPx())
            val top = onDots(half - PILL_TALL.toPx() / 2)
            val frame = Size(PILL_WIDE.toPx().roundToInt() - 1f, PILL_TALL.toPx().roundToInt() - 1f)
            drawRoundRect(colours.text, Offset(left, top), frame, CornerRadius(frame.height / 2), Stroke(HAIR.toPx().roundToInt().coerceAtLeast(1).toFloat()))
        }

        // It would only be in the way of the letters.
        Canvas(Modifier.fillMaxSize().graphicsLayer {
            alpha = (1 - 2 * pull.value).coerceIn(0f, 1f)
            compositingStrategy = CompositingStrategy.ModulateAlpha
        }) {
            val pointer = Size(22.dp.toPx(), 9.dp.toPx())
            drawRoundRect(colours.text, Offset(size.width - line - pointer.width / 2, half - pointer.height / 2), pointer, CornerRadius(pointer.height / 2))
        }

        places.forEachIndexed { i, (letter) ->
            val angle = ((i + .5f) / places.size * 2 - 1) * sweep
            RimLetter(letter, letter == current, { pull.value * exp(-((i - thumb.value) / SPREAD).let { it * it } / 2) }) { out ->
                val reach = radius - 20.dp.toPx() + PULL.toPx() * out
                translationX = hub.x - reach * cos(angle) - size.width / 2
                translationY = hub.y + reach * sin(angle) - size.height / 2
            }
        }
    }
}

/**
 * A letter on the rim, [out] by 0 to 1. There's a small one for when it rests and a big one for when it's out, each kept as a
 * picture of its own that only gets moved and stretched. Drawing them all again for every step made sliding jerky.
 */
@Composable
private fun RimLetter(letter: Char, on: Boolean, out: () -> Float, place: GraphicsLayerScope.(Float) -> Unit) {
    val density = LocalDensity.current
    val colour = if (on) LocalColours.current.text else LocalColours.current.text.copy(alpha = .75f)
    for (big in listOf(false, true)) {
        val picture = remember(big, on || big, density) { letterPicture(letter, on || big, if (big) BIGGEST else 1f, density) }
        Spacer(
            Modifier.size(with(density) { picture.width.toDp() }).graphicsLayer {
                val now = out()
                alpha = if (big == abs(now) > .02f) 1f else 0f
                if (alpha == 0f) return@graphicsLayer
                place(now)
                if (big) {
                    scaleX = (1 + (BIGGEST - 1) * now) / BIGGEST
                    scaleY = scaleX
                    compositingStrategy = CompositingStrategy.Offscreen
                }
            }.drawBehind { drawImage(picture, colorFilter = ColorFilter.tint(colour)) },
        )
    }
}

/** One app on the wheel: its name, then its icon on a pill. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Spoke(app: InstalledApp, onOpen: (InstalledApp) -> Unit, onMenu: (InstalledApp) -> Unit, modifier: Modifier) {
    val haptics = LocalHapticFeedback.current
    Row(
        Modifier.padding(start = 32.dp, end = LINE + GAP).then(modifier).clip(RoundedCornerShape(PILL_TALL / 2)).combinedClickable(onLongClick = {
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            onMenu(app)
        }) { onOpen(app) },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Words(
            app.name, Modifier.weight(1f, fill = false).padding(start = 18.dp, end = 16.dp), size = 17.sp,
            weight = FontWeight.Medium, align = TextAlign.End, lines = 1,
        )
        // See-through, so it stays lighter than whatever part of the background is behind it.
        val pill = Color.White.copy(alpha = if (LocalColours.current.dark) .08f else .6f)
        Box(Modifier.size(PILL_WIDE, PILL_TALL).background(pill, RoundedCornerShape(PILL_TALL / 2)), Alignment.Center) {
            Glyph(app.glyph, size = 27.dp)
        }
    }
}
