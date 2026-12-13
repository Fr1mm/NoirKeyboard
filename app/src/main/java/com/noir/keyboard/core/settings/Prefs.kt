package com.noir.keyboard.core.settings

import android.content.Context
import android.content.SharedPreferences
import kotlin.properties.ReadWriteProperty
import kotlin.reflect.KProperty

/** Высота ряда клавиш в dp для каждого варианта. */
enum class HeightOption(val dp: Int) { S(46), M(54), L(62), XL(70) }

/** Универсальная трёхступенчатая шкала (длина свайпа, время нажатия, размер символов). */
enum class Level { S, M, L }

enum class KeyFont(val title: String) { RB("Roboto"), RM("Roboto Medium"), CN("Condensed"), SR("Serif"), MN("Mono") }

/** Что делает кнопка слева от пробела. */
enum class ExtraKey(val title: String, val symbol: String? = null) {
    EMOJI("Смайлы"),
    MIC("Микрофон"),
    COMMA("Запятая", ","),
    QUESTION("Вопрос", "?"),
    EXCLAIM("Восклицание", "!"),
    APOSTROPHE("Апостроф", "'"),
    DASH("Тире", "-"),
    GLOBE("Язык"),
    NONE("Нет"),
}

enum class LangSwitchMode(val title: String) { SWIPE_SPACE("Свайп по пробелу"), GLOBE_KEY("Кнопка языка") }

/** Неизменяемый снимок настроек, который читает клавиатура. */
data class KeyboardConfig(
    val height: HeightOption,
    val minimal: Boolean,
    val extraPadding: Boolean,
    val font: KeyFont,
    val labelSize: Level,
    val showMiddleRow: Boolean,
    val extraKey: ExtraKey,
    val bgColor: Int,
    val textColor: Int,
    val pressedColor: Int,
    val middleRowShimmer: Boolean,
    val swipeLength: Level,
    val longPressTime: Level,
    val swipeRightSpace: Boolean,
    val glideTyping: Boolean,
    val swipeLeftLength: Level,
    val swipeUpLength: Level,
    val cursorSpeed: Level,
    val spaceHoldTime: Level,
    val longPressSymbols: Boolean,
    val doubleSpacePeriod: Boolean,
    val autoSpacePunct: Boolean,
    val caseAwareLayout: Boolean,
    val underlineWord: Boolean,
    val autoCorrect: Boolean,
    val autoCorrectStrength: Level,
    val autoCorrectAfterPunct: Boolean,
    val autoCapitalize: Boolean,
    val autoLearn: Boolean,
    val showSuggestions: Boolean,
    val predictive: Boolean,
    val sound: Boolean,
    val soundVolume: Int,
    val vibrate: Boolean,
    val vibrationStrength: Int,
    val languages: List<String>,
    val currentLanguage: String,
    val langSwitch: LangSwitchMode,
)

/**
 * Единое хранилище настроек. Приложение настроек пишет сюда,
 * клавиатура подписана на изменения и сразу перестраивается.
 */
class Prefs(context: Context) {
    val sp: SharedPreferences =
        context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    // ВИД
    var height by EnumPref("height", HeightOption.M, HeightOption.values())
    var minimal by BoolPref("minimal", false)
    var extraPadding by BoolPref("extra_padding", false)
    var font by EnumPref("font", KeyFont.RB, KeyFont.values())
    var labelSize by EnumPref("label_size", Level.M, Level.values())
    var showMiddleRow by BoolPref("show_middle_row", false)
    var extraKey by EnumPref("extra_key", ExtraKey.EMOJI, ExtraKey.values())
    var bgColor by IntPref("color_bg", DEFAULT_BG)
    var textColor by IntPref("color_text", DEFAULT_TEXT)
    var pressedColor by IntPref("color_pressed", DEFAULT_PRESSED)
    var middleRowShimmer by BoolPref("middle_row_shimmer", false)

    // ЖЕСТЫ
    var swipeLength by EnumPref("swipe_length", Level.M, Level.values())
    var longPressTime by EnumPref("long_press_time", Level.S, Level.values())
    var swipeRightSpace by BoolPref("swipe_right_space", false)
    var glideTyping by BoolPref("glide_typing", true)
    var swipeLeftLength by EnumPref("swipe_left_length", Level.M, Level.values())
    var swipeUpLength by EnumPref("swipe_up_length", Level.M, Level.values())
    var cursorSpeed by EnumPref("cursor_speed", Level.M, Level.values())
    var spaceHoldTime by EnumPref("space_hold_time", Level.M, Level.values())

    // ВВОД
    var longPressSymbols by BoolPref("long_press_symbols", true)
    var doubleSpacePeriod by BoolPref("double_space_period", false)
    var autoSpacePunct by BoolPref("auto_space_punct", true)
    var caseAwareLayout by BoolPref("case_aware_layout", true)
    var underlineWord by BoolPref("underline_word", true)

    // СЛОВАРЬ
    var autoCorrect by BoolPref("auto_correct", true)
    var autoCorrectStrength by EnumPref("auto_correct_strength", Level.S, Level.values())
    var autoCorrectAfterPunct by BoolPref("auto_correct_after_punct", false)
    var autoCapitalize by BoolPref("auto_capitalize", false)
    var autoLearn by BoolPref("auto_learn", true)
    var showSuggestions by BoolPref("show_suggestions", true)
    var predictive by BoolPref("predictive", true)

