package com.noir.keyboard.core.dict

/**
 * Неизменяемый частотный словарь: отсортированный массив для префиксного поиска,
 * хеш-индекс и корзины «первая буква + длина» для быстрого поиска похожих слов.
 */
class WordList private constructor(
    private val words: Array<String>,
    private val freqs: IntArray,
    val topWords: List<String>,
    private val topByFirst: Map<Char, List<String>>,
) {
    private val index = HashMap<String, Int>(words.size * 2).apply {
        words.forEachIndexed { i, w -> put(w, i) }
    }

    private val buckets: HashMap<Int, IntArray> = run {
        val counts = HashMap<Int, Int>()
        for (w in words) {
            val k = key(w[0], w.length)
            counts[k] = (counts[k] ?: 0) + 1
        }
        val arrays = HashMap<Int, IntArray>(counts.size * 2)
        for ((k, c) in counts) arrays[k] = IntArray(c)
        val fill = HashMap<Int, Int>()
        words.forEachIndexed { i, w ->
            val k = key(w[0], w.length)
            val pos = fill[k] ?: 0
            arrays.getValue(k)[pos] = i
            fill[k] = pos + 1
        }
        arrays
    }

    val size: Int get() = words.size

    private fun key(first: Char, len: Int) = (first.code shl 8) or minOf(len, 255)

    fun contains(word: String): Boolean = index.containsKey(word)

    fun frequency(word: String): Int = index[word]?.let { freqs[it] } ?: 0

    fun wordAt(i: Int): String = words[i]
    fun freqAt(i: Int): Int = freqs[i]

    fun lowerBound(prefix: String): Int {
        var lo = 0
        var hi = words.size
        while (lo < hi) {
            val mid = (lo + hi) ushr 1
            if (words[mid] < prefix) lo = mid + 1 else hi = mid
        }
        return lo
    }

    inline fun forEachWithPrefix(prefix: String, action: (String, Int) -> Unit) {
        if (prefix.isEmpty()) return
        var i = lowerBound(prefix)
        while (i < size && wordAt(i).startsWith(prefix)) {
            action(wordAt(i), freqAt(i))
            i++
        }
    }

    /** true, если есть слово длиннее [prefix], начинающееся с него. */
    fun hasLongerWithPrefix(prefix: String): Boolean {
        if (prefix.isEmpty()) return false
        var i = lowerBound(prefix)
        if (i < words.size && words[i] == prefix) i++
        return i < words.size && words[i].startsWith(prefix)
    }

    /** Слова, начинающиеся с [first], длиной [minLen]..[maxLen] — без перебора всего словаря. */
    fun forEachCandidate(first: Char, minLen: Int, maxLen: Int, action: (String, Int) -> Unit) {
        for (len in maxOf(1, minLen)..maxLen) {
            val arr = buckets[key(first, len)] ?: continue
            for (i in arr) action(words[i], freqs[i])
        }
    }

    fun topWithFirst(c: Char): List<String> = topByFirst[c] ?: emptyList()

    companion object {
        val EMPTY = WordList(emptyArray<String>(), IntArray(0), emptyList(), emptyMap())

        /** [ranked] — слова в порядке убывания частоты (как в частотных списках). */
        fun fromRanked(ranked: List<String>): WordList {
            val rank = LinkedHashMap<String, Int>()
            for (w in ranked) if (w.isNotEmpty() && !rank.containsKey(w)) rank[w] = rank.size
            val sorted = rank.keys.toTypedArray()
            sorted.sort()
            val f = IntArray(sorted.size) { 1_000_000 / (rank.getValue(sorted[it]) + 1) + 1 }
            val topFirst = HashMap<Char, ArrayList<String>>()
            for (w in rank.keys) {
                val list = topFirst.getOrPut(w[0]) { ArrayList() }
                if (list.size < 12) list += w
            }
            return WordList(sorted, f, rank.keys.take(40), topFirst)
        }
    }
}
