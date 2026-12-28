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
import android.widget.CheckBox
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import org.json.JSONArray
import org.json.JSONObject
import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import java.util.TreeMap

class MainActivity : BaseActivity() {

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

    private val brokerPresets = Store.BROKER_PRESETS
    private var brokerNames: List<String> = emptyList()
    private var brokerFilter = "ALL"      // ALL, NONE (not set) or a broker name
    private var viewMode = 0          // 0 credits, 1 monthly, 2 charts, 3 completed
    private val expandedMonths = HashSet<Int>()
    private var monthsInitDone = false

    private var formPrin = JSONArray()
    private lateinit var prinBox: LinearLayout

    private var pickedTds = 0L
    private lateinit var cbTds: CheckBox
    private lateinit var etTdsTo: EditText
    private lateinit var btnTds: Button
    private lateinit var btnTdsClear: TextView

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
    private lateinit var tabCharts: TextView
    private lateinit var tabDone: TextView
    private val expandedDone = HashSet<Int>()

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
        refreshBrokerSpinner("")
        etBroker.text.clear()
        etBroker.visibility = View.GONE
        etPrincipal.text.clear()
        formPrin = JSONArray()
        renderFormPrin()
        cbTds.isChecked = false
        etTdsTo.text.clear()
        setTdsDate(0L)
        pickedMillis = 0L
        pickedUntil = 0L
        btnUntil.text = "No end date"
        formTitle.text = "New interest credit"
        btnSave.text = "Save and set reminder"
    }

    override fun onResume() {
        super.onResume()
        if (::listBox.isInitialized) showList()
    }

    // every broker the user can pick: presets + ones typed earlier + ones already in the data
    private fun computeBrokerNames(): List<String> {
        val out = ArrayList<String>()
        fun add(n: String) {
            val c = n.trim()
            if (c.isNotEmpty() && out.none { Store.norm(it) == Store.norm(c) }) out.add(c)
        }
        for (p in brokerPresets) add(p)
        for (n in AppPrefs.names(this, "brokers")) add(n)
        val arr = Store.load(this)
        for (i in 0 until arr.length()) add(Store.brokerOf(arr.getJSONObject(i)))
        return out
    }

    private fun refreshBrokerSpinner(selected: String) {
        brokerNames = computeBrokerNames()
        val labels = ArrayList<String>()
        labels.add("Select broker")
        labels.addAll(brokerNames)
        labels.add("Other (type new name)")
        spBroker.adapter = ArrayAdapter(this, android.R.layout.simple_spinner_dropdown_item, labels)
        val idx = brokerNames.indexOfFirst { Store.norm(it) == Store.norm(selected) }
        spBroker.setSelection(
            if (selected.isEmpty()) 0 else if (idx >= 0) idx + 1 else brokerNames.size + 1
        )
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
        addTitleAndNav(header, "Interest Diary", 0)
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
        val bBackup = styledButton("Backup", false, 12f)
        val bRestore = styledButton("Restore", false, 12f)
        for (b in listOf(bSms, bBackup, bRestore)) {
            b.minWidth = 0
            b.minimumWidth = 0
            b.setPadding(dp(4), b.paddingTop, dp(4), b.paddingBottom)
            val lp = LinearLayout.LayoutParams(0, WRAP, 1f)
            lp.marginStart = dp(2)
            lp.marginEnd = dp(2)
            tools.addView(b, lp)
        }
        if (!BuildConfig.SMS_ENABLED) bSms.visibility = View.GONE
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
        form.addGap(spBroker, 2)
        refreshBrokerSpinner("")
        etBroker = styledEdit("Broker name", InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS)
        form.addGap(etBroker, 6)
        etBroker.visibility = View.GONE
        spBroker.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(p: AdapterView<*>?, v: View?, pos: Int, id: Long) {
                etBroker.visibility = if (pos == brokerNames.size + 1) View.VISIBLE else View.GONE
            }

            override fun onNothingSelected(p: AdapterView<*>?) {}
        }
        etPrincipal = styledEdit("Principal invested (₹, optional)",
            InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL)
        form.addGap(etPrincipal, 10)
        form.addGap(label("Principal return dates (optional, can be several)", 13f, grey, false), 12)
        prinBox = LinearLayout(this)
        prinBox.orientation = LinearLayout.VERTICAL
        form.addGap(prinBox, 2)
        val btnAddPrin = styledButton("+  Add principal return date", false, 14f)
        form.addGap(btnAddPrin, 6)
        form.addGap(label("TDS form (optional)", 13f, grey, false), 16)
        cbTds = CheckBox(this)
        cbTds.text = "TDS form submitted"
        cbTds.textSize = 15f
        form.addView(cbTds)
        etTdsTo = styledEdit("Submit to (email id or website)",
            InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI)
        form.addGap(etTdsTo, 6)
        btnTds = styledButton("TDS reminder: none", false, 14f)
        form.addGap(btnTds, 8)
        btnTdsClear = actionLabel("✕ clear reminder", red) { setTdsDate(0L) }
        form.addView(btnTdsClear)
        btnTds.setOnClickListener {
            val base = Calendar.getInstance()
            if (pickedTds != 0L) base.timeInMillis = pickedTds
            DatePickerDialog(this, { _, y, m, d ->
                val cal = Calendar.getInstance()
                cal.set(y, m, d, 9, 0, 0)
                cal.set(Calendar.MILLISECOND, 0)
                setTdsDate(cal.timeInMillis)
            }, base.get(Calendar.YEAR), base.get(Calendar.MONTH), base.get(Calendar.DAY_OF_MONTH)).show()
        }
        btnAddPrin.setOnClickListener {
            val total = etPrincipal.text.toString().replace(",", "").toDoubleOrNull() ?: 0.0
            var left = total
            for (i in 0 until formPrin.length()) {
                left -= formPrin.getJSONObject(i).optString("amt").replace(",", "").toDoubleOrNull() ?: 0.0
            }
            addInstallmentDialog(if (left > 0.004) trimNum(left) else "") { date, amt ->
                val l = JSONArray()
                for (i in 0 until formPrin.length()) l.put(formPrin.getJSONObject(i))
                l.put(JSONObject().put("date", date).put("amt", amt).put("got", 0L))
                formPrin = sortedPrin(l)
                renderFormPrin()
            }
        }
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
        tabCharts = label("Charts", 14f, navy, true)
        tabDone = label("Completed", 14f, navy, true)
        for (t in listOf(tabCredits, tabMonthly, tabCharts, tabDone)) {
            t.textSize = 13f
            t.gravity = Gravity.CENTER
            t.setPadding(dp(8), dp(10), dp(8), dp(10))
        }
        tabs.addView(tabCredits, LinearLayout.LayoutParams(0, WRAP, 1f))
        tabs.addView(tabMonthly, LinearLayout.LayoutParams(0, WRAP, 1f))
        tabs.addView(tabCharts, LinearLayout.LayoutParams(0, WRAP, 1f))
        tabs.addView(tabDone, LinearLayout.LayoutParams(0, WRAP, 1f))
        content.addGap(tabs, 10)
        tabCredits.setOnClickListener { viewMode = 0; showList() }
        tabMonthly.setOnClickListener { viewMode = 1; showList() }
        tabCharts.setOnClickListener { viewMode = 2; showList() }
        tabDone.setOnClickListener { viewMode = 3; showList() }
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
        bSms.setOnClickListener { checkSms() }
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
        var broker = when {
            sel == 0 -> ""
            sel <= brokerNames.size -> brokerNames[sel - 1]
            else -> etBroker.text.toString().trim()
        }
        if (sel > brokerNames.size && broker.isEmpty()) {
            Toast.makeText(this, "Type the broker name", Toast.LENGTH_SHORT).show()
            return
        }
        if (broker.isNotEmpty()) {
            // a newly typed broker joins the dropdown for next time
            broker = brokerNames.firstOrNull { Store.norm(it) == Store.norm(broker) } ?: broker
            AppPrefs.addName(this, "brokers", broker)
        }
        val scheduled = (0 until formPrin.length()).sumOf {
            formPrin.getJSONObject(it).optString("amt").replace(",", "").toDoubleOrNull() ?: 0.0
        }
        val principalNum = principal.replace(",", "").toDoubleOrNull() ?: 0.0
        if (formPrin.length() > 0 && principalNum > 0 && scheduled > principalNum + 0.01) {
            Toast.makeText(this, "Return dates add up to more than the principal", Toast.LENGTH_LONG).show()
            return
        }
        val principalFinal = if (principal.isEmpty() && scheduled > 0) trimNum(scheduled) else principal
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
                        .put("principal", principalFinal)
                        .put("prin", formPrin)
                        .put("tds", if (cbTds.isChecked) "Y" else "N")
                        .put("tdsTo", etTdsTo.text.toString().trim())
                        .put("tdsRemind", pickedTds)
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
                .put("principal", principalFinal)
                .put("prin", formPrin)
                .put("tds", if (cbTds.isChecked) "Y" else "N")
                .put("tdsTo", etTdsTo.text.toString().trim())
                .put("tdsRemind", pickedTds)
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
        formPrin = JSONArray(Store.prinList(o).toString())
        renderFormPrin()
        cbTds.isChecked = Store.tdsDone(o)
        etTdsTo.setText(Store.tdsToOf(o))
        setTdsDate(Store.tdsRemindOf(o))
        refreshBrokerSpinner(Store.brokerOf(o))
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
        val box = LinearLayout(this)
        box.orientation = LinearLayout.VERTICAL
        box.setPadding(dp(20), dp(8), dp(20), dp(0))
        box.addView(label(o.optString("person") + "  -  due " + fmt.format(due), 14f, dark, false))
        box.addGap(label("Amount received (change it if this month was different)", 12f, grey, false), 10)
        val et = styledEdit("Amount received (₹)",
            InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL)
        et.setText(o.optString("amount"))
        box.addGap(et, 4)
        AlertDialog.Builder(this)
            .setTitle("Mark as received?")
            .setView(box)
            .setPositiveButton("Yes, received") { _, _ ->
                val amt = et.text.toString().replace(",", "").trim()
                if (amt.isNotEmpty() && amt.toDoubleOrNull() == null) {
                    Toast.makeText(this, "Amount is not a number", Toast.LENGTH_SHORT).show()
                } else {
                    val df = SimpleDateFormat("dd MMM", Locale.US)
                    Store.update(this, o.getInt("id")) { item ->
                        Store.markPaidAmt(item, due, amt)
                        item.put("lastMatch", "Marked manually on " + df.format(System.currentTimeMillis()))
                    }
                    showList()
                }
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

    private fun sortedPrin(l: JSONArray): JSONArray {
        val items = (0 until l.length()).map { l.getJSONObject(it) }.sortedBy { it.optLong("date") }
        val fresh = JSONArray()
        for (e in items) fresh.put(e)
        return fresh
    }

    private fun setTdsDate(ms: Long) {
        pickedTds = ms
        btnTds.text = if (ms == 0L) "TDS reminder: none (tap to pick a date)"
        else "TDS reminder: " + SimpleDateFormat("dd-MM-yyyy", Locale.US).format(ms)
        btnTdsClear.visibility = if (ms == 0L) View.GONE else View.VISIBLE
    }

    private fun renderFormPrin() {
        prinBox.removeAllViews()
        val fmt = SimpleDateFormat("dd-MM-yyyy", Locale.US)
        for (i in 0 until formPrin.length()) {
            val e = formPrin.getJSONObject(i)
            val got = e.optLong("got", 0L) > 0L
            val row = LinearLayout(this)
            row.orientation = LinearLayout.HORIZONTAL
            row.gravity = Gravity.CENTER_VERTICAL
            val txt = fmt.format(e.optLong("date")) + "   " + moneyText(e.optString("amt")) +
                (if (got) "   ✓ received" else "")
            row.addView(label(txt, 14f, dark, false), LinearLayout.LayoutParams(0, WRAP, 1f))
            if (!got) {
                val x = actionLabel("✕", red) {
                    val l = JSONArray()
                    for (k in 0 until formPrin.length()) if (k != i) l.put(formPrin.getJSONObject(k))
                    formPrin = l
                    renderFormPrin()
                }
                row.addView(x)
            }
            prinBox.addGap(row, 4)
        }
    }

    // asks for a return date (any date, it is a plan) and an amount
    private fun addInstallmentDialog(prefill: String, onAdd: (Long, String) -> Unit) {
        var pickedDate = 0L
        val fmt = SimpleDateFormat("dd-MM-yyyy", Locale.US)
        val box = LinearLayout(this)
        box.orientation = LinearLayout.VERTICAL
        box.setPadding(dp(20), dp(8), dp(20), dp(0))
        val etAmt = styledEdit("Amount to be returned (₹)",
            InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL)
        etAmt.setText(prefill)
        box.addGap(etAmt, 8)
        val bDate = styledButton("Pick return date", false, 14f)
        box.addGap(bDate, 10)
        bDate.setOnClickListener {
            val c = Calendar.getInstance()
            if (pickedDate != 0L) c.timeInMillis = pickedDate
            DatePickerDialog(this, { _, y, m, d ->
                val cal = Calendar.getInstance()
                cal.set(y, m, d, 9, 0, 0)
                cal.set(Calendar.MILLISECOND, 0)
                pickedDate = cal.timeInMillis
                bDate.text = "Date: " + fmt.format(pickedDate)
            }, c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH)).show()
        }
        AlertDialog.Builder(this)
            .setTitle("Principal return date")
            .setView(box)
            .setPositiveButton("Add") { _, _ ->
                val amt = etAmt.text.toString().replace(",", "").trim()
                if ((amt.toDoubleOrNull() ?: 0.0) <= 0.0 || pickedDate == 0L) {
                    Toast.makeText(this, "Enter amount and pick a date", Toast.LENGTH_LONG).show()
                } else onAdd(pickedDate, amt)
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    // card button: shows every return date; tap one to mark received / undo / delete
    private fun principalDialog(id: Int) {
        val o = Store.find(this, id) ?: return
        val list = Store.prinList(o)
        val now = System.currentTimeMillis()
        val fmt = SimpleDateFormat("dd MMM yyyy", Locale.US)
        val purple = Color.parseColor("#6D28D9")

        val box = LinearLayout(this)
        box.orientation = LinearLayout.VERTICAL
        box.setPadding(dp(20), dp(8), dp(20), dp(0))
        val invested = Store.principalNum(o)
        if (invested > 0) box.addView(label("Principal invested: " + money(invested), 14f, dark, true))
        box.addView(label("Returned so far: " + money(Store.prinAmtOf(o)), 14f, green, true))
        val pending = Store.prinScheduled(o) - Store.prinAmtOf(o)
        if (pending > 0.004) box.addView(label("Still to come: " + money(pending), 14f, purple, true))
        if (list.length() == 0) {
            box.addGap(label("No return dates yet. Tap 'Add return date'.", 13f, grey, false), 10)
        }
        var dlg: AlertDialog? = null
        fun addRow(i: Int) {
            val e = list.getJSONObject(i)
            val got = e.optLong("got", 0L)
            val date = e.optLong("date")
            val status = when {
                got > 0 -> "✓ received " + SimpleDateFormat("dd MMM", Locale.US).format(got)
                date > Store.endOfDay(now) -> "upcoming"
                else -> "not received"
            }
            val color = when {
                got > 0 -> green
                date > Store.endOfDay(now) -> navy
                else -> red
            }
            val row = LinearLayout(this)
            row.orientation = LinearLayout.HORIZONTAL
            row.setPadding(0, dp(10), 0, dp(10))
            row.addView(
                label(fmt.format(date) + "   " + moneyText(e.optString("amt")), 14f, dark, false),
                LinearLayout.LayoutParams(0, WRAP, 1f)
            )
            row.addView(label(status, 13f, color, true))
            row.setOnClickListener {
                dlg?.dismiss()
                installmentActions(id, i)
            }
            box.addGap(row, 2)
        }
        // not received first; the received ones sit below as history
        for (i in 0 until list.length()) if (list.getJSONObject(i).optLong("got", 0L) <= 0L) addRow(i)
        var anyGot = false
        for (i in 0 until list.length()) {
            if (list.getJSONObject(i).optLong("got", 0L) > 0L) {
                if (!anyGot) box.addGap(label("Received (history)", 12f, grey, true), 12)
                anyGot = true
                addRow(i)
            }
        }
        val scrollBox = ScrollView(this)
        scrollBox.addView(box)
        val built = AlertDialog.Builder(this)
            .setTitle("Principal - " + o.optString("person"))
            .setView(scrollBox)
            .setPositiveButton("Add return date") { _, _ ->
                val left = Store.principalNum(o) - Store.prinScheduled(o)
                addInstallmentDialog(if (left > 0.004) trimNum(left) else "") { date, amt ->
                    Store.update(this, id) { item -> Store.addPrin(item, date, amt) }
                    showList()
                    principalDialog(id)
                }
            }
            .setNegativeButton("Close", null)
            .create()
        dlg = built
        built.show()
    }

    private fun installmentActions(id: Int, idx: Int) {
        val o = Store.find(this, id) ?: return
        val e = Store.prinList(o).optJSONObject(idx) ?: return
        val got = e.optLong("got", 0L)
        val opts = arrayOf(if (got > 0) "Undo received" else "Mark received", "Delete this return date")
        AlertDialog.Builder(this)
            .setTitle(moneyText(e.optString("amt")) + " - " +
                SimpleDateFormat("dd MMM yyyy", Locale.US).format(e.optLong("date")))
            .setItems(opts) { _, which ->
                if (which == 0 && got <= 0) {
                    receivePrincipalDialog(id, idx)
                } else {
                    if (which == 0) {
                        Store.update(this, id) { item ->
                            Store.prinList(item).getJSONObject(idx).put("got", 0L)
                        }
                    } else {
                        Store.update(this, id) { item -> Store.removePrin(item, idx) }
                    }
                    showList()
                    principalDialog(id)
                }
            }
            .setNegativeButton("Cancel") { _, _ -> principalDialog(id) }
            .show()
    }

    // one place to record a principal return: amount (prefilled) and date (today by default)
    private fun receivePrincipalDialog(id: Int, idx: Int) {
        val o = Store.find(this, id) ?: return
        val e = Store.prinList(o).optJSONObject(idx) ?: return
        val due = e.optLong("date")
        if (!Store.canMarkPaid(due, System.currentTimeMillis())) {
            Toast.makeText(this, "Not due yet - mark it on or after the return date", Toast.LENGTH_LONG).show()
            return
        }
        var pickedDate = Store.startOfDay(System.currentTimeMillis()) + 12L * 3600000L
        val fmt = SimpleDateFormat("dd-MM-yyyy", Locale.US)
        val box = LinearLayout(this)
        box.orientation = LinearLayout.VERTICAL
        box.setPadding(dp(20), dp(8), dp(20), dp(0))
        box.addView(label(o.optString("person") + "  -  due " +
            SimpleDateFormat("dd MMM yyyy", Locale.US).format(due), 14f, dark, false))
        val etAmt = styledEdit("Principal received (₹)",
            InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL)
        etAmt.setText(e.optString("amt"))
        box.addGap(etAmt, 10)
        val bDate = styledButton("Received on: today", false, 14f)
        box.addGap(bDate, 10)
        bDate.setOnClickListener {
            val c = Calendar.getInstance()
            c.timeInMillis = pickedDate
            val dlg = DatePickerDialog(this, { _, y, m, d ->
                val cal = Calendar.getInstance()
                cal.set(y, m, d, 12, 0, 0)
                cal.set(Calendar.MILLISECOND, 0)
                pickedDate = cal.timeInMillis
                bDate.text = "Received on: " + fmt.format(pickedDate)
            }, c.get(Calendar.YEAR), c.get(Calendar.MONTH), c.get(Calendar.DAY_OF_MONTH))
            dlg.datePicker.maxDate = System.currentTimeMillis()      // not a future date
            dlg.show()
        }
        AlertDialog.Builder(this)
            .setTitle("Principal received?")
            .setView(box)
            .setPositiveButton("Yes, received") { _, _ ->
                val amt = etAmt.text.toString().replace(",", "").trim()
                if ((amt.toDoubleOrNull() ?: 0.0) <= 0.0) {
                    Toast.makeText(this, "Enter the amount received", Toast.LENGTH_LONG).show()
                } else {
                    val df = SimpleDateFormat("dd MMM", Locale.US)
                    Store.update(this, id) { item ->
                        val x = Store.prinList(item).getJSONObject(idx)
                        x.put("amt", amt)
                        x.put("got", pickedDate)
                        item.put("lastMatch", "Principal marked manually on " + df.format(System.currentTimeMillis()))
                    }
                    showList()
                }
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
            showSmsDisclosure()
            return
        }
        scanSms()
    }

    // Google Play "prominent disclosure": say what is read and why, and get a clear yes,
    // before Android's own permission prompt appears.
    private fun showSmsDisclosure() {
        AlertDialog.Builder(this)
            .setTitle("Allow Money Diary to read bank SMS?")
            .setMessage(
                "Money Diary reads your SMS messages, including new messages as they arrive " +
                    "and while the app is closed, to find bank credit alerts and mark your " +
                    "interest and principal as received.\n\n" +
                    "Messages are checked on this phone only. They are not uploaded, shared " +
                    "or sold. The app keeps only the bank's sender name and the date of a " +
                    "matching credit.\n\n" +
                    "You can say no and mark credits by hand."
            )
            .setPositiveButton("I agree") { _, _ ->
                requestPermissions(
                    arrayOf(Manifest.permission.READ_SMS, Manifest.permission.RECEIVE_SMS), 2
                )
            }
            .setNegativeButton("No thanks", null)
            .setNeutralButton("Privacy policy") { _, _ ->
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(BuildConfig.PRIVACY_URL)))
            }
            .show()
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
            .setTitle("SMS permission is off")
            .setMessage(
                "You can still mark credits by hand.\n\n" +
                    "To use Check SMS: tap 'Open app settings', then " +
                    "Permissions > SMS > Allow."
            )
            .setPositiveButton("Open app settings") { _, _ ->
                startActivity(
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
                        .setData(Uri.parse("package:" + packageName))
                )
            }
            .setNegativeButton("Close", null)
            .show()
    }

    // Looks at bank credit SMS of the last 45 days. A credit is marked received only when
    // the SMS amount is exactly the credit amount and the SMS date is near its due date.
    private fun scanSms() {
        val found: List<Store.Match> = try {
            Store.scanInbox(this, 45)
        } catch (e: Exception) {
            Toast.makeText(this, "Could not read SMS: " + e.message, Toast.LENGTH_LONG).show()
            return
        }
        if (found.isEmpty()) {
            Toast.makeText(this, "No matching bank credits found in the last 45 days", Toast.LENGTH_LONG).show()
        } else {
            AlertDialog.Builder(this)
                .setTitle("${found.size} credit(s) marked received")
                .setMessage(found.joinToString("\n") { "• " + it.text })
                .setPositiveButton("OK", null)
                .show()
        }
        showList()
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
            else -> Store.norm(b) == Store.norm(brokerFilter)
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
        val names = ArrayList<String>(computeBrokerNames())
        val hasNone = all.any { Store.brokerOf(it).isEmpty() }
        if (brokerFilter != "ALL" && !(brokerFilter == "NONE" && hasNone) &&
            names.none { Store.norm(it) == Store.norm(brokerFilter) }
        ) {
            brokerFilter = "ALL"
            Store.setFilter(this, "ALL")
        }
        fun countOf(pred: (JSONObject) -> Boolean) = all.count(pred)

        val chips = ArrayList<Pair<String, String>>()
        chips.add(Pair("All (" + all.size + ")", "ALL"))
        for (n in names) {
            val c = countOf { Store.norm(Store.brokerOf(it)) == Store.norm(n) }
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
        val all = listOf(tabCredits, tabMonthly, tabCharts, tabDone)
        for (i in all.indices) {
            val on = i == viewMode
            all[i].background = if (on) rounded(navy, 12) else rounded(Color.WHITE, 12, navy)
            all[i].setTextColor(if (on) Color.WHITE else navy)
        }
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
        if (viewMode == 1) {
            showMonthly(items, now)
            return
        }
        if (viewMode == 2) {
            showCharts(items, all, now)
            return
        }

        // interest due (or -1) and next unreceived principal date (or -1) for each credit
        if (viewMode == 3) {
            showCompleted(items, now)
            return
        }

        // interest due (or -1) and next unreceived principal date (or -1) for each credit
        val rows = items.map {
            Triple(it, Store.currentDue(it, startToday - 30L * DAY), Store.nextPrinDate(it))
        }
        fun key(r: Triple<JSONObject, Long, Long>): Long {
            val a = if (r.second > 0) r.second else Long.MAX_VALUE
            val b = if (r.third > 0) r.third else Long.MAX_VALUE
            return Math.min(a, b)
        }
        val upcoming = rows.filter { it.second > 0 || it.third > 0 }.sortedBy { key(it) }
        if (upcoming.isEmpty()) {
            listBox.addView(
                label("Everything here is completed. See the Completed tab for the history.", 15f, grey, false)
            )
        }
        for (row in upcoming) addCard(row.first, row.second, row.third, startToday)
    }

    // ---------- completed investments (interest and principal history) ----------

    private fun showCompleted(items: List<JSONObject>, now: Long) {
        val done = items.filter { Store.isClosed(it, now) }
            .sortedByDescending { Store.lastPaid(it) }
        if (done.isEmpty()) {
            listBox.addView(label("No completed investments yet. Once all interest and principal "
                + "is received, the credit moves here.", 15f, grey, false))
            return
        }
        for (o in done) addDoneCard(o)
    }

    private fun addDoneCard(o: JSONObject) {
        val id = o.getInt("id")
        val open = expandedDone.contains(id)
        val df = SimpleDateFormat("dd MMM yyyy", Locale.US)
        val paidList = o.optJSONArray("paid") ?: JSONArray()
        val prin = Store.prinList(o)
        val interestGot = Store.receivedTotal(o)
        val prinGot = Store.prinAmtOf(o)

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
        left.addView(label(o.optString("person"), 16f, dark, true))
        val b = Store.brokerOf(o)
        if (b.isNotEmpty()) left.addView(label(b, 12f, navy, true))
        left.addView(label(
            "Interest received " + money(interestGot) + " (" + paidList.length() + ")" +
                (if (prinGot > 0) "  •  Principal returned " + money(prinGot) else ""),
            12f, green, false
        ))
        head.addView(left, LinearLayout.LayoutParams(0, WRAP, 1f))
        head.addView(chip("Closed", green, Color.parseColor("#E3F4E5")))
        head.addView(label(if (open) "  ▾" else "  ▸", 16f, navy, true))
        card.addView(head, LinearLayout.LayoutParams(MATCH, WRAP))
        head.setOnClickListener {
            if (!expandedDone.remove(id)) expandedDone.add(id)
            showList()
        }

        if (open) {
            // every received interest and principal entry, oldest first
            class Ev(val t: Long, val kind: Int, val amt: Double, val idx: Int)
            val evs = ArrayList<Ev>()
            for (i in 0 until paidList.length()) {
                val t = paidList.optLong(i)
                evs.add(Ev(t, 0, Store.paidAmount(o, t), -1))
            }
            for (i in 0 until prin.length()) {
                val e = prin.getJSONObject(i)
                val g = e.optLong("got", 0L)
                if (g > 0) evs.add(Ev(g, 1, e.optString("amt").replace(",", "").toDoubleOrNull() ?: 0.0, i))
            }
            for (ev in evs.sortedBy { it.t }) {
                val line = LinearLayout(this)
                line.orientation = LinearLayout.HORIZONTAL
                line.setPadding(0, dp(8), 0, dp(2))
                line.addView(
                    label(df.format(ev.t) + "   " + (if (ev.kind == 0) "Interest" else "Principal"),
                        13f, dark, false),
                    LinearLayout.LayoutParams(0, WRAP, 1f)
                )
                line.addView(label(money(ev.amt), 13f, if (ev.kind == 0) green else purple, true))
                card.addView(line, LinearLayout.LayoutParams(MATCH, WRAP))
                line.setOnClickListener {
                    if (ev.kind == 0) confirmUndoPaid(o, ev.t) else installmentActions(id, ev.idx)
                }
            }
            card.addGap(label("Tap a row to undo it (the credit becomes active again).", 11f, grey, false), 8)
            val acts = LinearLayout(this)
            acts.orientation = LinearLayout.HORIZONTAL
            acts.addView(actionLabel("Edit", navy) { startEdit(o) }, LinearLayout.LayoutParams(0, WRAP, 1f))
            acts.addView(actionLabel("Delete", red) { confirmDelete(o) }, LinearLayout.LayoutParams(0, WRAP, 1f))
            card.addView(acts, LinearLayout.LayoutParams(MATCH, WRAP))
        }
        listBox.addGap(card, 10)
    }

    // ---------- charts ----------

    private fun chartCard(title: String, sub: String, v: View): LinearLayout {
        val card = LinearLayout(this)
        card.orientation = LinearLayout.VERTICAL
        card.background = rounded(Color.WHITE, 18)
        card.elevation = dp(2).toFloat()
        card.setPadding(dp(14), dp(12), dp(14), dp(12))
        card.addView(label(title, 16f, dark, true))
        if (sub.isNotEmpty()) card.addView(label(sub, 12f, grey, false))
        card.addGap(v, 10)
        return card
    }

    private fun showCharts(items: List<JSONObject>, all: List<JSONObject>, now: Long) {
        // 1) principal invested by broker (all brokers, ignores the filter)
        val byBroker = LinkedHashMap<String, Double>()
        val shown = HashMap<String, String>()           // normalised key -> name shown
        var invested = 0.0
        for (o in all) {
            // money still invested = principal minus what already came back (closed ones drop out)
            val p = if (Store.isClosed(o, now)) 0.0
            else Math.max(0.0, Store.principalNum(o) - Store.prinAmtOf(o))
            if (p > 0) {
                val raw = Store.brokerOf(o)
                val k = if (raw.isEmpty()) "-" else Store.norm(raw)
                val name = shown.getOrPut(k) { if (raw.isEmpty()) "Not set" else raw }
                byBroker[name] = (byBroker[name] ?: 0.0) + p
                invested += p
            }
        }
        val returned = all.sumOf { Store.prinAmtOf(it) }
        val toCome = all.sumOf { Math.max(0.0, Store.prinScheduled(it) - Store.prinAmtOf(it)) }
        val sorted = byBroker.entries.sortedByDescending { it.value }
        val hb = HBarChartView(this)
        hb.labels = sorted.map { it.key }
        hb.values = sorted.map { it.value }.toDoubleArray()
        if (sorted.isEmpty()) {
            listBox.addGap(
                chartCard("Principal invested", "No active principal. Add a principal amount to a credit.",
                    label("No principal entered yet.", 13f, grey, false)), 4
            )
        } else {
            listBox.addGap(
                chartCard(
                    "Principal still invested, by broker",
                    "Now " + money(invested) + "  •  already returned " + money(returned) +
                        "  •  to come " + money(toCome),
                    hb
                ), 4
            )
        }

        // 2) interest, next 12 months   3) principal returns, next 12 months
        val curKey = monthKey(now)
        val first = Calendar.getInstance()
        first.timeInMillis = Store.startOfDay(now)
        first.set(Calendar.DAY_OF_MONTH, 1)
        val firstMs = first.timeInMillis
        val last = Calendar.getInstance()
        last.timeInMillis = firstMs
        last.add(Calendar.MONTH, 12)
        val lastMs = last.timeInMillis - 1
        val names = ArrayList<String>()
        val mf = SimpleDateFormat("MMM", Locale.US)
        val cc = Calendar.getInstance()
        cc.timeInMillis = firstMs
        for (k in 0 until 12) {
            names.add(mf.format(cc.time))
            cc.add(Calendar.MONTH, 1)
        }
        val ia = DoubleArray(12)
        val ib = DoubleArray(12)
        val pa = DoubleArray(12)
        val pb = DoubleArray(12)
        for (o in items) {
            for (t in Store.occurrencesBetween(o, firstMs, lastMs)) {
                val idx = monthKey(t) - curKey
                if (idx !in 0..11) continue
                if (Store.isPaid(o, t)) ia[idx] += Store.paidAmount(o, t)
                else ib[idx] += o.optString("amount").replace(",", "").toDoubleOrNull() ?: 0.0
            }
            val pl = Store.prinList(o)
            for (k in 0 until pl.length()) {
                val e = pl.getJSONObject(k)
                val got = e.optLong("got", 0L)
                val amt = e.optString("amt").replace(",", "").toDoubleOrNull() ?: 0.0
                if (got > 0) continue                      // received ones live in Completed / history
                val at = Math.max(e.optLong("date"), firstMs)   // overdue shows this month
                val idx = monthKey(at) - curKey
                if (idx !in 0..11) continue
                pb[idx] += amt
            }
        }
        val bar1 = BarChartView(this)
        bar1.labels = names
        bar1.a = ia
        bar1.b = ib
        bar1.colorA = green
        bar1.colorB = blue
        listBox.addGap(
            chartCard(
                "Interest - next 12 months",
                "Expected " + money(ia.sum() + ib.sum()) + "  (green = received, blue = still to come)",
                bar1
            ), 12
        )
        val bar2 = BarChartView(this)
        bar2.labels = names
        bar2.a = pa
        bar2.b = pb
        bar2.colorA = green
        bar2.colorB = purple
        listBox.addGap(
            chartCard(
                "Principal still to come - next 12 months",
                "Only what is not received yet (overdue shows in this month)",
                bar2
            ), 12
        )
        listBox.addGap(label("Interest and principal charts follow the broker filter above.", 11f, grey, false), 8)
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
            val pl = Store.prinList(o)
            for (k in 0 until pl.length()) {
                val e = pl.getJSONObject(k)
                val got = e.optLong("got", 0L)
                val amt = e.optString("amt").replace(",", "").toDoubleOrNull() ?: 0.0
                val at = if (got > 0) got else e.optLong("date")
                months.getOrPut(monthKey(at)) { ArrayList() }.add(MonthRow(o, at, 1, got > 0, amt))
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
        val prin = rows.filter { it.kind == 1 && it.paid }.sumOf { it.amt }
        val prinDue = rows.filter { it.kind == 1 && !it.paid }.sumOf { it.amt }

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
        if (prinDue > 0) left.addView(label("Principal to come " + money(prinDue), 12f, Color.parseColor("#6D28D9"), false))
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
                    r.kind == 1 && r.paid -> chip("Principal returned", Color.parseColor("#6D28D9"), Color.parseColor("#EFE9FD"))
                    r.kind == 1 && r.t > today -> chip("Principal upcoming", navy, Color.parseColor("#E6F0FA"))
                    r.kind == 1 -> chip("Principal not received", red, Color.parseColor("#FDE8E8"))
                    r.paid -> chip("Received", green, Color.parseColor("#E3F4E5"))
                    r.t > today -> chip("Upcoming", navy, Color.parseColor("#E6F0FA"))
                    else -> chip("Not received", red, Color.parseColor("#FDE8E8"))
                }
                right.addGap(st, 4)
                line.addView(right)
                card.addView(line, LinearLayout.LayoutParams(MATCH, WRAP))

                if (r.kind == 1) {
                    line.setOnClickListener { principalDialog(r.o.getInt("id")) }
                }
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
            card.addGap(label("Tap a row to mark it received, or undo (principal rows open the principal list).", 11f, grey, false), 8)
        }
        listBox.addGap(card, 10)
    }

    // opens an email id in the mail app, or a website in the browser
    private fun openTarget(text: String) {
        val t = text.trim()
        val i = if (t.contains("@") && !t.contains("/")) {
            Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:$t"))
        } else {
            Intent(Intent.ACTION_VIEW, Uri.parse(if (t.startsWith("http")) t else "https://$t"))
        }
        try {
            startActivity(i)
        } catch (e: Exception) {
            Toast.makeText(this, "No app found to open that", Toast.LENGTH_SHORT).show()
        }
    }

    private fun addCard(o: JSONObject, due: Long, prinNext: Long, startToday: Long) {
        val fmt = SimpleDateFormat("EEE, dd MMM yyyy", Locale.US)
        val dateMillis = if (due > 0) due else if (prinNext > 0) prinNext else Store.anchorOf(o)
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
        val invested = Store.principalNum(o)
        val prinGot = Store.prinAmtOf(o)
        if (Store.prinList(o).length() > 0 || invested > 0) {
            var pt = "Principal " + (if (invested > 0) money(invested) else "") +
                "  •  returned " + money(prinGot)
            val left = Store.prinScheduled(o) - prinGot
            if (left > 0.004) pt += "  •  to come " + money(left)
            mid.addView(label(pt, 12f, Color.parseColor("#6D28D9"), true))
        }
        val got = Store.receivedTotal(o)
        if (got > 0) mid.addView(label("Interest received so far: " + money(got), 12f, green, false))
        val tdsTo = Store.tdsToOf(o)
        if (tdsTo.isNotEmpty()) {
            val link = label("TDS form to: $tdsTo", 12f, blue, true)
            link.setOnClickListener { openTarget(tdsTo) }
            mid.addView(link)
        }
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
        } else if (prinNext > 0) {
            chip("Interest received", green, Color.parseColor("#E3F4E5"))
        } else chip("Received", green, Color.parseColor("#E3F4E5"))
        chips.addView(statusChip)

        if (prinNext > 0) {
            val d = Math.floorDiv(prinNext - startToday, DAY).toInt()
            val txt = when {
                d < 0 -> "Principal overdue " + (-d) + "d"
                d == 0 -> "Principal due today"
                else -> "Principal in $d days"
            }
            val pc = chip(txt, Color.parseColor("#6D28D9"), Color.parseColor("#EFE9FD"))
            val pcLp = LinearLayout.LayoutParams(WRAP, WRAP)
            pcLp.marginStart = dp(8)
            chips.addView(pc, pcLp)
        }

        if (rep > 0) {
            val rc = chip("↻ " + repeatShort[rep], Color.parseColor("#6D28D9"), Color.parseColor("#EFE9FD"))
            val rcLp = LinearLayout.LayoutParams(WRAP, WRAP)
            rcLp.marginStart = dp(8)
            chips.addView(rc, rcLp)
        }
        val tdsLp = LinearLayout.LayoutParams(WRAP, WRAP)
        tdsLp.marginStart = dp(8)
        if (Store.tdsDone(o)) {
            chips.addView(chip("TDS ✓", green, Color.parseColor("#E3F4E5")), tdsLp)
        } else {
            chips.addView(chip("TDS pending", Color.parseColor("#92400E"), Color.parseColor("#FFF4D6")), tdsLp)
        }
        card.addGap(chips, 12)

        // first row: mark received / undo, principal received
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
            actionLabel(if (Store.lastPaid(o) > 0) "Undo interest" else "", navy) {
                val t = Store.lastPaid(o)
                if (t > 0) confirmUndoPaid(o, t)
            }
        }
        actions.addView(first, LinearLayout.LayoutParams(0, WRAP, 1f))
        val dueIdx = Store.duePrin(o, Store.endOfDay(System.currentTimeMillis()))
        val prinAction = if (dueIdx.isNotEmpty()) {
            actionLabel("✓ Principal received", Color.parseColor("#6D28D9")) {
                receivePrincipalDialog(o.getInt("id"), dueIdx[0])
            }
        } else {
            actionLabel("Principal", Color.parseColor("#6D28D9")) { principalDialog(o.getInt("id")) }
        }
        actions.addView(prinAction, LinearLayout.LayoutParams(0, WRAP, 1f))
        card.addGap(actions, 4)

        val actions2 = LinearLayout(this)
        actions2.orientation = LinearLayout.HORIZONTAL
        actions2.addView(actionLabel("Edit", navy) { startEdit(o) }, LinearLayout.LayoutParams(0, WRAP, 1f))
        actions2.addView(
            actionLabel(if (Store.tdsDone(o)) "TDS: undo" else "TDS: done", navy) {
                Store.update(this, o.getInt("id")) { item ->
                    item.put("tds", if (Store.tdsDone(item)) "N" else "Y")
                }
                showList()
            },
            LinearLayout.LayoutParams(0, WRAP, 1f)
        )
        actions2.addView(actionLabel("Delete", red) { confirmDelete(o) }, LinearLayout.LayoutParams(0, WRAP, 1f))
        card.addView(actions2, LinearLayout.LayoutParams(MATCH, WRAP))

        listBox.addGap(card, 10)
    }
}
