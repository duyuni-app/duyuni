package com.duyuni.app

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import com.duyuni.app.model.CurrencyBalance
import com.duyuni.app.model.DebtStatus
import com.duyuni.app.model.DebtTransaction
import com.duyuni.app.model.DueState
import com.duyuni.app.model.Person
import com.duyuni.app.model.PersonWithBalance
import com.duyuni.app.model.Repayment
import com.duyuni.app.model.TransactionType
import com.duyuni.app.model.TransactionWithRepayments
import com.duyuni.app.ui.dialogs.RecordPaymentDialog
import com.duyuni.app.ui.screens.PersonDetailScreen
import com.duyuni.app.ui.theme.DainTheme
import com.duyuni.app.util.AppLanguageManager
import com.duyuni.app.util.Formatters
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE)
class CurrencyDisplayTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun recordPaymentDialogDisplaysCorrectCurrencySymbol() {
        val tx = DebtTransaction(
            id = "tx_eur_1",
            userId = "u1",
            personId = "p1",
            type = TransactionType.LENT,
            amount = 150.0,
            currencyCode = "EUR",
            transactionDate = 1700000000000L
        )
        val repayments = listOf(
            Repayment(
                id = "rep_1",
                userId = "u1",
                transactionId = "tx_eur_1",
                personId = "p1",
                amount = 50.0,
                repaymentDate = 1700050000000L
            )
        )
        val tw = TransactionWithRepayments(
            transaction = tx,
            personName = "Salim",
            repayments = repayments,
            totalRepaid = 50.0,
            remainingAmount = 100.0,
            computedStatus = DebtStatus.PARTIALLY_PAID,
            dueState = DueState.NO_DUE_DATE,
            daysDiff = 0
        )

        composeTestRule.setContent {
            DainTheme {
                RecordPaymentDialog(
                    transactionWithRepayments = tw,
                    currencyCode = tx.currencyCode,
                    onDismiss = {},
                    onConfirmPayment = { _, _, _ -> }
                )
            }
        }

        composeTestRule.waitForIdle()

        val expectedOriginal = Formatters.formatCurrency(150.0, "EUR")
        val expectedRepaid = Formatters.formatCurrency(50.0, "EUR")
        val expectedRemaining = Formatters.formatCurrency(100.0, "EUR")

        composeTestRule.onNodeWithText(expectedOriginal).assertIsDisplayed()
        composeTestRule.onNodeWithText(expectedRepaid).assertIsDisplayed()
        composeTestRule.onNodeWithText(expectedRemaining).assertIsDisplayed()
    }

    @Test
    fun personDetailScreenDisplaysEurForEurTransactionAndBalance() {
        val person = Person(id = "p1", userId = "u1", firstName = "Yacine")
        val tx = DebtTransaction(
            id = "tx_eur_2",
            userId = "u1",
            personId = "p1",
            type = TransactionType.LENT,
            amount = 250.0,
            currencyCode = "EUR",
            transactionDate = 1700000000000L
        )
        val tw = TransactionWithRepayments(
            transaction = tx,
            personName = "Yacine",
            repayments = emptyList(),
            totalRepaid = 0.0,
            remainingAmount = 250.0,
            computedStatus = DebtStatus.ACTIVE,
            dueState = DueState.NO_DUE_DATE,
            daysDiff = 0
        )
        val pwb = PersonWithBalance(
            person = person,
            totalLentOriginal = 0.0,
            totalBorrowedOriginal = 0.0,
            totalOwedToUser = 0.0,
            totalUserOwes = 0.0,
            netBalance = 0.0,
            activeDebtCount = 1,
            overdueDebtCount = 0,
            transactions = listOf(tw),
            balancesByCurrency = listOf(
                CurrencyBalance(
                    currencyCode = "EUR",
                    totalOwedToUser = 250.0,
                    totalUserOwes = 0.0,
                    netBalance = 250.0
                )
            )
        )

        composeTestRule.setContent {
            DainTheme {
                PersonDetailScreen(
                    personWithBalance = pwb,
                    onBack = {},
                    onAddTransaction = {},
                    onEditTransaction = {},
                    onDeleteTransaction = {},
                    onRecordPayment = {},
                    onEditPerson = {},
                    onDeletePerson = {}
                )
            }
        }

        composeTestRule.waitForIdle()

        val expectedAmount = Formatters.formatCurrency(250.0, "EUR")
        // Both the card and hero balance should show the EUR formatted amount
        composeTestRule.onNodeWithText("+ $expectedAmount").assertIsDisplayed()
    }

    @Test
    fun formatCurrencyOutputsExpectedSymbolsAcrossLanguages() {
        assertEquals("100 دج", Formatters.formatCurrency(100.0, "DZD", AppLanguageManager.LANG_ARABIC))
        assertEquals("100 DZD", Formatters.formatCurrency(100.0, "DZD", AppLanguageManager.LANG_ENGLISH))
        assertEquals("100 €", Formatters.formatCurrency(100.0, "EUR", AppLanguageManager.LANG_ARABIC))
        assertEquals("100 €", Formatters.formatCurrency(100.0, "EUR", AppLanguageManager.LANG_ENGLISH))
        assertEquals("100 $", Formatters.formatCurrency(100.0, "USD", AppLanguageManager.LANG_ARABIC))
        assertEquals("100 $", Formatters.formatCurrency(100.0, "USD", AppLanguageManager.LANG_ENGLISH))
    }

    @Test
    fun recordPaymentDialog_whenOverpaid_displaysOverpaidIndicatorInsteadOfNegativeRemaining() {
        val tx = DebtTransaction(
            id = "tx_overpaid_ui",
            userId = "u1",
            personId = "p1",
            type = TransactionType.LENT,
            amount = 100.0,
            currencyCode = "EUR",
            transactionDate = 1700000000000L
        )
        val tw = TransactionWithRepayments(
            transaction = tx,
            personName = "Salim",
            repayments = emptyList(),
            totalRepaid = 150.0,
            remainingAmount = -50.0,
            computedStatus = DebtStatus.PAID,
            dueState = DueState.PAID,
            daysDiff = 0
        )

        composeTestRule.setContent {
            DainTheme {
                RecordPaymentDialog(
                    transactionWithRepayments = tw,
                    currencyCode = tx.currencyCode,
                    onDismiss = {},
                    onConfirmPayment = { _, _, _ -> }
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("overpaid_indicator").assertIsDisplayed()
        assertEquals(0, composeTestRule.onAllNodesWithText("-50", substring = true).fetchSemanticsNodes().size)
    }
}
