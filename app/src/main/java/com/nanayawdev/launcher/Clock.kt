package com.nanayawdev.launcher

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.text.format.DateFormat
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleStartEffect
import java.util.Date
import java.util.Locale

private data class Now(val time: String, val date: String)

private fun now(context: Context): Now {
    val date = Date()
    val pattern = DateFormat.getBestDateTimePattern(Locale.getDefault(), "EEEEdMMMM")
    return Now(DateFormat.getTimeFormat(context).format(date), DateFormat.format(pattern, date).toString())
}

/** Time, date and battery. It listens only while the home screen is showing. */
@Composable
fun Clock(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var now by remember { mutableStateOf(now(context)) }
    var level by remember { mutableStateOf<Int?>(null) }
    var charging by remember { mutableStateOf(false) }

    LifecycleStartEffect(context) {
        now = now(context)
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                if (intent.action != Intent.ACTION_BATTERY_CHANGED) {
                    now = now(context)
                    return
                }
                val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
                level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, 0) * 100 / scale
                charging = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0
            }
        }
        val events = IntentFilter().apply {
            addAction(Intent.ACTION_TIME_TICK)
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
            addAction(Intent.ACTION_BATTERY_CHANGED)
        }
        context.registerReceiver(receiver, events)
        onStopOrDispose { context.unregisterReceiver(receiver) }
    }

    Column(modifier) {
        Words(now.time, size = 60.sp, weight = FontWeight.Light, lines = 1)
        Words(now.date, Modifier.padding(top = 2.dp), size = 16.sp, colour = LocalColours.current.quiet)
        level?.let {
            Words(
                stringResource(if (charging) R.string.charging else R.string.battery, it),
                Modifier.padding(top = 4.dp), size = 14.sp, colour = LocalColours.current.quiet,
            )
        }
    }
}
