package ru.sfedu.syntara.data.audio

import android.content.Context
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import ru.sfedu.syntara.domain.model.SpeechAccent
import java.util.Locale
import java.util.UUID

/**
 * Lifecycle-safe wrapper around Android TextToSpeech supporting US/UK English accents
 * and slow playback (0.7x) for pronunciation practice and listening drills.
 */
class SpeechManager(context: Context) {

    private val appContext = context.applicationContext
    private var tts: TextToSpeech? = null
    private var isInitialized = false

    private val _isReady = MutableStateFlow(false)
    val isReady: StateFlow<Boolean> = _isReady.asStateFlow()

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    private val _lastError = MutableStateFlow<String?>(null)
    val lastError: StateFlow<String?> = _lastError.asStateFlow()

    private var pendingUtterance: Triple<String, SpeechAccent, Boolean>? = null

    init {
        initEngine()
    }

    private fun initEngine() {
        runCatching {
            tts = TextToSpeech(appContext) { status ->
                if (status == TextToSpeech.SUCCESS) {
                    isInitialized = true
                    _isReady.value = true
                    _lastError.value = null
                    tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                        /** Marks speech synthesis as active when playback starts. */
                        override fun onStart(utteranceId: String?) {
                            _isSpeaking.value = true
                        }

                        /** Clears the speaking flag when utterance playback completes. */
                        override fun onDone(utteranceId: String?) {
                            _isSpeaking.value = false
                        }

                        /** Clears the speaking flag on legacy TTS playback error callbacks. */
                        @Deprecated("Deprecated in Java")
                        override fun onError(utteranceId: String?) {
                            _isSpeaking.value = false
                        }

                        /** Clears the speaking flag when TTS playback fails with an error code. */
                        override fun onError(utteranceId: String?, errorCode: Int) {
                            _isSpeaking.value = false
                        }
                    })
                    val pending = pendingUtterance
                    pendingUtterance = null
                    if (pending != null) {
                        speakInternal(pending.first, pending.second, pending.third)
                    }
                } else {
                    isInitialized = false
                    _isReady.value = false
                    _lastError.value = "Озвучка недоступна на этом устройстве"
                }
            }
        }.onFailure {
            _isReady.value = false
            _lastError.value = "Не удалось запустить движок синтеза речи"
        }
    }

    /** Speaks [text] using the requested English [accent] and optional [slow] playback rate, queueing until TTS initializes. */
    fun speak(text: String, accent: SpeechAccent = SpeechAccent.US, slow: Boolean = false) {
        val cleaned = text.trim()
        if (cleaned.isEmpty()) return
        if (!isInitialized || tts == null) {
            pendingUtterance = Triple(cleaned, accent, slow)
            if (tts == null) initEngine()
            return
        }
        speakInternal(cleaned, accent, slow)
    }

    private fun speakInternal(text: String, accent: SpeechAccent, slow: Boolean) {
        val engine = tts ?: return
        val targetLocale = when (accent) {
            SpeechAccent.US -> Locale.US
            SpeechAccent.UK -> Locale.UK
        }
        val langResult = engine.setLanguage(targetLocale)
        if (langResult == TextToSpeech.LANG_MISSING_DATA || langResult == TextToSpeech.LANG_NOT_SUPPORTED) {
            val fallbackResult = engine.setLanguage(Locale.ENGLISH)
            if (fallbackResult == TextToSpeech.LANG_MISSING_DATA || fallbackResult == TextToSpeech.LANG_NOT_SUPPORTED) {
                _lastError.value = "Английский голосовой пакет не установлен"
                return
            }
        }
        _lastError.value = null
        engine.setSpeechRate(if (slow) 0.68f else 1.0f)
        engine.setPitch(1.0f)
        val utteranceId = UUID.randomUUID().toString()
        engine.speak(text, TextToSpeech.QUEUE_FLUSH, null, utteranceId)
    }

    /** Immediately stops any active speech playback. */
    fun stop() {
        runCatching { tts?.stop() }
        _isSpeaking.value = false
    }

    /** Releases the underlying TextToSpeech engine and resets manager state. */
    fun shutdown() {
        pendingUtterance = null
        runCatching {
            tts?.stop()
            tts?.shutdown()
        }
        tts = null
        isInitialized = false
        _isReady.value = false
        _isSpeaking.value = false
    }
}
