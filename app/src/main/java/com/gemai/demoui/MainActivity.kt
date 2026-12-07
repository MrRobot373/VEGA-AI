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
import androidx.lifecycle.viewmodel.compose.viewModel
import com.gemai.demoui.model.Cockpit
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {
    private val model: Cockpit by lazy { ViewModelProvider(this)[Cockpit::class.java] }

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
            DisposableEffect(Unit) { m.onGrant = ::grant; m.voice.start(); onDispose { m.voice.stop() } }
            LaunchedEffect(Unit) { while (true) { m.system.tick(); delay(15_000) } }
            Surface(modifier = Modifier.fillMaxSize(), color = Color.Black) {
                com.gemai.demoui.ui.CockpitScreen(m, onGrant = ::grant)
            }
        }
    }

    /** The Home button: back to the cockpit, closing any open panel. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.hasCategory(Intent.CATEGORY_HOME)) model.goHome()
    }

    override fun onResume() {
        super.onResume()
        model.refreshCaps()
    }

    private fun grant(what: String) {
        when (what) {
            "home" -> model.apps.openHomeSettings()
            "overlay" -> startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
            "notif" -> startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
            "mic" -> ActivityCompat.requestPermissions(this, if (android.os.Build.VERSION.SDK_INT >= 33) arrayOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.POST_NOTIFICATIONS) else arrayOf(Manifest.permission.RECORD_AUDIO), 1)
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        model.refreshCaps()
    }
}
