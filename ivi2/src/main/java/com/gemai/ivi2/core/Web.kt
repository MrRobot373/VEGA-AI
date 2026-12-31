package com.gemai.ivi2.core

import android.annotation.SuppressLint
import android.content.MutableContextWrapper
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.GeolocationPermissions
import android.webkit.PermissionRequest
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** A web browser on this screen. Pages get nothing of the car or the unit: no files, no place, no microphone, no doors to this app. */
class Web(private val ivi: Ivi) {
    var title by mutableStateOf(""); private set
    var address by mutableStateOf(""); private set
    var loading by mutableIntStateOf(100); private set
    var problem by mutableStateOf(false); private set
    var canBack by mutableStateOf(false); private set
    var canForward by mutableStateOf(false); private set
    var open by mutableStateOf(false); private set
    var made by mutableIntStateOf(0); private set
    var asked = ""; private set
    private val holder = MutableContextWrapper(ivi.app)
    private var view: WebView? = null
    val page: WebView get() = view ?: make().also { view = it }

    companion object {
        /** An address when it looks like one, otherwise a search for the words. */
        fun target(t: String): String { val s = t.trim(); return when {
            s.startsWith("https://", true) -> s
            s.startsWith("http://", true) -> "https://" + s.substring(7)
            ' ' !in s && Regex("^[\\w-]+(?:\\.[\\w-]+)+(?:[/?#].*)?$").matches(s) -> "https://$s"
            else -> "https://www.google.com/search?q=" + Uri.encode(s) } }
        fun host(a: String): String = runCatching { Uri.parse(a).host.orEmpty().removePrefix("www.") }.getOrDefault("")
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun make() = WebView(holder).apply {
        layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        settings.apply { javaScriptEnabled = true; domStorageEnabled = true; allowFileAccess = false; allowContentAccess = false; setGeolocationEnabled(false); mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW; javaScriptCanOpenWindowsAutomatically = false; setSupportMultipleWindows(false)
            useWideViewPort = true; loadWithOverviewMode = true; builtInZoomControls = true; displayZoomControls = false; safeBrowsingEnabled = true }
        CookieManager.getInstance().setAcceptThirdPartyCookies(this, false)
        setBackgroundColor(Color.WHITE)
        webViewClient = object : WebViewClient() {
            // Only the web: no page may start another app or call a number.
            override fun shouldOverrideUrlLoading(v: WebView, r: WebResourceRequest): Boolean { val u = r.url; if (u.scheme == "https") return false; if (u.scheme == "http" && r.isForMainFrame) { v.loadUrl(target(u.toString())) }; return true }
            override fun onPageStarted(v: WebView, u: String, f: Bitmap?) { problem = false; address = u; look(v) }
            override fun onPageFinished(v: WebView, u: String) { loading = 100; look(v) }
            override fun doUpdateVisitedHistory(v: WebView, u: String, again: Boolean) { address = u; look(v) }
            override fun onReceivedError(v: WebView, r: WebResourceRequest, e: WebResourceError) { if (r.isForMainFrame) { problem = true; loading = 100 } }
            override fun onRenderProcessGone(v: WebView, d: RenderProcessGoneDetail): Boolean { if (view === v) view = null; (v.parent as? ViewGroup)?.removeView(v); v.destroy(); made++; problem = true; loading = 100; return true }
        }
        webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(v: WebView, p: Int) { loading = p }
            override fun onReceivedTitle(v: WebView, t: String?) { this@Web.title = t.orEmpty() }
            override fun onPermissionRequest(r: PermissionRequest) = r.deny()
            override fun onGeolocationPermissionsShowPrompt(o: String?, c: GeolocationPermissions.Callback?) { c?.invoke(o, false, false) }
        }
    }
    private fun look(v: WebView) { canBack = v.canGoBack(); canForward = v.canGoForward() }

    /** Whether this unit has Android's web part at all. */
    val available get() = ivi.tube.available
    fun go(t: String): Boolean { if (!available) return false; asked = t.trim(); address = target(t); this.title = ""; problem = false; loading = 5; open = true; if (ivi.tab != Tab.WEB || !ivi.visible) ivi.front(Tab.WEB); page.loadUrl(address); return true }
    fun again() { problem = false; loading = 5; if (view == null) page.loadUrl(address) else page.reload() }
    fun back(): Boolean = (view?.canGoBack() == true).also { if (it) page.goBack() }
    fun forward(): Boolean = (view?.canGoForward() == true).also { if (it) page.goForward() }
    fun scroll(down: Boolean) { view?.let { if (down) it.pageDown(false) else it.pageUp(false) } }
    fun detached(): WebView = page.also { (it.parent as? ViewGroup)?.removeView(it) }
    /** The page is gone, and with it what it could remember in this window. */
    fun close() { open = false; title = ""; address = ""; asked = ""; canBack = false; canForward = false; view?.let { (it.parent as? ViewGroup)?.removeView(it); it.stopLoading(); it.destroy() }; view = null; made++ }
    fun forget() { close(); runCatching { CookieManager.getInstance().removeAllCookies(null); WebStorage.getInstance().deleteAllData(); WebView(ivi.app).run { clearCache(true); destroy() } } }
}
