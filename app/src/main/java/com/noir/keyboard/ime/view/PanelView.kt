package com.noir.keyboard.ime.view

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.view.MotionEvent
import android.view.View
import androidx.core.graphics.ColorUtils
import com.noir.keyboard.core.settings.Section
import kotlin.math.hypot

/** Панель с шестью круглыми разделами настроек над клавиатурой (как на скриншоте 1). */
class PanelView(context: Context) : View(context) {

    var onSection: ((Section) -> Unit)? = null

    private val density = resources.displayMetrics.density
    private fun dp(v: Float) = v * density
    private val icons = IconPainter()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
        color = 0xFFDADADA.toInt()
        letterSpacing = 0.02f
    }
    private var pressed = -1
    private var cBg = 0xFF000000.toInt()
    private var cText = 0xFFE6E6E6.toInt()

    fun applyColors(bg: Int, text: Int) {
        cBg = bg
        cText = text
        textPaint.color = text
        invalidate()
    }

    private fun diameter(): Float = minOf(width * 0.125f, dp(68f))
    private fun rowHeight(): Float = diameter() + dp(46f)

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        val d = minOf(w * 0.125f, dp(68f))
        setMeasuredDimension(w, (dp(20f) + (d + dp(46f)) * 2 + dp(8f)).toInt())
    }

    private fun center(i: Int): Pair<Float, Float> {
        val col = i % 3
        val row = i / 3
        val cx = width / 2f + (col - 1) * width * 0.26f
        val cy = dp(20f) + row * rowHeight() + diameter() / 2f
        return cx to cy
    }

    override fun onDraw(canvas: Canvas) {
        canvas.drawColor(cBg)
        val d = diameter()
        textPaint.textSize = dp(14f)
        Section.values().forEachIndexed { i, s ->
            val (cx, cy) = center(i)
            paint.color = if (i == pressed) ColorUtils.blendARGB(cText, 0xFFFFFFFF.toInt(), 0.5f) else cText
            canvas.drawCircle(cx, cy, d / 2f, paint)
            icons.draw(canvas, s.iconPath, cx, cy, d * 0.58f, cBg)
            canvas.drawText(s.title.uppercase(), cx, cy + d / 2f + dp(26f), textPaint)
        }
    }

    private fun hit(x: Float, y: Float): Int {
        val r = diameter() / 2f + dp(18f)
        Section.values().indices.forEach { i ->
            val (cx, cy) = center(i)
            if (hypot(x - cx, y - (cy + dp(12f))) < r + dp(12f)) return i
        }
        return -1
    }

    override fun onTouchEvent(ev: MotionEvent): Boolean {
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                pressed = hit(ev.x, ev.y)
                invalidate()
            }
            MotionEvent.ACTION_UP -> {
                val i = hit(ev.x, ev.y)
                if (i >= 0 && i == pressed) onSection?.invoke(Section.values()[i])
                pressed = -1
                invalidate()
            }
            MotionEvent.ACTION_CANCEL -> {
                pressed = -1
                invalidate()
            }
        }
        return true
    }
}
