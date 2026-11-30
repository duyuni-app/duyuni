package com.duyuni.app.data

import android.content.Context
import android.content.SharedPreferences

class UpdatePostponeStore(context: Context) {

    private val prefs: SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    companion object {
        private const val PREFS_NAME = "update_prefs"
        private const val KEY_LAST_POSTPONED_VERSION = "last_postponed_version_tag"
        private const val KEY_LAST_POSTPONED_TIMESTAMP = "last_postponed_timestamp"
        const val POSTPONE_DURATION_MS = 3L * 24 * 60 * 60 * 1000 // 3 days in milliseconds
    }

    fun getLastPostponedVersion(): String? {
        return prefs.getString(KEY_LAST_POSTPONED_VERSION, null)
    }

    fun setLastPostponedVersion(version: String) {
        prefs.edit().putString(KEY_LAST_POSTPONED_VERSION, version).apply()
    }

    fun getLastPostponedTimestamp(): Long {
        return prefs.getLong(KEY_LAST_POSTPONED_TIMESTAMP, 0L)
    }

    fun setLastPostponedTimestamp(timestamp: Long) {
        prefs.edit().putLong(KEY_LAST_POSTPONED_TIMESTAMP, timestamp).apply()
    }

    fun shouldShowDialog(latestVersionTag: String, now: Long = System.currentTimeMillis()): Boolean {
        val lastVersion = getLastPostponedVersion()
        if (lastVersion == null || lastVersion != latestVersionTag) {
            return true
        }
        val lastTimestamp = getLastPostponedTimestamp()
        return (now - lastTimestamp) >= POSTPONE_DURATION_MS
    }
}
