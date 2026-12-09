package com.duyuni.app.model

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.duyuni.app.data.DebtRepository
import java.util.UUID

enum class TransactionType {
    BORROWED, // User received money -> User owes money to that person
    LENT      // User gave money -> Person owes money to user
}

enum class DebtStatus {
    ACTIVE,
    PARTIALLY_PAID,
    PAID
}

enum class DueState {
    OVERDUE,
    DUE_TODAY,
    UPCOMING,
    NO_DUE_DATE,
    PAID
}

@Entity(
    tableName = "people",
    indices = [Index("userId"), Index(value = ["userId", "phoneNumber"])]
)
data class Person(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val userId: String,
    val firstName: String,
    val lastName: String = "",
    val phoneNumber: String = "",
    val notes: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val isDeleted: Boolean = false,
    val isArchived: Boolean = false,
    val isDirty: Boolean = false
) {
    val fullName: String
        get() = if (lastName.isBlank()) firstName.trim() else "$firstName $lastName".trim()
}

@Entity(
    tableName = "debt_transactions",
    indices = [Index("userId"), Index("personId"), Index("dueDate")]
)
data class DebtTransaction(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val userId: String,
    val personId: String,
    val type: TransactionType,
    val amount: Double,
    val transactionDate: Long = System.currentTimeMillis(),
    val dueDate: Long? = null,
    val note: String = "",
    val status: DebtStatus = DebtStatus.ACTIVE,
    val reminderDaysBefore: Int? = 3,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val isDeleted: Boolean = false,
    val currencyCode: String = "DZD",
    val isDirty: Boolean = false
)

@Entity(
    tableName = "repayments",
    indices = [Index("userId"), Index("transactionId"), Index("personId")]
)
data class Repayment(
    @PrimaryKey val id: String = UUID.randomUUID().toString(),
    val userId: String,
    val transactionId: String,
    val personId: String,
    val amount: Double,
    val repaymentDate: Long = System.currentTimeMillis(),
    val note: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val isDeleted: Boolean = false,
    val isDirty: Boolean = false
)

data class TransactionWithRepayments(
    val transaction: DebtTransaction,
    val personName: String,
    val repayments: List<Repayment>,
    val totalRepaid: Double,
    val remainingAmount: Double,
    val computedStatus: DebtStatus,
    val dueState: DueState,
    val daysDiff: Long? = null
) {
    val isOverpaid: Boolean
        get() = totalRepaid > transaction.amount + DebtRepository.MONEY_EPSILON
}

data class CurrencyBalance(
    val currencyCode: String,
    val totalOwedToUser: Double,
    val totalUserOwes: Double,
    val netBalance: Double
)

data class PersonWithBalance(
    val person: Person,
    val totalLentOriginal: Double,
    val totalBorrowedOriginal: Double,
    val totalOwedToUser: Double,    // Remaining from LENT
    val totalUserOwes: Double,      // Remaining from BORROWED
    val netBalance: Double,         // totalOwedToUser - totalUserOwes (>0 user is owed, <0 user owes)
    val activeDebtCount: Int,
    val overdueDebtCount: Int,
    val transactions: List<TransactionWithRepayments> = emptyList(),
    val balancesByCurrency: List<CurrencyBalance> = emptyList()
)

data class OverallDashboardSummary(
    val totalOwedToUser: Double = 0.0,
    val totalUserOwes: Double = 0.0,
    val netBalance: Double = 0.0,
    val activeDebtsCount: Int = 0,
    val overdueDebtsCount: Int = 0,
    val overdueTransactions: List<TransactionWithRepayments> = emptyList(),
    val upcomingTransactions: List<TransactionWithRepayments> = emptyList(),
    val recentTransactions: List<TransactionWithRepayments> = emptyList(),
    val balancesByCurrency: List<CurrencyBalance> = emptyList()
)
