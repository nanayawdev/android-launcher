package com.nanayawdev.launcher

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em

enum class ClockStyle(val title: Int) {
    Dots(R.string.clock_dots), Watch(R.string.clock_watch), Gauge(R.string.clock_gauge), Petals(R.string.clock_petals),
    Greeting(R.string.clock_greeting), Calendar(R.string.clock_calendar)
}

enum class IconStyle(val title: Int) { Plain(R.string.icons_plain), Names(R.string.icons_names), Spots(R.string.icons_spots) }

/** A ready-made mix. Every part of it can be changed on its own afterwards. */
enum class Theme(val title: Int, val clock: ClockStyle, val icons: IconStyle, val wallpaper: Ours, val dark: Boolean) {
    Dots(R.string.clock_dots, ClockStyle.Dots, IconStyle.Plain, Ours.Fold, true),
    Morning(R.string.theme_morning, ClockStyle.Greeting, IconStyle.Names, Ours.Summit, false),
    Calendar(R.string.clock_calendar, ClockStyle.Calendar, IconStyle.Spots, Ours.Calabash, false),
}

/**
 * The time, date and battery. Sizes are in [unit]s, so everything shrinks together on a short screen.
 * [tight] is for when a drawing leaves less room.
 */
@Composable
fun ClockPart(style: ClockStyle, now: Now, power: Power?, unit: Dp, tight: Boolean = false, showing: () -> Boolean) = when (style) {
    ClockStyle.Dots -> Today(now, power, unit, showing, Modifier.padding(start = unit * 44, top = unit * 45, end = unit * 116))
    ClockStyle.Watch -> Round(power, unit, tight, showing) { WatchClock(now.digits, it) }
    ClockStyle.Gauge -> Round(power, unit, tight, showing) { GaugeClock(now, it) }
    ClockStyle.Petals -> Round(power, unit, tight, showing) { PetalClock(now.digits, it) }
    ClockStyle.Greeting -> Greeting(now, power, unit, showing)
    ClockStyle.Calendar -> CalendarClock(now, power, unit, showing)
}

/** A round clock in the middle, with the battery below it. */
@Composable
private fun Round(power: Power?, unit: Dp, tight: Boolean, showing: () -> Boolean, face: @Composable (Modifier) -> Unit) = Column(
    Modifier.fillMaxWidth().padding(top = unit * if (tight) 6 else 40), horizontalAlignment = Alignment.CenterHorizontally,
) {
    face(Modifier.size(unit * if (tight) 166 else 232))
    if (power != null) CapitalBattery(power, unit, showing, Modifier.padding(top = unit * if (tight) 8 else 18))
}

/** A greeting and the date in big letters. */
@Composable
private fun Greeting(now: Now, power: Power?, unit: Dp, showing: () -> Boolean) {
    val accent = if (LocalColours.current.dark) Color(0xFFFFA63D) else Color(0xFFD2680A)
    Column(Modifier.fillMaxWidth().padding(start = unit * 40, end = unit * 36, top = unit * 40)) {
        Words(stringResource(now.greeting), size = (unit * 46).asText(), colour = accent, weight = FontWeight.Black, lines = 1)
        Words(now.shortDate, size = (unit * 46).asText(), colour = accent, weight = FontWeight.Black, lines = 1)
        if (power != null) Box(Modifier.padding(top = unit * 16).aurora(power.charging, showing)) {
            Words(
                stringResource(if (power.charging) R.string.battery_is_charging else R.string.battery_is, power.level),
                size = (unit * 15).asText(), weight = FontWeight.Medium, lines = 1,
            )
        }
        Row(Modifier.padding(top = unit * 12), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(unit * 9).background(accent, CircleShape))
            Words(now.time, Modifier.padding(start = unit * 9), size = (unit * 17).asText(), weight = FontWeight.Bold, lines = 1)
        }
    }
}

private val TodaySpot = Color(0xFF7468B8)

/** The month, and the days around today. */
@Composable
private fun CalendarClock(now: Now, power: Power?, unit: Dp, showing: () -> Boolean) {
    val colours = LocalColours.current
    Column(Modifier.fillMaxWidth().padding(start = unit * 36, end = unit * 36, top = unit * 48), horizontalAlignment = Alignment.CenterHorizontally) {
        Words(now.weekday.uppercase(), size = (unit * 13).asText(), lines = 1, spacing = .32.em)
        // Long months get smaller letters, so they stay on one line.
        val size = minOf(44f, 350f / now.month.length)
        Words(now.month.uppercase(), Modifier.padding(top = unit * 4), size = (unit * size).asText(), weight = FontWeight.Light, lines = 1, spacing = .14.em)
        Row(Modifier.padding(top = unit * 10), verticalAlignment = Alignment.CenterVertically) {
            now.days.forEachIndexed { place, day ->
                val today = place == 1
                Box(Modifier.padding(horizontal = unit * 5).size(unit * 34).then(if (today) Modifier.background(TodaySpot, CircleShape) else Modifier), Alignment.Center) {
                    Words(day, size = (unit * 14).asText(), colour = if (today) Color.White else colours.text, weight = if (today) FontWeight.Medium else FontWeight.Normal, lines = 1)
                }
            }
        }
        Box(Modifier.padding(top = unit * 14).background(colours.text, RoundedCornerShape(unit * 20)).padding(horizontal = unit * 24, vertical = unit * 9)) {
            Words(now.time, size = (unit * 15).asText(), colour = colours.ground, weight = FontWeight.Medium, lines = 1)
        }
        if (power != null) CapitalBattery(power, unit, showing, Modifier.padding(top = unit * 10))
    }
}

