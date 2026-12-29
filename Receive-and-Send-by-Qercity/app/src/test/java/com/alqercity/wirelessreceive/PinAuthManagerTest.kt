package com.alqercity.wirelessreceive

import com.alqercity.wirelessreceive.security.PinAuthManager
import com.alqercity.wirelessreceive.security.PinCheckResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PinAuthManagerTest {

    @Test
    fun `generates valid 6 digit pin and accepts exact match`() {
        val manager = PinAuthManager()
        val pin = manager.getCurrentPin()
        assertEquals(6, pin.length)
        assertTrue(pin.all { it.isDigit() })

        val result = manager.verifyPin("192.168.1.10", pin)
        assertTrue(result is PinCheckResult.Success)
        val success = result as PinCheckResult.Success
        assertEquals(64, success.rawToken.length)
        assertEquals(PinAuthManager.hashToken(success.rawToken), success.tokenHash)
    }

    @Test
    fun `locks client after 5 wrong pins and blocks even correct pin during cooldown`() {
        var now = 1_000_000L
        val manager = PinAuthManager(
            maxAttempts = 5,
            lockoutDurationMs = 5 * 60 * 1000L,
            clock = { now }
        )
        manager.setPinForTesting("123456")

        // First 4 wrong attempts decrement remaining counter.
        for (attempt in 1..4) {
            val res = manager.verifyPin("192.168.1.50", "000000")
            assertTrue(res is PinCheckResult.WrongPin)
            assertEquals(5 - attempt, (res as PinCheckResult.WrongPin).attemptsRemaining)
        }

        // 5th wrong attempt triggers 5-minute lockout.
        val fifth = manager.verifyPin("192.168.1.50", "000000")
        assertTrue(fifth is PinCheckResult.LockedOut)
        assertEquals(5 * 60 * 1000L, (fifth as PinCheckResult.LockedOut).remainingMillis)
        assertTrue(manager.getClientLockout("192.168.1.50").isLockedOut)

        // Even the correct PIN is blocked while locked out.
        now += 60_000L
        val blocked = manager.verifyPin("192.168.1.50", "123456")
        assertTrue(blocked is PinCheckResult.LockedOut)
        assertEquals(4 * 60 * 1000L, (blocked as PinCheckResult.LockedOut).remainingMillis)

        // Another client IP is unaffected.
        val otherClient = manager.verifyPin("192.168.1.51", "123456")
        assertTrue(otherClient is PinCheckResult.Success)

        // After cooldown expires, correct PIN succeeds cleanly.
        now += 4 * 60 * 1000L
        assertFalse(manager.getClientLockout("192.168.1.50").isLockedOut)
        val afterCooldown = manager.verifyPin("192.168.1.50", "123456")
        assertTrue(afterCooldown is PinCheckResult.Success)
    }

    @Test
    fun `regenerate pin clears active lockout and rejects old pin`() {
        val manager = PinAuthManager(maxAttempts = 5, lockoutDurationMs = 300_000L)
        manager.setPinForTesting("654321")

        repeat(5) {
            manager.verifyPin("192.168.1.20", "111111")
        }
        assertTrue(manager.getGlobalLockoutRemainingMs() > 0L)

        val newPin = manager.regeneratePin()
        assertEquals(0L, manager.getGlobalLockoutRemainingMs())
        assertEquals(6, newPin.length)
        assertNotEquals("111111", newPin)
        assertTrue(manager.verifyPin("192.168.1.20", newPin) is PinCheckResult.Success)
    }

    @Test
    fun `invalid format does not count as valid pin`() {
        val manager = PinAuthManager()
        manager.setPinForTesting("123456")
        assertTrue(manager.verifyPin("10.0.0.2", "12a456") is PinCheckResult.InvalidFormat)
        assertTrue(manager.verifyPin("10.0.0.2", "12345") is PinCheckResult.InvalidFormat)
        assertEquals(0, manager.getClientLockout("10.0.0.2").failedAttempts)
    }
}
