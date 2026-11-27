package com.vega.ivi.media

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioManager
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.vega.ivi.voice.nlu.Text
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

data class Track(val id: String, val title: String, val artist: String, val album: String, val uri: Uri, val durationMs: Long, val vegaLibrary: Boolean)

/** Downloaded / imported songs: device MediaStore (with permission) + VEGA's own music folder. */
class MusicLibrary(private val context: Context) {
    val dir: File = (context.getExternalFilesDir(Environment.DIRECTORY_MUSIC) ?: File(context.filesDir, "music")).apply { mkdirs() }
    private val _tracks = MutableStateFlow<List<Track>>(emptyList())
    val tracks: StateFlow<List<Track>> = _tracks.asStateFlow()

    fun hasDevicePermission(): Boolean {
        val p = if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO else Manifest.permission.READ_EXTERNAL_STORAGE
        return context.checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED
    }

    suspend fun scan() = withContext(Dispatchers.IO) {
        val out = ArrayList<Track>()
        dir.listFiles()?.filter { it.isFile && it.extension.lowercase() in AUDIO_EXT }?.forEach { f ->
            val r = MediaMetadataRetriever()
            try {
                r.setDataSource(f.absolutePath)
                out += Track("vega:" + f.name,
                    r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)?.takeIf { it.isNotBlank() } ?: f.nameWithoutExtension,
                    r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)?.takeIf { it.isNotBlank() } ?: "Unknown artist",
                    r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM) ?: "",
                    Uri.fromFile(f), r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L, true)
            } catch (_: Exception) {
                out += Track("vega:" + f.name, f.nameWithoutExtension, "Unknown artist", "", Uri.fromFile(f), 0L, true)
            } finally { runCatching { r.release() } }
        }
        if (hasDevicePermission()) runCatching {
            context.contentResolver.query(
                MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                arrayOf(MediaStore.Audio.Media._ID, MediaStore.Audio.Media.TITLE, MediaStore.Audio.Media.ARTIST, MediaStore.Audio.Media.ALBUM, MediaStore.Audio.Media.DURATION),
                MediaStore.Audio.Media.IS_MUSIC + " != 0", null, MediaStore.Audio.Media.TITLE + " ASC",
            )?.use { c ->
                while (c.moveToNext()) {
                    val id = c.getLong(0)
                    out += Track("ms:$id", c.getString(1) ?: "Untitled", c.getString(2)?.takeIf { it != "<unknown>" } ?: "Unknown artist",
                        c.getString(3) ?: "", ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, id), c.getLong(4), false)
                }
            }
        }
        _tracks.value = out.distinctBy { it.title.lowercase() + "|" + it.artist.lowercase() }
    }

    /** Tracks matching a spoken query by artist, title or album (cross-script, fuzzy). */
    fun search(query: String): List<Track> {
        val q = query.trim()
        if (q.isEmpty()) return _tracks.value
        val qk = Text.phoneticKey(q)
        return _tracks.value.map { t ->
            val fields = listOf(t.artist, t.title, t.album)
            val contains = fields.any { f -> Text.phoneticKey(f).contains(qk) && qk.length >= 3 }
            t to if (contains) 1.0 else fields.maxOf { Text.nameSimilarity(q, it) }
        }.filter { it.second >= 0.7 }.sortedByDescending { it.second }.map { it.first }
    }

    companion object { val AUDIO_EXT = setOf("mp3", "m4a", "aac", "flac", "ogg", "opus", "wav") }
}

enum class AudioSource { NONE, LOCAL, RADIO }
data class NowPlaying(
    val source: AudioSource = AudioSource.NONE, val title: String = "", val subtitle: String = "", val playing: Boolean = false,
    val positionMs: Long = 0, val durationMs: Long = 0, val buffering: Boolean = false, val error: String? = null,
    val queueIndex: Int = 0, val queueSize: Int = 0,
)

/** One ExoPlayer for local music and internet radio, with audio focus handled by Media3. */
class AudioPlayer(context: Context, private val scope: CoroutineScope) {
    private val audio = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    val player: ExoPlayer = ExoPlayer.Builder(context).build().apply {
        setAudioAttributes(AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(), true)
        setHandleAudioBecomingNoisy(true)
    }
    private val _now = MutableStateFlow(NowPlaying())
    val now: StateFlow<NowPlaying> = _now.asStateFlow()
    private var source = AudioSource.NONE

    init {
        player.addListener(object : Player.Listener {
            override fun onEvents(p: Player, events: Player.Events) = refresh()
            override fun onPlayerError(error: androidx.media3.common.PlaybackException) { _now.update { it.copy(error = error.errorCodeName, playing = false) } }
        })
        scope.launch { while (isActive) { if (player.isPlaying) refresh(); delay(500) } }
    }

