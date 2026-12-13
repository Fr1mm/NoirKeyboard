package com.noir.keyboard.ui.screens



import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.AutoFixNormal
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Dialpad
import androidx.compose.material.icons.filled.FontDownload
import androidx.compose.material.icons.filled.FormatSize
import androidx.compose.material.icons.filled.FormatUnderlined
import androidx.compose.material.icons.filled.Gesture
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Height
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.Padding
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.SpaceBar
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material.icons.filled.Swipe
import androidx.compose.material.icons.filled.TagFaces
import androidx.compose.material.icons.filled.TableRows
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.UnfoldLess
import androidx.compose.material.icons.filled.Vibration
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import com.noir.keyboard.core.dict.DictionaryManager
import com.noir.keyboard.core.settings.ExtraKey
import com.noir.keyboard.core.settings.HeightOption
import com.noir.keyboard.core.settings.KeyFont
import com.noir.keyboard.core.settings.Level
import com.noir.keyboard.ime.Feedback
import com.noir.keyboard.ime.keyboard.KeyCode
import com.noir.keyboard.ui.components.ChoiceRow
import com.noir.keyboard.ui.components.NoirColors
import com.noir.keyboard.ui.components.ScreenScaffold
import com.noir.keyboard.ui.components.SectionLabel
import com.noir.keyboard.ui.components.SettingRow
import com.noir.keyboard.ui.components.SettingsState
import com.noir.keyboard.ui.components.SliderRow
import com.noir.keyboard.ui.components.ToggleRow

@Composable
fun AppearanceScreen(s: SettingsState, onBack: () -> Unit) {
    val p = s.prefs
    ScreenScaffold("Вид", onBack) {
        ChoiceRow(Icons.Filled.Height, "Высота клавиатуры", null, s.read { height },
            HeightOption.values().toList(), { it.name }) { p.height = it }
        ToggleRow(Icons.Filled.UnfoldLess, "Минимальный режим", "Скрывает пробел", s.read { minimal }) { p.minimal = it }
        ToggleRow(Icons.Filled.Padding, "Размер отступов на клавиатуре", "Рекомендовано для безрамочных телефонов",
            s.read { extraPadding }) { p.extraPadding = it }
        ChoiceRow(Icons.Filled.FormatSize, "Размер символов", null, s.read { labelSize },
            Level.values().toList(), { it.name }) { p.labelSize = it }
        ChoiceRow(Icons.Filled.FontDownload, "Шрифт клавиатуры", null, s.read { font },
            KeyFont.values().toList(), { it.name }) { p.font = it }
        ChoiceRow(Icons.Filled.TagFaces, "Кнопка слева от пробела", "Смайлы, микрофон, запятая, вопрос, восклицание, апостроф, тире, смена языка или ничего (пробел шире). Смайлы всегда доступны долгим нажатием на «123»",
            s.read { extraKey }, ExtraKey.values().toList(), { it.title }) { p.extraKey = it }
        ToggleRow(Icons.Filled.TableRows, "Показать средний ряд", null, s.read { showMiddleRow }) { p.showMiddleRow = it }
        ToggleRow(Icons.Filled.AutoAwesome, "Эффект мерцания среднего ряда", null,
            s.read { middleRowShimmer }) { p.middleRowShimmer = it }
        ColorSection(s)
    }
}

@Composable
fun GesturesScreen(s: SettingsState, onBack: () -> Unit) {
    val p = s.prefs
    ScreenScaffold("Жесты", onBack) {
        ChoiceRow(Icons.Filled.Swipe, "Длина свайпа", null, s.read { swipeLength },
            Level.values().toList(), { it.name }) { p.swipeLength = it }
        ChoiceRow(Icons.Filled.TouchApp, "Время долгого нажатия для спец. символов", null, s.read { longPressTime },
            Level.values().toList(), { it.name }) { p.longPressTime = it }
        ToggleRow(Icons.Filled.SpaceBar, "Провести вправо для добавления пробела",
            "В минимальном режиме вниз — цифры", s.read { swipeRightSpace }) { p.swipeRightSpace = it }
        ToggleRow(Icons.Filled.Gesture, "Непрерывный ввод", "Ведите пальцем по буквам, чтобы набрать слово",
            s.read { glideTyping }) { p.glideTyping = it }
        SectionLabel("Всегда включены")
        SettingRow(Icons.Filled.Swipe, "Свайп влево", "Удаляет последнее написанное слово")
        SettingRow(Icons.Filled.Swipe, "Свайп вверх", "Отменяет исправление T9 (применённое или предстоящее). В минимальном режиме, если отменять нечего, — Enter")
        SettingRow(Icons.Filled.SpaceBar, "Удержание пробела", "Затем ведите пальцем влево/вправо, чтобы двигать курсор, и отпустите там, где нужно")
        SectionLabel("Сила новых жестов")
        ChoiceRow(Icons.Filled.Swipe, "Свайп влево (удалить слово)", "S — достаточно короткого, L — только длинный",
            s.read { swipeLeftLength }, Level.values().toList(), { it.name }) { p.swipeLeftLength = it }
        ChoiceRow(Icons.Filled.Swipe, "Свайп вверх (отмена T9)", "S — достаточно короткого, L — только длинный",
            s.read { swipeUpLength }, Level.values().toList(), { it.name }) { p.swipeUpLength = it }
        ChoiceRow(Icons.Filled.SpaceBar, "Скорость курсора", "S — медленно и точно, L — быстро",
            s.read { cursorSpeed }, Level.values().toList(), { it.name }) { p.cursorSpeed = it }
        ChoiceRow(Icons.Filled.TouchApp, "Время удержания пробела", "S — включается быстро, L — после долгого нажатия",
            s.read { spaceHoldTime }, Level.values().toList(), { it.name }) { p.spaceHoldTime = it }
    }
}

