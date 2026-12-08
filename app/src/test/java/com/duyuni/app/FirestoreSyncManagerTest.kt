package com.duyuni.app

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.duyuni.app.data.AppDatabase
import com.duyuni.app.data.DebtRepository
import com.duyuni.app.data.FirestoreSyncManager
import com.duyuni.app.data.RemoteFetchResult
import com.duyuni.app.data.SyncMessage
import com.duyuni.app.data.SyncState
import com.duyuni.app.data.SyncStatus
import com.duyuni.app.data.SyncTransport
import com.duyuni.app.model.DebtStatus
import com.duyuni.app.model.DebtTransaction
import com.duyuni.app.model.Person
import com.duyuni.app.model.Repayment
import com.duyuni.app.model.TransactionType
import com.duyuni.app.util.AppStringsProvider
import com.duyuni.app.util.TrustedClock
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.IOException
import java.util.concurrent.atomic.AtomicInteger

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class FirestoreSyncManagerTest {

    private lateinit var context: Context
    private lateinit var db: AppDatabase
    private lateinit var syncManager: FirestoreSyncManager
    private lateinit var fakeTransport: FakeSyncTransport

    private class FakeSyncTransport(
        var serverTimeMillis: Long? = null,
        var remotePeople: List<Person> = emptyList(),
        var remoteTransactions: List<DebtTransaction> = emptyList(),
        var remoteRepayments: List<Repayment> = emptyList()
    ) : SyncTransport {
        val remoteServerTimes = mutableMapOf<String, Long>()
        val pushedPeople = mutableListOf<Person>()
        val pushedTransactions = mutableListOf<DebtTransaction>()
        val pushedRepayments = mutableListOf<Repayment>()
        val pushedPeopleBatchSizes = mutableListOf<Int>()
        val pushedTransactionsBatchSizes = mutableListOf<Int>()
        val pushedRepaymentsBatchSizes = mutableListOf<Int>()
        val sincePeopleHistory = mutableListOf<Long>()
        val sinceTransactionsHistory = mutableListOf<Long>()
        val sinceRepaymentsHistory = mutableListOf<Long>()
        var failPushForId: String? = null
        var timeoutPushForId: String? = null
        var failFetchException: Exception? = null
        var onBeforePushPeopleBatch: (suspend (List<Person>) -> Unit)? = null
        var onBeforePushTransactionsBatch: (suspend (List<DebtTransaction>) -> Unit)? = null
        var onBeforePushRepaymentsBatch: (suspend (List<Repayment>) -> Unit)? = null
        var fetchDelayMs: Long = 0L
        val concurrentSyncCount = AtomicInteger(0)
        var maxObservedConcurrentSync = 0
        var fetchCalled = false

        override suspend fun fetchServerTimeMillis(userId: String): Long? {
            return serverTimeMillis
        }

        override suspend fun fetchRemotePeople(
            userId: String,
            sinceServerTimeMs: Long
        ): RemoteFetchResult<Person> {
            val active = concurrentSyncCount.incrementAndGet()
            if (active > maxObservedConcurrentSync) maxObservedConcurrentSync = active
            try {
                if (fetchDelayMs > 0L) delay(fetchDelayMs)
                failFetchException?.let { throw it }
                fetchCalled = true
                sincePeopleHistory.add(sinceServerTimeMs)
                val filtered = filterIncremental(remotePeople, { it.id }, sinceServerTimeMs)
                val maxTime = filtered.mapNotNull { remoteServerTimes[it.id] }.maxOrNull() ?: 0L
                return RemoteFetchResult(filtered, maxTime)
            } finally {
                concurrentSyncCount.decrementAndGet()
            }
        }

        override suspend fun fetchRemoteTransactions(
            userId: String,
            sinceServerTimeMs: Long
        ): RemoteFetchResult<DebtTransaction> {
            failFetchException?.let { throw it }
            fetchCalled = true
            sinceTransactionsHistory.add(sinceServerTimeMs)
            val filtered = filterIncremental(remoteTransactions, { it.id }, sinceServerTimeMs)
            val maxTime = filtered.mapNotNull { remoteServerTimes[it.id] }.maxOrNull() ?: 0L
            return RemoteFetchResult(filtered, maxTime)
        }

        override suspend fun fetchRemoteRepayments(
            userId: String,
            sinceServerTimeMs: Long
        ): RemoteFetchResult<Repayment> {
            failFetchException?.let { throw it }
            fetchCalled = true
            sinceRepaymentsHistory.add(sinceServerTimeMs)
            val filtered = filterIncremental(remoteRepayments, { it.id }, sinceServerTimeMs)
            val maxTime = filtered.mapNotNull { remoteServerTimes[it.id] }.maxOrNull() ?: 0L
            return RemoteFetchResult(filtered, maxTime)
        }

        private fun <T> filterIncremental(
            items: List<T>,
            idOf: (T) -> String,
            sinceServerTimeMs: Long
        ): List<T> {
            if (sinceServerTimeMs <= 0L) return items
            return items.filter { item ->
                val st = remoteServerTimes[idOf(item)]
                st == null || st >= sinceServerTimeMs
            }
        }

        override suspend fun pushPeopleBatch(userId: String, people: List<Person>): Boolean {
            onBeforePushPeopleBatch?.invoke(people)
            if (people.any { it.id == timeoutPushForId }) return false
            val failing = people.firstOrNull { it.id == failPushForId }
            if (failing != null) throw IOException("Simulated batch push failure for ${failing.id}")
            pushedPeopleBatchSizes.add(people.size)
            pushedPeople.addAll(people)
            val updatedRemote = remotePeople.toMutableList()
            for (person in people) {
                val clean = person.copy(isDirty = false)
                val existingIdx = updatedRemote.indexOfFirst { it.id == person.id }
                if (existingIdx >= 0) updatedRemote[existingIdx] = clean else updatedRemote.add(clean)
            }
            remotePeople = updatedRemote
            return true
        }

        override suspend fun pushTransactionsBatch(userId: String, transactions: List<DebtTransaction>): Boolean {
            onBeforePushTransactionsBatch?.invoke(transactions)
            if (transactions.any { it.id == timeoutPushForId }) return false
            val failing = transactions.firstOrNull { it.id == failPushForId }
            if (failing != null) throw IOException("Simulated batch push failure for ${failing.id}")
            pushedTransactionsBatchSizes.add(transactions.size)
            pushedTransactions.addAll(transactions)
            val updatedRemote = remoteTransactions.toMutableList()
            for (tx in transactions) {
                val clean = tx.copy(isDirty = false)
                val existingIdx = updatedRemote.indexOfFirst { it.id == tx.id }
                if (existingIdx >= 0) updatedRemote[existingIdx] = clean else updatedRemote.add(clean)
            }
            remoteTransactions = updatedRemote
            return true
        }

        override suspend fun pushRepaymentsBatch(userId: String, repayments: List<Repayment>): Boolean {
            onBeforePushRepaymentsBatch?.invoke(repayments)
            if (repayments.any { it.id == timeoutPushForId }) return false
            val failing = repayments.firstOrNull { it.id == failPushForId }
            if (failing != null) throw IOException("Simulated batch push failure for ${failing.id}")
            pushedRepaymentsBatchSizes.add(repayments.size)
            pushedRepayments.addAll(repayments)
            val updatedRemote = remoteRepayments.toMutableList()
            for (repayment in repayments) {
                val clean = repayment.copy(isDirty = false)
                val existingIdx = updatedRemote.indexOfFirst { it.id == repayment.id }
                if (existingIdx >= 0) updatedRemote[existingIdx] = clean else updatedRemote.add(clean)
            }
            remoteRepayments = updatedRemote
            return true
        }
    }

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        TrustedClock.clearForTesting(context)
        context.getSharedPreferences("sync_cursor_prefs", Context.MODE_PRIVATE).edit().clear().commit()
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
        TrustedClock.clearForTesting(context)
        context.getSharedPreferences("sync_cursor_prefs", Context.MODE_PRIVATE).edit().clear().commit()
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
        assertFalse(storedPerson.isDirty)

        val storedTx = db.transactionDao().getAllTransactionsListDirect(userId).single()
        assertEquals(2500.0, storedTx.amount, 0.001)
        assertEquals(6000L, storedTx.updatedAt)
        assertFalse(storedTx.isDirty)

        assertEquals(listOf(localPerson.copy(isDirty = true)), fakeTransport.pushedPeople)
        assertEquals(listOf(localTx.copy(isDirty = true)), fakeTransport.pushedTransactions)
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
        assertFalse(storedPerson.isDirty)
        assertTrue(fakeTransport.pushedPeople.isEmpty())

        val storedTxs = db.transactionDao().getAllTransactionsListDirect(userId).associateBy { it.id }
        assertEquals(2, storedTxs.size)
        assertEquals(1200.0, storedTxs["t_remote_only"]!!.amount, 0.001)
        assertFalse(storedTxs["t_remote_only"]!!.isDirty)
        assertFalse(storedTxs["t_local_only"]!!.isDirty)
        assertEquals(listOf(localOnlyTx.copy(isDirty = true)), fakeTransport.pushedTransactions)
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

        // Active query must remain empty (not resurrected), tombstone kept & pushed, dirty cleared
        assertTrue(db.personDao().getPeopleListDirect(userId).isEmpty())
        val allPeople = db.personDao().getAllPeopleListDirect(userId)
        assertEquals(1, allPeople.size)
        assertTrue(allPeople.single().isDeleted)
        assertFalse(allPeople.single().isDirty)
        assertEquals(listOf(deletedLocalPerson.copy(isDirty = true)), fakeTransport.pushedPeople)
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

        // r_existing is already clean/synced locally; r_local_only is a new unsynced local write
        db.repaymentDao().insertSyncedRepayments(listOf(localRepayment))
        db.repaymentDao().insertRepayment(localOnlyRepayment)
        fakeTransport.remoteRepayments = listOf(remoteDuplicateRepayment, remoteMissingRepayment)

        syncManager.syncUserData(userId)

        val storedRepayments = db.repaymentDao().getRepaymentsListDirect(userId).associateBy { it.id }
        assertEquals(3, storedRepayments.size)
        assertEquals("Keep Local", storedRepayments["r_existing"]?.note)
        assertEquals("From Remote", storedRepayments["r_remote_new"]?.note)
        assertFalse(storedRepayments["r_remote_new"]!!.isDirty)
        assertFalse(storedRepayments["r_local_only"]!!.isDirty)
        assertEquals(listOf(localOnlyRepayment.copy(isDirty = true)), fakeTransport.pushedRepayments)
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

    @Test
    fun syncUserData_repaymentsUseLwwAndPreferTombstonesOnEqualTimestamp() = runBlocking {
        val userId = "user_sync_5"
        // 1. Newer remote repayment overwrites older local repayment
        val localStale = Repayment(
            id = "r_remote_wins",
            userId = userId,
            transactionId = "tx1",
            personId = "p1",
            amount = 100.0,
            createdAt = 1000L,
            updatedAt = 2000L,
            isDeleted = false
        )
        val remoteNewer = localStale.copy(
            personId = "p2",
            updatedAt = 5000L
        )

        // 2. Newer local tombstone overwrites active older remote and pushes isDeleted = true
        val localDeletedNewer = Repayment(
            id = "r_local_deleted",
            userId = userId,
            transactionId = "tx1",
            personId = "p1",
            amount = 200.0,
            createdAt = 1000L,
            updatedAt = 7000L,
            isDeleted = true
        )
        val remoteActiveOlder = localDeletedNewer.copy(
            updatedAt = 3000L,
            isDeleted = false
        )

        // 3. Equal timestamp: remote deleted beats active local
        val localActiveEqual = Repayment(
            id = "r_equal_remote_del",
            userId = userId,
            transactionId = "tx1",
            personId = "p1",
            amount = 300.0,
            createdAt = 1000L,
            updatedAt = 4000L,
            isDeleted = false
        )
        val remoteDeletedEqual = localActiveEqual.copy(isDeleted = true)

        // 4. Equal timestamp: local deleted beats active remote and is pushed
        val localDeletedEqual = Repayment(
            id = "r_equal_local_del",
            userId = userId,
            transactionId = "tx1",
            personId = "p1",
            amount = 400.0,
            createdAt = 1000L,
            updatedAt = 4000L,
            isDeleted = true
        )
        val remoteActiveEqual = localDeletedEqual.copy(isDeleted = false)

        db.repaymentDao().insertRepayments(
            listOf(localStale, localDeletedNewer, localActiveEqual, localDeletedEqual)
        )
        fakeTransport.remoteRepayments = listOf(
            remoteNewer,
            remoteActiveOlder,
            remoteDeletedEqual,
            remoteActiveEqual
        )

        syncManager.syncUserData(userId)

        assertEquals(SyncStatus.SYNCED, syncManager.syncState.value.status)

        // Active query only sees r_remote_wins (now reassigned to p2)
        val activeRepayments = db.repaymentDao().getRepaymentsListDirect(userId)
        assertEquals(1, activeRepayments.size)
        assertEquals("r_remote_wins", activeRepayments.single().id)
        assertEquals("p2", activeRepayments.single().personId)

        // All tombstones preserved in DB and clean after sync
        val allRepayments = db.repaymentDao().getAllRepaymentsListDirect(userId).associateBy { it.id }
        assertTrue(allRepayments["r_local_deleted"]!!.isDeleted)
        assertTrue(allRepayments["r_equal_remote_del"]!!.isDeleted)
        assertTrue(allRepayments["r_equal_local_del"]!!.isDeleted)
        assertTrue(db.repaymentDao().getDirtyRepayments(userId).isEmpty())

        // Pushed items are localDeletedNewer and localDeletedEqual (both with isDeleted = true)
        assertEquals(
            setOf("r_local_deleted", "r_equal_local_del"),
            fakeTransport.pushedRepayments.map { it.id }.toSet()
        )
        assertTrue(fakeTransport.pushedRepayments.all { it.isDeleted })
    }

    @Test
    fun trustedClock_fallsBackOfflineAndCorrectsSkewedDeviceClock() = runBlocking {
        // Offline / uncalibrated fallback returns system clock
        TrustedClock.systemTimeProvider = { 1_796_000_000_000L }
        assertEquals(1_796_000_000_000L, TrustedClock.now(context))

        // Device clock skewed far into future (year 2030), server is 2026
        val deviceClock2030 = 1_893_456_000_000L
        val serverTime2026 = 1_796_000_000_000L
        TrustedClock.systemTimeProvider = { deviceClock2030 }
        fakeTransport.serverTimeMillis = serverTime2026

        syncManager.syncUserData("user_clock_1")

        // TrustedClock must now return 2026 server time despite 2030 device clock
        assertEquals(serverTime2026, TrustedClock.now(context))
        assertEquals(serverTime2026 - deviceClock2030, TrustedClock.getOffsetMs(context))

        // Repository writes must use TrustedClock.now(context) rather than raw 2030 clock
        val repo = DebtRepository(context, db, syncManager)
        val created = repo.addPerson("user_clock_1", "Youssef", "", "", "").getOrThrow()
        assertEquals(serverTime2026, created.updatedAt)
    }

    @Test
    fun syncUserData_clampsFutureRemoteTimestampsSoRogueClockCannotHijackLww() = runBlocking {
        val userId = "user_clock_2"
        val currentServerTime = 1_000_000_000L
        val rogueFuture2030 = 1_893_456_000_000L

        TrustedClock.systemTimeProvider = { currentServerTime }
        fakeTransport.serverTimeMillis = currentServerTime

        // Local person was legitimately updated 10 seconds after server time (within 5 min skew tolerance)
        val localPerson = Person(
            id = "p_shared_clock",
            userId = userId,
            firstName = "Trusted Local",
            updatedAt = currentServerTime + 10_000L
        )
        // Rogue remote person claims year 2030
        val rogueRemotePerson = localPerson.copy(
            firstName = "Rogue 2030",
            updatedAt = rogueFuture2030
        )
        // Rogue remote-only transaction claiming year 2030
        val rogueRemoteOnlyTx = DebtTransaction(
            id = "tx_rogue_only",
            userId = userId,
            personId = "p_shared_clock",
            type = TransactionType.LENT,
            amount = 500.0,
            updatedAt = rogueFuture2030
        )

        db.personDao().insertPerson(localPerson)
        fakeTransport.remotePeople = listOf(rogueRemotePerson)
        fakeTransport.remoteTransactions = listOf(rogueRemoteOnlyTx)

        syncManager.syncUserData(userId)

        // Rogue remote person was clamped to currentServerTime, so local (+10s) wins and is preserved
        val storedPerson = db.personDao().getAllPeopleListDirect(userId).single()
        assertEquals("Trusted Local", storedPerson.firstName)
        assertEquals(listOf(localPerson.copy(isDirty = true)), fakeTransport.pushedPeople)

        // Rogue remote-only transaction is saved locally with timestamp clamped to currentServerTime (not 2030)
        val storedTx = db.transactionDao().getAllTransactionsListDirect(userId).single()
        assertEquals(currentServerTime, storedTx.updatedAt)
    }

    @Test
    fun syncUserData_incrementalPullUsesServerCursorAndOnlyPushesDirtyItems() = runBlocking {
        val userId = "user_inc_1"
        val pOld = Person(id = "p_old", userId = userId, firstName = "Old Remote", updatedAt = 5000L)
        val txOld = DebtTransaction(
            id = "tx_old",
            userId = userId,
            personId = "p_old",
            type = TransactionType.LENT,
            amount = 300.0,
            updatedAt = 6000L
        )
        val pLocal = Person(id = "p_local", userId = userId, firstName = "Dirty Local", updatedAt = 4000L)
        db.personDao().insertPerson(pLocal)

        fakeTransport.remotePeople = listOf(pOld)
        fakeTransport.remoteTransactions = listOf(txOld)
        fakeTransport.remoteServerTimes["p_old"] = 5000L
        fakeTransport.remoteServerTimes["tx_old"] = 6000L

        // First sync: sinceServerTimeMs == 0L, pushes dirty p_local and saves cursor = 6000L
        syncManager.syncUserData(userId)

        assertEquals(SyncStatus.SYNCED, syncManager.syncState.value.status)
        assertEquals(listOf(0L), fakeTransport.sincePeopleHistory)
        assertEquals(listOf("p_local"), fakeTransport.pushedPeople.map { it.id })
        assertTrue(db.personDao().getDirtyPeople(userId).isEmpty())
        assertEquals(6000L, syncManager.getLastSyncServerTime(userId))

        // Add a newer remote doc and clear push log without touching local data
        fakeTransport.pushedPeople.clear()
        val pNew = Person(id = "p_new", userId = userId, firstName = "Incremental New", updatedAt = 8000L)
        fakeTransport.remotePeople = listOf(pOld, pNew)
        fakeTransport.remoteServerTimes["p_new"] = 8000L

        // Second sync: pulls with cursor = 6000L (skips p_old), pushes NOTHING because local rows are clean
        syncManager.syncUserData(userId)

        assertEquals(SyncStatus.SYNCED, syncManager.syncState.value.status)
        assertEquals(listOf(0L, 6000L), fakeTransport.sincePeopleHistory)
        assertTrue(fakeTransport.pushedPeople.isEmpty())
        assertEquals(8000L, syncManager.getLastSyncServerTime(userId))

        val storedPeople = db.personDao().getAllPeopleListDirect(userId).associateBy { it.id }
        assertTrue(storedPeople.containsKey("p_new"))
        assertFalse(storedPeople["p_new"]!!.isDirty)
    }

    @Test
    fun syncUserData_pushFailureAndOfflinePreserveDirtyFlagsAndSyncCursor() = runBlocking {
        val userId = "user_dirty_failure"
        val offlineSyncManager = FirestoreSyncManager(context, db)
        val repo = DebtRepository(context, db, offlineSyncManager)

        // Write offline / local-only -> records remain dirty
        val createdPerson = repo.addPerson(userId, "Salim", "", "", "").getOrThrow()
        assertEquals(listOf(createdPerson.id), db.personDao().getDirtyPeople(userId).map { it.id })

        syncManager.syncUserData(userId, isLocalOnly = true)
        assertEquals(SyncStatus.LOCAL_ONLY, syncManager.syncState.value.status)
        assertEquals(listOf(createdPerson.id), db.personDao().getDirtyPeople(userId).map { it.id })

        val tx = repo.addTransaction(
            userId = userId,
            personId = createdPerson.id,
            personName = createdPerson.fullName,
            type = TransactionType.LENT,
            amount = 450.0,
            transactionDate = 2000L,
            dueDate = null,
            reminderDaysBefore = null,
            note = "Test"
        ).getOrThrow()

        // Remote doc exists at serverTime = 9000L, but pushing tx fails mid-sync
        fakeTransport.remotePeople = listOf(
            Person(id = "p_remote", userId = userId, firstName = "Remote", updatedAt = 9000L)
        )
        fakeTransport.remoteServerTimes["p_remote"] = 9000L
        fakeTransport.failPushForId = tx.id

        syncManager.syncUserData(userId)

        assertEquals(SyncStatus.ERROR, syncManager.syncState.value.status)
        // createdPerson was pushed and marked clean; tx failed so it stays dirty; cursor stays 0L
        assertTrue(db.personDao().getDirtyPeople(userId).isEmpty())
        assertEquals(listOf(tx.id), db.transactionDao().getDirtyTransactions(userId).map { it.id })
        assertEquals(0L, syncManager.getLastSyncServerTime(userId))

        // Retry with failure cleared -> pushes remaining dirty tx, marks clean, advances cursor to 9000L
        fakeTransport.failPushForId = null
        fakeTransport.pushedPeople.clear()
        fakeTransport.pushedTransactions.clear()

        syncManager.syncUserData(userId)

        assertEquals(SyncStatus.SYNCED, syncManager.syncState.value.status)
        assertTrue(fakeTransport.pushedPeople.isEmpty())
        assertEquals(listOf(tx.id), fakeTransport.pushedTransactions.map { it.id })
        assertTrue(db.transactionDao().getDirtyTransactions(userId).isEmpty())
        assertEquals(9000L, syncManager.getLastSyncServerTime(userId))
    }

    @Test
    fun syncUserData_chunksDirtyItemsInto150BatchesAndMarksEachCommittedChunkClean() = runBlocking {
        val userId = "user_batch_150"
        val people = (0 until 200).map { idx ->
            Person(
                id = "p_%03d".format(idx),
                userId = userId,
                firstName = "Customer $idx",
                updatedAt = 1000L + idx
            )
        }
        db.personDao().insertPeople(people)

        // Fail on an item in the second chunk (index >= 150)
        fakeTransport.failPushForId = "p_175"
        syncManager.syncUserData(userId)

        assertEquals(SyncStatus.ERROR, syncManager.syncState.value.status)
        // First batch of 150 committed and marked clean; remaining 50 stay dirty
        assertEquals(listOf(150), fakeTransport.pushedPeopleBatchSizes)
        assertEquals(50, db.personDao().getDirtyPeople(userId).size)

        // Retry after resolving error -> pushes only remaining 50 in a second batch
        fakeTransport.failPushForId = null
        syncManager.syncUserData(userId)

        assertEquals(SyncStatus.SYNCED, syncManager.syncState.value.status)
        assertEquals(listOf(150, 50), fakeTransport.pushedPeopleBatchSizes)
        assertTrue(db.personDao().getDirtyPeople(userId).isEmpty())
        assertEquals(200, fakeTransport.pushedPeople.size)
    }

    @Test
    fun syncUserData_timeoutAbortsPushPhaseGracefullyAndKeepsRemainingItemsDirty() = runBlocking {
        val userId = "user_timeout_abort"
        val people = (0 until 160).map { idx ->
            Person(id = "pt_%03d".format(idx), userId = userId, firstName = "Person $idx", updatedAt = 1000L + idx)
        }
        val tx = DebtTransaction(
            id = "tx_after_timeout",
            userId = userId,
            personId = "pt_000",
            type = TransactionType.LENT,
            amount = 200.0,
            updatedAt = 2000L
        )
        db.personDao().insertPeople(people)
        db.transactionDao().insertTransaction(tx)

        // Timeout on the first batch -> aborts immediately without pushing second people chunk or transactions
        fakeTransport.timeoutPushForId = "pt_010"
        syncManager.syncUserData(userId)

        assertEquals(SyncStatus.LOCAL_ONLY, syncManager.syncState.value.status)
        assertTrue(fakeTransport.pushedPeopleBatchSizes.isEmpty())
        assertTrue(fakeTransport.pushedTransactionsBatchSizes.isEmpty())
        assertEquals(160, db.personDao().getDirtyPeople(userId).size)
        assertEquals(1, db.transactionDao().getDirtyTransactions(userId).size)
    }

    @Test
    fun syncUserData_firstSyncMarksPreMigrationCleanLocalRecordsNotInRemoteAsDirtyAndPushesThem() = runBlocking {
        val userId = "user_migration_gap"
        // Simulate pre-v5 records with isDirty = false after MIGRATION_4_5
        val preMigrationPerson = Person(
            id = "p_pre_v5",
            userId = userId,
            firstName = "Offline Pre-v5",
            updatedAt = 3000L,
            isDirty = false
        )
        val preMigrationTx = DebtTransaction(
            id = "tx_pre_v5",
            userId = userId,
            personId = "p_pre_v5",
            type = TransactionType.LENT,
            amount = 750.0,
            updatedAt = 3500L,
            isDirty = false
        )
        db.personDao().insertSyncedPeople(listOf(preMigrationPerson))
        db.transactionDao().insertSyncedTransactions(listOf(preMigrationTx))

        // Remote only has an unrelated older record
        val remoteExisting = Person(id = "p_remote_existing", userId = userId, firstName = "Existing Remote", updatedAt = 2000L)
        fakeTransport.remotePeople = listOf(remoteExisting)
        fakeTransport.remoteServerTimes["p_remote_existing"] = 2000L

        assertEquals(0L, syncManager.getLastSyncServerTime(userId))
        syncManager.syncUserData(userId)

        assertEquals(SyncStatus.SYNCED, syncManager.syncState.value.status)
        assertEquals(listOf("p_pre_v5"), fakeTransport.pushedPeople.map { it.id })
        assertEquals(listOf("tx_pre_v5"), fakeTransport.pushedTransactions.map { it.id })
        assertTrue(db.personDao().getDirtyPeople(userId).isEmpty())
        assertTrue(db.transactionDao().getDirtyTransactions(userId).isEmpty())
    }

    @Test
    fun debtRepository_triggerSyncConflatesRapidCallsWithoutQueueingEveryTrigger() = runBlocking {
        val userId = "user_debounce"
        val repo = DebtRepository(context, db, syncManager)
        fakeTransport.fetchDelayMs = 120L

        // Fire 10 rapid triggerSync calls while first sync is still running
        repeat(10) {
            repo.triggerSync(userId)
        }
        // Wait enough for initial sync + at most 1 conflated follow-up to complete
        delay(450L)

        // With Channel.CONFLATED, 10 rapid calls produce at most 2 fetches (initial + 1 conflated), never 10
        assertTrue("Expected <= 2 conflated sync runs, got ${fakeTransport.sincePeopleHistory.size}", fakeTransport.sincePeopleHistory.size <= 2)
        assertEquals(1, fakeTransport.maxObservedConcurrentSync)
    }

    @Test
    fun syncUserData_syncMutexSerializesConcurrentSyncsWithoutDoublePush() = runBlocking {
        val userId = "user_mutex_1"
        val p1 = Person(id = "p_mutex_1", userId = userId, firstName = "Concurrent", updatedAt = 3000L)
        db.personDao().insertPerson(p1)
        fakeTransport.fetchDelayMs = 80L

        awaitAll(
            async { syncManager.syncUserData(userId) },
            async { syncManager.syncUserData(userId) }
        )

        assertEquals(1, fakeTransport.maxObservedConcurrentSync)
        assertEquals(listOf("p_mutex_1"), fakeTransport.pushedPeople.map { it.id })
        assertTrue(db.personDao().getDirtyPeople(userId).isEmpty())
    }

    @Test
    fun syncUserData_calibratesTrustedClockFromPulledServerUpdatedAtWithoutPingWrite() = runBlocking {
        val userId = "user_pull_clock"
        val deviceClock2030 = 1_893_456_000_000L
        val serverTime2026 = 1_796_000_000_000L
        TrustedClock.systemTimeProvider = { deviceClock2030 }
        fakeTransport.serverTimeMillis = null

        val remotePerson = Person(
            id = "p_server_ts",
            userId = userId,
            firstName = "Pulled User",
            updatedAt = serverTime2026
        )
        fakeTransport.remotePeople = listOf(remotePerson)
        fakeTransport.remoteServerTimes["p_server_ts"] = serverTime2026

        syncManager.syncUserData(userId)

        assertEquals(SyncStatus.SYNCED, syncManager.syncState.value.status)
        assertEquals(serverTime2026, TrustedClock.now(context))
        assertEquals(serverTime2026 - deviceClock2030, TrustedClock.getOffsetMs(context))
    }

    @Test
    fun syncState_resolvesLocalizedMessagesAcrossLanguages() {
        val synced = SyncState(SyncStatus.SYNCED, message = SyncMessage.Synced)
        val offline = SyncState(SyncStatus.LOCAL_ONLY, message = SyncMessage.Offline)
        val deferred = SyncState(SyncStatus.LOCAL_ONLY, message = SyncMessage.DeferredTimeout)
        val syncing = SyncState(SyncStatus.SYNCING, message = SyncMessage.Syncing)
        val errorNoDetail = SyncState(SyncStatus.ERROR, message = SyncMessage.Error(errorCode = "UNAVAILABLE"))

        assertEquals(AppStringsProvider.Arabic.syncStatusSynced, synced.resolveMessage(AppStringsProvider.Arabic))
        assertEquals(AppStringsProvider.French.syncStatusOffline, offline.resolveMessage(AppStringsProvider.French))
        assertEquals(AppStringsProvider.Arabic.syncStatusDeferredTimeout, deferred.resolveMessage(AppStringsProvider.Arabic))
        assertEquals(AppStringsProvider.English.syncStatusSyncing, syncing.resolveMessage(AppStringsProvider.English))
        assertEquals("(UNAVAILABLE): ${AppStringsProvider.Arabic.syncStatusOffline}", errorNoDetail.resolveMessage(AppStringsProvider.Arabic))
    }

    @Test
    fun dao_markCleanIfUnchanged_onlyClearsDirtyWhenUpdatedAtMatches() = runBlocking {
        val userId = "user_h1_dao"
        val person = Person(id = "p_h1", userId = userId, firstName = "A", updatedAt = 1000L)
        val tx = DebtTransaction(id = "tx_h1", userId = userId, personId = "p_h1", type = TransactionType.LENT, amount = 100.0, updatedAt = 1000L)
        val rep = Repayment(id = "r_h1", userId = userId, transactionId = "tx_h1", personId = "p_h1", amount = 50.0, updatedAt = 1000L)

        db.personDao().insertPerson(person)
        db.transactionDao().insertTransaction(tx)
        db.repaymentDao().insertRepayment(rep)

        assertEquals(0, db.personDao().markPersonCleanIfUnchanged("p_h1", 999L))
        assertEquals(0, db.transactionDao().markTransactionCleanIfUnchanged("tx_h1", 999L))
        assertEquals(0, db.repaymentDao().markRepaymentCleanIfUnchanged("r_h1", 999L))
        assertEquals(1, db.personDao().getDirtyPeople(userId).size)
        assertEquals(1, db.transactionDao().getDirtyTransactions(userId).size)
        assertEquals(1, db.repaymentDao().getDirtyRepayments(userId).size)

        assertEquals(1, db.personDao().markPersonCleanIfUnchanged("p_h1", 1000L))
        assertEquals(1, db.transactionDao().markTransactionCleanIfUnchanged("tx_h1", 1000L))
        assertEquals(1, db.repaymentDao().markRepaymentCleanIfUnchanged("r_h1", 1000L))
        assertTrue(db.personDao().getDirtyPeople(userId).isEmpty())
        assertTrue(db.transactionDao().getDirtyTransactions(userId).isEmpty())
        assertTrue(db.repaymentDao().getDirtyRepayments(userId).isEmpty())
    }

    @Test
    fun syncUserData_concurrentLocalEditDuringBatchPush_preservesDirtyFlagAndPreventsLostUpdate() = runBlocking {
        val userId = "user_h1_concurrent"
        val initialPerson = Person(id = "p_conc", userId = userId, firstName = "Initial", updatedAt = 1000L)
        val initialTx = DebtTransaction(
            id = "tx_conc",
            userId = userId,
            personId = "p_conc",
            type = TransactionType.LENT,
            amount = 100.0,
            updatedAt = 1000L
        )
        val initialRep = Repayment(
            id = "r_conc",
            userId = userId,
            transactionId = "tx_conc",
            personId = "p_conc",
            amount = 20.0,
            updatedAt = 1000L
        )

        db.personDao().insertPerson(initialPerson)
        db.transactionDao().insertTransaction(initialTx)
        db.repaymentDao().insertRepayment(initialRep)

        // Simulate concurrent user edits in Room right while each batch push is committing to Firestore
        var editedOnce = false
        fakeTransport.onBeforePushPeopleBatch = {
            if (!editedOnce) {
                db.personDao().updatePerson(initialPerson.copy(firstName = "Edited During Push", updatedAt = 2000L))
            }
        }
        fakeTransport.onBeforePushTransactionsBatch = {
            if (!editedOnce) {
                db.transactionDao().updateTransaction(initialTx.copy(amount = 500.0, updatedAt = 2000L))
            }
        }
        fakeTransport.onBeforePushRepaymentsBatch = {
            if (!editedOnce) {
                db.repaymentDao().insertRepayment(initialRep.copy(amount = 99.0, updatedAt = 2000L))
                editedOnce = true
            }
        }

        // First sync pushes the 1000L snapshots; conditional clean MUST NOT wipe dirty for the 2000L edits
        syncManager.syncUserData(userId)

        assertEquals(SyncStatus.SYNCED, syncManager.syncState.value.status)
        assertEquals(1, db.personDao().getDirtyPeople(userId).size)
        assertEquals(2000L, db.personDao().getDirtyPeople(userId).single().updatedAt)
        assertEquals(1, db.transactionDao().getDirtyTransactions(userId).size)
        assertEquals(2000L, db.transactionDao().getDirtyTransactions(userId).single().updatedAt)
        assertEquals(1, db.repaymentDao().getDirtyRepayments(userId).size)
        assertEquals(2000L, db.repaymentDao().getDirtyRepayments(userId).single().updatedAt)

        // Second sync pushes the newer 2000L edits and marks them clean
        fakeTransport.pushedPeople.clear()
        fakeTransport.pushedTransactions.clear()
        fakeTransport.pushedRepayments.clear()
        syncManager.syncUserData(userId)

        assertEquals(SyncStatus.SYNCED, syncManager.syncState.value.status)
        assertEquals("Edited During Push", fakeTransport.pushedPeople.single().firstName)
        assertEquals(500.0, fakeTransport.pushedTransactions.single().amount, 0.001)
        assertEquals(99.0, fakeTransport.pushedRepayments.single().amount, 0.001)
        assertTrue(db.personDao().getDirtyPeople(userId).isEmpty())
        assertTrue(db.transactionDao().getDirtyTransactions(userId).isEmpty())
        assertTrue(db.repaymentDao().getDirtyRepayments(userId).isEmpty())
    }

    @Test
    fun syncUserData_initialPullServerFailureAbortsAndDefersBackfillUntilRetrySucceeds() = runBlocking {
        val userId = "user_h2_pull_fail"
        val preV5Person = Person(
            id = "p_h2_prev5",
            userId = userId,
            firstName = "Offline Pre-v5",
            updatedAt = 3000L,
            isDirty = false
        )
        db.personDao().insertSyncedPeople(listOf(preV5Person))

        // Simulate Source.SERVER failure on initial sync (lastSyncServerTime == 0L)
        fakeTransport.failFetchException = IOException("Server unreachable during Source.SERVER pull")
        syncManager.syncUserData(userId)

        assertEquals(SyncStatus.ERROR, syncManager.syncState.value.status)
        assertFalse(
            "Backfill flag must stay false when Source.SERVER pull fails",
            syncManager.isInitialDirtyBackfillDoneForTesting(userId)
        )
        assertTrue(fakeTransport.pushedPeople.isEmpty())

        // Retry after connectivity returns: pull succeeds, backfill runs & pushes, and flag becomes true
        fakeTransport.failFetchException = null
        syncManager.syncUserData(userId)

        assertEquals(SyncStatus.SYNCED, syncManager.syncState.value.status)
        assertTrue(syncManager.isInitialDirtyBackfillDoneForTesting(userId))
        assertEquals(listOf("p_h2_prev5"), fakeTransport.pushedPeople.map { it.id })
        assertTrue(db.personDao().getDirtyPeople(userId).isEmpty())
    }

    @Test
    fun syncUserData_pushTimeoutDuringInitialBackfill_doesNotMarkBackfillDoneUntilRetrySucceeds() = runBlocking {
        val userId = "user_h2_push_timeout"
        val people = (0 until 160).map { idx ->
            Person(
                id = "ph2_%03d".format(idx),
                userId = userId,
                firstName = "PreV5 $idx",
                updatedAt = 1000L + idx,
                isDirty = false
            )
        }
        db.personDao().insertSyncedPeople(people)

        // Timeout on second chunk (index >= 150)
        fakeTransport.timeoutPushForId = "ph2_155"
        syncManager.syncUserData(userId)

        assertEquals(SyncStatus.LOCAL_ONLY, syncManager.syncState.value.status)
        assertFalse(
            "Backfill flag must stay false if push phase times out",
            syncManager.isInitialDirtyBackfillDoneForTesting(userId)
        )
        assertEquals(listOf(150), fakeTransport.pushedPeopleBatchSizes)
        assertEquals(10, db.personDao().getDirtyPeople(userId).size)

        // Retry with timeout cleared -> finishes remaining 10 items and marks backfill done
        fakeTransport.timeoutPushForId = null
        syncManager.syncUserData(userId)

        assertEquals(SyncStatus.SYNCED, syncManager.syncState.value.status)
        assertTrue(syncManager.isInitialDirtyBackfillDoneForTesting(userId))
        assertEquals(listOf(150, 10), fakeTransport.pushedPeopleBatchSizes)
        assertTrue(db.personDao().getDirtyPeople(userId).isEmpty())
    }

    @Test
    fun syncUserData_reconcilesReminderAlarmsAfterPullMerge() = runBlocking {
        val userId = "user_rel_a01"
        val now = System.currentTimeMillis()
        val person = Person(id = "p_rel_a01", userId = userId, firstName = "Youssef", updatedAt = 1000L)
        val futureDue = now + java.util.concurrent.TimeUnit.DAYS.toMillis(5)

        val txPaidLocallySoonToBeRemote = DebtTransaction(
            id = "tx_becomes_paid",
            userId = userId,
            personId = person.id,
            type = TransactionType.LENT,
            amount = 1000.0,
            dueDate = futureDue,
            reminderDaysBefore = 1,
            status = DebtStatus.ACTIVE,
            updatedAt = 1000L
        )
        val txDeletedSoonToBeRemote = DebtTransaction(
            id = "tx_becomes_deleted",
            userId = userId,
            personId = person.id,
            type = TransactionType.BORROWED,
            amount = 2000.0,
            dueDate = futureDue,
            reminderDaysBefore = 1,
            status = DebtStatus.ACTIVE,
            updatedAt = 1000L
        )
        val txRemoteNewFuture = DebtTransaction(
            id = "tx_remote_future",
            userId = userId,
            personId = person.id,
            type = TransactionType.LENT,
            amount = 3000.0,
            dueDate = futureDue,
            reminderDaysBefore = 2,
            status = DebtStatus.ACTIVE,
            updatedAt = 3000L
        )

        db.personDao().insertSyncedPeople(listOf(person))
        db.transactionDao().insertSyncedTransactions(listOf(txPaidLocallySoonToBeRemote, txDeletedSoonToBeRemote))

        // Arm alarms for both initial active transactions
        com.duyuni.app.notifications.ReminderScheduler.scheduleReminder(context, txPaidLocallySoonToBeRemote, person.fullName)
        com.duyuni.app.notifications.ReminderScheduler.scheduleReminder(context, txDeletedSoonToBeRemote, person.fullName)

        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as android.app.AlarmManager
        val shadowAlarmManager = org.robolectric.Shadows.shadowOf(alarmManager)
        assertEquals(2, shadowAlarmManager.scheduledAlarms.size)

        // Remote marks one PAID, soft-deletes the other, and adds a new active future transaction
        fakeTransport.remoteTransactions = listOf(
            txPaidLocallySoonToBeRemote.copy(status = DebtStatus.PAID, updatedAt = 2000L),
            txDeletedSoonToBeRemote.copy(isDeleted = true, updatedAt = 2000L),
            txRemoteNewFuture
        )

        syncManager.syncUserData(userId)

        assertEquals(SyncStatus.SYNCED, syncManager.syncState.value.status)
        assertEquals(1, shadowAlarmManager.scheduledAlarms.size)
        val expectedTrigger = futureDue - java.util.concurrent.TimeUnit.DAYS.toMillis(2)
        assertEquals(expectedTrigger, shadowAlarmManager.scheduledAlarms.single().triggerAtTime)
    }

    @Test
    fun syncUserData_remoteFetchTimeoutAbortsGracefullyAndReleasesMutex() = runBlocking {
        val userId = "user_fetch_timeout"
        syncManager.fetchTimeoutMs = 150L
        fakeTransport.fetchDelayMs = 600L

        syncManager.syncUserData(userId)

        assertEquals(SyncStatus.ERROR, syncManager.syncState.value.status)
        val errMsg = syncManager.syncState.value.message as? SyncMessage.Error
        assertTrue(errMsg?.detail?.contains("Timed out fetching", ignoreCase = true) == true)

        // Mutex must be released cleanly so a subsequent fast sync succeeds
        fakeTransport.fetchDelayMs = 0L
        syncManager.syncUserData(userId)
        assertEquals(SyncStatus.SYNCED, syncManager.syncState.value.status)
    }
}
