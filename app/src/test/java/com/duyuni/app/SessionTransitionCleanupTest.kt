package com.duyuni.app

import androidx.test.core.app.ApplicationProvider
import com.duyuni.app.data.UserSession
import com.duyuni.app.model.DebtTransaction
import com.duyuni.app.model.TransactionType
import com.duyuni.app.model.TransactionWithRepayments
import com.duyuni.app.ui.MainViewModel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SessionTransitionCleanupTest {

    private lateinit var app: DainApplication

    private val userA = UserSession(
        userId = "uid_user_a",
        email = "usera@example.com",
        displayName = "User A",
        isLocalOnly = false,
        isEmailVerified = true
    )

    private val userB = UserSession(
        userId = "uid_user_b",
        email = "userb@example.com",
        displayName = "User B",
        isLocalOnly = false,
        isEmailVerified = true
    )

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        app.appLockStore.clearAll()
        app.appLockManager.unlock()
        app.authManager.setSessionForTesting(null)
    }

    @After
    fun tearDown() {
        app.appLockStore.clearAll()
        app.appLockManager.unlock()
        app.authManager.setSessionForTesting(null)
    }

    @Test
    fun authTransition_userAToUnauthenticated_clearsDialogsSearchSelectionPaymentAndAppLock() = runBlocking {
        app.authManager.setSessionForTesting(userA)
        val viewModel = MainViewModel(app)
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks()

        viewModel.appLockStore.setPin("1234", ownerUid = userA.userId)
        viewModel.appLockManager.lockNow()
        viewModel.refreshAppLockStatus()
        assertTrue(viewModel.appLockEnabled.value)
        assertTrue(viewModel.isAppLocked.value)

        viewModel.openSettingsDialog()
        viewModel.openAuthDialog()
        viewModel.openAddPerson()
        viewModel.openAddTransaction(personId = "p_user_a")
        viewModel.openAppLockRecoveryDialog()
        viewModel.openRecordPayment(
            TransactionWithRepayments(
                transaction = DebtTransaction(
                    id = "tx_user_a",
                    userId = userA.userId,
                    personId = "p_user_a",
                    type = TransactionType.LENT,
                    amount = 500.0
                ),
                personName = "Ali",
                repayments = emptyList(),
                totalRepaid = 0.0,
                remainingAmount = 500.0,
                computedStatus = com.duyuni.app.model.DebtStatus.ACTIVE,
                dueState = com.duyuni.app.model.DueState.NO_DUE_DATE,
                daysDiff = null
            )
        )
        viewModel.setSearchQuery("karim")
        viewModel.setArchivedSearchQuery("old")
        viewModel.selectPerson("p_user_a")
        viewModel.openTransactionFromNotification("tx_user_a")

        // Simulate automatic unauthenticated transition (e.g., AuthStateListener), NOT signOut()
        app.authManager.setSessionForTesting(null)
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks()

        assertFalse(viewModel.showSettingsDialog.value)
        assertFalse(viewModel.showAuthDialog.value)
        assertFalse(viewModel.showAddPersonDialog.value)
        assertFalse(viewModel.showAddTransactionDialog.value)
        assertNull(viewModel.preselectedPersonId.value)
        assertFalse(viewModel.showRecordPaymentDialog.value)
        assertFalse(viewModel.showAppLockRecoveryDialog.value)
        assertEquals("", viewModel.searchQuery.value)
        assertEquals("", viewModel.archivedSearchQuery.value)
        assertNull(viewModel.selectedPersonId.value)
        assertNull(viewModel.pendingNotificationTxId.value)

        assertFalse(viewModel.appLockStore.isEnabled())
        assertNull(viewModel.appLockStore.getOwnerUid())
        assertFalse(viewModel.appLockEnabled.value)
        assertFalse(viewModel.isAppLocked.value)
    }

    @Test
    fun authTransition_userAToUserB_clearsUserAAppLockAndUiState() = runBlocking {
        app.authManager.setSessionForTesting(userA)
        val viewModel = MainViewModel(app)
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks()

        viewModel.appLockStore.setPin("4321", ownerUid = userA.userId)
        viewModel.appLockManager.lockNow()
        viewModel.refreshAppLockStatus()
        viewModel.setSearchQuery("secret_query_a")
        viewModel.selectPerson("p_secret_a")
        viewModel.openSettingsDialog()

        assertTrue(viewModel.appLockEnabled.value)
        assertTrue(viewModel.isAppLocked.value)
        assertEquals(userA.userId, viewModel.appLockStore.getOwnerUid())

        // Direct user switch A -> B
        app.authManager.setSessionForTesting(userB)
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks()

        assertFalse(viewModel.appLockStore.isEnabled())
        assertNull(viewModel.appLockStore.getOwnerUid())
        assertFalse(viewModel.appLockEnabled.value)
        assertFalse(viewModel.isAppLocked.value)
        assertFalse(viewModel.showSettingsDialog.value)
        assertEquals("", viewModel.searchQuery.value)
        assertNull(viewModel.selectedPersonId.value)
    }

    @Test
    fun coldStart_userBDoesNotInheritUserAAppLockPin() = runBlocking {
        app.appLockStore.setPin("5678", ownerUid = userA.userId)
        app.appLockManager.lockNow()
        app.authManager.setSessionForTesting(userB)

        val viewModel = MainViewModel(app)
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks()

        assertFalse(viewModel.appLockStore.isEnabled())
        assertNull(viewModel.appLockStore.getOwnerUid())
        assertFalse(viewModel.appLockEnabled.value)
        assertFalse(viewModel.isAppLocked.value)
    }

    @Test
    fun authTransition_sameUidEmailUpdate_preservesAppLockState() = runBlocking {
        app.authManager.setSessionForTesting(userA)
        val viewModel = MainViewModel(app)
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks()

        viewModel.appLockStore.setPin("1111", ownerUid = userA.userId)
        viewModel.appLockManager.lockNow()
        viewModel.refreshAppLockStatus()
        viewModel.setSearchQuery("keep_me")

        app.authManager.setSessionForTesting(userA.copy(email = "updated@example.com"))
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks()

        assertTrue(viewModel.appLockStore.isEnabled())
        assertEquals(userA.userId, viewModel.appLockStore.getOwnerUid())
        assertTrue(viewModel.appLockEnabled.value)
        assertTrue(viewModel.isAppLocked.value)
        assertEquals("keep_me", viewModel.searchQuery.value)
    }
}
