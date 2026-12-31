package com.example.ui.components

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue

@Stable
class WordCraftKeyboardController {
    var isOpen by mutableStateOf(false)
        private set

    var alpha by mutableFloatStateOf(0.52f)
        private set

    var lang by mutableStateOf(WcLang.EN)
        private set

    var layer by mutableStateOf(WcLayer.ABC)
        private set

    var shifted by mutableStateOf(true)
        private set

    var offsetX by mutableFloatStateOf(0f)
        private set

    var offsetY by mutableFloatStateOf(0f)
        private set

    var activeFieldId by mutableStateOf<String?>(null)
        private set

    var currentValue by mutableStateOf(TextFieldValue(""))
        private set

    var suggestions by mutableStateOf(WordCraftKeyboardData.starters.getValue(WcLang.EN))
        private set

    var isVoiceListening by mutableStateOf(false)
        private set

    var voiceStatus by mutableStateOf("Tap mic to start voice typing")
        private set

    private var onCommitValue: ((TextFieldValue) -> Unit)? = null
    private var onEnterAction: (() -> Unit)? = null
    private var singleLineField: Boolean = false
    private var speechRecognizer: SpeechRecognizer? = null
    private var voiceKeepAlive: Boolean = false
    private var voiceIncludeLocale: Boolean = true
    private var voiceConsecutiveErrors: Int = 0
    private var voiceRestartRunnable: Runnable? = null
    private val mainHandler = Handler(Looper.getMainLooper())

    fun attachField(
        fieldId: String,
        value: TextFieldValue,
        singleLine: Boolean,
        preferredLayer: WcLayer? = null,
        onValueChange: (TextFieldValue) -> Unit,
        onEnter: (() -> Unit)? = null
    ) {
        activeFieldId = fieldId
        currentValue = value
        singleLineField = singleLine
        onCommitValue = onValueChange
        onEnterAction = onEnter
        if (preferredLayer != null) {
            layer = preferredLayer
        }
        isOpen = true
        refreshSuggestions()
    }

    fun updateCallbacks(
        fieldId: String,
        value: TextFieldValue,
        onValueChange: (TextFieldValue) -> Unit,
        onEnter: (() -> Unit)? = null
    ) {
        if (activeFieldId == fieldId) {
            onCommitValue = onValueChange
            onEnterAction = onEnter
            if (currentValue.text != value.text || currentValue.selection != value.selection) {
                currentValue = value
                refreshSuggestions()
            }
        }
    }

    fun detachIfActive(fieldId: String) {
        if (activeFieldId == fieldId) {
            stopVoiceTyping()
            activeFieldId = null
            onCommitValue = null
            onEnterAction = null
            isOpen = false
        }
    }

    fun show() {
        isOpen = true
    }

    fun hide() {
        stopVoiceTyping()
        isOpen = false
    }

    fun toggle() {
        if (isOpen) hide() else show()
    }

    fun updateAlpha(next: Float) {
        alpha = next.coerceIn(0.15f, 0.95f)
    }

    fun moveBy(dx: Float, dy: Float, allowHorizontal: Boolean, maxYUp: Float, maxYDown: Float, maxX: Float) {
        offsetY = (offsetY + dy).coerceIn(maxYUp, maxYDown)
        if (allowHorizontal) {
            offsetX = (offsetX + dx).coerceIn(-maxX, maxX)
        }
    }

    fun resetPositionForOrientation(isLandscape: Boolean) {
        if (!isLandscape) offsetX = 0f
        offsetY = 0f
    }

    fun toggleShift() {
        shifted = !shifted
    }

    fun switchLayer(next: WcLayer) {
        layer = next
    }

    fun toggleEmojiLayer() {
        layer = if (layer == WcLayer.EMOJI) WcLayer.ABC else WcLayer.EMOJI
    }

    fun cycleLanguage() {
        val all = WcLang.entries
        val next = all[(all.indexOf(lang) + 1) % all.size]
        setLanguage(next)
    }

    fun setLanguage(next: WcLang) {
        lang = next
        layer = WcLayer.ABC
        shifted = false
        refreshSuggestions()
        if (voiceKeepAlive) {
            voiceStatus = listeningPrompt()
            try {
                speechRecognizer?.stopListening()
            } catch (_: Exception) {
            }
        }
    }

    fun setLanguageForFont(fontLabel: String) {
        val mapped = WordCraftKeyboardData.langForFontName(fontLabel)
        if (mapped != lang) {
            setLanguage(mapped)
        }
    }

