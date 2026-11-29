package com.vega.ivi.voice

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.AccessibilityServiceInfo
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent
import com.vega.ivi.MainActivity
import com.vega.ivi.VegaApp

/**
 * The steering-wheel voice button (idea from the kangrio/Assistant reference). Head units send different key codes for
 * it, so VEGA can *learn* the key: the next button pressed is remembered. Until then the standard voice-assist keys work.
 * The press is swallowed so the head unit's own assistant does not start as well; VEGA listens on release.
 */
object VoiceKey {
    enum class Action { PASS, CONSUME, TRIGGER, LEARNED }

    /** What head units commonly send for the voice button, used until a key is learned. */
    val DEFAULT_KEYS = setOf(KeyEvent.KEYCODE_VOICE_ASSIST, KeyEvent.KEYCODE_ASSIST, KeyEvent.KEYCODE_SEARCH)

    /** Keys VEGA must never take over, even if pressed while learning. */
    private val NEVER = setOf(
        KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_HOME, KeyEvent.KEYCODE_POWER, KeyEvent.KEYCODE_APP_SWITCH, KeyEvent.KEYCODE_MENU,
        KeyEvent.KEYCODE_VOLUME_UP, KeyEvent.KEYCODE_VOLUME_DOWN, KeyEvent.KEYCODE_VOLUME_MUTE, KeyEvent.KEYCODE_ENTER,
        KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN, KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT,
        KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_TAB, KeyEvent.KEYCODE_ESCAPE,
    )

    /** [learned]: the remembered key code (0 = none). [learning]: the next pressed key becomes the voice key. */
    fun decide(keyCode: Int, action: Int, repeat: Int, learned: Int, learning: Boolean): Action {
        if (keyCode in NEVER || keyCode == KeyEvent.KEYCODE_UNKNOWN) return Action.PASS
        if (learning) return if (action == KeyEvent.ACTION_DOWN && repeat == 0) Action.LEARNED else Action.CONSUME
        val match = if (learned > 0) keyCode == learned else keyCode in DEFAULT_KEYS
        if (!match) return Action.PASS
        return if (action == KeyEvent.ACTION_UP) Action.TRIGGER else Action.CONSUME
    }

    fun name(code: Int): String = if (code <= 0) "Standard voice key" else KeyEvent.keyCodeToString(code).removePrefix("KEYCODE_").replace('_', ' ').lowercase().replaceFirstChar { it.uppercase() }

    /** Whether the user switched on "VEGA steering-wheel button" in Android's accessibility settings. */
    fun serviceEnabled(ctx: Context): Boolean {
        val me = ComponentName(ctx, VoiceKeyService::class.java).flattenToString()
        val on = Settings.Secure.getString(ctx.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES).orEmpty()
        return on.split(':').any { it.equals(me, ignoreCase = true) }
    }
}

/**
 * Catches the voice key while another app (Maps, Spotify) is in front. Requires the user to enable it once in Android's
 * accessibility settings; it only filters key events and reads no screen content.
 */
class VoiceKeyService : AccessibilityService() {
    override fun onServiceConnected() {
        serviceInfo = serviceInfo.apply { flags = flags or AccessibilityServiceInfo.FLAG_REQUEST_FILTER_KEY_EVENTS }
    }

    override fun onKeyEvent(event: KeyEvent): Boolean {
        val vm = (application as VegaApp).controller
        return when (vm.onVoiceKey(event.keyCode, event.action, event.repeatCount, fromBackground = true)) {
            VoiceKey.Action.PASS -> false
            VoiceKey.Action.TRIGGER -> {
                // bring VEGA forward; it starts listening once visible (microphone use needs a foreground app)
                startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT))
                true
            }
            else -> true
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit
    override fun onInterrupt() = Unit
}
