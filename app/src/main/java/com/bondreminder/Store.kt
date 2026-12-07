package com.bondreminder

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import org.json.JSONArray
import org.json.JSONObject
import java.util.Calendar

object Store {
    private const val PREF = "bonds"
    private const val KEY = "items"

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

    fun anchorOf(o: JSONObject): Long = o.optLong("anchor", o.optLong("millis", 0L))

    // First occurrence strictly after "after". Returns -1 if there is none.
    fun nextDue(o: JSONObject, after: Long): Long {
        val anchor = anchorOf(o)
        val rep = o.optInt("repeat", 0)
        if (rep == 0) return if (anchor > after) anchor else -1L
        var n = 0
        while (true) {
            val c = Calendar.getInstance()
            c.timeInMillis = anchor
            c.add(Calendar.MONTH, n * rep)
            if (c.timeInMillis > after) return c.timeInMillis
            n++
        }
    }

    // Total amount of all occurrences between from and to (inclusive)
    fun sumIn(o: JSONObject, from: Long, to: Long): Double {
        val amt = o.optString("amount").replace(",", "").toDoubleOrNull() ?: return 0.0
        var total = 0.0
        var t = nextDue(o, from - 1)
        var guard = 0
        while (t > 0 && t <= to && guard < 1000) {
            total += amt
            t = nextDue(o, t)
            guard++
        }
        return total
    }

    private fun sameDay(a: Long, b: Long): Boolean {
        val c1 = Calendar.getInstance().apply { timeInMillis = a }
        val c2 = Calendar.getInstance().apply { timeInMillis = b }
        return c1.get(Calendar.YEAR) == c2.get(Calendar.YEAR) &&
            c1.get(Calendar.DAY_OF_YEAR) == c2.get(Calendar.DAY_OF_YEAR)
    }

    fun schedule(ctx: Context, o: JSONObject, fireNowIfToday: Boolean) {
        val now = System.currentTimeMillis()
        var trigger = nextDue(o, now)
        val anchor = anchorOf(o)
        if (fireNowIfToday && anchor <= now && sameDay(anchor, now)) trigger = now + 2000
        if (trigger < 0) return

        val id = o.getInt("id")
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val intent = Intent(ctx, ReminderReceiver::class.java).putExtra("id", id)
        val pi = PendingIntent.getBroadcast(
            ctx, id, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, trigger, pi)
    }

    fun rescheduleAll(ctx: Context) {
        val arr = load(ctx)
        for (i in 0 until arr.length()) schedule(ctx, arr.getJSONObject(i), false)
    }

    fun delete(ctx: Context, id: Int) {
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pi = PendingIntent.getBroadcast(
            ctx, id, Intent(ctx, ReminderReceiver::class.java),
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (pi != null) {
            am.cancel(pi)
            pi.cancel()
        }
        val old = load(ctx)
        val fresh = JSONArray()
        for (i in 0 until old.length()) {
            val o = old.getJSONObject(i)
            if (o.getInt("id") != id) fresh.put(o)
        }
        save(ctx, fresh)
    }
}
