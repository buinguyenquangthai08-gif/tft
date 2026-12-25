package com.tftcompanion.overlay.engine

import com.tftcompanion.overlay.data.AugmentParamState
import com.tftcompanion.overlay.data.EmblemKind
import com.tftcompanion.overlay.data.MatchInputState
import com.tftcompanion.overlay.data.TftBundle
import com.tftcompanion.overlay.data.TraitLadderBranch
import com.tftcompanion.overlay.data.UnlockMutexRules
import com.tftcompanion.overlay.nativecore.NativeTftCore
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledFuture
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong

/**
 * Trung tâm trạng thái 1 nguồn chân lý:
 * - Kết nối trực tiếp lõi Rust (`libtft_core.so`) trên 1 luồng nền `ExecutorService` kèm debounce 30ms.
 * - Quản lý tham số động cho toàn bộ Lõi `paramType != NONE`.
 * - Fallback sang bản Kotlin `OfflineTftSolver` khi chạy JVM unit test không kèm binary ARM64 `.so`.
 */
class SessionController(
    val bundle: TftBundle,
    private val rawStaticJson: String = "",
    private val rawMetaJson: String = ""
) {
    companion object {
        val TAB_TITLES = listOf(
            "1. Đầu Trận & Lõi",
            "2. Ấn, Đồ & Sân",
            "3. Chốt Bài Top 1",
            "4. Công Cụ VIP"
        )
    }

    val solver = OfflineTftSolver(bundle)
    val matchupTracker = MatchupTracker()

    private val worker = Executors.newSingleThreadScheduledExecutor { r ->
        Thread(r, "tft-rust-worker").apply { isDaemon = true }
    }
    private val seq = AtomicLong(0)
    @Volatile
    private var pendingTask: ScheduledFuture<*>? = null

    @Volatile
    var lastEvalTimeUs: Long = 0L
        private set

    @Volatile
    var lastEngineMode: String = "JVM"
        private set

    @Volatile
    var paramHintsVi: List<String> = emptyList()
        private set

    var state: MatchInputState = MatchInputState()
        private set

    var activeTab: Int = 0
        set(value) { field = value.coerceIn(0, 3) }

    // 3-slot comparators (4th pick replaces slot #3, NEVER locks!)
    val compareAugmentIds = ArrayList<String>()
    val compareArtifactIds = ArrayList<String>()
    val compareRadiantIds = ArrayList<String>()

    var pinnedCompId: String? = null
    @Volatile
    var topResults: List<SolvedComp> = emptyList()
        private set
    var selectedCompIdx: Int = 0

    init {
        if (rawStaticJson.isNotEmpty() && rawMetaJson.isNotEmpty()) {
            NativeTftCore.ensureInitialized(rawStaticJson, rawMetaJson)
        }
        recompute()
    }

    fun updateState(transform: (MatchInputState) -> MatchInputState) {
        state = transform(state)
        recompute()
    }

    fun updateStateAsync(
        debounceMs: Long = 30L,
        onResultReady: () -> Unit,
        transform: (MatchInputState) -> MatchInputState
    ) {
        state = transform(state)
        scheduleRecompute(debounceMs, onResultReady)
    }

    fun updateAugmentParam(
        augmentId: String,
        transform: (AugmentParamState) -> AugmentParamState
    ) {
        val cur = state.augmentParams[augmentId] ?: AugmentParamState()
        val next = transform(cur)
        val map = state.augmentParams.toMutableMap()
        map[augmentId] = next
        var nextState = state.copy(augmentParams = map)
        if (augmentId == "DA_TraitLadder" && next.traitLadderBranch != null) {
            nextState = nextState.copy(traitLadderBranch = next.traitLadderBranch)
        }
        state = nextState
        recompute()
    }

    fun updateAugmentParamAsync(
        augmentId: String,
        onResultReady: () -> Unit,
        transform: (AugmentParamState) -> AugmentParamState
    ) {
        val cur = state.augmentParams[augmentId] ?: AugmentParamState()
        val next = transform(cur)
        val map = state.augmentParams.toMutableMap()
        map[augmentId] = next
        var nextState = state.copy(augmentParams = map)
        if (augmentId == "DA_TraitLadder" && next.traitLadderBranch != null) {
            nextState = nextState.copy(traitLadderBranch = next.traitLadderBranch)
        }
        state = nextState
        scheduleRecompute(30L, onResultReady)
    }

    fun resetMatch() {
        state = MatchInputState()
        compareAugmentIds.clear()
        compareArtifactIds.clear()
        compareRadiantIds.clear()
        pinnedCompId = null
        selectedCompIdx = 0
        paramHintsVi = emptyList()
        matchupTracker.reset()
        recompute()
    }

    fun recompute() {
        val t0 = System.nanoTime()
        if (NativeTftCore.isNativeLoaded && NativeTftCore.isInitialized) {
            val rawOut = NativeTftCore.evaluateStateJson(state.toRustStateJson(compareAugmentIds))
            val env = rawOut?.let { NativeTftCore.parseEvaluation(it, bundle) }
            if (env != null && env.topComps.isNotEmpty()) {
                topResults = env.topComps
                paramHintsVi = env.paramHintsVi
                lastEvalTimeUs = if (env.evalTimeUs > 0) env.evalTimeUs else (System.nanoTime() - t0) / 1000L
                lastEngineMode = "RUST"
                if (selectedCompIdx >= topResults.size) selectedCompIdx = 0
                return
            }
        }
        topResults = solver.solve(state, limit = 3)
        paramHintsVi = computeFallbackParamHints(state)
        lastEvalTimeUs = (System.nanoTime() - t0) / 1000L
        lastEngineMode = "JVM"
        if (selectedCompIdx >= topResults.size) selectedCompIdx = 0
    }

    fun scheduleRecompute(debounceMs: Long = 30L, onResultReady: () -> Unit) {
        val mySeq = seq.incrementAndGet()
        pendingTask?.cancel(false)
        pendingTask = worker.schedule({
            if (mySeq != seq.get()) return@schedule
            recompute()
            if (mySeq == seq.get()) onResultReady()
        }, debounceMs.coerceAtLeast(0L), TimeUnit.MILLISECONDS)
    }

    fun shutdown() {
        pendingTask?.cancel(true)
        worker.shutdownNow()
    }

    fun addCompareChoice(list: MutableList<String>, id: String) {
        if (id in list) {
            list.remove(id)
            return
        }
        if (list.size < 3) {
            list.add(id)
        } else {
            list[2] = id
        }
    }

    fun commitCompareAugment(augmentId: String) {
        val cur = state.augmentIds.toMutableList()
        if (augmentId !in cur) {
            if (cur.size >= 4) cur.removeAt(0)
            cur.add(augmentId)
        }
        compareAugmentIds.clear()
        state = state.copy(augmentIds = cur)
        recompute()
    }

    fun commitCompareItem(itemId: String, list: MutableList<String>) {
        list.clear()
        state = state.addItem(itemId)
        recompute()
    }

    fun toggleUnlock(champId: String) {
        state = state.copy(unlockedChampIds = UnlockMutexRules.toggleUnlocked(state.unlockedChampIds, champId))
        recompute()
    }

    fun addEmblem(traitId: String, kind: EmblemKind) {
        state = state.addEmblem(traitId, kind)
        recompute()
    }

    fun addItem(itemId: String) {
        state = state.addItem(itemId)
        recompute()
    }

    fun cycleMiniHudChamp(champId: String) {
        val cur = state.ownedChamps[champId] ?: 0
        val next = when (cur) {
            0 -> 1
            1 -> 2
            else -> 0
        }
        val map = state.ownedChamps.toMutableMap()
        if (next == 0) map.remove(champId) else map[champId] = next
        state = state.copy(ownedChamps = map)
        recompute()
    }

    fun pinnedComp(): SolvedComp? {
        val pid = pinnedCompId ?: return null
        return topResults.firstOrNull { it.spec.id == pid } ?: bundle.metaBrain.comps
            .firstOrNull { it.id == pid }
            ?.let { spec ->
                val audit = BoardAuditor.audit(spec, state, bundle, includeDynamicUnlockBoards = false)
                SolvedComp(spec, audit, ScoreBreakdown(0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0), 0, "")
            }
    }

    fun badgeCount(): Int = state.emblems.sumOf { it.count } + state.augmentIds.size

    fun recommendTraitLadderBranch(): TraitLadderBranch =
        MaxTraitBoardSolver.recommendTraitLadderBranch(state)

    private fun computeFallbackParamHints(st: MatchInputState): List<String> {
        val sd = bundle.staticData
        val hints = ArrayList<String>()
        st.augmentIds.forEach { aid ->
            val info = sd.augmentsById[aid] ?: return@forEach
            val p = st.augmentParams[aid] ?: return@forEach
            if (info.paramType == "PICK_CHAMPION_1COST" && p.paramChampId == "DA_Ziggs19") {
                hints.add("⚡ Chờ Đợi Xứng Đáng (Ziggs): Mở khóa MIỄN PHÍ Kobuko ngay vòng 2-2/2-3 (Ziggs 2★ + 1 đồ)!")
            }
            if (info.paramType == "PICK_CHAMPION_2COST" && p.paramChampId == "DA_Annie19") {
                hints.add("⚡ Chờ Đợi Xứng Đáng II (Annie): Tự động mở khóa MIỄN PHÍ Tibbers sớm!")
            }
            if (aid == "DA_WeStickTogether") {
                hints.add("⚡ Kề Vai Sát Cánh (+25% AS): Hạn chế Cuồng Đao, ưu tiên đồ Chí Mạng / KĐST!")
            }
            if (info.paramType == "TRAIT_LADDER" && p.traitLadderRung in 10..12) {
                hints.add("⛔ Mốc 10–12 KHÔNG CÓ QUÀ — bắt buộc đẩy thẳng 13 hệ hoặc xoay ở mốc 9!")
            }
        }
        return hints
    }
}
