package com.gozdostum.core.common

import java.util.Locale

/**
 * Pure Kotlin Turkish text analysis helpers for offline OCR post-processing:
 * - Turkish Lira banknote detection hints
 * - Expiry date (SKT/STT/EXP) extraction
 * - Bus line number extraction
 * - Text similarity debounce check
 */
object TurkishTextAnalyzer {

    private val trLocale = Locale.forLanguageTag("tr-TR")

    private val expiryRegex = Regex(
        """(?i)(?:skt|stt|exp|son\s*kullanma|tett|ü\.t\.?\s*-\s*s\.k\.t\.?)?[:\s.-]*((?:0?[1-9]|[12]\d|3[01])[./-](?:0?[1-9]|1[0-2])[./-](?:20\d{2}|\d{2})|(?:0?[1-9]|1[0-2])[./-](?:20\d{2}))"""
    )

    private val priceRegex = Regex(
        """(\d{1,4}(?:[.,]\d{1,2})?)\s*(?:₺|TL|tl|TRY|lira)"""
    )

    private val busLineRegex = Regex(
        """\b([1-9]\d{0,2}[A-ZÇĞİÖŞÜ]?|M\d{1,2}|E-\d{1,2}|KM\d{1,2}|MR\d{1,2}|BN\d{1,2})\b"""
    )

    private val validBanknotes = setOf(5, 10, 20, 50, 100, 200)

    data class BanknoteMatch(
        val valueTl: Int,
        val confidence: Float,
        val reason: String
    )

    fun extractExpiryDate(rawText: String): String? {
        if (rawText.isBlank()) return null
        val labeled = Regex(
            """(?i)(?:skt|stt|exp|son\s*kullanma|tett)[:\s.-]*((?:0?[1-9]|[12]\d|3[01])[./-](?:0?[1-9]|1[0-2])[./-](?:20\d{2}|\d{2})|(?:0?[1-9]|1[0-2])[./-](?:20\d{2}))"""
        ).find(rawText)
        if (labeled != null) return labeled.groupValues[1]
        return expiryRegex.find(rawText)?.groupValues?.getOrNull(1)
    }

    fun extractPrices(rawText: String): List<String> {
        if (rawText.isBlank()) return emptyList()
        return priceRegex.findAll(rawText)
            .map { "${it.groupValues[1]} TL" }
            .distinct()
            .toList()
    }

    fun extractBusLines(rawText: String): List<String> {
        if (rawText.isBlank()) return emptyList()
        return busLineRegex.findAll(rawText.uppercase(trLocale))
            .map { it.groupValues[1] }
            .filter { token ->
                val numPart = token.filter { it.isDigit() }.toIntOrNull() ?: 0
                numPart in 1..999
            }
            .distinct()
            .take(5)
            .toList()
    }

    /**
     * Combines OCR clues (TCMB / TÜRK LİRASI / denomination numbers) with dominant HSV hue
     * for offline Turkish Lira banknote verification.
     */
    fun detectTurkishBanknote(ocrText: String, dominantHue: Float? = null): BanknoteMatch? {
        val normalized = ocrText.uppercase(trLocale)
        val hasCurrencyCue = normalized.contains("TÜRK LİRASI") ||
            normalized.contains("TURK LIRASI") ||
            normalized.contains("MERKEZ BANKASI") ||
            normalized.contains("TCMB") ||
            normalized.contains("LİRA") ||
            normalized.contains("LIRA")

        val foundNumbers = Regex("""\b(200|100|50|20|10|5)\b""")
            .findAll(normalized)
            .mapNotNull { it.groupValues[1].toIntOrNull() }
            .filter { it in validBanknotes }
            .groupingBy { it }
            .eachCount()

        val topDenom = foundNumbers.maxByOrNull { it.value }?.key ?: return null

        val colorMatches = dominantHue?.let { hueMatchesBanknote(topDenom, it) } ?: false

        return when {
            hasCurrencyCue && colorMatches -> BanknoteMatch(topDenom, 0.96f, "Yazı ve renk eşleşti")
            hasCurrencyCue -> BanknoteMatch(topDenom, 0.88f, "TCMB/Türk Lirası metni doğrulandı")
            (foundNumbers[topDenom] ?: 0) >= 2 && colorMatches -> BanknoteMatch(topDenom, 0.80f, "Çift rakam ve banknot rengi eşleşti")
            else -> null
        }
    }

    private fun hueMatchesBanknote(denom: Int, hue: Float): Boolean = when (denom) {
        5 -> hue in 15f..55f || hue in 270f..335f   // Mor / açık kahve (eski/yeni 5 TL)
        10 -> hue in 330f..360f || hue in 0f..20f   // Kırmızı / pembe
        20 -> hue in 75f..165f                      // Yeşil
        50 -> hue in 15f..50f                       // Turuncu
        100 -> hue in 180f..255f                    // Mavi
        200 -> hue in 250f..335f || hue in 15f..45f // Mor / lila
        else -> false
    }

    /**
     * Normalized Jaccard token similarity to prevent TalkBack/TTS from repeating
     * nearly identical OCR frames continuously.
     */
    fun textSimilarity(a: String, b: String): Float {
        val tokensA = tokenize(a)
        val tokensB = tokenize(b)
        if (tokensA.isEmpty() && tokensB.isEmpty()) return 1f
        if (tokensA.isEmpty() || tokensB.isEmpty()) return 0f
        val intersection = tokensA.intersect(tokensB).size
        val union = tokensA.union(tokensB).size
        return intersection.toFloat() / union.toFloat()
    }

    private fun tokenize(text: String): Set<String> =
        text.lowercase(trLocale)
            .replace(Regex("[^a-zçğıöşü0-9\\s]"), " ")
            .split(Regex("\\s+"))
            .filter { it.length >= 2 }
            .toSet()
}
