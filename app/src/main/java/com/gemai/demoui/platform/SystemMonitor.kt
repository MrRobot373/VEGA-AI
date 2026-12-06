package com.gemai.demoui.platform

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Live clock and battery for the status bar. Under Robolectric (screenshot tests) the prototype's
 * fixed "10:21 PM" is kept so pixel comparisons stay stable.
 */
class SystemMonitor(private val ctx: Context, val fixed: Boolean = Build.FINGERPRINT.contains("robolectric")) {
    var clock by mutableStateOf("10:21 PM")
        private set
    var batteryPct by mutableIntStateOf(-1)
        private set
    var charging by mutableStateOf(false)
        private set
    var clock24 by mutableStateOf(false)

    private val fmt12 = SimpleDateFormat("h:mm a", Locale.US)
    private val fmt24 = SimpleDateFormat("HH:mm", Locale.US)
    private var registered = false

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) { readBattery(i) }
    }

    private fun readBattery(i: Intent?) {
        i ?: return
        val level = i.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = i.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
        if (level >= 0 && scale > 0) batteryPct = level * 100 / scale
        val st = i.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        charging = st == BatteryManager.BATTERY_STATUS_CHARGING || st == BatteryManager.BATTERY_STATUS_FULL
    }

    fun tick() { if (!fixed) clock = (if (clock24) fmt24 else fmt12).format(Date()) }

    fun start() {
        if (fixed || registered) return
        registered = true
        readBattery(ctx.registerReceiver(receiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED)))
        tick()
    }

    fun stop() {
        if (!registered) return
        registered = false
        try { ctx.unregisterReceiver(receiver) } catch (_: Exception) {}
    }
}
