package com.gozdostum.app.feature.homecare

import android.app.NotificationManager
import android.content.Context
import android.speech.tts.TextToSpeech
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.gozdostum.app.GozDostumApp
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Calendar
import java.util.Locale
import java.util.UUID
import java.util.concurrent.TimeUnit

class MedicationReminderWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val name = inputData.getString(KEY_MED_NAME).orEmpty().ifBlank { "İlaç" }
        val instruction = inputData.getString(KEY_MED_INSTRUCTION).orEmpty()
        val id = inputData.getLong(KEY_MED_ID, System.currentTimeMillis()).toInt()
        val bodyText = instruction.ifBlank { "$name ilacınızı alma zamanı geldi." }

        val manager = applicationContext.getSystemService(NotificationManager::class.java)
        val notification = NotificationCompat.Builder(applicationContext, GozDostumApp.CHANNEL_MEDICATION)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("İlaç Vakti: $name")
            .setContentText(bodyText)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .build()

        runCatching { manager?.notify(id, notification) }
        speakReminderAloud("İlaç vakti! $name. $bodyText")
        return Result.success()
    }

    private suspend fun speakReminderAloud(spokenText: String) {
        val ready = CompletableDeferred<Boolean>()
        var tts: TextToSpeech? = null
        try {
            tts = TextToSpeech(applicationContext) { status ->
                ready.complete(status == TextToSpeech.SUCCESS)
            }
            val ok = withTimeoutOrNull(4000L) { ready.await() } ?: false
            if (ok) {
                tts.language = Locale.forLanguageTag("tr-TR")
                tts.speak(spokenText, TextToSpeech.QUEUE_FLUSH, null, UUID.randomUUID().toString())
                delay(4500L)
            }
        } catch (_: Throwable) {
            // Notification remains delivered even if TTS engine is busy
        } finally {
            runCatching {
                tts?.stop()
                tts?.shutdown()
            }
        }
    }

    companion object {
        const val KEY_MED_ID = "med_id"
        const val KEY_MED_NAME = "med_name"
        const val KEY_MED_INSTRUCTION = "med_instruction"

        fun scheduleDaily(
            context: Context,
            id: Long,
            name: String,
            instruction: String,
            hour: Int,
            minute: Int
        ) {
            val now = Calendar.getInstance()
            val target = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, hour.coerceIn(0, 23))
                set(Calendar.MINUTE, minute.coerceIn(0, 59))
                set(Calendar.SECOND, 0)
                if (before(now)) add(Calendar.DAY_OF_MONTH, 1)
            }
            val initialDelayMs = (target.timeInMillis - now.timeInMillis).coerceAtLeast(1000L)

            val data = Data.Builder()
                .putLong(KEY_MED_ID, id)
                .putString(KEY_MED_NAME, name)
                .putString(KEY_MED_INSTRUCTION, instruction)
                .build()

            val request = PeriodicWorkRequestBuilder<MedicationReminderWorker>(24, TimeUnit.HOURS)
                .setInitialDelay(initialDelayMs, TimeUnit.MILLISECONDS)
                .setInputData(data)
                .build()

            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                "med_reminder_$id",
                ExistingPeriodicWorkPolicy.UPDATE,
                request
            )
        }

        fun cancel(context: Context, id: Long) {
            WorkManager.getInstance(context).cancelUniqueWork("med_reminder_$id")
        }
    }
}
