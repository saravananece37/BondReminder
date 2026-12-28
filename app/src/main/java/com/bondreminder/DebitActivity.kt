package com.bondreminder

import android.app.DatePickerDialog
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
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
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TreeMap

// Debit Diary: bills and payments you have to make (RD, EB bill, rent, CC bill, chit fund ...)
class DebitActivity : BaseActivity() {

    private val repeatLabels = arrayOf("One time", "Every month", "Every 3 months", "Every 6 months", "Every year")
    private val repeatMonths = intArrayOf(0, 1, 3, 6, 12)
    private val repeatShort = arrayOf("One time", "Monthly", "Quarterly", "Half-yearly", "Yearly")
    private val avatarColors = intArrayOf(
        Color.parseColor("#C62828"), Color.parseColor("#EF6C00"), Color.parseColor("#6D28D9"),
        Color.parseColor("#00838F"), Color.parseColor("#AD1457"), Color.parseColor("#2E7D32")
    )

    private var catNames: List<String> = emptyList()
    private var catFilter = "ALL"            // ALL, NONE or a category name
    private var viewMode = 0                 // 0 bills, 1 monthly
    private val expanded = HashSet<Int>()
    private var expandedInit = false
    private var pickedMillis = 0L
    private var pickedUntil = 0L
    private var editing: JSONObject? = null

