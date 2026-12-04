package com.vega.drive

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.vega.drive.media.Synth
import com.vega.drive.three.Engine3D
import com.vega.drive.ui.Cockpit
import com.vega.drive.ui.DriveApp

class MainActivity : ComponentActivity() {
    private val cockpit = Cockpit()
    private var synth: Synth? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
        Engine3D.init(this)
        synth = Synth()
        setContent { DriveApp(cockpit, synth) }
    }

    override fun onStop() {
        super.onStop()
        cockpit.media.playing = false   // no music from a head unit app that is not on screen
    }

    override fun onDestroy() {
        synth?.release(); synth = null
        if (isFinishing) Engine3D.destroy()
        super.onDestroy()
    }
}
