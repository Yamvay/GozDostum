package com.gozdostum.core.ai.cloud

import android.util.Base64
import com.gozdostum.core.data.security.SecureSettingsStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import org.json.JSONObject
import javax.inject.Inject
import javax.inject.Singleton

enum class LiveConnectionState {
    DISCONNECTED,
    CONNECTING,
    READY,
    MODEL_SPEAKING,
    ERROR
}

data class LiveSessionUiState(
    val connectionState: LiveConnectionState = LiveConnectionState.DISCONNECTED,
    val activePersona: LiveGuidancePersona = LiveGuidancePersona.GENERAL_SCENE,
    val lastUserTranscript: String = "",
    val lastAiTranscript: String = "",
    val errorMessage: String? = null
)

/**
 * Layer 2 Real-Time Cloud Client connecting over WebSocket to Gemini 3.8 Live.
 * Supports either an Ephemeral Token Broker URL (production recommended)
 * or a Keystore-encrypted BYOK Gemini API key for immediate testing.
 */
@Singleton
class GeminiLiveSessionClient @Inject constructor(
    private val okHttpClient: OkHttpClient,
    private val settingsStore: SecureSettingsStore,
    private val audioStreamer: AudioPcmStreamer
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var webSocket: WebSocket? = null
    private val aiTranscriptBuffer = StringBuilder()

    private val _state = MutableStateFlow(LiveSessionUiState())
    val state: StateFlow<LiveSessionUiState> = _state.asStateFlow()

    @Volatile
    private var lastFrameSentMs: Long = 0L

    fun connect(
        persona: LiveGuidancePersona = LiveGuidancePersona.GENERAL_SCENE,
        enableMicrophone: Boolean = true
    ) {
        disconnect()
        _state.value = LiveSessionUiState(
            connectionState = LiveConnectionState.CONNECTING,
            activePersona = persona
        )

        scope.launch {
            val wsUrl = resolveWebSocketUrl()
            if (wsUrl == null) {
                _state.value = _state.value.copy(
                    connectionState = LiveConnectionState.ERROR,
                    errorMessage = "Bulut AI için Ayarlar ekranından Gemini API anahtarı veya Token Broker adresi girin. Çevrimdışı özellikler çalışmaya devam eder."
                )
                return@launch
            }

            val modelName = settingsStore.settings.value.liveModelName
            val request = Request.Builder().url(wsUrl).build()

            webSocket = okHttpClient.newWebSocket(request, object : WebSocketListener() {
                override fun onOpen(ws: WebSocket, response: Response) {
                    ws.send(GeminiLiveProtocol.buildSetupMessage(modelName = modelName, persona = persona))
                }

                override fun onMessage(ws: WebSocket, text: String) {
                    handleServerPayload(text, enableMicrophone)
                }

                override fun onFailure(ws: WebSocket, t: Throwable, response: Response?) {
                    audioStreamer.stopAll()
                    _state.value = _state.value.copy(
                        connectionState = LiveConnectionState.ERROR,
                        errorMessage = "Canlı bağlantı kesildi: ${t.localizedMessage ?: "Ağ hatası"}"
                    )
                }

                override fun onClosed(ws: WebSocket, code: Int, reason: String) {
                    audioStreamer.stopAll()
                    _state.value = _state.value.copy(
                        connectionState = LiveConnectionState.DISCONNECTED
                    )
                }
            })
        }
    }

    private fun handleServerPayload(rawText: String, enableMicrophone: Boolean) {
        val events = GeminiLiveProtocol.parseServerMessage(rawText)
        for (event in events) {
            when (event) {
                GeminiLiveServerEvent.SetupComplete -> {
                    _state.value = _state.value.copy(
                        connectionState = LiveConnectionState.READY,
                        errorMessage = null
                    )
                    audioStreamer.startPlayback()
                    if (enableMicrophone) {
                        audioStreamer.startCapture(scope) { pcmChunk ->
                            val b64 = Base64.encodeToString(pcmChunk, Base64.NO_WRAP)
                            webSocket?.send(GeminiLiveProtocol.buildAudioInputMessage(b64))
                        }
                    }
                }

                is GeminiLiveServerEvent.AudioChunk -> {
                    _state.value = _state.value.copy(connectionState = LiveConnectionState.MODEL_SPEAKING)
                    val bytes = Base64.decode(event.pcm24kBase64, Base64.DEFAULT)
                    audioStreamer.writePlaybackChunk(bytes)
                }

                is GeminiLiveServerEvent.OutputTranscript -> {
                    aiTranscriptBuffer.append(event.text)
                    _state.value = _state.value.copy(lastAiTranscript = aiTranscriptBuffer.toString().trim())
                }

                is GeminiLiveServerEvent.TextChunk -> {
                    aiTranscriptBuffer.append(event.text)
                    _state.value = _state.value.copy(lastAiTranscript = aiTranscriptBuffer.toString().trim())
                }

                is GeminiLiveServerEvent.InputTranscript -> {
                    _state.value = _state.value.copy(lastUserTranscript = event.text.trim())
                }

                GeminiLiveServerEvent.Interrupted -> {
                    audioStreamer.interruptPlayback()
                    aiTranscriptBuffer.clear()
                    _state.value = _state.value.copy(connectionState = LiveConnectionState.READY)
                }

                GeminiLiveServerEvent.TurnComplete -> {
                    aiTranscriptBuffer.clear()
                    _state.value = _state.value.copy(connectionState = LiveConnectionState.READY)
                }

                is GeminiLiveServerEvent.GoAway -> {
                    _state.value = _state.value.copy(
                        errorMessage = "Oturum yenileniyor..."
                    )
                }
            }
        }
    }

    /**
     * Streams a JPEG camera frame at most once per `minIntervalMs` (1 FPS default, 2 FPS for Touch Panel Guide).
     */
    fun sendVideoFrameIfDue(jpegBytes: ByteArray, minIntervalMs: Long = 1000L) {
        val stateNow = _state.value.connectionState
        if (stateNow != LiveConnectionState.READY && stateNow != LiveConnectionState.MODEL_SPEAKING) return
        val now = System.currentTimeMillis()
        if (now - lastFrameSentMs < minIntervalMs) return
        lastFrameSentMs = now
        val b64 = Base64.encodeToString(jpegBytes, Base64.NO_WRAP)
        webSocket?.send(GeminiLiveProtocol.buildVideoFrameMessage(b64))
    }

    fun sendUserText(prompt: String) {
        if (prompt.isBlank()) return
        aiTranscriptBuffer.clear()
        webSocket?.send(GeminiLiveProtocol.buildTextInputMessage(prompt))
    }

    fun notifyMicPaused() {
        webSocket?.send(GeminiLiveProtocol.buildAudioStreamEndMessage())
    }

    fun disconnect() {
        audioStreamer.stopAll()
        webSocket?.close(1000, "User ended session")
        webSocket = null
        aiTranscriptBuffer.clear()
        _state.value = LiveSessionUiState(connectionState = LiveConnectionState.DISCONNECTED)
    }

    private fun resolveWebSocketUrl(): String? {
        val brokerUrl = settingsStore.settings.value.brokerUrl.trim()
        if (brokerUrl.startsWith("https://")) {
            val token = fetchEphemeralToken(brokerUrl)
            if (!token.isNullOrBlank()) {
                return "$WS_BASE_ENDPOINT?access_token=$token"
            }
        }
        val apiKey = settingsStore.getApiKey()
        if (!apiKey.isNullOrBlank()) {
            return "$WS_BASE_ENDPOINT?key=$apiKey"
        }
        return null
    }

    private fun fetchEphemeralToken(brokerUrl: String): String? = runCatching {
        val req = Request.Builder().url(brokerUrl).get().build()
        okHttpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return null
            val body = resp.body?.string().orEmpty()
            JSONObject(body).optString("token").takeIf { it.isNotBlank() }
        }
    }.getOrNull()

    companion object {
        private const val WS_BASE_ENDPOINT =
            "wss://generativelanguage.googleapis.com/ws/google.ai.generativelanguage.v1beta.GenerativeService.BidiGenerateContent"
    }
}
