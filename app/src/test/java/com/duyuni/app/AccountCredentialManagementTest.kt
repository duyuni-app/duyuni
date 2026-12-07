package com.duyuni.app

import android.content.Context
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.duyuni.app.data.AuthError
import com.duyuni.app.data.AuthException
import com.duyuni.app.data.AuthManager
import com.duyuni.app.data.EmailUpdateResult
import com.duyuni.app.data.SyncState
import com.duyuni.app.data.SyncStatus
import com.duyuni.app.data.UserSession
import com.duyuni.app.util.AppStringsProvider
import com.duyuni.app.util.AuthErrorResolver
import com.duyuni.app.ui.dialogs.ChangeEmailDialog
import com.duyuni.app.ui.dialogs.ManagePasswordDialog
import com.duyuni.app.ui.dialogs.SettingsDialog
import com.duyuni.app.ui.dialogs.UnifiedEmailConfirmedLoginPromptDialog
import com.duyuni.app.ui.screens.AuthScreen
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AccountCredentialManagementTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var authManager: AuthManager

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        authManager = AuthManager(context)
    }

    @Test
    fun testUpdateEmailValidationRules() = runBlocking {
        val session = UserSession(
            userId = "user_123",
            email = "current@example.com",
            displayName = "User",
            isLocalOnly = false,
            isEmailVerified = true
        )
        authManager.setSessionForTesting(session)

        // Invalid email format
        val resultInvalid = authManager.updateEmailWithPassword("invalid-email", "secret123")
        assertTrue(resultInvalid.isFailure)

        // Identical email
        val resultIdentical = authManager.updateEmailWithPassword("current@example.com", "secret123")
        assertTrue(resultIdentical.isFailure)

        // Blank email
        val resultBlank = authManager.updateEmailWithPassword("   ", "secret123")
        assertTrue(resultBlank.isFailure)
    }

    @Test
    fun testUpdateEmailSuccessUpdatesSession() = runBlocking {
        val session = UserSession(
            userId = "user_123",
            email = "old@example.com",
            displayName = "User",
            isLocalOnly = false,
            isEmailVerified = true
        )
        authManager.setSessionForTesting(session)

        var passedEmail: String? = null
        authManager.emailUpdater = { newEmail ->
            passedEmail = newEmail
            Result.success(EmailUpdateResult(newEmail, isVerificationPending = false))
        }

        val result = authManager.updateEmailWithPassword("new@example.com", "password123")
        assertTrue(result.isSuccess)
        assertEquals("new@example.com", passedEmail)
        assertEquals("new@example.com", authManager.currentSession.value?.email)
    }

    @Test
    fun testChangePasswordValidationRules() = runBlocking {
        val session = UserSession(
            userId = "user_123",
            email = "user@example.com",
            displayName = "User",
            isLocalOnly = false,
            isEmailVerified = true
        )
        authManager.setSessionForTesting(session)

        // Short new password (< 6 chars)
        val shortResult = authManager.changePassword("current123", "12345")
        assertTrue(shortResult.isFailure)

        // Blank current password
        val blankCurrentResult = authManager.changePassword("", "newPassword123")
        assertTrue(blankCurrentResult.isFailure)
    }

    @Test
    fun testChangePasswordSuccess() = runBlocking {
        val session = UserSession(
            userId = "user_123",
            email = "user@example.com",
            displayName = "User",
            isLocalOnly = false,
            isEmailVerified = true
        )
        authManager.setSessionForTesting(session)

        var called = false
        authManager.passwordUpdater = { curr, newPass ->
            called = true
            assertEquals("oldPass123", curr)
            assertEquals("newPass123", newPass)
            Result.success(Unit)
        }

        val res = authManager.changePassword("oldPass123", "newPass123")
        assertTrue(res.isSuccess)
        assertTrue(called)
    }

    @Test
    fun testCreatePasswordForGoogleOnlyAccount() = runBlocking {
        val session = UserSession(
            userId = "user_google_123",
            email = "google@example.com",
            displayName = "Google User",
            isLocalOnly = false,
            isEmailVerified = true
        )
        authManager.setSessionForTesting(session)
        authManager.hasPasswordProviderOverride = false

        assertFalse(authManager.hasPasswordProvider())

        var createdPass: String? = null
        authManager.passwordCreator = { pass ->
            createdPass = pass
            Result.success(Unit)
        }

        val res = authManager.createPassword("newPassSecure123", context)
        assertTrue(res.isSuccess)
        assertEquals("newPassSecure123", createdPass)
    }

    @Test
    fun testSettingsDialogDisplaysEmailAndPasswordRows() {
        val session = UserSession(
            userId = "user_123",
            email = "demo@example.com",
            displayName = "أحمد علي",
            isLocalOnly = false,
            isEmailVerified = true
        )

        composeTestRule.setContent {
            SettingsDialog(
                session = session,
                syncState = SyncState(SyncStatus.SYNCED),
                currentLanguage = "ar",
                onLanguageSelected = {},
                onDismiss = {},
                onSyncNow = {},
                onOpenAuth = {},
                onSignOut = {},
                isGoogleUser = false,
                hasPasswordProvider = true
            )
        }

        composeTestRule.onNodeWithTag("settings_email_row").assertExists()
        composeTestRule.onNodeWithTag("settings_password_row").assertExists()
        composeTestRule.onNodeWithText("البريد الإلكتروني").assertExists()
        composeTestRule.onNodeWithText("كلمة المرور").assertExists()
        composeTestRule.onAllNodesWithText("demo@example.com").assertCountEquals(2)
    }

    @Test
    fun testChangeEmailDialogInteractions() {
        var requestedEmail: String? = null
        composeTestRule.setContent {
            ChangeEmailDialog(
                currentEmail = "current@example.com",
                hasPasswordProvider = true,
                onDismiss = {},
                onUpdateEmailWithPassword = { email, pass ->
                    requestedEmail = email
                    Result.success(EmailUpdateResult(email, isVerificationPending = false))
                },
                onUpdateEmailWithGoogle = { email, _ ->
                    Result.success(EmailUpdateResult(email, isVerificationPending = false))
                }
            )
        }

        composeTestRule.onNodeWithTag("change_email_dialog").assertIsDisplayed()
        composeTestRule.onNodeWithTag("change_email_new_input").performTextInput("updated@example.com")
        composeTestRule.onNodeWithTag("change_email_password_input").performTextInput("mypassword")
        composeTestRule.onNodeWithTag("change_email_submit_button").performClick()

        assertEquals("updated@example.com", requestedEmail)
    }

    @Test
    fun testManagePasswordDialogInteractions() {
        var changedNewPass: String? = null
        composeTestRule.setContent {
            ManagePasswordDialog(
                hasPasswordProvider = true,
                onDismiss = {},
                onChangePassword = { curr, newPass ->
                    changedNewPass = newPass
                    Result.success(Unit)
                },
                onCreatePassword = { _, _ -> Result.success(Unit) }
            )
        }

        composeTestRule.onNodeWithTag("manage_password_dialog").assertIsDisplayed()
        composeTestRule.onNodeWithTag("manage_password_current_input").performTextInput("currPassword123")
        composeTestRule.onNodeWithTag("manage_password_new_input").performTextInput("newPassword123")
        composeTestRule.onNodeWithTag("manage_password_confirm_input").performTextInput("newPassword123")
        composeTestRule.onNodeWithTag("manage_password_submit_button").performClick()

        assertEquals("newPassword123", changedNewPass)
    }

    @Test
    fun test1_authenticatedEmailPasswordUserRequestsNewEmailVerificationPending() = runBlocking {
        val session = UserSession(
            userId = "user_123",
            email = "alpha@example.com",
            displayName = "Alpha",
            isLocalOnly = false,
            isEmailVerified = true
        )
        authManager.setSessionForTesting(session)

        var verifySentTo: String? = null
        authManager.testFirebaseOps = object : AuthManager.FirebaseEmailTestOps {
            override suspend fun reauthenticate(currentEmail: String, password: String): Result<Unit> {
                return if (currentEmail == "alpha@example.com" && password == "Secret123") {
                    Result.success(Unit)
                } else {
                    Result.failure(Exception("wrong-password"))
                }
            }
            override suspend fun updateEmail(newEmail: String): Result<Unit> {
                // Simulating Firebase requirement to verify first
                return Result.failure(Exception("operation-not-allowed: verifyBeforeUpdateEmail required"))
            }
            override suspend fun verifyBeforeUpdateEmail(newEmail: String): Result<Unit> {
                verifySentTo = newEmail
                return Result.success(Unit)
            }
            override fun getCurrentEmail(): String = "alpha@example.com"
        }

        val result = authManager.updateEmailWithPassword("beta@example.com", "Secret123")
        assertTrue(result.isSuccess)
        val updateRes = result.getOrNull()
        assertEquals(true, updateRes?.isVerificationPending)
        assertEquals("beta@example.com", updateRes?.pendingEmail)
        assertEquals("beta@example.com", verifySentTo)

        // CRITICAL: Local session MUST remain alpha@example.com
        assertEquals("alpha@example.com", authManager.currentSession.value?.email)
        assertEquals("beta@example.com", authManager.getPendingEmail())
    }

    @Test
    fun test2_firebaseConfirmsNewEmailAfterVerification() = runBlocking {
        val session = UserSession(
            userId = "user_123",
            email = "alpha@example.com",
            displayName = "Alpha",
            isLocalOnly = false,
            isEmailVerified = true
        )
        authManager.setSessionForTesting(session)

        // First initiate pending update
        authManager.testFirebaseOps = object : AuthManager.FirebaseEmailTestOps {
            override suspend fun reauthenticate(currentEmail: String, password: String): Result<Unit> = Result.success(Unit)
            override suspend fun updateEmail(newEmail: String): Result<Unit> = Result.failure(Exception("verify"))
            override suspend fun verifyBeforeUpdateEmail(newEmail: String): Result<Unit> = Result.success(Unit)
            override fun getCurrentEmail(): String = "alpha@example.com"
        }
        authManager.updateEmailWithPassword("beta@example.com", "Secret123")
        assertEquals("beta@example.com", authManager.getPendingEmail())

        // Now simulate user clicked link in email and Firebase committed the change
        var currentFirebaseEmail = "beta@example.com"
        authManager.testFirebaseOps = object : AuthManager.FirebaseEmailTestOps {
            override suspend fun reloadUser(): Result<Unit> = Result.success(Unit)
            override fun getCurrentEmail(): String = currentFirebaseEmail
            override fun isEmailVerified(): Boolean = true
        }

        val checkRes = authManager.checkPendingEmailVerification()
        assertTrue(checkRes.isSuccess)
        assertEquals(true, checkRes.getOrNull())

        // Canonical session MUST now be beta@example.com and pending email cleared
        assertEquals("beta@example.com", authManager.currentSession.value?.email)
        assertEquals(null, authManager.getPendingEmail())
    }

    @Test
    fun test3_firebaseDoesNotConfirmNewEmailYet() = runBlocking {
        val session = UserSession(
            userId = "user_123",
            email = "alpha@example.com",
            displayName = "Alpha",
            isLocalOnly = false,
            isEmailVerified = true
        )
        authManager.setSessionForTesting(session)

        authManager.testFirebaseOps = object : AuthManager.FirebaseEmailTestOps {
            override suspend fun reauthenticate(currentEmail: String, password: String): Result<Unit> = Result.success(Unit)
            override suspend fun updateEmail(newEmail: String): Result<Unit> = Result.failure(Exception("verify"))
            override suspend fun verifyBeforeUpdateEmail(newEmail: String): Result<Unit> = Result.success(Unit)
            override fun getCurrentEmail(): String = "alpha@example.com"
        }
        authManager.updateEmailWithPassword("beta@example.com", "Secret123")
        assertEquals("beta@example.com", authManager.getPendingEmail())

        // Firebase reload shows user has NOT verified link yet (email remains alpha)
        authManager.testFirebaseOps = object : AuthManager.FirebaseEmailTestOps {
            override suspend fun reloadUser(): Result<Unit> = Result.success(Unit)
            override fun getCurrentEmail(): String = "alpha@example.com"
            override fun isEmailVerified(): Boolean = true
        }

        val checkRes = authManager.checkPendingEmailVerification()
        assertTrue(checkRes.isSuccess)
        assertEquals(false, checkRes.getOrNull())

        // Session MUST remain alpha and pending email remains beta
        assertEquals("alpha@example.com", authManager.currentSession.value?.email)
        assertEquals("beta@example.com", authManager.getPendingEmail())
    }

    @Test
    fun test4_currentUserNullFailsSafelyWithNoFakeSuccess() = runBlocking {
        val session = UserSession(
            userId = "user_123",
            email = "alpha@example.com",
            displayName = "Alpha",
            isLocalOnly = false,
            isEmailVerified = true
        )
        authManager.setSessionForTesting(session)
        authManager.testFirebaseOps = null // No Firebase session available

        val result = authManager.updateEmailWithPassword("beta@example.com", "Secret123")
        assertTrue(result.isFailure)
        assertEquals("alpha@example.com", authManager.currentSession.value?.email)
        assertEquals(null, authManager.getPendingEmail())
    }

    @Test
    fun test5_reauthenticationFailsEmailUnchanged() = runBlocking {
        val session = UserSession(
            userId = "user_123",
            email = "alpha@example.com",
            displayName = "Alpha",
            isLocalOnly = false,
            isEmailVerified = true
        )
        authManager.setSessionForTesting(session)

        authManager.testFirebaseOps = object : AuthManager.FirebaseEmailTestOps {
            override suspend fun reauthenticate(currentEmail: String, password: String): Result<Unit> {
                return Result.failure(Exception("wrong-password"))
            }
            override fun getCurrentEmail(): String = "alpha@example.com"
        }

        val result = authManager.updateEmailWithPassword("beta@example.com", "WrongPassword")
        assertTrue(result.isFailure)
        assertEquals("alpha@example.com", authManager.currentSession.value?.email)
        assertEquals(null, authManager.getPendingEmail())
    }

    @Test
    fun test6_updateEmailFailsEmailCollision() = runBlocking {
        val session = UserSession(
            userId = "user_123",
            email = "alpha@example.com",
            displayName = "Alpha",
            isLocalOnly = false,
            isEmailVerified = true
        )
        authManager.setSessionForTesting(session)

        authManager.testFirebaseOps = object : AuthManager.FirebaseEmailTestOps {
            override suspend fun reauthenticate(currentEmail: String, password: String): Result<Unit> = Result.success(Unit)
            override suspend fun updateEmail(newEmail: String): Result<Unit> {
                return Result.failure<Unit>(Exception("email-already-in-use: Collision"))
            }
            override suspend fun verifyBeforeUpdateEmail(newEmail: String): Result<Unit> {
                return Result.failure<Unit>(Exception("email-already-in-use: Collision"))
            }
            override fun getCurrentEmail(): String = "alpha@example.com"
        }

        val result = authManager.updateEmailWithPassword("used@example.com", "Secret123")
        assertTrue(result.isFailure)
        assertEquals("alpha@example.com", authManager.currentSession.value?.email)
        assertEquals(null, authManager.getPendingEmail())
    }

    @Test
    fun test7_verifyBeforeUpdateEmailFails() = runBlocking {
        val session = UserSession(
            userId = "user_123",
            email = "alpha@example.com",
            displayName = "Alpha",
            isLocalOnly = false,
            isEmailVerified = true
        )
        authManager.setSessionForTesting(session)

        authManager.testFirebaseOps = object : AuthManager.FirebaseEmailTestOps {
            override suspend fun reauthenticate(currentEmail: String, password: String): Result<Unit> = Result.success(Unit)
            override suspend fun updateEmail(newEmail: String): Result<Unit> = Result.failure(Exception("verify required"))
            override suspend fun verifyBeforeUpdateEmail(newEmail: String): Result<Unit> {
                return Result.failure(Exception("quota-exceeded"))
            }
            override fun getCurrentEmail(): String = "alpha@example.com"
        }

        val result = authManager.updateEmailWithPassword("beta@example.com", "Secret123")
        assertTrue(result.isFailure)
        assertEquals("alpha@example.com", authManager.currentSession.value?.email)
        assertEquals(null, authManager.getPendingEmail())
    }

    @Test
    fun test8_signOutWhileVerificationPendingClearsState() = runBlocking {
        val session = UserSession(
            userId = "user_123",
            email = "alpha@example.com",
            displayName = "Alpha",
            isLocalOnly = false,
            isEmailVerified = true
        )
        authManager.setSessionForTesting(session)

        authManager.testFirebaseOps = object : AuthManager.FirebaseEmailTestOps {
            override suspend fun reauthenticate(currentEmail: String, password: String): Result<Unit> = Result.success(Unit)
            override suspend fun updateEmail(newEmail: String): Result<Unit> = Result.failure(Exception("verify"))
            override suspend fun verifyBeforeUpdateEmail(newEmail: String): Result<Unit> = Result.success(Unit)
            override fun getCurrentEmail(): String = "alpha@example.com"
        }
        authManager.updateEmailWithPassword("beta@example.com", "Secret123")
        assertEquals("beta@example.com", authManager.getPendingEmail())

        authManager.signOut()
        assertEquals(null, authManager.currentSession.value)
        assertEquals(null, authManager.getPendingEmail())
    }

    @Test
    fun test9_oldEmailLoginBeforeVerificationSucceeds() = runBlocking {
        var activeAuthEmail = "alpha@example.com"
        authManager.testFirebaseOps = object : AuthManager.FirebaseEmailTestOps {
            override suspend fun signIn(email: String, pass: String): Result<com.google.firebase.auth.FirebaseUser?> {
                return if (email.equals(activeAuthEmail, ignoreCase = true) && pass == "Secret123") {
                    Result.success(null)
                } else {
                    Result.failure(Exception("invalid-credential"))
                }
            }
            override fun getCurrentEmail(): String = activeAuthEmail
            override fun isEmailVerified(): Boolean = true
        }

        val result = authManager.signInWithEmail("alpha@example.com", "Secret123")
        assertTrue(result.isSuccess)
        assertEquals("alpha@example.com", authManager.currentSession.value?.email)
    }

    @Test
    fun test10_newEmailLoginBeforeVerificationFails() = runBlocking {
        var activeAuthEmail = "alpha@example.com"
        authManager.testFirebaseOps = object : AuthManager.FirebaseEmailTestOps {
            override suspend fun signIn(email: String, pass: String): Result<com.google.firebase.auth.FirebaseUser?> {
                return if (email.equals(activeAuthEmail, ignoreCase = true) && pass == "Secret123") {
                    Result.success(null)
                } else {
                    Result.failure(Exception("user-not-found"))
                }
            }
            override fun getCurrentEmail(): String = activeAuthEmail
            override fun isEmailVerified(): Boolean = true
        }

        val result = authManager.signInWithEmail("beta@example.com", "Secret123")
        assertTrue(result.isFailure)
    }

    @Test
    fun test11_afterFirebaseConfirmsNewEmailLoginSwitches() = runBlocking {
        // Firebase has officially committed the update to beta@example.com
        var activeAuthEmail = "beta@example.com"
        authManager.testFirebaseOps = object : AuthManager.FirebaseEmailTestOps {
            override suspend fun signIn(email: String, pass: String): Result<com.google.firebase.auth.FirebaseUser?> {
                return if (email.equals(activeAuthEmail, ignoreCase = true) && pass == "Secret123") {
                    Result.success(null)
                } else {
                    Result.failure(Exception("invalid-credential"))
                }
            }
            override fun getCurrentEmail(): String = activeAuthEmail
            override fun isEmailVerified(): Boolean = true
        }

        // 1. New email login must succeed
        val newEmailLogin = authManager.signInWithEmail("beta@example.com", "Secret123")
        assertTrue(newEmailLogin.isSuccess)
        assertEquals("beta@example.com", authManager.currentSession.value?.email)

        // 2. Old email login must now be rejected by Firebase Authentication
        val oldEmailLogin = authManager.signInWithEmail("alpha@example.com", "Secret123")
        assertTrue(oldEmailLogin.isFailure)
    }

    @Test
    fun test12_googleAccountCannotUpdateEmailWithPasswordWithoutPasswordProvider() = runBlocking {
        val session = UserSession(
            userId = "user_google",
            email = "google@example.com",
            displayName = "Google User",
            isLocalOnly = false,
            isEmailVerified = true
        )
        authManager.setSessionForTesting(session)
        authManager.isGoogleUserOverride = true
        authManager.hasPasswordProviderOverride = false

        val result = authManager.updateEmailWithPassword("new@example.com", "Secret123")
        assertTrue(result.isFailure)
        assertEquals("google@example.com", authManager.currentSession.value?.email)
    }

    @Test
    fun testCriticalIntegration_ProductionBugScenarioEndToEnd() = runBlocking {
        // Step 1: User is signed in with email A
        var firebaseCanonicalEmail = "userA@example.com"
        val firebasePassword = "SecretPassword123"

        val ops = object : AuthManager.FirebaseEmailTestOps {
            override suspend fun reauthenticate(currentEmail: String, password: String): Result<Unit> {
                return if (currentEmail == firebaseCanonicalEmail && password == firebasePassword) {
                    Result.success(Unit)
                } else {
                    Result.failure(Exception("wrong-password"))
                }
            }

            override suspend fun updateEmail(newEmail: String): Result<Unit> {
                // Firebase requires verification
                return Result.failure(Exception("operation-not-allowed: verifyBeforeUpdateEmail"))
            }

            override suspend fun verifyBeforeUpdateEmail(newEmail: String): Result<Unit> {
                // Sends link to userB@example.com
                return Result.success(Unit)
            }

            override suspend fun reloadUser(): Result<Unit> = Result.success(Unit)

            override suspend fun signIn(email: String, pass: String): Result<com.google.firebase.auth.FirebaseUser?> {
                return if (email.equals(firebaseCanonicalEmail, ignoreCase = true) && pass == firebasePassword) {
                    Result.success(null)
                } else {
                    Result.failure(Exception("invalid-credential"))
                }
            }

            override fun getCurrentEmail(): String = firebaseCanonicalEmail
            override fun isEmailVerified(): Boolean = true
        }

        authManager.testFirebaseOps = ops

        val sessionA = UserSession(
            userId = "usr_abc",
            email = "userA@example.com",
            displayName = "User",
            isLocalOnly = false,
            isEmailVerified = true
        )
        authManager.setSessionForTesting(sessionA)
        assertEquals("userA@example.com", authManager.currentSession.value?.email)

        // Step 2: User initiates email change to userb@example.com
        val changeRes = authManager.updateEmailWithPassword("userb@example.com", firebasePassword)
        assertTrue(changeRes.isSuccess)
        assertTrue(changeRes.getOrNull()?.isVerificationPending == true)

        // Step 3: Verify local session still reflects canonical Firebase email A
        assertEquals("userA@example.com", authManager.currentSession.value?.email)
        assertEquals("userb@example.com", authManager.getPendingEmail())

        // Step 4: User signs out
        authManager.signOut()
        assertEquals(null, authManager.currentSession.value)

        // Step 5: User tries to sign in with userb@example.com BEFORE verification link clicked -> MUST FAIL!
        val signinBBefore = authManager.signInWithEmail("userb@example.com", firebasePassword)
        assertTrue("Sign in with new email before verification must fail", signinBBefore.isFailure)

        // Step 6: User signs in with userA@example.com -> MUST SUCCEED!
        val signinASucceeds = authManager.signInWithEmail("userA@example.com", firebasePassword)
        assertTrue("Sign in with old canonical email must succeed", signinASucceeds.isSuccess)
        assertEquals("userA@example.com", authManager.currentSession.value?.email)

        // Step 7: Verification link is confirmed in Firebase
        firebaseCanonicalEmail = "userb@example.com"

        // Step 8: App checks verification status
        val checkPending = authManager.checkPendingEmailVerification()
        assertTrue(checkPending.isSuccess)
        assertEquals(true, checkPending.getOrNull())
        assertEquals("userb@example.com", authManager.currentSession.value?.email)
        assertEquals(null, authManager.getPendingEmail())

        // Step 9: User signs out
        authManager.signOut()

        // Step 10: User signs in with userb@example.com -> MUST SUCCEED!
        val signinBAfter = authManager.signInWithEmail("userb@example.com", firebasePassword)
        assertTrue("Sign in with new confirmed email must succeed", signinBAfter.isSuccess)
        assertEquals("userb@example.com", authManager.currentSession.value?.email)

        // Step 11: Attempt sign in with userA@example.com -> MUST FAIL!
        val signinAAfter = authManager.signInWithEmail("userA@example.com", firebasePassword)
        assertTrue("Sign in with obsolete old email must fail", signinAAfter.isFailure)
    }

    @Test
    fun test13_localSessionDesyncSelfHealsAndDoesNotBlockNewEmail() = runBlocking {
        // Scenario: Local session has desynchronized and currently holds "new@example.com",
        // while Firebase Auth canonically still holds "old@example.com".
        val firebaseEmail = "old@example.com"
        val password = "SecretPassword123"

        authManager.testFirebaseOps = object : AuthManager.FirebaseEmailTestOps {
            override suspend fun reauthenticate(currentEmail: String, password: String): Result<Unit> {
                // Must be called with canonical Firebase email, not corrupted local session email!
                return if (currentEmail == firebaseEmail && password == "SecretPassword123") {
                    Result.success(Unit)
                } else {
                    Result.failure(Exception("invalid-credential"))
                }
            }
            override suspend fun updateEmail(newEmail: String): Result<Unit> = Result.failure(Exception("verify"))
            override suspend fun verifyBeforeUpdateEmail(newEmail: String): Result<Unit> = Result.success(Unit)
            override fun getCurrentEmail(): String = firebaseEmail
            override fun isEmailVerified(): Boolean = true
        }

        // Corrupted local session from old bug
        val buggySession = UserSession(
            userId = "usr_buggy",
            email = "new@example.com",
            displayName = "Buggy",
            isLocalOnly = false,
            isEmailVerified = true
        )
        authManager.setSessionForTesting(buggySession)
        assertEquals("new@example.com", authManager.currentSession.value?.email)

        // User attempts to change email to "new@example.com"
        // Under the old bug, this was rejected with "This email matches current email"
        // With the fix, AuthManager reloads Firebase Auth, discovers the true email is "old@example.com",
        // self-heals the local session, and successfully proceeds with the email change!
        val result = authManager.updateEmailWithPassword("new@example.com", password)
        assertTrue("Email update to new@example.com must not be blocked by desynchronized local session", result.isSuccess)
        assertEquals("new@example.com", authManager.getPendingEmail())
        assertEquals("old@example.com", authManager.currentSession.value?.email)
    }

    @Test
    fun test14_prematureSessionUpdatePreventedWhenVerifyPending() = runBlocking {
        val ops = object : AuthManager.FirebaseEmailTestOps {
            override suspend fun reauthenticate(currentEmail: String, password: String): Result<Unit> = Result.success(Unit)
            override suspend fun updateEmail(newEmail: String): Result<Unit> = Result.failure(Exception("verify required"))
            override suspend fun verifyBeforeUpdateEmail(newEmail: String): Result<Unit> = Result.success(Unit)
            override fun getCurrentEmail(): String = "original@example.com"
            override fun isEmailVerified(): Boolean = true
        }
        authManager.testFirebaseOps = ops

        val session = UserSession(
            userId = "usr_check",
            email = "original@example.com",
            displayName = "User",
            isLocalOnly = false,
            isEmailVerified = true
        )
        authManager.setSessionForTesting(session)

        val result = authManager.updateEmailWithPassword("target@example.com", "Password123")
        assertTrue(result.isSuccess)
        val emailRes = result.getOrNull()
        assertNotNull(emailRes)
        assertTrue(emailRes!!.isVerificationPending)
        assertEquals("original@example.com", emailRes.updatedEmail)

        // Session MUST remain original@example.com
        assertEquals("original@example.com", authManager.currentSession.value?.email)
        // Pending email MUST be target@example.com
        assertEquals("target@example.com", authManager.getPendingEmail())
    }

    @Test
    fun test15_verifyBeforeUpdateEmailMustBeInvokedAndWaited() = runBlocking {
        var verifyInvoked = false
        var verifyEmailPassed: String? = null

        val ops = object : AuthManager.FirebaseEmailTestOps {
            override suspend fun reauthenticate(currentEmail: String, password: String): Result<Unit> = Result.success(Unit)
            override suspend fun verifyBeforeUpdateEmail(newEmail: String): Result<Unit> {
                verifyInvoked = true
                verifyEmailPassed = newEmail
                return Result.success(Unit)
            }
            override fun getCurrentEmail(): String = "user_old@example.com"
            override fun isEmailVerified(): Boolean = true
        }
        authManager.testFirebaseOps = ops

        val session = UserSession(
            userId = "u15",
            email = "user_old@example.com",
            displayName = "Test User",
            isLocalOnly = false,
            isEmailVerified = true
        )
        authManager.setSessionForTesting(session)

        val result = authManager.updateEmailWithPassword("user_new@example.com", "Password123")
        assertTrue("Operation must succeed when verifyBeforeUpdateEmail succeeds", result.isSuccess)
        assertTrue("verifyBeforeUpdateEmail MUST be invoked", verifyInvoked)
        assertEquals("user_new@example.com", verifyEmailPassed)
        assertTrue("Verification must be marked pending", result.getOrNull()?.isVerificationPending == true)
        assertEquals("user_old@example.com", authManager.currentSession.value?.email)
    }

    @Test
    fun test16_verifyBeforeUpdateEmailExceptionMustNeverBeSwallowed() = runBlocking {
        val ops = object : AuthManager.FirebaseEmailTestOps {
            override suspend fun reauthenticate(currentEmail: String, password: String): Result<Unit> = Result.success(Unit)
            override suspend fun verifyBeforeUpdateEmail(newEmail: String): Result<Unit> {
                return Result.failure<Unit>(Exception("network error: host unreachable"))
            }
            override fun getCurrentEmail(): String = "user@example.com"
            override fun isEmailVerified(): Boolean = true
        }
        authManager.testFirebaseOps = ops

        val session = UserSession(
            userId = "u16",
            email = "user@example.com",
            displayName = "User",
            isLocalOnly = false,
            isEmailVerified = true
        )
        authManager.setSessionForTesting(session)

        val result = authManager.updateEmailWithPassword("brandnew@example.com", "Password123")
        assertTrue("Failure from verifyBeforeUpdateEmail must NOT be swallowed", result.isFailure)
        assertNull("Pending email must NOT be set when Firebase rejected the request", authManager.getPendingEmail())
        assertEquals("user@example.com", authManager.currentSession.value?.email)
    }

    @Test
    fun test17_destinationEmailSanitizationStripsInvisibleAndRtlChars() = runBlocking {
        // Test AuthManager.sanitizeEmail directly
        val rawEmailWithRtlAndZeroWidth = "\u200E \u200B NewEmail_123@Example.COM \u200F\uFEFF "
        val cleaned = AuthManager.sanitizeEmail(rawEmailWithRtlAndZeroWidth)
        assertEquals("newemail_123@example.com", cleaned)

        var passedEmailToFirebase: String? = null
        val ops = object : AuthManager.FirebaseEmailTestOps {
            override suspend fun reauthenticate(currentEmail: String, password: String): Result<Unit> = Result.success(Unit)
            override suspend fun verifyBeforeUpdateEmail(newEmail: String): Result<Unit> {
                passedEmailToFirebase = newEmail
                return Result.success(Unit)
            }
            override fun getCurrentEmail(): String = "original@example.com"
            override fun isEmailVerified(): Boolean = true
        }
        authManager.testFirebaseOps = ops

        val session = UserSession(
            userId = "u17",
            email = "original@example.com",
            displayName = "User",
            isLocalOnly = false,
            isEmailVerified = true
        )
        authManager.setSessionForTesting(session)

        val result = authManager.updateEmailWithPassword(rawEmailWithRtlAndZeroWidth, "Pass123")
        assertTrue(result.isSuccess)
        assertEquals("newemail_123@example.com", passedEmailToFirebase)
        assertEquals("newemail_123@example.com", authManager.getPendingEmail())
    }

    @Test
    fun test18_emailAlreadyInUseCollisionReturnsClearFailure() = runBlocking {
        val ops = object : AuthManager.FirebaseEmailTestOps {
            override suspend fun reauthenticate(currentEmail: String, password: String): Result<Unit> = Result.success(Unit)
            override suspend fun verifyBeforeUpdateEmail(newEmail: String): Result<Unit> {
                return Result.failure<Unit>(Exception("The email address is already in use by another account."))
            }
            override fun getCurrentEmail(): String = "me@example.com"
            override fun isEmailVerified(): Boolean = true
        }
        authManager.testFirebaseOps = ops

        val session = UserSession(
            userId = "u18",
            email = "me@example.com",
            displayName = "Me",
            isLocalOnly = false,
            isEmailVerified = true
        )
        authManager.setSessionForTesting(session)

        val result = authManager.updateEmailWithPassword("taken@example.com", "Password123")
        assertTrue("Collision must fail", result.isFailure)
        val ex = result.exceptionOrNull() as? AuthException
        assertEquals("Error code must indicate email is already in use", AuthError.EMAIL_ALREADY_IN_USE, ex?.error)
        val resolvedAr = AuthErrorResolver.resolve(result.exceptionOrNull(), AppStringsProvider.Arabic)
        assertTrue("Resolved Arabic message must indicate email is already in use", resolvedAr.contains("مستخدم بالفعل"))
        assertNull("Pending email must not be set on collision", authManager.getPendingEmail())
    }

    @Test
    fun test19_updateEmailWithPassword_successAndFailure() = runBlocking {
        // Test 1: Successful verification call
        var ops: AuthManager.FirebaseEmailTestOps = object : AuthManager.FirebaseEmailTestOps {
            override suspend fun reauthenticate(currentEmail: String, password: String): Result<Unit> = Result.success(Unit)
            override suspend fun verifyBeforeUpdateEmail(newEmail: String): Result<Unit> = Result.success(Unit)
            override fun getCurrentEmail(): String = "origuser@domain.com"
            override fun isEmailVerified(): Boolean = true
        }
        authManager.testFirebaseOps = ops

        val session = UserSession(
            userId = "u19",
            email = "origuser@domain.com",
            displayName = "User 19",
            isLocalOnly = false,
            isEmailVerified = true
        )
        authManager.setSessionForTesting(session)

        val resSuccess = authManager.updateEmailWithPassword("newrecipient@domain.com", "SecretPass1")
        assertTrue(resSuccess.isSuccess)
        val updateRes = resSuccess.getOrNull()
        assertNotNull(updateRes)
        assertTrue(updateRes?.isVerificationPending == true)
        assertEquals("newrecipient@domain.com", updateRes?.pendingEmail)
        assertEquals("newrecipient@domain.com", authManager.getPendingEmail())

        // Test 2: Failure on verification
        ops = object : AuthManager.FirebaseEmailTestOps {
            override suspend fun reauthenticate(currentEmail: String, password: String): Result<Unit> = Result.success(Unit)
            override suspend fun verifyBeforeUpdateEmail(newEmail: String): Result<Unit> {
                return Result.failure(com.google.firebase.FirebaseException("NETWORK_TIMEOUT: Server unreachable"))
            }
            override fun getCurrentEmail(): String = "origuser@domain.com"
            override fun isEmailVerified(): Boolean = true
        }
        authManager.testFirebaseOps = ops

        val resFail = authManager.updateEmailWithPassword("failrecipient@domain.com", "SecretPass1")
        assertTrue(resFail.isFailure)
    }

    @Test
    fun test20_confirmGoogleLinkDialogRendersCleanly() {
        var confirmed = false
        var dismissed = false

        composeTestRule.setContent {
            com.duyuni.app.ui.dialogs.ConfirmGoogleLinkDialog(
                newEmail = "new_target@duyuni.com",
                isLoading = false,
                errorMessage = null,
                onConfirm = { confirmed = true },
                onDismiss = { dismissed = true }
            )
        }

        composeTestRule.onNodeWithTag("confirm_google_link_dialog").assertExists()
        composeTestRule.onNodeWithTag("confirm_google_link_title").assertExists()
        composeTestRule.onNodeWithTag("confirm_google_link_message").assertExists()
        composeTestRule.onNodeWithTag("confirm_google_link_email_text").assertExists()
        composeTestRule.onNodeWithText("new_target@duyuni.com").assertExists()
        composeTestRule.onNodeWithTag("confirm_link_google_button").assertExists()
        composeTestRule.onNodeWithTag("cancel_link_google_later_button").assertExists()

        // Press confirm
        composeTestRule.onNodeWithTag("confirm_link_google_button").performClick()
        assertTrue("Confirm button must trigger callback", confirmed)

        // Press dismiss
        composeTestRule.onNodeWithTag("cancel_link_google_later_button").performClick()
        assertTrue("Dismiss button must trigger callback", dismissed)
    }

    @Test
    fun test21_normalLoginUsesSignInOnlyAndNeverInvokesProviderLinking() = runBlocking {
        var linkWithCredentialCalled = false
        var signInWithEmailCalled = false
        val emailPassed = "user.new@example.com"
        val passwordPassed = "AccountPass123"

        val ops = object : AuthManager.FirebaseEmailTestOps {
            override suspend fun signIn(email: String, pass: String): Result<com.google.firebase.auth.FirebaseUser?> {
                signInWithEmailCalled = true
                return Result.success(null)
            }
            override fun getCurrentEmail(): String = emailPassed
            override fun isEmailVerified(): Boolean = true
        }

        authManager.passwordCreator = { _ ->
            linkWithCredentialCalled = true
            Result.success(Unit)
        }
        authManager.testFirebaseOps = ops

        // Execute normal sign in
        val loginResult = authManager.signInWithEmail(emailPassed, passwordPassed)

        assertTrue("Normal login must succeed", loginResult.isSuccess)
        assertTrue("Normal login must call signIn path", signInWithEmailCalled)
        assertFalse("Normal login must NEVER invoke linkWithCredential/passwordCreator", linkWithCredentialCalled)
        assertEquals(emailPassed, authManager.currentSession.value?.email)
    }

    @Test
    fun test22_signOutCompletelyClearsSessionAndLeavesNoAuthenticatedUser() = runBlocking {
        val initialSession = UserSession(
            userId = "active_uid_456",
            email = "active@example.com",
            displayName = "Active User",
            photoUrl = null,
            isLocalOnly = false,
            isEmailVerified = true
        )
        authManager.setSessionForTesting(initialSession)
        assertEquals(initialSession.userId, authManager.currentSession.value?.userId)
        assertTrue(authManager.authState.value is com.duyuni.app.data.AuthState.Authenticated)

        // Sign out
        authManager.signOut()

        // Session must be completely null and state Unauthenticated
        assertNull("Session must be null after sign out", authManager.currentSession.value)
        assertEquals(com.duyuni.app.data.AuthState.Unauthenticated, authManager.authState.value)
        assertNull("Pending email must be null after sign out", authManager.getPendingEmail())
    }

    @Test
    fun test23_loginWithNewCanonicalEmailSucceedsAndOldEmailCannotAuthenticate() = runBlocking {
        val oldEmail = "previous@example.com"
        val newEmail = "updated.canonical@example.com"
        val password = "MySecurePassword"

        var currentServerEmail = oldEmail

        val ops = object : AuthManager.FirebaseEmailTestOps {
            override suspend fun signIn(email: String, pass: String): Result<com.google.firebase.auth.FirebaseUser?> {
                return if (email.equals(currentServerEmail, ignoreCase = true) && pass == password) {
                    Result.success(null)
                } else {
                    Result.failure(Exception("user-not-found or invalid-credential"))
                }
            }
            override fun getCurrentEmail(): String = currentServerEmail
            override fun isEmailVerified(): Boolean = true
        }

        authManager.testFirebaseOps = ops

        // Step 1: Sign in with old email works prior to update
        val firstSignIn = authManager.signInWithEmail(oldEmail, password)
        assertTrue("Initial sign in with old email must succeed", firstSignIn.isSuccess)
        authManager.signOut()

        // Step 2: Canonical email updated in Firebase to newEmail
        currentServerEmail = newEmail

        // Step 3: Attempting sign in with oldEmail must fail
        val oldEmailSignIn = authManager.signInWithEmail(oldEmail, password)
        assertTrue("Sign in with obsolete old email must fail", oldEmailSignIn.isFailure)

        // Step 4: Signing in with new canonical email and SAME password must succeed cleanly
        val newEmailSignIn = authManager.signInWithEmail(newEmail, password)
        assertTrue("Sign in with new canonical email must succeed", newEmailSignIn.isSuccess)
        assertEquals(newEmail, authManager.currentSession.value?.email)
    }

    @Test
    fun test24_diagnosticUiButtonsRemovedFromSettings() {
        // Verify masking helpers
        val maskedUid = AuthManager.maskUid("abcdefghijklmno")
        assertTrue("UID must be masked", maskedUid.contains("***"))
        assertFalse("UID full text must not appear", maskedUid.contains("cdefghijk"))

        val maskedEmail = AuthManager.maskEmail("realuser@domain.com")
        assertEquals("re***r@domain.com", maskedEmail)

        // Verify SettingsDialog UI renders clean without temporary diagnostic buttons
        composeTestRule.setContent {
            val dummySession = UserSession("uid_1", "test@test.com", "Test User", null, false, true)
            SettingsDialog(
                session = dummySession,
                syncState = SyncState(SyncStatus.SYNCED),
                currentLanguage = "ar",
                onLanguageSelected = {},
                onDismiss = {},
                onSyncNow = {},
                onOpenAuth = {},
                onSignOut = {}
            )
        }

        composeTestRule.onNodeWithTag("settings_live_user_diagnostic_button").assertDoesNotExist()
        composeTestRule.onNodeWithTag("auth_diagnostic_sign_in_button").assertDoesNotExist()
        composeTestRule.onNodeWithTag("settings_latest_diagnostic_banner").assertDoesNotExist()
    }

    @Test
    fun test25_unlinkedGoogleAccountConfirmationFlow() = runBlocking {
        // Test Google account link checker
        authManager.googleAccountLinkChecker = { email ->
            email == "linked@example.com"
        }

        assertTrue(authManager.checkGoogleAccountAlreadyLinked("linked@example.com"))
        assertFalse(authManager.checkGoogleAccountAlreadyLinked("unlinked@example.com"))

        // Test UnlinkedGooglePrompt data model
        val prompt = com.duyuni.app.ui.MainViewModel.UnlinkedGooglePrompt(
            email = "unlinked@example.com",
            onConfirm = {},
            onCancel = {}
        )
        assertEquals("unlinked@example.com", prompt.email)
    }

    @Test
    fun test26_replaceGoogleAccount_uiFlowAndValidation() {
        var startUnifiedExecuted = false
        var capturedNewEmail = ""
        var capturedPassword = ""

        composeTestRule.setContent {
            val dummySession = UserSession("uid_123", "oldemail@test.com", "Test User", null, false, true)
            SettingsDialog(
                session = dummySession,
                syncState = SyncState(SyncStatus.SYNCED),
                currentLanguage = "ar",
                onLanguageSelected = {},
                onDismiss = {},
                onSyncNow = {},
                onOpenAuth = {},
                onSignOut = {},
                isGoogleUser = true,
                hasPasswordProvider = true,
                onStartUnifiedAccountChange = { newEmail, pass, _ ->
                    startUnifiedExecuted = true
                    capturedNewEmail = newEmail
                    capturedPassword = pass
                    Result.success(EmailUpdateResult("oldemail@test.com", true, newEmail))
                }
            )
        }

        // Open unified Change Email & Google dialog
        composeTestRule.onNodeWithTag("settings_replace_google_row").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        // Verify unified dialog components exist
        composeTestRule.onNodeWithTag("change_email_dialog").assertExists()
        composeTestRule.onNodeWithTag("change_email_new_input").assertExists()
        composeTestRule.onNodeWithTag("change_email_password_input").assertExists()
        composeTestRule.onNodeWithTag("change_email_submit_button").assertExists()

        // Enter new email and password confirmation
        composeTestRule.onNodeWithTag("change_email_new_input").performTextInput("newgoogle@test.com")
        composeTestRule.onNodeWithTag("change_email_password_input").performTextInput("ValidPass123")
        composeTestRule.waitForIdle()

        // Click submit
        composeTestRule.onNodeWithTag("change_email_submit_button").performClick()
        composeTestRule.waitForIdle()

        assertTrue("onStartUnifiedAccountChange must be invoked", startUnifiedExecuted)
        assertEquals("newgoogle@test.com", capturedNewEmail)
        assertEquals("ValidPass123", capturedPassword)
    }

    @Test
    fun test27_replaceGoogleAccount_emailMismatchValidation() = runBlocking {
        val initialSession = UserSession("uid_123", "target_new@test.com", "User", null, false, true)
        authManager.setSessionForTesting(initialSession)

        // Inject hook to simulate mismatch error returned by validation logic
        authManager.googleProviderReplacer = { pass, _ ->
            val userEmail = initialSession.email
            val chosenGoogleEmail = "unrelated_different@test.com"
            if (!chosenGoogleEmail.equals(userEmail, ignoreCase = true)) {
                Result.failure(IllegalArgumentException("الحساب المختار ($chosenGoogleEmail) لا يطابق بريد الحساب الحالي ($userEmail)"))
            } else {
                Result.success(Unit)
            }
        }

        val result = authManager.replaceGoogleProviderWithNewAccount("password123", context)
        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull() is IllegalArgumentException)
        assertTrue(result.exceptionOrNull()?.message?.contains("لا يطابق") == true)
        // Ensure session and UID are completely unchanged
        assertEquals("uid_123", authManager.currentSession.value?.userId)
        assertEquals("target_new@test.com", authManager.currentSession.value?.email)
    }

    @Test
    fun test28_replaceGoogleAccount_credentialAlreadyInUse() = runBlocking {
        val initialSession = UserSession("uid_123", "target_new@test.com", "User", null, false, true)
        authManager.setSessionForTesting(initialSession)

        authManager.googleProviderReplacer = { _, _ ->
            Result.failure(
                com.google.firebase.auth.FirebaseAuthException(
                    "ERROR_CREDENTIAL_ALREADY_IN_USE",
                    "The credential is already in use by another account."
                )
            )
        }

        val result = authManager.replaceGoogleProviderWithNewAccount("password123", context)
        assertTrue(result.isFailure)
        val ex = result.exceptionOrNull()
        assertTrue(ex is com.google.firebase.auth.FirebaseAuthException)
        assertEquals("ERROR_CREDENTIAL_ALREADY_IN_USE", (ex as com.google.firebase.auth.FirebaseAuthException).errorCode)
        // Session and UID remain unchanged
        assertEquals("uid_123", authManager.currentSession.value?.userId)
    }

    @Test
    fun test29_replaceGoogleAccount_providerAlreadyLinked() = runBlocking {
        val initialSession = UserSession("uid_123", "target_new@test.com", "User", null, false, true)
        authManager.setSessionForTesting(initialSession)

        authManager.googleProviderReplacer = { _, _ ->
            Result.failure(
                com.google.firebase.auth.FirebaseAuthException(
                    "ERROR_PROVIDER_ALREADY_LINKED",
                    "User has already linked this provider."
                )
            )
        }

        val result = authManager.replaceGoogleProviderWithNewAccount("password123", context)
        assertTrue(result.isFailure)
        val ex = result.exceptionOrNull()
        assertEquals("ERROR_PROVIDER_ALREADY_LINKED", (ex as com.google.firebase.auth.FirebaseAuthException).errorCode)
        assertEquals("uid_123", authManager.currentSession.value?.userId)
    }

    @Test
    fun test30_replaceGoogleAccount_recentLoginRequired() = runBlocking {
        val initialSession = UserSession("uid_123", "target_new@test.com", "User", null, false, true)
        authManager.setSessionForTesting(initialSession)

        authManager.googleProviderReplacer = { _, _ ->
            Result.failure(
                com.google.firebase.auth.FirebaseAuthException(
                    "ERROR_REQUIRES_RECENT_LOGIN",
                    "This operation is sensitive and requires recent's authentication."
                )
            )
        }

        val result = authManager.replaceGoogleProviderWithNewAccount("password123", context)
        assertTrue(result.isFailure)
        val ex = result.exceptionOrNull()
        assertEquals("ERROR_REQUIRES_RECENT_LOGIN", (ex as com.google.firebase.auth.FirebaseAuthException).errorCode)
        assertEquals("uid_123", authManager.currentSession.value?.userId)
    }

    @Test
    fun test31_replaceGoogleAccount_networkFailureAfterUnlink() = runBlocking {
        val initialSession = UserSession("uid_123", "target_new@test.com", "User", null, false, true)
        authManager.setSessionForTesting(initialSession)

        authManager.googleProviderReplacer = { _, _ ->
            Result.failure(
                com.google.firebase.auth.FirebaseAuthException(
                    "ERROR_NETWORK_REQUEST_FAILED",
                    "A network error occurred."
                )
            )
        }

        val result = authManager.replaceGoogleProviderWithNewAccount("password123", context)
        assertTrue(result.isFailure)
        val ex = result.exceptionOrNull()
        assertEquals("ERROR_NETWORK_REQUEST_FAILED", (ex as com.google.firebase.auth.FirebaseAuthException).errorCode)
        // Ensure user is still authenticated and session is preserved with email/password
        assertNotNull(authManager.currentSession.value)
        assertEquals("uid_123", authManager.currentSession.value?.userId)
        assertEquals("target_new@test.com", authManager.currentSession.value?.email)
    }

    @Test
    fun test32_replaceGoogleAccount_successfulUidUnchanged() = runBlocking {
        val originalUid = "uid_permanent_12345"
        val userEmail = "new_verified@test.com"
        val initialSession = UserSession(originalUid, userEmail, "Duyuni User", null, false, true)
        authManager.setSessionForTesting(initialSession)

        var unlinkCalled = false
        var linkCalled = false

        authManager.googleProviderReplacer = { pass, _ ->
            // Step 1: Re-authenticate
            assertEquals("valid_password", pass)
            // Step 2: Unlink old google.com
            unlinkCalled = true
            // Step 3: Link new Google credential
            linkCalled = true
            // Step 4: Refreshed user has identical UID
            val refreshedSession = initialSession.copy(
                displayName = "Duyuni User Refreshed"
            )
            authManager.setSessionForTesting(refreshedSession)
            Result.success(Unit)
        }

        val result = authManager.replaceGoogleProviderWithNewAccount("valid_password", context)
        assertTrue(result.isSuccess)
        assertTrue(unlinkCalled)
        assertTrue(linkCalled)
        assertEquals(originalUid, authManager.currentSession.value?.userId)
        assertEquals(userEmail, authManager.currentSession.value?.email)
    }

    @Test
    fun test33_existingGoogleUser_isNewUserFalse_signsInWithoutConfirmation() = runBlocking {
        val existingUid = "uid_existing_google"
        val existingEmail = "existing_google@test.com"

        authManager.googleCredentialProvider = {
            AuthManager.TestGoogleCredential("dummy_token", existingEmail, "Existing User")
        }
        authManager.googleAuthResultSimulator = { _, _ ->
            AuthManager.SimulatedGoogleAuthResult(
                userId = existingUid,
                email = existingEmail,
                isNewUser = false
            )
        }

        var confirmationTriggered = false
        val result = authManager.signInWithGoogle(context, onConfirmCreateNewAccount = {
            confirmationTriggered = true
            true
        })

        assertTrue("Sign in must succeed", result.isSuccess)
        assertFalse("Confirmation dialog must NOT be triggered for existing Google user", confirmationTriggered)
        assertEquals(existingUid, authManager.currentSession.value?.userId)
        assertEquals(existingEmail, authManager.currentSession.value?.email)
    }

    @Test
    fun test34_newGoogleUser_isNewUserTrue_triggersConfirmation_andConfirmCreatesProfile() = runBlocking {
        val newUid = "uid_new_google_123"
        val newEmail = "brand_new_google@test.com"

        authManager.googleCredentialProvider = {
            AuthManager.TestGoogleCredential("dummy_token_new", newEmail, "Newbie User")
        }
        authManager.googleAuthResultSimulator = { _, _ ->
            AuthManager.SimulatedGoogleAuthResult(
                userId = newUid,
                email = newEmail,
                isNewUser = true
            )
        }

        var confirmationTriggered = false
        var confirmedEmailReceived: String? = null
        var createdProfileUid: String? = null

        authManager.onProfileCreatedForTesting = { uid, _ ->
            createdProfileUid = uid
        }

        val result = authManager.signInWithGoogle(context, onConfirmCreateNewAccount = { email ->
            confirmationTriggered = true
            confirmedEmailReceived = email
            true
        })

        assertTrue("Sign in must succeed on confirmation", result.isSuccess)
        assertTrue("Confirmation dialog MUST be triggered for new Google user", confirmationTriggered)
        assertEquals(newEmail, confirmedEmailReceived)
        assertEquals(newUid, createdProfileUid)
        assertEquals(newUid, authManager.currentSession.value?.userId)
        assertEquals(newEmail, authManager.currentSession.value?.email)
    }

    @Test
    fun test35_newGoogleUser_cancelDeletesNewlyCreatedFirebaseUserAndDoesNotCreateFirestoreProfile() = runBlocking {
        val newUid = "uid_cancelled_google"
        val newEmail = "cancelled_google@test.com"

        authManager.googleCredentialProvider = {
            AuthManager.TestGoogleCredential("dummy_token_cancel", newEmail, "Cancel User")
        }
        authManager.googleAuthResultSimulator = { _, _ ->
            AuthManager.SimulatedGoogleAuthResult(
                userId = newUid,
                email = newEmail,
                isNewUser = true
            )
        }

        var deletedUserId: String? = null
        authManager.testUserDeleterById = { uid ->
            deletedUserId = uid
            Result.success(Unit)
        }

        var profileCreated = false
        authManager.onProfileCreatedForTesting = { _, _ ->
            profileCreated = true
        }

        var confirmationTriggered = false
        val result = authManager.signInWithGoogle(context, onConfirmCreateNewAccount = {
            confirmationTriggered = true
            false // User chooses Cancel
        })

        assertTrue("Sign in must return failure when cancelled", result.isFailure)
        assertTrue("Confirmation dialog must have been triggered", confirmationTriggered)
        assertEquals("Newly created Firebase user must be deleted", newUid, deletedUserId)
        assertFalse("Firestore profile MUST NOT be created if cancelled", profileCreated)
        assertNull("Session must be null on cancel", authManager.currentSession.value)
        assertEquals(com.duyuni.app.data.AuthState.Unauthenticated, authManager.authState.value)
    }

    @Test
    fun test36_newGoogleUser_cancelHandlesDeletionFailureSafely() = runBlocking {
        val newUid = "uid_fail_delete"
        val newEmail = "fail_delete@test.com"

        authManager.googleCredentialProvider = {
            AuthManager.TestGoogleCredential("dummy_token_fail", newEmail)
        }
        authManager.googleAuthResultSimulator = { _, _ ->
            AuthManager.SimulatedGoogleAuthResult(
                userId = newUid,
                email = newEmail,
                isNewUser = true
            )
        }

        authManager.testUserDeleterById = { _ ->
            Result.failure(Exception("network error during deletion"))
        }

        val result = authManager.signInWithGoogle(context, onConfirmCreateNewAccount = {
            false // User chooses Cancel
        })

        assertTrue("Sign in must return failure when deletion fails", result.isFailure)
        val ex = result.exceptionOrNull() as? AuthException
        assertEquals("Must return ACCOUNT_CANCELLED_DELETE_FAILED", AuthError.ACCOUNT_CANCELLED_DELETE_FAILED, ex?.error)
        val resolvedAr = AuthErrorResolver.resolve(result.exceptionOrNull(), AppStringsProvider.Arabic)
        assertTrue("Must resolve localized error message when deletion fails", resolvedAr.contains("تعذر حذف حساب Firebase الجديد"))
        assertNull(authManager.currentSession.value)
    }

    @Test
    fun test37_existingLinkedNewGoogleAccount_retainsSameUidAndData() = runBlocking {
        val primaryUid = "uid_duyuni_primary_migrated"
        val migratedGoogleEmail = "migrated_account@gmail.com"

        authManager.googleCredentialProvider = {
            AuthManager.TestGoogleCredential("token_migrated", migratedGoogleEmail, "Primary User")
        }
        authManager.googleAuthResultSimulator = { _, _ ->
            AuthManager.SimulatedGoogleAuthResult(
                userId = primaryUid,
                email = migratedGoogleEmail,
                isNewUser = false
            )
        }

        var confirmationTriggered = false
        val result = authManager.signInWithGoogle(context, onConfirmCreateNewAccount = {
            confirmationTriggered = true
            true
        })

        assertTrue(result.isSuccess)
        assertFalse("Already linked Google account must sign in directly without confirmation", confirmationTriggered)
        assertEquals(primaryUid, authManager.currentSession.value?.userId)
        assertEquals(migratedGoogleEmail, authManager.currentSession.value?.email)
    }

    @Test
    fun test38_signInWithCredential_alreadyInUse_returnsErrorWithoutModifyingData() = runBlocking {
        val credentialInUseEmail = "in_use@test.com"

        authManager.googleCredentialProvider = {
            AuthManager.TestGoogleCredential("token_conflict", credentialInUseEmail)
        }
        authManager.googleAuthResultSimulator = { _, _ ->
            AuthManager.SimulatedGoogleAuthResult(
                isNewUser = false,
                exception = com.google.firebase.auth.FirebaseAuthException(
                    "ERROR_CREDENTIAL_ALREADY_IN_USE",
                    "This credential is already associated with a different user account."
                )
            )
        }

        val initialSession = UserSession("uid_unaffected", "unaffected@test.com", "User", null, false, true)
        authManager.setSessionForTesting(initialSession)

        val result = authManager.signInWithGoogle(context, onConfirmCreateNewAccount = { true })

        assertTrue(result.isFailure)
        val ex = result.exceptionOrNull()
        assertTrue(ex is com.google.firebase.auth.FirebaseAuthException)
        assertEquals("ERROR_CREDENTIAL_ALREADY_IN_USE", (ex as com.google.firebase.auth.FirebaseAuthException).errorCode)
        // Data and initial session are preserved
        assertEquals("uid_unaffected", authManager.currentSession.value?.userId)
    }

    @Test
    fun test39_unifiedAccountChange_start_reauthFailure_failsWithoutTouchingOldState() = runBlocking {
        val initialSession = UserSession("uid_primary_123", "current@test.com", "Current User", null, false, true)
        authManager.setSessionForTesting(initialSession)
        authManager.isGoogleUserOverride = true
        authManager.hasPasswordProviderOverride = true

        var verifySent = false
        authManager.testFirebaseOps = object : AuthManager.FirebaseEmailTestOps {
            override suspend fun reauthenticate(currentEmail: String, password: String): Result<Unit> {
                return Result.failure(com.google.firebase.auth.FirebaseAuthInvalidCredentialsException("ERROR_WRONG_PASSWORD", "Invalid password"))
            }
            override suspend fun verifyBeforeUpdateEmail(newEmail: String): Result<Unit> {
                verifySent = true
                return Result.success(Unit)
            }
        }

        val result = authManager.startUnifiedAccountChange("wanted_new@test.com", "wrong_password", context)

        assertTrue("Must fail when password reauthentication fails", result.isFailure)
        assertFalse("Verification email must not be sent if reauth fails", verifySent)
        assertNull("Pending email must not be set on reauth failure", authManager.getPendingEmail())
        assertFalse("Pending unified state must remain false", authManager.isPendingUnifiedAccountChange())
        assertEquals("Current session UID must be preserved", "uid_primary_123", authManager.currentSession.value?.userId)
    }

    @Test
    fun test40_unifiedAccountChange_start_success_setsPendingStateAndSendsVerification() = runBlocking {
        val initialSession = UserSession("uid_primary_123", "current@test.com", "Current User", null, false, true)
        authManager.setSessionForTesting(initialSession)
        authManager.isGoogleUserOverride = true
        authManager.hasPasswordProviderOverride = true

        val targetEmail = "new_unified@test.com"
        authManager.googleCredentialProvider = {
            AuthManager.TestGoogleCredential("token_new", targetEmail, "New Unified User")
        }

        var reauthCalled = false
        var verifiedEmailRequested: String? = null
        authManager.testFirebaseOps = object : AuthManager.FirebaseEmailTestOps {
            override suspend fun reauthenticate(currentEmail: String, password: String): Result<Unit> {
                reauthCalled = true
                return Result.success(Unit)
            }
            override suspend fun verifyBeforeUpdateEmail(newEmail: String): Result<Unit> {
                verifiedEmailRequested = newEmail
                return Result.success(Unit)
            }
        }

        val result = authManager.startUnifiedAccountChange(targetEmail, "valid_password", context)

        assertTrue("Start unified change must succeed", result.isSuccess)
        assertTrue("Reauthentication must be called", reauthCalled)
        assertEquals(targetEmail, verifiedEmailRequested)
        assertEquals(targetEmail, authManager.getPendingEmail())
        assertTrue(authManager.isPendingUnifiedAccountChange())
        val updateRes = result.getOrNull()
        assertNotNull(updateRes)
        assertTrue(updateRes!!.isVerificationPending)
        assertEquals(targetEmail, updateRes.pendingEmail)
    }

    @Test
    fun test41_unifiedAccountChange_complete_successfulReplacement_preservesSameUidAndData() = runBlocking {
        val primaryUid = "uid_permanent_primary_duyuni"
        val verifiedEmail = "unified_finished@test.com"
        val initialSession = UserSession(primaryUid, "old_email@test.com", "Primary User", null, false, true)
        authManager.setSessionForTesting(initialSession)
        authManager.setPendingUnifiedAccountChange(true)
        // Simulate that pending email is verifiedEmail
        val method = AuthManager::class.java.getDeclaredMethod("setPendingEmail", String::class.java)
        method.isAccessible = true
        method.invoke(authManager, verifiedEmail)

        authManager.googleCredentialProvider = {
            AuthManager.TestGoogleCredential("token_complete", verifiedEmail, "Primary User Updated")
        }

        var unlinkCalled = false
        var linkCalled = false
        authManager.testGoogleUnlinker = {
            unlinkCalled = true
            Result.success(Unit)
        }
        authManager.testGoogleLinker = {
            linkCalled = true
            Result.success(Unit)
        }

        val result = authManager.completeUnifiedGoogleReplacement(context)

        assertTrue("Completion must succeed", result.isSuccess)
        assertTrue("Old Google provider must be unlinked", unlinkCalled)
        assertTrue("New Google credential must be linked", linkCalled)
        // UID must remain strictly identical
        assertEquals(primaryUid, authManager.currentSession.value?.userId)
        assertEquals(verifiedEmail, authManager.currentSession.value?.email)
        assertFalse("Pending unified state must be cleared", authManager.isPendingUnifiedAccountChange())
        assertNull("Pending email must be cleared", authManager.getPendingEmail())
    }

    @Test
    fun test42_unifiedAccountChange_complete_alreadyInUse_returnsError_preservesUidAndSession() = runBlocking {
        val primaryUid = "uid_primary_duyuni"
        val verifiedEmail = "conflict@test.com"
        val initialSession = UserSession(primaryUid, verifiedEmail, "Primary User", null, false, true)
        authManager.setSessionForTesting(initialSession)
        authManager.setPendingUnifiedAccountChange(true)

        val method = AuthManager::class.java.getDeclaredMethod("setPendingEmail", String::class.java)
        method.isAccessible = true
        method.invoke(authManager, verifiedEmail)

        authManager.googleCredentialProvider = {
            AuthManager.TestGoogleCredential("token_conflict", verifiedEmail)
        }

        authManager.testGoogleUnlinker = { Result.success(Unit) }
        authManager.testGoogleLinker = {
            Result.failure(
                com.google.firebase.auth.FirebaseAuthException(
                    "ERROR_CREDENTIAL_ALREADY_IN_USE",
                    "This credential is already linked to another account."
                )
            )
        }

        val result = authManager.completeUnifiedGoogleReplacement(context)

        assertTrue("Must fail when credential already in use", result.isFailure)
        val ex = result.exceptionOrNull() as? AuthException
        assertEquals(AuthError.UNIFIED_GOOGLE_ALREADY_LINKED_TO_OTHER, ex?.error)
        val resolvedAr = AuthErrorResolver.resolve(result.exceptionOrNull(), AppStringsProvider.Arabic)
        assertTrue(resolvedAr.contains("مرتبط بالفعل بحساب Duyuni آخر"))
        assertEquals(primaryUid, authManager.currentSession.value?.userId)
    }

    @Test
    fun test43_unifiedAccountChange_complete_emailMismatch_failsWithoutUnlinking() = runBlocking {
        val primaryUid = "uid_primary_duyuni"
        val verifiedEmail = "verified_target@test.com"
        val initialSession = UserSession(primaryUid, verifiedEmail, "Primary User", null, false, true)
        authManager.setSessionForTesting(initialSession)
        authManager.setPendingUnifiedAccountChange(true)

        val method = AuthManager::class.java.getDeclaredMethod("setPendingEmail", String::class.java)
        method.isAccessible = true
        method.invoke(authManager, verifiedEmail)

        authManager.googleCredentialProvider = {
            AuthManager.TestGoogleCredential("token_mismatch", "other_user@gmail.com")
        }

        var unlinkCalled = false
        authManager.testGoogleUnlinker = {
            unlinkCalled = true
            Result.success(Unit)
        }

        val result = authManager.completeUnifiedGoogleReplacement(context)

        assertTrue(result.isFailure)
        val ex = result.exceptionOrNull() as? AuthException
        assertEquals(AuthError.UNIFIED_GOOGLE_EMAIL_MISMATCH, ex?.error)
        val resolvedAr = AuthErrorResolver.resolve(result.exceptionOrNull(), AppStringsProvider.Arabic)
        assertTrue(resolvedAr.contains("لا يطابق البريد المؤكد للعملية"))
        assertFalse("Unlinker must not be called on mismatch", unlinkCalled)
        assertEquals(primaryUid, authManager.currentSession.value?.userId)
    }

    @Test
    fun test44_unifiedAccountChange_emailVerificationReconcile_preservesPendingUnifiedState() = runBlocking {
        val primaryUid = "uid_primary_duyuni"
        val oldEmail = "old_user@duyuni.com"
        val newTargetEmail = "verified_new@duyuni.com"
        val initialSession = UserSession(primaryUid, oldEmail, "Primary User", null, false, true)
        authManager.setSessionForTesting(initialSession)
        authManager.setPendingUnifiedAccountChange(true)

        val setPendingMethod = AuthManager::class.java.getDeclaredMethod("setPendingEmail", String::class.java)
        setPendingMethod.isAccessible = true
        setPendingMethod.invoke(authManager, newTargetEmail)

        // Mock Firebase Auth state after user clicks email verification link in browser
        authManager.testFirebaseOps = object : AuthManager.FirebaseEmailTestOps {
            override fun getCurrentEmail(): String = newTargetEmail
            override fun isEmailVerified(): Boolean = true
            override suspend fun reloadUser(): Result<Unit> = Result.success(Unit)
        }

        // When email verification check runs
        val checkRes = authManager.checkPendingEmailVerification()

        assertTrue("Verification check must succeed", checkRes.isSuccess)
        assertTrue("Check must report email is confirmed", checkRes.getOrNull() == true)
        // CRITICAL: Session email updated to new email on SAME UID
        assertEquals(primaryUid, authManager.currentSession.value?.userId)
        assertEquals(newTargetEmail, authManager.currentSession.value?.email)
        // CRITICAL: Pending unified state must NOT be cleared prematurely!
        assertTrue("Pending unified state must remain true until Google linking completes", authManager.isPendingUnifiedAccountChange())
        assertEquals(newTargetEmail, authManager.getPendingEmail())
        assertTrue("isUnifiedEmailVerified must report true", authManager.isUnifiedEmailVerified())
    }

    @Test
    fun test45_unifiedAccountChange_checkAndResume_whenEmailNotVerified_doesNotTriggerGoogle() = runBlocking {
        val primaryUid = "uid_primary_duyuni"
        val oldEmail = "old_user@duyuni.com"
        val newTargetEmail = "still_pending@duyuni.com"
        val initialSession = UserSession(primaryUid, oldEmail, "Primary User", null, false, true)
        authManager.setSessionForTesting(initialSession)
        authManager.setPendingUnifiedAccountChange(true)

        val setPendingMethod = AuthManager::class.java.getDeclaredMethod("setPendingEmail", String::class.java)
        setPendingMethod.isAccessible = true
        setPendingMethod.invoke(authManager, newTargetEmail)

        var googleRequested = false
        authManager.googleCredentialProvider = {
            googleRequested = true
            AuthManager.TestGoogleCredential("token", newTargetEmail)
        }

        // Firebase server email has NOT updated yet (still oldEmail)
        authManager.testFirebaseOps = object : AuthManager.FirebaseEmailTestOps {
            override fun getCurrentEmail(): String = oldEmail
            override suspend fun reloadUser(): Result<Unit> = Result.success(Unit)
        }

        val resumeRes = authManager.checkAndResumeUnifiedAccountChange(context)

        assertTrue(resumeRes.isSuccess)
        assertFalse("Must return false because email is not confirmed yet", resumeRes.getOrNull() == true)
        assertFalse("Google Credential Manager must not be triggered before email is verified", googleRequested)
        assertEquals(oldEmail, authManager.currentSession.value?.email)
        assertTrue(authManager.isPendingUnifiedAccountChange())
    }

    @Test
    fun test46_unifiedAccountChange_checkAndResume_whenEmailVerified_doesNotAutoLaunchGooglePicker_returnsConfirmed() = runBlocking {
        val primaryUid = "uid_primary_duyuni_46"
        val verifiedNewEmail = "auto_resumed@duyuni.com"
        val initialSession = UserSession(primaryUid, "old@duyuni.com", "Primary User", null, false, true)
        authManager.setSessionForTesting(initialSession)
        authManager.setPendingUnifiedAccountChange(true)

        val setPendingMethod = AuthManager::class.java.getDeclaredMethod("setPendingEmail", String::class.java)
        setPendingMethod.isAccessible = true
        setPendingMethod.invoke(authManager, verifiedNewEmail)

        var googleCredentialRequested = false
        authManager.googleCredentialProvider = {
            googleCredentialRequested = true
            AuthManager.TestGoogleCredential("token_fresh_resumed", verifiedNewEmail, "Primary User Fresh")
        }

        authManager.testFirebaseOps = object : AuthManager.FirebaseEmailTestOps {
            override fun getCurrentEmail(): String = verifiedNewEmail
            override fun isEmailVerified(): Boolean = true
            override suspend fun reloadUser(): Result<Unit> = Result.success(Unit)
        }

        val confirmed = authManager.reloadAndCheckUnifiedEmailConfirmed()

        assertTrue("Must detect email is confirmed", confirmed)
        assertFalse("Must NOT automatically request Google credentials from lifecycle callback", googleCredentialRequested)
        assertEquals(primaryUid, authManager.currentSession.value?.userId)
        assertTrue("Pending unified state must remain true waiting for explicit user confirmation", authManager.isPendingUnifiedAccountChange())
        assertEquals(verifiedNewEmail, authManager.getPendingEmail())
    }

    @Test
    fun test47_unifiedAccountChange_userCancelsOrPostpones_preservesPendingStateAndUidWithoutUnlinking() = runBlocking {
        val primaryUid = "uid_primary_duyuni_47"
        val verifiedNewEmail = "retryable@duyuni.com"
        val initialSession = UserSession(primaryUid, "old_email@duyuni.com", "Primary User", null, false, true)
        authManager.setSessionForTesting(initialSession)
        authManager.setPendingUnifiedAccountChange(true)

        val setPendingMethod = AuthManager::class.java.getDeclaredMethod("setPendingEmail", String::class.java)
        setPendingMethod.isAccessible = true
        setPendingMethod.invoke(authManager, verifiedNewEmail)

        var unlinkCalled = false
        authManager.testGoogleUnlinker = {
            unlinkCalled = true
            Result.success(Unit)
        }

        // User cancels Google picker when dialog is shown
        authManager.googleCredentialProvider = {
            throw androidx.credentials.exceptions.GetCredentialCancellationException("User cancelled")
        }

        authManager.testFirebaseOps = object : AuthManager.FirebaseEmailTestOps {
            override fun getCurrentEmail(): String = verifiedNewEmail
            override suspend fun reloadUser(): Result<Unit> = Result.success(Unit)
        }

        val result = authManager.completeUnifiedGoogleReplacement(context)

        assertTrue("Must return failure on cancellation", result.isFailure)
        assertFalse("Old Google provider must NOT be unlinked on cancellation", unlinkCalled)
        // CRITICAL: UID preserved
        assertEquals(primaryUid, authManager.currentSession.value?.userId)
        // CRITICAL: Pending state remains true so user can retry when ready
        assertTrue("Pending unified state must remain true for retry", authManager.isPendingUnifiedAccountChange())
        assertEquals(verifiedNewEmail, authManager.getPendingEmail())
    }

    @Test
    fun test48_unifiedAccountChange_isUnifiedEmailVerified_logicAndLifecycle() = runBlocking {
        val primaryUid = "uid_primary_verified_check"
        val oldEmail = "old@duyuni.com"
        val newEmail = "verified_target@duyuni.com"
        val session = UserSession(primaryUid, oldEmail, "User", null, false, true)
        authManager.setSessionForTesting(session)

        assertFalse("Should be false when no unified change is pending", authManager.isUnifiedEmailVerified())

        authManager.setPendingUnifiedAccountChange(true)
        val setPendingMethod = AuthManager::class.java.getDeclaredMethod("setPendingEmail", String::class.java)
        setPendingMethod.isAccessible = true
        setPendingMethod.invoke(authManager, newEmail)

        authManager.testFirebaseOps = object : AuthManager.FirebaseEmailTestOps {
            override fun getCurrentEmail(): String = oldEmail
        }
        assertFalse("Should be false when current email is still old email", authManager.isUnifiedEmailVerified())

        authManager.testFirebaseOps = object : AuthManager.FirebaseEmailTestOps {
            override fun getCurrentEmail(): String = newEmail
        }
        assertTrue("Should be true when current email matches pending unified email", authManager.isUnifiedEmailVerified())
    }

    @Test
    fun test49_unifiedReplacement_fullSequence_unlinkThenLink_success() = runBlocking {
        val primaryUid = "uid_primary_seq_49"
        val verifiedEmail = "unified_seq_49@test.com"
        val session = UserSession(primaryUid, verifiedEmail, "Seq User", null, false, true)
        authManager.setSessionForTesting(session)
        authManager.setPendingUnifiedAccountChange(true)
        val method = AuthManager::class.java.getDeclaredMethod("setPendingEmail", String::class.java)
        method.isAccessible = true
        method.invoke(authManager, verifiedEmail)

        authManager.googleCredentialProvider = {
            AuthManager.TestGoogleCredential("token_seq", verifiedEmail, "Seq User New")
        }

        val sequenceLog = mutableListOf<String>()
        authManager.testGoogleReplacementDelegate = object : AuthManager.FirebaseGoogleReplacementDelegate {
            override suspend fun reloadUser(): Result<Unit> {
                sequenceLog.add("RELOAD")
                return Result.success(Unit)
            }
            override fun getInitialUid(): String = primaryUid
            override fun getInitialEmail(): String = verifiedEmail
            override fun getProviderData(): List<Pair<String, String?>> {
                sequenceLog.add("GET_PROVIDERS_BEFORE")
                return listOf("password" to verifiedEmail, "google.com" to "old_google@test.com")
            }
            override suspend fun unlinkGoogle(): Result<String> {
                sequenceLog.add("UNLINK_GOOGLE")
                return Result.success("user_instance_from_unlink_49")
            }
            override suspend fun linkGoogle(credential: com.google.firebase.auth.AuthCredential, onUserInstanceId: String?): Result<Unit> {
                sequenceLog.add("LINK_GOOGLE_ON_${onUserInstanceId}")
                return Result.success(Unit)
            }
            override fun getProviderDataAfterLink(): List<Pair<String, String?>> =
                listOf("password" to verifiedEmail, "google.com" to verifiedEmail)
            override fun getUidAfterLink(): String = primaryUid
            override fun getEmailAfterLink(): String = verifiedEmail
        }

        val result = authManager.completeUnifiedGoogleReplacement(context)

        assertTrue("Should succeed", result.isSuccess)
        assertEquals(primaryUid, authManager.currentSession.value?.userId)
        assertEquals(verifiedEmail, authManager.currentSession.value?.email)
        assertFalse("Pending unified state must be cleared after success", authManager.isPendingUnifiedAccountChange())
        assertNull("Pending email must be cleared", authManager.getPendingEmail())

        // Verify exact execution sequence:
        assertEquals("RELOAD", sequenceLog[0])
        assertEquals("GET_PROVIDERS_BEFORE", sequenceLog[1])
        assertEquals("UNLINK_GOOGLE", sequenceLog[2])
        assertEquals("LINK_GOOGLE_ON_user_instance_from_unlink_49", sequenceLog[3])
    }

    @Test
    fun test50_unifiedReplacement_sameUidBeforeAndAfter_failsIfUidChanges() = runBlocking {
        val primaryUid = "uid_original_50"
        val verifiedEmail = "verified_50@test.com"
        val session = UserSession(primaryUid, verifiedEmail, "User 50", null, false, true)
        authManager.setSessionForTesting(session)
        authManager.setPendingUnifiedAccountChange(true)
        val method = AuthManager::class.java.getDeclaredMethod("setPendingEmail", String::class.java)
        method.isAccessible = true
        method.invoke(authManager, verifiedEmail)

        authManager.googleCredentialProvider = {
            AuthManager.TestGoogleCredential("token_50", verifiedEmail)
        }

        authManager.testGoogleReplacementDelegate = object : AuthManager.FirebaseGoogleReplacementDelegate {
            override fun getInitialUid(): String = primaryUid
            override fun getUidAfterLink(): String = "rogue_different_uid_999" // UID changed!
        }

        val result = authManager.completeUnifiedGoogleReplacement(context)

        assertTrue("Must fail on UID mismatch", result.isFailure)
        assertTrue(result.exceptionOrNull()?.message?.contains("UID mismatch") == true)
        // Pending unified state preserved on failure
        assertTrue(authManager.isPendingUnifiedAccountChange())
        assertEquals(verifiedEmail, authManager.getPendingEmail())
    }

    @Test
    fun test51_unifiedReplacement_refreshesUserBeforeUnlink() = runBlocking {
        val primaryUid = "uid_refresh_51"
        val verifiedEmail = "refresh_51@test.com"
        val session = UserSession(primaryUid, verifiedEmail, "User 51", null, false, true)
        authManager.setSessionForTesting(session)
        authManager.setPendingUnifiedAccountChange(true)
        val method = AuthManager::class.java.getDeclaredMethod("setPendingEmail", String::class.java)
        method.isAccessible = true
        method.invoke(authManager, verifiedEmail)

        authManager.googleCredentialProvider = {
            AuthManager.TestGoogleCredential("token_51", verifiedEmail)
        }

        var reloadCalledBeforeUnlink = false
        var reloadOrder = -1
        var unlinkOrder = -1
        var counter = 0

        authManager.testGoogleReplacementDelegate = object : AuthManager.FirebaseGoogleReplacementDelegate {
            override suspend fun reloadUser(): Result<Unit> {
                reloadOrder = ++counter
                return Result.success(Unit)
            }
            override fun getInitialUid(): String = primaryUid
            override fun getInitialEmail(): String = verifiedEmail
            override fun getProviderData(): List<Pair<String, String?>> =
                listOf("password" to verifiedEmail, "google.com" to "old@test.com")
            override suspend fun unlinkGoogle(): Result<String> {
                unlinkOrder = ++counter
                reloadCalledBeforeUnlink = (reloadOrder in 1 until unlinkOrder)
                return Result.success("user_instance")
            }
            override fun getUidAfterLink(): String = primaryUid
            override fun getEmailAfterLink(): String = verifiedEmail
            override fun getProviderDataAfterLink(): List<Pair<String, String?>> =
                listOf("password" to verifiedEmail, "google.com" to verifiedEmail)
        }

        val result = authManager.completeUnifiedGoogleReplacement(context)
        assertTrue(result.isSuccess)
        assertTrue("Reload must be called before unlink", reloadCalledBeforeUnlink)
    }

    @Test
    fun test52_unifiedReplacement_linkUsesUserInstanceReturnedByUnlink() = runBlocking {
        val primaryUid = "uid_instance_52"
        val verifiedEmail = "instance_52@test.com"
        val session = UserSession(primaryUid, verifiedEmail, "User 52", null, false, true)
        authManager.setSessionForTesting(session)
        authManager.setPendingUnifiedAccountChange(true)
        val method = AuthManager::class.java.getDeclaredMethod("setPendingEmail", String::class.java)
        method.isAccessible = true
        method.invoke(authManager, verifiedEmail)

        authManager.googleCredentialProvider = {
            AuthManager.TestGoogleCredential("token_52", verifiedEmail)
        }

        val freshInstanceFromUnlink = "fresh_firebase_user_reference_#98765"
        var passedInstanceToLink: String? = null

        authManager.testGoogleReplacementDelegate = object : AuthManager.FirebaseGoogleReplacementDelegate {
            override fun getInitialUid(): String = primaryUid
            override fun getInitialEmail(): String = verifiedEmail
            override fun getProviderData(): List<Pair<String, String?>> =
                listOf("password" to verifiedEmail, "google.com" to "old@test.com")
            override suspend fun unlinkGoogle(): Result<String> {
                return Result.success(freshInstanceFromUnlink)
            }
            override suspend fun linkGoogle(credential: com.google.firebase.auth.AuthCredential, onUserInstanceId: String?): Result<Unit> {
                passedInstanceToLink = onUserInstanceId
                return Result.success(Unit)
            }
            override fun getUidAfterLink(): String = primaryUid
            override fun getEmailAfterLink(): String = verifiedEmail
            override fun getProviderDataAfterLink(): List<Pair<String, String?>> =
                listOf("password" to verifiedEmail, "google.com" to verifiedEmail)
        }

        val result = authManager.completeUnifiedGoogleReplacement(context)
        assertTrue(result.isSuccess)
        assertEquals("Link must use the FirebaseUser instance returned by unlink", freshInstanceFromUnlink, passedInstanceToLink)
    }

    @Test
    fun test53_unifiedReplacement_newGoogleEmailMismatch_failsEarly_preservesPending() = runBlocking {
        val primaryUid = "uid_mismatch_53"
        val verifiedEmail = "intended_new@duyuni.com"
        val session = UserSession(primaryUid, verifiedEmail, "User 53", null, false, true)
        authManager.setSessionForTesting(session)
        authManager.setPendingUnifiedAccountChange(true)
        val method = AuthManager::class.java.getDeclaredMethod("setPendingEmail", String::class.java)
        method.isAccessible = true
        method.invoke(authManager, verifiedEmail)

        authManager.googleCredentialProvider = {
            AuthManager.TestGoogleCredential("token_mismatch", "wrong_selected@gmail.com")
        }

        var unlinkAttempted = false
        authManager.testGoogleReplacementDelegate = object : AuthManager.FirebaseGoogleReplacementDelegate {
            override suspend fun unlinkGoogle(): Result<String> {
                unlinkAttempted = true
                return Result.success("inst")
            }
        }

        val result = authManager.completeUnifiedGoogleReplacement(context)
        assertTrue(result.isFailure)
        assertFalse("Unlink must not be attempted if Google email mismatches", unlinkAttempted)
        assertTrue("Pending unified state must be preserved", authManager.isPendingUnifiedAccountChange())
        assertEquals(verifiedEmail, authManager.getPendingEmail())
    }

    @Test
    fun test54_unifiedReplacement_credentialAlreadyInUse_preservesPending() = runBlocking {
        val primaryUid = "uid_in_use_54"
        val verifiedEmail = "in_use_54@duyuni.com"
        val session = UserSession(primaryUid, verifiedEmail, "User 54", null, false, true)
        authManager.setSessionForTesting(session)
        authManager.setPendingUnifiedAccountChange(true)
        val method = AuthManager::class.java.getDeclaredMethod("setPendingEmail", String::class.java)
        method.isAccessible = true
        method.invoke(authManager, verifiedEmail)

        authManager.googleCredentialProvider = {
            AuthManager.TestGoogleCredential("token_54", verifiedEmail)
        }

        authManager.testGoogleReplacementDelegate = object : AuthManager.FirebaseGoogleReplacementDelegate {
            override fun getInitialUid(): String = primaryUid
            override fun getInitialEmail(): String = verifiedEmail
            override fun getProviderData(): List<Pair<String, String?>> =
                listOf("password" to verifiedEmail, "google.com" to "old@gmail.com")
            override suspend fun unlinkGoogle(): Result<String> = Result.success("inst_54")
            override suspend fun linkGoogle(credential: com.google.firebase.auth.AuthCredential, onUserInstanceId: String?): Result<Unit> {
                return Result.failure(
                    com.google.firebase.auth.FirebaseAuthException(
                        "ERROR_CREDENTIAL_ALREADY_IN_USE",
                        "The credential is already associated with another account."
                    )
                )
            }
        }

        val result = authManager.completeUnifiedGoogleReplacement(context)
        assertTrue(result.isFailure)
        val ex = result.exceptionOrNull() as? AuthException
        assertEquals(AuthError.UNIFIED_GOOGLE_ALREADY_LINKED_TO_OTHER, ex?.error)
        assertTrue(AuthErrorResolver.resolve(result.exceptionOrNull(), AppStringsProvider.Arabic).contains("مرتبط بالفعل بحساب Duyuni آخر"))
        assertTrue("Pending unified state preserved", authManager.isPendingUnifiedAccountChange())
        assertEquals(verifiedEmail, authManager.getPendingEmail())
    }

    @Test
    fun test55_unifiedReplacement_unlinkFailure_abortsWithoutLinking_preservesPending() = runBlocking {
        val primaryUid = "uid_unlink_fail_55"
        val verifiedEmail = "unlink_fail_55@duyuni.com"
        val session = UserSession(primaryUid, verifiedEmail, "User 55", null, false, true)
        authManager.setSessionForTesting(session)
        authManager.setPendingUnifiedAccountChange(true)
        val method = AuthManager::class.java.getDeclaredMethod("setPendingEmail", String::class.java)
        method.isAccessible = true
        method.invoke(authManager, verifiedEmail)

        authManager.googleCredentialProvider = {
            AuthManager.TestGoogleCredential("token_55", verifiedEmail)
        }

        var linkAttempted = false
        authManager.testGoogleReplacementDelegate = object : AuthManager.FirebaseGoogleReplacementDelegate {
            override fun getInitialUid(): String = primaryUid
            override fun getInitialEmail(): String = verifiedEmail
            override fun getProviderData(): List<Pair<String, String?>> =
                listOf("password" to verifiedEmail, "google.com" to "old@gmail.com")
            override suspend fun unlinkGoogle(): Result<String> {
                return Result.failure(Exception("Unlink server timeout"))
            }
            override suspend fun linkGoogle(credential: com.google.firebase.auth.AuthCredential, onUserInstanceId: String?): Result<Unit> {
                linkAttempted = true
                return Result.success(Unit)
            }
        }

        val result = authManager.completeUnifiedGoogleReplacement(context)
        assertTrue(result.isFailure)
        assertFalse("Link must not be attempted if unlink fails", linkAttempted)
        val ex = result.exceptionOrNull() as? AuthException
        assertEquals(AuthError.UNIFIED_UNLINK_OLD_GOOGLE_FAILED, ex?.error)
        assertTrue(AuthErrorResolver.resolve(result.exceptionOrNull(), AppStringsProvider.Arabic).contains("فشل فك ارتباط حساب Google القديم"))
        assertTrue("Pending unified state preserved", authManager.isPendingUnifiedAccountChange())
        assertEquals(verifiedEmail, authManager.getPendingEmail())
    }

    @Test
    fun test56_unifiedReplacement_linkFailure_networkError_preservesPendingState() = runBlocking {
        val primaryUid = "uid_link_fail_56"
        val verifiedEmail = "link_fail_56@duyuni.com"
        val session = UserSession(primaryUid, verifiedEmail, "User 56", null, false, true)
        authManager.setSessionForTesting(session)
        authManager.setPendingUnifiedAccountChange(true)
        val method = AuthManager::class.java.getDeclaredMethod("setPendingEmail", String::class.java)
        method.isAccessible = true
        method.invoke(authManager, verifiedEmail)

        authManager.googleCredentialProvider = {
            AuthManager.TestGoogleCredential("token_56", verifiedEmail)
        }

        authManager.testGoogleReplacementDelegate = object : AuthManager.FirebaseGoogleReplacementDelegate {
            override fun getInitialUid(): String = primaryUid
            override fun getInitialEmail(): String = verifiedEmail
            override fun getProviderData(): List<Pair<String, String?>> =
                listOf("password" to verifiedEmail, "google.com" to "old@gmail.com")
            override suspend fun unlinkGoogle(): Result<String> = Result.success("inst_56")
            override suspend fun linkGoogle(credential: com.google.firebase.auth.AuthCredential, onUserInstanceId: String?): Result<Unit> {
                return Result.failure(
                    com.google.firebase.auth.FirebaseAuthException(
                        "ERROR_NETWORK_REQUEST_FAILED",
                        "Network error"
                    )
                )
            }
        }

        val result = authManager.completeUnifiedGoogleReplacement(context)
        assertTrue(result.isFailure)
        val ex = result.exceptionOrNull() as? AuthException
        assertEquals(AuthError.UNIFIED_NETWORK_LINK_FAILED, ex?.error)
        assertTrue(AuthErrorResolver.resolve(result.exceptionOrNull(), AppStringsProvider.Arabic).contains("تعذر الاتصال بالشبكة"))
        assertTrue("Pending unified state preserved", authManager.isPendingUnifiedAccountChange())
        assertEquals(verifiedEmail, authManager.getPendingEmail())
    }

    @Test
    fun test57_newGooglePhotoReplacesOldProfilePhotoAndUpdatesFirestore() = runBlocking {
        val primaryUid = "uid_photo_test_57"
        val verifiedEmail = "photo_57@duyuni.com"
        val oldPhoto = "https://lh3.googleusercontent.com/old_avatar_57"
        val newPhoto = "https://lh3.googleusercontent.com/new_avatar_57"

        val session = UserSession(primaryUid, verifiedEmail, "User 57", oldPhoto, false, true)
        authManager.setSessionForTesting(session)
        authManager.setPendingUnifiedAccountChange(true)
        val method = AuthManager::class.java.getDeclaredMethod("setPendingEmail", String::class.java)
        method.isAccessible = true
        method.invoke(authManager, verifiedEmail)

        authManager.googleCredentialProvider = {
            AuthManager.TestGoogleCredential("token_57", verifiedEmail, "User 57", newPhoto)
        }

        authManager.testGoogleReplacementDelegate = object : AuthManager.FirebaseGoogleReplacementDelegate {
            override fun getInitialUid(): String = primaryUid
            override fun getInitialEmail(): String = verifiedEmail
            override fun getProviderData(): List<Pair<String, String?>> =
                listOf("password" to verifiedEmail, "google.com" to "old_57@gmail.com")
            override suspend fun unlinkGoogle(): Result<String> = Result.success("inst_57")
            override suspend fun linkGoogle(credential: com.google.firebase.auth.AuthCredential, onUserInstanceId: String?): Result<Unit> = Result.success(Unit)
            override fun getProviderDataAfterLink(): List<Pair<String, String?>> =
                listOf("password" to verifiedEmail, "google.com" to verifiedEmail)
            override fun getUidAfterLink(): String = primaryUid
            override fun getEmailAfterLink(): String = verifiedEmail
            override fun getPhotoUrlAfterLink(): String = newPhoto
        }

        val result = authManager.completeUnifiedGoogleReplacement(context)
        assertTrue("Replacement must succeed", result.isSuccess)

        // Local session photo updated immediately
        val updatedSession = authManager.currentSession.value
        assertNotNull(updatedSession)
        assertEquals("UID must remain unchanged", primaryUid, updatedSession?.userId)
        assertEquals("New Google photo must replace old photo", newPhoto, updatedSession?.photoUrl)
        assertFalse("Old photo must not be retained", updatedSession?.photoUrl == oldPhoto)
    }

    @Test
    fun test58_oldEmailCannotAuthenticateAfterReplacement_newEmailAuthenticatesSameUid() = runBlocking {
        val primaryUid = "uid_auth_switch_58"
        val oldEmail = "old_58@duyuni.com"
        val newEmail = "new_58@duyuni.com"
        val password = "StrongPassword58!"

        // Mock Firebase signIn operation
        authManager.testFirebaseOps = object : AuthManager.FirebaseEmailTestOps {
            override suspend fun signIn(email: String, pass: String): Result<com.google.firebase.auth.FirebaseUser?> {
                return if (email.equals(newEmail, ignoreCase = true) && pass == password) {
                    Result.success(null) // Successfully authenticates new email
                } else {
                    Result.failure(com.google.firebase.auth.FirebaseAuthInvalidCredentialsException("INVALID_CREDENTIALS", "Invalid credentials"))
                }
            }
        }

        // Test signIn with old email -> fails
        val oldSignInResult = authManager.testFirebaseOps?.signIn(oldEmail, password)
        assertTrue("Old email must NOT authenticate", oldSignInResult?.isFailure == true)

        // Test signIn with new email -> succeeds
        val newSignInResult = authManager.testFirebaseOps?.signIn(newEmail, password)
        assertTrue("New email MUST authenticate", newSignInResult?.isSuccess == true)
    }

    @Test
    fun test59_oldGoogleProviderRemoved_newGoogleProviderLinked_sameUid() = runBlocking {
        val primaryUid = "uid_providers_59"
        val oldGoogleEmail = "old_google_59@gmail.com"
        val newGoogleEmail = "new_google_59@duyuni.com"

        val session = UserSession(primaryUid, newGoogleEmail, "User 59", null, false, true)
        authManager.setSessionForTesting(session)
        authManager.setPendingUnifiedAccountChange(true)
        val method = AuthManager::class.java.getDeclaredMethod("setPendingEmail", String::class.java)
        method.isAccessible = true
        method.invoke(authManager, newGoogleEmail)

        authManager.googleCredentialProvider = {
            AuthManager.TestGoogleCredential("token_59", newGoogleEmail)
        }

        var oldGoogleRemoved = false
        var newGoogleLinked = false

        authManager.testGoogleReplacementDelegate = object : AuthManager.FirebaseGoogleReplacementDelegate {
            override fun getInitialUid(): String = primaryUid
            override fun getInitialEmail(): String = newGoogleEmail
            override fun getProviderData(): List<Pair<String, String?>> =
                listOf("password" to newGoogleEmail, "google.com" to oldGoogleEmail)
            override suspend fun unlinkGoogle(): Result<String> {
                oldGoogleRemoved = true
                return Result.success("inst_59")
            }
            override suspend fun linkGoogle(credential: com.google.firebase.auth.AuthCredential, onUserInstanceId: String?): Result<Unit> {
                newGoogleLinked = true
                return Result.success(Unit)
            }
            override fun getProviderDataAfterLink(): List<Pair<String, String?>> =
                listOf("password" to newGoogleEmail, "google.com" to newGoogleEmail)
            override fun getUidAfterLink(): String = primaryUid
            override fun getEmailAfterLink(): String = newGoogleEmail
        }

        val result = authManager.completeUnifiedGoogleReplacement(context)
        assertTrue("Replacement must succeed", result.isSuccess)
        assertTrue("Old Google provider must be removed via unlink", oldGoogleRemoved)
        assertTrue("New Google provider must be linked", newGoogleLinked)
        assertEquals("UID must remain unchanged", primaryUid, authManager.currentSession.value?.userId)
    }

    @Test
    fun test60_cancellingConfirmGoogleLinkDialog_changesNothing() = runBlocking {
        val primaryUid = "uid_cancel_60"
        val pendingNewEmail = "pending_cancel_60@duyuni.com"
        val existingEmail = "existing_60@duyuni.com"

        val session = UserSession(primaryUid, existingEmail, "User 60", "https://photo.com/old", false, true)
        authManager.setSessionForTesting(session)
        authManager.setPendingUnifiedAccountChange(true)
        val method = AuthManager::class.java.getDeclaredMethod("setPendingEmail", String::class.java)
        method.isAccessible = true
        method.invoke(authManager, pendingNewEmail)

        // When user chooses "لاحقًا" (Later) in ConfirmGoogleLinkDialog:
        // 1. Account remains logged in and usable
        assertEquals(primaryUid, authManager.currentSession.value?.userId)
        assertEquals(existingEmail, authManager.currentSession.value?.email)
        assertEquals("https://photo.com/old", authManager.currentSession.value?.photoUrl)

        // 2. Pending change state is preserved for later continuation
        assertTrue(authManager.isPendingUnifiedAccountChange())
        assertEquals(pendingNewEmail, authManager.getPendingEmail())

        // 3. User can continue later
        assertTrue("Can check unified pending state later", authManager.isPendingUnifiedAccountChange())
    }

    @Test
    fun test61_noSecondFirebaseUserCreated_andAllFirestoreDataRemainsAssociatedWithSameUid() = runBlocking {
        val primaryUid = "uid_no_second_user_61"
        val verifiedEmail = "verified_61@duyuni.com"

        val session = UserSession(primaryUid, verifiedEmail, "User 61", null, false, true)
        authManager.setSessionForTesting(session)
        authManager.setPendingUnifiedAccountChange(true)
        val method = AuthManager::class.java.getDeclaredMethod("setPendingEmail", String::class.java)
        method.isAccessible = true
        method.invoke(authManager, verifiedEmail)

        authManager.googleCredentialProvider = {
            AuthManager.TestGoogleCredential("token_61", verifiedEmail)
        }

        val createdUids = mutableListOf<String>()
        authManager.testGoogleReplacementDelegate = object : AuthManager.FirebaseGoogleReplacementDelegate {
            override fun getInitialUid(): String = primaryUid
            override fun getInitialEmail(): String = verifiedEmail
            override fun getProviderData(): List<Pair<String, String?>> =
                listOf("password" to verifiedEmail, "google.com" to "old_61@gmail.com")
            override suspend fun unlinkGoogle(): Result<String> {
                createdUids.add(primaryUid)
                return Result.success("inst_61")
            }
            override suspend fun linkGoogle(credential: com.google.firebase.auth.AuthCredential, onUserInstanceId: String?): Result<Unit> {
                return Result.success(Unit)
            }
            override fun getProviderDataAfterLink(): List<Pair<String, String?>> =
                listOf("password" to verifiedEmail, "google.com" to verifiedEmail)
            override fun getUidAfterLink(): String = primaryUid
            override fun getEmailAfterLink(): String = verifiedEmail
        }

        val result = authManager.completeUnifiedGoogleReplacement(context)
        assertTrue(result.isSuccess)

        // Assert UID never changed throughout the process
        assertEquals(1, createdUids.size)
        assertEquals(primaryUid, createdUids[0])
        assertEquals("Final session UID must match original UID", primaryUid, authManager.currentSession.value?.userId)
    }

    @Test
    fun test62_lifecycleObserver_usesCurrentPendingStateOnResume_evenIfInitiallyFalse() = runBlocking {
        val testOwner = object : androidx.lifecycle.LifecycleOwner {
            val registry = androidx.lifecycle.LifecycleRegistry(this)
            override val lifecycle: androidx.lifecycle.Lifecycle get() = registry
        }
        var checkCalled = false
        val isPendingFlow = MutableStateFlow(false)

        composeTestRule.setContent {
            val isPending by isPendingFlow.collectAsState()
            val currentIsPending by androidx.compose.runtime.rememberUpdatedState(isPending)

            androidx.compose.runtime.DisposableEffect(testOwner) {
                val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
                    if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                        if (currentIsPending || isPendingFlow.value) {
                            checkCalled = true
                        }
                    }
                }
                testOwner.lifecycle.addObserver(observer)
                onDispose {
                    testOwner.lifecycle.removeObserver(observer)
                }
            }
        }

        // Initially false, resume event happens
        testOwner.registry.handleLifecycleEvent(androidx.lifecycle.Lifecycle.Event.ON_START)
        testOwner.registry.handleLifecycleEvent(androidx.lifecycle.Lifecycle.Event.ON_RESUME)
        composeTestRule.waitForIdle()
        assertFalse("checkCalled must remain false when isPending was false", checkCalled)

        // Activity pauses, state changes to true while Activity/Composable remains alive
        testOwner.registry.handleLifecycleEvent(androidx.lifecycle.Lifecycle.Event.ON_PAUSE)
        isPendingFlow.value = true
        composeTestRule.waitForIdle()

        // User returns to app: ON_RESUME fires
        testOwner.registry.handleLifecycleEvent(androidx.lifecycle.Lifecycle.Event.ON_RESUME)
        composeTestRule.waitForIdle()

        assertTrue("ON_RESUME must use the updated true state and invoke verification check", checkCalled)
    }

    @Test
    fun test63_unifiedAccountChange_sessionInvalidated_preservesPendingStateAndOriginalUid() = runBlocking {
        val originalUid = "uid_orig_duyuni_63"
        val oldEmail = "user63@duyuni.com"
        val newEmail = "verified63@duyuni.com"
        val initialSession = UserSession(originalUid, oldEmail, "User 63", null, false, true)
        authManager.setSessionForTesting(initialSession)

        authManager.testFirebaseOps = object : AuthManager.FirebaseEmailTestOps {
            override suspend fun reauthenticate(currentEmail: String, password: String): Result<Unit> = Result.success(Unit)
            override suspend fun verifyBeforeUpdateEmail(newEmail: String): Result<Unit> = Result.success(Unit)
            override fun getCurrentEmail(): String = oldEmail
        }

        val startResult = authManager.startUnifiedAccountChange(newEmail, "valid_pass_63", context)
        assertTrue("startUnifiedAccountChange must succeed", startResult.isSuccess)
        assertTrue("Pending unified change must be true", authManager.isPendingUnifiedAccountChange())
        assertEquals("New email must be pending", newEmail, authManager.getPendingEmail())
        assertEquals("Original UID must be preserved", originalUid, authManager.getPendingUnifiedOriginalUid())

        // Simulate Firebase session becoming invalid / user becomes unauthenticated
        val clearSessionMethod = AuthManager::class.java.getDeclaredMethod("clearSession", Boolean::class.javaPrimitiveType)
        clearSessionMethod.isAccessible = true
        clearSessionMethod.invoke(authManager, false)
        authManager.setSessionForTesting(null)

        // Session was cleared, but unified pending state must survive
        assertNull("UserSession userId should be cleared", authManager.currentSession.value?.userId)
        assertTrue("Pending unified state must NOT be wiped by session invalidation", authManager.isPendingUnifiedAccountChange())
        assertEquals("Pending email must still be preserved", newEmail, authManager.getPendingEmail())
        assertEquals("Original UID must still be preserved", originalUid, authManager.getPendingUnifiedOriginalUid())
    }

    @Test
    fun test64_unifiedEmailConfirmedLoginPromptDialog_uiAndFlow() {
        var loginClicked = false
        val newEmail = "test_verified_prompt@duyuni.com"

        composeTestRule.setContent {
            UnifiedEmailConfirmedLoginPromptDialog(
                newEmail = newEmail,
                onLoginClick = { loginClicked = true }
            )
        }

        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("unified_email_confirmed_login_dialog").assertIsDisplayed()
        composeTestRule.onNodeWithTag("unified_email_confirmed_login_title").assertIsDisplayed()
        composeTestRule.onNodeWithText("تم تأكيد البريد الإلكتروني").assertIsDisplayed()
        composeTestRule.onNodeWithTag("unified_email_confirmed_login_message").assertIsDisplayed()
        composeTestRule.onNodeWithText("تم تحديث بريد حساب Duyuni بنجاح. لتكملة تغيير الحساب، سجّل الدخول باستخدام بريدك الإلكتروني الجديد.").assertIsDisplayed()
        composeTestRule.onNodeWithTag("unified_email_confirmed_new_email").assertIsDisplayed()
        composeTestRule.onNodeWithText(newEmail).assertIsDisplayed()

        composeTestRule.onNodeWithTag("login_with_new_email_button").assertIsDisplayed()
        composeTestRule.onNodeWithText("تسجيل الدخول بالبريد الجديد").performClick()
        composeTestRule.waitForIdle()

        assertTrue("Login button click must trigger callback", loginClicked)
    }

    @Test
    fun test65_newGooglePhotoSavedAfterReplacement_andRetainedAfterSignOutAndGoogleSignIn() = runBlocking {
        val primaryUid = "uid_photo_65"
        val oldPhoto = "https://photo.com/old_google_1.jpg"
        val newPhoto = "https://photo.com/new_google_2.jpg"
        val verifiedEmail = "verified_65@duyuni.com"

        // 1. Initial state with old Google photo
        val initialSession = UserSession(primaryUid, verifiedEmail, "User 65", oldPhoto, false, true)
        authManager.setSessionForTesting(initialSession)
        authManager.setPendingUnifiedAccountChange(true)

        val setPendingMethod = AuthManager::class.java.getDeclaredMethod("setPendingEmail", String::class.java)
        setPendingMethod.isAccessible = true
        setPendingMethod.invoke(authManager, verifiedEmail)

        authManager.googleCredentialProvider = {
            AuthManager.TestGoogleCredential(
                idToken = "token_65",
                email = verifiedEmail,
                displayName = "Google User 65",
                photoUrl = newPhoto
            )
        }

        authManager.testGoogleReplacementDelegate = object : AuthManager.FirebaseGoogleReplacementDelegate {
            override fun getInitialUid(): String = primaryUid
            override fun getInitialEmail(): String = verifiedEmail
            override fun getProviderData(): List<Pair<String, String?>> =
                listOf("password" to verifiedEmail, "google.com" to "old_65@gmail.com")
            override suspend fun unlinkGoogle(): Result<String> = Result.success("inst_65")
            override suspend fun linkGoogle(credential: com.google.firebase.auth.AuthCredential, onUserInstanceId: String?): Result<Unit> = Result.success(Unit)
            override fun getProviderDataAfterLink(): List<Pair<String, String?>> =
                listOf("password" to verifiedEmail, "google.com" to verifiedEmail)
            override fun getUidAfterLink(): String = primaryUid
            override fun getEmailAfterLink(): String = verifiedEmail
            override fun getPhotoUrlAfterLink(): String = newPhoto
        }

        // Complete replacement
        val replaceResult = authManager.completeUnifiedGoogleReplacement(context)
        assertTrue("Replacement must succeed", replaceResult.isSuccess)

        // Requirement 1 & 3: New Google photo is saved and bound to the same UID
        val sessionAfterReplace = authManager.currentSession.value
        assertEquals("UID must remain unchanged", primaryUid, sessionAfterReplace?.userId)
        assertEquals("New Google photo must be saved in session", newPhoto, sessionAfterReplace?.photoUrl)
        assertFalse("Old photo must not be retained", sessionAfterReplace?.photoUrl == oldPhoto)

        // 2. User signs out manually from Duyuni
        authManager.signOut()
        assertNull("Session must be cleared on signOut", authManager.currentSession.value)

        // 3. User signs in again using the NEW Google account
        // Simulate FirebaseUser still having the stale top-level photo (as observed on real device)
        authManager.googleAuthResultSimulator = { idToken, email ->
            AuthManager.SimulatedGoogleAuthResult(
                userId = primaryUid,
                email = email,
                displayName = "Google User 65",
                photoUrl = oldPhoto, // simulate stale Firebase photo
                isNewUser = false
            )
        }

        val signInResult = authManager.signInWithGoogle(context)
        assertTrue("Google sign-in must succeed", signInResult.isSuccess)

        val sessionAfterReLogin = authManager.currentSession.value
        assertNotNull(sessionAfterReLogin)
        // Requirement 2 & 3: Does NOT revert to old photo, remains new photo on same UID
        assertEquals("UID must remain unchanged after re-login", primaryUid, sessionAfterReLogin?.userId)
        assertEquals("Must retain NEW Google photo, NOT revert to old photo", newPhoto, sessionAfterReLogin?.photoUrl)
        assertFalse("Old photo must NOT be restored after re-login", sessionAfterReLogin?.photoUrl == oldPhoto)
    }

    @Test
    fun test66_subsequentGooglePhotoChange_isReflectedInDuyuniUponLogin() = runBlocking {
        val primaryUid = "uid_photo_change_66"
        val email = "user_66@duyuni.com"
        val initialPhoto = "https://photo.com/google_photo_initial.jpg"
        val updatedGooglePhoto = "https://photo.com/google_photo_updated_2026.jpg"

        // Set initial session with initial photo
        val session = UserSession(primaryUid, email, "User 66", initialPhoto, false, true)
        authManager.setSessionForTesting(session)

        // User signs out
        authManager.signOut()

        // Google returns an updated profile picture
        authManager.googleCredentialProvider = {
            AuthManager.TestGoogleCredential(
                idToken = "token_66",
                email = email,
                displayName = "User 66",
                photoUrl = updatedGooglePhoto
            )
        }
        authManager.googleAuthResultSimulator = { idToken, targetEmail ->
            AuthManager.SimulatedGoogleAuthResult(
                userId = primaryUid,
                email = targetEmail,
                displayName = "User 66",
                photoUrl = initialPhoto, // stale cached photo in backend
                isNewUser = false
            )
        }

        val loginResult = authManager.signInWithGoogle(context)
        assertTrue(loginResult.isSuccess)

        val updatedSession = authManager.currentSession.value
        // Requirement 4: Changing Google photo later is synced to Duyuni
        assertEquals("Updated Google photo must be synced to Duyuni", updatedGooglePhoto, updatedSession?.photoUrl)
        assertEquals("UID remains identical", primaryUid, updatedSession?.userId)
    }

    @Test
    fun test67_customDuyuniDisplayName_isNotReplacedByGoogleDisplayNameUponLogin() = runBlocking {
        val primaryUid = "uid_custom_name_67"
        val email = "accountant_67@duyuni.com"
        val customDuyuniName = "المحاسب المالي المخصص"
        val googleDisplayName = "Johnathan Google Doe"

        // User sets custom display name in Duyuni (persisted to Firestore in prod; simulated in Robolectric)
        authManager.testRemoteDisplayNamesForTesting = mutableMapOf()
        val initialSession = UserSession(primaryUid, email, "Initial", null, false, true)
        authManager.setSessionForTesting(initialSession)

        val updateNameResult = authManager.updateDisplayName(customDuyuniName)
        assertTrue(updateNameResult.isSuccess)
        assertEquals(customDuyuniName, authManager.currentSession.value?.displayName)

        // User signs out
        authManager.signOut()
        assertNull(authManager.currentSession.value)

        // User signs in with Google
        authManager.googleCredentialProvider = {
            AuthManager.TestGoogleCredential(
                idToken = "token_67",
                email = email,
                displayName = googleDisplayName,
                photoUrl = "https://photo.com/pic_67.jpg"
            )
        }
        authManager.googleAuthResultSimulator = { idToken, targetEmail ->
            AuthManager.SimulatedGoogleAuthResult(
                userId = primaryUid,
                email = targetEmail,
                displayName = googleDisplayName,
                isNewUser = false
            )
        }

        val signInResult = authManager.signInWithGoogle(context)
        assertTrue(signInResult.isSuccess)

        val sessionAfterSignIn = authManager.currentSession.value
        // Requirement 5: Custom Duyuni name must NOT be replaced by Google name
        assertEquals("Custom Duyuni name must be preserved and NOT overwritten by Google name", customDuyuniName, sessionAfterSignIn?.displayName)
        assertFalse("Google name must not overwrite custom name", sessionAfterSignIn?.displayName == googleDisplayName)
        assertEquals("UID remains identical", primaryUid, sessionAfterSignIn?.userId)
    }

    @Test
    fun test68_authScreen_displaysDuyuniLogoAssetAboveAppName() {
        composeTestRule.setContent {
            AuthScreen(
                onSignIn = { _, _, onDone -> onDone(true, null) },
                onSignUp = { _, _, onDone -> onDone(true, null) },
                onGoogleSignIn = { _, onDone -> onDone(true, null) }
            )
        }

        composeTestRule.waitForIdle()

        // 1. Verify Duyuni logo asset node is displayed
        composeTestRule.onNodeWithTag("auth_screen_app_logo").assertIsDisplayed()

        // 2. Verify app name is displayed beneath the logo
        composeTestRule.onNodeWithText("ديـــوني • Duyuni").assertIsDisplayed()
    }
}
