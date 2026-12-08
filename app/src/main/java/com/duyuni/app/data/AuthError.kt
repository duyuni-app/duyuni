package com.duyuni.app.data

/**
 * Structured error codes returned by [AuthManager] instead of hardcoded UI strings.
 * Resolved to localized user-facing text via [com.duyuni.app.util.AuthErrorResolver].
 */
enum class AuthError {
    SIGN_IN_FAILED,
    GOOGLE_SIGN_IN_FAILED,
    GOOGLE_REAUTH_FAILED,
    ACCOUNT_CREATION_CANCELLED,
    ACCOUNT_CANCELLED_DELETE_FAILED,
    INVALID_EMAIL_FORMAT,
    NO_ACTIVE_SESSION,
    NEW_EMAIL_SAME_AS_CURRENT,
    GOOGLE_ONLY_ACCOUNT_USE_GOOGLE,
    FIREBASE_SESSION_UNAVAILABLE,
    EMAIL_UPDATE_REQUEST_FAILED,
    EMAIL_ALREADY_IN_USE,
    REQUIRES_RECENT_LOGIN,
    WRONG_PASSWORD,
    USER_NOT_FOUND,
    TOO_MANY_REQUESTS,
    OPERATION_NOT_ALLOWED,
    NETWORK_ERROR,
    EMAIL_VERIFICATION_SEND_FAILED,
    USER_RELOAD_FAILED,
    PASSWORD_TOO_SHORT,
    CURRENT_PASSWORD_REQUIRED,
    NO_EMAIL_ASSOCIATED,
    PASSWORD_CONFIRMATION_REQUIRED,
    PASSWORD_REAUTH_FAILED,
    NO_PENDING_ACCOUNT_CHANGE,
    INVALID_GOOGLE_CREDENTIAL_TYPE,
    GOOGLE_PICKER_CANCELLED,
    GOOGLE_CREDENTIAL_FETCH_FAILED,
    GOOGLE_CREDENTIAL_BUILD_FAILED,
    UNIFIED_GOOGLE_EMAIL_MISMATCH,
    UNIFIED_UNLINK_OLD_GOOGLE_FAILED,
    INVALID_USER_SESSION_FOR_UNLINK,
    NO_USER_FOR_LINKING,
    UNIFIED_GOOGLE_ALREADY_LINKED_TO_OTHER,
    UNIFIED_NETWORK_LINK_FAILED,
    UNIFIED_LINK_FAILED,
    UNIFIED_UID_MISMATCH,
    UNIFIED_GOOGLE_PROVIDER_MISSING_AFTER_LINK,
    UNIFIED_LINKED_GOOGLE_EMAIL_MISMATCH,
    UNIFIED_OLD_GOOGLE_STILL_LINKED,
    GOOGLE_REPLACE_IN_PROGRESS,
    PASSWORD_REQUIRED_BEFORE_GOOGLE_REPLACE,
    GOOGLE_PROVIDER_NOT_LINKED,
    WRONG_PASSWORD_CHECK_NEW_EMAIL,
    REPLACE_GOOGLE_EMAIL_MISMATCH,
    REPLACE_GOOGLE_ALREADY_IN_USE,
    GOOGLE_PROVIDER_ALREADY_LINKED,
    GOOGLE_CREDENTIAL_INVALID_OR_EXPIRED,
    REPLACE_GOOGLE_LINK_FAILED_SAFE,
    CLOUD_WIPED_AUTH_DELETE_FAILED,
    ACCOUNT_CREATION_FAILED,
    UNSUPPORTED_CREDENTIAL_TYPE,
    GOOGLE_SIGN_IN_NULL_USER,
    DISPLAY_NAME_EMPTY,
    GOOGLE_SESSION_UNAVAILABLE,
    PASSWORD_CANNOT_BE_EMPTY,
    USER_ID_BLANK,
    DELETE_CLOUD_DATA_TIMEOUT
}

class AuthException(
    val error: AuthError,
    val args: List<String> = emptyList(),
    val detail: String? = null,
    val errorCode: String? = null,
    cause: Throwable? = null
) : Exception(buildDiagnosticMessage(error, detail, errorCode), cause) {
    companion object {
        private fun buildDiagnosticMessage(
            error: AuthError,
            detail: String?,
            errorCode: String?
        ): String {
            val parts = buildList {
                add(error.name)
                if (!errorCode.isNullOrBlank()) add("[$errorCode]")
                if (!detail.isNullOrBlank()) add(detail)
            }
            return parts.joinToString(": ")
        }
    }
}
