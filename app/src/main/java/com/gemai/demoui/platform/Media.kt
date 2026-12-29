package com.gemai.demoui.platform

import android.content.ComponentName
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.media.AudioAttributes
import android.media.MediaMetadata
import android.media.MediaPlayer
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.MediaStore
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.content.ContextCompat

/** What another app (Spotify, YouTube Music, a phone over Bluetooth, …) is playing, from its media session. */
data class ExtMedia(
    val pkg: String,
    val app: String,
    val title: String,
    val artist: String,
    val durationMs: Long,
    val positionMs: Long,
    val updatedAt: Long,
    val speed: Float,
    val playing: Boolean,
    val art: ImageBitmap?,
) {
    /** The position now, moving on from the last update while playing. */
    fun positionNow(): Long = if (!playing) positionMs else (positionMs + ((SystemClock.elapsedRealtime() - updatedAt) * speed).toLong()).coerceAtMost(durationMs.takeIf { it > 0 } ?: Long.MAX_VALUE)
}

/**
 * The media sessions of other apps on this device. They are only visible to an app the user has allowed to read
 * notifications ([GemListener]), so this stays empty until that is granted in the setup wizard.
 */
object MediaHub {
    var ext by mutableStateOf<ExtMedia?>(null)
        private set
    private var controller: MediaController? = null
    private var manager: MediaSessionManager? = null
    private var ctx: Context? = null
    private val main = Handler(Looper.getMainLooper())

    private val callback = object : MediaController.Callback() {
        override fun onMetadataChanged(metadata: MediaMetadata?) = refresh()
        override fun onPlaybackStateChanged(state: PlaybackState?) = refresh()
        override fun onSessionDestroyed() { controller = null; pick() }
    }
    private val sessions = MediaSessionManager.OnActiveSessionsChangedListener { pick(it) }

    fun attach(context: Context, listener: ComponentName) {
        ctx = context.applicationContext
        val m = context.getSystemService(MediaSessionManager::class.java) ?: return
        manager = m
        runCatching { m.addOnActiveSessionsChangedListener(sessions, listener, main); pick(m.getActiveSessions(listener)) }
    }

    fun detach() {
        runCatching { manager?.removeOnActiveSessionsChangedListener(sessions) }
        controller?.unregisterCallback(callback); controller = null; ext = null
    }

    private fun pick(list: List<MediaController>? = null) {
        val own = ctx?.packageName
        val all = (list ?: emptyList()).filter { it.packageName != own }
        val next = all.firstOrNull { it.playbackState?.state == PlaybackState.STATE_PLAYING } ?: all.firstOrNull()
        if (next?.sessionToken != controller?.sessionToken) {
            controller?.unregisterCallback(callback)
            controller = next
            next?.registerCallback(callback, main)
        }
        refresh()
    }

    private fun refresh() {
        val c = controller ?: run { ext = null; return }
        val md = c.metadata ?: run { ext = null; return }; val ps = c.playbackState
        val title = md.getString(MediaMetadata.METADATA_KEY_TITLE) ?: md.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE)
        if (title.isNullOrBlank()) { ext = null; return }
        val bmp: Bitmap? = md.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART) ?: md.getBitmap(MediaMetadata.METADATA_KEY_ART) ?: md.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)
        val prevArt = ext?.takeIf { it.title == title }?.art
        ext = ExtMedia(
            pkg = c.packageName,
            app = appLabel(c.packageName),
            title = title,
            artist = md.getString(MediaMetadata.METADATA_KEY_ARTIST) ?: md.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST) ?: md.getString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE) ?: "",
            durationMs = md.getLong(MediaMetadata.METADATA_KEY_DURATION),
            positionMs = ps?.position ?: 0,
            updatedAt = ps?.lastPositionUpdateTime?.takeIf { it > 0 } ?: SystemClock.elapsedRealtime(),
            speed = ps?.playbackSpeed?.takeIf { it > 0f } ?: 1f,
            playing = ps?.state == PlaybackState.STATE_PLAYING || ps?.state == PlaybackState.STATE_BUFFERING,
            art = prevArt ?: bmp?.let { runCatching { Bitmap.createScaledBitmap(it, 256, 256 * it.height / it.width.coerceAtLeast(1), true).asImageBitmap() }.getOrNull() },
        )
    }

    private fun appLabel(pkg: String): String = runCatching {
        val pm = ctx!!.packageManager
        pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
    }.getOrDefault(pkg.substringAfterLast('.'))

    fun play() = controller?.transportControls?.play()
    fun pause() = controller?.transportControls?.pause()
    fun next() = controller?.transportControls?.skipToNext()
    fun previous() = controller?.transportControls?.skipToPrevious()
    fun seek(ms: Long) = controller?.transportControls?.seekTo(ms)
    /** Asks the playing app to search and play (supported by most music apps). */
    fun playSearch(query: String) = controller?.transportControls?.playFromSearch(query, null)

    /**
     * Shuffle, repeat and like in the app that is playing, through the buttons it offers on its media controls
     * (Spotify, YouTube Music and most players list them as custom actions). False when it offers none.
     */
    fun custom(action: String, on: Boolean): Boolean {
        val c = controller ?: return false
        val words = when (action) {
            "shuffle" -> listOf("shuffle")
            "repeat" -> listOf("repeat")
            "like" -> listOf("like", "heart", "save", "add to", "favourite", "favorite", "liked")
            else -> return false
        }
        val acts = c.playbackState?.customActions.orEmpty()
        val a = acts.firstOrNull { ca -> val n = "${ca.name} ${ca.action}".lowercase(); words.any { it in n } && !(action == "like" && "dislike" in n) && !(action == "like" && on == ("remove" in n || "unlike" in n)) }
            ?: return action == "like" && runCatching { c.transportControls.setRating(android.media.Rating.newHeartRating(on)); true }.getOrDefault(false)
        // the apps expose one toggle button; Gem presses it (their own screen shows the new state)
        return runCatching { c.transportControls.sendCustomAction(a, null); true }.getOrDefault(false)
    }
}

