package com.duyuni.app

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.longClick
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.duyuni.app.data.AppDatabase
import com.duyuni.app.data.AuthManager
import com.duyuni.app.data.DebtRepository
import com.duyuni.app.data.FirestoreSyncManager
import com.duyuni.app.data.SyncState
import com.duyuni.app.data.SyncStatus
import com.duyuni.app.data.UserSession
import com.duyuni.app.model.DebtTransaction
import com.duyuni.app.model.OverallDashboardSummary
import com.duyuni.app.model.Person
import com.duyuni.app.model.TransactionType
import com.duyuni.app.model.PersonWithBalance
import com.duyuni.app.ui.screens.ArchivedCustomersScreen
import com.duyuni.app.ui.screens.HomeScreen
import com.duyuni.app.ui.theme.DainTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TransactionDeletionAndTopBarTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var db: AppDatabase
    private lateinit var repository: DebtRepository

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val syncManager = FirestoreSyncManager(context, db)
        repository = DebtRepository(context, db, syncManager)
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun testTransactionDeletionActuallyDeletesFromRoomDatabase() = runBlocking {
        val person = Person(
            id = "person_100",
            userId = "user_1",
            firstName = "Omar",
            lastName = "Zaid",
            createdAt = System.currentTimeMillis()
        )
        db.personDao().insertPerson(person)

        val tx = DebtTransaction(
            id = "tx_999",
            userId = "user_1",
            personId = "person_100",
            type = TransactionType.LENT,
            amount = 5000.0,
            transactionDate = System.currentTimeMillis()
        )
        db.transactionDao().insertTransaction(tx)

        // Verify transaction exists in Room database before deletion
        val existingTx = db.transactionDao().getTransactionById("tx_999").first()
        assertEquals("tx_999", existingTx?.id)

        // Execute deletion
        val deleteResult = repository.deleteTransaction(transactionId = "tx_999", userId = "user_1")
        assertTrue("Deletion should report success", deleteResult.isSuccess)

        // Verify transaction is excluded from active UI queries while tombstone is preserved for sync
        val afterDeleteTx = db.transactionDao().getTransactionById("tx_999").first()
        assertNull("Transaction must be hidden from active queries", afterDeleteTx)

        val allUserTxs = db.transactionDao().getTransactionsForUser("user_1").first()
        assertTrue("User transactions list must not contain deleted transaction", allUserTxs.isEmpty())

        val syncTxs = db.transactionDao().getAllTransactionsListDirect("user_1")
        assertTrue("Deleted transaction tombstone must remain for sync", syncTxs.any { it.id == "tx_999" && it.isDeleted })

        // Attempting to delete already-deleted transaction should fail
        val secondDelete = repository.deleteTransaction(transactionId = "tx_999", userId = "user_1")
        assertFalse("Deleting non-existent transaction should report failure", secondDelete.isSuccess)
    }

    @Test
    fun testTopAppBarDisplaysCenteredBrandingAndUserProfile() {
        val testSession = UserSession(
            userId = "user_google_1",
            email = "ahmed.duyuni@gmail.com",
            displayName = "Ahmed Duyuni",
            photoUrl = null,
            isLocalOnly = false
        )

        composeTestRule.setContent {
            DainTheme {
                HomeScreen(
                    session = testSession,
                    syncState = SyncState(status = SyncStatus.SYNCED),
                    summary = OverallDashboardSummary(
                        totalOwedToUser = 10000.0,
                        totalUserOwes = 2000.0,
                        netBalance = 8000.0,
                        activeDebtsCount = 1,
                        overdueDebtsCount = 0
                    ),
                    peopleWithBalances = emptyList(),
                    searchQuery = "",
                    onSearchQueryChange = {},
                    onPersonClick = {},
                    onAddPersonClick = {},
                    onRecordLentClick = {},
                    onRecordBorrowedClick = {},
                    onOpenSettingsClick = {},
                    onTransactionClick = {}
                )
            }
        }

        // 1. Verify Top App Bar Application Identity in center
        composeTestRule.onNodeWithTag("duyuni_logo_circular").assertIsDisplayed()
        composeTestRule.onNodeWithText("ديـــوني").assertIsDisplayed()
        composeTestRule.onNodeWithText("Duyuni").assertIsDisplayed()

        // 2. Verify Top App Bar User Profile
        composeTestRule.onNodeWithTag("user_profile_header").assertExists().assertIsDisplayed()
        composeTestRule.onNodeWithTag("topbar_user_photo", useUnmergedTree = true).assertIsDisplayed()

        // 3. Open display name editor from top bar
        composeTestRule.onNodeWithTag("user_profile_header").performClick()
        composeTestRule.onNodeWithTag("edit_display_name_input_topbar").assertIsDisplayed()
        composeTestRule.onNodeWithTag("save_display_name_button_topbar").assertIsDisplayed()
        composeTestRule.onNodeWithTag("cancel_display_name_button_topbar").performClick()
    }

    @Test
    fun testDirectSyncClickCallsSyncActionWithoutOpeningSettings() {
        var syncTriggered = false
        var settingsTriggered = false

        composeTestRule.setContent {
            DainTheme {
                HomeScreen(
                    session = UserSession(
                        userId = "user_google_1",
                        email = "ahmed.duyuni@gmail.com",
                        displayName = "Ahmed Duyuni",
                        photoUrl = null,
                        isLocalOnly = false
                    ),
                    syncState = SyncState(status = SyncStatus.SYNCED),
                    summary = OverallDashboardSummary(
                        totalOwedToUser = 0.0,
                        totalUserOwes = 0.0,
                        netBalance = 0.0,
                        activeDebtsCount = 0,
                        overdueDebtsCount = 0
                    ),
                    peopleWithBalances = emptyList(),
                    searchQuery = "",
                    onSearchQueryChange = {},
                    onPersonClick = {},
                    onAddPersonClick = {},
                    onRecordLentClick = {},
                    onRecordBorrowedClick = {},
                    onOpenSettingsClick = { settingsTriggered = true },
                    onTransactionClick = {},
                    onSyncClick = { syncTriggered = true }
                )
            }
        }

        // Tapping the sync status indicator in the top app bar must trigger onSyncClick directly
        composeTestRule.onNodeWithTag("topbar_sync_indicator").performClick()
        assertTrue("Sync must be triggered directly on tapping the indicator", syncTriggered)
        assertFalse("Settings dialog should not open when tapping sync indicator", settingsTriggered)
    }

    @Test
    fun testPersonDeletionFromRepositoryAndDatabase() = runBlocking {
        val person = Person(
            id = "person_to_delete",
            userId = "user_1",
            firstName = "Samir",
            lastName = "Kaci",
            createdAt = System.currentTimeMillis()
        )
        db.personDao().insertPerson(person)

        val tx = DebtTransaction(
            id = "tx_person_1",
            userId = "user_1",
            personId = "person_to_delete",
            type = TransactionType.LENT,
            amount = 3000.0,
            transactionDate = System.currentTimeMillis()
        )
        db.transactionDao().insertTransaction(tx)

        // Verify person and transactions exist
        assertEquals("Samir", db.personDao().getPersonById("person_to_delete").first()?.firstName)
        assertEquals(1, db.transactionDao().getTransactionsForPerson("person_to_delete").first().size)

        // Delete person via repository
        val deleteRes = repository.deletePerson(personId = "person_to_delete", userId = "user_1")
        assertTrue("deletePerson should report success", deleteRes.isSuccess)

        // Verify person and transaction are excluded from UI queries while tombstones remain for sync
        assertNull("Person must be hidden from UI queries", db.personDao().getPersonById("person_to_delete").first())
        val userPeople = db.personDao().getPeopleForUser("user_1").first()
        assertTrue("User people list must not contain deleted person", userPeople.none { it.id == "person_to_delete" })
        assertTrue("Person tombstone must remain for sync", db.personDao().getAllPeopleListDirect("user_1").any { it.id == "person_to_delete" && it.isDeleted })
        assertTrue("Person transaction tombstone must remain for sync", db.transactionDao().getAllTransactionsListDirect("user_1").any { it.id == "tx_person_1" && it.isDeleted })
    }

    @Test
    @Config(qualifiers = "w411dp-h1000dp")
    fun testPersonCardSelectionAndDeletionCallbacks() {
        var deletedPeople: List<String>? = null
        var selectedToggled = false

        val testPerson = Person(
            id = "cust_123",
            userId = "user_1",
            firstName = "Karim",
            lastName = "Benzema",
            createdAt = System.currentTimeMillis()
        )
        val pwb = com.duyuni.app.model.PersonWithBalance(
            person = testPerson,
            totalLentOriginal = 5000.0,
            totalBorrowedOriginal = 0.0,
            totalOwedToUser = 5000.0,
            totalUserOwes = 0.0,
            netBalance = 5000.0,
            activeDebtCount = 1,
            overdueDebtCount = 0,
            transactions = emptyList()
        )

        composeTestRule.setContent {
            DainTheme {
                HomeScreen(
                    session = UserSession(
                        userId = "user_1",
                        email = "karim@example.com",
                        displayName = "Karim",
                        photoUrl = null,
                        isLocalOnly = false
                    ),
                    syncState = SyncState(status = SyncStatus.SYNCED),
                    summary = OverallDashboardSummary(0.0, 0.0, 0.0, 0, 0),
                    peopleWithBalances = listOf(pwb),
                    searchQuery = "",
                    onSearchQueryChange = {},
                    onPersonClick = {},
                    onAddPersonClick = {},
                    onRecordLentClick = {},
                    onRecordBorrowedClick = {},
                    onOpenSettingsClick = {},
                    onTransactionClick = {},
                    onDeletePeople = { deletedPeople = it }
                )
            }
        }

        // Long press customer card to enter selection mode
        composeTestRule.onNodeWithTag("person_card_cust_123").performTouchInput { longClick() }

        // In selection mode, trash icon is removed, only checkbox is displayed
        composeTestRule.onNodeWithTag("person_delete_icon_cust_123").assertDoesNotExist()
        composeTestRule.onNodeWithTag("person_checkbox_cust_123").assertIsDisplayed()

        // Multi-select bar contains batch delete and batch archive buttons
        composeTestRule.onNodeWithTag("customer_selection_bar", useUnmergedTree = true).assertExists()
        composeTestRule.onNodeWithTag("archive_selected_customers_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("delete_selected_customers_button").assertIsDisplayed().performClick()

        // Confirm batch deletion dialog
        composeTestRule.onNodeWithTag("confirm_delete_people_button").assertIsDisplayed().performClick()
        assertEquals(listOf("cust_123"), deletedPeople)
    }

    @Test
    fun testPersonCardStandaloneCheckboxToggle() {
        var selectedToggled = false

        val testPerson = Person(
            id = "cust_123",
            userId = "user_1",
            firstName = "Karim",
            lastName = "Benzema",
            createdAt = System.currentTimeMillis()
        )
        val pwb = com.duyuni.app.model.PersonWithBalance(
            person = testPerson,
            totalLentOriginal = 5000.0,
            totalBorrowedOriginal = 0.0,
            totalOwedToUser = 5000.0,
            totalUserOwes = 0.0,
            netBalance = 5000.0,
            activeDebtCount = 1,
            overdueDebtCount = 0,
            transactions = emptyList()
        )

        composeTestRule.setContent {
            DainTheme {
                com.duyuni.app.ui.screens.PersonCard(
                    personWithBalance = pwb,
                    isSelectionMode = true,
                    isSelected = true,
                    onToggleSelect = { selectedToggled = true },
                    onLongClick = {},
                    onClick = {}
                )
            }
        }

        // Checkbox is displayed and clickable
        composeTestRule.onNodeWithTag("person_checkbox_cust_123").assertIsDisplayed().performClick()
        assertTrue("onToggleSelect should be called", selectedToggled)
    }

    @Test
    @Config(qualifiers = "w411dp-h1000dp")
    fun testBatchArchiveFromSelectionBar() {
        var archivedPeople: List<String>? = null

        val testPerson = Person(
            id = "cust_123",
            userId = "user_1",
            firstName = "Karim",
            lastName = "Benzema",
            createdAt = System.currentTimeMillis()
        )
        val pwb = com.duyuni.app.model.PersonWithBalance(
            person = testPerson,
            totalLentOriginal = 5000.0,
            totalBorrowedOriginal = 0.0,
            totalOwedToUser = 5000.0,
            totalUserOwes = 0.0,
            netBalance = 5000.0,
            activeDebtCount = 1,
            overdueDebtCount = 0,
            transactions = emptyList()
        )

        composeTestRule.setContent {
            DainTheme {
                HomeScreen(
                    session = UserSession(
                        userId = "user_1",
                        email = "karim@example.com",
                        displayName = "Karim",
                        photoUrl = null,
                        isLocalOnly = false
                    ),
                    syncState = SyncState(status = SyncStatus.SYNCED),
                    summary = OverallDashboardSummary(0.0, 0.0, 0.0, 0, 0),
                    peopleWithBalances = listOf(pwb),
                    searchQuery = "",
                    onSearchQueryChange = {},
                    onPersonClick = {},
                    onAddPersonClick = {},
                    onRecordLentClick = {},
                    onRecordBorrowedClick = {},
                    onOpenSettingsClick = {},
                    onTransactionClick = {},
                    onArchivePeople = { archivedPeople = it }
                )
            }
        }

        // Long press customer card to enter selection mode
        composeTestRule.onNodeWithTag("person_card_cust_123").performTouchInput { longClick() }

        // Click batch archive button
        composeTestRule.onNodeWithTag("archive_selected_customers_button").assertIsDisplayed().performClick()
        composeTestRule.onNodeWithTag("confirm_archive_people_button").assertIsDisplayed().performClick()
        assertEquals(listOf("cust_123"), archivedPeople)
    }

    @Test
    fun testUserDisplayNamePersistenceAcrossRestarts() = runBlocking {
        context.getSharedPreferences("dain_auth_prefs", Context.MODE_PRIVATE).edit().clear().commit()

        val authManager1 = AuthManager(context)
        authManager1.testFirebaseOps = object : AuthManager.FirebaseEmailTestOps {
            override suspend fun signIn(email: String, pass: String): Result<com.google.firebase.auth.FirebaseUser?> = Result.success(null)
            override fun getCurrentEmail(): String = "tester@gmail.com"
            override fun isEmailVerified(): Boolean = true
        }
        val signInRes = authManager1.signInWithEmail("tester@gmail.com", "pass123")
        assertTrue(signInRes.isSuccess)

        // Custom display name updated
        val updateRes = authManager1.updateDisplayName("Farid Benyahia")
        assertTrue(updateRes.isSuccess)
        assertEquals("Farid Benyahia", authManager1.currentSession.value?.displayName)

        // Verify restored on new AuthManager instance (app restart)
        val authManager2 = AuthManager(context)
        assertEquals("Farid Benyahia", authManager2.currentSession.value?.displayName)
    }

    @Test
    fun testHomeScreenSearchBar_canBeFocusedAndTypedInto() {
        var query = ""
        composeTestRule.setContent {
            DainTheme {
                HomeScreen(
                    session = UserSession(
                        userId = "test_user",
                        email = "test@example.com",
                        displayName = "Tester",
                        photoUrl = null,
                        isLocalOnly = false
                    ),
                    syncState = SyncState(status = SyncStatus.SYNCED),
                    summary = OverallDashboardSummary(0.0, 0.0, 0.0, 0, 0),
                    peopleWithBalances = emptyList(),
                    searchQuery = query,
                    onSearchQueryChange = { query = it },
                    onPersonClick = {},
                    onAddPersonClick = {},
                    onRecordLentClick = {},
                    onRecordBorrowedClick = {},
                    onOpenSettingsClick = {},
                    onTransactionClick = {}
                )
            }
        }

        val searchNode = composeTestRule.onNodeWithTag("search_people_input")
        searchNode.assertIsDisplayed()
        searchNode.performClick()
        searchNode.performTextInput("خالد")
        assertEquals("خالد", query)
    }

    @Test
    fun testHomeScreenSearchBar_showsPinnedContainerWhenFocused() {
        var query by mutableStateOf("")
        composeTestRule.setContent {
            DainTheme {
                HomeScreen(
                    session = UserSession(
                        userId = "test_user",
                        email = "test@example.com",
                        displayName = "Tester",
                        photoUrl = null,
                        isLocalOnly = false
                    ),
                    syncState = SyncState(status = SyncStatus.SYNCED),
                    summary = OverallDashboardSummary(0.0, 0.0, 0.0, 0, 0),
                    peopleWithBalances = emptyList(),
                    searchQuery = query,
                    onSearchQueryChange = { query = it },
                    onPersonClick = {},
                    onAddPersonClick = {},
                    onRecordLentClick = {},
                    onRecordBorrowedClick = {},
                    onOpenSettingsClick = {},
                    onTransactionClick = {}
                )
            }
        }

        // In default state: search bar is displayed
        composeTestRule.onNodeWithTag("search_people_input").assertIsDisplayed()

        // Typing into search bar focuses and pins it, collapsing top sections
        composeTestRule.onNodeWithTag("search_people_input").performTextInput("test")
        composeTestRule.waitForIdle()

        // Top financial card is now collapsed/gone from the active view
        composeTestRule.onNodeWithTag("financial_overview_card").assertDoesNotExist()
        // Pinned sticky search bar remains displayed
        composeTestRule.onNodeWithTag("search_people_input").assertIsDisplayed()
        assertEquals("test", query)
    }

    @Test
    fun testHomeScreenSearchBar_clearButtonClearsQuery() {
        var query by mutableStateOf("")
        composeTestRule.setContent {
            DainTheme {
                HomeScreen(
                    session = UserSession(
                        userId = "test_user",
                        email = "test@example.com",
                        displayName = "Tester",
                        photoUrl = null,
                        isLocalOnly = false
                    ),
                    syncState = SyncState(status = SyncStatus.SYNCED),
                    summary = OverallDashboardSummary(0.0, 0.0, 0.0, 0, 0),
                    peopleWithBalances = emptyList(),
                    searchQuery = query,
                    onSearchQueryChange = { query = it },
                    onPersonClick = {},
                    onAddPersonClick = {},
                    onRecordLentClick = {},
                    onRecordBorrowedClick = {},
                    onOpenSettingsClick = {},
                    onTransactionClick = {}
                )
            }
        }

        // Type query to show clear button
        composeTestRule.onNodeWithTag("search_people_input").performTextInput("خالد")
        assertEquals("خالد", query)

        // Clear button should clear query
        composeTestRule.onNodeWithContentDescription("مسح البحث").performClick()
        assertEquals("", query)
    }

    @Test
    fun testHomeScreenTopBar_archiveButtonNavigatesToArchivedScreen() {
        var openArchivedClicked = false
        composeTestRule.setContent {
            DainTheme {
                HomeScreen(
                    session = UserSession(
                        userId = "test_user",
                        email = "test@example.com",
                        displayName = "Tester",
                        photoUrl = null,
                        isLocalOnly = false
                    ),
                    syncState = SyncState(status = SyncStatus.SYNCED),
                    summary = OverallDashboardSummary(0.0, 0.0, 0.0, 0, 0),
                    peopleWithBalances = emptyList(),
                    searchQuery = "",
                    onSearchQueryChange = {},
                    onPersonClick = {},
                    onAddPersonClick = {},
                    onRecordLentClick = {},
                    onRecordBorrowedClick = {},
                    onOpenSettingsClick = {},
                    onTransactionClick = {},
                    onOpenArchivedClick = { openArchivedClicked = true }
                )
            }
        }

        val archiveButton = composeTestRule.onNodeWithTag("home_archived_customers_button")
        archiveButton.assertIsDisplayed()
        archiveButton.performClick()
        assertTrue(openArchivedClicked)
    }

    @Test
    fun testArchivedCustomersScreen_emptyStateAndBackNavigation() {
        var backClicked = false
        var searchQuery = ""

        composeTestRule.setContent {
            DainTheme {
                ArchivedCustomersScreen(
                    archivedPeople = emptyList(),
                    searchQuery = searchQuery,
                    onSearchQueryChange = { searchQuery = it },
                    onBack = { backClicked = true },
                    onRestorePerson = {},
                    onDeletePerson = {}
                )
            }
        }

        composeTestRule.onNodeWithTag("archived_customers_empty_state").assertIsDisplayed()
        composeTestRule.onNodeWithTag("archived_search_input").assertIsDisplayed()
        composeTestRule.onNodeWithTag("archived_customers_back_button").assertIsDisplayed().performClick()
        assertTrue(backClicked)
    }

    @Test
    fun testArchivedCustomersScreen_restoreAndDeleteCallbacks() {
        var restoredPersonId: String? = null
        var deletedPersonId: String? = null
        var currentSearch = ""

        val archivedPerson = Person(
            id = "archived_cust_1",
            userId = "user_1",
            firstName = "Samir",
            lastName = "Nasri",
            isArchived = true,
            createdAt = System.currentTimeMillis()
        )
        val pwb = PersonWithBalance(
            person = archivedPerson,
            totalLentOriginal = 1000.0,
            totalBorrowedOriginal = 0.0,
            totalOwedToUser = 1000.0,
            totalUserOwes = 0.0,
            netBalance = 1000.0,
            activeDebtCount = 1,
            overdueDebtCount = 0,
            transactions = emptyList()
        )

        composeTestRule.setContent {
            DainTheme {
                ArchivedCustomersScreen(
                    archivedPeople = listOf(pwb),
                    searchQuery = currentSearch,
                    onSearchQueryChange = { currentSearch = it },
                    onBack = {},
                    onRestorePerson = { restoredPersonId = it },
                    onDeletePerson = { deletedPersonId = it }
                )
            }
        }

        // Search input
        composeTestRule.onNodeWithTag("archived_search_input").performTextInput("Samir")
        assertEquals("Samir", currentSearch)

        // Restore action
        val restoreButton = composeTestRule.onNodeWithTag("restore_person_archived_cust_1")
        restoreButton.assertIsDisplayed().performClick()
        composeTestRule.onNodeWithTag("confirm_restore_person_button").assertIsDisplayed().performClick()
        assertEquals("archived_cust_1", restoredPersonId)

        // Permanent delete action
        val deleteButton = composeTestRule.onNodeWithTag("permanent_delete_person_archived_cust_1")
        deleteButton.assertIsDisplayed().performClick()
        composeTestRule.onNodeWithTag("confirm_permanent_delete_person_button").assertIsDisplayed().performClick()
        assertEquals("archived_cust_1", deletedPersonId)
    }
}
