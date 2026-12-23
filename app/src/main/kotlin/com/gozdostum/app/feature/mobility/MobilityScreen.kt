package com.gozdostum.app.feature.mobility

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddLocationAlt
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DirectionsBus
import androidx.compose.material.icons.filled.FlashlightOff
import androidx.compose.material.icons.filled.FlashlightOn
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.VideocamOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gozdostum.app.ui.components.AccessibleModeChip
import com.gozdostum.app.ui.components.LiveAnnouncementCard
import com.gozdostum.app.ui.components.ObstacleRadarOverlay
import com.gozdostum.app.ui.components.PrimaryThumbButton
import com.gozdostum.app.ui.theme.GozColors
import com.gozdostum.core.common.MaunCampusNavigator

@Composable
fun MobilityScreen(
    viewModel: MobilityViewModel,
    torchEnabled: Boolean,
    onToggleTorch: () -> Unit,
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val pins by viewModel.savedPins.collectAsStateWithLifecycle()

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(horizontal = 2.dp)
        ) {
            items(MobilityMode.entries) { mode ->
                AccessibleModeChip(
                    label = mode.labelTr,
                    icon = mobilityIcon(mode),
                    isSelected = state.mode == mode,
                    onClick = { viewModel.selectMode(mode) }
                )
            }
        }

        LiveAnnouncementCard(
            title = state.statusTitle,
            body = state.statusMessage,
            isUrgent = state.isUrgentAlert,
            onRepeatClick = viewModel::repeatLastSpeech
        )

        when (state.mode) {
            MobilityMode.ACCESS_MAP -> {
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .background(GozColors.PureBlack),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        PrimaryThumbButton(
                            text = "Bozuk Kaldırım",
                            icon = Icons.Default.AddLocationAlt,
                            containerColor = GozColors.AlertRed,
                            contentColor = GozColors.OnAlertRed,
                            onClick = {
                                viewModel.addAccessibilityPin(
                                    category = "BOZUK_KALDIRIM",
                                    title = "Bozuk Kaldırım / Çukur",
                                    description = "Kullanıcı tarafından işaretlenen yürüyüş engeli"
                                )
                            },
                            modifier = Modifier.weight(1f)
                        )
                        PrimaryThumbButton(
                            text = "Erişilebilir Mekân",
                            icon = Icons.Default.Map,
                            containerColor = GozColors.SafeGreen,
                            contentColor = GozColors.OnSafeGreen,
                            onClick = {
                                viewModel.addAccessibilityPin(
                                    category = "ERISILEBILIR_MEKAN",
                                    title = "Erişilebilir Mekân / Rampa",
                                    description = "Sesli trafik ışığı veya güvenli erişilebilir giriş"
                                )
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }

                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(pins, key = { it.id }) { pin ->
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(18.dp),
                                color = GozColors.SurfaceDark,
                                border = BorderStroke(1.dp, GozColors.BorderSubtle)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(pin.title, style = MaterialTheme.typography.titleMedium)
                                        Text(
                                            text = "Konum: ${"%.4f".format(pin.latitude)}, ${"%.4f".format(pin.longitude)}",
                                            style = MaterialTheme.typography.bodyMedium
                                        )
                                    }
                                    IconButton(
                                        onClick = { viewModel.deletePin(pin) },
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .semantics { contentDescription = "${pin.title} işaretini sil" }
                                    ) {
                                        Icon(Icons.Default.Delete, contentDescription = null, tint = GozColors.AlertRed)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            MobilityMode.CAMPUS_ROUTE -> {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (state.campusRadarEnabled) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(160.dp)
                        ) {
                            ObstacleRadarOverlay(obstacles = state.detectedObstacles)
                            Surface(
                                color = GozColors.PureBlack.copy(alpha = 0.78f),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier
                                    .align(Alignment.TopStart)
                                    .padding(6.dp)
                            ) {
                                Text(
                                    text = "Canlı Engel Kamerası Aktif",
                                    color = GozColors.SafeGreen,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .background(GozColors.PureBlack)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Neredesiniz? (Muş Alparslan Üni.)",
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.semantics { heading() }
                        )
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(MaunCampusNavigator.zones, key = { "orig_${it.id}" }) { zone ->
                                AccessibleModeChip(
                                    label = zone.nameTr,
                                    icon = Icons.Default.School,
                                    isSelected = state.originZoneId == zone.id,
                                    onClick = { viewModel.updateCampusRoute(originId = zone.id, speakRoute = false) }
                                )
                            }
                        }

                        Text(
                            text = "Nereye Gitmek İstiyorsunuz?",
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.semantics { heading() }
                        )
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(MaunCampusNavigator.zones, key = { "dest_${it.id}" }) { zone ->
                                AccessibleModeChip(
                                    label = zone.nameTr,
                                    icon = Icons.Default.Navigation,
                                    isSelected = state.destinationZoneId == zone.id,
                                    onClick = { viewModel.updateCampusRoute(destinationId = zone.id, speakRoute = true) }
                                )
                            }
                        }

                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(20.dp),
                            color = GozColors.SurfaceDark,
                            border = BorderStroke(1.dp, GozColors.BorderSubtle)
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text("Adım Adım Rota:", style = MaterialTheme.typography.titleMedium, color = GozColors.AccentAmber)
                                state.campusRoute.stepsTr.forEachIndexed { idx, step ->
                                    Text("${idx + 1}. $step", style = MaterialTheme.typography.bodyMedium)
                                }
                                Text("Olası Engeller:", style = MaterialTheme.typography.titleMedium, color = GozColors.AlertRed)
                                state.campusRoute.expectedObstaclesTr.forEach { obs ->
                                    Text("• $obs", style = MaterialTheme.typography.bodyMedium)
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        PrimaryThumbButton(
                            text = "Rotayı Oku",
                            icon = Icons.Default.Navigation,
                            onClick = { viewModel.updateCampusRoute(speakRoute = true) },
                            modifier = Modifier.weight(1f)
                        )
                        PrimaryThumbButton(
                            text = "Yönümü Söyle",
                            icon = Icons.Default.Radar,
                            containerColor = GozColors.SurfaceElevated,
                            contentColor = GozColors.AccentAmber,
                            onClick = viewModel::announceLiveCompassDirection,
                            modifier = Modifier.weight(1f)
                        )
                        PrimaryThumbButton(
                            text = if (state.campusRadarEnabled) "Kamera Açık" else "Kamera Kapalı",
                            icon = if (state.campusRadarEnabled) Icons.Default.Videocam else Icons.Default.VideocamOff,
                            containerColor = if (state.campusRadarEnabled) GozColors.SafeGreen else GozColors.SurfaceElevated,
                            contentColor = if (state.campusRadarEnabled) GozColors.OnSafeGreen else GozColors.HighContrastWhite,
                            onClick = viewModel::toggleCampusRadar,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            else -> {
                // Transparent camera window (SharedCameraHost renders behind it with 0ms lag)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                ) {
                    if (state.mode == MobilityMode.OBSTACLE_RADAR || state.mode == MobilityMode.FIND_OBJECT) {
                        ObstacleRadarOverlay(obstacles = state.detectedObstacles)
                    }

                    Surface(
                        onClick = onToggleTorch,
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(10.dp)
                            .heightIn(min = 48.dp)
                            .semantics {
                                contentDescription = if (torchEnabled) "Flaşı kapat" else "Flaşı aç"
                            },
                        shape = androidx.compose.foundation.shape.CircleShape,
                        color = GozColors.SurfaceGlass,
                        border = BorderStroke(1.dp, GozColors.BorderSubtle)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = if (torchEnabled) Icons.Default.FlashlightOn else Icons.Default.FlashlightOff,
                                contentDescription = null,
                                tint = GozColors.AccentAmber
                            )
                            Text(
                                text = if (torchEnabled) "Flaş Açık" else "Flaş",
                                color = GozColors.HighContrastWhite
                            )
                        }
                    }
                }

                if (state.mode == MobilityMode.FIND_OBJECT) {
                    val quickObjects = listOf("Anahtar", "Cüzdan", "Gözlük", "İlaç Kutusu", "Çanta")
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(quickObjects) { obj ->
                            AccessibleModeChip(
                                label = obj,
                                icon = Icons.Default.Search,
                                isSelected = state.targetObjectName.equals(obj, ignoreCase = true),
                                onClick = { viewModel.setTargetObject(obj) }
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun mobilityIcon(mode: MobilityMode): ImageVector = when (mode) {
    MobilityMode.OBSTACLE_RADAR -> Icons.Default.Radar
    MobilityMode.CAMPUS_ROUTE -> Icons.Default.School
    MobilityMode.BUS_SIGN -> Icons.Default.DirectionsBus
    MobilityMode.FIND_OBJECT -> Icons.Default.Search
    MobilityMode.ACCESS_MAP -> Icons.Default.Map
}
