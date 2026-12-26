package com.duyuni.app.data

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.SystemClock
import android.util.Log
import androidx.room.withTransaction
import com.duyuni.app.model.DebtStatus
import com.duyuni.app.model.DebtTransaction
import com.duyuni.app.model.Person
import com.duyuni.app.model.Repayment
import com.duyuni.app.model.TransactionType
import com.duyuni.app.notifications.ReminderScheduler
import com.duyuni.app.util.AppStrings
import com.duyuni.app.util.TrustedClock
import com.google.android.gms.tasks.Task
import com.google.firebase.FirebaseApp
import com.google.firebase.Timestamp
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.Source
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Date
import java.util.concurrent.TimeoutException
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

enum class SyncStatus {
    SYNCED,
    SYNCING,
    LOCAL_ONLY,
    ERROR
}

sealed class SyncMessage {
    data object Offline : SyncMessage()
    data object Syncing : SyncMessage()
    data object Synced : SyncMessage()
    data object DeferredTimeout : SyncMessage()
    data class Error(
        val errorCode: String? = null,
        val detail: String? = null,
        val isRetryable: Boolean = false
    ) : SyncMessage()
}

data class SyncState(
    val status: SyncStatus = SyncStatus.LOCAL_ONLY,
    val lastSyncTime: Long? = null,
    val message: SyncMessage = SyncMessage.Offline
) {
    fun resolveMessage(strings: AppStrings): String = when (message) {
        is SyncMessage.Offline -> strings.syncStatusOffline
        is SyncMessage.Syncing -> strings.syncStatusSyncing
        is SyncMessage.Synced -> strings.syncStatusSynced
        is SyncMessage.DeferredTimeout -> strings.syncStatusDeferredTimeout
        is SyncMessage.Error -> {
            val detailText = message.detail?.takeIf { it.isNotBlank() } ?: strings.syncStatusOffline
            if (!message.errorCode.isNullOrBlank()) {
                "(${message.errorCode}): $detailText"
            } else {
                detailText
            }
        }
    }
}

internal data class RemoteFetchResult<T>(
    val items: List<T>,
    val maxServerUpdatedAtMs: Long = 0L
)

internal data class ClockProbeResult(
    val serverTimeMs: Long,
    val roundTripMs: Long,
    val localTimeMs: Long
)

internal interface SyncTransport {
    suspend fun probeServerTime(userId: String): ClockProbeResult? = null
    suspend fun fetchRemotePeople(userId: String, sinceServerTimeMs: Long = 0L): RemoteFetchResult<Person>
    suspend fun fetchRemoteTransactions(userId: String, sinceServerTimeMs: Long = 0L): RemoteFetchResult<DebtTransaction>
    suspend fun fetchRemoteRepayments(userId: String, sinceServerTimeMs: Long = 0L): RemoteFetchResult<Repayment>
    suspend fun pushPeopleBatch(userId: String, people: List<Person>): Boolean
    suspend fun pushTransactionsBatch(userId: String, transactions: List<DebtTransaction>): Boolean
    suspend fun pushRepaymentsBatch(userId: String, repayments: List<Repayment>): Boolean
}

