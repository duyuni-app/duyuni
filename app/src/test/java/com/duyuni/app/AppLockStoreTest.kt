package com.duyuni.app

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.duyuni.app.data.AppLockStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE)
class AppLockStoreTest {

    private lateinit var context: Context
    private lateinit var store: AppLockStore

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        store = AppLockStore(context)
        store.clearAll()
    }

    @Test
    fun defaultStateNotEnabled() {
        assertFalse(store.isEnabled())
        assertFalse(store.isLocked())
        assertEquals(0, store.getFailedAttempts())
        assertFalse(store.isLockedOut())
        assertEquals(0L, store.getLockoutUntil())
        assertEquals(0L, store.getLastBackgroundTimestamp())
    }

    @Test
    fun setPinEnablesStoreAndVerifiesCorrectPin() {
        store.setPin("1234")
        assertTrue(store.isEnabled())
        assertTrue(store.verifyPin("1234"))
    }

    @Test
    fun verifyPinReturnsFalseForIncorrectPin() {
        store.setPin("1234")
        assertFalse(store.verifyPin("0000"))
        assertFalse(store.verifyPin("1235"))
        assertFalse(store.verifyPin(""))
    }

    @Test
    fun settingPinMultipleTimesGeneratesDifferentSaltsAndHashes() {
        store.setPin("1234")
        val prefs = context.getSharedPreferences("app_lock_prefs", Context.MODE_PRIVATE)
        val salt1 = prefs.getString("pin_salt", null)
        val hash1 = prefs.getString("pin_hash", null)

        store.setPin("1234")
        val salt2 = prefs.getString("pin_salt", null)
        val hash2 = prefs.getString("pin_hash", null)

        assertNotEquals(salt1, salt2)
        assertNotEquals(hash1, hash2)
        assertTrue(store.verifyPin("1234"))
    }

    @Test
    fun recordFailedAttemptIncrementsCorrectly() {
        assertEquals(0, store.getFailedAttempts())
        val first = store.recordFailedAttempt()
        assertEquals(1, first)
        assertEquals(1, store.getFailedAttempts())

        val second = store.recordFailedAttempt()
        assertEquals(2, second)
        assertEquals(2, store.getFailedAttempts())
    }

    @Test
    fun lockoutAfterMaxFailedAttempts() {
        assertFalse(store.isLockedOut())
        for (i in 1 until AppLockStore.MAX_FAILED_ATTEMPTS) {
            store.recordFailedAttempt()
            assertFalse(store.isLockedOut())
        }

        // 8th failed attempt triggers lockout
        val attempts = store.recordFailedAttempt()
        assertEquals(AppLockStore.MAX_FAILED_ATTEMPTS, attempts)
        assertTrue(store.isLockedOut())
        assertTrue(store.getLockoutUntil() > System.currentTimeMillis())
    }

    @Test
    fun clearFailedAttemptsResetsCounterAndLockout() {
        for (i in 1..AppLockStore.MAX_FAILED_ATTEMPTS) {
            store.recordFailedAttempt()
        }
        assertTrue(store.isLockedOut())
        assertEquals(AppLockStore.MAX_FAILED_ATTEMPTS, store.getFailedAttempts())

        store.clearFailedAttempts()
        assertEquals(0, store.getFailedAttempts())
        assertFalse(store.isLockedOut())
        assertEquals(0L, store.getLockoutUntil())
    }

    @Test
    fun disableRemovesPinAndDisablesFeature() {
        store.setPin("5678")
        assertTrue(store.isEnabled())
        assertTrue(store.verifyPin("5678"))

        store.disable()
        assertFalse(store.isEnabled())
        assertFalse(store.verifyPin("5678"))
        assertEquals(0, store.getFailedAttempts())
        assertFalse(store.isLockedOut())
    }

    @Test
    fun clearAllWipesEverything() {
        store.setPin("4321")
        store.setLocked(true)
        store.setLastBackgroundTimestamp(123456789L)
        store.recordFailedAttempt()

        store.clearAll()

        assertFalse(store.isEnabled())
        assertFalse(store.isLocked())
        assertFalse(store.verifyPin("4321"))
        assertEquals(0, store.getFailedAttempts())
        assertEquals(0L, store.getLastBackgroundTimestamp())
        assertFalse(store.isLockedOut())
    }

    @Test
    fun setLockedPersistsAcrossInstancesAndResetsOnPinSetOrDisable() {
        store.setLocked(true)
        assertTrue(AppLockStore(context).isLocked())

        store.setPin("1234")
        assertFalse(AppLockStore(context).isLocked())

        store.setLocked(true)
        assertTrue(AppLockStore(context).isLocked())

        store.disable()
        assertFalse(AppLockStore(context).isLocked())
    }

    @Test
    fun backgroundTimestampGetAndSetWorks() {
        val testTimestamp = 9876543210L
        store.setLastBackgroundTimestamp(testTimestamp)
        assertEquals(testTimestamp, store.getLastBackgroundTimestamp())
    }

    @Test(expected = IllegalArgumentException::class)
    fun setPinWithInvalidLengthThrowsException() {
        store.setPin("123")
    }

    @Test(expected = IllegalArgumentException::class)
    fun setPinWithNonDigitsThrowsException() {
        store.setPin("12a4")
    }

    @Test
    fun lockoutUsesMonotonicElapsedClock() {
        var elapsedNow = 100_000L
        val monotonicStore = AppLockStore(context) { elapsedNow }
        monotonicStore.clearAll()

        for (i in 1..AppLockStore.MAX_FAILED_ATTEMPTS) {
            monotonicStore.recordFailedAttempt()
        }
        assertTrue(monotonicStore.isLockedOut())

        // Advancing elapsed time by 29 minutes remains locked out
        elapsedNow += 29L * 60 * 1000
        assertTrue(monotonicStore.isLockedOut())
        assertEquals(60_000L, monotonicStore.getRemainingLockoutMillis())

        // Advancing past 30 minutes clears lockout
        elapsedNow += 60_001L
        assertFalse(monotonicStore.isLockedOut())
        assertEquals(0L, monotonicStore.getLockoutUntil())
    }
}
