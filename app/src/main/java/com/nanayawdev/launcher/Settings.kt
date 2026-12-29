package com.nanayawdev.launcher

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateOffsetAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.round
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

private val EDGE = 24.dp

/** The wallpaper, and which eight apps are on the home screen. [first] is when the launcher has just been installed. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Settings(apps: Apps, first: Boolean, onPicture: () -> Unit, say: (Int) -> Unit, onClose: () -> Unit) {
    val colours = LocalColours.current
    // A place keeps its number when its app is taken off, and the next app picked goes there.
    var places by remember { mutableStateOf(emptyList<String?>()) }
    val ready = apps.usual.isNotEmpty()
    LaunchedEffect(ready) { if (ready && places.isEmpty()) places = apps.home.map(InstalledApp::key) }
    val byKey = remember(apps.all) { apps.all.associateBy(InstalledApp::key) }
    val missing = places.count { byKey[it] == null }

    fun switch(key: String) {
        val at = places.indexOf(key)
        val free = places.indexOfFirst { byKey[it] == null }
        when {
            at >= 0 -> places = places.toMutableList().also { it[at] = null }
            free >= 0 -> places = places.toMutableList().also { it[free] = key }
            else -> say(R.string.home_full)
        }
    }

    Column(Modifier.fillMaxSize().background(colours.ground).systemBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(start = if (first) EDGE else 12.dp, top = 12.dp, end = EDGE).heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
            if (!first) Box(Modifier.padding(end = 4.dp).size(48.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onClose), Alignment.Center) {
                Glyph(R.drawable.ic_back, says = stringResource(R.string.back))
            }
            Words(stringResource(if (first) R.string.set_up else R.string.settings), Modifier.semantics { heading() }, size = 22.sp, weight = FontWeight.Medium)
        }
        LazyColumn(Modifier.weight(1f)) {
            item {
                Column(Modifier.padding(horizontal = EDGE, vertical = 16.dp)) {
                    Title(stringResource(R.string.theme))
                    Row(Modifier.padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        for (theme in Theme.entries) Wallpaper(theme.title, apps.isUsing(theme), { apps.useTheme(theme) }) { Preview(apps, theme) }
                    }
                }
            }
            item {
                val (now, power) = rememberNow()
                Title(stringResource(R.string.clock_style), Modifier.padding(start = EDGE, top = 8.dp))
                LazyRow(Modifier.padding(top = 14.dp), contentPadding = PaddingValues(horizontal = EDGE), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    items(ClockStyle.entries) { style ->
                        Sample(style.title, apps.clock == style, Modifier.width(106.dp), { apps.useClock(style) }) {
                            ClockPart(style, now, power, 1.dp) { false }
                        }
                    }
                }
            }
            item {
                Column(Modifier.padding(horizontal = EDGE)) {
                    Title(stringResource(R.string.icon_style), Modifier.padding(top = 16.dp))
                    Row(Modifier.padding(top = 14.dp, bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        for (style in IconStyle.entries) Sample(style.title, apps.icons == style, Modifier.weight(1f), { apps.useIcons(style) }) {
                            AppsPart(style, apps.home, 1.dp) { _, modifier, content -> Box(modifier, content = content) }
                        }
                    }
                }
            }
            item {
                Column(Modifier.padding(top = 16.dp)) {
                    Title(stringResource(R.string.layout), Modifier.padding(horizontal = EDGE))
                    Row(Modifier.padding(start = EDGE, top = 14.dp, end = EDGE), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        for (layout in Layout.entries) Sample(layout.title, apps.layout == layout, Modifier.weight(1f), { apps.useLayout(layout) }) {
                            LayoutSample(layout, apps.all, apps.paints)
                        }
                    }
                    Switch(R.string.coloured, null, apps.coloured, apps::useColoured)
                }
            }
            item {
                Column(Modifier.padding(vertical = 16.dp)) {
                    Title(stringResource(R.string.wallpaper), Modifier.padding(horizontal = EDGE))
                    LazyRow(Modifier.padding(top = 14.dp), contentPadding = PaddingValues(horizontal = EDGE), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        item {
                            Wallpaper(R.string.own_wallpaper, apps.own, onPicture) {
                                apps.picture?.let { Image(it.image, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) } ?: Glyph(R.drawable.ic_image)
                            }
                        }
                        items(Ours.entries) { ours ->
                            Wallpaper(ours.title, !apps.own && apps.ours == ours, { apps.useOurs(ours) }) {
                                val look = remember(ours, colours.dark) { ours.look(colours).asFilter() }
                                Image(painterResource(ours.picture(colours.dark)), null, Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds, colorFilter = look)
                            }
                        }
                    }
                }
            }
            item {
                val scope = rememberCoroutineScope()
                val on = apps.lock.proverbs
                Column(Modifier.padding(top = 8.dp)) {
                    Title(stringResource(R.string.lock_screen), Modifier.padding(horizontal = EDGE))
                    Switch(R.string.proverbs, R.string.proverbs_how, on) {
                        scope.launch { if (!apps.lock.useProverbs(it)) say(R.string.lock_not_set) }
                    }
                }
            }
            stickyHeader {
                Column(Modifier.fillMaxWidth().background(colours.ground).padding(start = EDGE, top = 16.dp, end = EDGE, bottom = 12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Title(stringResource(R.string.home_apps), Modifier.weight(1f))
                        if (places.isNotEmpty()) Words(stringResource(R.string.chosen, places.size - missing, places.size), size = 14.sp, colour = colours.quiet)
                    }
                    Words(stringResource(R.string.rearrange), Modifier.padding(top = 4.dp, bottom = 12.dp), size = 14.sp, colour = colours.quiet)
                    Places(places, byKey, { switch(it) }) { places = it }
                }
            }
            items(apps.all, key = InstalledApp::key) { app ->
                val on = app.key in places
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 60.dp).toggleable(on, role = Role.Checkbox) { switch(app.key) }.padding(horizontal = EDGE),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Glyph(app.glyph, size = 26.dp)
                    Words(app.name, Modifier.weight(1f).padding(horizontal = 18.dp), lines = 1)
                    Tick(on)
                }
            }
        }
        val done = ready && missing == 0 && places.isNotEmpty()
        Box(
            Modifier.fillMaxWidth().padding(horizontal = EDGE, vertical = 14.dp).height(52.dp).clip(RoundedCornerShape(26.dp))
                .background(if (done) colours.text else colours.raised)
                .clickable(done, role = Role.Button) {
                    apps.putOnHome(places.filterNotNull())
                    onClose()
                },
            Alignment.Center,
        ) {
            Words(
                when {
                    places.isEmpty() -> stringResource(R.string.finding)
                    missing > 0 -> stringResource(R.string.choose_more, missing)
                    else -> stringResource(R.string.done)
                },
                colour = if (done) colours.ground else colours.quiet, weight = FontWeight.Medium,
            )
        }
    }
}

@Composable
private fun Title(text: String, modifier: Modifier = Modifier) = Words(text, modifier.semantics { heading() }, weight = FontWeight.Medium)

private val PLACE = 72.dp

private fun List<String?>.trade(one: Int, other: Int) = toMutableList().also { it[one] = this[other]; it[other] = this[one] }

private const val ACROSS = 4

/** The home screen's places. Tapping an app takes it off, and holding it lets it be dragged to trade places with another. */
@Composable
private fun Places(places: List<String?>, byKey: Map<String, InstalledApp>, onRemove: (String) -> Unit, onMove: (List<String?>) -> Unit) = BoxWithConstraints(
    Modifier.fillMaxWidth().height((PLACE + 12.dp) * ((places.size + ACROSS - 1) / ACROSS)),
) {
    val colours = LocalColours.current
    val haptics = LocalHapticFeedback.current
    val shape = RoundedCornerShape(16.dp)
    val wide = (maxWidth - 10.dp * (ACROSS - 1)) / ACROSS
    val step = with(LocalDensity.current) { Offset((wide + 10.dp).toPx(), (PLACE + 12.dp).toPx()) }
    val order by rememberUpdatedState(places)
    var held by remember { mutableStateOf<String?>(null) }
    // How they were when it was picked up, so apps it only passes over go back to their places.
    var before by remember { mutableStateOf(places) }
    var heldAt by remember { mutableStateOf(Offset.Zero) }
    fun corner(place: Int) = Offset(step.x * (place % ACROSS), step.y * (place / ACROSS))

    places.forEachIndexed { place, name ->
        if (byKey[name] == null) Box(Modifier.offset { corner(place).round() }.size(wide, PLACE).border(1.dp, colours.line, shape))
    }
    for (app in places.mapNotNull(byKey::get).sortedBy(InstalledApp::key)) key(app.key) {
        val place = places.indexOf(app.key)
        val lifted = held == app.key
        val at by animateOffsetAsState(if (lifted) heldAt else corner(place), if (lifted) snap() else spring(.75f, Spring.StiffnessMediumLow))
        val size by animateFloatAsState(if (lifted) 1.08f else 1f)
        val earlier = stringResource(R.string.move_earlier)
        val later = stringResource(R.string.move_later)
        Column(
            Modifier.zIndex(if (lifted) 1f else 0f).offset { at.round() }.size(wide, PLACE)
                .graphicsLayer { scaleX = size; scaleY = size }
                .clip(shape).background(if (lifted) colours.line else colours.raised)
                .clickable(onClickLabel = stringResource(R.string.remove), role = Role.Button) { onRemove(app.key) }
                .semantics {
                    // Screen readers can't drag.
                    customActions = listOfNotNull(
                        if (place > 0) CustomAccessibilityAction(earlier) { onMove(places.trade(place, place - 1)); true } else null,
                        if (place < places.lastIndex) CustomAccessibilityAction(later) { onMove(places.trade(place, place + 1)); true } else null,
                    )
                }
                // After the tap, so letting go of a held app doesn't count as one.
                .pointerInput(app.key, step) {
                    detectDragGesturesAfterLongPress(
                        onDragStart = {
                            heldAt = corner(order.indexOf(app.key))
                            before = order
                            held = app.key
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        },
                        onDragEnd = { held = null },
                        onDragCancel = { held = null },
                    ) { change, by ->
                        change.consume()
                        heldAt += by
                        val across = (heldAt.x / step.x).roundToInt().coerceIn(0, ACROSS - 1)
                        val down = (heldAt.y / step.y).roundToInt().coerceIn(0, order.lastIndex / ACROSS)
                        val over = (down * ACROSS + across).coerceAtMost(order.lastIndex)
                        if (order[over] != app.key) onMove(before.trade(before.indexOf(app.key), over))
                    }
                }
                .padding(horizontal = 6.dp),
            Arrangement.Center, Alignment.CenterHorizontally,
        ) {
            Glyph(app.glyph, size = 24.dp)
            Words(app.name, Modifier.padding(top = 6.dp), size = 11.sp, colour = colours.quiet, align = TextAlign.Center, lines = 1)
        }
    }
}

