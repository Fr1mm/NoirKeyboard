package com.noir.keyboard.ime

import android.content.Intent
import android.content.SharedPreferences
import android.graphics.Color
import android.inputmethodservice.InputMethodService
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.text.InputType
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputConnection
import android.view.inputmethod.InputMethodManager
import android.widget.LinearLayout
import com.noir.keyboard.core.dict.DictionaryManager
import com.noir.keyboard.core.dict.SuggestionEngine
import com.noir.keyboard.core.dict.SuggestionStrip
import com.noir.keyboard.core.lang.Language
import com.noir.keyboard.core.lang.LanguageRegistry
import com.noir.keyboard.core.settings.KeyboardConfig
import com.noir.keyboard.core.settings.LangSwitchMode
import com.noir.keyboard.core.settings.Level
import com.noir.keyboard.core.settings.Prefs
import com.noir.keyboard.core.settings.Section
import com.noir.keyboard.ime.keyboard.EmojiData
import com.noir.keyboard.ime.keyboard.Key
import com.noir.keyboard.ime.keyboard.KeyCode
import com.noir.keyboard.ime.keyboard.KeyboardBuilder
import com.noir.keyboard.ime.keyboard.Mode
import com.noir.keyboard.ime.view.KeyboardView
import com.noir.keyboard.ime.view.PanelView
import com.noir.keyboard.ime.view.ToolbarView
import com.noir.keyboard.ui.MainActivity
import java.util.concurrent.Executors
import java.util.concurrent.RejectedExecutionException

/**
 * Системная клавиатура. Хранит состояние ввода (shift, режим, язык) и реализует
 * всю текстовую логику: автозамену, автопробел, двойной пробел, подсказки, свайп-ввод.
 */
class NoirInputService : InputMethodService(), KeyboardView.Listener, ToolbarView.Listener {

    private enum class Shift { OFF, ON, LOCKED }

    private lateinit var prefs: Prefs
    private lateinit var cfg: KeyboardConfig
    private lateinit var feedback: Feedback
    private val engine = SuggestionEngine()
    private val uiHandler = Handler(Looper.getMainLooper())

    private var rootView: LinearLayout? = null
    private var panelView: PanelView? = null
    private var toolbarView: ToolbarView? = null
    private var keyboardView: KeyboardView? = null

    private var languages: List<Language> = listOf(LanguageRegistry.DEFAULT)
    private var langIndex = 0
    private val lang: Language get() = languages[langIndex.coerceIn(0, languages.size - 1)]

    private var mode = Mode.LETTERS
    private var shift = Shift.OFF
    private var manualShift = false
    private var lastShiftTap = 0L
    private var emojiPage = 0
    private var panelOpen = false

    // свойства редактируемого поля
    private var allowCorrections = true
    private var allowAutoSpace = true
    private var allowCaps = true
    private var isMultiLine = false

    // состояние ввода
    private var lastSpaceTime = 0L
    private var lastAutoSpace = false
    private var lastCorrection: Pair<String, String>? = null
    private var lastGlide: String? = null
    private var glideAlternatives: List<String> = emptyList()
    private var skipCorrectionWord: String? = null
    private var lastLetterTime = 0L

    // Кеш текста вокруг курсора: чтобы не делать десяток IPC-запросов на каждое нажатие
    private var cachedBefore: String? = null
    private var cachedAfter: String? = null
    private var selStart = 0
    private var selEnd = 0

    // Подсказки считаются в фоне, чтобы клавиатура не подлагивала
    private val suggestExecutor = Executors.newSingleThreadExecutor()
    private var suggestSeq = 0

