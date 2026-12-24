package com.tftcompanion.overlay.engine

import com.tftcompanion.overlay.data.EmblemKind
import com.tftcompanion.overlay.data.HpStatus
import com.tftcompanion.overlay.data.MatchInputState
import com.tftcompanion.overlay.data.SelectedEmblem
import com.tftcompanion.overlay.data.TraitLadderBranch
import com.tftcompanion.overlay.data.UnlockType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Suite 1/7: TraitLadderAndSpecialAugmentTest
 */
class TraitLadderAndSpecialAugmentTest {
    private val bundle = TestBundleLoader.bundle
    private val sd = bundle.staticData

    @Test
    fun oneEmblem_noUnlocks_hits9TraitsAtLv7AndWarnsAlune() {
        val input = MatchInputState(
            stage = "2-1", level = 4, hpStatus = HpStatus.HEALTHY,
            augmentIds = listOf("DA_TraitLadder"),
            emblems = listOf(SelectedEmblem("DA_Hitmaker19", EmblemKind.DUMMY, 1))
        )
        val plan = MaxTraitBoardSolver.solveTraitLadderPlan(input, bundle)
        assertTrue("Lv7 phải đạt >= 9 hệ thường, thực tế=${plan.level7Plan.activeRegularTraitIds.size}", plan.level7Plan.activeRegularTraitIds.size >= 9)
        assertTrue("Lv7 KHÔNG được chứa tướng khóa", plan.level7Plan.board.all { it.unlockType == UnlockType.OPEN })
        assertTrue("Phải cảnh báo mở Alune khi chỉ có 1 Ấn", plan.needsAluneWarning)
        val hint = plan.aluneHintVi.orEmpty()
        assertTrue("Phải liệt kê 4 Heartsteel rẻ nhất (Sett · Kayn · Ezreal · K'Sante): $hint",
            hint.contains("Sett") && hint.contains("Kayn") && hint.contains("Ezreal") && hint.contains("K'Sante")
        )
        assertTrue("Phải cảnh báo mốc 10-12 không có quà", plan.warningNoReward10to12Vi.contains("10") && plan.warningNoReward10to12Vi.contains("12"))
    }

    @Test
    fun oneEmblem_withAlune_hits13NonUniqueTraitsAtLv9ExcludingUniques() {
        val input = MatchInputState(
            stage = "3-2", level = 7, hpStatus = HpStatus.HEALTHY,
            augmentIds = listOf("DA_TraitLadder"),
            emblems = listOf(SelectedEmblem("DA_Hitmaker19", EmblemKind.DUMMY, 1)),
            unlockedChampIds = setOf("DA_Alune19")
        )
        val plan = MaxTraitBoardSolver.solveTraitLadderPlan(input, bundle)
        assertFalse(plan.needsAluneWarning)
        assertTrue("Lv9 với Alune + Ấn Hitmaker phải đạt >= 13 hệ thường, thực tế=${plan.level9Plan.activeRegularTraitIds.size}",
            plan.level9Plan.activeRegularTraitIds.size >= 13
        )
        assertTrue("Không được tính bất kỳ Hệ Độc Nhất nào",
            plan.level9Plan.activeRegularTraitIds.all { sd.traitsById[it]?.isUnique == false }
        )
    }

    @Test
    fun twoEmblems_jazzAndJuggernaut_branchB_hits13PlusWithJazzAndSmeech() {
        val input = MatchInputState(
            stage = "3-2", level = 8, hpStatus = HpStatus.HEALTHY,
            augmentIds = listOf("DA_TraitLadder"),
            traitLadderBranch = TraitLadderBranch.BRANCH_B_13_JAZZ_SMEECH,
            emblems = listOf(
                SelectedEmblem("DA_Jazz19", EmblemKind.DUMMY, 1),
                SelectedEmblem("DA_Juggernaut19", EmblemKind.DUMMY, 1)
            ),
            unlockedChampIds = setOf("DA_Alune19", "DA_Tristana19", "DA_Smeech19")
        )
        val plan = MaxTraitBoardSolver.solveTraitLadderPlan(input, bundle, TraitLadderBranch.BRANCH_B_13_JAZZ_SMEECH)
        assertTrue("Lv9 Nhánh B (Jazz + Jugg) phải đạt >= 13 hệ thường (thực tế=${plan.level9Plan.activeRegularTraitIds.size})",
            plan.level9Plan.activeRegularTraitIds.size >= 13
        )
        assertTrue("Lv9 Nhánh B phải kích hoạt Jazz", "DA_Jazz19" in plan.level9Plan.activeRegularTraitIds)
        assertTrue("Lv10 Nhánh B phải có đủ cả Smeech lẫn Jazz + >= 13 hệ thường",
            plan.level10Plan.board.any { it.apiName == "DA_Smeech19" } &&
                "DA_Jazz19" in plan.level10Plan.activeRegularTraitIds &&
                plan.level10Plan.activeRegularTraitIds.size >= 13
        )
    }

    @Test
    fun allThreeBranchesReturnDistinctPlans_andPrismaticTourQuestsMatch192b() {
        val base = MatchInputState(
            stage = "2-1", level = 4, hpStatus = HpStatus.HEALTHY,
            augmentIds = listOf("DA_TraitLadder"),
            emblems = listOf(SelectedEmblem("DA_Jazz19", EmblemKind.DUMMY, 1), SelectedEmblem("DA_Juggernaut19", EmblemKind.DUMMY, 1)),
            unlockedChampIds = setOf("DA_Alune19", "DA_Smeech19")
        )
        val pA = MaxTraitBoardSolver.solveTraitLadderPlan(base, bundle, TraitLadderBranch.BRANCH_A_9_PIVOT)
        val pB = MaxTraitBoardSolver.solveTraitLadderPlan(base, bundle, TraitLadderBranch.BRANCH_B_13_JAZZ_SMEECH)
        val pC = MaxTraitBoardSolver.solveTraitLadderPlan(base, bundle, TraitLadderBranch.BRANCH_C_CASHOUT_13_PIVOT)
        assertNotEquals(pA.branchActionVi, pB.branchActionVi)
        assertNotEquals(pB.branchActionVi, pC.branchActionVi)
        assertNotEquals(pA.level10Plan.board.map { it.apiName }, pB.level10Plan.board.map { it.apiName })

        // Verify all 5 Prismatic Tour quests match Patch 19.2b requirements
        val quests = bundle.metaBrain.prismaticTourQuests
        assertEquals(5, quests.size)
        val hs = quests.first { it.traitId == "DA_Heartsteel19" }
        assertTrue(hs.requirementsVi.contains("125.000") && hs.requirementsVi.contains("75.000") && hs.requirementsVi.contains("130.000") && hs.requirementsVi.contains("32.000"))
        val kda = quests.first { it.traitId == "DA_KDA19" }
        assertTrue(kda.requirementsVi.contains("21"))
        val td = quests.first { it.traitId == "DA_TrueDamage19" }
        assertTrue(td.requirementsVi.contains("LWLWWLW"))
    }
}
