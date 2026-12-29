package com.nanayawdev.launcher

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** How all the apps are laid out. */
enum class Layout(val title: Int) { Scrubber(R.string.layout_scrubber), Grid(R.string.layout_grid) }

const val COLUMNS = 4

/** All the apps in rows, by name. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Grid(
    apps: List<InstalledApp>, paints: List<Color>?, state: LazyGridState,
    onOpen: (InstalledApp) -> Unit, onMenu: (InstalledApp) -> Unit, modifier: Modifier = Modifier,
) {
    val haptics = LocalHapticFeedback.current
    LazyVerticalGrid(
        GridCells.Fixed(COLUMNS), modifier, state, PaddingValues(start = 16.dp, end = 16.dp, top = 28.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        itemsIndexed(apps, key = { _, app -> app.key }, contentType = { _, _ -> 0 }) { i, app ->
            Tile(app, paints?.getOrNull(i), Modifier.clip(RoundedCornerShape(16.dp)).combinedClickable(onLongClick = {
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                onMenu(app)
            }) { onOpen(app) })
        }
    }
}

/** One app in the grid: its icon on a circle, which is in [paint] if there is one, and its name below. */
@Composable
private fun Tile(app: InstalledApp, paint: Color?, modifier: Modifier = Modifier) = Column(
    modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally,
) {
    Box(Modifier.size(56.dp).background(behind(paint), CircleShape), Alignment.Center) { Glyph(app.glyph, size = 27.dp, colour = on(paint)) }
    Words(app.name, Modifier.padding(top = 8.dp), size = 13.sp, weight = FontWeight.Medium, align = TextAlign.Center, lines = 1)
}

/** What's behind an app's icon. Without a [paint] it's see-through, so it stays lighter than whatever part of the background is there. */
@Composable
fun behind(paint: Color?) = paint ?: Color.White.copy(alpha = if (LocalColours.current.dark) .08f else .6f)

@Composable
fun on(paint: Color?) = if (paint == null) LocalColours.current.text else Ink

/** A few apps in that layout, for its card in the settings. */
@Composable
fun LayoutSample(layout: Layout, apps: List<InstalledApp>, paints: List<Color>?) = when (layout) {
    Layout.Grid -> Column(Modifier.padding(horizontal = 24.dp)) {
        for ((line, row) in apps.take(2 * COLUMNS).chunked(COLUMNS).withIndex()) Row {
            for ((place, app) in row.withIndex()) Tile(app, paints?.getOrNull(line * COLUMNS + place), Modifier.weight(1f))
        }
    }

    // The same bend as the wheel, at three places on it.
    Layout.Scrubber -> Column(Modifier.fillMaxWidth().padding(end = 44.dp), Arrangement.spacedBy(12.dp), Alignment.End) {
        for ((place, app) in apps.take(3).withIndex()) Row(Modifier.offset(x = if (place == 1) (-24).dp else 0.dp), verticalAlignment = Alignment.CenterVertically) {
            Words(app.name, Modifier.padding(end = 18.dp), size = 23.sp, weight = FontWeight.Medium, lines = 1)
            Box(Modifier.size(94.dp, 52.dp).background(behind(paints?.getOrNull(place)), CircleShape), Alignment.Center) {
                Glyph(app.glyph, size = 32.dp, colour = on(paints?.getOrNull(place)))
            }
        }
    }
}
