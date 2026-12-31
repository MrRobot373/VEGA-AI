package com.gemai.ivi2.core

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import com.gemai.demoui.platform.GemAccess
import com.gemai.demoui.platform.GemListener

/** Everything this app needs from the unit, in the order it asks. */
class Setup(private val ivi: Ivi) {
    enum class Need(val title: String, val why: String, val must: Boolean = true) {
        BASICS("Phone, contacts, microphone", "Also location, messages and music on this unit"),
        CALLS("Calls on this screen", "Calls open here instead of Android's call screen"),
        OVER("Show over other apps", "The rail, calls and Gem stay on top of Google Maps"),
        NOTES("Read notifications", "Messages, the next turn, what is playing"),
        AWAKE("Keep running", "Android doesn't close it in the background"),
        SEND("Press buttons for you", "Send in WhatsApp, and the stations of the unit's radio", must = false),
        HOME("Home screen", "Opens when the unit starts", must = false),
    }

    /** Bumped when the app comes back to the front, so the list is read again. */
    var checked by mutableIntStateOf(0)
    /** The driver is being taken through Android's own screens: nothing floats over those. */
    var busy by mutableStateOf(false); private set
    private val asked = HashSet<Need>()

    private val c: Context get() = ivi.app
    private fun has(p: String) = ContextCompat.checkSelfPermission(c, p) == PackageManager.PERMISSION_GRANTED
    fun basics(): List<String> = buildList {
        add(Manifest.permission.RECORD_AUDIO); add(Manifest.permission.READ_CONTACTS); add(Manifest.permission.CALL_PHONE); add(Manifest.permission.READ_PHONE_STATE)
        add(Manifest.permission.READ_CALL_LOG); add(Manifest.permission.SEND_SMS); add(Manifest.permission.ACCESS_FINE_LOCATION); add(Manifest.permission.ACCESS_COARSE_LOCATION); add(Manifest.permission.READ_CALENDAR)
        if (Build.VERSION.SDK_INT >= 31) add(Manifest.permission.BLUETOOTH_CONNECT)
        if (Build.VERSION.SDK_INT >= 33) { add(Manifest.permission.READ_MEDIA_AUDIO); add(Manifest.permission.POST_NOTIFICATIONS) } else add(Manifest.permission.READ_EXTERNAL_STORAGE)
    }

    fun done(n: Need): Boolean = when (n) {
        Need.BASICS -> listOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.READ_CONTACTS, Manifest.permission.CALL_PHONE).all(::has)
        Need.CALLS -> Calls.isPhoneApp()
        Need.OVER -> Settings.canDrawOverlays(c)
        Need.NOTES -> c.packageName in androidx.core.app.NotificationManagerCompat.getEnabledListenerPackages(c)
        Need.AWAKE -> c.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(c.packageName)
        Need.SEND -> GemAccess.running
        Need.HOME -> ivi.m.apps.isDefaultHome()
    }
    /** What this unit can do at all; one without a phone function is not asked about calls. */
    fun applies(n: Need) = n != Need.CALLS || Calls.possible || Calls.isPhoneApp()
    fun missing() = Need.entries.filter { it.must && applies(it) && !done(it) }
    /** Android 13 and later grey out some switches for apps that didn't come from a store. */
    var blocked by mutableStateOf(false); private set
    fun appInfo(a: Activity) { runCatching { a.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${c.packageName}"))) } }

    /** Goes through what is still missing, one after another; called again each time the driver returns. */
    fun runAll(a: Activity) { asked.clear(); busy = true; next(a) }
    fun resumed(a: Activity) { checked++; blocked = Build.VERSION.SDK_INT >= 33 && last in setOf(Need.NOTES, Need.SEND) && last?.let(::done) == false; if (busy) next(a) }
    private var last: Need? = null
    private fun next(a: Activity) {
        val n = missing().firstOrNull { it !in asked }
        if (n == null) { busy = false; return }
        asked += n
        if (!ask(a, n)) next(a)
    }

    @SuppressLint("BatteryLife")
    fun ask(a: Activity, n: Need): Boolean {
        last = n
        fun go(vararg tries: Intent?): Boolean = tries.filterNotNull().any { runCatching { @Suppress("DEPRECATION") a.startActivityForResult(it, 40 + n.ordinal); true }.getOrDefault(false) }
        val me = Uri.parse("package:${c.packageName}")
        return when (n) {
            Need.BASICS -> { val p = basics().filterNot(::has); if (p.isEmpty()) false else { a.requestPermissions(p.toTypedArray(), 40); true } }
            Need.CALLS -> go(Calls.roleRequest(a), Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS))
            Need.OVER -> go(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, me), Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION))
            Need.NOTES -> go(if (Build.VERSION.SDK_INT >= 30) Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS).putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME, ComponentName(c, GemListener::class.java).flattenToString()) else null, Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
            Need.AWAKE -> go(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, me), Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
            Need.SEND -> go(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            Need.HOME -> go(Intent(Settings.ACTION_HOME_SETTINGS), Intent(Settings.ACTION_SETTINGS))
        }
    }
}
