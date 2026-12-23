package com.gozdostum.app.feature.smartcamera

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gozdostum.core.accessibility.HapticLanguageEngine
import com.gozdostum.core.accessibility.HapticPattern
import com.gozdostum.core.accessibility.SpeechPriority
import com.gozdostum.core.accessibility.TurkishSpeechEngine
import com.gozdostum.core.ai.cloud.GeminiLiveSessionClient
import com.gozdostum.core.ai.cloud.GeminiMultimodalClient
import com.gozdostum.core.ai.cloud.LiveConnectionState
import com.gozdostum.core.ai.cloud.LiveGuidancePersona
import com.gozdostum.core.ai.cloud.LiveSessionUiState
import com.gozdostum.core.ai.offline.AmbientLightMonitor
import com.gozdostum.core.ai.offline.OfflineVisionEngine
import com.gozdostum.core.common.AppResult
import com.gozdostum.core.data.security.SecureSettingsStore
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import javax.inject.Inject

enum class CameraMode(val labelTr: String, val spokenIntroTr: String) {
    AUTO("Otomatik", "Otomatik kamera hazır. Barkod veya para anlık okunur; sahne veya yazı için Fotoğraf Çek ve Oku veya Önümde Ne Var butonuna basın."),
    DOCUMENT("Fotoğraf Çek & Oku", "Belge ve yazı okuma modu. Sayfaya doğrultup Fotoğraf Çek ve Oku butonuna basın; metin sabitlenir ve baştan sona okunur."),
    BARCODE("Barkod", "Barkod ve QR tarama modu. Kutuyu kameraya yaklaştırın."),
    TOUCH_PANEL("Panel Rehberi", "Dokunmatik panel ve kiosk rehberi. Parmağınızı panelde gezdirin."),
    CURRENCY("TL Para", "Türk Lirası banknot tanıma modu. Parayı kameraya düz tutun."),
    COLOR_LIGHT("Renk ve Işık", "Renk ve ortam ışığı algılama modu.")
}

data class SmartCameraUiState(
    val mode: CameraMode = CameraMode.AUTO,
    val resultTitle: String = "Akıllı Otomatik Kamera",
    val resultBody: String = "Hazır. Sahneyi betimlemek için 'Önümde Ne Var?', yazıyı sabit okumak için 'Fotoğraf Çek & Oku' butonuna basın.",
    val lightSummary: String = "",
    val torchEnabled: Boolean = false,
    val isFrozenReading: Boolean = false,
    val isAnalyzing: Boolean = false,
    val liveState: LiveSessionUiState = LiveSessionUiState()
)

