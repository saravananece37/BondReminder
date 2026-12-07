package com.bondreminder

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat

// Fires at 8 PM on the due date.
// 1) reads bank SMS first; if the credit is found it is marked received
// 2) then shows either "received" or "due today, not received yet"
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getIntExtra("id", 0)
        val first = Store.find(context, id) ?: return
        var due = intent.getLongExtra("due", 0L)
        if (due <= 0L) due = Store.dueOnDay(first, System.currentTimeMillis())

        // step 1: check SMS (all credits, so other bonds get updated too)
        var matches: List<Store.Match> = emptyList()
        if (Store.hasSmsPermission(context)) {
            try {
                matches = Store.scanInbox(context, 45)
            } catch (e: Exception) {
                // inbox not readable; fall through to a normal reminder
            }
        }

        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, "Bond reminders", NotificationManager.IMPORTANCE_HIGH)
        )

        // step 2: tell the person what happened
        for (m in matches) {
            notify(context, nm, m.id, "Interest received ✓", m.text + " - marked completed")
        }

        val item = Store.find(context, id)
        if (item != null && due > 0L && !Store.isPaid(item, due)) {
            val amount = item.optString("amount")
            val person = item.optString("person")
            notify(
                context, nm, id, "Interest credit due today",
                "₹$amount from $person - not received yet"
            )
        }

        // set up the next 8 PM alarm
        if (item != null) Store.schedule(context, item, false)
    }

    private fun notify(ctx: Context, nm: NotificationManager, nid: Int, title: String, text: String) {
        val open = PendingIntent.getActivity(
            ctx, nid, Intent(ctx, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
        )
        val n = NotificationCompat.Builder(ctx, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        nm.notify(nid, n)
    }

    companion object {
        const val CHANNEL = "bond_reminders"
    }
}
