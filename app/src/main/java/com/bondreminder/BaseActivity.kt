package com.bondreminder

import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import org.json.JSONArray
import java.text.NumberFormat
import java.util.Locale

// Small settings kept in their own file; it never touches the credit / debit data.
object AppPrefs {
    private const val PREF = "settings"

    private fun p(ctx: Context) = ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE)

    fun lockEnabled(ctx: Context): Boolean = p(ctx).getBoolean("lock", false)
    fun setLock(ctx: Context, v: Boolean) = p(ctx).edit().putBoolean("lock", v).apply()

    fun salary(ctx: Context): String = p(ctx).getString("salary", "") ?: ""
    fun setSalary(ctx: Context, v: String) = p(ctx).edit().putString("salary", v).apply()

    // user-added names (brokers, debit categories) so they stay in the dropdown
    fun names(ctx: Context, key: String): List<String> {
        val arr = JSONArray(p(ctx).getString(key, "[]"))
        return (0 until arr.length()).map { arr.getString(it) }
    }

    fun addName(ctx: Context, key: String, name: String) {
        val clean = name.trim()
        if (clean.isEmpty()) return
        val cur = names(ctx, key)
        if (cur.any { it.equals(clean, ignoreCase = true) }) return
        val arr = JSONArray()
        for (n in cur) arr.put(n)
        arr.put(clean)
        p(ctx).edit().putString(key, arr.toString()).apply()
    }
}

open class BaseActivity : AppCompatActivity() {

    protected val navyDark = Color.parseColor("#0F3D62")
    protected val blue = Color.parseColor("#1B6CA8")
    protected val navy = Color.parseColor("#1F4E79")
    protected val green = Color.parseColor("#2E7D32")
    protected val red = Color.parseColor("#C62828")
    protected val grey = Color.parseColor("#6B7280")
    protected val dark = Color.parseColor("#111827")
    protected val pageBg = Color.parseColor("#F3F5F9")
    protected val purple = Color.parseColor("#6D28D9")
    protected val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
    protected val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT
    protected val DAY = 86400000L

    // ---------- small helpers ----------