@HiltViewModel
class SmartCameraViewModel @Inject constructor(
    val visionEngine: OfflineVisionEngine,
    private val liveClient: GeminiLiveSessionClient,
    private val multimodalClient: GeminiMultimodalClient,
    private val lightMonitor: AmbientLightMonitor,
    private val speechEngine: TurkishSpeechEngine,
    private val haptics: HapticLanguageEngine,
    private val settingsStore: SecureSettingsStore
) : ViewModel() {

    private val _uiState = MutableStateFlow(SmartCameraUiState())
    val uiState: StateFlow<SmartCameraUiState> = _uiState.asStateFlow()

    private val isProcessingFrame = AtomicBoolean(false)
    private val latestFrameJpeg = AtomicReference<ByteArray?>(null)
    private var autoTorchNotified = false
    private var documentLockedOnce = false

    init {
        observeLiveSession()
        observeAmbientLight()
    }

    private fun observeLiveSession() {
        viewModelScope.launch {
            liveClient.state.collect { live ->
                val active = live.connectionState == LiveConnectionState.READY ||
                    live.connectionState == LiveConnectionState.MODEL_SPEAKING
                speechEngine.setLiveAudioSessionActive(active)
                _uiState.update { state ->
                    val transcriptText = live.lastAiTranscript.ifBlank { state.resultBody }
                    state.copy(
                        liveState = live,
                        resultTitle = when (live.connectionState) {
                            LiveConnectionState.CONNECTING -> "Canlı AI Bağlanıyor..."
                            LiveConnectionState.READY -> "Canlı AI Dinliyor (${live.activePersona.displayNameTr})"
                            LiveConnectionState.MODEL_SPEAKING -> "GözDostum Konuşuyor"
                            LiveConnectionState.ERROR -> "Cihaz İçi AI Hazır"
                            LiveConnectionState.DISCONNECTED -> state.resultTitle
                        },
                        resultBody = live.errorMessage ?: transcriptText
                    )
                }
                val errMsg = live.errorMessage
                if (live.connectionState == LiveConnectionState.ERROR && !errMsg.isNullOrBlank()) {
                    haptics.play(HapticPattern.ERROR_FALLBACK)
                    speechEngine.speak(errMsg, SpeechPriority.USER_ACTION)
                }
            }
        }
    }

    private fun observeAmbientLight() {
        viewModelScope.launch {
            lightMonitor.observeLight().collect { reading ->
                val autoTorch = settingsStore.settings.value.autoTorchOnDark
                _uiState.update { it.copy(lightSummary = reading.descriptionTr) }
                if (autoTorch && reading.shouldEnableTorch && !_uiState.value.torchEnabled) {
                    _uiState.update { it.copy(torchEnabled = true) }
                }
            }
        }
    }

    fun onTorchActualState(isPhysicallyOn: Boolean) {
        if (isPhysicallyOn && !autoTorchNotified && settingsStore.settings.value.autoTorchOnDark) {
            autoTorchNotified = true
            speechEngine.speak("Ortam karanlık, flaş açıldı.", SpeechPriority.AMBIENT)
        }
    }

    fun selectMode(mode: CameraMode) {
        haptics.play(HapticPattern.TAB_SWITCH)
        documentLockedOnce = false
        _uiState.update {
            it.copy(
                mode = mode,
                isFrozenReading = false,
                resultTitle = mode.labelTr,
                resultBody = mode.spokenIntroTr
            )
        }
        speechEngine.speak(mode.spokenIntroTr, SpeechPriority.USER_ACTION)

        if (mode == CameraMode.TOUCH_PANEL &&
            _uiState.value.liveState.connectionState == LiveConnectionState.DISCONNECTED &&
            settingsStore.settings.value.hasCloudCredential
        ) {
            liveClient.connect(LiveGuidancePersona.TOUCH_PANEL_GUIDE)
        }
    }

    fun toggleTorch() {
        val next = !_uiState.value.torchEnabled
        autoTorchNotified = true
        _uiState.update { it.copy(torchEnabled = next) }
        haptics.play(HapticPattern.TAB_SWITCH)
        speechEngine.speak(if (next) "Flaş açıldı" else "Flaş kapatıldı", SpeechPriority.USER_ACTION)
    }

    /**
     * Captures the latest sharp frame, freezes OCR updates so text never jumps/changes,
     * and reads the entire recognized text clearly from start to finish.
     */
    fun captureAndReadFrozen() {
        if (_uiState.value.isFrozenReading) {
            documentLockedOnce = false
            _uiState.update {
                it.copy(
                    isFrozenReading = false,
                    resultTitle = "Canlı Taramaya Dönüldü",
                    resultBody = "Yeni bir belge veya yazı için tekrar Fotoğraf Çek ve Oku butonuna basın."
                )
            }
            speechEngine.speak("Canlı taramaya dönüldü.", SpeechPriority.USER_ACTION)
            return
        }

        val jpeg = latestFrameJpeg.get()
        if (jpeg == null) {
            speechEngine.speak("Kamera görüntüsü henüz hazır değil, bir saniye bekleyin.", SpeechPriority.USER_ACTION)
            return
        }

        viewModelScope.launch(Dispatchers.Default) {
            _uiState.update { it.copy(isAnalyzing = true, resultTitle = "Fotoğraf Çekildi, Okunuyor...") }
            val bmp = BitmapFactory.decodeByteArray(jpeg, 0, jpeg.size)
            if (bmp == null) {
                _uiState.update { it.copy(isAnalyzing = false, resultTitle = "Hata", resultBody = "Görüntü işlenemedi.") }
                return@launch
            }
            try {
                val ocr = visionEngine.recognizeText(bmp)
                val finalText = if (ocr.fullText.isNotBlank()) {
                    ocr.fullText
                } else {
                    // Fallback to on-device scene description if no text was in frame
                    visionEngine.describeSceneOffline(bmp)
                }
                haptics.play(HapticPattern.LOCKED_SUCCESS)
                _uiState.update {
                    it.copy(
                        isAnalyzing = false,
                        isFrozenReading = true,
                        resultTitle = "Sabit Okuma (Değişmez)",
                        resultBody = finalText
                    )
                }
                speechEngine.speak(finalText, SpeechPriority.USER_ACTION)
            } finally {
                bmp.recycle()
            }
        }
    }

    fun toggleLiveSession() {
        val current = _uiState.value.liveState.connectionState
        if (current == LiveConnectionState.DISCONNECTED || current == LiveConnectionState.ERROR) {
            if (!settingsStore.settings.value.hasCloudCredential) {
                // Directly use on-device AI without blocking the user on an API key
                askSmartQuestion()
                return
            }
            val persona = when (_uiState.value.mode) {
                CameraMode.TOUCH_PANEL -> LiveGuidancePersona.TOUCH_PANEL_GUIDE
                CameraMode.DOCUMENT -> LiveGuidancePersona.DOCUMENT_AND_MEDICINE
                else -> LiveGuidancePersona.GENERAL_SCENE
            }
            haptics.play(HapticPattern.LOCKED_SUCCESS)
            speechEngine.speak("${persona.displayNameTr} başlatılıyor.", SpeechPriority.USER_ACTION)
            liveClient.connect(persona)
        } else {
            liveClient.disconnect()
            haptics.play(HapticPattern.TAB_SWITCH)
            speechEngine.speak("Canlı sesli asistan kapatıldı.", SpeechPriority.USER_ACTION)
        }
    }

    /**
     * API-key-free Smart Scene Description:
     * Uses Cloud Gemini if configured; otherwise runs the phone's built-in On-Device AI
     * (ML Kit Image Labeling + Object Detection + OCR + Color) automatically with zero setup.
     */
    fun askSmartQuestion(questionTr: String = "Önümde tam olarak ne var? Önce varsa engelleri ve ana nesneleri kısa Türkçe cümlelerle anlat.") {
        val jpeg = latestFrameJpeg.get()
        if (jpeg == null) {
            speechEngine.speak("Henüz kamera görüntüsü alınamadı, lütfen bir saniye bekleyin.", SpeechPriority.USER_ACTION)
            return
        }

        val liveConn = _uiState.value.liveState.connectionState
        if (liveConn == LiveConnectionState.READY || liveConn == LiveConnectionState.MODEL_SPEAKING) {
            liveClient.sendUserText(questionTr)
            return
        }

        viewModelScope.launch(Dispatchers.Default) {
            _uiState.update { it.copy(isAnalyzing = true, resultTitle = "Yapay Zekâ İnceliyor...") }

            if (settingsStore.settings.value.hasCloudCredential) {
                val prompt = when (_uiState.value.mode) {
                    CameraMode.DOCUMENT -> "Bu belgedeki veya el yazısındaki metni düzgün Türkçe ile oku ve önemli noktaları (tutar, tarih, başlık) özetle."
                    CameraMode.TOUCH_PANEL -> "Bu dokunmatik panel veya cihaz ekranındaki tuşların düzenini ve varsa parmağın hangi tuşun üzerinde olduğunu netçe söyle."
                    CameraMode.CURRENCY -> "Bu fotoğraftaki Türk Lirası banknotunun değerini söyle. Emin değilsen net görünmediğini belirt."
                    else -> questionTr
                }
                val cloudRes = multimodalClient.analyzeMedia(jpeg, "image/jpeg", prompt)
                if (cloudRes is AppResult.Success) {
                    haptics.play(HapticPattern.LOCKED_SUCCESS)
                    _uiState.update {
                        it.copy(
                            isAnalyzing = false,
                            resultTitle = "GözDostum AI Betimleme",
                            resultBody = cloudRes.data
                        )
                    }
                    speechEngine.speak(cloudRes.data, SpeechPriority.USER_ACTION)
                    return@launch
                }
            }

            // Seamless API-key-free On-Device AI fallback
            val bmp = BitmapFactory.decodeByteArray(jpeg, 0, jpeg.size)
            if (bmp != null) {
                try {
                    val offlineDesc = visionEngine.describeSceneOffline(bmp)
                    haptics.play(HapticPattern.LOCKED_SUCCESS)
                    _uiState.update {
                        it.copy(
                            isAnalyzing = false,
                            resultTitle = "Cihaz İçi Yapay Zekâ Betimlemesi",
                            resultBody = offlineDesc
                        )
                    }
                    speechEngine.speak(offlineDesc, SpeechPriority.USER_ACTION)
                } finally {
                    bmp.recycle()
                }
            } else {
                _uiState.update { it.copy(isAnalyzing = false) }
            }
        }
    }

    fun onCameraFrame(bitmap: Bitmap) {
        if (!isProcessingFrame.compareAndSet(false, true)) {
            bitmap.recycle()
            return
        }
        viewModelScope.launch(Dispatchers.Default) {
            try {
                val jpeg = visionEngine.bitmapToJpegBytes(bitmap)
                latestFrameJpeg.set(jpeg)

                val liveConn = _uiState.value.liveState.connectionState
                if (liveConn == LiveConnectionState.READY || liveConn == LiveConnectionState.MODEL_SPEAKING) {
                    val interval = if (_uiState.value.mode == CameraMode.TOUCH_PANEL) 550L else 1000L
                    liveClient.sendVideoFrameIfDue(jpeg, minIntervalMs = interval)
                    return@launch
                }

                if (_uiState.value.isFrozenReading) {
                    return@launch
                }

                processOfflineFrame(bitmap, _uiState.value.mode)
            } finally {
                bitmap.recycle()
                isProcessingFrame.set(false)
            }
        }
    }

    private suspend fun processOfflineFrame(bitmap: Bitmap, mode: CameraMode) {
        when (mode) {
            CameraMode.COLOR_LIGHT -> {
                val color = visionEngine.analyzeColor(bitmap)
                val light = _uiState.value.lightSummary
                val text = "Merkez renk: ${color.turkishName}. $light".trim()
                _uiState.update { it.copy(resultTitle = "Renk ve Işık (Çevrimdışı)", resultBody = text) }
                speechEngine.speak(text, SpeechPriority.AMBIENT)
            }

            CameraMode.BARCODE -> {
                val barcodes = visionEngine.scanBarcodes(bitmap)
                val first = barcodes.firstOrNull() ?: return
                haptics.play(HapticPattern.LOCKED_SUCCESS)
                val msg = if (first.isTurkishMedicineQr) {
                    "İlaç karekodu algılandı: ${first.displayValue}. Detaylar için Ev ve İlaç sekmesine geçebilirsiniz."
                } else {
                    "${first.formatName}: ${first.displayValue}"
                }
                _uiState.update { it.copy(resultTitle = "Barkod Okundu", resultBody = msg) }
                speechEngine.speak(msg, SpeechPriority.AMBIENT)
            }

            CameraMode.CURRENCY -> {
                val ocr = visionEngine.recognizeText(bitmap, includeColorForBanknote = true)
                val match = ocr.detectedBanknote
                if (match != null) {
                    haptics.play(HapticPattern.LOCKED_SUCCESS)
                    val msg = "${match.valueTl} Türk Lirası (${match.reason})"
                    _uiState.update { it.copy(resultTitle = "TL Banknot Algılandı", resultBody = msg) }
                    speechEngine.speak(msg, SpeechPriority.AMBIENT)
                }
            }

            CameraMode.DOCUMENT -> {
                // Only guide alignment; never keep changing/re-reading text once locked!
                if (documentLockedOnce) return
                val ocr = visionEngine.recognizeText(bitmap)
                if (!ocr.alignment.isAligned) {
                    _uiState.update {
                        it.copy(
                            resultTitle = "Belge Hizalama",
                            resultBody = "${ocr.alignment.guidanceTr} (Veya doğrudan 'Fotoğraf Çek & Oku' butonuna basın)"
                        )
                    }
                    speechEngine.speak(ocr.alignment.guidanceTr, SpeechPriority.AMBIENT)
                } else if (ocr.fullText.length >= 8) {
                    documentLockedOnce = true
                    haptics.play(HapticPattern.LOCKED_SUCCESS)
                    _uiState.update {
                        it.copy(
                            isFrozenReading = true,
                            resultTitle = "Belge Kilitlendi (Sabit)",
                            resultBody = ocr.fullText
                        )
                    }
                    speechEngine.speak(ocr.fullText, SpeechPriority.USER_ACTION)
                }
            }

            CameraMode.AUTO -> {
                // Auto mode no longer spams changing OCR text; it only auto-reads barcodes/banknotes.
                // Scene & text reading is triggered cleanly by "Önümde Ne Var?" or "Fotoğraf Çek & Oku".
                val barcodes = visionEngine.scanBarcodes(bitmap)
                if (barcodes.isNotEmpty()) {
                    val code = barcodes.first()
                    haptics.play(HapticPattern.LOCKED_SUCCESS)
                    val msg = "${code.formatName}: ${code.displayValue}"
                    _uiState.update { it.copy(resultTitle = "Otomatik: Barkod", resultBody = msg) }
                    speechEngine.speak(msg, SpeechPriority.AMBIENT)
                    return
                }
                val ocr = visionEngine.recognizeText(bitmap, includeColorForBanknote = true)
                val detectedBanknote = ocr.detectedBanknote
                if (detectedBanknote != null) {
                    haptics.play(HapticPattern.LOCKED_SUCCESS)
                    val msg = "${detectedBanknote.valueTl} Türk Lirası algılandı."
                    _uiState.update { it.copy(resultTitle = "Otomatik: Banknot", resultBody = msg) }
                    speechEngine.speak(msg, SpeechPriority.AMBIENT)
                }
            }

            CameraMode.TOUCH_PANEL -> {
                val ocr = visionEngine.recognizeText(bitmap)
                if (ocr.fullText.isNotBlank()) {
                    val msg = "Paneldeki yazılar: ${ocr.fullText.take(180)}"
                    _uiState.update { it.copy(resultTitle = "Panel Rehberi", resultBody = msg) }
                    speechEngine.speak(msg, SpeechPriority.AMBIENT)
                }
            }
        }
    }

    fun repeatLastSpeech() = speechEngine.repeatLast()

    override fun onCleared() {
        liveClient.disconnect()
        super.onCleared()
    }
}
