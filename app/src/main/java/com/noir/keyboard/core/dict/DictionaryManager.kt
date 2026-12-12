package com.noir.keyboard.core.dict

import android.content.Context
import android.os.Handler
import android.os.Looper
import java.io.File
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executors

/**
 * Загружает словари (скачанный языковой пакет или встроенный стартовый список из assets),
 * хранит выученные слова и пары слов. Клавиатура и приложение настроек работают в одном
 * процессе, поэтому после скачивания пакета клавиатура подхватывает его сразу.
 */
object DictionaryManager {
    private lateinit var appContext: Context
    private lateinit var db: UserDictionary
    private val executor = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())

    private val lists = ConcurrentHashMap<String, WordList>()
    private val loading: MutableSet<String> = ConcurrentHashMap.newKeySet()
    private val userWords = ConcurrentHashMap<String, ConcurrentHashMap<String, Int>>()
    private val bigrams = ConcurrentHashMap<String, ConcurrentHashMap<String, ConcurrentHashMap<String, Int>>>()
    private val corrections = ConcurrentHashMap<String, ConcurrentHashMap<String, String>>()
    private val listeners = CopyOnWriteArrayList<() -> Unit>()

    @Synchronized
    fun init(context: Context) {
        if (::appContext.isInitialized) return
        appContext = context.applicationContext
        db = UserDictionary(appContext)
    }

    fun addListener(l: () -> Unit) { listeners += l }
    fun removeListener(l: () -> Unit) { listeners -= l }

    fun ensureLoaded(code: String) {
        if (lists.containsKey(code) || !loading.add(code)) return
        executor.execute { load(code) }
    }

    fun reload(code: String) {
        executor.execute { load(code) }
    }

    private fun load(code: String) {
        val list = WordList.fromRanked(readWords(code))
        val uw = ConcurrentHashMap(db.loadWords(code))
        val bg = ConcurrentHashMap<String, ConcurrentHashMap<String, Int>>()
        for ((w1, w2, c) in db.loadBigrams(code)) {
            bg.getOrPut(w1) { ConcurrentHashMap() }[w2] = c
        }
        corrections[code] = ConcurrentHashMap(db.loadCorrections(code))
        lists[code] = list
        userWords[code] = uw
        bigrams[code] = bg
        loading.remove(code)
        main.post { listeners.forEach { it() } }
    }

    private fun readWords(code: String): List<String> {
        val file = packFile(code)
        val lines: List<String> = try {
            if (file.exists()) file.readLines(Charsets.UTF_8)
            else appContext.assets.open("dict/$code.txt").bufferedReader(Charsets.UTF_8).use { it.readLines() }
        } catch (e: IOException) {
            emptyList()
        }
        return lines.map { it.trim() }.filter { it.isNotEmpty() }
    }

    fun packDir(): File = File(appContext.filesDir, "dict")
    fun packFile(code: String): File = File(packDir(), "$code.txt")
    fun hasPack(code: String): Boolean = ::appContext.isInitialized && packFile(code).exists()

    fun deletePack(code: String) {
        executor.execute {
            packFile(code).delete()
            lists.remove(code)
        }
    }

    fun wordList(code: String): WordList = lists[code] ?: WordList.EMPTY
    fun userWords(code: String): Map<String, Int> = userWords[code] ?: emptyMap()

    /** Сколько раз пользователь писал [word] после [prev]. */
    fun followCount(code: String, prev: String, word: String): Int =
        bigrams[code]?.get(prev)?.get(word) ?: 0

    /** Запомненное исправление для слова (в нижнем регистре): во что его менять. */
    fun correctionFor(code: String, shownLc: String): String? = corrections[code]?.get(shownLc)

    /** Запоминает пару «слово → исправление»; при [bothWays] и обратную, чтобы жест переключал туда-обратно. */
    fun rememberCorrection(code: String, shownLc: String, altLc: String, bothWays: Boolean) {
        if (!::appContext.isInitialized || shownLc == altLc) return
        val map = corrections.getOrPut(code) { ConcurrentHashMap() }
        map[shownLc] = altLc
        if (bothWays) map[altLc] = shownLc
        executor.execute {
            db.setCorrection(code, shownLc, altLc)
            if (bothWays) db.setCorrection(code, altLc, shownLc)
        }
    }

    fun nextWords(code: String, prev: String, limit: Int): List<String> =
        bigrams[code]?.get(prev)?.entries
            ?.sortedByDescending { it.value }
            ?.take(limit)
            ?.map { it.key }
            ?: emptyList()

    /** Запоминает слово (и пару «предыдущее → текущее»). */
    fun learn(code: String, word: String, prev: String?, weight: Int) {
        if (!::appContext.isInitialized) return
        userWords.getOrPut(code) { ConcurrentHashMap() }.merge(word, weight) { a, b -> a + b }
        if (prev != null) {
            bigrams.getOrPut(code) { ConcurrentHashMap() }
                .getOrPut(prev) { ConcurrentHashMap() }
                .merge(word, 1) { a, b -> a + b }
        }
        executor.execute {
            db.addWord(code, word, weight)
            if (prev != null) db.addBigram(code, prev, word)
        }
    }

    fun learnedWordCount(callback: (Int) -> Unit) {
        executor.execute {
            val n = db.wordCount()
            main.post { callback(n) }
        }
    }

    fun clearUserData() {
        userWords.values.forEach { it.clear() }
        bigrams.values.forEach { it.clear() }
        corrections.values.forEach { it.clear() }
        executor.execute {
            db.clearAll()
            main.post { listeners.forEach { it() } }
        }
    }
}
