package com.tftcompanion.overlay.engine

import com.tftcompanion.overlay.data.ChampionInfo
import com.tftcompanion.overlay.data.EmblemKind
import com.tftcompanion.overlay.data.ItemCategory
import com.tftcompanion.overlay.data.MatchInputState
import com.tftcompanion.overlay.data.MetaCompSpec
import com.tftcompanion.overlay.data.TftBundle
import com.tftcompanion.overlay.data.UnlockGuideEntry
import com.tftcompanion.overlay.data.UnlockMutexRules
import com.tftcompanion.overlay.data.UnlockType

enum class EmblemAuditStatus {
    ACTIVE_OK,
    SWAPPED_TO_FIT,
    SKIPPED_WITH_REASON
}

data class ResolvedUnit(
    val champion: ChampionInfo,
    val role: String,
    val priority: Int,
    val ownedStars: Int,
    val needsInstantUnlock: Boolean,
    val needsEarlyStack: Boolean,
    val swappedInForTraitId: String? = null
)

data class TraitStatus(
    val traitId: String,
    val nameVi: String,
    val isUnique: Boolean,
    val countsByStarLevel: Boolean,
    val count: Int,
    val activeBreakpoint: Int,
    val nextBreakpoint: Int?
) {
    val isActive: Boolean get() = activeBreakpoint > 0
}

data class EmblemAuditEntry(
    val traitId: String,
    val traitNameVi: String,
    val kind: EmblemKind,
    val count: Int,
    val totalWithBoard: Int,
    val activeBreakpoint: Int,
    val nextBreakpoint: Int?,
    val status: EmblemAuditStatus,
    val holderNameVi: String? = null,
    val swapNoteVi: String? = null,
    val reasonVi: String
)

data class TemporaryHolder(
    val champion: ChampionInfo,
    val stars: Int,
    val sellAdviceVi: String
)

data class RecommendedItemState(
    val apiName: String,
    val nameVi: String,
    val owned: Boolean,
    val craftable: Boolean
)

data class UnitItemPlan(
    val unitApiName: String,
    val unitNameVi: String,
    val role: String,
    val items: List<RecommendedItemState>
)

data class AuditResult(
    val finalBoard: List<ResolvedUnit>,
    val totalSlotsUsed: Int,
    val targetSlots: Int,
    val regularTraits: List<TraitStatus>,
    val uniqueTraits: List<TraitStatus>,
    val emblemAudits: List<EmblemAuditEntry>,
    val swapMessages: List<String>,
    val blockedByUnlock: Boolean,
    val blockedUnlockNames: List<String>,
    val instantUnlockGuides: List<UnlockGuideEntry>,
    val temporaryHolders: List<TemporaryHolder>,
    val unitItemPlans: List<UnitItemPlan>,
    val forbiddenWarnings: List<String>,
    val looseEmblemAssignments: List<String>,
    val activeEmblemsCount: Int,
    val skippedEmblemsCount: Int,
    val ownedItemHits: Int,
    val craftableItemHits: Int,
    val forbiddenOwnedItemPenalties: Int,
    val craftPlan: ComponentCraftPlan,
    val smeechUnlockPlan: SmeechUnlockBoardPlan? = null,
    val traitLadderPlan: TraitLadderPlan? = null,
    val vladimirSoloTankVi: String? = null,
    val guFengXayahHintVi: String? = null,
    val hitmakerTipVi: String? = null
)

/**
 * Cổng Kiểm Toán Số Học 6 Lớp chuẩn TFT Challenger v3 (100% deterministic, thuần Kotlin):
 * 1. Strict Unlock Whitelist + Khóa chéo Akali K/DA <-> Akali TD
 * 2. Endgame Purity (finalBoard vs temporaryHolders)
 * 3. Slot Check (Baron Nashor = 2 slot + Vương Miện +1 slot)
 * 4. Zero-Dead-Emblem Dynamic Swapper + tối ưu tướng cầm Ấn Rời
 * 5. Trait Math Verification (qua TraitCalculator, tính sao K/DA & tách Hệ Thường / Độc Nhất)
 * 6. ComponentCraftSolver & Zero-Overlap Item Auditor + Dynamic Unlock Boards (Smeech/Vladimir/Trait Ladder)
 */
