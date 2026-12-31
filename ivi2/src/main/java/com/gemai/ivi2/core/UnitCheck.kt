package com.gemai.ivi2.core

import android.Manifest
import android.annotation.SuppressLint
import android.app.ActivityManager
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.hardware.usb.UsbManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.telephony.TelephonyManager
import android.webkit.WebView
import androidx.core.content.ContextCompat
import com.gemai.demoui.platform.CarLink
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** What works on this very unit, and what is missing: calls, YouTube, maps, contacts, the car's adapter. */
class UnitCheck(private val ivi: Ivi) {
    enum class Is { GOOD, TODO, NO }
    /** [go]: the settings page or need that fixes it, "" when there is nothing to tap. */
    data class Line(val title: String, val text: String, val state: Is, val go: String = "")

    private val c: Context get() = ivi.app
    private fun has(p: String) = ContextCompat.checkSelfPermission(c, p) == PackageManager.PERMISSION_GRANTED
    private fun version(pkg: String): String? = runCatching { c.packageManager.getPackageInfo(pkg, 0).versionName.orEmpty() }.getOrNull()

    fun lines(): List<Line> = buildList {
        val sim = runCatching { c.getSystemService(TelephonyManager::class.java).simState == TelephonyManager.SIM_STATE_READY }.getOrDefault(false)
        val phone = c.packageManager.hasSystemFeature(PackageManager.FEATURE_TELEPHONY)
        val allowed = has(Manifest.permission.READ_PHONE_STATE)
        val lines = Calls.lineNames()
        add(when {
            !allowed -> Line("Calls with a SIM", "Allow phone access first", Is.TODO, "need:BASICS")
            lines.isNotEmpty() && Calls.isPhoneApp() -> Line("Calls with a SIM", "Ready: ${lines.joinToString()}", Is.GOOD)
            lines.isNotEmpty() -> Line("Calls with a SIM", "Choose Gem IVI as the phone app", Is.TODO, "need:CALLS")
            phone && sim -> Line("Calls with a SIM", "The SIM is for data only, or not ready yet", Is.NO)
            phone -> Line("Calls with a SIM", "No SIM in this unit", Is.NO)
            else -> Line("Calls with a SIM", "This unit has no phone part", Is.NO)
        })
        val found = UnitPhone.candidates(); val l = UnitPhone.learnt
        add(when {
            UnitPhone.takes || UnitPhone.dials -> Line("Calls of a paired phone", listOfNotNull("incoming".takeIf { UnitPhone.takes }, "outgoing".takeIf { UnitPhone.dials }).joinToString(" and ").replaceFirstChar(Char::uppercase) + " calls are set up", if (UnitPhone.takes && UnitPhone.dials) Is.GOOD else Is.TODO, "phone")
            l != null || found.isNotEmpty() -> Line("Calls of a paired phone", "Set up this unit's phone app${found.firstOrNull()?.let { " (${it.second})" }.orEmpty()}", Is.TODO, "phone")
            else -> Line("Calls of a paired phone", "No Bluetooth phone app found, choose it yourself", Is.TODO, "phone")
        })
        add(ivi.m.contacts.size.let { n -> if (!has(Manifest.permission.READ_CONTACTS)) Line("Contacts", "Allow contacts first", Is.TODO, "need:BASICS") else if (n > 0) Line("Contacts", "$n on this unit", Is.GOOD) else Line("Contacts", "None yet. Add your Google account in Android's settings, so \"call Mummy\" finds a number", Is.TODO, "accounts") })
        add(if (!ivi.option("bargeIn", true)) Line("Talking over Gem", "Switched off in Gem speaks first", Is.TODO) else when (ivi.m.voice.hearsItself) { true -> Line("Talking over Gem", "Works: Gem can tell its own voice from yours", Is.GOOD)
            false -> Line("Talking over Gem", "This unit's speech engine doesn't share its sound. Install Google's speech services", Is.TODO); null -> Line("Talking over Gem", "Let Gem say something first, then look again", Is.TODO) })
        add(if (online()) Line("Internet", "Connected", Is.GOOD) else Line("Internet", "Not connected: YouTube, maps and online answers need it", Is.TODO, "wifi"))
        val web = runCatching { WebView.getCurrentWebViewPackage() }.getOrNull(); val major = web?.versionName?.substringBefore('.')?.toIntOrNull() ?: 0
        add(if (web == null) Line("YouTube", "Android's web part (WebView) is missing on this unit", Is.NO) else if (major in 1..79) Line("YouTube", "Android's web part is old ($major). Update \"Android System WebView\" in the Play Store", Is.TODO) else Line("YouTube", "Ready", Is.GOOD))
        add(version(Maps.PKG)?.let { Line("Google Maps", "Installed, version ${it.take(9)}", Is.GOOD) } ?: Line("Google Maps", "Not installed. Get it from the Play Store", Is.TODO))
        for ((n, t) in listOf(Setup.Need.OVER to "Gem over other apps", Setup.Need.NOTES to "Messages and the next turn", Setup.Need.AWAKE to "Runs in the background")) add(Line(t, if (ivi.setup.done(n)) "Allowed" else "Not allowed yet", if (ivi.setup.done(n)) Is.GOOD else Is.TODO, if (ivi.setup.done(n)) "" else "need:$n"))
        val host = c.packageManager.hasSystemFeature(PackageManager.FEATURE_USB_HOST)
        add(if (ivi.link.state == CarLink.State.LINKED) Line("Car on the CAN bus", "Connected", Is.GOOD) else Line("Car on the CAN bus", if (host) ivi.link.words else "This unit's USB can't take an adapter", if (host) Is.TODO else Is.NO, "bus"))
    }

