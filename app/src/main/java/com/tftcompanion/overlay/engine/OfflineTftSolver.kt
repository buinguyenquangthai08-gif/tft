package com.tftcompanion.overlay.engine

import com.tftcompanion.overlay.data.AugmentTier
import com.tftcompanion.overlay.data.GoldBucket
import com.tftcompanion.overlay.data.HpStatus
import com.tftcompanion.overlay.data.ItemCategory
import com.tftcompanion.overlay.data.MatchInputState
import com.tftcompanion.overlay.data.MetaCompSpec
import com.tftcompanion.overlay.data.Playstyle
import com.tftcompanion.overlay.data.StreakType
import com.tftcompanion.overlay.data.TftBundle
import kotlin.math.roundToInt

data class ScoreBreakdown(
    val baseMetaPower: Double,
    val emblemSynergyScore: Double,
    val itemMatchScore: Double,
    val augmentSynergyScore: Double,
    val boardTempoScore: Double,
    val healthFeasibilityScore: Double,
    val unlockPenalty: Double
) {
    val total: Double
        get() = baseMetaPower + emblemSynergyScore + itemMatchScore +
            augmentSynergyScore + boardTempoScore + healthFeasibilityScore + unlockPenalty
}

data class SolvedComp(
    val spec: MetaCompSpec,
    val audit: AuditResult,
    val score: ScoreBreakdown,
    val matchPercent: Int,
    val reasonTagVi: String
)

data class AugmentComparisonResult(
    val apiName: String,
    val nameVi: String,
    val tier: AugmentTier,
    val grade: String, // S+, S, A, B, C
    val baseScore: Int,
    val contextBonus: Int,
    val score: Int,    // 0..100
    val descFullVi: String,
    val reasonVi: String
)

data class SpecialItemComparisonResult(
    val apiName: String,
    val nameVi: String,
    val category: ItemCategory,
    val grade: String,
    val score: Int,
    val bestHolderVi: String,
    val reasonVi: String
)

/**
 * Bộ giải toán học TFT Challenger Offline v3 (Style-Agnostic Max-EV, < 25ms trên điện thoại).
 */
class OfflineTftSolver(private val bundle: TftBundle) {

    fun solve(input: MatchInputState, limit: Int = 3): List<SolvedComp> {
        val augmentTags = collectUserAugmentTags(input)
        val encounterTags = bundle.metaBrain.encountersById[input.encounterId]?.tags.orEmpty().toSet()
        val stageNum = parseStageNumber(input.stage)

        // Phase 1: fast audit for all 39 comps
        val candidates = bundle.metaBrain.comps.map { spec ->
            val audit = BoardAuditor.audit(spec, input, bundle, includeDynamicUnlockBoards = false)
            val baseMeta = computeBaseMetaPower(spec)
            val emblemScore = computeEmblemSynergy(spec, input, audit)
            val itemScore = (audit.ownedItemHits * 6.5) + (audit.craftableItemHits * 3.0) -
                audit.forbiddenOwnedItemPenalties
            val augScore = computeAugmentAndEncounterSynergy(spec, augmentTags, encounterTags, input)
            val tempoScore = computeBoardTempo(spec, audit, stageNum)
            val healthScore = computeHealthFeasibility(spec, input, stageNum)
            val unlockPenalty = when {
                audit.blockedByUnlock -> -220.0
                audit.finalBoard.any { it.needsEarlyStack } && input.stage == "2-1" -> -6.0
                else -> 0.0
            }

            val breakdown = ScoreBreakdown(
                baseMetaPower = baseMeta,
                emblemSynergyScore = emblemScore,
                itemMatchScore = itemScore,
                augmentSynergyScore = augScore,
                boardTempoScore = tempoScore,
                healthFeasibilityScore = healthScore,
                unlockPenalty = unlockPenalty
            )
            val matchPct = computeMatchPercent(breakdown, input, audit)
            val reasonTag = buildReasonTag(spec, input, audit, augScore)
            SolvedComp(spec, audit, breakdown, matchPct, reasonTag)
        }

        val legal = candidates.filter { !it.audit.blockedByUnlock }
        val pool = if (legal.size >= limit) legal else candidates
        val top = pool.sortedByDescending { it.score.total }.take(limit)

        // Phase 2: attach full dynamic Beam Search unlock boards (Smeech / Trait Ladder) only to Top 3
        return top.map { solved ->
            val fullAudit = BoardAuditor.audit(solved.spec, input, bundle, includeDynamicUnlockBoards = true)
            solved.copy(audit = fullAudit)
        }
    }

