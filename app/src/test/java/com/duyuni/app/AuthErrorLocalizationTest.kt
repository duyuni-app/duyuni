package com.duyuni.app

import android.content.Context
import androidx.credentials.exceptions.GetCredentialCancellationException
import androidx.test.core.app.ApplicationProvider
import com.duyuni.app.data.AuthError
import com.duyuni.app.data.AuthException
import com.duyuni.app.data.AuthManager
import com.duyuni.app.data.UserSession
import com.duyuni.app.util.AppStringsProvider
import com.duyuni.app.util.AuthErrorResolver
import kotlinx.coroutines.runBlocking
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
@Config(sdk = [34])
class AuthErrorLocalizationTest {

    private lateinit var context: Context
    private lateinit var authManager: AuthManager

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        authManager = AuthManager(context)
    }

    @Test
    fun allAuthErrorsResolveCleanlyInArabicEnglishAndFrench() {
        val languages = listOf(
            "ar" to AppStringsProvider.Arabic,
            "en" to AppStringsProvider.English,
            "fr" to AppStringsProvider.French
        )

        for (error in AuthError.entries) {
            val ex = AuthException(
                error = error,
                args = listOf("new@example.com", "old@example.com"),
                detail = "sample detail",
                errorCode = "SAMPLE_CODE"
            )
            for ((langCode, strings) in languages) {
                val resolved = AuthErrorResolver.resolve(ex, strings)
                assertTrue(
                    "Resolved string for $error ($langCode) must not be blank",
                    resolved.isNotBlank()
                )
                assertFalse(
                    "Resolved string for $error ($langCode) must not expose raw enum name: $resolved",
                    resolved.contains(error.name)
                )
                assertFalse(
                    "Resolved string for $error ($langCode) has unformatted placeholder: $resolved",
                    resolved.contains("%s") || resolved.contains("%1\$s") || resolved.contains("%2\$s")
                )
            }
        }
    }

    @Test
    fun commonAuthErrorsDifferAcrossLanguages() {
        val errors = listOf(
            AuthError.INVALID_EMAIL_FORMAT,
            AuthError.WRONG_PASSWORD,
            AuthError.EMAIL_ALREADY_IN_USE,
            AuthError.NETWORK_ERROR,
            AuthError.PASSWORD_TOO_SHORT,
            AuthError.CURRENT_PASSWORD_REQUIRED,
            AuthError.NEW_EMAIL_SAME_AS_CURRENT,
            AuthError.UNIFIED_GOOGLE_ALREADY_LINKED_TO_OTHER,
            AuthError.REQUIRES_RECENT_LOGIN
        )

        for (error in errors) {
            val ex = AuthException(error = error, args = listOf("user@example.com", "other@example.com"))
            val ar = AuthErrorResolver.resolve(ex, AppStringsProvider.Arabic)
            val en = AuthErrorResolver.resolve(ex, AppStringsProvider.English)
            val fr = AuthErrorResolver.resolve(ex, AppStringsProvider.French)

            assertNotEquals("AR vs EN should differ for $error", ar, en)
            assertNotEquals("EN vs FR should differ for $error", en, fr)
            assertNotEquals("AR vs FR should differ for $error", ar, fr)
        }
    }

    @Test
    fun authManagerValidationErrorsReturnStructuredCodesWithoutArabicHardcoding() = runBlocking {
        val session = UserSession(
            userId = "uid_loc_test",
            email = "current@example.com",
            displayName = "Test User",
            isLocalOnly = false,
            isEmailVerified = true
        )
        authManager.setSessionForTesting(session)

        // Invalid email
        val invalidEmailRes = authManager.updateEmailWithPassword("not-an-email", "secret123")
        val invalidEmailEx = invalidEmailRes.exceptionOrNull() as? AuthException
        assertEquals(AuthError.INVALID_EMAIL_FORMAT, invalidEmailEx?.error)
        assertFalse(invalidEmailEx?.message.orEmpty().any { it in '\u0600'..'\u06FF' })
        assertEquals(
            AppStringsProvider.English.errorEmailInvalid,
            AuthErrorResolver.resolve(invalidEmailEx, AppStringsProvider.English)
        )
        assertEquals(
            AppStringsProvider.French.errorEmailInvalid,
            AuthErrorResolver.resolve(invalidEmailEx, AppStringsProvider.French)
        )
        assertEquals(
            AppStringsProvider.Arabic.errorEmailInvalid,
            AuthErrorResolver.resolve(invalidEmailEx, AppStringsProvider.Arabic)
        )

        // Same email
        val sameEmailRes = authManager.updateEmailWithPassword("current@example.com", "secret123")
        val sameEmailEx = sameEmailRes.exceptionOrNull() as? AuthException
        assertEquals(AuthError.NEW_EMAIL_SAME_AS_CURRENT, sameEmailEx?.error)
        assertEquals(
            AppStringsProvider.English.authErrorNewEmailSameAsCurrent,
            AuthErrorResolver.resolve(sameEmailEx, AppStringsProvider.English)
        )

        // Firebase session unavailable when ops/firebaseAuth absent
        val noFirebaseRes = authManager.updateEmailWithPassword("new@example.com", "secret123")
        val noFirebaseEx = noFirebaseRes.exceptionOrNull() as? AuthException
        assertEquals(AuthError.FIREBASE_SESSION_UNAVAILABLE, noFirebaseEx?.error)

        // Blank current password on changePassword
        val blankPassRes = authManager.changePassword("  ", "validPass123")
        val blankPassEx = blankPassRes.exceptionOrNull() as? AuthException
        assertEquals(AuthError.CURRENT_PASSWORD_REQUIRED, blankPassEx?.error)
        assertEquals(
            AppStringsProvider.French.errorPasswordRequired,
            AuthErrorResolver.resolve(blankPassEx, AppStringsProvider.French)
        )

        // Short new password
        val shortPassRes = authManager.changePassword("oldPass123", "123")
        val shortPassEx = shortPassRes.exceptionOrNull() as? AuthException
        assertEquals(AuthError.PASSWORD_TOO_SHORT, shortPassEx?.error)
        assertEquals(
            AppStringsProvider.English.errorPasswordTooShort,
            AuthErrorResolver.resolve(shortPassEx, AppStringsProvider.English)
        )

        // Blank display name
        val emptyNameRes = authManager.updateDisplayName("   ")
        val emptyNameEx = emptyNameRes.exceptionOrNull() as? AuthException
        assertEquals(AuthError.DISPLAY_NAME_EMPTY, emptyNameEx?.error)
        assertEquals(
            AppStringsProvider.Arabic.authErrorDisplayNameEmpty,
            AuthErrorResolver.resolve(emptyNameEx, AppStringsProvider.Arabic)
        )

        // Blank user ID on Firestore wipe
        val blankUidRes = authManager.deleteFirestoreUserData("   ")
        val blankUidEx = blankUidRes.exceptionOrNull() as? AuthException
        assertEquals(AuthError.USER_ID_BLANK, blankUidEx?.error)
        assertEquals(
            AppStringsProvider.French.authErrorUserIdBlank,
            AuthErrorResolver.resolve(blankUidEx, AppStringsProvider.French)
        )

        // Google session unavailable
        val googleUnavailableRes = authManager.reauthenticateWithGoogle(context)
        val googleUnavailableEx = googleUnavailableRes.exceptionOrNull() as? AuthException
        assertEquals(AuthError.GOOGLE_SESSION_UNAVAILABLE, googleUnavailableEx?.error)
        assertEquals(
            AppStringsProvider.English.authErrorGoogleSessionUnavailable,
            AuthErrorResolver.resolve(googleUnavailableEx, AppStringsProvider.English)
        )
    }

    @Test
    fun credentialCancellationDistinguishesAccountCreationCancelFromNormalSignInCancel() {
        val accountCreationCancel = GetCredentialCancellationException(AuthError.ACCOUNT_CREATION_CANCELLED.name)
        val normalSignInCancel = GetCredentialCancellationException("User cancelled")

        for (strings in listOf(AppStringsProvider.Arabic, AppStringsProvider.English, AppStringsProvider.French)) {
            assertEquals(
                strings.authErrorAccountCreationCancelled,
                AuthErrorResolver.resolve(accountCreationCancel, strings)
            )
            assertEquals(
                strings.googleSignInCancelled,
                AuthErrorResolver.resolve(normalSignInCancel, strings)
            )
        }
    }

    @Test
    fun ghostSessionIsClearedWhenFirebaseSessionEnforcedAndCurrentUserIsNull() {
        val prefs = context.getSharedPreferences("dain_auth_prefs", Context.MODE_PRIVATE)
        prefs.edit()
            .putString("user_id", "ghost_uid_123")
            .putString("email", "ghost@example.com")
            .putString("display_name", "Ghost User")
            .putBoolean("is_email_verified", true)
            .commit()

        authManager.enforceFirebaseSessionCheckOverride = true
        authManager.reloadSessionForTesting()

        assertEquals(com.duyuni.app.data.AuthState.Unauthenticated, authManager.authState.value)
        assertEquals(null, authManager.currentSession.value)
        assertEquals(null, prefs.getString("user_id", null))
        assertEquals(null, prefs.getString("email", null))

        // Reconcile also clears in-memory non-guest ghost session
        authManager.setSessionForTesting(
            UserSession("ghost_uid_123", "ghost@example.com", "Ghost User", null, false, true)
        )
        authManager.reconcileGhostSessionIfNeeded()
        assertEquals(com.duyuni.app.data.AuthState.Unauthenticated, authManager.authState.value)
        assertEquals(null, authManager.currentSession.value)
    }
}
