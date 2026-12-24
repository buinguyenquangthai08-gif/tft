package com.tftcompanion.overlay.core.model

/**
 * Biểu diễn trạng thái bàn đấu hiện tại (siêu nhẹ, không dùng model 3D).
 * Nguồn dữ liệu ở GĐ 3:
 * - [fieldedChampions]: quét icon 2D phẳng + số sao từ bảng Sát Thương/Chống Chịu bên phải.
 * - [activeTraits]: đọc cột Tộc/Hệ dọc bên trái.
 * - [benchItems]: quét icon 2D cột Kho đồ dọc sát mép trái.
 * - [stage], [gold], [level]: OCR vùng nhỏ góc trên/dưới TFT Mobile.
 */
data class FieldedChampion(
    val apiName: String,
    val name: String,
    val stars: Int = 1,
    val confidence: Float = 0f
)

data class TraitCount(
    val apiName: String,
    val name: String,
    val count: Int = 1
)

data class BoardState(
    val stage: String = "",
    val gold: Int? = null,
    val level: Int? = null,
    val fieldedChampions: List<FieldedChampion> = emptyList(),
    val activeTraits: List<TraitCount> = emptyList(),
    val benchItems: List<String> = emptyList(),
    val updatedAtMs: Long = 0L
) {
    val isEmpty: Boolean
        get() = stage.isEmpty() && gold == null && level == null &&
            fieldedChampions.isEmpty() && activeTraits.isEmpty() && benchItems.isEmpty()
}