    private fun online(): Boolean = runCatching { val m = c.getSystemService(ConnectivityManager::class.java); m.getNetworkCapabilities(m.activeNetwork)?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true }.getOrDefault(false)

    /** Android's own hands-free support (as in cars with one Bluetooth chip): its hidden profile number is 16. */
    @SuppressLint("MissingPermission") private fun handsFree(): String {
        val a = c.getSystemService(BluetoothManager::class.java)?.adapter ?: return "no Bluetooth"
        if (Build.VERSION.SDK_INT >= 31 && !has(Manifest.permission.BLUETOOTH_CONNECT)) return "not allowed to look"
        if (!runCatching { a.isEnabled }.getOrDefault(false)) return "Bluetooth is off"
        val wait = CountDownLatch(1); var got = false
        val asked = runCatching { a.getProfileProxy(c, object : BluetoothProfile.ServiceListener { override fun onServiceConnected(p: Int, x: BluetoothProfile) { got = true; wait.countDown(); a.closeProfileProxy(p, x) }; override fun onServiceDisconnected(p: Int) {} }, 16) }.getOrDefault(false)
        if (asked) wait.await(1500, TimeUnit.MILLISECONDS)
        return if (got) "yes" else "no"
    }

    /**
     * Everything needed to finish the connection to this kind of unit from afar: what it is, which of its apps have to do
     * with calls, Bluetooth and the car. No names, numbers, accounts or messages. Slow: not for the main thread.
     */
    fun report(): String = buildString {
        fun row(a: String, b: Any?) { append(a).append(": ").append(b).append('\n') }
        append("Gem IVI, unit report\n\n")
        row("App", version(c.packageName)); row("Unit", "${Build.MANUFACTURER} ${Build.MODEL} (${Build.DEVICE}, ${Build.BOARD}, ${Build.HARDWARE})"); row("Android", "${Build.VERSION.RELEASE}, ${Build.DISPLAY}, patch ${Build.VERSION.SECURITY_PATCH}"); row("Signed with", Build.TAGS)
        val d = c.resources.displayMetrics; row("Screen", "${d.widthPixels} x ${d.heightPixels}, ${d.densityDpi} dpi")
        val mem = ActivityManager.MemoryInfo().also { c.getSystemService(ActivityManager::class.java).getMemoryInfo(it) }; row("Memory", "${mem.totalMem / 1_000_000} MB, free ${mem.availMem / 1_000_000} MB"); row("Free storage", "${StatFs(Environment.getDataDirectory().path).availableBytes / 1_000_000} MB")
        append('\n'); for (l in runCatching { this@UnitCheck.lines() }.getOrDefault(emptyList())) row("[${when (l.state) { Is.GOOD -> "ok"; Is.TODO -> "to do"; Is.NO -> "no" }}] ${l.title}", l.text)
        row("Microphone", "${ivi.m.voice.mic.title}; ${ivi.words("micCheck").ifBlank { "not checked" }}")
        append('\n'); row("Hands-free in Android's Bluetooth", handsFree()); row("Phone lines", Calls.lineNames().size); row("Automotive", c.packageManager.hasSystemFeature(PackageManager.FEATURE_AUTOMOTIVE))
        row("WebView", runCatching { WebView.getCurrentWebViewPackage()?.let { "${it.packageName} ${it.versionName}" } }.getOrNull()); row("Play services", version("com.google.android.gms")); row("YouTube app", version("com.google.android.youtube"))
        row("Home app", c.packageManager.resolveActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), 0)?.activityInfo?.packageName)
        row("USB devices", c.getSystemService(UsbManager::class.java)?.deviceList?.values?.joinToString { "%04X:%04X %s".format(it.vendorId, it.productId, it.productName.orEmpty()) }?.ifEmpty { "none" })
        val l = UnitPhone.learnt; row("Phone app set up", l?.let { "${it.pkg} ${it.also}, incoming ${it.takes}, outgoing ${it.dials}, keys ${if (it.one == null) "read" else "shown"}, answer ${it.answer?.id ?: "read"}" } ?: "no")
        val pm = c.packageManager
        for (p in PhoneScreen.KNOWN + listOf("com.szchoiceway.eventcenter", "com.szchoiceway.customerui")) append(doors(p))
        append("\nApps about calls, Bluetooth and the car\n")
        val apps = pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0).map { it.activityInfo }.distinctBy { it.packageName } +
            pm.queryIntentActivities(Intent(Intent.ACTION_CALL, android.net.Uri.parse("tel:1")), 0).map { it.activityInfo }
        for (a in apps.distinctBy { it.packageName }) { val label = a.loadLabel(pm).toString(); val how = PhoneScreen.looksLike(label, a.packageName); if (how == 0 && !Regex("car|can|mcu|radio|eq|link|launcher", RegexOption.IGNORE_CASE).containsMatchIn(a.packageName.substringAfter('.'))) continue
            val system = (a.applicationInfo?.flags ?: 0) and android.content.pm.ApplicationInfo.FLAG_SYSTEM != 0; append("- $label, ${a.packageName} ${version(a.packageName).orEmpty()}, ${if (system) "system" else "installed"}, opens ${a.name.substringAfterLast('.')}\n") }
    }

    /** The doors one of the unit's own apps has for other apps: with these a direct connection to it can be written. */
    private fun doors(pkg: String): String {
        val i = runCatching { c.packageManager.getPackageInfo(pkg, PackageManager.GET_ACTIVITIES or PackageManager.GET_SERVICES or PackageManager.GET_RECEIVERS or PackageManager.GET_PROVIDERS) }.getOrNull() ?: return ""
        val out = StringBuilder("\n$pkg ${i.versionName}\n")
        fun row(kind: String, names: List<String>) { if (names.isNotEmpty()) out.append("  ").append(kind).append(": ").append(names.joinToString()).append('\n') }
        fun name(n: String, permission: String?) = n.removePrefix(pkg) + if (permission != null) " ($permission)" else ""
        row("screens", i.activities.orEmpty().filter { it.exported }.map { name(it.name, it.permission) })
        row("services", i.services.orEmpty().filter { it.exported }.map { name(it.name, it.permission) })
        row("receivers", i.receivers.orEmpty().filter { it.exported }.map { name(it.name, it.permission) })
        row("providers", i.providers.orEmpty().filter { it.exported }.map { name(it.name, it.readPermission) })
        return out.toString()
    }

    /** Sends the report through any app on the unit. */
    fun send() = ivi.io { val t = report(); ivi.ui { if (!runCatching { c.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_SUBJECT, "Gem IVI unit report").putExtra(Intent.EXTRA_TEXT, t), "Send the report").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); true }.getOrDefault(false)) ivi.tell("No app on this unit can send it") } }
}
