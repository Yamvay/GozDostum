package com.gozdostum.core.ai.offline

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import javax.inject.Inject
import javax.inject.Singleton

data class ColorSample(
    val turkishName: String,
    val hue: Float,
    val saturation: Float,
    val value: Float,
    val hex: String
)

data class LightReading(
    val lux: Float,
    val descriptionTr: String,
    val shouldEnableTorch: Boolean
)

/**
 * Pure HSV-based Turkish color classifier + Android ambient light sensor monitor.
 * Works 100% offline in < 5ms.
 */
object ColorClassifier {

    fun classifyRgb(r: Int, g: Int, b: Int): ColorSample {
        val hsv = FloatArray(3)
        Color.RGBToHSV(r.coerceIn(0, 255), g.coerceIn(0, 255), b.coerceIn(0, 255), hsv)
        val hue = hsv[0]
        val sat = hsv[1]
        val value = hsv[2]
        val name = classifyHsv(hue, sat, value)
        val hex = String.format("#%02X%02X%02X", r.coerceIn(0, 255), g.coerceIn(0, 255), b.coerceIn(0, 255))
        return ColorSample(name, hue, sat, value, hex)
    }

    fun classifyHsv(hue: Float, sat: Float, value: Float): String {
        if (value < 0.14f) return "Siyah"
        if (sat < 0.14f) {
            return when {
                value > 0.85f -> "Beyaz"
                value > 0.60f -> "Açık Gri"
                value > 0.32f -> "Gri"
                else -> "Koyu Gri"
            }
        }
        val shade = when {
            value < 0.38f -> "Koyu "
            value > 0.82f && sat < 0.48f -> "Açık "
            else -> ""
        }
        val base = when {
            hue < 12f || hue >= 345f -> if (value < 0.45f) "Bordo" else "Kırmızı"
            hue < 38f -> if (value < 0.55f) "Kahverengi" else "Turuncu"
            hue < 65f -> if (sat < 0.35f && value > 0.78f) "Krem" else "Sarı"
            hue < 160f -> "Yeşil"
            hue < 195f -> "Turkuaz"
            hue < 250f -> if (value < 0.40f) "Lacivert" else "Mavi"
            hue < 295f -> "Mor"
            else -> "Pembe"
        }
        return if (base in setOf("Bordo", "Kahverengi", "Krem", "Lacivert")) base else "$shade$base"
    }

    fun sampleCenterBitmap(bitmap: Bitmap): ColorSample {
        val cx = bitmap.width / 2
        val cy = bitmap.height / 2
        val radius = (minOf(bitmap.width, bitmap.height) / 10).coerceAtLeast(4)
        var rSum = 0L
        var gSum = 0L
        var bSum = 0L
        var count = 0L

        val startX = (cx - radius).coerceAtLeast(0)
        val endX = (cx + radius).coerceAtMost(bitmap.width - 1)
        val startY = (cy - radius).coerceAtLeast(0)
        val endY = (cy + radius).coerceAtMost(bitmap.height - 1)

        var y = startY
        while (y <= endY) {
            var x = startX
            while (x <= endX) {
                val pixel = bitmap.getPixel(x, y)
                rSum += Color.red(pixel)
                gSum += Color.green(pixel)
                bSum += Color.blue(pixel)
                count++
                x += 2
            }
            y += 2
        }

        if (count == 0L) return ColorSample("Belirsiz", 0f, 0f, 0f, "#000000")
        return classifyRgb((rSum / count).toInt(), (gSum / count).toInt(), (bSum / count).toInt())
    }
}

@Singleton
class AmbientLightMonitor @Inject constructor(
    @ApplicationContext private val context: Context
) {
    fun observeLight(): Flow<LightReading> = callbackFlow {
        val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        val lightSensor = sensorManager.getDefaultSensor(Sensor.TYPE_LIGHT)

        if (lightSensor == null) {
            trySend(LightReading(-1f, "Işık sensörü bu cihazda bulunamadı", false))
            close()
            return@callbackFlow
        }

        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                val lux = event.values.firstOrNull() ?: return
                val desc = when {
                    lux < 10f -> "Ortam çok karanlık (${lux.toInt()} lüks)"
                    lux < 50f -> "Ortam loş (${lux.toInt()} lüks)"
                    lux < 300f -> "Normal kapalı alan ışığı (${lux.toInt()} lüks)"
                    lux < 1500f -> "Aydınlık ortam (${lux.toInt()} lüks)"
                    else -> "Çok parlak gün ışığı (${lux.toInt()} lüks)"
                }
                trySend(LightReading(lux, desc, shouldEnableTorch = lux < 15f))
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }

        sensorManager.registerListener(listener, lightSensor, SensorManager.SENSOR_DELAY_NORMAL)
        awaitClose { sensorManager.unregisterListener(listener) }
    }
}
