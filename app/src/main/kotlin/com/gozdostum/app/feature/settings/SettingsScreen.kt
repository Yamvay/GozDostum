package com.gozdostum.app.feature.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Key
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.gozdostum.app.ui.components.PrimaryThumbButton
import com.gozdostum.app.ui.theme.GozColors
import com.gozdostum.core.data.security.UserSettings

@Composable
fun SettingsScreen(
    settings: UserSettings,
    onSaveApiKey: (String) -> Unit,
    onSaveBrokerUrl: (String) -> Unit,
    onSpeechRateChange: (Float) -> Unit,
    onHapticsToggle: (Boolean) -> Unit,
    onAutoTorchToggle: (Boolean) -> Unit,
    onVolumeSosToggle: (Boolean) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    var apiKeyInput by rememberSaveable { mutableStateOf("") }
    var brokerInput by rememberSaveable(settings.brokerUrl) { mutableStateOf(settings.brokerUrl) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        PrimaryThumbButton(
            text = "Ayarları Kapat ve Geri Dön",
            icon = Icons.AutoMirrored.Filled.ArrowBack,
            containerColor = GozColors.SurfaceElevated,
            contentColor = GozColors.AccentAmber,
            onClick = onClose
        )

        Text(
            text = "Erişilebilirlik Tercihleri",
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.semantics { heading() }
        )

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            color = GozColors.SurfaceDark,
            border = BorderStroke(1.dp, GozColors.BorderSubtle)
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Konuşma Hızı: ${"%.2f".format(settings.speechRate)}x", style = MaterialTheme.typography.titleMedium)
                Slider(
                    value = settings.speechRate,
                    onValueChange = onSpeechRateChange,
                    valueRange = 0.7f..1.8f,
                    modifier = Modifier.semantics { contentDescription = "Konuşma hızı ayarı" }
                )

                SettingToggleRow(
                    title = "Desenli Titreşim (Haptic Dil)",
                    checked = settings.hapticsEnabled,
                    onCheckedChange = onHapticsToggle
                )
                SettingToggleRow(
                    title = "Karanlıkta Otomatik Flaş",
                    checked = settings.autoTorchOnDark,
                    onCheckedChange = onAutoTorchToggle
                )
                SettingToggleRow(
                    title = "Gizli SOS (Ses Kısma 3× Basış)",
                    checked = settings.volumeSosEnabled,
                    onCheckedChange = onVolumeSosToggle
                )
            }
        }

        Text(
            text = "Bulut Yapay Zekâ (Android Keystore Şifreli)",
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.semantics { heading() }
        )

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            color = GozColors.SurfaceDark,
            border = BorderStroke(1.dp, GozColors.BorderStrong)
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = if (settings.hasCloudCredential) {
                        "Durum: Şifreli Bulut AI bağlantısı yapılandırıldı (${settings.liveModelName} & ${settings.multimodalModelName})"
                    } else {
                        "Durum: Çevrimdışı Mod (ML Kit OCR, Barkod, Renk, Engel, İlaç ve SOS tamamen aktif). Canlı sesli Gemini için anahtar veya Broker URL ekleyin."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (settings.hasCloudCredential) GozColors.SafeGreen else GozColors.AccentAmber
                )

                OutlinedTextField(
                    value = apiKeyInput,
                    onValueChange = { apiKeyInput = it },
                    label = { Text("Gemini API Anahtarı (Cihazda AES-256 Şifreli)") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                PrimaryThumbButton(
                    text = "API Anahtarını Şifreli Kaydet",
                    icon = Icons.Default.Key,
                    onClick = {
                        onSaveApiKey(apiKeyInput)
                        apiKeyInput = ""
                    }
                )

                OutlinedTextField(
                    value = brokerInput,
                    onValueChange = { brokerInput = it },
                    label = { Text("Opsiyonel: Ephemeral Token Broker HTTPS URL") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                PrimaryThumbButton(
                    text = "Token Broker URL Kaydet",
                    icon = Icons.Default.CheckCircle,
                    containerColor = GozColors.SurfaceElevated,
                    contentColor = GozColors.HighContrastWhite,
                    onClick = { onSaveBrokerUrl(brokerInput) }
                )
            }
        }
    }
}

@Composable
private fun SettingToggleRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.weight(1f)
        )
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.semantics { contentDescription = title }
        )
    }
}
