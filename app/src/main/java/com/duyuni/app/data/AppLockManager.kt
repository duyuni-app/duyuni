package com.duyuni.app.data

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class AppLockManager(
    private val store: AppLockStore,
    private val clock: () -> Long = { System.currentTimeMillis() }
) {

    // True when the app should be showing the lock screen.
    private val _isLocked = MutableStateFlow(false)
    val isLocked: StateFlow<Boolean> = _isLocked.asStateFlow()

    // Called when the app goes to background.
    fun onAppBackgrounded() {
        if (!store.isEnabled()) return
        store.setLastBackgroundTimestamp(clock())
    }

    // Called when the app returns to foreground.
    // isGuest: true if the current session is a guest session.
    fun onAppForegrounded(isGuest: Boolean) {
        if (!store.isEnabled()) {
            _isLocked.value = false
            return
        }
        if (isGuest) {
            // Guest sessions cannot use App Lock; force-disable.
            store.disable()
            _isLocked.value = false
            return
        }
        val elapsed = clock() - store.getLastBackgroundTimestamp()
        if (elapsed >= AppLockStore.BACKGROUND_TIMEOUT_MS) {
            _isLocked.value = true
        }
    }

    // Called after a successful PIN or account re-auth.
    fun unlock() {
        store.clearFailedAttempts()
        _isLocked.value = false
    }

    // Force lock (e.g., on logout or app settings change).
    fun lockNow() {
        _isLocked.value = true
    }

    // Called when user is determined to be guest (disable feature entirely).
    fun disableForGuest() {
        store.disable()
        _isLocked.value = false
    }
}
