package com.tftcompanion.overlay.overlay

import com.tftcompanion.overlay.core.model.NormalizedRect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OverlayModelsTest {

    @Test
    fun defaultRenderStateDrawsNothingInGame() {
        assertFalse(OverlayRenderState.EMPTY.showDebugGuides)
        assertFalse(OverlayRenderState.EMPTY.hasAnythingToDraw)
    }

    @Test
    fun renderStateDrawsWhenAugmentOrShopDetected() {
        val badge = AugmentBadge(
            bounds = NormalizedRect(0.2f, 0.3f, 0.4f, 0.7f),
            name = "Test",
            tier = TierRank.S_PLUS,
            avp = 3.72f,
            top4Percent = 64.5f,
            hint = "Chốt ngay"
        )
        assertTrue(OverlayRenderState(augmentBadges = listOf(badge)).hasAnythingToDraw)

        val hl = ShopHighlight(
            bounds = NormalizedRect(0.15f, 0.1f, 0.28f, 0.34f),
            championName = "Xayah"
        )
        assertTrue(OverlayRenderState(shopHighlights = listOf(hl)).hasAnythingToDraw)
    }

    @Test
    fun tierRankParsesAllValues() {
        assertEquals(TierRank.S_PLUS, TierRank.fromString("S+"))
        assertEquals(TierRank.S, TierRank.fromString("s"))
        assertEquals(TierRank.A, TierRank.fromString("A"))
        assertEquals(TierRank.B, TierRank.fromString("B"))
        assertEquals(TierRank.C, TierRank.fromString("unknown"))
    }
}
