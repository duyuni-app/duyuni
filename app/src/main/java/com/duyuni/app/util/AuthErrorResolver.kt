package com.duyuni.app.util

import androidx.credentials.exceptions.GetCredentialCancellationException
import com.duyuni.app.data.AuthError
import com.duyuni.app.data.AuthException
import com.google.firebase.FirebaseTooManyRequestsException
import com.google.firebase.auth.FirebaseAuthException
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException
import com.google.firebase.auth.FirebaseAuthInvalidUserException
import com.google.firebase.auth.FirebaseAuthRecentLoginRequiredException
import com.google.firebase.auth.FirebaseAuthUserCollisionException
import com.google.firebase.auth.FirebaseAuthWeakPasswordException

/**
 * Resolves [AuthException], Firebase Auth exceptions, Credential Manager cancellations,
 * and common auth error messages into localized strings from [AppStrings].
 */
object AuthErrorResolver {

    fun resolve(
        throwable: Throwable?,
        strings: AppStrings,
        fallback: String = strings.authErrorUnexpected
    ): String {
        if (throwable == null) return fallback

        val authEx = throwable as? AuthException ?: throwable.cause as? AuthException
        if (authEx != null) {
            return resolveAuthException(authEx, strings)
        }

        if (throwable is GetCredentialCancellationException || throwable.cause is GetCredentialCancellationException) {
            val msg = throwable.message ?: throwable.cause?.message
            return if (msg == AuthError.ACCOUNT_CREATION_CANCELLED.name) {
                strings.authErrorAccountCreationCancelled
            } else {
                strings.googleSignInCancelled
            }
        }

        if (throwable is FirebaseTooManyRequestsException || throwable.cause is FirebaseTooManyRequestsException) {
            return strings.authErrorTooManyRequests
        }

        if (throwable is FirebaseAuthException) {
            resolveFirebaseErrorCode(throwable, strings)?.let { return it }
        }

        val rawMsg = throwable.message.orEmpty()
        if (rawMsg.isNotBlank()) {
            resolveByMessage(rawMsg, strings)?.let { return it }
        }

        return throwable.localizedMessage?.takeIf { it.isNotBlank() } ?: fallback
    }