    private fun refresh() {
        val md = player.mediaMetadata
        _now.value = NowPlaying(source, md.title?.toString() ?: "", md.artist?.toString() ?: md.station?.toString() ?: "", player.isPlaying,
            player.currentPosition.coerceAtLeast(0), player.duration.takeIf { it > 0 } ?: 0, player.playbackState == Player.STATE_BUFFERING,
            null, player.currentMediaItemIndex, player.mediaItemCount)
    }

    fun playTracks(list: List<Track>, start: Int = 0) {
        if (list.isEmpty()) return
        source = AudioSource.LOCAL
        player.setMediaItems(list.map { t ->
            MediaItem.Builder().setUri(t.uri).setMediaId(t.id)
                .setMediaMetadata(MediaMetadata.Builder().setTitle(t.title).setArtist(t.artist).setAlbumTitle(t.album).build()).build()
        }, start.coerceIn(0, list.size - 1), 0)
        player.prepare(); player.play()
    }

    fun playStream(url: String, title: String, subtitle: String) {
        source = AudioSource.RADIO
        player.setMediaItem(MediaItem.Builder().setUri(url).setMediaMetadata(MediaMetadata.Builder().setTitle(title).setArtist(subtitle).build()).build())
        player.prepare(); player.play()
    }

    fun toggle() = if (player.isPlaying) player.pause() else player.play()
    fun pause() = player.pause()
    fun resume() { if (player.mediaItemCount > 0) player.play() }
    fun next() = if (player.hasNextMediaItem()) player.seekToNextMediaItem() else Unit
    fun previous() = player.seekToPreviousMediaItem()
    fun seek(ms: Long) = player.seekTo(ms)
    fun stop() { player.stop(); source = AudioSource.NONE; refresh() }
    val hasMedia get() = player.mediaItemCount > 0

    /** System media volume (all apps), 0..100. */
    fun volumePct(): Int = (100.0 * audio.getStreamVolume(AudioManager.STREAM_MUSIC) / audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC)).toInt()
    fun setVolumePct(p: Int) = audio.setStreamVolume(AudioManager.STREAM_MUSIC, (p.coerceIn(0, 100) * audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC) / 100.0).toInt(), 0)
    fun adjustVolume(up: Boolean) = audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, if (up) AudioManager.ADJUST_RAISE else AudioManager.ADJUST_LOWER, 0)
    fun mute(m: Boolean) = audio.adjustStreamVolume(AudioManager.STREAM_MUSIC, if (m) AudioManager.ADJUST_MUTE else AudioManager.ADJUST_UNMUTE, 0)
}

@Serializable
data class Station(val name: String, val url_resolved: String = "", val url: String = "", val favicon: String = "", val tags: String = "",
                   val codec: String = "", val bitrate: Int = 0, val stationuuid: String = "")

/** Live internet radio from the free Radio Browser directory. Needs network; streams belong to the stations. */
class RadioDirectory {
    private val json = Json { ignoreUnknownKeys = true }
    private val _stations = MutableStateFlow<List<Station>>(emptyList())
    val stations: StateFlow<List<Station>> = _stations.asStateFlow()
    private val _status = MutableStateFlow("idle")
    val status: StateFlow<String> = _status.asStateFlow()

    suspend fun load(query: String? = null) = withContext(Dispatchers.IO) {
        _status.value = "loading"
        val base = "https://de1.api.radio-browser.info/json/stations/search?countrycode=IN&hidebroken=true&order=votes&reverse=true&limit=60"
        val url = if (query.isNullOrBlank()) base else base + "&name=" + Uri.encode(query)
        runCatching {
            val c = URL(url).openConnection() as HttpURLConnection
            c.setRequestProperty("User-Agent", "VEGA-IVI-demo/0.5")
            c.connectTimeout = 8000; c.readTimeout = 10000
            c.inputStream.use { it.readBytes().decodeToString() }
        }.onSuccess { body ->
            _stations.value = json.decodeFromString<List<Station>>(body).filter { it.url_resolved.isNotBlank() || it.url.isNotBlank() }
            _status.value = if (_stations.value.isEmpty()) "empty" else "ok"
        }.onFailure { _status.value = "offline" }
    }

    fun find(name: String): Station? = _stations.value.maxByOrNull { Text.nameSimilarity(name, it.name) }
        ?.takeIf { Text.nameSimilarity(name, it.name) > 0.6 || it.name.lowercase().contains(name.lowercase()) }
}
