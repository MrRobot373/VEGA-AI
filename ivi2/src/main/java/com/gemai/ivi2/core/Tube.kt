package com.gemai.ivi2.core

import android.annotation.SuppressLint
import android.content.MutableContextWrapper
import android.graphics.BitmapFactory
import android.graphics.Color
import android.net.Uri
import android.os.SystemClock
import android.view.View
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import org.json.JSONArray
import org.json.JSONObject

/**
 * YouTube on this screen: the search is YouTube's own results page, the video runs in YouTube's official embedded
 * player, and the panel beside it (title, time, play, next, results) is this app's. Nothing is stored or downloaded.
 */
@SuppressLint("SetJavaScriptEnabled")
class Tube(private val ivi: Ivi) {
    data class Video(val id: String, val title: String, val by: String, val length: String)
    enum class State { OFF, SEARCHING, RESULTS, LOADING, PLAYING, PAUSED, ENDED, NOTHING, OFFLINE, FAILED, STOPPED }

    var state by mutableStateOf(State.OFF); private set
    var query by mutableStateOf(""); private set
    var results by mutableStateOf<List<Video>>(emptyList()); private set
    var index by mutableIntStateOf(-1); private set
    var pos by mutableFloatStateOf(0f); private set
    var duration by mutableFloatStateOf(0f); private set
    val covers = mutableStateMapOf<String, ImageBitmap>()
    val current: Video? get() = results.getOrNull(index)
    /** A video is on (playing, loading or paused), so it has a place on the screen. */
    val onScreen: Boolean get() = state in setOf(State.LOADING, State.PLAYING, State.PAUSED, State.ENDED) && current != null
    val playing: Boolean get() = state == State.PLAYING || state == State.LOADING

    private var finder: WebView? = null
    private var playerReady = false
    private var skipped = 0
    private var searchNo = 0
    /** WebView is a separate app on Android; a few units ship without one. */
    val available: Boolean by lazy { runCatching { WebView.getCurrentWebViewPackage() != null }.getOrDefault(false) }

    // ------------------------------------------------------------------ search

