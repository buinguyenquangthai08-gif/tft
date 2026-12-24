package com.tftcompanion.overlay.core.model

/**
 * Tọa độ hình chữ nhật chuẩn hóa theo tỷ lệ phần trăm [0.0f..1.0f] của màn hình/khung hình chụp.
 * Bắt buộc không lưu tọa độ pixel cứng để tương thích mọi tỷ lệ màn hình.
 */
data class NormalizedRect(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
) {
    val width: Float get() = (right - left).coerceAtLeast(0f)
    val height: Float get() = (bottom - top).coerceAtLeast(0f)
    val centerX: Float get() = (left + right) * 0.5f
    val centerY: Float get() = (top + bottom) * 0.5f

    fun normalized(minSize: Float = MIN_SIZE): NormalizedRect {
        val safeMin = minSize.coerceIn(0.01f, 0.5f)
        val l = left.coerceIn(0f, 1f - safeMin)
        val t = top.coerceIn(0f, 1f - safeMin)
        val r = right.coerceIn(l + safeMin, 1f)
        val b = bottom.coerceIn(t + safeMin, 1f)
        return NormalizedRect(l, t, r, b)
    }

    fun movedBy(dx: Float, dy: Float): NormalizedRect {
        val w = width.coerceIn(MIN_SIZE, 1f)
        val h = height.coerceIn(MIN_SIZE, 1f)
        val newLeft = (left + dx).coerceIn(0f, 1f - w)
        val newTop = (top + dy).coerceIn(0f, 1f - h)
        return NormalizedRect(newLeft, newTop, newLeft + w, newTop + h)
    }

    fun serialize(): String = "$left,$top,$right,$bottom"

    companion object {
        const val MIN_SIZE = 0.02f

        fun deserialize(raw: String?): NormalizedRect? {
            if (raw.isNullOrBlank()) return null
            val parts = raw.split(',')
            if (parts.size != 4) return null
            val l = parts[0].toFloatOrNull() ?: return null
            val t = parts[1].toFloatOrNull() ?: return null
            val r = parts[2].toFloatOrNull() ?: return null
            val b = parts[3].toFloatOrNull() ?: return null
            if (!l.isFinite() || !t.isFinite() || !r.isFinite() || !b.isFinite()) return null
            return NormalizedRect(l, t, r, b).normalized()
        }
    }
}

/**
 * Các vùng ROI theo đúng bố cục **TFT Mobile (landscape)**.
 * Lưu ý: Lõi Nâng Cấp & Shop ưu tiên tự động nhận diện bằng OCR boundingBox ở GĐ 3;
 * các vùng này đóng vai trò vùng tìm kiếm dự phòng & đọc các thành phần cố định (Vòng, Vàng, Cấp, Kho đồ, Tộc/Hệ, Bảng ST).
 */
enum class RoiGroup(val labelVi: String) {
    ROUND_STAGE("Vòng"),
    GOLD("Vàng"),
    LEVEL_XP("Cấp/XP"),
    ITEMS("Kho đồ"),
    TRAITS("Tộc/Hệ"),
    BOARD_DAMAGE("Bảng ST"),
    SHOP("Shop (mở)"),
    AUGMENTS("Lõi (dự phòng)")
}

enum class RoiPreset(val labelVi: String) {
    MOBILE_20_9("Mobile 20:9"),
    MOBILE_19_5_9("Mobile 19.5:9"),
    MOBILE_16_9("Mobile 16:9")
}

