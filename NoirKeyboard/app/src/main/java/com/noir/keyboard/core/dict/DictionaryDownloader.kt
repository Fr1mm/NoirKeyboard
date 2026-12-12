package com.noir.keyboard.core.dict

import android.content.Context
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

/**
 * Скачивает языковой пакет — частотный список из 50 000 слов
 * (проект FrequencyWords, лицензия данных CC BY-SA 4.0).
 * Источник можно заменить в [BASE_URL] на свой сервер с тем же форматом «слово частота».
 */
object DictionaryDownloader {
    private const val BASE_URL = "https://raw.githubusercontent.com/hermitdave/FrequencyWords/master/content"
    private val YEARS = listOf("2018", "2016")

    fun download(context: Context, code: String, onProgress: (Float) -> Unit): Int {
        var lastError: Exception? = null
        for (year in YEARS) {
            try {
                return downloadFrom(context, code, "$BASE_URL/$year/$code/${code}_50k.txt", onProgress)
            } catch (e: Exception) {
                lastError = e
            }
        }
        throw lastError ?: IOException("Не удалось скачать словарь")
    }

    private fun downloadFrom(context: Context, code: String, url: String, onProgress: (Float) -> Unit): Int {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.connectTimeout = 15_000
        conn.readTimeout = 30_000
        try {
            if (conn.responseCode != HttpURLConnection.HTTP_OK) throw IOException("HTTP ${conn.responseCode}")
            val total = conn.contentLengthLong
            val locale = Locale.forLanguageTag(code)
            val words = ArrayList<String>(50_000)
            val seen = HashSet<String>()
            var readBytes = 0L
            conn.inputStream.bufferedReader(Charsets.UTF_8).useLines { lines ->
                lines.forEach { line ->
                    readBytes += line.toByteArray(Charsets.UTF_8).size + 1
                    val w = line.substringBefore(' ').trim().lowercase(locale)
                    if (w.isNotEmpty() && w.all { it.isLetter() || it == '\'' || it == '-' } && seen.add(w)) {
                        words += w
                        if (words.size % 2500 == 0 && total > 0) {
                            onProgress((readBytes.toFloat() / total).coerceIn(0f, 0.99f))
                        }
                    }
                }
            }
            if (words.size < 1000) throw IOException("Словарь слишком маленький")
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

    fun start(context: Context, code: String) {
        if (_state.value[code] is DownloadState.Running) return
        val app = context.applicationContext
        set(code, DownloadState.Running(0f))
        scope.launch {
            val result = runCatching {
                DictionaryDownloader.download(app, code) { p -> set(code, DownloadState.Running(p)) }
            }
            if (result.isSuccess) {
                DictionaryManager.reload(code)
                set(code, DownloadState.Done)
            } else {
                set(code, DownloadState.Failed(result.exceptionOrNull()?.message ?: "Ошибка"))
            }
        }
    }

    private fun set(code: String, s: DownloadState) {
        _state.update { it + (code to s) }
    }
}
