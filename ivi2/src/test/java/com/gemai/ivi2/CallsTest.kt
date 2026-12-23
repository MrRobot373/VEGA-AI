package com.gemai.ivi2

import android.app.Application
import android.content.ComponentName
import android.content.Context
import android.net.Uri
import android.telecom.Call
import android.telecom.DisconnectCause
import android.telecom.PhoneAccount
import android.telecom.PhoneAccountHandle
import android.telecom.TelecomManager
import androidx.test.core.app.ApplicationProvider
import com.gemai.demoui.platform.Contact
import com.gemai.ivi2.core.CallPhase
import com.gemai.ivi2.core.CallService
import com.gemai.ivi2.core.Calls
import com.gemai.ivi2.core.Ivi
import com.gemai.ivi2.core.Tab
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import org.robolectric.util.ReflectionHelpers
import java.lang.reflect.Proxy

/** Calls as Android's phone system hands them over: the app gets the same objects here as on a unit with a SIM. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w1280dp-h720dp-land-mdpi")
class CallsTest {
    private val app: Application get() = ApplicationProvider.getApplicationContext()
    private lateinit var ivi: Ivi
    private lateinit var service: CallService
    /** What the app asked the phone system to do ("answerCall", "disconnectCall", …). */
    private val asked = mutableListOf<String>()
    private val line = PhoneAccountHandle(ComponentName("sim", "sim"), "1")

    @Before fun fresh() {
        Ivi.forget(); Calls.live.clear(); asked.clear()
        ivi = Ivi.get(app); ivi.visible = true
        ReflectionHelpers.callInstanceMethod<Any>(ivi.m, "setContacts", ReflectionHelpers.ClassParameter.from(List::class.java, listOf(Contact("Mummy", "+91 98000 00001", true), Contact("Priya Mehta", "+91 98000 00002"))))
        service = Robolectric.setupService(CallService::class.java)
    }

    private fun phoneApp() {
        val t = shadowOf(app.getSystemService(Context.TELECOM_SERVICE) as TelecomManager)
        t.setDefaultDialerPackage(app.packageName)
        shadowOf(app).grantPermissions(android.Manifest.permission.READ_PHONE_STATE, android.Manifest.permission.CALL_PHONE)
        app.getSystemService(TelecomManager::class.java).registerPhoneAccount(PhoneAccount.builder(line, "SIM").setCapabilities(PhoneAccount.CAPABILITY_CALL_PROVIDER).build())
        ReflectionHelpers.callInstanceMethod<Any>(app.getSystemService(TelecomManager::class.java), "enablePhoneAccount", ReflectionHelpers.ClassParameter.from(PhoneAccountHandle::class.java, line), ReflectionHelpers.ClassParameter.from(Boolean::class.javaPrimitiveType, true))
    }

    // Android builds these objects itself; a test has to go through their hidden constructors.
    private fun details(number: String, state: Int, incoming: Boolean, connected: Long = 0, cause: DisconnectCause? = null): Call.Details {
        val c = Call.Details::class.java.declaredConstructors.maxByOrNull { it.parameterCount }!!
        c.isAccessible = true
        val d = c.newInstance(*c.parameterTypes.map { t -> when (t) { Int::class.javaPrimitiveType -> 0; Long::class.javaPrimitiveType -> 0L; Boolean::class.javaPrimitiveType -> false; else -> null } }.toTypedArray()) as Call.Details
        fun set(f: String, v: Any?) = ReflectionHelpers.setField(d, f, v)
        set("mState", state); set("mHandle", Uri.fromParts("tel", number, null)); set("mAccountHandle", line); set("mConnectTimeMillis", connected); set("mCallDirection", if (incoming) Call.Details.DIRECTION_INCOMING else Call.Details.DIRECTION_OUTGOING)
        set("mCallCapabilities", Call.Details.CAPABILITY_HOLD or Call.Details.CAPABILITY_MUTE); if (cause != null) set("mDisconnectCause", cause)
        return d
    }
    private fun call(number: String, state: Int, incoming: Boolean = true): Call {
        val api = Class.forName("com.android.internal.telecom.IInCallAdapter")
        val proxy = Proxy.newProxyInstance(api.classLoader, arrayOf(api)) { _, m, _ -> asked += m.name; null }
        val adapter = Class.forName("android.telecom.InCallAdapter").getDeclaredConstructor(api).apply { isAccessible = true }.newInstance(proxy)
        val c = Call::class.java.declaredConstructors.filter { it.parameterCount > 2 }.minByOrNull { it.parameterCount }!!.apply { isAccessible = true }
        val real = c.newInstance(*c.parameterTypes.map { t -> when { t == String::class.java -> "1"; t.name.endsWith("InCallAdapter") -> adapter; t == Int::class.javaPrimitiveType -> 34; else -> null } }.toTypedArray()) as Call
        change(real, details(number, state, incoming), state)
        return real
    }
    private fun change(c: Call, d: Call.Details, state: Int) { ReflectionHelpers.setField(c, "mDetails", d); ReflectionHelpers.setField(c, "mState", state) }
    /** The phone system reports a new state to whoever registered with the call. */
    private fun report(c: Call, d: Call.Details, state: Int) {
        change(c, d, state)
        ReflectionHelpers.getField<List<Any>>(c, "mCallbackRecords").toList().forEach { r -> (ReflectionHelpers.callInstanceMethod<Any>(r, "getCallback") as Call.Callback).onStateChanged(c, state) }
    }

    @Test fun `a real call goes out by name`() {
        assertFalse("nothing to call with yet", ivi.call("Mummy", "+91 98000 00001"))
        phoneApp()
        assertTrue(ivi.call("Mummy", "+91 98000 00001"))
        assertEquals("tel:+919800000001", Uri.decode(shadowOf(app.getSystemService(TelecomManager::class.java)).lastOutgoingCall.address.toString()))
        assertEquals(Tab.PHONE, ivi.tab)
        service.onCallAdded(call("+919800000001", Call.STATE_DIALING, incoming = false))
        assertEquals("Mummy" to CallPhase.DIALLING, Calls.main!!.let { it.name to it.phase })
    }

    @Test fun `an incoming call takes the panel, is answered, and leaves everything as it was`() {
        ivi.open(Tab.CLIMATE)
        val c = call("9800000001", Call.STATE_RINGING)
        service.onCallAdded(c)
        assertEquals("the contact's name for the number", "Mummy", Calls.ringing!!.name)
        assertEquals("the climate screen waits underneath", Tab.CLIMATE, ivi.tab)
        assertTrue(ivi.answer()); assertEquals(listOf("answerCall"), asked)

        val since = System.currentTimeMillis()
        report(c, details("9800000001", Call.STATE_ACTIVE, true, since), Call.STATE_ACTIVE)
        assertNull(Calls.ringing); assertEquals(CallPhase.TALKING, Calls.main!!.phase); assertEquals(since, Calls.main!!.since); assertEquals(Tab.PHONE, ivi.tab)

        assertTrue(ivi.hangUp()); assertEquals("disconnectCall", asked.last())
        change(c, details("9800000001", Call.STATE_DISCONNECTED, true, since, DisconnectCause(DisconnectCause.LOCAL)), Call.STATE_DISCONNECTED)
        service.onCallRemoved(c)
        assertEquals(CallPhase.ENDED, Calls.main!!.phase)
        ShadowLooper.idleMainLooper(4, java.util.concurrent.TimeUnit.SECONDS)
        assertTrue(Calls.live.isEmpty()); assertEquals("back to where the driver was", Tab.CLIMATE, ivi.tab)
    }

    @Test fun `declining does not answer`() {
        service.onCallAdded(call("9999999999", Call.STATE_RINGING))
        assertEquals("a stranger is a number", "9999999999", Calls.ringing!!.name)
        assertEquals("ivi.reject", ivi.intercept("nahi")!!.intent); assertEquals(listOf("rejectCall"), asked)
    }

    @Test fun `a second caller comes first while the other waits`() {
        val a = call("9800000001", Call.STATE_ACTIVE); service.onCallAdded(a)
        service.onCallAdded(call("9800000002", Call.STATE_RINGING))
        assertEquals("Priya Mehta", Calls.main!!.name); assertEquals(2, Calls.live.size)
    }

    @Test fun `busy is said`() {
        val c = call("9800000002", Call.STATE_DIALING, incoming = false); service.onCallAdded(c)
        change(c, details("9800000002", Call.STATE_DISCONNECTED, false, cause = DisconnectCause(DisconnectCause.BUSY)), Call.STATE_DISCONNECTED)
        service.onCallRemoved(c)
        assertEquals("Busy", Calls.main!!.ended)
    }
}
