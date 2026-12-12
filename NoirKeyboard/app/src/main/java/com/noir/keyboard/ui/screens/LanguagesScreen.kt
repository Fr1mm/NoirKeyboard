package com.noir.keyboard.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.noir.keyboard.core.dict.DictionaryDownloads
import com.noir.keyboard.core.dict.DictionaryManager
import com.noir.keyboard.core.dict.DownloadState
import com.noir.keyboard.core.lang.Language
import com.noir.keyboard.core.lang.LanguageRegistry
import com.noir.keyboard.core.settings.LangSwitchMode
import com.noir.keyboard.ui.components.ChoiceRow
import com.noir.keyboard.ui.components.NoirColors
import com.noir.keyboard.ui.components.ScreenScaffold
import com.noir.keyboard.ui.components.SectionLabel
import com.noir.keyboard.ui.components.SettingsState

@Composable
fun LanguagesScreen(s: SettingsState, onBack: () -> Unit) {
    val context = LocalContext.current
    val downloads by DictionaryDownloads.state.collectAsState()
    ScreenScaffold("Языки", onBack) {
        val enabled = s.read { languages }
        SectionLabel("Ваши языки")
        enabled.forEachIndexed { index, code ->
            val lang = LanguageRegistry.get(code) ?: return@forEachIndexed
            EnabledLanguageRow(lang, index, enabled, downloads[code], s)
        }
        SectionLabel("Переключение языков")
        ChoiceRow(
            Icons.Filled.SwapHoriz, "Способ переключения", "Свайп по пробелу или отдельная кнопка",
            s.read { langSwitch }, LangSwitchMode.values().toList(), { it.title },
        ) { s.prefs.langSwitch = it }
        SectionLabel("Больше языков")
        LanguageRegistry.ALL.filter { it.code !in enabled }.sortedBy { it.nameRu }.forEach { lang ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable {
                        s.prefs.languages = enabled + lang.code
                        DictionaryDownloads.start(context, lang.code)
                    }
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CodeCircle(lang.code)
                Column(Modifier.weight(1f).padding(start = 16.dp)) {
                    Text(lang.nameRu, fontSize = 22.sp, fontWeight = FontWeight.SemiBold, color = NoirColors.Text)
                    Text("${lang.code.uppercase()} ${lang.nativeName}", fontSize = 15.sp, color = NoirColors.SubText)
                }
                Icon(Icons.Filled.CloudDownload, null, tint = NoirColors.Circle, modifier = Modifier.size(34.dp))
            }
        }
    }
}

@Composable
private fun EnabledLanguageRow(
    lang: Language, index: Int, enabled: List<String>, state: DownloadState?, s: SettingsState,
) {
    val context = LocalContext.current
    val hasPack = DictionaryManager.hasPack(lang.code)
    var menu by remember { mutableStateOf(false) }
    val running = state is DownloadState.Running
    val subtitle = when (state) {
        is DownloadState.Running -> "Загрузка словаря… ${(state.progress * 100).toInt()}%"
        is DownloadState.Failed -> "Ошибка загрузки. Нажмите, чтобы повторить"
        else -> if (hasPack) "${lang.code.uppercase()} ${lang.nativeName} - ${lang.englishName}" else "Нажмите, чтобы обновить"
    }
    Row(
        Modifier
            .fillMaxWidth()
            .clickable { if (!running && (!hasPack || state is DownloadState.Failed)) DictionaryDownloads.start(context, lang.code) }
            .padding(start = 16.dp, top = 14.dp, bottom = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (hasPack && !running) CodeCircle(lang.code) else RefreshCircle(running)
        Column(Modifier.weight(1f).padding(start = 16.dp)) {
            Text(lang.nameRu, fontSize = 22.sp, fontWeight = FontWeight.SemiBold, color = NoirColors.Text)
            Text(subtitle, fontSize = 15.sp, color = NoirColors.SubText)
        }
        Box {
            IconButton(onClick = { menu = true }) {
                Icon(Icons.Filled.MoreVert, null, tint = NoirColors.Text)
            }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }, modifier = Modifier.background(NoirColors.Surface)) {
                DropdownMenuItem(
                    text = { Text("Обновить словарь", color = NoirColors.Text) },
                    onClick = { menu = false; DictionaryDownloads.start(context, lang.code) },
                )
                if (index > 0) DropdownMenuItem(
                    text = { Text("Переместить вверх", color = NoirColors.Text) },
                    onClick = {
                        menu = false
                        s.prefs.languages = enabled.toMutableList().apply { add(index - 1, removeAt(index)) }
                    },
                )
                if (enabled.size > 1) DropdownMenuItem(
                    text = { Text("Удалить", color = NoirColors.Text) },
                    onClick = {
                        menu = false
                        s.prefs.removeLanguage(lang.code)
                        DictionaryManager.deletePack(lang.code)
                    },
                )
            }
        }
    }
}

@Composable
private fun CodeCircle(code: String) {
    Box(
        Modifier.size(52.dp).border(1.5.dp, NoirColors.Text, CircleShape),
        contentAlignment = Alignment.Center,
    ) { Text(code.uppercase(), fontSize = 18.sp, color = NoirColors.Text) }
}

@Composable
private fun RefreshCircle(running: Boolean) {
    Box(
        Modifier.size(52.dp).clip(CircleShape).background(NoirColors.Circle),
        contentAlignment = Alignment.Center,
    ) {
        if (running) CircularProgressIndicator(Modifier.size(28.dp), color = Color.Black, strokeWidth = 3.dp)
        else Icon(Icons.Filled.Refresh, null, tint = Color.Black, modifier = Modifier.size(32.dp))
    }
}
