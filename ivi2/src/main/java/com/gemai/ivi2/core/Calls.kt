package com.gemai.ivi2.core

import android.Manifest
import android.annotation.SuppressLint
import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.CallLog
import android.telecom.Call
import android.telecom.CallAudioState
import android.telecom.DisconnectCause
import android.telecom.InCallService
import android.telecom.PhoneAccountHandle
import android.telecom.TelecomManager
import android.telecom.VideoProfile
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import com.gemai.demoui.platform.Contacts
import com.gemai.demoui.platform.Note
import com.gemai.demoui.platform.Notifications

enum class CallPhase { RINGING, DIALLING, TALKING, HELD, CHOOSE_LINE, ENDED }

/** One call as the screens show it, wherever it comes from (the SIM, a paired phone, WhatsApp). */
data class LiveCall(
    val id: String,
    val name: String,
    val number: String,
    val phase: CallPhase,
    /** When it was answered (wall clock), for the timer. */
    val since: Long = 0,
    /** "WhatsApp" for a call that belongs to another app, "Phone" for one of the unit's own phone app. */
    val via: String? = null,
    val canHold: Boolean = false,
    val canMerge: Boolean = false,
    val canKeypad: Boolean = true,
    val canMute: Boolean = true,
    val lines: List<String> = emptyList(),
    /** Why it ended, when that is worth showing ("Busy"). */
    val ended: String = "",
)

data class PastCall(val name: String, val number: String, val time: Long, val kind: Kind, val seconds: Long) {
    enum class Kind { IN, OUT, MISSED }
}

/**
 * Android hands every call to this service while the app is the phone app (Telecom binds it by itself), so no other
 * call screen appears: ringing, dialling and talking are all shown by this app's own panels.
 */
class CallService : InCallService() {
    override fun onCallAdded(call: Call) = Calls.added(this, call)
    override fun onCallRemoved(call: Call) = Calls.removed(call)
    @Deprecated("Deprecated in Java") override fun onCallAudioStateChanged(audioState: CallAudioState) { Calls.audio = audioState }
    override fun onBringToForeground(showDialpad: Boolean) { Ivi.get(this).front(Tab.PHONE) }
    override fun onDestroy() { Calls.unbound(this); super.onDestroy() }
}

@SuppressLint("MissingPermission")
object Calls {
    private lateinit var ivi: Ivi
    private val ctx: Context get() = ivi.app
    private val telecom: TelecomManager get() = ctx.getSystemService(TelecomManager::class.java)

    /** Calls going on now, the one that needs attention first. */
    val live = mutableStateListOf<LiveCall>()
    var audio by mutableStateOf<CallAudioState?>(null)
    val recent = mutableStateListOf<PastCall>()
    var recentAllowed by mutableStateOf(false); private set

    private var service: CallService? = null
    private val real = LinkedHashMap<String, Call>()
    private val callbacks = HashMap<String, Call.Callback>()
    private val endedByUs = HashSet<String>()

    val main: LiveCall? get() = live.firstOrNull { it.phase == CallPhase.RINGING } ?: live.firstOrNull { it.phase != CallPhase.HELD } ?: live.firstOrNull()
    val ringing: LiveCall? get() = live.firstOrNull { it.phase == CallPhase.RINGING }
    val muted: Boolean get() = audio?.isMuted == true
    val onSpeaker: Boolean get() = audio?.route == CallAudioState.ROUTE_SPEAKER

    fun attach(i: Ivi) { ivi = i }

