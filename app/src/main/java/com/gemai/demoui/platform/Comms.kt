package com.gemai.demoui.platform

import android.Manifest
import android.app.Notification
import android.app.PendingIntent
import android.app.RemoteInput
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.LocationManager
import android.net.Uri
import android.os.Bundle
import android.provider.CalendarContract
import android.provider.ContactsContract
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.telephony.SmsManager
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import java.text.Normalizer

/** A notification from another app, as Gem shows and reads it. */
data class Note(
    val key: String,
    val pkg: String,
    val app: String,
    val title: String,
    val text: String,
    val time: Long,
    val kind: Kind,
    val reply: Notification.Action?,
    val open: PendingIntent?,
    val actions: List<Notification.Action>,
) {
    enum class Kind { MESSAGE, CALL, OTHER }
    val canReply get() = reply != null
}

/**
 * Reads the notifications of other apps (WhatsApp, Telegram, SMS, incoming calls) once the user allows it, and gives
 * Gem the media sessions of music apps. Nothing leaves the tablet.
 */
class GemListener : NotificationListenerService() {
    override fun onListenerConnected() {
        Notifications.connected(this)
        MediaHub.attach(this, ComponentName(this, GemListener::class.java))
    }
    override fun onListenerDisconnected() { Notifications.disconnected(); MediaHub.detach() }
    override fun onNotificationPosted(sbn: StatusBarNotification) = Notifications.post(this, sbn)
    override fun onNotificationRemoved(sbn: StatusBarNotification) = Notifications.remove(sbn.key)
}

object Notifications {
    /** Sees every notification first (a front end reads the next turn from the maps app here); true: not for the list. */
    var tap: (StatusBarNotification) -> Boolean = { false }
    var gone: (String) -> Unit = {}
    /** Newest first. */
    val list = mutableStateListOf<Note>()
    /** The newest message or call that has not been shown as a banner yet. */
    var incoming by mutableStateOf<Note?>(null)
    var connected by mutableStateOf(false); private set
    private var service: GemListener? = null

    private val MESSAGING = setOf("com.whatsapp", "com.whatsapp.w4b", "org.telegram.messenger", "org.telegram.messenger.web", "com.google.android.apps.messaging",
        "com.android.mms", "com.samsung.android.messaging", "com.facebook.orca", "com.instagram.android", "com.Slack", "com.microsoft.teams")

    internal fun connected(s: GemListener) {
        service = s; connected = true
        list.clear()
        runCatching { s.activeNotifications?.sortedByDescending { it.postTime }?.forEach { post(s, it, banner = false) } }
    }
    internal fun disconnected() { service = null; connected = false }

