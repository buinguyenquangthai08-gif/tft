package com.tftcompanion.overlay.nativecore

import com.tftcompanion.overlay.core.util.MiniJson
import com.tftcompanion.overlay.data.EmblemKind
import com.tftcompanion.overlay.data.RollOddsTableData
import com.tftcompanion.overlay.data.TftBundle
import com.tftcompanion.overlay.data.TraitLadderBranch
import com.tftcompanion.overlay.engine.AuditResult
import com.tftcompanion.overlay.engine.ComponentCraftPlan
import com.tftcompanion.overlay.engine.CraftSuggestion
import com.tftcompanion.overlay.engine.EmblemAuditEntry
import com.tftcompanion.overlay.engine.EmblemAuditStatus
import com.tftcompanion.overlay.engine.RecommendedItemState
import com.tftcompanion.overlay.engine.ResolvedUnit
import com.tftcompanion.overlay.engine.RollOddsResult
import com.tftcompanion.overlay.engine.ScoreBreakdown
import com.tftcompanion.overlay.engine.SmeechUnlockBoardPlan
import com.tftcompanion.overlay.engine.SolvedComp
import com.tftcompanion.overlay.engine.TemporaryHolder
import com.tftcompanion.overlay.engine.TraitLadderBoardStage
import com.tftcompanion.overlay.engine.TraitLadderPlan
import com.tftcompanion.overlay.engine.TraitStatus
import com.tftcompanion.overlay.engine.UnitItemPlan
import java.nio.charset.StandardCharsets

/**
 * Cầu nối JNI siêu mỏng tới lõi Rust `libtft_core.so` (raw UTF-8 ByteArray, 0 crash Modified-UTF-8).
 * Khi chạy unit test trên máy chủ JVM không có binary ARM64 `.so`, tự báo `isNativeLoaded = false`
 * để tầng trên fallback mượt sang bản Kotlin tương đương.
 */
object NativeTftCore {

    @Volatile
    var isNativeLoaded: Boolean = false
        private set

    @Volatile
    var isInitialized: Boolean = false
        private set

    init {
        isNativeLoaded = try {
            System.loadLibrary("tft_core")
            true
        } catch (_: UnsatisfiedLinkError) {
            false
        } catch (_: SecurityException) {
            false
        }
    }

    val engineLabel: String
        get() = if (isNativeLoaded && isInitialized) "Rust Native Core" else "JVM Engine"

    private external fun initBrainNative(staticUtf8: ByteArray, metaUtf8: ByteArray): Boolean
    private external fun evaluateStateNative(stateUtf8: ByteArray): ByteArray
    private external fun calcRollOddsNative(
        level: Int,
        cost: Int,
        targetCopies: Int,
        ownedCopies: Int,
        contestedCopies: Int,
        goldToRoll: Int
    ): ByteArray
    private external fun predictMatchupsNative(reqUtf8: ByteArray): ByteArray

    @Synchronized
    fun ensureInitialized(staticJson: String, metaJson: String): Boolean {
        if (!isNativeLoaded) return false
        if (isInitialized) return true
        return try {
            val ok = initBrainNative(
                staticJson.toByteArray(StandardCharsets.UTF_8),
                metaJson.toByteArray(StandardCharsets.UTF_8)
            )
            isInitialized = ok
            ok
        } catch (_: Throwable) {
            false
        }
    }

    fun evaluateStateJson(stateJson: String): String? {
        if (!isNativeLoaded || !isInitialized) return null
        return try {
            val bytes = evaluateStateNative(stateJson.toByteArray(StandardCharsets.UTF_8))
            String(bytes, StandardCharsets.UTF_8)
        } catch (_: Throwable) {
            null
        }
    }