    fun resolveAuthException(ex: AuthException, strings: AppStrings): String {
        return when (ex.error) {
            AuthError.SIGN_IN_FAILED -> strings.errorSignInFailed
            AuthError.GOOGLE_SIGN_IN_FAILED -> strings.googleSignInFailed
            AuthError.GOOGLE_REAUTH_FAILED -> strings.errorGoogleSignInFailed
            AuthError.ACCOUNT_CREATION_CANCELLED -> strings.authErrorAccountCreationCancelled
            AuthError.ACCOUNT_CANCELLED_DELETE_FAILED -> {
                val detail = ex.detail?.takeIf { it.isNotBlank() } ?: strings.authErrorUnexpected
                safeFormat(strings.authErrorAccountCancelledDeleteFailed, detail)
            }
            AuthError.INVALID_EMAIL_FORMAT -> strings.errorEmailInvalid
            AuthError.NO_ACTIVE_SESSION -> strings.authErrorNoActiveSession
            AuthError.NEW_EMAIL_SAME_AS_CURRENT -> strings.authErrorNewEmailSameAsCurrent
            AuthError.GOOGLE_ONLY_ACCOUNT_USE_GOOGLE -> strings.authErrorGoogleOnlyAccountUseGoogle
            AuthError.FIREBASE_SESSION_UNAVAILABLE -> strings.authErrorFirebaseNotInitialized
            AuthError.EMAIL_UPDATE_REQUEST_FAILED -> strings.authErrorEmailUpdateRequestFailed
            AuthError.EMAIL_ALREADY_IN_USE -> strings.errorEmailInUse
            AuthError.REQUIRES_RECENT_LOGIN -> strings.authErrorRequiresRecentLogin
            AuthError.WRONG_PASSWORD -> strings.errorWrongPassword
            AuthError.USER_NOT_FOUND -> strings.authErrorUserNotFound
            AuthError.TOO_MANY_REQUESTS -> strings.authErrorTooManyRequests
            AuthError.OPERATION_NOT_ALLOWED -> strings.authErrorOperationNotAllowed
            AuthError.NETWORK_ERROR -> strings.authErrorNetworkError
            AuthError.EMAIL_VERIFICATION_SEND_FAILED -> {
                val prefix = ex.errorCode?.takeIf { it.isNotBlank() }?.let { "[$it] " }.orEmpty()
                val detail = "$prefix${ex.detail?.takeIf { it.isNotBlank() } ?: strings.authErrorUnexpected}"
                safeFormat(strings.authErrorEmailVerificationSendFailed, detail)
            }
            AuthError.USER_RELOAD_FAILED -> strings.authErrorUserReloadFailed
            AuthError.PASSWORD_TOO_SHORT -> strings.errorPasswordTooShort
            AuthError.CURRENT_PASSWORD_REQUIRED -> strings.errorPasswordRequired
            AuthError.NO_EMAIL_ASSOCIATED -> strings.authErrorNoEmailAssociated
            AuthError.PASSWORD_CONFIRMATION_REQUIRED -> strings.authErrorPasswordConfirmationRequired
            AuthError.PASSWORD_REAUTH_FAILED -> {
                ex.detail?.takeIf { it.isNotBlank() } ?: strings.authErrorPasswordReauthFailed
            }
            AuthError.NO_PENDING_ACCOUNT_CHANGE -> strings.authErrorNoPendingAccountChange
            AuthError.INVALID_GOOGLE_CREDENTIAL_TYPE -> {
                val detail = ex.detail?.takeIf { it.isNotBlank() }.orEmpty()
                if (detail.isNotBlank()) {
                    "${strings.authErrorInvalidGoogleCredentialType}: $detail"
                } else {
                    strings.authErrorInvalidGoogleCredentialType
                }
            }
            AuthError.GOOGLE_PICKER_CANCELLED -> strings.authErrorGooglePickerCancelled
            AuthError.GOOGLE_CREDENTIAL_FETCH_FAILED -> {
                val detail = ex.detail?.takeIf { it.isNotBlank() } ?: strings.authErrorUnexpected
                safeFormat(strings.authErrorGoogleCredentialFetchFailed, detail)
            }
            AuthError.GOOGLE_CREDENTIAL_BUILD_FAILED -> {
                val detail = ex.detail?.takeIf { it.isNotBlank() } ?: strings.authErrorUnexpected
                safeFormat(strings.authErrorGoogleCredentialBuildFailed, detail)
            }
            AuthError.UNIFIED_GOOGLE_EMAIL_MISMATCH -> {
                val chosen = ex.args.getOrElse(0) { "" }
                val expected = ex.args.getOrElse(1) { "" }
                safeFormat(strings.authErrorUnifiedGoogleEmailMismatch, chosen, expected)
            }
            AuthError.UNIFIED_UNLINK_OLD_GOOGLE_FAILED -> {
                val detail = ex.detail?.takeIf { it.isNotBlank() } ?: strings.authErrorUnexpected
                safeFormat(strings.authErrorUnifiedUnlinkOldGoogleFailed, detail)
            }
            AuthError.INVALID_USER_SESSION_FOR_UNLINK -> strings.authErrorInvalidUserSessionForUnlink
            AuthError.NO_USER_FOR_LINKING -> strings.authErrorNoUserForLinking
            AuthError.UNIFIED_GOOGLE_ALREADY_LINKED_TO_OTHER -> {
                val pending = ex.args.getOrElse(0) { "" }
                safeFormat(strings.authErrorUnifiedGoogleAlreadyLinkedToOther, pending)
            }
            AuthError.UNIFIED_NETWORK_LINK_FAILED -> strings.authErrorUnifiedNetworkLinkFailed
            AuthError.UNIFIED_LINK_FAILED -> {
                val detail = ex.detail?.takeIf { it.isNotBlank() } ?: strings.authErrorUnexpected
                safeFormat(strings.authErrorUnifiedLinkFailedDetail, detail)
            }
            AuthError.UNIFIED_UID_MISMATCH -> strings.authErrorUnifiedUidMismatch
            AuthError.UNIFIED_GOOGLE_PROVIDER_MISSING_AFTER_LINK -> strings.authErrorUnifiedGoogleProviderMissingAfterLink
            AuthError.UNIFIED_LINKED_GOOGLE_EMAIL_MISMATCH -> {
                val linked = ex.args.getOrElse(0) { "" }
                val expected = ex.args.getOrElse(1) { "" }
                safeFormat(strings.authErrorUnifiedLinkedGoogleEmailMismatch, linked, expected)
            }
            AuthError.UNIFIED_OLD_GOOGLE_STILL_LINKED -> {
                val oldEmail = ex.args.getOrElse(0) { "" }
                safeFormat(strings.authErrorUnifiedOldGoogleStillLinked, oldEmail)
            }
            AuthError.GOOGLE_REPLACE_IN_PROGRESS -> strings.authErrorGoogleReplaceInProgress
            AuthError.PASSWORD_REQUIRED_BEFORE_GOOGLE_REPLACE -> strings.authErrorPasswordRequiredBeforeGoogleReplace
            AuthError.GOOGLE_PROVIDER_NOT_LINKED -> strings.authErrorGoogleProviderNotLinked
            AuthError.WRONG_PASSWORD_CHECK_NEW_EMAIL -> strings.authErrorWrongPasswordCheckNewEmail
            AuthError.REPLACE_GOOGLE_EMAIL_MISMATCH -> {
                val chosen = ex.args.getOrElse(0) { "" }
                val current = ex.args.getOrElse(1) { "" }
                safeFormat(strings.authErrorReplaceGoogleEmailMismatch, chosen, current)
            }
            AuthError.REPLACE_GOOGLE_ALREADY_IN_USE -> {
                val email = ex.args.getOrElse(0) { "" }
                safeFormat(strings.authErrorReplaceGoogleAlreadyInUse, email)
            }
            AuthError.GOOGLE_PROVIDER_ALREADY_LINKED -> strings.authErrorGoogleProviderAlreadyLinked
            AuthError.GOOGLE_CREDENTIAL_INVALID_OR_EXPIRED -> strings.authErrorGoogleCredentialInvalidOrExpired
            AuthError.REPLACE_GOOGLE_LINK_FAILED_SAFE -> {
                val detail = ex.detail?.takeIf { it.isNotBlank() } ?: strings.authErrorUnexpected
                safeFormat(strings.authErrorReplaceGoogleLinkFailedSafe, detail)
            }
            AuthError.CLOUD_WIPED_AUTH_DELETE_FAILED -> {
                val detail = ex.detail?.takeIf { it.isNotBlank() } ?: strings.authErrorUnexpected
                safeFormat(strings.authErrorCloudWipedAuthDeleteFailed, detail)
            }
            AuthError.ACCOUNT_CREATION_FAILED -> strings.authErrorAccountCreationFailed
            AuthError.UNSUPPORTED_CREDENTIAL_TYPE -> {
                val detail = ex.detail?.takeIf { it.isNotBlank() } ?: strings.authErrorInvalidGoogleCredentialType
                safeFormat(strings.authErrorUnsupportedCredentialType, detail)
            }
            AuthError.GOOGLE_SIGN_IN_NULL_USER -> strings.authErrorGoogleSignInNullUser
            AuthError.DISPLAY_NAME_EMPTY -> strings.authErrorDisplayNameEmpty
            AuthError.GOOGLE_SESSION_UNAVAILABLE -> strings.authErrorGoogleSessionUnavailable
            AuthError.PASSWORD_CANNOT_BE_EMPTY -> strings.authErrorPasswordCannotBeEmpty
            AuthError.USER_ID_BLANK -> strings.authErrorUserIdBlank
            AuthError.DELETE_CLOUD_DATA_TIMEOUT -> strings.authErrorDeleteCloudDataTimeout
        }
    }

