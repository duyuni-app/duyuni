package com.duyuni.app

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.duyuni.app.data.SyncState
import com.duyuni.app.data.SyncStatus
import com.duyuni.app.data.UserSession
import com.duyuni.app.ui.dialogs.AppLockVerifyPinDialog
import com.duyuni.app.ui.dialogs.SettingsDialog
import com.duyuni.app.ui.theme.DainTheme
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
class AppLockSettingsAndVerifyPinTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun appLockVerifyPinDialogFlow() {
        var verified = false
        var dismissed = false

        composeTestRule.setContent {
            DainTheme {
                AppLockVerifyPinDialog(
                    title = "قفل التطبيق",
                    subtitle = "أدخل الرمز الحالي",
                    verify = { pin -> pin == "1234" },
                    onDismiss = { dismissed = true },
                    onVerified = { verified = true }
                )
            }
        }

        composeTestRule.waitForIdle()

        // 1. Verify dialog rendered
        composeTestRule.onNodeWithTag("app_lock_verify_pin_dialog").assertIsDisplayed()

        // 2. Enter incorrect PIN: "1111"
        composeTestRule.onNodeWithTag("verify_pin_digit_1").performClick()
        composeTestRule.onNodeWithTag("verify_pin_digit_1").performClick()
        composeTestRule.onNodeWithTag("verify_pin_digit_1").performClick()
        composeTestRule.onNodeWithTag("verify_pin_digit_1").performClick()

        composeTestRule.waitForIdle()

        // Error should be visible and verified must be false
        composeTestRule.onNodeWithTag("verify_pin_error").assertIsDisplayed()
        assertFalse(verified)

        // 3. Enter correct PIN: "1234"
        composeTestRule.onNodeWithTag("verify_pin_digit_1").performClick()
        composeTestRule.onNodeWithTag("verify_pin_digit_2").performClick()
        composeTestRule.onNodeWithTag("verify_pin_digit_3").performClick()
        composeTestRule.onNodeWithTag("verify_pin_digit_4").performClick()

        composeTestRule.waitForIdle()

        // Verified should now be true
        assertTrue(verified)
    }

    @Test
    fun settingsDialogAppLockSectionVisibleForAuthenticatedUserAndChangePinAppears() {
        val authSession = UserSession(
            userId = "user_123",
            email = "user@example.com",
            displayName = "User",
            isLocalOnly = false,
            isEmailVerified = true
        )

        composeTestRule.setContent {
            DainTheme {
                SettingsDialog(
                    session = authSession,
                    syncState = SyncState(SyncStatus.SYNCED),
                    currentLanguage = "ar",
                    onLanguageSelected = {},
                    onDismiss = {},
                    onSyncNow = {},
                    onOpenAuth = {},
                    onSignOut = {},
                    appLockEnabled = true
                )
            }
        }

        composeTestRule.waitForIdle()

        // Verify App Lock section is visible for authenticated user
        composeTestRule.onNodeWithTag("settings_app_lock_card").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithTag("settings_app_lock_toggle").assertIsDisplayed()
        composeTestRule.onNodeWithTag("settings_change_pin_button").assertIsDisplayed()
    }

    @Test
    fun settingsDialogAppLockSectionHiddenForGuestUser() {
        val guestSession = UserSession(
            userId = "guest",
            email = null,
            displayName = null,
            isLocalOnly = true,
            isEmailVerified = false
        )

        composeTestRule.setContent {
            DainTheme {
                SettingsDialog(
                    session = guestSession,
                    syncState = SyncState(SyncStatus.LOCAL_ONLY),
                    currentLanguage = "ar",
                    onLanguageSelected = {},
                    onDismiss = {},
                    onSyncNow = {},
                    onOpenAuth = {},
                    onSignOut = {}
                )
            }
        }

        composeTestRule.waitForIdle()

        // Verify App Lock section is NOT present for guest
        composeTestRule.onNodeWithTag("settings_app_lock_card").assertDoesNotExist()
    }
}
