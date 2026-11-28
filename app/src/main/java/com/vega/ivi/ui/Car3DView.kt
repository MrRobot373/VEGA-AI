package com.vega.ivi.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.util.Log
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.webkit.WebViewAssetLoader
import com.vega.ivi.ui.theme.V
import com.vega.ivi.vehicle.VehicleProfile
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import java.io.File

/**
 * Bounded 3D renderers: bundled three.js pages served from an app-local origin. Only typed JSON snapshots go in
 * (no user text is ever evaluated); pages report events (ready, hotspot taps) back through VegaBridge.
 */
object ModelSource {
    const val ORIGIN = "https://appassets.androidplatform.net"
    fun importedFile(ctx: Context) = File(ctx.filesDir, "models/vehicle.glb")
    fun bundledExists(ctx: Context) = runCatching { ctx.assets.open("models/vehicle.glb").close(); true }.getOrDefault(false)

    /** JSON spec for window.vega.loadModel; url null selects the original placeholder model. */
    fun spec(ctx: Context, p: VehicleProfile): String {
        val bindings = runCatching { ctx.assets.open("renderer/bindings/reference-suv.json").bufferedReader().use { it.readText() } }.getOrDefault("{}")
        val customBindings = File(ctx.filesDir, "models/bindings.json").takeIf { it.exists() }?.readText()
        return when {
            p.model == "imported" && importedFile(ctx).exists() -> """{"url":"$ORIGIN/model/vehicle.glb","bindings":${customBindings ?: bindings}}"""
            p.model != "placeholder" && bundledExists(ctx) -> """{"url":"$ORIGIN/assets/models/vehicle.glb","bindings":$bindings}"""
            else -> """{"url":null}"""
        }
    }
}

/** Generic host for one bundled scene page (index.html = vehicle, seat.html, cabin.html). */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun WebScene(page: String, state: String, modifier: Modifier = Modifier, focus: String? = null, model: String? = null,
             onMessage: (String) -> Unit = {}) {
    if (LocalStaticRender.current) {
        SceneDebug.last[page] = state; model?.let { SceneDebug.model[page] = it }
        Box(modifier.testTag("scene:$page"))
        return
    }
    // A WebView renderer can die (GPU driver fault, low memory). Unhandled, Chromium aborts the whole app, so each
    // crash recreates the view; after MAX_RENDER_CRASHES the scene gives way to a static placeholder.
    var crashes by remember { mutableIntStateOf(0) }
    if (crashes >= MAX_RENDER_CRASHES) {
        Box(modifier, contentAlignment = Alignment.Center) { Text("3D view unavailable", color = V.c.text3, fontSize = 14.sp) }
        return
    }
    key(crashes) { SceneView(page, state, modifier, focus, model, onMessage) { crashes++ } }
}

private const val MAX_RENDER_CRASHES = 3

@SuppressLint("SetJavaScriptEnabled")
@Composable
private fun SceneView(page: String, state: String, modifier: Modifier, focus: String?, model: String?,
                      onMessage: (String) -> Unit, onRendererGone: () -> Unit) {
    var web by remember { mutableStateOf<WebView?>(null) }
    var ready by remember { mutableStateOf(false) }
    val handler by rememberUpdatedState(onMessage)
    val gone by rememberUpdatedState(onRendererGone)
    AndroidView(modifier = modifier, factory = { ctx ->
        val loader = WebViewAssetLoader.Builder()
            .addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(ctx))
            .addPathHandler("/model/", WebViewAssetLoader.InternalStoragePathHandler(ctx, File(ctx.filesDir, "models").apply { mkdirs() }))
            .build()
        WebView(ctx).apply {
            setBackgroundColor(Color.TRANSPARENT)
            settings.javaScriptEnabled = true
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            isVerticalScrollBarEnabled = false; isHorizontalScrollBarEnabled = false
            overScrollMode = WebView.OVER_SCROLL_NEVER
            addJavascriptInterface(object {
                @JavascriptInterface fun post(json: String) { post { if (json.contains("\"ready\"")) ready = true; handler(json) } }
            }, "VegaBridge")
            webViewClient = object : WebViewClient() {
                override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? = loader.shouldInterceptRequest(request.url)
                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) = !request.url.toString().startsWith(ModelSource.ORIGIN)
                override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
                    Log.w("VegaScene", "renderer for $page gone (crash=${detail.didCrash()}); recreating")
                    ready = false
                    if (web === view) web = null
                    (view.parent as? ViewGroup)?.removeView(view)
                    view.destroy()
                    gone()
                    return true
                }
            }
            loadUrl("${ModelSource.ORIGIN}/assets/renderer/$page")
            web = this
        }
    })
    LaunchedEffect(ready, model) { if (ready && model != null) web?.evaluateJavascript("window.vega && window.vega.loadModel($model)", null) }
    LaunchedEffect(ready, state) { if (ready) web?.evaluateJavascript("window.vega && window.vega.apply($state)", null) }
    LaunchedEffect(ready, focus) { if (ready && focus != null) web?.evaluateJavascript("window.vega && window.vega.focus(${JsonPrimitive(focus)})", null) }
    DisposableEffect(Unit) { onDispose { web?.destroy(); web = null } }
}

/** Last state handed to each scene in static (test) mode, so previews can render the same pages. */
object SceneDebug { val last = HashMap<String, String>(); val model = HashMap<String, String>() }

fun Map<String, Any?>.toJson(): String = el(this).toString()

@Suppress("UNCHECKED_CAST")
private fun el(v: Any?): JsonElement = when (v) {
    null -> JsonNull
    is Boolean -> JsonPrimitive(v)
    is Number -> JsonPrimitive(v)
    is String -> JsonPrimitive(v)
    is Map<*, *> -> buildJsonObject { for ((k, x) in v) put(k.toString(), el(x)) }
    is List<*> -> buildJsonArray { v.forEach { add(el(it)) } }
    is Enum<*> -> JsonPrimitive(v.name)
    else -> JsonPrimitive(v.toString())
}
