package com.duyuni.app

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.duyuni.app.data.AppLockManager
import com.duyuni.app.data.AppLockStore
import kotlinx.coroutines.runBlocking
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
    private var currentBootCount = 1
    private lateinit var manager: AppLockManager

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        store = AppLockStore(context)
        store.clearAll()
        currentTime = 1_000_000_000L
        currentBootCount = 1
        manager = AppLockManager(
            store = store,
            clock = { currentTime },
            bootCountProvider = { currentBootCount }
        )
    }

    @Test
    fun whenStoreDisabledOnAppForegroundedNeverLocks() {
        assertFalse(store.isEnabled())
        store.setLastBackgroundTimestamp(currentTime - 120_000L) // 2 minutes ago

        manager.onAppForegrounded(isGuest = false)

        assertFalse(manager.isLocked.value)
    }

    @Test
    fun whenEnabledAndElapsedLessThan60sStaysUnlocked() = runBlocking {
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
    fun whenEnabledAndElapsedAtLeast60sLocks() = runBlocking {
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
    fun guestSessionForcesDisableAndKeepsUnlocked() = runBlocking {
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
    fun unlockClearsFailedAttemptsAndSetsIsLockedFalse() = runBlocking {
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
    fun disableForGuestDisablesStoreAndUnlocks() = runBlocking {
        store.setPin("9999")
        manager.lockNow()
        assertTrue(manager.isLocked.value)
        assertTrue(store.isLocked())
        assertTrue(store.isEnabled())

        manager.disableForGuest()

        assertFalse(manager.isLocked.value)
        assertFalse(store.isLocked())
        assertFalse(store.isEnabled())
    }

    @Test
    fun onAppBackgroundedDoesNothingWhenDisabled() {
        assertFalse(store.isEnabled())
        manager.onAppBackgrounded()
        assertEquals(0L, store.getLastBackgroundTimestamp())
    }

    @Test
    fun persistedLockStateSurvivesNewManagerInstanceAndShortResume() = runBlocking {
        store.setPin("1234")
        manager.lockNow()
        assertTrue(store.isLocked())
        manager.onAppBackgrounded()

        // Reopen quickly (< 60s) with a fresh AppLockManager instance
        currentTime += 5_000L
        val freshManager = AppLockManager(store, clock = { currentTime })
        assertTrue(freshManager.isLocked.value)

        freshManager.onAppForegrounded(isGuest = false)
        assertTrue(freshManager.isLocked.value)
    }

    @Test
    fun coldStartWhenEnabledAlwaysStartsLockedEvenWithin60Seconds() = runBlocking {
        store.setPin("1234")
        manager.unlock()
        assertFalse(store.isLocked())

        manager.onAppBackgrounded()
        // Reopen 5 seconds later after process kill (new AppLockManager instance)
        currentTime += 5_000L
        val restartedManager = AppLockManager(store, clock = { currentTime })

        assertTrue(restartedManager.isLocked.value)
        assertTrue(store.isLocked())

        restartedManager.onAppForegrounded(isGuest = false)
        assertTrue(restartedManager.isLocked.value)
    }

    @Test
    fun clockRollbackLocksOnForeground() = runBlocking {
        store.setPin("1234")
        manager.unlock()
        manager.onAppBackgrounded()

        // Simulate clock moving backwards (elapsed < 0)
        currentTime -= 10_000L
        manager.onAppForegrounded(isGuest = false)

        assertTrue(manager.isLocked.value)
        assertTrue(store.isLocked())
    }

    @Test
    fun unlockClearsPersistedLockStateSoWarmResumeWorks() = runBlocking {
        store.setPin("1234")
        manager.lockNow()
        assertTrue(store.isLocked())

        manager.unlock()
        assertFalse(manager.isLocked.value)
        assertFalse(store.isLocked())
        assertEquals(0L, store.getLastBackgroundTimestamp())
        assertEquals(-1, store.getLastBackgroundBootCount())

        manager.onAppBackgrounded()
        assertEquals(currentBootCount, store.getLastBackgroundBootCount())
        currentTime += 10_000L
        manager.onAppForegrounded(isGuest = false)

        assertFalse(manager.isLocked.value)
        assertFalse(store.isLocked())
    }

    @Test
    fun deviceRebootLocksEvenIfElapsedRealtimeIsSmall() = runBlocking {
        store.setPin("1234")
        manager.unlock()

        // Background shortly after boot #1
        currentTime = 10_000L
        currentBootCount = 1
        manager.onAppBackgrounded()
        assertEquals(10_000L, store.getLastBackgroundTimestamp())
        assertEquals(1, store.getLastBackgroundBootCount())

        // Simulate reboot (boot count increments, elapsedRealtime resets and reaches 25_000L)
        currentBootCount = 2
        currentTime = 25_000L
        manager.onAppForegrounded(isGuest = false)

        assertTrue(manager.isLocked.value)
        assertTrue(store.isLocked())
    }

    @Test
    fun setPinAndDisableResetBackgroundTimestampAndBootCount() = runBlocking {
        store.setPin("1234")
        manager.onAppBackgrounded()
        assertTrue(store.getLastBackgroundTimestamp() > 0L)
        assertEquals(1, store.getLastBackgroundBootCount())

        store.disable()
        assertEquals(0L, store.getLastBackgroundTimestamp())
        assertEquals(-1, store.getLastBackgroundBootCount())

        store.setLastBackgroundTimestamp(55_000L)
        store.setLastBackgroundBootCount(7)
        store.setPin("4321")
        assertEquals(0L, store.getLastBackgroundTimestamp())
        assertEquals(-1, store.getLastBackgroundBootCount())
    }
}
