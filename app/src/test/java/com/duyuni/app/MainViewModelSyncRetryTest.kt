package com.duyuni.app

import android.content.Context
import android.net.ConnectivityManager
import androidx.test.core.app.ApplicationProvider
import com.duyuni.app.data.RemoteFetchResult
import com.duyuni.app.data.SyncMessage
import com.duyuni.app.data.SyncStatus
import com.duyuni.app.data.SyncTransport
import com.duyuni.app.data.UserSession
import com.duyuni.app.model.DebtTransaction
import com.duyuni.app.model.Person
import com.duyuni.app.model.Repayment
import com.duyuni.app.ui.MainViewModel
import com.duyuni.app.util.AppLanguageManager
import com.duyuni.app.util.AppStringsProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MainViewModelSyncRetryTest {

    private lateinit var app: DainApplication
    private lateinit var viewModel: MainViewModel
    private lateinit var fakeTransport: FakeSyncTransport

    private class FakeSyncTransport : SyncTransport {
        var shouldFailPush = false
        var fetchException: Exception? = null
        var fetchCalls = 0
        var pushPeopleCalls = 0

        override suspend fun fetchRemotePeople(
            userId: String,
            sinceServerTimeMs: Long
        ): RemoteFetchResult<Person> {
            fetchCalls++
            fetchException?.let { throw it }
            return RemoteFetchResult(emptyList(), 1000L)
        }

        override suspend fun fetchRemoteTransactions(
            userId: String,
            sinceServerTimeMs: Long
        ): RemoteFetchResult<DebtTransaction> = RemoteFetchResult(emptyList(), 1000L)

        override suspend fun fetchRemoteRepayments(
            userId: String,
            sinceServerTimeMs: Long
        ): RemoteFetchResult<Repayment> = RemoteFetchResult(emptyList(), 1000L)

        override suspend fun pushPeopleBatch(userId: String, people: List<Person>): Boolean {
            pushPeopleCalls++
            return !shouldFailPush
        }

        override suspend fun pushTransactionsBatch(
            userId: String,
            transactions: List<DebtTransaction>
        ): Boolean = !shouldFailPush

        override suspend fun pushRepaymentsBatch(
            userId: String,
            repayments: List<Repayment>
        ): Boolean = !shouldFailPush
    }

    @Before
    fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        AppLanguageManager.setLanguage(app, AppLanguageManager.LANG_ENGLISH)
        fakeTransport = FakeSyncTransport()
        app.syncManager.clearSyncCursorForTesting("uid_retry_test")
        app.syncManager.testTransport = fakeTransport

        viewModel = MainViewModel(app)
        viewModel.connectivityDebounceMs = 50L
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks()
    }

    @After
    fun tearDown() {
        app.syncManager.testTransport = null
    }

    @Test
    fun networkCallbackIsRegisteredOnInit() {
        val cm = app.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val callbacks = shadowOf(cm).networkCallbacks
        assertTrue("Expected MainViewModel to register a NetworkCallback", callbacks.isNotEmpty())
    }

    @Test
    fun syncNow_emitsDeferredSnackbarWhenPushTimesOut(): Unit = runBlocking {
        val session = UserSession(
            userId = "uid_retry_test",
            email = "retry@example.com",
            displayName = "Retry User",
            isLocalOnly = false,
            isEmailVerified = true
        )
        app.authManager.setSessionForTesting(session)

        val dirtyPerson = Person(
            id = "p_deferred_test",
            userId = session.userId,
            firstName = "Ali",
            lastName = "",
            phoneNumber = "",
            notes = "",
            createdAt = 1000L,
            updatedAt = 2000L,
            isDeleted = false,
            isDirty = true
        )
        app.database.personDao().insertPerson(dirtyPerson)

        fakeTransport.shouldFailPush = true

        val eventsDeferred = async(Dispatchers.Unconfined) {
            viewModel.snackbarEvent.take(1).toList()
        }

        viewModel.syncNow()
        val deadline = System.currentTimeMillis() + 5000L
        while (System.currentTimeMillis() < deadline && !eventsDeferred.isCompleted) {
            ShadowLooper.runUiThreadTasksIncludingDelayedTasks()
            kotlinx.coroutines.delay(25)
        }

        val events = withTimeout(2000L) { eventsDeferred.await() }
        assertEquals(SyncStatus.LOCAL_ONLY, viewModel.syncState.value.status)
        assertTrue(viewModel.syncState.value.message is SyncMessage.DeferredTimeout)
        assertEquals(
            listOf(AppStringsProvider.English.snackbarSyncDeferredRetry),
            events
        )

        app.database.personDao().hardDeletePerson("p_deferred_test")
    }

    @Test
    fun connectivityRestored_retriesSyncWhenInDeferredTimeoutState(): Unit = runBlocking {
        val session = UserSession(
            userId = "uid_retry_test",
            email = "retry@example.com",
            displayName = "Retry User",
            isLocalOnly = false,
            isEmailVerified = true
        )
        app.authManager.setSessionForTesting(session)

        val dirtyPerson = Person(
            id = "p_connectivity_retry",
            userId = session.userId,
            firstName = "Omar",
            lastName = "",
            phoneNumber = "",
            notes = "",
            createdAt = 1000L,
            updatedAt = 2000L,
            isDeleted = false,
            isDirty = true
        )
        app.database.personDao().insertPerson(dirtyPerson)

        fakeTransport.shouldFailPush = true
        val step1Events = async(Dispatchers.Unconfined) {
            viewModel.snackbarEvent.take(1).toList()
        }
        viewModel.syncNow()
        val firstDeadline = System.currentTimeMillis() + 5000L
        while (System.currentTimeMillis() < firstDeadline && !step1Events.isCompleted) {
            ShadowLooper.runUiThreadTasksIncludingDelayedTasks()
            kotlinx.coroutines.delay(25)
        }
        assertEquals(listOf(AppStringsProvider.English.snackbarSyncDeferredRetry), withTimeout(2000L) { step1Events.await() })
        assertTrue(viewModel.syncState.value.message is SyncMessage.DeferredTimeout)

        fakeTransport.shouldFailPush = false
        val emittedSnackbars = mutableListOf<String>()
        val collectJob = async(Dispatchers.Unconfined) {
            viewModel.snackbarEvent.collect { emittedSnackbars.add(it) }
        }

        viewModel.onConnectivityRestored()
        val secondDeadline = System.currentTimeMillis() + 5000L
        while (System.currentTimeMillis() < secondDeadline && viewModel.syncState.value.status != SyncStatus.SYNCED) {
            ShadowLooper.runUiThreadTasksIncludingDelayedTasks()
            kotlinx.coroutines.delay(25)
        }
        // Allow any trailing emissions to settle
        kotlinx.coroutines.delay(100)
        collectJob.cancel()

        assertEquals(SyncStatus.SYNCED, viewModel.syncState.value.status)
        assertEquals(SyncMessage.Synced, viewModel.syncState.value.message)
        assertTrue("Expected silent background retry without snackbar, got: $emittedSnackbars", emittedSnackbars.isEmpty())

        app.database.personDao().hardDeletePerson("p_connectivity_retry")
    }

    @Test
    fun connectivityRestored_skipsSyncForGuestSession() = runBlocking {
        app.authManager.enterGuestMode()
        val callsBefore = fakeTransport.fetchCalls

        viewModel.onConnectivityRestored()
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks()
        kotlinx.coroutines.delay(150)
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks()

        assertEquals(callsBefore, fakeTransport.fetchCalls)
    }

    @Test
    fun connectivityRestored_skipsSyncWhenAppIsLocked(): Unit = runBlocking {
        val session = UserSession(
            userId = "uid_retry_test",
            email = "retry@example.com",
            displayName = "Retry User",
            isLocalOnly = false,
            isEmailVerified = true
        )
        app.authManager.setSessionForTesting(session)
        fakeTransport.fetchException = java.io.IOException("Offline")
        viewModel.syncNow()
        val errDeadline = System.currentTimeMillis() + 5000L
        while (System.currentTimeMillis() < errDeadline && viewModel.syncState.value.status != SyncStatus.ERROR) {
            ShadowLooper.runUiThreadTasksIncludingDelayedTasks()
            kotlinx.coroutines.delay(25)
        }
        assertEquals(SyncStatus.ERROR, viewModel.syncState.value.status)
        assertTrue((viewModel.syncState.value.message as? SyncMessage.Error)?.isRetryable == true)

        app.appLockManager.lockNow()
        val callsBefore = fakeTransport.fetchCalls
        fakeTransport.fetchException = null

        viewModel.onConnectivityRestored()
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks()
        kotlinx.coroutines.delay(150)
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks()

        assertEquals(callsBefore, fakeTransport.fetchCalls)
        app.appLockManager.disableForGuest()
    }

    @Test
    fun connectivityRestored_debouncesDuplicateCallbacksAndRetriesRetryableError(): Unit = runBlocking {
        val session = UserSession(
            userId = "uid_retry_test",
            email = "retry@example.com",
            displayName = "Retry User",
            isLocalOnly = false,
            isEmailVerified = true
        )
        app.authManager.setSessionForTesting(session)
        app.appLockManager.disableForGuest()

        fakeTransport.fetchException = java.io.IOException("Transient network drop")
        viewModel.syncNow()
        val errDeadline = System.currentTimeMillis() + 5000L
        while (System.currentTimeMillis() < errDeadline && viewModel.syncState.value.status != SyncStatus.ERROR) {
            ShadowLooper.runUiThreadTasksIncludingDelayedTasks()
            kotlinx.coroutines.delay(25)
        }
        assertTrue((viewModel.syncState.value.message as? SyncMessage.Error)?.isRetryable == true)

        fakeTransport.fetchException = null
        val callsBefore = fakeTransport.fetchCalls

        viewModel.onConnectivityRestored()
        viewModel.onConnectivityRestored()
        val okDeadline = System.currentTimeMillis() + 5000L
        while (System.currentTimeMillis() < okDeadline && viewModel.syncState.value.status != SyncStatus.SYNCED) {
            ShadowLooper.runUiThreadTasksIncludingDelayedTasks()
            kotlinx.coroutines.delay(25)
        }
        kotlinx.coroutines.delay(150)

        assertEquals(SyncStatus.SYNCED, viewModel.syncState.value.status)
        assertEquals("Expected debounced single retry fetch", callsBefore + 1, fakeTransport.fetchCalls)
    }

    @Test
    fun connectivityRestored_doesNotRetryNonRetryableError(): Unit = runBlocking {
        val session = UserSession(
            userId = "uid_retry_test",
            email = "retry@example.com",
            displayName = "Retry User",
            isLocalOnly = false,
            isEmailVerified = true
        )
        app.authManager.setSessionForTesting(session)
        app.appLockManager.disableForGuest()

        fakeTransport.fetchException = IllegalStateException("Schema mismatch")
        viewModel.syncNow()
        val errDeadline = System.currentTimeMillis() + 5000L
        while (System.currentTimeMillis() < errDeadline && viewModel.syncState.value.status != SyncStatus.ERROR) {
            ShadowLooper.runUiThreadTasksIncludingDelayedTasks()
            kotlinx.coroutines.delay(25)
        }
        assertTrue((viewModel.syncState.value.message as? SyncMessage.Error)?.isRetryable == false)

        fakeTransport.fetchException = null
        val callsBefore = fakeTransport.fetchCalls

        viewModel.onConnectivityRestored()
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks()
        kotlinx.coroutines.delay(150)
        ShadowLooper.runUiThreadTasksIncludingDelayedTasks()

        assertEquals(callsBefore, fakeTransport.fetchCalls)
    }
}
