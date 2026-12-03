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

    @Query("SELECT * FROM repayments WHERE userId = :userId")
    suspend fun getAllRepaymentsListDirect(userId: String): List<Repayment>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRepayment(repayment: Repayment)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRepayments(repayments: List<Repayment>)

    @Query("UPDATE repayments SET isDeleted = 1, updatedAt = :timestamp WHERE id = :id AND isDeleted = 0")
    suspend fun markRepaymentDeleted(id: String, timestamp: Long = System.currentTimeMillis()): Int

    @Query("UPDATE repayments SET isDeleted = 1, updatedAt = :timestamp WHERE transactionId = :transactionId AND isDeleted = 0")
    suspend fun markRepaymentsDeletedForTransaction(transactionId: String, timestamp: Long = System.currentTimeMillis()): Int

    @Query("UPDATE repayments SET isDeleted = 1, updatedAt = :timestamp WHERE personId = :personId AND isDeleted = 0")
    suspend fun markRepaymentsDeletedForPerson(personId: String, timestamp: Long = System.currentTimeMillis()): Int

    @Query("UPDATE repayments SET isDeleted = 1, updatedAt = :timestamp WHERE personId IN (:personIds) AND isDeleted = 0")
    suspend fun markRepaymentsDeletedForPeople(personIds: List<String>, timestamp: Long = System.currentTimeMillis()): Int

    @Query("DELETE FROM repayments WHERE id = :id")
    suspend fun deleteRepayment(id: String)

    @Query("DELETE FROM repayments WHERE transactionId = :transactionId")
    suspend fun deleteRepaymentsForTransaction(transactionId: String)

    @Query("DELETE FROM repayments WHERE personId = :personId")
    suspend fun deleteRepaymentsForPerson(personId: String): Int

    @Query("DELETE FROM repayments WHERE personId IN (:personIds)")
    suspend fun deleteRepaymentsForPeople(personIds: List<String>): Int

    @Query("UPDATE repayments SET personId = :newPersonId, updatedAt = :timestamp WHERE transactionId = :transactionId AND userId = :userId")
    suspend fun updatePersonForTransactionRepayments(
        transactionId: String,
        userId: String,
        newPersonId: String,
        timestamp: Long = System.currentTimeMillis()
    )

    @Query("DELETE FROM repayments WHERE userId = :userId")
    suspend fun deleteAllRepaymentsForUser(userId: String)
}
