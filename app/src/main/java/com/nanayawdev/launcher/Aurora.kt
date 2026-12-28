package com.nanayawdev.launcher

import android.provider.Settings
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.delay
import kotlin.math.sin

/** Whether the phone is set to show no animations. */
@Composable
fun noAnimations() = Settings.Global.getFloat(LocalContext.current.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f

/** One soft patch of light: where it is, how far and how fast it drifts, how wide it is. All in parts of the space it has. */
private class Light(val onDark: Color, val onLight: Color, val x: Float, val drift: Float, val speed: Float, val wide: Float)

private val lights = listOf(
    Light(Color(0xFF2BF59B), Color(0xFF00805A), .10f, .20f, .50f, .40f),
    Light(Color(0xFF35D0FF), Color(0xFF0070A8), .40f, .26f, .37f, .42f),
    Light(Color(0xFFA68BFF), Color(0xFF5A3BD8), .72f, .22f, .44f, .40f),
    Light(Color(0xFF7CFFCB), Color(0xFF008C78), .58f, .38f, .29f, .24f),
    Light(Color(0xFFF07BFF), Color(0xFFA81CC0), .96f, .18f, .56f, .28f),
)
private const val PATCH = 100f

/** Northern lights inside the letters and icons of something while [on]. They move only while [showing], and slowly enough for 25 pictures a second. */
@Composable
fun Modifier.aurora(on: Boolean, showing: () -> Boolean): Modifier {
    val strength by animateFloatAsState(if (on) 1f else 0f, tween(900), label = "aurora")
    var time by remember { mutableFloatStateOf(0f) }
    val owner = LocalLifecycleOwner.current
    val still = noAnimations()
    LaunchedEffect(on, still, owner) {
        if (on && !still) owner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                delay(40)
                if (showing()) time += .04f
            }
        }
    }
    val dark = LocalColours.current.dark
    // The lights only land where there's ink, and that needs a layer of its own.
    val layer = if (strength > 0f) Modifier.graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen } else Modifier
    return this then layer.drawWithCache {
        val brushes = lights.map {
            val colour = if (dark) it.onDark else it.onLight
            Brush.radialGradient(0f to colour, .5f to colour.copy(alpha = .7f), 1f to colour.copy(alpha = 0f), center = Offset.Zero, radius = PATCH)
        }
        onDrawWithContent {
            drawContent()
            if (strength == 0f) return@onDrawWithContent
            // Under the patches, so no letter is left plain.
            drawRect(if (dark) lights[0].onDark else lights[0].onLight, alpha = strength, blendMode = BlendMode.SrcAtop)
            lights.forEachIndexed { i, light ->
                val sway = sin(time * light.speed * 2 + i * 1.7f)
                val breath = sin(time * light.speed * 3.1f + i * 2.3f)
                withTransform({
                    translate(size.width * (light.x + light.drift * sway), size.height * (.5f + .4f * breath))
                    scale(size.width * light.wide / PATCH, size.height * 2.2f / PATCH, Offset.Zero)
                }) { drawCircle(brushes[i], PATCH, Offset.Zero, alpha = strength * (.85f + .15f * breath), blendMode = BlendMode.SrcAtop) }
            }
        }
    }
}
