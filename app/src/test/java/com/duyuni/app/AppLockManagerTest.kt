package com.duyuni.app

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.duyuni.app.data.AppLockManager
import com.duyuni.app.data.AppLockStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE)
class AppLockManagerTest {

    private lateinit var context: Context
    private lateinit var store: AppLockStore
    private var currentTime = 1_000_000_000L
    private lateinit var manager: AppLockManager

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        store = AppLockStore(context)
        store.clearAll()
        currentTime = 1_000_000_000L
        manager = AppLockManager(store, clock = { currentTime })
    }

    @Test
    fun whenStoreDisabledOnAppForegroundedNeverLocks() {
        assertFalse(store.isEnabled())
        store.setLastBackgroundTimestamp(currentTime - 120_000L) // 2 minutes ago

        manager.onAppForegrounded(isGuest = false)

        assertFalse(manager.isLocked.value)
    }

    @Test
    fun whenEnabledAndElapsedLessThan60sStaysUnlocked() {
        store.setPin("1234")
        assertTrue(store.isEnabled())

        manager.onAppBackgrounded()
        assertEquals(currentTime, store.getLastBackgroundTimestamp())

        // Advance time by 30 seconds (< 60s timeout)
        currentTime += 30_000L

        manager.onAppForegrounded(isGuest = false)

        assertFalse(manager.isLocked.value)
    }

    @Test
    fun whenEnabledAndElapsedAtLeast60sLocks() {
        store.setPin("1234")
        assertTrue(store.isEnabled())

        manager.onAppBackgrounded()
        assertEquals(currentTime, store.getLastBackgroundTimestamp())

        // Advance time by 60 seconds (>= 60s timeout)
        currentTime += 60_000L

        manager.onAppForegrounded(isGuest = false)

        assertTrue(manager.isLocked.value)
    }

    @Test
    fun guestSessionForcesDisableAndKeepsUnlocked() {
        store.setPin("1234")
        assertTrue(store.isEnabled())

        // Advance time by 5 minutes
        store.setLastBackgroundTimestamp(currentTime)
        currentTime += 300_000L

        manager.onAppForegrounded(isGuest = true)

        assertFalse(manager.isLocked.value)
        assertFalse(store.isEnabled())
    }

    @Test
    fun unlockClearsFailedAttemptsAndSetsIsLockedFalse() {
        store.setPin("1234")
        store.recordFailedAttempt()
        store.recordFailedAttempt()
        assertEquals(2, store.getFailedAttempts())

        manager.lockNow()
        assertTrue(manager.isLocked.value)

        manager.unlock()

        assertFalse(manager.isLocked.value)
        assertEquals(0, store.getFailedAttempts())
    }

    @Test
    fun lockNowForcesLockState() {
        assertFalse(manager.isLocked.value)
        manager.lockNow()
        assertTrue(manager.isLocked.value)
    }

    @Test
    fun disableForGuestDisablesStoreAndUnlocks() {
        store.setPin("9999")
        manager.lockNow()
        assertTrue(manager.isLocked.value)
        assertTrue(store.isEnabled())

        manager.disableForGuest()

        assertFalse(manager.isLocked.value)
        assertFalse(store.isEnabled())
    }

    @Test
    fun onAppBackgroundedDoesNothingWhenDisabled() {
        assertFalse(store.isEnabled())
        manager.onAppBackgrounded()
        assertEquals(0L, store.getLastBackgroundTimestamp())
    }
}
