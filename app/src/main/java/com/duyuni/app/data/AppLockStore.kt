package com.duyuni.app.data

import android.content.Context
import android.content.SharedPreferences
import android.os.SystemClock
import android.provider.Settings
import java.security.MessageDigest
import java.security.SecureRandom

class AppLockStore(
    context: Context,
    private val elapsedClock: () -> Long = { SystemClock.elapsedRealtime() }
) {

    private val appContext: Context = context.applicationContext

    private val prefs: SharedPreferences =
        appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    companion object {
        private const val PREFS_NAME = "app_lock_prefs"
        private const val KEY_ENABLED = "app_lock_enabled"
        private const val KEY_PIN_HASH = "pin_hash"
        private const val KEY_PIN_SALT = "pin_salt"
        private const val KEY_LAST_BG_TIMESTAMP = "last_background_timestamp"
        private const val KEY_LAST_BG_BOOT_COUNT = "last_background_boot_count"
        private const val KEY_FAILED_ATTEMPTS = "failed_attempts"
        private const val KEY_LOCKOUT_UNTIL = "lockout_until"
        private const val KEY_LOCKOUT_UNTIL_ELAPSED = "lockout_until_elapsed"
        private const val KEY_LOCKOUT_BOOT_COUNT = "lockout_boot_count"
        private const val KEY_IS_LOCKED = "is_locked"

        const val MAX_FAILED_ATTEMPTS = 8
        const val LOCKOUT_DURATION_MS = 30L * 60 * 1000  // 30 minutes
        const val BACKGROUND_TIMEOUT_MS = 60_000L        // 1 minute

        fun hashPin(pin: String, saltHex: String): String {
            val salt = hexToBytes(saltHex)
            val md = MessageDigest.getInstance("SHA-256")
            md.update(salt)
            val digest = md.digest(pin.toByteArray(Charsets.UTF_8))
            return bytesToHex(digest)
        }

        private fun bytesToHex(bytes: ByteArray): String =
            bytes.joinToString("") { "%02x".format(it) }

        private fun hexToBytes(hex: String): ByteArray =
            ByteArray(hex.length / 2) { i ->
                hex.substring(i * 2, i * 2 + 2).toInt(16).toByte()
            }
    }

    // --- Enable/disable ---
    fun isEnabled(): Boolean = prefs.getBoolean(KEY_ENABLED, false)

    fun setPin(pin: String) {
        require(pin.length == 4 && pin.all { it.isDigit() }) { "PIN must be 4 digits" }
        val saltBytes = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val saltHex = bytesToHex(saltBytes)
        val hash = hashPin(pin, saltHex)
        prefs.edit()
            .putString(KEY_PIN_SALT, saltHex)
            .putString(KEY_PIN_HASH, hash)
            .putBoolean(KEY_ENABLED, true)
            .putBoolean(KEY_IS_LOCKED, false)
            .putInt(KEY_FAILED_ATTEMPTS, 0)
            .remove(KEY_LOCKOUT_UNTIL)
            .remove(KEY_LOCKOUT_UNTIL_ELAPSED)
            .remove(KEY_LOCKOUT_BOOT_COUNT)
            .remove(KEY_LAST_BG_TIMESTAMP)
            .remove(KEY_LAST_BG_BOOT_COUNT)
            .commit()
    }

    fun disable() {
        prefs.edit()
            .putBoolean(KEY_ENABLED, false)
            .putBoolean(KEY_IS_LOCKED, false)
            .remove(KEY_PIN_HASH)
            .remove(KEY_PIN_SALT)
            .putInt(KEY_FAILED_ATTEMPTS, 0)
            .remove(KEY_LOCKOUT_UNTIL)
            .remove(KEY_LOCKOUT_UNTIL_ELAPSED)
            .remove(KEY_LOCKOUT_BOOT_COUNT)
            .remove(KEY_LAST_BG_TIMESTAMP)
            .remove(KEY_LAST_BG_BOOT_COUNT)
            .commit()
    }

    fun verifyPin(pin: String): Boolean {
        val saltHex = prefs.getString(KEY_PIN_SALT, null) ?: return false
        val storedHash = prefs.getString(KEY_PIN_HASH, null) ?: return false
        return hashPin(pin, saltHex) == storedHash
    }

    // --- Failed attempts & lockout ---
    fun getFailedAttempts(): Int = prefs.getInt(KEY_FAILED_ATTEMPTS, 0)

    fun getRemainingLockoutMillis(): Long {
        val untilElapsed = prefs.getLong(KEY_LOCKOUT_UNTIL_ELAPSED, 0L)
        if (untilElapsed <= 0L) return 0L
        val nowElapsed = elapsedClock()
        val savedBootCount = prefs.getInt(KEY_LOCKOUT_BOOT_COUNT, -1)
        val currentBootCount = getCurrentBootCount()
        if (savedBootCount != -1 && currentBootCount != -1 && savedBootCount != currentBootCount) {
            // Device rebooted since lockout started: elapsedRealtime reset to 0 at boot.
            // Cap remaining lockout to at most LOCKOUT_DURATION_MS since boot.
            return (LOCKOUT_DURATION_MS - nowElapsed).coerceAtLeast(0L)
        }
        return (untilElapsed - nowElapsed).coerceAtLeast(0L)
    }

    fun getLockoutUntil(): Long {
        val remaining = getRemainingLockoutMillis()
        return if (remaining > 0L) System.currentTimeMillis() + remaining else 0L
    }

    fun isLockedOut(): Boolean = getRemainingLockoutMillis() > 0L

    fun recordFailedAttempt(): Int {
        val attempts = getFailedAttempts() + 1
        val editor = prefs.edit().putInt(KEY_FAILED_ATTEMPTS, attempts)
        if (attempts >= MAX_FAILED_ATTEMPTS) {
            editor.putLong(KEY_LOCKOUT_UNTIL_ELAPSED, elapsedClock() + LOCKOUT_DURATION_MS)
            editor.putInt(KEY_LOCKOUT_BOOT_COUNT, getCurrentBootCount())
        }
        editor.apply()
        return attempts
    }

    fun clearFailedAttempts() {
        prefs.edit()
            .putInt(KEY_FAILED_ATTEMPTS, 0)
            .remove(KEY_LOCKOUT_UNTIL)
            .remove(KEY_LOCKOUT_UNTIL_ELAPSED)
            .remove(KEY_LOCKOUT_BOOT_COUNT)
            .apply()
    }

    // --- Lock state ---
    fun isLocked(): Boolean = prefs.getBoolean(KEY_IS_LOCKED, false)
    fun setLocked(locked: Boolean) {
        prefs.edit().putBoolean(KEY_IS_LOCKED, locked).commit()
    }

    // --- Background timestamp & boot count ---
    fun getLastBackgroundTimestamp(): Long = prefs.getLong(KEY_LAST_BG_TIMESTAMP, 0L)
    fun setLastBackgroundTimestamp(ts: Long) {
        prefs.edit().putLong(KEY_LAST_BG_TIMESTAMP, ts).commit()
    }

    fun getCurrentBootCount(): Int {
        return try {
            Settings.Global.getInt(appContext.contentResolver, Settings.Global.BOOT_COUNT, -1)
        } catch (_: Exception) {
            -1
        }
    }

    fun getLastBackgroundBootCount(): Int = prefs.getInt(KEY_LAST_BG_BOOT_COUNT, -1)
    fun setLastBackgroundBootCount(bootCount: Int) {
        prefs.edit().putInt(KEY_LAST_BG_BOOT_COUNT, bootCount).commit()
    }

    fun clearBackgroundState() {
        prefs.edit()
            .remove(KEY_LAST_BG_TIMESTAMP)
            .remove(KEY_LAST_BG_BOOT_COUNT)
            .commit()
    }

    // --- Reset for account deletion ---
    fun clearAll() {
        prefs.edit().clear().commit()
    }
}
