package com.tftcompanion.overlay.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Suite 6/7: RollOddsCalculatorTest
 */
class RollOddsCalculatorTest {
    private val table = TestBundleLoader.bundle.metaBrain.rollOddsTable

    @Test
    fun shopOddsSumTo100ForAllLevels1To11() {
        for (lv in 1..11) {
            val row = RollOddsCalculator.oddsRowForLevel(lv, table)
            assertEquals("Level $lv phải có đúng 5 mốc", 5, row.size)
            assertEquals("Tổng tỉ lệ Level $lv phải = 100%", 100, row.sum())
        }
    }

    @Test
    fun probabilityIncreasesWithGoldAndDecreasesWhenContested() {
        val r20 = RollOddsCalculator.calculate(8, 4, targetCopies = 3, ownedCopies = 0, contestedCopies = 0, goldToRoll = 20, table = table)
        val r50 = RollOddsCalculator.calculate(8, 4, targetCopies = 3, ownedCopies = 0, contestedCopies = 0, goldToRoll = 50, table = table)
        val r80 = RollOddsCalculator.calculate(8, 4, targetCopies = 3, ownedCopies = 0, contestedCopies = 0, goldToRoll = 80, table = table)
        assertTrue("Tỉ lệ phải tăng đơn điệu theo vàng: $r20 vs $r50 vs $r80", r20.chancePercent < r50.chancePercent && r50.chancePercent < r80.chancePercent)

        val uncontested = RollOddsCalculator.calculate(8, 4, targetCopies = 3, ownedCopies = 0, contestedCopies = 0, goldToRoll = 50, table = table)
        val contested = RollOddsCalculator.calculate(8, 4, targetCopies = 3, ownedCopies = 0, contestedCopies = 4, goldToRoll = 50, table = table)
        assertTrue("Tỉ lệ phải giảm khi đối thủ cầm (contested)", contested.chancePercent < uncontested.chancePercent)
        assertEquals(6, contested.remainingInBag)
    }
}
