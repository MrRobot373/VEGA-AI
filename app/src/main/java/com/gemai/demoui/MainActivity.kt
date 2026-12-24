package com.gemai.demoui

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.core.app.ActivityCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.gemai.demoui.model.Cockpit
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {
    private val model: Cockpit by lazy { ViewModelProvider(this)[Cockpit::class.java] }
    /** Gem's small bar over other apps (back to Gem, play/pause, mic). */
    private val dock by lazy {
        com.gemai.demoui.platform.OverlayDock(applicationContext, MainActivity::class.java).apply {
            onPlayPause = { model.playPause() }
            isPlaying = { model.track.playing }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        controller.hide(WindowInsetsCompat.Type.systemBars())
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        setContent {
            val m: Cockpit = viewModel()
            DisposableEffect(Unit) { m.system.start(); onDispose { m.system.stop() } }
            LaunchedEffect(Unit) { m.link.start(m.viewModelScope) }
            DisposableEffect(Unit) { m.onGrant = ::grant; m.voice.start(); onDispose { m.voice.stop() } }
            LaunchedEffect(Unit) { while (true) { m.system.tick(); delay(15_000) } }
            // Auto brightness leaves the screen to the head unit; a level set here (by hand or by voice) is really applied.
            val level = if (m.flag("autoBrightness")) null else (m.pref("brightness") as? Number)?.toFloat()
            LaunchedEffect(level) {
                window.attributes = window.attributes.apply { screenBrightness = level?.let { (it / 100f).coerceIn(.05f, 1f) } ?: android.view.WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE }
            }
            Surface(modifier = Modifier.fillMaxSize(), color = Color.Black) {
                com.gemai.demoui.ui.CockpitScreen(m, onGrant = ::grant)
            }
        }
    }

    /** The Home button: back to the cockpit, closing any open panel. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.hasCategory(Intent.CATEGORY_HOME)) model.goHome()
        if (intent.getBooleanExtra(com.gemai.demoui.platform.OverlayDock.EXTRA_LISTEN, false)) model.voice.tap()
        // Android opens this screen when a CAN adapter is plugged in, and with that allows its use.
        if (intent.action == android.hardware.usb.UsbManager.ACTION_USB_DEVICE_ATTACHED) model.link.look(ask = true)
    }

    override fun onStart() { super.onStart(); dock.hide() }

    /** Leaving Gem for another app: show the dock over it (when allowed). */
    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations && !isFinishing) dock.show()
    }

    override fun onPause() { super.onPause(); model.link.inFront = false }

    override fun onDestroy() { dock.hide(); super.onDestroy() }

    override fun onResume() {
        super.onResume()
        model.link.inFront = true
        model.refreshCaps()
        model.refreshDevice()
    }

    private fun grant(what: String) {
        when (what) {
            "home" -> model.apps.openHomeSettings()
            "overlay" -> startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
            "notif" -> startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
            "phone" -> ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.READ_CONTACTS, Manifest.permission.CALL_PHONE, Manifest.permission.SEND_SMS,
                Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION), 2)
            "media" -> ActivityCompat.requestPermissions(this, arrayOf(model.localMusic.permission, Manifest.permission.READ_CALENDAR), 3)
            "mic" -> ActivityCompat.requestPermissions(this, if (android.os.Build.VERSION.SDK_INT >= 33) arrayOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.POST_NOTIFICATIONS) else arrayOf(Manifest.permission.RECORD_AUDIO), 1)
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        model.refreshCaps()
        model.refreshDevice()
    }
}
