package com.noir.keyboard.ui.components

import android.content.SharedPreferences
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.noir.keyboard.core.settings.Prefs

object NoirColors {
    val Text = Color(0xFFDADADA)
    val SubText = Color(0xFFB0B0B0)
    val Dim = Color(0xFF6B6B6B)
    val Circle = Color(0xFFD6D6D6)
    val Header = Color(0xFFBDBDBD)
    val Surface = Color(0xFF1C1C1C)
}

/** Состояние настроек: любое изменение SharedPreferences вызывает перерисовку экранов. */
@Stable
class SettingsState(val prefs: Prefs) {
    internal val version = mutableIntStateOf(0)
    fun <T> read(block: Prefs.() -> T): T = prefs.block().also { version.intValue }
}

@Composable
fun rememberSettingsState(prefs: Prefs): SettingsState {
    val state = remember(prefs) { SettingsState(prefs) }
    DisposableEffect(state) {
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> state.version.intValue++ }
        prefs.sp.registerOnSharedPreferenceChangeListener(listener)
        onDispose { prefs.sp.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    return state
}

private val vectorCache = HashMap<String, ImageVector>()

/** Те же векторные иконки, что рисует клавиатура. */
fun pathVector(data: String): ImageVector = vectorCache.getOrPut(data) {
    ImageVector.Builder(
        defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f,
    ).addPath(pathData = addPathNodes(data), fill = SolidColor(Color.Black)).build()
}

@Composable
fun ScreenScaffold(title: String, onBack: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .verticalScroll(rememberScrollState())
    ) {
        ScreenHeader(title, onBack)
        content()
        Spacer(Modifier.height(40.dp))
    }
}

@Composable
fun ScreenHeader(title: String, onBack: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(start = 12.dp, top = 20.dp, bottom = 24.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(52.dp)
                .clip(CircleShape)
                .clickable(onClick = onBack),
            contentAlignment = Alignment.Center,
        ) { BackChevron() }
        Text(
            title.uppercase(),
            color = NoirColors.Text,
            fontSize = 34.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.padding(start = 24.dp),
        )
    }
}

@Composable
fun BackChevron() {
    Canvas(Modifier.size(26.dp)) {
        val w = size.width
        val h = size.height
        val stroke = 2.6.dp.toPx()
        drawLine(NoirColors.Text, Offset(w * 0.68f, h * 0.08f), Offset(w * 0.28f, h * 0.5f), stroke, StrokeCap.Round)
        drawLine(NoirColors.Text, Offset(w * 0.28f, h * 0.5f), Offset(w * 0.68f, h * 0.92f), stroke, StrokeCap.Round)
    }
}

@Composable
fun SectionLabel(text: String) {
    Text(
        text.uppercase(),
        color = NoirColors.Header,
        fontSize = 15.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier.padding(start = 20.dp, top = 24.dp, bottom = 6.dp),
    )
}

@Composable
fun NoirSwitch(checked: Boolean) {
    val t by animateFloatAsState(if (checked) 1f else 0f, label = "switch")
    Canvas(Modifier.size(width = 44.dp, height = 28.dp)) {
        val r = 9.dp.toPx()
        val cy = size.height / 2f
        val leftX = r + 2.dp.toPx()
        val rightX = size.width - r - 2.dp.toPx()
        val knobX = leftX + (rightX - leftX) * t
        val color = lerp(Color(0xFF5F5F5F), Color(0xFFDCDCDC), t)
        val lineEnd = (rightX + r * 0.9f) + ((leftX - r * 0.9f) - (rightX + r * 0.9f)) * t
        drawLine(color, Offset(knobX, cy), Offset(lineEnd, cy), 4.dp.toPx(), StrokeCap.Round)
        drawCircle(color, r, Offset(knobX, cy))
    }
}

@Composable
fun SettingRow(
    icon: ImageVector?,
    title: String,
    subtitle: String? = null,
    onClick: (() -> Unit)? = null,
    trailing: @Composable () -> Unit = {},
) {
    Row(
        Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 16.dp, vertical = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(48.dp), contentAlignment = Alignment.Center) {
            if (icon != null) Icon(icon, null, tint = NoirColors.Text, modifier = Modifier.size(30.dp))
        }
        Column(Modifier.weight(1f).padding(start = 14.dp, end = 12.dp)) {
            Text(title, fontSize = 20.sp, fontWeight = FontWeight.Medium, color = NoirColors.Text, lineHeight = 26.sp)
            if (subtitle != null) Text(subtitle, fontSize = 15.sp, color = NoirColors.SubText)
        }
        trailing()
    }
}

@Composable
fun ToggleRow(icon: ImageVector?, title: String, subtitle: String?, checked: Boolean, onChange: (Boolean) -> Unit) {
    SettingRow(icon, title, subtitle, onClick = { onChange(!checked) }) { NoirSwitch(checked) }
}

@Composable
fun <T> ChoiceRow(
    icon: ImageVector?,
    title: String,
    subtitle: String?,
    value: T,
    options: List<T>,
    label: (T) -> String,
    onChange: (T) -> Unit,
) {
    SettingRow(icon, title, subtitle, onClick = {
        onChange(options[(options.indexOf(value) + 1) % options.size])
    }) {
        val text = label(value)
        Text(
            text,
            fontSize = if (text.length <= 3) 26.sp else 16.sp,
            fontWeight = FontWeight.Bold,
            color = NoirColors.Text,
        )
    }
}

@Composable
fun SliderRow(
    icon: ImageVector?,
    title: String,
    value: Int,
    enabled: Boolean,
    onChange: (Int) -> Unit,
    onFinished: () -> Unit,
) {
    var local by remember { mutableFloatStateOf(value.toFloat()) }
    LaunchedEffect(value) { local = value.toFloat() }
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Start) {
            Box(Modifier.width(48.dp), contentAlignment = Alignment.Center) {
                if (icon != null) Icon(icon, null, tint = if (enabled) NoirColors.Text else NoirColors.Dim, modifier = Modifier.size(30.dp))
            }
            Text(
                title, fontSize = 20.sp, fontWeight = FontWeight.Medium,
                color = if (enabled) NoirColors.Text else NoirColors.Dim,
                modifier = Modifier.weight(1f).padding(start = 14.dp),
            )
            Text("${local.toInt()}%", fontSize = 18.sp, fontWeight = FontWeight.Bold,
                color = if (enabled) NoirColors.Text else NoirColors.Dim)
        }
        Slider(
            value = local,
            onValueChange = { local = it; onChange(it.toInt()) },
            valueRange = 0f..100f,
            enabled = enabled,
            onValueChangeFinished = onFinished,
            colors = SliderDefaults.colors(
                thumbColor = Color(0xFFE0E0E0),
                activeTrackColor = Color(0xFFBDBDBD),
                inactiveTrackColor = Color(0xFF3A3A3A),
                disabledThumbColor = Color(0xFF555555),
                disabledActiveTrackColor = Color(0xFF444444),
                disabledInactiveTrackColor = Color(0xFF262626),
            ),
            modifier = Modifier.padding(start = 62.dp),
        )
    }
}
