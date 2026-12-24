package com.tftcompanion.overlay.engine

import com.tftcompanion.overlay.data.ChampionInfo
import com.tftcompanion.overlay.data.StaticDataset

data class TraitCountSummary(
    val countsByTraitId: Map<String, Int>,
    val activeRegularTraitIds: List<String>,
    val activeUniqueTraitIds: List<String>,
    val totalSlotsUsed: Int
) {
    val activeRegularCount: Int get() = activeRegularTraitIds.size
}

/**
 * Bộ tính Tộc/Hệ chuẩn 100% luật TFT Mùa 19:
 * - Tách tuyệt đối Hệ Thường vs 19+ Hệ Độc Nhất (KHÔNG tính Hệ Độc Nhất cho Jazz / Smeech / Thứ Hạng Tộc Hệ).
 * - Tính đúng K/DA theo TỔNG CẤP SAO (countsByStarLevel = true).
 * - Hỗ trợ Baron Nashor = 2 slot và Sona (Nhà Sản Xuất) chọn thêm 1 Tộc Thường tự do.
 */
object TraitCalculator {

    /**
     * @param champions danh sách tướng duy nhất trên sân
     * @param emblemCounts map traitId -> số Ấn
     * @param starOverrides map apiName -> số sao (dùng cho K/DA); nếu null, mặc định 1★ (hoặc `assumeKdaTwoStar` = true dùng 2★)
     * @param sonaExtraTraitId tộc thường cộng thêm nếu có Sona trên sân
     */
    fun calculate(
        champions: List<ChampionInfo>,
        emblemCounts: Map<String, Int>,
        sd: StaticDataset,
        starOverrides: Map<String, Int>? = null,
        assumeKdaTwoStar: Boolean = false,
        sonaExtraTraitId: String? = null
    ): TraitCountSummary {
        val counts = HashMap<String, Int>()
        val seen = HashSet<String>()
        var slots = 0
        var hasSona = false

        for (ch in champions) {
            if (!seen.add(ch.apiName)) continue
            slots += ch.slotSize
            if (ch.apiName == "DA_Sona19") hasSona = true
            val stars = starOverrides?.get(ch.apiName)?.coerceAtLeast(1)
                ?: if (assumeKdaTwoStar) 2 else 1
            for (tid in ch.traitIds) {
                val tInfo = sd.traitsById[tid] ?: continue
                val add = if (tInfo.countsByStarLevel) stars else 1
                counts[tid] = (counts[tid] ?: 0) + add
            }
        }

        emblemCounts.forEach { (tid, cnt) ->
            if (cnt > 0) {
                counts[tid] = (counts[tid] ?: 0) + cnt
            }
        }

        // Sona (Nhà Sản Xuất): thêm 1 mốc Tộc Thường tự chọn
        if (hasSona && !sonaExtraTraitId.isNullOrBlank()) {
            val extraInfo = sd.traitsById[sonaExtraTraitId]
            if (extraInfo != null && !extraInfo.isUnique) {
                counts[sonaExtraTraitId] = (counts[sonaExtraTraitId] ?: 0) + 1
            }
        }

        val activeRegular = ArrayList<String>()
        val activeUnique = ArrayList<String>()
        for ((tid, count) in counts) {
            val tInfo = sd.traitsById[tid] ?: continue
            val firstBp = tInfo.breakpoints.minOrNull() ?: continue
            if (count >= firstBp) {
                if (tInfo.isUnique) activeUnique.add(tid) else activeRegular.add(tid)
            }
        }
        activeRegular.sort()
        activeUnique.sort()

        return TraitCountSummary(
            countsByTraitId = counts,
            activeRegularTraitIds = activeRegular,
            activeUniqueTraitIds = activeUnique,
            totalSlotsUsed = slots
        )
    }
}