    fun compareAugments(
        augmentIds: List<String>,
        input: MatchInputState
    ): List<AugmentComparisonResult> {
        val sd = bundle.staticData
        val mb = bundle.metaBrain
        val stageKey = when {
            input.stage.startsWith("2-") -> "2-1"
            input.stage.startsWith("3-") -> "3-2"
            else -> "4-2"
        }
        val emblemTraits = input.emblems.filter { it.count > 0 }.map { it.traitId }.toSet()
        val encounterTags = mb.encountersById[input.encounterId]?.tags.orEmpty().toSet()
        val ownedTraitCounts = HashMap<String, Int>()
        input.ownedChamps.forEach { (cid, stars) ->
            if (stars > 0) {
                sd.champsById[cid]?.traitIds?.forEach { tid ->
                    ownedTraitCounts[tid] = (ownedTraitCounts[tid] ?: 0) + 1
                }
            }
        }
        val hasItemsCount = input.itemCounts.values.sum()

        return augmentIds.distinct().take(3).mapNotNull { aid ->
            val info = sd.augmentsById[aid] ?: return@mapNotNull null
            val rating = mb.augmentRatingsById[aid]

            val base = (rating?.scoresByStage?.get(stageKey)?.toDouble()
                ?: fallbackAugmentScore(info.tier, info.tags, stageKey))
            var bonus = 0.0
            val tags = (rating?.synergyTags.orEmpty() + info.tags).toSet()
            val reasons = ArrayList<String>()

            if ("EMBLEM" in encounterTags && ("TRAIT_LADDER" in tags || "EMBLEM" in tags)) {
                bonus += 8.0
                reasons.add("cộng hưởng Kỳ Ngộ Cổng Ấn")
            }
            if ("PRISMATIC_LOBBY" in encounterTags && "LEVEL_UP" in tags) {
                bonus += 4.0
            }

            val matchedEmblemTraits = tags
                .filter { it.startsWith("TRAIT:") }
                .map { it.removePrefix("TRAIT:") }
                .filter { it in emblemTraits }
            if (matchedEmblemTraits.isNotEmpty()) {
                val tNames = matchedEmblemTraits.joinToString(", ") { sd.traitsById[it]?.nameVi ?: it }
                bonus += 12.0
                reasons.add("khớp Ấn $tNames")
            }

            val matchedOwnedTraits = tags
                .filter { it.startsWith("TRAIT:") }
                .map { it.removePrefix("TRAIT:") }
                .filter { (ownedTraitCounts[it] ?: 0) >= 2 }
            if (matchedOwnedTraits.isNotEmpty() && matchedEmblemTraits.isEmpty()) {
                val tNames = matchedOwnedTraits.joinToString(", ") { sd.traitsById[it]?.nameVi ?: it }
                bonus += 8.0
                reasons.add("hợp khung $tNames đang có")
            }

            if (input.hpStatus == HpStatus.LOW) {
                if ("COMBAT" in tags || "REROLL" in tags) {
                    bonus += 7.0
                    reasons.add("cứu Top 4 ngay khi máu thấp")
                }
                if ("ECON" in tags && "COMBAT" !in tags) {
                    bonus -= if (stageKey == "4-2") 22.0 else 12.0
                    reasons.add("quá tham lam khi máu <35")
                }
                if (aid == "DA_GoldenEgg") bonus -= 30.0
            } else if (input.hpStatus == HpStatus.HEALTHY && stageKey == "2-1" && "ECON" in tags) {
                bonus += 4.0
                reasons.add("máu khỏe đẩy Fast 9")
            }

            if ("ITEMS" in tags && hasItemsCount <= 2) {
                bonus += 5.0
                reasons.add("bổ sung đồ đang thiếu")
            }
            if ("EMBLEM" in tags && input.emblems.isNotEmpty()) {
                bonus += 5.0
                reasons.add("khuếch đại bộ Ấn hiện có")
            }
            if ("FOURCING" in tags && input.level >= 6) bonus += 4.0

            val baseInt = base.roundToInt()
            val bonusInt = bonus.roundToInt()
            val finalScore = (baseInt + bonusInt).coerceIn(35, 100)
            val grade = gradeOf(finalScore)
            val baseReason = rating?.reasonVi ?: "Chấm theo bậc ${info.tier.labelVi} & nhịp vòng $stageKey."
            val fullReason = if (reasons.isNotEmpty()) {
                "${reasons.joinToString(" • ").replaceFirstChar { it.uppercase() }}. $baseReason"
            } else baseReason

            AugmentComparisonResult(
                apiName = aid,
                nameVi = info.nameVi,
                tier = info.tier,
                grade = grade,
                baseScore = baseInt,
                contextBonus = bonusInt,
                score = finalScore,
                descFullVi = info.descShort, // FULL untruncated Vietnamese text!
                reasonVi = fullReason
            )
        }.sortedByDescending { it.score }
    }

