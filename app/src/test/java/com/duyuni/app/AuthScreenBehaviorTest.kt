package com.duyuni.app

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import com.duyuni.app.ui.screens.AuthScreen
import com.duyuni.app.ui.theme.DainTheme
import com.duyuni.app.util.AppLanguageManager
import com.duyuni.app.util.AppStringsProvider
import com.duyuni.app.util.LocalStrings
import androidx.compose.runtime.CompositionLocalProvider
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE)
class AuthScreenBehaviorTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun signInPasswordDoneSubmitsAndIgnoresWhileLoading() {
        var calls = 0
        var lastEmail = ""
        var lastPassword = ""
        var pendingCallback: ((Boolean, String?) -> Unit)? = null
        val loadingState = androidx.compose.runtime.mutableStateOf(false)

        composeTestRule.setContent {
            CompositionLocalProvider(LocalStrings provides AppStringsProvider.English) {
                DainTheme {
                    AuthScreen(
                        isLoading = loadingState.value,
                        onSignIn = { email, pass, onDone ->
                            calls++
                            lastEmail = email
                            lastPassword = pass
                            loadingState.value = true
                            pendingCallback = { ok, err ->
                                loadingState.value = false
                                onDone(ok, err)
                            }
                        },
                        onSignUp = { _, _, _ -> },
                        onGoogleSignIn = { _, _ -> }
                    )
                }
            }
        }

        composeTestRule.onNodeWithTag("auth_email_input").performTextInput("user@example.com")
        composeTestRule.onNodeWithTag("auth_password_input").performTextInput("secret123")
        composeTestRule.onNodeWithTag("auth_password_input").performImeAction()

        assertEquals(1, calls)
        assertEquals("user@example.com", lastEmail)
        assertEquals("secret123", lastPassword)

        // Pressing Done again while loading must be a no-op
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("auth_password_input").performImeAction()
        assertEquals(1, calls)

        // After callback completes, Done can submit again
        pendingCallback?.invoke(false, "Invalid")
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("auth_password_input").performImeAction()
        assertEquals(2, calls)
    }

    @Test
    fun signUpUsesPasswordConfirmLabelAndDoneSubmits() {
        var signUpCalls = 0
        var lastEmail = ""
        var lastPassword = ""
        var pendingCallback: ((Boolean, String?) -> Unit)? = null
        val loadingState = androidx.compose.runtime.mutableStateOf(false)
        val strings = AppStringsProvider.get(AppLanguageManager.LANG_ENGLISH)

        composeTestRule.setContent {
            CompositionLocalProvider(LocalStrings provides strings) {
                DainTheme {
                    AuthScreen(
                        isLoading = loadingState.value,
                        onSignIn = { _, _, _ -> },
                        onSignUp = { email, pass, onDone ->
                            signUpCalls++
                            lastEmail = email
                            lastPassword = pass
                            loadingState.value = true
                            pendingCallback = { ok, err ->
                                loadingState.value = false
                                onDone(ok, err)
                            }
                        },
                        onGoogleSignIn = { _, _ -> }
                    )
                }
            }
        }

        composeTestRule.onNodeWithTag("auth_switch_mode_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("auth_confirm_password_input").performScrollTo().assertIsDisplayed()
        composeTestRule.onNodeWithText(strings.passwordConfirmLabel, useUnmergedTree = true).assertExists()

        composeTestRule.onNodeWithTag("auth_email_input").performScrollTo().performTextInput("new@example.com")
        composeTestRule.onNodeWithTag("auth_password_input").performScrollTo().performTextInput("secret123")
        composeTestRule.onNodeWithTag("auth_confirm_password_input").performScrollTo().performTextInput("secret123")
        composeTestRule.onNodeWithTag("auth_confirm_password_input").performImeAction()

        assertEquals(1, signUpCalls)
        assertEquals("new@example.com", lastEmail)
        assertEquals("secret123", lastPassword)

        // Pressing Done again while loading must be a no-op
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("auth_confirm_password_input").performImeAction()
        assertEquals(1, signUpCalls)

        pendingCallback?.invoke(true, null)
    }

    @Test
    fun invalidEmailRegexAndUnknownErrorUseGenericAuthError() {
        val strings = AppStringsProvider.English
        var signInCalls = 0

        composeTestRule.setContent {
            CompositionLocalProvider(LocalStrings provides strings) {
                DainTheme {
                    AuthScreen(
                        onSignIn = { _, _, onDone ->
                            signInCalls++
                            onDone(false, null)
                        },
                        onSignUp = { _, _, _ -> },
                        onGoogleSignIn = { _, _ -> }
                    )
                }
            }
        }

        // Weak email containing '@' but missing domain TLD must be rejected client-side
        composeTestRule.onNodeWithTag("auth_email_input").performTextInput("user@domain")
        composeTestRule.onNodeWithTag("auth_password_input").performTextInput("secret123")
        composeTestRule.onNodeWithTag("auth_submit_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        assertEquals(0, signInCalls)
        composeTestRule.onNodeWithText(strings.validationEmailInvalid).assertIsDisplayed()

        // Valid email with unknown backend failure (null err) must show errorGenericAuth
        composeTestRule.onNodeWithTag("auth_email_input").performScrollTo().performTextInput(".com")
        composeTestRule.onNodeWithTag("auth_submit_button").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        assertEquals(1, signInCalls)
        composeTestRule.onNodeWithText(strings.errorGenericAuth).assertIsDisplayed()
        composeTestRule.onNodeWithText(strings.validationEmailInvalid).assertDoesNotExist()
    }
}
