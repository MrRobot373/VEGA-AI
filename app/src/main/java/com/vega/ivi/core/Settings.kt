package com.vega.ivi.core

import android.content.Context
import com.vega.ivi.vehicle.SeedProfiles
import com.vega.ivi.vehicle.VehicleProfile
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.security.MessageDigest

@Serializable enum class ThemeMode { DARK, LIGHT, AUTO }
/**
 * Recogniser language. AUTO listens in Indian English (which also writes Hinglish in Roman letters, the form VEGA
 * understands best) and, on Android 13+, lets the recogniser switch to Hindi. Pure Hindi speakers choose HI.
 */
@Serializable enum class VoiceLang(val label: String, val tag: String) { AUTO("Hindi + English (auto)", "en-IN"), HI("Hindi", "hi-IN"), EN("English (India)", "en-IN") }
@Serializable enum class MusicApp(val label: String) { SPOTIFY("Spotify"), YT_MUSIC("YouTube Music"), YOUTUBE("YouTube"), LOCAL("VEGA Music (local)") }
@Serializable enum class MessagingApp(val label: String) { WHATSAPP("WhatsApp"), TELEGRAM("Telegram"), SMS("SMS") }
@Serializable enum class NavApp(val label: String) { GOOGLE_MAPS("Google Maps (installed app)"), IN_APP("VEGA map") }

/** Customer-facing preferences (System Settings). Vehicle configuration lives in [StudioConfig]. */
@Serializable
data class UserSettings(
    val theme: ThemeMode = ThemeMode.DARK,
    val voiceLang: VoiceLang = VoiceLang.AUTO,
    /** Continuous "Hey VEGA" through Google's recogniser: it restarts every few seconds and most phones beep each time. */
    val wakeWord: Boolean = false,
    val speakReplies: Boolean = true,
    val speechRate: Float = 1.0f,
    val privacyMode: Boolean = false,
    val announceMessages: Boolean = true,
    val confirmBeforeCall: Boolean = true,
    val confirmBeforeMessage: Boolean = true,
    val myMeansDriver: Boolean = true,
    val musicApp: MusicApp = MusicApp.SPOTIFY,
    val videoApp: MusicApp = MusicApp.YOUTUBE,
    val messagingApp: MessagingApp = MessagingApp.WHATSAPP,
    val navApp: NavApp = NavApp.GOOGLE_MAPS,
    val driverName: String = "Driver",
    val homeAddress: String = "",
    val workAddress: String = "",
    val demoLat: Double = 28.6315,
    val demoLon: Double = 77.2167,
    val use24h: Boolean = false,
    val showDemoContacts: Boolean = true,
    val reducedMotion: Boolean = false,
    /** Learned steering-wheel voice key code (0 = the standard voice-assist keys). */
    val voiceKeyCode: Int = 0,
    /** Bumped when a default changes in a way that must reach existing installs (see SettingsStore.migrate). */
    val version: Int = SETTINGS_VERSION,
)

const val SETTINGS_VERSION = 2

/** Protected Master Studio configuration: client profiles and the active one. */
@Serializable
data class StudioConfig(
    val profiles: List<VehicleProfile> = SeedProfiles.list,
    val activeId: String = SeedProfiles.list.first().id,
    val pinHash: String? = null,
    val brandName: String = "VEGA",
) {
    val active get() = profiles.firstOrNull { it.id == activeId } ?: profiles.first()
}

class SettingsStore(private val context: Context) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true; prettyPrint = true }
    private val userFile = File(context.filesDir, "settings.json")
    private val studioFile = File(context.filesDir, "studio.json")

    private val _user = MutableStateFlow((load(userFile) { json.decodeFromString(UserSettings.serializer(), it) } ?: UserSettings()).let(::migrate))

    /**
     * v2 (29 Nov): "Hey VEGA" off by default. Field test: Google's recogniser restarted in a loop and beeped every few
     * seconds, and it held the microphone when the driver pressed the mic button.
     */
    private fun migrate(u: UserSettings): UserSettings = if (u.version >= SETTINGS_VERSION) u else u.copy(wakeWord = false, version = SETTINGS_VERSION)
    val user: StateFlow<UserSettings> = _user.asStateFlow()
    private val _studio = MutableStateFlow(load(studioFile) { json.decodeFromString(StudioConfig.serializer(), it) } ?: StudioConfig())
    val studio: StateFlow<StudioConfig> = _studio.asStateFlow()

    private fun <T> load(f: File, parse: (String) -> T): T? = try { if (f.exists()) parse(f.readText()) else null } catch (_: Exception) { null }

    private fun atomicWrite(f: File, text: String) {
        val tmp = File(f.parentFile, f.name + ".tmp")
        tmp.writeText(text)
        if (!tmp.renameTo(f)) { f.writeText(text); tmp.delete() }
    }

    fun updateUser(f: (UserSettings) -> UserSettings) {
        val v = f(_user.value); _user.value = v
        atomicWrite(userFile, json.encodeToString(UserSettings.serializer(), v))
    }

    fun updateStudio(f: (StudioConfig) -> StudioConfig) {
        val v = f(_studio.value); _studio.value = v
        atomicWrite(studioFile, json.encodeToString(StudioConfig.serializer(), v))
    }

    fun exportStudio(): String = json.encodeToString(StudioConfig.serializer(), _studio.value.copy(pinHash = null))
    fun importStudio(text: String): Result<Unit> = runCatching {
        val cfg = json.decodeFromString(StudioConfig.serializer(), text)
        require(cfg.profiles.isNotEmpty()) { "Package has no vehicle profiles" }
        require(cfg.profiles.map { it.id }.toSet().size == cfg.profiles.size) { "Duplicate profile IDs" }
        updateStudio { cur -> cfg.copy(pinHash = cur.pinHash, activeId = cfg.profiles.firstOrNull { it.id == cfg.activeId }?.id ?: cfg.profiles.first().id) }
    }

    fun resetUser() = updateUser { UserSettings() }

    companion object {
        fun hashPin(pin: String): String {
            val md = MessageDigest.getInstance("SHA-256")
            return md.digest(("vega-studio:" + pin).toByteArray()).joinToString("") { "%02x".format(it) }
        }
    }
}
