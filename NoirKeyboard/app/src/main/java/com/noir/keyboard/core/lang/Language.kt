package com.noir.keyboard.core.lang

import java.util.Locale
import kotlin.math.abs

private val LATIN_ALTERNATES: Map<Char, String> = mapOf(
    'a' to "àáâäãåāąæ", 'c' to "çćč", 'd' to "ď", 'e' to "èéêëēęě", 'g' to "ğ",
    'i' to "ìíîïīı", 'l' to "ł", 'n' to "ñńň", 'o' to "òóôöõøœō", 'r' to "ř",
    's' to "ßśšş", 't' to "ť", 'u' to "ùúûüūů", 'y' to "ýÿ", 'z' to "žźż",
)

private val CYRILLIC_ALTERNATES: Map<Char, String> = mapOf(
    'е' to "ё", 'ь' to "ъ", 'и' to "іїй", 'г' to "ґ", 'у' to "ў", 'к' to "қ", 'н' to "ң", 'о' to "ө",
)

/**
 * Описание языка: раскладка из трёх буквенных рядов + метаданные.
 * Третий ряд размещается между Shift и Backspace.
 */
class Language(
    val code: String,
    val nameRu: String,
    val nativeName: String,
    val englishName: String,
    val rows: List<String>,
    val cyrillic: Boolean = false,
    val currency: String = "€",
) {
    val locale: Locale = Locale.forLanguageTag(code)
    val modeLabel: String get() = if (cyrillic) "АБВ" else "ABC"
    val alternates: Map<Char, String> = if (cyrillic) CYRILLIC_ALTERNATES else LATIN_ALTERNATES

    /** Соседние клавиши — для автокоррекции с учётом «промахов» пальцем. */
    val neighbors: Map<Char, Set<Char>> by lazy {
        val offsets = floatArrayOf(0f, 0.5f, 1.5f)
        val pos = HashMap<Char, Pair<Int, Float>>()
        rows.forEachIndexed { r, s ->
            s.forEachIndexed { i, c -> pos[c] = r to (i + offsets[minOf(r, 2)]) }
        }
        pos.mapValues { (c, p) ->
            pos.filter { (o, q) ->
                o != c && abs(q.first - p.first) <= 1 && abs(q.second - p.second) <= 1.01f
            }.keys
        }
    }

    fun isAlternate(a: Char, b: Char): Boolean =
        alternates[a]?.contains(b) == true || alternates[b]?.contains(a) == true
}

object LanguageRegistry {
    private val QWERTY = listOf("qwertyuiop", "asdfghjkl", "zxcvbnm")

    val ALL: List<Language> = listOf(
        Language("en", "Английский", "English", "English", QWERTY, currency = "$"),
        Language("ru", "Русский", "Русский", "Russian",
            listOf("йцукенгшщзх", "фывапролджэ", "ячсмитьбю"), cyrillic = true, currency = "₽"),
        Language("uk", "Украинский", "Українська", "Ukrainian",
            listOf("йцукенгшщзхї", "фівапролджє", "ячсмитьбю"), cyrillic = true, currency = "₴"),
        Language("be", "Белорусский", "Беларуская", "Belarusian",
            listOf("йцукенгшўзх", "фывапролджэ", "ячсмітьбю"), cyrillic = true, currency = "₽"),
        Language("kk", "Казахский", "Қазақ тілі", "Kazakh",
            listOf("йцукенгшщзх", "фывапролджэ", "ячсмитьбю"), cyrillic = true, currency = "₸"),
        Language("de", "Немецкий", "Deutsch", "German",
            listOf("qwertzuiopü", "asdfghjklöä", "yxcvbnm")),
        Language("fr", "Французский", "Français", "French",
            listOf("azertyuiop", "qsdfghjklm", "wxcvbn")),
        Language("es", "Испанский", "Español", "Spanish",
            listOf("qwertyuiop", "asdfghjklñ", "zxcvbnm")),
        Language("it", "Итальянский", "Italiano", "Italian", QWERTY),
        Language("pt", "Португальский", "Português", "Portuguese", QWERTY),
        Language("pl", "Польский", "Polski", "Polish", QWERTY, currency = "zł"),
        Language("tr", "Турецкий", "Türkçe", "Turkish",
            listOf("qwertyuıopğü", "asdfghjklşi", "zxcvbnmöç"), currency = "₺"),
        Language("az", "Азербайджанский", "Azərbaycan", "Azerbaijani",
            listOf("qüertyuiopöğ", "asdfghjklıə", "zxcvbnmçş"), currency = "₼"),
        Language("sq", "Албанский", "Shqip", "Albanian",
            listOf("qwertzuiopç", "asdfghjklë", "yxcvbnm")),
    )

    private val byCode = ALL.associateBy { it.code }

    val DEFAULT: Language get() = byCode.getValue("en")

    fun get(code: String): Language? = byCode[code]
}