    /**
     * So sánh 3 Tạo Tác hoặc 3 Đồ Ánh Sáng đang hiện ở Lò Rèn, kèm chỉ định tướng cầm mạnh nhất.
     */
    fun compareSpecialItems(
        itemIds: List<String>,
        input: MatchInputState,
        topComp: SolvedComp?
    ): List<SpecialItemComparisonResult> {
        val sd = bundle.staticData
        val mb = bundle.metaBrain
        val carry = topComp?.audit?.finalBoard?.firstOrNull { it.role == "CARRY" }?.champion
        val tank = topComp?.audit?.finalBoard?.firstOrNull { it.role == "TANK" }?.champion
        val fighter = topComp?.audit?.finalBoard?.firstOrNull { it.role == "FIGHTER" }?.champion

        val tankKeywords = listOf("giáp", "khiên", "máu", "thú tượng", "vuốt", "bất khuất", "đại hãn", "tâm linh", "búa tiến công", "lời thề", "ấm")
        val apKeywords = listOf("găng bảo thạch", "mũ phù thủy", "shojin", "bùa xanh", "manazane", "ludens", "bão tố", "lưỡng cực", "kiếm tai ương", "trượng", "đá hắc hóa", "lõi bình minh")
        val bruiserKeywords = listOf("tử thần", "rìu", "sterak", "quyền năng", "tam luyện", "bạch ngân", "đao tím", "tai ương")
        val topTierArtifacts = setOf(
            "DA_Artifact_ZhonyasParadox", "DA_Artifact_Manazane", "DA_Artifact_BlightingJewel",
            "DA_Artifact_LightshieldCrest", "DA_Artifact_MogulsMail", "DA_Artifact_InfinityForce",
            "DA_Artifact_NavoriFlickerblade", "DA_Artifact_RapidFireCannon", "DA_Artifact_Fishbones"
        )

        return itemIds.distinct().take(3).mapNotNull { iid ->
            val info = sd.itemsById[iid] ?: return@mapNotNull null
            val lowName = info.nameVi.lowercase()
            val isTank = tankKeywords.any { it in lowName }
            val isAp = apKeywords.any { it in lowName }
            val isBruiser = bruiserKeywords.any { it in lowName }

            val holder = when {
                isTank -> tank ?: fighter ?: carry
                isBruiser -> fighter ?: tank ?: carry
                else -> carry ?: fighter ?: tank
            }
            var score = when (info.category) {
                ItemCategory.RADIANT -> 86
                ItemCategory.ARTIFACT -> if (iid in topTierArtifacts) 88 else 78
                else -> 72
            }

            val holderForbidden = holder?.let { mb.unitRulesById[it.apiName]?.forbiddenItems.orEmpty() }.orEmpty()
            val isBadOverlap = when {
                holder?.apiName == "DA_Zeri19" && ("cuồng đao" in lowName || "cung xanh" in lowName || "shojin" in lowName || "bùa xanh" in lowName || "manazane" in lowName) -> true
                holder?.apiName == "DA_Vladimir19" && ("huyết kiếm" in lowName || "kiếm súng" in lowName) -> true
                holder?.apiName == "DA_TwistedFate19" && ("quỷ thư" in lowName || "bùa đỏ" in lowName || "giáp lửa" in lowName) -> true
                iid in holderForbidden -> true
                else -> false
            }
            if (isBadOverlap) score -= 22
            if (info.category == ItemCategory.RADIANT && topComp != null) {
                val baseId = iid.replace("Radiant", "").replace("_Radiant", "")
                val bisMatch = topComp.spec.coreItemsByUnit[holder?.apiName].orEmpty().any { it.startsWith(baseId) }
                if (bisMatch) score += 10
            }
            if (input.hpStatus == HpStatus.LOW && (isTank || "ánh sáng" in lowName)) score += 3

            val finalScore = score.coerceIn(40, 99)
            val reason = when {
                isBadOverlap -> "Trùng chỉ số / nội tại trên ${holder?.nameVi ?: "carry"} — cân nhắc chuyển tướng hoặc chọn món khác."
                isTank -> "Tối ưu tuyến đầu, giữ giao tranh lâu cho ${holder?.nameVi ?: "Tank chính"}."
                isAp -> "Bùng sát thương phép cho ${holder?.nameVi ?: "AP Carry"}."
                isBruiser -> "Cực hợp đấu sĩ cận chiến (${holder?.nameVi ?: "Đấu sĩ"})."
                else -> "Đồ sát thương chuẩn nâng trần ${holder?.nameVi ?: "Carry chính"}."
            }
            SpecialItemComparisonResult(
                apiName = iid,
                nameVi = info.nameVi,
                category = info.category,
                grade = gradeOf(finalScore),
                score = finalScore,
                bestHolderVi = holder?.nameVi ?: "Carry / Tank chính",
                reasonVi = reason
            )
        }.sortedByDescending { it.score }
    }

