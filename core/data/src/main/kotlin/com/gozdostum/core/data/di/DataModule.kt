package com.gozdostum.core.data.di

import android.content.Context
import androidx.room.Room
import com.gozdostum.core.data.local.GozDostumDatabase
import com.gozdostum.core.data.local.dao.AccessibilityPinDao
import com.gozdostum.core.data.local.dao.EmergencyContactDao
import com.gozdostum.core.data.local.dao.MedicationDao
import com.gozdostum.core.data.local.dao.VoiceLabelDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DataModule {

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): GozDostumDatabase =
        Room.databaseBuilder(
            context,
            GozDostumDatabase::class.java,
            "gozdostum.db"
        ).fallbackToDestructiveMigration(dropAllTables = true).build()

    @Provides
    fun provideMedicationDao(db: GozDostumDatabase): MedicationDao = db.medicationDao()

    @Provides
    fun provideVoiceLabelDao(db: GozDostumDatabase): VoiceLabelDao = db.voiceLabelDao()

    @Provides
    fun provideEmergencyContactDao(db: GozDostumDatabase): EmergencyContactDao = db.emergencyContactDao()

    @Provides
    fun provideAccessibilityPinDao(db: GozDostumDatabase): AccessibilityPinDao = db.accessibilityPinDao()
}
