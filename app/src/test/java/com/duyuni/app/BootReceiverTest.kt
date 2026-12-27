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
import com.duyuni.app.notifications.ReminderScheduler
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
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

        val beforeBoot = System.currentTimeMillis()
        receiver.reschedulePendingReminders(context = context, db = db, userId = userId)
        val afterBoot = System.currentTimeMillis()

        // Both valid future reminder AND missed past reminder MUST be scheduled on boot (missed fires at now + 5000ms)
        assertEquals(2, shadowAlarmManager.scheduledAlarms.size)
        val expectedFutureTrigger = ReminderScheduler.computeReminderTimeMillis(
            validTx.dueDate!!,
            validTx.reminderDaysBefore!!
        )
        val triggers = shadowAlarmManager.scheduledAlarms.map { it.triggerAtTime }
        assertTrue(triggers.contains(expectedFutureTrigger))
        assertTrue(triggers.any { it in (beforeBoot + 5000L)..(afterBoot + 5000L) })
    }

    @Test
    fun reschedulePendingReminders_skipsAndCancelsAlarmsForArchivedDeletedOrMissingPeople() = runBlocking {
        val userId = "user_boot_archive"
        val now = System.currentTimeMillis()
        val activePerson = Person(id = "p_boot_active", userId = userId, firstName = "Karim")
        val archivedPerson = Person(id = "p_boot_archived", userId = userId, firstName = "Farid", isArchived = true)
        val deletedPerson = Person(id = "p_boot_deleted", userId = userId, firstName = "Sami", isDeleted = true)
        db.personDao().insertPeopleRaw(listOf(activePerson, archivedPerson, deletedPerson))

        val activeTx = DebtTransaction(
            id = "tx_boot_active_keep",
            userId = userId,
            personId = activePerson.id,
            type = TransactionType.LENT,
            amount = 1000.0,
            dueDate = now + TimeUnit.DAYS.toMillis(5),
            reminderDaysBefore = 1,
            status = DebtStatus.ACTIVE,
            isDeleted = false
        )
        val archivedTx = DebtTransaction(
            id = "tx_boot_archived_cancel",
            userId = userId,
            personId = archivedPerson.id,
            type = TransactionType.LENT,
            amount = 2000.0,
            dueDate = now + TimeUnit.DAYS.toMillis(5),
            reminderDaysBefore = 1,
            status = DebtStatus.ACTIVE,
            isDeleted = false
        )
        val deletedOwnerTx = DebtTransaction(
            id = "tx_boot_deleted_owner_cancel",
            userId = userId,
            personId = deletedPerson.id,
            type = TransactionType.LENT,
            amount = 3000.0,
            dueDate = now + TimeUnit.DAYS.toMillis(5),
            reminderDaysBefore = 1,
            status = DebtStatus.ACTIVE,
            isDeleted = false
        )
        val missingOwnerTx = DebtTransaction(
            id = "tx_boot_missing_owner_cancel",
            userId = userId,
            personId = "p_nonexistent",
            type = TransactionType.LENT,
            amount = 4000.0,
            dueDate = now + TimeUnit.DAYS.toMillis(5),
            reminderDaysBefore = 1,
            status = DebtStatus.ACTIVE,
            isDeleted = false
        )
        db.transactionDao().insertTransactions(listOf(activeTx, archivedTx, deletedOwnerTx, missingOwnerTx))

        // Pre-schedule alarms for archived, deleted, and missing owners to verify boot cancels them
        ReminderScheduler.scheduleReminder(context, archivedTx, archivedPerson.fullName)
        ReminderScheduler.scheduleReminder(context, deletedOwnerTx, deletedPerson.fullName)
        ReminderScheduler.scheduleReminder(context, missingOwnerTx, "Missing")
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val shadowAlarmManager = shadowOf(alarmManager)
        assertEquals(3, shadowAlarmManager.scheduledAlarms.size)

        receiver.reschedulePendingReminders(context = context, db = db, userId = userId)

        assertEquals(1, shadowAlarmManager.scheduledAlarms.size)
        val remainingTxId = shadowOf(shadowAlarmManager.scheduledAlarms.single().operation).savedIntent
            .getStringExtra(DebtReminderReceiver.EXTRA_TX_ID)
        assertEquals(activeTx.id, remainingTxId)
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

        // Post a notification for this transaction, then run scheduleReminder(..., skipIfPast = true):
        // It must cancel ONLY the alarm, leaving the active notification intact for the user.
        val notificationManager =
            context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val dummyNotification = Notification.Builder(context, DebtReminderReceiver.CHANNEL_ID)
            .setContentTitle("Reminder")
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .build()
        notificationManager.notify(
            ReminderScheduler.getRequestCode(context, pastTx.id),
            dummyNotification
        )
        assertEquals(1, shadowOf(notificationManager).allNotifications.size)

        com.duyuni.app.notifications.ReminderScheduler.scheduleReminder(
            context = context,
            transaction = pastTx,
            personName = "Karim",
            skipIfPast = true
        )
        assertEquals(0, shadowAlarmManager.scheduledAlarms.size)
        assertEquals(1, shadowOf(notificationManager).allNotifications.size)

        // Explicit cancelReminder (e.g., on delete/paid) removes BOTH alarm and notification.
        com.duyuni.app.notifications.ReminderScheduler.cancelReminder(context, pastTx.id)
        assertEquals(0, shadowOf(notificationManager).allNotifications.size)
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
    fun debtReminderReceiver_postsNoNotificationAndCancelsAlarmForArchivedPerson() = runBlocking {
        val ownerId = "uid_archived_owner"
        val archivedPerson = Person(
            id = "p_archived_notif",
            userId = ownerId,
            firstName = "Farid",
            isArchived = true
        )
        val tx = DebtTransaction(
            id = "tx_archived_notif",
            userId = ownerId,
            personId = archivedPerson.id,
            type = TransactionType.LENT,
            amount = 2500.0,
            dueDate = System.currentTimeMillis() + TimeUnit.DAYS.toMillis(5),
            reminderDaysBefore = 1,
            status = DebtStatus.ACTIVE,
            isDeleted = false
        )
        db.personDao().insertPerson(archivedPerson)
        db.transactionDao().insertTransaction(tx)

        ReminderScheduler.scheduleReminder(context, tx, archivedPerson.fullName)
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        assertEquals(1, shadowOf(alarmManager).scheduledAlarms.size)

        val notificationManager =
            context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val initialCount = shadowOf(notificationManager).allNotifications.size

        val posted = DebtReminderReceiver().handleReminderIntent(
            context = context,
            intent = Intent().putExtra(DebtReminderReceiver.EXTRA_TX_ID, tx.id),
            db = db,
            activeUserId = ownerId
        )

        assertEquals(false, posted)
        assertEquals(initialCount, shadowOf(notificationManager).allNotifications.size)
        assertEquals(0, shadowOf(alarmManager).scheduledAlarms.size)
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

    @Test
    fun computeReminderTimeMillis_acrossDstTransitions_preservesWallClockTime() {
        val parisZone = ZoneId.of("Europe/Paris")

        // Spring-forward (2026-03-29): due 2026-03-30 14:30, 2 days before -> 2026-03-28 14:30
        val afterSpringDue = ZonedDateTime.of(2026, 3, 30, 14, 30, 0, 0, parisZone)
            .toInstant().toEpochMilli()
        val springReminderMillis = ReminderScheduler.computeReminderTimeMillis(
            dueDateMillis = afterSpringDue,
            daysBefore = 2,
            zoneId = parisZone
        )
        val springReminderZoned = java.time.Instant.ofEpochMilli(springReminderMillis).atZone(parisZone)
        assertEquals(LocalDate.of(2026, 3, 28), springReminderZoned.toLocalDate())
        assertEquals(LocalTime.of(14, 30), springReminderZoned.toLocalTime())

        // Fall-back (2026-10-25): due 2026-10-26 09:15, 2 days before -> 2026-10-24 09:15
        val afterFallBackDue = ZonedDateTime.of(2026, 10, 26, 9, 15, 0, 0, parisZone)
            .toInstant().toEpochMilli()
        val fallBackReminderMillis = ReminderScheduler.computeReminderTimeMillis(
            dueDateMillis = afterFallBackDue,
            daysBefore = 2,
            zoneId = parisZone
        )
        val fallBackReminderZoned = java.time.Instant.ofEpochMilli(fallBackReminderMillis).atZone(parisZone)
        assertEquals(LocalDate.of(2026, 10, 24), fallBackReminderZoned.toLocalDate())
        assertEquals(LocalTime.of(9, 15), fallBackReminderZoned.toLocalTime())
    }

    @Test
    fun reminderScheduler_hashCollisionIds_doNotCollideInPendingIntentOrCancel() {
        val idA = "Aa"
        val idB = "BB"
        assertEquals(idA.hashCode(), idB.hashCode())

        val futureDue = System.currentTimeMillis() + TimeUnit.DAYS.toMillis(5)
        val txA = DebtTransaction(
            id = idA,
            userId = "u_coll",
            personId = "p1",
            type = TransactionType.LENT,
            amount = 1000.0,
            dueDate = futureDue,
            reminderDaysBefore = 1,
            status = DebtStatus.ACTIVE
        )
        val txB = txA.copy(id = idB, amount = 2000.0)

        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val shadowAlarmManager = shadowOf(alarmManager)

        ReminderScheduler.scheduleReminder(context, txA, "Person A")
        ReminderScheduler.scheduleReminder(context, txB, "Person B")

        assertNotEquals(
            ReminderScheduler.getRequestCode(context, idA),
            ReminderScheduler.getRequestCode(context, idB)
        )
        assertEquals(2, shadowAlarmManager.scheduledAlarms.size)

        ReminderScheduler.cancelReminder(context, idA)
        assertEquals(1, shadowAlarmManager.scheduledAlarms.size)
        val remainingAlarmIntent = shadowOf(shadowAlarmManager.scheduledAlarms.single().operation).savedIntent
        assertEquals(idB, remainingAlarmIntent.getStringExtra(DebtReminderReceiver.EXTRA_TX_ID))
    }
}
