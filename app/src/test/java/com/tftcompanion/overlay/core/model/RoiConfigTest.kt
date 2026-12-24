package com.tftcompanion.overlay.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RoiConfigTest {

    @Test
    fun serializeAndDeserializeRoundTrip() {
        val rect = NormalizedRect(0.12f, 0.25f, 0.45f, 0.78f)
        val restored = NormalizedRect.deserialize(rect.serialize())
        assertNotNull(restored)
        assertEquals(rect.left, restored!!.left, 0.0001f)
        assertEquals(rect.top, restored.top, 0.0001f)
        assertEquals(rect.right, restored.right, 0.0001f)
        assertEquals(rect.bottom, restored.bottom, 0.0001f)
    }

    @Test
    fun deserializeRejectsMalformedInput() {
        assertNull(NormalizedRect.deserialize(null))
        assertNull(NormalizedRect.deserialize("0.1,0.2,0.3"))
        assertNull(NormalizedRect.deserialize("a,b,c,d"))
        assertNull(NormalizedRect.deserialize("NaN,0.1,0.5,0.6"))
    }

    @Test
    fun normalizedClampsOutOfRangeValues() {
        val clamped = NormalizedRect(-0.5f, -0.2f, 1.5f, 1.4f).normalized()
        assertEquals(0f, clamped.left, 0.0001f)
        assertEquals(0f, clamped.top, 0.0001f)
        assertEquals(1f, clamped.right, 0.0001f)
        assertEquals(1f, clamped.bottom, 0.0001f)
    }

    @Test
    fun tftMobilePresetsMatchLandscapePositions() {
        RoiPreset.entries.forEach { preset ->
            val cfg = RoiConfig.preset(preset)
            assertEquals(3, cfg.augments.size)
            assertEquals(5, cfg.shop.size)

            // Tất cả vùng nằm gọn trong [0..1]
            cfg.allRects().forEach { r ->
                assertTrue("left >= 0", r.left >= 0f)
                assertTrue("top >= 0", r.top >= 0f)
                assertTrue("right <= 1", r.right <= 1f)
                assertTrue("bottom <= 1", r.bottom <= 1f)
                assertTrue("right > left", r.right > r.left)
                assertTrue("bottom > top", r.bottom > r.top)
            }

            // Vòng đấu ở thanh giữa trên cùng (tách riêng khỏi Vàng góc dưới phải)
            assertTrue("round top < 0.1", cfg.roundStage.top < 0.1f)
            assertTrue("round centered", cfg.roundStage.centerX in 0.4f..0.6f)
            assertTrue("gold bottom right", cfg.gold.left > 0.7f && cfg.gold.top > 0.75f)
            // Cấp/XP góc dưới trái
            assertTrue("levelXp bottom left", cfg.levelXp.right < 0.25f && cfg.levelXp.top > 0.7f)
            // Kho đồ cột dọc sát mép trái
            assertTrue("items left edge", cfg.items.left < 0.05f && cfg.items.height > cfg.items.width)
            // Bảng Sát Thương bên phải
            assertTrue("boardDamage right side", cfg.boardDamage.left > 0.75f)
            // Shop 5 ô ở dải TRÊN/GIỮA màn hình khi mở Shop (KHÔNG ở đáy!)
            cfg.shop.forEach { slot ->
                assertTrue("shop upper band top < 0.2", slot.top < 0.2f)
                assertTrue("shop upper band bottom < 0.5", slot.bottom < 0.5f)
            }
        }
    }

    @Test
    fun splitHorizontalOrdersSlotsLeftToRight() {
        val slots = RoiConfig.splitHorizontal(NormalizedRect(0.12f, 0.10f, 0.88f, 0.34f), count = 5, gapRatio = 0.015f)
        assertEquals(5, slots.size)
        for (i in 0 until slots.lastIndex) {
            assertTrue(slots[i].right <= slots[i + 1].left + 0.0001f)
        }
    }
}