    private fun gradeOf(score: Int): String = when {
        score >= 92 -> "S+"
        score >= 84 -> "S"
        score >= 75 -> "A"
        score >= 65 -> "B"
        else -> "C"
    }

    private fun fallbackAugmentScore(tier: AugmentTier, tags: List<String>, stageKey: String): Double {
        var base = when (tier) {
            AugmentTier.PRISMATIC -> 78.0
            AugmentTier.GOLD -> 72.0
            AugmentTier.SILVER -> 66.0
        }
        if ("ECON" in tags) base += if (stageKey == "2-1") 8.0 else if (stageKey == "3-2") 2.0 else -8.0
        if ("COMBAT" in tags) base += if (stageKey == "4-2") 7.0 else 2.0
        if ("EMBLEM" in tags) base += 5.0
        if ("REROLL" in tags) base += if (stageKey == "2-1") 4.0 else 0.0
        return base
    }

    private fun computeBaseMetaPower(spec: MetaCompSpec): Double {
        val tierBonus = when (spec.tier.uppercase()) {
            "S+" -> 12.0
            "S" -> 8.0
            "A" -> 4.0
            "B" -> 0.0
            else -> -4.0
        }
        return 20.0 + tierBonus + (4.6 - spec.avgPlacement) * 14.0 + spec.top1Rate * 0.45
    }

