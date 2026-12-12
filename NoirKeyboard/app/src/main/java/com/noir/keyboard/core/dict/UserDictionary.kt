package com.noir.keyboard.core.dict

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper

/** Пользовательский словарь: выученные слова и пары слов (для предсказания следующего слова). */
class UserDictionary(context: Context) : SQLiteOpenHelper(context, "user_dictionary.db", null, 1) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE words (lang TEXT NOT NULL, word TEXT NOT NULL, " +
                "count INTEGER NOT NULL DEFAULT 0, PRIMARY KEY(lang, word))"
        )
        db.execSQL(
            "CREATE TABLE bigrams (lang TEXT NOT NULL, w1 TEXT NOT NULL, w2 TEXT NOT NULL, " +
                "count INTEGER NOT NULL DEFAULT 0, PRIMARY KEY(lang, w1, w2))"
        )
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit

    fun addWord(lang: String, word: String, weight: Int) {
        val db = writableDatabase
        db.execSQL("INSERT OR IGNORE INTO words(lang, word, count) VALUES(?, ?, 0)", arrayOf<Any>(lang, word))
        db.execSQL("UPDATE words SET count = count + ? WHERE lang = ? AND word = ?", arrayOf<Any>(weight, lang, word))
    }

    fun addBigram(lang: String, w1: String, w2: String) {
        val db = writableDatabase
        db.execSQL("INSERT OR IGNORE INTO bigrams(lang, w1, w2, count) VALUES(?, ?, ?, 0)", arrayOf<Any>(lang, w1, w2))
        db.execSQL("UPDATE bigrams SET count = count + 1 WHERE lang = ? AND w1 = ? AND w2 = ?", arrayOf<Any>(lang, w1, w2))
    }

    fun loadWords(lang: String): Map<String, Int> {
        val result = HashMap<String, Int>()
        readableDatabase.rawQuery("SELECT word, count FROM words WHERE lang = ?", arrayOf(lang)).use { c ->
            while (c.moveToNext()) result[c.getString(0)] = c.getInt(1)
        }
        return result
    }

    fun loadBigrams(lang: String): List<Triple<String, String, Int>> {
        val result = ArrayList<Triple<String, String, Int>>()
        readableDatabase.rawQuery(
            "SELECT w1, w2, count FROM bigrams WHERE lang = ? ORDER BY count DESC LIMIT 30000",
            arrayOf(lang)
        ).use { c ->
            while (c.moveToNext()) result += Triple(c.getString(0), c.getString(1), c.getInt(2))
        }
        return result
    }

    fun wordCount(): Int =
        readableDatabase.rawQuery("SELECT COUNT(*) FROM words WHERE count >= 2", null).use { c ->
            if (c.moveToFirst()) c.getInt(0) else 0
        }

    fun clearAll() {
        writableDatabase.execSQL("DELETE FROM words")
        writableDatabase.execSQL("DELETE FROM bigrams")
    }
}
