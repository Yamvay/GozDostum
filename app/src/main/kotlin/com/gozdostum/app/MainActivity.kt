package com.gozdostum.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.nfc.NfcAdapter
import android.nfc.Tag
import android.os.Build
import android.os.Bundle
import android.speech.RecognizerIntent
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DirectionsWalk
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Sos
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gozdostum.app.feature.homecare.HomeCareMode
import com.gozdostum.app.feature.homecare.HomeCareScreen
import com.gozdostum.app.feature.homecare.HomeCareViewModel
import com.gozdostum.app.feature.mobility.MobilityMode
import com.gozdostum.app.feature.mobility.MobilityScreen
import com.gozdostum.app.feature.mobility.MobilityViewModel
import com.gozdostum.app.feature.settings.SettingsScreen
import com.gozdostum.app.feature.smartcamera.CameraMode
import com.gozdostum.app.feature.smartcamera.SmartCameraScreen
import com.gozdostum.app.feature.smartcamera.SmartCameraViewModel
import com.gozdostum.app.feature.sos.SosScreen
import com.gozdostum.app.feature.sos.SosViewModel
import com.gozdostum.app.ui.components.LiveAnnouncementCard
import com.gozdostum.app.ui.components.PrimaryThumbButton
import com.gozdostum.app.ui.components.SharedCameraHost
import com.gozdostum.app.ui.theme.GozColors
import com.gozdostum.app.ui.theme.GozDostumTheme
import com.gozdostum.core.accessibility.VoiceCommand
import com.gozdostum.core.accessibility.VoiceCommandRouter
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    private val shellViewModel: MainShellViewModel by viewModels()
    private val sosViewModel: SosViewModel by viewModels()
    private val homeCareViewModel: HomeCareViewModel by viewModels()

    private val volumeDownTimestamps = ArrayDeque<Long>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleIncomingIntent(intent)

        setContent {
            GozDostumTheme {
                GozDostumRoot(
                    shellViewModel = shellViewModel,
                    sosViewModel = sosViewModel,
                    homeCareViewModel = homeCareViewModel
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncomingIntent(intent)
    }

    /**
     * Secret/quick SOS trigger: Pressing Volume Down 3 times within 1.8 seconds
     * triggers the cancellable SOS countdown from any screen.
     */
    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (keyCode == KeyEvent.KEYCODE_VOLUME_DOWN && shellViewModel.settings.value.volumeSosEnabled) {
            val now = System.currentTimeMillis()
            volumeDownTimestamps.addLast(now)
            while (volumeDownTimestamps.size > 3) volumeDownTimestamps.removeFirst()
            if (volumeDownTimestamps.size == 3 && (now - volumeDownTimestamps.first()) <= 1800L) {
                volumeDownTimestamps.clear()
                shellViewModel.selectTab(3, announce = false)
                sosViewModel.startSosCountdown()
                return true
            }
        }
        return super.onKeyDown(keyCode, event)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return
        when (intent.action) {
            Intent.ACTION_SEND -> {
                val mime = intent.type.orEmpty()
                val uri: Uri? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(Intent.EXTRA_STREAM)
                }
                if (uri != null && (mime.startsWith("image/") || mime == "application/pdf")) {
                    shellViewModel.handleSharedMedia(uri, mime)
                }
            }

            NfcAdapter.ACTION_TAG_DISCOVERED, NfcAdapter.ACTION_NDEF_DISCOVERED -> {
                val tag: Tag? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(NfcAdapter.EXTRA_TAG, Tag::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(NfcAdapter.EXTRA_TAG)
                }
                val uid = tag?.id?.joinToString("") { "%02X".format(it) } ?: return
                shellViewModel.selectTab(2, announce = false)
                homeCareViewModel.handleTagDetected(uid, "NFC")
            }
        }
    }
}

private data class TabItem(
    val title: String,
    val contentDesc: String,
    val icon: ImageVector
)

