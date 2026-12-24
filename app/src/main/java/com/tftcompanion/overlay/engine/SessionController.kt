package com.tftcompanion.overlay.engine

import com.tftcompanion.overlay.data.EmblemKind
import com.tftcompanion.overlay.data.MatchInputState
import com.tftcompanion.overlay.data.TftBundle
import com.tftcompanion.overlay.data.UnlockMutexRules

/**
 * Trung tâm trạng thái 1 nguồn chân lý (pure Kotlin, zero Android imports):
 * - Quản lý đúng thứ tự 4 Tab
 * - Quản lý So Sánh 3 lựa chọn (thứ 4 tự thay #3, Chốt đẩy sang kho đang có & dọn Comparator)
 * - Quản lý ghim Mini-HUD đồng bộ 2 chiều với Tab 2
 * - Không giới hạn tổng số Ấn / Đồ / Tướng!
 */
class SessionController(val bundle: TftBundle) {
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

    var state: MatchInputState = MatchInputState()
        private set

    var activeTab: Int = 0
        set(value) { field = value.coerceIn(0, 3) }

    // 3-slot comparators (4th pick replaces slot #3, NEVER locks!)
    val compareAugmentIds = ArrayList<String>()
    val compareArtifactIds = ArrayList<String>()
    val compareRadiantIds = ArrayList<String>()

    var pinnedCompId: String? = null
    var topResults: List<SolvedComp> = emptyList()
        private set
    var selectedCompIdx: Int = 0

    init {
        recompute()
    }

    fun updateState(transform: (MatchInputState) -> MatchInputState) {
        state = transform(state)
        recompute()
    }

    fun resetMatch() {
        state = MatchInputState()
        compareAugmentIds.clear()
        compareArtifactIds.clear()
        compareRadiantIds.clear()
        pinnedCompId = null
        selectedCompIdx = 0
        matchupTracker.reset()
        recompute()
    }

    fun recompute() {
        topResults = solver.solve(state, limit = 3)
        if (selectedCompIdx >= topResults.size) selectedCompIdx = 0
    }

    fun addCompareChoice(list: MutableList<String>, id: String) {
        if (id in list) {
            list.remove(id)
            return
        }
        if (list.size < 3) {
            list.add(id)
        } else {
            // Replace slot #3 (index 2) cleanly!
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

    /**
     * Đồng bộ 2 chiều từ Mini-HUD (0 -> 1★ -> 2★ -> 0) trực tiếp lên Tab 2!
     */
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
}
