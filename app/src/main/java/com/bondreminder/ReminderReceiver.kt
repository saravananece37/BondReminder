package com.bondreminder

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getIntExtra("id", 0)
        val item = Store.find(context, id) ?: return

        val channelId = "bond_reminders"
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(
            NotificationChannel(channelId, "Bond reminders", NotificationManager.IMPORTANCE_HIGH)
        )
        val person = item.optString("person")
        val amount = item.optString("amount")
        val open = PendingIntent.getActivity(
            context, id, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
        )
        val n = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("Interest credit due today")
            .setContentText("₹$amount from $person")
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        nm.notify(id, n)

        // set up the next occurrence for repeating reminders
        Store.schedule(context, item, false)
    }
}
