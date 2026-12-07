package com.bondreminder

import android.Manifest
import android.app.DatePickerDialog
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.HorizontalScrollView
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
import java.util.TreeMap

class MainActivity : AppCompatActivity() {

    private val navyDark = Color.parseColor("#0F3D62")
    private val blue = Color.parseColor("#1B6CA8")
    private val navy = Color.parseColor("#1F4E79")
    private val green = Color.parseColor("#2E7D32")
    private val red = Color.parseColor("#C62828")
    private val grey = Color.parseColor("#6B7280")
    private val dark = Color.parseColor("#111827")
    private val pageBg = Color.parseColor("#F3F5F9")
    private val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
    private val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT
    private val DAY = 86400000L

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

    private val brokerPresets = arrayOf("IndiaBonds", "Wintwealth")
    private val brokerLabels = arrayOf("Select broker", "IndiaBonds", "Wintwealth", "Other (type name)")
    private var brokerFilter = "ALL"      // ALL, NONE (not set) or a broker name
    private var monthlyView = false
    private val expandedMonths = HashSet<Int>()
    private var monthsInitDone = false

    private var pickedMillis = 0L
    private var pickedUntil = 0L
    private var editing: JSONObject? = null

    private lateinit var scroll: ScrollView
    private lateinit var form: LinearLayout
    private lateinit var formTitle: TextView
    private lateinit var btnAdd: Button
    private lateinit var btnSave: Button
    private lateinit var etPerson: EditText
    private lateinit var etNote: EditText
    private lateinit var etAmount: EditText
    private lateinit var btnDate: Button
    private lateinit var spRepeat: Spinner
    private lateinit var btnUntil: Button
    private lateinit var untilRow: LinearLayout
    private lateinit var listBox: LinearLayout
    private lateinit var tvMonth: TextView
    private lateinit var tvNext30: TextView
    private lateinit var tvGreeting: TextView
    private lateinit var tvReceived: TextView
    private lateinit var tvPrincipal: TextView
    private lateinit var spBroker: Spinner
    private lateinit var etBroker: EditText
    private lateinit var etPrincipal: EditText
    private lateinit var filterBox: LinearLayout
    private lateinit var tabCredits: TextView
    private lateinit var tabMonthly: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 33) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        }
        Store.rescheduleAll(this)
        brokerFilter = Store.getFilter(this)
        buildUi()
        form.visibility = if (Store.load(this).length() == 0) View.VISIBLE else View.GONE
        updateAddButton()
        updateGreeting()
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

    private fun styledButton(text: String, primary: Boolean, size: Float = 16f): Button {
        val b = Button(this)
        b.text = text
        b.isAllCaps = false
        b.textSize = size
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
        tile.setPadding(dp(12), dp(8), dp(12), dp(8))
        tile.addView(label(title, 12f, Color.parseColor("#CCE0F5"), false))
        val value = label("₹0", 18f, Color.WHITE, true)
        tile.addView(value)
        return Pair(tile, value)
    }

    private fun updateAddButton() {
        btnAdd.text = if (form.visibility == View.VISIBLE) "Close form" else "+  Add new credit"
    }

    private fun updateGreeting() {
        val n = Store.getName(this)
        tvGreeting.text = if (n.isEmpty()) "Tap here to add your name" else "Hello, $n"
    }

    private fun askName() {
        val et = styledEdit("Your name", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS)
        et.setText(Store.getName(this))
        AlertDialog.Builder(this)
            .setTitle("Your name")
            .setView(et)
            .setPositiveButton("Save") { _, _ ->
                Store.setName(this, et.text.toString().trim())
                updateGreeting()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun resetForm() {
        editing = null
        etPerson.text.clear()
        etNote.text.clear()
        etAmount.text.clear()
        btnDate.text = "Pick credit date"
        spRepeat.setSelection(0)
        spBroker.setSelection(0)
        etBroker.text.clear()
        etBroker.visibility = View.GONE
        etPrincipal.text.clear()
        pickedMillis = 0L
        pickedUntil = 0L
        btnUntil.text = "No end date"
        formTitle.text = "New interest credit"
        btnSave.text = "Save and set reminder"
    }

    // ---------- screen ----------

    private fun buildUi() {
        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.setBackgroundColor(pageBg)

        val header = LinearLayout(this)
        header.orientation = LinearLayout.VERTICAL
        val hg = GradientDrawable(GradientDrawable.Orientation.TL_BR, intArrayOf(navyDark, blue))
        val r = dp(28).toFloat()
        hg.cornerRadii = floatArrayOf(0f, 0f, 0f, 0f, r, r, r, r)
        header.background = hg
        header.setPadding(dp(20), dp(18), dp(20), dp(20))
        header.addView(label("Interest Diary", 26f, Color.WHITE, true))
        tvGreeting = label("", 14f, Color.parseColor("#CCE0F5"), false)
        tvGreeting.setPadding(0, dp(2), 0, dp(2))
        tvGreeting.setOnClickListener { askName() }
        header.addView(tvGreeting)

        val stats = LinearLayout(this)
        stats.orientation = LinearLayout.HORIZONTAL
        val (t1, v1) = statTile("Due this month")
        val (t2, v2) = statTile("Next 30 days")
        tvMonth = v1
        tvNext30 = v2
        val lp1 = LinearLayout.LayoutParams(0, WRAP, 1f)
        lp1.marginEnd = dp(6)
        val lp2 = LinearLayout.LayoutParams(0, WRAP, 1f)
        lp2.marginStart = dp(6)
        stats.addView(t1, lp1)
        stats.addView(t2, lp2)
        header.addGap(stats, 14)

        val stats2 = LinearLayout(this)
        stats2.orientation = LinearLayout.HORIZONTAL
        val (t3, v3) = statTile("Received so far")
        val (t4, v4) = statTile("Principal returned")
        tvReceived = v3
        tvPrincipal = v4
        val lp3 = LinearLayout.LayoutParams(0, WRAP, 1f)
        lp3.marginEnd = dp(6)
        val lp4 = LinearLayout.LayoutParams(0, WRAP, 1f)
        lp4.marginStart = dp(6)
        stats2.addView(t3, lp3)
        stats2.addView(t4, lp4)
        header.addGap(stats2, 10)
        root.addView(header, LinearLayout.LayoutParams(MATCH, WRAP))

        scroll = ScrollView(this)
        val content = LinearLayout(this)
        content.orientation = LinearLayout.VERTICAL
        content.setPadding(dp(16), dp(16), dp(16), dp(28))
        scroll.addView(content, ViewGroup.LayoutParams(MATCH, WRAP))
        root.addView(scroll, LinearLayout.LayoutParams(MATCH, 0, 1f))

        btnAdd = styledButton("+  Add new credit", true)
        content.addView(btnAdd, LinearLayout.LayoutParams(MATCH, WRAP))

        // tools row
        val tools = LinearLayout(this)
        tools.orientation = LinearLayout.HORIZONTAL
        val bSms = styledButton("Check SMS", false, 12f)
        val bPaste = styledButton("Paste SMS", false, 12f)
        val bBackup = styledButton("Backup", false, 12f)
        val bRestore = styledButton("Restore", false, 12f)
        for (b in listOf(bSms, bPaste, bBackup, bRestore)) {
            b.minWidth = 0
            b.minimumWidth = 0
            b.setPadding(dp(4), b.paddingTop, dp(4), b.paddingBottom)
            val lp = LinearLayout.LayoutParams(0, WRAP, 1f)
            lp.marginStart = dp(2)
            lp.marginEnd = dp(2)
            tools.addView(b, lp)
        }
        content.addGap(tools, 8)

        // form card
        form = LinearLayout(this)
        form.orientation = LinearLayout.VERTICAL
        form.background = rounded(Color.WHITE, 18)
        form.elevation = dp(3).toFloat()
        form.setPadding(dp(16), dp(16), dp(16), dp(16))
        content.addGap(form, 12)

        formTitle = label("New interest credit", 18f, navy, true)
        form.addView(formTitle)
        etPerson = styledEdit("Credit person / bond name",
            InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS)
        form.addGap(etPerson, 12)
        etNote = styledEdit("Note (optional, e.g. bond number)", InputType.TYPE_CLASS_TEXT)
        form.addGap(etNote, 10)
        form.addGap(label("Broker / platform", 13f, grey, false), 12)
        spBroker = Spinner(this)
        spBroker.adapter = ArrayAdapter(
            this, android.R.layout.simple_spinner_dropdown_item, brokerLabels
        )
        form.addGap(spBroker, 2)
        etBroker = styledEdit("Broker name", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS)
        form.addGap(etBroker, 6)
        etBroker.visibility = View.GONE
        spBroker.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(p: AdapterView<*>?, v: View?, pos: Int, id: Long) {
                etBroker.visibility = if (pos == 3) View.VISIBLE else View.GONE
            }

            override fun onNothingSelected(p: AdapterView<*>?) {}
        }
        etPrincipal = styledEdit("Principal invested (₹, optional)",
            InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL)
        form.addGap(etPrincipal, 10)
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

        untilRow = LinearLayout(this)
        untilRow.orientation = LinearLayout.VERTICAL
        untilRow.addView(label("Last credit date (bond end), optional", 13f, grey, false))
        val ur = LinearLayout(this)
        ur.orientation = LinearLayout.HORIZONTAL
        btnUntil = styledButton("No end date", false, 14f)
        val btnClear = styledButton("Clear", false, 14f)
        ur.addView(btnUntil, LinearLayout.LayoutParams(0, WRAP, 1f))
        val clearLp = LinearLayout.LayoutParams(WRAP, WRAP)
        clearLp.marginStart = dp(8)
        ur.addView(btnClear, clearLp)
        untilRow.addGap(ur, 4)
        form.addGap(untilRow, 12)
        untilRow.visibility = View.GONE

        spRepeat.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(p: AdapterView<*>?, v: View?, pos: Int, id: Long) {
                untilRow.visibility = if (pos == 0) View.GONE else View.VISIBLE
            }

            override fun onNothingSelected(p: AdapterView<*>?) {}
        }
        btnUntil.setOnClickListener {
            val base = Calendar.getInstance()
            if (pickedUntil != 0L) base.timeInMillis = pickedUntil
            else if (pickedMillis != 0L) base.timeInMillis = pickedMillis
            DatePickerDialog(this, { _, y, m, d ->
                val cal = Calendar.getInstance()
                cal.set(y, m, d, 23, 59, 59)
                cal.set(Calendar.MILLISECOND, 0)
                pickedUntil = cal.timeInMillis
                btnUntil.text = String.format(Locale.US, "Ends: %02d-%02d-%d", d, m + 1, y)
            }, base.get(Calendar.YEAR), base.get(Calendar.MONTH), base.get(Calendar.DAY_OF_MONTH)).show()
        }
        btnClear.setOnClickListener {
            pickedUntil = 0L
            btnUntil.text = "No end date"
        }

        btnSave = styledButton("Save and set reminder", true)
        form.addGap(btnSave, 14)

        content.addGap(label("Your credits", 18f, navy, true), 24)

        val hs = HorizontalScrollView(this)
        hs.isHorizontalScrollBarEnabled = false
        filterBox = LinearLayout(this)
        filterBox.orientation = LinearLayout.HORIZONTAL
        hs.addView(filterBox, ViewGroup.LayoutParams(WRAP, WRAP))
        content.addGap(hs, 8)

        val tabs = LinearLayout(this)
        tabs.orientation = LinearLayout.HORIZONTAL
        tabCredits = label("Credits", 14f, Color.WHITE, true)
        tabMonthly = label("Monthly", 14f, navy, true)
        for (t in listOf(tabCredits, tabMonthly)) {
            t.gravity = Gravity.CENTER
            t.setPadding(dp(8), dp(10), dp(8), dp(10))
        }
        tabs.addView(tabCredits, LinearLayout.LayoutParams(0, WRAP, 1f))
        tabs.addView(tabMonthly, LinearLayout.LayoutParams(0, WRAP, 1f))
        content.addGap(tabs, 10)
        tabCredits.setOnClickListener { monthlyView = false; showList() }
        tabMonthly.setOnClickListener { monthlyView = true; showList() }
        listBox = LinearLayout(this)
        listBox.orientation = LinearLayout.VERTICAL
        content.addGap(listBox, 8)

        setContentView(root)

        btnAdd.setOnClickListener {
            if (form.visibility == View.VISIBLE) {
                form.visibility = View.GONE
                resetForm()
            } else {
                form.visibility = View.VISIBLE
            }
            updateAddButton()
        }
        bSms.setOnClickListener { checkSms() }
        bPaste.setOnClickListener { pasteSmsDialog() }
        bBackup.setOnClickListener { shareBackup() }
        bRestore.setOnClickListener { restoreDialog() }

        btnDate.setOnClickListener {
            val base = Calendar.getInstance()
            if (pickedMillis != 0L) base.timeInMillis = pickedMillis
            DatePickerDialog(this, { _, y, m, d ->
                val cal = Calendar.getInstance()
                cal.set(y, m, d, 9, 0, 0)
                cal.set(Calendar.MILLISECOND, 0)
                pickedMillis = cal.timeInMillis
                btnDate.text = String.format(Locale.US, "Date: %02d-%02d-%d", d, m + 1, y)
            }, base.get(Calendar.YEAR), base.get(Calendar.MONTH), base.get(Calendar.DAY_OF_MONTH)).show()
        }

        btnSave.setOnClickListener { saveForm() }
    }

    // ---------- save / edit ----------

    private fun saveForm() {
        val person = etPerson.text.toString().trim()
        val note = etNote.text.toString().trim()
        val amount = etAmount.text.toString().trim()
        val principal = etPrincipal.text.toString().trim()
        if (person.isEmpty() || amount.isEmpty() || pickedMillis == 0L) {
            Toast.makeText(this, "Fill person, amount and date", Toast.LENGTH_SHORT).show()
            return
        }
        val sel = spBroker.selectedItemPosition
        val broker = when (sel) {
            0 -> ""
            1, 2 -> brokerPresets[sel - 1]
            else -> etBroker.text.toString().trim()
        }
        if (sel == 3 && broker.isEmpty()) {
            Toast.makeText(this, "Type the broker name", Toast.LENGTH_SHORT).show()
            return
        }
        val rep = repeatMonths[spRepeat.selectedItemPosition]
        val until = if (rep == 0) 0L else pickedUntil
        if (until > 0 && until < pickedMillis) {
            Toast.makeText(this, "End date must be after the first credit date", Toast.LENGTH_LONG).show()
            return
        }
        val arr = Store.load(this)
        val old = editing

        if (old != null) {
            val id = old.getInt("id")
            for (i in 0 until arr.length()) {
                val cur = arr.getJSONObject(i)
                if (cur.getInt("id") == id) {
                    // start from the saved item so nothing already entered
                    // (received history, principal returned, notes) is lost
                    val item = JSONObject(cur.toString())
                        .put("person", person)
                        .put("note", note)
                        .put("amount", amount)
                        .put("broker", broker)
                        .put("principal", principal)
                        .put("anchor", pickedMillis)
                        .put("repeat", rep)
                        .put("until", until)
                    arr.put(i, item)
                    Store.save(this, arr)
                    Store.schedule(this, item, false)
                    break
                }
            }
            Toast.makeText(this, "Updated", Toast.LENGTH_SHORT).show()
        } else {
            val id = (System.currentTimeMillis() % Int.MAX_VALUE).toInt()
            val item = JSONObject()
                .put("id", id)
                .put("person", person)
                .put("note", note)
                .put("amount", amount)
                .put("broker", broker)
                .put("principal", principal)
                .put("anchor", pickedMillis)
                .put("repeat", rep)
                .put("until", until)
            arr.put(item)
            Store.save(this, arr)
            Store.schedule(this, item, true)
            Toast.makeText(this, "Reminder set (8 PM on the credit date)", Toast.LENGTH_SHORT).show()
        }
        resetForm()
        form.visibility = View.GONE
        updateAddButton()
        showList()
    }

    private fun startEdit(o: JSONObject) {
        resetForm()
        editing = o
        etPerson.setText(o.optString("person"))
        etNote.setText(o.optString("note"))
        etAmount.setText(o.optString("amount"))
        etPrincipal.setText(Store.principalOf(o))
        val b = Store.brokerOf(o)
        val pi = brokerPresets.indexOf(b)
        when {
            b.isEmpty() -> spBroker.setSelection(0)
            pi >= 0 -> spBroker.setSelection(pi + 1)
            else -> {
                spBroker.setSelection(3)
                etBroker.setText(b)
                etBroker.visibility = View.VISIBLE
            }
        }
        pickedMillis = Store.anchorOf(o)
        val c = Calendar.getInstance()
        c.timeInMillis = pickedMillis
        btnDate.text = String.format(
            Locale.US, "Date: %02d-%02d-%d",
            c.get(Calendar.DAY_OF_MONTH), c.get(Calendar.MONTH) + 1, c.get(Calendar.YEAR)
        )
        val idx = repeatMonths.indexOf(Store.repeatOf(o))
        spRepeat.setSelection(if (idx < 0) 0 else idx)
        pickedUntil = Store.untilOf(o)
        if (pickedUntil > 0) {
            val u = Calendar.getInstance()
            u.timeInMillis = pickedUntil
            btnUntil.text = String.format(
                Locale.US, "Ends: %02d-%02d-%d",
                u.get(Calendar.DAY_OF_MONTH), u.get(Calendar.MONTH) + 1, u.get(Calendar.YEAR)
            )
        }
        formTitle.text = "Edit credit"
        btnSave.text = "Update reminder"
        form.visibility = View.VISIBLE
        updateAddButton()
        scroll.post { scroll.smoothScrollTo(0, 0) }
    }

    // ---------- paid / principal / delete ----------

    private fun confirmPaid(o: JSONObject, due: Long) {
        // a credit cannot be marked received before its date
        if (!Store.canMarkPaid(due, System.currentTimeMillis())) {
            Toast.makeText(this, "Not due yet - you can mark it on or after the credit date", Toast.LENGTH_LONG).show()
            return
        }
        val fmt = SimpleDateFormat("dd MMM yyyy", Locale.US)
        AlertDialog.Builder(this)
            .setTitle("Mark as received?")
            .setMessage(
                o.optString("person") + "  " + moneyText(o.optString("amount")) +
                    "\nDue " + fmt.format(due)
            )
            .setPositiveButton("Yes, received") { _, _ ->
                val df = SimpleDateFormat("dd MMM", Locale.US)
                Store.update(this, o.getInt("id")) { item ->
                    Store.markPaid(item, due)
                    item.put("lastMatch", "Marked manually on " + df.format(System.currentTimeMillis()))
                }
                showList()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun confirmUndoPaid(o: JSONObject, t: Long) {
        val fmt = SimpleDateFormat("dd MMM yyyy", Locale.US)
        AlertDialog.Builder(this)
            .setTitle("Undo received?")
            .setMessage(
                o.optString("person") + "  " + moneyText(o.optString("amount")) +
                    "\nDue " + fmt.format(t) + "\n\nThis will show it as not received again."
            )
            .setPositiveButton("Undo") { _, _ ->
                Store.update(this, o.getInt("id")) { item -> Store.unmarkPaid(item, t) }
                showList()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun principalDialog(o: JSONObject) {
        var pickedDate = Store.startOfDay(System.currentTimeMillis()) + 12L * 3600000L
        val fmt = SimpleDateFormat("dd-MM-yyyy", Locale.US)

        val box = LinearLayout(this)
        box.orientation = LinearLayout.VERTICAL
        box.setPadding(dp(20), dp(8), dp(20), dp(0))
        val etAmt = styledEdit("Principal returned (₹)",
            InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL)
        etAmt.setText(Store.principalOf(o))
        box.addGap(etAmt, 8)
        val bDate = styledButton("Date: " + fmt.format(pickedDate), false, 14f)
        box.addGap(bDate, 10)
        box.addGap(
            label("Interest reminders after this date will stop for this credit.", 12f, grey, false), 10
        )
        bDate.setOnClickListener {
            val c = Calendar.getInstance()
            c.timeInMillis = pickedDate
            val dlg = DatePickerDialog(this, { _, y, m, d ->
                val cal = Calendar.getInstance()
                cal.set(y, m, d, 12, 0, 0)
                cal.set(Calendar.MILLISECOND, 0)
                pickedDate = cal.timeInMillis
                bDate.text = "Date: " + fmt.format(pickedDate)
            }, c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH))
            dlg.datePicker.maxDate = System.currentTimeMillis()   // not a future date
            dlg.show()
        }
        AlertDialog.Builder(this)
            .setTitle("Principal returned - " + o.optString("person"))
            .setView(box)
            .setPositiveButton("Save") { _, _ ->
                val amt = etAmt.text.toString().replace(",", "").trim()
                if ((amt.toDoubleOrNull() ?: 0.0) <= 0.0) {
                    Toast.makeText(this, "Enter the principal amount returned", Toast.LENGTH_LONG).show()
                } else if (pickedDate > System.currentTimeMillis() + DAY) {
                    Toast.makeText(this, "Date cannot be in the future", Toast.LENGTH_LONG).show()
                } else {
                    Store.update(this, o.getInt("id")) { item ->
                        item.put("prinDate", pickedDate)
                        item.put("prinAmt", amt)
                    }
                    showList()
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun confirmReopen(o: JSONObject) {
        AlertDialog.Builder(this)
            .setTitle("Undo principal returned?")
            .setMessage(o.optString("person") + " will become active again and reminders restart.")
            .setPositiveButton("Undo") { _, _ ->
                Store.update(this, o.getInt("id")) { item ->
                    item.remove("prinDate")
                    item.remove("prinAmt")
                }
                showList()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun confirmDelete(o: JSONObject) {
        AlertDialog.Builder(this)
            .setTitle("Delete reminder?")
            .setMessage(o.optString("person") + "  " + moneyText(o.optString("amount")))
            .setPositiveButton("Delete") { _, _ ->
                Store.delete(this, o.getInt("id"))
                showList()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    // ---------- SMS ----------

    private fun checkSms() {
        if (!Store.hasSmsPermission(this)) {
            requestPermissions(
                arrayOf(Manifest.permission.READ_SMS, Manifest.permission.RECEIVE_SMS), 2
            )
            return
        }
        scanSms()
    }

    override fun onRequestPermissionsResult(
        requestCode: Int, permissions: Array<out String>, grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 2) {
            if (grantResults.isNotEmpty() && grantResults.all { it == PackageManager.PERMISSION_GRANTED }) {
                scanSms()
            } else {
                showSmsBlockedDialog()
            }
        }
    }

    private fun showSmsBlockedDialog() {
        AlertDialog.Builder(this)
            .setTitle("SMS access is blocked by Android")
            .setMessage(
                "Apps installed from an APK file get SMS permission blocked.\n\n" +
                    "1. Tap 'Open app settings'\n" +
                    "2. Tap the three dots (top right) > Allow restricted settings\n" +
                    "3. Permissions > SMS > Allow\n\n" +
                    "If the three dots are missing on your phone, tap 'Paste SMS' instead: " +
                    "copy the bank SMS from your messages app and paste it here. " +
                    "It is matched the same way."
            )
            .setPositiveButton("Open app settings") { _, _ ->
                startActivity(
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                        .setData(Uri.parse("package:" + packageName))
                )
            }
            .setNeutralButton("Paste SMS") { _, _ -> pasteSmsDialog() }
            .setNegativeButton("Close", null)
            .show()
    }

    private fun scanSms() {
        val found: List<Store.Match> = try {
            Store.scanInbox(this, 45)
        } catch (e: Exception) {
            Toast.makeText(this, "Could not read SMS: " + e.message, Toast.LENGTH_LONG).show()
            return
        }
        Toast.makeText(
            this,
            if (found.isEmpty()) "No matching bank credits found"
            else "${found.size} credit(s) marked as received from SMS",
            Toast.LENGTH_LONG
        ).show()
        showList()
    }

    // works without any SMS permission: paste one or more bank SMS texts
    private fun pasteSmsDialog() {
        val et = EditText(this)
        et.hint = "Paste bank SMS here (separate several with a blank line)"
        et.minLines = 6
        et.gravity = Gravity.TOP
        et.setPadding(dp(14), dp(12), dp(14), dp(12))
        AlertDialog.Builder(this)
            .setTitle("Match pasted SMS")
            .setView(et)
            .setPositiveButton("Match") { _, _ ->
                val parts = et.text.toString().trim().split(Regex("\\n\\s*\\n")).filter { it.isNotBlank() }
                var n = 0
                for (part in parts) {
                    n += Store.applySms(this, "PASTED", part, System.currentTimeMillis(), true).size
                }
                Toast.makeText(
                    this,
                    if (n == 0) "No matching credit found for that text"
                    else "$n credit(s) marked as received",
                    Toast.LENGTH_LONG
                ).show()
                showList()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    // ---------- backup ----------

    private fun shareBackup() {
        val json = Store.load(this).toString(2)
        val i = Intent(Intent.ACTION_SEND)
        i.type = "text/plain"
        i.putExtra(Intent.EXTRA_SUBJECT, "Interest Diary backup")
        i.putExtra(Intent.EXTRA_TEXT, json)
        startActivity(Intent.createChooser(i, "Save backup to"))
    }

    private fun restoreDialog() {
        val et = EditText(this)
        et.hint = "Paste your backup text here"
        et.minLines = 6
        et.gravity = Gravity.TOP
        et.setPadding(dp(14), dp(12), dp(14), dp(12))
        AlertDialog.Builder(this)
            .setTitle("Restore backup")
            .setView(et)
            .setPositiveButton("Restore") { _, _ ->
                try {
                    val n = Store.importJson(this, et.text.toString())
                    Toast.makeText(this, "$n credit(s) restored", Toast.LENGTH_LONG).show()
                    showList()
                } catch (e: Exception) {
                    Toast.makeText(this, "That is not a valid backup", Toast.LENGTH_LONG).show()
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    // ---------- list ----------

    private fun matchesFilter(o: JSONObject): Boolean {
        val b = Store.brokerOf(o)
        return when (brokerFilter) {
            "ALL" -> true
            "NONE" -> b.isEmpty()
            else -> b.equals(brokerFilter, ignoreCase = true)
        }
    }

    private fun filterChip(text: String, key: String): TextView {
        val sel = brokerFilter == key
        val t = label(text, 13f, if (sel) Color.WHITE else navy, true)
        t.background = if (sel) rounded(navy, 20) else rounded(Color.WHITE, 20, navy)
        t.setPadding(dp(14), dp(7), dp(14), dp(7))
        t.setOnClickListener {
            brokerFilter = key
            Store.setFilter(this, key)
            showList()
        }
        return t
    }

    private fun buildFilterChips(all: List<JSONObject>) {
        filterBox.removeAllViews()
        // IndiaBonds and Wintwealth are always there, other brokers appear when used
        val names = ArrayList<String>()
        for (p in brokerPresets) names.add(p)
        for (o in all) {
            val b = Store.brokerOf(o)
            if (b.isNotEmpty() && names.none { it.equals(b, ignoreCase = true) }) names.add(b)
        }
        val hasNone = all.any { Store.brokerOf(it).isEmpty() }
        if (brokerFilter != "ALL" && !(brokerFilter == "NONE" && hasNone) &&
            names.none { it.equals(brokerFilter, ignoreCase = true) }
        ) {
            brokerFilter = "ALL"
            Store.setFilter(this, "ALL")
        }
        fun countOf(pred: (JSONObject) -> Boolean) = all.count(pred)

        val chips = ArrayList<Pair<String, String>>()
        chips.add(Pair("All (" + all.size + ")", "ALL"))
        for (n in names) {
            val c = countOf { Store.brokerOf(it).equals(n, ignoreCase = true) }
            chips.add(Pair("$n ($c)", n))
        }
        if (hasNone) chips.add(Pair("Not set (" + countOf { Store.brokerOf(it).isEmpty() } + ")", "NONE"))
        for (c in chips) {
            val lp = LinearLayout.LayoutParams(WRAP, WRAP)
            lp.marginEnd = dp(8)
            filterBox.addView(filterChip(c.first, c.second), lp)
        }
    }

    private fun styleTabs() {
        val on = rounded(navy, 12)
        val off = rounded(Color.WHITE, 12, navy)
        tabCredits.background = if (monthlyView) off else on
        tabCredits.setTextColor(if (monthlyView) navy else Color.WHITE)
        tabMonthly.background = if (monthlyView) on else off
        tabMonthly.setTextColor(if (monthlyView) Color.WHITE else navy)
    }

    private fun showList() {
        listBox.removeAllViews()
        val arr = Store.load(this)
        val all = (0 until arr.length()).map { arr.getJSONObject(it) }
        buildFilterChips(all)
        styleTabs()
        val items = all.filter { matchesFilter(it) }

        val now = System.currentTimeMillis()
        val startToday = Store.startOfDay(now)
        val in30 = startToday + 30L * DAY - 1
        val endMonth = Calendar.getInstance()
        endMonth.timeInMillis = startToday
        endMonth.set(Calendar.DAY_OF_MONTH, endMonth.getActualMaximum(Calendar.DAY_OF_MONTH))
        endMonth.set(Calendar.HOUR_OF_DAY, 23)
        endMonth.set(Calendar.MINUTE, 59)
        endMonth.set(Calendar.SECOND, 59)

        // header numbers follow the broker filter
        tvMonth.text = money(items.sumOf { Store.sumIn(it, startToday, endMonth.timeInMillis) })
        tvNext30.text = money(items.sumOf { Store.sumIn(it, startToday, in30) })
        tvReceived.text = money(items.sumOf { Store.receivedTotal(it) })
        tvPrincipal.text = money(items.sumOf { Store.prinAmtOf(it) })

        if (all.isEmpty()) {
            listBox.addView(label("No reminders yet. Tap the button above to add your first bond.", 15f, grey, false))
            return
        }
        if (items.isEmpty()) {
            listBox.addView(label("No credits for this broker.", 15f, grey, false))
            return
        }
        if (monthlyView) {
            showMonthly(items, now)
            return
        }

        val rows = items.map { Pair(it, Store.currentDue(it, startToday - 30L * DAY)) }
        val upcoming = rows.filter { it.second > 0 }.sortedBy { it.second }
        val done = rows.filter { it.second <= 0 }.sortedByDescending { Store.anchorOf(it.first) }

        for (row in upcoming) addCard(row.first, row.second, startToday)
        if (done.isNotEmpty()) {
            listBox.addGap(label("Completed", 15f, grey, true), 16)
            for (row in done) addCard(row.first, -1L, startToday)
        }
    }

    // ---------- monthly view ----------

    private class MonthRow(
        val o: JSONObject, val t: Long, val kind: Int, val paid: Boolean, val amt: Double
    )   // kind 0 = interest, 1 = principal returned

    private fun monthKey(t: Long): Int {
        val c = Calendar.getInstance()
        c.timeInMillis = t
        return c.get(Calendar.YEAR) * 12 + c.get(Calendar.MONTH)
    }

    private fun showMonthly(items: List<JSONObject>, now: Long) {
        val curKey = monthKey(now)
        if (!monthsInitDone) {
            expandedMonths.add(curKey)
            monthsInitDone = true
        }
        val from = now - 36L * 31L * DAY
        val to = now + 12L * 31L * DAY
        val months = TreeMap<Int, MutableList<MonthRow>>()
        for (o in items) {
            for (t in Store.occurrencesBetween(o, from, to)) {
                val paid = Store.isPaid(o, t)
                val amt = if (paid) Store.paidAmount(o, t)
                else o.optString("amount").replace(",", "").toDoubleOrNull() ?: 0.0
                months.getOrPut(monthKey(t)) { ArrayList() }.add(MonthRow(o, t, 0, paid, amt))
            }
            val pd = Store.prinDateOf(o)
            if (pd > 0) {
                months.getOrPut(monthKey(pd)) { ArrayList() }
                    .add(MonthRow(o, pd, 1, true, Store.prinAmtOf(o)))
            }
        }
        val upcoming = months.keys.filter { it >= curKey && it < curKey + 12 }.sorted()
        val past = months.keys.filter { it < curKey }.sortedDescending()
        if (upcoming.isEmpty() && past.isEmpty()) {
            listBox.addView(label("Nothing to show for the next 12 months.", 15f, grey, false))
            return
        }
        if (!months.containsKey(curKey)) {
            listBox.addGap(label("No interest due this month.", 14f, grey, false), 4)
        }
        for (k in upcoming) addMonthCard(k, months[k]!!, now)
        if (past.isNotEmpty()) {
            listBox.addGap(label("Earlier months", 15f, grey, true), 16)
            for (k in past) addMonthCard(k, months[k]!!, now)
        }
    }

    private fun addMonthCard(key: Int, rows: List<MonthRow>, now: Long) {
        val c = Calendar.getInstance()
        c.set(Calendar.YEAR, key / 12)
        c.set(Calendar.MONTH, key % 12)
        c.set(Calendar.DAY_OF_MONTH, 1)
        val title = SimpleDateFormat("MMMM yyyy", Locale.US).format(c.time)
        val open = expandedMonths.contains(key)

        val interest = rows.filter { it.kind == 0 }
        val got = interest.filter { it.paid }.sumOf { it.amt }
        val total = interest.sumOf { it.amt }
        val pending = total - got
        val prin = rows.filter { it.kind == 1 }.sumOf { it.amt }

        val card = LinearLayout(this)
        card.orientation = LinearLayout.VERTICAL
        card.background = rounded(Color.WHITE, 18)
        card.elevation = dp(2).toFloat()
        card.setPadding(dp(14), dp(12), dp(14), dp(12))

        val head = LinearLayout(this)
        head.orientation = LinearLayout.HORIZONTAL
        head.gravity = Gravity.CENTER_VERTICAL
        val left = LinearLayout(this)
        left.orientation = LinearLayout.VERTICAL
        left.addView(label(title, 16f, dark, true))
        var sub = "Received " + money(got)
        if (pending > 0.004) sub += "  •  Pending " + money(pending)
        left.addView(label(sub, 12f, grey, false))
        if (prin > 0) left.addView(label("Principal returned " + money(prin), 12f, Color.parseColor("#6D28D9"), false))
        head.addView(left, LinearLayout.LayoutParams(0, WRAP, 1f))
        head.addView(label(money(total), 17f, green, true))
        val arrow = label(if (open) "  ▾" else "  ▸", 16f, navy, true)
        head.addView(arrow)
        card.addView(head, LinearLayout.LayoutParams(MATCH, WRAP))
        head.setOnClickListener {
            if (!expandedMonths.remove(key)) expandedMonths.add(key)
            showList()
        }

        if (open) {
            val df = SimpleDateFormat("dd MMM", Locale.US)
            val today = Store.endOfDay(now)
            for (r in rows.sortedBy { it.t }) {
                val div = View(this)
                div.setBackgroundColor(Color.parseColor("#E5E7EB"))
                card.addGap(div, 10)
                (div.layoutParams as LinearLayout.LayoutParams).height = dp(1)

                val line = LinearLayout(this)
                line.orientation = LinearLayout.HORIZONTAL
                line.gravity = Gravity.CENTER_VERTICAL
                line.setPadding(0, dp(10), 0, dp(2))
                val mid = LinearLayout(this)
                mid.orientation = LinearLayout.VERTICAL
                mid.addView(label(r.o.optString("person"), 14f, dark, true))
                val b = Store.brokerOf(r.o)
                mid.addView(label(df.format(r.t) + (if (b.isNotEmpty()) "  •  $b" else ""), 12f, grey, false))
                line.addView(mid, LinearLayout.LayoutParams(0, WRAP, 1f))

                val right = LinearLayout(this)
                right.orientation = LinearLayout.VERTICAL
                right.gravity = Gravity.END
                right.addView(label(money(r.amt), 14f, if (r.kind == 1) Color.parseColor("#6D28D9") else green, true))
                val st: TextView = when {
                    r.kind == 1 -> chip("Principal returned", Color.parseColor("#6D28D9"), Color.parseColor("#EFE9FD"))
                    r.paid -> chip("Received", green, Color.parseColor("#E3F4E5"))
                    r.t > today -> chip("Upcoming", navy, Color.parseColor("#E6F0FA"))
                    else -> chip("Not received", red, Color.parseColor("#FDE8E8"))
                }
                right.addGap(st, 4)
                line.addView(right)
                card.addView(line, LinearLayout.LayoutParams(MATCH, WRAP))

                if (r.kind == 0) {
                    line.setOnClickListener {
                        when {
                            r.paid -> confirmUndoPaid(r.o, r.t)
                            r.t > today -> Toast.makeText(
                                this, "Not due yet - can be marked on or after " + df.format(r.t),
                                Toast.LENGTH_SHORT
                            ).show()
                            else -> confirmPaid(r.o, r.t)
                        }
                    }
                }
            }
            card.addGap(label("Tap a row to mark it received, or undo.", 11f, grey, false), 8)
        }
        listBox.addGap(card, 10)
    }

    private fun actionLabel(text: String, color: Int, onClick: () -> Unit): TextView {
        val t = label(text, 14f, color, true)
        t.gravity = Gravity.CENTER
        t.setPadding(dp(4), dp(10), dp(4), dp(6))
        t.setOnClickListener { onClick() }
        return t
    }

    private fun addCard(o: JSONObject, due: Long, startToday: Long) {
        val fmt = SimpleDateFormat("EEE, dd MMM yyyy", Locale.US)
        val dateMillis = if (due > 0) due else Store.anchorOf(o)
        val person = o.optString("person")
        val note = o.optString("note")
        val last = o.optString("lastMatch")
        val broker = Store.brokerOf(o)
        val prinDate = Store.prinDateOf(o)
        val rep = repeatMonths.indexOf(Store.repeatOf(o)).let { if (it < 0) 0 else it }

        val card = LinearLayout(this)
        card.orientation = LinearLayout.VERTICAL
        card.background = rounded(Color.WHITE, 18)
        card.elevation = dp(2).toFloat()
        card.setPadding(dp(14), dp(14), dp(14), dp(6))

        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.CENTER_VERTICAL

        val av = TextView(this)
        av.text = person.take(1).uppercase(Locale.getDefault())
        av.gravity = Gravity.CENTER
        av.textSize = 18f
        av.setTypeface(null, Typeface.BOLD)
        av.setTextColor(Color.WHITE)
        av.background = circle(avatarColors[(person.hashCode() and 0x7fffffff) % avatarColors.size])
        val avLp = LinearLayout.LayoutParams(dp(44), dp(44))
        avLp.marginEnd = dp(12)
        row.addView(av, avLp)

        val mid = LinearLayout(this)
        mid.orientation = LinearLayout.VERTICAL
        mid.addView(label(person, 16f, dark, true))
        if (broker.isNotEmpty()) mid.addView(label(broker, 12f, navy, true))
        if (note.isNotEmpty()) mid.addView(label(note, 13f, grey, false))
        mid.addView(label(fmt.format(dateMillis), 13f, grey, false))
        val untilMs = Store.untilOf(o)
        if (rep > 0 && untilMs > 0) {
            val endText = SimpleDateFormat("dd MMM yyyy", Locale.US).format(untilMs)
            mid.addView(label("Till $endText", 12f, grey, false))
        }
        if (prinDate > 0) {
            val pt = "Principal " + money(Store.prinAmtOf(o)) + " returned on " +
                SimpleDateFormat("dd MMM yyyy", Locale.US).format(prinDate)
            mid.addView(label(pt, 12f, Color.parseColor("#6D28D9"), true))
        }
        val got = Store.receivedTotal(o)
        if (got > 0) mid.addView(label("Interest received so far: " + money(got), 12f, green, false))
        if (last.isNotEmpty()) mid.addView(label("Last paid: $last", 12f, green, false))
        row.addView(mid, LinearLayout.LayoutParams(0, WRAP, 1f))

        row.addView(label(moneyText(o.optString("amount")), 17f, green, true))
        card.addView(row, LinearLayout.LayoutParams(MATCH, WRAP))

        val chips = LinearLayout(this)
        chips.orientation = LinearLayout.HORIZONTAL
        chips.gravity = Gravity.CENTER_VERTICAL

        val statusChip = if (due > 0) {
            val days = Math.floorDiv(due - startToday, DAY).toInt()
            when {
                days < 0 -> chip("Overdue " + (-days) + "d", red, Color.parseColor("#FDE8E8"))
                days == 0 -> chip("Due today", red, Color.parseColor("#FDE8E8"))
                days == 1 -> chip("Tomorrow", Color.parseColor("#92400E"), Color.parseColor("#FFF4D6"))
                days <= 7 -> chip("In $days days", Color.parseColor("#92400E"), Color.parseColor("#FFF4D6"))
                else -> chip("In $days days", navy, Color.parseColor("#E6F0FA"))
            }
        } else if (prinDate > 0) {
            chip("Principal returned", Color.parseColor("#6D28D9"), Color.parseColor("#EFE9FD"))
        } else chip("Received", green, Color.parseColor("#E3F4E5"))
        chips.addView(statusChip)

        if (rep > 0) {
            val rc = chip("↻ " + repeatShort[rep], Color.parseColor("#6D28D9"), Color.parseColor("#EFE9FD"))
            val rcLp = LinearLayout.LayoutParams(WRAP, WRAP)
            rcLp.marginStart = dp(8)
            chips.addView(rc, rcLp)
        }
        card.addGap(chips, 12)

        // first row: mark received / undo, principal returned / undo
        val actions = LinearLayout(this)
        actions.orientation = LinearLayout.HORIZONTAL
        val first = if (due > 0) {
            if (Store.canMarkPaid(due, System.currentTimeMillis())) {
                actionLabel("✓ Mark paid", green) { confirmPaid(o, due) }
            } else {
                actionLabel("Not due yet", grey) {
                    Toast.makeText(
                        this, "You can mark it received on or after the credit date",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        } else {
            actionLabel("Undo", navy) {
                val t = Store.lastPaid(o)
                if (t > 0) confirmUndoPaid(o, t)
            }
        }
        actions.addView(first, LinearLayout.LayoutParams(0, WRAP, 1f))
        val prinAction = if (prinDate > 0) {
            actionLabel("Undo principal", navy) { confirmReopen(o) }
        } else {
            actionLabel("Principal returned", Color.parseColor("#6D28D9")) { principalDialog(o) }
        }
        actions.addView(prinAction, LinearLayout.LayoutParams(0, WRAP, 1f))
        card.addGap(actions, 4)

        val actions2 = LinearLayout(this)
        actions2.orientation = LinearLayout.HORIZONTAL
        actions2.addView(actionLabel("Edit", navy) { startEdit(o) }, LinearLayout.LayoutParams(0, WRAP, 1f))
        actions2.addView(actionLabel("Delete", red) { confirmDelete(o) }, LinearLayout.LayoutParams(0, WRAP, 1f))
        card.addView(actions2, LinearLayout.LayoutParams(MATCH, WRAP))

        listBox.addGap(card, 10)
    }
}
