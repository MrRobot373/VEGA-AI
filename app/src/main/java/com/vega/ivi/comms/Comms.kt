package com.vega.ivi.comms

import android.Manifest
import android.app.Notification
import android.content.ComponentName
import android.content.Context
import com.vega.ivi.core.MessagingApp
import android.content.pm.PackageManager
import android.provider.ContactsContract
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.vega.ivi.voice.nlu.Text
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class Contact(val name: String, val number: String, val demo: Boolean = false)

/** Device contacts (with permission) plus clearly labelled fictional demo contacts. */
class ContactBook(private val context: Context) {
    companion object {
        /** Contact-data types the apps register for voice calls (ContactsContract.Data.MIMETYPE). */
        val CALL_MIME = mapOf(
            MessagingApp.WHATSAPP to "vnd.android.cursor.item/vnd.com.whatsapp.voip.call",
            MessagingApp.TELEGRAM to "vnd.android.cursor.item/vnd.org.telegram.messenger.android.call",
        )
    }
    private val demoContacts = listOf(
        Contact("Yash", "+91 90000 00001", true), Contact("Rahul", "+91 90000 00002", true),
        Contact("Rahul Sharma", "+91 90000 00003", true), Contact("Priya", "+91 90000 00004", true),
        Contact("Mom", "+91 90000 00005", true), Contact("Office", "+91 90000 00006", true),
    )

    fun hasPermission() = context.checkSelfPermission(Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED

    fun all(includeDemo: Boolean): List<Contact> {
        val device = if (hasPermission()) deviceContacts() else emptyList()
        return (device + if (includeDemo) demoContacts else emptyList()).distinctBy { it.name.lowercase() + it.number.filter(Char::isDigit) }
    }

    private fun deviceContacts(): List<Contact> = runCatching {
        val out = ArrayList<Contact>()
        context.contentResolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            arrayOf(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME, ContactsContract.CommonDataKinds.Phone.NUMBER),
            null, null, ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME + " ASC",
        )?.use { c -> while (c.moveToNext()) out += Contact(c.getString(0) ?: "", c.getString(1) ?: "") }
        out.filter { it.name.isNotBlank() && it.number.isNotBlank() }
    }.getOrDefault(emptyList())

    /**
     * The contact-data row WhatsApp / Telegram add for voice calls (opening it starts the call in that app). Matched by
     * name, then by the last 10 digits of the number. Null when that app isn't set up for this contact on the device.
     */
    fun callRow(c: Contact, app: MessagingApp): Long? = runCatching {
        if (!hasPermission()) return null
        val mime = CALL_MIME[app] ?: return null
        val digits = c.number.filter(Char::isDigit).takeLast(10)
        var byNumber: Long? = null
        context.contentResolver.query(
            ContactsContract.Data.CONTENT_URI,
            arrayOf(ContactsContract.Data._ID, ContactsContract.Data.DISPLAY_NAME, ContactsContract.Data.DATA1),
            "${ContactsContract.Data.MIMETYPE}=?", arrayOf(mime), null,
        )?.use { cur ->
            while (cur.moveToNext()) {
                if (cur.getString(1).equals(c.name, ignoreCase = true)) return cur.getLong(0)
                if (byNumber == null && digits.length >= 7 && cur.getString(2).orEmpty().filter(Char::isDigit).endsWith(digits)) byNumber = cur.getLong(0)
            }
        }
        byNumber
    }.getOrNull()

