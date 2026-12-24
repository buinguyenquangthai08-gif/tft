package com.tftcompanion.overlay.engine

import com.tftcompanion.overlay.data.AugmentTier
import com.tftcompanion.overlay.data.HpStatus
import com.tftcompanion.overlay.data.MatchInputState
import com.tftcompanion.overlay.data.MetaCompSpec
import com.tftcompanion.overlay.data.Playstyle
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
    val score: Int,    // 0..100
    val reasonVi: String
)

/**
 * Bộ giải toán học TFT Challenger Offline (Style-Agnostic Max-EV, < 20ms trên điện thoại).
 */
class OfflineTftSolver(private val bundle: TftBundle) {

    fun solve(input: MatchInputState, limit: Int = 3): List<SolvedComp> {
        val augmentTags = collectUserAugmentTags(input)
        val stageNum = parseStageNumber(input.stage)

        val candidates = bundle.metaBrain.comps.map { spec ->
            val audit = BoardAuditor.audit(spec, input, bundle)
            val baseMeta = computeBaseMetaPower(spec)
            val emblemScore = computeEmblemSynergy(spec, input, audit)
            val itemScore = (audit.ownedItemHits * 6.5) + (audit.craftableItemHits * 3.0) -
                audit.forbiddenOwnedItemPenalties
            val augScore = computeAugmentSynergy(spec, augmentTags, input)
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

        // Ưu tiên tuyệt đối các bài hợp pháp (không bị khóa EARLY_STACK); chỉ trả bài bị khóa nếu hết lựa chọn.
        val legal = candidates.filter { !it.audit.blockedByUnlock }
        val pool = if (legal.size >= limit) legal else candidates
        return pool.sortedByDescending { it.score.total }.take(limit)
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

            var score = rating?.scoresByStage?.get(stageKey)?.toDouble()
                ?: fallbackAugmentScore(info.tier, info.tags, stageKey)
            val tags = (rating?.synergyTags.orEmpty() + info.tags).toSet()
            val reasons = ArrayList<String>()

            // Cộng hưởng Ấn đã tick
            val matchedEmblemTraits = tags
                .filter { it.startsWith("TRAIT:") }
                .map { it.removePrefix("TRAIT:") }
                .filter { it in emblemTraits }
            if (matchedEmblemTraits.isNotEmpty()) {
                val tNames = matchedEmblemTraits.joinToString(", ") { sd.traitsById[it]?.nameVi ?: it }
                score += 12.0
                reasons.add("khớp Ấn $tNames")
            }

            // Cộng hưởng Tướng đang cầm trên sân
            val matchedOwnedTraits = tags
                .filter { it.startsWith("TRAIT:") }
                .map { it.removePrefix("TRAIT:") }
                .filter { (ownedTraitCounts[it] ?: 0) >= 2 }
            if (matchedOwnedTraits.isNotEmpty() && matchedEmblemTraits.isEmpty()) {
                val tNames = matchedOwnedTraits.joinToString(", ") { sd.traitsById[it]?.nameVi ?: it }
                score += 8.0
                reasons.add("hợp khung $tNames đang có")
            }

            // Máu thấp: ưu tiên Chiến đấu/Reroll/Hồi phục, phạt nặng Econ tham lam (Golden Egg, Hedge Fund muộn)
            if (input.hpStatus == HpStatus.LOW) {
                if ("COMBAT" in tags || "REROLL" in tags) {
                    score += 7.0
                    reasons.add("cứu Top 4 ngay khi máu thấp")
                }
                if ("ECON" in tags && "COMBAT" !in tags) {
                    score -= if (stageKey == "4-2") 22.0 else 12.0
                    reasons.add("quá tham lam khi máu <35")
                }
                if (aid == "DA_GoldenEgg") {
                    score -= 30.0
                }
            } else if (input.hpStatus == HpStatus.HEALTHY && stageKey == "2-1" && "ECON" in tags) {
                score += 4.0
                reasons.add("máu khỏe đẩy Fast 9")
            }

            // Bối cảnh nhiều/ít đồ
            if ("ITEMS" in tags && hasItemsCount <= 2) {
                score += 5.0
                reasons.add("bổ sung đồ đang thiếu")
            }
            if ("EMBLEM" in tags && input.emblems.isNotEmpty()) {
                score += 5.0
                reasons.add("khuếch đại bộ Ấn hiện có")
            }
            if ("FOURCING" in tags && input.level >= 6) {
                score += 4.0
            }

            val finalScore = score.roundToInt().coerceIn(35, 100)
            val grade = when {
                finalScore >= 92 -> "S+"
                finalScore >= 84 -> "S"
                finalScore >= 75 -> "A"
                finalScore >= 65 -> "B"
                else -> "C"
            }
            val baseReason = rating?.reasonVi ?: info.descShort.ifBlank { "Lõi ${info.tier.labelVi} ổn định vòng $stageKey." }
            val fullReason = if (reasons.isNotEmpty()) {
                "${reasons.joinToString(" • ").replaceFirstChar { it.uppercase() }}. $baseReason"
            } else {
                baseReason
            }

            AugmentComparisonResult(
                apiName = aid,
                nameVi = info.nameVi,
                tier = info.tier,
                grade = grade,
                score = finalScore,
                reasonVi = fullReason
            )
        }.sortedByDescending { it.score }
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
        val avgBonus = (4.6 - spec.avgPlacement) * 14.0
        val top1Bonus = spec.top1Rate * 0.45
        return 20.0 + tierBonus + avgBonus + top1Bonus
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
            when (ea.status) {
                com.tftcompanion.overlay.engine.EmblemAuditStatus.ACTIVE_OK -> {
                    score += 12.0 * ea.count + syn * 0.85
                }
                com.tftcompanion.overlay.engine.EmblemAuditStatus.SWAPPED_TO_FIT -> {
                    score += 10.5 * ea.count + syn * 0.65
                }
                com.tftcompanion.overlay.engine.EmblemAuditStatus.SKIPPED_WITH_REASON -> {
                    score -= 18.0 * ea.count
                }
            }
        }
        return score
    }

    private fun computeAugmentSynergy(
        spec: MetaCompSpec,
        augTags: Set<String>,
        input: MatchInputState
    ): Double {
        var score = 0.0
        if (input.econRich || "ECON" in augTags || "LEVEL_UP" in augTags) {
            score += when (spec.playstyle) {
                Playstyle.FAST_9 -> 14.0
                Playstyle.FAST_8 -> 8.0
                Playstyle.VERTICAL -> 6.0
                else -> -2.0
            }
        }
        if ("REROLL" in augTags) {
            score += when (spec.playstyle) {
                Playstyle.REROLL_6, Playstyle.REROLL_7 -> 16.0
                else -> -3.0
            }
        }
        if ("FOURCING" in augTags && spec.playstyle == Playstyle.FAST_8) {
            score += 9.0
        }
        for (pref in spec.preferredAugmentTags) {
            if (pref in augTags) score += if (pref.startsWith("TRAIT:")) 10.0 else 4.0
        }
        return score
    }

    private fun computeBoardTempo(
        spec: MetaCompSpec,
        audit: AuditResult,
        stageNum: Int
    ): Double {
        var score = 0.0
        // CHỈ cộng điểm cho tướng nằm trong bàn đích cuối trận (Anti-Sunk-Cost!)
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
    ): Double = when (input.hpStatus) {
        HpStatus.LOW -> when (spec.playstyle) {
            Playstyle.FAST_9 -> -38.0
            Playstyle.VERTICAL -> if (spec.targetLevel >= 9) -32.0 else 6.0
            Playstyle.FAST_8 -> 12.0
            Playstyle.REROLL_7 -> 16.0
            Playstyle.REROLL_6 -> 12.0
        }
        HpStatus.OK -> when (spec.playstyle) {
            Playstyle.FAST_9 -> if (stageNum >= 4 && !input.econRich) -12.0 else 0.0
            else -> 2.0
        }
        HpStatus.HEALTHY -> when (spec.playstyle) {
            Playstyle.FAST_9 -> 4.0
            else -> 0.0
        }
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
        val raw = if (!hasInput) {
            62 + (score.baseMetaPower - 30) * 1.15
        } else {
            58 + (score.total - 35) * 0.72
        }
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
            input.hpStatus == HpStatus.LOW && spec.targetLevel <= 8 -> "Cứu Top 4 Cấp ${spec.targetLevel}"
            totalEmb > 0 && audit.skippedEmblemsCount == 0 -> "Ăn trọn ${audit.activeEmblemsCount}/$totalEmb Ấn"
            audit.ownedItemHits >= 2 -> "Khớp ${audit.ownedItemHits} đồ đã ghép"
            augScore >= 12.0 -> "Cộng hưởng Lõi cực mạnh"
            spec.playstyle == Playstyle.FAST_9 -> "Trần Top 1 Exodia"
            spec.playstyle in setOf(Playstyle.REROLL_6, Playstyle.REROLL_7) -> "Khung Slow Roll dễ 3★"
            else -> "Chuẩn meta ${spec.tier}"
        }
    }

    private fun parseStageNumber(stage: String): Int =
        stage.substringBefore("-").toIntOrNull() ?: 2
}
