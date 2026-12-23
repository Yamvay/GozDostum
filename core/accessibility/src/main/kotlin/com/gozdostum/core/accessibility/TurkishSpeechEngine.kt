package com.gozdostum.core.accessibility

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import com.gozdostum.core.common.TurkishTextAnalyzer
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.Locale
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

enum class SpeechPriority {
    /** Critical safety (obstacles < 1.2m, SOS) — flushes immediately */
    CRITICAL,
    /** Explicit user request (tap, voice query, button action) */
    USER_ACTION,
    /** Passive live updates (OCR/color/status) — debounced */
    AMBIENT
}

/**
 * Turkish-first TextToSpeech arbiter with Android AudioFocus management,
 * priority interruption, and OCR repetition suppression.
 */
@Singleton
class TurkishSpeechEngine @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private var tts: TextToSpeech? = null
    @Volatile
    private var isReady = false
    @Volatile
    private var liveSessionMuted = false

    @Volatile
    var speechRate: Float = 1.05f
        set(value) {
            field = value.coerceIn(0.6f, 2.0f)
            tts?.setSpeechRate(field)
        }

    private var lastAmbientText: String = ""
    private var lastAmbientTimeMs: Long = 0L

    private val _isSpeaking = MutableStateFlow(false)
    val isSpeaking: StateFlow<Boolean> = _isSpeaking.asStateFlow()

    private val _lastSpoken = MutableStateFlow("")
    val lastSpoken: StateFlow<String> = _lastSpoken.asStateFlow()

    private val audioAttributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ASSISTANCE_ACCESSIBILITY)
        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
        .build()

    private val focusRequest = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)
        .setAudioAttributes(audioAttributes)
        .setOnAudioFocusChangeListener { }
        .build()

    init {
        initialize()
    }

    private fun initialize() {
        tts = TextToSpeech(context) { status ->
            if (status == TextToSpeech.SUCCESS) {
                val trLocale = Locale.forLanguageTag("tr-TR")
                val res = tts?.setLanguage(trLocale)
                if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
                    tts?.setLanguage(Locale.getDefault())
                }
                tts?.setAudioAttributes(audioAttributes)
                tts?.setSpeechRate(speechRate)
                tts?.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) {
                        _isSpeaking.value = true
                    }

                    override fun onDone(utteranceId: String?) {
                        _isSpeaking.value = false
                        audioManager.abandonAudioFocusRequest(focusRequest)
                    }

                    @Deprecated("Deprecated in Java")
                    override fun onError(utteranceId: String?) {
                        _isSpeaking.value = false
                        audioManager.abandonAudioFocusRequest(focusRequest)
                    }
                })
                isReady = true
            }
        }
    }

    /**
     * When Gemini Live native audio is streaming, mute ambient TTS so voices never collide.
     * Critical safety warnings still break through.
     */
    fun setLiveAudioSessionActive(active: Boolean) {
        liveSessionMuted = active
        if (active) {
            stop()
        }
    }

    fun speak(
        text: String,
        priority: SpeechPriority = SpeechPriority.USER_ACTION
    ) {
        val cleaned = text.trim()
        if (cleaned.isEmpty()) return
        if (liveSessionMuted && priority != SpeechPriority.CRITICAL) return

        val now = System.currentTimeMillis()
        if (priority == SpeechPriority.AMBIENT) {
            val isTooSoon = (now - lastAmbientTimeMs) < 2800L
            val isDuplicate = TurkishTextAnalyzer.textSimilarity(cleaned, lastAmbientText) > 0.72f
            if (isTooSoon && isDuplicate) return
            lastAmbientText = cleaned
            lastAmbientTimeMs = now
        }

        _lastSpoken.value = cleaned
        if (!isReady) return

        audioManager.requestAudioFocus(focusRequest)
        val queueMode = when (priority) {
            SpeechPriority.CRITICAL, SpeechPriority.USER_ACTION -> TextToSpeech.QUEUE_FLUSH
            SpeechPriority.AMBIENT -> TextToSpeech.QUEUE_FLUSH
        }
        val params = Bundle().apply {
            putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, 1.0f)
        }
        tts?.speak(cleaned, queueMode, params, UUID.randomUUID().toString())
    }

    fun repeatLast() {
        val text = _lastSpoken.value
        if (text.isNotBlank()) {
            speak(text, SpeechPriority.USER_ACTION)
        }
    }

    fun stop() {
        tts?.stop()
        _isSpeaking.value = false
        audioManager.abandonAudioFocusRequest(focusRequest)
    }

    fun shutdown() {
        tts?.stop()
        tts?.shutdown()
        tts = null
        isReady = false
    }
}
