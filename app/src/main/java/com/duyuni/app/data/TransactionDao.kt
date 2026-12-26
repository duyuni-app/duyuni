package com.duyuni.app.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.duyuni.app.model.DebtTransaction
import kotlinx.coroutines.flow.Flow

@Dao
interface TransactionDao {
    @Query("SELECT * FROM debt_transactions WHERE userId = :userId AND isDeleted = 0 ORDER BY transactionDate DESC")
    fun getTransactionsForUser(userId: String): Flow<List<DebtTransaction>>

    @Query("SELECT * FROM debt_transactions WHERE personId = :personId AND isDeleted = 0 ORDER BY transactionDate DESC")
    fun getTransactionsForPerson(personId: String): Flow<List<DebtTransaction>>

    @Query("SELECT * FROM debt_transactions WHERE id = :id AND isDeleted = 0 LIMIT 1")
    fun getTransactionById(id: String): Flow<DebtTransaction?>

    @Query("SELECT * FROM debt_transactions WHERE userId = :userId AND isDeleted = 0")
    suspend fun getTransactionsListDirect(userId: String): List<DebtTransaction>

    @Query("SELECT * FROM debt_transactions WHERE userId = :userId AND id IN (:ids) AND isDeleted = 0")
    suspend fun getTransactionsByIdsDirect(userId: String, ids: List<String>): List<DebtTransaction>

    @Query("SELECT * FROM debt_transactions WHERE userId = :userId AND id IN (:ids)")
    suspend fun getTransactionsByIdsIncludingDeletedDirect(userId: String, ids: List<String>): List<DebtTransaction>

    @Query("SELECT * FROM debt_transactions WHERE id = :id LIMIT 1")
    suspend fun getTransactionByIdDirect(id: String): DebtTransaction?

    @Query("SELECT * FROM debt_transactions WHERE userId = :userId")
    suspend fun getAllTransactionsListDirect(userId: String): List<DebtTransaction>

    @Query("SELECT * FROM debt_transactions WHERE userId = :userId AND isDeleted = 0 AND dueDate IS NOT NULL AND reminderDaysBefore IS NOT NULL")
    suspend fun getTransactionsWithReminderDirect(userId: String): List<DebtTransaction>

    @Query("SELECT * FROM debt_transactions WHERE userId = :userId AND isDirty = 1")
    suspend fun getDirtyTransactions(userId: String): List<DebtTransaction>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTransactionRaw(transaction: DebtTransaction)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTransactionsRaw(transactions: List<DebtTransaction>)

    @Update
    suspend fun updateTransactionRaw(transaction: DebtTransaction)

    suspend fun insertTransaction(transaction: DebtTransaction) =
        insertTransactionRaw(transaction.copy(isDirty = true))

    suspend fun insertTransactions(transactions: List<DebtTransaction>) =
        insertTransactionsRaw(transactions.map { it.copy(isDirty = true) })

    suspend fun insertSyncedTransactions(transactions: List<DebtTransaction>) =
        insertTransactionsRaw(transactions.map { it.copy(isDirty = false) })

    suspend fun updateTransaction(transaction: DebtTransaction) =
        updateTransactionRaw(transaction.copy(isDirty = true))

    @Query("UPDATE debt_transactions SET isDirty = 0 WHERE id = :id")
    suspend fun markTransactionClean(id: String)

    @Query("UPDATE debt_transactions SET isDirty = 0 WHERE id IN (:ids)")
    suspend fun markTransactionsClean(ids: List<String>)

    @Query("UPDATE debt_transactions SET isDirty = 0 WHERE id = :id AND updatedAt = :updatedAt")
    suspend fun markTransactionCleanIfUnchanged(id: String, updatedAt: Long): Int

    @Query("UPDATE debt_transactions SET isDirty = 1 WHERE id IN (:ids)")
    suspend fun markTransactionsDirty(ids: List<String>)

    @Query("UPDATE debt_transactions SET isDirty = 1 WHERE userId = :userId")
    suspend fun markAllTransactionsDirtyForUser(userId: String)

    @Query("UPDATE debt_transactions SET isDeleted = 1, updatedAt = :timestamp, isDirty = 1 WHERE id = :id AND isDeleted = 0")
    suspend fun markTransactionDeleted(id: String, timestamp: Long = System.currentTimeMillis()): Int

    @Query("UPDATE debt_transactions SET isDeleted = 1, updatedAt = :timestamp, isDirty = 1 WHERE personId = :personId AND isDeleted = 0")
    suspend fun markTransactionsDeletedForPerson(personId: String, timestamp: Long = System.currentTimeMillis()): Int

    @Query("UPDATE debt_transactions SET isDeleted = 1, updatedAt = :timestamp, isDirty = 1 WHERE personId IN (:personIds) AND isDeleted = 0")
    suspend fun markTransactionsDeletedForPeople(personIds: List<String>, timestamp: Long = System.currentTimeMillis()): Int

    @Query("DELETE FROM debt_transactions WHERE id = :id")
    suspend fun hardDeleteTransaction(id: String): Int

    @Query("DELETE FROM debt_transactions WHERE personId = :personId")
    suspend fun deleteTransactionsForPerson(personId: String): Int

    @Query("DELETE FROM debt_transactions WHERE personId IN (:personIds)")
    suspend fun deleteTransactionsForPeople(personIds: List<String>): Int

    @Query("DELETE FROM debt_transactions WHERE userId = :userId")
    suspend fun deleteAllTransactionsForUser(userId: String)

    @Query("DELETE FROM debt_transactions WHERE userId = :userId AND isDeleted = 1 AND updatedAt < :cutoffTimestamp")
    suspend fun purgeOldTombstones(userId: String, cutoffTimestamp: Long): Int

    @Query("DELETE FROM debt_transactions WHERE userId = :userId AND isDeleted = 1 AND isDirty = 0 AND updatedAt < :cutoffTimestamp")
    suspend fun purgeOldCleanTombstones(userId: String, cutoffTimestamp: Long): Int
}
