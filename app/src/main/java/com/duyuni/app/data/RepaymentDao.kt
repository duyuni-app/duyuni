package com.duyuni.app.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.duyuni.app.model.Repayment
import kotlinx.coroutines.flow.Flow

@Dao
interface RepaymentDao {
    @Query("SELECT * FROM repayments WHERE userId = :userId ORDER BY repaymentDate DESC")
    fun getRepaymentsForUser(userId: String): Flow<List<Repayment>>

    @Query("SELECT * FROM repayments WHERE transactionId = :transactionId ORDER BY repaymentDate DESC")
    fun getRepaymentsForTransaction(transactionId: String): Flow<List<Repayment>>

    @Query("SELECT * FROM repayments WHERE personId = :personId ORDER BY repaymentDate DESC")
    fun getRepaymentsForPerson(personId: String): Flow<List<Repayment>>

    @Query("SELECT * FROM repayments WHERE userId = :userId")
    suspend fun getRepaymentsListDirect(userId: String): List<Repayment>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRepayment(repayment: Repayment)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRepayments(repayments: List<Repayment>)

    @Query("DELETE FROM repayments WHERE id = :id")
    suspend fun deleteRepayment(id: String)

    @Query("DELETE FROM repayments WHERE transactionId = :transactionId")
    suspend fun deleteRepaymentsForTransaction(transactionId: String)

    @Query("DELETE FROM repayments WHERE personId = :personId")
    suspend fun deleteRepaymentsForPerson(personId: String): Int

    @Query("DELETE FROM repayments WHERE personId IN (:personIds)")
    suspend fun deleteRepaymentsForPeople(personIds: List<String>): Int

    @Query("UPDATE repayments SET personId = :newPersonId WHERE transactionId = :transactionId AND userId = :userId")
    suspend fun updatePersonForTransactionRepayments(transactionId: String, userId: String, newPersonId: String)

    @Query("DELETE FROM repayments WHERE userId = :userId")
    suspend fun deleteAllRepaymentsForUser(userId: String)
}