    fun onKeyTap(key: String) {
        when (key) {
            "SHIFT" -> toggleShift()
            "123" -> switchLayer(WcLayer.SYM)
            "ABC" -> switchLayer(WcLayer.ABC)
            "EMOJI" -> toggleEmojiLayer()
            "SPACE" -> insertText(" ")
            "BKSP" -> backspace()
            "ENTER" -> {
                if (singleLineField) {
                    val action = onEnterAction
                    if (action != null) {
                        action()
                    } else {
                        hide()
                    }
                } else {
                    insertText("\n")
                }
            }
            else -> {
                insertText(key)
                if (layer == WcLayer.ABC && lang == WcLang.EN && shifted) {
                    shifted = false
                }
            }
        }
    }

    fun insertText(str: String) {
        val value = currentValue
        val start = value.selection.min.coerceIn(0, value.text.length)
        val end = value.selection.max.coerceIn(0, value.text.length)
        val nextText = value.text.replaceRange(start, end, str)
        val nextCursor = start + str.length
        commitValue(TextFieldValue(nextText, TextRange(nextCursor)))
    }

    fun backspace() {
        val value = currentValue
        val start = value.selection.min.coerceIn(0, value.text.length)
        val end = value.selection.max.coerceIn(0, value.text.length)
        val next = when {
            start != end -> {
                TextFieldValue(value.text.replaceRange(start, end, ""), TextRange(start))
            }
            start > 0 -> {
                val prevIndex = findPrevCodePointStart(value.text, start)
                TextFieldValue(value.text.replaceRange(prevIndex, start, ""), TextRange(prevIndex))
            }
            else -> return
        }
        commitValue(next)
    }

    fun applySuggestion(word: String) {
        if (word.isEmpty()) return
        val next = WordCraftKeyboardData.replaceCurrentWord(currentValue, word)
        commitValue(next)
    }

    private fun commitValue(next: TextFieldValue) {
        currentValue = next
        onCommitValue?.invoke(next)
        refreshSuggestions()
    }

    private fun refreshSuggestions() {
        suggestions = WordCraftKeyboardData.computeSuggestions(currentValue, lang)
    }

    private fun findPrevCodePointStart(text: String, index: Int): Int {
        if (index <= 1) return 0
        val cp = Character.codePointBefore(text, index)
        return (index - Character.charCount(cp)).coerceAtLeast(0)
    }

    // --- Voice Typing via Android SpeechRecognizer ---

    private fun listeningPrompt(): String = "Listening (${lang.label}) — speak now"

    fun toggleVoiceTyping(context: Context, onUnavailable: (String) -> Unit) {
        if (voiceKeepAlive || isVoiceListening) {
            stopVoiceTyping()
            return
        }
        if (!SpeechRecognizer.isRecognitionAvailable(context)) {
            onUnavailable("Voice typing is not available on this device")
            return
        }
        voiceKeepAlive = true
        isVoiceListening = true
        voiceIncludeLocale = true
        voiceConsecutiveErrors = 0
        voiceStatus = listeningPrompt()
        startRecognizerLoop(context.applicationContext, recreateRecognizer = true, onUnavailable = onUnavailable)
    }

    fun stopVoiceTyping() {
        voiceKeepAlive = false
        isVoiceListening = false
        voiceRestartRunnable?.let { mainHandler.removeCallbacks(it) }
        voiceRestartRunnable = null
        voiceStatus = "Tap mic to start voice typing"
        mainHandler.post {
            try {
                speechRecognizer?.cancel()
                speechRecognizer?.destroy()
            } catch (_: Exception) {
            }
            speechRecognizer = null
        }
    }

    private fun scheduleVoiceRestart(
        appContext: Context,
        delayMs: Long,
        recreateRecognizer: Boolean,
        onUnavailable: (String) -> Unit
    ) {
        if (!voiceKeepAlive) return
        voiceRestartRunnable?.let { mainHandler.removeCallbacks(it) }
        if (recreateRecognizer) {
            mainHandler.post {
                try {
                    speechRecognizer?.cancel()
                    speechRecognizer?.destroy()
                } catch (_: Exception) {
                }
                speechRecognizer = null
            }
        }
        val r = Runnable {
            voiceRestartRunnable = null
            if (voiceKeepAlive) {
                startRecognizerLoop(appContext, recreateRecognizer = recreateRecognizer, onUnavailable = onUnavailable)
            }
        }
        voiceRestartRunnable = r
        mainHandler.postDelayed(r, delayMs)
    }

