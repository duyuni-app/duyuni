package com.duyuni.app.data

/**
 * Structured, locale-independent error types returned by [DebtRepository].
 * Mapped to localized user-facing text in the UI layer via DebtErrorResolver.
 */
sealed class DebtError {
    data object FirstNameEmpty : DebtError()
    data object DuplicatePhoneNumber : DebtError()
    data object RecordNotFound : DebtError()
    data object AmountMustBePositive : DebtError()
    data object PersonRequired : DebtError()
    data object AmountBelowAlreadyRepaid : DebtError()
    data object CannotMoveToArchivedOrDeletedPerson : DebtError()
    data object TransactionDeleteFailed : DebtError()
    data object RepaymentAmountMustBePositive : DebtError()
    data object TransactionNotFound : DebtError()
    data class RepaymentExceedsRemaining(
        val remaining: Double,
        val currencyCode: String
    ) : DebtError()
    data class Unexpected(val detail: String? = null) : DebtError()
}

class DebtException(
    val error: DebtError,
    cause: Throwable? = null
) : Exception(error.toString(), cause)
