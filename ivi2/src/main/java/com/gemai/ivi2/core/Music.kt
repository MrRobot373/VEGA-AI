package com.gemai.ivi2.core

import android.content.Context
import android.graphics.BitmapFactory
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.util.Size
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.gemai.demoui.platform.LocalTrack
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.json.JSONArray

/**
 * "My music": the songs on this unit and its USB stick, and the ones that come with the app, without any internet. The
 * shared player plays them; here is what a car's music app needs around it: the library's lists, covers, the songs the
 * driver likes, the steering wheel's keys, and giving way when a call, a video or a guidance voice wants to be heard.
 */
class Music(private val ivi: Ivi) {
    enum class Page(val title: String) { SONGS("Songs"), ALBUMS("Albums"), ARTISTS("Artists"), LIKED("Liked") }
    /** The library fills the screen beside the panel. */
    var open by mutableStateOf(false)
    var page by mutableStateOf(Page.SONGS)
    /** The album or artist whose songs are listed. */
    var inside by mutableStateOf<String?>(null)
    var query by mutableStateOf("")

    private val m get() = ivi.m
    private val app: Context get() = ivi.app

    /** The songs that come with the app: file, name, artist, album and licence (assets/music/songs.json). */
    val included: List<LocalTrack> by lazy {
        val a = JSONArray(app.assets.open("music/songs.json").bufferedReader().use { it.readText() })
        (0 until a.length()).map { a.getJSONObject(it) }.mapIndexed { i, o -> LocalTrack(-1L - i, o.getString("title"), o.getString("artist"), o.getLong("ms"), o.getString("album"), asset = "music/${o.getString("file")}.ogg") }
    }

    fun begin() {
        m.localMusic.included = { included }; m.localMusic.most = 3000
        m.localMusic.onBroken = { broken() }
        m.liked.addAll(ivi.text("liked").split('\n').filter { it.isNotBlank() })
        m.shuffle = ivi.option("shuffle", false); m.repeatAll = ivi.option("repeatAll", true)
        m.loadLocalMusic()
    }

    // ------------------------------------------------------------------ lists

    data class Group(val name: String, val sub: String, val songs: List<Int>)
    private fun groups(key: (LocalTrack) -> String, sub: (List<LocalTrack>) -> String) = m.library.withIndex().filter { it.value.local != null }.groupBy { key(it.value.local!!).ifBlank { "Other songs" } }
        .map { (k, l) -> Group(k, sub(l.map { it.value.local!! }), l.map { it.index }) }.sortedBy { it.name.lowercase() }
    private fun count(n: Int) = if (n == 1) "1 song" else "$n songs"
    val albums by derivedStateOf { groups({ it.album }) { l -> l.map { it.artist }.distinct().let { a -> if (a.size == 1) a[0] else count(l.size) } } }
    val artists by derivedStateOf { groups({ it.artist }) { l -> count(l.size) } }

    /** The songs listed now, as places in the library. */
    val shown by derivedStateOf {
        val all = m.library.indices.filter { m.library[it].local != null }
        val g = inside?.let { n -> (if (page == Page.ARTISTS) artists else albums).firstOrNull { it.name == n }?.songs }
        val q = query.trim().lowercase()
        when {
            q.isNotEmpty() -> all.filter { i -> val t = m.library[i].local!!; q in t.title.lowercase() || q in t.artist.lowercase() || q in t.album.lowercase() }
            g != null -> g
            page == Page.LIKED -> all.filter { m.library[it].title in m.liked }
            else -> all
        }
    }
    /** An album or artist by (part of) its spoken name. */
    fun group(name: String): List<Int>? = (albums + artists).firstOrNull { val n = it.name.lowercase(); n == name || name.length > 3 && name in n }?.songs?.takeIf { it.isNotEmpty() }

    /** Songs to rest to, from what is on the unit. */
    fun calm(): List<Int>? = m.library.indices.filter { i -> m.library[i].let { it.local != null && Regex("meditat|chill|calm|relax|sleep|lullaby|rain|flute", RegexOption.IGNORE_CASE).containsMatchIn(it.title) } }.takeIf { it.isNotEmpty() }

    fun play(i: Int) { ivi.touched(); if (ivi.tube.onScreen) ivi.tube.close(); tries = 0; m.playAmong(i, shown) }
    fun shuffleShown() { val l = shown; if (l.isEmpty()) return; mode("shuffle", true); play(l.random()) }
    val current: LocalTrack? get() = m.library.getOrNull(m.songIndex)?.local?.takeIf { m.localMusic.active }

