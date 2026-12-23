package com.kirin.desktop.security

import com.kirin.desktop.data.AppPaths
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@Serializable
data class DesktopSecuritySettings(
    val securityEnabled: Boolean = false,
    val pinSalt: String = "",
    val pinHash: String = "",
    val pinIterations: Int = DesktopSecurityStore.PBKDF2_ITERATIONS,
    val requireAuthOnLaunch: Boolean = true,
    val authTimeoutMinutes: Int = 5,
    val lastAuthenticatedAt: Long = 0L,
) {
    fun hasPin(): Boolean = pinSalt.isNotBlank() && pinHash.isNotBlank()

    fun requiresAuthentication(now: Long): Boolean {
        if (!securityEnabled || !requireAuthOnLaunch || !hasPin()) return false
        if (lastAuthenticatedAt <= 0L || authTimeoutMinutes == 0 || now < lastAuthenticatedAt) return true
        return now - lastAuthenticatedAt >= authTimeoutMinutes.coerceIn(0, 30) * 60_000L
    }
}

class DesktopSecurityStore(
    private val dataDirectory: Path = AppPaths.dataDirectory(),
) {
    private val file = dataDirectory.resolve("security.json")
    private val json = Json {
        ignoreUnknownKeys = true
        prettyPrint = true
        encodeDefaults = true
    }

    fun load(): DesktopSecuritySettings {
        val restored = runCatching {
            if (!Files.isRegularFile(file)) return@runCatching null
            json.decodeFromString<DesktopSecuritySettings>(Files.readString(file))
        }.getOrNull() ?: DesktopSecuritySettings()
        val safe = restored.copy(
            pinIterations = restored.pinIterations.coerceIn(MIN_ITERATIONS, MAX_ITERATIONS),
            authTimeoutMinutes = restored.authTimeoutMinutes.takeIf { it in ALLOWED_TIMEOUTS } ?: 5,
        )
        return if (safe.securityEnabled && !safe.hasPin()) safe.copy(securityEnabled = false) else safe
    }

    fun save(settings: DesktopSecuritySettings) {
        require(settings.authTimeoutMinutes in ALLOWED_TIMEOUTS) { "Unsupported authentication timeout." }
        require(!settings.securityEnabled || settings.hasPin()) { "Set a PIN before enabling app lock." }
        writeAtomically(json.encodeToString(settings))
    }

    fun withPin(settings: DesktopSecuritySettings, pin: String): DesktopSecuritySettings {
        require(isValidPin(pin)) { "PIN must contain exactly four digits." }
        val salt = ByteArray(SALT_BYTES).also(random::nextBytes)
        val hash = derive(pin, salt, PBKDF2_ITERATIONS)
        return settings.copy(
            pinSalt = Base64.getEncoder().encodeToString(salt),
            pinHash = Base64.getEncoder().encodeToString(hash),
            pinIterations = PBKDF2_ITERATIONS,
        )
    }

    fun verifyPin(settings: DesktopSecuritySettings, pin: String): Boolean {
        if (!isValidPin(pin) || !settings.hasPin()) return false
        if (settings.pinIterations !in MIN_ITERATIONS..MAX_ITERATIONS) return false
        return runCatching {
            val salt = Base64.getDecoder().decode(settings.pinSalt)
            val expected = Base64.getDecoder().decode(settings.pinHash)
            if (salt.size != SALT_BYTES || expected.size != HASH_BYTES) return@runCatching false
            MessageDigest.isEqual(derive(pin, salt, settings.pinIterations), expected)
        }.getOrDefault(false)
    }

    private fun writeAtomically(content: String) {
        Files.createDirectories(dataDirectory)
        val temporary = Files.createTempFile(dataDirectory, "security-", ".tmp")
        try {
            Files.writeString(temporary, content)
            try {
                Files.move(temporary, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
            } catch (_: AtomicMoveNotSupportedException) {
                Files.move(temporary, file, StandardCopyOption.REPLACE_EXISTING)
            }
        } finally {
            Files.deleteIfExists(temporary)
        }
    }

    private fun derive(pin: String, salt: ByteArray, iterations: Int): ByteArray {
        val password = pin.toCharArray()
        val spec = PBEKeySpec(password, salt, iterations, HASH_BYTES * 8)
        return try {
            SecretKeyFactory.getInstance(PBKDF2_ALGORITHM).generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
            password.fill('\u0000')
        }
    }

    companion object {
        const val PBKDF2_ITERATIONS = 200_000
        private const val MIN_ITERATIONS = 100_000
        private const val MAX_ITERATIONS = 500_000
        private const val PBKDF2_ALGORITHM = "PBKDF2WithHmacSHA256"
        private const val SALT_BYTES = 16
        private const val HASH_BYTES = 32
        private val random = SecureRandom()
        val ALLOWED_TIMEOUTS = setOf(0, 1, 5, 15, 30)

        fun isValidPin(pin: String): Boolean = pin.length == 4 && pin.all { it in '0'..'9' }
    }
}
