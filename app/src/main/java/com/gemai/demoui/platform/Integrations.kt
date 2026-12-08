package com.gemai.demoui.platform

import android.Manifest
import android.app.SearchManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.AlarmClock
import android.provider.ContactsContract
import android.provider.MediaStore
import androidx.core.content.ContextCompat

/**
 * Hands Gem's requests to the driver's own apps, signed in with their own accounts:
 * music by name in Spotify, YouTube Music and the others, WhatsApp and Telegram calls and chats, the clock app's alarms.
 * Every call returns false when the app is missing or refuses, so the caller can fall back or say so.
 */
object Integrations {
    /** Music apps Gem can ask to play something by name, with the package each one ships as. */
    val MUSIC_APPS = linkedMapOf(
        "spotify" to ("Spotify" to "com.spotify.music"),
        "ytmusic" to ("YouTube Music" to "com.google.android.apps.youtube.music"),
        "jiosaavn" to ("JioSaavn" to "com.jio.media.jiobeats"),
        "amazonmusic" to ("Amazon Music" to "com.amazon.mp3"),
        "wynk" to ("Wynk Music" to "com.bsbportal.music"),
        "youtube" to ("YouTube" to "com.google.android.youtube"),
    )

    fun installed(ctx: Context, pkg: String) = runCatching { ctx.packageManager.getPackageInfo(pkg, 0); true }.getOrDefault(false)

