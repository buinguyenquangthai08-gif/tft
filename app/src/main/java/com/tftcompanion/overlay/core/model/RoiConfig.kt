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

enum class RoiGroup(val labelVi: String) {
    AUGMENTS("Lõi (3)"),
    SHOP("Shop (5)"),
    ITEMS("Kho đồ"),
    ROUND_GOLD("Vòng / Vàng")
}

enum class RoiPreset(val labelVi: String) {
    RATIO_20_9("20:9"),
    RATIO_19_5_9("19.5:9"),
    RATIO_16_9("16:9")
}

data class RoiConfig(
    val augments: List<NormalizedRect>,
    val shop: List<NormalizedRect>,
    val items: NormalizedRect,
    val roundGold: NormalizedRect
) {
    init {
        require(augments.size == AUGMENT_COUNT) { "Phải có đúng $AUGMENT_COUNT vùng Lõi Nâng Cấp" }
        require(shop.size == SHOP_COUNT) { "Phải có đúng $SHOP_COUNT vùng ô Shop" }
    }

    fun rectsFor(group: RoiGroup): List<NormalizedRect> = when (group) {
        RoiGroup.AUGMENTS -> augments
        RoiGroup.SHOP -> shop
        RoiGroup.ITEMS -> listOf(items)
        RoiGroup.ROUND_GOLD -> listOf(roundGold)
    }

    fun withRect(group: RoiGroup, index: Int, rect: NormalizedRect): RoiConfig {
        val safe = rect.normalized()
        return when (group) {
            RoiGroup.AUGMENTS -> copy(augments = augments.toMutableList().also { it[index] = safe })
            RoiGroup.SHOP -> copy(shop = shop.toMutableList().also { it[index] = safe })
            RoiGroup.ITEMS -> copy(items = safe)
            RoiGroup.ROUND_GOLD -> copy(roundGold = safe)
        }
    }

    fun withGroup(group: RoiGroup, rects: List<NormalizedRect>): RoiConfig {
        return when (group) {
            RoiGroup.AUGMENTS -> copy(augments = rects.map { it.normalized() })
            RoiGroup.SHOP -> copy(shop = rects.map { it.normalized() })
            RoiGroup.ITEMS -> copy(items = rects.first().normalized())
            RoiGroup.ROUND_GOLD -> copy(roundGold = rects.first().normalized())
        }
    }

    companion object {
        const val AUGMENT_COUNT = 3
        const val SHOP_COUNT = 5

        /**
         * Chia đều một khung bao thành [count] ô ngang có khoảng hở [gapRatio].
         */
        fun splitHorizontal(
            container: NormalizedRect,
            count: Int,
            gapRatio: Float = 0.04f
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

        fun preset(preset: RoiPreset): RoiConfig = when (preset) {
            RoiPreset.RATIO_20_9 -> RoiConfig(
                augments = splitHorizontal(NormalizedRect(0.16f, 0.24f, 0.84f, 0.78f), AUGMENT_COUNT, gapRatio = 0.05f),
                shop = splitHorizontal(NormalizedRect(0.19f, 0.79f, 0.83f, 0.985f), SHOP_COUNT, gapRatio = 0.015f),
                items = NormalizedRect(0.015f, 0.34f, 0.145f, 0.72f),
                roundGold = NormalizedRect(0.35f, 0.01f, 0.65f, 0.085f)
            )

            RoiPreset.RATIO_19_5_9 -> RoiConfig(
                augments = splitHorizontal(NormalizedRect(0.15f, 0.23f, 0.85f, 0.78f), AUGMENT_COUNT, gapRatio = 0.05f),
                shop = splitHorizontal(NormalizedRect(0.18f, 0.79f, 0.84f, 0.985f), SHOP_COUNT, gapRatio = 0.015f),
                items = NormalizedRect(0.015f, 0.33f, 0.15f, 0.72f),
                roundGold = NormalizedRect(0.34f, 0.01f, 0.66f, 0.088f)
            )

            RoiPreset.RATIO_16_9 -> RoiConfig(
                augments = splitHorizontal(NormalizedRect(0.12f, 0.22f, 0.88f, 0.78f), AUGMENT_COUNT, gapRatio = 0.045f),
                shop = splitHorizontal(NormalizedRect(0.14f, 0.79f, 0.86f, 0.985f), SHOP_COUNT, gapRatio = 0.015f),
                items = NormalizedRect(0.01f, 0.32f, 0.14f, 0.73f),
                roundGold = NormalizedRect(0.32f, 0.01f, 0.68f, 0.09f)
            )
        }
    }
}