object BoardAuditor {

    private val ROLE_ORDER = mapOf("TANK" to 0, "FIGHTER" to 1, "SUPPORT" to 2, "CARRY" to 3)
    private val BURN_ITEMS = setOf("DA_Morellonomicon", "DA_RedBuff", "DA_SunfireCape")
    private val ARMOR_SHRED_ITEMS = setOf("DA_LastWhisper", "DA_Evenshroud")
    private val MR_SHRED_ITEMS = setOf("DA_VoidStaff", "DA_IonicSpark")

    private val TANK_EMBLEM_TRAITS = setOf(
        "DA_Juggernaut19", "DA_Bodyguard19", "DA_Frontman19", "DA_OceanSong19"
    )
    private val OFFENSIVE_EMBLEM_TRAITS = setOf(
        "DA_Mosher19", "DA_Swiftstriker19", "DA_Arcanist19", "DA_Hitmaker19",
        "DA_Trickshot19", "DA_Renegade19", "DA_DemonVision19", "DA_TrueDamage19"
    )

    fun audit(
        comp: MetaCompSpec,
        input: MatchInputState,
        bundle: TftBundle,
        includeDynamicUnlockBoards: Boolean = false
    ): AuditResult {
        val sd = bundle.staticData
        val mb = bundle.metaBrain
        val champs = sd.champsById
        val traits = sd.traitsById
        val items = sd.itemsById

        val working = ArrayList<MutableSlot>()
        for (spec in comp.finalBoard) {
            val ch = champs[spec.apiName] ?: continue
            working.add(MutableSlot(ch, spec.role, spec.priority, spec.swappable, null))
        }

        // Layer 3: Slot Check (+1 Vương Miện Chiến Thuật nếu tick)
        val targetSlots = comp.targetLevel + if (input.extraSlot) 1 else 0
        val emblemCounts = input.emblems
            .filter { it.count > 0 && it.traitId.isNotBlank() }
            .groupBy { it.traitId }
            .mapValues { (_, list) -> list.sumOf { it.count } }

        while (usedSlots(working) < targetSlots) {
            val curSummary = TraitCalculator.calculate(
                working.map { it.champ }, emblemCounts, sd,
                starOverrides = input.ownedChamps, assumeKdaTwoStar = false, sonaExtraTraitId = input.sonaExtraTraitId
            )
            val bestFlex = pickBestFlexChampion(working, curSummary.countsByTraitId, emblemCounts, input, comp, bundle)
                ?: break
            working.add(MutableSlot(bestFlex, guessRole(bestFlex), 5, true, "EXTRA_SLOT"))
        }

        // Layer 4: Zero-Dead-Emblem Dynamic Swapper
        val swapMessages = ArrayList<String>()
        val swappedTraits = HashSet<String>()
        val isEarlyStage21 = input.stage == "2-1"

        if (emblemCounts.isNotEmpty()) {
            for (pass in 0 until 4) {
                val curSummary = TraitCalculator.calculate(
                    working.map { it.champ }, emblemCounts, sd,
                    starOverrides = input.ownedChamps, sonaExtraTraitId = input.sonaExtraTraitId
                )
                val broken = emblemCounts.keys.filter { tid ->
                    isEmblemAwkward(tid, curSummary.countsByTraitId[tid] ?: 0, traits[tid]?.breakpoints.orEmpty())
                }
                if (broken.isEmpty()) break

                var improved = false
                for (tid in broken) {
                    val swap = findBestSwapForTrait(tid, working, emblemCounts, input, comp, bundle)
                    if (swap != null) {
                        val oldUnit = working[swap.slotIndex].champ
                        val newUnit = swap.candidate
                        val traitVi = traits[tid]?.nameVi ?: tid
                        working[swap.slotIndex] = MutableSlot(
                            champ = newUnit,
                            role = working[swap.slotIndex].role,
                            priority = maxOf(6, newUnit.cost + 2),
                            swappable = false,
                            swappedInForTraitId = tid
                        )
                        swappedTraits.add(tid)
                        swapMessages.add(
                            "🔧 Đã tự tối ưu: thay ${oldUnit.nameVi} → ${newUnit.nameVi} để ăn trọn Ấn $traitVi (0 Ấn chết)."
                        )
                        improved = true
                        break
                    }
                }
                if (!improved) break
            }
        }

        // Layer 5: Exact Trait Math Verification via TraitCalculator
        val traitSummary = TraitCalculator.calculate(
            champions = working.map { it.champ },
            emblemCounts = emblemCounts,
            sd = sd,
            starOverrides = input.ownedChamps,
            sonaExtraTraitId = input.sonaExtraTraitId
        )
        val finalCounts = traitSummary.countsByTraitId
        val regularTraits = ArrayList<TraitStatus>()
        val uniqueTraits = ArrayList<TraitStatus>()
        for ((tid, count) in finalCounts) {
            val tInfo = traits[tid] ?: continue
            val bps = tInfo.breakpoints.sorted()
            val activeBp = bps.lastOrNull { count >= it } ?: 0
            val nextBp = bps.firstOrNull { it > count }
            val status = TraitStatus(tid, tInfo.nameVi, tInfo.isUnique, tInfo.countsByStarLevel, count, activeBp, nextBp)
            if (tInfo.isUnique) uniqueTraits.add(status) else regularTraits.add(status)
        }
        regularTraits.sortWith(
            compareByDescending<TraitStatus> { it.isActive }
                .thenByDescending { it.activeBreakpoint }
                .thenByDescending { it.count }
                .thenBy { it.nameVi }
        )
        uniqueTraits.sortBy { it.nameVi }

        // Per-emblem audit & optimal loose emblem holders
        val emblemAudits = ArrayList<EmblemAuditEntry>()
        val looseAssignments = ArrayList<String>()
        var activeEmblems = 0
        var skippedEmblems = 0
        val usedHolders = HashSet<String>()

        for (emb in input.emblems.filter { it.count > 0 && it.traitId.isNotBlank() }) {
            val tInfo = traits[emb.traitId]
            val tName = tInfo?.nameVi ?: emb.traitId
            val bps = tInfo?.breakpoints.orEmpty().sorted()
            val total = finalCounts[emb.traitId] ?: emb.count
            val activeBp = bps.lastOrNull { total >= it } ?: 0
            val nextBp = bps.firstOrNull { it > total }
            val awkward = isEmblemAwkward(emb.traitId, total, bps)

            val holder = if (emb.kind == EmblemKind.LOOSE) {
                pickOptimalEmblemHolder(emb.traitId, working, usedHolders)?.also { usedHolders.add(it.apiName) }
            } else null

            val status = when {
                awkward -> EmblemAuditStatus.SKIPPED_WITH_REASON
                emb.traitId in swappedTraits -> EmblemAuditStatus.SWAPPED_TO_FIT
                else -> EmblemAuditStatus.ACTIVE_OK
            }
            if (status == EmblemAuditStatus.SKIPPED_WITH_REASON) skippedEmblems += emb.count
            else activeEmblems += emb.count

            val holderText = holder?.nameVi
            val kindLabel = if (emb.kind == EmblemKind.LOOSE) {
                if (holderText != null) "Rời → lắp cho $holderText" else "Rời"
            } else "Đá"
            if (emb.kind == EmblemKind.LOOSE && holderText != null) {
                looseAssignments.add("Ấn $tName ×${emb.count} → lắp lên $holderText")
            }

            val reason = when (status) {
                EmblemAuditStatus.ACTIVE_OK -> when {
                    emb.traitId == "DA_Heartsteel19" && activeBp >= 3 ->
                        "✅ Ấn $tName [$kindLabel] — Kích $activeBp $tName ($total/$activeBp, +3% Chống Chịu/Ấn)"
                    activeBp > 0 ->
                        "✅ Ấn $tName [$kindLabel] — Kích $activeBp $tName ($total/$activeBp)"
                    else ->
                        "✅ Ấn $tName [$kindLabel] — Đang đóng góp mốc ($total/${nextBp ?: total})"
                }
                EmblemAuditStatus.SWAPPED_TO_FIT -> {
                    val targetBp = if (activeBp > 0) activeBp else (nextBp ?: total)
                    "🔧 Ấn $tName [$kindLabel] — Tự thay slot kích $targetBp $tName ($total/$targetBp, 0 Ấn chết)"
                }
                EmblemAuditStatus.SKIPPED_WITH_REASON -> {
                    val need = nextBp ?: bps.firstOrNull() ?: 2
                    "⚠️ Chủ động bỏ Ấn $tName ($total/$need): thay thêm tướng sẽ phá khung hệ lõi hoặc giảm lực chiến tổng."
                }
            }
            emblemAudits.add(
                EmblemAuditEntry(
                    emb.traitId, tName, emb.kind, emb.count, total, activeBp, nextBp,
                    status, holderText,
                    if (status == EmblemAuditStatus.SWAPPED_TO_FIT) "Đã thay tướng tối ưu" else null,
                    reason
                )
            )
        }

        // Layer 1: Strict Unlock Whitelist + Akali cross-lock check
        val blockedUnlockNames = ArrayList<String>()
        val instantUnlockGuides = ArrayList<UnlockGuideEntry>()
        val resolvedUnits = working.map { slot ->
            val ch = slot.champ
            val excluded = UnlockMutexRules.isMutuallyExcluded(input.unlockedChampIds, ch.apiName)
            val isUnlocked = (ch.unlockType == UnlockType.OPEN || ch.apiName in input.unlockedChampIds) && !excluded
            val needsEarly = (ch.unlockType == UnlockType.EARLY_STACK && !isUnlocked) || excluded
            val needsInstant = ch.unlockType == UnlockType.INSTANT_1_ROUND && !isUnlocked
            if (needsEarly && !isEarlyStage21) {
                blockedUnlockNames.add(ch.nameVi)
            } else if (excluded) {
                blockedUnlockNames.add("${ch.nameVi} (bị khóa chéo)")
            }
            if ((needsInstant || needsEarly) && !isUnlocked) {
                mb.unlockGuideById[ch.apiName]?.let { instantUnlockGuides.add(it) }
            }
            ResolvedUnit(
                champion = ch,
                role = slot.role,
                priority = slot.priority,
                ownedStars = input.ownedChamps[ch.apiName] ?: 0,
                needsInstantUnlock = needsInstant,
                needsEarlyStack = needsEarly,
                swappedInForTraitId = slot.swappedInForTraitId
            )
        }.sortedWith(
            compareBy<ResolvedUnit> { ROLE_ORDER[it.role] ?: 9 }
                .thenByDescending { it.priority }
                .thenByDescending { it.champion.cost }
        )

        // Layer 2: Endgame Purity — owned units NOT in finalBoard go strictly to temporaryHolders
        val finalIds = resolvedUnits.map { it.champion.apiName }.toSet()
        val temporaryHolders = input.ownedChamps.entries
            .filter { (cid, stars) -> stars > 0 && cid !in finalIds && cid in champs }
            .map { (cid, stars) ->
                val ch = champs.getValue(cid)
                val sellAdvice = when {
                    ch.cost <= 2 -> "Tướng đệm giữ máu/cầm đồ hộ — bán xả ở 3-7 / 4-2 khi lên Cấp 8."
                    ch.cost == 3 -> "Giữ tạm chuyển đồ — bán khi roll hoàn thiện carry ${comp.targetLevel}g."
                    else -> "Tướng tạm/xoay bài — thay ngay khi bắt đúng khung bàn đích."
                }
                TemporaryHolder(ch, stars, sellAdvice)
            }
            .sortedBy { it.champion.cost }

        // Layer 6: ComponentCraftSolver + Zero-Overlap Item Auditor
        val craftPlan = ComponentCraftSolver.solve(comp, finalIds, input, bundle)
        val ownedComponents = HashMap<String, Int>()
        val ownedFullItems = HashSet<String>()
        for ((iid, cnt) in input.itemCounts) {
            if (cnt <= 0) continue
            val info = items[iid] ?: continue
            if (info.category == ItemCategory.COMPONENT) ownedComponents[iid] = (ownedComponents[iid] ?: 0) + cnt
            else ownedFullItems.add(iid)
        }

        val unitItemPlans = ArrayList<UnitItemPlan>()
        val forbiddenWarnings = LinkedHashSet<String>()
        var ownedItemHits = 0
        var craftableItemHits = 0
        var forbiddenOwnedPenalties = 0

        val activeTraitCounts = regularTraits.associate { it.traitId to it.count }
        val activeTraitRules = mb.traitAntiOverlapRules.filter { (activeTraitCounts[it.traitId] ?: 0) >= it.minCount }
        val teamBurnSources = ArrayList<String>()

        for (unit in resolvedUnits) {
            val ch = unit.champion
            val recommendedIds = comp.coreItemsByUnit[ch.apiName].orEmpty()
            val uRule = mb.unitRulesById[ch.apiName]

            if (recommendedIds.isNotEmpty()) {
                val itemStates = recommendedIds.map { iid ->
                    val info = items[iid]
                    val nameVi = info?.nameVi ?: iid
                    val isOwned = iid in ownedFullItems
                    val isCraftable = !isOwned && info != null && canCraftRecipe(info.recipe, ownedComponents)
                    if (isOwned) ownedItemHits++
                    if (isCraftable) craftableItemHits++
                    RecommendedItemState(iid, nameVi, isOwned, isCraftable)
                }
                unitItemPlans.add(UnitItemPlan(ch.apiName, ch.nameVi, unit.role, itemStates))
            }

            if (uRule != null && uRule.notesVi.isNotBlank()) {
                forbiddenWarnings.add("${ch.nameVi}: ${uRule.notesVi}")
            }
            if (uRule != null) {
                for (bad in uRule.forbiddenItems) {
                    if (bad in ownedFullItems) {
                        val bName = items[bad]?.nameVi ?: bad
                        forbiddenWarnings.add("⛔ Đang cầm đồ trùng chỉ số ($bName) — KHÔNG lắp lên ${ch.nameVi}!")
                        if (unit.role == "CARRY") forbiddenOwnedPenalties += 6
                    }
                }
                if ("BUILT_IN_BURN" in uRule.tags) teamBurnSources.add("${ch.nameVi} (nội tại)")
            }
            // Extra generic check for confirmed manaless units (0/0 mana)
            if (ch.apiName in setOf("DA_Zeri19", "DA_DrMundo19", "DA_BaronNashor19")) {
                if ("DA_BlueBuff" in ownedFullItems || "DA_SpearOfShojin" in ownedFullItems) {
                    forbiddenWarnings.add("⛔ ${ch.nameVi} là tướng 0/0 Mana — CẤM lắp Bùa Xanh / Shojin!")
                }
            }
        }

        for (tr in activeTraitRules) {
            val tName = traits[tr.traitId]?.nameVi ?: tr.traitId
            forbiddenWarnings.add("Tộc/Hệ $tName: ${tr.notesVi}")
            for (bad in tr.forbiddenItems) {
                if (bad in ownedFullItems && resolvedUnits.any { it.role == "CARRY" }) {
                    val bName = items[bad]?.nameVi ?: bad
                    forbiddenWarnings.add("⛔ Đang cầm $bName — hạn chế dồn cho $tName.")
                }
            }
        }

        val ownedBurns = ownedFullItems.filter { it in BURN_ITEMS }
        if (ownedBurns.size >= 2) {
            val names = ownedBurns.joinToString(" + ") { items[it]?.nameVi ?: it }
            forbiddenWarnings.add("⛔ Trùng Thiêu Đốt/Giảm hồi máu: đang cầm $names — không ghép thêm!")
        } else if (ownedBurns.isNotEmpty() && teamBurnSources.any { it.contains("nội tại") }) {
            val bNames = ownedBurns.joinToString(", ") { items[it]?.nameVi ?: it }
            forbiddenWarnings.add("⛔ Đội có Thiêu Đốt nội tại (${teamBurnSources.first { it.contains("nội tại") }}) — CẤM chồng $bNames lên Đối Tác Tango!")
        }
        val ownedArmorShred = ownedFullItems.filter { it in ARMOR_SHRED_ITEMS }
        if (ownedArmorShred.size >= 2 || (ownedArmorShred.isNotEmpty() && "DA_Zeri19" in finalIds && "DA_LastWhisper" in ownedArmorShred)) {
            forbiddenWarnings.add("⛔ Trùng Trừ/Xuyên Giáp: Giáp Vai Nguyệt Thần & Cung Xanh không cộng dồn hiệu quả.")
        }
        val ownedMrShred = ownedFullItems.filter { it in MR_SHRED_ITEMS }
        if (ownedMrShred.size >= 2) {
            forbiddenWarnings.add("⛔ Trùng Trừ/Xuyên Kháng Phép: Nỏ Sét & Trượng Hư Vô không nên dồn chung.")
        }

        // Dynamic Concrete Unlock Boards & Hints (computed on-demand for top results so solver stays <25ms!)
        val hasSmeechLocked = "DA_Smeech19" in finalIds && "DA_Smeech19" !in input.unlockedChampIds
        val smeechPlan = if (includeDynamicUnlockBoards && hasSmeechLocked) {
            MaxTraitBoardSolver.solveSmeechUnlockBoard(resolvedUnits.map { it.champion }, input, bundle)
        } else null

        val traitLadderPlan = if (includeDynamicUnlockBoards && (input.hasTraitLadder || comp.id == "trait_ladder_13_jazz")) {
            MaxTraitBoardSolver.solveTraitLadderPlan(input, bundle)
        } else null

        val mainTankName = resolvedUnits.firstOrNull { it.role == "TANK" }?.champion?.nameVi
        val vladTankHint = if ("DA_Vladimir19" in finalIds && "DA_Vladimir19" !in input.unlockedChampIds) {
            "🩸 Mở Vladimir (Cấp 8): kéo hết tướng xuống hàng 3–4, để 1 mình ${mainTankName ?: "Tank chính"} đứng ở 2 hàng trên đúng 1 vòng giao tranh (khuyên làm vòng quái 4-7)."
        } else null

        val hasGuFengUnlock = resolvedUnits.any {
            it.champion.apiName in setOf("DA_Wukong19", "DA_Janna19", "DA_LeeSin19") &&
                it.champion.apiName !in input.unlockedChampIds
        }
        val guFengHint = if (hasGuFengUnlock) {
            "🌬️ Nhắc mở Cổ Phong: PHẢI giữ Xayah trên sân (25k ST mở Wukong • 25g tiền lãi mở Janna • 40 ST người chơi mở Lee Sin)."
        } else null

        val hitmakerTip = if ((activeTraitCounts["DA_Hitmaker19"] ?: 0) >= 2) {
            "🎯 Hitmaker Big Shot: Tướng Hitmaker cầm NHIỀU TRANG BỊ NHẤT nhận lượng SMCK thưởng lớn nhất — dồn đủ 3 món cho carry chính!"
        } else null

        return AuditResult(
            finalBoard = resolvedUnits,
            totalSlotsUsed = traitSummary.totalSlotsUsed,
            targetSlots = targetSlots,
            regularTraits = regularTraits,
            uniqueTraits = uniqueTraits,
            emblemAudits = emblemAudits,
            swapMessages = swapMessages,
            blockedByUnlock = blockedUnlockNames.isNotEmpty(),
            blockedUnlockNames = blockedUnlockNames.distinct(),
            instantUnlockGuides = instantUnlockGuides.distinctBy { it.apiName },
            temporaryHolders = temporaryHolders,
            unitItemPlans = unitItemPlans,
            forbiddenWarnings = forbiddenWarnings.toList(),
            looseEmblemAssignments = looseAssignments,
            activeEmblemsCount = activeEmblems,
            skippedEmblemsCount = skippedEmblems,
            ownedItemHits = ownedItemHits,
            craftableItemHits = craftableItemHits,
            forbiddenOwnedItemPenalties = forbiddenOwnedPenalties,
            craftPlan = craftPlan,
            smeechUnlockPlan = smeechPlan,
            traitLadderPlan = traitLadderPlan,
            vladimirSoloTankVi = vladTankHint,
            guFengXayahHintVi = guFengHint,
            hitmakerTipVi = hitmakerTip
        )
    }

