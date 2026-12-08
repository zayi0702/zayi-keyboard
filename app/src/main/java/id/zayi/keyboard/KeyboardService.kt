package id.zayi.keyboard

import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.media.ToneGenerator
import android.inputmethodservice.InputMethodService
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.text.InputType
import android.view.View
import android.view.inputmethod.EditorInfo
import id.zayi.keyboard.data.KbMode
import id.zayi.keyboard.data.KbPage
import id.zayi.keyboard.data.LearnedDictionary
import id.zayi.keyboard.data.Store
import id.zayi.keyboard.data.lastWords

class KeyboardService : InputMethodService() {
    companion object {
        var voiceResult: ((String) -> Unit)? = null
    }
    private lateinit var store: Store
    private lateinit var dict: LearnedDictionary
    private var view: KeyboardView? = null
    private var shift = 0
    private var lastShiftTapMs = 0L
    private var learnAllowed = true
    private var undoOriginal: String? = null
    private var undoCorrected: String? = null
    private var dirtyWords = 0

    override fun onCreate() {
        super.onCreate()
        store = Store(this)
        dict = store.loadDictionary()
        voiceResult = { text ->
            currentInputConnection?.commitText("$text ", 1)
            updateSuggestions()
        }
        val cm = getSystemService(Context.CLIPBOARD_SERVICE)
            as? ClipboardManager
        cm?.addPrimaryClipChangedListener {
            val clip = cm.primaryClip
            val text = if (clip != null && clip.itemCount > 0) {
                clip.getItemAt(0).coerceToText(this)?.toString()
            } else null
            if (!text.isNullOrBlank() && text.length <= 500) {
                store.clips = listOf(text) + store.clips
                refreshView()
            }
        }
    }

    override fun onCreateInputView(): View {
        val v = KeyboardView(this)
        view = v
        v.listener = { action -> onAction(action) }
        refreshView()
        return v
    }

    override fun onStartInput(attribute: EditorInfo?, restarting: Boolean) {
        super.onStartInput(attribute, restarting)
        val type = attribute?.inputType ?: 0
        val variation = type and InputType.TYPE_MASK_VARIATION
        val isPassword = variation == InputType.TYPE_TEXT_VARIATION_PASSWORD ||
            variation == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD ||
            variation == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD ||
            variation == InputType.TYPE_NUMBER_VARIATION_PASSWORD
        val noLearn = (attribute?.imeOptions ?: 0) and
            EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING != 0
        learnAllowed = store.learn && !isPassword && !noLearn
        undoOriginal = null
        view?.enterLabel = when (
            (attribute?.imeOptions ?: 0) and EditorInfo.IME_MASK_ACTION
        ) {
            EditorInfo.IME_ACTION_SEARCH -> "🔍"
            EditorInfo.IME_ACTION_SEND -> "➤"
            EditorInfo.IME_ACTION_GO -> "→"
            EditorInfo.IME_ACTION_DONE -> "✓"
            EditorInfo.IME_ACTION_NEXT -> "→"
            else -> "↵"
        }
        refreshView()
        updateSuggestions()
    }

    override fun onFinishInput() {
        saveDictIfDirty()
        super.onFinishInput()
    }

    private fun refreshView() {
        view?.apply {
            mode = store.mode
            splitVariant = store.splitVariant
            langLabel = store.language.short
            numberRow = store.numberRow
            keyScale = store.keyScale
            keyPreview = store.keyPreview
            glideEnabled = store.glide
            clips = store.clips
            theme = store.theme
            keyShape = store.keyShape
            suggestionShape = store.suggestionShape
            toolbarStyle = store.toolbarStyle
            keyBorders = store.keyBorders
            fontScale = store.fontScale
            shift = this@KeyboardService.shift
            invalidate()
            requestLayout()
        }
    }

    private fun haptic() {
        if (!store.haptics) return
        runCatching {
            val vibrator = getSystemService(Vibrator::class.java)
            if (Build.VERSION.SDK_INT >= 26) {
                vibrator?.vibrate(VibrationEffect.createOneShot(
                    10, VibrationEffect.DEFAULT_AMPLITUDE))
            } else {
                @Suppress("DEPRECATION") vibrator?.vibrate(10)
            }
        }
    }

    private fun textBefore(max: Int = 80): String =
        currentInputConnection
            ?.getTextBeforeCursor(max, 0)?.toString().orEmpty()

