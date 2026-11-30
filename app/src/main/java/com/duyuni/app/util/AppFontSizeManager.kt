package com.duyuni.app.util

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class AppFontSize(val key: String, val scaleFactor: Float) {
    SMALL("small", 0.85f),
    MEDIUM("medium", 1.0f),
    LARGE("large", 1.15f)
}

/**
 * Manages user-selected typography font scale ("حجم الخط") across the application.
 * Persisted in SharedPreferences so it survives app restarts. Default is MEDIUM ("متوسط").
 */
object AppFontSizeManager {

    private const val PREFS_NAME = "duyuni_font_prefs"
    private const val KEY_FONT_SIZE = "selected_font_size"

    private val _fontSize = MutableStateFlow(AppFontSize.MEDIUM)
    val fontSize: StateFlow<AppFontSize> = _fontSize.asStateFlow()

    fun init(context: Context) {
        val prefs = getPrefs(context)
        val savedKey = prefs.getString(KEY_FONT_SIZE, AppFontSize.MEDIUM.key)
        _fontSize.value = AppFontSize.entries.find { it.key == savedKey } ?: AppFontSize.MEDIUM
    }

    fun setFontSize(context: Context, size: AppFontSize) {
        getPrefs(context).edit().putString(KEY_FONT_SIZE, size.key).apply()
        _fontSize.value = size
    }

    private fun getPrefs(context: Context): SharedPreferences {
        return context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }
}
