package com.gozdostum.app

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import dagger.hilt.android.HiltAndroidApp

@HiltAndroidApp
class GozDostumApp : Application() {

    override fun onCreate() {
        super.onCreate()
        createNotificationChannels()
    }

    private fun createNotificationChannels() {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        val medChannel = NotificationChannel(
            CHANNEL_MEDICATION,
            "İlaç Hatırlatıcıları",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "GözDostum sesli ilaç zamanı bildirimleri"
            enableVibration(true)
        }
        val sosChannel = NotificationChannel(
            CHANNEL_SOS,
            "Acil Durum (SOS)",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "GözDostum acil durum uyarıları"
            enableVibration(true)
        }
        manager.createNotificationChannel(medChannel)
        manager.createNotificationChannel(sosChannel)
    }

    companion object {
        const val CHANNEL_MEDICATION = "gozdostum_medication"
        const val CHANNEL_SOS = "gozdostum_sos"
    }
}
