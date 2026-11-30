package com.duyuni.app.util

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale

object AppLanguageManager {

    private const val PREFS_NAME = "dain_language_prefs"
    private const val KEY_LANGUAGE = "selected_language"

    const val LANG_ARABIC = "ar"
    const val LANG_ENGLISH = "en"
    const val LANG_FRENCH = "fr"

    private val _currentLanguage = MutableStateFlow(LANG_ARABIC)
    val currentLanguage: StateFlow<String> = _currentLanguage.asStateFlow()

    fun init(context: Context) {
        val prefs = getPrefs(context)
        val saved = prefs.getString(KEY_LANGUAGE, null)
        val initialLang = saved ?: LANG_ARABIC
        _currentLanguage.value = initialLang
    }

    fun setLanguage(context: Context, langCode: String) {
        val validLang = when (langCode.lowercase()) {
            LANG_ENGLISH -> LANG_ENGLISH
            LANG_FRENCH -> LANG_FRENCH
            else -> LANG_ARABIC
        }
        getPrefs(context).edit().putString(KEY_LANGUAGE, validLang).apply()
        _currentLanguage.value = validLang
    }

    fun getLanguage(context: Context): String {
        return getPrefs(context).getString(KEY_LANGUAGE, _currentLanguage.value) ?: _currentLanguage.value
    }

    fun isRtl(language: String = _currentLanguage.value): Boolean {
        return language == LANG_ARABIC
    }

    private fun getPrefs(context: Context): SharedPreferences {
        return context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }
}