    // ЗВУК
    var sound by BoolPref("sound", false)
    var soundVolume by IntPref("sound_volume", 50)
    var vibrate by BoolPref("vibrate", true)
    var vibrationStrength by IntPref("vibration_strength", 40)

    // ЯЗЫКИ
    var langSwitch by EnumPref("lang_switch", LangSwitchMode.SWIPE_SPACE, LangSwitchMode.values())

    var languages: List<String>
        get() = (sp.getString(KEY_LANGUAGES, null) ?: DEFAULT_LANGUAGES)
            .split(',').map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        set(value) {
            sp.edit().putString(KEY_LANGUAGES, value.distinct().joinToString(",")).apply()
        }

    var currentLanguage: String
        get() {
            val list = languages
            return sp.getString(KEY_CURRENT, null)?.takeIf { it in list } ?: list.firstOrNull() ?: "en"
        }
        set(value) {
            sp.edit().putString(KEY_CURRENT, value).apply()
        }

    // Сведения о скачанных словарях
    fun dictInfo(code: String): String? = sp.getString("dict_info_$code", null)
    fun setDictInfo(code: String, info: String?) {
        val e = sp.edit()
        if (info == null) e.remove("dict_info_$code") else e.putString("dict_info_$code", info)
        e.apply()
    }
    fun dictSource(code: String): String? = sp.getString("dict_src_$code", null)
    fun setDictSource(code: String, value: String) {
        sp.edit().putString("dict_src_$code", value).apply()
    }

    fun removeLanguage(code: String) {
        val rest = languages - code
        if (rest.isEmpty()) return
        val wasCurrent = currentLanguage == code
        val editor = sp.edit().putString(KEY_LANGUAGES, rest.joinToString(","))
        if (wasCurrent) editor.putString(KEY_CURRENT, rest.first())
        editor.apply()
    }

    fun snapshot() = KeyboardConfig(
        height = height,
        minimal = minimal,
        extraPadding = extraPadding,
        font = font,
        labelSize = labelSize,
        showMiddleRow = showMiddleRow,
        extraKey = extraKey,
        bgColor = bgColor,
        textColor = textColor,
        pressedColor = pressedColor,
        middleRowShimmer = middleRowShimmer,
        swipeLength = swipeLength,
        longPressTime = longPressTime,
        swipeRightSpace = swipeRightSpace,
        glideTyping = glideTyping,
        swipeLeftLength = swipeLeftLength,
        swipeUpLength = swipeUpLength,
        cursorSpeed = cursorSpeed,
        spaceHoldTime = spaceHoldTime,
        longPressSymbols = longPressSymbols,
        doubleSpacePeriod = doubleSpacePeriod,
        autoSpacePunct = autoSpacePunct,
        caseAwareLayout = caseAwareLayout,
        underlineWord = underlineWord,
        autoCorrect = autoCorrect,
        autoCorrectStrength = autoCorrectStrength,
        autoCorrectAfterPunct = autoCorrectAfterPunct,
        autoCapitalize = autoCapitalize,
        autoLearn = autoLearn,
        showSuggestions = showSuggestions,
        predictive = predictive,
        sound = sound,
        soundVolume = soundVolume,
        vibrate = vibrate,
        vibrationStrength = vibrationStrength,
        languages = languages,
        currentLanguage = currentLanguage,
        langSwitch = langSwitch,
    )

    private inner class BoolPref(private val key: String, private val def: Boolean) :
        ReadWriteProperty<Any?, Boolean> {
        override fun getValue(thisRef: Any?, property: KProperty<*>): Boolean = sp.getBoolean(key, def)
        override fun setValue(thisRef: Any?, property: KProperty<*>, value: Boolean) {
            sp.edit().putBoolean(key, value).apply()
        }
    }

    private inner class IntPref(private val key: String, private val def: Int) :
        ReadWriteProperty<Any?, Int> {
        override fun getValue(thisRef: Any?, property: KProperty<*>): Int = sp.getInt(key, def)
        override fun setValue(thisRef: Any?, property: KProperty<*>, value: Int) {
            sp.edit().putInt(key, value).apply()
        }
    }

    private inner class EnumPref<T : Enum<T>>(
        private val key: String,
        private val def: T,
        private val values: Array<T>,
    ) : ReadWriteProperty<Any?, T> {
        override fun getValue(thisRef: Any?, property: KProperty<*>): T {
            val name = sp.getString(key, null) ?: return def
            return values.firstOrNull { it.name == name } ?: def
        }

        override fun setValue(thisRef: Any?, property: KProperty<*>, value: T) {
            sp.edit().putString(key, value.name).apply()
        }
    }

    companion object {
        const val FILE = "noir_keyboard_settings"
        const val DEFAULT_BG = 0xFF000000.toInt()
        const val DEFAULT_TEXT = 0xFFE6E6E6.toInt()
        const val DEFAULT_PRESSED = 0xFF262626.toInt()
        const val DEFAULT_LANGUAGES = "ru,en"
        private const val KEY_LANGUAGES = "languages"
        private const val KEY_CURRENT = "current_language"
    }
}
