package com.noir.keyboard.core.dict

import com.noir.keyboard.core.lang.Language
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ln
import kotlin.math.pow

/**
 * Три ячейки строки подсказок: [левая, центральная, правая].
 * [highlighted] — ячейка, которая будет подставлена автозаменой при пробеле.
 * [literalSlot] — ячейка с введённым «как есть» словом (нажатие добавляет его в словарь).
 */
data class SuggestionStrip(
    val slots: List<String?>,
    val highlighted: Int = -1,
    val literalSlot: Int = -1,
) {
    companion object {
        val EMPTY = SuggestionStrip(listOf(null, null, null))
        fun centered(words: List<String>) =
            SuggestionStrip(listOf(words.getOrNull(1), words.getOrNull(0), words.getOrNull(2)))
    }
}

/** Подсказки, автокоррекция, предсказание следующего слова и распознавание свайп-ввода. */
class SuggestionEngine {

    companion object {
        const val USER_MIN = 2
        private const val USER_WEIGHT = 15_000.0
        private const val MIN_CORRECTION_FREQ = 40
    }

    private fun userScore(count: Int) = count * USER_WEIGHT

    private fun freqOf(wl: WordList, user: Map<String, Int>, w: String): Double {
        val u = user[w] ?: 0
        return maxOf(wl.frequency(w).toDouble(), if (u >= USER_MIN) userScore(u) else 0.0)
    }

    private fun searchDistance(len: Int) = when {
        len <= 3 -> 2
        len <= 5 -> 3
        else -> 4
    }

    private fun correctionDistance(len: Int) = when {
        len < 3 -> -1
        len <= 4 -> 2
        len <= 7 -> 3
        else -> 4
    }

    fun suggest(lang: Language, typedRaw: String, autoCorrect: Boolean, completions: Boolean): SuggestionStrip {
        val loc = lang.locale
        val typed = typedRaw.lowercase(loc)
        val wl = DictionaryManager.wordList(lang.code)
        val user = DictionaryManager.userWords(lang.code)
        val scores = HashMap<String, Double>()
        fun put(w: String, s: Double) {
            if (s > (scores[w] ?: 0.0)) scores[w] = s
        }

        val exact = freqOf(wl, user, typed)
        if (exact > 0) put(typed, exact * 4.0)
        if (completions) {
            wl.forEachWithPrefix(typed) { w, f -> if (w != typed) put(w, f.toDouble()) }
            for ((w, c) in user) {
                if (c >= USER_MIN && w.length > typed.length && w.startsWith(typed)) put(w, userScore(c))
            }
        }
        val fuzzy = if (typed.length >= 2) fuzzyMatches(lang, wl, user, typed, searchDistance(typed.length)) else emptyList()
        for ((w, d) in fuzzy) put(w, freqOf(wl, user, w) * 0.12.pow(d / 2.0))

        val ranked = scores.entries.sortedByDescending { it.value }.map { it.key }
        val correction = if (autoCorrect) pickCorrection(typed, exact, fuzzy, wl, user) else null
        val case = { w: String -> matchCase(w, typedRaw, loc) }

        if (correction != null) {
            val other = ranked.firstOrNull { it != correction && it != typed }
            return SuggestionStrip(listOf(typedRaw, case(correction), other?.let(case)), highlighted = 1, literalSlot = 0)
        }
        val top = ranked.take(3).map(case)
        if (exact <= 0) {
            val others = top.filter { it != typedRaw }
            return SuggestionStrip(listOf(typedRaw, others.getOrNull(0), others.getOrNull(1)), literalSlot = 0)
        }
        return SuggestionStrip.centered(top)
    }

    /** Слово для автозамены при нажатии пробела (с учётом регистра) или null. */
    fun autoCorrection(lang: Language, typedRaw: String): String? {
        val typed = typedRaw.lowercase(lang.locale)
        if (typed.length < 3 || typed.any { it.isDigit() }) return null
        val wl = DictionaryManager.wordList(lang.code)
        if (wl.size == 0) return null
        val user = DictionaryManager.userWords(lang.code)
        val exact = freqOf(wl, user, typed)
        if (exact > 0) return null
        val fuzzy = fuzzyMatches(lang, wl, user, typed, correctionDistance(typed.length))
        return pickCorrection(typed, exact, fuzzy, wl, user)?.let { matchCase(it, typedRaw, lang.locale) }
    }

    private fun pickCorrection(
        typed: String, exact: Double, fuzzy: List<Pair<String, Int>>, wl: WordList, user: Map<String, Int>,
    ): String? {
        val limit = correctionDistance(typed.length)
        if (limit < 0 || exact > 0) return null
        var best: String? = null
        var bestScore = 0.0
        for ((w, d) in fuzzy) {
            if (d > limit || w == typed) continue
            val f = freqOf(wl, user, w)
            if (f < MIN_CORRECTION_FREQ) continue
            val s = f * 0.12.pow(d / 2.0)
            if (s > bestScore) {
                bestScore = s
                best = w
            }
        }
        return best
    }

