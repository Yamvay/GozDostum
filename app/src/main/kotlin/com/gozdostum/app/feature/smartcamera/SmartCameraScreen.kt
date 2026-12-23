package com.gozdostum.app.feature.smartcamera

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CurrencyLira
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.FlashlightOff
import androidx.compose.material.icons.filled.FlashlightOn
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.StopCircle
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gozdostum.app.ui.components.AccessibleModeChip
import com.gozdostum.app.ui.components.LiveAnnouncementCard
import com.gozdostum.app.ui.components.PrimaryThumbButton
import com.gozdostum.app.ui.theme.GozColors
import com.gozdostum.core.ai.cloud.LiveConnectionState

@Composable
fun SmartCameraScreen(
    viewModel: SmartCameraViewModel,
    hasCameraPermission: Boolean,
    hasMicPermission: Boolean,
    onRequestPermissions: () -> Unit,
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val isLiveActive = state.liveState.connectionState == LiveConnectionState.READY ||
        state.liveState.connectionState == LiveConnectionState.MODEL_SPEAKING ||
        state.liveState.connectionState == LiveConnectionState.CONNECTING

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        // Transparent camera window (SharedCameraHost renders behind it with 0ms tab-switch lag)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
        ) {
            Surface(
                onClick = viewModel::toggleTorch,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(10.dp)
                    .heightIn(min = 48.dp)
                    .semantics {
                        contentDescription = if (state.torchEnabled) "Flaşı kapat" else "Flaşı aç"
                    },
                shape = androidx.compose.foundation.shape.CircleShape,
                color = GozColors.SurfaceGlass,
                border = androidx.compose.foundation.BorderStroke(1.dp, GozColors.BorderSubtle)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = if (state.torchEnabled) Icons.Default.FlashlightOn else Icons.Default.FlashlightOff,
                        contentDescription = null,
                        tint = GozColors.AccentAmber
                    )
                    Text(
                        text = if (state.torchEnabled) "Flaş Açık" else "Flaş",
                        color = GozColors.HighContrastWhite
                    )
                }
            }
        }

        // Live TalkBack Result Card (tap anywhere to repeat aloud)
        LiveAnnouncementCard(
            title = state.resultTitle,
            body = state.resultBody,
            isUrgent = false,
            onRepeatClick = viewModel::repeatLastSpeech
        )

        // Mode selector strip (all >= 54dp height)
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(horizontal = 2.dp)
        ) {
            items(CameraMode.entries) { mode ->
                AccessibleModeChip(
                    label = mode.labelTr,
                    icon = modeIcon(mode),
                    isSelected = state.mode == mode,
                    onClick = { viewModel.selectMode(mode) }
                )
            }
        }

        // Thumb-zone Action Row 1: Capture & Read (Freeze OCR) + On-Device/Cloud Scene Describe
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedButton(
                onClick = viewModel::captureAndReadFrozen,
                enabled = !state.isAnalyzing,
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 66.dp),
                shape = RoundedCornerShape(20.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, GozColors.BorderStrong),
                colors = ButtonDefaults.outlinedButtonColors(
                    containerColor = GozColors.SurfaceElevated.copy(alpha = 0.85f),
                    contentColor = GozColors.AccentAmber
                )
            ) {
                Icon(
                    imageVector = if (state.isFrozenReading) Icons.Default.Refresh else Icons.Default.CameraAlt,
                    contentDescription = null
                )
                Spacer(Modifier.padding(4.dp))
                Text(if (state.isFrozenReading) "Yeni Oku" else "Fotoğraf Çek & Oku")
            }

            PrimaryThumbButton(
                text = if (state.isAnalyzing) "İnceleniyor..." else "Önümde Ne Var?",
                icon = Icons.Default.Visibility,
                onClick = { viewModel.askSmartQuestion() },
                modifier = Modifier.weight(1f)
            )
        }

        // Thumb-zone Action Row 2: Live Voice/Video AI (or Instant On-Device AI if no cloud key)
        PrimaryThumbButton(
            text = if (isLiveActive) "Canlı AI Durdur" else "Canlı Sesli Asistan / Betimle",
            icon = if (isLiveActive) Icons.Default.StopCircle else Icons.Default.Mic,
            containerColor = if (isLiveActive) GozColors.AlertRed else GozColors.SurfaceElevated,
            contentColor = if (isLiveActive) GozColors.OnAlertRed else GozColors.AccentAmber,
            onClick = {
                if (!hasMicPermission || !hasCameraPermission) {
                    onRequestPermissions()
                } else {
                    viewModel.toggleLiveSession()
                }
            }
        )
        Spacer(Modifier.height(2.dp))
    }
}

private fun modeIcon(mode: CameraMode): ImageVector = when (mode) {
    CameraMode.AUTO -> Icons.Default.AutoAwesome
    CameraMode.DOCUMENT -> Icons.Default.Description
    CameraMode.BARCODE -> Icons.Default.QrCodeScanner
    CameraMode.TOUCH_PANEL -> Icons.Default.TouchApp
    CameraMode.CURRENCY -> Icons.Default.CurrencyLira
    CameraMode.COLOR_LIGHT -> Icons.Default.Palette
}