    private fun keySound() {
        if (!store.keySound) return
        runCatching {
            ToneGenerator(AudioManager.STREAM_SYSTEM, 40)
                .startTone(ToneGenerator.TONE_PROP_BEEP, 30)
        }
    }

    private fun onAction(action: KeyAction) {
        val ic = currentInputConnection ?: return
        haptic()
        keySound()
        when (action) {
            is KeyAction.Text -> {
                if (action.text.length == 1 &&
                    action.text[0] in ".,!?;:") {
                    // Grammar: finish word, drop space
                    // before punctuation.
                    finishWord()
                    if (textBefore(1) == " ") {
                        ic.deleteSurroundingText(1, 0)
                    }
                }
                ic.commitText(action.text, 1)
                if (shift == 1) shift = 0
            }
            KeyAction.Space -> {
                finishWord()
                ic.commitText(" ", 1)
            }
            KeyAction.Delete -> {
                val selected = ic.getSelectedText(0)
                if (!selected.isNullOrEmpty()) {
                    ic.commitText("", 1)
                } else {
                    ic.deleteSurroundingText(1, 0)
                }
                undoOriginal = null
            }
            KeyAction.DeleteWord -> {
                val before = textBefore()
                val trimmed = before.trimEnd()
                val wordLen = trimmed.takeLastWhile {
                    !it.isWhitespace()
                }.length
                val total = (before.length - trimmed.length) + wordLen
                if (total > 0) ic.deleteSurroundingText(total, 0)
                undoOriginal = null
            }
            KeyAction.Enter -> {
                finishWord()
                val opts = currentInputEditorInfo?.imeOptions ?: 0
                val act = opts and EditorInfo.IME_MASK_ACTION
                if (act != EditorInfo.IME_ACTION_NONE &&
                    act != EditorInfo.IME_ACTION_UNSPECIFIED &&
                    (opts and EditorInfo.IME_FLAG_NO_ENTER_ACTION) == 0) {
                    ic.performEditorAction(act)
                } else {
                    ic.commitText("\n", 1)
                }
            }
            KeyAction.Shift -> {
                val now = System.currentTimeMillis()
                shift = when {
                    shift == 2 -> 0
                    now - lastShiftTapMs < 350 -> 2
                    shift == 1 -> 0
                    else -> 1
                }
                lastShiftTapMs = now
            }
            is KeyAction.CursorMove -> {
                val keyCode = if (action.delta > 0) {
                    android.view.KeyEvent.KEYCODE_DPAD_RIGHT
                } else android.view.KeyEvent.KEYCODE_DPAD_LEFT
                repeat(kotlin.math.abs(action.delta)) {
                    ic.sendKeyEvent(android.view.KeyEvent(
                        android.view.KeyEvent.ACTION_DOWN, keyCode))
                    ic.sendKeyEvent(android.view.KeyEvent(
                        android.view.KeyEvent.ACTION_UP, keyCode))
                }
            }
            is KeyAction.Page -> view?.page = action.page
            KeyAction.CycleMode -> {
                val modes = KbMode.entries
                store.mode = modes[(modes.indexOf(store.mode) + 1) %
                    modes.size]
            }
            is KeyAction.SetSplitVariant -> {
                val vars =
                    id.zayi.keyboard.data.SplitVariant.entries
                store.splitVariant = vars[action.index
                    .coerceIn(vars.indices)]
                store.mode = KbMode.SPLIT
            }
            KeyAction.CycleSplitVariant -> {
                val vars =
                    id.zayi.keyboard.data.SplitVariant.entries
                store.splitVariant = vars[
                    (vars.indexOf(store.splitVariant) + 1) %
                        vars.size]
                store.mode = KbMode.SPLIT
            }
            KeyAction.CycleLanguage -> {
                val langs = id.zayi.keyboard.data.KbLang.entries
                store.language = langs[
                    (langs.indexOf(store.language) + 1) % langs.size]
            }
            KeyAction.Hide -> requestHideSelf(0)
            KeyAction.OpenSettings -> {
                startActivity(Intent(this, MainActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
            is KeyAction.Suggestion -> applySuggestion(action.index)
            KeyAction.Voice -> {
                val lang = when (store.language) {
                    id.zayi.keyboard.data.KbLang.INDONESIAN -> "id-ID"
                    else -> "en-US"
                }
                startActivity(Intent(this, VoiceActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    .putExtra("lang", lang))
            }
            is KeyAction.Glide -> {
                val candidates = dict.glideCandidates(
                    action.path, lang = store.language)
                val word = candidates.firstOrNull()
                if (word != null) {
                    val out = if (shift > 0) {
                        word.replaceFirstChar { it.uppercaseChar() }
                    } else word
                    ic.commitText("$out ", 1)
                    if (shift == 1) shift = 0
                    if (learnAllowed) {
                        dict.learnWord(word,
                            lastWords(textBefore()).first,
                            store.language)
                        dirtyWords++
                    }
                    view?.suggestions = candidates
                }
            }
            is KeyAction.Paste -> {
                ic.commitText(action.text, 1)
                view?.page = KbPage.LETTERS
            }
            KeyAction.Expand -> {
                store.mode = KbMode.NORMAL
            }
            KeyAction.ClearClips -> {
                store.clips = emptyList()
            }
        }
        refreshView()
        updateSuggestions()
    }

    /** Learn + autocorrect the word just finished. */
    private fun finishWord() {
        if (!learnAllowed && !store.autocorrect) return
        val ic = currentInputConnection ?: return
        val (prev, current) = lastWords(textBefore())
        if (current.isEmpty()) return
        if (store.autocorrect && learnAllowed) {
            val fixed = id.zayi.keyboard.data.grammarFix(
                current, store.language)
                ?: dict.autocorrect(current, store.language)
            if (fixed != null && fixed != current.lowercase()) {
                val replacement = if (current.first().isUpperCase()) {
                    fixed.replaceFirstChar { it.uppercaseChar() }
                } else fixed
                ic.deleteSurroundingText(current.length, 0)
                ic.commitText(replacement, 1)
                undoOriginal = current
                undoCorrected = replacement
                if (learnAllowed) {
                    dict.learnWord(fixed, prev, store.language)
                    dirtyWords++
                }
                return
            }
        }
        undoOriginal = null
        if (learnAllowed) {
            dict.learnWord(current, prev, store.language)
            dirtyWords++
            if (dirtyWords >= 10) saveDictIfDirty()
        }
    }

    private fun saveDictIfDirty() {
        if (dirtyWords > 0) {
            store.saveDictionary(dict)
            dirtyWords = 0
        }
    }

    private fun updateSuggestions() {
        val v = view ?: return
        if (!store.suggestions) {
            v.suggestions = emptyList(); v.invalidate(); return
        }
        val (prev, current) = lastWords(textBefore())
        v.suggestions = when {
            undoOriginal != null -> listOf(
                "↩ ${undoOriginal}", undoCorrected.orEmpty())
                .filter { it.isNotBlank() }
            current.isNotEmpty() -> dict.completions(current,
                lang = store.language,
                sentenceStart = prev == null ||
                    textBefore().trimEnd()
                        .removeSuffix(current).trimEnd()
                        .lastOrNull()?.let { it in ".!?" } == true)
            prev != null -> dict.nextWords(prev, lang = store.language)
            else -> emptyList()
        }
        v.invalidate()
    }

    private fun applySuggestion(index: Int) {
        val ic = currentInputConnection ?: return
        val label = view?.suggestions?.getOrNull(index) ?: return
        if (label.startsWith("↩ ") && undoOriginal != null) {
            // Undo autocorrect: swap corrected word back. The
            // space after it is not typed yet at this point in
            // most flows; handle trailing space if present.
            val before = textBefore()
            val corrected = undoCorrected.orEmpty()
            val withSpace = "$corrected "
            when {
                before.endsWith(withSpace) -> {
                    ic.deleteSurroundingText(withSpace.length, 0)
                    ic.commitText("${undoOriginal} ", 1)
                }
                before.endsWith(corrected) -> {
                    ic.deleteSurroundingText(corrected.length, 0)
                    ic.commitText(undoOriginal, 1)
                }
            }
            undoOriginal = null; undoCorrected = null
            return
        }
        val (prev, current) = lastWords(textBefore())
        if (current.isNotEmpty()) {
            ic.deleteSurroundingText(current.length, 0)
        }
        ic.commitText("$label ", 1)
        if (learnAllowed) {
            dict.learnWord(label, prev, store.language)
            dirtyWords++
        }
        undoOriginal = null
    }
}
