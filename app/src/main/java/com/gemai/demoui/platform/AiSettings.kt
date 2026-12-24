package com.gemai.demoui.platform

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.gemai.gemvoice.CloudAi
import com.gemai.gemvoice.GemMode
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Gem's cloud AI settings, entered on the tablet in the hidden Management screen. The API key is encrypted with a key
 * held by the Android Keystore (it never leaves the device's secure hardware) and is never part of the app or the repo.
 */
class AiSettings(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences("gem_ai", Context.MODE_PRIVATE)

    var enabled by mutableStateOf(prefs.getBoolean("enabled", true)); private set
    /** A model saved earlier that is no longer offered gives way to the first one. */
    var model by mutableStateOf(prefs.getString("model", null)?.takeIf { id -> CloudAi.NVIDIA_MODELS.any { it.id == id } } ?: CloudAi.NVIDIA_MODELS.first().id); private set
    /** True when a key is saved; the key itself is only read when a request is made. */
    var hasKey by mutableStateOf(prefs.contains("key")); private set
    /** The last four characters, so the presenter can tell which key is in. */
    var keyHint by mutableStateOf(prefs.getString("hint", "") ?: ""); private set

    /** How Gem understands the driver: built-in engine only, engine plus AI, or AI for everything. */
    var mode by mutableStateOf(prefs.getString("mode", null)?.let { runCatching { GemMode.valueOf(it) }.getOrNull() }
        ?: if (prefs.getBoolean("enabled", true)) GemMode.HYBRID else GemMode.OFFLINE); private set

    init {
        // The fast model with reliable tool use became the default; an earlier saved choice moves to it once.
        if (!prefs.getBoolean("modelV2", false)) { model = CloudAi.NVIDIA_MODELS.first().id; prefs.edit().putString("model", model).putBoolean("modelV2", true).apply() }
    }

    fun chooseMode(m: GemMode) { mode = m; enabled = m != GemMode.OFFLINE; prefs.edit().putString("mode", m.name).putBoolean("enabled", enabled).apply() }

    fun switchEnabled(on: Boolean) { enabled = on; prefs.edit().putBoolean("enabled", on).apply() }
    fun chooseModel(id: String) { model = id; prefs.edit().putString("model", id).apply() }

    /** Models to try in order: the chosen one, then the fastest as a fallback. */
    fun models(): List<String> = (listOf(model) + CloudAi.NVIDIA_MODELS.last().id).distinct()

    fun saveKey(key: String) {
        val k = key.trim()
        if (k.isEmpty()) return
        val c = Cipher.getInstance(AES)
        c.init(Cipher.ENCRYPT_MODE, secret())
        val blob = c.iv + c.doFinal(k.toByteArray())
        prefs.edit().putString("key", Base64.encodeToString(blob, Base64.NO_WRAP)).putString("hint", k.takeLast(4)).apply()
        hasKey = true; keyHint = k.takeLast(4)
    }

    fun clearKey() { prefs.edit().remove("key").remove("hint").apply(); hasKey = false; keyHint = "" }

    /** The decrypted key, or null. Called only off the main thread, right before a request. */
    fun key(): String? = runCatching {
        val blob = Base64.decode(prefs.getString("key", null) ?: return null, Base64.NO_WRAP)
        val c = Cipher.getInstance(AES)
        c.init(Cipher.DECRYPT_MODE, secret(), GCMParameterSpec(128, blob, 0, 12))
        String(c.doFinal(blob, 12, blob.size - 12))
    }.getOrNull()

    private fun secret(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getEntry(ALIAS, null) as? KeyStore.SecretKeyEntry)?.let { return it.secretKey }
        val g = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        g.init(KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).setKeySize(256).build())
        return g.generateKey()
    }

    private companion object {
        const val ALIAS = "gem_ai_key"
        const val AES = "AES/GCM/NoPadding"
    }
}