    internal fun post(ctx: Context, sbn: StatusBarNotification, banner: Boolean = true) {
        if (sbn.packageName == ctx.packageName) return
        if (tap(sbn)) return
        val n = sbn.notification ?: return
        if (n.flags and Notification.FLAG_GROUP_SUMMARY != 0) return
        val ex = n.extras ?: Bundle()
        val title = ex.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE)?.toString()
            ?: ex.getCharSequence(Notification.EXTRA_TITLE)?.toString() ?: return
        val text = (lastMessage(ex) ?: ex.getCharSequence(Notification.EXTRA_BIG_TEXT) ?: ex.getCharSequence(Notification.EXTRA_TEXT))?.toString().orEmpty()
        val ongoing = n.flags and Notification.FLAG_ONGOING_EVENT != 0
        val kind = when {
            n.category == Notification.CATEGORY_CALL -> Note.Kind.CALL
            n.category == Notification.CATEGORY_MESSAGE || sbn.packageName in MESSAGING -> Note.Kind.MESSAGE
            else -> Note.Kind.OTHER
        }
        // Skip silent system and media noise; keep calls even when ongoing.
        if (kind == Note.Kind.OTHER && (ongoing || n.category in setOf(Notification.CATEGORY_TRANSPORT, Notification.CATEGORY_SERVICE, Notification.CATEGORY_PROGRESS, Notification.CATEGORY_SYSTEM))) return
        if (text.isBlank() && kind != Note.Kind.CALL) return
        val actions = n.actions?.toList().orEmpty()
        val reply = actions.firstOrNull { a -> a.remoteInputs?.any { it.allowFreeFormInput } == true }
        val app = runCatching { ctx.packageManager.getApplicationLabel(ctx.packageManager.getApplicationInfo(sbn.packageName, 0)).toString() }.getOrDefault(sbn.packageName)
        val note = Note(sbn.key, sbn.packageName, app, title, text, sbn.postTime, kind, reply, n.contentIntent, actions)
        val old = list.indexOfFirst { it.key == note.key }
        if (old >= 0) { if (list[old].text == note.text && list[old].kind == note.kind) return; list.removeAt(old) }
        list.add(0, note)
        while (list.size > 60) list.removeAt(list.lastIndex)
        if (banner && kind != Note.Kind.OTHER) incoming = note
    }

    private fun lastMessage(ex: Bundle): CharSequence? {
        val msgs = ex.getParcelableArray(Notification.EXTRA_MESSAGES) ?: return null
        val last = msgs.lastOrNull() as? Bundle ?: return null
        return last.getCharSequence("text")
    }

    internal fun remove(key: String) {
        gone(key)
        list.removeAll { it.key == key }
        if (incoming?.key == key) incoming = null
    }

    /** A sample message for demos (it has no reply button, so replies go by SMS or stay as a demo). */
    fun demo(from: String, text: String) {
        val n = Note("demo:" + System.nanoTime(), "demo", "WhatsApp", from, text, System.currentTimeMillis(), Note.Kind.MESSAGE, null, null, emptyList())
        list.add(0, n); incoming = n
    }

    fun dismiss(n: Note) { runCatching { service?.cancelNotification(n.key) }; remove(n.key) }
    fun clearAll() { list.filter { it.kind != Note.Kind.CALL }.forEach { dismiss(it) } }

    /** Replies through the app's own reply button (WhatsApp, Telegram, Messages all offer one). */
    fun reply(ctx: Context, n: Note, text: String): Boolean {
        val a = n.reply ?: return false
        return runCatching {
            val intent = Intent()
            val results = Bundle()
            a.remoteInputs.filter { it.allowFreeFormInput }.forEach { results.putCharSequence(it.resultKey, text) }
            RemoteInput.addResultsToIntent(a.remoteInputs, intent, results)
            a.actionIntent.send(ctx, 0, intent)
            true
        }.getOrDefault(false)
    }

    fun open(n: Note) = runCatching { n.open?.send() }.isSuccess

    /** Answers or declines a ringing call through the call notification's own buttons. */
    fun callAction(answer: Boolean): Boolean {
        val call = list.firstOrNull { it.kind == Note.Kind.CALL } ?: return false
        val words = if (answer) listOf("answer", "accept", "जवाब", "उठा") else listOf("decline", "reject", "hang up", "end", "dismiss", "अस्वीकार", "काट")
        val a = call.actions.firstOrNull { act -> words.any { act.title?.toString()?.lowercase()?.contains(it) == true } } ?: return false
        return runCatching { a.actionIntent.send(); true }.getOrDefault(false)
    }

    /** Messages from [who] (or from anyone), newest first. */
    fun messagesFrom(who: String? = null): List<Note> = list.filter { it.kind == Note.Kind.MESSAGE && (who == null || Contacts.similar(it.title, who)) }
}

data class Contact(val name: String, val number: String, val starred: Boolean = false)

/** The tablet's contacts (with permission), or a small demo list so the phone screens can be shown anywhere. */
object Contacts {
    /** Off in a front end that must never show or call an invented person. */
    var samples = true
    val demo get() = if (samples) sample else emptyList()
    private val sample = listOf(
        Contact("Aarav Sharma", "+91 98100 11223", true), Contact("Priya Mehta", "+91 98200 44556", true), Contact("Rahul Verma", "+91 99100 77889"),
        Contact("Mom", "+91 98110 22334", true), Contact("Office", "+91 11 4050 6070"), Contact("Service centre", "+91 1800 200 3000"),
        Contact("Neha Gupta", "+91 98730 55667"), Contact("Vikram Singh", "+91 98990 33445"),
    )

    fun allowed(ctx: Context) = ContextCompat.checkSelfPermission(ctx, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED

    fun load(ctx: Context): List<Contact> {
        if (!allowed(ctx)) return demo
        val cols = arrayOf(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME, ContactsContract.CommonDataKinds.Phone.NUMBER, ContactsContract.CommonDataKinds.Phone.STARRED)
        val out = LinkedHashMap<String, Contact>()
        runCatching {
            ctx.contentResolver.query(ContactsContract.CommonDataKinds.Phone.CONTENT_URI, cols, null, null, "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} COLLATE NOCASE")?.use { c ->
                while (c.moveToNext() && out.size < 800) {
                    val name = c.getString(0) ?: continue; val num = c.getString(1) ?: continue
                    out.putIfAbsent(name, Contact(name, num, c.getInt(2) == 1))
                }
            }
        }
        return out.values.toList().ifEmpty { demo }
    }

    private fun fold(s: String) = Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "").replace(Regex("[^\\p{L}\\p{N} ]"), " ").trim()

    fun similar(a: String, b: String): Boolean {
        val x = fold(a); val y = fold(b)
        if (x.isEmpty() || y.isEmpty()) return false
        return x == y || x.split(' ').any { it == y } || y.split(' ').any { it.length > 2 && it in x.split(' ') } || x.startsWith(y) || y.startsWith(x)
    }

