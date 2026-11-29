package com.vega.ivi.apps

import android.app.SearchManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import android.net.Uri
import android.provider.MediaStore

/** An app installed on the head unit that VEGA can launch. */
data class InstalledApp(val label: String, val packageName: String, val icon: Drawable?)

enum class ProviderState { INSTALLED, NOT_INSTALLED }

/**
 * Hands off to the apps already installed on the IVI through documented intents only
 * (launch, play-from-search, navigation, share/click-to-chat, dialer). No embedding, scraping or UI automation.
 */
class Providers(private val context: Context) {
    private val pm = context.packageManager

    object Pkg {
        val YOUTUBE = listOf("com.google.android.youtube", "com.google.android.apps.youtube.unplugged", "com.google.android.youtube.tv")
        val YT_MUSIC = listOf("com.google.android.apps.youtube.music")
        val SPOTIFY = listOf("com.spotify.music")
        val MAPS = listOf("com.google.android.apps.maps", "com.google.android.apps.maps.automotive")
        val WHATSAPP = listOf("com.whatsapp", "com.whatsapp.w4b")
        val TELEGRAM = listOf("org.telegram.messenger", "org.telegram.messenger.web", "org.thunderdog.challegram")
        val NETFLIX = listOf("com.netflix.mediaclient", "com.netflix.ninja")
        val BROWSER = listOf("com.android.chrome", "org.mozilla.firefox")
    }

    fun firstInstalled(pkgs: List<String>): String? = pkgs.firstOrNull { isInstalled(it) }
    fun isInstalled(pkg: String) = try { pm.getPackageInfo(pkg, 0); true } catch (_: PackageManager.NameNotFoundException) { false }
    fun state(pkgs: List<String>) = if (firstInstalled(pkgs) != null) ProviderState.INSTALLED else ProviderState.NOT_INSTALLED

    fun launcherApps(): List<InstalledApp> {
        val i = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        return pm.queryIntentActivities(i, 0)
            .filter { it.activityInfo.packageName != context.packageName }
            .map { InstalledApp(it.loadLabel(pm).toString(), it.activityInfo.packageName, runCatching { it.loadIcon(pm) }.getOrNull()) }
            .distinctBy { it.packageName }
            .sortedBy { it.label.lowercase() }
    }

    private fun start(i: Intent): Boolean = try {
        i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK); context.startActivity(i); true
    } catch (_: ActivityNotFoundException) { false } catch (_: SecurityException) { false }

    fun launch(pkg: String): Boolean = pm.getLaunchIntentForPackage(pkg)?.let { start(it) } ?: false
    fun launchFirst(pkgs: List<String>): Boolean = firstInstalled(pkgs)?.let { launch(it) } ?: false

    /**
     * "Play X" in a media app. Tries the standard play-from-search action (Spotify, YouTube Music, YouTube support it),
     * then the app's own search. Returns false if the app is not installed.
     */
    fun playFromSearch(pkgs: List<String>, query: String, artist: Boolean = false): Boolean {
        val pkg = firstInstalled(pkgs) ?: return false
        val play = Intent(MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH).setPackage(pkg).apply {
            putExtra(SearchManager.QUERY, query)
            if (artist) {
                putExtra(MediaStore.EXTRA_MEDIA_FOCUS, MediaStore.Audio.Artists.ENTRY_CONTENT_TYPE)
                putExtra(MediaStore.EXTRA_MEDIA_ARTIST, query)
            } else putExtra(MediaStore.EXTRA_MEDIA_FOCUS, "vnd.android.cursor.item/*")
        }
        if (play.resolveActivity(pm) != null && start(play)) return true
        val search = Intent(Intent.ACTION_SEARCH).setPackage(pkg).putExtra(SearchManager.QUERY, query)
        if (search.resolveActivity(pm) != null && start(search)) return true
        val web = when {
            pkg in Pkg.YOUTUBE -> "https://www.youtube.com/results?search_query=" + Uri.encode(query)
            pkg in Pkg.YT_MUSIC -> "https://music.youtube.com/search?q=" + Uri.encode(query)
            pkg in Pkg.SPOTIFY -> "spotify:search:" + Uri.encode(query)
            else -> null
        }
        return web?.let { start(Intent(Intent.ACTION_VIEW, Uri.parse(it)).setPackage(pkg)) } ?: launch(pkg)
    }

    /** Turn-by-turn navigation in the installed Google Maps app, starting from the current location. */
    fun navigate(query: String, lat: Double? = null, lon: Double? = null): Boolean {
        val pkg = firstInstalled(Pkg.MAPS)
        val target = if (lat != null && lon != null) "$lat,$lon" else Uri.encode(query)
        val nav = Intent(Intent.ACTION_VIEW, Uri.parse("google.navigation:q=$target&mode=d"))
        if (pkg != null) { nav.setPackage(pkg); if (start(nav)) return true }
        return start(Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=" + Uri.encode(query))))
    }

    /** Opens WhatsApp on the recipient's chat with the dictated text prefilled; the user sends it there. */
    fun whatsapp(number: String?, text: String): Boolean {
        val pkg = firstInstalled(Pkg.WHATSAPP) ?: return false
        val digits = number?.filter { it.isDigit() }?.let { if (it.length == 10) "91$it" else it }
        val uri = if (digits.isNullOrEmpty()) "https://api.whatsapp.com/send?text=${Uri.encode(text)}"
        else "https://api.whatsapp.com/send?phone=$digits&text=${Uri.encode(text)}"
        return start(Intent(Intent.ACTION_VIEW, Uri.parse(uri)).setPackage(pkg))
    }

    /** Telegram's share flow with the text prefilled; the user picks/sends in Telegram. */
    fun telegram(text: String): Boolean {
        val pkg = firstInstalled(Pkg.TELEGRAM) ?: return false
        return start(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text).setPackage(pkg))
    }

    fun sms(number: String, text: String): Boolean =
        start(Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:" + Uri.encode(number))).putExtra("sms_body", text))

    /** Places a call when CALL_PHONE is granted, otherwise opens the dialer with the number. */
    fun call(number: String, direct: Boolean): Boolean {
        if (direct && context.checkSelfPermission(android.Manifest.permission.CALL_PHONE) == PackageManager.PERMISSION_GRANTED) {
            if (start(Intent(Intent.ACTION_CALL, Uri.parse("tel:" + Uri.encode(number))))) return true
        }
        return start(Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + Uri.encode(number))))
    }

    fun openUrl(url: String) = start(Intent(Intent.ACTION_VIEW, Uri.parse(url)))

    /** Opens a WhatsApp / Telegram contact row: for their call row this starts a voice call in that app. */
    fun openContactRow(rowId: Long, app: com.vega.ivi.core.MessagingApp): Boolean {
        val mime = com.vega.ivi.comms.ContactBook.CALL_MIME[app] ?: return false
        return start(Intent(Intent.ACTION_VIEW).setDataAndType(Uri.parse("content://com.android.contacts/data/$rowId"), mime))
    }
}
