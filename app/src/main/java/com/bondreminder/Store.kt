package com.bondreminder

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.Manifest
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

object Store {
    private const val PREF = "bonds"
    private const val KEY = "items"
    private const val DAY = 86400000L
    const val ALARM_HOUR = 20          // reminders fire at 8 PM

    class Match(val id: Int, val due: Long, val text: String)

    val BROKER_PRESETS = arrayOf("IndiaBonds", "Wintwealth", "GoldenPi", "Federal Bank FD")

    // "FederalBankFD", "Federal Bank FD" and "federal bank fd" are the same broker
    fun norm(s: String): String = s.lowercase().filter { it.isLetterOrDigit() }

    fun tdsDone(o: JSONObject): Boolean = o.optString("tds", "") == "Y"
    fun tdsRemindOf(o: JSONObject): Long = o.optLong("tdsRemind", 0L)
    fun tdsToOf(o: JSONObject): String = o.optString("tdsTo", "").trim()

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

    fun getFilter(ctx: Context): String =
        ctx.getSharedPreferences("profile", Context.MODE_PRIVATE).getString("filter", "ALL") ?: "ALL"

    fun setFilter(ctx: Context, v: String) {
        ctx.getSharedPreferences("profile", Context.MODE_PRIVATE)
            .edit().putString("filter", v).apply()
    }

    // ---------- day helpers ----------

    fun startOfDay(t: Long): Long {
        val c = Calendar.getInstance()
        c.timeInMillis = t
        c.set(Calendar.HOUR_OF_DAY, 0)
        c.set(Calendar.MINUTE, 0)
        c.set(Calendar.SECOND, 0)
        c.set(Calendar.MILLISECOND, 0)
        return c.timeInMillis
    }

    fun endOfDay(t: Long): Long {
        val c = Calendar.getInstance()
        c.timeInMillis = t
        c.set(Calendar.HOUR_OF_DAY, 23)
        c.set(Calendar.MINUTE, 59)
        c.set(Calendar.SECOND, 59)
        c.set(Calendar.MILLISECOND, 999)
        return c.timeInMillis
    }

    // 8 PM on the day of t
    fun alarmTimeFor(t: Long): Long {
        val c = Calendar.getInstance()
        c.timeInMillis = t
        c.set(Calendar.HOUR_OF_DAY, ALARM_HOUR)
        c.set(Calendar.MINUTE, 0)
        c.set(Calendar.SECOND, 0)
        c.set(Calendar.MILLISECOND, 0)
        return c.timeInMillis
    }

    // a credit can only be marked received on or after its date
    fun canMarkPaid(due: Long, now: Long): Boolean = due <= endOfDay(now)

    // ---------- occurrences ----------

    fun brokerOf(o: JSONObject): String = o.optString("broker", "").trim()

    fun principalOf(o: JSONObject): String = o.optString("principal", "")

    // ---- principal return schedule: "prin" = [{date, amt, got}], got = 0 until received ----

    fun prinList(o: JSONObject): JSONArray = o.optJSONArray("prin") ?: JSONArray()

    private fun numOf(raw: String): Double = raw.replace(",", "").toDoubleOrNull() ?: 0.0

    fun principalNum(o: JSONObject): Double = numOf(principalOf(o))

    fun prinScheduled(o: JSONObject): Double {
        val l = prinList(o)
        var sum = 0.0
        for (i in 0 until l.length()) sum += numOf(l.getJSONObject(i).optString("amt"))
        return sum
    }

    // total principal received so far
    fun prinAmtOf(o: JSONObject): Double {
        val l = prinList(o)
        var sum = 0.0
        for (i in 0 until l.length()) {
            val e = l.getJSONObject(i)
            if (e.optLong("got", 0L) > 0L) sum += numOf(e.optString("amt"))
        }
        return sum
    }

    // date the last instalment came in, once ALL instalments are received; else 0
    fun prinDateOf(o: JSONObject): Long {
        val l = prinList(o)
        if (l.length() == 0) return 0L
        var last = 0L
        for (i in 0 until l.length()) {
            val g = l.getJSONObject(i).optLong("got", 0L)
            if (g <= 0L) return 0L
            if (g > last) last = g
        }
        return last
    }

