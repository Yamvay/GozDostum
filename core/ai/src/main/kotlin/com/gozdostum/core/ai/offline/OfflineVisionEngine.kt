package com.gozdostum.core.ai.offline

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.ImageFormat
import android.graphics.Matrix
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.YuvImage
import androidx.annotation.OptIn
import androidx.camera.core.ExperimentalGetImage
import androidx.camera.core.ImageProxy
import com.google.mlkit.vision.barcode.BarcodeScanning
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.label.ImageLabeling
import com.google.mlkit.vision.label.defaults.ImageLabelerOptions
import com.google.mlkit.vision.objects.ObjectDetection
import com.google.mlkit.vision.objects.defaults.ObjectDetectorOptions
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import com.gozdostum.core.common.TurkishTextAnalyzer
import kotlinx.coroutines.tasks.await
import java.io.ByteArrayOutputStream
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs

data class OcrResult(
    val fullText: String,
    val alignment: DocumentAlignmentFeedback,
    val detectedExpiry: String?,
    val detectedPrices: List<String>,
    val detectedBusLines: List<String>,
    val detectedBanknote: TurkishTextAnalyzer.BanknoteMatch?
)

data class BarcodeResult(
    val rawValue: String,
    val displayValue: String,
    val formatName: String,
    val isTurkishMedicineQr: Boolean
)

enum class ObstacleDirection(val labelTr: String) {
    LEFT("Sol önde"),
    CENTER("Tam önünde"),
    RIGHT("Sağ önde")
}

enum class ObstacleSeverity { NONE, CAUTION, URGENT }

data class ObstacleAlert(
    val labelTr: String,
    val direction: ObstacleDirection,
    val severity: ObstacleSeverity,
    val areaRatio: Float,
    val boundingBox: Rect,
    val normalizedBox: RectF
)

/**
 * Layer 1 On-Device AI Engine:
 * Runs 100% offline with zero API keys using Google ML Kit
 * (Text, Barcode/QR, Object Detection, Image Labeling) + ColorClassifier + Edge Proximity.
 */
@Singleton
class OfflineVisionEngine @Inject constructor() {

    private val textRecognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    private val barcodeScanner = BarcodeScanning.getClient()
    private val imageLabeler = ImageLabeling.getClient(
        ImageLabelerOptions.Builder()
            .setConfidenceThreshold(0.55f)
            .build()
    )
    private val objectDetector = ObjectDetection.getClient(
        ObjectDetectorOptions.Builder()
            .setDetectorMode(ObjectDetectorOptions.STREAM_MODE)
            .enableMultipleObjects()
            .enableClassification()
            .build()
    )

    suspend fun recognizeText(bitmap: Bitmap, includeColorForBanknote: Boolean = false): OcrResult {
        val image = InputImage.fromBitmap(bitmap, 0)
        val visionText = textRecognizer.process(image).await()
        val text = visionText.text.trim()
        val boxes = visionText.textBlocks.mapNotNull { it.boundingBox }
        val alignment = DocumentAlignmentAnalyzer.evaluate(boxes, bitmap.width, bitmap.height)
        val hue = if (includeColorForBanknote) ColorClassifier.sampleCenterBitmap(bitmap).hue else null
        return OcrResult(
            fullText = text,
            alignment = alignment,
            detectedExpiry = TurkishTextAnalyzer.extractExpiryDate(text),
            detectedPrices = TurkishTextAnalyzer.extractPrices(text),
            detectedBusLines = TurkishTextAnalyzer.extractBusLines(text),
            detectedBanknote = TurkishTextAnalyzer.detectTurkishBanknote(text, hue)
        )
    }

    suspend fun scanBarcodes(bitmap: Bitmap): List<BarcodeResult> {
        val image = InputImage.fromBitmap(bitmap, 0)
        val barcodes = barcodeScanner.process(image).await()
        return barcodes.mapNotNull { barcode ->
            val raw = barcode.rawValue ?: return@mapNotNull null
            val isItsMedicine = barcode.format == Barcode.FORMAT_DATA_MATRIX &&
                (raw.contains("0108699") || raw.startsWith("01"))
            BarcodeResult(
                rawValue = raw,
                displayValue = barcode.displayValue ?: raw,
                formatName = formatLabel(barcode.format),
                isTurkishMedicineQr = isItsMedicine
            )
        }
    }

