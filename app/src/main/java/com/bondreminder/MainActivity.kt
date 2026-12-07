package com.bondreminder

import android.Manifest
import android.app.DatePickerDialog
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import org.json.JSONObject
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

class MainActivity : AppCompatActivity() {

    private val navyDark = Color.parseColor("#0F3D62")
    private val blue = Color.parseColor("#1B6CA8")
    private val navy = Color.parseColor("#1F4E79")
    private val green = Color.parseColor("#2E7D32")
    private val red = Color.parseColor("#C62828")
    private val grey = Color.parseColor("#6B7280")
    private val dark = Color.parseColor("#111827")
    private val gold = Color.parseColor("#F5B301")
    private val pageBg = Color.parseColor("#F3F5F9")
    private val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
    private val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT

    private val avatarColors = intArrayOf(
        Color.parseColor("#1B6CA8"), Color.parseColor("#2E7D32"),
        Color.parseColor("#8E24AA"), Color.parseColor("#EF6C00"),
        Color.parseColor("#00897B"), Color.parseColor("#C2185B")
    )
    private val repeatLabels = arrayOf(
        "Does not repeat", "Every month", "Every quarter (3 months)",
        "Every 6 months", "Every year"
    )
    private val repeatShort = arrayOf("One time", "Monthly", "Quarterly", "Half-yearly", "Yearly")
    private val repeatMonths = intArrayOf(0, 1, 3, 6, 12)