    // date of the earliest instalment not yet received; -1 if none
    fun nextPrinDate(o: JSONObject): Long {
        val l = prinList(o)
        var best = -1L
        for (i in 0 until l.length()) {
            val e = l.getJSONObject(i)
            if (e.optLong("got", 0L) > 0L) continue
            val d = e.optLong("date", 0L)
            if (best < 0L || d < best) best = d
        }
        return best
    }

    // indexes of unreceived instalments dated on/before "upTo"
    fun duePrin(o: JSONObject, upTo: Long): List<Int> {
        val l = prinList(o)
        val out = ArrayList<Int>()
        for (i in 0 until l.length()) {
            val e = l.getJSONObject(i)
            if (e.optLong("got", 0L) <= 0L && e.optLong("date", 0L) <= upTo) out.add(i)
        }
        return out
    }

    fun addPrin(o: JSONObject, date: Long, amt: String) {
        val l = prinList(o)
        val items = ArrayList<JSONObject>()
        for (i in 0 until l.length()) items.add(l.getJSONObject(i))
        items.add(JSONObject().put("date", date).put("amt", amt).put("got", 0L))
        items.sortBy { it.optLong("date") }
        val fresh = JSONArray()
        for (e in items) fresh.put(e)
        o.put("prin", fresh)
    }

    fun removePrin(o: JSONObject, idx: Int) {
        val l = prinList(o)
        val fresh = JSONArray()
        for (i in 0 until l.length()) if (i != idx) fresh.put(l.getJSONObject(i))
        o.put("prin", fresh)
    }

