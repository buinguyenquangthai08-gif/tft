package com.tftcompanion.overlay.coach

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GeminiCoachClientTest {

    private val client = GeminiCoachClient()

    @Test
    fun sortModelsPrioritizesHeliumGemini4Gemini3OverLegacy25() {
        val raw = listOf(
            "gemini-2.5-flash",
            "gemini-2.0-flash",
            "gemini-3.5-flash-lite",
            "gemini-2.5-pro",
            "gemini-3.8-flash",
            "gemini-4-carbon",
            "gemini-helium",
            "gemini-2.5-flash-tts"
        )
        val sorted = client.sortModelsByPriority(raw)
        assertEquals("gemini-helium", sorted.first())
        assertTrue(sorted.indexOf("gemini-4-carbon") < sorted.indexOf("gemini-3.8-flash"))
        assertTrue(sorted.indexOf("gemini-3.8-flash") < sorted.indexOf("gemini-2.5-pro"))
        assertTrue(sorted.indexOf("gemini-2.5-pro") < sorted.indexOf("gemini-2.5-flash"))
        assertTrue(sorted.indexOf("gemini-2.5-flash") < sorted.indexOf("gemini-2.0-flash"))
        assertEquals("gemini-2.5-flash-tts", sorted.last())
    }

    @Test
    fun thinkingLevelFromStoredDefaultsToMedium() {
        assertEquals(ThinkingLevel.LOW, ThinkingLevel.fromStored("low"))
        assertEquals(ThinkingLevel.HIGH, ThinkingLevel.fromStored("HIGH"))
        assertEquals(ThinkingLevel.MEDIUM, ThinkingLevel.fromStored("unknown"))
        assertEquals(ThinkingLevel.MEDIUM, ThinkingLevel.fromStored(null))
        assertTrue(ThinkingLevel.HIGH.legacyBudget <= GeminiCoachClient.MAX_OUTPUT_TOKENS)
    }

    @Test
    fun detectsThinkingUnsupportedErrorsWithoutFalsePositiveOnBadKey() {
        assertTrue(client.isThinkingUnsupportedError("Unknown name \"thinkingConfig\" at generation_config"))
        assertTrue(client.isThinkingUnsupportedError("thinkingLevel is not supported for this model"))
        assertTrue(client.isThinkingUnsupportedError("Invalid argument: thinking_budget"))
        assertFalse(client.isThinkingUnsupportedError("API key not valid. Please pass a valid API key."))
        assertFalse(client.isThinkingUnsupportedError("Resource exhausted"))
    }
}
