package com.gozdostum.core.common

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MaunCampusNavigatorTest {

    @Test
    fun `parses spoken route from Uygulamali Bilimler to Kutuphane`() {
        val (origin, dest) = MaunCampusNavigator.parseSpokenRoute(
            "Şu an Uygulamalı Bilimler Fakültesindeyim Kütüphaneye gitmek istiyorum"
        )
        assertNotNull(origin)
        assertNotNull(dest)
        assertEquals("uygulamali_bilimler", origin?.id)
        assertEquals("kutuphane", dest?.id)
    }

    @Test
    fun `buildRoute provides steps and expected obstacles for all MAUN zones`() {
        val plan = MaunCampusNavigator.buildRoute("uygulamali_bilimler", "kutuphane")
        assertTrue(plan.stepsTr.size >= 3)
        assertTrue(plan.expectedObstaclesTr.isNotEmpty())
        assertTrue(plan.toSpokenSummary().contains("Merkez Kütüphane"))
    }

    @Test
    fun `computeClockGuidance calculates distance and clock hour direction`() {
        val origin = MaunCampusNavigator.zones.first { it.id == "uygulamali_bilimler" }
        val dest = MaunCampusNavigator.zones.first { it.id == "kutuphane" }
        val bearing = MaunCampusNavigator.bearingDegrees(origin.latitude, origin.longitude, dest.latitude, dest.longitude)
        val guidance = MaunCampusNavigator.computeClockGuidance(origin.latitude, origin.longitude, bearing, dest)
        assertEquals(12, guidance.clockHour)
        assertTrue(guidance.distanceMeters > 100)
        assertTrue(guidance.spokenHintTr.contains("saat 12"))
    }
}
