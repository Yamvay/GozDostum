package com.gozdostum.core.data.local.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.gozdostum.core.data.local.entity.AccessibilityPinEntity
import com.gozdostum.core.data.local.entity.EmergencyContactEntity
import com.gozdostum.core.data.local.entity.MedicationReminderEntity
import com.gozdostum.core.data.local.entity.VoiceLabelEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface MedicationDao {
    @Query("SELECT * FROM medication_reminders ORDER BY hour ASC, minute ASC")
    fun observeAll(): Flow<List<MedicationReminderEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: MedicationReminderEntity): Long

    @Query("UPDATE medication_reminders SET enabled = :enabled WHERE id = :id")
    suspend fun setEnabled(id: Long, enabled: Boolean)

    @Delete
    suspend fun delete(entity: MedicationReminderEntity)
}

@Dao
interface VoiceLabelDao {
    @Query("SELECT * FROM voice_labels ORDER BY updatedAtMs DESC")
    fun observeAll(): Flow<List<VoiceLabelEntity>>

    @Query("SELECT * FROM voice_labels WHERE tagCode = :tagCode LIMIT 1")
    suspend fun findByCode(tagCode: String): VoiceLabelEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: VoiceLabelEntity)

    @Delete
    suspend fun delete(entity: VoiceLabelEntity)
}

@Dao
interface EmergencyContactDao {
    @Query("SELECT * FROM emergency_contacts ORDER BY isPrimary DESC, name ASC")
    fun observeAll(): Flow<List<EmergencyContactEntity>>

    @Query("SELECT * FROM emergency_contacts ORDER BY isPrimary DESC, id ASC LIMIT 1")
    suspend fun getPrimary(): EmergencyContactEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: EmergencyContactEntity): Long

    @Delete
    suspend fun delete(entity: EmergencyContactEntity)
}

@Dao
interface AccessibilityPinDao {
    @Query("SELECT * FROM accessibility_pins ORDER BY createdAtMs DESC")
    fun observeAll(): Flow<List<AccessibilityPinEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: AccessibilityPinEntity): Long

    @Delete
    suspend fun delete(entity: AccessibilityPinEntity)
}
