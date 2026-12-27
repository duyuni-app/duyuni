package com.duyuni.app

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.duyuni.app.data.AppLockManager
import com.duyuni.app.data.AppLockStore
import com.duyuni.app.ui.dialogs.AppLockRecoveryDialog
import com.duyuni.app.ui.dialogs.AppLockSetPinDialog
import com.duyuni.app.ui.theme.DainTheme
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE)
class AppLockRecoveryAndSetPinTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun appLockSetPinDialogSuccessFlow() {
        var setPinResult: String? = null
        var callCount = 0

        composeTestRule.setContent {
            DainTheme {
                AppLockSetPinDialog(
                    onDismiss = { },
                    onPinSet = {
                        setPinResult = it
                        callCount++
                    }
                )
            }
        }

        composeTestRule.waitForIdle()

        // 1. Verify dialog rendered
        composeTestRule.onNodeWithTag("app_lock_set_pin_dialog").assertIsDisplayed()

        fun tapDigit(d: String) {
            composeTestRule.onNodeWithTag("set_pin_digit_$d").performScrollTo().performClick()
        }

        // 2. Enter non-trivial 4 digits in step 1: "2580"
        tapDigit("2"); tapDigit("5"); tapDigit("8"); tapDigit("0")
        composeTestRule.waitForIdle()

        // 3. Enter matching 4 digits in step 2: "2580"
        tapDigit("2"); tapDigit("5"); tapDigit("8"); tapDigit("0")
        composeTestRule.waitForIdle()

        // 4. Extra digit taps after submission must be ignored (double-submit guard)
        composeTestRule.onNodeWithTag("set_pin_digit_2").assertIsNotEnabled()
        composeTestRule.onNodeWithTag("set_pin_cancel_button").assertIsNotEnabled()
        assertEquals("2580", setPinResult)
        assertEquals(1, callCount)
    }

    @Test
    fun appLockSetPinDialogRejectsTrivialPins() {
        var setPinResult: String? = null

        composeTestRule.setContent {
            androidx.compose.runtime.CompositionLocalProvider(
                com.duyuni.app.util.LocalStrings provides com.duyuni.app.util.AppStringsProvider.English
            ) {
                DainTheme {
                    AppLockSetPinDialog(
                        onDismiss = { },
                        onPinSet = { setPinResult = it }
                    )
                }
            }
        }

        fun tapDigit(d: String) {
            composeTestRule.onNodeWithTag("set_pin_digit_$d").performScrollTo().performClick()
        }

        // Trivial repeated PIN: "0000"
        repeat(4) { tapDigit("0") }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("set_pin_error").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText(com.duyuni.app.util.AppStringsProvider.English.appLockPinTooSimple)
            .assertIsDisplayed()
        composeTestRule.onNodeWithText(com.duyuni.app.util.AppStringsProvider.English.appLockSetPinTitle)
            .assertIsDisplayed()

        // Trivial sequential PIN: "1234"
        listOf("1", "2", "3", "4").forEach { tapDigit(it) }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("set_pin_error").performScrollTo().assertIsDisplayed()
        assertEquals(null, setPinResult)

        // Pure helper coverage for descending and valid PINs
        assertTrue(com.duyuni.app.ui.dialogs.isTrivialPin("0000"))
        assertTrue(com.duyuni.app.ui.dialogs.isTrivialPin("1234"))
        assertTrue(com.duyuni.app.ui.dialogs.isTrivialPin("4321"))
        assertFalse(com.duyuni.app.ui.dialogs.isTrivialPin("2580"))
    }

    @Test
    fun appLockSetPinDialogMismatchShowsError() {
        var setPinResult: String? = null

        composeTestRule.setContent {
            DainTheme {
                AppLockSetPinDialog(
                    onDismiss = { },
                    onPinSet = { setPinResult = it }
                )
            }
        }

        composeTestRule.waitForIdle()

        fun tapDigit(d: String) {
            composeTestRule.onNodeWithTag("set_pin_digit_$d").performScrollTo().performClick()
        }

        // Step 1: "2580"
        tapDigit("2"); tapDigit("5"); tapDigit("8"); tapDigit("0")
        composeTestRule.waitForIdle()

        // Step 2 mismatch: "2589"
        tapDigit("2"); tapDigit("5"); tapDigit("8"); tapDigit("9")
        composeTestRule.waitForIdle()

        // Verify error is displayed
        composeTestRule.onNodeWithTag("set_pin_error").performScrollTo().assertIsDisplayed()
        assertEquals(null, setPinResult)
    }

    @Test
    fun appLockRecoveryDialogPasswordFlow() {
        var enteredPassword = ""
        var successCalled = false
        var dismissed = false

        composeTestRule.setContent {
            DainTheme {
                AppLockRecoveryDialog(
                    isGoogleUser = false,
                    onDismiss = { dismissed = true },
                    onVerifyPassword = { pass ->
                        enteredPassword = pass
                        Result.success(Unit)
                    },
                    onVerifyGoogle = { Result.success(Unit) },
                    onSuccess = { successCalled = true }
                )
            }
        }

        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("app_lock_recovery_dialog").assertIsDisplayed()
        composeTestRule.onNodeWithTag("recovery_password_input").assertIsDisplayed()

        composeTestRule.onNodeWithTag("recovery_password_input").performTextInput("secret123")
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("recovery_verify_password_button").assertIsEnabled()
        composeTestRule.onNodeWithTag("recovery_verify_password_button").performClick()

        composeTestRule.waitForIdle()

        assertEquals("secret123", enteredPassword)
        assertTrue(successCalled)
    }

    @Test
    fun appLockRecoveryDialogGoogleFlow() {
        var googleVerifyCalled = false
        var successCalled = false

        composeTestRule.setContent {
            DainTheme {
                AppLockRecoveryDialog(
                    isGoogleUser = true,
                    onDismiss = { },
                    onVerifyPassword = { Result.success(Unit) },
                    onVerifyGoogle = {
                        googleVerifyCalled = true
                        Result.success(Unit)
                    },
                    onSuccess = { successCalled = true }
                )
            }
        }

        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("recovery_google_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("recovery_google_button").performClick()

        composeTestRule.waitForIdle()

        assertTrue(googleVerifyCalled)
        assertTrue(successCalled)
    }

    @Test
    fun appLockStoreAndManagerLockoutAndRecoveryVerification() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val store = AppLockStore(context)
        store.clearAll()
        val manager = AppLockManager(store)

        // Set initial PIN
        store.setPin("5555")
        assertTrue(store.isEnabled())
        assertTrue(store.verifyPin("5555"))
        assertFalse(store.verifyPin("1111"))

        // Record failed attempts until lockout
        for (i in 1..7) {
            val count = store.recordFailedAttempt()
            assertEquals(i, count)
            assertFalse(store.isLockedOut())
        }
        val eighthAttempt = store.recordFailedAttempt()
        assertEquals(8, eighthAttempt)
        assertTrue(store.isLockedOut())

        // Recovery flow resets failed attempts and sets new PIN
        store.clearFailedAttempts()
        assertFalse(store.isLockedOut())
        assertEquals(0, store.getFailedAttempts())

        // Set new PIN
        store.setPin("9999")
        assertTrue(store.verifyPin("9999"))
        assertFalse(store.verifyPin("5555"))
        manager.unlock()
        assertFalse(manager.isLocked.value)
    }
}
