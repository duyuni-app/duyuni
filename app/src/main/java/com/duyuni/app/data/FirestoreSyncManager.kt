package com.duyuni.app.data

import android.content.Context
import android.util.Log
import androidx.room.withTransaction
import com.duyuni.app.model.DebtStatus
import com.duyuni.app.model.DebtTransaction
import com.duyuni.app.model.Person
import com.duyuni.app.model.Repayment
import com.duyuni.app.model.TransactionType
import com.google.android.gms.tasks.Task
import com.google.firebase.FirebaseApp
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

enum class SyncStatus {
    SYNCED,
    SYNCING,
    LOCAL_ONLY,
    ERROR
}

data class SyncState(
    val status: SyncStatus = SyncStatus.LOCAL_ONLY,
    val lastSyncTime: Long? = null,
    val message: String = "Offline"
)

internal interface SyncTransport {
    suspend fun fetchRemotePeople(userId: String): List<Person>
    suspend fun fetchRemoteTransactions(userId: String): List<DebtTransaction>
    suspend fun fetchRemoteRepayments(userId: String): List<Repayment>
    suspend fun pushPerson(userId: String, person: Person)
    suspend fun pushTransaction(userId: String, transaction: DebtTransaction)
    suspend fun pushRepayment(userId: String, repayment: Repayment)
}

