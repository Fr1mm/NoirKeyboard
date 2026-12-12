package com.noir.keyboard.core.dict

/**
 * Неизменяемый частотный словарь: отсортированный массив для префиксного поиска
 * + хеш-индекс для быстрых проверок. Частота считается по закону Ципфа от ранга.
 */
class WordList private constructor(
    private val words: Array<String>,
    private val freqs: IntArray,
    val topWords: List<String>,
) {
    private val index = HashMap<String, Int>(words.size * 2).apply {
        words.forEachIndexed { i, w -> put(w, i) }
    }

    val size: Int get() = words.size

    fun contains(word: String): Boolean = index.containsKey(word)

    fun frequency(word: String): Int = index[word]?.let { freqs[it] } ?: 0

    inline fun forEachWithPrefix(prefix: String, action: (String, Int) -> Unit) {
        if (prefix.isEmpty()) return
        var i = lowerBound(prefix)
        while (i < size && wordAt(i).startsWith(prefix)) {
            action(wordAt(i), freqAt(i))
            i++
        }
    }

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

    companion object {
        val EMPTY = WordList(emptyArray<String>(), IntArray(0), emptyList())

        /** [ranked] — слова в порядке убывания частоты (как в частотных списках). */
        fun fromRanked(ranked: List<String>): WordList {
            val rank = LinkedHashMap<String, Int>()
            for (w in ranked) if (!rank.containsKey(w)) rank[w] = rank.size
            val sorted = rank.keys.toTypedArray()
            sorted.sort()
            val f = IntArray(sorted.size) { 1_000_000 / (rank.getValue(sorted[it]) + 1) + 1 }
            return WordList(sorted, f, rank.keys.take(40))
        }
    }
}
