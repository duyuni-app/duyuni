package com.duyuni.app

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.duyuni.app.data.SyncState
import com.duyuni.app.data.UserSession
import com.duyuni.app.ui.MainViewModel
import com.duyuni.app.ui.dialogs.AuthDialog
import com.duyuni.app.ui.dialogs.SettingsDialog
import com.duyuni.app.ui.theme.DainTheme
import com.duyuni.app.util.AppLanguageManager
import com.duyuni.app.util.AppStringsProvider
import com.duyuni.app.util.LocalStrings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(application = DainApplication::class, manifest = Config.NONE)
class StageDLowPolishTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun guestPromptActionsOpenDistinctAuthTabs() {
        val app = ApplicationProvider.getApplicationContext<DainApplication>()
        val viewModel = MainViewModel(app)

        viewModel.openSignUpFromGuestPrompt()
        assertTrue(viewModel.showAuthDialog.value)
        assertFalse(viewModel.showGuestAccountRequiredDialog.value)
        assertEquals(1, viewModel.authInitialTab.value)

        viewModel.dismissAuthDialog()
        assertFalse(viewModel.showAuthDialog.value)
        assertEquals(0, viewModel.authInitialTab.value)

        viewModel.openSignInFromGuestPrompt()
        assertTrue(viewModel.showAuthDialog.value)
        assertEquals(0, viewModel.authInitialTab.value)

        // Verify AuthDialog honors initialTab = 1 (Sign Up)
        composeTestRule.setContent {
            CompositionLocalProvider(LocalStrings provides AppStringsProvider.English) {
                DainTheme {
                    AuthDialog(
                        initialTab = 1,
                        onDismiss = {},
                        onSignIn = { _, _, _ -> },
                        onSignUp = { _, _, _ -> },
                        onGoogleSignIn = { _, _ -> }
                    )
                }
            }
        }
        composeTestRule.onAllNodes(androidx.compose.ui.test.hasText(AppStringsProvider.English.authTitleSignUp))[0]
            .assertIsDisplayed()
        composeTestRule.onNodeWithTag("auth_confirm_password_input").assertExists()
    }

    @Test
    fun settingsSignOutShowsConfirmationNotingAppLockPinRemoval() {
        val strings = AppStringsProvider.English
        var signedOut = false
        val session = UserSession(
            userId = "u1",
            email = "test@example.com",
            displayName = "Test User",
            isLocalOnly = false,
            isEmailVerified = true
        )

        composeTestRule.setContent {
            CompositionLocalProvider(LocalStrings provides strings) {
                DainTheme {
                    SettingsDialog(
                        session = session,
                        syncState = SyncState(),
                        currentLanguage = AppLanguageManager.LANG_ENGLISH,
                        onLanguageSelected = {},
                        onDismiss = {},
                        onSyncNow = {},
                        onOpenAuth = {},
                        onSignOut = { signedOut = true }
                    )
                }
            }
        }

        composeTestRule.onNodeWithTag("settings_sign_out_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        assertFalse(signedOut)
        composeTestRule.onNodeWithTag("sign_out_confirm_dialog").assertIsDisplayed()
        composeTestRule.onNodeWithText(strings.signOutConfirmMessage).assertIsDisplayed()
        assertTrue(strings.signOutConfirmMessage.contains("PIN"))

        composeTestRule.onNodeWithTag("sign_out_confirm_button").performClick()
        assertTrue(signedOut)
    }

    @Test
    fun brandStringsAreConsistentAcrossAllLanguages() {
        listOf(
            AppStringsProvider.Arabic,
            AppStringsProvider.English,
            AppStringsProvider.French
        ).forEach { s ->
            assertTrue(s.brandArabic.isNotBlank())
            assertTrue(s.brandLatin.isNotBlank())
            assertEquals("${s.brandArabic} • ${s.brandLatin}", s.brandBilingual)
            assertTrue(s.signOutConfirmMessage.contains("PIN"))
        }
    }
}
