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
import android.app.Notification
import android.app.NotificationManager
import android.content.Intent
import com.duyuni.app.notifications.BootReceiver
import com.duyuni.app.notifications.DebtReminderReceiver
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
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
        // 4. Past reminder time -> MUST be scheduled immediately (now + 5000ms)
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

        // Past reminder tx_past_reminder MUST be skipped on boot (no spam on every reboot)
        assertEquals(1, shadowAlarmManager.scheduledAlarms.size)
        val expectedFutureTrigger = validTx.dueDate!! - TimeUnit.DAYS.toMillis(validTx.reminderDaysBefore!!.toLong())
        assertEquals(expectedFutureTrigger, shadowAlarmManager.scheduledAlarms.single().triggerAtTime)
    }

    @Test
    fun reminderScheduler_skipIfPastSkipsOldReminderWhileDefaultSchedulesImmediately() {
        val now = System.currentTimeMillis()
        val pastTx = DebtTransaction(
            id = "tx_past_flag_check",
            userId = "user_sched",
            personId = "person_1",
            type = TransactionType.LENT,
            amount = 3000.0,
            dueDate = now + TimeUnit.DAYS.toMillis(1),
            reminderDaysBefore = 3,
            status = DebtStatus.ACTIVE,
            isDeleted = false
        )
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val shadowAlarmManager = shadowOf(alarmManager)

        com.duyuni.app.notifications.ReminderScheduler.scheduleReminder(
            context = context,
            transaction = pastTx,
            personName = "Karim",
            skipIfPast = true
        )
        assertEquals(0, shadowAlarmManager.scheduledAlarms.size)

        val beforeCall = System.currentTimeMillis()
        com.duyuni.app.notifications.ReminderScheduler.scheduleReminder(
            context = context,
            transaction = pastTx,
            personName = "Karim",
            skipIfPast = false
        )
        val afterCall = System.currentTimeMillis()
        assertEquals(1, shadowAlarmManager.scheduledAlarms.size)
        assertTrue(shadowAlarmManager.scheduledAlarms.single().triggerAtTime in (beforeCall + 5000L)..(afterCall + 5000L))
    }

    @Test
    fun debtReminderReceiver_postsNotificationWithSecretLockScreenVisibilityAndLocalization() = runBlocking {
        val userId = "uid_secret_1"
        val person = Person(id = "p_sec_1", userId = userId, firstName = "Karim", lastName = "B")
        val tx = DebtTransaction(
            id = "tx_secret_1",
            userId = userId,
            personId = person.id,
            type = TransactionType.LENT,
            amount = 5000.0,
            currencyCode = "DZD",
            dueDate = System.currentTimeMillis() + TimeUnit.DAYS.toMillis(2),
            reminderDaysBefore = 1,
            status = DebtStatus.ACTIVE,
            isDeleted = false
        )
        db.personDao().insertPerson(person)
        db.transactionDao().insertTransaction(tx)

        com.duyuni.app.util.AppLanguageManager.setLanguage(context, com.duyuni.app.util.AppLanguageManager.LANG_FRENCH)

        val intent = Intent(context, DebtReminderReceiver::class.java).apply {
            putExtra(DebtReminderReceiver.EXTRA_TX_ID, tx.id)
        }

        val postedResult = DebtReminderReceiver().handleReminderIntent(
            context = context,
            intent = intent,
            db = db,
            activeUserId = userId
        )

        assertTrue(postedResult)
        val notificationManager =
            context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val posted = shadowOf(notificationManager).allNotifications.lastOrNull()
        assertNotNull(posted)
        assertEquals(Notification.VISIBILITY_SECRET, posted!!.visibility)
        val title = posted.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        assertTrue("Expected localized French title, got: $title", title.contains("Remboursement attendu"))
    }

    @Test
    fun debtReminderReceiver_cancelsNotificationWhenTxDeletedPaidWrongUserOrSignedOut() = runBlocking {
        val ownerId = "uid_owner_1"
        val person = Person(id = "p_val_1", userId = ownerId, firstName = "Salim")
        val paidTx = DebtTransaction(
            id = "tx_paid_val",
            userId = ownerId,
            personId = person.id,
            type = TransactionType.BORROWED,
            amount = 1000.0,
            status = DebtStatus.PAID,
            isDeleted = false
        )
        val deletedTx = DebtTransaction(
            id = "tx_deleted_val",
            userId = ownerId,
            personId = person.id,
            type = TransactionType.LENT,
            amount = 2000.0,
            status = DebtStatus.ACTIVE,
            isDeleted = true
        )
        val activeTx = DebtTransaction(
            id = "tx_active_val",
            userId = ownerId,
            personId = person.id,
            type = TransactionType.LENT,
            amount = 3000.0,
            status = DebtStatus.ACTIVE,
            isDeleted = false
        )
        db.personDao().insertPerson(person)
        db.transactionDao().insertTransactions(listOf(paidTx, deletedTx, activeTx))

        val receiverInstance = DebtReminderReceiver()
        val notificationManager =
            context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val initialCount = shadowOf(notificationManager).allNotifications.size

        // Paid tx -> rejected
        assertEquals(
            false,
            receiverInstance.handleReminderIntent(
                context,
                Intent().putExtra(DebtReminderReceiver.EXTRA_TX_ID, paidTx.id),
                db = db,
                activeUserId = ownerId
            )
        )
        // Deleted tx -> rejected
        assertEquals(
            false,
            receiverInstance.handleReminderIntent(
                context,
                Intent().putExtra(DebtReminderReceiver.EXTRA_TX_ID, deletedTx.id),
                db = db,
                activeUserId = ownerId
            )
        )
        // Missing tx -> rejected
        assertEquals(
            false,
            receiverInstance.handleReminderIntent(
                context,
                Intent().putExtra(DebtReminderReceiver.EXTRA_TX_ID, "nonexistent_tx"),
                db = db,
                activeUserId = ownerId
            )
        )
        // Wrong active user -> rejected
        assertEquals(
            false,
            receiverInstance.handleReminderIntent(
                context,
                Intent().putExtra(DebtReminderReceiver.EXTRA_TX_ID, activeTx.id),
                db = db,
                activeUserId = "other_user"
            )
        )
        // Signed out (null activeUserId) -> rejected
        assertEquals(
            false,
            receiverInstance.handleReminderIntent(
                context,
                Intent().putExtra(DebtReminderReceiver.EXTRA_TX_ID, activeTx.id),
                db = db,
                activeUserId = null
            )
        )
        assertEquals(initialCount, shadowOf(notificationManager).allNotifications.size)
    }

    @Test
    fun resolveActiveUserId_readsAuthPrefsAndFallsBackToGuest() {
        val prefs = context.getSharedPreferences("dain_auth_prefs", Context.MODE_PRIVATE)
        prefs.edit().clear().commit()
        assertEquals("guest", receiver.resolveActiveUserId(context))

        prefs.edit().putString("user_id", "uid_saved_123").commit()
        assertEquals("uid_saved_123", receiver.resolveActiveUserId(context))
    }

    @Test
    fun mainActivity_extractNotificationTxId_readsExtraSafely() {
        val validIntent = Intent().putExtra(DebtReminderReceiver.EXTRA_TX_ID, "tx_nav_1")
        assertEquals("tx_nav_1", MainActivity.extractNotificationTxId(validIntent))
        assertEquals(null, MainActivity.extractNotificationTxId(Intent()))
        assertEquals(null, MainActivity.extractNotificationTxId(null))
    }
}
