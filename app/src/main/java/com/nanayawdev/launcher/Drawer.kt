package com.nanayawdev.launcher

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AppTile(app: InstalledApp, own: OwnIcon?, onOpen: (InstalledApp) -> Unit, onMenu: (InstalledApp) -> Unit) {
    val haptics = LocalHapticFeedback.current
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .combinedClickable(onLongClick = {
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                onMenu(app)
            }) { onOpen(app) }
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        AppIcon(app, own)
        Words(app.name, Modifier.padding(start = 2.dp, top = 6.dp, end = 2.dp), size = 12.sp, align = TextAlign.Center, lines = 1)
    }
}

@Composable
private fun SearchBox(query: String, onQuery: (String) -> Unit, onGo: () -> Unit) {
    val colours = LocalColours.current
    BasicTextField(
        query, onQuery, singleLine = true,
        textStyle = TextStyle(color = colours.text, fontSize = 16.sp),
        cursorBrush = SolidColor(colours.accent),
        keyboardOptions = KeyboardOptions(KeyboardCapitalization.None, autoCorrectEnabled = false, imeAction = ImeAction.Go),
        keyboardActions = KeyboardActions(onGo = { onGo() }),
    ) { field ->
        Row(
            Modifier.fillMaxWidth().height(48.dp).border(1.dp, colours.line, RoundedCornerShape(12.dp)).padding(start = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Glyph(R.drawable.ph_magnifying_glass, size = 20.dp, colour = colours.quiet)
            Box(Modifier.weight(1f).padding(horizontal = 10.dp)) {
                if (query.isEmpty()) Words(stringResource(R.string.search), colour = colours.quiet)
                field()
            }
            if (query.isNotEmpty()) {
                Box(Modifier.width(48.dp).fillMaxHeight().clickable { onQuery("") }, Alignment.Center) {
                    Glyph(R.drawable.ph_x, size = 18.dp, colour = colours.quiet, says = stringResource(R.string.clear))
                }
            }
        }
    }
}

private fun letterOf(app: InstalledApp) = app.plainName.firstOrNull()?.takeIf(Char::isLetter)?.uppercaseChar() ?: '#'

/** Slide a thumb down the letters to jump through the list. */
@Composable
private fun Letters(apps: List<InstalledApp>, list: LazyGridState, modifier: Modifier = Modifier) {
    val places = remember(apps) { apps.withIndex().groupBy { letterOf(it.value) }.map { (letter, group) -> letter to group.first().index } }
    var chosen by remember { mutableStateOf<Char?>(null) }
    val scope = rememberCoroutineScope()
    val colours = LocalColours.current
    Column(
        modifier.width(28.dp).clearAndSetSemantics {}.pointerInput(places) {
            awaitEachGesture {
                fun go(y: Float) {
                    val (letter, index) = places.getOrNull((y / size.height * places.size).toInt().coerceIn(0, places.size - 1)) ?: return
                    if (letter == chosen) return
                    chosen = letter
                    scope.launch { list.scrollToItem(index) }
                }
                val down = awaitFirstDown()
                down.consume()
                go(down.position.y)
                do {
                    val event = awaitPointerEvent()
                    event.changes.forEach { it.consume() }
                    event.changes.firstOrNull()?.let { go(it.position.y) }
                } while (event.changes.any { it.pressed })
                chosen = null
            }
        },
        verticalArrangement = Arrangement.SpaceEvenly,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        for ((letter) in places) {
            val on = letter == chosen
            Words(
                letter.toString(), size = 11.sp, colour = if (on) colours.accent else colours.quiet,
                weight = if (on) FontWeight.Bold else FontWeight.Normal,
            )
        }
    }
}

@Composable
fun Drawer(
    apps: Apps,
    list: LazyGridState,
    query: String,
    onQuery: (String) -> Unit,
    onOpen: (InstalledApp) -> Unit,
    onMenu: (InstalledApp) -> Unit,
    modifier: Modifier = Modifier,
) {
    val shown = remember(apps.all, query) { search(apps.all, query) }
    Column(modifier.fillMaxSize().background(LocalColours.current.ground).imePadding()) {
        Box(Modifier.padding(start = 20.dp, top = 12.dp, end = 20.dp, bottom = 8.dp)) {
            SearchBox(query, onQuery) { if (query.isNotBlank()) shown.firstOrNull()?.let(onOpen) }
        }
        if (shown.isEmpty() && query.isNotBlank()) {
            Words(stringResource(R.string.nothing_found, query.trim()), Modifier.padding(20.dp), colour = LocalColours.current.quiet)
        }
        Row(Modifier.weight(1f)) {
            LazyVerticalGrid(
                GridCells.Fixed(4), Modifier.weight(1f).fillMaxHeight(), list,
                contentPadding = PaddingValues(start = 12.dp, end = if (query.isEmpty()) 0.dp else 12.dp, bottom = 24.dp),
            ) {
                items(shown, key = { it.key }, contentType = { 0 }) { AppTile(it, apps.icons[it.key], onOpen, onMenu) }
            }
            if (query.isEmpty() && shown.isNotEmpty()) Letters(shown, list, Modifier.fillMaxHeight().padding(vertical = 12.dp))
        }
    }
}