    private fun fuzzyMatches(
        lang: Language, wl: WordList, user: Map<String, Int>, typed: String, maxD: Int,
    ): List<Pair<String, Int>> {
        val result = ArrayList<Pair<String, Int>>()
        val firsts = LinkedHashSet<Char>()
        val f0 = typed[0]
        firsts += f0
        lang.neighbors[f0]?.let { firsts.addAll(it) }
        lang.alternates[f0]?.forEach { firsts += it }
        for (c in firsts) {
            wl.forEachWithPrefix(c.toString()) { w, _ ->
                if (abs(w.length - typed.length) <= 2) {
                    val d = distance(typed, w, lang, maxD)
                    if (d <= maxD) result += w to d
                }
            }
        }
        for ((w, cnt) in user) {
            if (cnt >= USER_MIN && w.isNotEmpty() && w[0] in firsts && !wl.contains(w) &&
                abs(w.length - typed.length) <= 2
            ) {
                val d = distance(typed, w, lang, maxD)
                if (d <= maxD) result += w to d
            }
        }
        return result
    }

    /**
     * Взвешенное расстояние Дамерау–Левенштейна (OSA), стоимость ×2:
     * замена соседней клавишей / буквой с диакритикой = 1, остальные операции = 2.
     */
    fun distance(a: String, b: String, lang: Language, max: Int): Int {
        val n = a.length
        val m = b.length
        if (abs(n - m) * 2 > max) return max + 1
        val d = Array(n + 1) { IntArray(m + 1) }
        for (i in 0..n) d[i][0] = i * 2
        for (j in 0..m) d[0][j] = j * 2
        for (i in 1..n) {
            var rowMin = Int.MAX_VALUE
            for (j in 1..m) {
                val ca = a[i - 1]
                val cb = b[j - 1]
                val sub = when {
                    ca == cb -> 0
                    lang.neighbors[ca]?.contains(cb) == true || lang.isAlternate(ca, cb) -> 1
                    else -> 2
                }
                var v = minOf(d[i - 1][j] + 2, d[i][j - 1] + 2, d[i - 1][j - 1] + sub)
                if (i > 1 && j > 1 && ca == b[j - 2] && a[i - 2] == cb) v = minOf(v, d[i - 2][j - 2] + 2)
                d[i][j] = v
                if (v < rowMin) rowMin = v
            }
            if (rowMin > max) return max + 1
        }
        return d[n][m]
    }

    /** Предсказание следующего слова по выученным парам слов + самые частые слова. */
    fun predict(lang: Language, prev: String?, capitalize: Boolean): SuggestionStrip {
        val result = LinkedHashSet<String>()
        if (prev != null) result.addAll(DictionaryManager.nextWords(lang.code, prev.lowercase(lang.locale), 3))
        if (result.size < 3) {
            for (w in DictionaryManager.wordList(lang.code).topWords) {
                if (result.size >= 3) break
                result += w
            }
        }
        val words = result.take(3).map { w ->
            if (capitalize) w.replaceFirstChar { it.titlecase(lang.locale) } else w
        }
        return SuggestionStrip.centered(words)
    }

    /**
     * Свайп-ввод: [path] — последовательность клавиш, через которые прошёл палец.
     * Кандидат должен начинаться с первой клавиши, заканчиваться на последней (или соседней)
     * и его буквы должны встречаться в пути по порядку.
     */
    fun decodeGlide(lang: Language, path: String, limit: Int): List<String> {
        val loc = lang.locale
        val seq = path.lowercase(loc)
        if (seq.length < 2) return emptyList()
        val wl = DictionaryManager.wordList(lang.code)
        val user = DictionaryManager.userWords(lang.code)
        val first = seq.first()
        val last = seq.last()
        val lastSet = HashSet<Char>().apply {
            add(last)
            lang.neighbors[last]?.let { addAll(it) }
        }
        val candidates = HashMap<String, Double>()

        fun consider(w: String, f: Double) {
            if (w.length < 2 || w.last() !in lastSet) return
            val dd = dedup(w)
            if (dd.length > seq.length || !isSubsequence(dd, seq)) return
            var s = ln(f + 1) + 7.0 * dd.length / seq.length
            if (w.last() != last) s -= 1.5
            if (s > (candidates[w] ?: Double.NEGATIVE_INFINITY)) candidates[w] = s
        }

        wl.forEachWithPrefix(first.toString()) { w, f -> consider(w, f.toDouble()) }
        for ((w, c) in user) {
            if (c >= USER_MIN && w.isNotEmpty() && w[0] == first) consider(w, userScore(c))
        }
        return candidates.entries.sortedByDescending { it.value }.take(limit).map { it.key }
    }

    private fun dedup(w: String): String {
        val sb = StringBuilder(w.length)
        for (c in w) if (sb.isEmpty() || sb[sb.length - 1] != c) sb.append(c)
        return sb.toString()
    }

    private fun isSubsequence(word: String, seq: String): Boolean {
        var j = 0
        for (c in seq) {
            if (j < word.length && word[j] == c) j++
        }
        return j == word.length
    }

    private fun matchCase(word: String, typed: String, loc: Locale): String = when {
        typed.length > 1 && typed.all { !it.isLetter() || it.isUpperCase() } -> word.uppercase(loc)
        typed.isNotEmpty() && typed[0].isUpperCase() -> word.replaceFirstChar { it.titlecase(loc) }
        else -> word
    }
}