    internal fun isEmblemAwkward(traitId: String, count: Int, breakpoints: List<Int>): Boolean {
        if (count <= 0 || breakpoints.isEmpty()) return false
        if (traitId == "DA_Heartsteel19") return count == 2
        return count < breakpoints.first()
    }

    private fun usedSlots(working: List<MutableSlot>): Int = working.sumOf { it.champ.slotSize }

    private fun canCraftRecipe(recipe: List<String>, comps: Map<String, Int>): Boolean {
        if (recipe.size != 2) return false
        return if (recipe[0] == recipe[1]) (comps[recipe[0]] ?: 0) >= 2
        else (comps[recipe[0]] ?: 0) >= 1 && (comps[recipe[1]] ?: 0) >= 1
    }

    private data class SwapOption(val slotIndex: Int, val candidate: ChampionInfo, val score: Double)

    private fun findBestSwapForTrait(
        targetTraitId: String,
        working: List<MutableSlot>,
        emblemCounts: Map<String, Int>,
        input: MatchInputState,
        comp: MetaCompSpec,
        bundle: TftBundle
    ): SwapOption? {
        val sd = bundle.staticData
        val traits = sd.traitsById
        val mb = bundle.metaBrain
        val existingIds = working.map { it.champ.apiName }.toSet()
        val beforeCounts = TraitCalculator.calculate(working.map { it.champ }, emblemCounts, sd, starOverrides = input.ownedChamps).countsByTraitId
        val beforeAwkward = emblemCounts.keys.count {
            isEmblemAwkward(it, beforeCounts[it] ?: 0, traits[it]?.breakpoints.orEmpty())
        }

        val candidates = sd.champions.filter { ch ->
            ch.slotSize == 1 &&
                ch.apiName !in existingIds &&
                targetTraitId in ch.traitIds &&
                isLegalForSwap(ch, input, comp, mb.unlockGuideById[ch.apiName])
        }
        if (candidates.isEmpty()) return null

        val candidateSlots = working.indices
            .filter { idx -> working[idx].champ.slotSize == 1 && working[idx].swappedInForTraitId == null }
            .sortedWith(
                compareByDescending<Int> { working[it].swappable }
                    .thenBy { working[it].priority }
                    .thenBy { working[it].champ.cost }
            )

        var best: SwapOption? = null
        for (slotIdx in candidateSlots) {
            val oldSlot = working[slotIdx]
            if (!oldSlot.swappable && oldSlot.priority >= 10) continue

            for (cand in candidates) {
                val sim = working.toMutableList()
                sim[slotIdx] = MutableSlot(cand, oldSlot.role, oldSlot.priority, false, targetTraitId)
                val afterCounts = TraitCalculator.calculate(sim.map { it.champ }, emblemCounts, sd, starOverrides = input.ownedChamps).countsByTraitId
                val afterAwkward = emblemCounts.keys.count {
                    isEmblemAwkward(it, afterCounts[it] ?: 0, traits[it]?.breakpoints.orEmpty())
                }
                if (afterAwkward >= beforeAwkward) continue

                var score = (beforeAwkward - afterAwkward) * 40.0 + cand.cost * 3.5
                if (oldSlot.swappable) score += 12.0
                if (cand.apiName in input.ownedChamps) score += 10.0 + (input.ownedChamps[cand.apiName] ?: 0) * 3.0
                if (cand.unlockType == UnlockType.OPEN) score += 4.0

                for (tid in cand.traitIds) {
                    if (tid == targetTraitId) continue
                    val bps = traits[tid]?.breakpoints.orEmpty().sorted()
                    val newBp = bps.lastOrNull { (afterCounts[tid] ?: 0) >= it } ?: 0
                    val oldBp = bps.lastOrNull { (beforeCounts[tid] ?: 0) >= it } ?: 0
                    if (newBp > oldBp) score += 11.0 else if (tid in comp.coreTraits) score += 4.0
                }
                for (tid in oldSlot.champ.traitIds) {
                    if (tid in comp.coreTraits) {
                        val bps = traits[tid]?.breakpoints.orEmpty().sorted()
                        val newBp = bps.lastOrNull { (afterCounts[tid] ?: 0) >= it } ?: 0
                        val oldBp = bps.lastOrNull { (beforeCounts[tid] ?: 0) >= it } ?: 0
                        if (newBp < oldBp) score -= 18.0
                    }
                }
                if (comp.targetLevel <= 6 && cand.cost > 4) score -= 25.0
                if (comp.targetLevel == 7 && cand.cost >= 7) score -= 20.0
                if (best == null || score > best.score) best = SwapOption(slotIdx, cand, score)
            }
            if (best != null && oldSlot.swappable) return best
        }
        return best
    }