    fun mode(what: String, on: Boolean) { m.playMode(what, on); if (what == "shuffle") ivi.keep("shuffle", on) }
    /** One button, three states: everything again, this song again, not again. */
    fun nextRepeat() { when { m.repeatOne -> { m.repeatOne = false; m.repeatAll = false }; m.repeatAll -> m.repeatOne = true; else -> m.repeatAll = true }; ivi.keep("repeatAll", m.repeatAll) }
    fun liked(i: Int) = m.library.getOrNull(i)?.title in m.liked
    fun like(i: Int) { val t = m.library.getOrNull(i)?.title ?: return; if (t in m.liked) m.liked.remove(t) else m.liked.add(t); keepLikes() }
    fun keepLikes() = ivi.keep("liked", m.liked.joinToString("\n"))

    /** A song that can't be read is passed over, but not a whole library of them one after another. */
    private var tries = 0
    private fun broken() { val n = m.songAt(1); if (n != null && tries++ < 5) ivi.ui { m.selectSong(n) } else { tries = 0; ivi.ui { m.playing = false; ivi.tell("These songs can't be played. Is the USB stick still in?") } } }

    // ------------------------------------------------------------------ covers

    private val covers = mutableStateMapOf<Long, ImageBitmap>()
    private val asked = HashSet<Long>()
    fun art(t: LocalTrack): ImageBitmap? = covers[t.id] ?: null.also { if (asked.add(t.id)) ivi.io { load(t)?.let { b -> ivi.ui { if (covers.size > 160) covers.clear().also { asked.clear() }; covers[t.id] = b } } } }
    private fun load(t: LocalTrack): ImageBitmap? = runCatching {
        if (t.asset != null) app.assets.open(t.asset!!.removeSuffix(".ogg") + ".webp").use(BitmapFactory::decodeStream) else app.contentResolver.loadThumbnail(t.uri, Size(320, 320), null)
    }.getOrNull()?.asImageBitmap()

    // ------------------------------------------------------------------ with the rest of the car

    private var session: MediaSession? = null
    private val audio get() = app.getSystemService(AudioManager::class.java)
    private var paused = false
    private var holds = false
    private val listener = AudioManager.OnAudioFocusChangeListener { f ->
        when (f) {
            AudioManager.AUDIOFOCUS_LOSS -> { holds = false; paused = false; if (sounding) m.playMusic(false) }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> if (sounding) { paused = true; m.localMusic.pause(); m.playing = false }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> m.localMusic.duck(true)
            AudioManager.AUDIOFOCUS_GAIN -> { m.localMusic.duck(false); if (paused) { paused = false; m.playMusic(true) } }
        }
    }
    private val request by lazy {
        AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN).setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
            .setWillPauseWhenDucked(false).setOnAudioFocusChangeListener(listener).build()
    }
    private val sounding get() = m.playing && m.localMusic.active

    fun watch(scope: CoroutineScope) {
        scope.launch { snapshotFlow { Triple(m.playing, m.songIndex, m.library.size) }.collect { sync() } }
    }
    private fun sync() {
        val t = current ?: return
        if (m.playing && !holds) holds = audio.requestAudioFocus(request) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        val s = session ?: MediaSession(app, "Gem music").also { n -> session = n
            n.setCallback(object : MediaSession.Callback() {
                override fun onPlay() = m.playMusic(true)
                override fun onPause() = m.playMusic(false)
                override fun onSkipToNext() = m.skip(1)
                override fun onSkipToPrevious() = m.skip(-1)
                override fun onSeekTo(pos: Long) { m.seekTo(pos / 1000f); sync() }
            })
        }
        s.isActive = true
        s.setMetadata(MediaMetadata.Builder().putString(MediaMetadata.METADATA_KEY_TITLE, t.title).putString(MediaMetadata.METADATA_KEY_ARTIST, t.artist).putString(MediaMetadata.METADATA_KEY_ALBUM, t.album)
            .putLong(MediaMetadata.METADATA_KEY_DURATION, t.durationMs).apply { covers[t.id]?.let { putBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART, it.asAndroidBitmap()) } }.build())
        s.setPlaybackState(PlaybackState.Builder().setActions(PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE or PlaybackState.ACTION_PLAY_PAUSE or PlaybackState.ACTION_SKIP_TO_NEXT or PlaybackState.ACTION_SKIP_TO_PREVIOUS or PlaybackState.ACTION_SEEK_TO)
            .setState(if (m.playing) PlaybackState.STATE_PLAYING else PlaybackState.STATE_PAUSED, m.localMusic.positionMs.toLong(), 1f).build())
    }
    /** Another sound took over for good: the place in the queue of sounds is given back. */
    fun release() { if (holds) { audio.abandonAudioFocusRequest(request); holds = false } }
}
