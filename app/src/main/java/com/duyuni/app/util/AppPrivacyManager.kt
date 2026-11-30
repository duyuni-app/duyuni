package com.duyuni.app.util

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Manages the privacy "eye" toggle preference for hiding monetary amounts on the home screen.
 * Persisted across sessions via SharedPreferences.
 */
object AppPrivacyManager {

    private const val PREFS_NAME = "dain_privacy_prefs"
    private const val KEY_HIDE_MONETARY_AMOUNTS = "hide_monetary_amounts"

    private val _isBalancesHidden = MutableStateFlow(false)
    val isBalancesHidden: StateFlow<Boolean> = _isBalancesHidden.asStateFlow()

    fun init(context: Context) {
        val prefs = getPrefs(context)
        _isBalancesHidden.value = prefs.getBoolean(KEY_HIDE_MONETARY_AMOUNTS, false)
    }

    fun setBalancesHidden(context: Context, hidden: Boolean) {
        getPrefs(context).edit().putBoolean(KEY_HIDE_MONETARY_AMOUNTS, hidden).apply()
        _isBalancesHidden.value = hidden
    }

    fun toggle(context: Context) {
        setBalancesHidden(context, !_isBalancesHidden.value)
    }

    private fun getPrefs(context: Context): SharedPreferences {
        return context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }
}
