package com.gozdostum.app

import android.content.Context
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gozdostum.core.accessibility.HapticLanguageEngine
import com.gozdostum.core.accessibility.HapticPattern
import com.gozdostum.core.accessibility.SpeechPriority
import com.gozdostum.core.accessibility.TurkishSpeechEngine
import com.gozdostum.core.ai.cloud.GeminiMultimodalClient
import com.gozdostum.core.ai.offline.OfflineVisionEngine
import com.gozdostum.core.common.AppResult
import com.gozdostum.core.data.security.SecureSettingsStore
import com.gozdostum.core.data.security.UserSettings
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

data class SharedMediaReport(
    val title: String,
    val content: String,
    val isLoading: Boolean = false
)

@HiltViewModel
class MainShellViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val settingsStore: SecureSettingsStore,
    private val speechEngine: TurkishSpeechEngine,
    private val haptics: HapticLanguageEngine,
    private val visionEngine: OfflineVisionEngine,
    private val multimodalClient: GeminiMultimodalClient
) : ViewModel() {

    val settings: StateFlow<UserSettings> = settingsStore.settings

    private val _selectedTab = MutableStateFlow(0)
    val selectedTab: StateFlow<Int> = _selectedTab.asStateFlow()

    private val _showSettings = MutableStateFlow(false)
    val showSettings: StateFlow<Boolean> = _showSettings.asStateFlow()

    private val _sharedMediaReport = MutableStateFlow<SharedMediaReport?>(null)
    val sharedMediaReport: StateFlow<SharedMediaReport?> = _sharedMediaReport.asStateFlow()

    init {
        viewModelScope.launch {
            settingsStore.settings.collect { s ->
                speechEngine.speechRate = s.speechRate
                haptics.enabled = s.hapticsEnabled
                haptics.intensityScale = s.hapticIntensity
            }
        }
    }

    fun selectTab(index: Int, announce: Boolean = true) {
        val clamped = index.coerceIn(0, 3)
        if (_selectedTab.value == clamped && !announce) return
        _selectedTab.value = clamped
        haptics.play(HapticPattern.TAB_SWITCH)
        if (announce) {
            val label = when (clamped) {
                0 -> "Akıllı Otomatik Kamera sekmesi"
                1 -> "Yol, Sokak ve Eşya Bulucu sekmesi"
                2 -> "Ev, Mutfak ve İlaç Güvenliği sekmesi"
                else -> "Destek ve Acil Durum sekmesi"
            }
            speechEngine.speak(label, SpeechPriority.USER_ACTION)
        }
    }

    fun openSettings(open: Boolean) {
        _showSettings.value = open
        haptics.play(HapticPattern.TAB_SWITCH)
        speechEngine.speak(
            if (open) "Ayarlar açıldı." else "Ayarlar kapatıldı.",
            SpeechPriority.USER_ACTION
        )
    }

    fun saveApiKey(key: String) {
        settingsStore.saveApiKey(key)
        haptics.play(HapticPattern.LOCKED_SUCCESS)
        speechEngine.speak(
            if (key.isBlank()) "API anahtarı temizlendi." else "Gemini API anahtarı şifreli olarak kaydedildi.",
            SpeechPriority.USER_ACTION
        )
    }

    fun saveBrokerUrl(url: String) {
        settingsStore.saveBrokerUrl(url)
        haptics.play(HapticPattern.LOCKED_SUCCESS)
        speechEngine.speak("Token Broker adresi kaydedildi.", SpeechPriority.USER_ACTION)
    }

    fun updateSpeechRate(rate: Float) {
        settingsStore.updateSpeechRate(rate)
        speechEngine.speechRate = rate
        speechEngine.speak("Konuşma hızı güncellendi.", SpeechPriority.USER_ACTION)
    }

    fun updateHaptics(enabled: Boolean) {
        settingsStore.updateHaptics(enabled)
        haptics.enabled = enabled
        if (enabled) haptics.play(HapticPattern.LOCKED_SUCCESS)
    }

    fun updateAutoTorch(enabled: Boolean) = settingsStore.updateAutoTorch(enabled)
    fun updateVolumeSos(enabled: Boolean) = settingsStore.updateVolumeSos(enabled)

    fun announce(message: String, priority: SpeechPriority = SpeechPriority.USER_ACTION) {
        speechEngine.speak(message, priority)
    }

    fun dismissSharedReport() {
        _sharedMediaReport.value = null
    }

    /**
     * Handles Share-to-App intents from WhatsApp, Gallery, or Files (images or PDF).
     */
    fun handleSharedMedia(uri: Uri, mimeType: String) {
        viewModelScope.launch(Dispatchers.IO) {
            _sharedMediaReport.value = SharedMediaReport(
                title = "Paylaşılan Dosya Analiz Ediliyor...",
                content = "Görsel veya belge inceleniyor, lütfen bekleyin.",
                isLoading = true
            )
            speechEngine.speak("Paylaşılan dosya inceleniyor.", SpeechPriority.USER_ACTION)

            val bytes = runCatching {
                context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            }.getOrNull()

            if (bytes == null || bytes.isEmpty()) {
                val err = "Paylaşılan dosya okunamadı."
                _sharedMediaReport.value = SharedMediaReport("Okuma Hatası", err, false)
                speechEngine.speak(err, SpeechPriority.USER_ACTION)
                return@launch
            }

            // Try Gemini 4 Hydrogen first for rich Turkish description/PDF summarization
            val prompt = if (mimeType == "application/pdf") {
                "Bu PDF belgesini görme engelli bir kullanıcı için açık ve kısa Türkçe ile özetle; önemli tarih, tutar veya uyarıları başta söyle."
            } else {
                "Bu paylaşılan görseli görme engelli bir kullanıcı için doğal ve net Türkçe ile betimle. İçinde yazı varsa oku."
            }

            when (val cloudRes = multimodalClient.analyzeMedia(bytes, mimeType, prompt)) {
                is AppResult.Success -> {
                    haptics.play(HapticPattern.LOCKED_SUCCESS)
                    _sharedMediaReport.value = SharedMediaReport("Paylaşılan İçerik Betimlemesi", cloudRes.data, false)
                    speechEngine.speak(cloudRes.data, SpeechPriority.USER_ACTION)
                }

                is AppResult.Error -> {
                    // Graceful offline fallback using ML Kit OCR on images
                    val offlineText = if (mimeType.startsWith("image/")) {
                        val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                        if (bmp != null) {
                            val ocr = visionEngine.recognizeText(bmp)
                            bmp.recycle()
                            ocr.fullText.ifBlank { "Görselde okunabilir metin bulunamadı. Detaylı sahne betimlemesi için Ayarlar'dan Bulut AI anahtarı ekleyin." }
                        } else {
                            cloudRes.exception.message
                        }
                    } else {
                        "PDF özetleme için Bulut AI bağlantısı gerekiyor. ${cloudRes.exception.message}"
                    }
                    haptics.play(HapticPattern.ERROR_FALLBACK)
                    _sharedMediaReport.value = SharedMediaReport("Çevrimdışı Analiz", offlineText, false)
                    speechEngine.speak(offlineText, SpeechPriority.USER_ACTION)
                }
            }
        }
    }
}
