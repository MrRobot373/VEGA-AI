package com.vega.webshell

import android.annotation.SuppressLint
import android.app.Activity
import android.graphics.Color
import android.os.Bundle
import android.view.View
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.WindowManager
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import android.util.TypedValue
import android.webkit.ConsoleMessage
import android.webkit.WebChromeClient
import android.widget.FrameLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.webkit.WebViewAssetLoader
import androidx.webkit.WebViewCompat

/**
 * Shows a web car-UI prototype full-screen on an Android head unit, offline. The built web app ships in
 * assets/web/ (see build_web_ui.sh) and is served from an app-local https origin, so its ES modules, 3D models
 * (fetch) and localStorage behave exactly as in a browser. Links to other sites stay blocked.
 */
class MainActivity : Activity() {
    private lateinit var root: FrameLayout
    private var web: WebView? = null
    private val errors = ArrayDeque<String>()
    private var overlay: View? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        root = FrameLayout(this).apply { setBackgroundColor(Color.BLACK) }
        setContentView(root)
        hideSystemBars()
        load()
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun load() {
        val loader = WebViewAssetLoader.Builder().addPathHandler("/web/", WebViewAssetLoader.AssetsPathHandler(this)).build()
        val w = WebView(this).apply {
            setBackgroundColor(Color.BLACK)
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true          // the prototype saves seats and settings in localStorage
            settings.mediaPlaybackRequiresUserGesture = false
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            isVerticalScrollBarEnabled = false; isHorizontalScrollBarEnabled = false
            overScrollMode = View.OVER_SCROLL_NEVER
            webChromeClient = object : WebChromeClient() {
                override fun onConsoleMessage(m: ConsoleMessage): Boolean {
                    if (m.messageLevel() == ConsoleMessage.MessageLevel.ERROR) {
                        errors.addLast("${m.message()} (${m.sourceId().substringAfterLast('/')}:${m.lineNumber()})")
                        while (errors.size > 8) errors.removeFirst()
                    }
                    return false
                }
            }
            webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView, url: String) { view.postDelayed({ checkStarted(view) }, START_TIMEOUT_MS) }
                override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? =
                    loader.shouldInterceptRequest(request.url)
                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) =
                    !request.url.toString().startsWith(ORIGIN) // no navigation away from the dashboard
                override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
                    // a GPU/renderer crash must not kill the app: rebuild the WebView and reload
                    root.removeView(view); view.destroy(); web = null; errors.clear()
                    root.post { load() }
                    return true
                }
            }
        }
        root.addView(w, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        w.loadUrl("$ORIGIN/web/index.html")
        web = w
    }

    /** If the UI drew nothing, say why on screen instead of showing a black display. */
    private fun checkStarted(view: WebView) {
        if (view !== web) return
        val probe = "(function(){var r=document.getElementById('root');var gl=false;" +
            "try{gl=!!document.createElement('canvas').getContext('webgl2')}catch(e){}" +
            "return (r?r.childElementCount:-1)+'|'+gl})()"
        view.evaluateJavascript(probe) { res ->
            val parts = res.trim('"').split('|')
            val children = parts.getOrNull(0)?.toIntOrNull() ?: -1
            if (children > 0) return@evaluateJavascript
            val pkg = WebViewCompat.getCurrentWebViewPackage(this)
            val text = buildString {
                append("The car UI did not start on this head unit.\n\n")
                append("Android System WebView: ${pkg?.packageName ?: "unknown"} ${pkg?.versionName ?: ""}\n")
                append("Android ${android.os.Build.VERSION.RELEASE} (API ${android.os.Build.VERSION.SDK_INT}), ${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}\n")
                append("WebGL 2 (needed for the 3D car): ${if (parts.getOrNull(1) == "true") "yes" else "NO"}\n\n")
                append("This UI needs WebView/Chrome 85 or newer. Fix: Play Store -> update \"Android System WebView\" (and Chrome), then reopen.\n\n")
                append(if (errors.isEmpty()) "No script errors were reported." else "Errors:\n" + errors.joinToString("\n"))
            }
            showOverlay(text)
        }
    }

    private fun showOverlay(text: String) {
        overlay?.let { root.removeView(it) }
        val tv = TextView(this).apply {
            setTextColor(Color.WHITE); setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f); setPadding(48, 40, 48, 40)
            setTextIsSelectable(true); this.text = text
        }
        val sv = ScrollView(this).apply { setBackgroundColor(Color.argb(235, 20, 20, 24)); addView(tv) }
        root.addView(sv, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        overlay = sv
    }

    private fun hideSystemBars() {
        window.setDecorFitsSystemWindowsCompat()
        if (android.os.Build.VERSION.SDK_INT >= 30) {
            window.insetsController?.let {
                it.hide(WindowInsets.Type.systemBars())
                it.systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            }
        } else {
            @Suppress("DEPRECATION")
            window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or View.SYSTEM_UI_FLAG_FULLSCREEN or
                View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or View.SYSTEM_UI_FLAG_LAYOUT_STABLE
        }
    }

    private fun android.view.Window.setDecorFitsSystemWindowsCompat() {
        if (android.os.Build.VERSION.SDK_INT >= 30) setDecorFitsSystemWindows(false)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) { super.onWindowFocusChanged(hasFocus); if (hasFocus) hideSystemBars() }
    override fun onResume() { super.onResume(); web?.onResume() }
    override fun onPause() { web?.onPause(); super.onPause() }
    override fun onDestroy() { web?.destroy(); web = null; super.onDestroy() }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() { /* a dashboard has no "back": ignore, like the head unit's own home screen */ }

    private companion object {
        const val ORIGIN = "https://appassets.androidplatform.net"
        const val START_TIMEOUT_MS = 8_000L
    }
}
