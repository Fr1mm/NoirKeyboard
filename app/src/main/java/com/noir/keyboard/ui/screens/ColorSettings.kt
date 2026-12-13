package com.noir.keyboard.ui.screens

import android.graphics.Color as AColor
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.noir.keyboard.core.settings.Prefs
import com.noir.keyboard.ui.components.NoirColors
import com.noir.keyboard.ui.components.SectionLabel
import com.noir.keyboard.ui.components.SettingRow
import com.noir.keyboard.ui.components.SettingsState

private class KbTheme(val name: String, val bg: Int, val text: Int, val pressed: Int)

private val THEMES = listOf(
    KbTheme("Чёрная", 0xFF000000.toInt(), 0xFFE6E6E6.toInt(), 0xFF262626.toInt()),
    KbTheme("Белая", 0xFFFFFFFF.toInt(), 0xFF1A1A1A.toInt(), 0xFFDADADA.toInt()),
    KbTheme("Графит", 0xFF1E1F22.toInt(), 0xFFE0E0E0.toInt(), 0xFF3A3C41.toInt()),
    KbTheme("Синяя", 0xFF0B1B33.toInt(), 0xFFCFE3FF.toInt(), 0xFF1E3A66.toInt()),
    KbTheme("Зелёная", 0xFF0A1F14.toInt(), 0xFFD4F5E0.toInt(), 0xFF1C4A32.toInt()),
    KbTheme("Бордо", 0xFF22090F.toInt(), 0xFFFFD9DF.toInt(), 0xFF5A1B2A.toInt()),
)

private val PALETTE = listOf(
    0xFF000000, 0xFF0D0D0D, 0xFF1A1A1A, 0xFF2B2B2B, 0xFF444444, 0xFF888888,
    0xFFBDBDBD, 0xFFE6E6E6, 0xFFFFFFFF, 0xFF0B1220, 0xFF1E3A5F, 0xFF2563EB,
    0xFF38BDF8, 0xFF22C55E, 0xFF166534, 0xFFEAB308, 0xFFF97316, 0xFFEF4444,
    0xFFEC4899, 0xFFA855F7, 0xFF7C3AED, 0xFF14B8A6, 0xFF8B5E3C, 0xFF9CA3AF,
).map { it.toInt() }

/** Цвета клавиатуры: готовые темы, фон, символы и цвет нажатой кнопки с выбором любого цвета. */
@Composable
fun ColorSection(s: SettingsState) {
    val p = s.prefs
    val bg = s.read { bgColor }
    val text = s.read { textColor }
    val pressed = s.read { pressedColor }
    var editing by remember { mutableStateOf<Int?>(null) }

    SectionLabel("Цвета клавиатуры")
    KeyboardPreview(bg, text, pressed)
    Row(
        Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        THEMES.forEach { t ->
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.clickable {
                    p.bgColor = t.bg
                    p.textColor = t.text
                    p.pressedColor = t.pressed
                },
            ) {
                Box(
                    Modifier.size(52.dp).clip(CircleShape).background(Color(t.bg)).border(1.5.dp, NoirColors.Dim, CircleShape),
                    contentAlignment = Alignment.Center,
                ) { Text("А", color = Color(t.text), fontSize = 22.sp) }
                Text(t.name, color = NoirColors.SubText, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
            }
        }
    }
    ColorRow("Цвет клавиатуры (фон)", bg) { editing = 0 }
    ColorRow("Цвет символов", text) { editing = 1 }
    ColorRow("Цвет нажатой кнопки", pressed) { editing = 2 }
    SettingRow(Icons.Filled.RestartAlt, "Сбросить цвета", null, onClick = {
        p.bgColor = Prefs.DEFAULT_BG
        p.textColor = Prefs.DEFAULT_TEXT
        p.pressedColor = Prefs.DEFAULT_PRESSED
    })

    editing?.let { which ->
        val (title, initial) = when (which) {
            0 -> "Цвет клавиатуры" to bg
            1 -> "Цвет символов" to text
            else -> "Цвет нажатой кнопки" to pressed
        }
        ColorPickerDialog(title, initial, onDismiss = { editing = null }) { c ->
            when (which) {
                0 -> p.bgColor = c
                1 -> p.textColor = c
                else -> p.pressedColor = c
            }
            editing = null
        }
    }
}