    private fun pickBestFlexChampion(
        working: List<MutableSlot>,
        curCounts: Map<String, Int>,
        emblemCounts: Map<String, Int>,
        input: MatchInputState,
        comp: MetaCompSpec,
        bundle: TftBundle
    ): ChampionInfo? {
        val traits = bundle.staticData.traitsById
        val existingIds = working.map { it.champ.apiName }.toSet()
        return bundle.staticData.champions
            .filter { ch ->
                ch.slotSize == 1 &&
                    ch.apiName !in existingIds &&
                    isLegalForSwap(ch, input, comp, bundle.metaBrain.unlockGuideById[ch.apiName])
            }
            .maxByOrNull { ch ->
                var s = ch.cost * 3.0
                if (ch.apiName in input.ownedChamps) s += 8.0
                for (tid in ch.traitIds) {
                    val c = (curCounts[tid] ?: 0) + 1
                    val bps = traits[tid]?.breakpoints.orEmpty()
                    val oldBp = bps.lastOrNull { (curCounts[tid] ?: 0) >= it } ?: 0
                    val newBp = bps.lastOrNull { c >= it } ?: 0
                    if (newBp > oldBp) s += if (tid in emblemCounts) 25.0 else 12.0
                }
                s
            }
    }

    private fun isLegalForSwap(
        ch: ChampionInfo,
        input: MatchInputState,
        comp: MetaCompSpec,
        guide: UnlockGuideEntry?
    ): Boolean {
        if (UnlockMutexRules.isMutuallyExcluded(input.unlockedChampIds, ch.apiName)) return false
        if (ch.unlockType == UnlockType.OPEN) return true
        if (ch.apiName in input.unlockedChampIds) return true
        if (ch.unlockType == UnlockType.EARLY_STACK) return false
        return comp.targetLevel >= (guide?.minLevel ?: 7)
    }

