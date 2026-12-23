package com.gozdostum.app.feature.homecare

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FlashlightOff
import androidx.compose.material.icons.filled.FlashlightOn
import androidx.compose.material.icons.filled.LocalOffer
import androidx.compose.material.icons.filled.Medication
import androidx.compose.material.icons.filled.Nfc
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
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

@Composable
fun HomeCareScreen(
    viewModel: HomeCareViewModel,
    torchEnabled: Boolean,
    onToggleTorch: () -> Unit,
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val reminders by viewModel.reminders.collectAsStateWithLifecycle()
    val labels by viewModel.labels.collectAsStateWithLifecycle()

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(horizontal = 2.dp)
        ) {
            items(HomeCareMode.entries) { mode ->
                AccessibleModeChip(
                    label = mode.labelTr,
                    icon = homeCareIcon(mode),
                    isSelected = state.mode == mode,
                    onClick = { viewModel.selectMode(mode) }
                )
            }
        }

        LiveAnnouncementCard(
            title = state.title,
            body = state.message,
            isUrgent = state.isUrgent,
            onRepeatClick = viewModel::repeatLastSpeech
        )

        when (state.mode) {
            HomeCareMode.MEDICINE, HomeCareMode.MARKET -> {
                // Transparent camera window (SharedCameraHost renders behind it with 0ms lag)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                ) {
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

                PrimaryThumbButton(
                    text = if (state.isAnalyzingCloud) {
                        "Yapay Zekâ İnceliyor..."
                    } else if (state.mode == HomeCareMode.MEDICINE) {
                        "İlaç Kutusu & SKT Detaylı Oku"
                    } else {
                        "Ürün Tazeliği & Fiyatı Analiz Et"
                    },
                    icon = Icons.Default.AutoAwesome,
                    onClick = viewModel::analyzeWithCloudAi
                )
            }

            HomeCareMode.REMINDERS -> {
                var medName by rememberSaveable { mutableStateOf("") }
                var medDosage by rememberSaveable { mutableStateOf("Sabah 1 tablet, tok karnına") }
                var medHour by rememberSaveable { mutableStateOf("09") }
                var medMinute by rememberSaveable { mutableStateOf("00") }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .background(GozColors.PureBlack),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = medName,
                        onValueChange = { medName = it },
                        label = { Text("İlaç Adı") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = medDosage,
                        onValueChange = { medDosage = it },
                        label = { Text("Kullanım Talimatı") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = medHour,
                            onValueChange = { medHour = it.filter(Char::isDigit).take(2) },
                            label = { Text("Saat (00-23)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = medMinute,
                            onValueChange = { medMinute = it.filter(Char::isDigit).take(2) },
                            label = { Text("Dakika (00-59)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    PrimaryThumbButton(
                        text = "Sesli İlaç Hatırlatıcısı Ekle",
                        icon = Icons.Default.Alarm,
                        onClick = {
                            viewModel.addMedicationReminder(
                                name = medName,
                                dosage = medDosage,
                                hour = medHour.toIntOrNull() ?: 9,
                                minute = medMinute.toIntOrNull() ?: 0
                            )
                            medName = ""
                        }
                    )

                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(reminders, key = { it.id }) { rem ->
                            Surface(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(18.dp),
                                color = GozColors.SurfaceDark,
                                border = BorderStroke(1.dp, GozColors.BorderSubtle)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "${rem.name} — %02d:%02d".format(rem.hour, rem.minute),
                                            style = MaterialTheme.typography.titleMedium
                                        )
                                        Text(rem.dosageInstruction, style = MaterialTheme.typography.bodyMedium)
                                    }
                                    Switch(
                                        checked = rem.enabled,
                                        onCheckedChange = { viewModel.toggleMedication(rem) },
                                        modifier = Modifier.semantics {
                                            contentDescription = "${rem.name} hatırlatıcısını aç veya kapat"
                                        }
                                    )
                                    IconButton(
                                        onClick = { viewModel.deleteMedication(rem) },
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .semantics { contentDescription = "${rem.name} hatırlatıcısını sil" }
                                    ) {
                                        Icon(Icons.Default.Delete, contentDescription = null, tint = GozColors.AlertRed)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            HomeCareMode.LABELS -> {
                var labelTitle by rememberSaveable { mutableStateOf("") }
                var labelNote by rememberSaveable { mutableStateOf("") }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .background(GozColors.PureBlack),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = labelTitle,
                        onValueChange = { labelTitle = it },
                        label = { Text("Etiket Adı (Örn: Kimyon Kavanozu)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = labelNote,
                        onValueChange = { labelNote = it },
                        label = { Text("Sesli Okunacak Not") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    PrimaryThumbButton(
                        text = "NFC / QR Sesli Etiket Kaydet",
                        icon = Icons.Default.LocalOffer,
                        onClick = {
                            viewModel.saveVoiceLabel(
                                tagCode = state.lastDetectedBarcode,
                                title = labelTitle,
                                note = labelNote
                            )
                            labelTitle = ""
                            labelNote = ""
                        }
                    )

                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(labels, key = { it.tagCode }) { lbl ->
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { viewModel.readLabelAloud(lbl) },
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
                                        Text("${lbl.title} (${lbl.tagType})", style = MaterialTheme.typography.titleMedium)
                                        Text(lbl.spokenNote, style = MaterialTheme.typography.bodyMedium)
                                    }
                                    IconButton(
                                        onClick = { viewModel.deleteVoiceLabel(lbl) },
                                        modifier = Modifier
                                            .heightIn(min = 48.dp)
                                            .semantics { contentDescription = "${lbl.title} etiketini sil" }
                                    ) {
                                        Icon(Icons.Default.Delete, contentDescription = null, tint = GozColors.AlertRed)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun homeCareIcon(mode: HomeCareMode): ImageVector = when (mode) {
    HomeCareMode.MEDICINE -> Icons.Default.Medication
    HomeCareMode.MARKET -> Icons.Default.ShoppingCart
    HomeCareMode.LABELS -> Icons.Default.Nfc
    HomeCareMode.REMINDERS -> Icons.Default.Alarm
}
