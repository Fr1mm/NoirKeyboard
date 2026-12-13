package com.noir.keyboard.ime.view

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PointF
import android.graphics.Rect
import android.graphics.Shader
import android.graphics.Typeface
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.animation.LinearInterpolator
import androidx.core.graphics.ColorUtils
import com.noir.keyboard.core.icons.IconPaths
import com.noir.keyboard.core.settings.KeyFont
import com.noir.keyboard.core.settings.KeyboardConfig
import com.noir.keyboard.core.settings.LangSwitchMode
import com.noir.keyboard.core.settings.Level
import com.noir.keyboard.ime.keyboard.Key
import com.noir.keyboard.ime.keyboard.KeyCode
import com.noir.keyboard.ime.keyboard.KeyboardLayout
import com.noir.keyboard.ime.keyboard.Mode
import com.noir.keyboard.ime.keyboard.Row
import java.util.Locale
import kotlin.math.abs
import kotlin.math.hypot

/**
 * Основная клавиатура: отрисовка на Canvas, касания, мультитач,
 * долгие нажатия со всплывающими символами, жесты-свайпы и непрерывный (свайп) ввод.
 */
class KeyboardView(context: Context) : View(context) {

    interface Listener {
        fun onKeyPressed(key: Key)
        fun onKey(key: Key)
        fun onPopupText(text: String)
        fun onSpaceSwipe(direction: Int)
        fun onFlick(direction: Flick)
        fun onGlide(path: String)
        fun onKeyLongPress(key: Key): Boolean
        fun onCursorMove(direction: Int)
    }

    enum class Flick { LEFT, RIGHT, UP, DOWN }

    private class Popup(val items: List<String>, val left: Float, val top: Float, val cellW: Float, val cellH: Float) {
        var selected = 0
    }

    var listener: Listener? = null
    private var layout: KeyboardLayout? = null
    private val density = resources.displayMetrics.density
    private fun dp(v: Float) = v * density

    // --- конфигурация ---
    private var rowHeight = dp(54f)
    private var labelScale = 1f
    private var typeface: Typeface = Typeface.DEFAULT
    private var boldTypeface: Typeface = Typeface.DEFAULT_BOLD
    private var showMiddleRow = false
    private var shimmer = false
    private var swipeFraction = 0.26f
    private var longPressMs = 300L
    private var leftFraction = 0.26f
    private var upRows = 1.2f
    private var cursorStepDp = 11f
    private var spaceHoldMs = 350L
    private var rightFlick = false
    private var downFlick = false
    private var cursorMode = false
    private var glide = true
    private var caseAware = true
    private var spaceSwipeForLanguage = true
    private var bottomInset = dp(4f)
    private var sideInset = dp(2f)
    private var locale: Locale = Locale.getDefault()
    private var languageCodes: List<String> = emptyList()
    private var currentLanguage = 0

    /** 0 — выкл., 1 — одна заглавная, 2 — Caps Lock. */
    var shiftState = 0
        set(value) {
            if (field != value) {
                field = value
                invalidate()
            }
        }

    // --- цвета (темы) ---
    private var cBg = BG
    private var cLabel = LABEL
    private var cFunc = FUNC
    private var cPressed = PRESSED
    private var cSpaceBg = SPACE_BG
    private var cSpaceText = SPACE_TEXT
    private var cSpaceActive = SPACE_ACTIVE
    private var cSpaceDim = SPACE_DIM
    private var cHint = HINT
    private var cBand = BAND
    private var cPopupBg = POPUP_BG
    private var cPopupSel = POPUP_SEL

    private fun applyColors(bg: Int, text: Int, pressed: Int) {
        cBg = bg
        cLabel = text
        cFunc = ColorUtils.blendARGB(text, bg, 0.25f)
        cPressed = pressed
        cSpaceBg = ColorUtils.blendARGB(bg, text, 0.08f)
        cSpaceText = ColorUtils.blendARGB(bg, text, 0.45f)
        cSpaceActive = ColorUtils.blendARGB(bg, text, 0.75f)
        cSpaceDim = ColorUtils.blendARGB(bg, text, 0.28f)
        cHint = ColorUtils.blendARGB(bg, text, 0.55f)
        cBand = ColorUtils.blendARGB(bg, text, 0.07f)
        cPopupBg = ColorUtils.blendARGB(bg, text, 0.16f)
        cPopupSel = text
    }

