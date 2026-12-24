package com.tftcompanion.overlay.engine

import com.tftcompanion.overlay.data.BoardMemberSpec
import com.tftcompanion.overlay.data.ChampionInfo
import com.tftcompanion.overlay.data.EmblemKind
import com.tftcompanion.overlay.data.ItemCategory
import com.tftcompanion.overlay.data.MatchInputState
import com.tftcompanion.overlay.data.MetaCompSpec
import com.tftcompanion.overlay.data.SelectedEmblem
import com.tftcompanion.overlay.data.TftBundle
import com.tftcompanion.overlay.data.UnlockGuideEntry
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
    val ownedStars: Int, // 0 if not owned
    val needsInstantUnlock: Boolean,
    val needsEarlyStack: Boolean,
    val swappedInForTraitId: String? = null
)

data class TraitStatus(
    val traitId: String,
    val nameVi: String,
    val isUnique: Boolean,
    val count: Int,
    val activeBreakpoint: Int, // 0 if inactive
    val nextBreakpoint: Int?   // null if maxed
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
    val forbiddenOwnedItemPenalties: Int
)

/**
 * Cổng Kiểm Toán Số Học 6 Lớp (100% deterministic, thuần Kotlin):
 * 1. Strict Unlock Whitelist
 * 2. Endgame Purity (finalBoard vs temporaryHolders)
 * 3. Slot Check (Baron Nashor = 2 slot + Vương Miện +1 slot)
 * 4. Zero-Dead-Emblem Dynamic Swapper + tối ưu tướng cầm Ấn Rời
 * 5. Trait Math Verification (tính lại từ board cuối + tách Hệ Thường / Hệ Độc Nhất)
 * 6. Zero-Overlap Item Auditor (tự phát hiện CẤM/NÉ theo tướng, tộc & toàn đội)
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

    // Bảng công thức mảnh đồ tiêu chuẩn TFT
    val COMPONENT_RECIPES: Map<String, Pair<String, String>> = mapOf(
        "DA_Deathblade" to ("DA_Component_BFSword" to "DA_Component_BFSword"),
        "DA_GiantSlayer" to ("DA_Component_BFSword" to "DA_Component_RecurveBow"),
        "DA_HextechGunblade" to ("DA_Component_BFSword" to "DA_Component_NeedlesslyLargeRod"),
        "DA_SpearOfShojin" to ("DA_Component_BFSword" to "DA_Component_TearOfTheGoddess"),
        "DA_EdgeOfNight" to ("DA_Component_BFSword" to "DA_Component_ChainVest"),
        "DA_Bloodthirster" to ("DA_Component_BFSword" to "DA_Component_NegatronCloak"),
        "DA_SteraksGage" to ("DA_Component_BFSword" to "DA_Component_GiantsBelt"),
        "DA_InfinityEdge" to ("DA_Component_BFSword" to "DA_Component_SparringGloves"),
        "DA_GuinsoosRageblade" to ("DA_Component_RecurveBow" to "DA_Component_NeedlesslyLargeRod"),
        "DA_RedBuff" to ("DA_Component_RecurveBow" to "DA_Component_RecurveBow"),
        "DA_VoidStaff" to ("DA_Component_RecurveBow" to "DA_Component_TearOfTheGoddess"),
        "DA_TitansResolve" to ("DA_Component_RecurveBow" to "DA_Component_ChainVest"),
        "DA_KrakensFury" to ("DA_Component_RecurveBow" to "DA_Component_NegatronCloak"),
        "DA_NashorsTooth" to ("DA_Component_RecurveBow" to "DA_Component_GiantsBelt"),
        "DA_LastWhisper" to ("DA_Component_RecurveBow" to "DA_Component_SparringGloves"),
        "DA_RabadonsDeathcap" to ("DA_Component_NeedlesslyLargeRod" to "DA_Component_NeedlesslyLargeRod"),
        "DA_ArchangelsStaff" to ("DA_Component_NeedlesslyLargeRod" to "DA_Component_TearOfTheGoddess"),
        "DA_Crownguard" to ("DA_Component_NeedlesslyLargeRod" to "DA_Component_ChainVest"),
        "DA_IonicSpark" to ("DA_Component_NeedlesslyLargeRod" to "DA_Component_NegatronCloak"),
        "DA_Morellonomicon" to ("DA_Component_NeedlesslyLargeRod" to "DA_Component_GiantsBelt"),
        "DA_JeweledGauntlet" to ("DA_Component_NeedlesslyLargeRod" to "DA_Component_SparringGloves"),
        "DA_BlueBuff" to ("DA_Component_TearOfTheGoddess" to "DA_Component_TearOfTheGoddess"),
        "DA_ProtectorsVow" to ("DA_Component_TearOfTheGoddess" to "DA_Component_ChainVest"),
        "DA_AdaptiveHelm" to ("DA_Component_TearOfTheGoddess" to "DA_Component_NegatronCloak"),
        "DA_SpiritVisage" to ("DA_Component_TearOfTheGoddess" to "DA_Component_GiantsBelt"),
        "DA_HandOfJustice" to ("DA_Component_TearOfTheGoddess" to "DA_Component_SparringGloves"),
        "DA_BrambleVest" to ("DA_Component_ChainVest" to "DA_Component_ChainVest"),
        "DA_GargoyleStoneplate" to ("DA_Component_ChainVest" to "DA_Component_NegatronCloak"),
        "DA_SunfireCape" to ("DA_Component_ChainVest" to "DA_Component_GiantsBelt"),
        "DA_SteadfastHeart" to ("DA_Component_ChainVest" to "DA_Component_SparringGloves"),
        "DA_DragonsClaw" to ("DA_Component_NegatronCloak" to "DA_Component_NegatronCloak"),
        "DA_Evenshroud" to ("DA_Component_NegatronCloak" to "DA_Component_GiantsBelt"),
        "DA_Quicksilver" to ("DA_Component_NegatronCloak" to "DA_Component_SparringGloves"),
        "DA_WarmogsArmor" to ("DA_Component_GiantsBelt" to "DA_Component_GiantsBelt"),
        "DA_StrikersFlail" to ("DA_Component_GiantsBelt" to "DA_Component_SparringGloves"),
        "DA_ThiefsGloves" to ("DA_Component_SparringGloves" to "DA_Component_SparringGloves")
    )

    fun audit(
        comp: MetaCompSpec,
        input: MatchInputState,
        bundle: TftBundle
    ): AuditResult {
        val sd = bundle.staticData
        val mb = bundle.metaBrain
        val champs = sd.champsById
        val traits = sd.traitsById
        val items = sd.itemsById

        // Build mutable working board from comp.finalBoard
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

        // Ensure extra slot is filled by best legal flex unit
        while (usedSlots(working) < targetSlots) {
            val curCounts = computeTraitCounts(working, emblemCounts)
            val bestFlex = pickBestFlexChampion(working, curCounts, emblemCounts, input, comp, bundle)
                ?: break
            working.add(
                MutableSlot(
                    bestFlex,
                    guessRole(bestFlex),
                    priority = 5,
                    swappable = true,
                    swappedInForTraitId = "EXTRA_SLOT"
                )
            )
        }

        // Layer 4: Zero-Dead-Emblem Dynamic Swapper
        val swapMessages = ArrayList<String>()
        val swappedTraits = HashSet<String>()
        val isEarlyStage21 = input.stage == "2-1"

        if (emblemCounts.isNotEmpty()) {
            // Sort dead/awkward emblem traits so multi-emblem combos (e.g., Heartsteel + Juggernaut + Slayer)
            // resolve cleanly in up to 4 passes without breaking already-fixed emblems.
            for (pass in 0 until 4) {
                val curCounts = computeTraitCounts(working, emblemCounts)
                val broken = emblemCounts.keys.filter { tid ->
                    isEmblemAwkward(tid, curCounts[tid] ?: 0, traits[tid]?.breakpoints.orEmpty())
                }
                if (broken.isEmpty()) break

                var improved = false
                for (tid in broken) {
                    val swap = findBestSwapForTrait(
                        targetTraitId = tid,
                        working = working,
                        emblemCounts = emblemCounts,
                        input = input,
                        comp = comp,
                        bundle = bundle
                    )
                    if (swap != null) {
                        val oldUnit = working[swap.slotIndex].champ
                        val newUnit = swap.candidate
                        val traitVi = traits[tid]?.nameVi ?: tid
                        working[swap.slotIndex] = MutableSlot(
                            champ = newUnit,
                            role = working[swap.slotIndex].role,
                            priority = maxOf(6, newUnit.cost + 2),
                            swappable = false, // lock newly swapped slot to prevent oscillation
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

        // Layer 5: Recompute exact Trait Math from final board + emblems
        val finalCounts = computeTraitCounts(working, emblemCounts)
        val regularTraits = ArrayList<TraitStatus>()
        val uniqueTraits = ArrayList<TraitStatus>()
        for ((tid, count) in finalCounts) {
            val tInfo = traits[tid] ?: continue
            val bps = tInfo.breakpoints.sorted()
            val activeBp = bps.lastOrNull { count >= it } ?: 0
            val nextBp = bps.firstOrNull { it > count }
            val status = TraitStatus(
                traitId = tid,
                nameVi = tInfo.nameVi,
                isUnique = tInfo.isUnique,
                count = count,
                activeBreakpoint = activeBp,
                nextBreakpoint = nextBp
            )
            if (tInfo.isUnique) {
                uniqueTraits.add(status)
            } else {
                regularTraits.add(status)
            }
        }
        regularTraits.sortWith(
            compareByDescending<TraitStatus> { it.isActive }
                .thenByDescending { it.activeBreakpoint }
                .thenByDescending { it.count }
                .thenBy { it.nameVi }
        )
        uniqueTraits.sortBy { it.nameVi }

        // Build per-emblem audit & optimal loose emblem holders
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
                pickOptimalEmblemHolder(emb.traitId, working, usedHolders)?.also {
                    usedHolders.add(it.apiName)
                }
            } else null

            val status = when {
                awkward -> EmblemAuditStatus.SKIPPED_WITH_REASON
                emb.traitId in swappedTraits -> EmblemAuditStatus.SWAPPED_TO_FIT
                else -> EmblemAuditStatus.ACTIVE_OK
            }
            if (status == EmblemAuditStatus.SKIPPED_WITH_REASON) {
                skippedEmblems += emb.count
            } else {
                activeEmblems += emb.count
            }

            val holderText = holder?.nameVi
            val kindLabel = if (emb.kind == EmblemKind.LOOSE) {
                if (holderText != null) "Rời → lắp cho $holderText" else "Rời"
            } else {
                "Đá"
            }
            if (emb.kind == EmblemKind.LOOSE && holderText != null) {
                looseAssignments.add("Ấn $tName ×${emb.count} → lắp lên **$holderText**")
            }

            val reason = when (status) {
                EmblemAuditStatus.ACTIVE_OK -> {
                    if (emb.traitId == "DA_Heartsteel19" && activeBp >= 3) {
                        "✅ Ấn $tName [$kindLabel] — Kích $activeBp $tName ($total/$activeBp, +3% Chống Chịu/Ấn)"
                    } else if (activeBp > 0) {
                        "✅ Ấn $tName [$kindLabel] — Kích $activeBp $tName ($total/$activeBp)"
                    } else {
                        "✅ Ấn $tName [$kindLabel] — Đang đóng góp mốc ($total/${nextBp ?: total})"
                    }
                }
                EmblemAuditStatus.SWAPPED_TO_FIT -> {
                    val targetBp = if (activeBp > 0) activeBp else (nextBp ?: total)
                    "🔧 Ấn $tName [$kindLabel] — Đã tự thay slot để kích $targetBp $tName ($total/$targetBp, 0 Ấn chết)"
                }
                EmblemAuditStatus.SKIPPED_WITH_REASON -> {
                    val need = nextBp ?: bps.firstOrNull() ?: 2
                    "⚠️ Chủ động bỏ Ấn $tName ($total/$need): thay thêm tướng $tName sẽ phá khung hệ lõi hoặc giảm lực chiến tổng của bài này."
                }
            }

            emblemAudits.add(
                EmblemAuditEntry(
                    traitId = emb.traitId,
                    traitNameVi = tName,
                    kind = emb.kind,
                    count = emb.count,
                    totalWithBoard = total,
                    activeBreakpoint = activeBp,
                    nextBreakpoint = nextBp,
                    status = status,
                    holderNameVi = holderText,
                    swapNoteVi = if (status == EmblemAuditStatus.SWAPPED_TO_FIT) "Đã thay tướng tối ưu" else null,
                    reasonVi = reason
                )
            )
        }

        // Layer 1: Strict Unlock Whitelist check on final working board
        val blockedUnlockNames = ArrayList<String>()
        val instantUnlockGuides = ArrayList<UnlockGuideEntry>()
        val resolvedUnits = working.map { slot ->
            val ch = slot.champ
            val isUnlocked = ch.unlockType == UnlockType.OPEN || ch.apiName in input.unlockedChampIds
            val needsEarly = ch.unlockType == UnlockType.EARLY_STACK && !isUnlocked
            val needsInstant = ch.unlockType == UnlockType.INSTANT_1_ROUND && !isUnlocked
            if (needsEarly && !isEarlyStage21) {
                blockedUnlockNames.add(ch.nameVi)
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

        // Layer 2: Endgame Purity — owned units NOT in finalBoard go ONLY to temporaryHolders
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

        // Layer 6: Zero-Overlap Item Auditor
        val ownedComponents = HashMap<String, Int>()
        val ownedFullItems = HashSet<String>()
        for ((iid, cnt) in input.itemCounts) {
            if (cnt <= 0) continue
            val info = items[iid] ?: continue
            if (info.category == ItemCategory.COMPONENT) {
                ownedComponents[iid] = (ownedComponents[iid] ?: 0) + cnt
            } else {
                ownedFullItems.add(iid)
            }
        }

        val unitItemPlans = ArrayList<UnitItemPlan>()
        val forbiddenWarnings = LinkedHashSet<String>()
        var ownedItemHits = 0
        var craftableItemHits = 0
        var forbiddenOwnedPenalties = 0

        val activeTraitCounts = regularTraits.associate { it.traitId to it.count }
        val activeTraitRules = mb.traitAntiOverlapRules.filter { (activeTraitCounts[it.traitId] ?: 0) >= it.minCount }
        val teamBurnSources = ArrayList<String>()
        val teamArmorShred = ArrayList<String>()
        val teamMrShred = ArrayList<String>()

        for (unit in resolvedUnits) {
            val ch = unit.champion
            val recommendedIds = comp.coreItemsByUnit[ch.apiName].orEmpty()
            val uRule = mb.unitRulesById[ch.apiName]

            if (recommendedIds.isNotEmpty()) {
                val itemStates = recommendedIds.map { iid ->
                    val nameVi = items[iid]?.nameVi ?: iid
                    val isOwned = iid in ownedFullItems
                    val isCraftable = !isOwned && canCraft(iid, ownedComponents)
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
                        forbiddenWarnings.add(
                            "⛔ Đang cầm đồ trùng chỉ số ($bName) — KHÔNG lắp lên ${ch.nameVi}!"
                        )
                        if (unit.role == "CARRY") forbiddenOwnedPenalties += 6
                    }
                }
                if ("BUILT_IN_BURN" in uRule.tags) teamBurnSources.add("${ch.nameVi} (nội tại)")
            }
            if (ch.mana == 0 && uRule == null) {
                // Keep generic zero-mana audit safe only for confirmed rules
            }
            recommendedIds.forEach { iid ->
                val iName = items[iid]?.nameVi ?: iid
                if (iid in BURN_ITEMS) teamBurnSources.add("$iName (${ch.nameVi})")
                if (iid in ARMOR_SHRED_ITEMS) teamArmorShred.add("$iName (${ch.nameVi})")
                if (iid in MR_SHRED_ITEMS) teamMrShred.add("$iName (${ch.nameVi})")
            }
        }

        // Add active trait anti-overlap warnings
        for (tr in activeTraitRules) {
            val tName = traits[tr.traitId]?.nameVi ?: tr.traitId
            forbiddenWarnings.add("Tộc/Hệ $tName: ${tr.notesVi}")
            for (bad in tr.forbiddenItems) {
                if (bad in ownedFullItems && resolvedUnits.any { it.role == "CARRY" }) {
                    val bName = items[bad]?.nameVi ?: bad
                    forbiddenWarnings.add("⛔ Lưu ý: bạn đang có $bName (hạn chế dồn cho $tName).")
                }
            }
        }

        // Team-wide duplicate Burn / Shred / Sunder audit from user's ticked items
        val ownedBurns = ownedFullItems.filter { it in BURN_ITEMS }
        if (ownedBurns.size >= 2) {
            val names = ownedBurns.joinToString(" + ") { items[it]?.nameVi ?: it }
            forbiddenWarnings.add("⛔ Trùng hiệu ứng Thiêu Đốt: bạn đang cầm cả $names — không cần ghép thêm!")
        } else if (ownedBurns.isNotEmpty() && teamBurnSources.any { it.contains("nội tại") }) {
            val bNames = ownedBurns.joinToString(", ") { items[it]?.nameVi ?: it }
            forbiddenWarnings.add("⛔ Đội đã có Thiêu Đốt nội tại (${teamBurnSources.first { it.contains("nội tại") }}) — NÉ $bNames!")
        }
        val ownedArmorShred = ownedFullItems.filter { it in ARMOR_SHRED_ITEMS }
        if (ownedArmorShred.size >= 2 || (ownedArmorShred.isNotEmpty() && resolvedUnits.any { it.champion.apiName == "DA_Zeri19" && "DA_LastWhisper" in ownedArmorShred })) {
            forbiddenWarnings.add("⛔ Trùng Trừ/Xuyên Giáp: Giáp Vai Nguyệt Thần & Cung Xanh không cộng dồn hiệu quả.")
        }
        val ownedMrShred = ownedFullItems.filter { it in MR_SHRED_ITEMS }
        if (ownedMrShred.size >= 2) {
            forbiddenWarnings.add("⛔ Trùng Trừ/Xuyên Kháng Phép: Nỏ Sét & Trượng Hư Vô không nên dồn chung.")
        }

        return AuditResult(
            finalBoard = resolvedUnits,
            totalSlotsUsed = usedSlots(working),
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
            forbiddenOwnedItemPenalties = forbiddenOwnedPenalties
        )
    }

    internal fun isEmblemAwkward(traitId: String, count: Int, breakpoints: List<Int>): Boolean {
        if (count <= 0) return false
        if (breakpoints.isEmpty()) return false
        // Heartsteel: mốc 1 chưa có Bias, mốc 2 là 2/3 lửng lơ trước Bias đầu tiên!
        if (traitId == "DA_Heartsteel19") {
            return count == 2
        }
        val firstBp = breakpoints.first()
        return count < firstBp
    }

    private fun computeTraitCounts(
        working: List<MutableSlot>,
        emblemCounts: Map<String, Int>
    ): Map<String, Int> {
        val counts = HashMap<String, Int>()
        val uniqueChamps = HashSet<String>()
        for (slot in working) {
            if (!uniqueChamps.add(slot.champ.apiName)) continue
            for (tid in slot.champ.traitIds) {
                counts[tid] = (counts[tid] ?: 0) + 1
            }
        }
        for ((tid, embCnt) in emblemCounts) {
            if (embCnt > 0) {
                counts[tid] = (counts[tid] ?: 0) + embCnt
            }
        }
        return counts
    }

    private fun usedSlots(working: List<MutableSlot>): Int =
        working.sumOf { it.champ.teamSize }

    private fun canCraft(itemId: String, comps: Map<String, Int>): Boolean {
        val recipe = COMPONENT_RECIPES[itemId] ?: return false
        return if (recipe.first == recipe.second) {
            (comps[recipe.first] ?: 0) >= 2
        } else {
            (comps[recipe.first] ?: 0) >= 1 && (comps[recipe.second] ?: 0) >= 1
        }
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
        val traits = bundle.staticData.traitsById
        val mb = bundle.metaBrain
        val existingIds = working.map { it.champ.apiName }.toSet()
        val beforeCounts = computeTraitCounts(working, emblemCounts)
        val beforeAwkward = emblemCounts.keys.count {
            isEmblemAwkward(it, beforeCounts[it] ?: 0, traits[it]?.breakpoints.orEmpty())
        }

        // Legal candidates possessing targetTraitId
        val candidates = bundle.staticData.champions.filter { ch ->
            ch.teamSize == 1 &&
                ch.apiName !in existingIds &&
                targetTraitId in ch.traitIds &&
                isLegalForSwap(ch, input, comp, mb.unlockGuideById[ch.apiName])
        }
        if (candidates.isEmpty()) return null

        // Prefer swappable slots first, then lowest priority non-core slots
        val candidateSlots = working.indices
            .filter { idx -> working[idx].champ.teamSize == 1 && working[idx].swappedInForTraitId == null }
            .sortedWith(
                compareByDescending<Int> { working[it].swappable }
                    .thenBy { working[it].priority }
                    .thenBy { working[it].champ.cost }
            )

        var best: SwapOption? = null
        for (slotIdx in candidateSlots) {
            val oldSlot = working[slotIdx]
            // Avoid stripping a 10-priority core carry unless desperate
            if (!oldSlot.swappable && oldSlot.priority >= 10) continue

            for (cand in candidates) {
                val sim = working.toMutableList()
                sim[slotIdx] = MutableSlot(cand, oldSlot.role, oldSlot.priority, false, targetTraitId)
                val afterCounts = computeTraitCounts(sim, emblemCounts)
                val afterAwkward = emblemCounts.keys.count {
                    isEmblemAwkward(it, afterCounts[it] ?: 0, traits[it]?.breakpoints.orEmpty())
                }
                if (afterAwkward >= beforeAwkward) continue

                // Score swap quality: avoid breaking core traits, reward synergies & high-cost quality
                var score = (beforeAwkward - afterAwkward) * 40.0 + cand.cost * 3.5
                if (oldSlot.swappable) score += 12.0
                if (cand.apiName in input.ownedChamps) score += 10.0 + (input.ownedChamps[cand.apiName] ?: 0) * 3.0
                if (cand.unlockType == UnlockType.OPEN) score += 4.0

                // Count newly activated / upgraded traits vs lost core traits
                for (tid in cand.traitIds) {
                    if (tid == targetTraitId) continue
                    val bps = traits[tid]?.breakpoints.orEmpty().sorted()
                    val newCnt = afterCounts[tid] ?: 0
                    val oldCnt = beforeCounts[tid] ?: 0
                    val newBp = bps.lastOrNull { newCnt >= it } ?: 0
                    val oldBp = bps.lastOrNull { oldCnt >= it } ?: 0
                    if (newBp > oldBp) score += 11.0
                    else if (tid in comp.coreTraits) score += 4.0
                }
                for (tid in oldSlot.champ.traitIds) {
                    if (tid in comp.coreTraits) {
                        val bps = traits[tid]?.breakpoints.orEmpty().sorted()
                        val newCnt = afterCounts[tid] ?: 0
                        val oldCnt = beforeCounts[tid] ?: 0
                        val newBp = bps.lastOrNull { newCnt >= it } ?: 0
                        val oldBp = bps.lastOrNull { oldCnt >= it } ?: 0
                        if (newBp < oldBp) score -= 18.0
                    }
                }
                if (comp.targetLevel <= 6 && cand.cost > 4) score -= 25.0
                if (comp.targetLevel == 7 && cand.cost >= 7) score -= 20.0
                if (best == null || score > best.score) {
                    best = SwapOption(slotIdx, cand, score)
                }
            }
            if (best != null && oldSlot.swappable) {
                // Early exit once we find a clean swap on a swappable slot
                return best
            }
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
                ch.teamSize == 1 &&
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
        if (ch.unlockType == UnlockType.OPEN) return true
        if (ch.apiName in input.unlockedChampIds) return true
        if (ch.unlockType == UnlockType.EARLY_STACK) return false
        val minLv = guide?.minLevel ?: 7
        return comp.targetLevel >= minLv
    }

    private fun pickOptimalEmblemHolder(
        traitId: String,
        working: List<MutableSlot>,
        alreadyUsed: Set<String>
    ): ChampionInfo? {
        val candidates = working.map { it.champ }
            .filter { traitId !in it.traitIds }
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
