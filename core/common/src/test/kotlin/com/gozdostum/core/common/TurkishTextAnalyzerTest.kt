package com.gozdostum.core.common

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TurkishTextAnalyzerTest {

    @Test
    fun `extractExpiryDate parses labeled Turkish SKT formats`() {
        assertEquals("12.08.2027", TurkishTextAnalyzer.extractExpiryDate("ÜT: 01.01.2025 SKT: 12.08.2027"))
        assertEquals("05/2028", TurkishTextAnalyzer.extractExpiryDate("EXP: 05/2028 Parti 99"))
        assertNull(TurkishTextAnalyzer.extractExpiryDate("Sadece ürün adı"))
    }

    @Test
    fun `extractPrices finds TL prices accurately`() {
        val prices = TurkishTextAnalyzer.extractPrices("Süt 42,50 TL Yoğurt 89.90 ₺")
        assertEquals(listOf("42,50 TL", "89.90 TL"), prices)
    }

    @Test
    fun `extractBusLines finds Turkish bus and metro line codes`() {
        val lines = TurkishTextAnalyzer.extractBusLines("500T Tuzla - Cevizlibağ | KM22 | 16D")
        assertTrue(lines.contains("500T"))
        assertTrue(lines.contains("KM22"))
        assertTrue(lines.contains("16D"))
    }

    @Test
    fun `detectTurkishBanknote verifies denomination with TCMB text and hue`() {
        val match200 = TurkishTextAnalyzer.detectTurkishBanknote(
            ocrText = "TÜRKİYE CUMHURİYET MERKEZ BANKASI 200 İKİ YÜZ TÜRK LİRASI",
            dominantHue = 290f
        )
        assertNotNull(match200)
        assertEquals(200, match200?.valueTl)
        assertTrue((match200?.confidence ?: 0f) > 0.9f)

        val invalid = TurkishTextAnalyzer.detectTurkishBanknote("Rastgele 42 sayısı", 120f)
        assertNull(invalid)
    }

    @Test
    fun `textSimilarity detects duplicate OCR frames`() {
        val sim = TurkishTextAnalyzer.textSimilarity(
            "Parol 500 mg 20 tablet ağrı kesici",
            "Parol 500 mg 20 tablet ağrı kesici ateş düşürücü"
        )
        assertTrue(sim > 0.70f)
    }
}
