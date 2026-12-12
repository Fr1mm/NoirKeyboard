package com.noir.keyboard.ime.keyboard

import android.graphics.RectF

enum class KeyCode { CHAR, SHIFT, DELETE, ENTER, SPACE, TO_NUMBERS, TO_SYMBOLS, TO_LETTERS, EMOJI, MIC, GLOBE, EMOJI_PREV, EMOJI_NEXT }

enum class Mode { LETTERS, NUMBERS, SYMBOLS, EMOJI }

class Key(
    val code: KeyCode,
    val label: String = "",
    val text: String = label,
    val weight: Float = 1f,
    val popup: List<String> = emptyList(),
    val isLetter: Boolean = false,
) {
    /** Координаты на экране, вычисляются KeyboardView. */
    val rect = RectF()

    /** Заглавный вариант подписи (кешируется, чтобы не создавать строки при отрисовке). */
    var upper: String = label
}

/** [units] — своя ширина ряда в единицах клавиши (если не задана — берётся общая у раскладки). */
class Row(val keys: List<Key>, val leftPad: Float, val units: Float? = null)

/** [units] — ширина клавиатуры в «единицах» (1 единица = ширина обычной клавиши). */
class KeyboardLayout(val rows: List<Row>, val units: Float, val mode: Mode)
