package com.gozdostum.core.ai

import com.gozdostum.core.ai.offline.ColorClassifier
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ColorAndAlignmentTest {

    @Test
    fun `classifyHsv returns accurate Turkish color names`() {
        assertEquals("Siyah", ColorClassifier.classifyHsv(0f, 0f, 0.05f))
        assertEquals("Beyaz", ColorClassifier.classifyHsv(0f, 0.02f, 0.95f))
        assertEquals("Kırmızı", ColorClassifier.classifyHsv(2f, 0.9f, 0.8f))
        assertEquals("Yeşil", ColorClassifier.classifyHsv(120f, 0.8f, 0.7f))
        assertEquals("Mavi", ColorClassifier.classifyHsv(220f, 0.8f, 0.8f))
        assertEquals("Lacivert", ColorClassifier.classifyHsv(225f, 0.85f, 0.30f))
        assertTrue(ColorClassifier.classifyHsv(55f, 0.85f, 0.85f).contains("Sarı"))
    }
}
