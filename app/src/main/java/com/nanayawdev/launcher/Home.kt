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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Lettering that's part of the picture, so it keeps its size whatever the phone's text size is. */
@Composable
fun Dp.asText() = with(LocalDensity.current) { toSp() }

/** The time, with the battery below it. */
@Composable
fun Today(now: Now, power: Power?, unit: Dp, showing: () -> Boolean, modifier: Modifier = Modifier) = Column(modifier) {
    DotClock(now.digits, now.afternoon)
    if (power != null) Row(Modifier.padding(top = unit * 22).aurora(power.charging, showing), verticalAlignment = Alignment.CenterVertically) {
        val icon = when {
            power.charging -> R.drawable.ic_battery_charging
            power.level <= 20 -> R.drawable.ic_battery_low
            power.level < 80 -> R.drawable.ic_battery_half
            else -> R.drawable.ic_battery_full
        }
        Glyph(icon, size = unit * 16)
        Words(
            stringResource(if (power.charging) R.string.charging else R.string.battery, power.level),
            Modifier.padding(start = unit * 7), size = (unit * 13).asText(), weight = FontWeight.SemiBold, font = Narrow, lines = 1,
        )
    }
    Box(Modifier.padding(top = unit * 14).size(unit * 36, 1.dp).background(LocalColours.current.quiet))
}

/** How someone's home screen looks. [art] is when the wallpaper has a drawing in its upper half, so the clock goes below it. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Home(
    apps: List<InstalledApp>, clock: ClockStyle, icons: IconStyle, art: Boolean, showing: () -> Boolean,
    onOpen: (InstalledApp) -> Unit, onMenu: (InstalledApp) -> Unit,
) = BoxWithConstraints(Modifier.fillMaxSize()) {
    val (now, power) = rememberNow()
    val haptics = LocalHapticFeedback.current
    // Drawn for a screen 850 high; shorter ones get everything a little smaller.
    val unit = (maxHeight / 850).coerceIn(.65.dp, 1.15.dp)
    val spoken = listOfNotNull(now.time, now.weekday, now.fullDate, power?.let { stringResource(R.string.battery, it.level) }).joinToString()
    Column(Modifier.fillMaxSize()) {
        if (art) Spacer(Modifier.weight(1f))
        Box(Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription = spoken }) { ClockPart(clock, now, power, unit, tight = art, showing) }
        if (art) Spacer(Modifier.height(unit * 8)) else Spacer(Modifier.weight(1f))
        AppsPart(icons, apps, unit, tight = art) { app, modifier, content ->
            Box(
                modifier.clip(RoundedCornerShape(16.dp)).combinedClickable(onLongClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    onMenu(app)
                }) { onOpen(app) }.clearAndSetSemantics {
                    contentDescription = app.name
                    role = Role.Button
                    onClick { onOpen(app); true }
                    onLongClick { onMenu(app); true }
                },
                content = content,
            )
        }
    }
}
