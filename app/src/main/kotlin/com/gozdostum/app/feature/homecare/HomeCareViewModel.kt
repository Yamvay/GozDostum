package com.gozdostum.app.feature.homecare

import android.content.Context
import android.graphics.Bitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.gozdostum.core.accessibility.HapticLanguageEngine
import com.gozdostum.core.accessibility.HapticPattern
import com.gozdostum.core.accessibility.SpeechPriority
import com.gozdostum.core.accessibility.TurkishSpeechEngine
import com.gozdostum.core.ai.cloud.GeminiMultimodalClient
import com.gozdostum.core.ai.offline.OfflineVisionEngine
import com.gozdostum.core.common.AppResult
import com.gozdostum.core.data.local.dao.MedicationDao
import com.gozdostum.core.data.local.dao.VoiceLabelDao
import com.gozdostum.core.data.local.entity.MedicationReminderEntity
import com.gozdostum.core.data.local.entity.VoiceLabelEntity
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import javax.inject.Inject

enum class HomeCareMode(val labelTr: String, val introTr: String) {
    MEDICINE("İlaç ve SKT", "İlaç kutusu veya karekodu kameraya tutun. Son kullanma tarihi ve kullanım bilgisini okuyacağım."),
    MARKET("Market ve Tazelik", "Ürün fiyatını, son kullanma tarihini veya meyve sebze tazeliğini analiz edin."),
    LABELS("NFC ve QR Etiket", "Kavanoz, baharat veya kıyafet etiketlerini kaydedin; telefon yaklaşınca sesli okuyayım."),
    REMINDERS("İlaç Hatırlatıcı", "Günlük sesli ilaç hatırlatıcılarınızı yönetin.")
}

data class HomeCareUiState(
    val mode: HomeCareMode = HomeCareMode.MEDICINE,
    val title: String = "İlaç Güvenliği ve SKT",
    val message: String = "İlaç kutusunu kameraya doğrultun. Net okunmayan SKT için mutlaka uyarı verilir.",
    val lastDetectedBarcode: String = "",
    val lastDetectedExpiry: String = "",
    val isUrgent: Boolean = false,
    val isAnalyzingCloud: Boolean = false
)

