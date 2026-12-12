package com.noir.keyboard.ime.view

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.text.TextPaint
import android.text.TextUtils
import android.view.MotionEvent
import android.view.View
import com.noir.keyboard.core.dict.SuggestionStrip

/** Верхняя строка: «•••» (меню разделов), три подсказки-«таблетки», «<» для закрытия панели. */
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
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private val rect = RectF()
    private var pressedSlot = -1

    private val dotsRight: Float get() = dp(6f) + barHeight * 0.95f
    private val closeLeft: Float get() = width - barHeight * 1.2f

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), barHeight)
    }

    private fun pill(i: Int, out: RectF) {
        val left = dotsRight
        val right = width - dp(6f)
        val gap = dp(8f)
        val w = (right - left - gap * 2) / 3f
        val l = left + i * (w + gap)
        out.set(l, dp(3f), l + w, height - dp(3f))
    }

    override fun onDraw(canvas: Canvas) {
        canvas.drawColor(0xFF000000.toInt())
        val h = height.toFloat()
        val cy = h / 2f

        paint.style = Paint.Style.FILL
        paint.color = if (panelOpen) 0xFFFFFFFF.toInt() else 0xFFCFCFCF.toInt()
        for (k in 0..2) canvas.drawCircle(dp(14f) + k * dp(11f), cy, dp(3.4f), paint)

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

        textPaint.textSize = h * 0.40f
        for (i in 0 until 3) {
            val word = strip.slots.getOrNull(i) ?: continue
            pill(i, rect)
            paint.color = if (i == pressedSlot) 0xFF2E2E2E.toInt() else 0xFF1C1C1C.toInt()
            val r = rect.height() / 2f
            canvas.drawRoundRect(rect, r, r, paint)
            val highlighted = i == strip.highlighted
            textPaint.typeface = if (highlighted) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
            textPaint.color = if (highlighted) 0xFFFFFFFF.toInt() else 0xFFE0E0E0.toInt()
            val text = TextUtils.ellipsize(word, textPaint, rect.width() - dp(24f), TextUtils.TruncateAt.END).toString()
            canvas.drawText(text, rect.centerX(), rect.centerY() - (textPaint.ascent() + textPaint.descent()) / 2f, textPaint)
        }
    }

    private fun slotAt(x: Float, y: Float): Int {
        if (panelOpen || x < dotsRight) return -1
        for (i in 0 until 3) {
            pill(i, rect)
            if (x >= rect.left - dp(4f) && x <= rect.right + dp(4f)) return i
        }
        return -1
    }

    override fun onTouchEvent(ev: MotionEvent): Boolean {
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                pressedSlot = slotAt(ev.x, ev.y).takeIf { it >= 0 && strip.slots.getOrNull(it) != null } ?: -1
                invalidate()
            }
            MotionEvent.ACTION_UP -> {
                val x = ev.x
                when {
                    x < dotsRight -> listener?.onGearClick()
                    panelOpen && x > closeLeft -> listener?.onCloseClick()
                    else -> {
                        val s = slotAt(x, ev.y)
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
