package com.noir.keyboard.ime.keyboard

import com.noir.keyboard.core.lang.Language
import com.noir.keyboard.core.settings.ExtraKey
import com.noir.keyboard.core.settings.KeyboardConfig
import com.noir.keyboard.core.settings.LangSwitchMode

/** Собирает модель клавиатуры для текущего режима, языка и настроек. */
object KeyboardBuilder {
    private const val ROW0_SYMBOLS = "1234567890"
    private const val ROW1_SYMBOLS = "@#&*-+=()"
    private const val ROW2_SYMBOLS = "_$\"':;/!?"
    private const val CURRENCIES = "$€£¥₽₴₸₺"

    val PUNCTUATION = listOf(",", "?", "!", "'", "\"", "-", ":", ";", "…")

    private val SYMBOL_POPUPS = mapOf(
        "1" to "¹½⅓¼⅛", "2" to "²⅔", "3" to "³¾⅜", "4" to "⁴", "5" to "⅝", "7" to "⅞", "0" to "ⁿ∅",
        "-" to "–—_·", "(" to "<[{", ")" to ">]}", "\"" to "«»„“”", "'" to "‘’`", "?" to "¿",
        "!" to "¡", "*" to "★†‡", "/" to "\\|", "%" to "‰", "." to "…", "=" to "≠≈", "+" to "±",
        "&" to "§", "#" to "№", "{" to "<", "}" to ">",
    )

    fun build(mode: Mode, lang: Language, cfg: KeyboardConfig, emojiPage: Int): KeyboardLayout = when (mode) {
        Mode.LETTERS -> letters(lang, cfg)
        Mode.NUMBERS -> numbers(lang, cfg)
        Mode.SYMBOLS -> symbols(lang, cfg)
        Mode.EMOJI -> emoji(lang, emojiPage)
    }

    private fun row(units: Float, keys: List<Key>): Row {
        val sum = keys.sumOf { it.weight.toDouble() }.toFloat()
        return Row(keys, ((units - sum) / 2f).coerceAtLeast(0f))
    }

    private fun letters(lang: Language, cfg: KeyboardConfig): KeyboardLayout {
        val r = lang.rows
        val units = maxOf(10, r[0].length, r[1].length, r[2].length + 2).toFloat()
        val side = maxOf(1f, (units - r[2].length) / 2f)
        val rows = ArrayList<Row>()
        for (ri in 0..1) rows += row(units, r[ri].mapIndexed { i, c -> letterKey(lang, cfg, c, ri, i) })
        val third = ArrayList<Key>()
        third += Key(KeyCode.SHIFT, weight = side)
        r[2].forEachIndexed { i, c -> third += letterKey(lang, cfg, c, 2, i) }
        third += Key(KeyCode.DELETE, weight = side)
        rows += row(units, third)
        if (!cfg.minimal) rows += lettersBottom(units, cfg)
        return KeyboardLayout(rows, units, Mode.LETTERS)
    }

    private fun letterKey(lang: Language, cfg: KeyboardConfig, c: Char, rowIndex: Int, index: Int): Key {
        val popup = ArrayList<String>()
        if (cfg.longPressSymbols) {
            val syms = when (rowIndex) {
                0 -> ROW0_SYMBOLS
                1 -> ROW1_SYMBOLS
                else -> ROW2_SYMBOLS
            }
            if (index < syms.length) popup += syms[index].toString()
        }
        lang.alternates[c]?.forEach { popup += it.toString() }
        return Key(KeyCode.CHAR, c.toString(), c.toString(), 1f, popup, isLetter = true)
    }

    private fun lettersBottom(units: Float, cfg: KeyboardConfig): Row {
        val keys = ArrayList<Key>()
        keys += Key(KeyCode.TO_NUMBERS, "123", weight = 1.5f)
        extraKey(cfg)?.let { keys += it }
        if (cfg.langSwitch == LangSwitchMode.GLOBE_KEY && cfg.languages.size > 1) keys += Key(KeyCode.GLOBE)
        val fixed = keys.sumOf { it.weight.toDouble() }.toFloat() + 1f + 1.5f
        keys += Key(KeyCode.SPACE, text = " ", weight = (units - fixed).coerceAtLeast(2f))
        keys += Key(KeyCode.CHAR, ".", ".", popup = PUNCTUATION)
        keys += Key(KeyCode.ENTER, weight = 1.5f)
        return row(units, keys)
    }

