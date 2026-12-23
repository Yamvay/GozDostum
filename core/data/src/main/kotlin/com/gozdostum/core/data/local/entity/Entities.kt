package com.gozdostum.core.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "medication_reminders")
data class MedicationReminderEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val dosageInstruction: String,
    val expiryDate: String = "",
    val barcode: String = "",
    val hour: Int = 9,
    val minute: Int = 0,
    val enabled: Boolean = true,
    val createdAtMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "voice_labels")
data class VoiceLabelEntity(
    @PrimaryKey val tagCode: String,
    val tagType: String, // "NFC" or "QR"
    val title: String,
    val spokenNote: String,
    val category: String = "Ev",
    val updatedAtMs: Long = System.currentTimeMillis()
)

@Entity(tableName = "emergency_contacts")
data class EmergencyContactEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val phoneNumber: String,
    val relationship: String = "Yakınım",
    val isPrimary: Boolean = false
)

@Entity(tableName = "accessibility_pins")
data class AccessibilityPinEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val latitude: Double,
    val longitude: Double,
    val category: String, // BOZUK_KALDIRIM, SESLI_ISIK, RAMPA, ERISILEBILIR_MEKAN
    val title: String,
    val description: String,
    val createdAtMs: Long = System.currentTimeMillis()
)
