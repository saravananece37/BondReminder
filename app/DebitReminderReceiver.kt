package com.bondreminder

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat

// 8 PM reminder for a bill: the evening before, on the due date, and every evening
// after that until it is marked paid.
class DebitReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getIntExtra("id", 0)
        val item = DebitStore.find(context, id) ?: return
        val now = System.currentTimeMillis()
        val today0 = Store.startOfDay(now)
        val due = Store.currentDue(item, today0 - 30L * 86400000L)
        if (due > 0L) {
            val diff = Math.floorDiv(Store.startOfDay(due) - today0, 86400000L).toInt()
            if (diff <= 1) {
                val amt = DebitStore.amountOf(item)
                val amtText = if (amt > 0) "₹" + item.optString("amount") else "amount varies"
                val what = item.optString("name") + " (" + amtText + ")"
                val text = when {
                    diff < 0 -> what + " - overdue " + (-diff) + " day" + (if (-diff > 1) "s" else "")
                    diff == 0 -> what + " - due today"
                    else -> what + " - due tomorrow"
                }
                val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                nm.createNotificationChannel(
                    NotificationChannel(CHANNEL, "Bill reminders", NotificationManager.IMPORTANCE_HIGH)
                )
                val open = PendingIntent.getActivity(
                    context, id, Intent(context, DebitActivity::class.java), PendingIntent.FLAG_IMMUTABLE
                )
                val n = NotificationCompat.Builder(context, CHANNEL)
                    .setSmallIcon(android.R.drawable.ic_dialog_info)
                    .setContentTitle(if (diff < 0) "Bill overdue" else "Bill to pay")
                    .setContentText(text)
                    .setContentIntent(open)
                    .setAutoCancel(true)
                    .build()
                nm.notify(id xor 0x40000000, n)
            }
        }
        DebitStore.schedule(context, item)
    }

    companion object {
        const val CHANNEL = "debit_reminders"
    }
}