class FirestoreSyncManager(
    private val context: Context,
    private val appDb: AppDatabase
) {
    private val _syncState = MutableStateFlow(SyncState())
    val syncState: StateFlow<SyncState> = _syncState.asStateFlow()

    fun resetSyncState() {
        _syncState.value = SyncState()
    }

    private val syncPrefs by lazy {
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    private val syncMutex = Mutex()

    private var firestore: FirebaseFirestore? = null

    internal var testTransport: SyncTransport? = null
    internal var fetchTimeoutMs: Long = FETCH_TIMEOUT_MS
    internal var lastReconcileWasFullForTesting: Boolean = false
    internal var lastReconciledTxCountForTesting: Int = 0

    init {
        try {
            if (FirebaseApp.getApps(context).isNotEmpty()) {
                firestore = FirebaseFirestore.getInstance()
            }
        } catch (e: Exception) {
            Log.w("FirestoreSyncManager", "Firebase not available: ${e.message}")
        }
    }

    internal fun getLastSyncServerTime(userId: String): Long =
        syncPrefs.getLong(lastSyncKey(userId), 0L)

    private fun saveLastSyncServerTime(userId: String, serverTimeMs: Long) {
        syncPrefs.edit().putLong(lastSyncKey(userId), serverTimeMs).apply()
    }

    internal fun clearSyncCursorForTesting(userId: String) {
        resetSyncCursor(context, userId)
    }

    private fun isInitialDirtyBackfillDone(userId: String): Boolean =
        syncPrefs.getBoolean(initialDirtyBackfillKey(userId), false)

    internal fun isInitialDirtyBackfillDoneForTesting(userId: String): Boolean =
        isInitialDirtyBackfillDone(userId)

    private fun setInitialDirtyBackfillDone(userId: String) {
        syncPrefs.edit().putBoolean(initialDirtyBackfillKey(userId), true).apply()
    }

    private fun isLoginOrUserSwitch(userId: String): Boolean =
        syncPrefs.getString(ACTIVE_SYNC_USER_KEY, null) != userId

    private fun markUserReconciled(userId: String) {
        syncPrefs.edit().putString(ACTIVE_SYNC_USER_KEY, userId).apply()
    }

    private fun lastSyncKey(userId: String): String = "lastSyncServerTime_$userId"

    private fun initialDirtyBackfillKey(userId: String): String = "initialDirtyBackfillDone_$userId"

    companion object {
        private const val PREFS_NAME = "sync_cursor_prefs"
        private const val ACTIVE_SYNC_USER_KEY = "activeSyncUserId"
        private const val PUSH_BATCH_SIZE = 150
        private const val BATCH_PUSH_TIMEOUT_MS = 60_000L
        private const val FETCH_TIMEOUT_MS = 30_000L
        private const val MAX_REMOTE_AMOUNT = 1e12

        internal fun isRetryableFirestoreError(e: FirebaseFirestoreException): Boolean {
            return when (e.code) {
                FirebaseFirestoreException.Code.UNAVAILABLE,
                FirebaseFirestoreException.Code.DEADLINE_EXCEEDED,
                FirebaseFirestoreException.Code.ABORTED,
                FirebaseFirestoreException.Code.INTERNAL,
                FirebaseFirestoreException.Code.UNKNOWN,
                FirebaseFirestoreException.Code.RESOURCE_EXHAUSTED -> true
                else -> false
            }
        }

        internal fun isRetryableNetworkException(e: Throwable?): Boolean {
            var cur = e
            var depth = 0
            while (cur != null && depth < 5) {
                when (cur) {
                    is FirebaseFirestoreException -> return isRetryableFirestoreError(cur)
                    is TimeoutException, is java.io.IOException -> return true
                }
                cur = cur.cause
                depth++
            }
            return false
        }

        internal fun parseRemoteTransactionData(
            docId: String,
            fallbackUserId: String,
            currentServerTimeMs: Long,
            id: String?,
            userId: String?,
            personId: String?,
            typeStr: String?,
            amount: Double?,
            currencyCode: String?,
            transactionDate: Long?,
            dueDate: Long?,
            note: String?,
            statusStr: String?,
            reminderDaysBefore: Long?,
            createdAt: Long?,
            updatedAt: Long?,
            remoteServerUpdatedAtMs: Long?,
            isDeleted: Boolean?
        ): DebtTransaction? {
            val resolvedAmount = amount ?: Double.NaN
            if (!resolvedAmount.isFinite() || resolvedAmount <= 0.0 || resolvedAmount > MAX_REMOTE_AMOUNT) {
                Log.w(
                    "FirestoreSyncManager",
                    "Skipping invalid remote transaction $docId with amount=$amount"
                )
                return null
            }
            val resolvedType = typeStr?.let { raw ->
                runCatching { enumValueOf<TransactionType>(raw) }.getOrElse {
                    Log.w(
                        "FirestoreSyncManager",
                        "Unknown TransactionType '$raw' for remote tx $docId; defaulting to LENT"
                    )
                    TransactionType.LENT
                }
            } ?: TransactionType.LENT
            val resolvedStatus = statusStr?.let { raw ->
                runCatching { enumValueOf<DebtStatus>(raw) }.getOrElse {
                    Log.w(
                        "FirestoreSyncManager",
                        "Unknown DebtStatus '$raw' for remote tx $docId; defaulting to ACTIVE"
                    )
                    DebtStatus.ACTIVE
                }
            } ?: DebtStatus.ACTIVE
            val resolvedCreatedAt = createdAt ?: currentServerTimeMs
            val rawUpdatedAt = updatedAt ?: createdAt ?: 0L
            val sanitizedUpdatedAt = TrustedClock.sanitizeRemoteTimestamp(
                remoteUpdatedAt = rawUpdatedAt,
                currentServerTimeMs = currentServerTimeMs,
                remoteServerUpdatedAtMs = remoteServerUpdatedAtMs
            )
            return DebtTransaction(
                id = id ?: docId,
                userId = userId ?: fallbackUserId,
                personId = personId ?: "",
                type = resolvedType,
                amount = resolvedAmount,
                currencyCode = currencyCode ?: "DZD",
                transactionDate = transactionDate ?: currentServerTimeMs,
                dueDate = dueDate,
                note = note ?: "",
                status = resolvedStatus,
                reminderDaysBefore = reminderDaysBefore?.toInt(),
                createdAt = resolvedCreatedAt,
                updatedAt = sanitizedUpdatedAt,
                isDeleted = isDeleted ?: false,
                isDirty = false
            )
        }

        fun resetSyncCursor(context: Context, userId: String) {
            val prefs = context.applicationContext
                .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val editor = prefs.edit()
                .remove("lastSyncServerTime_$userId")
                .remove("initialDirtyBackfillDone_$userId")
            if (prefs.getString(ACTIVE_SYNC_USER_KEY, null) == userId) {
                editor.remove(ACTIVE_SYNC_USER_KEY)
            }
            editor.commit()
        }
    }

    private suspend fun <T> awaitTask(task: Task<T>): T = suspendCancellableCoroutine { cont ->
        task.addOnSuccessListener { result ->
            if (cont.isActive) cont.resume(result)
        }.addOnFailureListener { e ->
            if (cont.isActive) cont.resumeWithException(e)
        }
    }

    private suspend fun <T> awaitQueryWithTimeout(
        task: Task<T>,
        collectionName: String
    ): T {
        return withTimeoutOrNull(fetchTimeoutMs) {
            awaitTask(task)
        } ?: throw TimeoutException("Timed out fetching $collectionName from Firestore after ${fetchTimeoutMs}ms")
    }

    internal fun isNetworkConnected(): Boolean {
        return try {
            val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return false
            val network = cm.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(network) ?: return false
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        } catch (_: Exception) {
            false
        }
    }

    private fun createFirestoreTransport(db: FirebaseFirestore): SyncTransport = object : SyncTransport {
        override suspend fun probeServerTime(userId: String): ClockProbeResult? {
            val clockDocRef = db.collection("users")
                .document(userId)
                .collection("meta")
                .document("clock")
            val startWallMs = TrustedClock.systemTimeProvider()
            val startMonoMs = SystemClock.elapsedRealtime()
            awaitTask(clockDocRef.set(mapOf("timestamp" to FieldValue.serverTimestamp())))
            val snapshot = awaitTask(clockDocRef.get(Source.SERVER))
            val endMonoMs = SystemClock.elapsedRealtime()
            val endWallMs = TrustedClock.systemTimeProvider()
            val serverTimeMs = snapshot.getTimestamp("timestamp")?.toDate()?.time ?: return null
            val roundTripMs = (endMonoMs - startMonoMs).coerceAtLeast(0L)
            val localTimeMs = startWallMs + ((endWallMs - startWallMs).coerceAtLeast(0L) / 2L)
            return ClockProbeResult(
                serverTimeMs = serverTimeMs,
                roundTripMs = roundTripMs,
                localTimeMs = localTimeMs
            )
        }

        override suspend fun fetchRemotePeople(
            userId: String,
            sinceServerTimeMs: Long
        ): RemoteFetchResult<Person> {
            val collectionRef = db.collection("users").document(userId).collection("people")
            val query = if (sinceServerTimeMs > 0L) {
                collectionRef.whereGreaterThanOrEqualTo(
                    "serverUpdatedAt",
                    Timestamp(Date(sinceServerTimeMs))
                )
            } else {
                collectionRef
            }
            val querySnapshot = if (sinceServerTimeMs == 0L) {
                awaitQueryWithTimeout(query.get(Source.SERVER), "people")
            } else {
                awaitQueryWithTimeout(query.get(), "people")
            }
            val currentServerTime = TrustedClock.now(context)
            var maxServerUpdatedAt = 0L
            val items = querySnapshot.documents.mapNotNull { doc ->
                try {
                    val createdAt = doc.getLong("createdAt") ?: currentServerTime
                    val rawUpdatedAt = doc.getLong("updatedAt") ?: doc.getLong("createdAt") ?: 0L
                    val remoteServerUpdatedAt = doc.getTimestamp("serverUpdatedAt")?.toDate()?.time
                    if (remoteServerUpdatedAt != null && remoteServerUpdatedAt > maxServerUpdatedAt) {
                        maxServerUpdatedAt = remoteServerUpdatedAt
                    }
                    val sanitizedUpdatedAt = TrustedClock.sanitizeRemoteTimestamp(
                        remoteUpdatedAt = rawUpdatedAt,
                        currentServerTimeMs = currentServerTime,
                        remoteServerUpdatedAtMs = remoteServerUpdatedAt
                    )
                    Person(
                        id = doc.getString("id") ?: doc.id,
                        userId = doc.getString("userId") ?: userId,
                        firstName = doc.getString("firstName") ?: "",
                        lastName = doc.getString("lastName") ?: "",
                        phoneNumber = doc.getString("phoneNumber") ?: "",
                        notes = doc.getString("notes") ?: "",
                        createdAt = createdAt,
                        updatedAt = sanitizedUpdatedAt,
                        isDeleted = doc.getBoolean("isDeleted") ?: false,
                        isArchived = doc.getBoolean("isArchived") ?: false,
                        isDirty = false
                    )
                } catch (_: Exception) {
                    null
                }
            }
            return RemoteFetchResult(items = items, maxServerUpdatedAtMs = maxServerUpdatedAt)
        }

        override suspend fun fetchRemoteTransactions(
            userId: String,
            sinceServerTimeMs: Long
        ): RemoteFetchResult<DebtTransaction> {
            val collectionRef = db.collection("users").document(userId).collection("transactions")
            val query = if (sinceServerTimeMs > 0L) {
                collectionRef.whereGreaterThanOrEqualTo(
                    "serverUpdatedAt",
                    Timestamp(Date(sinceServerTimeMs))
                )
            } else {
                collectionRef
            }
            val querySnapshot = if (sinceServerTimeMs == 0L) {
                awaitQueryWithTimeout(query.get(Source.SERVER), "transactions")
            } else {
                awaitQueryWithTimeout(query.get(), "transactions")
            }
            val currentServerTime = TrustedClock.now(context)
            var maxServerUpdatedAt = 0L
            val items = querySnapshot.documents.mapNotNull { doc ->
                try {
                    val remoteServerUpdatedAt = doc.getTimestamp("serverUpdatedAt")?.toDate()?.time
                    if (remoteServerUpdatedAt != null && remoteServerUpdatedAt > maxServerUpdatedAt) {
                        maxServerUpdatedAt = remoteServerUpdatedAt
                    }
                    parseRemoteTransactionData(
                        docId = doc.id,
                        fallbackUserId = userId,
                        currentServerTimeMs = currentServerTime,
                        id = doc.getString("id"),
                        userId = doc.getString("userId"),
                        personId = doc.getString("personId"),
                        typeStr = doc.getString("type"),
                        amount = doc.getDouble("amount"),
                        currencyCode = doc.getString("currencyCode"),
                        transactionDate = doc.getLong("transactionDate"),
                        dueDate = doc.getLong("dueDate"),
                        note = doc.getString("note"),
                        statusStr = doc.getString("status"),
                        reminderDaysBefore = doc.getLong("reminderDaysBefore"),
                        createdAt = doc.getLong("createdAt"),
                        updatedAt = doc.getLong("updatedAt"),
                        remoteServerUpdatedAtMs = remoteServerUpdatedAt,
                        isDeleted = doc.getBoolean("isDeleted")
                    )
                } catch (_: Exception) {
                    null
                }
            }
            return RemoteFetchResult(items = items, maxServerUpdatedAtMs = maxServerUpdatedAt)
        }

        override suspend fun fetchRemoteRepayments(
            userId: String,
            sinceServerTimeMs: Long
        ): RemoteFetchResult<Repayment> {
            val collectionRef = db.collection("users").document(userId).collection("repayments")
            val query = if (sinceServerTimeMs > 0L) {
                collectionRef.whereGreaterThanOrEqualTo(
                    "serverUpdatedAt",
                    Timestamp(Date(sinceServerTimeMs))
                )
            } else {
                collectionRef
            }
            val querySnapshot = if (sinceServerTimeMs == 0L) {
                awaitQueryWithTimeout(query.get(Source.SERVER), "repayments")
            } else {
                awaitQueryWithTimeout(query.get(), "repayments")
            }
            val currentServerTime = TrustedClock.now(context)
            var maxServerUpdatedAt = 0L
            val items = querySnapshot.documents.mapNotNull { doc ->
                try {
                    val createdAt = doc.getLong("createdAt") ?: currentServerTime
                    val rawUpdatedAt = doc.getLong("updatedAt") ?: doc.getLong("createdAt") ?: 0L
                    val remoteServerUpdatedAt = doc.getTimestamp("serverUpdatedAt")?.toDate()?.time
                    if (remoteServerUpdatedAt != null && remoteServerUpdatedAt > maxServerUpdatedAt) {
                        maxServerUpdatedAt = remoteServerUpdatedAt
                    }
                    val sanitizedUpdatedAt = TrustedClock.sanitizeRemoteTimestamp(
                        remoteUpdatedAt = rawUpdatedAt,
                        currentServerTimeMs = currentServerTime,
                        remoteServerUpdatedAtMs = remoteServerUpdatedAt
                    )
                    Repayment(
                        id = doc.getString("id") ?: doc.id,
                        userId = doc.getString("userId") ?: userId,
                        transactionId = doc.getString("transactionId") ?: "",
                        personId = doc.getString("personId") ?: "",
                        amount = doc.getDouble("amount") ?: 0.0,
                        repaymentDate = doc.getLong("repaymentDate") ?: currentServerTime,
                        note = doc.getString("note") ?: "",
                        createdAt = createdAt,
                        updatedAt = sanitizedUpdatedAt,
                        isDeleted = doc.getBoolean("isDeleted") ?: false,
                        isDirty = false
                    )
                } catch (_: Exception) {
                    null
                }
            }
            return RemoteFetchResult(items = items, maxServerUpdatedAtMs = maxServerUpdatedAt)
        }

        override suspend fun pushPeopleBatch(userId: String, people: List<Person>): Boolean {
            if (people.isEmpty()) return true
            val batch = db.batch()
            val collectionRef = db.collection("users").document(userId).collection("people")
            for (person in people) {
                val data = mapOf(
                    "id" to person.id,
                    "userId" to person.userId,
                    "firstName" to person.firstName,
                    "lastName" to person.lastName,
                    "phoneNumber" to person.phoneNumber,
                    "notes" to person.notes,
                    "createdAt" to person.createdAt,
                    "updatedAt" to person.updatedAt,
                    "serverUpdatedAt" to FieldValue.serverTimestamp(),
                    "isDeleted" to person.isDeleted,
                    "isArchived" to person.isArchived
                )
                batch.set(collectionRef.document(person.id), data, SetOptions.merge())
            }
            val committed = withTimeoutOrNull(BATCH_PUSH_TIMEOUT_MS) {
                awaitTask(batch.commit())
                true
            } ?: false
            if (!committed) {
                Log.w("FirestoreSyncManager", "Timed out committing people batch (${people.size} items); leaving isDirty = 1.")
            }
            return committed
        }

        override suspend fun pushTransactionsBatch(userId: String, transactions: List<DebtTransaction>): Boolean {
            if (transactions.isEmpty()) return true
            val batch = db.batch()
            val collectionRef = db.collection("users").document(userId).collection("transactions")
            for (transaction in transactions) {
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
                    "serverUpdatedAt" to FieldValue.serverTimestamp(),
                    "isDeleted" to transaction.isDeleted
                )
                batch.set(collectionRef.document(transaction.id), data, SetOptions.merge())
            }
            val committed = withTimeoutOrNull(BATCH_PUSH_TIMEOUT_MS) {
                awaitTask(batch.commit())
                true
            } ?: false
            if (!committed) {
                Log.w("FirestoreSyncManager", "Timed out committing transactions batch (${transactions.size} items); leaving isDirty = 1.")
            }
            return committed
        }

        override suspend fun pushRepaymentsBatch(userId: String, repayments: List<Repayment>): Boolean {
            if (repayments.isEmpty()) return true
            val batch = db.batch()
            val collectionRef = db.collection("users").document(userId).collection("repayments")
            for (repayment in repayments) {
                val data = mapOf(
                    "id" to repayment.id,
                    "userId" to repayment.userId,
                    "transactionId" to repayment.transactionId,
                    "personId" to repayment.personId,
                    "amount" to repayment.amount,
                    "repaymentDate" to repayment.repaymentDate,
                    "note" to repayment.note,
                    "createdAt" to repayment.createdAt,
                    "updatedAt" to repayment.updatedAt,
                    "serverUpdatedAt" to FieldValue.serverTimestamp(),
                    "isDeleted" to repayment.isDeleted
                )
                batch.set(collectionRef.document(repayment.id), data, SetOptions.merge())
            }
            val committed = withTimeoutOrNull(BATCH_PUSH_TIMEOUT_MS) {
                awaitTask(batch.commit())
                true
            } ?: false
            if (!committed) {
                Log.w("FirestoreSyncManager", "Timed out committing repayments batch (${repayments.size} items); leaving isDirty = 1.")
            }
            return committed
        }
    }

    suspend fun syncUserData(userId: String, isLocalOnly: Boolean = false) = withContext(Dispatchers.IO) {
        syncMutex.withLock {
            val transport = testTransport ?: firestore?.let { createFirestoreTransport(it) }
            val isOfflineRealTransport = testTransport == null && !isNetworkConnected()
            if (isLocalOnly || transport == null || userId == "guest" || isOfflineRealTransport) {
                _syncState.value = SyncState(
                    status = SyncStatus.LOCAL_ONLY,
                    lastSyncTime = _syncState.value.lastSyncTime,
                    message = SyncMessage.Offline
                )
                return@withLock
            }

            _syncState.value = _syncState.value.copy(
                status = SyncStatus.SYNCING,
                message = SyncMessage.Syncing
            )

            try {
                val personDao = appDb.personDao()
                val txDao = appDb.transactionDao()
                val repaymentDao = appDb.repaymentDao()

                // 1. TRUE SERVER-TIME PROBE (NEVER DERIVE CLOCK OFFSET FROM PULLED DOCUMENTS)
                var probedServerTimeMs: Long? = null
                try {
                    val probe = withTimeoutOrNull(TrustedClock.MAX_CALIBRATION_RTT_MS) {
                        transport.probeServerTime(userId)
                    }
                    if (probe != null) {
                        if (probe.roundTripMs > TrustedClock.MAX_CALIBRATION_RTT_MS) {
                            Log.w(
                                "FirestoreSyncManager",
                                "Clock probe RTT (${probe.roundTripMs}ms) > ${TrustedClock.MAX_CALIBRATION_RTT_MS}ms; keeping previous offset."
                            )
                        } else {
                            TrustedClock.updateFromServerTime(
                                context = context,
                                serverTimeMs = probe.serverTimeMs,
                                localTimeMs = probe.localTimeMs,
                                roundTripMs = probe.roundTripMs
                            )
                            probedServerTimeMs = probe.serverTimeMs
                        }
                    } else {
                        Log.w(
                            "FirestoreSyncManager",
                            "Clock probe unavailable or timed out after ${TrustedClock.MAX_CALIBRATION_RTT_MS}ms; keeping previous offset."
                        )
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Log.w("FirestoreSyncManager", "Clock probe failed; keeping previous offset: ${e.message}")
                }

                // 2. INCREMENTAL PULL USING LAST SYNC SERVER CURSOR (30s FETCH TIMEOUT)
                val lastSyncServerTime = getLastSyncServerTime(userId)
                val remotePeopleRes = withTimeoutOrNull(fetchTimeoutMs) {
                    transport.fetchRemotePeople(userId, lastSyncServerTime)
                } ?: throw TimeoutException("Timed out fetching people after ${fetchTimeoutMs}ms")
                val remoteTxsRes = withTimeoutOrNull(fetchTimeoutMs) {
                    transport.fetchRemoteTransactions(userId, lastSyncServerTime)
                } ?: throw TimeoutException("Timed out fetching transactions after ${fetchTimeoutMs}ms")
                val remoteRepaymentsRes = withTimeoutOrNull(fetchTimeoutMs) {
                    transport.fetchRemoteRepayments(userId, lastSyncServerTime)
                } ?: throw TimeoutException("Timed out fetching repayments after ${fetchTimeoutMs}ms")

                val maxReturnedServerTime = maxOf(
                    remotePeopleRes.maxServerUpdatedAtMs,
                    remoteTxsRes.maxServerUpdatedAtMs,
                    remoteRepaymentsRes.maxServerUpdatedAtMs
                )
                val currentServerTime = TrustedClock.now(context)

                val remotePeople = remotePeopleRes.items.map { remote ->
                    val sanitized = TrustedClock.sanitizeRemoteTimestamp(remote.updatedAt, currentServerTime)
                    remote.copy(updatedAt = sanitized, isDirty = false)
                }
                val remoteTxs = remoteTxsRes.items.map { remote ->
                    val sanitized = TrustedClock.sanitizeRemoteTimestamp(remote.updatedAt, currentServerTime)
                    remote.copy(updatedAt = sanitized, isDirty = false)
                }
                val remoteRepayments = remoteRepaymentsRes.items.map { remote ->
                    val sanitized = TrustedClock.sanitizeRemoteTimestamp(remote.updatedAt, currentServerTime)
                    remote.copy(updatedAt = sanitized, isDirty = false)
                }

                // 3. LOAD LOCAL STATE TO COMPARE AGAINST PULLED CHANGES (INCLUDING SOFT-DELETED ITEMS)
                val localPeopleMap = personDao.getAllPeopleListDirect(userId).associateBy { it.id }
                val localTxsMap = txDao.getAllTransactionsListDirect(userId).associateBy { it.id }
                val localRepaymentsMap = repaymentDao.getAllRepaymentsListDirect(userId).associateBy { it.id }

                // 4. PULL-COMPARE-MERGE (Last-Write-Wins via updatedAt; on equal timestamp prefer isDeleted = true)
                val peopleToSaveLocally = remotePeople.filter { remote ->
                    val local = localPeopleMap[remote.id]
                    local == null ||
                        remote.updatedAt > local.updatedAt ||
                        (remote.updatedAt == local.updatedAt && remote.isDeleted && !local.isDeleted)
                }
                val txsToSaveLocally = remoteTxs.filter { remote ->
                    val local = localTxsMap[remote.id]
                    local == null ||
                        remote.updatedAt > local.updatedAt ||
                        (remote.updatedAt == local.updatedAt && remote.isDeleted && !local.isDeleted)
                }
                val repaymentsToSaveLocally = remoteRepayments.filter { remote ->
                    val local = localRepaymentsMap[remote.id]
                    local == null ||
                        remote.updatedAt > local.updatedAt ||
                        (remote.updatedAt == local.updatedAt && remote.isDeleted && !local.isDeleted)
                }

                // On first full sync (cursor == 0L), mark pre-v5 local records missing remotely as isDirty = 1 once
                val shouldBackfillPreMigration = lastSyncServerTime == 0L && !isInitialDirtyBackfillDone(userId)
                val missingPersonIds = if (shouldBackfillPreMigration) {
                    val remotePersonIds = remotePeople.mapTo(HashSet()) { it.id }
                    localPeopleMap.values
                        .filter { !it.isDirty && it.id !in remotePersonIds }
                        .map { it.id }
                } else {
                    emptyList()
                }
                val missingTxIds = if (shouldBackfillPreMigration) {
                    val remoteTxIds = remoteTxs.mapTo(HashSet()) { it.id }
                    localTxsMap.values
                        .filter { !it.isDirty && it.id !in remoteTxIds }
                        .map { it.id }
                } else {
                    emptyList()
                }
                val missingRepaymentIds = if (shouldBackfillPreMigration) {
                    val remoteRepaymentIds = remoteRepayments.mapTo(HashSet()) { it.id }
                    localRepaymentsMap.values
                        .filter { !it.isDirty && it.id !in remoteRepaymentIds }
                        .map { it.id }
                } else {
                    emptyList()
                }

                // 5. APPLY REMOTE WINNERS & FIRST-SYNC DIRTY BACKFILL ATOMICALLY
                val recomputedTxIds = mutableListOf<String>()
                if (peopleToSaveLocally.isNotEmpty() || txsToSaveLocally.isNotEmpty() || repaymentsToSaveLocally.isNotEmpty() ||
                    missingPersonIds.isNotEmpty() || missingTxIds.isNotEmpty() || missingRepaymentIds.isNotEmpty()
                ) {
                    appDb.withTransaction {
                        if (peopleToSaveLocally.isNotEmpty()) {
                            personDao.insertSyncedPeople(peopleToSaveLocally)
                        }
                        if (txsToSaveLocally.isNotEmpty()) {
                            txDao.insertSyncedTransactions(txsToSaveLocally)
                        }
                        if (repaymentsToSaveLocally.isNotEmpty()) {
                            repaymentDao.insertSyncedRepayments(repaymentsToSaveLocally)
                        }
                        for (chunk in missingPersonIds.chunked(PUSH_BATCH_SIZE)) {
                            personDao.markPeopleDirty(chunk)
                        }
                        for (chunk in missingTxIds.chunked(PUSH_BATCH_SIZE)) {
                            txDao.markTransactionsDirty(chunk)
                        }
                        for (chunk in missingRepaymentIds.chunked(PUSH_BATCH_SIZE)) {
                            repaymentDao.markRepaymentsDirty(chunk)
                        }

                        val affectedTxIds = (
                            txsToSaveLocally.filter { !it.isDeleted }.map { it.id } +
                                repaymentsToSaveLocally.map { it.transactionId }
                            ).distinct()
                        if (affectedTxIds.isNotEmpty()) {
                            val recomputeNow = TrustedClock.now(context)
                            for (idChunk in affectedTxIds.chunked(PUSH_BATCH_SIZE)) {
                                val affectedTxs = txDao.getTransactionsByIdsDirect(userId, idChunk)
                                if (affectedTxs.isEmpty()) continue
                                val repaymentsByTx = repaymentDao
                                    .getRepaymentsForTransactionsDirect(userId, affectedTxs.map { it.id })
                                    .groupBy { it.transactionId }
                                for (tx in affectedTxs) {
                                    val totalRepaid = (repaymentsByTx[tx.id] ?: emptyList()).sumOf { it.amount }
                                    val remaining = maxOf(0.0, tx.amount - totalRepaid)
                                    val recomputedStatus = when {
                                        remaining <= DebtRepository.MONEY_EPSILON -> DebtStatus.PAID
                                        totalRepaid > 0.0 -> DebtStatus.PARTIALLY_PAID
                                        else -> DebtStatus.ACTIVE
                                    }
                                    if (recomputedStatus != tx.status) {
                                        txDao.updateTransaction(
                                            tx.copy(
                                                status = recomputedStatus,
                                                updatedAt = maxOf(tx.updatedAt + 1L, recomputeNow),
                                                isDirty = true
                                            )
                                        )
                                        recomputedTxIds.add(tx.id)
                                    }
                                }
                            }
                        }
                    }
                }

                // 6. RESILIENT BATCH PUSH (CHUNKS OF <= 150); ABORT PUSH PHASE IMMEDIATELY ON TIMEOUT
                val dirtyPeople = personDao.getDirtyPeople(userId)
                val dirtyTxs = txDao.getDirtyTransactions(userId)
                val dirtyRepayments = repaymentDao.getDirtyRepayments(userId)

                // Reconcile local reminder alarms only for changed IDs (or full reconcile on user login/switch)
                val deletedPersonIds = peopleToSaveLocally.filter { it.isDeleted }.mapTo(HashSet()) { it.id }
                val deletedPersonTxIds = if (deletedPersonIds.isEmpty()) {
                    emptyList()
                } else {
                    localTxsMap.values.filter { it.personId in deletedPersonIds }.map { it.id }
                }
                val changedTxIds = (
                    txsToSaveLocally.map { it.id } +
                        recomputedTxIds +
                        deletedPersonTxIds +
                        dirtyTxs.map { it.id }
                    ).distinct()
                reconcileRemindersAfterSync(
                    userId = userId,
                    changedTxIds = changedTxIds,
                    fullReconcile = isLoginOrUserSwitch(userId)
                )
                markUserReconciled(userId)

                var pushTimedOut = false
                try {
                    for (chunk in dirtyPeople.chunked(PUSH_BATCH_SIZE)) {
                        val pushedTimestamps = chunk.map { it.id to it.updatedAt }
                        val committed = transport.pushPeopleBatch(userId, chunk)
                        if (!committed) {
                            pushTimedOut = true
                            break
                        }
                        appDb.withTransaction {
                            for ((id, updatedAt) in pushedTimestamps) {
                                personDao.markPersonCleanIfUnchanged(id, updatedAt)
                            }
                        }
                    }
                    if (!pushTimedOut) {
                        for (chunk in dirtyTxs.chunked(PUSH_BATCH_SIZE)) {
                            val pushedTimestamps = chunk.map { it.id to it.updatedAt }
                            val committed = transport.pushTransactionsBatch(userId, chunk)
                            if (!committed) {
                                pushTimedOut = true
                                break
                            }
                            appDb.withTransaction {
                                for ((id, updatedAt) in pushedTimestamps) {
                                    txDao.markTransactionCleanIfUnchanged(id, updatedAt)
                                }
                            }
                        }
                    }
                    if (!pushTimedOut) {
                        for (chunk in dirtyRepayments.chunked(PUSH_BATCH_SIZE)) {
                            val pushedTimestamps = chunk.map { it.id to it.updatedAt }
                            val committed = transport.pushRepaymentsBatch(userId, chunk)
                            if (!committed) {
                                pushTimedOut = true
                                break
                            }
                            appDb.withTransaction {
                                for ((id, updatedAt) in pushedTimestamps) {
                                    repaymentDao.markRepaymentCleanIfUnchanged(id, updatedAt)
                                }
                            }
                        }
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: FirebaseFirestoreException) {
                    Log.e("FirestoreSyncManager", "Push failed with Firestore code=${e.code}: ${e.message}", e)
                    throw e
                } catch (e: Exception) {
                    Log.e("FirestoreSyncManager", "Push batch failed: ${e.message}", e)
                    throw e
                }

                if (pushTimedOut) {
                    Log.w("FirestoreSyncManager", "Push phase timed out; aborting remaining pushes with dirty items preserved.")
                    _syncState.value = SyncState(
                        status = SyncStatus.LOCAL_ONLY,
                        lastSyncTime = _syncState.value.lastSyncTime,
                        message = SyncMessage.DeferredTimeout
                    )
                    return@withLock
                }

                // 7. ADVANCE SYNC CURSOR & BACKFILL FLAG ONLY AFTER PULL & BATCH PUSHES BOTH SUCCEED
                if (shouldBackfillPreMigration) {
                    setInitialDirtyBackfillDone(userId)
                }
                val nextSyncCursor = when {
                    maxReturnedServerTime > 0L -> maxReturnedServerTime
                    remotePeople.isEmpty() && remoteTxs.isEmpty() && remoteRepayments.isEmpty() &&
                        probedServerTimeMs != null && probedServerTimeMs > 0L -> probedServerTimeMs
                    else -> 0L
                }
                if (nextSyncCursor > lastSyncServerTime) {
                    saveLastSyncServerTime(userId, nextSyncCursor)
                }

                _syncState.value = SyncState(
                    status = SyncStatus.SYNCED,
                    lastSyncTime = TrustedClock.now(context),
                    message = SyncMessage.Synced
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: FirebaseFirestoreException) {
                Log.e("FirestoreSyncManager", "Sync failed (code=${e.code}): ${e.message}", e)
                _syncState.value = SyncState(
                    status = SyncStatus.ERROR,
                    lastSyncTime = _syncState.value.lastSyncTime,
                    message = SyncMessage.Error(
                        errorCode = e.code.name,
                        detail = e.localizedMessage,
                        isRetryable = isRetryableFirestoreError(e)
                    )
                )
            } catch (e: Exception) {
                Log.e("FirestoreSyncManager", "Sync failed: ${e.message}", e)
                _syncState.value = SyncState(
                    status = SyncStatus.ERROR,
                    lastSyncTime = _syncState.value.lastSyncTime,
                    message = SyncMessage.Error(
                        detail = e.localizedMessage,
                        isRetryable = isRetryableNetworkException(e)
                    )
                )
            }
        }
    }

    private suspend fun reconcileRemindersAfterSync(
        userId: String,
        changedTxIds: List<String>,
        fullReconcile: Boolean
    ) {
        try {
            lastReconcileWasFullForTesting = fullReconcile
            lastReconciledTxCountForTesting = 0

            val personDao = appDb.personDao()
            val txDao = appDb.transactionDao()

            if (fullReconcile) {
                val allTxs = txDao.getAllTransactionsListDirect(userId)
                if (allTxs.isEmpty()) return
                val peopleMap = personDao.getAllPeopleListDirect(userId).associateBy { it.id }
                lastReconciledTxCountForTesting = allTxs.size
                reconcileTransactionReminders(allTxs, peopleMap)
            } else {
                if (changedTxIds.isEmpty()) return
                var processedCount = 0
                for (idChunk in changedTxIds.chunked(PUSH_BATCH_SIZE)) {
                    val targetTxs = txDao.getTransactionsByIdsIncludingDeletedDirect(userId, idChunk)
                    if (targetTxs.isEmpty()) continue
                    val peopleIds = targetTxs.map { it.personId }.distinct()
                    val peopleMap = personDao
                        .getPeopleByIdsIncludingDeletedDirect(userId, peopleIds)
                        .associateBy { it.id }
                    processedCount += targetTxs.size
                    reconcileTransactionReminders(targetTxs, peopleMap)
                }
                lastReconciledTxCountForTesting = processedCount
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w("FirestoreSyncManager", "Error reconciling reminders after sync: ${e.message}")
        }
    }

    private fun reconcileTransactionReminders(
        transactions: List<DebtTransaction>,
        peopleMap: Map<String, Person>
    ) {
        for (tx in transactions) {
            if (tx.isDeleted || tx.status == DebtStatus.PAID || tx.dueDate == null || tx.reminderDaysBefore == null) {
                ReminderScheduler.cancelReminder(context, tx.id)
                continue
            }
            val person = peopleMap[tx.personId] ?: run {
                ReminderScheduler.cancelReminder(context, tx.id)
                continue
            }
            if (person.isDeleted) {
                ReminderScheduler.cancelReminder(context, tx.id)
                continue
            }
            ReminderScheduler.scheduleReminder(
                context = context,
                transaction = tx,
                personName = person.fullName,
                skipIfPast = true
            )
        }
    }
}