@Composable
private fun ColorRow(title: String, color: Int, onClick: () -> Unit) {
    SettingRow(Icons.Filled.Palette, title, null, onClick = onClick) {
        Box(
            Modifier.size(34.dp).clip(CircleShape).background(Color(color)).border(1.5.dp, NoirColors.Text, CircleShape)
        )
    }
}

@Composable
private fun KeyboardPreview(bg: Int, text: Int, pressed: Int) {
    Box(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(Color(bg))
            .border(1.dp, Color(0xFF3A3A3A), RoundedCornerShape(16.dp))
            .padding(vertical = 14.dp, horizontal = 8.dp),
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            "йцукен".forEachIndexed { i, c ->
                Box(
                    Modifier.size(42.dp).clip(RoundedCornerShape(10.dp))
                        .background(if (i == 2) Color(pressed) else Color.Transparent),
                    contentAlignment = Alignment.Center,
                ) { Text(c.toString(), color = Color(text), fontSize = 26.sp) }
            }
        }
    }
}

@Composable
private fun ColorPickerDialog(title: String, initial: Int, onDismiss: () -> Unit, onPick: (Int) -> Unit) {
    var color by remember { mutableIntStateOf(initial or 0xFF000000.toInt()) }
    var hex by remember { mutableStateOf(toHex(initial)) }

    fun set(c: Int) {
        color = c or 0xFF000000.toInt()
        hex = toHex(color)
    }

    val sliderColors = SliderDefaults.colors(
        thumbColor = Color(0xFFE0E0E0),
        activeTrackColor = Color(0xFFBDBDBD),
        inactiveTrackColor = Color(0xFF3A3A3A),
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = NoirColors.Surface,
        title = { Text(title, color = NoirColors.Text) },
        text = {
            Column {
                Box(
                    Modifier.fillMaxWidth().height(52.dp).clip(RoundedCornerShape(12.dp)).background(Color(color))
                        .border(1.dp, Color(0xFF555555), RoundedCornerShape(12.dp))
                )
                Spacer(Modifier.height(10.dp))
                PALETTE.chunked(6).forEach { rowColors ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                        rowColors.forEach { c ->
                            Box(
                                Modifier.size(34.dp).clip(CircleShape).background(Color(c))
                                    .border(if (c == color) 2.5.dp else 1.dp, if (c == color) Color.White else Color(0xFF555555), CircleShape)
                                    .clickable { set(c) }
                            )
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
                listOf("R" to 16, "G" to 8, "B" to 0).forEach { (name, shift) ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(name, color = NoirColors.SubText, fontSize = 14.sp, modifier = Modifier.size(20.dp))
                        Slider(
                            value = ((color shr shift) and 0xFF).toFloat(),
                            onValueChange = { v ->
                                val mask = (0xFF shl shift).inv()
                                set((color and mask) or (v.toInt() shl shift))
                            },
                            valueRange = 0f..255f,
                            colors = sliderColors,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                OutlinedTextField(
                    value = hex,
                    onValueChange = { v ->
                        hex = v
                        val clean = v.trim().removePrefix("#")
                        if (clean.length == 6) {
                            runCatching { AColor.parseColor("#$clean") }.getOrNull()?.let { color = it or 0xFF000000.toInt() }
                        }
                    },
                    singleLine = true,
                    label = { Text("HEX", color = NoirColors.SubText) },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedTextColor = NoirColors.Text,
                        unfocusedTextColor = NoirColors.Text,
                        focusedBorderColor = NoirColors.Header,
                        unfocusedBorderColor = Color(0xFF3A3A3A),
                        cursorColor = NoirColors.Text,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = { TextButton(onClick = { onPick(color) }) { Text("Готово", color = NoirColors.Text) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Отмена", color = NoirColors.SubText) } },
    )
}

private fun toHex(c: Int): String = "#%06X".format(c and 0xFFFFFF)
