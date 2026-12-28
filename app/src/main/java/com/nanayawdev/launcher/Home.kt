package com.nanayawdev.launcher

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import java.util.Locale

/** Lettering that's part of the picture, so it keeps its size whatever the phone's text size is. */
@Composable
private fun Dp.asText() = with(LocalDensity.current) { toSp() }

/** Three letters, one above the other. */
@Composable
private fun Stack(letters: String, unit: Dp, outlined: Boolean) {
    val line = with(LocalDensity.current) { 1.2.dp.toPx() }
    for (letter in letters) BasicText(
        letter.toString(), Modifier.size(unit * 48, unit * 47).wrapContentHeight(unbounded = true),
        style = TextStyle(
            color = LocalColours.current.text, fontFamily = Heavy, fontWeight = FontWeight.ExtraBold,
            fontSize = (unit * 45).asText(), lineHeight = (unit * 45).asText(), textAlign = TextAlign.Center,
            lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None),
            drawStyle = if (outlined) Stroke(line) else Fill,
        ),
    )
}

/** The day and month in tall letters, then the date. */
@Composable
private fun Tower(now: Now, unit: Dp) = Column(horizontalAlignment = Alignment.CenterHorizontally) {
    Stack(now.shortWeekday, unit, outlined = false)
    Spacer(Modifier.height(unit * 8))
    Stack(now.shortMonth, unit, outlined = true)
    Spacer(Modifier.height(unit * 4))
    Box {
        Words(now.day.toString(), size = (unit * 60).asText(), weight = FontWeight(200), font = Narrow, lines = 1)
        // Outside the number's own space, so the number stays under the letters.
        Words(
            ending(now.day), Modifier.align(Alignment.TopEnd).offset(x = unit * 15, y = unit * 13).width(unit * 14),
            size = (unit * 13).asText(), colour = LocalColours.current.quiet, weight = FontWeight(400), font = Narrow, lines = 1,
        )
    }
}

private fun ending(day: Int) = when {
    Locale.getDefault().language != "en" -> ""
    day in 11..13 -> "TH"
    else -> listOf("TH", "ST", "ND", "RD").getOrElse(day % 10) { "TH" }
}

/** The time, with the battery below it. */
@Composable
private fun Today(now: Now, power: Power?, unit: Dp, showing: () -> Boolean, modifier: Modifier = Modifier) = Column(modifier) {
    DotClock(now.digits, now.afternoon)
    if (power != null) Row(Modifier.padding(top = unit * 22).aurora(power.charging, showing), verticalAlignment = Alignment.CenterVertically) {
        val icon = when {
            power.charging -> R.drawable.ic_battery_charging
            power.level <= 20 -> R.drawable.ic_battery_low
            power.level < 80 -> R.drawable.ic_battery_half
            else -> R.drawable.ic_battery_full
        }
        Glyph(icon, size = unit * 18)
        Words(
            stringResource(if (power.charging) R.string.charging else R.string.battery, power.level),
            Modifier.padding(start = unit * 7), size = (unit * 13.5f).asText(), weight = FontWeight(600), font = Narrow, lines = 1,
        )
    }
    Box(Modifier.padding(top = unit * 14).size(unit * 36, 1.dp).background(LocalColours.current.quiet))
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun HomeIcon(app: InstalledApp, unit: Dp, onOpen: (InstalledApp) -> Unit, onMenu: (InstalledApp) -> Unit) {
    val haptics = LocalHapticFeedback.current
    Box(
        Modifier.fillMaxWidth().height(unit * 64).clip(RoundedCornerShape(16.dp)).combinedClickable(onLongClick = {
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            onMenu(app)
        }) { onOpen(app) },
        Alignment.Center,
    ) { Glyph(app.glyph, size = unit * 34, colour = LocalColours.current.below, says = app.name) }
}

@Composable
fun Home(apps: Apps, showing: () -> Boolean, onOpen: (InstalledApp) -> Unit, onMenu: (InstalledApp) -> Unit) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val (now, power) = rememberNow()
    // Drawn for a screen 850 high; shorter ones get everything a little smaller.
    val unit = (maxHeight / 850).coerceIn(.65.dp, 1.15.dp)
    val spoken = listOfNotNull(now.time, now.weekday, now.fullDate, power?.let { stringResource(R.string.battery, it.level) }).joinToString()
    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(start = unit * 44, top = unit * 36, end = unit * 40)
                .clearAndSetSemantics { contentDescription = spoken },
        ) {
            Today(now, power, unit, showing, Modifier.weight(1f).padding(top = unit * 9, end = unit * 76))
        }
        Spacer(Modifier.weight(1f))
        Column(Modifier.padding(start = unit * 44, end = unit * 44, bottom = unit * 32)) {
            for (row in apps.onHome().chunked(4)) Row {
                for (app in row) Box(Modifier.weight(1f)) { HomeIcon(app, unit, onOpen, onMenu) }
                repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}
