package com.gemai.ivi2.core

import android.content.Context
import android.graphics.PixelFormat
import android.graphics.Point
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.gemai.ivi2.ui.Banner
import com.gemai.ivi2.ui.C
import com.gemai.ivi2.ui.Icon
import com.gemai.ivi2.ui.LocalOver
import com.gemai.ivi2.ui.Panel
import com.gemai.ivi2.ui.Rail
import com.gemai.ivi2.ui.Words
import com.gemai.ivi2.ui.banner
import com.gemai.ivi2.ui.tap
import com.gemai.ivi2.ui.wordsOf
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * The rail, the panel, Gem's words and the small video, drawn over Google Maps and every other app, so whatever app is
 * in front it still looks and works like part of this car. Each piece is its own small window; touches anywhere else
 * go to the app underneath.
 */
class Frame(private val ivi: Ivi) {
    private val ctx: Context = ivi.app
    private val wm = ctx.getSystemService(WindowManager::class.java)
    private val open = HashMap<Piece, View>()

    private enum class Piece { RAIL, HANDLE, PANEL, WORDS, VIDEO }

    fun watch(scope: CoroutineScope) {
        scope.launch(Dispatchers.Main) {
            snapshotFlow { wanted() }.collect { want ->
                (open.keys - want.keys).toList().forEach(::close)
                want.forEach { (p, place) -> val v = open[p]; if (v == null) show(p, place) else if (v.tag != place) { v.tag = place; runCatching { wm.updateViewLayout(v, params(place)) } } }
            }
        }
    }

    private data class Spot(val x: Int, val y: Int, val w: Int, val h: Int, val left: Boolean = false)

    private fun wanted(): Map<Piece, Spot> {
        ivi.setup.checked
        if (ivi.visible || ivi.setup.busy || !Settings.canDrawOverlays(ctx)) return emptyMap()
        val call = Calls.ringing != null || ivi.m.sosAt != null
        if (!ivi.option("rail", true) && !call) return emptyMap()
        return buildMap {
            if (ivi.railHidden && !call) put(Piece.HANDLE, Spot(0, 300, 40, 120)) else put(Piece.RAIL, Spot(0, 0, 104, 720))
            val panel = ivi.panelOpen || call
            if (panel) put(Piece.PANEL, Spot(104, 84, 348, 552))
            if (wordsOf(ivi) != null || banner(ivi) != null) put(Piece.WORDS, Spot(24, 18, 0, 0, left = true))     // only as wide as the words: the app gets every other touch
            if (ivi.tube.onScreen && ivi.tube.playing) put(Piece.VIDEO, Spot(if (panel) 472 else 120, 496, 356, 200))
        }
    }

    /** The unit's height is 720 design pixels here too, so the pieces sit exactly where they do on the full screen. */
    private fun scale(): Float { val p = Point(); @Suppress("DEPRECATION") wm.defaultDisplay.getRealSize(p); return min(maxOf(p.x, p.y) / 1280f, min(p.x, p.y) / 720f) }

    private fun params(s: Spot): WindowManager.LayoutParams {
        val k = scale(); fun px(v: Int) = (v * k).roundToInt()
        return WindowManager.LayoutParams(if (s.w == 0) WindowManager.LayoutParams.WRAP_CONTENT else px(s.w), if (s.h == 0) WindowManager.LayoutParams.WRAP_CONTENT else px(s.h), WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
            PixelFormat.TRANSLUCENT).apply {
            gravity = Gravity.TOP or if (s.left) Gravity.START else Gravity.END
            x = px(s.x); y = px(s.y); title = "Gem IVI"; layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
    }

    private fun show(p: Piece, s: Spot) {
        val owner = Owner()
        val v = ComposeView(ctx).apply {
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
            setViewTreeLifecycleOwner(owner); setViewTreeSavedStateRegistryOwner(owner)
            tag = s
            setContent { CompositionLocalProvider(LocalDensity provides Density(scale(), 1f), LocalOver provides true) { Content(p) } }
        }
        if (runCatching { wm.addView(v, params(s)) }.isSuccess) open[p] = v
    }

    private fun close(p: Piece) { open.remove(p)?.let { runCatching { wm.removeView(it) } } }

    @Composable
    private fun Content(p: Piece) = when (p) {
        Piece.RAIL -> Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(listOf(Color(0x000B0C0D), Color(0xF00B0C0D), C.ink), endX = 90f))) {
            Rail(ivi, over = true)
            // Tucks the rail away when the app underneath needs its edge.
            Box(Modifier.align(Alignment.CenterStart).size(20.dp, 72.dp).tap("Hide the rail") { ivi.touched(); ivi.panelOpen = false; ivi.railHidden = true }, Alignment.Center) { Icon("chevron-right", C.t3, 18.dp) }
        }
        Piece.HANDLE -> Box(Modifier.fillMaxSize().clip(RoundedCornerShape(topStart = 20.dp, bottomStart = 20.dp)).background(Color(0xF016181A)).tap("Show the rail") { ivi.railHidden = false }, Alignment.Center) { Icon("chevron-left", C.t, 22.dp) }
        Piece.PANEL -> Panel(ivi)
        Piece.WORDS -> {
            val w = wordsOf(ivi)
            if (w != null) Box(Modifier.widthIn(max = 780.dp).clip(RoundedCornerShape(22.dp)).background(Color(0xF016181A)).padding(20.dp, 13.dp)) { Words(ivi, w) } else banner(ivi)?.let { Banner(ivi, it) } ?: Unit
        }
        Piece.VIDEO -> Box(Modifier.fillMaxSize().clip(RoundedCornerShape(16.dp))) {
            AndroidView({ ivi.tube.detached() }, Modifier.fillMaxSize())
            Box(Modifier.fillMaxSize().tap("Show the video") { ivi.front(Tab.MEDIA) })
        }
    }

    /** What a Compose view expects around it when it lives in a window without an activity. */
    private class Owner : LifecycleOwner, SavedStateRegistryOwner {
        private val reg = LifecycleRegistry(this)
        private val saved = SavedStateRegistryController.create(this)
        override val lifecycle: Lifecycle get() = reg
        override val savedStateRegistry get() = saved.savedStateRegistry
        init { saved.performRestore(null); reg.currentState = Lifecycle.State.RESUMED }
    }
}
