package com.duyuni.app.util

import android.content.Context
import kotlin.math.min

object TrustedClock {
    private const val PREFS_NAME = "trusted_clock_prefs"
    private const val KEY_OFFSET_MS = "server_clock_offset_ms"
    private const val KEY_HAS_OFFSET = "has_server_clock_offset"

    const val MAX_CLOCK_SKEW_MS = 5L * 60L * 1000L // 5 minutes
    const val MAX_CALIBRATION_RTT_MS = 5_000L // 5 seconds

    @Volatile
    internal var systemTimeProvider: () -> Long = { System.currentTimeMillis() }

    fun getOffsetMs(context: Context): Long {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return if (prefs.getBoolean(KEY_HAS_OFFSET, false)) {
            prefs.getLong(KEY_OFFSET_MS, 0L)
        } else {
            0L
        }
    }

    fun hasServerOffset(context: Context): Boolean {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getBoolean(KEY_HAS_OFFSET, false)
    }

    fun updateFromServerTime(
        context: Context,
        serverTimeMs: Long,
        localTimeMs: Long = systemTimeProvider(),
        roundTripMs: Long = 0L
    ): Long {
        if (serverTimeMs <= 0L || roundTripMs < 0L || roundTripMs > MAX_CALIBRATION_RTT_MS) {
            return getOffsetMs(context)
        }
        val offset = serverTimeMs - localTimeMs
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putLong(KEY_OFFSET_MS, offset)
            .putBoolean(KEY_HAS_OFFSET, true)
            .apply()
        return offset
    }

    fun now(context: Context): Long {
        return systemTimeProvider() + getOffsetMs(context)
    }

    fun sanitizeRemoteTimestamp(
        remoteUpdatedAt: Long,
        currentServerTimeMs: Long,
        remoteServerUpdatedAtMs: Long? = null
    ): Long {
        if (remoteUpdatedAt <= currentServerTimeMs + MAX_CLOCK_SKEW_MS) {
            return remoteUpdatedAt
        }
        val clamped = if (remoteServerUpdatedAtMs != null && remoteServerUpdatedAtMs > 0L) {
            min(currentServerTimeMs, remoteServerUpdatedAtMs)
        } else {
            currentServerTimeMs
        }
        return clamped.coerceAtLeast(0L)
    }

    internal fun clearForTesting(context: Context) {
        systemTimeProvider = { System.currentTimeMillis() }
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()
    }
}
