package com.gozdostum.core.accessibility

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VoiceCommandRouterTest {

    @Test
    fun `parses SOS and emergency Turkish commands`() {
        assertEquals(VoiceCommand.TriggerSos, VoiceCommandRouter.parse("Acil yardım çağır"))
        assertEquals(VoiceCommand.TriggerSos, VoiceCommandRouter.parse("SOS başlat"))
    }

    @Test
    fun `parses touch panel and kiosk guide commands`() {
        assertEquals(VoiceCommand.PanelGuideMode, VoiceCommandRouter.parse("Fırın panelini oku"))
        assertEquals(VoiceCommand.PanelGuideMode, VoiceCommandRouter.parse("ATM tuş rehberi"))
    }

    @Test
    fun `parses banknote, color, medicine, and bus commands`() {
        assertEquals(VoiceCommand.DetectCurrency, VoiceCommandRouter.parse("Bu kaç TL banknot?"))
        assertEquals(VoiceCommand.DetectColorLight, VoiceCommandRouter.parse("Bu gömleğin rengi ne?"))
        assertEquals(VoiceCommand.ScanMedicine, VoiceCommandRouter.parse("İlaç son kullanma tarihi oku"))
        assertEquals(VoiceCommand.ReadBusSign, VoiceCommandRouter.parse("Otobüs hattı kaç?"))
    }

    @Test
    fun `extracts lost object target name accurately`() {
        val cmd = VoiceCommandRouter.parse("Anahtarımı bul")
        assertTrue(cmd is VoiceCommand.FindObject)
        assertEquals("anahtarımı", (cmd as VoiceCommand.FindObject).targetName)
    }

    @Test
    fun `routes conversational questions to FreeformQuestion`() {
        val cmd = VoiceCommandRouter.parse("Yemek ocakta yanıyor mu?")
        assertEquals(VoiceCommand.FreeformQuestion("Yemek ocakta yanıyor mu?"), cmd)
    }

    @Test
    fun `routes MAUN campus navigation and capture commands`() {
        val routeCmd = VoiceCommandRouter.parse("Uygulamalı Bilimler Fakültesinden Kütüphaneye gitmek istiyorum")
        assertTrue(routeCmd is VoiceCommand.CampusRoute)
        val campus = routeCmd as VoiceCommand.CampusRoute
        assertEquals("uygulamali_bilimler", campus.originId)
        assertEquals("kutuphane", campus.destinationId)

        assertEquals(VoiceCommand.CaptureAndRead, VoiceCommandRouter.parse("Fotoğraf çek ve oku"))
    }
}
