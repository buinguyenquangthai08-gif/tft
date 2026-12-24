package com.tftcompanion.overlay.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Suite 5/7: MatchupTrackerTest
 */
class MatchupTrackerTest {

    @Test
    fun eightPlayers_excludesLast4_andResetsPoolWhenOpponentEliminated() {
        val tracker = MatchupTracker()
        assertEquals(7, tracker.aliveOpponents().size)
        assertEquals(4, tracker.exclusionCount())

        // Fight A(0), B(1), C(2), D(3)
        tracker.markFought(0)
        tracker.markFought(1)
        tracker.markFought(2)
        tracker.markFought(3)

        // Exactly E(4), F(5), G(6) are eligible next!
        assertEquals(setOf(4, 5, 6), tracker.possibleNextOpponentIds())

        // Eliminate A(0) -> pool MUST reset!
        tracker.toggleEliminated(0)
        assertEquals(6, tracker.aliveOpponents().size)
        assertEquals(3, tracker.exclusionCount())
        assertTrue("Pool phải reset sau khi có người bị loại", tracker.recentIds().isEmpty())
        assertEquals(setOf(1, 2, 3, 4, 5, 6), tracker.possibleNextOpponentIds())
    }
}
