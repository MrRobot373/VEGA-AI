package com.gemai.ivi2

import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.compose.runtime.LaunchedEffect
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.gemai.ivi2.core.Ivi
import com.gemai.ivi2.core.KeepAlive
import com.gemai.ivi2.core.Setup
import com.gemai.ivi2.core.Tab
import com.gemai.ivi2.ui.Screen

class MainActivity : ComponentActivity() {
    private val ivi get() = Ivi.get(this)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        hideBars()
        ivi.m.onGrant = { ivi.asking = Setup.Need.BASICS }
        setContent {
            Screen(ivi)
            val ask = ivi.asking
            // "Screen at 50%": this screen follows; until someone sets it, the unit's own brightness stands.
            val level = if (ivi.m.pref("autoBrightness") == false) (ivi.m.pref("brightness") as? Number)?.toFloat() else null
            LaunchedEffect(level) { window.attributes = window.attributes.apply { screenBrightness = level?.let { (it / 100f).coerceIn(.05f, 1f) } ?: WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE } }
            LaunchedEffect(ask) { if (ask != null) { ivi.asking = null; ivi.setup.ask(this@MainActivity, ask) } }
        }
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() { if (ivi.typing != null) ivi.typing = null else if (ivi.wide) ivi.wide = false else ivi.open(Tab.CAR) }
        })
        // The first start goes straight to what Android has to allow.
        if (savedInstanceState == null && ivi.setup.missing().isNotEmpty() && !ivi.option("seenSetup", false)) { ivi.keep("seenSetup", true); ivi.tab = Tab.SETTINGS }
        take(intent)
    }

    override fun onNewIntent(intent: Intent) { super.onNewIntent(intent); setIntent(intent); take(intent) }

    /** "tel:" links and the unit's own dial button open the keypad; Home comes back to the car. */
    private fun take(i: Intent?) {
        i ?: return
        if (i.action == Intent.ACTION_DIAL || i.action == Intent.ACTION_VIEW && i.data?.scheme == "tel") { ivi.open(Tab.PHONE); ivi.phonePage = 2; ivi.dialled = i.data?.schemeSpecificPart.orEmpty().filter { it.isDigit() || it in "+*#" } }
        else if (i.hasCategory(Intent.CATEGORY_HOME)) { ivi.launchedAt = android.os.SystemClock.elapsedRealtime(); ivi.back() }
        // Android opens this screen when a CAN adapter is plugged in, and with that allows its use.
        else if (i.action == android.hardware.usb.UsbManager.ACTION_USB_DEVICE_ATTACHED) ivi.link.look(ask = true)
    }

    override fun onResume() {
        super.onResume()
        hideBars()
        ivi.panelOpen = false
        ivi.m.refreshCaps(); ivi.m.refreshDevice()
        KeepAlive.start(this)
        ivi.setup.resumed(this)
        ivi.resumed()
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        ivi.m.refreshCaps(); ivi.m.refreshDevice()
        KeepAlive.start(this)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) { super.onWindowFocusChanged(hasFocus); if (hasFocus) hideBars() }
    private fun hideBars() = WindowInsetsControllerCompat(window, window.decorView).run { hide(WindowInsetsCompat.Type.systemBars()); systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE }
}
