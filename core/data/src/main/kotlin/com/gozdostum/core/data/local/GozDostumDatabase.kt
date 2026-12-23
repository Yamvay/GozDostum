package com.gozdostum.core.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import com.gozdostum.core.data.local.dao.AccessibilityPinDao
import com.gozdostum.core.data.local.dao.EmergencyContactDao
import com.gozdostum.core.data.local.dao.MedicationDao
import com.gozdostum.core.data.local.dao.VoiceLabelDao
import com.gozdostum.core.data.local.entity.AccessibilityPinEntity
import com.gozdostum.core.data.local.entity.EmergencyContactEntity
import com.gozdostum.core.data.local.entity.MedicationReminderEntity
import com.gozdostum.core.data.local.entity.VoiceLabelEntity

@Database(
    entities = [
        MedicationReminderEntity::class,
        VoiceLabelEntity::class,
        EmergencyContactEntity::class,
        AccessibilityPinEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class GozDostumDatabase : RoomDatabase() {
    abstract fun medicationDao(): MedicationDao
    abstract fun voiceLabelDao(): VoiceLabelDao
    abstract fun emergencyContactDao(): EmergencyContactDao
    abstract fun accessibilityPinDao(): AccessibilityPinDao
}
