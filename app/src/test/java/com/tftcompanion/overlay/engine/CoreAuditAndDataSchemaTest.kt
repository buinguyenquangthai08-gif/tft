package com.tftcompanion.overlay.engine

import com.tftcompanion.overlay.data.EmblemKind
import com.tftcompanion.overlay.data.HpStatus
import com.tftcompanion.overlay.data.MatchInputState
import com.tftcompanion.overlay.data.SelectedEmblem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Suite 7/7: CoreAuditAndDataSchemaTest
 */
class CoreAuditAndDataSchemaTest {
    private val bundle = TestBundleLoader.bundle
    private val solver = OfflineTftSolver(bundle)

    @Test
    fun dynamicEmblemSwapper_heartsteelJuggernautSlayer_zeroDeadEmblems() {
        val input = MatchInputState(
            stage = "2-1", level = 4, hpStatus = HpStatus.HEALTHY,
            emblems = listOf(
                SelectedEmblem("DA_Heartsteel19", EmblemKind.DUMMY, 1),
                SelectedEmblem("DA_Juggernaut19", EmblemKind.DUMMY, 1),
                SelectedEmblem("DA_Mosher19", EmblemKind.LOOSE, 1)
            )
        )
        val best = solver.solve(input, limit = 3).first()
        assertEquals(3, best.audit.activeEmblemsCount)
        assertEquals(0, best.audit.skippedEmblemsCount)
        best.audit.emblemAudits.forEach { ea ->
            assertFalse(ea.status == EmblemAuditStatus.SKIPPED_WITH_REASON)
            if (ea.traitId == "DA_Heartsteel19") assertTrue(ea.totalWithBoard != 2)
            else assertTrue(ea.totalWithBoard >= 2)
        }
    }

    @Test
    fun strictUnlockWhitelist_andLowHpTop4Rescue_andSchemaIntegrity() {
        // Strict Unlock Whitelist for Thresh at 3-2
        val blocked = MatchInputState(
            stage = "3-2", level = 6,
            emblems = listOf(SelectedEmblem("DA_Virtuosos19", EmblemKind.DUMMY, 1))
        )
        assertTrue(solver.solve(blocked, limit = 3).none { it.spec.id == "classical_jhin" })
        val unlocked = blocked.copy(unlockedChampIds = setOf("DA_Thresh19"))
        assertTrue(solver.solve(unlocked, limit = 3).any { it.spec.id == "classical_jhin" })

        // Low HP < 35 favors Lv <= 8 over greedy Fast 9
        val lowHpTop = solver.solve(MatchInputState(stage = "4-2", level = 7, hpStatus = HpStatus.LOW), limit = 3)
        assertTrue(lowHpTop.first().spec.targetLevel <= 8)

        // Schema integrity check (94 champs, 32 unlockables, Set >= 19, zero truncated augments)
        val sd = bundle.staticData
        assertTrue(sd.setNumber >= 19)
        assertEquals(94, sd.champions.size)
        assertEquals(32, sd.unlockables.size)
        assertTrue(bundle.metaBrain.comps.size >= 28)
        assertTrue(sd.augments.none { it.descShort.endsWith("…") || it.descShort.endsWith("...") })
    }
}
