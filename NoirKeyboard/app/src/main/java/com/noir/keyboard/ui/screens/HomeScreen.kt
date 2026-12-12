package com.noir.keyboard.ui.screens

import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.view.inputmethod.InputMethodManager
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.noir.keyboard.core.settings.Section
import com.noir.keyboard.ui.components.NoirColors
import com.noir.keyboard.ui.components.pathVector
import kotlinx.coroutines.delay

private fun isImeEnabled(context: Context): Boolean {
    val imm = context.getSystemService(InputMethodManager::class.java) ?: return false
    return imm.enabledInputMethodList.any { it.packageName == context.packageName }
}

private fun isImeSelected(context: Context): Boolean =
    Settings.Secure.getString(context.contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD)
        ?.startsWith(context.packageName + "/") == true

/** Главный экран: шесть круглых разделов, как на образце, + мастер активации и поле для проверки. */
@Composable
fun HomeScreen(onOpen: (Section) -> Unit) {
    val context = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(1000)
            tick++
        }
    }
    val enabled = remember(tick) { isImeEnabled(context) }
    val selected = remember(tick) { isImeSelected(context) }
    var text by rememberSaveable { mutableStateOf("") }

    Column(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
    ) {
        Spacer(Modifier.height(36.dp))
        if (!enabled || !selected) {
            SetupCard(
                enabled = enabled,
                selected = selected,
                onEnable = { context.startActivity(Intent(Settings.ACTION_INPUT_METHOD_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) },
                onSelect = { context.getSystemService(InputMethodManager::class.java)?.showInputMethodPicker() },
            )
            Spacer(Modifier.height(28.dp))
        }
        Section.values().toList().chunked(3).forEach { items ->
            Row(
                Modifier.fillMaxWidth().padding(vertical = 14.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
            ) {
                items.forEach { SectionCircle(it) { onOpen(it) } }
            }
        }
        Spacer(Modifier.height(24.dp))
        OutlinedTextField(
            value = text,
            onValueChange = { text = it },
            modifier = Modifier.fillMaxWidth().heightIn(min = 120.dp),
            placeholder = { Text("Проверьте клавиатуру здесь…", color = NoirColors.Dim) },
            colors = OutlinedTextFieldDefaults.colors(
                focusedTextColor = NoirColors.Text,
                unfocusedTextColor = NoirColors.Text,
                focusedBorderColor = NoirColors.Header,
                unfocusedBorderColor = Color(0xFF3A3A3A),
                cursorColor = NoirColors.Text,
            ),
            shape = RoundedCornerShape(14.dp),
        )
        Spacer(Modifier.height(32.dp))
    }
}

@Composable
private fun SectionCircle(section: Section, onClick: () -> Unit) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.clip(RoundedCornerShape(16.dp)).clickable(onClick = onClick).padding(10.dp),
    ) {
        Box(
            Modifier.size(76.dp).clip(CircleShape).background(NoirColors.Circle),
            contentAlignment = Alignment.Center,
        ) {
            Icon(pathVector(section.iconPath), null, tint = Color.Black, modifier = Modifier.size(44.dp))
        }
        Spacer(Modifier.height(12.dp))
        Text(section.title.uppercase(), fontSize = 15.sp, fontWeight = FontWeight.Medium, color = NoirColors.Text)
    }
}

@Composable
private fun SetupCard(enabled: Boolean, selected: Boolean, onEnable: () -> Unit, onSelect: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .border(1.dp, Color(0xFF3A3A3A), RoundedCornerShape(16.dp))
            .padding(8.dp)
    ) {
        SetupStep("1", "Включить клавиатуру", "Откроются системные настройки — включите «Noir Keyboard»", enabled, onEnable)
        SetupStep("2", "Выбрать клавиатуру", "Переключите ввод на «Noir Keyboard»", selected, onSelect)
    }
}

@Composable
private fun SetupStep(number: String, title: String, subtitle: String, done: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(40.dp).clip(CircleShape).background(if (done) NoirColors.Circle else Color.Transparent)
                .border(1.5.dp, NoirColors.Circle, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Text(if (done) "✓" else number, fontSize = 18.sp, fontWeight = FontWeight.Bold,
                color = if (done) Color.Black else NoirColors.Text)
        }
        Column(Modifier.weight(1f).padding(start = 14.dp)) {
            Text(title, fontSize = 18.sp, fontWeight = FontWeight.Medium, color = NoirColors.Text)
            Text(subtitle, fontSize = 14.sp, color = NoirColors.SubText)
        }
    }
}
