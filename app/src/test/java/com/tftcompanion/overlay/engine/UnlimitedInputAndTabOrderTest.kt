package com.tftcompanion.overlay.engine

import com.tftcompanion.overlay.data.EmblemKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Suite 3/7: UnlimitedInputAndTabOrderTest
 */
class UnlimitedInputAndTabOrderTest {
    private val bundle = TestBundleLoader.bundle

    @Test
    fun unlimitedItemsAndEmblems_neverBlockOrWrapToZero() {
        val sc = SessionController(bundle)
        // 5x Rod + 4x BF + 3x Chain Vest + 4x Crafted = 16 items!
        repeat(5) { sc.addItem("DA_Component_NeedlesslyLargeRod") }
        repeat(4) { sc.addItem("DA_Component_BFSword") }
        repeat(3) { sc.addItem("DA_Component_ChainVest") }
        repeat(4) { sc.addItem("DA_InfinityEdge") }

        assertEquals(16, sc.state.itemCounts.values.sum())
        assertEquals(5, sc.state.itemCounts["DA_Component_NeedlesslyLargeRod"])
        assertEquals(4, sc.state.itemCounts["DA_Component_BFSword"])
        assertEquals(3, sc.state.itemCounts["DA_Component_ChainVest"])
        assertEquals(4, sc.state.itemCounts["DA_InfinityEdge"])

        // Click same emblem 4 times -> x4 (no wrap!)
        repeat(4) { sc.addEmblem("DA_Jazz19", EmblemKind.DUMMY) }
        assertEquals(4, sc.state.emblems.sumOf { it.count })

        // Upgrade champion 4 times -> stays at 3★, never auto-deletes!
        repeat(4) { sc.updateState { it.upgradeChamp("DA_Zeri19") } }
        assertEquals(3, sc.state.ownedChamps["DA_Zeri19"])
    }

    @Test
    fun comparatorFourthPickReplacesSlot3_andCommitClearsComparator() {
        val sc = SessionController(bundle)
        sc.addCompareChoice(sc.compareAugmentIds, "DA_LevelUp")
        sc.addCompareChoice(sc.compareAugmentIds, "DA_HedgeFund")
        sc.addCompareChoice(sc.compareAugmentIds, "DA_TradeSector")
        assertEquals(3, sc.compareAugmentIds.size)

        // 4th pick replaces #3 (TradeSector)
        sc.addCompareChoice(sc.compareAugmentIds, "DA_TraitLadder")
        assertEquals(listOf("DA_LevelUp", "DA_HedgeFund", "DA_TraitLadder"), sc.compareAugmentIds)

        // Commit moves TraitLadder into owned augments and clears comparator!
        sc.commitCompareAugment("DA_TraitLadder")
        assertTrue("DA_TraitLadder" in sc.state.augmentIds)
        assertTrue(sc.compareAugmentIds.isEmpty())
        assertFalse(sc.state.hasNo3Star)
    }

    @Test
    fun tabOrderAndMiniHudTwoWaySync() {
        assertEquals(
            listOf(
                "1. Đầu Trận & Lõi",
                "2. Ấn, Đồ & Sân",
                "3. Chốt Bài Top 1",
                "4. Công Cụ VIP"
            ),
            SessionController.TAB_TITLES
        )

        val sc = SessionController(bundle)
        val firstCompId = sc.topResults.first().spec.id
        sc.pinnedCompId = firstCompId
        val unitId = sc.pinnedComp()!!.audit.finalBoard.first().champion.apiName

        // 2-way sync: cycle via Mini-HUD updates Session state directly
        sc.cycleMiniHudChamp(unitId)
        assertEquals(1, sc.state.ownedChamps[unitId])
        sc.cycleMiniHudChamp(unitId)
        assertEquals(2, sc.state.ownedChamps[unitId])
        sc.cycleMiniHudChamp(unitId)
        assertEquals(null, sc.state.ownedChamps[unitId])
    }
}
