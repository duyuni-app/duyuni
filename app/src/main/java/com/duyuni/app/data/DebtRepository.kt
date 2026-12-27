package com.duyuni.app.data

import android.content.Context
import android.util.Log
import com.duyuni.app.model.CurrencyBalance
import com.duyuni.app.model.DebtStatus
import com.duyuni.app.model.DebtTransaction
import com.duyuni.app.model.DueState
import com.duyuni.app.model.OverallDashboardSummary
import com.duyuni.app.model.Person
import com.duyuni.app.model.PersonWithBalance
import com.duyuni.app.model.Repayment
import com.duyuni.app.model.TransactionType
import com.duyuni.app.model.TransactionWithRepayments
import com.duyuni.app.notifications.ReminderScheduler
import com.duyuni.app.util.Formatters
import com.duyuni.app.util.TrustedClock
import androidx.room.withTransaction
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class DebtRepository(
    private val context: Context,
    private val appDb: AppDatabase,
    private val syncManager: FirestoreSyncManager,
    private val isUserActive: (String) -> Boolean = { true }
) {
    private val personDao = appDb.personDao()
    private val txDao = appDb.transactionDao()
    private val repaymentDao = appDb.repaymentDao()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val syncTriggerChannel = Channel<String>(Channel.CONFLATED)
    private val writeMutex = Mutex()

    init {
        scope.launch {
            for (userId in syncTriggerChannel) {
                try {
                    if (!isUserActive(userId)) {
                        continue
                    }
                    // If user is logged into Firebase, syncUserData will push/pull
                    syncManager.syncUserData(userId, isLocalOnly = false)
                    if (isUserActive(userId) && syncManager.syncState.value.status == SyncStatus.SYNCED) {
                        purgeOldTombstones(userId = userId)
                    }
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {}
            }
        }
    }

    fun getPeopleWithBalances(userId: String): Flow<List<PersonWithBalance>> {
        return combine(
            personDao.getPeopleForUser(userId),
            txDao.getTransactionsForUser(userId),
            repaymentDao.getRepaymentsForUser(userId)
        ) { people, transactions, repayments ->
            val repaymentsByTx = repayments.groupBy { it.transactionId }

            people.map { person ->
                val personTxs = transactions.filter { it.personId == person.id }

                val txWithRepaymentsList = personTxs.map { tx ->
                    val txRepayments = repaymentsByTx[tx.id] ?: emptyList()
                    val totalRepaid = txRepayments.sumOf { it.amount }
                    val remaining = maxOf(0.0, tx.amount - totalRepaid)
                    val isPaid = remaining <= MONEY_EPSILON
                    val computedStatus = when {
                        isPaid -> DebtStatus.PAID
                        totalRepaid > 0 -> DebtStatus.PARTIALLY_PAID
                        else -> DebtStatus.ACTIVE
                    }
                    val (dueState, daysDiff) = Formatters.calculateDueState(tx.dueDate, isPaid)

                    TransactionWithRepayments(
                        transaction = tx,
                        personName = person.fullName,
                        repayments = txRepayments,
                        totalRepaid = totalRepaid,
                        remainingAmount = remaining,
                        computedStatus = computedStatus,
                        dueState = dueState,
                        daysDiff = daysDiff
                    )
                }

                var totalLentOrig = 0.0
                var totalBorrowedOrig = 0.0
                var activeCount = 0
                var overdueCount = 0

                val currencyOwedMap = mutableMapOf<String, Double>()
                val currencyUserOwesMap = mutableMapOf<String, Double>()

                for (tw in txWithRepaymentsList) {
                    val curr = tw.transaction.currencyCode
                    if (tw.transaction.type == TransactionType.LENT) {
                        currencyOwedMap[curr] = (currencyOwedMap[curr] ?: 0.0) + tw.remainingAmount
                        if (curr == "DZD") {
                            totalLentOrig += tw.transaction.amount
                        }
                    } else {
                        currencyUserOwesMap[curr] = (currencyUserOwesMap[curr] ?: 0.0) + tw.remainingAmount
                        if (curr == "DZD") {
                            totalBorrowedOrig += tw.transaction.amount
                        }
                    }
                    if (tw.computedStatus != DebtStatus.PAID) {
                        activeCount++
                        if (tw.dueState == DueState.OVERDUE) {
                            overdueCount++
                        }
                    }
                }

                val allCurrencies = txWithRepaymentsList.map { it.transaction.currencyCode }.distinct()
                val balancesByCurrency = allCurrencies.map { curr ->
                    val owed = currencyOwedMap[curr] ?: 0.0
                    val owes = currencyUserOwesMap[curr] ?: 0.0
                    CurrencyBalance(
                        currencyCode = curr,
                        totalOwedToUser = owed,
                        totalUserOwes = owes,
                        netBalance = owed - owes
                    )
                }

                val dzdBalance = balancesByCurrency.find { it.currencyCode == "DZD" }
                val totalOwedToUser = dzdBalance?.totalOwedToUser ?: 0.0
                val totalUserOwes = dzdBalance?.totalUserOwes ?: 0.0

                PersonWithBalance(
                    person = person,
                    totalLentOriginal = totalLentOrig,
                    totalBorrowedOriginal = totalBorrowedOrig,
                    totalOwedToUser = totalOwedToUser,
                    totalUserOwes = totalUserOwes,
                    netBalance = totalOwedToUser - totalUserOwes,
                    activeDebtCount = activeCount,
                    overdueDebtCount = overdueCount,
                    transactions = txWithRepaymentsList,
                    balancesByCurrency = balancesByCurrency
                )
            }
        }
    }

    fun getOverallDashboardSummary(userId: String): Flow<OverallDashboardSummary> {
        return getPeopleWithBalances(userId).map { peopleWithBalances ->
            var activeDebtsCount = 0
            var overdueDebtsCount = 0
            val allTxWithRepayments = mutableListOf<TransactionWithRepayments>()

            for (p in peopleWithBalances) {
                activeDebtsCount += p.activeDebtCount
                overdueDebtsCount += p.overdueDebtCount
                allTxWithRepayments.addAll(p.transactions)
            }

            val allCurrencyBalances = peopleWithBalances.flatMap { it.balancesByCurrency }
            val distinctCurrencies = allCurrencyBalances.map { it.currencyCode }.distinct()
            val summaryBalancesByCurrency = distinctCurrencies.map { curr ->
                val currencyEntries = allCurrencyBalances.filter { it.currencyCode == curr }
                val owed = currencyEntries.sumOf { it.totalOwedToUser }
                val owes = currencyEntries.sumOf { it.totalUserOwes }
                CurrencyBalance(
                    currencyCode = curr,
                    totalOwedToUser = owed,
                    totalUserOwes = owes,
                    netBalance = owed - owes
                )
            }

            val dzdSummary = summaryBalancesByCurrency.find { it.currencyCode == "DZD" }
            val totalOwedToUser = dzdSummary?.totalOwedToUser ?: 0.0
            val totalUserOwes = dzdSummary?.totalUserOwes ?: 0.0

            val overdueList = allTxWithRepayments
                .filter { it.computedStatus != DebtStatus.PAID && it.dueState == DueState.OVERDUE }
                .sortedBy { it.transaction.dueDate }

            val upcomingList = allTxWithRepayments
                .filter {
                    it.computedStatus != DebtStatus.PAID &&
                            (it.dueState == DueState.UPCOMING || it.dueState == DueState.DUE_TODAY)
                }
                .sortedBy { it.transaction.dueDate }

            val recentList = allTxWithRepayments
                .sortedByDescending { it.transaction.createdAt }
                .take(10)

            OverallDashboardSummary(
                totalOwedToUser = totalOwedToUser,
                totalUserOwes = totalUserOwes,
                netBalance = totalOwedToUser - totalUserOwes,
                activeDebtsCount = activeDebtsCount,
                overdueDebtsCount = overdueDebtsCount,
                overdueTransactions = overdueList,
                upcomingTransactions = upcomingList,
                recentTransactions = recentList,
                balancesByCurrency = summaryBalancesByCurrency
            )
        }
    }

    suspend fun addPerson(
        userId: String,
        firstName: String,
        lastName: String,
        phoneNumber: String,
        notes: String
    ): Result<Person> {
        val trimmedFirst = firstName.trim()
        val trimmedLast = lastName.trim()
        if (trimmedFirst.isBlank()) {
            return Result.failure(DebtException(DebtError.FirstNameEmpty))
        }

        val normalizedPhone = Formatters.normalizePhoneNumber(phoneNumber)

        // Check duplicates by normalized phone number if phone is provided
        if (normalizedPhone.isNotBlank()) {
            val existing = personDao.getPeopleListDirect(userId)
            val duplicate = existing.any {
                Formatters.normalizePhoneNumber(it.phoneNumber) == normalizedPhone
            }
            if (duplicate) {
                return Result.failure(DebtException(DebtError.DuplicatePhoneNumber))
            }
        }

        val now = TrustedClock.now(context)
        val person = Person(
            userId = userId,
            firstName = trimmedFirst,
            lastName = trimmedLast,
            phoneNumber = normalizedPhone,
            notes = notes.trim(),
            createdAt = now,
            updatedAt = now,
            isDirty = true
        )
        personDao.insertPerson(person)

        triggerSync(userId)
        return Result.success(person)
    }

    suspend fun updatePerson(person: Person, userId: String): Result<Unit> = writeMutex.withLock {
        if (person.firstName.isBlank()) {
            return@withLock Result.failure(DebtException(DebtError.FirstNameEmpty))
        }
        val normalizedPhone = Formatters.normalizePhoneNumber(person.phoneNumber)
        val result = appDb.withTransaction {
            val existing = personDao.getPersonByIdDirect(person.id)
            if (existing == null || existing.isDeleted || existing.userId != userId) {
                return@withTransaction Result.failure<Unit>(DebtException(DebtError.RecordNotFound))
            }
            val updated = existing.copy(
                firstName = person.firstName.trim(),
                lastName = person.lastName.trim(),
                phoneNumber = normalizedPhone,
                notes = person.notes.trim(),
                updatedAt = TrustedClock.now(context),
                isDirty = true
            )
            personDao.updatePerson(updated)
            Result.success(Unit)
        }
        if (result.isSuccess) {
            triggerSync(userId)
        }
        result
    }

    suspend fun deletePerson(personId: String, userId: String): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val personTxs = txDao.getTransactionsListDirect(userId).filter { it.personId == personId }
            for (tx in personTxs) {
                ReminderScheduler.cancelReminder(context, tx.id)
            }
            val now = TrustedClock.now(context)
            appDb.withTransaction {
                for (tx in personTxs) {
                    repaymentDao.markRepaymentsDeletedForTransaction(tx.id, now)
                }
                repaymentDao.markRepaymentsDeletedForPerson(personId, now)
                txDao.markTransactionsDeletedForPerson(personId, now)
                personDao.markPersonDeleted(personId, now)
            }
            triggerSync(userId)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("DebtRepository", "Error deleting customer $personId: ${e.message}", e)
            Result.failure(e)
        }
    }

    suspend fun deletePeople(personIds: List<String>, userId: String): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            if (personIds.isEmpty()) return@withContext Result.success(Unit)
            val targetTxs = txDao.getTransactionsListDirect(userId).filter { it.personId in personIds }
            for (tx in targetTxs) {
                ReminderScheduler.cancelReminder(context, tx.id)
            }
            val now = TrustedClock.now(context)
            appDb.withTransaction {
                for (tx in targetTxs) {
                    repaymentDao.markRepaymentsDeletedForTransaction(tx.id, now)
                }
                repaymentDao.markRepaymentsDeletedForPeople(personIds, now)
                txDao.markTransactionsDeletedForPeople(personIds, now)
                for (id in personIds) {
                    personDao.markPersonDeleted(id, now)
                }
            }
            triggerSync(userId)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("DebtRepository", "Error deleting customers: ${e.message}", e)
            Result.failure(e)
        }
    }

    suspend fun archivePerson(personId: String, userId: String): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val personTxs = txDao.getTransactionsListDirect(userId).filter { it.personId == personId }
            for (tx in personTxs) {
                ReminderScheduler.cancelReminder(context, tx.id)
            }
            personDao.archivePerson(personId, TrustedClock.now(context))
            triggerSync(userId)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("DebtRepository", "Error archiving customer $personId: ${e.message}", e)
            Result.failure(e)
        }
    }

    suspend fun restorePerson(personId: String, userId: String): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            personDao.restorePerson(personId, TrustedClock.now(context))
            val person = personDao.getPersonByIdDirect(personId)
            if (person != null && !person.isDeleted && !person.isArchived && person.userId == userId) {
                val eligibleTxs = txDao.getTransactionsListDirect(userId).filter {
                    it.personId == personId &&
                        !it.isDeleted &&
                        it.status != DebtStatus.PAID &&
                        it.dueDate != null &&
                        it.reminderDaysBefore != null
                }
                for (tx in eligibleTxs) {
                    ReminderScheduler.scheduleReminder(context, tx, person.fullName, skipIfPast = true)
                }
            }
            triggerSync(userId)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("DebtRepository", "Error restoring customer $personId: ${e.message}", e)
            Result.failure(e)
        }
    }

    suspend fun archivePeople(personIds: List<String>, userId: String): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            if (personIds.isEmpty()) return@withContext Result.success(Unit)
            val idSet = personIds.toSet()
            val targetTxs = txDao.getTransactionsListDirect(userId).filter { it.personId in idSet }
            for (tx in targetTxs) {
                ReminderScheduler.cancelReminder(context, tx.id)
            }
            personDao.archivePeople(personIds, TrustedClock.now(context))
            triggerSync(userId)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("DebtRepository", "Error archiving customers: ${e.message}", e)
            Result.failure(e)
        }
    }

    suspend fun restorePeople(personIds: List<String>, userId: String): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            if (personIds.isEmpty()) return@withContext Result.success(Unit)
            personDao.restorePeople(personIds, TrustedClock.now(context))
            val idSet = personIds.toSet()
            val restoredPeopleById = personDao.getPeopleByIdsIncludingDeletedDirect(userId, personIds)
                .filter { !it.isDeleted && !it.isArchived }
                .associateBy { it.id }
            if (restoredPeopleById.isNotEmpty()) {
                val eligibleTxs = txDao.getTransactionsListDirect(userId).filter {
                    it.personId in idSet &&
                        it.personId in restoredPeopleById &&
                        !it.isDeleted &&
                        it.status != DebtStatus.PAID &&
                        it.dueDate != null &&
                        it.reminderDaysBefore != null
                }
                for (tx in eligibleTxs) {
                    val person = restoredPeopleById[tx.personId] ?: continue
                    ReminderScheduler.scheduleReminder(context, tx, person.fullName, skipIfPast = true)
                }
            }
            triggerSync(userId)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("DebtRepository", "Error restoring customers: ${e.message}", e)
            Result.failure(e)
        }
    }

    suspend fun addTransaction(
        userId: String,
        personId: String,
        personName: String,
        type: TransactionType,
        amount: Double,
        transactionDate: Long,
        dueDate: Long?,
        reminderDaysBefore: Int?,
        note: String,
        currencyCode: String = "DZD"
    ): Result<DebtTransaction> = writeMutex.withLock {
        if (amount <= 0) {
            return@withLock Result.failure(DebtException(DebtError.AmountMustBePositive))
        }
        if (personId.isBlank()) {
            return@withLock Result.failure(DebtException(DebtError.PersonRequired))
        }

        val now = TrustedClock.now(context)
        val tx = DebtTransaction(
            userId = userId,
            personId = personId,
            type = type,
            amount = amount,
            transactionDate = transactionDate,
            dueDate = dueDate,
            reminderDaysBefore = reminderDaysBefore,
            note = note.trim(),
            status = DebtStatus.ACTIVE,
            createdAt = now,
            updatedAt = now,
            currencyCode = currencyCode,
            isDirty = true
        )
        appDb.withTransaction {
            txDao.insertTransaction(tx)
        }

        if (dueDate != null && reminderDaysBefore != null) {
            ReminderScheduler.scheduleReminder(context, tx, personName)
        }

        triggerSync(userId)
        Result.success(tx)
    }

    suspend fun updateTransaction(
        transaction: DebtTransaction,
        personName: String,
        userId: String
    ): Result<Unit> = writeMutex.withLock {
        if (transaction.amount <= 0) {
            return@withLock Result.failure(DebtException(DebtError.AmountMustBePositive))
        }

        val txResult = appDb.withTransaction {
            val existingTx = txDao.getTransactionByIdDirect(transaction.id)
            if (existingTx == null || existingTx.isDeleted || existingTx.userId != userId) {
                return@withTransaction Result.failure<DebtTransaction>(DebtException(DebtError.RecordNotFound))
            }
            val existingRepayments = repaymentDao.getRepaymentsListDirect(userId)
                .filter { it.transactionId == transaction.id }
            val alreadyRepaid = existingRepayments.sumOf { it.amount }

            if (transaction.amount + MONEY_EPSILON < alreadyRepaid) {
                return@withTransaction Result.failure<DebtTransaction>(
                    DebtException(DebtError.AmountBelowAlreadyRepaid)
                )
            }

            val remaining = maxOf(0.0, transaction.amount - alreadyRepaid)
            val newStatus = when {
                remaining <= MONEY_EPSILON -> DebtStatus.PAID
                alreadyRepaid > 0.0 -> DebtStatus.PARTIALLY_PAID
                else -> DebtStatus.ACTIVE
            }

            val now = TrustedClock.now(context)
            val personChanged = existingTx.personId != transaction.personId
            if (personChanged) {
                val targetPerson = personDao.getPersonByIdDirect(transaction.personId)
                if (targetPerson == null || targetPerson.isDeleted || targetPerson.isArchived || targetPerson.userId != userId) {
                    return@withTransaction Result.failure<DebtTransaction>(
                        DebtException(DebtError.CannotMoveToArchivedOrDeletedPerson)
                    )
                }
            }
            val hasMismatchedRepaymentPerson = existingRepayments.any { it.personId != transaction.personId }
            if (personChanged || hasMismatchedRepaymentPerson) {
                repaymentDao.updatePersonForTransactionRepayments(
                    transactionId = transaction.id,
                    userId = userId,
                    newPersonId = transaction.personId,
                    timestamp = now
                )
            }

            val updated = existingTx.copy(
                personId = transaction.personId,
                type = transaction.type,
                amount = transaction.amount,
                transactionDate = transaction.transactionDate,
                dueDate = transaction.dueDate,
                reminderDaysBefore = transaction.reminderDaysBefore,
                note = transaction.note.trim(),
                currencyCode = transaction.currencyCode,
                status = newStatus,
                updatedAt = now,
                isDirty = true
            )
            txDao.updateTransaction(updated)
            Result.success(updated)
        }

        val updated = txResult.getOrElse { error ->
            return@withLock Result.failure(error)
        }

        val owner = personDao.getPersonByIdDirect(updated.personId)
        val ownerEligibleForReminder = owner == null || (!owner.isDeleted && !owner.isArchived)
        if (ownerEligibleForReminder && updated.status != DebtStatus.PAID && updated.dueDate != null && updated.reminderDaysBefore != null) {
            ReminderScheduler.scheduleReminder(context, updated, personName)
        } else {
            ReminderScheduler.cancelReminder(context, updated.id)
        }

        triggerSync(userId)
        Result.success(Unit)
    }

    suspend fun deleteTransaction(transactionId: String, userId: String): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            ReminderScheduler.cancelReminder(context, transactionId)
            val now = TrustedClock.now(context)
            val updatedRows = appDb.withTransaction {
                repaymentDao.markRepaymentsDeletedForTransaction(transactionId, now)
                txDao.markTransactionDeleted(transactionId, now)
            }
            if (updatedRows <= 0) {
                return@withContext Result.failure(DebtException(DebtError.TransactionDeleteFailed))
            }
            triggerSync(userId)
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e("DebtRepository", "Error deleting transaction $transactionId: ${e.message}", e)
            Result.failure(e)
        }
    }

    suspend fun recordRepayment(
        userId: String,
        transactionId: String,
        personId: String,
        amount: Double,
        repaymentDate: Long,
        note: String
    ): Result<Repayment> = writeMutex.withLock {
        if (amount <= 0) {
            return@withLock Result.failure(DebtException(DebtError.RepaymentAmountMustBePositive))
        }

        val txResult = appDb.withTransaction {
            val txList = txDao.getTransactionsListDirect(userId)
            val tx = txList.find { it.id == transactionId }
                ?: return@withTransaction Result.failure<Pair<Repayment, Boolean>>(
                    DebtException(DebtError.TransactionNotFound)
                )

            val existingRepayments = repaymentDao.getRepaymentsListDirect(userId)
                .filter { it.transactionId == transactionId }
            val alreadyRepaid = existingRepayments.sumOf { it.amount }
            val remaining = maxOf(0.0, tx.amount - alreadyRepaid)

            if (remaining <= MONEY_EPSILON || amount > (remaining + MONEY_EPSILON)) {
                return@withTransaction Result.failure<Pair<Repayment, Boolean>>(
                    DebtException(DebtError.RepaymentExceedsRemaining(remaining, tx.currencyCode))
                )
            }

            val now = TrustedClock.now(context)
            val repayment = Repayment(
                userId = userId,
                transactionId = transactionId,
                personId = personId,
                amount = amount,
                repaymentDate = repaymentDate,
                note = note.trim(),
                createdAt = now,
                updatedAt = now,
                isDirty = true
            )
            repaymentDao.insertRepayment(repayment)

            val newTotalRepaid = alreadyRepaid + amount
            val isPaid = (tx.amount - newTotalRepaid) <= MONEY_EPSILON
            val newStatus = if (isPaid) DebtStatus.PAID else DebtStatus.PARTIALLY_PAID

            val updatedTx = tx.copy(
                status = newStatus,
                updatedAt = now,
                isDirty = true
            )
            txDao.updateTransaction(updatedTx)

            Result.success(repayment to isPaid)
        }

        val outcome = txResult.getOrElse { error ->
            return@withLock Result.failure(error)
        }

        val (repayment, isPaid) = outcome
        if (isPaid) {
            ReminderScheduler.cancelReminder(context, transactionId)
        }

        triggerSync(userId)
        Result.success(repayment)
    }

    suspend fun cancelAllRemindersForUser(userId: String) = withContext(Dispatchers.IO) {
        val txs = txDao.getAllTransactionsListDirect(userId)
        for (tx in txs) {
            ReminderScheduler.cancelReminder(context, tx.id)
        }
    }

    suspend fun getPersonIdForTransaction(transactionId: String, userId: String): String? = withContext(Dispatchers.IO) {
        val tx = txDao.getTransactionByIdDirect(transactionId) ?: return@withContext null
        if (tx.isDeleted || tx.userId != userId) return@withContext null
        val person = personDao.getPersonByIdDirect(tx.personId)
        if (person != null && person.isDeleted) return@withContext null
        tx.personId
    }

    suspend fun deleteAllUserData(userId: String) = withContext(Dispatchers.IO) {
        cancelAllRemindersForUser(userId)
        appDb.withTransaction {
            repaymentDao.deleteAllRepaymentsForUser(userId)
            txDao.deleteAllTransactionsForUser(userId)
            personDao.deleteAllPeopleForUser(userId)
        }
    }

    suspend fun purgeOldTombstones(
        userId: String,
        onlyClean: Boolean = false,
        retentionMillis: Long = TOMBSTONE_RETENTION_MS
    ): Int = withContext(Dispatchers.IO) {
        if (userId.isBlank()) return@withContext 0
        val cutoff = TrustedClock.now(context) - retentionMillis
        appDb.withTransaction {
            if (onlyClean) {
                val purgedRepayments = repaymentDao.purgeOldCleanTombstones(userId, cutoff)
                val purgedTransactions = txDao.purgeOldCleanTombstones(userId, cutoff)
                val purgedPeople = personDao.purgeOldCleanTombstones(userId, cutoff)
                purgedRepayments + purgedTransactions + purgedPeople
            } else {
                val purgedRepayments = repaymentDao.purgeOldTombstones(userId, cutoff)
                val purgedTransactions = txDao.purgeOldTombstones(userId, cutoff)
                val purgedPeople = personDao.purgeOldTombstones(userId, cutoff)
                purgedRepayments + purgedTransactions + purgedPeople
            }
        }
    }

    fun triggerSync(userId: String) {
        syncTriggerChannel.trySend(userId)
    }

    companion object {
        const val MONEY_EPSILON = 0.0001
        const val TOMBSTONE_RETENTION_MS = 90L * 24L * 60L * 60L * 1000L
    }
}