    private fun computeEmblemSynergy(
        spec: MetaCompSpec,
        input: MatchInputState,
        audit: AuditResult
    ): Double {
        if (input.emblems.isEmpty()) return 0.0
        var score = 0.0
        for (ea in audit.emblemAudits) {
            val syn = spec.emblemSynergies[ea.traitId] ?: 0
            score += when (ea.status) {
                EmblemAuditStatus.ACTIVE_OK -> 12.0 * ea.count + syn * 0.85
                EmblemAuditStatus.SWAPPED_TO_FIT -> 10.5 * ea.count + syn * 0.65
                EmblemAuditStatus.SKIPPED_WITH_REASON -> -18.0 * ea.count
            }
        }
        return score
    }

    private fun computeAugmentAndEncounterSynergy(
        spec: MetaCompSpec,
        augTags: Set<String>,
        encounterTags: Set<String>,
        input: MatchInputState
    ): Double {
        var score = 0.0
        val allTags = augTags + encounterTags

        // Special Trait Ladder rules
        if (input.hasTraitLadder && spec.id == "trait_ladder_13_jazz") {
            score += 48.0
        }
        // Duplicator Deal bans 3-star -> push away from Reroll!
        if (input.hasNo3Star) {
            score += when (spec.playstyle) {
                Playstyle.REROLL_6, Playstyle.REROLL_7 -> -40.0
                Playstyle.FAST_9, Playstyle.FAST_8 -> 12.0
                else -> 4.0
            }
        }
        // Double Trouble favors Reroll
        if ("DOUBLE_TROUBLE" in augTags && spec.playstyle in setOf(Playstyle.REROLL_6, Playstyle.REROLL_7)) {
            score += 18.0
        }
        // Free Seraphine encounter
        if ("FREE_SERAPHINE" in encounterTags && spec.id == "seraguards") {
            score += 20.0
        }
        // Prismatic Tour boosts matching vertical trait comp
        input.activePrismaticTourId?.let { ptId ->
            val targetTrait = bundle.metaBrain.prismaticTourQuests
                .firstOrNull { ptId.startsWith(it.augmentPrefix) }?.traitId
            if (targetTrait != null && targetTrait in spec.coreTraits) {
                score += 36.0
            }
        }

        if (input.econRich || input.goldBucket == GoldBucket.HIGH_GT50 || "ECON" in allTags || "LEVEL_UP" in allTags) {
            score += when (spec.playstyle) {
                Playstyle.FAST_9 -> 14.0
                Playstyle.FAST_8 -> 8.0
                Playstyle.VERTICAL -> 6.0
                else -> -2.0
            }
        }
        if ("REROLL" in augTags && !input.hasNo3Star) {
            score += when (spec.playstyle) {
                Playstyle.REROLL_6, Playstyle.REROLL_7 -> 16.0
                else -> -3.0
            }
        }
        if ("FOURCING" in augTags && spec.playstyle == Playstyle.FAST_8) score += 9.0
        for (pref in spec.preferredAugmentTags) {
            if (pref in allTags) score += if (pref.startsWith("TRAIT:")) 10.0 else 4.0
        }
        return score
    }

    private fun computeBoardTempo(
        spec: MetaCompSpec,
        audit: AuditResult,
        stageNum: Int
    ): Double {
        var score = 0.0
        for (u in audit.finalBoard) {
            if (u.ownedStars <= 0) continue
            val isRerollCarry = spec.playstyle in setOf(Playstyle.REROLL_6, Playstyle.REROLL_7) &&
                u.role == "CARRY" && u.champion.cost <= 3
            score += when (u.ownedStars) {
                3 -> if (isRerollCarry) 24.0 else 12.0
                2 -> if (isRerollCarry && stageNum <= 3) 14.0 else 6.0
                else -> if (u.priority >= 9) 3.5 else 1.5
            }
        }
        return score
    }

