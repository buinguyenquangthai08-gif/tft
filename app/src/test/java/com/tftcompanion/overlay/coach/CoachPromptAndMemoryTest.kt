package com.tftcompanion.overlay.coach

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CoachPromptAndMemoryTest {

    @Test
    fun systemPromptIncludesAllMandatorySectionsVerbatim() {
        val p = TftCoachPrompt.SYSTEM_PROMPT
        assertTrue(p.contains("TFT CHALLENGER ENGINE & BÁCH KHOA TOÀN THƯ (LIVE PATCH)"))
        assertTrue(p.contains("CHUẨN DỮ LIỆU SỐNG (LIVE PATCH GROUNDING)"))
        assertTrue(p.contains("Strict Unlock Whitelist"))
        assertTrue(p.contains("CỔNG KIỂM TOÁN SỐ HỌC 6 LỚP"))
        assertTrue(p.contains("Zero-Dead-Emblem"))
        assertTrue(p.contains("TOÁN HỌC TRANG BỊ NHÂN CHÉO & CẤM TRÙNG HIỆU ỨNG (ZERO-OVERLAP)"))
        assertTrue(p.contains("XẾP BÀI SỐNG CÒN"))
    }

    @Test
    fun sessionMemoryCapsAtSixTurnsAndClears() {
        val mem = MatchSessionMemory(maxTurns = 6)
        repeat(5) { idx ->
            mem.appendPair("user $idx", "model $idx")
        }
        val snap = mem.snapshot()
        assertEquals(6, snap.size)
        assertEquals("user 2", snap.first().text)
        assertEquals("model 4", snap.last().text)

        mem.clear()
        assertTrue(mem.snapshot().isEmpty())
    }

    @Test
    fun buildUserPromptFormatsEmblemSourcesCountsAndUnlocks() {
        val emblems = listOf(
            SelectedEmblem("e1", "Ấn Heartsteel", "Heartsteel", "Heartsteel", EmblemSource.LOOSE, 1),
            SelectedEmblem("e2", "Ấn Dũng Sĩ", "Dũng Sĩ", "Juggernaut", EmblemSource.GOLEM, 2)
        )
        assertEquals("Heartsteel (Rời)", emblems[0].tagLabel())
        assertEquals("Dũng Sĩ (Đá) x2", emblems[1].tagLabel())

        val prompt = MatchSessionMemory.buildUserPrompt(
            setName = "Mùa 19",
            patch = "19.x (DD 16.24.1)",
            selectedEmblems = emblems,
            unlockedChampions = listOf("Thresh", "Vladimir"),
            contextChips = setOf("2-1", "Dư đồ Tank"),
            note = "36 vàng cấp 6",
            hasScreenshot = false
        )
        assertTrue(prompt.contains("Ấn Heartsteel / Heartsteel x1"))
        assertTrue(prompt.contains("Ấn Rời"))
        assertTrue(prompt.contains("Ấn Dũng Sĩ / Juggernaut x2"))
        assertTrue(prompt.contains("Người Đá"))
        assertTrue(prompt.contains("Thresh, Vladimir"))
        assertTrue(prompt.contains("2-1"))
        assertTrue(prompt.contains("36 vàng cấp 6"))
        assertFalse(prompt.contains("Strict Unlock Whitelist — cấm tự nhét"))
    }

    @Test
    fun buildUserPromptEnforcesStrictUnlockMessageWhenNoneTicked() {
        val prompt = MatchSessionMemory.buildUserPrompt(
            setName = "Mùa 19",
            patch = "19.x",
            selectedEmblems = emptyList(),
            unlockedChampions = emptyList(),
            contextChips = emptySet(),
            note = "",
            hasScreenshot = true
        )
        assertTrue(prompt.contains("Strict Unlock Whitelist"))
        assertTrue(prompt.contains("Ảnh chụp màn hình"))
    }
}
