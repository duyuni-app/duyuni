package com.duyuni.app

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ApplicationProvider
import com.duyuni.app.model.DebtStatus
import com.duyuni.app.model.DebtTransaction
import com.duyuni.app.model.DueState
import com.duyuni.app.model.Person
import com.duyuni.app.model.PersonWithBalance
import com.duyuni.app.model.Repayment
import com.duyuni.app.model.TransactionType
import com.duyuni.app.model.TransactionWithRepayments
import com.duyuni.app.ui.dialogs.RecordPaymentDialog
import com.duyuni.app.ui.screens.ArchivedCustomersScreen
import com.duyuni.app.ui.screens.TransactionDetailCard
import com.duyuni.app.ui.theme.DainTheme
import com.duyuni.app.util.AppPrivacyManager
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PrivacyMaskingTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("dain_privacy_prefs", Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()
        AppPrivacyManager.init(context)
    }

    @Test
    fun archivedCustomersScreen_masksBalanceWhenPrivacyEnabled() {
        AppPrivacyManager.setBalancesHidden(context, true)

        val person = Person(id = "arch_1", userId = "u1", firstName = "Amine", lastName = "Khelif", isArchived = true)
        val pwb = PersonWithBalance(
            person = person,
            totalLentOriginal = 4500.0,
            totalBorrowedOriginal = 0.0,
            totalOwedToUser = 4500.0,
            totalUserOwes = 0.0,
            netBalance = 4500.0,
            activeDebtCount = 1,
            overdueDebtCount = 0
        )

        composeTestRule.setContent {
            DainTheme {
                ArchivedCustomersScreen(
                    archivedPeople = listOf(pwb),
                    searchQuery = "",
                    onSearchQueryChange = {},
                    onBack = {},
                    onRestorePerson = {},
                    onDeletePerson = {}
                )
            }
        }

        composeTestRule.onNodeWithText("******").assertIsDisplayed()
        assertEquals(0, composeTestRule.onAllNodesWithText("4,500", substring = true).fetchSemanticsNodes().size)
    }

    @Test
    fun transactionDetailCard_masksOriginalRemainingAndRepaidAmountsWhenHidden() {
        val tx = DebtTransaction(
            id = "tx_mask_1",
            userId = "u1",
            personId = "p1",
            type = TransactionType.LENT,
            amount = 7500.0,
            currencyCode = "DZD"
        )
        val rep = Repayment(
            id = "rep_1",
            userId = "u1",
            transactionId = tx.id,
            personId = "p1",
            amount = 2500.0
        )
        val twr = TransactionWithRepayments(
            transaction = tx,
            personName = "Amine",
            repayments = listOf(rep),
            totalRepaid = 2500.0,
            remainingAmount = 5000.0,
            computedStatus = DebtStatus.PARTIALLY_PAID,
            dueState = DueState.NO_DUE_DATE
        )

        composeTestRule.setContent {
            DainTheme {
                TransactionDetailCard(
                    txWithRepayments = twr,
                    isBalancesHidden = true,
                    onRecordPayment = {},
                    onEdit = {},
                    onDelete = {}
                )
            }
        }

        assertEquals(0, composeTestRule.onAllNodesWithText("7,500", substring = true).fetchSemanticsNodes().size)
        assertEquals(0, composeTestRule.onAllNodesWithText("5,000", substring = true).fetchSemanticsNodes().size)
        assertEquals(0, composeTestRule.onAllNodesWithText("2,500", substring = true).fetchSemanticsNodes().size)
        assertEquals(3, composeTestRule.onAllNodesWithText("******", substring = true).fetchSemanticsNodes().size)
    }

    @Test
    fun recordPaymentDialog_masksSummaryAmountsWhenPrivacyEnabled() {
        AppPrivacyManager.setBalancesHidden(context, true)

        val tx = DebtTransaction(
            id = "tx_pay_mask",
            userId = "u1",
            personId = "p1",
            type = TransactionType.LENT,
            amount = 9000.0,
            currencyCode = "DZD"
        )
        val twr = TransactionWithRepayments(
            transaction = tx,
            personName = "Amine",
            repayments = emptyList(),
            totalRepaid = 3000.0,
            remainingAmount = 6000.0,
            computedStatus = DebtStatus.PARTIALLY_PAID,
            dueState = DueState.NO_DUE_DATE
        )

        composeTestRule.setContent {
            DainTheme {
                RecordPaymentDialog(
                    transactionWithRepayments = twr,
                    currencyCode = "DZD",
                    onDismiss = {},
                    onConfirmPayment = { _, _, _ -> }
                )
            }
        }

        assertEquals(0, composeTestRule.onAllNodesWithText("9,000", substring = true).fetchSemanticsNodes().size)
        assertEquals(0, composeTestRule.onAllNodesWithText("3,000", substring = true).fetchSemanticsNodes().size)
        assertEquals(0, composeTestRule.onAllNodesWithText("6,000", substring = true).fetchSemanticsNodes().size)
        assertEquals(3, composeTestRule.onAllNodesWithText("******").fetchSemanticsNodes().size)
    }
}