    /**
     * API-key-free On-Device AI Scene Describer:
     * Combines ML Kit Image Labeling, Object Detection, OCR, and Color Analysis
     * to produce a natural Turkish description directly on the phone.
     */
    suspend fun describeSceneOffline(bitmap: Bitmap): String {
        val image = InputImage.fromBitmap(bitmap, 0)
        val labels = runCatching { imageLabeler.process(image).await() }.getOrDefault(emptyList())
        val objects = runCatching { detectObstacles(bitmap) }.getOrDefault(emptyList())
        val ocr = runCatching { recognizeText(bitmap) }.getOrNull()
        val color = ColorClassifier.sampleCenterBitmap(bitmap)

        val translatedLabels = labels
            .sortedByDescending { it.confidence }
            .map { translateLabelToTurkish(it.text) }
            .distinct()
            .take(4)

        val parts = mutableListOf<String>()

        val urgent = objects.firstOrNull { it.severity == ObstacleSeverity.URGENT }
        if (urgent != null) {
            parts += "Dikkat, ${urgent.direction.labelTr.lowercase()} çok yakın ${urgent.labelTr} var."
        }

        if (translatedLabels.isNotEmpty()) {
            parts += "Önünüzde ${translatedLabels.joinToString(", ")} görünüyor."
        } else if (objects.isNotEmpty()) {
            val top = objects.first()
            parts += "${top.direction.labelTr} ${top.labelTr} algılandı."
        } else {
            parts += "Merkezde ağırlıklı olarak ${color.turkishName.lowercase()} tonları var."
        }

        if (ocr != null && ocr.fullText.length >= 5) {
            parts += "Görünen yazı: ${ocr.fullText.take(180)}."
        }

        return parts.joinToString(" ")
    }

    /**
     * Hybrid Obstacle Radar:
     * Uses ML Kit Object Detection + Image Labeling + lower-center edge/contrast density
     * so close obstacles, walls, curbs, and furniture are reliably detected.
     */
    suspend fun detectObstacles(bitmap: Bitmap): List<ObstacleAlert> {
        val image = InputImage.fromBitmap(bitmap, 0)
        val objects = runCatching { objectDetector.process(image).await() }.getOrDefault(emptyList())
        val labels = runCatching { imageLabeler.process(image).await() }.getOrDefault(emptyList())
        val w = bitmap.width.coerceAtLeast(1)
        val h = bitmap.height.coerceAtLeast(1)
        val frameArea = (w * h).toFloat()

        val mlAlerts = objects.map { obj ->
            val box = obj.boundingBox
            val areaRatio = ((box.width() * box.height()).toFloat() / frameArea).coerceIn(0f, 1f)
            val centerX = box.exactCenterX() / w
            val direction = when {
                centerX < 0.36f -> ObstacleDirection.LEFT
                centerX > 0.64f -> ObstacleDirection.RIGHT
                else -> ObstacleDirection.CENTER
            }
            val severity = when {
                areaRatio >= 0.16f -> ObstacleSeverity.URGENT
                areaRatio >= 0.045f -> ObstacleSeverity.CAUTION
                else -> ObstacleSeverity.NONE
            }
            val rawLabel = obj.labels.firstOrNull()?.text
            val fallbackLabel = labels.firstOrNull()?.text?.let { translateLabelToTurkish(it) }
            val trLabel = translateMlKitCategory(rawLabel, fallbackLabel)
            ObstacleAlert(
                labelTr = trLabel,
                direction = direction,
                severity = severity,
                areaRatio = areaRatio,
                boundingBox = box,
                normalizedBox = RectF(
                    (box.left.toFloat() / w).coerceIn(0f, 1f),
                    (box.top.toFloat() / h).coerceIn(0f, 1f),
                    (box.right.toFloat() / w).coerceIn(0f, 1f),
                    (box.bottom.toFloat() / h).coerceIn(0f, 1f)
                )
            )
        }.sortedByDescending { it.areaRatio }

        if (mlAlerts.any { it.severity != ObstacleSeverity.NONE }) {
            return mlAlerts
        }

        // Fallback structural proximity check for stairs/walls/curbs that generic object detectors miss
        val edgeAlert = detectStructuralProximity(bitmap, labels.firstOrNull()?.text)
        return if (edgeAlert != null) listOf(edgeAlert) else mlAlerts
    }

