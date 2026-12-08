package com.duyuni.app.notifications

import android.app.AlarmManager
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.duyuni.app.model.DebtTransaction
import com.duyuni.app.util.AppLanguageManager
import com.duyuni.app.util.Formatters
import java.util.concurrent.TimeUnit

object ReminderScheduler {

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
        val computedReminderTime = dueDate - TimeUnit.DAYS.toMillis(daysBefore.toLong())
        if (skipIfPast && computedReminderTime <= now) {
            cancelReminder(context, transaction.id)
            return
        }
        val reminderTimeMillis = if (computedReminderTime <= now) now + 5000L else computedReminderTime

        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val activeLang = AppLanguageManager.getLanguage(context)

        val intent = Intent(context, DebtReminderReceiver::class.java).apply {
            putExtra(DebtReminderReceiver.EXTRA_TX_ID, transaction.id)
            putExtra(DebtReminderReceiver.EXTRA_PERSON_NAME, personName)
            putExtra(DebtReminderReceiver.EXTRA_AMOUNT, Formatters.formatCurrency(transaction.amount, transaction.currencyCode, activeLang))
            putExtra(DebtReminderReceiver.EXTRA_TYPE, transaction.type.name)
            putExtra(DebtReminderReceiver.EXTRA_DUE_DATE, Formatters.formatDate(dueDate, activeLang))
        }

        val pendingIntent = PendingIntent.getBroadcast(
            context,
            transaction.id.hashCode(),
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

    fun cancelReminder(context: Context, transactionId: String) {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
        if (alarmManager != null) {
            val intent = Intent(context, DebtReminderReceiver::class.java)
            val pendingIntent = PendingIntent.getBroadcast(
                context,
                transactionId.hashCode(),
                intent,
                PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
            )
            if (pendingIntent != null) {
                alarmManager.cancel(pendingIntent)
                pendingIntent.cancel()
            }
        }
        try {
            val notificationManager =
                context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
            notificationManager?.cancel(transactionId.hashCode())
        } catch (_: Exception) {}
    }
}