    fun calcRollOdds(
        level: Int,
        cost: Int,
        targetCopies: Int,
        ownedCopies: Int,
        contestedCopies: Int,
        goldToRoll: Int
    ): RollOddsResult? {
        if (!isNativeLoaded || !isInitialized) return null
        return try {
            val raw = String(
                calcRollOddsNative(level, cost, targetCopies, ownedCopies, contestedCopies, goldToRoll),
                StandardCharsets.UTF_8
            )
            val m = MiniJson.asMap(MiniJson.parse(raw))
            if (m.containsKey("error")) return null
            RollOddsResult(
                level = MiniJson.asInt(m["level"], level),
                cost = MiniJson.asInt(m["cost"], cost),
                chancePercent = MiniJson.asDouble(m["chancePercent"], 0.0),
                goldFor50Percent = MiniJson.asInt(m["goldFor50"], -1),
                goldFor80Percent = MiniJson.asInt(m["goldFor80"], -1),
                remainingInBag = MiniJson.asInt(m["remainingInBag"], 0),
                costSlotOddPercent = MiniJson.asInt(m["costSlotOddPercent"], 0)
            )
        } catch (_: Throwable) {
            null
        }
    }

    fun predictMatchups(aliveIds: List<Int>, recentIds: List<Int>): List<Int>? {
        if (!isNativeLoaded || !isInitialized) return null
        return try {
            val req = "{\"alive\":[${aliveIds.joinToString(",")}],\"recent\":[${recentIds.joinToString(",")}]}"
            val raw = String(predictMatchupsNative(req.toByteArray(StandardCharsets.UTF_8)), StandardCharsets.UTF_8)
            MiniJson.asList(MiniJson.parse(raw)).map { MiniJson.asInt(it) }
        } catch (_: Throwable) {
            null
        }
    }

    data class NativeEvalEnvelope(
        val evalTimeUs: Long,
        val paramHintsVi: List<String>,
        val topComps: List<SolvedComp>
    )

