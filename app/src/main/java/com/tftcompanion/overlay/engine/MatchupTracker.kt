package com.tftcompanion.overlay.engine

data class OpponentSlot(
    val id: Int, // 0..6
    val name: String,
    val compNote: String = "",
    val eliminated: Boolean = false
)

/**
 * Dự đoán đối thủ theo đúng thuật toán pool matchmaking chuẩn TFT (8 người chơi):
 * - Còn 8 người (7 địch sống): loại trừ 4 nhà gặp gần nhất -> 3 nhà khả năng cao.
 * - Còn 7 người (6 địch sống): loại trừ 3 nhà gần nhất.
 * - Còn 6 người (5 địch sống): loại trừ 2 nhà gần nhất.
 * - Còn 5 người (4 địch sống): loại trừ 1 nhà gần nhất.
 * - Còn <=4 người (<=3 địch sống): có thể gặp bất kỳ ai còn sống.
 * - Khi có bất kỳ đối thủ nào bị loại -> RESET lịch sử pool ngay lập tức!
 */
class MatchupTracker {
    val opponents: MutableList<OpponentSlot> = (0 until 7).map { idx ->
        OpponentSlot(id = idx, name = "Nhà ${idx + 1}")
    }.toMutableList()

    private val recentHistory = ArrayDeque<Int>() // most recent at end

    fun reset() {
        for (i in opponents.indices) {
            opponents[i] = OpponentSlot(id = i, name = "Nhà ${i + 1}")
        }
        recentHistory.clear()
    }

    fun renameOpponent(id: Int, newName: String, compNote: String = opponents[id].compNote) {
        if (id !in opponents.indices) return
        val clean = newName.trim().ifBlank { "Nhà ${id + 1}" }
        opponents[id] = opponents[id].copy(name = clean, compNote = compNote.trim())
    }

    fun markFought(id: Int) {
        if (id !in opponents.indices || opponents[id].eliminated) return
        recentHistory.remove(id)
        recentHistory.addLast(id)
        trimHistoryToExclusionWindow()
    }

    fun toggleEliminated(id: Int) {
        if (id !in opponents.indices) return
        val nowElim = !opponents[id].eliminated
        opponents[id] = opponents[id].copy(eliminated = nowElim)
        // Standard TFT rule: whenever someone is eliminated, the matchup pool resets!
        recentHistory.clear()
    }

    fun aliveOpponents(): List<OpponentSlot> = opponents.filter { !it.eliminated }

    /**
     * Số đối thủ gần nhất được miễn trừ gặp lại theo đúng số người còn sống (aliveOpponents + bạn).
     */
    fun exclusionCount(): Int {
        val totalAlivePlayers = aliveOpponents().size + 1
        return when {
            totalAlivePlayers >= 8 -> 4
            totalAlivePlayers == 7 -> 3
            totalAlivePlayers == 6 -> 2
            totalAlivePlayers == 5 -> 1
            else -> 0
        }
    }

    fun possibleNextOpponentIds(): Set<Int> {
        val alive = aliveOpponents().map { it.id }
        if (alive.isEmpty()) return emptySet()
        val excl = exclusionCount().coerceAtMost((alive.size - 1).coerceAtLeast(0))
        val immune = recentHistory.toList().takeLast(excl).toSet()
        val pool = alive.filter { it !in immune }.toSet()
        return pool.ifEmpty { alive.toSet() }
    }

    fun recentIds(): List<Int> = recentHistory.toList()

    private fun trimHistoryToExclusionWindow() {
        val maxKeep = exclusionCount()
        while (recentHistory.size > maxKeep) {
            recentHistory.removeFirst()
        }
    }
}
