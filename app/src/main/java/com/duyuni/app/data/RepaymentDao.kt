package com.duyuni.app.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.duyuni.app.model.Repayment
import kotlinx.coroutines.flow.Flow

@Dao
interface RepaymentDao {
    @Query("SELECT * FROM repayments WHERE userId = :userId AND isDeleted = 0 ORDER BY repaymentDate DESC")
    fun getRepaymentsForUser(userId: String): Flow<List<Repayment>>

    @Query("SELECT * FROM repayments WHERE transactionId = :transactionId AND isDeleted = 0 ORDER BY repaymentDate DESC")
    fun getRepaymentsForTransaction(transactionId: String): Flow<List<Repayment>>

    @Query("SELECT * FROM repayments WHERE personId = :personId AND isDeleted = 0 ORDER BY repaymentDate DESC")
    fun getRepaymentsForPerson(personId: String): Flow<List<Repayment>>

    @Query("SELECT * FROM repayments WHERE userId = :userId AND isDeleted = 0")
    suspend fun getRepaymentsListDirect(userId: String): List<Repayment>

    @Query("SELECT * FROM repayments WHERE userId = :userId AND transactionId IN (:transactionIds) AND isDeleted = 0")
    suspend fun getRepaymentsForTransactionsDirect(userId: String, transactionIds: List<String>): List<Repayment>

    @Query("SELECT * FROM repayments WHERE userId = :userId")
    suspend fun getAllRepaymentsListDirect(userId: String): List<Repayment>

    @Query("SELECT * FROM repayments WHERE userId = :userId AND isDirty = 1")
    suspend fun getDirtyRepayments(userId: String): List<Repayment>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRepaymentRaw(repayment: Repayment)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRepaymentsRaw(repayments: List<Repayment>)

    suspend fun insertRepayment(repayment: Repayment) =
        insertRepaymentRaw(repayment.copy(isDirty = true))

    suspend fun insertRepayments(repayments: List<Repayment>) =
        insertRepaymentsRaw(repayments.map { it.copy(isDirty = true) })

    suspend fun insertSyncedRepayments(repayments: List<Repayment>) =
        insertRepaymentsRaw(repayments.map { it.copy(isDirty = false) })

    @Query("UPDATE repayments SET isDirty = 0 WHERE id = :id")
    suspend fun markRepaymentClean(id: String)

    @Query("UPDATE repayments SET isDirty = 0 WHERE id IN (:ids)")
    suspend fun markRepaymentsClean(ids: List<String>)

    @Query("UPDATE repayments SET isDirty = 0 WHERE id = :id AND updatedAt = :updatedAt")
    suspend fun markRepaymentCleanIfUnchanged(id: String, updatedAt: Long): Int

    @Query("UPDATE repayments SET isDirty = 1 WHERE id IN (:ids)")
    suspend fun markRepaymentsDirty(ids: List<String>)

    @Query("UPDATE repayments SET isDirty = 1 WHERE userId = :userId")
    suspend fun markAllRepaymentsDirtyForUser(userId: String)

    @Query("UPDATE repayments SET isDeleted = 1, updatedAt = :timestamp, isDirty = 1 WHERE id = :id AND isDeleted = 0")
    suspend fun markRepaymentDeleted(id: String, timestamp: Long = System.currentTimeMillis()): Int

    @Query("UPDATE repayments SET isDeleted = 1, updatedAt = :timestamp, isDirty = 1 WHERE transactionId = :transactionId AND isDeleted = 0")
    suspend fun markRepaymentsDeletedForTransaction(transactionId: String, timestamp: Long = System.currentTimeMillis()): Int

    @Query("UPDATE repayments SET isDeleted = 1, updatedAt = :timestamp, isDirty = 1 WHERE personId = :personId AND isDeleted = 0")
    suspend fun markRepaymentsDeletedForPerson(personId: String, timestamp: Long = System.currentTimeMillis()): Int

    @Query("UPDATE repayments SET isDeleted = 1, updatedAt = :timestamp, isDirty = 1 WHERE personId IN (:personIds) AND isDeleted = 0")
    suspend fun markRepaymentsDeletedForPeople(personIds: List<String>, timestamp: Long = System.currentTimeMillis()): Int

    @Query("DELETE FROM repayments WHERE id = :id")
    suspend fun deleteRepayment(id: String)

    @Query("DELETE FROM repayments WHERE transactionId = :transactionId")
    suspend fun deleteRepaymentsForTransaction(transactionId: String)

    @Query("DELETE FROM repayments WHERE personId = :personId")
    suspend fun deleteRepaymentsForPerson(personId: String): Int

    @Query("DELETE FROM repayments WHERE personId IN (:personIds)")
    suspend fun deleteRepaymentsForPeople(personIds: List<String>): Int

    @Query("UPDATE repayments SET personId = :newPersonId, updatedAt = :timestamp, isDirty = 1 WHERE transactionId = :transactionId AND userId = :userId")
    suspend fun updatePersonForTransactionRepayments(
        transactionId: String,
        userId: String,
        newPersonId: String,
        timestamp: Long = System.currentTimeMillis()
    )

    @Query("DELETE FROM repayments WHERE userId = :userId")
    suspend fun deleteAllRepaymentsForUser(userId: String)

    @Query("DELETE FROM repayments WHERE userId = :userId AND isDeleted = 1 AND updatedAt < :cutoffTimestamp")
    suspend fun purgeOldTombstones(userId: String, cutoffTimestamp: Long): Int

    @Query("DELETE FROM repayments WHERE userId = :userId AND isDeleted = 1 AND isDirty = 0 AND updatedAt < :cutoffTimestamp")
    suspend fun purgeOldCleanTombstones(userId: String, cutoffTimestamp: Long): Int
}