    private fun granted(p: String) = ContextCompat.checkSelfPermission(ctx, p) == PackageManager.PERMISSION_GRANTED
    /** Calls come to this app's screens. */
    fun isPhoneApp(): Boolean = runCatching { telecom.defaultDialerPackage == ctx.packageName }.getOrDefault(false)
    /** False on a unit without a phone function of its own: there is nothing to take over then. */
    val possible: Boolean get() = runCatching { ctx.getSystemService(RoleManager::class.java).isRoleAvailable(RoleManager.ROLE_DIALER) }.getOrDefault(false)
    fun roleRequest(context: Context): Intent? = runCatching {
        val rm = context.getSystemService(RoleManager::class.java)
        if (rm.isRoleAvailable(RoleManager.ROLE_DIALER) && !rm.isRoleHeld(RoleManager.ROLE_DIALER)) rm.createRequestRoleIntent(RoleManager.ROLE_DIALER) else null
    }.getOrNull()

    /** The lines this unit can call on: a SIM, or a phone paired through Android's own hands-free support. */
    private fun lines(): List<PhoneAccountHandle> = runCatching { if (granted(Manifest.permission.READ_PHONE_STATE)) telecom.callCapablePhoneAccounts.orEmpty() else emptyList() }.getOrDefault(emptyList())
    private fun lineName(h: PhoneAccountHandle) = runCatching { telecom.getPhoneAccount(h)?.label?.toString() }.getOrNull()?.takeIf { it.isNotBlank() } ?: "Phone"
    fun hasLine() = lines().isNotEmpty()
    fun lineNames() = lines().map(::lineName)

    // ------------------------------------------------------------------ placing, answering, ending

