package com.duyuni.app.util

import com.duyuni.app.data.DebtError
import com.duyuni.app.data.DebtException
import java.util.Locale

/**
 * Resolves [DebtException] and [DebtError] instances into localized strings from [AppStrings].
 * Never passes through raw English exception messages or a hardcoded "Error" fallback.
 */
object DebtErrorResolver {

    fun resolve(
        throwable: Throwable?,
        strings: AppStrings,
        language: String = AppLanguageManager.currentLanguage.value
    ): String {
        val debtEx = throwable as? DebtException ?: throwable?.cause as? DebtException
        return if (debtEx != null) {
            resolveError(debtEx.error, strings, language)
        } else {
            strings.debtErrorUnexpected
        }
    }

    fun resolveError(
        error: DebtError,
        strings: AppStrings,
        language: String = AppLanguageManager.currentLanguage.value
    ): String {
        return when (error) {
            DebtError.FirstNameEmpty -> strings.debtErrorFirstNameEmpty
            DebtError.DuplicatePhoneNumber -> strings.debtErrorDuplicatePhone
            DebtError.RecordNotFound -> strings.debtErrorRecordNotFound
            DebtError.AmountMustBePositive -> strings.debtErrorAmountPositive
            DebtError.PersonRequired -> strings.debtErrorPersonRequired
            DebtError.AmountBelowAlreadyRepaid -> strings.debtErrorAmountBelowRepaid
            DebtError.CannotMoveToArchivedOrDeletedPerson -> strings.debtErrorMoveToArchivedOrDeleted
            DebtError.TransactionDeleteFailed -> strings.errorTransactionDeleteFailed
            DebtError.RepaymentAmountMustBePositive -> strings.debtErrorRepaymentPositive
            DebtError.TransactionNotFound -> strings.debtErrorTransactionNotFound
            is DebtError.RepaymentExceedsRemaining -> {
                val formatted = Formatters.formatCurrency(error.remaining, error.currencyCode, language)
                safeFormat(strings.debtErrorRepaymentExceedsRemaining, formatted)
            }
            is DebtError.Unexpected -> strings.debtErrorUnexpected
        }
    }

    private fun safeFormat(template: String, vararg args: Any?): String {
        return try {
            String.format(Locale.US, template, *args)
        } catch (_: Exception) {
            template
        }
    }
}
