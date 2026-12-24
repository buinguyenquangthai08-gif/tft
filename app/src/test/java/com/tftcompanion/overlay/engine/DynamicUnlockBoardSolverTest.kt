package com.tftcompanion.overlay.engine

import com.tftcompanion.overlay.data.EmblemKind
import com.tftcompanion.overlay.data.MatchInputState
import com.tftcompanion.overlay.data.SelectedEmblem
import com.tftcompanion.overlay.data.UnlockMutexRules
import com.tftcompanion.overlay.data.UnlockType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Suite 2/7: DynamicUnlockBoardSolverTest
 */
class DynamicUnlockBoardSolverTest {
    private val bundle = TestBundleLoader.bundle

    @Test
    fun allSmeechComps_generateValid9PlusExtraSlotUnlockBoards_across3Scenarios() {
        val smeechComps = bundle.metaBrain.comps.filter { comp ->
            comp.finalBoard.any { it.apiName == "DA_Smeech19" }
        }
        assertTrue("Phải có đội hình chứa Smeech", smeechComps.isNotEmpty())

        val scenarios = listOf(
            "0 Ấn" to MatchInputState(stage = "4-2", level = 9),
            "3 Ấn Heartsteel+Dũng Sĩ+Đồ Tể" to MatchInputState(
                stage = "4-2", level = 9,
                emblems = listOf(
                    SelectedEmblem("DA_Heartsteel19", EmblemKind.DUMMY, 1),
                    SelectedEmblem("DA_Juggernaut19", EmblemKind.DUMMY, 1),
                    SelectedEmblem("DA_Mosher19", EmblemKind.LOOSE, 1)
                )
            ),
            "+1 Slot Vương Miện" to MatchInputState(stage = "4-2", level = 9, extraSlot = true)
        )

        for (comp in smeechComps) {
            for ((label, input) in scenarios) {
                val audit = BoardAuditor.audit(comp, input, bundle, includeDynamicUnlockBoards = true)
                val sm = audit.smeechUnlockPlan
                assertNotNull("${comp.id} [$label] phải sinh bàn mở khóa Smeech", sm)
                sm!!
                val expectedSlots = 9 + if (input.extraSlot) 1 else 0
                assertEquals("${comp.id} [$label]: sai số slot", expectedSlots, sm.totalSlots)
                assertTrue("${comp.id} [$label]: chứa tướng khóa chưa mở", sm.board.all { it.unlockType == UnlockType.OPEN })
                assertTrue("${comp.id} [$label]: chỉ đạt ${sm.activeRegularTraitIds.size} hệ (<9)", sm.activeRegularTraitIds.size >= 9)
                assertTrue("${comp.id} [$label]: thiếu ghi chú tạm cất / mồi", sm.noteVi.isNotBlank())
            }
        }
    }

    @Test
    fun akaliCrossExclusion_baronTwoSlots_andVladimirNamesRealMainTank() {
        // Akali cross-exclusion
        var unlocked = UnlockMutexRules.toggleUnlocked(emptySet(), UnlockMutexRules.AKALI_KDA)
        assertTrue(UnlockMutexRules.AKALI_KDA in unlocked)
        assertTrue(UnlockMutexRules.isMutuallyExcluded(unlocked, UnlockMutexRules.AKALI_TD))
        unlocked = UnlockMutexRules.toggleUnlocked(unlocked, UnlockMutexRules.AKALI_TD)
        assertTrue(UnlockMutexRules.AKALI_TD in unlocked)
        assertFalse(UnlockMutexRules.AKALI_KDA in unlocked)

        // Baron Nashor = 2 slots
        val baronComp = bundle.metaBrain.comps.first { it.id == "malzart_baron" }
        val bAudit = BoardAuditor.audit(baronComp, MatchInputState(stage = "4-2", level = 9), bundle)
        assertEquals(8, bAudit.finalBoard.size)
        assertEquals(9, bAudit.totalSlotsUsed)

        // Vladimir concrete solo tank hint names real tank on board
        val bnt = bundle.metaBrain.comps.first { it.id == "blood_and_thunder" }
        val vAudit = BoardAuditor.audit(bnt, MatchInputState(stage = "4-2", level = 8), bundle)
        val mainTank = vAudit.finalBoard.first { it.role == "TANK" }.champion.nameVi
        assertNotNull(vAudit.vladimirSoloTankVi)
        assertTrue("Gợi ý mở Vladimir phải nêu đích danh Tank chính '$mainTank': ${vAudit.vladimirSoloTankVi}",
            vAudit.vladimirSoloTankVi!!.contains(mainTank)
        )
    }
}
