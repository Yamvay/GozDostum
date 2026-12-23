package com.gozdostum.core.ai

import com.gozdostum.core.ai.cloud.GeminiLiveProtocol
import com.gozdostum.core.ai.cloud.GeminiLiveServerEvent
import com.gozdostum.core.ai.cloud.LiveGuidancePersona
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GeminiLiveProtocolTest {

    @Test
    fun `buildSetupMessage uses gemini-3_8-live and AUDIO modality with transcription`() {
        val json = GeminiLiveProtocol.buildSetupMessage(
            modelName = "gemini-3.8-live",
            persona = LiveGuidancePersona.TOUCH_PANEL_GUIDE
        )
        assertTrue(json.contains("models/gemini-3.8-live"))
        assertTrue(json.contains("\"AUDIO\""))
        assertTrue(json.contains("outputAudioTranscription"))
        assertTrue(json.contains("inputAudioTranscription"))
        assertTrue(json.contains("contextWindowCompression"))
    }

    @Test
    fun `realtimeInput uses audio and video keys and never deprecated media key`() {
        val audioJson = GeminiLiveProtocol.buildAudioInputMessage("AAAA")
        val videoJson = GeminiLiveProtocol.buildVideoFrameMessage("BBBB")
        assertTrue(audioJson.contains("\"audio\""))
        assertTrue(audioJson.contains("audio/pcm;rate=16000"))
        assertFalse(audioJson.contains("\"media\""))

        assertTrue(videoJson.contains("\"video\""))
        assertTrue(videoJson.contains("image/jpeg"))
        assertFalse(videoJson.contains("\"media\""))
    }

    @Test
    fun `parseServerMessage processes all parts in a multi-part payload`() {
        val raw = """
            {
              "serverContent": {
                "interrupted": false,
                "outputTranscription": { "text": "Önünde ahşap bir masa var." },
                "modelTurn": {
                  "parts": [
                    { "inlineData": { "mimeType": "audio/pcm;rate=24000", "data": "PCMBASE64" } },
                    { "text": "Masa" }
                  ]
                },
                "turnComplete": true
              }
            }
        """.trimIndent()

        val events = GeminiLiveProtocol.parseServerMessage(raw)
        assertEquals(4, events.size)
        assertEquals(GeminiLiveServerEvent.OutputTranscript("Önünde ahşap bir masa var."), events[0])
        assertEquals(GeminiLiveServerEvent.AudioChunk("PCMBASE64"), events[1])
        assertEquals(GeminiLiveServerEvent.TextChunk("Masa"), events[2])
        assertEquals(GeminiLiveServerEvent.TurnComplete, events[3])
    }

    @Test
    fun `parseServerMessage emits Interrupted when barge-in occurs`() {
        val raw = """{ "serverContent": { "interrupted": true } }"""
        val events = GeminiLiveProtocol.parseServerMessage(raw)
        assertEquals(listOf(GeminiLiveServerEvent.Interrupted), events)
    }
}
