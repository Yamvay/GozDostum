package com.gozdostum.app.feature.sos

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import java.io.File
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.android.gms.location.LocationServices
import com.gozdostum.core.accessibility.HapticLanguageEngine
import com.gozdostum.core.accessibility.HapticPattern
import com.gozdostum.core.accessibility.SpeechPriority
import com.gozdostum.core.accessibility.TurkishSpeechEngine
import com.gozdostum.core.data.local.dao.EmergencyContactDao
import com.gozdostum.core.data.local.entity.EmergencyContactEntity
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import javax.inject.Inject

data class SosUiState(
    val isCountdownActive: Boolean = false,
    val countdownSeconds: Int = 0,
    val statusTitle: String = "Destek ve Acil Durum (SOS)",
    val statusMessage: String = "Güvenilen yakına tek dokunuşla bağlanabilir veya acil durum sinyali gönderebilirsiniz. Gizli SOS: Ses kısma tuşuna 3 kez hızlı basın."
)

@HiltViewModel
class SosViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val contactDao: EmergencyContactDao,
    private val speechEngine: TurkishSpeechEngine,
    private val haptics: HapticLanguageEngine
) : ViewModel() {

    private val _uiState = MutableStateFlow(SosUiState())
    val uiState: StateFlow<SosUiState> = _uiState.asStateFlow()

    val contacts: StateFlow<List<EmergencyContactEntity>> = contactDao.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private var countdownJob: Job? = null

    fun addContact(name: String, phone: String, relation: String) {
        val cleanName = name.trim()
        val cleanPhone = phone.trim()
        if (cleanName.isEmpty() || cleanPhone.isEmpty()) return
        viewModelScope.launch {
            val isFirst = contactDao.getPrimary() == null
            contactDao.upsert(
                EmergencyContactEntity(
                    name = cleanName,
                    phoneNumber = cleanPhone,
                    relationship = relation.trim().ifBlank { "Güvenilen Yakın" },
                    isPrimary = isFirst
                )
            )
            haptics.play(HapticPattern.LOCKED_SUCCESS)
            speechEngine.speak("$cleanName acil durum kişisi olarak kaydedildi.", SpeechPriority.USER_ACTION)
        }
    }

    fun deleteContact(entity: EmergencyContactEntity) {
        viewModelScope.launch {
            contactDao.delete(entity)
            speechEngine.speak("${entity.name} listeden silindi.", SpeechPriority.USER_ACTION)
        }
    }

    fun callContact(phone: String, name: String) {
        haptics.play(HapticPattern.LOCKED_SUCCESS)
        speechEngine.speak("$name aranıyor.", SpeechPriority.USER_ACTION)
        val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$phone")).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }

    fun callPrimaryOrVolunteer() {
        viewModelScope.launch {
            val primary = contactDao.getPrimary()
            if (primary != null) {
                callContact(primary.phoneNumber, primary.name)
            } else {
                speechEngine.speak("Kayıtlı yakın bulunamadı, 112 acil arama ekranı açılıyor.", SpeechPriority.CRITICAL)
                callContact("112", "112 Acil")
            }
        }
    }

    fun startSosCountdown() {
        if (_uiState.value.isCountdownActive) return
        countdownJob?.cancel()
        countdownJob = viewModelScope.launch {
            for (sec in 3 downTo 1) {
                _uiState.update {
                    it.copy(
                        isCountdownActive = true,
                        countdownSeconds = sec,
                        statusTitle = "ACİL SOS ($sec saniye)",
                        statusMessage = "Acil durum mesajı $sec saniye içinde gönderilecek. İptal etmek için İptal butonuna dokunun."
                    )
                }
                haptics.play(HapticPattern.SOS_ALERT)
                speechEngine.speak("Acil durum $sec", SpeechPriority.CRITICAL)
                delay(1000L)
            }
            dispatchSosPackage()
        }
    }

    fun cancelSosCountdown() {
        countdownJob?.cancel()
        countdownJob = null
        haptics.cancel()
        _uiState.update {
            it.copy(
                isCountdownActive = false,
                countdownSeconds = 0,
                statusTitle = "SOS İptal Edildi",
                statusMessage = "Acil durum gönderimi iptal edildi."
            )
        }
        speechEngine.speak("Acil durum iptal edildi.", SpeechPriority.USER_ACTION)
    }

    @SuppressLint("MissingPermission")
    private suspend fun dispatchSosPackage() {
        val primary = contactDao.getPrimary()
        val fused = LocationServices.getFusedLocationProviderClient(context)
        val loc = runCatching { fused.lastLocation.await() }.getOrNull()
        val mapsLink = if (loc != null) {
            "https://maps.google.com/?q=${loc.latitude},${loc.longitude}"
        } else {
            "Konum alınamadı (GPS kapalı olabilir)"
        }

        val audioFile = captureShortAmbientAudio()
        val audioNote = if (audioFile != null) " (5 sn ortam sesi cihazda kaydedildi)" else ""
        val smsText = "GÖZDOSTUM ACİL SOS! Yardıma ihtiyacım var. Güncel konumum: $mapsLink$audioNote"

        _uiState.update {
            it.copy(
                isCountdownActive = false,
                countdownSeconds = 0,
                statusTitle = "SOS HAZIRLANDI VE GÖNDERİLİYOR",
                statusMessage = smsText
            )
        }
        haptics.play(HapticPattern.SOS_ALERT)
        speechEngine.speak("Acil durum konumu hazırlandı, mesaj ekranı açılıyor.", SpeechPriority.CRITICAL)

        val smsUri = Uri.parse("smsto:${primary?.phoneNumber ?: "112"}")
        val smsIntent = Intent(Intent.ACTION_SENDTO, smsUri).apply {
            putExtra("sms_body", smsText)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(smsIntent) }
    }

    fun repeatLastSpeech() = speechEngine.repeatLast()

    @Suppress("DEPRECATION")
    private suspend fun captureShortAmbientAudio(): File? {
        val outFile = File(context.cacheDir, "sos_ambient_latest.m4a")
        val recorder = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(context)
            } else {
                MediaRecorder()
            }
        }.getOrNull() ?: return null

        return try {
            recorder.setAudioSource(MediaRecorder.AudioSource.MIC)
            recorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            recorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            recorder.setOutputFile(outFile.absolutePath)
            recorder.prepare()
            recorder.start()
            delay(5000L)
            recorder.stop()
            outFile
        } catch (_: Throwable) {
            null
        } finally {
            runCatching { recorder.release() }
        }
    }
}