    protected fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    // Android 15+ draws apps behind the status and navigation bars. Keep the header text
    // below the status bar, and the page above the navigation bar and keyboard.
    protected fun applyInsets(root: View, header: View) {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val bars = WindowCompat.getInsetsController(window, window.decorView)
        bars.isAppearanceLightStatusBars = false
        bars.isAppearanceLightNavigationBars = true
        val top = header.paddingTop
        ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->
            val s = insets.getInsets(
                WindowInsetsCompat.Type.systemBars() or
                    WindowInsetsCompat.Type.displayCutout() or
                    WindowInsetsCompat.Type.ime()
            )
            header.setPadding(header.paddingLeft, top + s.top, header.paddingRight, header.paddingBottom)
            v.setPadding(s.left, 0, s.right, s.bottom)
            WindowInsetsCompat.CONSUMED
        }
        ViewCompat.requestApplyInsets(root)
    }

    protected fun rounded(fill: Int, radius: Int, stroke: Int? = null): GradientDrawable {
        val g = GradientDrawable()
        g.setColor(fill)
        g.cornerRadius = dp(radius).toFloat()
        if (stroke != null) g.setStroke(dp(1), stroke)
        return g
    }

    protected fun circle(color: Int): GradientDrawable {
        val g = GradientDrawable()
        g.shape = GradientDrawable.OVAL
        g.setColor(color)
        return g
    }

    protected fun LinearLayout.addGap(view: View, top: Int) {
        val p = LinearLayout.LayoutParams(MATCH, WRAP)
        p.topMargin = dp(top)
        addView(view, p)
    }

    protected fun label(text: String, size: Float, color: Int, bold: Boolean): TextView {
        val t = TextView(this)
        t.text = text
        t.textSize = size
        t.setTextColor(color)
        if (bold) t.setTypeface(null, Typeface.BOLD)
        return t
    }

    protected fun chip(text: String, fg: Int, bg: Int): TextView {
        val t = label(text, 12f, fg, true)
        t.background = rounded(bg, 20)
        t.setPadding(dp(10), dp(4), dp(10), dp(4))
        return t
    }

    protected fun styledEdit(hintText: String, type: Int): EditText {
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

    protected fun styledButton(text: String, primary: Boolean, size: Float = 16f): Button {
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

    protected fun money(v: Double): String {
        val nf = NumberFormat.getNumberInstance(Locale.forLanguageTag("en-IN"))
        nf.maximumFractionDigits = 2
        return "₹" + nf.format(v)
    }

    protected fun moneyText(raw: String): String {
        val v = raw.replace(",", "").toDoubleOrNull()
        return if (v == null) "₹$raw" else money(v)
    }

    protected fun trimNum(v: Double): String =
        if (Math.abs(v - Math.round(v)) < 0.005) Math.round(v).toString()
        else String.format(Locale.US, "%.2f", v)

    protected fun statTile(title: String): Pair<LinearLayout, TextView> {
        val tile = LinearLayout(this)
        tile.orientation = LinearLayout.VERTICAL
        tile.background = rounded(Color.argb(45, 255, 255, 255), 16)
        tile.setPadding(dp(12), dp(8), dp(12), dp(8))
        tile.addView(label(title, 12f, Color.parseColor("#CCE0F5"), false))
        val value = label("₹0", 18f, Color.WHITE, true)
        tile.addView(value)
        return Pair(tile, value)
    }

    protected fun actionLabel(text: String, color: Int, onClick: () -> Unit): TextView {
        val t = label(text, 14f, color, true)
        t.gravity = Gravity.CENTER
        t.setPadding(dp(4), dp(10), dp(4), dp(6))
        t.setOnClickListener { onClick() }
        return t
    }

    // title row with the settings icon, then the two diary pills
    // current: 0 = Interest Diary, 1 = Debit Diary
    protected fun addTitleAndNav(header: LinearLayout, title: String, current: Int) {
        val top = LinearLayout(this)
        top.orientation = LinearLayout.HORIZONTAL
        top.gravity = Gravity.CENTER_VERTICAL
        top.addView(label(title, 26f, Color.WHITE, true), LinearLayout.LayoutParams(0, WRAP, 1f))
        val gear = label("⚙", 24f, Color.WHITE, false)
        gear.setPadding(dp(10), dp(4), dp(4), dp(4))
        gear.setOnClickListener { showSettings() }
        top.addView(gear)
        header.addView(top, LinearLayout.LayoutParams(MATCH, WRAP))

        val nav = LinearLayout(this)
        nav.orientation = LinearLayout.HORIZONTAL
        val names = arrayOf("Interest Diary", "Debit Diary")
        for (i in 0..1) {
            val on = i == current
            val t = label(names[i], 13f, if (on) navyDark else Color.WHITE, true)
            t.gravity = Gravity.CENTER
            t.setPadding(dp(8), dp(8), dp(8), dp(8))
            t.background = if (on) rounded(Color.WHITE, 20) else rounded(Color.argb(45, 255, 255, 255), 20)
            val lp = LinearLayout.LayoutParams(0, WRAP, 1f)
            lp.marginEnd = if (i == 0) dp(4) else 0
            lp.marginStart = if (i == 1) dp(4) else 0
            nav.addView(t, lp)
            t.setOnClickListener {
                if (!on) {
                    if (i == 1) startActivity(Intent(this, DebitActivity::class.java))
                    else {
                        // Interest Diary is normally underneath; open it if this screen came from a notification
                        if (isTaskRoot) startActivity(Intent(this, MainActivity::class.java))
                        finish()
                    }
                }
            }
        }
        header.addGap(nav, 8)
    }

    // ---------- settings: app lock + monthly income ----------

    protected fun showSettings() {
        val box = LinearLayout(this)
        box.orientation = LinearLayout.VERTICAL
        box.setPadding(dp(20), dp(8), dp(20), dp(0))

        val lock = CheckBox(this)
        lock.text = "Lock app with my phone screen lock (PIN / pattern / fingerprint)"
        lock.textSize = 14f
        lock.isChecked = AppPrefs.lockEnabled(this)
        box.addView(lock)

        box.addGap(label("Monthly income / salary (optional)", 13f, grey, false), 14)
        val etSalary = styledEdit(
            "e.g. 60000", InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL
        )
        etSalary.setText(AppPrefs.salary(this))
        box.addGap(etSalary, 4)
        box.addGap(
            label(
                "Used in the Debit Diary to show what is left in the month " +
                    "(income + interest - debits). Nothing else is stored.",
                12f, grey, false
            ), 6
        )

        val policy = actionLabel("Privacy policy", navy) {
            try {
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(BuildConfig.PRIVACY_URL)))
            } catch (e: Exception) {
                Toast.makeText(this, BuildConfig.PRIVACY_URL, Toast.LENGTH_LONG).show()
            }
        }
        box.addGap(policy, 8)

        AlertDialog.Builder(this)
            .setTitle("Settings")
            .setView(box)
            .setPositiveButton("Save") { _, _ ->
                AppPrefs.setSalary(this, etSalary.text.toString().replace(",", "").trim())
                if (lock.isChecked && !AppPrefs.lockEnabled(this)) {
                    val km = getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
                    if (!km.isDeviceSecure) {
                        Toast.makeText(
                            this, "Set a screen lock (PIN / pattern) in phone Settings first",
                            Toast.LENGTH_LONG
                        ).show()
                    } else {
                        AppPrefs.setLock(this, true)
                        markActive()
                        Toast.makeText(this, "App lock is on", Toast.LENGTH_SHORT).show()
                    }
                } else if (!lock.isChecked) {
                    AppPrefs.setLock(this, false)
                }
                onSettingsChanged()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    protected open fun onSettingsChanged() {}

    // ---------- app lock ----------

    private var overlay: View? = null

    companion object {
        private const val REQ_UNLOCK = 7701
        private const val GRACE_MS = 30_000L
        private var unlockedOnce = false
        private var lastActive = 0L

        fun markActive() {
            unlockedOnce = true
            lastActive = System.currentTimeMillis()
        }
    }

    override fun onPause() {
        super.onPause()
        lastActive = System.currentTimeMillis()
    }

    override fun onResume() {
        super.onResume()
        checkLock()
    }

    private fun checkLock() {
        if (!AppPrefs.lockEnabled(this)) {
            hideOverlay()
            return
        }
        val stale = !unlockedOnce || System.currentTimeMillis() - lastActive > GRACE_MS
        if (!stale) {
            hideOverlay()
            return
        }
        // if the lock screen is already showing (user cancelled), wait for the Unlock button
        if (overlay != null) return
        showOverlay()
        askUnlock()
    }

    private fun showOverlay() {
        if (overlay != null) return
        val f = FrameLayout(this)
        f.setBackgroundColor(navyDark)
        f.isClickable = true
        val col = LinearLayout(this)
        col.orientation = LinearLayout.VERTICAL
        col.gravity = Gravity.CENTER
        col.addView(label("🔒", 44f, Color.WHITE, false))
        col.addView(label("Money Diary is locked", 18f, Color.WHITE, true))
        val b = styledButton("Unlock", false, 15f)
        b.setOnClickListener { askUnlock() }
        val lp = LinearLayout.LayoutParams(dp(200), WRAP)
        lp.topMargin = dp(20)
        col.addView(b, lp)
        f.addView(col, FrameLayout.LayoutParams(MATCH, MATCH))
        addContentView(f, ViewGroup.LayoutParams(MATCH, MATCH))
        overlay = f
    }

    private fun hideOverlay() {
        val o = overlay ?: return
        (o.parent as? ViewGroup)?.removeView(o)
        overlay = null
    }

    @Suppress("DEPRECATION")
    private fun askUnlock() {
        val km = getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
        val i = km.createConfirmDeviceCredentialIntent("Money Diary", "Unlock to continue")
        if (i == null) {            // phone has no screen lock set, nothing to ask
            markActive()
            hideOverlay()
            return
        }
        startActivityForResult(i, REQ_UNLOCK)
    }

    @Suppress("DEPRECATION")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQ_UNLOCK && resultCode == RESULT_OK) {
            markActive()
            hideOverlay()
        }
    }
}
