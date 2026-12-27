package com.duyuni.app.notifications

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.duyuni.app.DainApplication
import com.duyuni.app.MainActivity
import com.duyuni.app.data.AppDatabase
import com.duyuni.app.model.DebtStatus
import com.duyuni.app.model.TransactionType
import com.duyuni.app.util.AppLanguageManager
import com.duyuni.app.util.AppStrings
import com.duyuni.app.util.AppStringsProvider
import com.duyuni.app.util.Formatters
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class DebtReminderReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val transactionId = intent.getStringExtra(EXTRA_TX_ID) ?: return
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                handleReminderIntent(context = context, intent = intent)
            } catch (_: Exception) {
                // Fail closed: do not show unverified notifications
            } finally {
                pendingResult.finish()
            }
        }
    }

    internal suspend fun handleReminderIntent(
        context: Context,
        intent: Intent,
        db: AppDatabase = AppDatabase.getInstance(context),
        activeUserId: String? = resolveActiveUserId(context)
    ): Boolean {
        val transactionId = intent.getStringExtra(EXTRA_TX_ID)?.takeIf { it.isNotBlank() } ?: return false
        val notificationManager =
            context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        val tx = db.transactionDao().getTransactionByIdDirect(transactionId)
        val person = tx?.let { db.personDao().getPersonByIdDirect(it.personId) }
        val isValid = tx != null &&
            !tx.isDeleted &&
            tx.status != DebtStatus.PAID &&
            (person == null || (!person.isDeleted && !person.isArchived)) &&
            !activeUserId.isNullOrBlank() &&
            tx.userId == activeUserId

        val notificationId = ReminderScheduler.getRequestCode(context, transactionId)
        if (tx == null || !isValid) {
            notificationManager.cancel(notificationId)
            ReminderScheduler.cancelReminder(context, transactionId)
            return false
        }

        val lang = AppLanguageManager.getLanguage(context)
        val strings = AppStringsProvider.get(lang)
        createNotificationChannel(context, strings)

        val personName = person?.fullName?.takeIf { it.isNotBlank() }
            ?: intent.getStringExtra(EXTRA_PERSON_NAME)?.takeIf { it.isNotBlank() }
            ?: strings.notificationDefaultContact
        val amountStr = Formatters.formatCurrency(tx.amount, tx.currencyCode, lang)
        val dueDateStr = tx.dueDate?.let { Formatters.formatDate(it, lang) }
            ?: (intent.getStringExtra(EXTRA_DUE_DATE) ?: "")

        val openAppIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_TX_ID, transactionId)
        }

        val pendingIntent = PendingIntent.getActivity(
            context,
            notificationId,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val title = if (tx.type == TransactionType.BORROWED) {
            String.format(strings.notificationTitleBorrowed, personName)
        } else {
            String.format(strings.notificationTitleLent, personName)
        }

        val body = if (tx.type == TransactionType.BORROWED) {
            String.format(strings.notificationBodyBorrowed, amountStr, personName, dueDateStr)
        } else {
            String.format(strings.notificationBodyLent, personName, amountStr, dueDateStr)
        }

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setVisibility(NotificationCompat.VISIBILITY_SECRET)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)
            .build()

        notificationManager.notify(notificationId, notification)
        return true
    }

    internal fun resolveActiveUserId(context: Context): String? {
        val appSessionUserId = try {
            (context.applicationContext as? DainApplication)
                ?.authManager
                ?.currentSession
                ?.value
                ?.userId
        } catch (_: Exception) {
            null
        }
        if (!appSessionUserId.isNullOrBlank()) {
            return appSessionUserId
        }

        val prefsUserId = context
            .getSharedPreferences("dain_auth_prefs", Context.MODE_PRIVATE)
            .getString("user_id", null)
        return prefsUserId?.takeIf { it.isNotBlank() }
    }

    companion object {
        const val CHANNEL_ID = "dain_debt_reminders"
        const val EXTRA_TX_ID = "extra_tx_id"
        const val EXTRA_PERSON_NAME = "extra_person_name"
        const val EXTRA_AMOUNT = "extra_amount"
        const val EXTRA_TYPE = "extra_type"
        const val EXTRA_DUE_DATE = "extra_due_date"

        fun createNotificationChannel(
            context: Context,
            strings: AppStrings = AppStringsProvider.get(AppLanguageManager.getLanguage(context))
        ) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    strings.notificationChannelName,
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = strings.notificationChannelDescription
                    enableVibration(true)
                }
                val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                manager.createNotificationChannel(channel)
            }
        }
    }
}