    /** Places a real call. False when this unit has no way to call; the caller then says so. */
    fun place(name: String, number: String): Boolean {
        val digits = number.filter { it.isDigit() || it in "+*#" }
        if (digits.isEmpty()) return false
        val uri = Uri.fromParts("tel", digits, null)
        val emergency = runCatching { ctx.getSystemService(android.telephony.TelephonyManager::class.java).isEmergencyNumber(digits) }.getOrDefault(false)
        // The driver showed Gem the paired phone: calls go out from it, not from a SIM that may be there for data only.
        val paired = UnitPhone.dials && (ivi.option("callPaired", true) || !hasLine())
        if (paired && !(emergency && (hasLine() || isPhoneApp())) && UnitPhone.dial(name, number)) return true
        wanted = digits to name
        if (isPhoneApp() || hasLine() && granted(Manifest.permission.CALL_PHONE)) {
            if (hasLine() || emergency) return runCatching { telecom.placeCall(uri, Bundle()); true }.getOrDefault(false)
        }
        // Many head units keep their Bluetooth phone in an app of their own that takes the ordinary "call" request.
        val other = ctx.packageManager.queryIntentActivities(Intent(Intent.ACTION_CALL, uri), 0).firstOrNull { val p = it.activityInfo.packageName; p != ctx.packageName && p != "com.android.server.telecom" }
        if (other != null && granted(Manifest.permission.CALL_PHONE))
            return runCatching { ctx.startActivity(Intent(Intent.ACTION_CALL, uri).setPackage(other.activityInfo.packageName).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)); true }.getOrDefault(false)
        return false
    }
    /** The name the driver asked for, until Telecom reports the call. */
    private var wanted: Pair<String, String>? = null

    fun answer(id: String? = null): Boolean {
        val c = (if (id == null) ringing else live.firstOrNull { it.id == id }) ?: return false
        if (c.id.startsWith("u:")) return UnitPhone.answer()
        real[c.id]?.let { runCatching { it.answer(VideoProfile.STATE_AUDIO_ONLY) }; return true }
        return Notifications.callAction(answer = true).also { if (it) ivi.back() }
    }

    fun end(id: String? = null): Boolean {
        val c = (if (id == null) main else live.firstOrNull { it.id == id }) ?: return false
        if (c.id.startsWith("u:")) return UnitPhone.end()
        endedByUs += c.id
        val call = real[c.id] ?: return Notifications.callAction(answer = false)
        runCatching { if (c.phase == CallPhase.RINGING) call.reject(false, null) else call.disconnect() }
        return true
    }
    /** Declines with a text message to the caller. */
    fun decline(id: String, text: String) { endedByUs += id; real[id]?.let { runCatching { it.reject(true, text) } } ?: end(id) }

    fun mute(on: Boolean) { if (main?.id?.startsWith("u:") == true) { UnitPhone.mute(); return }; runCatching { service?.setMuted(on) } }
    /** The next place the sound can go: the car's speaker, a paired headset or phone. */
    @Suppress("DEPRECATION") fun nextRoute() {
        val a = audio ?: return
        val order = listOf(CallAudioState.ROUTE_SPEAKER, CallAudioState.ROUTE_BLUETOOTH, CallAudioState.ROUTE_WIRED_HEADSET, CallAudioState.ROUTE_EARPIECE).filter { a.supportedRouteMask and it != 0 }
        if (order.size > 1) runCatching { service?.setAudioRoute(order[(order.indexOf(a.route) + 1) % order.size]) }
    }
    val routeName: String get() = when (audio?.route) { CallAudioState.ROUTE_BLUETOOTH -> "Bluetooth"; CallAudioState.ROUTE_WIRED_HEADSET -> "Headset"; CallAudioState.ROUTE_EARPIECE -> "Phone"; else -> "Speaker" }
    fun hold(id: String) { real[id]?.let { c -> runCatching { if (stateOf(c) == Call.STATE_HOLDING) c.unhold() else c.hold() } } }
    fun merge(id: String) { real[id]?.let { c -> runCatching { c.conferenceableCalls.firstOrNull()?.let(c::conference) ?: c.mergeConference() } } }
    fun swap() { real.values.firstOrNull { stateOf(it) == Call.STATE_HOLDING }?.let { runCatching { it.unhold() } } }
    fun key(id: String, digit: Char) { real[id]?.let { c -> runCatching { c.playDtmfTone(digit); ivi.later(160) { runCatching { c.stopDtmfTone() } } } } }
    fun chooseLine(id: String, index: Int) { real[id]?.let { c -> lines().getOrNull(index)?.let { runCatching { c.phoneAccountSelected(it, false) } } } }
    fun silence() { runCatching { if (isPhoneApp()) telecom.silenceRinger() } }

    // ------------------------------------------------------------------ what Telecom reports

    private fun stateOf(c: Call): Int = if (Build.VERSION.SDK_INT >= 31) c.details.state else @Suppress("DEPRECATION") c.state
    private fun idOf(c: Call) = real.entries.firstOrNull { it.value === c }?.key

    internal fun added(s: CallService, c: Call) {
        service = s; ivi = Ivi.get(s)
        val id = "t" + System.nanoTime()
        real[id] = c
        val cb = object : Call.Callback() {
            override fun onStateChanged(call: Call, state: Int) = update(id)
            override fun onDetailsChanged(call: Call, details: Call.Details) = update(id)
            override fun onConferenceableCallsChanged(call: Call, conferenceableCalls: MutableList<Call>) = update(id)
        }
        callbacks[id] = cb
        c.registerCallback(cb)
        update(id)
        main?.let { if (it.id == id && it.phase != CallPhase.RINGING) ivi.callStarted() }
    }

    internal fun removed(c: Call) {
        val id = idOf(c) ?: return
        callbacks.remove(id)?.let { runCatching { c.unregisterCallback(it) } }
        real.remove(id)
        val i = live.indexOfFirst { it.id == id }
        if (i >= 0) {
            val was = live[i]
            val why = c.details?.disconnectCause
            val text = when {
                id in endedByUs -> ""
                why?.code == DisconnectCause.BUSY -> "Busy"
                why?.code == DisconnectCause.ERROR -> why.label?.toString()?.takeIf { it.isNotBlank() } ?: "The call didn't go through"
                why?.code == DisconnectCause.REJECTED -> "Declined"
                else -> ""
            }
            // The end stays on the screen for a moment, so a call never just vanishes.
            live[i] = was.copy(phase = CallPhase.ENDED, ended = text)
            ivi.later(if (text.isEmpty()) 1200 else 3000) { live.removeAll { it.id == id }; endedByUs -= id; if (live.isEmpty()) ivi.callsOver(); loadRecent() }
        }
    }

    internal fun unbound(s: CallService) { if (service === s) { service = null; audio = null } }

    private fun update(id: String) {
        val c = real[id] ?: return
        val d = c.details ?: return
        val number = d.handle?.schemeSpecificPart.orEmpty()
        val self = Build.VERSION.SDK_INT >= 28 && d.hasProperty(Call.Details.PROPERTY_SELF_MANAGED)
        val pkg = d.accountHandle?.componentName?.packageName
        val via = if (self && pkg != null) appName(pkg) else null
        val given = d.callerDisplayName?.takeIf { it.isNotBlank() } ?: if (Build.VERSION.SDK_INT >= 30) d.contactDisplayName?.takeIf { it.isNotBlank() } else null
        val asked = wanted?.takeIf { d.callDirection == Call.Details.DIRECTION_OUTGOING && same(it.first, number) && it.second != it.first }?.second
        val name = asked ?: byNumber(number) ?: given ?: number.ifBlank { via?.let { "$it call" } ?: "Private number" }
        val st = stateOf(c)
        val phase = when (st) {
            Call.STATE_RINGING, Call.STATE_SIMULATED_RINGING -> CallPhase.RINGING
            Call.STATE_ACTIVE -> CallPhase.TALKING
            Call.STATE_HOLDING -> CallPhase.HELD
            Call.STATE_SELECT_PHONE_ACCOUNT -> CallPhase.CHOOSE_LINE
            Call.STATE_DISCONNECTED, Call.STATE_DISCONNECTING -> CallPhase.ENDED
            else -> CallPhase.DIALLING
        }
        if (phase == CallPhase.CHOOSE_LINE && lines().size == 1) { chooseLine(id, 0); return }
        val lc = LiveCall(id, name, number, phase, since = d.connectTimeMillis, via = via,
            canHold = d.can(Call.Details.CAPABILITY_HOLD), canMerge = d.can(Call.Details.CAPABILITY_MERGE_CONFERENCE) || c.conferenceableCalls.isNotEmpty(), canKeypad = !self,
            lines = if (phase == CallPhase.CHOOSE_LINE) lines().map(::lineName) else emptyList())
        val i = live.indexOfFirst { it.id == id }
        val before = live.getOrNull(i)
        if (i >= 0) live[i] = lc else live.add(0, lc)
        if (via != null) live.removeAll { it.id.startsWith("n:") }        // the same call seen through its notification
        if (phase == CallPhase.RINGING && before?.phase != CallPhase.RINGING) ivi.ringing(lc)
        if (phase == CallPhase.TALKING && before?.phase != CallPhase.TALKING) { ivi.callStarted(); if (before?.phase == CallPhase.RINGING || before?.phase == CallPhase.DIALLING) preferSpeaker() }
    }

    /** A car has no earpiece: talk through its speakers unless a headset or phone is connected. */
    @Suppress("DEPRECATION") private fun preferSpeaker() {
        val a = audio ?: return
        if (a.route == CallAudioState.ROUTE_EARPIECE && a.supportedRouteMask and CallAudioState.ROUTE_SPEAKER != 0) runCatching { service?.setAudioRoute(CallAudioState.ROUTE_SPEAKER) }
    }

    // ------------------------------------------------------------------ calls of other apps, through their notification

    /** WhatsApp and others that keep their call to themselves still show it as a notification with buttons. */
    fun fromNotification(n: Note) {
        if (n.kind != Note.Kind.CALL || n.pkg == "com.android.server.telecom" || real.isNotEmpty() || live.any { it.id.startsWith("u:") } || UnitPhone.takes && n.pkg in UnitPhone.learnt?.all.orEmpty()) return
        val titles = n.actions.mapNotNull { it.title?.toString()?.lowercase() }
        val rings = titles.any { t -> ANSWER.any { it in t } }
        val id = "n:" + n.key
        val i = live.indexOfFirst { it.id == id }
        val before = live.getOrNull(i)
        val lc = LiveCall(id, n.title, "", if (rings) CallPhase.RINGING else CallPhase.TALKING, since = if (rings) 0 else before?.since?.takeIf { it > 0 } ?: System.currentTimeMillis(), via = n.app, canKeypad = false)
        if (i >= 0) live[i] = lc else live.add(0, lc)
        if (rings && before == null) ivi.ringing(lc) else if (!rings && before?.phase != CallPhase.TALKING) ivi.callStarted()
    }
    fun notificationGone(key: String) { if (live.removeAll { it.id == "n:$key" } && live.isEmpty()) ivi.callsOver() }
    private val ANSWER = listOf("answer", "accept", "जवाब", "उठा", "स्वीकार")

    // ------------------------------------------------------------------ calls of the unit's own phone app

    internal val busyWithReal get() = real.isNotEmpty()
    internal fun fromUnit(c: LiveCall) {
        val i = live.indexOfFirst { it.id == c.id }; val before = live.getOrNull(i)
        if (before == c) return
        if (i >= 0) live[i] = c else live.add(0, c)
        live.removeAll { it.id.startsWith("n:") }
        if (c.phase == CallPhase.RINGING && before == null) ivi.ringing(c)
        if (c.phase != CallPhase.RINGING && (before == null || before.phase == CallPhase.RINGING)) ivi.callStarted()
    }
    internal fun unitOver(id: String, why: String) {
        val i = live.indexOfFirst { it.id == id }; if (i < 0) return
        live[i] = live[i].copy(phase = CallPhase.ENDED, ended = why)
        ivi.later(if (why.isEmpty()) 1200 else 3000) { live.removeAll { it.id == id }; if (live.isEmpty()) ivi.callsOver(); loadRecent() }
    }

    // ------------------------------------------------------------------ names and history

    private fun same(a: String, b: String): Boolean { val x = a.filter(Char::isDigit); val y = b.filter(Char::isDigit); return x.isNotEmpty() && y.isNotEmpty() && (x == y || x.length >= 7 && y.length >= 7 && x.takeLast(9) == y.takeLast(9)) }
    internal fun byNumber(number: String): String? = number.takeIf { it.isNotBlank() }?.let { n -> ivi.m.contacts.firstOrNull { same(it.number, n) }?.name }
    private fun appName(pkg: String) = runCatching { ctx.packageManager.let { it.getApplicationLabel(it.getApplicationInfo(pkg, 0)).toString() } }.getOrDefault(pkg.substringAfterLast('.'))

    /** The unit's own call history (reloaded after each call). */
    fun loadRecent() {
        recentAllowed = granted(Manifest.permission.READ_CALL_LOG)
        if (!recentAllowed) return
        ivi.io {
            val out = ArrayList<PastCall>()
            runCatching {
                ctx.contentResolver.query(CallLog.Calls.CONTENT_URI, arrayOf(CallLog.Calls.CACHED_NAME, CallLog.Calls.NUMBER, CallLog.Calls.DATE, CallLog.Calls.TYPE, CallLog.Calls.DURATION), null, null, "${CallLog.Calls.DATE} DESC")?.use { c ->
                    while (c.moveToNext() && out.size < 60) {
                        val number = c.getString(1).orEmpty()
                        val kind = when (c.getInt(3)) { CallLog.Calls.OUTGOING_TYPE -> PastCall.Kind.OUT; CallLog.Calls.INCOMING_TYPE, CallLog.Calls.ANSWERED_EXTERNALLY_TYPE -> PastCall.Kind.IN; else -> PastCall.Kind.MISSED }
                        out += PastCall(byNumber(number) ?: c.getString(0)?.takeIf { it.isNotBlank() } ?: number.ifBlank { "Private number" }, number, c.getLong(2), kind, c.getLong(4))
                    }
                }
            }
            ivi.ui { recent.clear(); recent.addAll(out) }
        }
    }
}