    private lateinit var scroll: ScrollView
    private lateinit var form: LinearLayout
    private lateinit var formTitle: TextView
    private lateinit var btnAdd: Button
    private lateinit var btnSave: Button
    private lateinit var etName: EditText
    private lateinit var etNote: EditText
    private lateinit var etAmount: EditText
    private lateinit var etCat: EditText
    private lateinit var spCategory: Spinner
    private lateinit var spRepeat: Spinner
    private lateinit var btnDate: Button
    private lateinit var btnUntil: Button
    private lateinit var untilRow: LinearLayout
    private lateinit var filterBox: LinearLayout
    private lateinit var tabBills: TextView
    private lateinit var tabMonthly: TextView
    private lateinit var listBox: LinearLayout
    private lateinit var tvDue: TextView
    private lateinit var tvNext30: TextView
    private lateinit var tvPaid: TextView
    private lateinit var tvOverdue: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        DebitStore.rescheduleAll(this)
        buildUi()
        form.visibility = if (DebitStore.load(this).length() == 0) View.VISIBLE else View.GONE
        updateAddButton()
        showList()
    }

    override fun onResume() {
        super.onResume()
        if (::listBox.isInitialized) showList()
    }

    override fun onSettingsChanged() {
        showList()
    }

    // ---------- categories ----------

    private fun computeCategories(): List<String> {
        val out = ArrayList<String>()
        fun add(n: String) {
            val c = n.trim()
            if (c.isNotEmpty() && out.none { it.equals(c, ignoreCase = true) }) out.add(c)
        }
        for (p in DebitStore.CATEGORY_PRESETS) add(p)
        for (n in AppPrefs.names(this, "categories")) add(n)
        val arr = DebitStore.load(this)
        for (i in 0 until arr.length()) add(DebitStore.categoryOf(arr.getJSONObject(i)))
        return out
    }

    private fun refreshCategorySpinner(selected: String) {
        catNames = computeCategories()
        val labels = ArrayList<String>()
        labels.add("Select category")
        labels.addAll(catNames)
        labels.add("Other (type new name)")
        spCategory.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, labels)
        val idx = catNames.indexOfFirst { it.equals(selected, ignoreCase = true) }
        spCategory.setSelection(
            if (selected.isEmpty()) 0 else if (idx >= 0) idx + 1 else catNames.size + 1
        )
    }

    // ---------- screen ----------

    private fun updateAddButton() {
        btnAdd.text = if (form.visibility == View.VISIBLE) "Close form" else "+  Add new debit"
    }

    private fun resetForm() {
        editing = null
        etName.text.clear()
        etNote.text.clear()
        etAmount.text.clear()
        etCat.text.clear()
        etCat.visibility = View.GONE
        refreshCategorySpinner("")
        spRepeat.setSelection(0)
        pickedMillis = 0L
        pickedUntil = 0L
        btnDate.text = "Pick due date"
        btnUntil.text = "No end date"
        untilRow.visibility = View.GONE
        formTitle.text = "New debit / bill"
        btnSave.text = "Save and set reminder"
    }

    private fun buildUi() {
        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.setBackgroundColor(pageBg)

        val header = LinearLayout(this)
        header.orientation = LinearLayout.VERTICAL
        val hg = android.graphics.drawable.GradientDrawable(
            android.graphics.drawable.GradientDrawable.Orientation.TL_BR,
            intArrayOf(Color.parseColor("#7F1D1D"), Color.parseColor("#C2410C"))
        )
        val r = dp(28).toFloat()
        hg.cornerRadii = floatArrayOf(0f, 0f, 0f, 0f, r, r, r, r)
        header.background = hg
        header.setPadding(dp(20), dp(18), dp(20), dp(20))
        addTitleAndNav(header, "Debit Diary", 1)

        val s1 = LinearLayout(this)
        s1.orientation = LinearLayout.HORIZONTAL
        val (t1, v1) = statTile("Due this month")
        val (t2, v2) = statTile("Next 30 days")
        tvDue = v1
        tvNext30 = v2
        s1.addView(t1, tileLp(true))
        s1.addView(t2, tileLp(false))
        header.addGap(s1, 14)
        val s2 = LinearLayout(this)
        s2.orientation = LinearLayout.HORIZONTAL
        val (t3, v3) = statTile("Paid this month")
        val (t4, v4) = statTile("Overdue")
        tvPaid = v3
        tvOverdue = v4
        s2.addView(t3, tileLp(true))
        s2.addView(t4, tileLp(false))
        header.addGap(s2, 10)
        root.addView(header, LinearLayout.LayoutParams(MATCH, WRAP))

        scroll = ScrollView(this)
        val content = LinearLayout(this)
        content.orientation = LinearLayout.VERTICAL
        content.setPadding(dp(16), dp(16), dp(16), dp(28))
        scroll.addView(content, ViewGroup.LayoutParams(MATCH, WRAP))
        root.addView(scroll, LinearLayout.LayoutParams(MATCH, 0, 1f))

        btnAdd = styledButton("+  Add new debit", true)
        content.addView(btnAdd, LinearLayout.LayoutParams(MATCH, WRAP))

        val tools = LinearLayout(this)
        tools.orientation = LinearLayout.HORIZONTAL
        val bBackup = styledButton("Backup", false, 12f)
        val bRestore = styledButton("Restore", false, 12f)
        for (b in listOf(bBackup, bRestore)) {
            b.minWidth = 0
            b.minimumWidth = 0
            val lp = LinearLayout.LayoutParams(0, WRAP, 1f)
            lp.marginStart = dp(2)
            lp.marginEnd = dp(2)
            tools.addView(b, lp)
        }
        content.addGap(tools, 8)

        // form
        form = LinearLayout(this)
        form.orientation = LinearLayout.VERTICAL
        form.background = rounded(Color.WHITE, 18)
        form.elevation = dp(3).toFloat()
        form.setPadding(dp(16), dp(16), dp(16), dp(16))
        content.addGap(form, 12)

        formTitle = label("New debit / bill", 18f, navy, true)
        form.addView(formTitle)
        etName = styledEdit("Name (e.g. Airtel broadband, Home rent)",
            InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS)
        form.addGap(etName, 12)
        form.addGap(label("Category", 13f, grey, false), 12)
        spCategory = Spinner(this)
        form.addGap(spCategory, 2)
        etCat = styledEdit("New category name",
            InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS)
        etCat.visibility = View.GONE
        form.addGap(etCat, 6)
        spCategory.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(p: AdapterView<*>?, v: View?, pos: Int, id: Long) {
                etCat.visibility = if (pos == catNames.size + 1) View.VISIBLE else View.GONE
            }

            override fun onNothingSelected(p: AdapterView<*>?) {}
        }
        etAmount = styledEdit("Amount (leave empty if it changes every month)",
            InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL)
        form.addGap(etAmount, 10)
        etNote = styledEdit("Note (optional, e.g. account / consumer number)", InputType.TYPE_CLASS_TEXT)
        form.addGap(etNote, 10)
        btnDate = styledButton("Pick due date", false, 15f)
        form.addGap(btnDate, 12)
        form.addGap(label("Repeat", 13f, grey, false), 12)
        spRepeat = Spinner(this)
        spRepeat.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, repeatLabels)
        form.addGap(spRepeat, 2)
        untilRow = LinearLayout(this)
        untilRow.orientation = LinearLayout.VERTICAL
        untilRow.visibility = View.GONE
        untilRow.addView(label("Last payment date (RD / chit fund / loan end, optional)", 13f, grey, false))
        btnUntil = styledButton("No end date", false, 15f)
        untilRow.addGap(btnUntil, 4)
        form.addGap(untilRow, 12)
        spRepeat.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(p: AdapterView<*>?, v: View?, pos: Int, id: Long) {
                untilRow.visibility = if (pos == 0) View.GONE else View.VISIBLE
                if (pos == 0) {
                    pickedUntil = 0L
                    btnUntil.text = "No end date"
                }
            }

            override fun onNothingSelected(p: AdapterView<*>?) {}
        }
        btnSave = styledButton("Save and set reminder", true)
        form.addGap(btnSave, 16)
        refreshCategorySpinner("")

        val hs = HorizontalScrollView(this)
        hs.isHorizontalScrollBarEnabled = false
        filterBox = LinearLayout(this)
        filterBox.orientation = LinearLayout.HORIZONTAL
        hs.addView(filterBox, ViewGroup.LayoutParams(WRAP, WRAP))
        content.addGap(hs, 14)

        val tabs = LinearLayout(this)
        tabs.orientation = LinearLayout.HORIZONTAL
        tabBills = label("Bills", 14f, Color.WHITE, true)
        tabMonthly = label("Monthly", 14f, navy, true)
        for (t in listOf(tabBills, tabMonthly)) {
            t.gravity = Gravity.CENTER
            t.setPadding(dp(8), dp(10), dp(8), dp(10))
        }
        tabs.addView(tabBills, LinearLayout.LayoutParams(0, WRAP, 1f))
        tabs.addView(tabMonthly, LinearLayout.LayoutParams(0, WRAP, 1f))
        content.addGap(tabs, 10)
        tabBills.setOnClickListener { viewMode = 0; showList() }
        tabMonthly.setOnClickListener { viewMode = 1; showList() }

        listBox = LinearLayout(this)
        listBox.orientation = LinearLayout.VERTICAL
        content.addGap(listBox, 8)

        setContentView(root)
        applyInsets(root, header)

        btnAdd.setOnClickListener {
            if (form.visibility == View.VISIBLE) {
                form.visibility = View.GONE
                resetForm()
            } else {
                form.visibility = View.VISIBLE
            }
            updateAddButton()
        }
        bBackup.setOnClickListener { shareBackup() }
        bRestore.setOnClickListener { restoreDialog() }
        btnDate.setOnClickListener {
            pickDate(pickedMillis, false) { ms ->
                pickedMillis = ms
                btnDate.text = "Due: " + SimpleDateFormat("dd-MM-yyyy", Locale.US).format(ms)
            }
        }
        btnUntil.setOnClickListener {
            pickDate(pickedUntil, true) { ms ->
                pickedUntil = ms
                btnUntil.text = "Ends: " + SimpleDateFormat("dd-MM-yyyy", Locale.US).format(ms)
            }
        }
        btnSave.setOnClickListener { saveForm() }
        resetForm()
    }

    private fun tileLp(first: Boolean): LinearLayout.LayoutParams {
        val lp = LinearLayout.LayoutParams(0, WRAP, 1f)
        if (first) lp.marginEnd = dp(6) else lp.marginStart = dp(6)
        return lp
    }

    private fun pickDate(current: Long, endOfDay: Boolean, done: (Long) -> Unit) {
        val base = Calendar.getInstance()
        if (current != 0L) base.timeInMillis = current
        DatePickerDialog(this, { _, y, m, d ->
            val cal = Calendar.getInstance()
            if (endOfDay) cal.set(y, m, d, 23, 59, 59) else cal.set(y, m, d, 9, 0, 0)
            cal.set(Calendar.MILLISECOND, 0)
            done(cal.timeInMillis)
        }, base.get(Calendar.YEAR), base.get(Calendar.MONTH), base.get(Calendar.DAY_OF_MONTH)).show()
    }

    // ---------- save / edit ----------

    private fun saveForm() {
        val name0 = etName.text.toString().trim()
        val sel = spCategory.selectedItemPosition
        var cat = when {
            sel == 0 -> ""
            sel <= catNames.size -> catNames[sel - 1]
            else -> etCat.text.toString().trim()
        }
        if (sel > catNames.size && cat.isEmpty()) {
            Toast.makeText(this, "Type the category name", Toast.LENGTH_SHORT).show()
            return
        }
        val name = if (name0.isEmpty()) cat else name0
        if (name.isEmpty() || pickedMillis == 0L) {
            Toast.makeText(this, "Fill a name (or category) and the due date", Toast.LENGTH_SHORT).show()
            return
        }
        val amount = etAmount.text.toString().replace(",", "").trim()
        if (amount.isNotEmpty() && amount.toDoubleOrNull() == null) {
            Toast.makeText(this, "Amount is not a number", Toast.LENGTH_SHORT).show()
            return
        }
        val rep = repeatMonths[spRepeat.selectedItemPosition]
        val until = if (rep == 0) 0L else pickedUntil
        if (until > 0 && until < pickedMillis) {
            Toast.makeText(this, "Last payment date must be after the first due date", Toast.LENGTH_LONG).show()
            return
        }
        if (cat.isNotEmpty()) {
            cat = catNames.firstOrNull { it.equals(cat, ignoreCase = true) } ?: cat
            AppPrefs.addName(this, "categories", cat)    // joins the dropdown for next time
        }
        val note = etNote.text.toString().trim()
        val arr = DebitStore.load(this)
        val old = editing
        if (old != null) {
            val id = old.getInt("id")
            for (i in 0 until arr.length()) {
                val cur = arr.getJSONObject(i)
                if (cur.getInt("id") == id) {
                    // start from the saved item so the paid history is never lost
                    val item = JSONObject(cur.toString())
                        .put("name", name).put("category", cat).put("amount", amount)
                        .put("note", note).put("anchor", pickedMillis)
                        .put("repeat", rep).put("until", until)
                    arr.put(i, item)
                    DebitStore.save(this, arr)
                    DebitStore.schedule(this, item)
                    break
                }
            }
            Toast.makeText(this, "Updated", Toast.LENGTH_SHORT).show()
        } else {
            val item = JSONObject()
                .put("id", (System.currentTimeMillis() % Int.MAX_VALUE).toInt())
                .put("name", name).put("category", cat).put("amount", amount)
                .put("note", note).put("anchor", pickedMillis)
                .put("repeat", rep).put("until", until)
            arr.put(item)
            DebitStore.save(this, arr)
            DebitStore.schedule(this, item)
            Toast.makeText(this, "Reminder set (8 PM, evening before and on the due date)", Toast.LENGTH_SHORT).show()
        }
        resetForm()
        form.visibility = View.GONE
        updateAddButton()
        showList()
    }

    private fun startEdit(o: JSONObject) {
        resetForm()
        editing = o
        etName.setText(o.optString("name"))
        etNote.setText(o.optString("note"))
        etAmount.setText(o.optString("amount"))
        refreshCategorySpinner(DebitStore.categoryOf(o))
        pickedMillis = Store.anchorOf(o)
        btnDate.text = "Due: " + SimpleDateFormat("dd-MM-yyyy", Locale.US).format(pickedMillis)
        val idx = repeatMonths.indexOf(Store.repeatOf(o))
        spRepeat.setSelection(if (idx < 0) 0 else idx)
        pickedUntil = Store.untilOf(o)
        if (pickedUntil > 0) {
            btnUntil.text = "Ends: " + SimpleDateFormat("dd-MM-yyyy", Locale.US).format(pickedUntil)
        }
        formTitle.text = "Edit debit"
        btnSave.text = "Update reminder"
        form.visibility = View.VISIBLE
        updateAddButton()
        scroll.post { scroll.smoothScrollTo(0, 0) }
    }

    // ---------- paid / undo / delete / backup ----------

    // a bill can be paid before its due date, so there is no future-date block here
    private fun payDialog(o: JSONObject, due: Long) {
        val fmt = SimpleDateFormat("dd MMM yyyy", Locale.US)
        val box = LinearLayout(this)
        box.orientation = LinearLayout.VERTICAL
        box.setPadding(dp(20), dp(8), dp(20), dp(0))
        box.addView(label(o.optString("name") + "  -  due " + fmt.format(due), 14f, dark, false))
        val et = styledEdit("Amount paid (₹)",
            InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL)
        et.setText(o.optString("amount"))
        box.addGap(et, 10)
        AlertDialog.Builder(this)
            .setTitle("Mark as paid?")
            .setView(box)
            .setPositiveButton("Yes, paid") { _, _ ->
                val amt = et.text.toString().replace(",", "").trim()
                if (amt.isNotEmpty() && amt.toDoubleOrNull() == null) {
                    Toast.makeText(this, "Amount is not a number", Toast.LENGTH_SHORT).show()
                } else {
                    DebitStore.update(this, o.getInt("id")) { item ->
                        DebitStore.markPaid(item, due, amt)
                    }
                    showList()
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun undoDialog(o: JSONObject, t: Long) {
        AlertDialog.Builder(this)
            .setTitle("Undo paid?")
            .setMessage(o.optString("name") + " - due " + SimpleDateFormat("dd MMM yyyy", Locale.US).format(t) +
                "\n\nIt will show as not paid again.")
            .setPositiveButton("Undo") { _, _ ->
                DebitStore.update(this, o.getInt("id")) { item -> Store.unmarkPaid(item, t) }
                showList()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun confirmDelete(o: JSONObject) {
        AlertDialog.Builder(this)
            .setTitle("Delete this debit?")
            .setMessage(o.optString("name") + "\nAll its paid history will be removed.")
            .setPositiveButton("Delete") { _, _ ->
                DebitStore.delete(this, o.getInt("id"))
                showList()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun shareBackup() {
        val i = Intent(Intent.ACTION_SEND)
        i.type = "text/plain"
        i.putExtra(Intent.EXTRA_SUBJECT, "Debit Diary backup")
        i.putExtra(Intent.EXTRA_TEXT, DebitStore.load(this).toString(2))
        startActivity(Intent.createChooser(i, "Save backup to"))
    }

    private fun restoreDialog() {
        val et = EditText(this)
        et.hint = "Paste your Debit Diary backup text here"
        et.minLines = 6
        et.gravity = Gravity.TOP
        et.setPadding(dp(14), dp(12), dp(14), dp(12))
        AlertDialog.Builder(this)
            .setTitle("Restore backup")
            .setView(et)
            .setPositiveButton("Restore") { _, _ ->
                try {
                    val n = DebitStore.importJson(this, et.text.toString())
                    Toast.makeText(this, "$n debit(s) restored", Toast.LENGTH_LONG).show()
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
        val c = DebitStore.categoryOf(o)
        return when (catFilter) {
            "ALL" -> true
            "NONE" -> c.isEmpty()
            else -> c.equals(catFilter, ignoreCase = true)
        }
    }

    private fun filterChip(text: String, key: String): TextView {
        val sel = catFilter == key
        val t = label(text, 13f, if (sel) Color.WHITE else navy, true)
        t.background = if (sel) rounded(navy, 20) else rounded(Color.WHITE, 20, navy)
        t.setPadding(dp(14), dp(7), dp(14), dp(7))
        t.setOnClickListener {
            catFilter = key
            showList()
        }
        return t
    }

    private fun buildFilterChips(all: List<JSONObject>) {
        filterBox.removeAllViews()
        val names = ArrayList<String>()
        for (o in all) {
            val c = DebitStore.categoryOf(o)
            if (c.isNotEmpty() && names.none { it.equals(c, ignoreCase = true) }) names.add(c)
        }
        val hasNone = all.any { DebitStore.categoryOf(it).isEmpty() }
        if (catFilter != "ALL" && !(catFilter == "NONE" && hasNone) &&
            names.none { it.equals(catFilter, ignoreCase = true) }
        ) catFilter = "ALL"
        val chips = ArrayList<Pair<String, String>>()
        chips.add(Pair("All (" + all.size + ")", "ALL"))
        for (n in names) {
            chips.add(Pair(n + " (" + all.count { DebitStore.categoryOf(it).equals(n, ignoreCase = true) } + ")", n))
        }
        if (hasNone) chips.add(Pair("No category (" + all.count { DebitStore.categoryOf(it).isEmpty() } + ")", "NONE"))
        for (c in chips) {
            val lp = LinearLayout.LayoutParams(WRAP, WRAP)
            lp.marginEnd = dp(8)
            filterBox.addView(filterChip(c.first, c.second), lp)
        }
    }

    private fun styleTabs() {
        val all = listOf(tabBills, tabMonthly)
        for (i in all.indices) {
            val on = i == viewMode
            all[i].background = if (on) rounded(navy, 12) else rounded(Color.WHITE, 12, navy)
            all[i].setTextColor(if (on) Color.WHITE else navy)
        }
    }

    private fun expectedAmt(o: JSONObject): Double = DebitStore.amountOf(o)

    private fun showList() {
        listBox.removeAllViews()
        val arr = DebitStore.load(this)
        val all = (0 until arr.length()).map { arr.getJSONObject(it) }
        buildFilterChips(all)
        styleTabs()
        val items = all.filter { matchesFilter(it) }

        val now = System.currentTimeMillis()
        val today0 = Store.startOfDay(now)
        val monthStart = Calendar.getInstance()
        monthStart.timeInMillis = today0
        monthStart.set(Calendar.DAY_OF_MONTH, 1)
        val monthEnd = Calendar.getInstance()
        monthEnd.timeInMillis = monthStart.timeInMillis
        monthEnd.add(Calendar.MONTH, 1)
        val mStart = monthStart.timeInMillis
        val mEnd = monthEnd.timeInMillis - 1
        val in30 = today0 + 30L * DAY - 1

        var due = 0.0
        var next30 = 0.0
        var paid = 0.0
        var overdue = 0.0
        for (o in items) {
            for (t in Store.occurrencesBetween(o, mStart, mEnd)) {
                if (Store.isPaid(o, t)) paid += Store.paidAmount(o, t) else due += expectedAmt(o)
            }
            for (t in Store.occurrencesBetween(o, today0, in30)) {
                if (!Store.isPaid(o, t)) next30 += expectedAmt(o)
            }
            for (t in Store.occurrencesBetween(o, today0 - 30L * DAY, today0 - 1)) {
                if (!Store.isPaid(o, t)) overdue += expectedAmt(o)
            }
        }
        tvDue.text = money(due)
        tvNext30.text = money(next30)
        tvPaid.text = money(paid)
        tvOverdue.text = money(overdue)

        addGlance(mStart, mEnd)

        if (all.isEmpty()) {
            listBox.addView(label("No debits yet. Tap the button above to add your first bill.", 15f, grey, false))
            return
        }
        if (items.isEmpty()) {
            listBox.addView(label("Nothing in this category.", 15f, grey, false))
            return
        }
        if (viewMode == 1) {
            showMonthly(items, now)
            return
        }
        val rows = items.map { Pair(it, Store.currentDue(it, today0 - 30L * DAY)) }
        val upcoming = rows.filter { it.second > 0 }.sortedBy { it.second }
        val done = rows.filter { it.second <= 0 }
        for (r in upcoming) addCard(r.first, r.second, today0)
        if (done.isNotEmpty()) {
            listBox.addGap(label("Completed", 15f, grey, true), 16)
            for (r in done) addCard(r.first, -1L, today0)
        }
    }

    // this month: income (from Settings) + interest - debits = what is left
    private fun addGlance(mStart: Long, mEnd: Long) {
        val salary = AppPrefs.salary(this).toDoubleOrNull() ?: 0.0
        if (salary <= 0) return
        var interest = 0.0
        val credits = Store.load(this)
        for (i in 0 until credits.length()) {
            val o = credits.getJSONObject(i)
            for (t in Store.occurrencesBetween(o, mStart, mEnd)) {
                interest += if (Store.isPaid(o, t)) Store.paidAmount(o, t)
                else o.optString("amount").replace(",", "").toDoubleOrNull() ?: 0.0
            }
        }
        var debits = 0.0
        val all = DebitStore.load(this)
        for (i in 0 until all.length()) {
            val o = all.getJSONObject(i)
            for (t in Store.occurrencesBetween(o, mStart, mEnd)) {
                debits += if (Store.isPaid(o, t)) Store.paidAmount(o, t) else expectedAmt(o)
            }
        }
        val left = salary + interest - debits
        val card = LinearLayout(this)
        card.orientation = LinearLayout.VERTICAL
        card.background = rounded(Color.WHITE, 18)
        card.elevation = dp(2).toFloat()
        card.setPadding(dp(14), dp(12), dp(14), dp(12))
        card.addView(label("This month at a glance", 16f, dark, true))
        fun line(name: String, v: Double, color: Int, bold: Boolean) {
            val row = LinearLayout(this)
            row.orientation = LinearLayout.HORIZONTAL
            row.addView(label(name, 14f, dark, bold), LinearLayout.LayoutParams(0, WRAP, 1f))
            row.addView(label(money(v), 14f, color, true))
            card.addGap(row, 6)
        }
        line("Income", salary, green, false)
        line("Interest (Interest Diary)", interest, green, false)
        line("Debits (paid + to pay)", debits, red, false)
        line("Left", left, if (left >= 0) green else red, true)
        listBox.addGap(card, 4)
    }

    private fun addCard(o: JSONObject, due: Long, today0: Long) {
        val fmt = SimpleDateFormat("EEE, dd MMM yyyy", Locale.US)
        val name = o.optString("name")
        val cat = DebitStore.categoryOf(o)
        val note = o.optString("note")
        val rep = repeatMonths.indexOf(Store.repeatOf(o)).let { if (it < 0) 0 else it }
        val dateMs = if (due > 0) due else Store.anchorOf(o)

        val card = LinearLayout(this)
        card.orientation = LinearLayout.VERTICAL
        card.background = rounded(Color.WHITE, 18)
        card.elevation = dp(2).toFloat()
        card.setPadding(dp(14), dp(14), dp(14), dp(6))

        val row = LinearLayout(this)
        row.orientation = LinearLayout.HORIZONTAL
        row.gravity = Gravity.CENTER_VERTICAL
        val av = TextView(this)
        av.text = (if (cat.isNotEmpty()) cat else name).take(1).uppercase(Locale.getDefault())
        av.gravity = Gravity.CENTER
        av.textSize = 18f
        av.setTypeface(null, android.graphics.Typeface.BOLD)
        av.setTextColor(Color.WHITE)
        av.background = circle(avatarColors[(cat.ifEmpty { name }.hashCode() and 0x7fffffff) % avatarColors.size])
        val avLp = LinearLayout.LayoutParams(dp(44), dp(44))
        avLp.marginEnd = dp(12)
        row.addView(av, avLp)

        val mid = LinearLayout(this)
        mid.orientation = LinearLayout.VERTICAL
        mid.addView(label(name, 16f, dark, true))
        if (cat.isNotEmpty()) mid.addView(label(cat, 12f, navy, true))
        if (note.isNotEmpty()) mid.addView(label(note, 13f, grey, false))
        mid.addView(label(fmt.format(dateMs), 13f, grey, false))
        val until = Store.untilOf(o)
        if (rep > 0 && until > 0) {
            mid.addView(label("Till " + SimpleDateFormat("dd MMM yyyy", Locale.US).format(until), 12f, grey, false))
        }
        val paidTotal = Store.receivedTotal(o)
        if (paidTotal > 0) mid.addView(label("Paid so far: " + money(paidTotal), 12f, green, false))
        row.addView(mid, LinearLayout.LayoutParams(0, WRAP, 1f))
        val amt = expectedAmt(o)
        row.addView(label(if (amt > 0) money(amt) else "varies", 17f, red, true))
        card.addView(row, LinearLayout.LayoutParams(MATCH, WRAP))

        val chips = LinearLayout(this)
        chips.orientation = LinearLayout.HORIZONTAL
        val status = if (due > 0) {
            val d = Math.floorDiv(due - today0, DAY).toInt()
            when {
                d < 0 -> chip("Overdue " + (-d) + "d", red, Color.parseColor("#FDE8E8"))
                d == 0 -> chip("Due today", red, Color.parseColor("#FDE8E8"))
                d == 1 -> chip("Tomorrow", Color.parseColor("#92400E"), Color.parseColor("#FFF4D6"))
                d <= 7 -> chip("In $d days", Color.parseColor("#92400E"), Color.parseColor("#FFF4D6"))
                else -> chip("In $d days", navy, Color.parseColor("#E6F0FA"))
            }
        } else chip("Paid", green, Color.parseColor("#E3F4E5"))
        chips.addView(status)
        if (rep > 0) {
            val lp = LinearLayout.LayoutParams(WRAP, WRAP)
            lp.marginStart = dp(8)
            chips.addView(chip("↻ " + repeatShort[rep], purple, Color.parseColor("#EFE9FD")), lp)
        }
        card.addGap(chips, 12)

        val actions = LinearLayout(this)
        actions.orientation = LinearLayout.HORIZONTAL
        val first = if (due > 0) {
            actionLabel("✓ Mark paid", green) { payDialog(o, due) }
        } else {
            actionLabel(if (Store.lastPaid(o) > 0) "Undo last" else "", navy) {
                val t = Store.lastPaid(o)
                if (t > 0) undoDialog(o, t)
            }
        }
        actions.addView(first, LinearLayout.LayoutParams(0, WRAP, 1f))
        actions.addView(actionLabel("Edit", navy) { startEdit(o) }, LinearLayout.LayoutParams(0, WRAP, 1f))
        actions.addView(actionLabel("Delete", red) { confirmDelete(o) }, LinearLayout.LayoutParams(0, WRAP, 1f))
        card.addGap(actions, 4)
        listBox.addGap(card, 10)
    }

    // ---------- monthly view ----------

    private class Row(val o: JSONObject, val t: Long, val paid: Boolean, val amt: Double)

    private fun monthKey(t: Long): Int {
        val c = Calendar.getInstance()
        c.timeInMillis = t
        return c.get(Calendar.YEAR) * 12 + c.get(Calendar.MONTH)
    }

    private fun showMonthly(items: List<JSONObject>, now: Long) {
        val curKey = monthKey(now)
        if (!expandedInit) {
            expanded.add(curKey)
            expandedInit = true
        }
        val months = TreeMap<Int, MutableList<Row>>()
        for (o in items) {
            for (t in Store.occurrencesBetween(o, now - 12L * 31L * DAY, now + 12L * 31L * DAY)) {
                val paid = Store.isPaid(o, t)
                val amt = if (paid) Store.paidAmount(o, t) else expectedAmt(o)
                months.getOrPut(monthKey(t)) { ArrayList() }.add(Row(o, t, paid, amt))
            }
        }

        // chart: next 12 months, paid (green) + still to pay (red)
        val names = ArrayList<String>()
        val pa = DoubleArray(12)
        val pb = DoubleArray(12)
        val mf = SimpleDateFormat("MMM", Locale.US)
        val c0 = Calendar.getInstance()
        c0.timeInMillis = Store.startOfDay(now)
        c0.set(Calendar.DAY_OF_MONTH, 1)
        for (k in 0 until 12) {
            names.add(mf.format(c0.time))
            c0.add(Calendar.MONTH, 1)
        }
        for (k in 0 until 12) {
            for (r in months[curKey + k] ?: emptyList<Row>()) {
                if (r.paid) pa[k] += r.amt else pb[k] += r.amt
            }
        }
        val bar = BarChartView(this)
        bar.labels = names
        bar.a = pa
        bar.b = pb
        bar.colorA = green
        bar.colorB = red
        val chartCard = LinearLayout(this)
        chartCard.orientation = LinearLayout.VERTICAL
        chartCard.background = rounded(Color.WHITE, 18)
        chartCard.elevation = dp(2).toFloat()
        chartCard.setPadding(dp(14), dp(12), dp(14), dp(12))
        chartCard.addView(label("Debits - next 12 months", 16f, dark, true))
        chartCard.addView(label("Green = paid, red = still to pay", 12f, grey, false))
        chartCard.addGap(bar, 10)
        listBox.addGap(chartCard, 12)

        // this month by category
        val byCat = LinkedHashMap<String, Double>()
        for (r in months[curKey] ?: emptyList<Row>()) {
            val cn = DebitStore.categoryOf(r.o).ifEmpty { "No category" }
            byCat[cn] = (byCat[cn] ?: 0.0) + r.amt
        }
        val sortedCats = byCat.entries.sortedByDescending { it.value }
        if (sortedCats.isNotEmpty()) {
            val hb = HBarChartView(this)
            hb.labels = sortedCats.map { it.key }
            hb.values = sortedCats.map { it.value }.toDoubleArray()
            hb.color = red
            val cc = LinearLayout(this)
            cc.orientation = LinearLayout.VERTICAL
            cc.background = rounded(Color.WHITE, 18)
            cc.elevation = dp(2).toFloat()
            cc.setPadding(dp(14), dp(12), dp(14), dp(12))
            cc.addView(label("This month by category", 16f, dark, true))
            cc.addGap(hb, 8)
            listBox.addGap(cc, 12)
        }

        val upcoming = months.keys.filter { it >= curKey && it < curKey + 12 }.sorted()
        val past = months.keys.filter { it < curKey }.sortedDescending()
        for (k in upcoming) addMonthCard(k, months[k]!!, now)
        if (past.isNotEmpty()) {
            listBox.addGap(label("Earlier months", 15f, grey, true), 16)
            for (k in past) addMonthCard(k, months[k]!!, now)
        }
    }

    private fun addMonthCard(key: Int, rows: List<Row>, now: Long) {
        val c = Calendar.getInstance()
        c.set(Calendar.YEAR, key / 12)
        c.set(Calendar.MONTH, key % 12)
        c.set(Calendar.DAY_OF_MONTH, 1)
        val title = SimpleDateFormat("MMMM yyyy", Locale.US).format(c.time)
        val open = expanded.contains(key)
        val paid = rows.filter { it.paid }.sumOf { it.amt }
        val left = rows.filter { !it.paid }.sumOf { it.amt }

        val card = LinearLayout(this)
        card.orientation = LinearLayout.VERTICAL
        card.background = rounded(Color.WHITE, 18)
        card.elevation = dp(2).toFloat()
        card.setPadding(dp(14), dp(12), dp(14), dp(12))

        val head = LinearLayout(this)
        head.orientation = LinearLayout.HORIZONTAL
        head.gravity = Gravity.CENTER_VERTICAL
        val lcol = LinearLayout(this)
        lcol.orientation = LinearLayout.VERTICAL
        lcol.addView(label(title, 16f, dark, true))
        var sub = "Paid " + money(paid)
        if (left > 0.004) sub += "  •  To pay " + money(left)
        lcol.addView(label(sub, 12f, grey, false))
        head.addView(lcol, LinearLayout.LayoutParams(0, WRAP, 1f))
        head.addView(label(money(paid + left), 17f, red, true))
        head.addView(label(if (open) "  ▾" else "  ▸", 16f, navy, true))
        card.addView(head, LinearLayout.LayoutParams(MATCH, WRAP))
        head.setOnClickListener {
            if (!expanded.remove(key)) expanded.add(key)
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
                mid.addView(label(r.o.optString("name"), 14f, dark, true))
                val cat = DebitStore.categoryOf(r.o)
                mid.addView(label(df.format(r.t) + (if (cat.isNotEmpty()) "  •  $cat" else ""), 12f, grey, false))
                line.addView(mid, LinearLayout.LayoutParams(0, WRAP, 1f))
                val right = LinearLayout(this)
                right.orientation = LinearLayout.VERTICAL
                right.gravity = Gravity.END
                right.addView(label(if (r.amt > 0) money(r.amt) else "varies", 14f, red, true))
                val st = when {
                    r.paid -> chip("Paid", green, Color.parseColor("#E3F4E5"))
                    r.t > today -> chip("Upcoming", navy, Color.parseColor("#E6F0FA"))
                    else -> chip("Not paid", red, Color.parseColor("#FDE8E8"))
                }
                right.addGap(st, 4)
                line.addView(right)
                card.addView(line, LinearLayout.LayoutParams(MATCH, WRAP))
                line.setOnClickListener {
                    if (r.paid) undoDialog(r.o, r.t) else payDialog(r.o, r.t)
                }
            }
            card.addGap(label("Tap a row to mark it paid, or undo.", 11f, grey, false), 8)
        }
        listBox.addGap(card, 10)
    }
}