    // older builds stored one principal return as prinDate/prinAmt; convert it
    fun migrate(ctx: Context) {
        val arr = load(ctx)
        var changed = false
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val pd = o.optLong("prinDate", 0L)
            if (pd > 0L && !o.has("prin")) {
                val l = JSONArray()
                l.put(JSONObject().put("date", pd).put("amt", o.optString("prinAmt")).put("got", pd))
                o.put("prin", l)
                o.remove("prinDate")
                o.remove("prinAmt")
                changed = true
            }
        }
        // one spelling per broker (presets win), so charts and filters add up
        val canon = HashMap<String, String>()
        for (b in BROKER_PRESETS) canon[norm(b)] = b
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val b = brokerOf(o)
            if (b.isEmpty()) continue
            val c = canon.getOrPut(norm(b)) { b }
            if (c != o.optString("broker")) {
                o.put("broker", c)
                changed = true
            }
        }
        if (changed) save(ctx, arr)
    }

    // last day on which interest can still fall due (bond end or principal returned); 0 = no end
    fun endOf(o: JSONObject): Long {
        val u = untilOf(o)
        val pd = prinDateOf(o)
        if (pd <= 0L) return u
        val e = endOfDay(pd)
        return if (u > 0L) Math.min(u, e) else e
    }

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
        // remember the amount received at that time, so editing the amount later
        // does not change history
        val m = o.optJSONObject("paidAmt") ?: JSONObject()
        m.put(t.toString(), o.optString("amount"))
        o.put("paidAmt", m)
    }

    // interest changes month to month, so the amount actually received can be given
    fun markPaidAmt(o: JSONObject, t: Long, amount: String) {
        markPaid(o, t)
        if (amount.isNotEmpty()) {
            val m = o.optJSONObject("paidAmt") ?: JSONObject()
            m.put(t.toString(), amount)
            o.put("paidAmt", m)
        }
    }

    // closed = no more interest to come and no principal still to come
    fun isClosed(o: JSONObject, now: Long): Boolean =
        currentDue(o, startOfDay(now) - 30 * DAY) <= 0L && nextPrinDate(o) < 0L

    fun unmarkPaid(o: JSONObject, t: Long) {
        val p = o.optJSONArray("paid") ?: return
        val fresh = JSONArray()
        for (i in 0 until p.length()) if (p.optLong(i) != t) fresh.put(p.optLong(i))
        o.put("paid", fresh)
        o.optJSONObject("paidAmt")?.remove(t.toString())
    }

    // most recent received occurrence; -1 if none
    fun lastPaid(o: JSONObject): Long {
        val p = o.optJSONArray("paid") ?: return -1L
        var best = -1L
        for (i in 0 until p.length()) if (p.optLong(i) > best) best = p.optLong(i)
        return best
    }

    fun paidAmount(o: JSONObject, t: Long): Double {
        val saved = o.optJSONObject("paidAmt")?.optString(t.toString(), "") ?: ""
        return saved.replace(",", "").toDoubleOrNull()
            ?: o.optString("amount").replace(",", "").toDoubleOrNull() ?: 0.0
    }

    fun receivedTotal(o: JSONObject): Double {
        val p = o.optJSONArray("paid") ?: return 0.0
        var sum = 0.0
        for (i in 0 until p.length()) sum += paidAmount(o, p.optLong(i))
        return sum
    }

    // every occurrence (paid or not) between from and to, honouring bond end / principal return
    fun occurrencesBetween(o: JSONObject, from: Long, to: Long): List<Long> {
        val out = ArrayList<Long>()
        val end = endOf(o)
        if (repeatOf(o) == 0) {
            val t = anchorOf(o)
            if ((end <= 0L || t <= end) && t >= from && t <= to) out.add(t)
            return out
        }
        var n = 0
        while (n < 5000) {
            val t = occurrence(o, n)
            if (t > to) break
            if (end > 0L && t > end) break
            if (t >= from) out.add(t)
            n++
        }
        return out
    }

    // the occurrence that falls on the same day as "day"; -1 if none
    fun dueOnDay(o: JSONObject, day: Long): Long {
        val list = occurrencesBetween(o, startOfDay(day), endOfDay(day))
        return if (list.isEmpty()) -1L else list[0]
    }

    // 8 PM today if still ahead, otherwise 8 PM tomorrow
    fun next8pm(now: Long): Long {
        val today = alarmTimeFor(now)
        if (today > now) return today
        val c = Calendar.getInstance()
        c.timeInMillis = today
        c.add(Calendar.DAY_OF_MONTH, 1)
        return c.timeInMillis
    }

    // Next alarm time for this credit. Anything due today or overdue keeps reminding
    // every evening at 8 PM until it is marked received. Overdue interest older than
    // 30 days is not nagged (it is no longer shown in the list either).
    fun nextAlarmTime(o: JSONObject, now: Long): Long {
        val from = startOfDay(now) - 30 * DAY
        val todayEnd = endOfDay(now)
        var best = -1L
        fun consider(t: Long) {
            if (t <= 0L) return
            val a = if (t <= todayEnd) next8pm(now) else alarmTimeFor(t)
            if (best < 0L || a < best) best = a
        }
        consider(currentDue(o, from))
        consider(nextPrinDate(o))
        if (!tdsDone(o)) consider(tdsRemindOf(o))
        return best
    }

    fun nextDue(o: JSONObject, after: Long): Long {
        val rep = repeatOf(o)
        if (rep == 0) {
            val t = anchorOf(o)
            if (endOf(o) > 0 && t > endOf(o)) return -1L
            return if (t > after && !isPaid(o, t)) t else -1L
        }
        var n = 0
        while (n < 5000) {
            val t = occurrence(o, n)
            if (endOf(o) > 0 && t > endOf(o)) return -1L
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
            if (endOf(o) > 0 && t > endOf(o)) return -1L
            return if (isPaid(o, t)) -1L else t
        }
        var n = 0
        while (n < 5000) {
            val t = occurrence(o, n)
            if (endOf(o) > 0 && t > endOf(o)) return -1L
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

    // Sets one alarm per credit (8 PM on the due date, then every evening while unreceived).
    fun schedule(ctx: Context, o: JSONObject, fireNowIfToday: Boolean) {
        val now = System.currentTimeMillis()
        val id = o.getInt("id")
        var trigger = nextAlarmTime(o, now)
        if (fireNowIfToday) {
            // credit added today after 8 PM: remind straight away
            val anchor = anchorOf(o)
            val end = endOf(o)
            if (sameDay(anchor, now) && alarmTimeFor(anchor) <= now && !isPaid(o, anchor) &&
                (end <= 0L || anchor <= end)
            ) trigger = now + 2000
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
        migrate(ctx)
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
            if (endOf(o) > 0 && t > endOf(o)) return -1L
            return if (!isPaid(o, t) && d >= t - 3 * DAY && d <= t + 15 * DAY) t else -1L
        }
        var n = 0
        while (n < 5000) {
            val t = occurrence(o, n)
            if (t - 3 * DAY > d) break
            if (endOf(o) > 0 && t > endOf(o)) break
            if (d <= t + 15 * DAY && !isPaid(o, t)) return t
            n++
        }
        return -1L
    }

    // Marks the credit (interest or principal instalment) that matches this SMS
    // by exact amount and date window. Returns what it marked (0 or 1 item).
    fun applySms(ctx: Context, sender: String, body: String, smsDate: Long): List<Match> {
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
        var bestIdx = -1          // -1 = interest, otherwise instalment index
        var bestGap = Long.MAX_VALUE
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val amt = numOf(o.optString("amount"))
            if (amt > 0 && amounts.any { Math.abs(it - amt) < 0.01 }) {
                val t = matchOccurrence(o, smsDate)
                if (t >= 0) {
                    val gap = Math.abs(smsDate - t)
                    if (gap < bestGap) {
                        best = o; bestT = t; bestIdx = -1; bestGap = gap
                    }
                }
            }
            val l = prinList(o)
            for (k in 0 until l.length()) {
                val e = l.getJSONObject(k)
                if (e.optLong("got", 0L) > 0L) continue
                val pa = numOf(e.optString("amt"))
                if (pa <= 0 || amounts.none { Math.abs(it - pa) < 0.01 }) continue
                val t = e.optLong("date", 0L)
                if (smsDate < t - 3 * DAY || smsDate > t + 15 * DAY) continue
                val gap = Math.abs(smsDate - t)
                if (gap < bestGap) {
                    best = o; bestT = t; bestIdx = k; bestGap = gap
                }
            }
        }
        val hit = best ?: return emptyList()
        val df = SimpleDateFormat("dd MMM", Locale.US)
        val how = "SMS from " + sender + " on " + df.format(smsDate)
        val text: String
        if (bestIdx < 0) {
            markPaid(hit, bestT)
            hit.put("lastMatch", how)
            text = "Interest ₹" + hit.optString("amount") + " from " + hit.optString("person")
        } else {
            val e = prinList(hit).getJSONObject(bestIdx)
            e.put("got", smsDate)
            hit.put("lastMatch", how)
            text = "Principal ₹" + e.optString("amt") + " from " + hit.optString("person")
        }
        save(ctx, arr)
        schedule(ctx, hit, false)
        return listOf(Match(hit.getInt("id"), bestT, text))
    }

    fun hasSmsPermission(ctx: Context): Boolean =
        ctx.checkSelfPermission(Manifest.permission.READ_SMS) == PackageManager.PERMISSION_GRANTED

    // Reads the last "days" days of bank SMS and marks matching credits as received.
    // Throws if the inbox cannot be read.
    fun scanInbox(ctx: Context, days: Int = 45): List<Match> {
        val out = ArrayList<Match>()
        val since = System.currentTimeMillis() - days * DAY
        val cursor = ctx.contentResolver.query(
            Uri.parse("content://sms/inbox"),
            arrayOf("address", "body", "date"),
            "date > ?", arrayOf(since.toString()), "date ASC"
        )
        cursor?.use { c ->
            while (c.moveToNext()) {
                val addr = c.getString(0) ?: ""
                val body = c.getString(1) ?: ""
                val date = c.getLong(2)
                out.addAll(applySms(ctx, addr, body, date))
            }
        }
        return out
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