@Composable
private fun CapitalBattery(power: Power, unit: Dp, showing: () -> Boolean, modifier: Modifier) = Box(modifier.aurora(power.charging, showing)) {
    Words(
        stringResource(if (power.charging) R.string.charging else R.string.battery, power.level),
        size = (unit * 13).asText(), weight = FontWeight.SemiBold, font = Narrow, lines = 1,
    )
}

/** Draws one app's button around what's given to it. */
typealias AppButton = @Composable (InstalledApp, Modifier, @Composable BoxScope.() -> Unit) -> Unit

private val Paints = listOf(0xFFF2A65A, 0xFFE58FB0, 0xFFF6C75B, 0xFF7CC4E8, 0xFF66C2A0, 0xFFB7A6E6, 0xFFF08C7A, 0xFFA9CF74).map(::Color)
val Ink = Color(0xFF1A1A1A)

/** A colour for each of [all] the apps: the ones at [home] keep theirs from there, and no two next to each other match, in a row or in the grid. */
fun paintsFor(all: List<InstalledApp>, home: List<InstalledApp>): List<Color> {
    val fixed = home.withIndex().associate { (place, app) -> app.key to Paints[place % Paints.size] }
    val paints = ArrayList<Color>(all.size)
    all.forEachIndexed { i, app ->
        val beside = listOf(paints.getOrNull(i - 1), paints.getOrNull(i - COLUMNS)) + listOf(i + 1, i + COLUMNS).map { fixed[all.getOrNull(it)?.key] }
        paints += fixed[app.key] ?: Paints.indices.map { Paints[(i + it) % Paints.size] }.first { it !in beside }
    }
    return paints
}

/** [tight] is for when a drawing leaves less room. */
@Composable
fun AppsPart(style: IconStyle, apps: List<InstalledApp>, unit: Dp, tight: Boolean = false, button: AppButton) = when (style) {
    IconStyle.Plain -> Rows(apps, unit * 64, Modifier.padding(start = unit * 44, end = unit * 44, bottom = unit * 32), button) { _, app ->
        Glyph(app.glyph, Modifier.align(Alignment.Center), size = unit * 34, colour = LocalColours.current.below)
    }

    IconStyle.Names -> Names(apps, unit, unit * if (tight) 44 else 48, button)

    IconStyle.Spots -> Rows(apps, unit * 62, Modifier.padding(start = unit * 36, end = unit * 36, bottom = unit * 24), button) { place, app ->
        Box(Modifier.align(Alignment.Center).size(unit * 48).background(Paints[place % Paints.size], CircleShape), Alignment.Center) {
            Glyph(app.glyph, size = unit * 25, colour = Ink)
        }
    }
}

@Composable
private fun Rows(
    apps: List<InstalledApp>, tall: Dp, modifier: Modifier, button: AppButton, icon: @Composable BoxScope.(Int, InstalledApp) -> Unit,
) = Column(modifier) {
    for ((line, row) in apps.chunked(4).withIndex()) Row {
        for ((place, app) in row.withIndex()) button(app, Modifier.weight(1f).height(tall)) { icon(line * 4 + place, app) }
        repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
    }
}

/** The apps by name, in two columns. */
@Composable
private fun Names(apps: List<InstalledApp>, unit: Dp, tall: Dp, button: AppButton) {
    val ink = LocalColours.current.below
    Row(Modifier.fillMaxWidth().padding(start = unit * 40, end = unit * 36, bottom = unit * 24)) {
        for (column in apps.chunked(HOME_SLOTS / 2)) Column(Modifier.weight(1f)) {
            for (app in column) button(app, Modifier.fillMaxWidth().height(tall)) {
                Row(Modifier.align(Alignment.CenterStart), verticalAlignment = Alignment.CenterVertically) {
                    Glyph(app.glyph, size = unit * 24, colour = ink)
                    Words(app.name, Modifier.padding(start = unit * 14, end = unit * 6), size = (unit * 16).asText(), colour = ink, weight = FontWeight.Medium, lines = 1)
                }
            }
        }
    }
}
