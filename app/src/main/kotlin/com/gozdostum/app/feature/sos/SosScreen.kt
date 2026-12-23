package com.gozdostum.app.feature.sos

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.gozdostum.app.ui.components.LiveAnnouncementCard
import com.gozdostum.app.ui.components.PrimaryThumbButton
import com.gozdostum.app.ui.theme.GozColors

@Composable
fun SosScreen(
    viewModel: SosViewModel,
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val contacts by viewModel.contacts.collectAsStateWithLifecycle()

    var contactName by rememberSaveable { mutableStateOf("") }
    var contactPhone by rememberSaveable { mutableStateOf("") }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        LiveAnnouncementCard(
            title = state.statusTitle,
            body = state.statusMessage,
            isUrgent = state.isCountdownActive,
            onRepeatClick = viewModel::repeatLastSpeech
        )

        if (state.isCountdownActive) {
            PrimaryThumbButton(
                text = "SOS GÖNDERİMİNİ İPTAL ET (${state.countdownSeconds})",
                icon = Icons.Default.Cancel,
                containerColor = GozColors.SafeGreen,
                contentColor = GozColors.OnSafeGreen,
                onClick = viewModel::cancelSosCountdown
            )
        } else {
            PrimaryThumbButton(
                text = "ACİL DURUM SOS (KONUM + MESAJ)",
                icon = Icons.Default.Warning,
                containerColor = GozColors.AlertRed,
                contentColor = GozColors.OnAlertRed,
                onClick = viewModel::startSosCountdown
            )
        }

        PrimaryThumbButton(
            text = "Güvenilen Yakını / Gönüllüyü Ara",
            icon = Icons.Default.Call,
            containerColor = GozColors.AccentAmber,
            contentColor = GozColors.OnAmber,
            onClick = viewModel::callPrimaryOrVolunteer
        )

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            color = GozColors.SurfaceDark,
            border = BorderStroke(1.dp, GozColors.BorderSubtle)
        ) {
            Column(
                modifier = Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Güvenilen Yakın Ekle", style = MaterialTheme.typography.titleMedium)
                OutlinedTextField(
                    value = contactName,
                    onValueChange = { contactName = it },
                    label = { Text("Ad Soyad") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = contactPhone,
                    onValueChange = { contactPhone = it },
                    label = { Text("Telefon Numarası") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                PrimaryThumbButton(
                    text = "Acil Kişiyi Kaydet",
                    icon = Icons.Default.PersonAdd,
                    containerColor = GozColors.SurfaceElevated,
                    contentColor = GozColors.AccentAmber,
                    onClick = {
                        viewModel.addContact(contactName, contactPhone, "Güvenilen Yakın")
                        contactName = ""
                        contactPhone = ""
                    }
                )
            }
        }

        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(contacts, key = { it.id }) { contact ->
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
                            Text(contact.name, style = MaterialTheme.typography.titleMedium)
                            Text(contact.phoneNumber, style = MaterialTheme.typography.bodyMedium)
                        }
                        IconButton(
                            onClick = { viewModel.callContact(contact.phoneNumber, contact.name) },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .semantics { contentDescription = "${contact.name} kişisini ara" }
                        ) {
                            Icon(Icons.Default.Call, contentDescription = null, tint = GozColors.SafeGreen)
                        }
                        IconButton(
                            onClick = { viewModel.deleteContact(contact) },
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .semantics { contentDescription = "${contact.name} kişisini sil" }
                        ) {
                            Icon(Icons.Default.Delete, contentDescription = null, tint = GozColors.AlertRed)
                        }
                    }
                }
            }
        }
    }
}
