package com.duyuni.app.data

import android.content.Context
import android.content.SharedPreferences
import android.os.SystemClock
import android.provider.Settings
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.security.KeyStore
import java.security.MessageDigest
import java.security.NoSuchAlgorithmException
import java.security.SecureRandom
import javax.crypto.KeyGenerator
import javax.crypto.Mac
import javax.crypto.SecretKey
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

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
        private const val KEY_OWNER_UID = "app_lock_owner_uid"

        private const val KEYSTORE_PROVIDER = "AndroidKeyStore"
        private const val KEYSTORE_ALIAS = "duyuni_app_lock_hmac_key"
        private const val HASH_PREFIX_KEYSTORE_HMAC = "ks_hmac_v2:"
        private const val HASH_PREFIX_PBKDF2_SHA256 = "pbkdf2_sha256_v2:"
        private const val HASH_PREFIX_PBKDF2_SHA1 = "pbkdf2_sha1_v2:"
        private const val PBKDF2_ITERATIONS = 120_000
        private const val PBKDF2_KEY_LENGTH_BITS = 256

        const val MAX_FAILED_ATTEMPTS = 8
        const val LOCKOUT_DURATION_MS = 30L * 60 * 1000  // 30 minutes
        const val BACKGROUND_TIMEOUT_MS = 60_000L        // 1 minute

        fun hashPin(pin: String, saltHex: String): String {
            val salt = hexToBytes(saltHex)
            return bytesToHex(derivePbkdf2WithSha256OrSha1(pin, salt).first)
        }

        internal fun legacySha256HashPin(pin: String, saltHex: String): String {
            val salt = hexToBytes(saltHex)
            val md = MessageDigest.getInstance("SHA-256")
            md.update(salt)
            val digest = md.digest(pin.toByteArray(Charsets.UTF_8))
            return bytesToHex(digest)
        }

        private fun derivePbkdf2Bytes(pin: String, salt: ByteArray, algorithm: String): ByteArray {
            val spec = PBEKeySpec(pin.toCharArray(), salt, PBKDF2_ITERATIONS, PBKDF2_KEY_LENGTH_BITS)
            return try {
                SecretKeyFactory.getInstance(algorithm).generateSecret(spec).encoded
            } finally {
                spec.clearPassword()
            }
        }

        private fun derivePbkdf2WithSha256OrSha1(pin: String, salt: ByteArray): Pair<ByteArray, String> {
            return try {
                derivePbkdf2Bytes(pin, salt, "PBKDF2WithHmacSHA256") to HASH_PREFIX_PBKDF2_SHA256
            } catch (_: NoSuchAlgorithmException) {
                derivePbkdf2Bytes(pin, salt, "PBKDF2WithHmacSHA1") to HASH_PREFIX_PBKDF2_SHA1
            }
        }

        private fun constantTimeEquals(a: String, b: String): Boolean =
            MessageDigest.isEqual(a.toByteArray(Charsets.UTF_8), b.toByteArray(Charsets.UTF_8))

        private fun bytesToHex(bytes: ByteArray): String =
            bytes.joinToString("") { "%02x".format(it) }

        private fun hexToBytes(hex: String): ByteArray {
            require(hex.length % 2 == 0) { "Invalid hex length" }
            return ByteArray(hex.length / 2) { i ->
                hex.substring(i * 2, i * 2 + 2).toInt(16).toByte()
            }
        }
    }

    internal var testKeystoreMacSigner: ((saltBytes: ByteArray, inputBytes: ByteArray) -> ByteArray?)? = null

    private fun getOrCreateKeystoreHmacKey(createIfMissing: Boolean): SecretKey? {
        return try {
            val keyStore = KeyStore.getInstance(KEYSTORE_PROVIDER).apply { load(null) }
            if (keyStore.containsAlias(KEYSTORE_ALIAS)) {
                (keyStore.getEntry(KEYSTORE_ALIAS, null) as? KeyStore.SecretKeyEntry)?.secretKey
                    ?: keyStore.getKey(KEYSTORE_ALIAS, null) as? SecretKey
            } else if (createIfMissing) {
                val keyGenerator = KeyGenerator.getInstance(
                    KeyProperties.KEY_ALGORITHM_HMAC_SHA256,
                    KEYSTORE_PROVIDER
                )
                val spec = KeyGenParameterSpec.Builder(
                    KEYSTORE_ALIAS,
                    KeyProperties.PURPOSE_SIGN
                )
                    .setDigests(KeyProperties.DIGEST_SHA256)
                    .build()
                keyGenerator.init(spec)
                keyGenerator.generateKey()
            } else {
                null
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun signWithKeystoreHmac(saltBytes: ByteArray, inputBytes: ByteArray, createIfMissing: Boolean): ByteArray? {
        testKeystoreMacSigner?.let { signer ->
            return signer(saltBytes, inputBytes)
        }
        val secretKey = getOrCreateKeystoreHmacKey(createIfMissing) ?: return null
        return try {
            val mac = Mac.getInstance("HmacSHA256")
            mac.init(secretKey)
            mac.update(saltBytes)
            mac.doFinal(inputBytes)
        } catch (_: Exception) {
            null
        }
    }

    private fun computeStoredPinHash(pin: String, saltHex: String): String {
        val saltBytes = hexToBytes(saltHex)
        val (stretchedBytes, pbkdf2Prefix) = derivePbkdf2WithSha256OrSha1(pin, saltBytes)
        val keystoreMac = signWithKeystoreHmac(saltBytes, stretchedBytes, createIfMissing = true)
        return if (keystoreMac != null) {
            "$HASH_PREFIX_KEYSTORE_HMAC${bytesToHex(keystoreMac)}"
        } else {
            "$pbkdf2Prefix${bytesToHex(stretchedBytes)}"
        }
    }

    // --- Owner binding ---
    fun getOwnerUid(): String? = prefs.getString(KEY_OWNER_UID, null)?.takeIf { it.isNotBlank() }

    fun setOwnerUid(uid: String?) {
        val editor = prefs.edit()
        if (uid.isNullOrBlank()) {
            editor.remove(KEY_OWNER_UID)
        } else {
            editor.putString(KEY_OWNER_UID, uid)
        }
        editor.commit()
    }

    // --- Enable/disable ---
    fun isEnabled(): Boolean = prefs.getBoolean(KEY_ENABLED, false)

    suspend fun setPin(pin: String, ownerUid: String? = null) {
        require(pin.length == 4 && pin.all { it.isDigit() }) { "PIN must be 4 digits" }
        val (saltHex, hash) = withContext(Dispatchers.Default) {
            val saltBytes = ByteArray(16).also { SecureRandom().nextBytes(it) }
            val generatedSaltHex = bytesToHex(saltBytes)
            val computedHash = computeStoredPinHash(pin, generatedSaltHex)
            generatedSaltHex to computedHash
        }
        withContext(Dispatchers.IO) {
            val editor = prefs.edit()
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
            if (!ownerUid.isNullOrBlank()) {
                editor.putString(KEY_OWNER_UID, ownerUid)
            }
            editor.commit()
        }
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
            .remove(KEY_OWNER_UID)
            .apply()
    }

    suspend fun verifyPin(pin: String): Boolean {
        val (saltHex, storedHash) = withContext(Dispatchers.IO) {
            prefs.getString(KEY_PIN_SALT, null) to prefs.getString(KEY_PIN_HASH, null)
        }
        if (saltHex.isNullOrBlank() || storedHash.isNullOrBlank()) return false
        val saltBytes = try {
            hexToBytes(saltHex)
        } catch (_: Exception) {
            return false
        }

        val (matches, upgradedHash) = withContext(Dispatchers.Default) {
            when {
                storedHash.startsWith(HASH_PREFIX_KEYSTORE_HMAC) -> {
                    val expectedHex = storedHash.removePrefix(HASH_PREFIX_KEYSTORE_HMAC)
                    val stretchedBytes = derivePbkdf2WithSha256OrSha1(pin, saltBytes).first
                    val actualMac = signWithKeystoreHmac(saltBytes, stretchedBytes, createIfMissing = false)
                        ?: return@withContext false to null
                    constantTimeEquals(bytesToHex(actualMac), expectedHex) to null
                }
                storedHash.startsWith(HASH_PREFIX_PBKDF2_SHA256) -> {
                    val expectedHex = storedHash.removePrefix(HASH_PREFIX_PBKDF2_SHA256)
                    val actualBytes = derivePbkdf2Bytes(pin, saltBytes, "PBKDF2WithHmacSHA256")
                    constantTimeEquals(bytesToHex(actualBytes), expectedHex) to null
                }
                storedHash.startsWith(HASH_PREFIX_PBKDF2_SHA1) -> {
                    val expectedHex = storedHash.removePrefix(HASH_PREFIX_PBKDF2_SHA1)
                    val actualBytes = derivePbkdf2Bytes(pin, saltBytes, "PBKDF2WithHmacSHA1")
                    constantTimeEquals(bytesToHex(actualBytes), expectedHex) to null
                }
                else -> {
                    // Legacy salted SHA-256 hash: verify in constant time and upgrade storage format on match
                    val legacyMatch = constantTimeEquals(legacySha256HashPin(pin, saltHex), storedHash)
                    val upgrade = if (legacyMatch) computeStoredPinHash(pin, saltHex) else null
                    legacyMatch to upgrade
                }
            }
        }
        if (matches && upgradedHash != null) {
            withContext(Dispatchers.IO) {
                prefs.edit().putString(KEY_PIN_HASH, upgradedHash).commit()
            }
        }
        return matches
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
        prefs.edit().putBoolean(KEY_IS_LOCKED, locked).apply()
    }

    // --- Background timestamp & boot count ---
    fun getLastBackgroundTimestamp(): Long = prefs.getLong(KEY_LAST_BG_TIMESTAMP, 0L)
    fun setLastBackgroundTimestamp(ts: Long) {
        prefs.edit().putLong(KEY_LAST_BG_TIMESTAMP, ts).apply()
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
        prefs.edit().putInt(KEY_LAST_BG_BOOT_COUNT, bootCount).apply()
    }

    fun clearBackgroundState() {
        prefs.edit()
            .remove(KEY_LAST_BG_TIMESTAMP)
            .remove(KEY_LAST_BG_BOOT_COUNT)
            .apply()
    }

    // --- Reset for account deletion ---
    fun clearAll() {
        prefs.edit().clear().commit()
    }
}
