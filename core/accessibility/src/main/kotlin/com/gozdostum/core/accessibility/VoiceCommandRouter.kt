package com.gozdostum.core.accessibility

import java.util.Locale

sealed class VoiceCommand {
    data class SwitchTab(val tabIndex: Int) : VoiceCommand()
    data object DescribeScene : VoiceCommand()
    data object CaptureAndRead : VoiceCommand()
    data object ReadDocument : VoiceCommand()
    data class CampusRoute(val originId: String?, val destinationId: String) : VoiceCommand()
    data object ScanBarcode : VoiceCommand()
    data object PanelGuideMode : VoiceCommand()
    data object DetectCurrency : VoiceCommand()
    data object DetectColorLight : VoiceCommand()
    data object StartObstacleRadar : VoiceCommand()
    data object ReadBusSign : VoiceCommand()
    data class FindObject(val targetName: String) : VoiceCommand()
    data object ScanMedicine : VoiceCommand()
    data object ScanNfcLabel : VoiceCommand()
    data object TriggerSos : VoiceCommand()
    data object ToggleLiveAi : VoiceCommand()
    data object RepeatLast : VoiceCommand()
    data class FreeformQuestion(val question: String) : VoiceCommand()
}

/**
 * Offline deterministic Turkish voice-command router.
 * Recognizes core accessibility commands in < 1ms without internet;
 * anything conversational falls through to FreeformQuestion for Gemini.
 */
object VoiceCommandRouter {

    private val trLocale = Locale.forLanguageTag("tr-TR")

    fun parse(rawTranscript: String): VoiceCommand {
        val text = rawTranscript.trim().lowercase(trLocale)
        if (text.isBlank()) return VoiceCommand.DescribeScene

        // Campus route queries (e.g. "Uygulamalı Bilimler'den Kütüphaneye gitmek istiyorum")
        val (originZone, destZone) = com.gozdostum.core.common.MaunCampusNavigator.parseSpokenRoute(text)
        if (destZone != null && (text.contains("git") || text.contains("rota") || text.contains("yol") || text.contains("nerede") || originZone != null)) {
            return VoiceCommand.CampusRoute(originZone?.id, destZone.id)
        }

        return when {
            text.contains("acil") || text.contains("imdat") || text.contains("sos") || text.contains("yardım çağır") ->
                VoiceCommand.TriggerSos

            text.contains("fotoğraf") || text.contains("çek ve oku") || text.contains("çek oku") || text == "oku" ->
                VoiceCommand.CaptureAndRead

            text.contains("tekrar") || text.contains("baştan oku") ->
                VoiceCommand.RepeatLast

            text.contains("canlı") || text.contains("sohbet") || text.contains("asistanı aç") ->
                VoiceCommand.ToggleLiveAi

            text.contains("panel") || text.contains("kiosk") || text.contains("fırın") ||
                text.contains("çamaşır") || text.contains("atm") || text.contains("tuş") ->
                VoiceCommand.PanelGuideMode

            text.contains("para") || text.contains("lira") || text.contains("banknot") || text.contains("kaç tl") ->
                VoiceCommand.DetectCurrency

            text.contains("renk") || text.contains("reng") ||
                text.contains("ışık") || text.contains("ışığ") ||
                text.contains("karanlık") || text.contains("karanlığ") ->
                VoiceCommand.DetectColorLight

            text.contains("belge") || text.contains("fatura") || text.contains("metin") ||
                text.contains("el yazısı") || text.contains("yazı oku") ->
                VoiceCommand.ReadDocument

            text.contains("barkod") || text.contains("qr") || text.contains("ürün tara") ->
                VoiceCommand.ScanBarcode

            text.contains("engel") || text.contains("radar") || text.contains("yürüyüş") ->
                VoiceCommand.StartObstacleRadar

            text.contains("otobüs") || text.contains("durak") || text.contains("durağ") ||
                text.contains("tabela") || text.contains("hat") ->
                VoiceCommand.ReadBusSign

            text.contains("ilaç") || text.contains("ilac") ||
                text.contains("reçete") || text.contains("son kullanma") ->
                VoiceCommand.ScanMedicine

            text.contains("nfc") || text.contains("etiket") ->
                VoiceCommand.ScanNfcLabel

            text.contains("bul") && !text.contains("bulut") -> {
                val target = extractFindTarget(text)
                VoiceCommand.FindObject(target)
            }

            text.contains("yol sekmesi") || text == "yol" || text == "sokak" ->
                VoiceCommand.SwitchTab(1)

            text.contains("ev sekmesi") || text == "ev" || text == "mutfak" ->
                VoiceCommand.SwitchTab(2)

            text.contains("destek sekmesi") || text == "destek" ->
                VoiceCommand.SwitchTab(3)

            text == "kamera" || text.contains("ana ekran") ->
                VoiceCommand.SwitchTab(0)

            text.contains("önümde ne var") || text.contains("etrafı anlat") || text.contains("betimle") ->
                VoiceCommand.DescribeScene

            else -> VoiceCommand.FreeformQuestion(rawTranscript.trim())
        }
    }

    private fun extractFindTarget(text: String): String {
        val cleaned = text
            .replace(Regex("""\b(benim|lütfen|nerede|bul|bulur musun|ara|arar mısın)\b"""), "")
            .trim()
        return if (cleaned.isNotBlank()) cleaned else "eşya"
    }
}