    private fun start(ctx: Context, i: Intent): Boolean =
        runCatching { ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); true }.getOrDefault(false)

    /**
     * Plays [query] in [provider]'s app. Music apps get the same "play from search" request a phone assistant sends,
     * so they start playing straight away; YouTube opens its search results (videos are for when the car is parked).
     * Returns the app's name, or null when it is not installed or would not take the request.
     */
    fun play(ctx: Context, provider: String, query: String?, kind: String): String? {
        val (label, pkg) = MUSIC_APPS[provider] ?: return null
        if (!installed(ctx, pkg)) return null
        val q = query?.takeIf { it.isNotBlank() }
        if (provider == "youtube") {
            if (q == null) return label.takeIf { start(ctx, ctx.packageManager.getLaunchIntentForPackage(pkg) ?: return null) }
            val search = Intent(Intent.ACTION_SEARCH).setPackage(pkg).putExtra(SearchManager.QUERY, q).putExtra("query", q)
            val web = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/results?search_query=" + Uri.encode(q))).setPackage(pkg)
            return label.takeIf { start(ctx, search) || start(ctx, web) }
        }
        if (provider == "spotify" && kind == "liked" && start(ctx, Intent(Intent.ACTION_VIEW, Uri.parse("spotify:collection:tracks")).setPackage(pkg))) return label
        val fromSearch = Intent(MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH).setPackage(pkg)
            .putExtra(SearchManager.QUERY, q.orEmpty())
            .putExtra(MediaStore.EXTRA_MEDIA_FOCUS, when (kind) {
                "artist" -> MediaStore.Audio.Artists.ENTRY_CONTENT_TYPE
                "album" -> MediaStore.Audio.Albums.ENTRY_CONTENT_TYPE
                "playlist", "liked" -> MediaStore.Audio.Playlists.ENTRY_CONTENT_TYPE
                else -> if (q == null) "vnd.android.cursor.item/*" else MediaStore.Audio.Media.ENTRY_CONTENT_TYPE
            })
            .apply { if (kind == "artist" && q != null) putExtra(MediaStore.EXTRA_MEDIA_ARTIST, q) }
            .apply { if (kind == "album" && q != null) putExtra(MediaStore.EXTRA_MEDIA_ALBUM, q) }
            .apply { if (kind == "playlist" && q != null) putExtra("android.intent.extra.playlist", q) }
        if (start(ctx, fromSearch)) return label
        // Older builds without the search hook: open the app's own search for the name.
        val deep = when (provider) {
            "spotify" -> q?.let { "spotify:search:" + Uri.encode(it) }
            "ytmusic" -> q?.let { "https://music.youtube.com/search?q=" + Uri.encode(it) }
            else -> null
        }
        if (deep != null && start(ctx, Intent(Intent.ACTION_VIEW, Uri.parse(deep)).setPackage(pkg))) return label
        return label.takeIf { start(ctx, ctx.packageManager.getLaunchIntentForPackage(pkg) ?: return null) }
    }

    /** The music app to use when the driver names none and Gem's own library has no match: the one they have. */
    fun defaultMusicApp(ctx: Context): String? = listOf("spotify", "ytmusic", "jiosaavn", "amazonmusic", "wynk").firstOrNull { installed(ctx, MUSIC_APPS.getValue(it).second) }

    // ---------------------------------------------------------------- WhatsApp and Telegram

    private val CHAT_PKG = mapOf("whatsapp" to "com.whatsapp", "telegram" to "org.telegram.messenger")
    private val CALL_MIME = mapOf(
        "whatsapp" to "vnd.android.cursor.item/vnd.com.whatsapp.voip.call",
        "whatsapp-video" to "vnd.android.cursor.item/vnd.com.whatsapp.video.call",
        "telegram" to "vnd.android.cursor.item/vnd.org.telegram.messenger.android.call",
        "telegram-video" to "vnd.android.cursor.item/vnd.org.telegram.messenger.android.call.video",
    )
    private val CHAT_MIME = mapOf(
        "whatsapp" to "vnd.android.cursor.item/vnd.com.whatsapp.profile",
        "telegram" to "vnd.android.cursor.item/vnd.org.telegram.messenger.android.profile",
    )

    private fun canReadContacts(ctx: Context) = ContextCompat.checkSelfPermission(ctx, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED

    /** The contact-data row the chat app added for [name] (the row its "call" or "message" buttons in Contacts use). */
    private fun dataRow(ctx: Context, name: String, mime: String): Long? {
        if (!canReadContacts(ctx)) return null
        return runCatching {
            ctx.contentResolver.query(ContactsContract.Data.CONTENT_URI, arrayOf(ContactsContract.Data._ID, ContactsContract.Data.DISPLAY_NAME),
                "${ContactsContract.Data.MIMETYPE} = ?", arrayOf(mime), null)?.use { c ->
                var best: Long? = null
                while (c.moveToNext()) {
                    val n = c.getString(1) ?: continue
                    if (n.equals(name, true)) return@use c.getLong(0)
                    if (best == null && Contacts.similar(n, name)) best = c.getLong(0)
                }
                best
            }
        }.getOrNull()
    }

    /** True when [name] has [app] (their contact card shows the app's buttons). */
    fun hasChat(ctx: Context, name: String, app: String): Boolean {
        val pkg = CHAT_PKG[app] ?: return false
        return installed(ctx, pkg) && CHAT_MIME[app]?.let { dataRow(ctx, name, it) } != null
    }

    /** A WhatsApp or Telegram voice or video call, placed the way the Contacts app places one. */
    fun call(ctx: Context, name: String, app: String, video: Boolean): Boolean {
        val pkg = CHAT_PKG[app] ?: return false
        if (!installed(ctx, pkg)) return false
        val mime = CALL_MIME[if (video) "$app-video" else app] ?: return false
        val row = dataRow(ctx, name, mime) ?: return false
        return start(ctx, Intent(Intent.ACTION_VIEW).setDataAndType(Uri.parse("content://com.android.contacts/data/$row"), mime).setPackage(pkg))
    }

    /**
     * Opens [name]'s chat with [text] ready. When the driver has turned on Gem's "send for me" access, Gem presses
     * Send itself and comes back; otherwise the chat waits with the text typed in. Returns "sent", "draft" or null.
     */
    fun message(ctx: Context, name: String, number: String?, text: String, app: String): String? {
        val pkg = CHAT_PKG[app] ?: return null
        if (!installed(ctx, pkg)) return null
        val opened = when (app) {
            "whatsapp" -> {
                val digits = number?.let { internationalDigits(ctx, it) }
                digits != null && start(ctx, Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/$digits?text=" + Uri.encode(text))).setPackage(pkg))
            }
            else -> {
                // Telegram has no link that types a message, so open the chat and let Gem's access type it in.
                val row = dataRow(ctx, name, CHAT_MIME.getValue(app)) ?: return null
                if (!GemAccess.running) return null
                start(ctx, Intent(Intent.ACTION_VIEW).setDataAndType(Uri.parse("content://com.android.contacts/data/$row"), CHAT_MIME.getValue(app)).setPackage(pkg))
            }
        }
        if (!opened) return null
        return if (GemAccess.running) { GemAccess.sendWhenReady(pkg, if (app == "whatsapp") null else text); "sent" } else "draft"
    }

    /** "+91 98100 11223" or "098100 11223" as WhatsApp wants it: country code and number, digits only. */
    fun internationalDigits(ctx: Context, number: String): String? {
        val plus = number.trim().startsWith("+")
        var d = number.filter { it.isDigit() }
        if (d.length < 7) return null
        if (plus) return d
        if (d.startsWith("00")) return d.drop(2)
        d = d.trimStart('0')
        val region = runCatching { (ctx.getSystemService(Context.TELEPHONY_SERVICE) as android.telephony.TelephonyManager).networkCountryIso }.getOrNull()
            ?.takeIf { it.isNotBlank() } ?: java.util.Locale.getDefault().country
        val cc = COUNTRY_CODES[region.uppercase()] ?: "91"
        return if (d.length > 10 && d.startsWith(cc)) d else cc + d
    }
    private val COUNTRY_CODES = mapOf("IN" to "91", "US" to "1", "CA" to "1", "GB" to "44", "AE" to "971", "SG" to "65", "AU" to "61", "DE" to "49", "FR" to "33", "JP" to "81", "CN" to "86", "SA" to "966", "NP" to "977", "LK" to "94", "BD" to "880")

    // ---------------------------------------------------------------- clock and maps

    /** A real alarm in the clock app, set without opening it. */
    fun alarm(ctx: Context, hour: Int, minute: Int, label: String): Boolean = start(ctx,
        Intent(AlarmClock.ACTION_SET_ALARM).putExtra(AlarmClock.EXTRA_HOUR, hour).putExtra(AlarmClock.EXTRA_MINUTES, minute)
            .putExtra(AlarmClock.EXTRA_MESSAGE, label).putExtra(AlarmClock.EXTRA_SKIP_UI, true))

    /** Shows the way to [place] in Google Maps (distance and time) without starting turn-by-turn. */
    fun route(ctx: Context, place: String): Boolean {
        val uri = Uri.parse("https://www.google.com/maps/dir/?api=1&travelmode=driving&destination=" + Uri.encode(place))
        return start(ctx, Intent(Intent.ACTION_VIEW, uri).setPackage("com.google.android.apps.maps")) || start(ctx, Intent(Intent.ACTION_VIEW, uri))
    }

    /** Searches the map around the car ("coffee", "pharmacy"). */
    fun nearby(ctx: Context, what: String): Boolean {
        val uri = Uri.parse("geo:0,0?q=" + Uri.encode(what))
        return start(ctx, Intent(Intent.ACTION_VIEW, uri).setPackage("com.google.android.apps.maps")) || start(ctx, Intent(Intent.ACTION_VIEW, uri))
    }
}
