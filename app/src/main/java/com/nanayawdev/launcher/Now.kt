package com.nanayawdev.launcher

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.text.format.DateFormat
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleStartEffect
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@Immutable
data class Now(
    val time: String,
    val digits: String,
    val afternoon: Boolean,
    val weekday: String,
    val fullDate: String,
    val greeting: Int,
    val shortDate: String,
    val month: String,
    /** Yesterday, today and the three days after. */
    val days: List<String>,
)

@Immutable
data class Power(val level: Int, val charging: Boolean)

private fun readNow(context: Context): Now {
    val locale = Locale.getDefault()
    val date = Date()
    val calendar = Calendar.getInstance()
    fun write(pattern: String, date: Date) = SimpleDateFormat(pattern, locale).format(date)
    val hour = calendar[Calendar.HOUR].let { if (it == 0) 12 else it }
    return Now(
        DateFormat.getTimeFormat(context).format(date), "%02d%02d".format(Locale.ROOT, hour, calendar[Calendar.MINUTE]),
        calendar[Calendar.AM_PM] == Calendar.PM, write("EEEE", date),
        DateFormat.getLongDateFormat(context).format(date),
        when (calendar[Calendar.HOUR_OF_DAY]) {
            in 4..11 -> R.string.morning
            in 12..16 -> R.string.afternoon
            else -> R.string.evening
        },
        "${write("EEE", date).trimEnd('.')}. ${calendar[Calendar.DAY_OF_MONTH]}", write("LLLL", date),
        (-1..3).map { away -> write("dd", Calendar.getInstance().apply { add(Calendar.DAY_OF_MONTH, away) }.time) },
    )
}

/** Time, date and battery. It listens only while the home screen is showing. */
@Composable
fun rememberNow(): Pair<Now, Power?> {
    val context = LocalContext.current
    var now by remember { mutableStateOf(readNow(context)) }
    var power by remember { mutableStateOf<Power?>(null) }

    LifecycleStartEffect(context) {
        now = readNow(context)
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                if (intent.action != Intent.ACTION_BATTERY_CHANGED) {
                    now = readNow(context)
                    return
                }
                val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
                power = Power(
                    intent.getIntExtra(BatteryManager.EXTRA_LEVEL, 0) * 100 / scale,
                    intent.getIntExtra(BatteryManager.EXTRA_STATUS, 0) == BatteryManager.BATTERY_STATUS_CHARGING,
                )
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
    return now to power
}