    fun parseEvaluation(raw: String, bundle: TftBundle): NativeEvalEnvelope? {
        val sd = bundle.staticData
        val mb = bundle.metaBrain
        val compsById = mb.comps.associateBy { it.id }
        val root = MiniJson.asMap(MiniJson.parse(raw))
        if (root.containsKey("error")) return null

        val elapsedUs = MiniJson.asInt(root["evalTimeUs"], 0).toLong()
        val paramHints = MiniJson.asList(root["paramHints"]).map { MiniJson.asString(it) }
        val topComps = MiniJson.asList(root["topComps"]).mapNotNull { el ->
            val m = MiniJson.asMap(el)
            val id = MiniJson.asString(m["id"])
            val spec = compsById[id] ?: return@mapNotNull null

            val finalBoard = MiniJson.asList(m["finalBoard"]).mapNotNull { ue ->
                val um = MiniJson.asMap(ue)
                val ch = sd.champsById[MiniJson.asString(um["apiName"])] ?: return@mapNotNull null
                ResolvedUnit(
                    champion = ch,
                    role = MiniJson.asString(um["role"], "SUPPORT"),
                    priority = 5,
                    ownedStars = MiniJson.asInt(um["ownedStars"], 0),
                    needsInstantUnlock = MiniJson.asBoolean(um["needsInstantUnlock"], false),
                    needsEarlyStack = MiniJson.asBoolean(um["needsEarlyStack"], false),
                    swappedInForTraitId = MiniJson.asString(um["swappedInFor"]).takeIf { it.isNotBlank() }
                )
            }

            fun parseTraits(key: String, isUnique: Boolean): List<TraitStatus> =
                MiniJson.asList(m[key]).map { te ->
                    val tm = MiniJson.asMap(te)
                    val nbp = MiniJson.asInt(tm["nextBp"], 0)
                    TraitStatus(
                        traitId = MiniJson.asString(tm["traitId"]),
                        nameVi = MiniJson.asString(tm["nameVi"]),
                        isUnique = isUnique,
                        countsByStarLevel = MiniJson.asBoolean(tm["byStar"], false),
                        count = MiniJson.asInt(tm["count"], 0),
                        activeBreakpoint = MiniJson.asInt(tm["activeBp"], 0),
                        nextBreakpoint = nbp.takeIf { it > 0 }
                    )
                }

            val emblemAudits = MiniJson.asList(m["emblemAudits"]).map { ee ->
                val em = MiniJson.asMap(ee)
                val st = when (MiniJson.asString(em["status"])) {
                    "SWAPPED_TO_FIT" -> EmblemAuditStatus.SWAPPED_TO_FIT
                    "SKIPPED_WITH_REASON" -> EmblemAuditStatus.SKIPPED_WITH_REASON
                    else -> EmblemAuditStatus.ACTIVE_OK
                }
                EmblemAuditEntry(
                    traitId = "",
                    traitNameVi = MiniJson.asString(em["traitNameVi"]),
                    kind = EmblemKind.DUMMY,
                    count = 1,
                    totalWithBoard = 0,
                    activeBreakpoint = 0,
                    nextBreakpoint = null,
                    status = st,
                    reasonVi = MiniJson.asString(em["reasonVi"])
                )
            }

            val tempHolders = MiniJson.asList(m["tempHolders"]).mapNotNull { te ->
                val tm = MiniJson.asMap(te)
                val ch = sd.champsById[MiniJson.asString(tm["apiName"])] ?: return@mapNotNull null
                TemporaryHolder(ch, MiniJson.asInt(tm["stars"], 1), MiniJson.asString(tm["adviceVi"]))
            }

            val unitItemPlans = MiniJson.asList(m["unitItemPlans"]).map { pe ->
                val pm = MiniJson.asMap(pe)
                UnitItemPlan(
                    unitApiName = "",
                    unitNameVi = MiniJson.asString(pm["unitNameVi"]),
                    role = MiniJson.asString(pm["role"], "SUPPORT"),
                    items = MiniJson.asList(pm["items"]).map { ie ->
                        val im = MiniJson.asMap(ie)
                        RecommendedItemState(
                            apiName = "",
                            nameVi = MiniJson.asString(im["nameVi"]),
                            owned = MiniJson.asBoolean(im["owned"], false),
                            craftable = MiniJson.asBoolean(im["craftable"], false)
                        )
                    }
                )
            }

            val cpMap = MiniJson.asMap(m["craftPlan"])
            val craftNow = MiniJson.asList(cpMap["craftNow"]).map { ce ->
                val cm = MiniJson.asMap(ce)
                CraftSuggestion(
                    itemId = "",
                    itemNameVi = MiniJson.asString(cm["itemNameVi"]),
                    targetUnitId = "",
                    targetUnitNameVi = MiniJson.asString(cm["targetNameVi"]),
                    compANameVi = MiniJson.asString(cm["compA"]),
                    compBNameVi = MiniJson.asString(cm["compB"]),
                    isBis = MiniJson.asBoolean(cm["isBis"], false)
                )
            }
            val leftovers = MiniJson.asMap(cpMap["leftovers"]).entries.associate { (k, v) ->
                k to MiniJson.asInt(v, 0)
            }
            val craftPlan = ComponentCraftPlan(
                craftNow = craftNow,
                leftoverComponents = leftovers,
                carouselPick = MiniJson.asList(cpMap["carouselPick"]).map { MiniJson.asString(it) },
                carouselAvoid = MiniJson.asList(cpMap["carouselAvoid"]).map { MiniJson.asString(it) }
            )

            val smMap = m["smeechPlan"]?.let { MiniJson.asMap(it) }?.takeIf { it.isNotEmpty() }
            val smeechPlan = smMap?.let {
                SmeechUnlockBoardPlan(
                    board = MiniJson.asList(it["boardIds"]).mapNotNull { cid -> sd.champsById[MiniJson.asString(cid)] },
                    activeRegularTraitIds = MiniJson.asList(it["activeTraits"]).map { tid -> MiniJson.asString(tid) },
                    unitsToBench = emptyList(),
                    baitUnitsToAdd = emptyList(),
                    totalSlots = MiniJson.asInt(it["totalSlots"], 9),
                    noteVi = MiniJson.asString(it["noteVi"])
                )
            }

            val tlMap = m["traitLadderPlan"]?.let { MiniJson.asMap(it) }?.takeIf { it.isNotEmpty() }
            val traitLadderPlan = tlMap?.let {
                fun parseStage(sk: String): TraitLadderBoardStage {
                    val sm = MiniJson.asMap(it[sk])
                    val activeCnt = MiniJson.asInt(sm["activeCount"], 0)
                    return TraitLadderBoardStage(
                        level = MiniJson.asInt(sm["level"], 7),
                        board = MiniJson.asList(sm["boardIds"]).mapNotNull { cid -> sd.champsById[MiniJson.asString(cid)] },
                        activeRegularTraitIds = List(activeCnt) { idx -> "t$idx" },
                        noteVi = MiniJson.asString(sm["noteVi"])
                    )
                }
                fun parseBranch(rawBr: String): TraitLadderBranch = when (rawBr) {
                    "BRANCH_B_13_JAZZ_SMEECH" -> TraitLadderBranch.BRANCH_B_13_JAZZ_SMEECH
                    "BRANCH_C_CASHOUT_13_PIVOT" -> TraitLadderBranch.BRANCH_C_CASHOUT_13_PIVOT
                    else -> TraitLadderBranch.BRANCH_A_9_PIVOT
                }
                TraitLadderPlan(
                    branch = parseBranch(MiniJson.asString(it["branch"])),
                    recommendedBranch = parseBranch(MiniJson.asString(it["recommended"])),
                    level7Plan = parseStage("lv7"),
                    level9Plan = parseStage("lv9"),
                    level10Plan = parseStage("lv10"),
                    needsAluneWarning = MiniJson.asBoolean(it["needsAlune"], false),
                    aluneHintVi = MiniJson.asString(it["aluneHintVi"]).takeIf { s -> s.isNotBlank() },
                    warningNoReward10to12Vi = MiniJson.asString(it["noRewardVi"]),
                    branchActionVi = MiniJson.asString(it["actionVi"])
                )
            }

            val instantUnlockGuides = MiniJson.asList(m["instantUnlockIds"])
                .mapNotNull { mb.unlockGuideById[MiniJson.asString(it)] }

            val audit = AuditResult(
                finalBoard = finalBoard,
                totalSlotsUsed = MiniJson.asInt(m["totalSlotsUsed"], spec.targetLevel),
                targetSlots = MiniJson.asInt(m["targetSlots"], spec.targetLevel),
                regularTraits = parseTraits("regularTraits", false),
                uniqueTraits = parseTraits("uniqueTraits", true),
                emblemAudits = emblemAudits,
                swapMessages = MiniJson.asList(m["swapMessages"]).map { MiniJson.asString(it) },
                blockedByUnlock = MiniJson.asBoolean(m["blockedByUnlock"], false),
                blockedUnlockNames = MiniJson.asList(m["blockedUnlockNames"]).map { MiniJson.asString(it) },
                instantUnlockGuides = instantUnlockGuides,
                temporaryHolders = tempHolders,
                unitItemPlans = unitItemPlans,
                forbiddenWarnings = MiniJson.asList(m["forbiddenWarnings"]).map { MiniJson.asString(it) },
                looseEmblemAssignments = MiniJson.asList(m["looseEmblemAssignments"]).map { MiniJson.asString(it) },
                activeEmblemsCount = MiniJson.asInt(m["activeEmblemsCount"], 0),
                skippedEmblemsCount = MiniJson.asInt(m["skippedEmblemsCount"], 0),
                ownedItemHits = 0,
                craftableItemHits = 0,
                forbiddenOwnedItemPenalties = 0,
                craftPlan = craftPlan,
                smeechUnlockPlan = smeechPlan,
                traitLadderPlan = traitLadderPlan,
                vladimirSoloTankVi = MiniJson.asString(m["vladimirSoloTankVi"]).takeIf { it.isNotBlank() },
                guFengXayahHintVi = MiniJson.asString(m["guFengXayahHintVi"]).takeIf { it.isNotBlank() },
                hitmakerTipVi = MiniJson.asString(m["hitmakerTipVi"]).takeIf { it.isNotBlank() }
            )
            val totalScore = MiniJson.asDouble(m["scoreTotal"], 0.0)
            SolvedComp(
                spec = spec,
                audit = audit,
                score = ScoreBreakdown(totalScore, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0),
                matchPercent = MiniJson.asInt(m["matchPercent"], 70),
                reasonTagVi = MiniJson.asString(m["reasonTagVi"])
            )
        }

        return NativeEvalEnvelope(
            evalTimeUs = elapsedUs,
            paramHintsVi = paramHints,
            topComps = topComps
        )
    }

    @Suppress("UNUSED_PARAMETER")
    fun fallbackOdds(level: Int, cost: Int, table: RollOddsTableData? = null): Unit = Unit
}
