package com.gemai.ivi2.core

import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.Icon
import android.net.Uri
import android.service.notification.StatusBarNotification
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.gemai.demoui.platform.Integrations

/** The next turn, as the maps app reports it while it guides. */
data class Turn(val main: String, val road: String, val minutes: String, val distance: String, val arrival: String, val arrow: ImageBitmap?, val stop: PendingIntent?)

/**
 * Google Maps itself does the maps and the guidance. It opens under this app's rail and panel, and the panel shows
 * the next turn and arrival time read from its guidance notification.
 */
class Maps(private val ivi: Ivi) {
    private val ctx: Context get() = ivi.app
    var turn by mutableStateOf<Turn?>(null); private set
    private var turnKey: String? = null
    /** What the driver asked for, shown until guidance reports. */
    var goingTo by mutableStateOf<String?>(null); private set

    val installed: Boolean get() = Integrations.installed(ctx, PKG)

    var home: String get() = ivi.text("placeHome"); set(v) = ivi.keep("placeHome", v)
    var office: String get() = ivi.text("placeOffice"); set(v) = ivi.keep("placeOffice", v)

    private fun start(uri: String): Boolean {
        val u = Uri.parse(uri)
        return ivi.launch(Intent(Intent.ACTION_VIEW, u).setPackage(PKG)) || ivi.launch(Intent(Intent.ACTION_VIEW, u))
    }
    fun open(): Boolean = ctx.packageManager.getLaunchIntentForPackage(PKG)?.let { ivi.launch(it) } ?: start("geo:0,0")
    /** Starts turn-by-turn guidance at once. */
    fun go(place: String): Boolean = start("google.navigation:q=" + Uri.encode(place) + "&mode=d" + if (noTolls) "&avoid=t" else "").also { if (it) goingTo = place }
    /** Asked for: this route, or the next one, without toll roads. Forgotten when the route ends. */
    var noTolls = false; private set
    fun avoidTolls(): Boolean { if (!installed) return false; noTolls = true; return goingTo?.let(::go) ?: true }
    /** Maps with its traffic colours, around the car. */
    fun traffic(): Boolean = installed && start("https://www.google.com/maps/@?api=1&map_action=map&layer=traffic")
    val guiding: Boolean get() = turn != null || goingTo != null
    fun route(place: String): Boolean = start("https://www.google.com/maps/dir/?api=1&travelmode=driving&destination=" + Uri.encode(place))
    fun nearby(what: String): Boolean = start("geo:0,0?q=" + Uri.encode(what))
    /** Ends guidance through Maps' own button; false when it isn't guiding. */
    fun stop(): Boolean {
        val s = turn?.stop ?: return false
        goingTo = null; noTolls = false
        return runCatching { s.send(); true }.getOrDefault(false)
    }
    /** "18 min, 12 km, arriving 7:46" while guiding, else null. */
    /** Kilometres to go while guiding. */
    val km: Int? get() = turn?.distance?.let { d -> Regex("([\\d.,]+)\\s*(km|m|mi|कि|मी)", RegexOption.IGNORE_CASE).find(d)?.let { x -> val n = x.groupValues[1].let { if (Regex(",\\d{3}").containsMatchIn(it)) it.replace(",", "") else it.replace(',', '.') }.toFloatOrNull() ?: return@let null; Math.round(when (x.groupValues[2].lowercase()) { "m", "मी" -> n / 1000f; "mi" -> n * 1.609f; else -> n }) } }
    fun eta(): String? = turn?.let { t -> val left = listOf(t.minutes, t.arrival.takeIf { it.isNotBlank() }?.let { "at $it" }.orEmpty()).filter { it.isNotBlank() }
        if (left.isEmpty()) null else (goingTo ?: "your destination") + ", " + left.joinToString(", ") }

    /** Reads guidance; true when [sbn] was the maps app's own ongoing notification. */
    fun read(sbn: StatusBarNotification): Boolean {
        if (sbn.packageName != PKG) return false
        val n = sbn.notification ?: return false
        if (n.flags and Notification.FLAG_ONGOING_EVENT == 0 || n.flags and Notification.FLAG_GROUP_SUMMARY != 0) return false
        val ex = n.extras
        fun t(k: String) = ex.getCharSequence(k)?.toString()?.trim().orEmpty()
        val p = parse(t(Notification.EXTRA_TITLE), t(Notification.EXTRA_TEXT), t(Notification.EXTRA_SUB_TEXT), t(Notification.EXTRA_BIG_TEXT)) ?: return true
        val stop = n.actions?.let { a -> a.firstOrNull { x -> STOP.containsMatchIn(x.title?.toString().orEmpty()) } ?: a.lastOrNull() }?.actionIntent
        val icon = n.getLargeIcon() ?: ex.get(Notification.EXTRA_LARGE_ICON) as? Icon
        turnKey = sbn.key
        turn = p.copy(arrow = icon?.let(::bitmap) ?: turn?.arrow?.takeIf { p.main == turn?.main }, stop = stop)
        return true
    }
    fun gone(key: String) { if (key == turnKey) { turnKey = null; turn = null; goingTo = null; noTolls = false } }

    private fun bitmap(i: Icon): ImageBitmap? = runCatching {
        val d = i.loadDrawable(ctx) ?: return null
        val b = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888)
        d.setBounds(0, 0, 96, 96); d.draw(Canvas(b)); b.asImageBitmap()
    }.getOrNull()

    companion object {
        const val PKG = "com.google.android.apps.maps"
        private val STOP = Regex("exit|stop|end|close|बंद|समाप्त|बाहर", RegexOption.IGNORE_CASE)
        private val MIN = Regex("(?:\\d+\\s*(?:h|hr|hrs|hour|hours|घं\\S*)\\s*)?\\d+\\s*(?:min|mins|minutes|मि\\S*)|\\d+\\s*(?:h|hr|hours?)\\b", RegexOption.IGNORE_CASE)
        private val DIST = Regex("\\d+(?:[.,]\\d+)?\\s*(?:km|m|mi|ft|कि\\S*|मी\\S*)(?![a-z])", RegexOption.IGNORE_CASE)
        private val CLOCK = Regex("\\d{1,2}[:.]\\d{2}(?:\\s*[ap]\\.?m\\.?)?", RegexOption.IGNORE_CASE)

        /** Maps words its notification a little differently between versions; the parts are found by shape, not place. */
        fun parse(title: String, text: String, sub: String, big: String): Turn? {
            if (title.isBlank() && text.isBlank()) return null
            val tail = listOf(sub, text, big).firstOrNull { CLOCK.containsMatchIn(it) && (MIN.containsMatchIn(it) || DIST.containsMatchIn(it)) }.orEmpty()
            val arrival = CLOCK.find(tail)?.value.orEmpty()
            val minutes = MIN.find(tail)?.value.orEmpty()
            val distance = DIST.find(tail.replace(minutes, ""))?.value.orEmpty()
            // "250 m · Turn left" / "250 m - Dhole Patil Road": the distance to the turn leads
            val parts = title.split(Regex("\\s+[·•–-]\\s+")).map { it.trim() }.filter { it.isNotEmpty() }
            val main = parts.firstOrNull() ?: text
            val road = (parts.drop(1).joinToString(" ") + if (text != tail && text.isNotBlank()) " $text" else "").trim()
            return Turn(main, road, minutes, distance, arrival, null, null)
        }
    }
}
