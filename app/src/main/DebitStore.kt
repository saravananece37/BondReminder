package com.bondreminder

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import org.json.JSONArray
import org.json.JSONObject

// Debit Diary data: bills / payments you have to make (RD, EB bill, rent, CC bill ...).
// Stored in its own file, completely separate from the interest credits.
// A debit uses the same keys as a credit (anchor, repeat, until, paid, paidAmt, amount),
// so the date maths of Store is reused.
object DebitStore {
    private const val PREF = "debits"
    private const val KEY = "items"
    private const val DAY = 86400000L

    val CATEGORY_PRESETS = arrayOf(
        "RD", "EB Bill", "Broadband Bill", "Mobile Recharge", "Rent",
        "Chit Fund", "CC Bill", "Loan EMI", "Insurance"
    )

    fun load(ctx: Context): JSONArray =
        JSONArray(ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE).getString(KEY, "[]"))

    fun save(ctx: Context, arr: JSONArray) {
        ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE)
            .edit().putString(KEY, arr.toString()).apply()
    }

    fun find(ctx: Context, id: Int): JSONObject? {
        val arr = load(ctx)
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            if (o.getInt("id") == id) return o
        }
        return null
    }

    fun update(ctx: Context, id: Int, block: (JSONObject) -> Unit) {
        val arr = load(ctx)
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            if (o.getInt("id") == id) {
                block(o)
                save(ctx, arr)
                schedule(ctx, o)
                return
            }
        }
    }

    fun delete(ctx: Context, id: Int) {
        val arr = load(ctx)
        val fresh = JSONArray()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            if (o.getInt("id") != id) fresh.put(o)
        }
        save(ctx, fresh)
        cancelAlarm(ctx, id)
    }

    fun categoryOf(o: JSONObject): String = o.optString("category", "").trim()

    fun amountOf(o: JSONObject): Double =
        o.optString("amount").replace(",", "").toDoubleOrNull() ?: 0.0

    // paid with the real amount (bills like EB / CC change every month)
    fun markPaid(o: JSONObject, t: Long, amount: String) {
        Store.markPaid(o, t)
        val m = o.optJSONObject("paidAmt") ?: JSONObject()
        m.put(t.toString(), if (amount.isEmpty()) o.optString("amount") else amount)
        o.put("paidAmt", m)
    }

    // ---------- alarms ----------
    // 8 PM the evening before the due date, 8 PM on the due date, then every
    // evening at 8 PM while it is unpaid.

    fun nextAlarmTime(o: JSONObject, now: Long): Long {
        val from = Store.startOfDay(now) - 30 * DAY
        val t = Store.currentDue(o, from)
        if (t <= 0L) return -1L
        if (t <= Store.endOfDay(now)) return Store.next8pm(now)
        val before = Store.alarmTimeFor(t - DAY)
        return if (before > now) before else Store.alarmTimeFor(t)
    }

    fun schedule(ctx: Context, o: JSONObject) {
        val id = o.getInt("id")
        val trigger = nextAlarmTime(o, System.currentTimeMillis())
        if (trigger < 0L) {
            cancelAlarm(ctx, id)
            return
        }
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val intent = Intent(ctx, DebitReminderReceiver::class.java).putExtra("id", id)
        val pi = PendingIntent.getBroadcast(
            ctx, id, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, trigger, pi)
    }

    private fun cancelAlarm(ctx: Context, id: Int) {
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pi = PendingIntent.getBroadcast(
            ctx, id, Intent(ctx, DebitReminderReceiver::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        am.cancel(pi)
    }

    fun rescheduleAll(ctx: Context) {
        val arr = load(ctx)
        for (i in 0 until arr.length()) schedule(ctx, arr.getJSONObject(i))
    }

    fun importJson(ctx: Context, text: String): Int {
        val incoming = JSONArray(text.trim())
        val cur = load(ctx)
        val ids = HashSet<Int>()
        for (i in 0 until cur.length()) ids.add(cur.getJSONObject(i).getInt("id"))
        var added = 0
        for (i in 0 until incoming.length()) {
            val o = incoming.getJSONObject(i)
            if (!o.has("id")) continue
            if (ids.add(o.getInt("id"))) {
                cur.put(o)
                added++
            }
        }
        save(ctx, cur)
        rescheduleAll(ctx)
        return added
    }
}
