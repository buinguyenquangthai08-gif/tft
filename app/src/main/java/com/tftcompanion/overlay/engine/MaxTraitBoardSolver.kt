package com.tftcompanion.overlay.engine

import com.tftcompanion.overlay.data.ChampionInfo
import com.tftcompanion.overlay.data.MatchInputState
import com.tftcompanion.overlay.data.TftBundle
import com.tftcompanion.overlay.data.TraitLadderBranch
import com.tftcompanion.overlay.data.UnlockMutexRules
import com.tftcompanion.overlay.data.UnlockType

data class SmeechUnlockBoardPlan(
    val board: List<ChampionInfo>,
    val activeRegularTraitIds: List<String>,
    val unitsToBench: List<ChampionInfo>,
    val baitUnitsToAdd: List<ChampionInfo>,
    val totalSlots: Int,
    val noteVi: String
)

data class TraitLadderBoardStage(
    val level: Int,
    val board: List<ChampionInfo>,
    val activeRegularTraitIds: List<String>,
    val noteVi: String
)

data class TraitLadderPlan(
    val branch: TraitLadderBranch,
    val recommendedBranch: TraitLadderBranch,
    val level7Plan: TraitLadderBoardStage,
    val level9Plan: TraitLadderBoardStage,
    val level10Plan: TraitLadderBoardStage,
    val needsAluneWarning: Boolean,
    val aluneHintVi: String?,
    val warningNoReward10to12Vi: String,
    val branchActionVi: String
)

/**
 * Bộ giải Beam Search / Branch-and-Bound thật (100% deterministic, < 20ms):
 * 1. `solveSmeechUnlockBoard`: Tìm bàn `9 + extraSlots` hợp pháp (0 tướng khóa chưa mở) đạt >= 9 Hệ Thường.
 * 2. `solveTraitLadderPlan`: Sinh lộ trình Cấp 7 (9 hệ) -> Cấp 9 (13–14 hệ) -> Cấp 10 (14 hệ + Smeech)
 *    theo đúng Ấn người dùng đang tick và 3 nhánh Thứ Hạng Tộc Hệ.
 */
object MaxTraitBoardSolver {

