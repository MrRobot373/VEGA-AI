package com.vega.ivi.media

import android.content.Context
import android.net.Uri
import android.net.wifi.WifiManager
import android.provider.OpenableColumns
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.File
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.URL
import java.net.URLDecoder

data class DownloadItem(val id: Long, val name: String, val progress: Float, val state: String, val error: String? = null)

/**
 * Brings music the user has rights to into VEGA's local library:
 *  1. direct HTTP(S) link to an audio file,
 *  2. Wi-Fi transfer from a phone/laptop browser on the same network,
 *  3. import from device storage / USB via the system file picker.
 * It does not download from streaming services.
 */
class MusicDownloader(private val context: Context, private val library: MusicLibrary, private val scope: CoroutineScope) {
    private val _items = MutableStateFlow<List<DownloadItem>>(emptyList())
    val items: StateFlow<List<DownloadItem>> = _items.asStateFlow()
    private val _server = MutableStateFlow<String?>(null)
    /** "http://ip:port" while Wi-Fi transfer is running. */
    val serverUrl: StateFlow<String?> = _server.asStateFlow()
    private var serverJob: Job? = null
    private var socket: ServerSocket? = null

    private fun upsert(i: DownloadItem) = _items.update { l -> (listOf(i) + l.filter { it.id != i.id }).take(20) }

    private fun safeName(raw: String): String {
        val n = raw.substringAfterLast('/').substringBefore('?').replace(Regex("[^\\p{L}\\p{M}\\p{N} ._()-]"), "_").take(120)
        return n.ifBlank { "track-${System.currentTimeMillis()}.mp3" }
    }

    fun downloadUrl(url: String) {
        val id = System.nanoTime()
        scope.launch(Dispatchers.IO) {
            var name = safeName(url)
            upsert(DownloadItem(id, name, 0f, "connecting"))
            runCatching {
                require(url.startsWith("https://") || url.startsWith("http://")) { "Only http(s) links are supported" }
                val c = URL(url).openConnection() as HttpURLConnection
                c.instanceFollowRedirects = true
                c.setRequestProperty("User-Agent", "VEGA-IVI-demo/0.5")
                c.connectTimeout = 10000; c.readTimeout = 20000
                val type = c.contentType ?: ""
                c.getHeaderField("Content-Disposition")?.let { cd -> Regex("filename=\"?([^\";]+)").find(cd)?.groupValues?.get(1)?.let { name = safeName(it) } }
                val ext = name.substringAfterLast('.', "").lowercase()
                require(type.startsWith("audio/") || ext in MusicLibrary.AUDIO_EXT || type == "application/octet-stream") { "Link is not an audio file ($type)" }
                if (ext !in MusicLibrary.AUDIO_EXT) name += when { type.contains("mpeg") -> ".mp3"; type.contains("mp4") || type.contains("aac") -> ".m4a"; else -> ".mp3" }
                val total = c.contentLengthLong
                val target = File(library.dir, name)
                c.inputStream.use { input -> copy(input, target, total) { p -> upsert(DownloadItem(id, name, p, "downloading")) } }
                upsert(DownloadItem(id, name, 1f, "done"))
                library.scan()
            }.onFailure { upsert(DownloadItem(id, name, 0f, "failed", it.message)) }
        }
    }

    fun importUris(uris: List<Uri>) {
        scope.launch(Dispatchers.IO) {
            for (u in uris) {
                val id = System.nanoTime()
                val name = safeName(context.contentResolver.query(u, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c -> if (c.moveToFirst()) c.getString(0) else null } ?: "import.mp3")
                upsert(DownloadItem(id, name, 0f, "importing"))
                runCatching { context.contentResolver.openInputStream(u)!!.use { copy(it, File(library.dir, name), -1) {} } }
                    .onSuccess { upsert(DownloadItem(id, name, 1f, "done")) }
                    .onFailure { upsert(DownloadItem(id, name, 0f, "failed", it.message)) }
            }
            library.scan()
        }
    }

    private fun copy(input: InputStream, target: File, total: Long, progress: (Float) -> Unit) {
        val tmp = File(target.parentFile, target.name + ".part")
        tmp.outputStream().use { out ->
            val buf = ByteArray(64 * 1024); var n: Int; var done = 0L; var last = 0L
            while (input.read(buf).also { n = it } > 0) {
                out.write(buf, 0, n); done += n
                if (total > 0 && done - last > 256 * 1024) { progress(done.toFloat() / total); last = done }
                require(done < 500L * 1024 * 1024) { "File too large" }
            }
        }
        if (target.exists()) target.delete()
        tmp.renameTo(target)
    }

    // ------------------------------------------------------------------ Wi-Fi transfer
    fun startWifiTransfer(port: Int = 8686) {
        if (serverJob?.isActive == true) return
        serverJob = scope.launch(Dispatchers.IO) {
            runCatching {
                val ss = ServerSocket(port); socket = ss
                _server.value = "http://${localIp() ?: "device-ip"}:$port"
                while (isActive) {
                    val s = ss.accept()
                    launch(Dispatchers.IO) { runCatching { serve(s) }; runCatching { s.close() } }
                }
            }.onFailure { _server.value = null }
        }
    }

