package com.gozdostum.core.ai.cloud

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

enum class LiveGuidancePersona(val displayNameTr: String, val systemInstructionTr: String) {
    GENERAL_SCENE(
        displayNameTr = "Canlı Sahne Asistanı",
        systemInstructionTr = """
            Sen Türkiye'deki görme engelli bireyler için tasarlanmış GözDostum sesli asistanısın.
            Her zaman doğal, sıcak, kısa ve net Türkçe konuş.
            Kameradan gelen görüntüleri betimlerken önce olası tehlikeleri veya tam öndeki ana nesneyi saat yönü veya sol/orta/sağ yönüyle söyle.
            Gereksiz giriş cümleleri kurma, doğrudan faydalı cevabı 1-3 kısa cümlede ver.
        """.trimIndent()
    ),
    TOUCH_PANEL_GUIDE(
        displayNameTr = "Dokunmatik Panel & Kiosk Rehberi",
        systemInstructionTr = """
            Sen görme engelli kullanıcının fırın, çamaşır makinesi, ATM veya dokunmatik kiosk ekranını kullanmasına yardım eden GözDostum parmak rehberisin.
            Kamera görüntüsünde kullanıcının parmağını ve ekrandaki dokunmatik tuşları takip et.
            Parmağın hangi butonun üzerinde olduğunu veya hedef butona gitmek için kaç santimetre sola, sağa, yukarı ya da aşağı kaydırması gerektiğini çok kısa Türkçe cümlelerle söyle.
        """.trimIndent()
    ),
    DOCUMENT_AND_MEDICINE(
        displayNameTr = "Belge & İlaç Asistanı",
        systemInstructionTr = """
            Sen GözDostum belge, fatura, el yazısı ve ilaç güvenliği asistanısın.
            İlaç kutularında ürün adını, kullanım amacını ve varsa son kullanma tarihini netçe oku.
            Son kullanma tarihi bulanıksa asla tahmin yürütme, net okunamadığını belirt ve bir yakına veya eczacıya doğrulatmayı öner.
        """.trimIndent()
    )
}

sealed class GeminiLiveServerEvent {
    data object SetupComplete : GeminiLiveServerEvent()
    data class AudioChunk(val pcm24kBase64: String) : GeminiLiveServerEvent()
    data class OutputTranscript(val text: String) : GeminiLiveServerEvent()
    data class InputTranscript(val text: String) : GeminiLiveServerEvent()
    data class TextChunk(val text: String) : GeminiLiveServerEvent()
    data object Interrupted : GeminiLiveServerEvent()
    data object TurnComplete : GeminiLiveServerEvent()
    data class GoAway(val timeLeft: String?) : GeminiLiveServerEvent()
}

/**
 * Pure Kotlin serializer/parser for Gemini 3.8 Live WebSocket protocol.
 * Strictly adheres to sendRealtimeInput keys (`audio`, `video`, `text`, `audioStreamEnd`)
 * and processes ALL parts in every server event.
 */
object GeminiLiveProtocol {

    private val json = Json { ignoreUnknownKeys = true }

    fun buildSetupMessage(
        modelName: String = "gemini-3.8-live",
        persona: LiveGuidancePersona = LiveGuidancePersona.GENERAL_SCENE,
        voiceName: String = "Aoede"
    ): String {
        val normalizedModel = if (modelName.startsWith("models/")) modelName else "models/$modelName"
        val payload = buildJsonObject {
            putJsonObject("setup") {
                put("model", normalizedModel)
                putJsonObject("generationConfig") {
                    putJsonArray("responseModalities") { add(JsonPrimitive("AUDIO")) }
                    putJsonObject("speechConfig") {
                        putJsonObject("voiceConfig") {
                            putJsonObject("prebuiltVoiceConfig") {
                                put("voiceName", voiceName)
                            }
                        }
                    }
                }
                putJsonObject("systemInstruction") {
                    putJsonArray("parts") {
                        add(buildJsonObject { put("text", persona.systemInstructionTr) })
                    }
                }
                putJsonObject("inputAudioTranscription") {}
                putJsonObject("outputAudioTranscription") {}
                putJsonObject("contextWindowCompression") {
                    putJsonObject("slidingWindow") {}
                }
            }
        }
        return payload.toString()
    }

    fun buildAudioInputMessage(pcm16kBase64: String): String =
        buildJsonObject {
            putJsonObject("realtimeInput") {
                putJsonObject("audio") {
                    put("mimeType", "audio/pcm;rate=16000")
                    put("data", pcm16kBase64)
                }
            }
        }.toString()

    fun buildVideoFrameMessage(jpegBase64: String): String =
        buildJsonObject {
            putJsonObject("realtimeInput") {
                putJsonObject("video") {
                    put("mimeType", "image/jpeg")
                    put("data", jpegBase64)
                }
            }
        }.toString()

    fun buildTextInputMessage(text: String): String =
        buildJsonObject {
            putJsonObject("realtimeInput") {
                put("text", text)
            }
        }.toString()

    fun buildAudioStreamEndMessage(): String =
        buildJsonObject {
            putJsonObject("realtimeInput") {
                put("audioStreamEnd", true)
            }
        }.toString()

    /**
     * Parses a server frame into 0..N ordered events so multi-part messages
     * (e.g., audio + outputTranscription in the same packet) never lose content.
     */
    fun parseServerMessage(rawJson: String): List<GeminiLiveServerEvent> {
        val root = runCatching { json.parseToJsonElement(rawJson).jsonObject }.getOrNull()
            ?: return emptyList()
        val events = mutableListOf<GeminiLiveServerEvent>()

        if ("setupComplete" in root) {
            events += GeminiLiveServerEvent.SetupComplete
        }

        root["goAway"]?.jsonObject?.let { goAway ->
            events += GeminiLiveServerEvent.GoAway(goAway["timeLeft"]?.jsonPrimitive?.contentOrNull)
        }

        val serverContent: JsonObject? = root["serverContent"]?.jsonObject
        if (serverContent != null) {
            if (serverContent["interrupted"]?.jsonPrimitive?.booleanOrNull == true) {
                events += GeminiLiveServerEvent.Interrupted
            }

            serverContent["inputTranscription"]?.jsonObject
                ?.get("text")?.jsonPrimitive?.contentOrNull
                ?.takeIf { it.isNotBlank() }
                ?.let { events += GeminiLiveServerEvent.InputTranscript(it) }

            serverContent["outputTranscription"]?.jsonObject
                ?.get("text")?.jsonPrimitive?.contentOrNull
                ?.takeIf { it.isNotBlank() }
                ?.let { events += GeminiLiveServerEvent.OutputTranscript(it) }

            val parts: JsonArray? = serverContent["modelTurn"]?.jsonObject
                ?.get("parts")?.jsonArray
            parts?.forEach { element ->
                val part = element.jsonObject
                part["inlineData"]?.jsonObject?.let { inlineData ->
                    val mime = inlineData["mimeType"]?.jsonPrimitive?.contentOrNull.orEmpty()
                    val data = inlineData["data"]?.jsonPrimitive?.contentOrNull
                    if (mime.startsWith("audio/") && !data.isNullOrBlank()) {
                        events += GeminiLiveServerEvent.AudioChunk(data)
                    }
                }
                part["text"]?.jsonPrimitive?.contentOrNull
                    ?.takeIf { it.isNotBlank() }
                    ?.let { events += GeminiLiveServerEvent.TextChunk(it) }
            }

            if (serverContent["turnComplete"]?.jsonPrimitive?.booleanOrNull == true) {
                events += GeminiLiveServerEvent.TurnComplete
            }
        }

        return events
    }
}
