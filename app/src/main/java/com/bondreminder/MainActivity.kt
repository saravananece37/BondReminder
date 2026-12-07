package com.bondreminder

import android.Manifest
import android.app.DatePickerDialog
import android.os.Build
import android.os.Bundle
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

class MainActivity : AppCompatActivity() {
    private var pickedMillis: Long = 0L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        if (Build.VERSION.SDK_INT >= 33) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        }

        val etPerson = findViewById<EditText>(R.id.etPerson)
        val etAmount = findViewById<EditText>(R.id.etAmount)
        val btnDate = findViewById<Button>(R.id.btnDate)
        val btnSave = findViewById<Button>(R.id.btnSave)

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
            val amount = etAmount.text.toString().trim()
            if (person.isEmpty() || amount.isEmpty() || pickedMillis == 0L) {
                Toast.makeText(this, "Fill person, amount and date", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            val id = (System.currentTimeMillis() % Int.MAX_VALUE).toInt()
            val arr = Store.load(this)
            arr.put(
                JSONObject().put("id", id).put("person", person)
                    .put("amount", amount).put("millis", pickedMillis)
            )
            Store.save(this, arr)
            Store.schedule(this, id, person, amount, pickedMillis)

            etPerson.text.clear()
            etAmount.text.clear()
            btnDate.text = "Pick credit date"
            pickedMillis = 0L
            Toast.makeText(this, "Reminder set", Toast.LENGTH_SHORT).show()
            showList()
        }
        showList()
    }

    private fun showList() {
        val arr = Store.load(this)
        val items = (0 until arr.length()).map { arr.getJSONObject(it) }
            .sortedBy { it.getLong("millis") }
        val fmt = SimpleDateFormat("dd-MM-yyyy", Locale.US)
        findViewById<TextView>(R.id.tvList).text = items.joinToString("\n\n") {
            "${fmt.format(it.getLong("millis"))}  |  ${it.getString("person")}  |  ₹${it.getString("amount")}"
        }
    }
}
