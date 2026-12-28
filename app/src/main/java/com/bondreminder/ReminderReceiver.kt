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
        if (Store.find(context, id) == null) return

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

        // step 2: tell what was found in SMS
        for (m in matches) {
            notify(context, nm, m.id, "Credit received ✓", m.text + " - marked completed")
        }

        // step 3: whatever is still due today or overdue gets a reminder (every evening)
        val item = Store.find(context, id) ?: return
        val now = System.currentTimeMillis()
        val today0 = Store.startOfDay(now)
        val lines = ArrayList<String>()
        var overdue = false

        val di = Store.currentDue(item, today0 - 30L * 86400000L)
        if (di > 0L && Store.startOfDay(di) <= today0) {
            val late = Math.floorDiv(today0 - Store.startOfDay(di), 86400000L).toInt()
            if (late > 0) overdue = true
            lines.add("Interest ₹" + item.optString("amount") + lateText(late))
        }
        val list = Store.prinList(item)
        for (i in Store.duePrin(item, Store.endOfDay(now))) {
            val e = list.getJSONObject(i)
            val late = Math.floorDiv(today0 - Store.startOfDay(e.optLong("date")), 86400000L).toInt()
            if (late > 0) overdue = true
            lines.add("Principal ₹" + e.optString("amt") + lateText(late))
        }
        val hasMoney = lines.isNotEmpty()
        val tr = Store.tdsRemindOf(item)
        if (tr > 0L && !Store.tdsDone(item) && Store.startOfDay(tr) <= today0) {
            val to = Store.tdsToOf(item)
            lines.add("Submit TDS form" + (if (to.isNotEmpty()) " to $to" else ""))
        }
        if (lines.isNotEmpty()) {
            val title = when {
                !hasMoney -> "TDS form reminder - " + item.optString("person")
                overdue -> "Not received yet - " + item.optString("person")
                else -> "Credit due today"
            }
            notify(
                context, nm, id, title,
                item.optString("person") + ": " + lines.joinToString("; ") + " (tap to open)"
            )
        }

        // set up the next 8 PM alarm
        Store.schedule(context, item, false)
    }

    private fun lateText(days: Int): String =
        if (days <= 0) " due today" else " overdue $days day" + (if (days > 1) "s" else "")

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
