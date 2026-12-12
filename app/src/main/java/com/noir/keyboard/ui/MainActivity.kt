package com.noir.keyboard.ui

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import com.noir.keyboard.core.dict.DictionaryManager
import com.noir.keyboard.core.settings.Prefs
import com.noir.keyboard.core.settings.Section
import com.noir.keyboard.ui.components.rememberSettingsState
import com.noir.keyboard.ui.screens.AppearanceScreen
import com.noir.keyboard.ui.screens.DictionaryScreen
import com.noir.keyboard.ui.screens.GesturesScreen
import com.noir.keyboard.ui.screens.HomeScreen
import com.noir.keyboard.ui.screens.InputScreen
import com.noir.keyboard.ui.screens.LanguagesScreen
import com.noir.keyboard.ui.screens.SoundScreen
import com.noir.keyboard.ui.theme.NoirTheme

class MainActivity : ComponentActivity() {
    private val section = mutableStateOf<Section?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        DictionaryManager.init(this)
        if (savedInstanceState == null) section.value = Section.from(intent?.getStringExtra(Section.EXTRA))
        setContent { NoirTheme { NoirApp(section) } }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        Section.from(intent.getStringExtra(Section.EXTRA))?.let { section.value = it }
    }
}

@Composable
fun NoirApp(section: MutableState<Section?>) {
    val context = LocalContext.current
    val prefs = remember { Prefs(context) }
    val state = rememberSettingsState(prefs)
    val back = { section.value = null }
    BackHandler(enabled = section.value != null) { back() }
    Surface(Modifier.fillMaxSize(), color = Color.Black) {
        when (section.value) {
            null -> HomeScreen { section.value = it }
            Section.LANGUAGES -> LanguagesScreen(state, back)
            Section.APPEARANCE -> AppearanceScreen(state, back)
            Section.GESTURES -> GesturesScreen(state, back)
            Section.INPUT -> InputScreen(state, back)
            Section.DICTIONARY -> DictionaryScreen(state, back)
            Section.SOUND -> SoundScreen(state, back)
        }
    }
}