    /** Best match for a spoken name ("call mom", "rahul ko call karo"). */
    fun find(list: List<Contact>, spoken: String): Contact? {
        val q = fold(spoken).replace(Regex("\\b(ko|se|ka|ki|call|karo|kar|do|please|to|the)\\b"), " ").trim().replace(Regex("\\s+"), " ")
        if (q.isEmpty()) return null
        list.firstOrNull { fold(it.name) == q }?.let { return it }
        list.firstOrNull { c -> fold(c.name).split(' ').any { it == q } }?.let { return it }
        list.firstOrNull { fold(it.name).startsWith(q) }?.let { return it }
        // Small spelling slips from speech recognition.
        return list.minByOrNull { c -> fold(c.name).split(' ').minOf { dist(it, q) } }?.takeIf { c -> fold(c.name).split(' ').minOf { dist(it, q) } <= maxOf(1, q.length / 4) }
    }

    private fun dist(a: String, b: String): Int {
        val d = Array(a.length + 1) { IntArray(b.length + 1) }
        for (i in 0..a.length) d[i][0] = i
        for (j in 0..b.length) d[0][j] = j
        for (i in 1..a.length) for (j in 1..b.length) d[i][j] = minOf(d[i - 1][j] + 1, d[i][j - 1] + 1, d[i - 1][j - 1] + if (a[i - 1] == b[j - 1]) 0 else 1)
        return d[a.length][b.length]
    }
}

data class Event(val title: String, val begin: Long, val end: Long, val location: String)

/** Upcoming calendar events from the tablet's calendars. */
object Agenda {
    fun allowed(ctx: Context) = ContextCompat.checkSelfPermission(ctx, Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED

    fun upcoming(ctx: Context, days: Int = 2, max: Int = 6): List<Event> {
        if (!allowed(ctx)) return emptyList()
        val now = System.currentTimeMillis()
        val uri = CalendarContract.Instances.CONTENT_URI.buildUpon().also {
            android.content.ContentUris.appendId(it, now - 30 * 60_000L); android.content.ContentUris.appendId(it, now + days * 86_400_000L)
        }.build()
        val cols = arrayOf(CalendarContract.Instances.TITLE, CalendarContract.Instances.BEGIN, CalendarContract.Instances.END, CalendarContract.Instances.EVENT_LOCATION, CalendarContract.Instances.ALL_DAY)
        return runCatching {
            ctx.contentResolver.query(uri, cols, null, null, "${CalendarContract.Instances.BEGIN} ASC")?.use { c ->
                buildList { while (c.moveToNext() && size < max) if (c.getInt(4) == 0 && c.getLong(2) > now) add(Event(c.getString(0) ?: "Event", c.getLong(1), c.getLong(2), c.getString(3).orEmpty())) }
            }.orEmpty()
        }.getOrDefault(emptyList())
    }
}

/** Calls, SMS and SOS. On a tablet without a SIM every action still works as a clearly labelled demo. */
class Phone(private val ctx: Context) {
    private fun granted(p: String) = ContextCompat.checkSelfPermission(ctx, p) == PackageManager.PERMISSION_GRANTED

    /** Places a real call when the tablet has a SIM and the permission; returns false to run the demo call. */
    fun call(number: String, caps: DeviceCaps): Boolean {
        if (!caps.canCall) return false
        val uri = Uri.parse("tel:" + number.filter { it.isDigit() || it == '+' })
        val i = if (granted(Manifest.permission.CALL_PHONE)) Intent(Intent.ACTION_CALL, uri) else Intent(Intent.ACTION_DIAL, uri)
        return runCatching { ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); true }.getOrDefault(false)
    }

    /** Sends an SMS directly when possible; otherwise false (the caller then uses a reply action or the demo). */
    fun sms(number: String, text: String, caps: DeviceCaps): Boolean {
        if (!caps.canCall || !granted(Manifest.permission.SEND_SMS)) return false
        return runCatching {
            val sm = if (android.os.Build.VERSION.SDK_INT >= 31) ctx.getSystemService(SmsManager::class.java) else @Suppress("DEPRECATION") SmsManager.getDefault()
            sm.sendMultipartTextMessage(number, null, sm.divideMessage(text), null, null); true
        }.getOrDefault(false)
    }

    /** Opens the emergency number in the dialer (Android lets only the user place emergency calls). */
    fun dialEmergency(number: String, caps: DeviceCaps): Boolean {
        if (!caps.telephony) return false
        return runCatching { ctx.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$number")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); true }.getOrDefault(false)
    }

    /** The last known position as a maps link, when location is allowed. */
    fun whereAmI(): String? {
        if (!granted(Manifest.permission.ACCESS_COARSE_LOCATION) && !granted(Manifest.permission.ACCESS_FINE_LOCATION)) return null
        val lm = ctx.getSystemService(LocationManager::class.java) ?: return null
        val loc = runCatching { lm.getProviders(true).mapNotNull { @Suppress("MissingPermission") lm.getLastKnownLocation(it) }.maxByOrNull { it.time } }.getOrNull() ?: return null
        return "https://maps.google.com/?q=%.5f,%.5f".format(java.util.Locale.US, loc.latitude, loc.longitude)
    }
}
