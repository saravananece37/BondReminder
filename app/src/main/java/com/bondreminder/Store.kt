package com.bondreminder

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

object Store {
    private const val PREF = "bonds"
    private const val KEY = "items"
    private const val DAY = 86400000L

    private val amountRegex =
        Regex("(?i)(?:rs\\.?|inr|₹)\\s*([0-9][0-9,]*(?:\\.[0-9]{1,2})?)")
    private val crRegex = Regex("(?i)\\bcr\\b")

    // ---------- basic storage ----------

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

    // change one item, save, and refresh its alarm
    fun update(ctx: Context, id: Int, block: (JSONObject) -> Unit) {
        val arr = load(ctx)
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            if (o.getInt("id") == id) {
                block(o)
                save(ctx, arr)
                schedule(ctx, o, false)
                return
            }
        }
    }

    fun getName(ctx: Context): String =
        ctx.getSharedPreferences("profile", Context.MODE_PRIVATE).getString("name", "") ?: ""

    fun setName(ctx: Context, name: String) {
        ctx.getSharedPreferences("profile", Context.MODE_PRIVATE)
            .edit().putString("name", name).apply()
    }

    // ---------- occurrences ----------

    fun anchorOf(o: JSONObject): Long = o.optLong("anchor", o.optLong("millis", 0L))

    fun repeatOf(o: JSONObject): Int = o.optInt("repeat", 0)

    // last date a repeating credit is paid; 0 means no end
    fun untilOf(o: JSONObject): Long = o.optLong("until", 0L)

    fun occurrence(o: JSONObject, n: Int): Long {
        val c = Calendar.getInstance()
        c.timeInMillis = anchorOf(o)
        c.add(Calendar.MONTH, n * repeatOf(o))
        return c.timeInMillis
    }

    fun isPaid(o: JSONObject, t: Long): Boolean {
        val p = o.optJSONArray("paid") ?: return false
        for (i in 0 until p.length()) if (p.optLong(i) == t) return true
        return false
    }

    fun markPaid(o: JSONObject, t: Long) {
        val p = o.optJSONArray("paid") ?: JSONArray()
        if (!isPaid(o, t)) p.put(t)
        o.put("paid", p)
    }

    // first unpaid occurrence strictly after "after"; -1 if none
    fun nextDue(o: JSONObject, after: Long): Long {
        val rep = repeatOf(o)
        if (rep == 0) {
            val t = anchorOf(o)
            return if (t > after && !isPaid(o, t)) t else -1L
        }
        var n = 0
        while (n < 5000) {
            val t = occurrence(o, n)
            if (untilOf(o) > 0 && t > untilOf(o)) return -1L
            if (t > after && !isPaid(o, t)) return t
            n++
        }
        return -1L
    }

    // the credit to show on screen: first unpaid occurrence on/after "from"
    // (one-time credits stay until paid, so overdue ones remain visible)
    fun currentDue(o: JSONObject, from: Long): Long {
        val rep = repeatOf(o)
        if (rep == 0) {
            val t = anchorOf(o)
            return if (isPaid(o, t)) -1L else t
        }
        var n = 0
        while (n < 5000) {
            val t = occurrence(o, n)
            if (untilOf(o) > 0 && t > untilOf(o)) return -1L
            if (t >= from && !isPaid(o, t)) return t
            n++
        }
        return -1L
    }

    // total of unpaid occurrences between from and to (inclusive)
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

    // ---------- alarms ----------

    private fun cancelAlarm(ctx: Context, id: Int) {
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pi = PendingIntent.getBroadcast(
            ctx, id, Intent(ctx, ReminderReceiver::class.java),
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        )
        if (pi != null) {
            am.cancel(pi)
            pi.cancel()
        }
    }

    fun schedule(ctx: Context, o: JSONObject, fireNowIfToday: Boolean) {
        val now = System.currentTimeMillis()
        val id = o.getInt("id")
        var trigger = nextDue(o, now)
        val anchor = anchorOf(o)
        if (fireNowIfToday && anchor <= now && sameDay(anchor, now) && !isPaid(o, anchor)) {
            trigger = now + 2000
        }
        if (trigger < 0) {
            cancelAlarm(ctx, id)
            return
        }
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
        cancelAlarm(ctx, id)
        val old = load(ctx)
        val fresh = JSONArray()
        for (i in 0 until old.length()) {
            val o = old.getJSONObject(i)
            if (o.getInt("id") != id) fresh.put(o)
        }
        save(ctx, fresh)
    }

    // ---------- SMS matching ----------

    // unpaid occurrence whose window (3 days before to 15 days after) contains the SMS date
    private fun matchOccurrence(o: JSONObject, d: Long): Long {
        if (repeatOf(o) == 0) {
            val t = anchorOf(o)
            return if (!isPaid(o, t) && d >= t - 3 * DAY && d <= t + 15 * DAY) t else -1L
        }
        var n = 0
        while (n < 5000) {
            val t = occurrence(o, n)
            if (t - 3 * DAY > d) break
            if (untilOf(o) > 0 && t > untilOf(o)) break
            if (d <= t + 15 * DAY && !isPaid(o, t)) return t
            n++
        }
        return -1L
    }

    // Returns descriptions of credits that this SMS marked as paid (0 or 1 item).
    fun applySms(ctx: Context, sender: String, body: String, smsDate: Long): List<String> {
        if (!sender.any { it.isLetter() }) return emptyList()   // bank alerts come from names like AX-HDFCBK
        val lower = body.lowercase()
        val isCredit = lower.contains("credited") || lower.contains("deposited") ||
            lower.contains("received") || crRegex.containsMatchIn(body)
        if (!isCredit) return emptyList()
        if (lower.contains("debited") && !lower.contains("credited")) return emptyList()

        val amounts = amountRegex.findAll(body)
            .mapNotNull { it.groupValues[1].replace(",", "").toDoubleOrNull() }
            .toList()
        if (amounts.isEmpty()) return emptyList()

        val arr = load(ctx)
        var best: JSONObject? = null
        var bestT = -1L
        var bestGap = Long.MAX_VALUE
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val amt = o.optString("amount").replace(",", "").toDoubleOrNull() ?: continue
            if (amounts.none { Math.abs(it - amt) < 0.01 }) continue
            val t = matchOccurrence(o, smsDate)
            if (t < 0) continue
            val gap = Math.abs(smsDate - t)
            if (gap < bestGap) {
                best = o
                bestT = t
                bestGap = gap
            }
        }
        val hit = best ?: return emptyList()
        markPaid(hit, bestT)
        val df = SimpleDateFormat("dd MMM", Locale.US)
        hit.put("lastMatch", "SMS from " + sender + " on " + df.format(smsDate))
        save(ctx, arr)
        schedule(ctx, hit, false)
        return listOf("₹" + hit.optString("amount") + " from " + hit.optString("person"))
    }

    // ---------- backup ----------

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
