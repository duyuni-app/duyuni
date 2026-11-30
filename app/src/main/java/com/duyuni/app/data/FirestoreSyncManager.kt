package com.duyuni.app.data

import android.content.Context
import android.util.Log
import com.duyuni.app.model.DebtStatus
import com.duyuni.app.model.DebtTransaction
import com.duyuni.app.model.Person
import com.duyuni.app.model.Repayment
import com.duyuni.app.model.TransactionType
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

class FirestoreSyncManager(
    private val context: Context,
    private val appDb: AppDatabase
) {
    private val _syncState = MutableStateFlow(SyncState())
    val syncState: StateFlow<SyncState> = _syncState.asStateFlow()

    private var firestore: FirebaseFirestore? = null

    init {
        try {
            if (FirebaseApp.getApps(context).isNotEmpty()) {
                firestore = FirebaseFirestore.getInstance()
            }
        } catch (e: Exception) {
            Log.w("FirestoreSyncManager", "Firebase not available: ${e.message}")
        }
    }

    suspend fun syncUserData(userId: String, isLocalOnly: Boolean = false) = withContext(Dispatchers.IO) {
        if (isLocalOnly || firestore == null || userId == "guest") {
            _syncState.value = SyncState(
                status = SyncStatus.LOCAL_ONLY,
                message = "Offline"
            )
            return@withContext
        }

        val db = firestore ?: return@withContext

        _syncState.value = _syncState.value.copy(
            status = SyncStatus.SYNCING,
            message = "Syncing with cloud..."
        )

        try {
            val personDao = appDb.personDao()
            val txDao = appDb.transactionDao()
            val repaymentDao = appDb.repaymentDao()

            // 1. PUSH LOCAL PEOPLE TO FIRESTORE
            val localPeople = personDao.getPeopleListDirect(userId)
            for (p in localPeople) {
                val data = mapOf(
                    "id" to p.id,
                    "userId" to p.userId,
                    "firstName" to p.firstName,
                    "lastName" to p.lastName,
                    "phoneNumber" to p.phoneNumber,
                    "notes" to p.notes,
                    "createdAt" to p.createdAt,
                    "updatedAt" to p.updatedAt,
                    "isDeleted" to p.isDeleted,
                    "isArchived" to p.isArchived
                )
                db.collection("users").document(userId)
                    .collection("people").document(p.id)
                    .set(data, SetOptions.merge())
            }

            // 2. PUSH LOCAL TRANSACTIONS TO FIRESTORE
            val localTxs = txDao.getTransactionsListDirect(userId)
            for (t in localTxs) {
                val data = mapOf(
                    "id" to t.id,
                    "userId" to t.userId,
                    "personId" to t.personId,
                    "type" to t.type.name,
                    "amount" to t.amount,
                    "currencyCode" to t.currencyCode,
                    "transactionDate" to t.transactionDate,
                    "dueDate" to t.dueDate,
                    "note" to t.note,
                    "status" to t.status.name,
                    "reminderDaysBefore" to t.reminderDaysBefore,
                    "createdAt" to t.createdAt,
                    "updatedAt" to t.updatedAt,
                    "isDeleted" to t.isDeleted
                )
                db.collection("users").document(userId)
                    .collection("transactions").document(t.id)
                    .set(data, SetOptions.merge())
            }

            // 3. PUSH LOCAL REPAYMENTS TO FIRESTORE
            val localRepayments = repaymentDao.getRepaymentsListDirect(userId)
            for (r in localRepayments) {
                val data = mapOf(
                    "id" to r.id,
                    "userId" to r.userId,
                    "transactionId" to r.transactionId,
                    "personId" to r.personId,
                    "amount" to r.amount,
                    "repaymentDate" to r.repaymentDate,
                    "note" to r.note,
                    "createdAt" to r.createdAt
                )
                db.collection("users").document(userId)
                    .collection("repayments").document(r.id)
                    .set(data, SetOptions.merge())
            }

            // 4. PULL REMOTE PEOPLE FROM FIRESTORE
            val remotePeople = suspendCancellableCoroutine<List<Person>> { cont ->
                db.collection("users").document(userId).collection("people")
                    .get()
                    .addOnSuccessListener { querySnapshot ->
                        val list = querySnapshot.documents.mapNotNull { doc ->
                            try {
                                Person(
                                    id = doc.getString("id") ?: doc.id,
                                    userId = doc.getString("userId") ?: userId,
                                    firstName = doc.getString("firstName") ?: "",
                                    lastName = doc.getString("lastName") ?: "",
                                    phoneNumber = doc.getString("phoneNumber") ?: "",
                                    notes = doc.getString("notes") ?: "",
                                    createdAt = doc.getLong("createdAt") ?: System.currentTimeMillis(),
                                    updatedAt = doc.getLong("updatedAt") ?: System.currentTimeMillis(),
                                    isDeleted = doc.getBoolean("isDeleted") ?: false,
                                    isArchived = doc.getBoolean("isArchived") ?: false
                                )
                            } catch (_: Exception) { null }
                        }
                        cont.resume(list)
                    }
                    .addOnFailureListener {
                        cont.resume(emptyList())
                    }
            }
            if (remotePeople.isNotEmpty()) {
                personDao.insertPeople(remotePeople)
            }

            // 5. PULL REMOTE TRANSACTIONS
            val remoteTxs = suspendCancellableCoroutine<List<DebtTransaction>> { cont ->
                db.collection("users").document(userId).collection("transactions")
                    .get()
                    .addOnSuccessListener { querySnapshot ->
                        val list = querySnapshot.documents.mapNotNull { doc ->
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
                                    updatedAt = doc.getLong("updatedAt") ?: System.currentTimeMillis(),
                                    isDeleted = doc.getBoolean("isDeleted") ?: false
                                )
                            } catch (_: Exception) { null }
                        }
                        cont.resume(list)
                    }
                    .addOnFailureListener { cont.resume(emptyList()) }
            }
            if (remoteTxs.isNotEmpty()) {
                txDao.insertTransactions(remoteTxs)
            }

            // 6. PULL REMOTE REPAYMENTS
            val remoteRepayments = suspendCancellableCoroutine<List<Repayment>> { cont ->
                db.collection("users").document(userId).collection("repayments")
                    .get()
                    .addOnSuccessListener { querySnapshot ->
                        val list = querySnapshot.documents.mapNotNull { doc ->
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
                            } catch (_: Exception) { null }
                        }
                        cont.resume(list)
                    }
                    .addOnFailureListener { cont.resume(emptyList()) }
            }
            if (remoteRepayments.isNotEmpty()) {
                repaymentDao.insertRepayments(remoteRepayments)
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