    private fun startRecognizerLoop(
        appContext: Context,
        recreateRecognizer: Boolean,
        onUnavailable: (String) -> Unit
    ) {
        if (!voiceKeepAlive) return
        mainHandler.post {
            if (!voiceKeepAlive) return@post
            if (recreateRecognizer || speechRecognizer == null) {
                try {
                    speechRecognizer?.cancel()
                    speechRecognizer?.destroy()
                } catch (_: Exception) {
                }
                val created = try {
                    SpeechRecognizer.createSpeechRecognizer(appContext)
                } catch (_: Exception) {
                    stopVoiceTyping()
                    onUnavailable("Unable to start voice typing")
                    return@post
                }
                created.setRecognitionListener(object : RecognitionListener {
                    override fun onReadyForSpeech(params: Bundle?) {
                        voiceStatus = listeningPrompt()
                    }

                    override fun onBeginningOfSpeech() {}
                    override fun onRmsChanged(rmsdB: Float) {}
                    override fun onBufferReceived(buffer: ByteArray?) {}
                    override fun onEndOfSpeech() {}

                    override fun onError(error: Int) {
                        if (!voiceKeepAlive) return
                        when (error) {
                            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> {
                                stopVoiceTyping()
                                onUnavailable("Microphone permission is required for voice typing")
                            }
                            SpeechRecognizer.ERROR_AUDIO -> {
                                stopVoiceTyping()
                                onUnavailable("Microphone unavailable")
                            }
                            12, 13 -> {
                                voiceConsecutiveErrors++
                                if (voiceIncludeLocale) {
                                    voiceIncludeLocale = false
                                    voiceStatus = "Using default speech language…"
                                    scheduleVoiceRestart(appContext, 400L, recreateRecognizer = false, onUnavailable = onUnavailable)
                                } else {
                                    stopVoiceTyping()
                                    onUnavailable("Speech language unavailable")
                                }
                            }
                            SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> {
                                scheduleVoiceRestart(appContext, 350L, recreateRecognizer = false, onUnavailable = onUnavailable)
                            }
                            SpeechRecognizer.ERROR_RECOGNIZER_BUSY, SpeechRecognizer.ERROR_CLIENT -> {
                                voiceConsecutiveErrors++
                                if (voiceConsecutiveErrors >= 3) {
                                    stopVoiceTyping()
                                    onUnavailable("Voice typing unavailable (error $error)")
                                } else {
                                    voiceStatus = "Mic busy — retrying…"
                                    scheduleVoiceRestart(appContext, 850L, recreateRecognizer = true, onUnavailable = onUnavailable)
                                }
                            }
                            SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT, SpeechRecognizer.ERROR_SERVER, 11 -> {
                                voiceConsecutiveErrors++
                                if (voiceConsecutiveErrors >= 2) {
                                    stopVoiceTyping()
                                    onUnavailable("Voice typing network/server error")
                                } else {
                                    voiceStatus = "Network issue — retrying…"
                                    scheduleVoiceRestart(appContext, 1100L, recreateRecognizer = true, onUnavailable = onUnavailable)
                                }
                            }
                            else -> {
                                voiceConsecutiveErrors++
                                if (voiceConsecutiveErrors >= 2) {
                                    stopVoiceTyping()
                                    onUnavailable("Voice typing error ($error)")
                                } else {
                                    scheduleVoiceRestart(appContext, 700L, recreateRecognizer = true, onUnavailable = onUnavailable)
                                }
                            }
                        }
                    }

                    override fun onResults(results: Bundle?) {
                        voiceConsecutiveErrors = 0
                        val spoken = results
                            ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                            ?.firstOrNull()
                            ?.trim()
                            .orEmpty()
                        if (spoken.isNotEmpty()) {
                            insertText("$spoken ")
                            voiceStatus = "Added: \"$spoken\""
                        }
                        if (voiceKeepAlive) {
                            scheduleVoiceRestart(appContext, 450L, recreateRecognizer = false, onUnavailable = onUnavailable)
                        } else {
                            stopVoiceTyping()
                        }
                    }

                    override fun onPartialResults(partialResults: Bundle?) {
                        val partial = partialResults
                            ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                            ?.firstOrNull()
                            ?.trim()
                            .orEmpty()
                        if (partial.isNotEmpty()) {
                            voiceStatus = "(${lang.label}) $partial"
                        }
                    }

                    override fun onEvent(eventType: Int, params: Bundle?) {}
                })
                speechRecognizer = created
            } else {
                try {
                    speechRecognizer?.cancel()
                } catch (_: Exception) {
                }
            }

            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, appContext.packageName)
                if (voiceIncludeLocale) {
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, lang.speechLocale)
                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, lang.speechLocale)
                }
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 5)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1500L)
                putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, 1200L)
            }
            try {
                speechRecognizer?.startListening(intent)
            } catch (_: Exception) {
                stopVoiceTyping()
                onUnavailable("Unable to start voice typing")
            }
        }
    }
}

val LocalWordCraftKeyboard = staticCompositionLocalOf<WordCraftKeyboardController> {
    error("LocalWordCraftKeyboard not provided")
}
