package com.vega.engine

import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * The installer PIN that protects the car setup menu.
 *
 * Stored as PBKDF2-SHA256 with a random salt ("pbkdf2$<iterations>$<salt>$<hash>"), never as the PIN.
 * VEGA's older plain SHA-256 value is still accepted once and should then be replaced with [hash].
 * A short PIN can still be guessed by someone who copies the file off the unit; the attempt limit
 * protects the on-screen menu, which is what drivers and passengers can reach.
 */
object InstallerPin {
    private const val ITERATIONS = 60_000
    private val random = SecureRandom()

    fun isValid(pin: String) = pin.length in 4..8 && pin.all(Char::isDigit)

    fun hash(pin: String): String {
        val salt = ByteArray(16).also(random::nextBytes)
        return "pbkdf2\$$ITERATIONS\$${b64(salt)}\$${b64(derive(pin, salt, ITERATIONS))}"
    }

    fun verify(pin: String, stored: String?): Boolean {
        if (stored == null) return false
        val parts = stored.split('$')
        if (parts.size == 4 && parts[0] == "pbkdf2") {
            val expected = Base64.getDecoder().decode(parts[3])
            val actual = derive(pin, Base64.getDecoder().decode(parts[2]), parts[1].toInt())
            return MessageDigest.isEqual(expected, actual)
        }
        return MessageDigest.isEqual(legacy(pin).toByteArray(), stored.toByteArray())
    }

    /** True for a value from VEGA's older scheme: re-save with [hash] after a successful [verify]. */
    fun needsUpgrade(stored: String?) = stored != null && !stored.startsWith("pbkdf2$")

    private fun derive(pin: String, salt: ByteArray, iterations: Int): ByteArray =
        SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
            .generateSecret(PBEKeySpec(pin.toCharArray(), salt, iterations, 256)).encoded

    private fun legacy(pin: String): String = MessageDigest.getInstance("SHA-256")
        .digest(("vega-studio:$pin").toByteArray()).joinToString("") { "%02x".format(it) }

    private fun b64(b: ByteArray) = Base64.getEncoder().withoutPadding().encodeToString(b)
}

/** Wrong-PIN limit: after 5 wrong tries the menu waits 30 s, doubling each further miss (max 15 min). */
class PinAttempts(private val now: () -> Long = System::currentTimeMillis) {
    private var failures = 0
    private var lockedUntil = 0L

    /** Milliseconds until the next try is allowed; 0 means now. */
    fun waitMs(): Long = (lockedUntil - now()).coerceAtLeast(0)

    fun record(success: Boolean) {
        if (success) { failures = 0; lockedUntil = 0; return }
        failures++
        if (failures >= 5) {
            val wait = (30_000L shl (failures - 5).coerceAtMost(5)).coerceAtMost(15 * 60_000L)
            lockedUntil = now() + wait
        }
    }
}