    private var pickedMillis = 0L
    private lateinit var form: LinearLayout
    private lateinit var btnAdd: Button
    private lateinit var etPerson: EditText
    private lateinit var etNote: EditText
    private lateinit var etAmount: EditText
    private lateinit var btnDate: Button
    private lateinit var spRepeat: Spinner
    private lateinit var listBox: LinearLayout
    private lateinit var tvMonth: TextView
    private lateinit var tvNext30: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 33) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        }
        Store.rescheduleAll(this)
        buildUi()
        form.visibility = if (Store.load(this).length() == 0) View.VISIBLE else View.GONE
        updateAddButton()
        showList()
    }

    // ---------- small helpers ----------

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun rounded(fill: Int, radius: Int, stroke: Int? = null): GradientDrawable {
        val g = GradientDrawable()
        g.setColor(fill)
        g.cornerRadius = dp(radius).toFloat()
        if (stroke != null) g.setStroke(dp(1), stroke)
        return g
    }

    private fun circle(color: Int): GradientDrawable {
        val g = GradientDrawable()
        g.shape = GradientDrawable.OVAL
        g.setColor(color)
        return g
    }

    private fun LinearLayout.addGap(view: View, top: Int) {
        val p = LinearLayout.LayoutParams(MATCH, WRAP)
        p.topMargin = dp(top)
        addView(view, p)
    }

    private fun label(text: String, size: Float, color: Int, bold: Boolean): TextView {
        val t = TextView(this)
        t.text = text
        t.textSize = size
        t.setTextColor(color)
        if (bold) t.setTypeface(null, Typeface.BOLD)
        return t
    }

    private fun chip(text: String, fg: Int, bg: Int): TextView {
        val t = label(text, 12f, fg, true)
        t.background = rounded(bg, 20)
        t.setPadding(dp(10), dp(4), dp(10), dp(4))
        return t
    }

    private fun styledEdit(hintText: String, type: Int): EditText {
        val e = EditText(this)
        e.hint = hintText
        e.inputType = type
        e.textSize = 16f
        e.setTextColor(dark)
        e.setHintTextColor(grey)
        e.background = rounded(Color.parseColor("#F9FAFB"), 12, Color.parseColor("#D1D5DB"))
        e.setPadding(dp(14), dp(12), dp(14), dp(12))
        return e
    }

    private fun styledButton(text: String, primary: Boolean): Button {
        val b = Button(this)
        b.text = text
        b.isAllCaps = false
        b.textSize = 16f
        if (primary) {
            val g = GradientDrawable(
                GradientDrawable.Orientation.LEFT_RIGHT, intArrayOf(navyDark, blue)
            )
            g.cornerRadius = dp(14).toFloat()
            b.background = g
            b.setTextColor(Color.WHITE)
        } else {
            b.background = rounded(Color.WHITE, 14, navy)
            b.setTextColor(navy)
        }
        return b
    }

    private fun money(v: Double): String {
        val nf = NumberFormat.getNumberInstance(Locale.forLanguageTag("en-IN"))
        nf.maximumFractionDigits = 2
        return "₹" + nf.format(v)
    }

    private fun moneyText(raw: String): String {
        val v = raw.replace(",", "").toDoubleOrNull()
        return if (v == null) "₹$raw" else money(v)
    }

    private fun statTile(title: String): Pair<LinearLayout, TextView> {
        val tile = LinearLayout(this)
        tile.orientation = LinearLayout.VERTICAL
        tile.background = rounded(Color.argb(45, 255, 255, 255), 16)
        tile.setPadding(dp(14), dp(10), dp(14), dp(10))
        tile.addView(label(title, 12f, Color.parseColor("#CCE0F5"), false))
        val value = label("₹0", 20f, Color.WHITE, true)
        tile.addView(value)
        return Pair(tile, value)
    }

    private fun updateAddButton() {
        btnAdd.text = if (form.visibility == View.VISIBLE) "Close form" else "+  Add new credit"
    }

    // ---------- screen ----------

    private fun buildUi() {
        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.setBackgroundColor(pageBg)

        // gradient header with summary
        val header = LinearLayout(this)
        header.orientation = LinearLayout.VERTICAL
        val hg = GradientDrawable(
            GradientDrawable.Orientation.TL_BR, intArrayOf(navyDark, blue)
        )
        val r = dp(28).toFloat()
        hg.cornerRadii = floatArrayOf(0f, 0f, 0f, 0f, r, r, r, r)
        header.background = hg
        header.setPadding(dp(20), dp(18), dp(20), dp(20))
        header.addView(label("Interest Diary", 26f, Color.WHITE, true))
        header.addView(label("Never miss an interest credit", 13f, Color.parseColor("#CCE0F5"), false))

        val stats = LinearLayout(this)
        stats.orientation = LinearLayout.HORIZONTAL
        val (t1, v1) = statTile("This month")
        val (t2, v2) = statTile("Next 30 days")
        tvMonth = v1
        tvNext30 = v2
        val lp1 = LinearLayout.LayoutParams(0, WRAP, 1f)
        lp1.marginEnd = dp(6)
        val lp2 = LinearLayout.LayoutParams(0, WRAP, 1f)
        lp2.marginStart = dp(6)
        stats.addView(t1, lp1)
        stats.addView(t2, lp2)
        header.addGap(stats, 16)
        root.addView(header, LinearLayout.LayoutParams(MATCH, WRAP))

        val scroll = ScrollView(this)
        val content = LinearLayout(this)
        content.orientation = LinearLayout.VERTICAL
        content.setPadding(dp(16), dp(16), dp(16), dp(28))
        scroll.addView(content, ViewGroup.LayoutParams(MATCH, WRAP))
        root.addView(scroll, LinearLayout.LayoutParams(MATCH, 0, 1f))

        btnAdd = styledButton("+  Add new credit", true)
        content.addView(btnAdd, LinearLayout.LayoutParams(MATCH, WRAP))

        // form card
        form = LinearLayout(this)
        form.orientation = LinearLayout.VERTICAL
        form.background = rounded(Color.WHITE, 18)
        form.elevation = dp(3).toFloat()
        form.setPadding(dp(16), dp(16), dp(16), dp(16))
        content.addGap(form, 12)

        form.addView(label("New interest credit", 18f, navy, true))
        etPerson = styledEdit("Credit person / bond name",
            InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS)
        form.addGap(etPerson, 12)
        etNote = styledEdit("Note (optional, e.g. bond number)", InputType.TYPE_CLASS_TEXT)
        form.addGap(etNote, 10)
        etAmount = styledEdit("Amount (₹)",
            InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL)
        form.addGap(etAmount, 10)
        btnDate = styledButton("Pick credit date", false)
        form.addGap(btnDate, 10)
        form.addGap(label("Repeat", 13f, grey, false), 12)
        spRepeat = Spinner(this)
        spRepeat.adapter = ArrayAdapter(
            this, android.R.layout.simple_spinner_dropdown_item, repeatLabels
        )
        form.addGap(spRepeat, 2)
        val btnSave = styledButton("Save and set reminder", true)
        form.addGap(btnSave, 14)

        content.addGap(label("Upcoming credits", 18f, navy, true), 24)
        listBox = LinearLayout(this)
        listBox.orientation = LinearLayout.VERTICAL
        content.addGap(listBox, 8)

        setContentView(root)

        btnAdd.setOnClickListener {
            form.visibility = if (form.visibility == View.VISIBLE) View.GONE else View.VISIBLE
            updateAddButton()
        }

        btnDate.setOnClickListener {
            val now = Calendar.getInstance()
            DatePickerDialog(this, { _, y, m, d ->
                val cal = Calendar.getInstance()
                cal.set(y, m, d, 9, 0, 0)
                cal.set(Calendar.MILLISECOND, 0)
                pickedMillis = cal.timeInMillis
                btnDate.text = String.format(Locale.US, "Date: %02d-%02d-%d", d, m + 1, y)
            }, now.get(Calendar.YEAR), now.get(Calendar.MONTH), now.get(Calendar.DAY_OF_MONTH)).show()
        }

        btnSave.setOnClickListener {
            val person = etPerson.text.toString().trim()
            val note = etNote.text.toString().trim()
            val amount = etAmount.text.toString().trim()
            if (person.isEmpty() || amount.isEmpty() || pickedMillis == 0L) {
                Toast.makeText(this, "Fill person, amount and date", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            val id = (System.currentTimeMillis() % Int.MAX_VALUE).toInt()
            val item = JSONObject()
                .put("id", id)
                .put("person", person)
                .put("note", note)
                .put("amount", amount)
                .put("anchor", pickedMillis)
                .put("repeat", repeatMonths[spRepeat.selectedItemPosition])
            val arr = Store.load(this)
            arr.put(item)
            Store.save(this, arr)
            Store.schedule(this, item, true)

            etPerson.text.clear()
            etNote.text.clear()
            etAmount.text.clear()
            btnDate.text = "Pick credit date"
            spRepeat.setSelection(0)
            pickedMillis = 0L
            form.visibility = View.GONE
            updateAddButton()
            Toast.makeText(this, "Reminder set", Toast.LENGTH_SHORT).show()
            showList()
        }
    }

    // ---------- list ----------

    private fun showList() {
        listBox.removeAllViews()
        val arr = Store.load(this)
        val items = (0 until arr.length()).map { arr.getJSONObject(it) }

        val cal = Calendar.getInstance()
        cal.set(Calendar.HOUR_OF_DAY, 0)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        val startToday = cal.timeInMillis
        val in30 = startToday + 30L * 86400000L - 1
        val endMonth = Calendar.getInstance()
        endMonth.timeInMillis = startToday
        endMonth.set(Calendar.DAY_OF_MONTH, endMonth.getActualMaximum(Calendar.DAY_OF_MONTH))
        endMonth.set(Calendar.HOUR_OF_DAY, 23)
        endMonth.set(Calendar.MINUTE, 59)
        endMonth.set(Calendar.SECOND, 59)

        tvMonth.text = money(items.sumOf { Store.sumIn(it, startToday, endMonth.timeInMillis) })
        tvNext30.text = money(items.sumOf { Store.sumIn(it, startToday, in30) })

        if (items.isEmpty()) {
            listBox.addView(label("No reminders yet. Tap the button above to add your first bond.", 15f, grey, false))
            return
        }

        val rows = items.map { Pair(it, Store.nextDue(it, startToday - 1)) }
        val upcoming = rows.filter { it.second > 0 }.sortedBy { it.second }
        val done = rows.filter { it.second <= 0 }.sortedByDescending { Store.anchorOf(it.first) }

        for (row in upcoming) addCard(row.first, row.second, startToday)
        if (done.isNotEmpty()) {
            listBox.addGap(label("Completed", 15f, grey, true), 16)
            for (row in done) addCard(row.first, -1L, startToday)
        }
    }

    private fun addCard(o: JSONObject, next: Long, startToday: Long) {
        val fmt = SimpleDateFormat("EEE, dd MMM yyyy", Locale.US)
        val dateMillis = if (next > 0) next else Store.anchorOf(o)
        val person = o.optString("person")
        val note = o.optString("note")
        val rep = repeatMonths.indexOf(o.optInt("repeat", 0)).let { if (it < 0) 0 else it }

        val card = LinearLayout(this)
        card.orientation = LinearLayout.VERTICAL
        card.background = rounded(Color.WHITE, 18)
        card.elevation = dp(2).toFloat()
        card.setPadding(dp(14), dp(14), dp(14), dp(10))

        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.CENTER_VERTICAL

        val av = TextView(this)
        av.text = person.take(1).uppercase(Locale.getDefault())
        av.gravity = Gravity.CENTER
        av.textSize = 18f
        av.setTypeface(null, Typeface.BOLD)
        av.setTextColor(Color.WHITE)
        val ci = avatarColors[(person.hashCode() and 0x7fffffff) % avatarColors.size]
        av.background = circle(ci)
        val avLp = LinearLayout.LayoutParams(dp(44), dp(44))
        avLp.marginEnd = dp(12)
        row.addView(av, avLp)

        val mid = LinearLayout(this)
        mid.orientation = LinearLayout.VERTICAL
        mid.addView(label(person, 16f, dark, true))
        if (note.isNotEmpty()) mid.addView(label(note, 13f, grey, false))
        mid.addView(label(fmt.format(dateMillis), 13f, grey, false))
        row.addView(mid, LinearLayout.LayoutParams(0, WRAP, 1f))

        row.addView(label(moneyText(o.optString("amount")), 17f, green, true))
        card.addView(row, LinearLayout.LayoutParams(MATCH, WRAP))

        val chips = LinearLayout(this)
        chips.orientation = LinearLayout.HORIZONTAL
        chips.gravity = Gravity.CENTER_VERTICAL

        val statusChip = if (next > 0) {
            val days = ((next - startToday) / 86400000L).toInt()
            when {
                days == 0 -> chip("Due today", red, Color.parseColor("#FDE8E8"))
                days == 1 -> chip("Tomorrow", Color.parseColor("#92400E"), Color.parseColor("#FFF4D6"))
                days <= 7 -> chip("In $days days", Color.parseColor("#92400E"), Color.parseColor("#FFF4D6"))
                else -> chip("In $days days", navy, Color.parseColor("#E6F0FA"))
            }
        } else chip("Completed", grey, Color.parseColor("#ECEEF1"))
        chips.addView(statusChip)

        if (rep > 0) {
            val rc = chip("↻ " + repeatShort[rep], Color.parseColor("#6D28D9"), Color.parseColor("#EFE9FD"))
            val rcLp = LinearLayout.LayoutParams(WRAP, WRAP)
            rcLp.marginStart = dp(8)
            chips.addView(rc, rcLp)
        }

        chips.addView(View(this), LinearLayout.LayoutParams(0, 1, 1f))

        val del = label("Delete", 14f, red, true)
        del.setPadding(dp(8), dp(6), dp(4), dp(6))
        del.setOnClickListener {
            AlertDialog.Builder(this)
                .setTitle("Delete reminder?")
                .setMessage(person + "  " + moneyText(o.optString("amount")))
                .setPositiveButton("Delete") { _, _ ->
                    Store.delete(this, o.getInt("id"))
                    showList()
                }
                .setNegativeButton("Cancel", null)
                .show()
        }
        chips.addView(del)
        card.addGap(chips, 12)

        listBox.addGap(card, 10)
    }
}