    private fun detectStructuralProximity(bitmap: Bitmap, topLabel: String?): ObstacleAlert? {
        val w = bitmap.width
        val h = bitmap.height
        if (w < 32 || h < 32) return null

        // Compare left, center, right lower-mid bands for strong structural edges / abrupt contrast
        val bandScores = FloatArray(3)
        val bandWidth = w / 3
        val startY = (h * 0.45f).toInt()
        val endY = (h * 0.88f).toInt()

        for (band in 0..2) {
            val startX = band * bandWidth + 4
            val endX = ((band + 1) * bandWidth - 4).coerceAtMost(w - 5)
            var edgeSum = 0L
            var samples = 0L
            var y = startY
            while (y < endY) {
                var x = startX
                while (x < endX) {
                    val c1 = bitmap.getPixel(x, y)
                    val c2 = bitmap.getPixel(x + 4, y + 4)
                    val lum1 = (Color.red(c1) * 30 + Color.green(c1) * 59 + Color.blue(c1) * 11) / 100
                    val lum2 = (Color.red(c2) * 30 + Color.green(c2) * 59 + Color.blue(c2) * 11) / 100
                    val diff = abs(lum1 - lum2)
                    if (diff > 28) edgeSum++
                    samples++
                    x += 8
                }
                y += 8
            }
            bandScores[band] = if (samples > 0) edgeSum.toFloat() / samples else 0f
        }

        val maxBand = bandScores.indices.maxByOrNull { bandScores[it] } ?: return null
        val maxScore = bandScores[maxBand]
        if (maxScore < 0.14f) return null

        val direction = when (maxBand) {
            0 -> ObstacleDirection.LEFT
            2 -> ObstacleDirection.RIGHT
            else -> ObstacleDirection.CENTER
        }
        val severity = if (maxScore >= 0.28f) ObstacleSeverity.URGENT else ObstacleSeverity.CAUTION
        val left = maxBand * bandWidth
        val right = ((maxBand + 1) * bandWidth).coerceAtMost(w)
        val rect = Rect(left, startY, right, endY)
        val normRect = RectF(
            left.toFloat() / w,
            startY.toFloat() / h,
            right.toFloat() / w,
            endY.toFloat() / h
        )
        val label = topLabel?.let { translateLabelToTurkish(it) } ?: "yapı veya basamak/engel"
        return ObstacleAlert(
            labelTr = label,
            direction = direction,
            severity = severity,
            areaRatio = maxScore.coerceIn(0f, 1f),
            boundingBox = rect,
            normalizedBox = normRect
        )
    }

    fun analyzeColor(bitmap: Bitmap): ColorSample = ColorClassifier.sampleCenterBitmap(bitmap)