    fun stopWifiTransfer() { runCatching { socket?.close() }; serverJob?.cancel(); _server.value = null }

    private fun localIp(): String? {
        runCatching {
            @Suppress("DEPRECATION")
            val ip = (context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager).connectionInfo.ipAddress
            if (ip != 0) return "%d.%d.%d.%d".format(ip and 0xff, ip shr 8 and 0xff, ip shr 16 and 0xff, ip shr 24 and 0xff)
        }
        return NetworkInterface.getNetworkInterfaces().toList().flatMap { it.inetAddresses.toList() }
            .firstOrNull { !it.isLoopbackAddress && it is Inet4Address }?.hostAddress
    }

    private fun readLine(input: InputStream): String {
        val sb = StringBuilder(); var c: Int
        while (input.read().also { c = it } != -1) { if (c == '\n'.code) break; if (c != '\r'.code) sb.append(c.toChar()) }
        return sb.toString()
    }

    private fun serve(s: Socket) {
        s.soTimeout = 30000
        val input = BufferedInputStream(s.getInputStream())
        val request = readLine(input)
        val headers = HashMap<String, String>()
        while (true) { val l = readLine(input); if (l.isEmpty()) break; headers[l.substringBefore(':').trim().lowercase()] = l.substringAfter(':').trim() }
        val out = s.getOutputStream()
        fun respond(code: String, body: String) {
            val b = body.toByteArray()
            out.write("HTTP/1.1 $code\r\nContent-Type: text/html; charset=utf-8\r\nContent-Length: ${b.size}\r\nConnection: close\r\n\r\n".toByteArray()); out.write(b); out.flush()
        }
        if (request.startsWith("GET")) { respond("200 OK", PAGE); return }
        if (!request.startsWith("POST")) { respond("405 Method Not Allowed", "Not allowed"); return }
        // Raw single-file upload: the page sends the file body with its name in X-File-Name.
        val len = headers["content-length"]?.toLongOrNull() ?: -1
        val name = safeName(URLDecoder.decode(headers["x-file-name"] ?: "upload.mp3", "UTF-8"))
        if (name.substringAfterLast('.', "").lowercase() !in MusicLibrary.AUDIO_EXT) { respond("415 Unsupported Media Type", "Audio files only"); return }
        if (len <= 0 || len > 500L * 1024 * 1024) { respond("413 Payload Too Large", "Bad size"); return }
        val id = System.nanoTime()
        upsert(DownloadItem(id, name, 0f, "receiving"))
        val limited = object : InputStream() {
            var left = len
            override fun read(): Int = if (left <= 0) -1 else input.read().also { if (it >= 0) left-- }
            override fun read(b: ByteArray, off: Int, l: Int): Int { if (left <= 0) return -1; val n = input.read(b, off, minOf(l.toLong(), left).toInt()); if (n > 0) left -= n; return n }
        }
        copy(limited, File(library.dir, name), len) { p -> upsert(DownloadItem(id, name, p, "receiving")) }
        upsert(DownloadItem(id, name, 1f, "done"))
        scope.launch { library.scan() }
        respond("200 OK", "ok")
    }

    companion object {
        private val PAGE = """
<!doctype html><html><head><meta name="viewport" content="width=device-width,initial-scale=1"><title>Send music to VEGA</title>
<style>body{font-family:system-ui,sans-serif;background:#101216;color:#F1F3F5;max-width:520px;margin:40px auto;padding:0 16px}
h1{font-weight:600;font-size:22px}.box{border:1px dashed #64B6D9;border-radius:12px;padding:28px;text-align:center}
button{background:#64B6D9;color:#101216;border:0;border-radius:8px;padding:12px 18px;font-size:16px;margin-top:16px}
li{margin:6px 0;color:#ADB5BD}</style></head><body><h1>Send music to VEGA</h1>
<p>Choose MP3, M4A, FLAC, OGG or WAV files you own. They are copied to the car's local music library over this Wi-Fi network.</p>
<div class="box"><input id="f" type="file" accept="audio/*" multiple><br><button onclick="go()">Send to car</button></div><ul id="log"></ul>
<script>async function go(){const fs=document.getElementById('f').files;const log=document.getElementById('log');
for(const f of fs){const li=document.createElement('li');li.textContent=f.name+' … sending';log.appendChild(li);
try{const r=await fetch('/upload',{method:'POST',headers:{'X-File-Name':encodeURIComponent(f.name)},body:f});
li.textContent=f.name+(r.ok?' ✓ added':' ✗ '+await r.text());}catch(e){li.textContent=f.name+' ✗ '+e}}}</script></body></html>
        """.trimIndent()
    }
}