    private fun pickOptimalEmblemHolder(
        traitId: String,
        working: List<MutableSlot>,
        alreadyUsed: Set<String>
    ): ChampionInfo? {
        val candidates = working.map { it.champ }.filter { traitId !in it.traitIds }
        if (candidates.isEmpty()) return null
        val prefersTank = traitId in TANK_EMBLEM_TRAITS
        val prefersOffense = traitId in OFFENSIVE_EMBLEM_TRAITS
        return candidates.maxByOrNull { ch ->
            val slot = working.first { it.champ.apiName == ch.apiName }
            var score = ch.cost * 2.0 + slot.priority
            if (ch.apiName in alreadyUsed) score -= 5.0
            if (prefersTank && (slot.role == "TANK" || slot.role == "FIGHTER")) score += 12.0
            if (prefersOffense && (slot.role == "CARRY" || slot.role == "FIGHTER")) score += 12.0
            score
        }
    }

    private fun guessRole(ch: ChampionInfo): String = when {
        ch.traitIds.any { it in TANK_EMBLEM_TRAITS } -> "TANK"
        ch.traitIds.any { it == "DA_Mosher19" || it == "DA_Renegade19" } -> "FIGHTER"
        ch.cost >= 4 -> "CARRY"
        else -> "SUPPORT"
    }

    private data class MutableSlot(
        val champ: ChampionInfo,
        val role: String,
        val priority: Int,
        val swappable: Boolean,
        val swappedInForTraitId: String?
    )
}
