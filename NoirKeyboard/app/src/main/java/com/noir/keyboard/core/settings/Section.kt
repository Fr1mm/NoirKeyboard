package com.noir.keyboard.core.settings

import com.noir.keyboard.core.icons.IconPaths

/** Шесть разделов настроек — общие для панели в клавиатуре и для приложения. */
enum class Section(val title: String, val iconPath: String) {
    LANGUAGES("Языки", IconPaths.GLOBE),
    APPEARANCE("Вид", IconPaths.PENCIL),
    GESTURES("Жесты", IconPaths.GESTURE),
    INPUT("Ввод", IconPaths.KEYBOARD),
    DICTIONARY("Словарь", IconPaths.BOOK),
    SOUND("Звук", IconPaths.MUSIC);

    companion object {
        const val EXTRA = "com.noir.keyboard.SECTION"
        fun from(name: String?): Section? = values().firstOrNull { it.name == name }
    }
}
