package com.gozdostum.core.ai.offline

import android.graphics.Rect

data class DocumentAlignmentFeedback(
    val isAligned: Boolean,
    val guidanceTr: String
)

/**
 * Evaluates detected text bounding boxes against the camera viewport to give
 * blind users clear spoken alignment directions before capturing a document/receipt.
 */
object DocumentAlignmentAnalyzer {

    fun evaluate(
        textBounds: List<Rect>,
        frameWidth: Int,
        frameHeight: Int
    ): DocumentAlignmentFeedback {
        if (textBounds.isEmpty() || frameWidth <= 0 || frameHeight <= 0) {
            return DocumentAlignmentFeedback(
                isAligned = false,
                guidanceTr = "Belge görünmüyor, kamerayı sayfaya doğrultun"
            )
        }

        val minLeft = textBounds.minOf { it.left }.toFloat() / frameWidth
        val maxRight = textBounds.maxOf { it.right }.toFloat() / frameWidth
        val minTop = textBounds.minOf { it.top }.toFloat() / frameHeight
        val maxBottom = textBounds.maxOf { it.bottom }.toFloat() / frameHeight

        val widthCoverage = (maxRight - minLeft).coerceIn(0f, 1f)
        val heightCoverage = (maxBottom - minTop).coerceIn(0f, 1f)
        val centerX = (minLeft + maxRight) / 2f
        val centerY = (minTop + maxBottom) / 2f

        return when {
            minLeft < 0.03f && maxRight > 0.97f ->
                DocumentAlignmentFeedback(false, "Çok yakınsınız, kamerayı biraz uzaklaştırın")

            widthCoverage < 0.22f && heightCoverage < 0.22f ->
                DocumentAlignmentFeedback(false, "Metin çok küçük, kamerayı biraz yaklaştırın")

            centerX < 0.30f ->
                DocumentAlignmentFeedback(false, "Kamerayı biraz sola kaydırın")

            centerX > 0.70f ->
                DocumentAlignmentFeedback(false, "Kamerayı biraz sağa kaydırın")

            centerY < 0.25f ->
                DocumentAlignmentFeedback(false, "Kamerayı biraz yukarı kaldırın")

            centerY > 0.75f ->
                DocumentAlignmentFeedback(false, "Kamerayı biraz aşağı indirin")

            else ->
                DocumentAlignmentFeedback(true, "Belge hizalandı, okunuyor")
        }
    }
}
