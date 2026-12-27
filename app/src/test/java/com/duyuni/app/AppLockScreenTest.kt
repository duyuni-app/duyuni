package com.duyuni.app

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasStateDescription
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.duyuni.app.data.AppLockStore
import com.duyuni.app.ui.screens.AppLockScreen
import com.duyuni.app.ui.theme.DainTheme
import com.duyuni.app.util.AppStringsProvider
import com.duyuni.app.util.LocalStrings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Locale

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

        // 4. Verify forgot pin dialog has distinct title, body, and button text
        composeTestRule.onNodeWithTag("app_lock_forgot_pin_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText(AppStringsProvider.Arabic.appLockResetViaAccount).assertIsDisplayed()
        composeTestRule.onNodeWithText(AppStringsProvider.Arabic.appLockResetDialogBody).assertIsDisplayed()
        composeTestRule.onNodeWithText(AppStringsProvider.Arabic.appLockResetConfirmButton).assertIsDisplayed()
        composeTestRule.onNodeWithTag("app_lock_confirm_reset_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("app_lock_confirm_reset_button").performClick()
        assertTrue(resetClicked)
    }

    @Test
    fun keypadAndPinDotsExposeTalkBackSemantics() {
        val strings = AppStringsProvider.English
        composeTestRule.setContent {
            CompositionLocalProvider(LocalStrings provides strings) {
                DainTheme {
                    AppLockScreen(
                        onPinEntered = {},
                        onResetViaAccount = {},
                        remainingAttempts = AppLockStore.MAX_FAILED_ATTEMPTS,
                        lockoutUntilMillis = 0L
                    )
                }
            }
        }

        val hasButtonRole = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Button)
        for (i in 0..9) {
            composeTestRule.onNodeWithTag("app_lock_digit_$i").assert(hasButtonRole)
        }
        composeTestRule.onNodeWithTag("app_lock_backspace").assert(hasButtonRole)

        composeTestRule.onNodeWithTag("app_lock_pin_dots")
            .assert(hasStateDescription(String.format(Locale.US, strings.appLockPinDigitsEntered, 0, 4)))

        composeTestRule.onNodeWithTag("app_lock_digit_1").performClick()
        composeTestRule.onNodeWithTag("app_lock_digit_2").performClick()
        composeTestRule.onNodeWithTag("app_lock_pin_dots")
            .assert(hasStateDescription(String.format(Locale.US, strings.appLockPinDigitsEntered, 2, 4)))

        composeTestRule.onNodeWithTag("app_lock_backspace").performScrollTo().performClick()
        composeTestRule.onNodeWithTag("app_lock_pin_dots")
            .assert(hasStateDescription(String.format(Locale.US, strings.appLockPinDigitsEntered, 1, 4)))

        // Verify AR/EN/FR accessibility strings are non-blank and format properly
        listOf(AppStringsProvider.Arabic, AppStringsProvider.English, AppStringsProvider.French).forEach { s ->
            assertTrue(s.showPassword.isNotBlank())
            assertTrue(s.hidePassword.isNotBlank())
            assertTrue(s.moreOptions.isNotBlank())
            val formatted = String.format(Locale.US, s.appLockPinDigitsEntered, 2, 4)
            assertTrue(formatted.contains("2") && formatted.contains("4"))
        }
    }
}
