package com.duyuni.app.notifications

import android.app.AlarmManager
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import com.duyuni.app.model.DebtTransaction
import com.duyuni.app.util.AppLanguageManager
import com.duyuni.app.util.Formatters
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime

object ReminderScheduler {

    private const val ACTION_DEBT_REMINDER = "com.duyuni.app.ACTION_DEBT_REMINDER"
    private const val REQUEST_CODE_PREFS = "reminder_request_codes"
    private const val KEY_NEXT_REQUEST_CODE = "next_request_code"
    private const val KEY_PREFIX_TX = "req_"
    private val requestCodeLock = Any()

    internal fun computeReminderTimeMillis(
        dueDateMillis: Long,
        daysBefore: Int,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): Long {
        val dueZoned = Instant.ofEpochMilli(dueDateMillis).atZone(zoneId)
        val targetDate = dueZoned.toLocalDate().minusDays(daysBefore.toLong())
        return ZonedDateTime.of(targetDate, dueZoned.toLocalTime(), zoneId)
            .toInstant()
            .toEpochMilli()
    }

    internal fun getRequestCode(context: Context, transactionId: String): Int {
        val prefs = context.applicationContext
            .getSharedPreferences(REQUEST_CODE_PREFS, Context.MODE_PRIVATE)
        val key = "$KEY_PREFIX_TX$transactionId"
        val existing = prefs.getInt(key, -1)
        if (existing > 0) return existing

        synchronized(requestCodeLock) {
            val recheck = prefs.getInt(key, -1)
            if (recheck > 0) return recheck

            val nextId = prefs.getInt(KEY_NEXT_REQUEST_CODE, 1).coerceAtLeast(1)
            val allocated = nextId
            val nextAfter = if (nextId >= Int.MAX_VALUE - 1) 1 else nextId + 1
            prefs.edit()
                .putInt(key, allocated)
                .putInt(KEY_NEXT_REQUEST_CODE, nextAfter)
                .commit()
            return allocated
        }
    }

    internal fun findExistingRequestCode(context: Context, transactionId: String): Int? {
        val prefs = context.applicationContext
            .getSharedPreferences(REQUEST_CODE_PREFS, Context.MODE_PRIVATE)
        val existing = prefs.getInt("$KEY_PREFIX_TX$transactionId", -1)
        return existing.takeIf { it > 0 }
    }

    private fun clearRequestCode(context: Context, transactionId: String) {
        context.applicationContext
            .getSharedPreferences(REQUEST_CODE_PREFS, Context.MODE_PRIVATE)
            .edit()
            .remove("$KEY_PREFIX_TX$transactionId")
            .apply()
    }

    private fun buildReminderIntent(context: Context, transactionId: String): Intent {
        return Intent(context, DebtReminderReceiver::class.java).apply {
            action = ACTION_DEBT_REMINDER
            data = Uri.parse("duyuni://reminder/${Uri.encode(transactionId)}")
        }
    }

    fun scheduleReminder(
        context: Context,
        transaction: DebtTransaction,
        personName: String,
        skipIfPast: Boolean = false
    ) {
        val dueDate = transaction.dueDate ?: return
        val daysBefore = transaction.reminderDaysBefore ?: return
        if (daysBefore < 0) return

        val now = System.currentTimeMillis()
        val computedReminderTime = computeReminderTimeMillis(dueDate, daysBefore)
        if (skipIfPast && computedReminderTime <= now) {
            cancelAlarm(context, transaction.id)
            return
        }
        val reminderTimeMillis = if (computedReminderTime <= now) now + 5000L else computedReminderTime

        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val activeLang = AppLanguageManager.getLanguage(context)

        val intent = buildReminderIntent(context, transaction.id).apply {
            putExtra(DebtReminderReceiver.EXTRA_TX_ID, transaction.id)
            putExtra(DebtReminderReceiver.EXTRA_PERSON_NAME, personName)
            putExtra(DebtReminderReceiver.EXTRA_AMOUNT, Formatters.formatCurrency(transaction.amount, transaction.currencyCode, activeLang))
            putExtra(DebtReminderReceiver.EXTRA_TYPE, transaction.type.name)
            putExtra(DebtReminderReceiver.EXTRA_DUE_DATE, Formatters.formatDate(dueDate, activeLang))
        }

        val requestCode = getRequestCode(context, transaction.id)
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                alarmManager.setAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP,
                    reminderTimeMillis,
                    pendingIntent
                )
            } else {
                alarmManager.set(
                    AlarmManager.RTC_WAKEUP,
                    reminderTimeMillis,
                    pendingIntent
                )
            }
        } catch (e: SecurityException) {
            // In case exact alarm permission is missing on Android 12+, fall back to standard alarm
            try {
                alarmManager.set(AlarmManager.RTC_WAKEUP, reminderTimeMillis, pendingIntent)
            } catch (_: Exception) {}
        }
    }

    fun cancelAlarm(context: Context, transactionId: String) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val existingRequestCode = findExistingRequestCode(context, transactionId)
        if (existingRequestCode != null) {
            val intent = buildReminderIntent(context, transactionId)
            val pendingIntent = PendingIntent.getBroadcast(
                context,
                existingRequestCode,
                intent,
                PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
            )
            if (pendingIntent != null) {
                alarmManager.cancel(pendingIntent)
                pendingIntent.cancel()
            }
        }
        // Also cancel any legacy hashCode-based alarm if present from an older version
        val legacyIntent = Intent(context, DebtReminderReceiver::class.java)
        val legacyPendingIntent = PendingIntent.getBroadcast(
            context,
            transactionId.hashCode(),
            legacyIntent,
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (legacyPendingIntent != null) {
            alarmManager.cancel(legacyPendingIntent)
            legacyPendingIntent.cancel()
        }
    }

    fun cancelNotification(context: Context, transactionId: String) {
        try {
            val notificationManager =
                context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            val notificationId = findExistingRequestCode(context, transactionId)
                ?: transactionId.hashCode()
            notificationManager?.cancel(notificationId)
        } catch (_: Exception) {}
    }

    fun cancelReminder(context: Context, transactionId: String) {
        cancelAlarm(context, transactionId)
        cancelNotification(context, transactionId)
        clearRequestCode(context, transactionId)
    }
}
