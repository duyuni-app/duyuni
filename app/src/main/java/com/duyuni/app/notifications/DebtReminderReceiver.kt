package com.duyuni.app.notifications

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.duyuni.app.MainActivity

class DebtReminderReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val transactionId = intent.getStringExtra(EXTRA_TX_ID) ?: return
        val personName = intent.getStringExtra(EXTRA_PERSON_NAME) ?: "Contact"
        val amountStr = intent.getStringExtra(EXTRA_AMOUNT) ?: ""
        val typeStr = intent.getStringExtra(EXTRA_TYPE) ?: "LENT"
        val dueDateStr = intent.getStringExtra(EXTRA_DUE_DATE) ?: ""

        createNotificationChannel(context)

        val openAppIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_TX_ID, transactionId)
        }

        val pendingIntent = PendingIntent.getActivity(
            context,
            transactionId.hashCode(),
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val title = if (typeStr == "BORROWED") {
            "Payment Due: $personName"
        } else {
            "Repayment Expected: $personName"
        }

        val body = if (typeStr == "BORROWED") {
            "You owe $amountStr to $personName, due on $dueDateStr."
        } else {
            "$personName owes you $amountStr, expected on $dueDateStr."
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

        val notificationManager =
            context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        notificationManager.notify(transactionId.hashCode(), notification)
    }

    companion object {
        const val CHANNEL_ID = "dain_debt_reminders"
        const val CHANNEL_NAME = "Debt Repayment Reminders"
        const val EXTRA_TX_ID = "extra_tx_id"
        const val EXTRA_PERSON_NAME = "extra_person_name"
        const val EXTRA_AMOUNT = "extra_amount"
        const val EXTRA_TYPE = "extra_type"
        const val EXTRA_DUE_DATE = "extra_due_date"

        fun createNotificationChannel(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    CHANNEL_NAME,
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "Local notifications for upcoming personal debt repayments"
                    enableVibration(true)
                }
                val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                manager.createNotificationChannel(channel)
            }
        }
    }
}
