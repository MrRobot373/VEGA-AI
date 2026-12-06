package com.gemai.demoui.platform

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import android.provider.Settings
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap

/** One tile in the app tray. [builtIn] apps open Gem's own screens; the rest launch real Android apps. */
data class AppEntry(
    val id: String,
    val label: String,
    val packages: List<String> = emptyList(),
    val builtIn: Boolean = false,
    val installed: Boolean = false,
    val pkg: String? = null,
    val letter: String = label.take(1),
)

/**
 * The fixed apps the demo shows first, in order, then everything else that is installed.
 * Real apps are found by package name, so signed-in accounts, history and settings are the real ones.
 */
class AppRegistry(private val ctx: Context) {
    private val pm: PackageManager get() = ctx.packageManager

    private data class Pinned(val id: String, val label: String, val packages: List<String>, val builtIn: Boolean = false)

    private val pinned = listOf(
        Pinned("maps", "Maps", listOf("com.google.android.apps.maps")),
        Pinned("search", "Search", listOf("com.google.android.googlequicksearchbox")),
        Pinned("calendar", "Calendar", listOf("com.google.android.calendar", "com.android.calendar")),
        Pinned("notes", "Notes", emptyList(), builtIn = true),
        Pinned("manual", "Car manual", emptyList(), builtIn = true),
        Pinned("settings", "Settings", listOf("com.android.settings")),
        Pinned("phone", "Phone", listOf("com.google.android.dialer", "com.android.dialer", "com.samsung.android.dialer"), builtIn = true),
        Pinned("messages", "Messages", listOf("com.google.android.apps.messaging", "com.android.mms", "com.samsung.android.messaging"), builtIn = true),
        Pinned("whatsapp", "WhatsApp", listOf("com.whatsapp")),
        Pinned("telegram", "Telegram", listOf("org.telegram.messenger", "org.telegram.messenger.web")),
        Pinned("spotify", "Spotify", listOf("com.spotify.music")),
        Pinned("ytmusic", "YT Music", listOf("com.google.android.apps.youtube.music")),
        Pinned("youtube", "YouTube", listOf("com.google.android.youtube")),
        Pinned("music", "Music", emptyList(), builtIn = true),
    )

    private fun installedPackage(candidates: List<String>): String? = candidates.firstOrNull {
        try { pm.getPackageInfo(it, 0); true } catch (_: Exception) { false }
    }

    /** The pinned apps (with install status) followed by every other launchable app. */
    fun entries(): List<AppEntry> {
        val first = pinned.map { p ->
            val pkg = installedPackage(p.packages)
            AppEntry(p.id, p.label, p.packages, p.builtIn, installed = p.builtIn || pkg != null, pkg = pkg)
        }
        val used = first.mapNotNull { it.pkg }.toSet() + ctx.packageName
        val launch = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val rest = try {
            pm.queryIntentActivities(launch, 0)
                .map { it.activityInfo.packageName to it.loadLabel(pm).toString() }
                .distinctBy { it.first }
                .filter { it.first !in used }
                .sortedBy { it.second.lowercase() }
                .map { AppEntry(it.first, it.second, listOf(it.first), installed = true, pkg = it.first) }
        } catch (_: Exception) { emptyList() }
        return first + rest
    }

    /** Opens an app. Returns false when it is not installed (the caller offers the store). */
    fun launch(e: AppEntry): Boolean {
        val pkg = e.pkg ?: return false
        val intent = pm.getLaunchIntentForPackage(pkg) ?: return false
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return try { ctx.startActivity(intent); true } catch (_: Exception) { false }
    }

    fun openStore(e: AppEntry) {
        val p = e.packages.firstOrNull() ?: return
        val market = Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$p")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try { ctx.startActivity(market) } catch (_: Exception) {
            try { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://play.google.com/store/apps/details?id=$p")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: Exception) {}
        }
    }

    fun icon(e: AppEntry, px: Int = 96): ImageBitmap? {
        val pkg = e.pkg ?: return null
        return try {
            val d = pm.getApplicationIcon(pkg)
            val b = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
            d.setBounds(0, 0, px, px); d.draw(Canvas(b))
            b.asImageBitmap()
        } catch (_: Exception) { null }
    }

    /** Opens Android's own screen to choose the Home app. */
    fun openHomeSettings() {
        val i = Intent(Settings.ACTION_HOME_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try { ctx.startActivity(i) } catch (_: Exception) {
            try { ctx.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: Exception) {}
        }
    }

    fun isDefaultHome(): Boolean {
        val r = pm.resolveActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), PackageManager.MATCH_DEFAULT_ONLY)
        return r?.activityInfo?.packageName == ctx.packageName
    }
}