    /** Contacts whose name (or first name) sounds like [spoken], best first. Works across scripts (यश ≈ Yash). */
    fun match(spoken: String, includeDemo: Boolean): List<Contact> {
        val list = all(includeDemo)
        val scored = list.map { c ->
            val first = c.name.substringBefore(' ')
            c to maxOf(Text.nameSimilarity(spoken, c.name), Text.nameSimilarity(spoken, first) - 0.02)
        }.filter { it.second >= 0.72 }.sortedByDescending { it.second }
        if (scored.isEmpty()) return emptyList()
        val top = scored.first().second
        // exact full-name match wins outright; otherwise keep everything close to the best (for disambiguation)
        scored.firstOrNull { Text.phoneticKey(it.first.name) == Text.phoneticKey(spoken) }?.let { exact ->
            val sameFirst = scored.filter { it.first.name != exact.first.name && Text.phoneticKey(it.first.name.substringBefore(' ')) == Text.phoneticKey(spoken) }
            return if (sameFirst.isEmpty()) listOf(exact.first) else (listOf(exact) + sameFirst).map { it.first }
        }
        return scored.filter { it.second >= top - 0.05 }.map { it.first }
    }
}

/** A message/notification VEGA may read aloud. */
data class VegaNotification(
    val key: String, val app: String, val appLabel: String, val sender: String, val text: String,
    val time: Long, val demo: Boolean = false, val read: Boolean = false,
)

object NotificationHub {
    private val _items = MutableStateFlow<List<VegaNotification>>(emptyList())
    val items: StateFlow<List<VegaNotification>> = _items.asStateFlow()
    private val _incoming = MutableStateFlow<VegaNotification?>(null)
    /** Last arrival, for the banner/announcement. */
    val incoming: StateFlow<VegaNotification?> = _incoming.asStateFlow()

    fun post(n: VegaNotification, announce: Boolean = true) {
        _items.update { (listOf(n) + it.filter { o -> o.key != n.key }).take(50) }
        if (announce) _incoming.value = n
    }
    fun remove(key: String) = _items.update { it.filter { n -> n.key != key } }
    fun markRead(keys: Collection<String>) = _items.update { it.map { n -> if (n.key in keys) n.copy(read = true) else n } }
    fun clear() = _items.update { emptyList() }
    fun unread() = _items.value.filter { !it.read }

    fun isListenerEnabled(context: Context): Boolean {
        val flat = Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners") ?: return false
        val me = ComponentName(context, VegaNotificationListener::class.java).flattenToString()
        return flat.split(':').any { it == me }
    }
}

/**
 * Reads notifications from messaging apps after the user grants Notification access in Android settings.
 * Nothing is uploaded or stored on disk; items live in memory for read-aloud and the Messages app.
 */
class VegaNotificationListener : NotificationListenerService() {
    private val messaging = setOf(
        "com.whatsapp", "com.whatsapp.w4b", "org.telegram.messenger", "org.telegram.messenger.web",
        "com.google.android.apps.messaging", "com.android.mms", "com.samsung.android.messaging", "com.android.messaging",
        "com.google.android.gm", "com.instagram.android", "com.facebook.orca", "com.android.dialer", "com.google.android.dialer",
    )

    override fun onListenerConnected() {
        runCatching { activeNotifications?.forEach { handle(it, announce = false) } }
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) = handle(sbn, announce = true)

    override fun onNotificationRemoved(sbn: StatusBarNotification) { NotificationHub.remove(sbn.key) }

    private fun handle(sbn: StatusBarNotification, announce: Boolean) {
        if (sbn.packageName == packageName) return
        val n = sbn.notification ?: return
        if (n.flags and Notification.FLAG_GROUP_SUMMARY != 0) return
        if (sbn.packageName !in messaging && n.category != Notification.CATEGORY_MESSAGE) return
        val extras = n.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_CONVERSATION_TITLE)?.toString()
            ?: extras.getCharSequence(Notification.EXTRA_TITLE)?.toString() ?: return
        val text = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()
            ?: extras.getCharSequence(Notification.EXTRA_TEXT)?.toString() ?: return
        val label = runCatching { packageManager.getApplicationLabel(packageManager.getApplicationInfo(sbn.packageName, 0)).toString() }.getOrDefault(sbn.packageName)
        val item = VegaNotification(sbn.key, sbn.packageName, label, title, text, sbn.postTime)
        NotificationHub.post(item, announce)
    }
}