    private fun sym(s: String, lang: Language? = null): Key {
        val popup = when {
            lang != null && s == lang.currency -> CURRENCIES.filter { it.toString() != s }.map { it.toString() }
            else -> (SYMBOL_POPUPS[s] ?: "").map { it.toString() }
        }
        return Key(KeyCode.CHAR, s, s, popup = popup)
    }

    /** Кнопка слева от пробела — настраивается пользователем. */
    private fun extraKey(cfg: KeyboardConfig): Key? = when (val k = cfg.extraKey) {
        ExtraKey.EMOJI -> Key(KeyCode.EMOJI)
        ExtraKey.MIC -> Key(KeyCode.MIC)
        ExtraKey.GLOBE -> Key(KeyCode.GLOBE)
        ExtraKey.NONE -> null
        else -> {
            val sym = k.symbol ?: ","
            Key(KeyCode.CHAR, sym, sym, popup = PUNCTUATION.filter { it != sym })
        }
    }

    private fun rowFull(keys: List<Key>): Row = Row(keys, 0f, units = keys.sumOf { it.weight.toDouble() }.toFloat())

    private fun numbers(lang: Language, cfg: KeyboardConfig): KeyboardLayout {
        val units = 10f
        val rows = ArrayList<Row>()
        rows += row(units, "1234567890".map { sym(it.toString()) })
        rows += rowFull(listOf("&", "/", ":", ";", "(", ")", "-", "+", lang.currency).map { sym(it, lang) })
        val third = ArrayList<Key>()
        third += Key(KeyCode.TO_SYMBOLS, "=\\<")
        listOf(".", ",", "?", "!", "'", "\"", "*", "#", "@").forEach { third += sym(it) }
        third += Key(KeyCode.DELETE)
        rows += rowFull(third)
        rows += symbolsBottom(units, lang, cfg)
        return KeyboardLayout(rows, units, Mode.NUMBERS)
    }

    private fun symbols(lang: Language, cfg: KeyboardConfig): KeyboardLayout {
        val units = 10f
        val rows = ArrayList<Row>()
        rows += row(units, "~`|•√π÷×¶∆".map { sym(it.toString()) })
        rows += row(units, "£€¥¢^°={}\\".map { sym(it.toString()) })
        val third = ArrayList<Key>()
        third += Key(KeyCode.TO_NUMBERS, "123", weight = 1.5f)
        "%©®™✓[]".forEach { third += sym(it.toString()) }
        third += Key(KeyCode.DELETE, weight = 1.5f)
        rows += row(units, third)
        rows += symbolsBottom(units, lang, cfg)
        return KeyboardLayout(rows, units, Mode.SYMBOLS)
    }

    private fun symbolsBottom(units: Float, lang: Language, cfg: KeyboardConfig): Row {
        val keys = ArrayList<Key>()
        keys += Key(KeyCode.TO_LETTERS, lang.modeLabel, weight = 1.5f)
        extraKey(cfg)?.let { keys += it }
        val fixed = keys.sumOf { it.weight.toDouble() }.toFloat() + 1f + 1.5f
        keys += Key(KeyCode.SPACE, text = " ", weight = (units - fixed).coerceAtLeast(2f))
        keys += Key(KeyCode.CHAR, ".", ".", popup = listOf("…"))
        keys += Key(KeyCode.ENTER, weight = 1.5f)
        return row(units, keys)
    }

    private fun emoji(lang: Language, page: Int): KeyboardLayout {
        val units = 8f
        val items = EmojiData.page(page)
        val rows = ArrayList<Row>()
        items.chunked(8).forEach { chunk -> rows += row(units, chunk.map { Key(KeyCode.CHAR, it, it) }) }
        while (rows.size < 4) rows += Row(emptyList(), 0f)
        rows += row(
            units,
            listOf(
                Key(KeyCode.TO_LETTERS, lang.modeLabel, weight = 1.5f),
                Key(KeyCode.EMOJI_PREV, "‹"),
                Key(KeyCode.SPACE, text = " ", weight = 3f),
                Key(KeyCode.EMOJI_NEXT, "›"),
                Key(KeyCode.DELETE, weight = 1.5f),
            )
        )
        return KeyboardLayout(rows, units, Mode.EMOJI)
    }
}
