package com.gozdostum.core.ai.cloud

import android.util.Base64
import com.gozdostum.core.common.AppException
import com.gozdostum.core.common.AppResult
import com.gozdostum.core.data.security.SecureSettingsStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Layer 2 Multimodal Cloud Client using `gemini-4-hydrogen` for:
 * - Single-shot scene Q&A ("Yemek yanıyor mu?", "Bu gömlek temiz mi?")
 * - Handwriting / Invoice / PDF summarization (including Share-to-App from WhatsApp)
 * - Medicine packaging & expiry safety check
 * - Grocery freshness estimation
 */
@Singleton
class GeminiMultimodalClient @Inject constructor(
    private val okHttpClient: OkHttpClient,
    private val settingsStore: SecureSettingsStore
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()

    suspend fun analyzeMedia(
        mediaBytes: ByteArray,
        mimeType: String,
        promptTr: String
    ): AppResult<String> = withContext(Dispatchers.IO) {
        val apiKey = settingsStore.getApiKey()
        if (apiKey.isNullOrBlank()) {
            return@withContext AppResult.Error(
                AppException.Auth("Bulut analizi için Ayarlar ekranından Gemini API anahtarınızı ekleyin.")
            )
        }

        val model = settingsStore.settings.value.multimodalModelName.ifBlank { "gemini-4-hydrogen" }
        val url = "https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent?key=$apiKey"

        val base64 = Base64.encodeToString(mediaBytes, Base64.NO_WRAP)
        val bodyJson = buildJsonObject {
            putJsonObject("systemInstruction") {
                putJsonArray("parts") {
                    add(
                        buildJsonObject {
                            put(
                                "text",
                                "Sen görme engelli bireyler için GözDostum asistanısın. Yanıtların her zaman açık, kısa, doğal Türkçe ve sesli okumaya uygun olsun. Markdown yıldız veya emoji kullanma."
                            )
                        }
                    )
                }
            }
            putJsonArray("contents") {
                add(
                    buildJsonObject {
                        put("role", "user")
                        putJsonArray("parts") {
                            add(
                                buildJsonObject {
                                    putJsonObject("inlineData") {
                                        put("mimeType", mimeType)
                                        put("data", base64)
                                    }
                                }
                            )
                            add(buildJsonObject { put("text", promptTr) })
                        }
                    }
                )
            }
        }.toString()

        val request = Request.Builder()
            .url(url)
            .post(bodyJson.toRequestBody(jsonMediaType))
            .build()

        try {
            okHttpClient.newCall(request).execute().use { response ->
                val rawBody = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    return@withContext AppResult.Error(
                        AppException.Network("Bulut AI yanıt vermedi (HTTP ${response.code}). Çevrimdışı analiz kullanılıyor.")
                    )
                }
                val parsedText = extractResponseText(rawBody)
                if (parsedText.isBlank()) {
                    AppResult.Error(AppException.Unknown("Modelden anlamlı metin alınamadı."))
                } else {
                    AppResult.Success(parsedText)
                }
            }
        } catch (e: Exception) {
            AppResult.Error(AppException.Network("İnternet bağlantısı kurulamadı.", e))
        }
    }

    internal fun extractResponseText(rawBody: String): String {
        val root = runCatching { json.parseToJsonElement(rawBody).jsonObject }.getOrNull() ?: return ""
        val candidates = root["candidates"]?.jsonArray ?: return ""
        val first = candidates.firstOrNull()?.jsonObject ?: return ""
        val parts = first["content"]?.jsonObject?.get("parts")?.jsonArray ?: return ""
        return parts.mapNotNull { it.jsonObject["text"]?.jsonPrimitive?.contentOrNull }
            .joinToString("\n")
            .trim()
    }
}