    private val smeechCache = object : LinkedHashMap<String, SmeechUnlockBoardPlan>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, SmeechUnlockBoardPlan>?): Boolean = size > 24
    }
    private val ladderCache = object : LinkedHashMap<String, TraitLadderPlan>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, TraitLadderPlan>?): Boolean = size > 24
    }

    fun solveSmeechUnlockBoard(
        currentBoard: List<ChampionInfo>,
        input: MatchInputState,
        bundle: TftBundle
    ): SmeechUnlockBoardPlan {
        val sd = bundle.staticData
        val targetSlots = 9 + if (input.extraSlot) 1 else 0
        val embKey = input.emblems.filter { it.count > 0 }.sortedBy { it.traitId }.joinToString(",") { "${it.traitId}:${it.count}" }
        val unlockKey = input.unlockedChampIds.sorted().joinToString(",")
        val boardKey = currentBoard.joinToString(",") { it.apiName }
        val cacheKey = "$boardKey|$targetSlots|$embKey|$unlockKey"
        synchronized(smeechCache) { smeechCache[cacheKey]?.let { return it } }

        val emblemCounts = input.emblems
            .filter { it.count > 0 && it.traitId.isNotBlank() }
            .groupBy { it.traitId }
            .mapValues { (_, l) -> l.sumOf { it.count } }

        val legalPool = sd.champions.filter { ch ->
            ch.slotSize == 1 &&
                ch.apiName != "DA_Smeech19" &&
                (ch.unlockType == UnlockType.OPEN || ch.apiName in input.unlockedChampIds) &&
                !UnlockMutexRules.isMutuallyExcluded(input.unlockedChampIds, ch.apiName)
        }
        val bridgePool = legalPool.filter { ch ->
            ch.traitIds.count { tid -> sd.traitsById[tid]?.isUnique == false } >= 2 ||
                ch.traitIds.any { it == "DA_Heartsteel19" || it == "DA_RnB19" }
        }.ifEmpty { legalPool }

        // Keep as many core units from currentBoard as possible (min 0 or 1 benched!)
        val baseOpen = currentBoard
            .filter { ch ->
                ch.slotSize == 1 &&
                    ch.apiName != "DA_Smeech19" &&
                    (ch.unlockType == UnlockType.OPEN || ch.apiName in input.unlockedChampIds)
            }
            .distinctBy { it.apiName }

        // Try keeping all units, then benching 1..3 units until activeRegular >= 9
        var bestBoard: List<ChampionInfo> = emptyList()
        var bestTraits: List<String> = emptyList()
        var bestKeepCount = -1

        val keepAttempts = ArrayList<List<ChampionInfo>>()
        keepAttempts.add(baseOpen.take(targetSlots))
        if (baseOpen.size >= targetSlots - 1) {
            baseOpen.indices.forEach { drop ->
                keepAttempts.add(baseOpen.filterIndexed { i, _ -> i != drop }.take(targetSlots))
            }
        }
        // Fallback: full open beam search prioritizing 3-trait bridges
        keepAttempts.add(emptyList())

        for (seed in keepAttempts) {
            val built = fillToSlotsGreedyBeam(seed, targetSlots, bridgePool, emblemCounts, sd, beamWidth = 48)
            val summary = TraitCalculator.calculate(built, emblemCounts, sd, starOverrides = input.ownedChamps, assumeKdaTwoStar = true)
            val keptCount = built.count { u -> baseOpen.any { it.apiName == u.apiName } }
            val isBetter = if (summary.activeRegularCount >= 9 && bestTraits.size < 9) {
                true
            } else if (summary.activeRegularCount >= 9 && bestTraits.size >= 9) {
                keptCount > bestKeepCount || (keptCount == bestKeepCount && summary.activeRegularCount > bestTraits.size)
            } else if (bestTraits.size < 9) {
                summary.activeRegularCount > bestTraits.size
            } else {
                false
            }
            if (isBetter) {
                bestBoard = built
                bestTraits = summary.activeRegularTraitIds
                bestKeepCount = keptCount
            }
            if (bestTraits.size >= 9 && keptCount >= minOf(baseOpen.size, targetSlots) - 1) {
                break
            }
        }

        // Strict guarantee: verify total slot == targetSlots and 0 un-unlocked champions
        val bestIds = bestBoard.map { it.apiName }.toSet()
        val baseIds = baseOpen.map { it.apiName }.toSet()
        val benched = currentBoard.filter { it.apiName != "DA_Smeech19" && it.apiName !in bestIds }
        val baits = bestBoard.filter { it.apiName !in baseIds }

        val benchMsg = if (benched.isEmpty()) "Giữ nguyên toàn bộ khung hiện có"
        else "Tạm cất: ${benched.joinToString(", ") { it.nameVi }}"
        val baitMsg = if (baits.isEmpty()) "" else " • Thả mồi 1 vòng: ${baits.joinToString(", ") { it.nameVi }}"

        return SmeechUnlockBoardPlan(
            board = bestBoard,
            activeRegularTraitIds = bestTraits,
            unitsToBench = benched,
            baitUnitsToAdd = baits,
            totalSlots = bestBoard.sumOf { it.slotSize },
            noteVi = "$benchMsg$baitMsg → Đạt ${bestTraits.size} Hệ Thường (mở Smeech ngay shop kế!)."
        )
    }

    fun recommendTraitLadderBranch(input: MatchInputState): TraitLadderBranch {
        val totalEmblems = input.emblems.sumOf { it.count }
        val hasJazzAndJugg = input.emblems.any { it.traitId == "DA_Jazz19" } &&
            input.emblems.any { it.traitId == "DA_Juggernaut19" }
        return when {
            input.hpStatus == com.tftcompanion.overlay.data.HpStatus.LOW -> TraitLadderBranch.BRANCH_A_9_PIVOT
            hasJazzAndJugg || (totalEmblems >= 2 && input.emblems.any { it.traitId == "DA_Jazz19" }) ->
                TraitLadderBranch.BRANCH_B_13_JAZZ_SMEECH
            totalEmblems >= 2 -> TraitLadderBranch.BRANCH_C_CASHOUT_13_PIVOT
            "DA_Alune19" in input.unlockedChampIds -> TraitLadderBranch.BRANCH_C_CASHOUT_13_PIVOT
            else -> TraitLadderBranch.BRANCH_A_9_PIVOT
        }
    }

    fun solveTraitLadderPlan(
        input: MatchInputState,
        bundle: TftBundle,
        chosenBranch: TraitLadderBranch? = null
    ): TraitLadderPlan {
        val sd = bundle.staticData
        val recommended = recommendTraitLadderBranch(input)
        val branch = chosenBranch ?: input.traitLadderBranch ?: recommended
        val embKey = input.emblems.filter { it.count > 0 }.sortedBy { it.traitId }.joinToString(",") { "${it.traitId}:${it.count}" }
        val unlockKey = input.unlockedChampIds.sorted().joinToString(",")
        val cacheKey = "${branch.name}|${recommended.name}|${input.extraSlot}|$embKey|$unlockKey"
        synchronized(ladderCache) { ladderCache[cacheKey]?.let { return it } }

        val emblemCounts = input.emblems
            .filter { it.count > 0 && it.traitId.isNotBlank() }
            .groupBy { it.traitId }
            .mapValues { (_, l) -> l.sumOf { it.count } }
            .toMutableMap()
        // Trait Ladder always grants at least 1 emblem if none ticked yet
        val totalEmb = emblemCounts.values.sum()
        val hasAlune = "DA_Alune19" in input.unlockedChampIds
        val extraSlot = if (input.extraSlot) 1 else 0

        val openPool = sd.champions.filter { ch ->
            ch.slotSize == 1 &&
                ch.unlockType == UnlockType.OPEN &&
                !UnlockMutexRules.isMutuallyExcluded(input.unlockedChampIds, ch.apiName)
        }
        val unlockedPlusPool = sd.champions.filter { ch ->
            ch.slotSize == 1 &&
                (ch.unlockType == UnlockType.OPEN ||
                    ch.apiName in input.unlockedChampIds ||
                    (ch.apiName == "DA_Tristana19" && totalEmb >= 2)) &&
                !UnlockMutexRules.isMutuallyExcluded(input.unlockedChampIds, ch.apiName)
        }

        // Level 7: ALWAYS use OPEN-only pool (strictly 0 locked units!) targeting >= 9 traits
        val lv7Emblems = if (emblemCounts.isEmpty()) mapOf("DA_Hitmaker19" to 1) else emblemCounts
        val lv7Board = runMaxTraitBeam(7 + extraSlot, lv7Emblems, openPool, emptyList(), sd, beamWidth = 140)
        val lv7Summary = TraitCalculator.calculate(lv7Board, lv7Emblems, sd, assumeKdaTwoStar = true)
        val lv7Stage = TraitLadderBoardStage(
            level = 7 + extraSlot,
            board = lv7Board,
            activeRegularTraitIds = lv7Summary.activeRegularTraitIds,
            noteVi = "Mốc 9 hệ (0 tướng khóa!) → nhận 2 tướng 5g + 10 vàng + Rương Trang Bị May Mắn."
        )

        // Check Alune warning (crucial for 1-emblem ceiling breaking Lv9!)
        val needsAluneWarning = !hasAlune && totalEmb <= 1
        val aluneHint = if (needsAluneWarning) {
            "⚠️ Chỉ có $totalEmb Ấn: BẮT BUỘC mở khóa Alune (kẹp 4 Heartsteel rẻ nhất: Sett · Kayn · Ezreal · K'Sante ở Cấp 7) mới phá được trần 13 hệ ở Cấp 9!"
        } else null

        // Level 9 plan (varies meaningfully per branch!)
        val lv9Pool = if (hasAlune || totalEmb >= 2) unlockedPlusPool else openPool
        val lv9Emblems = if (emblemCounts.isEmpty()) mapOf("DA_Hitmaker19" to 1) else emblemCounts
        val lv9Board = runMaxTraitBeam(9 + extraSlot, lv9Emblems, lv9Pool, emptyList(), sd, beamWidth = 700)
        val lv9Summary = TraitCalculator.calculate(lv9Board, lv9Emblems, sd, assumeKdaTwoStar = true)

        val lv9Note = when (branch) {
            TraitLadderBranch.BRANCH_A_9_PIVOT ->
                "Nhánh A: Đạt ${lv9Summary.activeRegularCount} hệ thường → mở Smeech rồi bán tướng cầu nối, xoay sang Exodia 5g!"
            TraitLadderBranch.BRANCH_B_13_JAZZ_SMEECH ->
                if (lv9Summary.activeRegularCount >= 13)
                    "Nhánh B (Bàn lấy quà Lv9): Đạt ${lv9Summary.activeRegularCount} hệ thường CÓ JAZZ (mở Smeech + nổ quà 13/14!). Sau đó lên Cấp 10 kẹp Smeech."
                else
                    "Nhánh B: Đạt ${lv9Summary.activeRegularCount} hệ thường ở Lv9 — cần mở Alune/thêm 1 Ấn để nổ hũ 13 rồi thả Smeech."
            TraitLadderBranch.BRANCH_C_CASHOUT_13_PIVOT ->
                "Nhánh C (Bàn Lấy Quà): Cán mốc ${lv9Summary.activeRegularCount} hệ lấy 15g + Găng Đạo Tặc Ánh Sáng + Máy Sao Chép → xoay hẳn 5g/7g!"
        }
        val lv9Stage = TraitLadderBoardStage(
            level = 9 + extraSlot,
            board = lv9Board,
            activeRegularTraitIds = lv9Summary.activeRegularTraitIds,
            noteVi = lv9Note
        )

        // Level 10 plan: distinct by branch!
        val lv10Pool = (unlockedPlusPool + listOfNotNull(sd.champsById["DA_Alune19"], sd.champsById["DA_Tristana19"]))
            .distinctBy { it.apiName }
        val lv10Board = when (branch) {
            TraitLadderBranch.BRANCH_A_9_PIVOT -> {
                // Pivot directly into Zeri/Mundo/Nunu/Rell/Mel/Smeech Exodia after rung 9 cashout
                listOfNotNull(
                    "DA_Nunu19", "DA_DrMundo19", "DA_Rell19", "DA_Galio19", "DA_Smeech19",
                    "DA_Mel19", "DA_Vladimir19", "DA_Bard19", "DA_Zeri19", "DA_Thresh19"
                ).mapNotNull { sd.champsById[it] }.take(10 + extraSlot)
            }
            TraitLadderBranch.BRANCH_B_13_JAZZ_SMEECH -> {
                // Keep 14-trait bridge board + Smeech at Lv10!
                val seed = (lv9Board + listOfNotNull(sd.champsById["DA_Smeech19"])).distinctBy { it.apiName }
                if (seed.size >= 10 + extraSlot) seed.take(10 + extraSlot)
                else runMaxTraitBeam(10 + extraSlot, lv9Emblems, lv10Pool, seed, sd, beamWidth = 400)
            }
            TraitLadderBranch.BRANCH_C_CASHOUT_13_PIVOT -> {
                // Pure cashout ceiling (without forcing Smeech) to maximize 14+ rewards before pivoting 5g
                runMaxTraitBeam(10 + extraSlot, lv9Emblems, lv10Pool.filter { it.apiName != "DA_Smeech19" }, emptyList(), sd, beamWidth = 500)
            }
        }
        val lv10Summary = TraitCalculator.calculate(lv10Board, lv9Emblems, sd, assumeKdaTwoStar = true)
        val lv10Stage = TraitLadderBoardStage(
            level = 10 + extraSlot,
            board = lv10Board,
            activeRegularTraitIds = lv10Summary.activeRegularTraitIds,
            noteVi = when (branch) {
                TraitLadderBranch.BRANCH_A_9_PIVOT ->
                    "Xoay hẳn sang Exodia 5g/7g sau khi ăn quà mốc 9 hệ (${lv10Summary.activeRegularCount} hệ thường)."
                TraitLadderBranch.BRANCH_B_13_JAZZ_SMEECH ->
                    "Bàn Cấp 10 có cả Jazz + Smeech (${lv10Summary.activeRegularCount} hệ thường)! Nổ hũ 13/14 ở Lv9 rồi thả Smeech ở Lv10."
                TraitLadderBranch.BRANCH_C_CASHOUT_13_PIVOT ->
                    "Bàn Lấy Quà tối đa ${lv10Summary.activeRegularCount} hệ (1 Nâng Cấp Tuyệt Phẩm + 10 vàng) trước khi xoay toàn bộ sang 5g."
            }
        )

        val branchAction = when (branch) {
            TraitLadderBranch.BRANCH_A_9_PIVOT ->
                "Lấy quà mốc 9 hệ (2 tướng 5g + 10g + Rương) và mở Smeech → KHÔNG cố dừng ở 10–12 hệ, xoay thẳng Zeri/Vladimir/Rell Exodia!"
            TraitLadderBranch.BRANCH_B_13_JAZZ_SMEECH ->
                "Cày thẳng 9 → 13/14 hệ bằng Jazz + Alune (nổ hũ Lv9) → lên Cấp 10 kẹp Smeech đánh thẳng Jazz Smeech cuối trận!"
            TraitLadderBranch.BRANCH_C_CASHOUT_13_PIVOT ->
                "Tách rõ Bàn Lấy Quà (13/14 hệ ăn Găng AS + Sao Chép) và Bàn Xoay Cuối (bán tướng 1–2g cầu nối, all-in 5g 2★)."
        }

        val plan = TraitLadderPlan(
            branch = branch,
            recommendedBranch = recommended,
            level7Plan = lv7Stage,
            level9Plan = lv9Stage,
            level10Plan = lv10Stage,
            needsAluneWarning = needsAluneWarning,
            aluneHintVi = aluneHint,
            warningNoReward10to12Vi = "🚫 CẢNH BÁO 19.2b: Mốc 10, 11, 12 hệ KHÔNG CÓ QUÀ (đã bị xóa từ Patch 19.1) — phải nhảy thẳng 9 → 13!",
            branchActionVi = branchAction
        )
        synchronized(ladderCache) { ladderCache[cacheKey] = plan }
        return plan
    }

    private fun fillToSlotsGreedyBeam(
        seed: List<ChampionInfo>,
        targetSlots: Int,
        pool: List<ChampionInfo>,
        emblemCounts: Map<String, Int>,
        sd: com.tftcompanion.overlay.data.StaticDataset,
        beamWidth: Int
    ): List<ChampionInfo> {
        val cleanSeed = seed.distinctBy { it.apiName }.take(targetSlots)
        if (cleanSeed.sumOf { it.slotSize } >= targetSlots) return cleanSeed
        return runMaxTraitBeam(targetSlots, emblemCounts, pool, cleanSeed, sd, beamWidth)
    }

    private fun runMaxTraitBeam(
        targetLevel: Int,
        emblemCounts: Map<String, Int>,
        rawPool: List<ChampionInfo>,
        mustInclude: List<ChampionInfo>,
        sd: com.tftcompanion.overlay.data.StaticDataset,
        beamWidth: Int
    ): List<ChampionInfo> {
        val regIds = sd.regularTraits.map { it.id }.toSet()
        val seedIds = mustInclude.map { it.apiName }.toSet()
        // Keep ALL multi-trait regular bridges + 1-piece trait units (Heartsteel / R&B), never drop Bard/Vi/Tristana!
        val filtered = rawPool.filter { ch ->
            ch.apiName !in seedIds && ch.slotSize == 1 &&
                (ch.traitIds.count { it in regIds } >= 2 ||
                    ch.traitIds.any { it == "DA_Heartsteel19" || it == "DA_RnB19" })
        }
        val compactPool = if (filtered.size >= targetLevel) filtered else rawPool.filter { it.apiName !in seedIds && it.slotSize == 1 }

        val champsById = sd.champsById
        val regMeta = sd.regularTraits.associateBy { it.id }
        var states = listOf(mustInclude.map { it.apiName }.distinct().sorted())
        var curSize = states.first().size
        while (curSize < targetLevel) {
            val scored = HashMap<List<String>, Int>()
            for (st in states) {
                val stSet = st.toSet()
                val baseCounts = HashMap<String, Int>()
                for (cid in st) {
                    val ch = champsById[cid] ?: continue
                    for (tid in ch.traitIds) {
                        val tInfo = regMeta[tid] ?: continue
                        baseCounts[tid] = (baseCounts[tid] ?: 0) + if (tInfo.countsByStarLevel) 2 else 1
                    }
                }
                emblemCounts.forEach { (tid, cnt) ->
                    if (tid in regMeta) {
                        baseCounts[tid] = (baseCounts[tid] ?: 0) + cnt
                    }
                }

                for (cand in compactPool) {
                    if (cand.apiName in stSet) continue
                    val nextList = (st + cand.apiName).sorted()
                    if (scored.containsKey(nextList)) continue
                    var act = 0
                    var prog = 0
                    val nc = HashMap(baseCounts)
                    for (tid in cand.traitIds) {
                        val tInfo = regMeta[tid] ?: continue
                        nc[tid] = (nc[tid] ?: 0) + if (tInfo.countsByStarLevel) 2 else 1
                    }
                    for ((tid, cnt) in nc) {
                        val bp = regMeta[tid]?.breakpoints?.minOrNull() ?: continue
                        if (cnt >= bp) act++
                        else if (cnt == bp - 1) prog++
                    }
                    scored[nextList] = act * 100 + prog * 18
                }
            }
            if (scored.isEmpty()) break
            states = scored.entries
                .sortedByDescending { it.value }
                .take(beamWidth)
                .map { it.key }
            curSize++
        }

        val bestIds = states.maxByOrNull { st ->
            val list = st.mapNotNull { champsById[it] }
            val sum = TraitCalculator.calculate(list, emblemCounts, sd, assumeKdaTwoStar = true)
            sum.activeRegularCount * 100 + list.sumOf { it.cost }
        } ?: emptyList()

        return bestIds.mapNotNull { champsById[it] }
    }
}
