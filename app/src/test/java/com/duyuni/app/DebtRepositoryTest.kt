package com.duyuni.app

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.duyuni.app.data.AppDatabase
import com.duyuni.app.data.DebtError
import com.duyuni.app.data.DebtException
import com.duyuni.app.data.DebtRepository
import com.duyuni.app.data.FirestoreSyncManager
import com.duyuni.app.model.DebtStatus
import com.duyuni.app.model.DebtTransaction
import com.duyuni.app.model.Person
import com.duyuni.app.model.Repayment
import com.duyuni.app.model.TransactionType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
            DebtError.AmountBelowAlreadyRepaid,
            (editResult.exceptionOrNull() as? DebtException)?.error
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

    @Test
    fun getPeopleWithBalances_overRepaidTransaction_clampsRemainingToZeroAndMarksOverpaid() = runBlocking {
        val userId = "guest"
        val person = Person(id = "p_over", userId = userId, firstName = "Amine")
        db.personDao().insertPerson(person)

        val tx = DebtTransaction(
            id = "tx_over",
            userId = userId,
            personId = person.id,
            type = TransactionType.LENT,
            amount = 1000.0
        )
        db.transactionDao().insertTransaction(tx)
        db.repaymentDao().insertRepayments(
            listOf(
                Repayment(id = "r_over_1", userId = userId, transactionId = tx.id, personId = person.id, amount = 700.0),
                Repayment(id = "r_over_2", userId = userId, transactionId = tx.id, personId = person.id, amount = 550.0)
            )
        )

        val people = repository.getPeopleWithBalances(userId).first()
        val pwb = people.single { it.person.id == person.id }
        val tw = pwb.transactions.single()

        assertEquals(1250.0, tw.totalRepaid, 0.001)
        assertEquals(0.0, tw.remainingAmount, 0.001)
        assertTrue(tw.isOverpaid)
        assertEquals(DebtStatus.PAID, tw.computedStatus)
        assertEquals(0.0, pwb.totalOwedToUser, 0.001)
        assertEquals(0.0, pwb.netBalance, 0.001)

        val extraPay = repository.recordRepayment(
            userId = userId,
            transactionId = tx.id,
            personId = person.id,
            amount = 50.0,
            repaymentDate = System.currentTimeMillis(),
            note = "Extra"
        )
        assertTrue(extraPay.isFailure)
        assertFalse(extraPay.exceptionOrNull()?.message?.contains("-") == true)
    }

    @Test
    fun updatePerson_onDeletedOrMissingPerson_abortsAndDoesNotResurrect() = runBlocking {
        val userId = "guest"
        val person = Person(id = "p_tombstone", userId = userId, firstName = "Samir")
        db.personDao().insertPerson(person)

        assertTrue(repository.deletePerson(person.id, userId).isSuccess)
        assertTrue(db.personDao().getPersonByIdDirect(person.id)!!.isDeleted)

        // Stale UI edit tries to update the deleted person with isDeleted = false
        val staleUpdateRes = repository.updatePerson(
            person = person.copy(firstName = "Resurrected Samir", isDeleted = false),
            userId = userId
        )
        assertTrue(staleUpdateRes.isFailure)
        assertTrue(staleUpdateRes.exceptionOrNull() is DebtException)
        assertEquals(DebtError.RecordNotFound, (staleUpdateRes.exceptionOrNull() as? DebtException)?.error)

        val stored = db.personDao().getPersonByIdDirect(person.id)!!
        assertTrue(stored.isDeleted)
        assertEquals("Samir", stored.firstName)

        // Missing ID also aborts
        val missingRes = repository.updatePerson(
            person = Person(id = "non_existent_person", userId = userId, firstName = "Ghost"),
            userId = userId
        )
        assertTrue(missingRes.isFailure)
        assertEquals(DebtError.RecordNotFound, (missingRes.exceptionOrNull() as? DebtException)?.error)
    }

    @Test
    fun updateTransaction_onDeletedOrMissingTransaction_abortsAndDoesNotResurrect() = runBlocking {
        val userId = "guest"
        val person = Person(id = "p_tx_tomb", userId = userId, firstName = "Hakim")
        db.personDao().insertPerson(person)

        val tx = DebtTransaction(
            id = "tx_tombstone",
            userId = userId,
            personId = person.id,
            type = TransactionType.LENT,
            amount = 500.0
        )
        db.transactionDao().insertTransaction(tx)

        assertTrue(repository.deleteTransaction(tx.id, userId).isSuccess)
        assertTrue(db.transactionDao().getTransactionByIdDirect(tx.id)!!.isDeleted)

        // Stale UI edit tries to update the deleted transaction with isDeleted = false
        val staleEditRes = repository.updateTransaction(
            transaction = tx.copy(amount = 900.0, isDeleted = false),
            personName = person.fullName,
            userId = userId
        )
        assertTrue(staleEditRes.isFailure)
        assertTrue(staleEditRes.exceptionOrNull() is DebtException)
        assertEquals(DebtError.RecordNotFound, (staleEditRes.exceptionOrNull() as? DebtException)?.error)

        val stored = db.transactionDao().getTransactionByIdDirect(tx.id)!!
        assertTrue(stored.isDeleted)
        assertEquals(500.0, stored.amount, 0.001)

        // Missing ID also aborts
        val missingRes = repository.updateTransaction(
            transaction = tx.copy(id = "non_existent_tx"),
            personName = person.fullName,
            userId = userId
        )
        assertTrue(missingRes.isFailure)
        assertEquals(DebtError.RecordNotFound, (missingRes.exceptionOrNull() as? DebtException)?.error)
    }

    @Test
    fun markPersonDeleted_whenAlreadyDeleted_doesNotBumpUpdatedAt() = runBlocking {
        val userId = "guest"
        val person = Person(
            id = "p_repeat_delete",
            userId = userId,
            firstName = "Amine",
            createdAt = 1000L,
            updatedAt = 1000L
        )
        db.personDao().insertPerson(person)

        db.personDao().markPersonDeleted(person.id, timestamp = 5000L)
        val afterFirstDelete = db.personDao().getPersonByIdDirect(person.id)!!
        assertTrue(afterFirstDelete.isDeleted)
        assertEquals(5000L, afterFirstDelete.updatedAt)

        // Repeat delete must not update updatedAt because of AND isDeleted = 0
        db.personDao().markPersonDeleted(person.id, timestamp = 9999L)
        val afterSecondDelete = db.personDao().getPersonByIdDirect(person.id)!!
        assertTrue(afterSecondDelete.isDeleted)
        assertEquals(5000L, afterSecondDelete.updatedAt)
    }

    @Test
    fun deleteAllUserData_deletesTargetUserEntitiesOnly() = runBlocking {
        val targetUser = "user_wipe_target"
        val otherUser = "user_wipe_other"

        val targetPerson = Person(id = "p_t", userId = targetUser, firstName = "Target")
        val otherPerson = Person(id = "p_o", userId = otherUser, firstName = "Other")
        db.personDao().insertPerson(targetPerson)
        db.personDao().insertPerson(otherPerson)

        val targetTx = DebtTransaction(
            id = "tx_t",
            userId = targetUser,
            personId = targetPerson.id,
            type = TransactionType.LENT,
            amount = 500.0
        )
        val otherTx = DebtTransaction(
            id = "tx_o",
            userId = otherUser,
            personId = otherPerson.id,
            type = TransactionType.LENT,
            amount = 700.0
        )
        db.transactionDao().insertTransaction(targetTx)
        db.transactionDao().insertTransaction(otherTx)

        val targetRep = Repayment(
            id = "rep_t",
            userId = targetUser,
            transactionId = targetTx.id,
            personId = targetPerson.id,
            amount = 100.0
        )
        val otherRep = Repayment(
            id = "rep_o",
            userId = otherUser,
            transactionId = otherTx.id,
            personId = otherPerson.id,
            amount = 200.0
        )
        db.repaymentDao().insertRepayment(targetRep)
        db.repaymentDao().insertRepayment(otherRep)

        repository.deleteAllUserData(targetUser)

        assertTrue(db.personDao().getAllPeopleListDirect(targetUser).isEmpty())
        assertTrue(db.transactionDao().getAllTransactionsListDirect(targetUser).isEmpty())
        assertTrue(db.repaymentDao().getAllRepaymentsListDirect(targetUser).isEmpty())

        assertEquals(1, db.personDao().getAllPeopleListDirect(otherUser).size)
        assertEquals(1, db.transactionDao().getAllTransactionsListDirect(otherUser).size)
        assertEquals(1, db.repaymentDao().getAllRepaymentsListDirect(otherUser).size)
    }

    @Test
    fun purgeOldTombstones_deletesExpiredTombstonesOnlyAndRespectsOnlyCleanFlag() = runBlocking {
        assertEquals(0.0001, DebtRepository.MONEY_EPSILON, 0.0)

        val userId = "user_purge_test"
        val now = com.duyuni.app.util.TrustedClock.now(context)
        val oldTs = now - (91L * 24L * 60L * 60L * 1000L)
        val recentTs = now - (10L * 24L * 60L * 60L * 1000L)

        val activePerson = Person(id = "p_active", userId = userId, firstName = "Active", isDeleted = false, updatedAt = oldTs)
        val recentDeletedPerson = Person(id = "p_recent_del", userId = userId, firstName = "Recent", isDeleted = true, isDirty = false, updatedAt = recentTs)
        val oldCleanDeletedPerson = Person(id = "p_old_clean", userId = userId, firstName = "OldClean", isDeleted = true, isDirty = false, updatedAt = oldTs)
        val oldDirtyDeletedPerson = Person(id = "p_old_dirty", userId = userId, firstName = "OldDirty", isDeleted = true, isDirty = true, updatedAt = oldTs)
        db.personDao().insertPeopleRaw(listOf(activePerson, recentDeletedPerson, oldCleanDeletedPerson, oldDirtyDeletedPerson))

        val activeTx = DebtTransaction(id = "tx_active", userId = userId, personId = activePerson.id, type = TransactionType.LENT, amount = 500.0, isDeleted = false, updatedAt = oldTs)
        val recentDeletedTx = DebtTransaction(id = "tx_recent_del", userId = userId, personId = activePerson.id, type = TransactionType.LENT, amount = 500.0, isDeleted = true, isDirty = false, updatedAt = recentTs)
        val oldCleanDeletedTx = DebtTransaction(id = "tx_old_clean", userId = userId, personId = activePerson.id, type = TransactionType.LENT, amount = 500.0, isDeleted = true, isDirty = false, updatedAt = oldTs)
        val oldDirtyDeletedTx = DebtTransaction(id = "tx_old_dirty", userId = userId, personId = activePerson.id, type = TransactionType.LENT, amount = 500.0, isDeleted = true, isDirty = true, updatedAt = oldTs)
        db.transactionDao().insertTransactionsRaw(listOf(activeTx, recentDeletedTx, oldCleanDeletedTx, oldDirtyDeletedTx))

        val activeRep = Repayment(id = "rep_active", userId = userId, transactionId = activeTx.id, personId = activePerson.id, amount = 100.0, isDeleted = false, updatedAt = oldTs)
        val recentDeletedRep = Repayment(id = "rep_recent_del", userId = userId, transactionId = activeTx.id, personId = activePerson.id, amount = 100.0, isDeleted = true, isDirty = false, updatedAt = recentTs)
        val oldCleanDeletedRep = Repayment(id = "rep_old_clean", userId = userId, transactionId = activeTx.id, personId = activePerson.id, amount = 100.0, isDeleted = true, isDirty = false, updatedAt = oldTs)
        val oldDirtyDeletedRep = Repayment(id = "rep_old_dirty", userId = userId, transactionId = activeTx.id, personId = activePerson.id, amount = 100.0, isDeleted = true, isDirty = true, updatedAt = oldTs)
        db.repaymentDao().insertRepaymentsRaw(listOf(activeRep, recentDeletedRep, oldCleanDeletedRep, oldDirtyDeletedRep))

        // Phase 1: onlyClean = true purges ONLY old clean tombstones (leaves dirty old tombstones for next sync)
        val cleanPurgedCount = repository.purgeOldTombstones(userId = userId, onlyClean = true)
        assertEquals(3, cleanPurgedCount)

        val peopleAfterClean = db.personDao().getAllPeopleListDirect(userId).map { it.id }.toSet()
        val txsAfterClean = db.transactionDao().getAllTransactionsListDirect(userId).map { it.id }.toSet()
        val repsAfterClean = db.repaymentDao().getAllRepaymentsListDirect(userId).map { it.id }.toSet()
        assertEquals(setOf("p_active", "p_recent_del", "p_old_dirty"), peopleAfterClean)
        assertEquals(setOf("tx_active", "tx_recent_del", "tx_old_dirty"), txsAfterClean)
        assertEquals(setOf("rep_active", "rep_recent_del", "rep_old_dirty"), repsAfterClean)

        // Phase 2: onlyClean = false purges remaining expired tombstones, keeping active and recent tombstones
        val allOldPurgedCount = repository.purgeOldTombstones(userId = userId, onlyClean = false)
        assertEquals(3, allOldPurgedCount)

        assertEquals(setOf("p_active", "p_recent_del"), db.personDao().getAllPeopleListDirect(userId).map { it.id }.toSet())
        assertEquals(setOf("tx_active", "tx_recent_del"), db.transactionDao().getAllTransactionsListDirect(userId).map { it.id }.toSet())
        assertEquals(setOf("rep_active", "rep_recent_del"), db.repaymentDao().getAllRepaymentsListDirect(userId).map { it.id }.toSet())
    }

    @Test
    fun updateTransaction_movingToArchivedOrDeletedPerson_failsAndPreservesData() = runBlocking {
        val userId = "user_archive_move"
        val activeOwner = Person(id = "p_owner_active", userId = userId, firstName = "Karim")
        val archivedTarget = Person(id = "p_target_archived", userId = userId, firstName = "Nabil", isArchived = true)
        val deletedTarget = Person(id = "p_target_deleted", userId = userId, firstName = "Sami", isDeleted = true)
        db.personDao().insertPeopleRaw(listOf(activeOwner, archivedTarget, deletedTarget))

        val tx = DebtTransaction(
            id = "tx_move_guard",
            userId = userId,
            personId = activeOwner.id,
            type = TransactionType.LENT,
            amount = 1000.0,
            status = DebtStatus.PARTIALLY_PAID,
            transactionDate = System.currentTimeMillis()
        )
        db.transactionDao().insertTransaction(tx)

        val rep = Repayment(
            id = "rep_move_guard",
            userId = userId,
            transactionId = tx.id,
            personId = activeOwner.id,
            amount = 400.0
        )
        db.repaymentDao().insertRepayment(rep)

        val moveToArchived = repository.updateTransaction(
            transaction = tx.copy(personId = archivedTarget.id, amount = 1200.0),
            personName = archivedTarget.fullName,
            userId = userId
        )
        assertTrue(moveToArchived.isFailure)

        val moveToDeleted = repository.updateTransaction(
            transaction = tx.copy(personId = deletedTarget.id, amount = 1200.0),
            personName = deletedTarget.fullName,
            userId = userId
        )
        assertTrue(moveToDeleted.isFailure)

        val storedTx = db.transactionDao().getTransactionByIdDirect(tx.id)!!
        assertEquals(activeOwner.id, storedTx.personId)
        assertEquals(1000.0, storedTx.amount, 0.001)

        val storedRep = db.repaymentDao().getRepaymentsListDirect(userId).single { it.id == rep.id }
        assertEquals(activeOwner.id, storedRep.personId)
        assertEquals(400.0, storedRep.amount, 0.001)
    }

    @Test
    fun archivePerson_cancelsScheduledAlarmsAndRestoreReschedules() = runBlocking {
        val userId = "user_archive_alarm"
        val person = Person(id = "p_arch_alarm", userId = userId, firstName = "Amine")
        val otherPerson = Person(id = "p_keep_alarm", userId = userId, firstName = "Youssef")
        db.personDao().insertPeople(listOf(person, otherPerson))

        val futureDue = System.currentTimeMillis() + 10L * 24L * 60L * 60L * 1000L
        val personTx = repository.addTransaction(
            userId = userId,
            personId = person.id,
            personName = person.fullName,
            type = TransactionType.LENT,
            amount = 2000.0,
            transactionDate = System.currentTimeMillis(),
            dueDate = futureDue,
            reminderDaysBefore = 1,
            note = "Archive me"
        ).getOrThrow()

        val otherTx = repository.addTransaction(
            userId = userId,
            personId = otherPerson.id,
            personName = otherPerson.fullName,
            type = TransactionType.LENT,
            amount = 3000.0,
            transactionDate = System.currentTimeMillis(),
            dueDate = futureDue,
            reminderDaysBefore = 1,
            note = "Keep me"
        ).getOrThrow()

        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as android.app.AlarmManager
        val shadowAlarmManager = org.robolectric.Shadows.shadowOf(alarmManager)
        assertEquals(2, shadowAlarmManager.scheduledAlarms.size)

        val archiveRes = repository.archivePerson(person.id, userId)
        assertTrue(archiveRes.isSuccess)
        assertTrue(db.personDao().getPersonByIdDirect(person.id)!!.isArchived)
        assertEquals(1, shadowAlarmManager.scheduledAlarms.size)
        val remainingIntent = org.robolectric.Shadows.shadowOf(shadowAlarmManager.scheduledAlarms.single().operation).savedIntent
        assertEquals(otherTx.id, remainingIntent.getStringExtra(com.duyuni.app.notifications.DebtReminderReceiver.EXTRA_TX_ID))

        val restoreRes = repository.restorePerson(person.id, userId)
        assertTrue(restoreRes.isSuccess)
        assertFalse(db.personDao().getPersonByIdDirect(person.id)!!.isArchived)
        val rescheduledIds = shadowAlarmManager.scheduledAlarms.map { alarm ->
            org.robolectric.Shadows.shadowOf(alarm.operation).savedIntent
                .getStringExtra(com.duyuni.app.notifications.DebtReminderReceiver.EXTRA_TX_ID)
        }.toSet()
        assertEquals(setOf(personTx.id, otherTx.id), rescheduledIds)
    }
}
