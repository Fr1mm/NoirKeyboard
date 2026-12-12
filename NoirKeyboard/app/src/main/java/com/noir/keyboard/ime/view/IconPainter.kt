package com.noir.keyboard.ime.view

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import androidx.core.graphics.PathParser

/** Рисует векторные иконки из IconPaths на Canvas с кешированием Path. */
class IconPainter {
    private val cache = HashMap<String, Path>()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }

    fun draw(canvas: Canvas, data: String, cx: Float, cy: Float, size: Float, color: Int) {
        val path = cache.getOrPut(data) { PathParser.createPathFromPathData(data) }
        paint.color = color
        canvas.save()
        canvas.translate(cx - size / 2f, cy - size / 2f)
        canvas.scale(size / 24f, size / 24f)
        canvas.drawPath(path, paint)
        canvas.restore()
    }
}
