package com.alqercity.wirelessreceive.security

import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.concurrent.ConcurrentHashMap

sealed interface PinCheckResult {
    data class Success(val rawToken: String, val tokenHash: String) : PinCheckResult
    data class WrongPin(val attemptsRemaining: Int) : PinCheckResult
    data class LockedOut(val remainingMillis: Long) : PinCheckResult
    data object InvalidFormat : PinCheckResult
}

data class LockoutSnapshot(
    val isLockedOut: Boolean,
    val remainingMillis: Long,
    val failedAttempts: Int
)

/**
 * Thread-safe 6-digit PIN manager with constant-time comparison, 5-strike lockout,
 * and SHA-256 session token generation/hashing.
 */
class PinAuthManager(
    private val maxAttempts: Int = DEFAULT_MAX_ATTEMPTS,
    private val lockoutDurationMs: Long = DEFAULT_LOCKOUT_MS,
    private val clock: () -> Long = { System.currentTimeMillis() },
    private val random: SecureRandom = SecureRandom()
) {
    private class AttemptState(
        var failedAttempts: Int = 0,
        var lockedUntilMs: Long = 0L
    )

    private val clientAttempts = ConcurrentHashMap<String, AttemptState>()

    @Volatile
    private var currentPin: String = generateSixDigitPin()

    fun getCurrentPin(): String = currentPin

    /**
     * Generates a brand-new 6-digit PIN and clears all active lockouts.
     */
    @Synchronized
    fun regeneratePin(): String {
        currentPin = generateSixDigitPin()
        clientAttempts.clear()
        return currentPin
    }

    /**
     * Allows tests to inject a deterministic 6-digit PIN.
     */
    @Synchronized
    internal fun setPinForTesting(pin: String) {
        require(pin.length == 6 && pin.all { it.isDigit() }) { "PIN must be 6 digits" }
        currentPin = pin
        clientAttempts.clear()
    }

    @Synchronized
    fun verifyPin(clientKey: String, submittedPin: String): PinCheckResult {
        val now = clock()
        val state = clientAttempts.getOrPut(clientKey) { AttemptState() }

        // Check active lockout first.
        if (state.lockedUntilMs > now) {
            return PinCheckResult.LockedOut(state.lockedUntilMs - now)
        } else if (state.lockedUntilMs != 0L && now >= state.lockedUntilMs) {
            // Cooldown expired — reset attempts cleanly.
            state.failedAttempts = 0
            state.lockedUntilMs = 0L
        }

        val cleaned = submittedPin.trim()
        if (cleaned.length != 6 || !cleaned.all { it.isDigit() }) {
            return PinCheckResult.InvalidFormat
        }

        val matches = MessageDigest.isEqual(
            cleaned.toByteArray(StandardCharsets.UTF_8),
            currentPin.toByteArray(StandardCharsets.UTF_8)
        )

        if (matches) {
            clientAttempts.remove(clientKey)
            val rawToken = generateSessionToken()
            val tokenHash = hashToken(rawToken)
            return PinCheckResult.Success(rawToken = rawToken, tokenHash = tokenHash)
        }

        state.failedAttempts += 1
        return if (state.failedAttempts >= maxAttempts) {
            state.lockedUntilMs = now + lockoutDurationMs
            PinCheckResult.LockedOut(lockoutDurationMs)
        } else {
            PinCheckResult.WrongPin(attemptsRemaining = maxAttempts - state.failedAttempts)
        }
    }

    @Synchronized
    fun getClientLockout(clientKey: String): LockoutSnapshot {
        val now = clock()
        val state = clientAttempts[clientKey] ?: return LockoutSnapshot(false, 0L, 0)
        if (state.lockedUntilMs > now) {
            return LockoutSnapshot(true, state.lockedUntilMs - now, state.failedAttempts)
        }
        if (state.lockedUntilMs != 0L && now >= state.lockedUntilMs) {
            state.failedAttempts = 0
            state.lockedUntilMs = 0L
        }
        return LockoutSnapshot(false, 0L, state.failedAttempts)
    }

    /**
     * Returns the longest active lockout across all clients so the phone UI can show a warning.
     */
    @Synchronized
    fun getGlobalLockoutRemainingMs(): Long {
        val now = clock()
        var maxRemaining = 0L
        val iterator = clientAttempts.entries.iterator()
        while (iterator.hasNext()) {
            val state = iterator.next().value
            if (state.lockedUntilMs > now) {
                val rem = state.lockedUntilMs - now
                if (rem > maxRemaining) maxRemaining = rem
            } else if (state.lockedUntilMs != 0L) {
                iterator.remove()
            }
        }
        return maxRemaining
    }

    fun generateSessionToken(): String {
        val bytes = ByteArray(32)
        random.nextBytes(bytes)
        return bytes.joinToString("") { "%02x".format(it) }
    }

    private fun generateSixDigitPin(): String {
        val value = random.nextInt(1_000_000)
        return value.toString().padStart(6, '0')
    }

    companion object {
        const val DEFAULT_MAX_ATTEMPTS = 5
        const val DEFAULT_LOCKOUT_MS = 5 * 60 * 1000L // 5 minutes

        fun hashToken(rawToken: String): String {
            val digest = MessageDigest.getInstance("SHA-256")
            val bytes = digest.digest(rawToken.toByteArray(StandardCharsets.UTF_8))
            return bytes.joinToString("") { "%02x".format(it) }
        }
    }
}