@Composable
private fun GozDostumRoot(
    shellViewModel: MainShellViewModel,
    sosViewModel: SosViewModel,
    homeCareViewModel: HomeCareViewModel
) {
    val smartCameraVm: SmartCameraViewModel = hiltViewModel()
    val mobilityVm: MobilityViewModel = hiltViewModel()

    val settings by shellViewModel.settings.collectAsStateWithLifecycle()
    val selectedTab by shellViewModel.selectedTab.collectAsStateWithLifecycle()
    val showSettings by shellViewModel.showSettings.collectAsStateWithLifecycle()
    val sharedReport by shellViewModel.sharedMediaReport.collectAsStateWithLifecycle()

    val smartCameraState by smartCameraVm.uiState.collectAsStateWithLifecycle()
    val mobilityState by mobilityVm.uiState.collectAsStateWithLifecycle()
    val homeCareState by homeCareViewModel.uiState.collectAsStateWithLifecycle()

    val context = androidx.compose.ui.platform.LocalContext.current
    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        )
    }
    var hasMicPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        )
    }

    val permissionsLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        hasCameraPermission = grants[Manifest.permission.CAMERA] ?: hasCameraPermission
        hasMicPermission = grants[Manifest.permission.RECORD_AUDIO] ?: hasMicPermission
    }

    val requestCorePermissions = {
        val perms = buildList {
            add(Manifest.permission.CAMERA)
            add(Manifest.permission.RECORD_AUDIO)
            add(Manifest.permission.ACCESS_FINE_LOCATION)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }.toTypedArray()
        permissionsLauncher.launch(perms)
    }

    val voiceLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val spoken = result.data
            ?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)
            ?.firstOrNull()
            ?: return@rememberLauncherForActivityResult

        when (val cmd = VoiceCommandRouter.parse(spoken)) {
            is VoiceCommand.SwitchTab -> shellViewModel.selectTab(cmd.tabIndex)
            VoiceCommand.DescribeScene -> {
                shellViewModel.selectTab(0, announce = false)
                smartCameraVm.askSmartQuestion()
            }
            VoiceCommand.CaptureAndRead -> {
                shellViewModel.selectTab(0, announce = false)
                smartCameraVm.captureAndReadFrozen()
            }
            VoiceCommand.ReadDocument -> {
                shellViewModel.selectTab(0, announce = false)
                smartCameraVm.selectMode(CameraMode.DOCUMENT)
            }
            VoiceCommand.ScanBarcode -> {
                shellViewModel.selectTab(0, announce = false)
                smartCameraVm.selectMode(CameraMode.BARCODE)
            }
            VoiceCommand.PanelGuideMode -> {
                shellViewModel.selectTab(0, announce = false)
                smartCameraVm.selectMode(CameraMode.TOUCH_PANEL)
            }
            VoiceCommand.DetectCurrency -> {
                shellViewModel.selectTab(0, announce = false)
                smartCameraVm.selectMode(CameraMode.CURRENCY)
            }
            VoiceCommand.DetectColorLight -> {
                shellViewModel.selectTab(0, announce = false)
                smartCameraVm.selectMode(CameraMode.COLOR_LIGHT)
            }
            VoiceCommand.StartObstacleRadar -> {
                shellViewModel.selectTab(1, announce = false)
                mobilityVm.selectMode(MobilityMode.OBSTACLE_RADAR)
            }
            VoiceCommand.ReadBusSign -> {
                shellViewModel.selectTab(1, announce = false)
                mobilityVm.selectMode(MobilityMode.BUS_SIGN)
            }
            is VoiceCommand.CampusRoute -> {
                shellViewModel.selectTab(1, announce = false)
                mobilityVm.updateCampusRoute(cmd.originId, cmd.destinationId, speakRoute = true)
            }
            is VoiceCommand.FindObject -> {
                shellViewModel.selectTab(1, announce = false)
                mobilityVm.setTargetObject(cmd.targetName)
            }
            VoiceCommand.ScanMedicine -> {
                shellViewModel.selectTab(2, announce = false)
                homeCareViewModel.selectMode(HomeCareMode.MEDICINE)
            }
            VoiceCommand.ScanNfcLabel -> {
                shellViewModel.selectTab(2, announce = false)
                homeCareViewModel.selectMode(HomeCareMode.LABELS)
            }
            VoiceCommand.TriggerSos -> {
                shellViewModel.selectTab(3, announce = false)
                sosViewModel.startSosCountdown()
            }
            VoiceCommand.ToggleLiveAi -> {
                shellViewModel.selectTab(0, announce = false)
                smartCameraVm.toggleLiveSession()
            }
            VoiceCommand.RepeatLast -> smartCameraVm.repeatLastSpeech()
            is VoiceCommand.FreeformQuestion -> {
                shellViewModel.selectTab(0, announce = false)
                smartCameraVm.askSmartQuestion(cmd.question)
            }
        }
    }

    LaunchedEffect(Unit) {
        if (!hasCameraPermission) {
            requestCorePermissions()
        }
        shellViewModel.announce("GözDostum hazır. Cihaz içi yapay zekâ ve kamera açık.")
    }

    val tabs = remember {
        listOf(
            TabItem("Kamera", "Akıllı Otomatik Kamera sekmesi", Icons.Default.CameraAlt),
            TabItem("Yol", "Yol, Sokak ve MAUN Kampüs sekmesi", Icons.AutoMirrored.Filled.DirectionsWalk),
            TabItem("Ev & İlaç", "Ev, Mutfak ve İlaç Güvenliği sekmesi", Icons.Default.Home),
            TabItem("SOS", "Destek ve Acil Durum sekmesi", Icons.Default.Sos)
        )
    }

    val pagerState = rememberPagerState(initialPage = selectedTab, pageCount = { tabs.size })
    val scope = rememberCoroutineScope()

    // Single-source-of-truth HorizontalPager synchronization:
    // Only update selectedTab when swipe settles so jumping 0 -> 3 never locks halfway!
    LaunchedEffect(selectedTab) {
        if (pagerState.settledPage != selectedTab) {
            pagerState.animateScrollToPage(selectedTab)
        }
    }
    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.settledPage }
            .distinctUntilChanged()
            .collect { settled ->
                if (settled != selectedTab) {
                    shellViewModel.selectTab(settled, announce = true)
                }
            }
    }

    if (showSettings) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(GozColors.PureBlack)
                .safeDrawingPadding()
        ) {
            SettingsScreen(
                settings = settings,
                onSaveApiKey = shellViewModel::saveApiKey,
                onSaveBrokerUrl = shellViewModel::saveBrokerUrl,
                onSpeechRateChange = shellViewModel::updateSpeechRate,
                onHapticsToggle = shellViewModel::updateHaptics,
                onAutoTorchToggle = shellViewModel::updateAutoTorch,
                onVolumeSosToggle = shellViewModel::updateVolumeSos,
                onClose = { shellViewModel.openSettings(false) }
            )
        }
        return
    }

    val isCameraPaused = selectedTab == 3 ||
        (selectedTab == 1 && mobilityState.mode == MobilityMode.ACCESS_MAP) ||
        (selectedTab == 1 && mobilityState.mode == MobilityMode.CAMPUS_ROUTE && !mobilityState.campusRadarEnabled) ||
        (selectedTab == 2 && (homeCareState.mode == HomeCareMode.REMINDERS || homeCareState.mode == HomeCareMode.LABELS))

    val activeFrameIntervalMs = when (selectedTab) {
        0 -> if (smartCameraState.mode == CameraMode.TOUCH_PANEL) 550L else 900L
        1 -> if (mobilityState.mode == MobilityMode.OBSTACLE_RADAR || mobilityState.mode == MobilityMode.CAMPUS_ROUTE) 550L else 850L
        else -> 900L
    }

    Scaffold(
        modifier = Modifier
            .fillMaxSize()
            .background(GozColors.PureBlack)
            .safeDrawingPadding(),
        containerColor = GozColors.PureBlack,
        topBar = {
            Surface(
                color = GozColors.SurfaceDark,
                border = BorderStroke(1.dp, GozColors.BorderSubtle)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 60.dp)
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "GözDostum",
                            style = MaterialTheme.typography.titleLarge,
                            color = GozColors.AccentAmber,
                            modifier = Modifier.semantics { heading() }
                        )
                        Text(
                            text = if (settings.hasCloudCredential) "Hibrit + Cihaz İçi AI Hazır" else "Cihaz İçi Yapay Zekâ Aktif",
                            style = MaterialTheme.typography.bodyMedium,
                            color = GozColors.SafeGreen
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        IconButton(
                            onClick = {
                                val sttIntent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                                    putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                                    putExtra(RecognizerIntent.EXTRA_LANGUAGE, "tr-TR")
                                    putExtra(RecognizerIntent.EXTRA_PROMPT, "Örn: Uygulamalı Bilimler'den Kütüphaneye gitmek istiyorum")
                                }
                                runCatching { voiceLauncher.launch(sttIntent) }
                                    .onFailure {
                                        shellViewModel.announce("Bu cihazda sesli komut servisi bulunamadı.")
                                    }
                            },
                            modifier = Modifier
                                .size(52.dp)
                                .semantics { contentDescription = "Türkçe sesli komut ver" }
                        ) {
                            Icon(Icons.Default.Mic, contentDescription = null, tint = GozColors.AccentAmber, modifier = Modifier.size(28.dp))
                        }

                        IconButton(
                            onClick = { shellViewModel.openSettings(true) },
                            modifier = Modifier
                                .size(52.dp)
                                .semantics { contentDescription = "Ayarlar" }
                        ) {
                            Icon(Icons.Default.Settings, contentDescription = null, tint = GozColors.HighContrastWhite, modifier = Modifier.size(28.dp))
                        }
                    }
                }
            }
        },
        bottomBar = {
            Column {
                // Thumb-zone Voice Command quick-access strip (reachable one-handed from any tab)
                Surface(
                    onClick = {
                        val sttIntent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "tr-TR")
                            putExtra(RecognizerIntent.EXTRA_PROMPT, "Örn: Uygulamalı Bilimler'den Kütüphaneye gitmek istiyorum")
                        }
                        runCatching { voiceLauncher.launch(sttIntent) }
                            .onFailure {
                                shellViewModel.announce("Bu cihazda sesli komut servisi bulunamadı.")
                            }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 4.dp)
                        .heightIn(min = 48.dp)
                        .semantics { contentDescription = "Hızlı Türkçe sesli komut ver" },
                    shape = RoundedCornerShape(16.dp),
                    color = GozColors.SurfaceElevated,
                    border = BorderStroke(1.dp, GozColors.BorderStrong)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Mic,
                            contentDescription = null,
                            tint = GozColors.AccentAmber,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = "  Sesli Komut Ver (Örn: \"Kütüphaneye git\" / \"Fotoğraf çek\")",
                            style = MaterialTheme.typography.bodyMedium,
                            color = GozColors.HighContrastWhite,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Surface(
                    color = GozColors.SurfaceDark,
                    border = BorderStroke(1.dp, GozColors.BorderSubtle)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 76.dp)
                            .padding(horizontal = 8.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        tabs.forEachIndexed { idx, tab ->
                            val isSelected = selectedTab == idx
                            val bg = when {
                                isSelected && idx == 3 -> GozColors.AlertRed
                                isSelected -> GozColors.AccentAmber
                                else -> GozColors.SurfaceElevated.copy(alpha = 0.7f)
                            }
                            val fg = when {
                                isSelected && idx == 3 -> GozColors.OnAlertRed
                                isSelected -> GozColors.OnAmber
                                else -> GozColors.HighContrastWhite
                            }
                            Surface(
                                onClick = {
                                    shellViewModel.selectTab(idx, announce = true)
                                    scope.launch {
                                        pagerState.animateScrollToPage(idx)
                                    }
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 62.dp)
                                    .semantics {
                                        role = Role.Tab
                                        selected = isSelected
                                        contentDescription = tab.contentDesc
                                    },
                                shape = RoundedCornerShape(18.dp),
                                color = bg,
                                border = BorderStroke(
                                    width = 1.dp,
                                    color = if (isSelected) Color.White.copy(alpha = 0.45f) else GozColors.BorderSubtle
                                )
                            ) {
                                Column(
                                    modifier = Modifier.padding(vertical = 8.dp, horizontal = 4.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.Center
                                ) {
                                    Icon(tab.icon, contentDescription = null, tint = fg, modifier = Modifier.size(24.dp))
                                    Text(
                                        text = tab.title,
                                        color = fg,
                                        style = MaterialTheme.typography.labelLarge,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            // Single shared zero-lag CameraX feed rendered behind transparent camera windows
            SharedCameraHost(
                hasCameraPermission = hasCameraPermission,
                isPaused = isCameraPaused,
                torchEnabled = smartCameraState.torchEnabled,
                visionEngine = smartCameraVm.visionEngine,
                frameIntervalMs = activeFrameIntervalMs,
                onRequestPermission = requestCorePermissions,
                onTorchActualState = smartCameraVm::onTorchActualState,
                onFrameAvailable = { bmp ->
                    when (selectedTab) {
                        0 -> smartCameraVm.onCameraFrame(bmp)
                        1 -> mobilityVm.onCameraFrame(bmp)
                        2 -> homeCareViewModel.onCameraFrame(bmp)
                        else -> bmp.recycle()
                    }
                },
                modifier = Modifier.fillMaxSize()
            )

            // Solid black backdrop when current tab/mode doesn't use camera
            if (isCameraPaused) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(GozColors.PureBlack)
                )
            }

            Column(modifier = Modifier.fillMaxSize()) {
                sharedReport?.let { report ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(GozColors.PureBlack.copy(alpha = 0.9f))
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        LiveAnnouncementCard(
                            title = report.title,
                            body = report.content,
                            isUrgent = false,
                            onRepeatClick = { shellViewModel.announce(report.content) }
                        )
                        PrimaryThumbButton(
                            text = "Paylaşılan Analizi Kapat",
                            icon = Icons.Default.Close,
                            containerColor = GozColors.SurfaceElevated,
                            contentColor = GozColors.AccentAmber,
                            onClick = shellViewModel::dismissSharedReport
                        )
                    }
                }

                HorizontalPager(
                    state = pagerState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                ) { page ->
                    when (page) {
                        0 -> SmartCameraScreen(
                            viewModel = smartCameraVm,
                            hasCameraPermission = hasCameraPermission,
                            hasMicPermission = hasMicPermission,
                            onRequestPermissions = requestCorePermissions,
                            modifier = Modifier.background(Color.Transparent)
                        )

                        1 -> MobilityScreen(
                            viewModel = mobilityVm,
                            torchEnabled = smartCameraState.torchEnabled,
                            onToggleTorch = smartCameraVm::toggleTorch,
                            modifier = Modifier.background(Color.Transparent)
                        )

                        2 -> HomeCareScreen(
                            viewModel = homeCareViewModel,
                            torchEnabled = smartCameraState.torchEnabled,
                            onToggleTorch = smartCameraVm::toggleTorch,
                            modifier = Modifier.background(Color.Transparent)
                        )

                        3 -> SosScreen(
                            viewModel = sosViewModel,
                            modifier = Modifier.background(GozColors.PureBlack)
                        )
                    }
                }
            }
        }
    }
}