    fun bitmapToJpegBytes(bitmap: Bitmap, maxDimension: Int = 768, quality: Int = 78): ByteArray {
        val scaled = scaleBitmapIfNeeded(bitmap, maxDimension)
        val out = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.JPEG, quality, out)
        if (scaled !== bitmap) scaled.recycle()
        return out.toByteArray()
    }

    @OptIn(ExperimentalGetImage::class)
    fun imageProxyToBitmap(imageProxy: ImageProxy): Bitmap? {
        val mediaImage = imageProxy.image ?: return null
        val yBuffer = mediaImage.planes[0].buffer
        val uBuffer = mediaImage.planes[1].buffer
        val vBuffer = mediaImage.planes[2].buffer

        val ySize = yBuffer.remaining()
        val uSize = uBuffer.remaining()
        val vSize = vBuffer.remaining()

        val nv21 = ByteArray(ySize + uSize + vSize)
        yBuffer.get(nv21, 0, ySize)
        vBuffer.get(nv21, ySize, vSize)
        uBuffer.get(nv21, ySize + vSize, uSize)

        val yuvImage = YuvImage(nv21, ImageFormat.NV21, mediaImage.width, mediaImage.height, null)
        val out = ByteArrayOutputStream()
        yuvImage.compressToJpeg(Rect(0, 0, mediaImage.width, mediaImage.height), 80, out)
        val raw = BitmapFactory.decodeByteArray(out.toByteArray(), 0, out.size()) ?: return null

        val rotation = imageProxy.imageInfo.rotationDegrees
        if (rotation == 0) return raw
        val matrix = Matrix().apply { postRotate(rotation.toFloat()) }
        val rotated = Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, matrix, true)
        raw.recycle()
        return rotated
    }

    private fun scaleBitmapIfNeeded(bitmap: Bitmap, maxDim: Int): Bitmap {
        val maxSide = maxOf(bitmap.width, bitmap.height)
        if (maxSide <= maxDim) return bitmap
        val ratio = maxDim.toFloat() / maxSide.toFloat()
        val newW = (bitmap.width * ratio).toInt().coerceAtLeast(1)
        val newH = (bitmap.height * ratio).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, newW, newH, true)
    }

    private fun formatLabel(format: Int): String = when (format) {
        Barcode.FORMAT_QR_CODE -> "QR Kod"
        Barcode.FORMAT_DATA_MATRIX -> "İlaç Karekod (DataMatrix)"
        Barcode.FORMAT_EAN_13, Barcode.FORMAT_EAN_8 -> "Ürün Barkodu"
        Barcode.FORMAT_UPC_A, Barcode.FORMAT_UPC_E -> "UPC Barkodu"
        else -> "Barkod"
    }

    private fun translateMlKitCategory(category: String?, fallback: String?): String = when (category?.lowercase()) {
        "fashion good" -> "giysi veya çanta"
        "food" -> "yiyecek veya içecek"
        "home good" -> "ev eşyası veya mobilya"
        "place" -> "yapı veya duvar"
        "plant" -> "bitki veya ağaç dalı"
        else -> fallback ?: "engel veya nesne"
    }

    private fun translateLabelToTurkish(label: String): String = when (label.lowercase()) {
        "table", "desk" -> "masa"
        "chair", "couch", "sofa", "furniture" -> "koltuk veya sandalye"
        "bed" -> "yatak"
        "door", "window" -> "kapı veya pencere"
        "stairs", "staircase" -> "merdiven"
        "person", "human", "face", "hand" -> "kişi"
        "car", "vehicle", "bus", "truck", "bicycle", "motorcycle" -> "araç"
        "road", "street", "sidewalk", "asphalt" -> "yol veya kaldırım"
        "tree", "plant", "flower", "grass" -> "ağaç veya bitki"
        "building", "architecture", "wall", "floor" -> "bina veya duvar"
        "food", "dish", "meal", "fruit", "vegetable", "bread" -> "yiyecek"
        "bottle", "cup", "mug", "glass", "drink" -> "şişe veya bardak"
        "computer", "laptop", "keyboard", "monitor", "screen", "television" -> "bilgisayar veya ekran"
        "phone", "mobile phone", "electronics" -> "elektronik cihaz"
        "book", "paper", "document", "newspaper", "magazine" -> "kitap veya belge"
        "bag", "backpack", "handbag" -> "çanta"
        "key" -> "anahtar"
        "glasses" -> "gözlük"
        "medicine", "pill", "box", "packaging" -> "kutu veya paket"
        "sky", "cloud" -> "gökyüzü"
        "dog", "cat", "bird", "animal" -> "hayvan"
        "lamp", "light" -> "lamba veya ışık"
        else -> label.lowercase()
    }
}
