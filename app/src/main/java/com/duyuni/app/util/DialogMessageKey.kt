package com.duyuni.app.util

/**
 * Locale-independent message keys safe to store in rememberSaveable.
 * Resolve via [resolve] during composition so language switches never leave stale strings.
 */
enum class DialogMessageKey {
    PIN_MISMATCH,
    PIN_TOO_SIMPLE,
    PIN_WRONG,
    APP_LOCK_RECOVERY_FAILED,
    EMAIL_REQUIRED,
    EMAIL_INVALID,
    EMAIL_CHANGE_PENDING_NOT_CONFIRMED,
    PASSWORD_REQUIRED,
    PASSWORD_TOO_SHORT,
    PASSWORD_MISMATCH,
    PAYMENT_AMOUNT_INVALID,
    PAYMENT_EXCEEDS_REMAINING,
    GOOGLE_SIGN_IN_CANCELLED,
    GOOGLE_SIGN_IN_FAILED,
    GOOGLE_REPLACE_FAILED,
    GENERIC_DELETE,
    GENERIC_PASSWORD,
    GENERIC_EMAIL,
    GENERIC_ACCOUNT_CHANGE,
    VERIFY_EMAIL_SENT_SUCCESS,
    SUCCESS_EMAIL_VERIFIED_SENT,
    SUCCESS_GOOGLE_LINKED;

    fun resolve(strings: AppStrings): String = when (this) {
        PIN_MISMATCH -> strings.appLockPinMismatch
        PIN_TOO_SIMPLE -> strings.appLockPinTooSimple
        PIN_WRONG -> strings.appLockPinWrong
        APP_LOCK_RECOVERY_FAILED -> strings.appLockRecoveryFailed
        EMAIL_REQUIRED -> strings.errorEmailRequired
        EMAIL_INVALID -> strings.errorEmailInvalid
        EMAIL_CHANGE_PENDING_NOT_CONFIRMED -> strings.emailChangePendingNotConfirmed
        PASSWORD_REQUIRED -> strings.errorPasswordRequired
        PASSWORD_TOO_SHORT -> strings.errorPasswordTooShort
        PASSWORD_MISMATCH -> strings.errorPasswordMismatch
        PAYMENT_AMOUNT_INVALID -> strings.validationPaymentAmountInvalid
        PAYMENT_EXCEEDS_REMAINING -> strings.validationPaymentExceedsRemaining
        GOOGLE_SIGN_IN_CANCELLED -> strings.errorGoogleSignInCancelled
        GOOGLE_SIGN_IN_FAILED -> strings.errorGoogleSignInFailed
        GOOGLE_REPLACE_FAILED -> strings.errorGoogleReplaceFailed
        GENERIC_DELETE -> strings.errorGenericDelete
        GENERIC_PASSWORD -> strings.errorGenericPassword
        GENERIC_EMAIL -> strings.errorGenericEmail
        GENERIC_ACCOUNT_CHANGE -> strings.errorGenericAccountChange
        VERIFY_EMAIL_SENT_SUCCESS -> strings.verifyEmailSentSuccess
        SUCCESS_EMAIL_VERIFIED_SENT -> strings.successEmailVerifiedSent
        SUCCESS_GOOGLE_LINKED -> strings.successGoogleLinked
    }
}
