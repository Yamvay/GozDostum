package com.gozdostum.app.feature.mobility

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.android.gms.location.LocationServices
import com.gozdostum.core.accessibility.HapticLanguageEngine
import com.gozdostum.core.accessibility.HapticPattern
import com.gozdostum.core.accessibility.SpatialToneGenerator
import com.gozdostum.core.accessibility.SpeechPriority
import com.gozdostum.core.accessibility.TurkishSpeechEngine
import com.gozdostum.core.ai.offline.ObstacleAlert
import com.gozdostum.core.ai.offline.ObstacleSeverity
import com.gozdostum.core.ai.offline.OfflineVisionEngine
import com.gozdostum.core.common.CampusRoutePlan
import com.gozdostum.core.common.MaunCampusNavigator
import com.gozdostum.core.data.local.dao.AccessibilityPinDao
import com.gozdostum.core.data.local.entity.AccessibilityPinEntity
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
import kotlinx.coroutines.tasks.await
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject

enum class MobilityMode(val labelTr: String, val introTr: String) {
    OBSTACLE_RADAR("Engel Radarı", "Yakın engel radarı aktif. Telefonu göğüs hizasında öne doğru tutun."),
    CAMPUS_ROUTE("MAUN Kampüs", "Muş Alparslan Üniversitesi kampüs içi erişilebilir rota ve engel rehberi."),
    BUS_SIGN("Otobüs ve Tabela", "Duraktaki otobüs hat numarası ve tabela okuyucu hazır."),
    FIND_OBJECT("Eşya Bulucu", "Kayıp eşya bulucu. Aramak istediğiniz eşyayı seçin, yaklaşınca bip sesi hızlanır."),
    ACCESS_MAP("Erişilebilirlik Haritası", "Kitle kaynaklı erişilebilirlik noktaları.")
}

data class MobilityUiState(
    val mode: MobilityMode = MobilityMode.OBSTACLE_RADAR,
    val statusTitle: String = "Yakın Engel Radarı",
    val statusMessage: String = "Önünüzdeki engelleri, duvar ve basamakları anlık olarak algılar.",
    val isUrgentAlert: Boolean = false,
    val detectedObstacles: List<ObstacleAlert> = emptyList(),
    val targetObjectName: String = "Anahtar",
    val warmthPercent: Int = 0,
    val originZoneId: String = "uygulamali_bilimler",
    val destinationZoneId: String = "kutuphane",
    val campusRoute: CampusRoutePlan = MaunCampusNavigator.buildRoute("uygulamali_bilimler", "kutuphane"),
    val campusRadarEnabled: Boolean = true,
    val liveCompassGuidance: String = ""
)

