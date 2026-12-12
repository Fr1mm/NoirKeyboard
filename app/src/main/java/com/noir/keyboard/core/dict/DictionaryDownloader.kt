package com.noir.keyboard.core.dict

import android.content.Context
import com.noir.keyboard.core.settings.Prefs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

/** Готовые варианты словаря (проект FrequencyWords, данные CC BY-SA 4.0). */
enum class DictPreset(val title: String, val limit: Int, val full: Boolean) {
    BASIC("Базовый — 10 000 слов", 10_000, false),
    STANDARD("Стандартный — 50 000 слов", 50_000, false),
    EXTENDED("Расширенный — до 200 000 слов", 200_000, true),
}

/** Откуда брать словарь: готовый вариант или свой файл по ссылке («слово» или «слово частота» в строке). */
sealed interface DictSource {
    data class Preset(val preset: DictPreset) : DictSource
    data class Custom(val url: String) : DictSource

    companion object {
        fun encode(s: DictSource): String = when (s) {
            is Preset -> "P:${s.preset.name}"
            is Custom -> "U:${s.url}"
        }

        fun decode(v: String?): DictSource = when {
            v == null -> Preset(DictPreset.STANDARD)
            v.startsWith("U:") -> Custom(v.substring(2))
            else -> Preset(runCatching { DictPreset.valueOf(v.removePrefix("P:")) }.getOrDefault(DictPreset.STANDARD))
        }
    }
}

object DictionaryDownloader {
    private const val BASE_URL = "https://raw.githubusercontent.com/hermitdave/FrequencyWords/master/content"
    private val YEARS = listOf("2018", "2016")
    private const val CUSTOM_LIMIT = 500_000

    fun download(context: Context, code: String, source: DictSource, onProgress: (Float) -> Unit): Int {
        when (source) {
            is DictSource.Custom -> {
                val url = source.url.trim()
                if (!url.startsWith("http://") && !url.startsWith("https://")) throw IOException("Нужна ссылка http(s)")
                return downloadFrom(context, code, url, CUSTOM_LIMIT, 200, byBytes = true, onProgress = onProgress)
            }
            is DictSource.Preset -> {
                val urls = ArrayList<Pair<String, Int>>()
                if (source.preset.full) YEARS.forEach { urls += "$BASE_URL/$it/$code/${code}_full.txt" to source.preset.limit }
                YEARS.forEach { urls += "$BASE_URL/$it/$code/${code}_50k.txt" to minOf(source.preset.limit, 50_000) }
                var lastError: Exception? = null
                for ((url, limit) in urls) {
                    try {
                        return downloadFrom(context, code, url, limit, 1000, byBytes = false, onProgress = onProgress)
                    } catch (e: Exception) {
                        lastError = e
                    }
                }
                throw lastError ?: IOException("Не удалось скачать словарь")
            }
        }
    }

    private fun downloadFrom(
        context: Context, code: String, url: String, limit: Int, minWords: Int,
        byBytes: Boolean, onProgress: (Float) -> Unit,
    ): Int {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.connectTimeout = 15_000
        conn.readTimeout = 30_000
        try {
            if (conn.responseCode != HttpURLConnection.HTTP_OK) throw IOException("HTTP ${conn.responseCode}")
            val total = conn.contentLengthLong
            val locale = Locale.forLanguageTag(code)
            val words = ArrayList<String>(minOf(limit, 60_000))
            val seen = HashSet<String>()
            var readBytes = 0L
            conn.inputStream.bufferedReader(Charsets.UTF_8).use { r ->
                while (words.size < limit) {
                    val line = r.readLine() ?: break
                    readBytes += line.length + 1
                    val w = line.substringBefore(' ').substringBefore('\t').trim().lowercase(locale)
                    if (w.isNotEmpty() && w.all { it.isLetter() || it == '\'' || it == '-' } && seen.add(w)) {
                        words += w
                        if (words.size % 2000 == 0) {
                            val p = if (byBytes && total > 0) readBytes.toFloat() / total else words.size.toFloat() / limit
                            onProgress(p.coerceIn(0f, 0.99f))
                        }
                    }
                }
            }
            if (words.size < minWords) throw IOException("Словарь слишком маленький")
            val dir = File(context.filesDir, "dict").apply { mkdirs() }
            val tmp = File(dir, "$code.tmp")
            tmp.writeText(words.joinToString("\n"), Charsets.UTF_8)
            val target = File(dir, "$code.txt")
            if (target.exists()) target.delete()
            if (!tmp.renameTo(target)) throw IOException("Не удалось сохранить словарь")
            onProgress(1f)
            return words.size
        } finally {
            conn.disconnect()
        }
    }
}

sealed interface DownloadState {
    data class Running(val progress: Float) : DownloadState
    data class Failed(val message: String) : DownloadState
    data object Done : DownloadState
}

/** Фоновые загрузки, не зависящие от жизненного цикла экрана. */
object DictionaryDownloads {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val _state = MutableStateFlow<Map<String, DownloadState>>(emptyMap())
    val state: StateFlow<Map<String, DownloadState>> = _state.asStateFlow()

    /** [source] = null — использовать последний выбранный вариант (по умолчанию «Стандартный»). */
    fun start(context: Context, code: String, source: DictSource? = null) {
        if (_state.value[code] is DownloadState.Running) return
        val app = context.applicationContext
        val prefs = Prefs(app)
        val src = source ?: DictSource.decode(prefs.dictSource(code))
        set(code, DownloadState.Running(0f))
        scope.launch {
            val result = runCatching {
                DictionaryDownloader.download(app, code, src) { p -> set(code, DownloadState.Running(p)) }
            }
            val count = result.getOrNull()
            if (count != null) {
                prefs.setDictSource(code, DictSource.encode(src))
                prefs.setDictInfo(code, "${formatCount(count)} слов")
                DictionaryManager.reload(code)
                set(code, DownloadState.Done)
            } else {
                set(code, DownloadState.Failed(result.exceptionOrNull()?.message ?: "Ошибка"))
            }
        }
    }

    private fun formatCount(n: Int): String = n.toString().reversed().chunked(3).joinToString(" ").reversed()

    private fun set(code: String, s: DownloadState) {
        _state.update { it + (code to s) }
    }
}
