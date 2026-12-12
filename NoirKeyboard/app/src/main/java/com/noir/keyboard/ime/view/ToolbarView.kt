package com.noir.keyboard.ime.view

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.text.TextPaint
import android.text.TextUtils
import android.view.MotionEvent
import android.view.View
import com.noir.keyboard.core.dict.SuggestionStrip
import com.noir.keyboard.core.icons.IconPaths

/** Верхняя строка: круглая кнопка настроек, три подсказки, «<» для закрытия панели. */
class ToolbarView(context: Context) : View(context) {

    interface Listener {
        fun onGearClick()
        fun onCloseClick()
        fun onSuggestionClick(index: Int)
    }

    var listener: Listener? = null
    var strip: SuggestionStrip = SuggestionStrip.EMPTY
        set(value) {
            field = value
            invalidate()
        }
    var panelOpen = false
        set(value) {
            field = value
            invalidate()
        }
    var barHeight: Int = (46 * resources.displayMetrics.density).toInt()
        set(value) {
            if (field != value) {
                field = value
                requestLayout()
            }
        }

    private val density = resources.displayMetrics.density
    private fun dp(v: Float) = v * density
    private val icons = IconPainter()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private var pressedSlot = -1

    private val gearRight: Float get() = dp(10f) + barHeight * 0.72f + dp(8f)
    private val closeLeft: Float get() = width - barHeight * 1.2f

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), barHeight)
    }

    override fun onDraw(canvas: Canvas) {
        canvas.drawColor(0xFF000000.toInt())
        val h = height.toFloat()
        val cy = h / 2f
        val r = h * 0.36f
        val gx = dp(10f) + r
        paint.color = 0xFFD9D9D9.toInt()
        canvas.drawCircle(gx, cy, r, paint)
        icons.draw(canvas, IconPaths.GEAR, gx, cy, r * 1.45f, 0xFF000000.toInt())

        if (panelOpen) {
            val cx = width - h * 0.6f
            val s = h * 0.16f
            paint.color = 0xFFCFCFCF.toInt()
            paint.strokeWidth = dp(2.5f)
            paint.strokeCap = Paint.Cap.ROUND
            canvas.drawLine(cx + s * 0.5f, cy - s, cx - s * 0.5f, cy, paint)
            canvas.drawLine(cx - s * 0.5f, cy, cx + s * 0.5f, cy + s, paint)
            return
        }

        val left = gearRight
        val right = width - dp(6f)
        val slotW = (right - left) / 3f
        textPaint.textSize = h * 0.38f
        for (i in 0 until 3) {
            val sl = left + i * slotW
            if (i > 0) {
                paint.color = 0xFF2A2A2A.toInt()
                paint.strokeWidth = dp(1f)
                canvas.drawLine(sl, h * 0.28f, sl, h * 0.72f, paint)
            }
            if (i == pressedSlot) {
                paint.color = 0xFF1E1E1E.toInt()
                canvas.drawRoundRect(sl + dp(2f), dp(4f), sl + slotW - dp(2f), h - dp(4f), dp(8f), dp(8f), paint)
            }
            val word = strip.slots.getOrNull(i) ?: continue
            val highlighted = i == strip.highlighted
            textPaint.typeface = if (highlighted) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            textPaint.color = if (highlighted) 0xFFFFFFFF.toInt() else if (i == 1) 0xFFE0E0E0.toInt() else 0xFFAFAFAF.toInt()
            val text = TextUtils.ellipsize(word, textPaint, slotW - dp(10f), TextUtils.TruncateAt.END).toString()
            canvas.drawText(text, sl + slotW / 2f, cy - (textPaint.ascent() + textPaint.descent()) / 2f, textPaint)
        }
    }

    private fun slotAt(x: Float): Int {
        if (panelOpen || x < gearRight) return -1
        val slotW = (width - dp(6f) - gearRight) / 3f
        return ((x - gearRight) / slotW).toInt().coerceIn(0, 2)
    }

    override fun onTouchEvent(ev: MotionEvent): Boolean {
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                pressedSlot = slotAt(ev.x).takeIf { it >= 0 && strip.slots.getOrNull(it) != null } ?: -1
                invalidate()
            }
            MotionEvent.ACTION_UP -> {
                val x = ev.x
                when {
                    x < gearRight -> listener?.onGearClick()
                    panelOpen && x > closeLeft -> listener?.onCloseClick()
                    else -> {
                        val s = slotAt(x)
                        if (s >= 0 && s == pressedSlot) listener?.onSuggestionClick(s)
                    }
                }
                pressedSlot = -1
                invalidate()
            }
            MotionEvent.ACTION_CANCEL -> {
                pressedSlot = -1
                invalidate()
            }
        }
        return true
    }
}
