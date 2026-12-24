package com.tftcompanion.overlay.engine

import com.tftcompanion.overlay.data.RollOddsTableData
import kotlin.math.min

data class RollOddsResult(
    val level: Int,
    val cost: Int,
    val chancePercent: Double,   // % chance of hitting >= targetCopies within gold
    val goldFor50Percent: Int,   // avg gold needed to hit >=50%
    val goldFor80Percent: Int,   // avg gold needed to hit >=80%
    val remainingInBag: Int,
    val costSlotOddPercent: Int
)

/**
 * Bộ tính tỉ lệ Roll & Bể tướng chính xác toán học (Dynamic Programming trên số lần roll, 0 random noise!).
 * Hỗ trợ đầy đủ Cấp 1–11 và tướng 7 vàng (dùng chung cột tỉ lệ 5 vàng theo đúng luật Mùa 19).
 */
object RollOddsCalculator {

    private val DEFAULT_BAGS = mapOf(1 to 30, 2 to 25, 3 to 18, 4 to 10, 5 to 9, 7 to 9)
    private val DEFAULT_CHAMPS_PER_COST = mapOf(1 to 15, 2 to 18, 3 to 16, 4 to 22, 5 to 19, 7 to 4)
    private val DEFAULT_ODDS = mapOf(
        1 to listOf(100, 0, 0, 0, 0),
        2 to listOf(100, 0, 0, 0, 0),
        3 to listOf(75, 25, 0, 0, 0),
        4 to listOf(55, 30, 15, 0, 0),
        5 to listOf(45, 33, 20, 2, 0),
        6 to listOf(30, 40, 25, 5, 0),
        7 to listOf(16, 30, 43, 10, 1),
        8 to listOf(15, 20, 32, 30, 3),
        9 to listOf(10, 17, 25, 33, 15),
        10 to listOf(5, 10, 20, 40, 25),
        11 to listOf(1, 2, 12, 50, 35)
    )

    fun oddsRowForLevel(level: Int, table: RollOddsTableData? = null): List<Int> {
        val lv = level.coerceIn(1, 11)
        return table?.oddsByLevel?.get(lv) ?: DEFAULT_ODDS.getValue(lv)
    }

    fun calculate(
        level: Int,
        cost: Int,
        targetCopies: Int,
        ownedCopies: Int,
        contestedCopies: Int,
        goldToRoll: Int,
        table: RollOddsTableData? = null
    ): RollOddsResult {
        val lv = level.coerceIn(1, 11)
        val c = if (cost == 7) 7 else cost.coerceIn(1, 5)
        val bagSize = table?.bagSizes?.get(c) ?: DEFAULT_BAGS.getValue(c)
        val remaining = (bagSize - ownedCopies - contestedCopies).coerceAtLeast(0)
        val need = targetCopies.coerceAtLeast(1)

        val oddsRow = oddsRowForLevel(lv, table)
        val slotCol = if (c == 7) 4 else c - 1
        val tierOddPct = oddsRow[slotCol]

        if (remaining < need || tierOddPct == 0) {
            return RollOddsResult(
                level = lv,
                cost = c,
                chancePercent = 0.0,
                goldFor50Percent = -1,
                goldFor80Percent = -1,
                remainingInBag = remaining,
                costSlotOddPercent = tierOddPct
            )
        }

        val numChamps = if (c == 7) {
            (table?.champsPerCost?.get(5) ?: DEFAULT_CHAMPS_PER_COST.getValue(5)) +
                (table?.champsPerCost?.get(7) ?: DEFAULT_CHAMPS_PER_COST.getValue(7))
        } else {
            table?.champsPerCost?.get(c) ?: DEFAULT_CHAMPS_PER_COST.getValue(c)
        }
        val totalTierPool = (numChamps * bagSize - ownedCopies - contestedCopies).coerceAtLeast(remaining)

        val maxRolls = (goldToRoll / 2).coerceAtLeast(0)
        val maxSearchRolls = maxOf(maxRolls, 250) // up to 500 gold threshold search

        // DP[k] = probability of having hit k copies (capped at `need`)
        val dp = DoubleArray(need + 1)
        dp[0] = 1.0
        var chanceAtBudget = if (maxRolls == 0) 0.0 else 0.0
        var gold50 = -1
        var gold80 = -1

        val tierProb = tierOddPct / 100.0
        val maxSlots = maxSearchRolls * 5

        for (slot in 1..maxSlots) {
            val next = DoubleArray(need + 1)
            next[need] = dp[need]
            for (k in 0 until need) {
                if (dp[k] <= 0.0) continue
                val remTarget = (remaining - k).coerceAtLeast(0)
                val remTotal = (totalTierPool - k).coerceAtLeast(1)
                val pHit = tierProb * (remTarget.toDouble() / remTotal.toDouble())
                next[k] += dp[k] * (1.0 - pHit)
                next[min(need, k + 1)] += dp[k] * pHit
            }
            System.arraycopy(next, 0, dp, 0, need + 1)

            if (slot % 5 == 0) {
                val rollNum = slot / 5
                val pSuccess = dp[need]
                if (rollNum == maxRolls) chanceAtBudget = pSuccess * 100.0
                if (gold50 < 0 && pSuccess >= 0.50) gold50 = rollNum * 2
                if (gold80 < 0 && pSuccess >= 0.80) gold80 = rollNum * 2
                if (rollNum >= maxRolls && gold50 >= 0 && gold80 >= 0) break
            }
        }

        return RollOddsResult(
            level = lv,
            cost = c,
            chancePercent = chanceAtBudget.coerceIn(0.0, 100.0),
            goldFor50Percent = gold50,
            goldFor80Percent = gold80,
            remainingInBag = remaining,
            costSlotOddPercent = tierOddPct
        )
    }
}
