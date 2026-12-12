package com.noir.keyboard.core.dict

import com.noir.keyboard.core.lang.Language
import com.noir.keyboard.core.settings.Level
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

/**
 * Подсказки, автокоррекция, предсказание и свайп-ввод. Потокобезопасен:
 * подсказки считаются в фоне, автозамена — в основном потоке.
 */
class SuggestionEngine {

    companion object {
        const val USER_MIN = 2
        private const val USER_WEIGHT = 15_000.0
        private val SCRATCH: ThreadLocal<Array<IntArray>> =
            ThreadLocal.withInitial { Array(40) { IntArray(40) } }
    }

    /** Параметры автозамены для каждого уровня силы. */
    private class Params(
        val maxDist: Int,
        val minLen: Int,
        val minFreq: Int,
        val skipCapitalized: Boolean,
        val skipPrefix: Boolean,
        val knownMin: Int,
    )

    private fun params(level: Level) = when (level) {
        // S — осторожно: только явные опечатки в частых словах
        Level.S -> Params(maxDist = 2, minLen = 4, minFreq = 200, skipCapitalized = true, skipPrefix = true, knownMin = 1)
        Level.M -> Params(maxDist = 3, minLen = 3, minFreq = 40, skipCapitalized = true, skipPrefix = true, knownMin = 2)
        // L — активно
        Level.L -> Params(maxDist = 4, minLen = 3, minFreq = 10, skipCapitalized = false, skipPrefix = false, knownMin = 2)
    }

    private fun userScore(count: Int) = count * USER_WEIGHT

    private fun freqOf(wl: WordList, user: Map<String, Int>, w: String, userMin: Int = USER_MIN): Double {
        val u = user[w] ?: 0
        return maxOf(wl.frequency(w).toDouble(), if (u >= userMin) userScore(u) else 0.0)
    }

    private fun searchDistance(len: Int) = when {
        len <= 3 -> 2
        len <= 5 -> 3
        else -> 4
    }

    private fun lengthLimit(len: Int) = when {
        len <= 4 -> 2
        len <= 7 -> 3
        else -> 4
    }

    fun suggest(
        lang: Language,
        typedRaw: String,
        strength: Level?,
        completions: Boolean,
        prev: String?,
    ): SuggestionStrip {
        val loc = lang.locale
        val typed = typedRaw.lowercase(loc)
        if (typed.isEmpty()) return SuggestionStrip.EMPTY
        val wl = DictionaryManager.wordList(lang.code)
        val user = DictionaryManager.userWords(lang.code)
        val scores = HashMap<String, Double>()
        fun put(w: String, s: Double) {
            if (s > (scores[w] ?: 0.0)) scores[w] = s
        }
        fun contextBonus(w: String): Double =
            if (prev != null && DictionaryManager.followCount(lang.code, prev, w) > 0) 3.0 else 1.0

        val exact = freqOf(wl, user, typed)
        if (exact > 0) put(typed, exact * 4.0)
        if (completions) {
            if (typed.length == 1) {
                for (w in wl.topWithFirst(typed[0])) if (w != typed) put(w, wl.frequency(w).toDouble())
            } else {
                wl.forEachWithPrefix(typed) { w, f -> if (w != typed) put(w, f.toDouble() * contextBonus(w)) }
            }
            for ((w, c) in user) {
                if (c >= USER_MIN && w.length > typed.length && w.startsWith(typed)) put(w, userScore(c))
            }
        }
        val fuzzy = if (typed.length >= 2) fuzzyMatches(lang, wl, user, typed, searchDistance(typed.length)) else emptyList()
        for ((w, d) in fuzzy) put(w, freqOf(wl, user, w) * 0.12.pow(d / 2.0) * contextBonus(w))

        val ranked = scores.entries.sortedByDescending { it.value }.map { it.key }
        val correction = strength?.let { pickCorrection(lang, typedRaw, wl, user, fuzzy, it, prev) }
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

    /** Слово для автозамены (с учётом регистра) или null. [strength] задаёт осторожность. */
    fun autoCorrection(lang: Language, typedRaw: String, strength: Level, prev: String?): String? {
        val typed = typedRaw.lowercase(lang.locale)
        val p = params(strength)
        if (typed.length < p.minLen) return null
        val wl = DictionaryManager.wordList(lang.code)
        if (wl.size == 0) return null
        val user = DictionaryManager.userWords(lang.code)
        val limit = minOf(p.maxDist, lengthLimit(typed.length))
        val fuzzy = fuzzyMatches(lang, wl, user, typed, limit)
        return pickCorrection(lang, typedRaw, wl, user, fuzzy, strength, prev)?.let { matchCase(it, typedRaw, lang.locale) }
    }

    private fun pickCorrection(
        lang: Language, typedRaw: String, wl: WordList, user: Map<String, Int>,
        fuzzy: List<Pair<String, Int>>, strength: Level, prev: String?,
    ): String? {
        val p = params(strength)
        val typed = typedRaw.lowercase(lang.locale)
        if (typed.length < p.minLen) return null
        if (typed.any { it.isDigit() || it == '\'' || it == '’' || it == '-' }) return null
        // имена, аббревиатуры, CamelCase
        if (typedRaw.drop(1).any { it.isUpperCase() }) return null
        if (p.skipCapitalized && typedRaw[0].isUpperCase()) return null
        if (freqOf(wl, user, typed, p.knownMin) > 0) return null
        if (p.skipPrefix && wl.hasLongerWithPrefix(typed)) return null
        // слово уже встречалось в этом контексте у пользователя
        if (prev != null && DictionaryManager.followCount(lang.code, prev, typed) > 0) return null

        val limit = minOf(p.maxDist, lengthLimit(typed.length))
        var best: String? = null
        var bestScore = 0.0
        for ((w, d) in fuzzy) {
            if (d > limit || w == typed) continue
            val f = freqOf(wl, user, w)
            if (f < p.minFreq) continue
            var s = f * 0.12.pow(d / 2.0)
            if (prev != null && DictionaryManager.followCount(lang.code, prev, w) > 0) s *= 3.0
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
        val minLen = typed.length - 2
        val maxLen = typed.length + 2
        for (c in firsts) {
            wl.forEachCandidate(c, minLen, maxLen) { w, _ ->
                val d = distance(typed, w, lang, maxD)
                if (d <= maxD) result += w to d
            }
        }
        for ((w, cnt) in user) {
            if (cnt >= USER_MIN && w.isNotEmpty() && w[0] in firsts && !wl.contains(w) &&
                w.length in minLen..maxLen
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
        if (abs(n - m) * 2 > max || n > 38 || m > 38) return max + 1
        val d = SCRATCH.get()!!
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
            if (w.length < 2 || w.length > seq.length + 2 || w.last() !in lastSet) return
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