class FirestoreSyncManager(
    private val context: Context,
    private val appDb: AppDatabase
) {
    private val _syncState = MutableStateFlow(SyncState())
    val syncState: StateFlow<SyncState> = _syncState.asStateFlow()

    private var firestore: FirebaseFirestore? = null

    internal var testTransport: SyncTransport? = null

    init {
        try {
            if (FirebaseApp.getApps(context).isNotEmpty()) {
                firestore = FirebaseFirestore.getInstance()
            }
        } catch (e: Exception) {
            Log.w("FirestoreSyncManager", "Firebase not available: ${e.message}")
        }
    }

    private suspend fun <T> awaitTask(task: Task<T>): T = suspendCancellableCoroutine { cont ->
        task.addOnSuccessListener { result ->
            if (cont.isActive) cont.resume(result)
        }.addOnFailureListener { e ->
            if (cont.isActive) cont.resumeWithException(e)
        }
    }

    private fun createFirestoreTransport(db: FirebaseFirestore): SyncTransport = object : SyncTransport {
        override suspend fun fetchRemotePeople(userId: String): List<Person> {
            val querySnapshot = awaitTask(
                db.collection("users").document(userId).collection("people").get()
            )
            return querySnapshot.documents.mapNotNull { doc ->
                try {
                    Person(
                        id = doc.getString("id") ?: doc.id,
                        userId = doc.getString("userId") ?: userId,
                        firstName = doc.getString("firstName") ?: "",
                        lastName = doc.getString("lastName") ?: "",
                        phoneNumber = doc.getString("phoneNumber") ?: "",
                        notes = doc.getString("notes") ?: "",
                        createdAt = doc.getLong("createdAt") ?: System.currentTimeMillis(),
                        updatedAt = doc.getLong("updatedAt") ?: doc.getLong("createdAt") ?: 0L,
                        isDeleted = doc.getBoolean("isDeleted") ?: false,
                        isArchived = doc.getBoolean("isArchived") ?: false
                    )
                } catch (_: Exception) {
                    null
                }
            }
        }

        override suspend fun fetchRemoteTransactions(userId: String): List<DebtTransaction> {
            val querySnapshot = awaitTask(
                db.collection("users").document(userId).collection("transactions").get()
            )
            return querySnapshot.documents.mapNotNull { doc ->
                try {
                    DebtTransaction(
                        id = doc.getString("id") ?: doc.id,
                        userId = doc.getString("userId") ?: userId,
                        personId = doc.getString("personId") ?: "",
                        type = TransactionType.valueOf(doc.getString("type") ?: "LENT"),
                        amount = doc.getDouble("amount") ?: 0.0,
                        currencyCode = doc.getString("currencyCode") ?: "DZD",
                        transactionDate = doc.getLong("transactionDate") ?: System.currentTimeMillis(),
                        dueDate = doc.getLong("dueDate"),
                        note = doc.getString("note") ?: "",
                        status = DebtStatus.valueOf(doc.getString("status") ?: "ACTIVE"),
                        reminderDaysBefore = doc.getLong("reminderDaysBefore")?.toInt(),
                        createdAt = doc.getLong("createdAt") ?: System.currentTimeMillis(),
                        updatedAt = doc.getLong("updatedAt") ?: doc.getLong("createdAt") ?: 0L,
                        isDeleted = doc.getBoolean("isDeleted") ?: false
                    )
                } catch (_: Exception) {
                    null
                }
            }
        }

        override suspend fun fetchRemoteRepayments(userId: String): List<Repayment> {
            val querySnapshot = awaitTask(
                db.collection("users").document(userId).collection("repayments").get()
            )
            return querySnapshot.documents.mapNotNull { doc ->
                try {
                    Repayment(
                        id = doc.getString("id") ?: doc.id,
                        userId = doc.getString("userId") ?: userId,
                        transactionId = doc.getString("transactionId") ?: "",
                        personId = doc.getString("personId") ?: "",
                        amount = doc.getDouble("amount") ?: 0.0,
                        repaymentDate = doc.getLong("repaymentDate") ?: System.currentTimeMillis(),
                        note = doc.getString("note") ?: "",
                        createdAt = doc.getLong("createdAt") ?: System.currentTimeMillis()
                    )
                } catch (_: Exception) {
                    null
                }
            }
        }

        override suspend fun pushPerson(userId: String, person: Person) {
            val data = mapOf(
                "id" to person.id,
                "userId" to person.userId,
                "firstName" to person.firstName,
                "lastName" to person.lastName,
                "phoneNumber" to person.phoneNumber,
                "notes" to person.notes,
                "createdAt" to person.createdAt,
                "updatedAt" to person.updatedAt,
                "isDeleted" to person.isDeleted,
                "isArchived" to person.isArchived
            )
            awaitTask(
                db.collection("users").document(userId)
                    .collection("people").document(person.id)
                    .set(data, SetOptions.merge())
            )
        }

        override suspend fun pushTransaction(userId: String, transaction: DebtTransaction) {
            val data = mapOf(
                "id" to transaction.id,
                "userId" to transaction.userId,
                "personId" to transaction.personId,
                "type" to transaction.type.name,
                "amount" to transaction.amount,
                "currencyCode" to transaction.currencyCode,
                "transactionDate" to transaction.transactionDate,
                "dueDate" to transaction.dueDate,
                "note" to transaction.note,
                "status" to transaction.status.name,
                "reminderDaysBefore" to transaction.reminderDaysBefore,
                "createdAt" to transaction.createdAt,
                "updatedAt" to transaction.updatedAt,
                "isDeleted" to transaction.isDeleted
            )
            awaitTask(
                db.collection("users").document(userId)
                    .collection("transactions").document(transaction.id)
                    .set(data, SetOptions.merge())
            )
        }

        override suspend fun pushRepayment(userId: String, repayment: Repayment) {
            val data = mapOf(
                "id" to repayment.id,
                "userId" to repayment.userId,
                "transactionId" to repayment.transactionId,
                "personId" to repayment.personId,
                "amount" to repayment.amount,
                "repaymentDate" to repayment.repaymentDate,
                "note" to repayment.note,
                "createdAt" to repayment.createdAt
            )
            awaitTask(
                db.collection("users").document(userId)
                    .collection("repayments").document(repayment.id)
                    .set(data, SetOptions.merge())
            )
        }
    }

    suspend fun syncUserData(userId: String, isLocalOnly: Boolean = false) = withContext(Dispatchers.IO) {
        val transport = testTransport ?: firestore?.let { createFirestoreTransport(it) }
        if (isLocalOnly || transport == null || userId == "guest") {
            _syncState.value = SyncState(
                status = SyncStatus.LOCAL_ONLY,
                message = "Offline"
            )
            return@withContext
        }

        _syncState.value = _syncState.value.copy(
            status = SyncStatus.SYNCING,
            message = "Syncing with cloud..."
        )

        try {
            val personDao = appDb.personDao()
            val txDao = appDb.transactionDao()
            val repaymentDao = appDb.repaymentDao()

            // 1. FETCH REMOTE DATA FIRST
            val remotePeople = transport.fetchRemotePeople(userId)
            val remoteTxs = transport.fetchRemoteTransactions(userId)
            val remoteRepayments = transport.fetchRemoteRepayments(userId)

            // 2. LOAD LOCAL STATE (including soft-deleted rows for People and Transactions)
            val localPeople = personDao.getAllPeopleListDirect(userId)
            val localTxs = txDao.getAllTransactionsListDirect(userId)
            val localRepayments = repaymentDao.getRepaymentsListDirect(userId)

            val localPeopleMap = localPeople.associateBy { it.id }
            val localTxsMap = localTxs.associateBy { it.id }
            val localRepaymentIds = localRepayments.mapTo(HashSet()) { it.id }

            val remotePeopleMap = remotePeople.associateBy { it.id }
            val remoteTxsMap = remoteTxs.associateBy { it.id }
            val remoteRepaymentIds = remoteRepayments.mapTo(HashSet()) { it.id }

            // 3. PULL-COMPARE-MERGE (Last-Write-Wins via updatedAt)
            val peopleToSaveLocally = remotePeople.filter { remote ->
                val local = localPeopleMap[remote.id]
                local == null || remote.updatedAt > local.updatedAt
            }
            val peopleToPushRemote = localPeople.filter { local ->
                val remote = remotePeopleMap[local.id]
                remote == null || local.updatedAt > remote.updatedAt
            }

            val txsToSaveLocally = remoteTxs.filter { remote ->
                val local = localTxsMap[remote.id]
                local == null || remote.updatedAt > local.updatedAt
            }
            val txsToPushRemote = localTxs.filter { local ->
                val remote = remoteTxsMap[local.id]
                remote == null || local.updatedAt > remote.updatedAt
            }

            // Repayments have no updatedAt; insert only if missing locally
            val repaymentsToSaveLocally = remoteRepayments.filter { it.id !in localRepaymentIds }
            val repaymentsToPushRemote = localRepayments.filter { it.id !in remoteRepaymentIds }

            // 4. APPLY LOCAL ROOM WRITES ATOMICALLY
            if (peopleToSaveLocally.isNotEmpty() || txsToSaveLocally.isNotEmpty() || repaymentsToSaveLocally.isNotEmpty()) {
                appDb.withTransaction {
                    if (peopleToSaveLocally.isNotEmpty()) {
                        personDao.insertPeople(peopleToSaveLocally)
                    }
                    if (txsToSaveLocally.isNotEmpty()) {
                        txDao.insertTransactions(txsToSaveLocally)
                    }
                    if (repaymentsToSaveLocally.isNotEmpty()) {
                        repaymentDao.insertRepayments(repaymentsToSaveLocally)
                    }
                }
            }

            // 5. PUSH NEW OR NEWER LOCAL ITEMS TO FIRESTORE (AWAITED)
            for (person in peopleToPushRemote) {
                transport.pushPerson(userId, person)
            }
            for (tx in txsToPushRemote) {
                transport.pushTransaction(userId, tx)
            }
            for (repayment in repaymentsToPushRemote) {
                transport.pushRepayment(userId, repayment)
            }

            _syncState.value = SyncState(
                status = SyncStatus.SYNCED,
                lastSyncTime = System.currentTimeMillis(),
                message = "Cloud Synced"
            )
        } catch (e: Exception) {
            Log.e("FirestoreSyncManager", "Sync failed: ${e.message}")
            _syncState.value = SyncState(
                status = SyncStatus.ERROR,
                message = "Sync failed: ${e.localizedMessage ?: "Offline"}"
            )
        }
    }

    suspend fun deleteTransactionRemote(userId: String, transactionId: String) = withContext(Dispatchers.IO) {
        if (userId == "guest" || firestore == null) return@withContext
        try {
            val db = firestore ?: return@withContext
            suspendCancellableCoroutine<Unit> { cont ->
                db.collection("users").document(userId)
                    .collection("transactions").document(transactionId)
                    .delete()
                    .addOnSuccessListener { if (cont.isActive) cont.resume(Unit) }
                    .addOnFailureListener { e ->
                        Log.w("FirestoreSyncManager", "Failed to delete remote transaction $transactionId: ${e.message}")
                        if (cont.isActive) cont.resume(Unit)
                    }
            }
        } catch (e: Exception) {
            Log.w("FirestoreSyncManager", "Error deleting remote transaction: ${e.message}")
        }
    }

    suspend fun deletePersonRemote(userId: String, personId: String) = withContext(Dispatchers.IO) {
        if (userId == "guest" || firestore == null) return@withContext
        try {
            val db = firestore ?: return@withContext
            suspendCancellableCoroutine<Unit> { cont ->
                db.collection("users").document(userId)
                    .collection("people").document(personId)
                    .delete()
                    .addOnSuccessListener { if (cont.isActive) cont.resume(Unit) }
                    .addOnFailureListener { e ->
                        Log.w("FirestoreSyncManager", "Failed to delete remote person $personId: ${e.message}")
                        if (cont.isActive) cont.resume(Unit)
                    }
            }
        } catch (e: Exception) {
            Log.w("FirestoreSyncManager", "Error deleting remote person: ${e.message}")
        }
    }
}
