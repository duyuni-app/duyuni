package com.duyuni.app

import androidx.compose.ui.test.assertIsDisplayed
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
}
