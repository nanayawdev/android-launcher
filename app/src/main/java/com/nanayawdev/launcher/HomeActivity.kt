package com.nanayawdev.launcher

import android.app.role.RoleManager
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.paint
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.abs

private val swapped = ColorFilter.colorMatrix(ColorMatrix(TurnedRound))

/** Only this much of the background shows behind the wheel, so the names stay easy to read. */
private const val FAINT = .11f

/** The background mixed into the plain ground. One picture that covers everything is less to draw than a see-through one on top. */
private fun faint(colours: Colours): ColorFilter {
    val ground = colours.ground.red * 255 * (1 - FAINT)
    val part = if (colours.dark) FAINT else -FAINT
    val base = if (colours.dark) ground else ground + 255 * FAINT
    return ColorFilter.colorMatrix(
        ColorMatrix(floatArrayOf(part, 0f, 0f, 0f, base, 0f, part, 0f, 0f, base, 0f, 0f, part, 0f, base, 0f, 0f, 0f, 1f, 0f)),
    )
}
private val Shade = androidx.compose.ui.graphics.Color(0x80000000)

/** What the menu at the bottom is about: one app, or the launcher itself. */
private sealed interface Menu {
    data class ForApp(val app: InstalledApp) : Menu
    data object ForLauncher : Menu
}