    private fun resolveFirebaseErrorCode(
        ex: FirebaseAuthException,
        strings: AppStrings
    ): String? {
        val code = ex.errorCode
        return when {
            ex is FirebaseAuthUserCollisionException ||
                code == "ERROR_EMAIL_ALREADY_IN_USE" ||
                code == "ERROR_CREDENTIAL_ALREADY_IN_USE" ||
                code == "CREDENTIAL_ALREADY_IN_USE" -> strings.errorEmailInUse
            ex is FirebaseAuthWeakPasswordException ||
                code == "ERROR_WEAK_PASSWORD" -> strings.errorWeakPassword
            ex is FirebaseAuthRecentLoginRequiredException ||
                code == "ERROR_REQUIRES_RECENT_LOGIN" -> strings.authErrorRequiresRecentLogin
            ex is FirebaseAuthInvalidCredentialsException ||
                code == "ERROR_WRONG_PASSWORD" ||
                code == "ERROR_INVALID_CREDENTIAL" ||
                code == "ERROR_INVALID_LOGIN_CREDENTIALS" -> strings.errorWrongPassword
            ex is FirebaseAuthInvalidUserException ||
                code == "ERROR_USER_NOT_FOUND" -> strings.authErrorUserNotFound
            code == "ERROR_INVALID_EMAIL" -> strings.errorEmailInvalid
            code == "ERROR_TOO_MANY_REQUESTS" -> strings.authErrorTooManyRequests
            code == "ERROR_OPERATION_NOT_ALLOWED" -> strings.authErrorOperationNotAllowed
            code == "ERROR_NETWORK_REQUEST_FAILED" -> strings.authErrorNetworkError
            else -> null
        }
    }

