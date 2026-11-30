package com.duyuni.app

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.duyuni.app.data.AppLockStore
import com.duyuni.app.ui.screens.AppLockScreen
import com.duyuni.app.ui.theme.DainTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE)
class AppLockScreenTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun appLockScreenRendersAndKeypadAndForgotPinPresent() {
        var enteredPin = ""
        var resetClicked = false

        composeTestRule.setContent {
            DainTheme {
                AppLockScreen(
                    onPinEntered = { enteredPin = it },
                    onResetViaAccount = { resetClicked = true },
                    remainingAttempts = AppLockStore.MAX_FAILED_ATTEMPTS,
                    lockoutUntilMillis = 0L
                )
            }
        }

        composeTestRule.waitForIdle()

        // 1. Verify root screen and elements exist
        composeTestRule.onNodeWithTag("app_lock_screen").assertIsDisplayed()
        composeTestRule.onNodeWithTag("app_lock_forgot_pin_button").assertExists()

        // 2. Verify digit buttons 0-9 and backspace are displayed
        for (i in 0..9) {
            composeTestRule.onNodeWithTag("app_lock_digit_$i").assertExists()
        }
        composeTestRule.onNodeWithTag("app_lock_backspace").assertExists()

        // 3. Verify entering 4 digits calls onPinEntered
        composeTestRule.onNodeWithTag("app_lock_digit_1").performClick()
        composeTestRule.onNodeWithTag("app_lock_digit_2").performClick()
        composeTestRule.onNodeWithTag("app_lock_digit_3").performClick()
        composeTestRule.onNodeWithTag("app_lock_digit_4").performClick()

        assertEquals("1234", enteredPin)

        // 4. Verify forgot pin dialog and reset callback
        composeTestRule.onNodeWithTag("app_lock_forgot_pin_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("app_lock_confirm_reset_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("app_lock_confirm_reset_button").performClick()
        assertTrue(resetClicked)
    }
}
