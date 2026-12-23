package com.kirin.desktop.security

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

class DesktopSecurityController(
    private val store: DesktopSecurityStore = DesktopSecurityStore(),
    private val clock: () -> Long = System::currentTimeMillis,
) {
    var settings by mutableStateOf(store.load())
        private set
    var isUnlocked by mutableStateOf(!settings.requiresAuthentication(clock()))
        private set
    var message by mutableStateOf<String?>(null)
        private set

    private var failedAttempts = 0
    private var blockedUntil = 0L

    fun unlock(pin: String): Boolean {
        val now = clock()
        if (now < blockedUntil) {
            message = "Too many incorrect attempts. Try again in ${(blockedUntil - now + 999) / 1_000} seconds."
            return false
        }
        if (!store.verifyPin(settings, pin)) {
            failedAttempts++
            message = if (failedAttempts >= MAX_FAILED_ATTEMPTS) {
                failedAttempts = 0
                blockedUntil = now + LOCKOUT_MILLIS
                "Too many incorrect attempts. Unlock is paused for 30 seconds."
            } else {
                "Incorrect PIN. ${MAX_FAILED_ATTEMPTS - failedAttempts} attempts remain before a short lockout."
            }
            return false
        }
        val saved = persist(settings.copy(lastAuthenticatedAt = now))
        if (saved) {
            failedAttempts = 0
            blockedUntil = 0L
            isUnlocked = true
        }
        return saved
    }

    fun enableWithPin(pin: String, confirmation: String): Boolean {
        val base = if (settings.hasPin()) {
            if (!store.verifyPin(settings, pin)) {
                message = "The current PIN is incorrect."
                return false
            }
            settings
        } else {
            if (!DesktopSecurityStore.isValidPin(pin)) {
                message = "Create a four-digit PIN."
                return false
            }
            if (pin != confirmation) {
                message = "The PIN entries do not match."
                return false
            }
            store.withPin(settings, pin)
        }
        val saved = persist(base.copy(
            securityEnabled = true,
            requireAuthOnLaunch = true,
            lastAuthenticatedAt = clock(),
        ))
        if (saved) {
            isUnlocked = true
            message = "App lock enabled."
        }
        return saved
    }

    fun changePin(currentPin: String, newPin: String, confirmation: String): Boolean {
        if (!store.verifyPin(settings, currentPin)) {
            message = "The current PIN is incorrect."
            return false
        }
        if (!DesktopSecurityStore.isValidPin(newPin)) {
            message = "The new PIN must contain exactly four digits."
            return false
        }
        if (newPin != confirmation) {
            message = "The new PIN entries do not match."
            return false
        }
        val saved = persist(store.withPin(settings.copy(lastAuthenticatedAt = clock()), newPin))
        if (saved) message = "PIN updated."
        return saved
    }

    fun disable(pin: String): Boolean {
        if (!store.verifyPin(settings, pin)) {
            message = "The current PIN is incorrect."
            return false
        }
        val saved = persist(settings.copy(securityEnabled = false, lastAuthenticatedAt = 0L))
        if (saved) {
            isUnlocked = true
            message = "App lock disabled."
        }
        return saved
    }

    fun reset(pin: String): Boolean {
        if (!store.verifyPin(settings, pin)) {
            message = "The current PIN is incorrect."
            return false
        }
        val saved = persist(DesktopSecuritySettings())
        if (saved) {
            isUnlocked = true
            failedAttempts = 0
            blockedUntil = 0L
            message = "App lock settings reset."
        }
        return saved
    }

    fun setRequireAuthOnLaunch(enabled: Boolean): Boolean = persist(
        settings.copy(
            requireAuthOnLaunch = enabled,
            lastAuthenticatedAt = if (enabled) clock() else settings.lastAuthenticatedAt,
        ),
    )

    fun setAuthTimeout(minutes: Int): Boolean {
        if (minutes !in DesktopSecurityStore.ALLOWED_TIMEOUTS) {
            message = "Choose a supported authentication timeout."
            return false
        }
        return persist(settings.copy(authTimeoutMinutes = minutes, lastAuthenticatedAt = clock()))
    }

    fun clearMessage() {
        message = null
    }

    private fun persist(updated: DesktopSecuritySettings): Boolean = runCatching {
        store.save(updated)
    }.fold(
        onSuccess = {
            settings = updated
            message = null
            true
        },
        onFailure = { error ->
            message = "Could not save security settings: " + (error.message ?: "unknown error")
            false
        },
    )

    companion object {
        private const val MAX_FAILED_ATTEMPTS = 5
        private const val LOCKOUT_MILLIS = 30_000L
        val TIMEOUT_OPTIONS = listOf(0, 1, 5, 15, 30)
    }
}