    // --- отрисовка ---
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val trailPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        color = TRAIL
    }
    private val icons = IconPainter()
    private val trianglePath = Path()
    private val trailPath = Path()
    private var shimmerPhase = 0f
    private var animator: ValueAnimator? = null

    // --- касания ---
    private val uiHandler = Handler(Looper.getMainLooper())
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop.toFloat()
    private var activeId = -1
    private var downKey: Key? = null
    private var downX = 0f
    private var downY = 0f
    private var downTime = 0L
    private var lastX = 0f
    private var lastY = 0f
    private var pathLength = 0f
    private var moved = false
    private var gliding = false
    private var longPressed = false
    private var repeating = false
    private var spaceAnchorX = 0f
    private var spaceSwiped = false
    private val trail = ArrayList<PointF>()
    private val glideChars = StringBuilder()
    private var lastGlideKey: Key? = null
    private var popup: Popup? = null
    private val dirty = Rect()

    private val longPressRunnable = Runnable { onLongPress() }
    private val repeatRunnable = object : Runnable {
        override fun run() {
            val k = downKey ?: return
            repeating = true
            listener?.onKey(k)
            uiHandler.postDelayed(this, 55)
        }
    }

    private val swipeThreshold: Float get() = width * swipeFraction

    fun configure(
        cfg: KeyboardConfig,
        newLayout: KeyboardLayout,
        locale: Locale,
        codes: List<String>,
        current: Int,
    ) {
        rowHeight = dp(cfg.height.dp.toFloat())
        labelScale = when (cfg.labelSize) {
            Level.S -> 0.85f
            Level.M -> 1f
            Level.L -> 1.15f
        }
        typeface = when (cfg.font) {
            KeyFont.RB -> Typeface.create("sans-serif", Typeface.NORMAL)
            KeyFont.RM -> Typeface.create("sans-serif-medium", Typeface.NORMAL)
            KeyFont.CN -> Typeface.create("sans-serif-condensed", Typeface.NORMAL)
            KeyFont.SR -> Typeface.SERIF
            KeyFont.MN -> Typeface.MONOSPACE
        }
        boldTypeface = Typeface.create(typeface, Typeface.BOLD)
        showMiddleRow = cfg.showMiddleRow
        shimmer = cfg.middleRowShimmer
        swipeFraction = when (cfg.swipeLength) {
            Level.S -> 0.16f
            Level.M -> 0.26f
            Level.L -> 0.38f
        }
        longPressMs = when (cfg.longPressTime) {
            Level.S -> 250L
            Level.M -> 400L
            Level.L -> 600L
        }
        leftFraction = when (cfg.swipeLeftLength) {
            Level.S -> 0.16f
            Level.M -> 0.26f
            Level.L -> 0.38f
        }
        upRows = when (cfg.swipeUpLength) {
            Level.S -> 0.8f
            Level.M -> 1.2f
            Level.L -> 1.7f
        }
        cursorStepDp = when (cfg.cursorSpeed) {
            Level.S -> 16f
            Level.M -> 11f
            Level.L -> 6f
        }
        spaceHoldMs = when (cfg.spaceHoldTime) {
            Level.S -> 200L
            Level.M -> 350L
            Level.L -> 550L
        }
        rightFlick = cfg.swipeRightSpace || cfg.minimal
        downFlick = cfg.minimal
        glide = cfg.glideTyping
        caseAware = cfg.caseAwareLayout
        spaceSwipeForLanguage = cfg.langSwitch == LangSwitchMode.SWIPE_SPACE && codes.size > 1
        bottomInset = if (cfg.extraPadding) dp(20f) else dp(4f)
        sideInset = if (cfg.extraPadding) dp(10f) else dp(2f)
        this.locale = locale
        languageCodes = codes
        currentLanguage = current
        applyColors(cfg.bgColor, cfg.textColor, cfg.pressedColor)
        layout = newLayout
        for (row in newLayout.rows) for (k in row.keys) if (k.isLetter) k.upper = k.label.uppercase(locale)
        resetTouch()
        computeKeyRects()
        updateShimmer()
        requestLayout()
        invalidate()
    }

    // ------------------------------------------------------------------ layout

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val width = MeasureSpec.getSize(widthMeasureSpec)
        val rows = layout?.rows?.size ?: 4
        setMeasuredDimension(width, (rows * rowHeight + bottomInset + dp(2f)).toInt())
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        computeKeyRects()
    }

    private fun computeKeyRects() {
        val l = layout ?: return
        if (width == 0) return
        var top = dp(2f)
        for (row in l.rows) {
            val unit = (width - sideInset * 2) / (row.units ?: l.units)
            var x = sideInset + row.leftPad * unit
            for (k in row.keys) {
                k.rect.set(x, top, x + k.weight * unit, top + rowHeight)
                x += k.weight * unit
            }
            top += rowHeight
        }
    }

    private fun keyAt(x: Float, y: Float): Key? {
        val l = layout ?: return null
        var row: Row? = null
        for (r in l.rows) {
            val first = r.keys.firstOrNull() ?: continue
            row = r
            if (y < first.rect.bottom) break
        }
        val target = row ?: return null
        var best: Key? = null
        var bestD = Float.MAX_VALUE
        for (k in target.keys) {
            val d = when {
                x < k.rect.left -> k.rect.left - x
                x > k.rect.right -> x - k.rect.right
                else -> 0f
            }
            if (d < bestD) {
                bestD = d
                best = k
            }
        }
        return best
    }

    // ------------------------------------------------------------------ shimmer

    private fun updateShimmer() {
        val need = shimmer && showMiddleRow && layout?.mode == Mode.LETTERS && isAttachedToWindow
        if (need && animator == null) {
            animator = ValueAnimator.ofFloat(0f, 1f).apply {
                duration = 1800
                repeatCount = ValueAnimator.INFINITE
                interpolator = LinearInterpolator()
                addUpdateListener {
                    shimmerPhase = it.animatedValue as Float
                    invalidate()
                }
                start()
            }
        } else if (!need) {
            animator?.cancel()
            animator = null
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        updateShimmer()
    }

    override fun onDetachedFromWindow() {
        animator?.cancel()
        animator = null
        uiHandler.removeCallbacksAndMessages(null)
        super.onDetachedFromWindow()
    }

    // ------------------------------------------------------------------ drawing

    override fun onDraw(canvas: Canvas) {
        canvas.drawColor(cBg)
        val l = layout ?: return
        if (showMiddleRow && l.mode == Mode.LETTERS && l.rows.size > 1) drawMiddleBand(canvas, l.rows[1])
        for (row in l.rows) for (k in row.keys) drawKey(canvas, k)
        if (gliding && trail.size > 1) drawTrail(canvas)
        popup?.let { drawPopup(canvas, it) }
    }

    private fun drawMiddleBand(c: Canvas, row: Row) {
        val r = row.keys.firstOrNull()?.rect ?: return
        val top = r.top + dp(4f)
        val bottom = r.bottom - dp(4f)
        val left = sideInset
        val right = width - sideInset
        fillPaint.shader = null
        fillPaint.color = cBand
        c.drawRoundRect(left, top, right, bottom, dp(10f), dp(10f), fillPaint)
        if (shimmer) {
            val w = width * 0.35f
            val x = -w + (width + w) * shimmerPhase
            fillPaint.shader = LinearGradient(
                x, 0f, x + w, 0f,
                intArrayOf(0x00FFFFFF, 0x2EFFFFFF, 0x00FFFFFF),
                floatArrayOf(0f, 0.5f, 1f),
                Shader.TileMode.CLAMP,
            )
            c.drawRoundRect(left, top, right, bottom, dp(10f), dp(10f), fillPaint)
            fillPaint.shader = null
        }
    }

    private fun drawKey(c: Canvas, k: Key) {
        val r = k.rect
        // при жесте (палец сдвинулся) клавишу не подсвечиваем
        val pressed = k === downKey && popup == null && !gliding && (!moved || cursorMode)
        if (k.code == KeyCode.SPACE) {
            fillPaint.color = if (pressed) cPressed else cSpaceBg
            c.drawRoundRect(r.left + dp(3f), r.top + dp(7f), r.right - dp(3f), r.bottom - dp(7f), dp(6f), dp(6f), fillPaint)
            drawSpaceLabel(c, k)
            return
        }
        if (pressed) {
            fillPaint.color = cPressed
            c.drawRoundRect(r.left + dp(2f), r.top + dp(4f), r.right - dp(2f), r.bottom - dp(4f), dp(8f), dp(8f), fillPaint)
        }
        val cx = r.centerX()
        val cy = r.centerY()
        val iconSize = rowHeight * 0.44f * labelScale
        when (k.code) {
            KeyCode.SHIFT -> {
                icons.draw(c, IconPaths.SHIFT, cx, cy, iconSize, if (shiftState == 0) cFunc else cLabel)
                if (shiftState == 2) {
                    fillPaint.color = cLabel
                    c.drawRect(cx - iconSize * 0.3f, cy + iconSize * 0.58f, cx + iconSize * 0.3f, cy + iconSize * 0.58f + dp(2.5f), fillPaint)
                }
            }
            KeyCode.DELETE -> icons.draw(c, IconPaths.BACKSPACE, cx, cy, iconSize, cFunc)
            KeyCode.ENTER -> icons.draw(c, IconPaths.ENTER, cx, cy, iconSize * 1.1f, cFunc)
            KeyCode.EMOJI -> icons.draw(c, IconPaths.EMOJI, cx, cy, iconSize, cFunc)
            KeyCode.MIC -> icons.draw(c, IconPaths.MIC, cx, cy, iconSize * 1.05f, cFunc)
            KeyCode.GLOBE -> icons.draw(c, IconPaths.GLOBE, cx, cy, iconSize, cFunc)
            KeyCode.CHAR -> {
                val size = when {
                    k.isLetter -> rowHeight * 0.48f
                    layout?.mode == Mode.EMOJI -> rowHeight * 0.50f
                    else -> rowHeight * 0.42f
                } * labelScale
                drawLabel(c, displayLabel(k), cx, cy, size, cLabel, typeface)
            }
            else -> drawLabel(c, k.label, cx, cy, rowHeight * 0.30f * labelScale, cFunc, boldTypeface)
        }
    }

    private fun displayLabel(k: Key): String =
        if (k.isLetter && (shiftState != 0 || !caseAware)) k.upper else k.label

    private fun drawLabel(c: Canvas, text: String, cx: Float, cy: Float, size: Float, color: Int, tf: Typeface) {
        textPaint.typeface = tf
        textPaint.textSize = size
        textPaint.color = color
        textPaint.textAlign = Paint.Align.CENTER
        c.drawText(text, cx, cy - (textPaint.ascent() + textPaint.descent()) / 2f, textPaint)
    }

    private fun drawSpaceLabel(c: Canvas, k: Key) {
        val r = k.rect
        val cy = r.centerY()
        if (cursorMode && k === downKey) {
            val t = dp(8f)
            val off = dp(36f)
            fillPaint.color = cLabel
            trianglePath.reset()
            trianglePath.moveTo(r.centerX() - off - t, cy)
            trianglePath.lineTo(r.centerX() - off + t * 0.7f, cy - t)
            trianglePath.lineTo(r.centerX() - off + t * 0.7f, cy + t)
            trianglePath.close()
            c.drawPath(trianglePath, fillPaint)
            trianglePath.reset()
            trianglePath.moveTo(r.centerX() + off + t, cy)
            trianglePath.lineTo(r.centerX() + off - t * 0.7f, cy - t)
            trianglePath.lineTo(r.centerX() + off - t * 0.7f, cy + t)
            trianglePath.close()
            c.drawPath(trianglePath, fillPaint)
            return
        }
        val codes = when {
            layout?.mode == Mode.EMOJI -> emptyList()
            languageCodes.size <= 3 -> languageCodes
            else -> listOf(languageCodes[currentLanguage])
        }
        if (codes.isNotEmpty()) {
            textPaint.typeface = boldTypeface
            textPaint.textSize = rowHeight * 0.30f * labelScale
            textPaint.textAlign = Paint.Align.LEFT
            val pieces = ArrayList<Pair<String, Int>>()
            codes.forEachIndexed { i, code ->
                if (i > 0) pieces += " · " to cSpaceDim
                val isCurrent = if (codes.size == languageCodes.size) i == currentLanguage else true
                pieces += code to (if (isCurrent) cSpaceActive else cSpaceText)
            }
            val total = pieces.sumOf { textPaint.measureText(it.first).toDouble() }.toFloat()
            var x = r.centerX() - total / 2f
            val base = cy - (textPaint.ascent() + textPaint.descent()) / 2f
            for ((s, col) in pieces) {
                textPaint.color = col
                c.drawText(s, x, base, textPaint)
                x += textPaint.measureText(s)
            }
            textPaint.textAlign = Paint.Align.CENTER
            if (spaceSwipeForLanguage) {
                val t = dp(5f)
                fillPaint.color = cSpaceDim
                val lx = r.centerX() - total / 2f - dp(16f)
                trianglePath.reset()
                trianglePath.moveTo(lx - t, cy)
                trianglePath.lineTo(lx + t * 0.7f, cy - t)
                trianglePath.lineTo(lx + t * 0.7f, cy + t)
                trianglePath.close()
                c.drawPath(trianglePath, fillPaint)
                val rx = r.centerX() + total / 2f + dp(16f)
                trianglePath.reset()
                trianglePath.moveTo(rx + t, cy)
                trianglePath.lineTo(rx - t * 0.7f, cy - t)
                trianglePath.lineTo(rx - t * 0.7f, cy + t)
                trianglePath.close()
                c.drawPath(trianglePath, fillPaint)
            }
        }
        if (k.popup.isNotEmpty()) {
            textPaint.typeface = boldTypeface
            textPaint.textSize = rowHeight * 0.2f
            textPaint.color = cHint
            textPaint.textAlign = Paint.Align.RIGHT
            c.drawText(".,", r.right - dp(10f), r.bottom - dp(11f), textPaint)
            textPaint.textAlign = Paint.Align.CENTER
        }
    }

    private fun drawTrail(c: Canvas) {
        trailPath.reset()
        trailPath.moveTo(trail[0].x, trail[0].y)
        for (i in 1 until trail.size) trailPath.lineTo(trail[i].x, trail[i].y)
        trailPaint.strokeWidth = dp(5f)
        c.drawPath(trailPath, trailPaint)
    }

    private fun drawPopup(c: Canvas, p: Popup) {
        val right = p.left + p.cellW * p.items.size
        val bottom = p.top + p.cellH
        fillPaint.color = cPopupBg
        c.drawRoundRect(p.left - dp(4f), p.top - dp(4f), right + dp(4f), bottom + dp(4f), dp(12f), dp(12f), fillPaint)
        val upper = shiftState != 0 && downKey?.isLetter == true
        p.items.forEachIndexed { i, s ->
            val l = p.left + i * p.cellW
            val selected = i == p.selected
            if (selected) {
                fillPaint.color = cPopupSel
                c.drawRoundRect(l + dp(2f), p.top + dp(2f), l + p.cellW - dp(2f), bottom - dp(2f), dp(9f), dp(9f), fillPaint)
            }
            val text = if (upper) s.uppercase(locale) else s
            drawLabel(c, text, l + p.cellW / 2f, p.top + p.cellH / 2f, p.cellH * 0.45f, if (selected) cBg else cLabel, typeface)
        }
    }

    // ------------------------------------------------------------------ touch

    override fun onTouchEvent(ev: MotionEvent): Boolean {
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> startPointer(ev, ev.actionIndex)
            MotionEvent.ACTION_POINTER_DOWN -> {
                if (activeId != -1) finishPointer(forceTap = true)
                startPointer(ev, ev.actionIndex)
            }
            MotionEvent.ACTION_MOVE -> {
                val i = ev.findPointerIndex(activeId)
                if (i >= 0) movePointer(ev.getX(i), ev.getY(i))
            }
            MotionEvent.ACTION_POINTER_UP, MotionEvent.ACTION_UP -> {
                if (activeId != -1 && ev.getPointerId(ev.actionIndex) == activeId) {
                    lastX = ev.getX(ev.actionIndex)
                    lastY = ev.getY(ev.actionIndex)
                    finishPointer(forceTap = false)
                }
            }
            MotionEvent.ACTION_CANCEL -> resetTouch()
        }
        return true
    }

    private fun startPointer(ev: MotionEvent, index: Int) {
        val x = ev.getX(index)
        val y = ev.getY(index)
        val k = keyAt(x, y)
        if (k == null) {
            activeId = -1
            return
        }
        activeId = ev.getPointerId(index)
        downKey = k
        downX = x
        downY = y
        lastX = x
        lastY = y
        downTime = SystemClock.uptimeMillis()
        pathLength = 0f
        moved = false
        gliding = false
        longPressed = false
        repeating = false
        cursorMode = false
        spaceSwiped = false
        spaceAnchorX = x
        popup = null
        trail.clear()
        trail += PointF(x, y)
        glideChars.clear()
        lastGlideKey = null
        if (k.isLetter) {
            glideChars.append(k.text)
            lastGlideKey = k
        }
        listener?.onKeyPressed(k)
        when {
            k.code == KeyCode.DELETE -> uiHandler.postDelayed(repeatRunnable, 400)
            k.popup.isNotEmpty() || k.code == KeyCode.EMOJI || k.code == KeyCode.TO_NUMBERS || k.code == KeyCode.SPACE ->
                uiHandler.postDelayed(longPressRunnable, if (k.code == KeyCode.SPACE) spaceHoldMs else longPressMs)
        }
        invalidateKey(k)
    }

    private fun movePointer(x: Float, y: Float) {
        pathLength += hypot(x - lastX, y - lastY)
        lastX = x
        lastY = y
        popup?.let { p ->
            val sel = ((x - p.left) / p.cellW).toInt().coerceIn(0, p.items.size - 1)
            if (sel != p.selected) {
                p.selected = sel
                invalidate()
            }
            return
        }
        val k = downKey ?: return
        if (!moved && hypot(x - downX, y - downY) > touchSlop) {
            moved = true
            uiHandler.removeCallbacks(longPressRunnable)
            invalidateKey(k)
        }
        if (k.code == KeyCode.SPACE) {
            if (cursorMode) {
                val stepPx = dp(cursorStepDp)
                while (abs(x - spaceAnchorX) >= stepPx) {
                    val dir = if (x > spaceAnchorX) 1 else -1
                    listener?.onCursorMove(dir)
                    spaceAnchorX += dir * stepPx
                }
                return
            }
            val step = if (spaceSwipeForLanguage) swipeThreshold else dp(14f)
            if (moved && abs(x - spaceAnchorX) > step) {
                listener?.onSpaceSwipe(if (x > spaceAnchorX) 1 else -1)
                spaceAnchorX = x
                spaceSwiped = true
            }
            return
        }
        if (k.code == KeyCode.DELETE) return
        if (trail.size < 400) trail += PointF(x, y)
        if (glide && k.isLetter && moved) {
            val cur = keyAt(x, y)
            if (cur != null && cur !== lastGlideKey && cur.isLetter && cur.rect.contains(x, y)) {
                glideChars.append(cur.text)
                lastGlideKey = cur
                gliding = true
            }
        }
        if (gliding) invalidate()
    }

    private fun finishPointer(forceTap: Boolean) {
        uiHandler.removeCallbacks(longPressRunnable)
        uiHandler.removeCallbacks(repeatRunnable)
        val k = downKey
        val p = popup
        val wasGliding = gliding
        val cursorWasOn = cursorMode
        if (k != null) {
            when {
                p != null -> p.items.getOrNull(p.selected)?.let { listener?.onPopupText(it) }
                longPressed -> Unit
                k.code == KeyCode.DELETE -> when {
                    repeating -> Unit
                    moved -> handleGesture(k)
                    else -> listener?.onKey(k)
                }
                k.code == KeyCode.SPACE -> when {
                    spaceSwiped -> Unit
                    moved && detectFlick() == Flick.UP -> listener?.onFlick(Flick.UP)
                    else -> listener?.onKey(k)
                }
                forceTap -> listener?.onKey(k)
                moved -> handleGesture(k)
                else -> listener?.onKey(k)
            }
        }
        resetTouch()
        if (wasGliding || p != null || cursorWasOn) invalidate() else if (k != null) invalidateKey(k) else invalidate()
    }

    private fun invalidateKey(k: Key) {
        k.rect.roundOut(dirty)
        val pad = dp(6f).toInt()
        dirty.inset(-pad, -pad)
        invalidate(dirty)
    }

    /** Определяет быстрый прямой свайп (влево/вправо/вверх/вниз) независимо от клавиши, с которой он начат. */
    private fun detectFlick(): Flick? {
        val dx = lastX - downX
        val dy = lastY - downY
        val adx = abs(dx)
        val ady = abs(dy)
        val dt = SystemClock.uptimeMillis() - downTime
        val straight = pathLength > 0 && hypot(dx, dy) / pathLength > 0.85f
        if (dt >= 350 || !straight) return null
        val hThreshold = if (dx < 0) width * leftFraction else swipeThreshold
        if (adx > hThreshold && ady < adx * 0.6f && (dx < 0 || rightFlick)) {
            return if (dx > 0) Flick.RIGHT else Flick.LEFT
        }
        val vThreshold = rowHeight * (if (dy < 0) upRows else 1.2f)
        if (ady > vThreshold && adx < ady * 0.6f && (dy < 0 || downFlick)) {
            return if (dy < 0) Flick.UP else Flick.DOWN
        }
        return null
    }

    private fun handleGesture(k: Key) {
        detectFlick()?.let {
            listener?.onFlick(it)
            return
        }
        if (glide && gliding && glideChars.length >= 2) {
            listener?.onGlide(glideChars.toString())
            return
        }
        listener?.onKey(k)
    }

    private fun onLongPress() {
        val k = downKey ?: return
        if (k.code == KeyCode.SPACE) {
            // Удержание пробела — режим управления курсором: ведите пальцем влево/вправо
            cursorMode = true
            longPressed = true
            spaceAnchorX = lastX
            listener?.onKeyPressed(k)
            invalidate()
            return
        }
        if (k.code == KeyCode.EMOJI || k.code == KeyCode.TO_NUMBERS) {
            if (listener?.onKeyLongPress(k) == true) longPressed = true
            return
        }
        if (k.popup.isEmpty()) return
        longPressed = true
        val items = k.popup
        val n = items.size
        val maxW = (width - dp(16f)) / n
        val cellW = if (k.code == KeyCode.SPACE) minOf(dp(44f), maxW)
        else minOf(maxOf(k.rect.width(), dp(36f)), maxW)
        val cellH = rowHeight * 0.92f
        val anchor = if (k.code == KeyCode.SPACE) downX else k.rect.centerX()
        val maxLeft = (width - dp(8f) - cellW * n).coerceAtLeast(dp(8f))
        val left = (anchor - cellW / 2f).coerceIn(dp(8f), maxLeft)
        val top = (k.rect.top - cellH - dp(6f)).coerceAtLeast(dp(2f))
        popup = Popup(items, left, top, cellW, cellH).also {
            it.selected = ((lastX - left) / cellW).toInt().coerceIn(0, n - 1)
        }
        listener?.onKeyPressed(k)
        invalidate()
    }

    private fun resetTouch() {
        uiHandler.removeCallbacks(longPressRunnable)
        uiHandler.removeCallbacks(repeatRunnable)
        activeId = -1
        downKey = null
        popup = null
        moved = false
        gliding = false
        longPressed = false
        repeating = false
        cursorMode = false
        trail.clear()
        glideChars.clear()
        lastGlideKey = null
    }

    companion object {
        private const val BG = 0xFF000000.toInt()
        private const val WHITE = 0xFFFFFFFF.toInt()
        private const val LABEL = 0xFFE6E6E6.toInt()
        private const val FUNC = 0xFFBDBDBD.toInt()
        private const val PRESSED = 0xFF262626.toInt()
        private const val SPACE_BG = 0xFF1C1C1C.toInt()
        private const val SPACE_PRESSED = 0xFF2E2E2E.toInt()
        private const val SPACE_TEXT = 0xFF6E6E6E.toInt()
        private const val SPACE_ACTIVE = 0xFFBDBDBD.toInt()
        private const val SPACE_DIM = 0xFF4A4A4A.toInt()
        private const val HINT = 0xFF8A8A8A.toInt()
        private const val BAND = 0xFF161616.toInt()
        private const val POPUP_BG = 0xFF2B2B2B.toInt()
        private const val POPUP_SEL = 0xFFE0E0E0.toInt()
        private const val TRAIL = 0x66FFFFFF
    }
}