    private fun resolveByMessage(msg: String, strings: AppStrings): String? {
        return when {
            msg.contains("Firebase Auth is not initialized", ignoreCase = true) ->
                strings.authErrorFirebaseNotInitialized
            msg.contains("Google session is unavailable", ignoreCase = true) ->
                strings.authErrorGoogleSessionUnavailable
            msg.contains("No active user session", ignoreCase = true) ||
                msg.contains("No active session", ignoreCase = true) ->
                strings.authErrorNoActiveSession
            msg.contains("Password cannot be empty", ignoreCase = true) ->
                strings.authErrorPasswordCannotBeEmpty
            msg.contains("No email associated with account", ignoreCase = true) ->
                strings.authErrorNoEmailAssociated
            msg.contains("Display name cannot be empty", ignoreCase = true) ->
                strings.authErrorDisplayNameEmpty
            msg.contains("User ID cannot be blank", ignoreCase = true) ->
                strings.authErrorUserIdBlank
            msg.contains("email-already-in-use", ignoreCase = true) ||
                msg.contains("already in use", ignoreCase = true) ||
                msg.contains("already exists", ignoreCase = true) ||
                msg.contains("collision", ignoreCase = true) ->
                strings.errorEmailInUse
            msg.contains("invalid-email", ignoreCase = true) ||
                msg.contains("invalid email", ignoreCase = true) ->
                strings.errorEmailInvalid
            msg.contains("weak-password", ignoreCase = true) ||
                msg.contains("weak password", ignoreCase = true) ->
                strings.errorWeakPassword
            msg.contains("wrong-password", ignoreCase = true) ||
                msg.contains("invalid-credential", ignoreCase = true) ||
                msg.contains("invalid_login_credentials", ignoreCase = true) ||
                msg.contains("password is invalid", ignoreCase = true) ->
                strings.errorWrongPassword
            msg.contains("requires-recent-login", ignoreCase = true) ->
                strings.authErrorRequiresRecentLogin
            msg.contains("user-not-found", ignoreCase = true) ->
                strings.authErrorUserNotFound
            msg.contains("too-many-requests", ignoreCase = true) ->
                strings.authErrorTooManyRequests
            msg.contains("operation-not-allowed", ignoreCase = true) ->
                strings.authErrorOperationNotAllowed
            msg.contains("network", ignoreCase = true) ->
                strings.authErrorNetworkError
            msg.contains("cancel", ignoreCase = true) ->
                strings.errorOperationCancelled
            else -> null
        }
    }

    private fun safeFormat(template: String, vararg args: Any?): String {
        return try {
            String.format(template, *args)
        } catch (_: Exception) {
            template
        }
    }
}
