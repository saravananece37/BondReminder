package com.bondreminder

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.view.View

fun compactMoney(v: Double): String {
    val a = Math.abs(v)
    return when {
        a >= 10000000 -> String.format(java.util.Locale.US, "%.1fCr", v / 10000000)
        a >= 100000 -> String.format(java.util.Locale.US, "%.1fL", v / 100000)
        a >= 1000 -> String.format(java.util.Locale.US, "%.1fk", v / 1000)
        else -> Math.round(v).toString()
    }
}

// Vertical bars, two stacked parts (a at the bottom, b on top), one bar per label.
class BarChartView(ctx: Context) : View(ctx) {
    var labels: List<String> = emptyList()
    var a: DoubleArray = DoubleArray(0)
    var b: DoubleArray = DoubleArray(0)
    var colorA: Int = Color.parseColor("#2E7D32")
    var colorB: Int = Color.parseColor("#1B6CA8")

    private val d = resources.displayMetrics.density
    private val bar = Paint(Paint.ANTI_ALIAS_FLAG)
    private val txt = Paint(Paint.ANTI_ALIAS_FLAG)
    private val line = Paint()

    init {
        txt.textAlign = Paint.Align.CENTER
        txt.color = Color.parseColor("#374151")
        line.color = Color.parseColor("#E5E7EB")
        line.strokeWidth = d
    }

    override fun onMeasure(w: Int, h: Int) {
        setMeasuredDimension(MeasureSpec.getSize(w), (190 * d).toInt())
    }

    override fun onDraw(c: Canvas) {
        val n = labels.size
        if (n == 0) return
        val top = 20 * d
        val bottom = height - 22 * d
        c.drawLine(0f, bottom, width.toFloat(), bottom, line)
        var max = 0.0
        for (i in 0 until n) max = Math.max(max, a[i] + b[i])
        if (max <= 0.0) {
            txt.textSize = 12 * d
            c.drawText("Nothing to show", width / 2f, height / 2f, txt)
            return
        }
        val slot = width.toFloat() / n
        val bw = slot * 0.62f
        for (i in 0 until n) {
            val cx = slot * i + slot / 2
            val ha = (a[i] / max * (bottom - top)).toFloat()
            val hb = (b[i] / max * (bottom - top)).toFloat()
            bar.color = colorA
            if (ha > 0) c.drawRect(RectF(cx - bw / 2, bottom - ha, cx + bw / 2, bottom), bar)
            bar.color = colorB
            if (hb > 0) c.drawRect(RectF(cx - bw / 2, bottom - ha - hb, cx + bw / 2, bottom - ha), bar)
            txt.textSize = (if (n > 8) 9 else 10) * d
            txt.typeface = Typeface.DEFAULT
            c.drawText(labels[i], cx, height - 6 * d, txt)
            val total = a[i] + b[i]
            if (total > 0) {
                txt.typeface = Typeface.DEFAULT_BOLD
                txt.textSize = (if (n > 8) 8 else 10) * d
                c.drawText(compactMoney(total), cx, bottom - ha - hb - 4 * d, txt)
            }
        }
    }
}

// Horizontal bars, one per label (used for "principal by broker").
class HBarChartView(ctx: Context) : View(ctx) {
    var labels: List<String> = emptyList()
    var values: DoubleArray = DoubleArray(0)
    var color: Int = Color.parseColor("#6D28D9")

    private val d = resources.displayMetrics.density
    private val bar = Paint(Paint.ANTI_ALIAS_FLAG)
    private val txt = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rowH = 34 * d

    init {
        txt.color = Color.parseColor("#374151")
    }

    override fun onMeasure(w: Int, h: Int) {
        val rows = Math.max(1, labels.size)
        setMeasuredDimension(MeasureSpec.getSize(w), (rows * rowH + 6 * d).toInt())
    }

    override fun onDraw(c: Canvas) {
        val n = labels.size
        if (n == 0) return
        var max = 0.0
        for (v in values) max = Math.max(max, v)
        if (max <= 0.0) return
        val labelW = width * 0.34f
        val valueW = 56 * d
        val barMax = width - labelW - valueW
        txt.textSize = 12 * d
        for (i in 0 until n) {
            val y = i * rowH + 4 * d
            txt.textAlign = Paint.Align.LEFT
            txt.typeface = Typeface.DEFAULT
            var name = labels[i]
            while (name.length > 3 && txt.measureText(name) > labelW - 6 * d) name = name.dropLast(1)
            c.drawText(name, 0f, y + rowH * 0.55f, txt)
            val w = (values[i] / max * barMax).toFloat()
            bar.color = color
            c.drawRoundRect(
                RectF(labelW, y + 6 * d, labelW + Math.max(w, 3 * d), y + rowH - 8 * d),
                4 * d, 4 * d, bar
            )
            txt.typeface = Typeface.DEFAULT_BOLD
            c.drawText(compactMoney(values[i]), labelW + Math.max(w, 3 * d) + 6 * d, y + rowH * 0.55f, txt)
        }
    }
}
