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
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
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
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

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

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        setContent {
            val dark = apps.dark
            LaunchedEffect(dark) {
                val bars = if (dark) SystemBarStyle.dark(Color.TRANSPARENT) else SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                enableEdgeToEdge(bars, bars)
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

    private fun open(app: InstalledApp) {
        if (!apps.open(app)) say(R.string.cant_open)
    }

    @Composable
    private fun Screen() {
        // 0 is the home screen, 1 is the list of all apps.
        val place = remember { Animatable(0f) }
        var height by remember { mutableIntStateOf(1) }
        var query by remember { mutableStateOf("") }
        var menu by remember { mutableStateOf<Menu?>(null) }
        val list = rememberLazyGridState()
        val scope = rememberCoroutineScope()
        val focus = LocalFocusManager.current

        suspend fun settle(target: Float, speed: Float = 0f) {
            if (target == 0f) focus.clearFocus()
            place.animateTo(target, spring(stiffness = Spring.StiffnessMediumLow, visibilityThreshold = .001f), speed)
            if (target == 0f) {
                query = ""
                list.scrollToItem(0)
            }
        }
        // Pixels a second, up is negative. A quick flick wins over how far it got.
        fun rest(speed: Float) = when {
            speed < -600 -> 1f
            speed > 600 -> 0f
            else -> if (place.value > .5f) 1f else 0f
        }
        fun move(pixels: Float) = scope.launch { place.snapTo((place.value - pixels / height).coerceIn(0f, 1f)) }

        LaunchedEffect(homePresses) {
            menu = null
            if (homePresses > 0 && place.value > 0f) settle(0f)
        }
        LaunchedEffect(query) { list.scrollToItem(0) }

        val pullDown = remember {
            object : NestedScrollConnection {
                override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                    if (place.value >= 1f || available.y >= 0) return Offset.Zero
                    move(available.y)
                    return available
                }

                override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                    if (available.y <= 0 || source != NestedScrollSource.UserInput) return Offset.Zero
                    move(available.y)
                    return available
                }

                override suspend fun onPreFling(available: Velocity): Velocity {
                    if (place.value >= 1f) return Velocity.Zero
                    settle(rest(available.y), -available.y / height)
                    return available
                }
            }
        }
        val showAll = stringResource(R.string.all_apps)
        val openApp = { app: InstalledApp -> open(app) }
        val openMenu = { app: InstalledApp ->
            focus.clearFocus()
            menu = Menu.ForApp(app)
        }

        BackHandler {
            when {
                menu != null -> menu = null
                place.value > 0f -> scope.launch { settle(0f) }
            }
        }

        Box(Modifier.fillMaxSize().background(LocalColours.current.ground).onSizeChanged { height = it.height.coerceAtLeast(1) }) {
            Box(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = (1 - place.value * 2).coerceIn(0f, 1f) }
                    .draggable(
                        rememberDraggableState { move(it) }, Orientation.Vertical,
                        onDragStopped = { speed -> settle(rest(speed), -speed / height) },
                    )
                    .pointerInput(Unit) { detectTapGestures(onLongPress = { menu = Menu.ForLauncher }) }
                    // Screen readers can't swipe up here, so they get a button for it.
                    .semantics { onClick(showAll) { scope.launch { settle(1f) }; true } }
                    .systemBarsPadding(),
            ) { Home(openApp, openMenu) }

            Drawer(
                apps, list, query, { query = it }, openApp, openMenu,
                Modifier
                    .graphicsLayer { translationY = (1 - place.value) * height }
                    .background(LocalColours.current.ground)
                    .systemBarsPadding()
                    .nestedScroll(pullDown),
            )

            menu?.let { Sheet(it) { menu = null } }
        }
    }

    @Composable
    private fun Home(onOpen: (InstalledApp) -> Unit, onMenu: (InstalledApp) -> Unit) {
        Column(Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
            Clock(Modifier.padding(start = 12.dp, top = 48.dp))
            Spacer(Modifier.weight(1f))
            for (row in apps.onHome().chunked(4)) {
                Row {
                    for (app in row) Box(Modifier.weight(1f)) { AppTile(app, apps.icons[app.key], onOpen, onMenu) }
                    repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
            Spacer(Modifier.padding(bottom = 20.dp))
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
                Modifier.fillMaxWidth().clip(RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)).background(colours.tile)
                    .clickable(remember { MutableInteractionSource() }, null) {}
                    .navigationBarsPadding().padding(vertical = 12.dp),
            ) {
                when (menu) {
                    is Menu.ForApp -> {
                        val app = menu.app
                        val onHome = app.key in apps.favourites.orEmpty()
                        Words(app.name, Modifier.padding(horizontal = 24.dp, vertical = 12.dp), size = 18.sp, weight = FontWeight.Medium, lines = 1)
                        Choice(
                            if (onHome) R.drawable.ph_push_pin_slash else R.drawable.ph_push_pin,
                            if (onHome) R.string.remove_favourite else R.string.add_favourite,
                        ) {
                            close()
                            if (!apps.toggleFavourite(app)) say(R.string.home_full)
                        }
                        Choice(R.drawable.ph_info, R.string.app_info) {
                            close()
                            if (!apps.showInfo(app)) say(R.string.cant_open)
                        }
                        if (app.removable) Choice(R.drawable.ph_trash, R.string.uninstall) {
                            close()
                            val ask = Intent(Intent.ACTION_DELETE, Uri.fromParts("package", app.component.packageName, null))
                                .putExtra(Intent.EXTRA_USER, app.user)
                            runCatching { startActivity(ask) }
                        }
                    }

                    Menu.ForLauncher -> {
                        Choice(if (apps.dark) R.drawable.ph_sun else R.drawable.ph_moon, if (apps.dark) R.string.use_light else R.string.use_dark) {
                            close()
                            apps.switchColours()
                        }
                        if (!isHome) Choice(R.drawable.ph_house, R.string.set_home) {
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
