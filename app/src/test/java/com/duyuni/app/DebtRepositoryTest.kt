package com.duyuni.app

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.duyuni.app.data.AppDatabase
import com.duyuni.app.data.DebtRepository
import com.duyuni.app.data.FirestoreSyncManager
import com.duyuni.app.model.DebtStatus
import com.duyuni.app.model.DebtTransaction
import com.duyuni.app.model.Person
import com.duyuni.app.model.TransactionType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DebtRepositoryTest {

    private lateinit var context: Context
    private lateinit var db: AppDatabase
    private lateinit var repository: DebtRepository

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        val syncManager = FirestoreSyncManager(context, db)
        repository = DebtRepository(context, db, syncManager)
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun concurrentRecordRepayment_fullAmount_allowsOnlyOneSuccessAndPreventsOverpayment() = runBlocking {
        val userId = "guest"
        val person = Person(
            id = "person_concurrent_1",
            userId = userId,
            firstName = "Karim",
            lastName = "Mansour"
        )
        db.personDao().insertPerson(person)

        val tx = DebtTransaction(
            id = "tx_concurrent_1",
            userId = userId,
            personId = person.id,
            type = TransactionType.LENT,
            amount = 1000.0,
            transactionDate = System.currentTimeMillis()
        )
        db.transactionDao().insertTransaction(tx)

        val now = System.currentTimeMillis()
        val results = awaitAll(
            async(Dispatchers.IO) {
                repository.recordRepayment(
                    userId = userId,
                    transactionId = tx.id,
                    personId = person.id,
                    amount = 1000.0,
                    repaymentDate = now,
                    note = "First tap"
                )
            },
            async(Dispatchers.IO) {
                repository.recordRepayment(
                    userId = userId,
                    transactionId = tx.id,
                    personId = person.id,
                    amount = 1000.0,
                    repaymentDate = now,
                    note = "Duplicate tap"
                )
            }
        )

        assertEquals(1, results.count { it.isSuccess })
        assertEquals(1, results.count { it.isFailure })

        val savedRepayments = db.repaymentDao().getRepaymentsListDirect(userId)
            .filter { it.transactionId == tx.id }
        assertEquals(1, savedRepayments.size)
        assertEquals(1000.0, savedRepayments.sumOf { it.amount }, 0.001)

        val updatedTx = db.transactionDao().getTransactionById(tx.id).first()
        assertEquals(DebtStatus.PAID, updatedTx?.status)
    }

    @Test
    fun concurrentRecordRepayment_overlappingPartials_preventsExceedingBalance() = runBlocking {
        val userId = "guest"
        val person = Person(
            id = "person_concurrent_2",
            userId = userId,
            firstName = "Nadia",
            lastName = "Belaid"
        )
        db.personDao().insertPerson(person)

        val tx = DebtTransaction(
            id = "tx_concurrent_2",
            userId = userId,
            personId = person.id,
            type = TransactionType.BORROWED,
            amount = 1000.0,
            transactionDate = System.currentTimeMillis()
        )
        db.transactionDao().insertTransaction(tx)

        val now = System.currentTimeMillis()
        val results = awaitAll(
            async(Dispatchers.IO) {
                repository.recordRepayment(
                    userId = userId,
                    transactionId = tx.id,
                    personId = person.id,
                    amount = 600.0,
                    repaymentDate = now,
                    note = "Tap A"
                )
            },
            async(Dispatchers.IO) {
                repository.recordRepayment(
                    userId = userId,
                    transactionId = tx.id,
                    personId = person.id,
                    amount = 600.0,
                    repaymentDate = now,
                    note = "Tap B"
                )
            }
        )

        assertEquals(1, results.count { it.isSuccess })
        assertEquals(1, results.count { it.isFailure })

        val savedRepayments = db.repaymentDao().getRepaymentsListDirect(userId)
            .filter { it.transactionId == tx.id }
        assertEquals(1, savedRepayments.size)
        assertEquals(600.0, savedRepayments.sumOf { it.amount }, 0.001)

        val partialTx = db.transactionDao().getTransactionById(tx.id).first()
        assertEquals(DebtStatus.PARTIALLY_PAID, partialTx?.status)

        // Paying remaining 400.0 succeeds and marks PAID
        val finalResult = repository.recordRepayment(
            userId = userId,
            transactionId = tx.id,
            personId = person.id,
            amount = 400.0,
            repaymentDate = now + 1000L,
            note = "Remaining"
        )
        assertTrue(finalResult.isSuccess)

        val finalTx = db.transactionDao().getTransactionById(tx.id).first()
        assertEquals(DebtStatus.PAID, finalTx?.status)
    }

    @Test
    fun updateTransaction_belowAlreadyRepaid_failsAndPreservesExistingRecord() = runBlocking {
        val userId = "guest"
        val person = Person(
            id = "person_edit_1",
            userId = userId,
            firstName = "Yacine",
            lastName = "Brahimi"
        )
        db.personDao().insertPerson(person)

        val tx = DebtTransaction(
            id = "tx_edit_1",
            userId = userId,
            personId = person.id,
            type = TransactionType.LENT,
            amount = 1000.0,
            transactionDate = System.currentTimeMillis()
        )
        db.transactionDao().insertTransaction(tx)

        val repaymentRes = repository.recordRepayment(
            userId = userId,
            transactionId = tx.id,
            personId = person.id,
            amount = 500.0,
            repaymentDate = System.currentTimeMillis(),
            note = "Half"
        )
        assertTrue(repaymentRes.isSuccess)

        val editResult = repository.updateTransaction(
            transaction = tx.copy(amount = 300.0),
            personName = person.fullName,
            userId = userId
        )

        assertTrue(editResult.isFailure)
        assertEquals(
            "Amount cannot be less than already repaid amount.",
            editResult.exceptionOrNull()?.message
        )

        val storedTx = db.transactionDao().getTransactionById(tx.id).first()
        assertEquals(1000.0, storedTx!!.amount, 0.001)
        assertEquals(DebtStatus.PARTIALLY_PAID, storedTx.status)
    }

    @Test
    fun updateTransaction_matchingAlreadyRepaid_marksPaidAndCancelsReminder() = runBlocking {
        val userId = "guest"
        val person = Person(
            id = "person_edit_2",
            userId = userId,
            firstName = "Riyad",
            lastName = "Mahrez"
        )
        db.personDao().insertPerson(person)

        val futureDue = System.currentTimeMillis() + 5L * 24 * 60 * 60 * 1000
        val addRes = repository.addTransaction(
            userId = userId,
            personId = person.id,
            personName = person.fullName,
            type = TransactionType.LENT,
            amount = 1000.0,
            transactionDate = System.currentTimeMillis(),
            dueDate = futureDue,
            reminderDaysBefore = 1,
            note = "Initial"
        )
        assertTrue(addRes.isSuccess)
        val createdTx = addRes.getOrThrow()

        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as android.app.AlarmManager
        val shadowAlarmManager = org.robolectric.Shadows.shadowOf(alarmManager)
        assertEquals(1, shadowAlarmManager.scheduledAlarms.size)

        val repaymentRes = repository.recordRepayment(
            userId = userId,
            transactionId = createdTx.id,
            personId = person.id,
            amount = 500.0,
            repaymentDate = System.currentTimeMillis(),
            note = "Partial"
        )
        assertTrue(repaymentRes.isSuccess)

        val editRes = repository.updateTransaction(
            transaction = createdTx.copy(amount = 500.0),
            personName = person.fullName,
            userId = userId
        )
        assertTrue(editRes.isSuccess)

        val updatedTx = db.transactionDao().getTransactionById(createdTx.id).first()
        assertEquals(500.0, updatedTx!!.amount, 0.001)
        assertEquals(DebtStatus.PAID, updatedTx.status)
        assertEquals(0, shadowAlarmManager.scheduledAlarms.size)
    }

    @Test
    fun updateTransaction_increasingPaidTransaction_recomputesStatusToPartiallyPaid() = runBlocking {
        val userId = "guest"
        val person = Person(
            id = "person_edit_3",
            userId = userId,
            firstName = "Sofiane",
            lastName = "Feghouli"
        )
        db.personDao().insertPerson(person)

        val tx = DebtTransaction(
            id = "tx_edit_3",
            userId = userId,
            personId = person.id,
            type = TransactionType.BORROWED,
            amount = 500.0,
            transactionDate = System.currentTimeMillis()
        )
        db.transactionDao().insertTransaction(tx)

        assertTrue(
            repository.recordRepayment(
                userId = userId,
                transactionId = tx.id,
                personId = person.id,
                amount = 500.0,
                repaymentDate = System.currentTimeMillis(),
                note = "Paid in full"
            ).isSuccess
        )

        val paidTx = db.transactionDao().getTransactionById(tx.id).first()!!
        assertEquals(DebtStatus.PAID, paidTx.status)

        val editRes = repository.updateTransaction(
            transaction = paidTx.copy(amount = 900.0),
            personName = person.fullName,
            userId = userId
        )
        assertTrue(editRes.isSuccess)

        val updatedTx = db.transactionDao().getTransactionById(tx.id).first()!!
        assertEquals(900.0, updatedTx.amount, 0.001)
        assertEquals(DebtStatus.PARTIALLY_PAID, updatedTx.status)
    }

    @Test
    fun updateTransaction_personChanged_updatesAssociatedRepaymentsPersonId() = runBlocking {
        val userId = "guest"
        val personA = Person(id = "person_a", userId = userId, firstName = "Ali", lastName = "One")
        val personB = Person(id = "person_b", userId = userId, firstName = "Omar", lastName = "Two")
        db.personDao().insertPerson(personA)
        db.personDao().insertPerson(personB)

        val tx = DebtTransaction(
            id = "tx_reassign_1",
            userId = userId,
            personId = personA.id,
            type = TransactionType.LENT,
            amount = 1000.0,
            transactionDate = System.currentTimeMillis()
        )
        db.transactionDao().insertTransaction(tx)

        assertTrue(
            repository.recordRepayment(
                userId = userId,
                transactionId = tx.id,
                personId = personA.id,
                amount = 400.0,
                repaymentDate = System.currentTimeMillis(),
                note = "Part 1"
            ).isSuccess
        )

        val initialRepayment = db.repaymentDao().getRepaymentsListDirect(userId).first()
        val editRes = repository.updateTransaction(
            transaction = tx.copy(personId = personB.id),
            personName = personB.fullName,
            userId = userId
        )
        assertTrue(editRes.isSuccess)

        val repayments = db.repaymentDao().getRepaymentsListDirect(userId)
            .filter { it.transactionId == tx.id }
        assertEquals(1, repayments.size)
        assertEquals(personB.id, repayments.first().personId)
        assertTrue(repayments.first().updatedAt >= initialRepayment.updatedAt)
    }

    @Test
    fun deleteTransactionAndDeletePeople_softDeleteRepaymentsTransactionsAndPeople() = runBlocking {
        val userId = "guest"
        val personA = Person(id = "p_del_1", userId = userId, firstName = "Tariq")
        val personB = Person(id = "p_del_2", userId = userId, firstName = "Nabil")
        db.personDao().insertPeople(listOf(personA, personB))

        val tx1 = DebtTransaction(id = "tx_del_1", userId = userId, personId = personA.id, type = TransactionType.LENT, amount = 500.0)
        val tx2 = DebtTransaction(id = "tx_del_2", userId = userId, personId = personB.id, type = TransactionType.BORROWED, amount = 800.0)
        db.transactionDao().insertTransactions(listOf(tx1, tx2))

        repository.recordRepayment(userId, tx1.id, personA.id, 100.0, System.currentTimeMillis(), "r1")
        repository.recordRepayment(userId, tx2.id, personB.id, 200.0, System.currentTimeMillis(), "r2")

        assertTrue(repository.deleteTransaction(tx1.id, userId).isSuccess)
        assertTrue(db.repaymentDao().getRepaymentsForTransaction(tx1.id).first().isEmpty())
        assertTrue(db.repaymentDao().getAllRepaymentsListDirect(userId).any { it.transactionId == tx1.id && it.isDeleted })

        assertTrue(repository.deletePeople(listOf(personB.id), userId).isSuccess)
        assertTrue(db.personDao().getPeopleForUser(userId).first().none { it.id == personB.id })
        assertTrue(db.transactionDao().getTransactionsForPerson(personB.id).first().isEmpty())
        assertTrue(db.repaymentDao().getRepaymentsForPerson(personB.id).first().isEmpty())
        assertTrue(db.repaymentDao().getRepaymentsForUser(userId).first().isEmpty())

        assertTrue(db.personDao().getAllPeopleListDirect(userId).any { it.id == personB.id && it.isDeleted })
        assertTrue(db.transactionDao().getAllTransactionsListDirect(userId).any { it.id == tx2.id && it.isDeleted })
        assertEquals(2, db.repaymentDao().getAllRepaymentsListDirect(userId).count { it.isDeleted })
    }
}
