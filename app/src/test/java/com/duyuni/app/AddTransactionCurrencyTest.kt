package com.duyuni.app

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.duyuni.app.model.Person
import com.duyuni.app.model.PersonWithBalance
import com.duyuni.app.model.TransactionType
import com.duyuni.app.ui.dialogs.AddEditTransactionDialog
import com.duyuni.app.ui.theme.DainTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(manifest = Config.NONE)
class AddTransactionCurrencyTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private val samplePeople = listOf(
        PersonWithBalance(
            person = Person(id = "p1", userId = "u1", firstName = "Karim"),
            totalLentOriginal = 0.0,
            totalBorrowedOriginal = 0.0,
            totalOwedToUser = 0.0,
            totalUserOwes = 0.0,
            netBalance = 0.0,
            activeDebtCount = 0,
            overdueDebtCount = 0
        )
    )

    @Test
    fun addEditTransactionDialogRendersCurrencyChipsWithDzdDefault() {
        composeTestRule.setContent {
            DainTheme {
                AddEditTransactionDialog(
                    transactionToEdit = null,
                    peopleList = samplePeople,
                    preselectedPersonId = "p1",
                    onDismiss = {},
                    onSave = { _, _, _, _, _, _, _, _, _ -> }
                )
            }
        }

        composeTestRule.waitForIdle()

        // Verify chips exist and are displayed
        composeTestRule.onNodeWithTag("currency_chip_dzd").assertIsDisplayed().assertIsSelected()
        composeTestRule.onNodeWithTag("currency_chip_eur").assertIsDisplayed()
        composeTestRule.onNodeWithTag("currency_chip_usd").assertIsDisplayed()
    }

    @Test
    fun addEditTransactionDialogRendersImportContactButton() {
        composeTestRule.setContent {
            DainTheme {
                AddEditTransactionDialog(
                    transactionToEdit = null,
                    peopleList = samplePeople,
                    preselectedPersonId = "p1",
                    onDismiss = {},
                    onSave = { _, _, _, _, _, _, _, _, _ -> }
                )
            }
        }

        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("import_contact_button").assertIsDisplayed()
    }

    @Test
    fun selectingEurChangesCurrencyAndPassesToOnSave() {
        var savedCurrency: String? = null
        var savedAmount: Double? = null

        composeTestRule.setContent {
            DainTheme {
                AddEditTransactionDialog(
                    transactionToEdit = null,
                    peopleList = samplePeople,
                    preselectedPersonId = "p1",
                    onDismiss = {},
                    onSave = { _, _, _, amount, _, _, _, _, currencyCode ->
                        savedAmount = amount
                        savedCurrency = currencyCode
                    }
                )
            }
        }

        composeTestRule.waitForIdle()

        // Select EUR
        composeTestRule.onNodeWithTag("currency_chip_eur").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("currency_chip_eur").assertIsSelected()

        // Enter valid amount
        composeTestRule.onNodeWithTag("amount_input").performTextInput("150")
        composeTestRule.waitForIdle()

        // Save
        composeTestRule.onNodeWithTag("save_transaction_button").performClick()
        composeTestRule.waitForIdle()

        assertEquals("EUR", savedCurrency)
        assertEquals(150.0, savedAmount ?: 0.0, 0.001)
    }

    @Test
    fun editTransactionWithMissingOwnerShowsErrorAndDisablesSave() {
        var saveCalled = false
        val missingOwnerTx = com.duyuni.app.model.DebtTransaction(
            id = "tx_missing_owner",
            userId = "u1",
            personId = "p_archived_missing",
            type = TransactionType.LENT,
            amount = 500.0
        )

        composeTestRule.setContent {
            DainTheme {
                AddEditTransactionDialog(
                    transactionToEdit = missingOwnerTx,
                    peopleList = samplePeople,
                    onDismiss = {},
                    onSave = { _, _, _, _, _, _, _, _, _ -> saveCalled = true }
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("person_unresolved_error").assertIsDisplayed()
        composeTestRule.onNodeWithTag("save_transaction_button").assertIsNotEnabled()
        composeTestRule.waitForIdle()

        org.junit.Assert.assertFalse("Save must not be invoked when owner is unresolved", saveCalled)
    }

    @Test
    fun editTransactionWithArchivedOwnerIsReadOnlyAndPreservesOwnerId() {
        var savedPersonId: String? = null
        val archivedOwner = PersonWithBalance(
            person = Person(id = "p_arch", userId = "u1", firstName = "Archived User", isArchived = true),
            totalLentOriginal = 0.0,
            totalBorrowedOriginal = 0.0,
            totalOwedToUser = 0.0,
            totalUserOwes = 0.0,
            netBalance = 0.0,
            activeDebtCount = 0,
            overdueDebtCount = 0
        )
        val archivedTx = com.duyuni.app.model.DebtTransaction(
            id = "tx_arch_owner",
            userId = "u1",
            personId = "p_arch",
            type = TransactionType.LENT,
            amount = 500.0
        )

        composeTestRule.setContent {
            DainTheme {
                AddEditTransactionDialog(
                    transactionToEdit = archivedTx,
                    peopleList = listOf(archivedOwner) + samplePeople,
                    onDismiss = {},
                    onSave = { personId, _, _, _, _, _, _, _, _ -> savedPersonId = personId }
                )
            }
        }

        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("person_selector_readonly").assertIsDisplayed()
        composeTestRule.onNodeWithTag("save_transaction_button").performClick()
        composeTestRule.waitForIdle()

        assertEquals("p_arch", savedPersonId)
    }
}
