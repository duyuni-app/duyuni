package com.duyuni.app

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTextInput
import com.duyuni.app.data.DebtError
import com.duyuni.app.data.DebtException
import com.duyuni.app.model.DebtStatus
import com.duyuni.app.model.DebtTransaction
import com.duyuni.app.model.DueState
import com.duyuni.app.model.Person
import com.duyuni.app.model.PersonWithBalance
import com.duyuni.app.model.TransactionType
import com.duyuni.app.model.TransactionWithRepayments
import com.duyuni.app.ui.dialogs.AddEditPersonDialog
import com.duyuni.app.ui.dialogs.AddEditTransactionDialog
import com.duyuni.app.ui.dialogs.RecordPaymentDialog
import com.duyuni.app.ui.theme.DainTheme
import com.duyuni.app.util.AppLanguageManager
import com.duyuni.app.util.AppStringsProvider
import com.duyuni.app.util.DebtErrorResolver
import com.duyuni.app.util.Formatters
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE)
class DebtErrorLocalizationTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val allErrors: List<DebtError> = listOf(
        DebtError.FirstNameEmpty,
        DebtError.DuplicatePhoneNumber,
        DebtError.RecordNotFound,
        DebtError.AmountMustBePositive,
        DebtError.PersonRequired,
        DebtError.AmountBelowAlreadyRepaid,
        DebtError.CannotMoveToArchivedOrDeletedPerson,
        DebtError.TransactionDeleteFailed,
        DebtError.RepaymentAmountMustBePositive,
        DebtError.TransactionNotFound,
        DebtError.RepaymentExceedsRemaining(250.5, "EUR"),
        DebtError.Unexpected("raw detail")
    )

    @Test
    fun allDebtErrorsResolveToLocalizedNonEmptyStringsInArEnFr() {
        val languages = listOf(
            AppLanguageManager.LANG_ARABIC to AppStringsProvider.Arabic,
            AppLanguageManager.LANG_ENGLISH to AppStringsProvider.English,
            AppLanguageManager.LANG_FRENCH to AppStringsProvider.French
        )

        for ((lang, strings) in languages) {
            for (error in allErrors) {
                val resolved = DebtErrorResolver.resolve(DebtException(error), strings, lang)
                assertTrue("Expected non-blank string for $error in $lang", resolved.isNotBlank())
                assertNotEquals("Must not fall back to raw Error for $error in $lang", "Error", resolved)
            }
            val exceeds = DebtErrorResolver.resolve(
                DebtException(DebtError.RepaymentExceedsRemaining(250.5, "EUR")),
                strings,
                lang
            )
            val expectedAmount = Formatters.formatCurrency(250.5, "EUR", lang)
            assertTrue("Expected formatted amount '$expectedAmount' in '$exceeds' ($lang)", exceeds.contains(expectedAmount))
            assertTrue("Arabic/French must not leak English text", lang == AppLanguageManager.LANG_ENGLISH || !exceeds.contains("cannot exceed"))
        }
    }

    @Test
    fun unknownThrowableFallsBackToLocalizedUnexpectedMessage() {
        val raw = IllegalStateException("Some raw English SQL error")
        assertEquals(
            AppStringsProvider.Arabic.debtErrorUnexpected,
            DebtErrorResolver.resolve(raw, AppStringsProvider.Arabic, AppLanguageManager.LANG_ARABIC)
        )
        assertEquals(
            AppStringsProvider.English.debtErrorUnexpected,
            DebtErrorResolver.resolve(raw, AppStringsProvider.English, AppLanguageManager.LANG_ENGLISH)
        )
        assertEquals(
            AppStringsProvider.French.debtErrorUnexpected,
            DebtErrorResolver.resolve(raw, AppStringsProvider.French, AppLanguageManager.LANG_FRENCH)
        )
    }

    @Test
    fun addEditPersonDialogDisplaysExternalErrorAndClearsOnEdit() {
        var clearedCount = 0
        val errMsg = AppStringsProvider.English.debtErrorDuplicatePhone

        composeTestRule.setContent {
            DainTheme {
                AddEditPersonDialog(
                    personToEdit = null,
                    externalError = errMsg,
                    onClearExternalError = { clearedCount++ },
                    onDismiss = {},
                    onSave = { _, _, _, _ -> }
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("person_dialog_error").assertIsDisplayed()
        composeTestRule.onNodeWithTag("first_name_input").performTextInput("A")
        assertTrue(clearedCount >= 1)
    }

    @Test
    fun addEditTransactionDialogDisplaysExternalErrorAndClearsOnEdit() {
        var clearedCount = 0
        val errMsg = AppStringsProvider.English.debtErrorAmountBelowRepaid
        val person = PersonWithBalance(
            person = Person(id = "p1", userId = "u1", firstName = "Karim"),
            totalLentOriginal = 0.0,
            totalBorrowedOriginal = 0.0,
            totalOwedToUser = 0.0,
            totalUserOwes = 0.0,
            netBalance = 0.0,
            activeDebtCount = 0,
            overdueDebtCount = 0
        )

        composeTestRule.setContent {
            DainTheme {
                AddEditTransactionDialog(
                    transactionToEdit = null,
                    peopleList = listOf(person),
                    preselectedPersonId = "p1",
                    externalError = errMsg,
                    onClearExternalError = { clearedCount++ },
                    onDismiss = {},
                    onSave = { _, _, _, _, _, _, _, _, _ -> }
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("transaction_dialog_error").assertIsDisplayed()
        composeTestRule.onNodeWithTag("amount_input").performTextInput("5")
        assertTrue(clearedCount >= 1)
    }

    @Test
    fun recordPaymentDialogDisplaysExternalErrorAndClearsOnEdit() {
        var clearedCount = 0
        val errMsg = DebtErrorResolver.resolve(
            DebtException(DebtError.RepaymentExceedsRemaining(500.0, "DZD")),
            AppStringsProvider.English,
            AppLanguageManager.LANG_ENGLISH
        )
        val tx = DebtTransaction(
            id = "tx1",
            userId = "u1",
            personId = "p1",
            type = TransactionType.LENT,
            amount = 1000.0,
            currencyCode = "DZD"
        )
        val item = TransactionWithRepayments(
            transaction = tx,
            repayments = emptyList(),
            personName = "Karim",
            totalRepaid = 500.0,
            remainingAmount = 500.0,
            computedStatus = DebtStatus.PARTIALLY_PAID,
            dueState = DueState.NO_DUE_DATE
        )

        composeTestRule.setContent {
            DainTheme {
                RecordPaymentDialog(
                    transactionWithRepayments = item,
                    currencyCode = "DZD",
                    externalError = errMsg,
                    onClearExternalError = { clearedCount++ },
                    onDismiss = {},
                    onConfirmPayment = { _, _, _ -> }
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("repayment_dialog_error").assertIsDisplayed()
        composeTestRule.onNodeWithTag("repayment_amount_input").performTextInput("1")
        assertTrue(clearedCount >= 1)
    }
}
