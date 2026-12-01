package com.duyuni.app.data

import android.os.SystemClock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class AppLockManager(
    private val store: AppLockStore,
    private val clock: () -> Long = { SystemClock.elapsedRealtime() },
    private val bootCountProvider: () -> Int = { store.getCurrentBootCount() }
) {

    // True when the app should be showing the lock screen.
    private val _isLocked = MutableStateFlow(store.isLocked() || store.isEnabled())
    val isLocked: StateFlow<Boolean> = _isLocked.asStateFlow()

    init {
        if (store.isEnabled()) {
            store.setLocked(true)
            _isLocked.value = true
        }
    }

    // Called when the app goes to background.
    fun onAppBackgrounded() {
        if (!store.isEnabled()) return
        store.setLastBackgroundTimestamp(clock())
        store.setLastBackgroundBootCount(bootCountProvider())
    }

    // Called when the app returns to foreground.
    // isGuest: true if the current session is a guest session.
    fun onAppForegrounded(isGuest: Boolean) {
        if (isGuest) {
            // Guest sessions cannot use App Lock; force-disable.
            store.disable()
            store.setLocked(false)
            _isLocked.value = false
            return
        }
        if (!store.isEnabled()) {
            store.setLocked(false)
            _isLocked.value = false
            return
        }
        if (store.isLocked()) {
            _isLocked.value = true
            return
        }
        val savedBootCount = store.getLastBackgroundBootCount()
        val currentBootCount = bootCountProvider()
        if (savedBootCount != currentBootCount) {
            lockNow()
            return
        }
        val lastBg = store.getLastBackgroundTimestamp()
        val elapsed = clock() - lastBg
        if (lastBg <= 0L || elapsed < 0L || elapsed >= AppLockStore.BACKGROUND_TIMEOUT_MS) {
            lockNow()
        }
    }

    // Called after a successful PIN or account re-auth.
    fun unlock() {
        store.clearFailedAttempts()
        store.clearBackgroundState()
        store.setLocked(false)
        _isLocked.value = false
    }

    // Force lock (e.g., on logout, activity close, or app settings change).
    fun lockNow() {
        store.setLocked(true)
        _isLocked.value = true
    }

    // Called when user is determined to be guest (disable feature entirely).
    fun disableForGuest() {
        store.disable()
        store.setLocked(false)
        _isLocked.value = false
    }
}