@Composable
private fun Wallpaper(name: Int, on: Boolean, onClick: () -> Unit, picture: @Composable () -> Unit) {
    val colours = LocalColours.current
    val shape = RoundedCornerShape(16.dp)
    Column(Modifier.clip(shape).selectable(on, role = Role.RadioButton, onClick = onClick), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(84.dp, 150.dp).clip(shape).background(colours.raised).border(if (on) 2.dp else 1.dp, if (on) colours.text else colours.line, shape), Alignment.Center) { picture() }
        Words(stringResource(name), Modifier.padding(vertical = 8.dp), size = 14.sp, colour = if (on) colours.text else colours.quiet)
    }
}

@Composable
private fun Tick(on: Boolean) {
    val colours = LocalColours.current
    Box(Modifier.size(24.dp).then(if (on) Modifier.background(colours.text, CircleShape) else Modifier.border(1.dp, colours.line, CircleShape)), Alignment.Center) {
        if (on) Glyph(R.drawable.ic_tick, size = 16.dp, colour = colours.ground)
    }
}

/** Something to turn on or off, with a line on [how] it works if it needs one. */
@Composable
private fun Switch(name: Int, how: Int?, on: Boolean, onChange: (Boolean) -> Unit) = Row(
    Modifier.fillMaxWidth().toggleable(on, role = Role.Checkbox, onValueChange = onChange).padding(horizontal = EDGE, vertical = 14.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    Column(Modifier.weight(1f).padding(end = 18.dp)) {
        Words(stringResource(name))
        if (how != null) Words(stringResource(how), Modifier.padding(top = 4.dp), size = 14.sp, colour = LocalColours.current.quiet)
    }
    Tick(on)
}

/** One part of the launcher, drawn small on a card. */
@Composable
private fun Sample(name: Int, on: Boolean, modifier: Modifier, onClick: () -> Unit, part: @Composable () -> Unit) {
    val colours = LocalColours.current
    val shape = RoundedCornerShape(16.dp)
    Column(modifier.clip(shape).selectable(on, role = Role.RadioButton, onClick = onClick), horizontalAlignment = Alignment.CenterHorizontally) {
        BoxWithConstraints(
            Modifier.fillMaxWidth().height(84.dp).clip(shape).background(colours.raised).border(if (on) 2.dp else 1.dp, if (on) colours.text else colours.line, shape),
            Alignment.Center,
        ) {
            val wide = 400.dp
            CompositionLocalProvider(LocalColours provides coloursFor(colours.dark, allOver = true)) {
                Box(Modifier.requiredSize(wide, 310.dp).scale(maxWidth / wide).clearAndSetSemantics {}, Alignment.Center) { part() }
            }
        }
        Words(stringResource(name), Modifier.padding(vertical = 8.dp), size = 14.sp, colour = if (on) colours.text else colours.quiet)
    }
}

/** The real home screen in that theme, drawn small. */
@Composable
private fun Preview(apps: Apps, theme: Theme) {
    val screen = LocalConfiguration.current
    val wide = screen.screenWidthDp.dp
    val tall = wide * (150f / 84f)
    val colours = coloursFor(theme.dark, theme.wallpaper.art)
    CompositionLocalProvider(LocalColours provides colours) {
        Box(Modifier.requiredSize(wide, tall).scale(84.dp / wide).clearAndSetSemantics {}) {
            val look = remember(theme) { theme.wallpaper.look(colours).asFilter() }
            Image(painterResource(theme.wallpaper.picture(theme.dark)), null, Modifier.fillMaxSize(), contentScale = ContentScale.FillBounds, colorFilter = look)
            Home(apps.home, theme.clock, theme.icons, theme.wallpaper.art, { false }, {}, {})
        }
        // Takes the taps, so nobody opens a tiny app.
        Box(Modifier.fillMaxSize().pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } })
    }
}
