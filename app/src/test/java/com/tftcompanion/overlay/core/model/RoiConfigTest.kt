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
    fun presetsStayWithinBoundsAndExpectedCounts() {
        RoiPreset.entries.forEach { preset ->
            val cfg = RoiConfig.preset(preset)
            assertEquals(3, cfg.augments.size)
            assertEquals(5, cfg.shop.size)
            (cfg.augments + cfg.shop + listOf(cfg.items, cfg.roundGold)).forEach { r ->
                assertTrue("left >= 0", r.left >= 0f)
                assertTrue("top >= 0", r.top >= 0f)
                assertTrue("right <= 1", r.right <= 1f)
                assertTrue("bottom <= 1", r.bottom <= 1f)
                assertTrue("right > left", r.right > r.left)
                assertTrue("bottom > top", r.bottom > r.top)
            }
        }
    }

    @Test
    fun splitHorizontalOrdersSlotsLeftToRight() {
        val slots = RoiConfig.splitHorizontal(NormalizedRect(0.1f, 0.8f, 0.9f, 0.98f), count = 5, gapRatio = 0.02f)
        assertEquals(5, slots.size)
        for (i in 0 until slots.lastIndex) {
            assertTrue(slots[i].right <= slots[i + 1].left + 0.0001f)
        }
    }
}