/** A song file on this tablet, or one that came with the app ([asset], its place in the app's own files). */
data class LocalTrack(val id: Long, val title: String, val artist: String, val durationMs: Long, val album: String = "", val folder: String = "", val asset: String? = null) {
    val uri get() = ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id)
}

/** Plays the music files stored on this tablet (works offline). */
class LocalMusic(private val ctx: Context) {
    private var player: MediaPlayer? = null
    var onDone: (() -> Unit)? = null
    /** Songs that come with the app; they follow the driver's own. */
    var included: () -> List<LocalTrack> = { emptyList() }
    var most = 300

    val permission: String get() = if (Build.VERSION.SDK_INT >= 33) android.Manifest.permission.READ_MEDIA_AUDIO else android.Manifest.permission.READ_EXTERNAL_STORAGE
    fun allowed() = ContextCompat.checkSelfPermission(ctx, permission) == PackageManager.PERMISSION_GRANTED

    /** Songs on the device (music only, at least 30 s long), newest first. */
    fun tracks(): List<LocalTrack> = own() + runCatching { included() }.getOrDefault(emptyList())
    private fun own(): List<LocalTrack> {
        if (!allowed()) return emptyList()
        val cols = arrayOf(MediaStore.Audio.Media._ID, MediaStore.Audio.Media.TITLE, MediaStore.Audio.Media.ARTIST, MediaStore.Audio.Media.DURATION, MediaStore.Audio.Media.ALBUM, MediaStore.Audio.Media.RELATIVE_PATH)
        return runCatching {
            ctx.contentResolver.query(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, cols,
                "${MediaStore.Audio.Media.IS_MUSIC} != 0 AND ${MediaStore.Audio.Media.DURATION} >= 30000", null,
                "${MediaStore.Audio.Media.DATE_ADDED} DESC")?.use { c ->
                buildList {
                    while (c.moveToNext() && size < most) {
                        val artist = c.getString(2)?.takeUnless { it == MediaStore.UNKNOWN_STRING } ?: "Unknown artist"
                        val folder = c.getString(5)?.trim('/').orEmpty()
                        add(LocalTrack(c.getLong(0), c.getString(1) ?: "Untitled", artist, c.getLong(3), c.getString(4)?.takeUnless { it == MediaStore.UNKNOWN_STRING } ?: folder.substringAfterLast('/'), folder))
                    }
                }
            }.orEmpty()
        }.getOrDefault(emptyList())
    }

    fun play(t: LocalTrack, fromMs: Int = 0) {
        stop()
        player = runCatching {
            MediaPlayer().apply {
                setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
                if (t.asset != null) ctx.assets.openFd(t.asset).use { setDataSource(it.fileDescriptor, it.startOffset, it.length) } else setDataSource(ctx, t.uri)
                setOnCompletionListener { onDone?.invoke() }
                runCatching { setWakeMode(ctx, android.os.PowerManager.PARTIAL_WAKE_LOCK) }
                // A file that breaks off or was removed with its USB stick: on to the next one, not silence.
                setOnErrorListener { _, _, _ -> failed = true; stop(); onBroken?.invoke(); true }
                prepare()
                if (fromMs > 0) seekTo(fromMs)
                setVolume(loud, loud)
                start()
            }
        }.onFailure { android.util.Log.w("GemMusic", "\"${t.title}\" does not play", it) }.getOrNull()
        failed = player == null
        if (failed) onBroken?.invoke()
    }
    /** The last song could not be played. */
    var failed = false; private set
    var onBroken: (() -> Unit)? = null

    /** Quieter while the driver talks to Gem. */
    fun duck(on: Boolean) { loud = if (on) .12f else 1f; runCatching { player?.setVolume(loud, loud) } }
    private var loud = 1f
    fun pause() = runCatching { player?.pause() }
    fun resume() = runCatching { player?.start() }
    fun seek(ms: Int) = runCatching { player?.seekTo(ms) }
    val positionMs: Int get() = runCatching { player?.currentPosition ?: 0 }.getOrDefault(0)
    val active: Boolean get() = player != null
    fun stop() { runCatching { player?.release() }; player = null }
}