    private fun computeHealthFeasibility(
        spec: MetaCompSpec,
        input: MatchInputState,
        stageNum: Int
    ): Double {
        var adj = when (input.hpStatus) {
            HpStatus.LOW -> when (spec.playstyle) {
                Playstyle.FAST_9 -> -38.0
                Playstyle.VERTICAL -> if (spec.targetLevel >= 9) -32.0 else 6.0
                Playstyle.FAST_8 -> 12.0
                Playstyle.REROLL_7 -> 16.0
                Playstyle.REROLL_6 -> 12.0
            }
            HpStatus.OK -> if (spec.playstyle == Playstyle.FAST_9 && stageNum >= 4 && !input.econRich && input.goldBucket != GoldBucket.HIGH_GT50) -12.0 else 2.0
            HpStatus.HEALTHY -> if (spec.playstyle == Playstyle.FAST_9) 4.0 else 0.0
        }
        if (input.streak == StreakType.WIN && spec.playstyle == Playstyle.FAST_9) adj += 4.0
        if (input.streak == StreakType.LOSS && input.hpStatus == HpStatus.LOW && spec.targetLevel <= 7) adj += 4.0
        return adj
    }

    private fun collectUserAugmentTags(input: MatchInputState): Set<String> {
        val tags = HashSet<String>()
        for (aid in input.augmentIds) {
            bundle.staticData.augmentsById[aid]?.tags?.let { tags.addAll(it) }
            bundle.metaBrain.augmentRatingsById[aid]?.synergyTags?.let { tags.addAll(it) }
        }
        return tags
    }

    private fun computeMatchPercent(
        score: ScoreBreakdown,
        input: MatchInputState,
        audit: AuditResult
    ): Int {
        if (audit.blockedByUnlock) return 20
        val hasInput = input.emblems.isNotEmpty() || input.ownedChamps.isNotEmpty() ||
            input.itemCounts.isNotEmpty() || input.augmentIds.isNotEmpty()
        val raw = if (!hasInput) 62 + (score.baseMetaPower - 30) * 1.15 else 58 + (score.total - 35) * 0.72
        return raw.roundToInt().coerceIn(30, 99)
    }

    private fun buildReasonTag(
        spec: MetaCompSpec,
        input: MatchInputState,
        audit: AuditResult,
        augScore: Double
    ): String {
        val totalEmb = input.emblems.sumOf { it.count }
        return when {
            audit.blockedByUnlock -> "Bị khóa (${audit.blockedUnlockNames.joinToString(", ")})"
            input.hasTraitLadder && spec.id == "trait_ladder_13_jazz" ->
                input.traitLadderBranch?.shortVi ?: "Thứ Hạng Tộc Hệ"
            input.hpStatus == HpStatus.LOW && spec.targetLevel <= 8 -> "Cứu Top 4 Cấp ${spec.targetLevel}"
            totalEmb > 0 && audit.skippedEmblemsCount == 0 -> "Ăn trọn ${audit.activeEmblemsCount}/$totalEmb Ấn"
            audit.ownedItemHits >= 2 -> "Khớp ${audit.ownedItemHits} đồ đã ghép"
            augScore >= 12.0 -> "Cộng hưởng Lõi/Kỳ Ngộ"
            spec.playstyle == Playstyle.FAST_9 -> "Trần Top 1 Exodia"
            spec.playstyle in setOf(Playstyle.REROLL_6, Playstyle.REROLL_7) -> "Khung Slow Roll 3★"
            else -> "Chuẩn meta ${spec.tier}"
        }
    }

    private fun parseStageNumber(stage: String): Int = stage.substringBefore("-").toIntOrNull() ?: 2
}
