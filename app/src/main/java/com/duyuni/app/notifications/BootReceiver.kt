package com.duyuni.app.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.duyuni.app.DainApplication
import com.duyuni.app.data.AppDatabase
import com.duyuni.app.model.DebtStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) {
            val pendingResult = goAsync()
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    reschedulePendingReminders(context)
                } catch (_: Exception) {
                } finally {
                    pendingResult.finish()
                }
            }
        }
    }

    internal suspend fun reschedulePendingReminders(
        context: Context,
        db: AppDatabase = AppDatabase.getInstance(context),
        userId: String = resolveActiveUserId(context)
    ) {
        val transactions = db.transactionDao()
            .getTransactionsWithReminderDirect(userId)
            .filter { it.status != DebtStatus.PAID }

        if (transactions.isEmpty()) return

        val peopleById = db.personDao()
            .getPeopleListDirect(userId)
            .associateBy { it.id }

        DebtReminderReceiver.createNotificationChannel(context)

        for (tx in transactions) {
            val person = peopleById[tx.personId]
            if (person == null || person.isDeleted || person.isArchived) {
                ReminderScheduler.cancelReminder(context, tx.id)
                continue
            }
            ReminderScheduler.scheduleReminder(context, tx, person.fullName, skipIfPast = false)
        }
    }

    internal fun resolveActiveUserId(context: Context): String {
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
        if (!prefsUserId.isNullOrBlank()) {
            return prefsUserId
        }

        return "guest"
    }
}
