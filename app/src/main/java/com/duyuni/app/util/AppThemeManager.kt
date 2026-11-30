package com.duyuni.app.util

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Manages explicit Light/Dark theme selection independently of system theme.
 * The theme is controlled strictly by user preference within the app and persisted across restarts.
 */
object AppThemeManager {

    private const val PREFS_NAME = "dain_theme_prefs"
    private const val KEY_DARK_MODE = "is_dark_mode"

    private val _isDarkMode = MutableStateFlow(false)
    val isDarkMode: StateFlow<Boolean> = _isDarkMode.asStateFlow()

    fun init(context: Context) {
        val prefs = getPrefs(context)
        // Default to Light Mode (false) unless explicitly saved by the user
        _isDarkMode.value = prefs.getBoolean(KEY_DARK_MODE, false)
    }

    fun setDarkMode(context: Context, darkMode: Boolean) {
        getPrefs(context).edit().putBoolean(KEY_DARK_MODE, darkMode).apply()
        _isDarkMode.value = darkMode
    }

    private fun getPrefs(context: Context): SharedPreferences {
        return context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }
}
