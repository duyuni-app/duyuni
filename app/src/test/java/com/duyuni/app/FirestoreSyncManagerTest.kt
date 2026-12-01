package com.duyuni.app

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.duyuni.app.data.AppDatabase
import com.duyuni.app.data.FirestoreSyncManager
import com.duyuni.app.data.SyncStatus
import com.duyuni.app.data.SyncTransport
import com.duyuni.app.model.DebtStatus
import com.duyuni.app.model.DebtTransaction
import com.duyuni.app.model.Person
import com.duyuni.app.model.Repayment
import com.duyuni.app.model.TransactionType
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class FirestoreSyncManagerTest {

    private lateinit var context: Context
    private lateinit var db: AppDatabase
    private lateinit var syncManager: FirestoreSyncManager
    private lateinit var fakeTransport: FakeSyncTransport

    private class FakeSyncTransport(
        var remotePeople: List<Person> = emptyList(),
        var remoteTransactions: List<DebtTransaction> = emptyList(),
        var remoteRepayments: List<Repayment> = emptyList()
    ) : SyncTransport {
        val pushedPeople = mutableListOf<Person>()
        val pushedTransactions = mutableListOf<DebtTransaction>()
        val pushedRepayments = mutableListOf<Repayment>()
        var fetchCalled = false

        override suspend fun fetchRemotePeople(userId: String): List<Person> {
            fetchCalled = true
            return remotePeople
        }

        override suspend fun fetchRemoteTransactions(userId: String): List<DebtTransaction> {
            fetchCalled = true
            return remoteTransactions
        }

        override suspend fun fetchRemoteRepayments(userId: String): List<Repayment> {
            fetchCalled = true
            return remoteRepayments
        }

        override suspend fun pushPerson(userId: String, person: Person) {
            pushedPeople.add(person)
        }

        override suspend fun pushTransaction(userId: String, transaction: DebtTransaction) {
            pushedTransactions.add(transaction)
        }

        override suspend fun pushRepayment(userId: String, repayment: Repayment) {
            pushedRepayments.add(repayment)
        }
    }

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        fakeTransport = FakeSyncTransport()
        syncManager = FirestoreSyncManager(context, db).apply {
            testTransport = fakeTransport
        }
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun syncUserData_doesNotOverwriteNewerLocalDataWithOlderRemoteData() = runBlocking {
        val userId = "user_sync_1"
        val localPerson = Person(
            id = "p1",
            userId = userId,
            firstName = "Local Newer",
            createdAt = 1000L,
            updatedAt = 5000L
        )
        val remoteStalePerson = localPerson.copy(
            firstName = "Remote Stale",
            updatedAt = 2000L
        )
        val localTx = DebtTransaction(
            id = "t1",
            userId = userId,
            personId = "p1",
            type = TransactionType.LENT,
            amount = 2500.0,
            createdAt = 1000L,
            updatedAt = 6000L
        )
        val remoteStaleTx = localTx.copy(
            amount = 900.0,
            updatedAt = 3000L
        )

        db.personDao().insertPerson(localPerson)
        db.transactionDao().insertTransaction(localTx)

        fakeTransport.remotePeople = listOf(remoteStalePerson)
        fakeTransport.remoteTransactions = listOf(remoteStaleTx)

        syncManager.syncUserData(userId)

        assertEquals(SyncStatus.SYNCED, syncManager.syncState.value.status)

        val storedPerson = db.personDao().getAllPeopleListDirect(userId).single()
        assertEquals("Local Newer", storedPerson.firstName)
        assertEquals(5000L, storedPerson.updatedAt)

        val storedTx = db.transactionDao().getAllTransactionsListDirect(userId).single()
        assertEquals(2500.0, storedTx.amount, 0.001)
        assertEquals(6000L, storedTx.updatedAt)

        assertEquals(listOf(localPerson), fakeTransport.pushedPeople)
        assertEquals(listOf(localTx), fakeTransport.pushedTransactions)
    }

    @Test
    fun syncUserData_updatesOlderLocalDataFromNewerRemoteAndPushesLocalOnly() = runBlocking {
        val userId = "user_sync_2"
        val localStalePerson = Person(
            id = "p_shared",
            userId = userId,
            firstName = "Old Local",
            updatedAt = 1000L
        )
        val remoteNewerPerson = localStalePerson.copy(
            firstName = "New Remote",
            updatedAt = 4000L
        )
        val localOnlyTx = DebtTransaction(
            id = "t_local_only",
            userId = userId,
            personId = "p_shared",
            type = TransactionType.LENT,
            amount = 700.0,
            updatedAt = 2000L
        )
        val remoteOnlyTx = DebtTransaction(
            id = "t_remote_only",
            userId = userId,
            personId = "p_shared",
            type = TransactionType.BORROWED,
            amount = 1200.0,
            updatedAt = 3500L
        )

        db.personDao().insertPerson(localStalePerson)
        db.transactionDao().insertTransaction(localOnlyTx)

        fakeTransport.remotePeople = listOf(remoteNewerPerson)
        fakeTransport.remoteTransactions = listOf(remoteOnlyTx)

        syncManager.syncUserData(userId)

        assertEquals(SyncStatus.SYNCED, syncManager.syncState.value.status)

        val storedPerson = db.personDao().getAllPeopleListDirect(userId).single()
        assertEquals("New Remote", storedPerson.firstName)
        assertTrue(fakeTransport.pushedPeople.isEmpty())

        val storedTxs = db.transactionDao().getAllTransactionsListDirect(userId).associateBy { it.id }
        assertEquals(2, storedTxs.size)
        assertEquals(1200.0, storedTxs["t_remote_only"]!!.amount, 0.001)
        assertEquals(listOf(localOnlyTx), fakeTransport.pushedTransactions)
    }

    @Test
    fun syncUserData_preservesSoftDeletedLocalItemsOverOlderRemote() = runBlocking {
        val userId = "user_sync_3"
        val deletedLocalPerson = Person(
            id = "p_deleted",
            userId = userId,
            firstName = "Deleted Person",
            updatedAt = 9000L,
            isDeleted = true
        )
        val remoteOlderActivePerson = deletedLocalPerson.copy(
            updatedAt = 4000L,
            isDeleted = false
        )

        db.personDao().insertPerson(deletedLocalPerson)
        fakeTransport.remotePeople = listOf(remoteOlderActivePerson)

        syncManager.syncUserData(userId)

        // Active query must remain empty (not resurrected), tombstone kept & pushed
        assertTrue(db.personDao().getPeopleListDirect(userId).isEmpty())
        val allPeople = db.personDao().getAllPeopleListDirect(userId)
        assertEquals(1, allPeople.size)
        assertTrue(allPeople.single().isDeleted)
        assertEquals(listOf(deletedLocalPerson), fakeTransport.pushedPeople)
    }

    @Test
    fun syncUserData_repaymentsInsertedOnlyWhenMissingLocallyAndLocalOnlyPushed() = runBlocking {
        val userId = "user_sync_4"
        val localRepayment = Repayment(
            id = "r_existing",
            userId = userId,
            transactionId = "tx1",
            personId = "p1",
            amount = 500.0,
            note = "Keep Local",
            createdAt = 1000L
        )
        val remoteDuplicateRepayment = localRepayment.copy(note = "Remote Copy")
        val remoteMissingRepayment = Repayment(
            id = "r_remote_new",
            userId = userId,
            transactionId = "tx1",
            personId = "p1",
            amount = 250.0,
            note = "From Remote",
            createdAt = 2000L
        )
        val localOnlyRepayment = Repayment(
            id = "r_local_only",
            userId = userId,
            transactionId = "tx1",
            personId = "p1",
            amount = 100.0,
            note = "Local Only",
            createdAt = 3000L
        )

        db.repaymentDao().insertRepayment(localRepayment)
        db.repaymentDao().insertRepayment(localOnlyRepayment)
        fakeTransport.remoteRepayments = listOf(remoteDuplicateRepayment, remoteMissingRepayment)

        syncManager.syncUserData(userId)

        val storedRepayments = db.repaymentDao().getRepaymentsListDirect(userId).associateBy { it.id }
        assertEquals(3, storedRepayments.size)
        assertEquals("Keep Local", storedRepayments["r_existing"]?.note)
        assertEquals("From Remote", storedRepayments["r_remote_new"]?.note)
        assertEquals(listOf(localOnlyRepayment), fakeTransport.pushedRepayments)
    }

    @Test
    fun syncUserData_guestOrLocalOnlySkipsRemoteSync() = runBlocking {
        syncManager.syncUserData("guest", isLocalOnly = false)
        assertEquals(SyncStatus.LOCAL_ONLY, syncManager.syncState.value.status)
        assertTrue(!fakeTransport.fetchCalled)

        syncManager.syncUserData("user_1", isLocalOnly = true)
        assertEquals(SyncStatus.LOCAL_ONLY, syncManager.syncState.value.status)
        assertTrue(!fakeTransport.fetchCalled)
    }
}