    private val applyPrefs = Runnable {
        loadConfig()
        if (!cfg.underlineWord) currentInputConnection?.finishComposingText()
        rebuild()
        refreshSuggestions()
    }
    private val prefsListener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
        uiHandler.removeCallbacks(applyPrefs)
        uiHandler.post(applyPrefs)
    }
    private val dictListener: () -> Unit = { refreshSuggestions() }
    private val refreshRunnable = Runnable { refreshSuggestionsNow() }

    // ---------------------------------------------------------------- lifecycle

    override fun onCreate() {
        super.onCreate()
        prefs = Prefs(this)
        feedback = Feedback(this)
        DictionaryManager.init(this)
        DictionaryManager.addListener(dictListener)
        prefs.sp.registerOnSharedPreferenceChangeListener(prefsListener)
        loadConfig()
    }

    override fun onDestroy() {
        prefs.sp.unregisterOnSharedPreferenceChangeListener(prefsListener)
        DictionaryManager.removeListener(dictListener)
        uiHandler.removeCallbacksAndMessages(null)
        suggestExecutor.shutdownNow()
        super.onDestroy()
    }

    override fun onEvaluateFullscreenMode(): Boolean = false

    override fun onCreateInputView(): View {
        val panel = PanelView(this).apply {
            visibility = View.GONE
            onSection = { openSettings(it) }
        }
        val toolbar = ToolbarView(this).apply { listener = this@NoirInputService }
        val keyboard = KeyboardView(this).apply { listener = this@NoirInputService }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.BLACK)
            addView(panel, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            addView(toolbar, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            addView(keyboard, ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        }
        panelView = panel
        toolbarView = toolbar
        keyboardView = keyboard
        rootView = root
        rebuild()
        return root
    }

    override fun onStartInputView(info: EditorInfo, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        window?.window?.navigationBarColor = cfg.bgColor
        selStart = maxOf(0, info.initialSelStart)
        selEnd = maxOf(0, info.initialSelEnd)
        invalidateText()
        loadConfig()
        analyzeEditor(info)
        if (!restarting) {
            mode = initialMode(info)
            shift = Shift.OFF
            manualShift = false
            emojiPage = 0
        }
        lastCorrection = null
        lastAutoSpace = false
        clearGlide()
        closePanel()
        rebuild()
        updateShiftFromContext()
        refreshSuggestions()
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        super.onFinishInputView(finishingInput)
        closePanel()
        toolbarView?.strip = SuggestionStrip.EMPTY
    }

    override fun onUpdateSelection(
        oldSelStart: Int, oldSelEnd: Int, newSelStart: Int, newSelEnd: Int,
        candidatesStart: Int, candidatesEnd: Int,
    ) {
        super.onUpdateSelection(oldSelStart, oldSelEnd, newSelStart, newSelEnd, candidatesStart, candidatesEnd)
        selStart = newSelStart
        selEnd = newSelEnd
        invalidateText()
        syncUnderline(newSelStart, newSelEnd, candidatesStart, candidatesEnd)
        updateShiftFromContext()
        refreshSuggestions()
    }

    // ---------------------------------------------------------------- config / views

    private fun loadConfig() {
        cfg = prefs.snapshot()
        languages = cfg.languages.mapNotNull { LanguageRegistry.get(it) }
            .ifEmpty { listOf(LanguageRegistry.DEFAULT) }
        langIndex = languages.indexOfFirst { it.code == cfg.currentLanguage }.coerceAtLeast(0)
        languages.forEach { DictionaryManager.ensureLoaded(it.code) }
    }

    private fun dp(v: Int) = v * resources.displayMetrics.density

    private fun rebuild() {
        val kb = keyboardView ?: return
        rootView?.setBackgroundColor(cfg.bgColor)
        window?.window?.navigationBarColor = cfg.bgColor
        toolbarView?.applyColors(cfg.bgColor, cfg.textColor)
        panelView?.applyColors(cfg.bgColor, cfg.textColor)
        val layout = KeyboardBuilder.build(mode, lang, cfg, emojiPage)
        kb.configure(cfg, layout, lang.locale, languages.map { it.code.uppercase() }, langIndex)
        kb.shiftState = shift.ordinal
        toolbarView?.apply {
            barHeight = (dp(cfg.height.dp) * 0.85f).toInt()
            visibility = if (cfg.showSuggestions || panelOpen) View.VISIBLE else View.GONE
        }
    }

    private fun analyzeEditor(info: EditorInfo) {
        val cls = info.inputType and InputType.TYPE_MASK_CLASS
        val variation = info.inputType and InputType.TYPE_MASK_VARIATION
        val flags = info.inputType and InputType.TYPE_MASK_FLAGS
        val isText = cls == InputType.TYPE_CLASS_TEXT
        val special = isText && variation in setOf(
            InputType.TYPE_TEXT_VARIATION_PASSWORD,
            InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD,
            InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD,
            InputType.TYPE_TEXT_VARIATION_URI,
            InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS,
            InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS,
        )
        allowCorrections = isText && !special && (flags and InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS) == 0
        allowAutoSpace = isText && !special
        allowCaps = isText && !special
        isMultiLine = (flags and InputType.TYPE_TEXT_FLAG_MULTI_LINE) != 0
    }

    private fun initialMode(info: EditorInfo): Mode = when (info.inputType and InputType.TYPE_MASK_CLASS) {
        InputType.TYPE_CLASS_NUMBER, InputType.TYPE_CLASS_PHONE, InputType.TYPE_CLASS_DATETIME -> Mode.NUMBERS
        else -> Mode.LETTERS
    }

    private fun setMode(m: Mode) {
        mode = m
        if (m != Mode.LETTERS) {
            shift = Shift.OFF
            manualShift = false
        }
        if (m == Mode.EMOJI) emojiPage = 0
        rebuild()
        if (m == Mode.LETTERS) updateShiftFromContext()
        refreshSuggestions()
    }

    // ---------------------------------------------------------------- panel

    private fun openPanel() {
        panelOpen = true
        panelView?.visibility = View.VISIBLE
        toolbarView?.apply {
            panelOpen = true
            visibility = View.VISIBLE
        }
    }

    private fun closePanel() {
        panelOpen = false
        panelView?.visibility = View.GONE
        toolbarView?.apply {
            panelOpen = false
            visibility = if (cfg.showSuggestions) View.VISIBLE else View.GONE
        }
    }

    private fun openSettings(section: Section) {
        val intent = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            putExtra(Section.EXTRA, section.name)
        }
        closePanel()
        requestHideSelf(0)
        startActivity(intent)
    }

    override fun onGearClick() { if (panelOpen) closePanel() else openPanel() }
    override fun onCloseClick() = closePanel()

    // ---------------------------------------------------------------- KeyboardView.Listener

    override fun onKeyPressed(key: Key) = feedback.perform(key.code, cfg)

    override fun onKey(key: Key) {
        when (key.code) {
            KeyCode.CHAR -> handleText(key.text)
            KeyCode.SHIFT -> handleShift()
            KeyCode.DELETE -> handleDelete()
            KeyCode.ENTER -> handleEnter()
            KeyCode.SPACE -> handleSpace()
            KeyCode.TO_NUMBERS -> setMode(Mode.NUMBERS)
            KeyCode.TO_SYMBOLS -> setMode(Mode.SYMBOLS)
            KeyCode.TO_LETTERS -> setMode(Mode.LETTERS)
            KeyCode.EMOJI -> setMode(Mode.EMOJI)
            KeyCode.GLOBE -> switchLanguage(1)
            KeyCode.MIC -> startVoiceInput()
            KeyCode.EMOJI_PREV -> {
                emojiPage = (emojiPage - 1 + EmojiData.pageCount) % EmojiData.pageCount
                rebuild()
            }
            KeyCode.EMOJI_NEXT -> {
                emojiPage = (emojiPage + 1) % EmojiData.pageCount
                rebuild()
            }
        }
    }

    override fun onPopupText(text: String) {
        if (text.length == 1 && text[0] in PUNCT) handlePunctuation(text[0]) else handleText(text)
    }

    override fun onSpaceSwipe(direction: Int) {
        if (cfg.langSwitch == LangSwitchMode.SWIPE_SPACE && languages.size > 1) {
            switchLanguage(direction)
        } else {
            sendDownUpKeyEvents(if (direction > 0) KeyEvent.KEYCODE_DPAD_RIGHT else KeyEvent.KEYCODE_DPAD_LEFT)
        }
    }

    override fun onFlick(direction: KeyboardView.Flick) {
        when (direction) {
            KeyboardView.Flick.RIGHT -> handleSpace()
            KeyboardView.Flick.LEFT -> deleteWord()
            KeyboardView.Flick.UP -> if (!gestureCorrection() && cfg.minimal) handleEnter()
            KeyboardView.Flick.DOWN -> setMode(if (mode == Mode.NUMBERS) Mode.LETTERS else Mode.NUMBERS)
        }
    }

    override fun onKeyLongPress(key: Key): Boolean {
        if (key.code == KeyCode.EMOJI) {
            openPanel()
            return true
        }
        if (key.code == KeyCode.TO_NUMBERS) {
            // долгое нажатие на «123» — смайлы (если кнопка смайлов убрана или заменена)
            setMode(Mode.EMOJI)
            return true
        }
        return false
    }

    /**
     * Все правки текста идут через это подключение: перед правкой снимаем подчёркивание
     * (composing), иначе commitText заменил бы подчёркнутое слово.
     */
    private fun inputConnection(): InputConnection? {
        val ic = currentInputConnection ?: return null
        if (cfg.underlineWord) ic.finishComposingText()
        invalidateText()
        return ic
    }

    /** Подчёркивает слово под курсором (composing-регион); вызывается после каждого изменения текста. */
    private fun syncUnderline(selStart: Int, selEnd: Int, candStart: Int, candEnd: Int) {
        if (!cfg.underlineWord) return
        val ic = currentInputConnection ?: return
        val hasComposing = candStart >= 0 && candEnd > candStart
        if (selStart != selEnd || !allowCorrections || mode != Mode.LETTERS) {
            if (hasComposing) ic.finishComposingText()
            return
        }
        val len = currentWord(ic).length
        if (len == 0) {
            if (hasComposing) ic.finishComposingText()
            return
        }
        val start = selStart - len
        if (start >= 0 && (candStart != start || candEnd != selStart)) ic.setComposingRegion(start, selStart)
    }

    override fun onCursorMove(direction: Int) {
        inputConnection()
        clearGlide()
        lastCorrection = null
        lastAutoSpace = false
        sendDownUpKeyEvents(if (direction > 0) KeyEvent.KEYCODE_DPAD_RIGHT else KeyEvent.KEYCODE_DPAD_LEFT)
    }

    /**
     * Свайп вверх. По порядку:
     * 1) только что применённое исправление T9 → вернуть написанное слово;
     * 2) слово печатается прямо сейчас и вот-вот будет исправлено → отменить исправление;
     * 3) слово под курсором (где бы ни стоял курсор) → применить/переключить запомненное исправление.
     */
    private fun gestureCorrection(): Boolean {
        val ic = inputConnection() ?: return false
        lastCorrection?.let { (orig, corr) ->
            lastCorrection = null
            val before = ic.getTextBeforeCursor(corr.length + 1, 0)?.toString()
            if (before == "$corr ") {
                ic.beginBatchEdit()
                ic.deleteSurroundingText(corr.length + 1, 0)
                ic.commitText("$orig ", 1)
                ic.endBatchEdit()
                learn(orig, null, 2)
                afterEdit()
                return true
            }
        }
        val word = currentWord(ic)
        val typingNow = SystemClock.uptimeMillis() - lastLetterTime < 4000
        if (typingNow && word.isNotEmpty() && cfg.autoCorrect && allowCorrections &&
            lastGlide == null && word != skipCorrectionWord
        ) {
            val prev = lastWordOf(textBefore(ic).dropLast(word.length))
            if (engine.autoCorrection(lang, word, cfg.autoCorrectStrength, prev) != null) {
                skipCorrectionWord = word
                refreshSuggestionsNow()
                return true
            }
        }
        return toggleWordCorrection(ic)
    }

    private fun caseLike(w: String, like: String): String = when {
        like.length > 1 && like.all { !it.isLetter() || it.isUpperCase() } -> w.uppercase(lang.locale)
        like.isNotEmpty() && like[0].isUpperCase() -> w.replaceFirstChar { it.titlecase(lang.locale) }
        else -> w
    }

    /** Заменяет слово под курсором (или слово слева от курсора после пробела) на запомненное исправление. */
    private fun toggleWordCorrection(ic: InputConnection): Boolean {
        if (!allowCorrections || selStart != selEnd) return false
        val before = ic.getTextBeforeCursor(64, 0)?.toString() ?: return false
        val after = ic.getTextAfterCursor(64, 0)?.toString() ?: ""
        val touches = before.isNotEmpty() && isWordChar(before.last())
        var start: Int
        var afterLen = 0
        var trailing = ""
        if (touches) {
            start = before.length
            while (start > 0 && isWordChar(before[start - 1])) start--
            while (afterLen < after.length && isWordChar(after[afterLen])) afterLen++
        } else {
            var i = before.length
            while (i > 0 && before[i - 1].isWhitespace()) i--
            if (i == 0 || !isWordChar(before[i - 1])) return false
            trailing = before.substring(i)
            start = i
            while (start > 0 && isWordChar(before[start - 1])) start--
        }
        val raw = if (touches) before.substring(start) + after.substring(0, afterLen)
        else before.substring(start, before.length - trailing.length)
        val word = raw.trimStart('\'', '’')
        start += raw.length - word.length
        if (word.length < 2) return false
        val lc = word.lowercase(lang.locale)
        val prev = lastWordOf(before.substring(0, start))
        val alt = DictionaryManager.correctionFor(lang.code, lc)
            ?: engine.autoCorrection(lang, word, Level.L, prev)?.lowercase(lang.locale)
            ?: return false
        if (alt == lc) return false
        val replacement = caseLike(alt, word)
        ic.beginBatchEdit()
        ic.deleteSurroundingText(before.length - start, if (touches) afterLen else 0)
        ic.commitText(if (touches) replacement else replacement + trailing, 1)
        ic.endBatchEdit()
        invalidateText()
        DictionaryManager.rememberCorrection(lang.code, lc, alt, true)
        lastAutoSpace = false
        lastCorrection = null
        afterEdit()
        return true
    }

    /** Переключается на голосовой ввод (системный голосовой набор), если он установлен. */
    private fun startVoiceInput() {
        val imm = getSystemService(InputMethodManager::class.java) ?: return
        try {
            for (info in imm.enabledInputMethodList) {
                if (info.packageName == packageName) continue
                val voice = imm.getEnabledInputMethodSubtypeList(info, true)
                    .firstOrNull { it.mode.equals("voice", ignoreCase = true) } ?: continue
                switchInputMethod(info.id, voice)
                return
            }
        } catch (_: Exception) {
        }
        imm.showInputMethodPicker()
    }

    private fun switchLanguage(direction: Int) {
        if (languages.size < 2) return
        langIndex = (langIndex + direction + languages.size) % languages.size
        prefs.currentLanguage = lang.code
        clearGlide()
        rebuild()
        refreshSuggestions()
    }

    // ---------------------------------------------------------------- text logic

    private fun isWordChar(c: Char) = Character.isLetter(c) || c == '\'' || c == '’'

    private fun invalidateText() {
        cachedBefore = null
        cachedAfter = null
    }

    private fun textBefore(ic: InputConnection): String =
        cachedBefore ?: (ic.getTextBeforeCursor(96, 0)?.toString() ?: "").also { cachedBefore = it }

    private fun textAfter(ic: InputConnection): String =
        cachedAfter ?: (ic.getTextAfterCursor(8, 0)?.toString() ?: "").also { cachedAfter = it }

    private fun currentWord(ic: InputConnection): String {
        if (selStart != selEnd) return ""
        val before = textBefore(ic)
        var i = before.length
        while (i > 0 && isWordChar(before[i - 1])) i--
        val word = before.substring(i).trimStart('\'', '’')
        val after = textAfter(ic)
        if (after.isNotEmpty() && isWordChar(after[0])) return ""
        return word
    }

    /** Слово, непосредственно предшествующее [text] (text должен заканчиваться пробелом). */
    private fun lastWordOf(text: String): String? {
        if (text.isEmpty() || !text.last().isWhitespace()) return null
        val t = text.trimEnd()
        if (t.isEmpty() || !isWordChar(t.last())) return null
        var i = t.length
        while (i > 0 && isWordChar(t[i - 1])) i--
        return t.substring(i).lowercase(lang.locale).trim('\'', '’').ifEmpty { null }
    }

    private fun learn(word: String, prev: String?, weight: Int = 1) {
        if (!cfg.autoLearn || !allowCorrections) return
        val w = word.lowercase(lang.locale).trim('\'', '’')
        if (w.length < 2 || !w.all { isWordChar(it) }) return
        DictionaryManager.learn(lang.code, w, prev, weight)
    }

    private fun applyShiftCase(w: String): String = when (shift) {
        Shift.LOCKED -> w.uppercase(lang.locale)
        Shift.ON -> w.replaceFirstChar { it.titlecase(lang.locale) }
        Shift.OFF -> w
    }

    private fun clearGlide() {
        lastGlide = null
        glideAlternatives = emptyList()
    }

    private fun consumeOneShotShift() {
        if (shift == Shift.ON) {
            shift = Shift.OFF
            keyboardView?.shiftState = shift.ordinal
        }
        manualShift = false
    }

    private fun handleText(text: String) {
        val ic = inputConnection() ?: return
        clearGlide()
        if (text.length == 1 && text[0] in PUNCT) {
            handlePunctuation(text[0])
            return
        }
        val out = if (shift != Shift.OFF && text.isNotEmpty() && text[0].isLetter()) {
            text.uppercase(lang.locale)
        } else text
        lastAutoSpace = false
        lastCorrection = null
        if (out.isNotEmpty() && out[0].isLetter()) lastLetterTime = SystemClock.uptimeMillis()
        ic.commitText(out, 1)
        consumeOneShotShift()
        afterEdit()
    }

    private fun handlePunctuation(p: Char) {
        val ic = inputConnection() ?: return
        clearGlide()
        if (cfg.autoCorrect && cfg.autoCorrectAfterPunct && allowCorrections) applyAutoCorrect(ic)
        val before = ic.getTextBeforeCursor(2, 0)?.toString() ?: ""
        val prevIsDigit = before.trimEnd(' ').lastOrNull()?.isDigit() == true
        if (lastAutoSpace && before.endsWith(" ")) ic.deleteSurroundingText(1, 0)
        ic.commitText(p.toString(), 1)
        lastAutoSpace = false
        lastCorrection = null
        val numeric = prevIsDigit && (p == '.' || p == ',' || p == ':')
        if (cfg.autoSpacePunct && allowAutoSpace && p in AUTO_SPACE && !numeric) {
            ic.commitText(" ", 1)
            lastAutoSpace = true
        }
        consumeOneShotShift()
        afterEdit()
    }

    private fun applyAutoCorrect(ic: InputConnection): String {
        val word = currentWord(ic)
        if (word.isEmpty()) return word
        val skip = skipCorrectionWord
        skipCorrectionWord = null
        if (skip != null && skip == word) {
            learn(word, null, 2)
            return word
        }
        val prev = lastWordOf(textBefore(ic).dropLast(word.length))
        val corrected = engine.autoCorrection(lang, word, cfg.autoCorrectStrength, prev)
        if (corrected == null) {
            rememberPending(word, prev)
            return word
        }
        ic.beginBatchEdit()
        ic.deleteSurroundingText(word.length, 0)
        ic.commitText(corrected, 1)
        ic.endBatchEdit()
        invalidateText()
        lastCorrection = word to corrected
        DictionaryManager.rememberCorrection(
            lang.code, word.lowercase(lang.locale), corrected.lowercase(lang.locale), true,
        )
        return corrected
    }

    /** Если у слова есть вероятное исправление, но оно не применено — запоминаем его для жеста. */
    private fun rememberPending(word: String, prev: String?) {
        if (!allowCorrections || word.length < 3) return
        val alt = engine.autoCorrection(lang, word, Level.L, prev) ?: return
        DictionaryManager.rememberCorrection(
            lang.code, word.lowercase(lang.locale), alt.lowercase(lang.locale), false,
        )
    }

    private fun handleSpace() {
        val ic = inputConnection() ?: return
        val now = SystemClock.uptimeMillis()
        val wasGlide = lastGlide != null
        clearGlide()
        val before = ic.getTextBeforeCursor(80, 0)?.toString() ?: ""

        if (cfg.doubleSpacePeriod && allowAutoSpace && now - lastSpaceTime < 600 &&
            before.length >= 2 && before.last() == ' ' && before[before.length - 2].isLetterOrDigit()
        ) {
            ic.deleteSurroundingText(1, 0)
            ic.commitText(". ", 1)
            lastAutoSpace = true
            lastSpaceTime = 0
            lastCorrection = null
            afterEdit()
            return
        }
        if (lastAutoSpace && before.endsWith(" ")) {
            // пробел уже поставлен автоматически после знака препинания / подсказки
            lastAutoSpace = false
            lastSpaceTime = now
            return
        }
        lastCorrection = null
        val word = currentWord(ic)
        if (word.isNotEmpty() && !wasGlide) {
            val prev = lastWordOf(before.dropLast(word.length))
            val finalWord = if (cfg.autoCorrect && allowCorrections) applyAutoCorrect(ic) else word.also { rememberPending(it, prev) }
            learn(finalWord, prev)
        }
        ic.commitText(" ", 1)
        lastAutoSpace = false
        lastSpaceTime = now
        consumeOneShotShift()
        afterEdit()
    }

    private fun handleDelete() {
        val ic = inputConnection() ?: return
        val glide = lastGlide
        if (glide != null) {
            val b = ic.getTextBeforeCursor(glide.length, 0)?.toString()
            clearGlide()
            if (b == glide) {
                ic.deleteSurroundingText(glide.length, 0)
                afterEdit()
                return
            }
        }
        lastCorrection?.let { (orig, corr) ->
            val b = ic.getTextBeforeCursor(corr.length + 1, 0)?.toString()
            lastCorrection = null
            if (b == "$corr ") {
                ic.beginBatchEdit()
                ic.deleteSurroundingText(corr.length + 1, 0)
                ic.commitText(orig, 1)
                ic.endBatchEdit()
                learn(orig, null, 2)
                afterEdit()
                return
            }
        }
        lastAutoSpace = false
        if (!ic.getSelectedText(0).isNullOrEmpty()) {
            ic.commitText("", 1)
        } else {
            val b = ic.getTextBeforeCursor(2, 0)
            if (b.isNullOrEmpty()) {
                sendDownUpKeyEvents(KeyEvent.KEYCODE_DEL)
            } else {
                val n = if (b.length == 2 && Character.isSurrogatePair(b[0], b[1])) 2 else 1
                ic.deleteSurroundingText(n, 0)
            }
        }
        afterEdit()
    }

    private fun deleteWord() {
        val ic = inputConnection() ?: return
        clearGlide()
        if (!ic.getSelectedText(0).isNullOrEmpty()) {
            ic.commitText("", 1)
            afterEdit()
            return
        }
        val before = ic.getTextBeforeCursor(64, 0)?.toString() ?: return
        val after = ic.getTextAfterCursor(64, 0)?.toString() ?: ""
        if (before.isEmpty() && after.isEmpty()) return
        val touchesWord = before.isNotEmpty() && isWordChar(before.last())
        if (touchesWord) {
            // курсор внутри слова или в его конце: удаляем слово целиком
            var start = before.length
            while (start > 0 && isWordChar(before[start - 1])) start--
            var end = 0
            while (end < after.length && isWordChar(after[end])) end++
            ic.deleteSurroundingText(before.length - start, end)
        } else {
            // курсор после пробела/знака: удаляем предыдущее слово
            var i = before.length
            while (i > 0 && before[i - 1].isWhitespace()) i--
            while (i > 0 && isWordChar(before[i - 1])) i--
            if (i == before.length) i = before.length - 1
            if (i < 0) return
            ic.deleteSurroundingText(before.length - i, 0)
        }
        lastAutoSpace = false
        lastCorrection = null
        afterEdit()
    }

    private fun handleEnter() {
        val ic = inputConnection() ?: return
        clearGlide()
        if (cfg.autoCorrect && allowCorrections && lastGlide == null) {
            val word = currentWord(ic)
            if (word.isNotEmpty()) learn(applyAutoCorrect(ic), null)
        }
        val ei = currentInputEditorInfo
        val action = ei.imeOptions and EditorInfo.IME_MASK_ACTION
        val noEnterAction = (ei.imeOptions and EditorInfo.IME_FLAG_NO_ENTER_ACTION) != 0
        if (isMultiLine || noEnterAction || action == EditorInfo.IME_ACTION_NONE ||
            action == EditorInfo.IME_ACTION_UNSPECIFIED
        ) {
            sendKeyChar('\n')
        } else {
            ic.performEditorAction(action)
        }
        lastCorrection = null
        lastAutoSpace = false
        manualShift = false
        afterEdit()
    }

    private fun handleShift() {
        if (mode != Mode.LETTERS) return
        val now = SystemClock.uptimeMillis()
        shift = when (shift) {
            Shift.OFF -> Shift.ON
            Shift.ON -> if (now - lastShiftTap < 350) Shift.LOCKED else Shift.OFF
            Shift.LOCKED -> Shift.OFF
        }
        lastShiftTap = now
        manualShift = shift != Shift.OFF
        keyboardView?.shiftState = shift.ordinal
        refreshSuggestions()
    }

    // ---------------------------------------------------------------- glide & suggestions

    override fun onGlide(path: String) {
        val ic = inputConnection() ?: return
        val candidates = engine.decodeGlide(lang, path, 4)
        if (candidates.isEmpty()) {
            handleText(path.first().toString())
            return
        }
        val cased = candidates.map { applyShiftCase(it) }
        val before = ic.getTextBeforeCursor(80, 0)?.toString() ?: ""
        val needSpace = before.isNotEmpty() && !before.last().isWhitespace() && before.last() !in OPENERS
        val prev = lastWordOf(if (needSpace) "$before " else before)
        ic.beginBatchEdit()
        if (needSpace) ic.commitText(" ", 1)
        ic.commitText(cased[0], 1)
        ic.endBatchEdit()
        lastGlide = cased[0]
        glideAlternatives = cased
        lastAutoSpace = false
        lastCorrection = null
        learn(candidates[0], prev)
        consumeOneShotShift()
        afterEdit()
    }

    override fun onSuggestionClick(index: Int) {
        val ic = inputConnection() ?: return
        val strip = toolbarView?.strip ?: return
        val text = strip.slots.getOrNull(index) ?: return
        feedback.perform(KeyCode.CHAR, cfg)

        val glide = lastGlide
        if (glide != null && glideAlternatives.isNotEmpty()) {
            val before = ic.getTextBeforeCursor(glide.length, 0)?.toString()
            if (before == glide) {
                ic.beginBatchEdit()
                ic.deleteSurroundingText(glide.length, 0)
                ic.commitText(text, 1)
                ic.endBatchEdit()
                lastGlide = text
                afterEdit()
                return
            }
            clearGlide()
        }
        val word = currentWord(ic)
        val before = ic.getTextBeforeCursor(80, 0)?.toString() ?: ""
        val prev = lastWordOf(before.dropLast(word.length))
        ic.beginBatchEdit()
        if (word.isNotEmpty()) ic.deleteSurroundingText(word.length, 0)
        else if (before.isNotEmpty() && !before.last().isWhitespace() && before.last() !in OPENERS) ic.commitText(" ", 1)
        ic.commitText(text, 1)
        lastAutoSpace = false
        if (allowAutoSpace) {
            ic.commitText(" ", 1)
            lastAutoSpace = true
        }
        ic.endBatchEdit()
        lastCorrection = null
        learn(text, prev, if (index == strip.literalSlot) 2 else 1)
        consumeOneShotShift()
        afterEdit()
    }

    private fun afterEdit() {
        invalidateText()
        updateShiftFromContext()
        refreshSuggestions()
    }

    private fun refreshSuggestions() {
        uiHandler.removeCallbacks(refreshRunnable)
        uiHandler.postDelayed(refreshRunnable, 12)
    }

    private fun refreshSuggestionsNow() {
        val tb = toolbarView ?: return
        val seq = ++suggestSeq
        if (!cfg.showSuggestions) {
            tb.strip = SuggestionStrip.EMPTY
            return
        }
        if (glideAlternatives.isNotEmpty()) {
            tb.strip = SuggestionStrip.centered(glideAlternatives)
            return
        }
        val ic = currentInputConnection
        if (ic == null || !allowCorrections || mode != Mode.LETTERS) {
            tb.strip = SuggestionStrip.EMPTY
            return
        }
        val word = currentWord(ic)
        if (skipCorrectionWord != null && word != skipCorrectionWord) skipCorrectionWord = null
        val prev = lastWordOf(textBefore(ic).dropLast(word.length))
        val capitalize = shift != Shift.OFF
        val strength = if (cfg.autoCorrect && word != skipCorrectionWord) cfg.autoCorrectStrength else null
        val l = lang
        val predictive = cfg.predictive
        try {
            suggestExecutor.execute {
                val strip = when {
                    word.isNotEmpty() -> engine.suggest(l, word, strength, predictive, prev)
                    predictive -> engine.predict(l, prev, capitalize)
                    else -> SuggestionStrip.EMPTY
                }
                uiHandler.post { if (seq == suggestSeq) toolbarView?.strip = strip }
            }
        } catch (_: RejectedExecutionException) {
        }
    }

    // ---------------------------------------------------------------- auto-capitalization

    private fun updateShiftFromContext() {
        if (mode != Mode.LETTERS || shift == Shift.LOCKED || manualShift) return
        val want = cfg.autoCapitalize && allowCaps && shouldCapitalize()
        val newShift = if (want) Shift.ON else Shift.OFF
        if (newShift != shift) {
            shift = newShift
            keyboardView?.shiftState = shift.ordinal
        }
    }

    private fun shouldCapitalize(): Boolean {
        val ic = currentInputConnection ?: return false
        val info = currentInputEditorInfo ?: return false
        val capFlags = info.inputType and (InputType.TYPE_TEXT_FLAG_CAP_SENTENCES or
            InputType.TYPE_TEXT_FLAG_CAP_WORDS or InputType.TYPE_TEXT_FLAG_CAP_CHARACTERS)
        if (capFlags != 0) return ic.getCursorCapsMode(info.inputType) != 0
        val before = textBefore(ic).takeLast(4)
        if (before.isEmpty() || before.last() == '\n') return true
        val t = before.trimEnd(' ')
        if (t.isEmpty()) return true
        return t.length != before.length && t.last() in ".!?\n"
    }

    companion object {
        private const val PUNCT = ".,!?:;"
        private const val AUTO_SPACE = ".,!?:;"
        private const val OPENERS = "([{«\"'„“/@#"
    }
}