@HiltViewModel
class HomeCareViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    val visionEngine: OfflineVisionEngine,
    private val multimodalClient: GeminiMultimodalClient,
    private val medicationDao: MedicationDao,
    private val voiceLabelDao: VoiceLabelDao,
    private val speechEngine: TurkishSpeechEngine,
    private val haptics: HapticLanguageEngine
) : ViewModel() {

    private val _uiState = MutableStateFlow(HomeCareUiState())
    val uiState: StateFlow<HomeCareUiState> = _uiState.asStateFlow()

    val reminders: StateFlow<List<MedicationReminderEntity>> = medicationDao.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val labels: StateFlow<List<VoiceLabelEntity>> = voiceLabelDao.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val processing = AtomicBoolean(false)
    private val latestFrameJpeg = AtomicReference<ByteArray?>(null)

    fun selectMode(mode: HomeCareMode) {
        haptics.play(HapticPattern.TAB_SWITCH)
        _uiState.update {
            it.copy(
                mode = mode,
                title = mode.labelTr,
                message = mode.introTr,
                isUrgent = false
            )
        }
        speechEngine.speak(mode.introTr, SpeechPriority.USER_ACTION)
    }

    fun onCameraFrame(bitmap: Bitmap) {
        if (_uiState.value.mode == HomeCareMode.REMINDERS) {
            bitmap.recycle()
            return
        }
        if (!processing.compareAndSet(false, true)) {
            bitmap.recycle()
            return
        }
        viewModelScope.launch(Dispatchers.Default) {
            try {
                latestFrameJpeg.set(visionEngine.bitmapToJpegBytes(bitmap))
                when (_uiState.value.mode) {
                    HomeCareMode.MEDICINE -> scanMedicineOffline(bitmap)
                    HomeCareMode.MARKET -> scanMarketOffline(bitmap)
                    HomeCareMode.LABELS -> scanQrLabelOffline(bitmap)
                    HomeCareMode.REMINDERS -> Unit
                }
            } finally {
                bitmap.recycle()
                processing.set(false)
            }
        }
    }

    private suspend fun scanMedicineOffline(bitmap: Bitmap) {
        val barcodes = visionEngine.scanBarcodes(bitmap)
        val ocr = visionEngine.recognizeText(bitmap)
        val medBarcode = barcodes.firstOrNull()
        val expiry = ocr.detectedExpiry

        if (medBarcode != null || expiry != null || ocr.fullText.length >= 8) {
            val parts = mutableListOf<String>()
            if (medBarcode != null) {
                parts += if (medBarcode.isTurkishMedicineQr) {
                    "İTS ilaç karekodu algılandı"
                } else {
                    "Barkod: ${medBarcode.displayValue}"
                }
            }
            if (expiry != null) {
                parts += "Son kullanma tarihi: $expiry"
            } else if (ocr.fullText.isNotBlank()) {
                parts += "Son kullanma tarihi henüz net okunamadı, kutuyu hafifçe çevirin"
            }
            if (ocr.fullText.isNotBlank()) {
                parts += "Kutu yazısı: ${ocr.fullText.take(150)}"
            }
            val msg = parts.joinToString(". ")
            haptics.play(HapticPattern.LOCKED_SUCCESS)
            _uiState.update {
                it.copy(
                    title = "İlaç Taraması",
                    message = msg,
                    lastDetectedBarcode = medBarcode?.displayValue ?: it.lastDetectedBarcode,
                    lastDetectedExpiry = expiry ?: it.lastDetectedExpiry,
                    isUrgent = expiry == null
                )
            }
            speechEngine.speak(msg, SpeechPriority.AMBIENT)
        }
    }

    private suspend fun scanMarketOffline(bitmap: Bitmap) {
        val ocr = visionEngine.recognizeText(bitmap)
        val parts = mutableListOf<String>()
        if (ocr.detectedPrices.isNotEmpty()) {
            parts += "Fiyat: ${ocr.detectedPrices.joinToString(", ")}"
        }
        if (ocr.detectedExpiry != null) {
            parts += "SKT: ${ocr.detectedExpiry}"
        }
        if (parts.isEmpty() && ocr.fullText.length >= 6) {
            parts += "Etiket: ${ocr.fullText.take(160)}"
        }
        if (parts.isNotEmpty()) {
            val msg = parts.joinToString(". ")
            haptics.play(HapticPattern.LOCKED_SUCCESS)
            _uiState.update { it.copy(title = "Market Etiketi", message = msg, isUrgent = false) }
            speechEngine.speak(msg, SpeechPriority.AMBIENT)
        }
    }

    private suspend fun scanQrLabelOffline(bitmap: Bitmap) {
        val code = visionEngine.scanBarcodes(bitmap).firstOrNull()?.rawValue ?: return
        handleTagDetected(code, "QR")
    }

    fun handleTagDetected(tagCode: String, tagType: String) {
        viewModelScope.launch {
            val existing = voiceLabelDao.findByCode(tagCode)
            if (existing != null) {
                haptics.play(HapticPattern.LOCKED_SUCCESS)
                val msg = "${existing.title}: ${existing.spokenNote}"
                _uiState.update {
                    it.copy(
                        mode = HomeCareMode.LABELS,
                        title = "$tagType Etiketi Okundu",
                        message = msg,
                        lastDetectedBarcode = tagCode,
                        isUrgent = false
                    )
                }
                speechEngine.speak(msg, SpeechPriority.USER_ACTION)
            } else {
                haptics.play(HapticPattern.TAB_SWITCH)
                val msg = "Yeni $tagType etiketi algılandı ($tagCode). Aşağıdan bu etikete sesli not kaydedebilirsiniz."
                _uiState.update {
                    it.copy(
                        mode = HomeCareMode.LABELS,
                        title = "Yeni $tagType Etiketi",
                        message = msg,
                        lastDetectedBarcode = tagCode
                    )
                }
                speechEngine.speak(msg, SpeechPriority.USER_ACTION)
            }
        }
    }

    fun analyzeWithCloudAi() {
        val jpeg = latestFrameJpeg.get()
        if (jpeg == null) {
            speechEngine.speak("Kamera görüntüsü hazır değil.", SpeechPriority.USER_ACTION)
            return
        }
        val prompt = when (_uiState.value.mode) {
            HomeCareMode.MEDICINE ->
                "Bu ilaç kutusunun adını, etken maddesini, ne işe yaradığını ve varsa son kullanma tarihini (SKT) kısa Türkçe ile oku. SKT net görünmüyorsa kesinlikle tahmin etme ve net okunamadığını söyle."
            HomeCareMode.MARKET ->
                "Bu market ürününün adını, fiyatını, SKT bilgisini veya meyve/sebze ise tazelik durumunu (çürük, ezik, olgunluk) kısa Türkçe ile söyle."
            else ->
                "Bu ev veya mutfak eşyasını görme engelli bir kullanıcı için kısa ve net Türkçe ile tanımla."
        }
        viewModelScope.launch(Dispatchers.Default) {
            _uiState.update { it.copy(isAnalyzingCloud = true, title = "Detaylı Analiz Yapılıyor...") }
            when (val res = multimodalClient.analyzeMedia(jpeg, "image/jpeg", prompt)) {
                is AppResult.Success -> {
                    haptics.play(HapticPattern.LOCKED_SUCCESS)
                    _uiState.update { it.copy(isAnalyzingCloud = false, title = "Detaylı Sonuç", message = res.data) }
                    speechEngine.speak(res.data, SpeechPriority.USER_ACTION)
                }
                is AppResult.Error -> {
                    // Seamless API-key-free On-Device AI fallback
                    val bmp = android.graphics.BitmapFactory.decodeByteArray(jpeg, 0, jpeg.size)
                    val offlineSummary = if (bmp != null) {
                        try {
                            visionEngine.describeSceneOffline(bmp)
                        } finally {
                            bmp.recycle()
                        }
                    } else {
                        res.exception.message
                    }
                    haptics.play(HapticPattern.LOCKED_SUCCESS)
                    _uiState.update { it.copy(isAnalyzingCloud = false, title = "Cihaz İçi AI Analizi", message = offlineSummary) }
                    speechEngine.speak(offlineSummary, SpeechPriority.USER_ACTION)
                }
            }
        }
    }

    fun addMedicationReminder(name: String, dosage: String, hour: Int, minute: Int) {
        val cleanName = name.trim()
        if (cleanName.isEmpty()) return
        viewModelScope.launch {
            val id = medicationDao.upsert(
                MedicationReminderEntity(
                    name = cleanName,
                    dosageInstruction = dosage.trim().ifBlank { "1 doz" },
                    expiryDate = _uiState.value.lastDetectedExpiry,
                    barcode = _uiState.value.lastDetectedBarcode,
                    hour = hour.coerceIn(0, 23),
                    minute = minute.coerceIn(0, 59)
                )
            )
            MedicationReminderWorker.scheduleDaily(context, id, cleanName, dosage, hour, minute)
            haptics.play(HapticPattern.LOCKED_SUCCESS)
            speechEngine.speak(
                "$cleanName için her gün saat %02d:%02d hatırlatıcısı kuruldu.".format(hour, minute),
                SpeechPriority.USER_ACTION
            )
        }
    }

    fun toggleMedication(entity: MedicationReminderEntity) {
        viewModelScope.launch {
            val next = !entity.enabled
            medicationDao.setEnabled(entity.id, next)
            if (next) {
                MedicationReminderWorker.scheduleDaily(
                    context, entity.id, entity.name, entity.dosageInstruction, entity.hour, entity.minute
                )
            } else {
                MedicationReminderWorker.cancel(context, entity.id)
            }
            speechEngine.speak(
                "${entity.name} hatırlatıcısı ${if (next) "açıldı" else "kapatıldı"}.",
                SpeechPriority.USER_ACTION
            )
        }
    }

    fun deleteMedication(entity: MedicationReminderEntity) {
        viewModelScope.launch {
            medicationDao.delete(entity)
            MedicationReminderWorker.cancel(context, entity.id)
            speechEngine.speak("${entity.name} silindi.", SpeechPriority.USER_ACTION)
        }
    }

    fun saveVoiceLabel(tagCode: String, title: String, note: String, tagType: String = "NFC/QR") {
        val cleanCode = tagCode.trim().ifBlank { "ETIKET-${System.currentTimeMillis() % 10000}" }
        val cleanTitle = title.trim()
        if (cleanTitle.isEmpty()) return
        viewModelScope.launch {
            voiceLabelDao.upsert(
                VoiceLabelEntity(
                    tagCode = cleanCode,
                    tagType = tagType,
                    title = cleanTitle,
                    spokenNote = note.trim().ifBlank { cleanTitle }
                )
            )
            haptics.play(HapticPattern.LOCKED_SUCCESS)
            speechEngine.speak("$cleanTitle etiketi kaydedildi.", SpeechPriority.USER_ACTION)
        }
    }

    fun readLabelAloud(label: VoiceLabelEntity) {
        haptics.play(HapticPattern.LOCKED_SUCCESS)
        speechEngine.speak("${label.title}. ${label.spokenNote}", SpeechPriority.USER_ACTION)
    }

    fun deleteVoiceLabel(label: VoiceLabelEntity) {
        viewModelScope.launch {
            voiceLabelDao.delete(label)
            speechEngine.speak("${label.title} etiketi silindi.", SpeechPriority.USER_ACTION)
        }
    }

    fun repeatLastSpeech() = speechEngine.repeatLast()
}
