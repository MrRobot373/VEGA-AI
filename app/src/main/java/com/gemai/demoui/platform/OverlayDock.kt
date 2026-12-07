package com.gemai.demoui.platform

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.abs

/**
 * A small Gem bar that floats over other apps (Maps, Spotify, WhatsApp, …): back to Gem, play/pause, and the mic.
 * It can be dragged up and down the screen edge. Needs the "display over other apps" permission.
 */
class OverlayDock(private val ctx: Context, private val target: Class<*>) {
    private val wm = ctx.getSystemService(WindowManager::class.java)
    private var view: View? = null
    private var playLabel: TextView? = null
    var onPlayPause: (() -> Unit)? = null
    var isPlaying: () -> Boolean = { false }

    fun show() {
        if (view != null || !Settings.canDrawOverlays(ctx)) return
        val dp = { v: Float -> TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, ctx.resources.displayMetrics).toInt() }
        val bar = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(6f), dp(10f), dp(6f), dp(10f))
            background = GradientDrawable().apply { cornerRadius = dp(28f).toFloat(); setColor(Color.argb(235, 24, 26, 30)); setStroke(dp(1f), Color.argb(40, 255, 255, 255)) }
            elevation = dp(8f).toFloat()
        }
        fun button(label: String, size: Float, action: () -> Unit) = TextView(ctx).apply {
            text = label; setTextColor(Color.WHITE); textSize = size; gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(dp(52f), dp(52f)).apply { topMargin = dp(2f); bottomMargin = dp(2f) }
            background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(Color.argb(28, 255, 255, 255)) }
            setOnClickListener { action() }
        }
        bar.addView(button("G", 22f) { open() })
        playLabel = button(if (isPlaying()) "❚❚" else "▶", 16f) { onPlayPause?.invoke(); bar.postDelayed({ refresh() }, 300) }
        bar.addView(playLabel)
        bar.addView(button("🎤", 18f) { open(listen = true) })

        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT, WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        ).apply { gravity = Gravity.START or Gravity.CENTER_VERTICAL; x = dp(8f); y = 0 }

        // Drag along the edge; a short touch still clicks the buttons.
        var startY = 0f; var startLp = 0; var dragging = false
        val drag = View.OnTouchListener { v, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> { startY = e.rawY; startLp = lp.y; dragging = false }
                MotionEvent.ACTION_MOVE -> { val dy = e.rawY - startY; if (abs(dy) > dp(8f)) dragging = true; if (dragging) { lp.y = startLp + dy.toInt(); runCatching { wm.updateViewLayout(bar, lp) } } }
                MotionEvent.ACTION_UP -> if (!dragging) v.performClick()
            }
            true
        }
        for (i in 0 until bar.childCount) bar.getChildAt(i).setOnTouchListener(drag)
        runCatching { wm.addView(bar, lp); view = bar }
    }

    fun refresh() { playLabel?.text = if (isPlaying()) "❚❚" else "▶" }

    fun hide() { view?.let { runCatching { wm.removeView(it) } }; view = null; playLabel = null }

    private fun open(listen: Boolean = false) {
        val i = Intent(ctx, target).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
        if (listen) i.putExtra(EXTRA_LISTEN, true)
        ctx.startActivity(i)
    }

    companion object { const val EXTRA_LISTEN = "gem.listen" }
}