@HiltViewModel
class MobilityViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    val visionEngine: OfflineVisionEngine,
    private val pinDao: AccessibilityPinDao,
    private val speechEngine: TurkishSpeechEngine,
    private val haptics: HapticLanguageEngine,
    private val toneGenerator: SpatialToneGenerator
) : ViewModel() {

    private val _uiState = MutableStateFlow(MobilityUiState())
    val uiState: StateFlow<MobilityUiState> = _uiState.asStateFlow()

    val savedPins: StateFlow<List<AccessibilityPinEntity>> = pinDao.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val processing = AtomicBoolean(false)
    @Volatile
    private var currentAzimuthDeg: Float = 0f

    private val sensorManager by lazy {
        context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    }

    private val compassListener = object : SensorEventListener {
        private val rotationMatrix = FloatArray(9)
        private val orientationAngles = FloatArray(3)
        override fun onSensorChanged(event: SensorEvent) {
            if (event.sensor.type == Sensor.TYPE_ROTATION_VECTOR) {
                SensorManager.getRotationMatrixFromVector(rotationMatrix, event.values)
                SensorManager.getOrientation(rotationMatrix, orientationAngles)
                val deg = Math.toDegrees(orientationAngles[0].toDouble()).toFloat()
                currentAzimuthDeg = (deg + 360f) % 360f
            }
        }
        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
    }

    init {
        val rotSensor = sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
        if (rotSensor != null) {
            sensorManager.registerListener(compassListener, rotSensor, SensorManager.SENSOR_DELAY_UI)
        }
    }

    override fun onCleared() {
        runCatching { sensorManager.unregisterListener(compassListener) }
        super.onCleared()
    }

    fun selectMode(mode: MobilityMode) {
        haptics.play(HapticPattern.TAB_SWITCH)
        _uiState.update {
            it.copy(
                mode = mode,
                statusTitle = mode.labelTr,
                statusMessage = if (mode == MobilityMode.CAMPUS_ROUTE) it.campusRoute.toSpokenSummary() else mode.introTr,
                isUrgentAlert = false,
                detectedObstacles = emptyList()
            )
        }
        val spoken = if (mode == MobilityMode.CAMPUS_ROUTE) {
            _uiState.value.campusRoute.toSpokenSummary()
        } else {
            mode.introTr
        }
        speechEngine.speak(spoken, SpeechPriority.USER_ACTION)
    }

    fun updateCampusRoute(originId: String? = null, destinationId: String? = null, speakRoute: Boolean = true) {
        val origin = originId ?: _uiState.value.originZoneId
        val dest = destinationId ?: _uiState.value.destinationZoneId
        val plan = MaunCampusNavigator.buildRoute(origin, dest)
        _uiState.update {
            it.copy(
                mode = MobilityMode.CAMPUS_ROUTE,
                originZoneId = origin,
                destinationZoneId = dest,
                campusRoute = plan,
                statusTitle = "MAUN: ${plan.origin.nameTr} → ${plan.destination.nameTr}",
                statusMessage = "${plan.distanceMeters} m (~${plan.estimatedMinutes} dk). Anlık engel kamerası ${if (it.campusRadarEnabled) "açık" else "kapalı"}."
            )
        }
        if (speakRoute) {
            haptics.play(HapticPattern.LOCKED_SUCCESS)
            speechEngine.speak(plan.toSpokenSummary(), SpeechPriority.USER_ACTION)
        }
    }

    @SuppressLint("MissingPermission")
    fun announceLiveCompassDirection() {
        val dest = _uiState.value.campusRoute.destination
        viewModelScope.launch {
            val fused = LocationServices.getFusedLocationProviderClient(context)
            val loc = runCatching { fused.lastLocation.await() }.getOrNull()
            val lat = loc?.latitude ?: _uiState.value.campusRoute.origin.latitude
            val lon = loc?.longitude ?: _uiState.value.campusRoute.origin.longitude
            val guidance = MaunCampusNavigator.computeClockGuidance(lat, lon, currentAzimuthDeg, dest)
            _uiState.update {
                it.copy(
                    liveCompassGuidance = guidance.spokenHintTr,
                    statusTitle = "Canlı Yön: Saat ${guidance.clockHour} (${guidance.distanceMeters} m)",
                    statusMessage = guidance.spokenHintTr
                )
            }
            haptics.play(HapticPattern.LOCKED_SUCCESS)
            speechEngine.speak(guidance.spokenHintTr, SpeechPriority.USER_ACTION)
        }
    }

    fun toggleCampusRadar() {
        val next = !_uiState.value.campusRadarEnabled
        _uiState.update { it.copy(campusRadarEnabled = next) }
        haptics.play(HapticPattern.TAB_SWITCH)
        speechEngine.speak(
            if (next) "Yürüyüş sırasında anlık engel kamerası açıldı." else "Anlık engel kamerası kapatıldı.",
            SpeechPriority.USER_ACTION
        )
    }

    fun setTargetObject(name: String) {
        val cleaned = name.trim().ifBlank { "Eşya" }
        _uiState.update {
            it.copy(
                mode = MobilityMode.FIND_OBJECT,
                targetObjectName = cleaned,
                statusTitle = "Aranıyor: $cleaned",
                statusMessage = "Kamerayı yavaşça etrafta gezdirin. $cleaned yaklaşınca bip sesi hızlanacak."
            )
        }
        haptics.play(HapticPattern.TAB_SWITCH)
        speechEngine.speak("$cleaned aranıyor. Kamerayı yavaşça etrafta gezdirin.", SpeechPriority.USER_ACTION)
    }

    fun onCameraFrame(bitmap: Bitmap) {
        val mode = _uiState.value.mode
        if (mode == MobilityMode.ACCESS_MAP || (mode == MobilityMode.CAMPUS_ROUTE && !_uiState.value.campusRadarEnabled)) {
            bitmap.recycle()
            return
        }
        if (!processing.compareAndSet(false, true)) {
            bitmap.recycle()
            return
        }
        viewModelScope.launch(Dispatchers.Default) {
            try {
                when (mode) {
                    MobilityMode.OBSTACLE_RADAR, MobilityMode.CAMPUS_ROUTE -> runObstacleRadar(bitmap)
                    MobilityMode.BUS_SIGN -> runBusSignReader(bitmap)
                    MobilityMode.FIND_OBJECT -> runWarmColdFinder(bitmap)
                    MobilityMode.ACCESS_MAP -> Unit
                }
            } finally {
                bitmap.recycle()
                processing.set(false)
            }
        }
    }

    private suspend fun runObstacleRadar(bitmap: Bitmap) {
        val alerts = visionEngine.detectObstacles(bitmap)
        val activeAlerts = alerts.filter { it.severity != ObstacleSeverity.NONE }
        val top = activeAlerts.firstOrNull()

        if (top == null) {
            _uiState.update {
                it.copy(
                    detectedObstacles = emptyList(),
                    statusTitle = if (it.mode == MobilityMode.CAMPUS_ROUTE) "Rota Önü Açık" else "Yol Açık Görünüyor",
                    statusMessage = "Yakın mesafede belirgin bir engel algılanmadı.",
                    isUrgentAlert = false
                )
            }
            return
        }

        val urgent = top.severity == ObstacleSeverity.URGENT
        val message = if (urgent) {
            "DİKKAT! ${top.direction.labelTr} çok yakın ${top.labelTr} var!"
        } else {
            "${top.direction.labelTr} ${top.labelTr} algılandı."
        }

        _uiState.update {
            it.copy(
                detectedObstacles = activeAlerts,
                statusTitle = if (urgent) "ACİL ENGEL UYARISI" else "Yakın Engel",
                statusMessage = message,
                isUrgentAlert = urgent
            )
        }

        if (urgent) {
            haptics.play(HapticPattern.OBSTACLE_URGENT)
            toneGenerator.playObstacleAlert(urgent = true)
            speechEngine.speak(message, SpeechPriority.CRITICAL)
        } else {
            haptics.play(HapticPattern.OBSTACLE_CAUTION)
            toneGenerator.playObstacleAlert(urgent = false)
            speechEngine.speak(message, SpeechPriority.AMBIENT)
        }
    }

    private suspend fun runBusSignReader(bitmap: Bitmap) {
        val ocr = visionEngine.recognizeText(bitmap)
        if (ocr.detectedBusLines.isNotEmpty()) {
            val lines = ocr.detectedBusLines.joinToString(", ")
            val msg = "Otobüs hattı veya tabela: $lines. ${ocr.fullText.take(120)}"
            haptics.play(HapticPattern.LOCKED_SUCCESS)
            _uiState.update { it.copy(statusTitle = "Hat Algılandı: $lines", statusMessage = msg) }
            speechEngine.speak(msg, SpeechPriority.AMBIENT)
        } else if (ocr.fullText.length >= 4) {
            val msg = "Tabela: ${ocr.fullText.take(160)}"
            _uiState.update { it.copy(statusTitle = "Tabela Okundu", statusMessage = msg) }
            speechEngine.speak(msg, SpeechPriority.AMBIENT)
        }
    }

    private suspend fun runWarmColdFinder(bitmap: Bitmap) {
        val objects = visionEngine.detectObstacles(bitmap)
        val best = objects.firstOrNull()
        val warmth = if (best != null) {
            (best.areaRatio * 2.8f).coerceIn(0.15f, 1.0f)
        } else {
            0f
        }
        val percent = (warmth * 100).toInt()
        _uiState.update { it.copy(warmthPercent = percent, detectedObstacles = objects) }

        if (warmth >= 0.25f && best != null) {
            toneGenerator.playWarmthPing(warmth)
            haptics.play(HapticPattern.OBJECT_WARM_PING)
            val feedback = when {
                warmth >= 0.8f -> "${_uiState.value.targetObjectName} çok yakın! ${best.direction.labelTr}."
                warmth >= 0.5f -> "Sıcak! ${best.direction.labelTr} yaklaşıyorsunuz."
                else -> "Ilık, ${best.direction.labelTr} yönünde nesne var."
            }
            _uiState.update { it.copy(statusTitle = "Sıcaklık: %$percent", statusMessage = feedback) }
            if (warmth >= 0.78f) {
                speechEngine.speak(feedback, SpeechPriority.AMBIENT)
            }
        }
    }

    @SuppressLint("MissingPermission")
    fun addAccessibilityPin(category: String, title: String, description: String) {
        viewModelScope.launch {
            val fused = LocationServices.getFusedLocationProviderClient(context)
            val loc = runCatching { fused.lastLocation.await() }.getOrNull()
            val lat = loc?.latitude ?: 38.7726 // Muş Alparslan Üniversitesi Külliyesi
            val lng = loc?.longitude ?: 41.4258
            pinDao.upsert(
                AccessibilityPinEntity(
                    latitude = lat,
                    longitude = lng,
                    category = category,
                    title = title,
                    description = description
                )
            )
            haptics.play(HapticPattern.LOCKED_SUCCESS)
            val spoken = "$title erişilebilirlik haritasına kaydedildi."
            _uiState.update { it.copy(statusTitle = "Nokta Kaydedildi", statusMessage = spoken) }
            speechEngine.speak(spoken, SpeechPriority.USER_ACTION)
        }
    }

    fun deletePin(pin: AccessibilityPinEntity) {
        viewModelScope.launch {
            pinDao.delete(pin)
            speechEngine.speak("${pin.title} silindi.", SpeechPriority.USER_ACTION)
        }
    }

    fun repeatLastSpeech() = speechEngine.repeatLast()
}
