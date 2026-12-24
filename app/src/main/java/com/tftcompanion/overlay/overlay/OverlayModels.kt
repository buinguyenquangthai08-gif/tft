package com.tftcompanion.overlay.overlay

import com.tftcompanion.overlay.core.model.NormalizedRect

enum class TierRank(val label: String) {
    S_PLUS("S+"),
    S("S"),
    A("A"),
    B("B"),
    C("C");

    companion object {
        fun fromString(raw: String?): TierRank = when (raw?.trim()?.uppercase()) {
            "S+", "S_PLUS" -> S_PLUS
            "S" -> S
            "A" -> A
            "B" -> B
            else -> C
        }
    }
}

/**
 * Thẻ gợi ý Tier Lõi Nâng Cấp đè phía trên boundingBox OCR vừa nhận diện được.
 */
data class AugmentBadge(
    val bounds: NormalizedRect,
    val name: String,
    val tier: TierRank,
    val avp: Float,
    val top4Percent: Float,
    val hint: String
)

/**
 * Viền sáng + badge "MUA" đè lên ô tướng trong Shop trùng đội hình đang ghim.
 */
data class ShopHighlight(
    val bounds: NormalizedRect,
    val championName: String,
    val badgeLabel: String = "MUA",
    val accentHex: String = "#FACC15"
)

data class OverlayRenderState(
    val augmentBadges: List<AugmentBadge> = emptyList(),
    val shopHighlights: List<ShopHighlight> = emptyList(),
    val showDebugGuides: Boolean = false
) {
    val hasAnythingToDraw: Boolean
        get() = showDebugGuides || augmentBadges.isNotEmpty() || shopHighlights.isNotEmpty()

    companion object {
        val EMPTY = OverlayRenderState()
    }
}