@Composable
fun InputScreen(s: SettingsState, onBack: () -> Unit) {
    val p = s.prefs
    ScreenScaffold("Ввод", onBack) {
        ToggleRow(Icons.Filled.TouchApp, "Долгое нажатие для цифр и символов", null,
            s.read { longPressSymbols }) { p.longPressSymbols = it }
        ToggleRow(Icons.Filled.Dialpad, "Точка при двойном нажатии пробела", null,
            s.read { doubleSpacePeriod }) { p.doubleSpacePeriod = it }
        ToggleRow(Icons.Filled.SpaceBar, "Автопробел после знака препинания", null,
            s.read { autoSpacePunct }) { p.autoSpacePunct = it }
        ToggleRow(Icons.Filled.TextFields, "Раскладка с учетом регистра", null,
            s.read { caseAwareLayout }) { p.caseAwareLayout = it }
        ToggleRow(Icons.Filled.FormatUnderlined, "Подчёркивать вводимое слово", "Слово, которое вы сейчас пишете, подчёркивается",
            s.read { underlineWord }) { p.underlineWord = it }
    }
}

@Composable
fun DictionaryScreen(s: SettingsState, onBack: () -> Unit) {
    val p = s.prefs
    var confirm by remember { mutableStateOf(false) }
    var learned by remember { mutableIntStateOf(-1) }
    ScreenScaffold("Словарь", onBack) {
        ToggleRow(Icons.Filled.AutoFixHigh, "Автозамена", null, s.read { autoCorrect }) { p.autoCorrect = it }
        ChoiceRow(Icons.Filled.AutoFixNormal, "Сила автозамены",
            "S — только явные опечатки в частых словах, L — менять активно. Если слово исправили зря: свайп вверх",
            s.read { autoCorrectStrength }, Level.values().toList(), { it.name }) { p.autoCorrectStrength = it }
        ToggleRow(Icons.Filled.AutoFixNormal, "Автозамена после знака препинания", null,
            s.read { autoCorrectAfterPunct }) { p.autoCorrectAfterPunct = it }
        ToggleRow(Icons.Filled.FormatSize, "Автокапитализация", null, s.read { autoCapitalize }) { p.autoCapitalize = it }
        ToggleRow(Icons.Filled.Psychology, "Автозапоминание слов", null, s.read { autoLearn }) { p.autoLearn = it }
        ToggleRow(Icons.Filled.Subtitles, "Отображать строку подсказок", null,
            s.read { showSuggestions }) { p.showSuggestions = it }
        ToggleRow(Icons.Filled.Lightbulb, "Предикативный ввод", "Дополнение слов и предсказание следующего",
            s.read { predictive }) { p.predictive = it }
        SectionLabel("Выученные слова")
        SettingRow(Icons.Filled.DeleteSweep, "Очистить выученные слова", null, onClick = { confirm = true })
        
    }
    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            containerColor = NoirColors.Surface,
            title = { Text("Очистить словарь?", color = NoirColors.Text) },
            text = { Text("Все выученные слова и пары слов будут удалены. Скачанные языковые пакеты останутся.", color = NoirColors.SubText) },
            confirmButton = {
                TextButton(onClick = { DictionaryManager.clearUserData(); confirm = false }) { Text("Очистить", color = NoirColors.Text) }
            },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text("Отмена", color = NoirColors.SubText) } },
        )
    }
}

@Composable
fun SoundScreen(s: SettingsState, onBack: () -> Unit) {
    val p = s.prefs
    val context = LocalContext.current
    val feedback = remember { Feedback(context) }
    val soundOn = s.read { sound }
    val vibrateOn = s.read { vibrate }
    ScreenScaffold("Звук", onBack) {
        ToggleRow(Icons.Filled.GraphicEq, "Звук нажатия клавиш", null, soundOn) { p.sound = it }
        SliderRow(Icons.AutoMirrored.Filled.VolumeUp, "Громкость", s.read { soundVolume }, soundOn,
            onChange = { p.soundVolume = it },
            onFinished = { feedback.playSound(KeyCode.CHAR, true, p.soundVolume) })
        ToggleRow(Icons.Filled.Vibration, "Вибрация при нажатии", null, vibrateOn) { p.vibrate = it }
        SliderRow(Icons.Filled.Vibration, "Сила вибрации", s.read { vibrationStrength }, vibrateOn,
            onChange = { p.vibrationStrength = it },
            onFinished = { feedback.vibrate(true, p.vibrationStrength) })
    }
}
