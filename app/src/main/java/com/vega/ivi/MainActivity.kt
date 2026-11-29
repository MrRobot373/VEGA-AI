package com.vega.ivi

import android.Manifest
import android.app.Application
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.vega.ivi.core.VegaController
import com.vega.ivi.ui.VegaRoot
import com.vega.ivi.ui.theme.VegaTheme

class VegaApp : Application() {
    val controller: VegaController by lazy { VegaController(this) }
}

/** Single activity. Can be set as the head unit's home app (HOME intent filter). */
class MainActivity : ComponentActivity() {
    private val vm get() = (application as VegaApp).controller

    private val permissions = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        if (result[Manifest.permission.RECORD_AUDIO] == true || has(Manifest.permission.RECORD_AUDIO)) { vm.micPermission = true; vm.startWakeLoop() }
    }

    private fun has(p: String) = checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        setContent {
            val user by vm.store.user.collectAsState()
            VegaTheme(user.theme) { VegaRoot(vm) }
        }
        vm.micPermission = has(Manifest.permission.RECORD_AUDIO)
        val wanted = buildList {
            add(Manifest.permission.RECORD_AUDIO); add(Manifest.permission.READ_CONTACTS); add(Manifest.permission.CALL_PHONE)
            add(Manifest.permission.ACCESS_FINE_LOCATION); add(Manifest.permission.ACCESS_COARSE_LOCATION)
            add(if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO else Manifest.permission.READ_EXTERNAL_STORAGE)
        }.filter { !has(it) }
        if (wanted.isNotEmpty()) permissions.launch(wanted.toTypedArray())
        handleTestIntent(intent)
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        handleTestIntent(intent)
    }

    /** Debug builds only: drive VEGA from adb (`--es vega_text "..."`, `--es vega_route climate`) for on-device tests. */
    private fun handleTestIntent(i: android.content.Intent?) {
        if (!BuildConfig.DEBUG || i == null) return
        i.getStringExtra("vega_text")?.let { vm.onUserText(it, viaVoice = false) }
        i.getStringExtra("vega_route")?.let { vm.request(route = it) }
        i.getStringExtra("vega_theme")?.let { t -> vm.store.updateUser { it.copy(theme = if (t == "light") com.vega.ivi.core.ThemeMode.LIGHT else com.vega.ivi.core.ThemeMode.DARK) } }
    }

    override fun onResume() {
        super.onResume()
        vm.micPermission = has(Manifest.permission.RECORD_AUDIO)
        if (vm.takeListenWhenVisible()) vm.listen() else vm.startWakeLoop()
    }

    /** Steering-wheel voice button (and learning it) while VEGA is on screen. */
    override fun dispatchKeyEvent(event: android.view.KeyEvent): Boolean =
        if (vm.onVoiceKey(event.keyCode, event.action, event.repeatCount) != com.vega.ivi.voice.VoiceKey.Action.PASS) true
        else super.dispatchKeyEvent(event)

    override fun onPause() {
        super.onPause()
        vm.stopVoice()
    }
}
