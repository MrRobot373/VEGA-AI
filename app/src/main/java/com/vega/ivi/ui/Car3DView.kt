package com.vega.ivi.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import androidx.webkit.WebViewAssetLoader
import com.vega.ivi.vehicle.VehicleProfile
import com.vega.ivi.vehicle.VehicleState
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.io.File

/**
 * Bounded 3D renderer: bundled three.js page served from an app-local origin. Only typed JSON snapshots go in
 * (no user text is ever evaluated); the page reports load/binding results back through [VegaBridge].
 */
object ModelSource {
    const val ORIGIN = "https://appassets.androidplatform.net"
    fun importedFile(ctx: Context) = File(ctx.filesDir, "models/vehicle.glb")
    fun bundledExists(ctx: Context) = runCatching { ctx.assets.open("models/vehicle.glb").close(); true }.getOrDefault(false)

    /** JSON spec for window.vega.loadModel, or null for the original placeholder model. */
    fun spec(ctx: Context, p: VehicleProfile): String {
        val bindings = runCatching { ctx.assets.open("renderer/bindings/reference-suv.json").bufferedReader().use { it.readText() } }.getOrDefault("{}")
        val customBindings = File(ctx.filesDir, "models/bindings.json").takeIf { it.exists() }?.readText()
        return when {
            p.model == "imported" && importedFile(ctx).exists() ->
                """{"url":"$ORIGIN/model/vehicle.glb","bindings":${customBindings ?: bindings},"label":"${p.name} · imported model"}"""
            p.model != "placeholder" && bundledExists(ctx) ->
                """{"url":"$ORIGIN/assets/models/vehicle.glb","bindings":$bindings,"label":"${p.name} · reference model (licence: owner supplied, internal use)"}"""
            else -> """{"url":null}"""
        }
    }
}

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun Car3DView(profile: VehicleProfile, state: VehicleState, snapshot: (VehicleState) -> Map<String, Any>, focus: String?, dark: Boolean,
              modifier: Modifier = Modifier, onMessage: (String) -> Unit = {}) {
    if (com.vega.ivi.ui.LocalStaticRender.current) {
        androidx.compose.foundation.layout.Box(modifier, contentAlignment = androidx.compose.ui.Alignment.Center) {
            androidx.compose.material3.Text("3D vehicle (WebGL renders on device)", color = com.vega.ivi.ui.theme.V.c.text3)
        }
        return
    }
    var web by remember { mutableStateOf<WebView?>(null) }
    var ready by remember { mutableStateOf(false) }

    AndroidView(modifier = modifier, factory = { ctx ->
        val loader = WebViewAssetLoader.Builder()
            .addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(ctx))
            .addPathHandler("/model/", WebViewAssetLoader.InternalStoragePathHandler(ctx, File(ctx.filesDir, "models").apply { mkdirs() }))
            .build()
        WebView(ctx).apply {
            setBackgroundColor(Color.TRANSPARENT)
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = false
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            settings.mediaPlaybackRequiresUserGesture = true
            addJavascriptInterface(object {
                @JavascriptInterface fun post(json: String) {
                    post { if (json.contains("\"ready\"")) ready = true; onMessage(json) }
                }
            }, "VegaBridge")
            webViewClient = object : WebViewClient() {
                override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? = loader.shouldInterceptRequest(request.url)
                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) = !request.url.toString().startsWith(ModelSource.ORIGIN)
            }
            loadUrl("${ModelSource.ORIGIN}/assets/renderer/index.html")
            web = this
        }
    })

    LaunchedEffect(ready, profile.id, profile.model, profile.paintHex) {
        val w = web ?: return@LaunchedEffect
        if (ready) w.evaluateJavascript("window.vega && window.vega.loadModel(${ModelSource.spec(w.context, profile)})", null)
    }
    LaunchedEffect(ready, state) {
        val w = web ?: return@LaunchedEffect
        if (ready) w.evaluateJavascript("window.vega && window.vega.apply(${toJson(snapshot(state))})", null)
    }
    LaunchedEffect(ready, focus) {
        val w = web ?: return@LaunchedEffect
        if (ready && focus != null) w.evaluateJavascript("window.vega && window.vega.focus(${JsonPrimitive(focus)})", null)
    }
    DisposableEffect(Unit) { onDispose { web?.destroy() } }
}

private fun toJson(m: Map<String, Any>): String = buildJsonObject {
    for ((k, v) in m) put(k, el(v))
}.toString()

@Suppress("UNCHECKED_CAST")
private fun el(v: Any?): JsonElement = when (v) {
    null -> kotlinx.serialization.json.JsonNull
    is Boolean -> JsonPrimitive(v)
    is Number -> JsonPrimitive(v)
    is String -> JsonPrimitive(v)
    is Map<*, *> -> buildJsonObject { for ((k, x) in v) put(k.toString(), el(x)) }
    else -> JsonPrimitive(v.toString())
}