    /** Finds [what]; with [play] the best match starts by itself. */
    fun search(what: String, play: Boolean) = search(what, play, again = false)
    private fun search(what: String, play: Boolean, again: Boolean) {
        val q = what.trim(); if (q.isEmpty() || !available) return
        query = q; results = emptyList(); index = -1; pos = 0f; duration = 0f; skipped = 0
        state = State.SEARCHING
        pausePlayer()
        val no = ++searchNo
        val w = finder ?: web().also { finder = it; it.settings.loadsImagesAutomatically = false; it.settings.mediaPlaybackRequiresUserGesture = true }
        w.webViewClient = object : WebViewClient() {
            override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) { if (request.isForMainFrame && no == searchNo && state == State.SEARCHING) state = State.OFFLINE }
            /** Android ended the web page's own process (it crashed, or memory ran short). Unanswered, that would end this whole app. */
            override fun onRenderProcessGone(view: WebView, detail: android.webkit.RenderProcessGoneDetail): Boolean {
                if (finder === view) finder = null
                view.destroy()
                if (no == searchNo && state == State.SEARCHING) ivi.later(400) { if (no == searchNo && state == State.SEARCHING) { if (again) state = State.STOPPED else search(q, play, again = true) } }
                return true
            }
        }
        // A page that hangs doesn't answer at all, not even that it has nothing yet.
        ivi.later(PATIENCE + 3000) { if (no == searchNo && state == State.SEARCHING) state = State.STOPPED }
        w.loadUrl("https://m.youtube.com/results?search_query=" + Uri.encode(q))
        poll(no, w, play, SystemClock.elapsedRealtime())
    }

    /** The results page carries its list as data; it is read as soon as it is there, then the page is dropped. */
    private fun poll(no: Int, w: WebView, play: Boolean, began: Long) {
        ivi.later(250) {
            if (no != searchNo || state != State.SEARCHING || finder !== w) return@later
            w.evaluateJavascript(READ) { raw ->
                if (no != searchNo || state != State.SEARCHING) return@evaluateJavascript
                val list = parse(raw)
                when {
                    list.isNotEmpty() -> {
                        w.stopLoading(); w.loadUrl("about:blank")
                        results = list; state = State.RESULTS
                        loadCovers(list)
                        if (play) play(0)
                    }
                    SystemClock.elapsedRealtime() - began > PATIENCE -> state = State.NOTHING
                    else -> poll(no, w, play, began)
                }
            }
        }
    }

    /** Shows [list] as if YouTube had just answered (tests, and nothing else). */
    internal fun pretend(list: List<Video>, playing: Int = -1) { results = list; index = playing; state = if (playing >= 0) State.PLAYING else State.RESULTS }

    private fun loadCovers(list: List<Video>) = list.take(12).forEach { v ->
        if (v.id !in covers) ivi.io {
            val b = runCatching { java.net.URL("https://i.ytimg.com/vi/${v.id}/mqdefault.jpg").openConnection().run { connectTimeout = 6000; readTimeout = 6000; getInputStream().use(BitmapFactory::decodeStream) } }.getOrNull()
            if (b != null) ivi.ui { covers[v.id] = b.asImageBitmap() }
        }
    }

    // ------------------------------------------------------------------ player

    private val holder = MutableContextWrapper(ivi.app)
    /** The one player; it moves between this app's screen and the small window over other apps without stopping. */
    val player: WebView get() = shown ?: make().also { shown = it }
    private var shown: WebView? = null
    /** Counts the players made: after Android has ended one, the screen shows the new one. */
    var made by mutableIntStateOf(0); private set
    private var lostAt = Long.MIN_VALUE / 2
    private fun make(): WebView {
        return web().apply {
            settings.mediaPlaybackRequiresUserGesture = false
            addJavascriptInterface(Bridge(), "gem")
            if (WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) runCatching { WebViewCompat.addDocumentStartJavaScript(this, INSIDE, setOf("https://www.youtube.com", "https://www.youtube-nocookie.com")) }
            webViewClient = object : WebViewClient() {
                // Links inside the player (channel, "watch on YouTube") stay out of this small window.
                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) = request.isForMainFrame
                override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) { if (request.url.toString().contains("iframe_api") && onScreen) state = State.OFFLINE }
                override fun onRenderProcessGone(view: WebView, detail: android.webkit.RenderProcessGoneDetail): Boolean { lost(view); return true }
            }
            webChromeClient = WebChromeClient()
        }
    }
    /** The player's process is gone: a new player goes on where it was, unless that has just happened already. */
    private fun lost(view: WebView) {
        if (shown === view) shown = null
        playerReady = false; (view.parent as? ViewGroup)?.removeView(view); view.destroy(); made++
        if (!onScreen) return
        val now = SystemClock.elapsedRealtime(); val twice = now - lostAt < 60_000; lostAt = now
        if (twice || state == State.PAUSED || state == State.ENDED) { state = State.STOPPED; return }
        val at = pos; val no = searchNo
        ivi.later(400) { if (no == searchNo && onScreen) { resumeAt = at; play(index) } }
    }
    private var resumeAt = 0f
    /** The player itself says that sound runs but no picture reaches the screen. */
    var noPicture by mutableStateOf(false); private set
    /** What the player last said about its picture, for the unit's report. */
    var picture = ""; private set

    /** The video that is on, in YouTube's own app, from where it is now. */
    fun inApp(): Boolean {
        val v = current ?: return false; val at = pos.toInt()
        val i = android.content.Intent(android.content.Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/watch?v=${v.id}" + if (at > 5) "&t=${at}s" else "")).setPackage(APP)
        return ivi.launch(i).also { if (it) pause() else ivi.tell("The YouTube app isn't on this unit") }
    }

    private fun web() = WebView(holder).apply {
        // Without this Android gives the page no height of its own ("as tall as its content"): everything in it that is
        // "100% high", the video too, is then 0 high, and only the sound is left.
        layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        settings.javaScriptEnabled = true
        settings.domStorageEnabled = true
        setBackgroundColor(Color.BLACK)
        overScrollMode = View.OVER_SCROLL_NEVER
        isVerticalScrollBarEnabled = false; isHorizontalScrollBarEnabled = false
    }

    fun play(i: Int) {
        val v = results.getOrNull(i) ?: return
        index = i; pos = 0f; duration = 0f; state = State.LOADING; noPicture = false; blind = 0
        ivi.videoStarted()
        if (!playerReady) player.loadDataWithBaseURL("https://${ivi.app.packageName}/", PAGE.replace("VIDEO", v.id).replace("LANG", java.util.Locale.getDefault().language), "text/html", "utf-8", null)
        else js("go('${v.id}')")
    }
    fun toggle() = if (playing) pause() else resume()
    fun pause() { js("pl.pauseVideo()"); if (state == State.LOADING) state = State.PAUSED }
    fun resume() { if (state == State.ENDED) seek(0f); if (state == State.RESULTS) play(0) else js("pl.playVideo()") }
    private fun pausePlayer() { if (playerReady) js("pl.pauseVideo()") }
    fun next(): Boolean = (index + 1 < results.size).also { if (it) play(index + 1) }
    fun previous() { if (pos > 5 || index <= 0) seek(0f) else play(index - 1) }
    fun seek(to: Float) { val t = to.coerceIn(0f, if (duration > 0) duration else Float.MAX_VALUE); pos = t; js("pl.seekTo($t,true)") }
    fun close() { if (playerReady) js("pl.stopVideo()"); searchNo++; state = State.OFF; index = -1; results = emptyList(); query = "" }
    private fun js(code: String) { if (playerReady) player.evaluateJavascript("try{$code}catch(e){}", null) }

    /** Takes the player out of wherever it is shown, ready to be shown somewhere else. */
    fun detached(): WebView = player.also { (it.parent as? ViewGroup)?.removeView(it) }

    private var blind = 0
    internal fun seen(width: Int, height: Int, frames: Int, shownHeight: Int) {
        picture = "$width x $height, $frames pictures, $shownHeight high"
        blind = if (frames > 0 && shownHeight > 40) 0 else blind + 1
        noPicture = blind >= 3 && state == State.PLAYING
    }

    private inner class Bridge {
        @JavascriptInterface fun picture(w: Int, h: Int, frames: Int, high: Int) = ivi.ui { seen(w, h, frames, high) }
        @JavascriptInterface fun ready() = ivi.ui { playerReady = true }
        @JavascriptInterface fun state(s: Int) = ivi.ui {
            when (s) {
                1 -> { state = State.PLAYING; skipped = 0; if (resumeAt > 5f) seek(resumeAt); resumeAt = 0f }
                2 -> if (state != State.SEARCHING) state = State.PAUSED
                0 -> if (!next()) state = State.ENDED
                3 -> if (state != State.PLAYING && state != State.SEARCHING) state = State.LOADING
            }
        }
        @JavascriptInterface fun time(t: Double, d: Double) = ivi.ui { if (state != State.SEARCHING) { pos = t.toFloat(); duration = d.toFloat() } }
        /** Some owners don't allow their video outside YouTube: the next match is tried, then the driver is told. */
        @JavascriptInterface fun error(code: Int) = ivi.ui { if (skipped++ < 4 && next()) Unit else state = State.FAILED }
    }

    companion object {
        /** How long YouTube's page may take. A slow unit needs its time; the driver needs an answer. */
        internal const val PATIENCE = 20_000L
        /** The size YouTube asks for at least is 200 x 200, and nothing may cover the player. */
        private const val PAGE = """<!DOCTYPE html><html><head><meta name="viewport" content="width=device-width,initial-scale=1"><meta name="referrer" content="strict-origin-when-cross-origin">
<style>html,body{margin:0;background:#000;overflow:hidden}#p{position:fixed;left:0;top:0;width:100vw;height:100vh;border:0;background:#000}</style></head><body><div id="p"></div><script>
var pl;function go(id){pl.loadVideoById(id)}
function onYouTubeIframeAPIReady(){pl=new YT.Player('p',{width:'100%',height:'100%',videoId:'VIDEO',playerVars:{autoplay:1,playsinline:1,rel:0,fs:0,hl:'LANG',origin:location.origin},events:{
onReady:function(e){gem.ready();e.target.playVideo()},onStateChange:function(e){gem.state(e.data)},onError:function(e){gem.error(e.data)}}});
setInterval(function(){if(pl&&pl.getCurrentTime&&pl.getPlayerState()==1)gem.time(pl.getCurrentTime()||0,pl.getDuration()||0)},500)}
</script><script src="https://www.youtube.com/iframe_api"></script></body></html>"""

        const val APP = "com.google.android.youtube"
        /**
         * Runs inside YouTube's player: asks for H.264, which every car unit's video chip shows (some play the newer kinds
         * without a picture), and says how many pictures were really drawn.
         */
        private const val INSIDE = """(function(){var no=/vp0?8|vp0?9|av01/i;
try{var M=window.MediaSource;if(M&&M.isTypeSupported){var o=M.isTypeSupported.bind(M);M.isTypeSupported=function(t){return no.test(t)?false:o(t)}}
var p=HTMLMediaElement.prototype,c=p.canPlayType;p.canPlayType=function(t){return no.test(t)?'':c.call(this,t)};
var k=navigator.mediaCapabilities;if(k&&k.decodingInfo){var d=k.decodingInfo.bind(k);k.decodingInfo=function(q){return q&&q.video&&no.test(q.video.contentType)?Promise.resolve({supported:false,smooth:false,powerEfficient:false}):d(q)}}}catch(e){}
setInterval(function(){try{var v=document.querySelector('video');if(!v||v.paused||v.currentTime<1||!window.gem)return;
var q=v.getVideoPlaybackQuality?v.getVideoPlaybackQuality().totalVideoFrames:v.webkitDecodedFrameCount||0;gem.picture(v.videoWidth,v.videoHeight,q,Math.round(v.getBoundingClientRect().height))}catch(e){}},1500)})()"""

        /** Walks the page's own result data: anything with a video id, a title and a length is a video (not an ad or a channel). */
        const val READ = """(function(){try{var d=window.ytInitialData;if(typeof d==='string')d=JSON.parse(d);if(!d)return '[]';var out=[],seen={};
function tx(o){return !o?'':o.simpleText||(o.runs||[]).map(function(r){return r.text}).join('')||''}
function walk(o,depth){if(!o||typeof o!=='object'||depth>40||out.length>=20)return;if(Array.isArray(o)){for(var i=0;i<o.length;i++)walk(o[i],depth+1);return}
if(o.videoId&&(o.headline||o.title)&&o.lengthText&&!seen[o.videoId]){seen[o.videoId]=1;out.push([o.videoId,tx(o.headline||o.title),tx(o.shortBylineText||o.longBylineText||o.ownerText),tx(o.lengthText)])}
for(var k in o)if(k!=='adSlotRenderer'&&k!=='trackingParams')walk(o[k],depth+1)}
walk(d.contents,0);return JSON.stringify(out)}catch(e){return '[]'}})()"""

        /** [raw] is a JSON string holding a JSON list, as evaluateJavascript returns it. */
        fun parse(raw: String?): List<Video> = runCatching {
            val a = JSONArray(JSONObject("{\"v\":${raw ?: "\"[]\""}}").getString("v"))
            (0 until a.length()).map { a.getJSONArray(it) }.filter { ID.matches(it.optString(0)) && it.optString(1).isNotBlank() }
                .map { Video(it.getString(0), it.getString(1), it.optString(2), it.optString(3)) }
        }.getOrDefault(emptyList())
        private val ID = Regex("[A-Za-z0-9_-]{11}")
    }
}
