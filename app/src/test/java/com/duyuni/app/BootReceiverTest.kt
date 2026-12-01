package com.duyuni.app

import android.app.AlarmManager
import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.duyuni.app.data.AppDatabase
import com.duyuni.app.model.DebtStatus
import com.duyuni.app.model.DebtTransaction
import com.duyuni.app.model.Person
import com.duyuni.app.model.TransactionType
import com.duyuni.app.notifications.BootReceiver
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.util.concurrent.TimeUnit

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class BootReceiverTest {

    private lateinit var context: Context
    private lateinit var db: AppDatabase
    private lateinit var receiver: BootReceiver

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        receiver = BootReceiver()
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun reschedulePendingReminders_armsOnlyActiveFutureTransactionsForActiveUser() = runBlocking {
        val userId = "user_boot_test"
        val now = System.currentTimeMillis()
        val person = Person(
            id = "person_1",
            userId = userId,
            firstName = "Ahmed",
            lastName = "Ali"
        )
        db.personDao().insertPerson(person)

        // 1. Valid future active reminder -> MUST be scheduled
        val validTx = DebtTransaction(
            id = "tx_valid_future",
            userId = userId,
            personId = person.id,
            type = TransactionType.LENT,
            amount = 5000.0,
            dueDate = now + TimeUnit.DAYS.toMillis(5),
            reminderDaysBefore = 2,
            status = DebtStatus.ACTIVE,
            isDeleted = false
        )
        // 2. Paid transaction -> MUST NOT be scheduled
        val paidTx = DebtTransaction(
            id = "tx_paid",
            userId = userId,
            personId = person.id,
            type = TransactionType.LENT,
            amount = 1000.0,
            dueDate = now + TimeUnit.DAYS.toMillis(5),
            reminderDaysBefore = 1,
            status = DebtStatus.PAID,
            isDeleted = false
        )
        // 3. Soft-deleted transaction -> MUST NOT be scheduled
        val deletedTx = DebtTransaction(
            id = "tx_deleted",
            userId = userId,
            personId = person.id,
            type = TransactionType.LENT,
            amount = 2000.0,
            dueDate = now + TimeUnit.DAYS.toMillis(5),
            reminderDaysBefore = 1,
            status = DebtStatus.ACTIVE,
            isDeleted = true
        )
        // 4. Past reminder time -> MUST NOT be scheduled
        val pastReminderTx = DebtTransaction(
            id = "tx_past_reminder",
            userId = userId,
            personId = person.id,
            type = TransactionType.BORROWED,
            amount = 3000.0,
            dueDate = now + TimeUnit.DAYS.toMillis(1),
            reminderDaysBefore = 3,
            status = DebtStatus.PARTIALLY_PAID,
            isDeleted = false
        )
        // 5. Different user -> MUST NOT be scheduled
        val otherUserTx = DebtTransaction(
            id = "tx_other_user",
            userId = "other_user",
            personId = person.id,
            type = TransactionType.LENT,
            amount = 4000.0,
            dueDate = now + TimeUnit.DAYS.toMillis(5),
            reminderDaysBefore = 1,
            status = DebtStatus.ACTIVE,
            isDeleted = false
        )

        db.transactionDao().insertTransactions(
            listOf(validTx, paidTx, deletedTx, pastReminderTx, otherUserTx)
        )

        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val shadowAlarmManager = shadowOf(alarmManager)

        receiver.reschedulePendingReminders(context = context, db = db, userId = userId)

        assertEquals(1, shadowAlarmManager.scheduledAlarms.size)
        val expectedTrigger = validTx.dueDate!! - TimeUnit.DAYS.toMillis(validTx.reminderDaysBefore!!.toLong())
        assertEquals(expectedTrigger, shadowAlarmManager.scheduledAlarms.first().triggerAtTime)
    }

    @Test
    fun resolveActiveUserId_readsAuthPrefsAndFallsBackToGuest() {
        val prefs = context.getSharedPreferences("dain_auth_prefs", Context.MODE_PRIVATE)
        prefs.edit().clear().commit()
        assertEquals("guest", receiver.resolveActiveUserId(context))

        prefs.edit().putString("user_id", "uid_saved_123").commit()
        assertEquals("uid_saved_123", receiver.resolveActiveUserId(context))
    }
}