class HomeActivity : ComponentActivity() {
    private val apps by lazy { (application as LauncherApp).apps }
    private var homePresses by mutableIntStateOf(0)
    private var isHome by mutableStateOf(true)
    private val askForHome = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {}

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val dark = apps.dark
            LaunchedEffect(dark) {
                val bars = if (dark) SystemBarStyle.dark(Color.TRANSPARENT) else SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                enableEdgeToEdge(bars, bars)
                window.isNavigationBarContrastEnforced = false
            }
            CompositionLocalProvider(LocalColours provides if (dark) DarkColours else LightColours) { Screen() }
        }
    }

    override fun onStart() {
        super.onStart()
        isHome = apps.isHomeApp()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        homePresses++
    }

    private fun say(text: Int) = Toast.makeText(this, text, Toast.LENGTH_SHORT).show()

    private fun start(app: InstalledApp) {
        if (!apps.open(app)) say(R.string.cant_open)
    }

    @Composable
    private fun Screen() {
        val colours = LocalColours.current
        val background = painterResource(R.drawable.background)
        val faint = remember(colours) { faint(colours) }
        // 0 is the home screen, 1 is the list of all apps.
        var place by remember { mutableFloatStateOf(0f) }
        // Where it last came to rest, or is on its way to.
        var resting by remember { mutableFloatStateOf(0f) }
        var moving by remember { mutableStateOf<Job?>(null) }
        var height by remember { mutableIntStateOf(1) }
        var menu by remember { mutableStateOf<Menu?>(null) }
        val list = rememberLazyListState()
        val scope = rememberCoroutineScope()

        fun settle(target: Float, speed: Float = 0f) {
            moving?.cancel()
            resting = target
            moving = scope.launch {
                animate(place, target, speed, spring(stiffness = Spring.StiffnessMediumLow, visibilityThreshold = .001f)) { now, _ ->
                    place = now.coerceIn(0f, 1f)
                }
                if (target == 0f) list.scrollToItem(0)
            }
        }
        // Pixels a second, up is negative. A quick flick wins; otherwise an eighth of the screen is enough,
        // as a slow phone can miss so much of a flick that its speed comes out as nothing.
        fun rest(speed: Float) = when {
            speed < -600 -> 1f
            speed > 600 -> 0f
            abs(place - resting) > .125f -> 1 - resting
            else -> resting
        }
        // At once, not in a coroutine: one that ran late used to cancel the settling after a quick swipe.
        fun move(pixels: Float) {
            moving?.cancel()
            place = (place - pixels / height).coerceIn(0f, 1f)
        }

        LaunchedEffect(homePresses) {
            menu = null
            if (homePresses > 0 && place > 0f) settle(0f)
        }

        val pullDown = remember {
            object : NestedScrollConnection {
                override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                    if (place >= 1f || available.y >= 0) return Offset.Zero
                    move(available.y)
                    return available
                }

                override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                    if (available.y <= 0 || source != NestedScrollSource.UserInput) return Offset.Zero
                    move(available.y)
                    return available
                }

                override suspend fun onPreFling(available: Velocity): Velocity {
                    if (place >= 1f) return Velocity.Zero
                    settle(rest(available.y), -available.y / height)
                    moving?.join()
                    return available
                }
            }
        }
        val open by remember { derivedStateOf { place > 0f } }
        LaunchedEffect(open, colours) {
            // The bottom of the home screen is the opposite of the list.
            WindowCompat.getInsetsController(window, window.decorView).isAppearanceLightNavigationBars = open != colours.dark
        }
        val showAll = stringResource(R.string.all_apps)
        val openApp = { app: InstalledApp -> start(app) }
        val openMenu = { app: InstalledApp -> menu = Menu.ForApp(app) }

        BackHandler {
            when {
                menu != null -> menu = null
                place > 0f -> settle(0f)
            }
        }

        Box(Modifier.fillMaxSize().background(colours.ground).onSizeChanged { height = it.height.coerceAtLeast(1) }) {
            Box(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        alpha = (1 - place * 2).coerceIn(0f, 1f)
                        compositingStrategy = CompositingStrategy.ModulateAlpha
                    }
                    .draggable(
                        rememberDraggableState { move(it) }, Orientation.Vertical,
                        onDragStopped = { speed -> settle(rest(speed), -speed / height) },
                    )
                    .pointerInput(Unit) { detectTapGestures(onLongPress = { menu = Menu.ForLauncher }) }
                    // Screen readers can't swipe up here, so they get a button for it.
                    .semantics { onClick(showAll) { settle(1f); true } }
                    .paint(background, contentScale = ContentScale.FillBounds, colorFilter = if (colours.dark) null else swapped)
                    .systemBarsPadding(),
            ) { Home(apps, { place == 0f }, openApp, openMenu) }

            Wheel(
                apps.all, list, openApp, openMenu,
                Modifier
                    .graphicsLayer { translationY = (1 - place) * height }
                    .paint(background, contentScale = ContentScale.FillBounds, colorFilter = faint)
                    .systemBarsPadding()
                    .nestedScroll(pullDown),
            )

            menu?.let { Sheet(it) { menu = null } }
        }
    }

    @Composable
    private fun Sheet(menu: Menu, close: () -> Unit) {
        val colours = LocalColours.current
        Box(
            Modifier.fillMaxSize().background(Shade)
                .clickable(remember { MutableInteractionSource() }, null, onClickLabel = stringResource(R.string.close), onClick = close),
            Alignment.BottomCenter,
        ) {
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)).background(colours.raised)
                    .clickable(remember { MutableInteractionSource() }, null) {}
                    .navigationBarsPadding().padding(vertical = 12.dp),
            ) {
                when (menu) {
                    is Menu.ForApp -> {
                        val app = menu.app
                        val onHome = app.key in apps.favourites.orEmpty()
                        Words(app.name, Modifier.padding(horizontal = 24.dp, vertical = 12.dp), size = 18.sp, weight = FontWeight.Medium, lines = 1)
                        Choice(
                            if (onHome) R.drawable.ic_unpin else R.drawable.ic_pin,
                            if (onHome) R.string.remove_favourite else R.string.add_favourite,
                        ) {
                            close()
                            if (!apps.toggleFavourite(app)) say(R.string.home_full)
                        }
                        Choice(R.drawable.ic_info, R.string.app_info) {
                            close()
                            if (!apps.showInfo(app)) say(R.string.cant_open)
                        }
                        if (app.removable) Choice(R.drawable.ic_delete, R.string.uninstall) {
                            close()
                            val ask = Intent(Intent.ACTION_DELETE, Uri.fromParts("package", app.component.packageName, null))
                                .putExtra(Intent.EXTRA_USER, app.user)
                            runCatching { startActivity(ask) }
                        }
                    }

                    Menu.ForLauncher -> {
                        Choice(if (apps.dark) R.drawable.ic_sun else R.drawable.ic_moon, if (apps.dark) R.string.use_light else R.string.use_dark) {
                            close()
                            apps.switchColours()
                        }
                        Choice(R.drawable.ic_lock, R.string.set_lock) {
                            close()
                            lifecycleScope.launch {
                                val done = setLockScreen(applicationContext, apps.dark, window.decorView.width, window.decorView.height)
                                say(if (done) R.string.lock_set else R.string.lock_not_set)
                            }
                        }
                        if (!isHome) Choice(R.drawable.ic_home, R.string.set_home) {
                            close()
                            askForHome.launch(getSystemService(RoleManager::class.java).createRequestRoleIntent(RoleManager.ROLE_HOME))
                        }
                    }
                }
            }
        }
    }

    @Composable
    private fun Choice(icon: Int, text: Int, onClick: () -> Unit) = Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable(onClick = onClick).padding(horizontal = 24.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Glyph(icon)
        Words(stringResource(text), Modifier.padding(start = 18.dp))
    }
}