data class RoiConfig(
    val roundStage: NormalizedRect,
    val gold: NormalizedRect,
    val levelXp: NormalizedRect,
    val items: NormalizedRect,
    val traits: NormalizedRect,
    val boardDamage: NormalizedRect,
    val shop: List<NormalizedRect>,
    val augments: List<NormalizedRect>
) {
    init {
        require(augments.size == AUGMENT_COUNT) { "Phải có đúng $AUGMENT_COUNT vùng Lõi dự phòng" }
        require(shop.size == SHOP_COUNT) { "Phải có đúng $SHOP_COUNT vùng ô Shop" }
    }

    fun rectsFor(group: RoiGroup): List<NormalizedRect> = when (group) {
        RoiGroup.ROUND_STAGE -> listOf(roundStage)
        RoiGroup.GOLD -> listOf(gold)
        RoiGroup.LEVEL_XP -> listOf(levelXp)
        RoiGroup.ITEMS -> listOf(items)
        RoiGroup.TRAITS -> listOf(traits)
        RoiGroup.BOARD_DAMAGE -> listOf(boardDamage)
        RoiGroup.SHOP -> shop
        RoiGroup.AUGMENTS -> augments
    }

    fun allRects(): List<NormalizedRect> =
        listOf(roundStage, gold, levelXp, items, traits, boardDamage) + shop + augments

    fun withRect(group: RoiGroup, index: Int, rect: NormalizedRect): RoiConfig {
        val safe = rect.normalized()
        return when (group) {
            RoiGroup.ROUND_STAGE -> copy(roundStage = safe)
            RoiGroup.GOLD -> copy(gold = safe)
            RoiGroup.LEVEL_XP -> copy(levelXp = safe)
            RoiGroup.ITEMS -> copy(items = safe)
            RoiGroup.TRAITS -> copy(traits = safe)
            RoiGroup.BOARD_DAMAGE -> copy(boardDamage = safe)
            RoiGroup.SHOP -> copy(shop = shop.toMutableList().also { it[index] = safe })
            RoiGroup.AUGMENTS -> copy(augments = augments.toMutableList().also { it[index] = safe })
        }
    }

    fun withGroup(group: RoiGroup, rects: List<NormalizedRect>): RoiConfig {
        return when (group) {
            RoiGroup.ROUND_STAGE -> copy(roundStage = rects.first().normalized())
            RoiGroup.GOLD -> copy(gold = rects.first().normalized())
            RoiGroup.LEVEL_XP -> copy(levelXp = rects.first().normalized())
            RoiGroup.ITEMS -> copy(items = rects.first().normalized())
            RoiGroup.TRAITS -> copy(traits = rects.first().normalized())
            RoiGroup.BOARD_DAMAGE -> copy(boardDamage = rects.first().normalized())
            RoiGroup.SHOP -> copy(shop = rects.map { it.normalized() })
            RoiGroup.AUGMENTS -> copy(augments = rects.map { it.normalized() })
        }
    }

    companion object {
        const val SCHEMA_VERSION = 2
        const val AUGMENT_COUNT = 3
        const val SHOP_COUNT = 5

        /**
         * Chia đều một khung bao thành [count] ô ngang có khoảng hở [gapRatio].
         */
        fun splitHorizontal(
            container: NormalizedRect,
            count: Int,
            gapRatio: Float = 0.03f
        ): List<NormalizedRect> {
            val safe = container.normalized()
            if (count <= 1) return listOf(safe)
            val totalGap = safe.width * gapRatio * (count - 1)
            val slotW = ((safe.width - totalGap) / count).coerceAtLeast(NormalizedRect.MIN_SIZE)
            val actualGap = if (count > 1) ((safe.width - slotW * count) / (count - 1)).coerceAtLeast(0f) else 0f
            return List(count) { idx ->
                val l = (safe.left + idx * (slotW + actualGap)).coerceIn(0f, 1f - NormalizedRect.MIN_SIZE)
                val r = (l + slotW).coerceIn(l + NormalizedRect.MIN_SIZE, 1f)
                NormalizedRect(l, safe.top, r, safe.bottom)
            }
        }

        fun boundingBoxOf(rects: List<NormalizedRect>): NormalizedRect {
            val minL = rects.minOf { it.left }
            val minT = rects.minOf { it.top }
            val maxR = rects.maxOf { it.right }
            val maxB = rects.maxOf { it.bottom }
            return NormalizedRect(minL, minT, maxR, maxB).normalized()
        }

        /**
         * Preset theo đúng bố cục TFT Mobile (landscape):
         * - Round/Stage: thanh giữa trên cùng (VD: 2-5), tách riêng khỏi Vàng.
         * - Gold: góc dưới phải.
         * - Level/XP: góc dưới trái.
         * - Item Bench: cột dọc sát mép trái từ trên xuống (tối đa 2 cột khi nhiều đồ).
         * - Traits: cột Tộc/Hệ dọc bên trái.
         * - Board Damage: bảng Sát thương/Chống chịu bên phải (icon 2D phẳng + số sao tướng trên sân).
         * - Shop (5 ô): dải ngang ở PHẦN TRÊN/GIỮA màn hình khi mở Shop (KHÔNG phải hàng chờ ở đáy).
         * - Augments (dự phòng): 3 thẻ Lõi ở giữa màn hình.
         */
        fun preset(preset: RoiPreset): RoiConfig = when (preset) {
            RoiPreset.MOBILE_20_9 -> RoiConfig(
                roundStage = NormalizedRect(0.41f, 0.008f, 0.59f, 0.072f),
                gold = NormalizedRect(0.84f, 0.855f, 0.965f, 0.975f),
                levelXp = NormalizedRect(0.02f, 0.81f, 0.165f, 0.975f),
                items = NormalizedRect(0.008f, 0.15f, 0.11f, 0.72f),
                traits = NormalizedRect(0.115f, 0.16f, 0.215f, 0.72f),
                boardDamage = NormalizedRect(0.845f, 0.13f, 0.992f, 0.74f),
                shop = splitHorizontal(NormalizedRect(0.135f, 0.095f, 0.865f, 0.34f), SHOP_COUNT, gapRatio = 0.014f),
                augments = splitHorizontal(NormalizedRect(0.16f, 0.22f, 0.84f, 0.79f), AUGMENT_COUNT, gapRatio = 0.045f)
            )

            RoiPreset.MOBILE_19_5_9 -> RoiConfig(
                roundStage = NormalizedRect(0.405f, 0.008f, 0.595f, 0.075f),
                gold = NormalizedRect(0.835f, 0.85f, 0.965f, 0.975f),
                levelXp = NormalizedRect(0.02f, 0.805f, 0.17f, 0.975f),
                items = NormalizedRect(0.008f, 0.15f, 0.115f, 0.72f),
                traits = NormalizedRect(0.12f, 0.16f, 0.22f, 0.72f),
                boardDamage = NormalizedRect(0.84f, 0.13f, 0.992f, 0.74f),
                shop = splitHorizontal(NormalizedRect(0.125f, 0.095f, 0.875f, 0.345f), SHOP_COUNT, gapRatio = 0.014f),
                augments = splitHorizontal(NormalizedRect(0.15f, 0.22f, 0.85f, 0.79f), AUGMENT_COUNT, gapRatio = 0.045f)
            )

            RoiPreset.MOBILE_16_9 -> RoiConfig(
                roundStage = NormalizedRect(0.39f, 0.01f, 0.61f, 0.08f),
                gold = NormalizedRect(0.815f, 0.84f, 0.97f, 0.975f),
                levelXp = NormalizedRect(0.015f, 0.795f, 0.185f, 0.975f),
                items = NormalizedRect(0.008f, 0.14f, 0.125f, 0.72f),
                traits = NormalizedRect(0.13f, 0.15f, 0.24f, 0.72f),
                boardDamage = NormalizedRect(0.82f, 0.12f, 0.992f, 0.74f),
                shop = splitHorizontal(NormalizedRect(0.10f, 0.095f, 0.90f, 0.355f), SHOP_COUNT, gapRatio = 0.015f),
                augments = splitHorizontal(NormalizedRect(0.12f, 0.21f, 0.88f, 0.79f), AUGMENT_COUNT, gapRatio = 0.04f)
            )
        }
    }
}
