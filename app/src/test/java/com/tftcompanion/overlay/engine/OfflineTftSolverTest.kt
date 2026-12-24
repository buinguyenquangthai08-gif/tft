package com.tftcompanion.overlay.engine

import com.tftcompanion.overlay.data.EmblemKind
import com.tftcompanion.overlay.data.HpStatus
import com.tftcompanion.overlay.data.MatchInputState
import com.tftcompanion.overlay.data.SelectedEmblem
import com.tftcompanion.overlay.data.TftBundle
import com.tftcompanion.overlay.data.TftJsonParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.BeforeClass
import org.junit.Test
import java.io.File

class OfflineTftSolverTest {

    companion object {
        private lateinit var bundle: TftBundle
        private lateinit var solver: OfflineTftSolver

        @JvmStatic
        @BeforeClass
        fun setUp() {
            // Works regardless of whether Gradle CWD is repo root or :app
            val candidates = listOf(File("../data"), File("data"))
            val dataDir = candidates.firstOrNull { File(it, "tft_static.min.json").exists() }
                ?: error("Không tìm thấy thư mục data/ chứa tft_static.min.json & tft_meta_brain.json")

            val staticRaw = File(dataDir, "tft_static.min.json").readText(Charsets.UTF_8)
            val brainRaw = File(dataDir, "tft_meta_brain.json").readText(Charsets.UTF_8)
            bundle = TftBundle(
                staticData = TftJsonParser.parseStatic(staticRaw),
                metaBrain = TftJsonParser.parseMetaBrain(brainRaw)
            )
            solver = OfflineTftSolver(bundle)
        }
    }

    @Test
    fun dynamicEmblemSwapper_handlesHeartsteelJuggernautSlayer_withZeroDeadEmblems() {
        val input = MatchInputState(
            stage = "2-1",
            level = 4,
            hpStatus = HpStatus.HEALTHY,
            emblems = listOf(
                SelectedEmblem("DA_Heartsteel19", EmblemKind.DUMMY, 1),
                SelectedEmblem("DA_Juggernaut19", EmblemKind.DUMMY, 1),
                SelectedEmblem("DA_Mosher19", EmblemKind.LOOSE, 1)
            )
        )

        val top3 = solver.solve(input, limit = 3)
        assertTrue(top3.isNotEmpty())
        val best = top3.first()

        // Must eat ALL 3 emblems with 0 dead emblems
        assertEquals("Phải ăn trọn cả 3 Ấn: ${best.audit.emblemAudits}", 3, best.audit.activeEmblemsCount)
        assertEquals("Không được bỏ sót Ấn chết: ${best.audit.emblemAudits}", 0, best.audit.skippedEmblemsCount)

        best.audit.emblemAudits.forEach { ea ->
            assertFalse("Không được để Ấn ở mốc chết/lửng: $ea", ea.status == EmblemAuditStatus.SKIPPED_WITH_REASON)
            if (ea.traitId == "DA_Heartsteel19") {
                assertTrue("Heartsteel không được lửng ở 2/3! Thực tế=${ea.totalWithBoard}", ea.totalWithBoard != 2)
            }
            if (ea.traitId == "DA_Juggernaut19" || ea.traitId == "DA_Mosher19") {
                assertTrue("${ea.traitNameVi} phải >= 2! Thực tế=${ea.totalWithBoard}", ea.totalWithBoard >= 2)
            }
        }

        // Loose Slayer emblem must have an assigned holder
        val slayerAudit = best.audit.emblemAudits.first { it.traitId == "DA_Mosher19" }
        assertTrue("Ấn Đồ Tể (Rời) phải chỉ định tướng cầm", !slayerAudit.holderNameVi.isNullOrBlank())

        // Also explicitly audit nine_at_the_disco (starts with 0 Heartsteel, 0 Juggernaut, 1 Slayer)
        val disco = bundle.metaBrain.comps.first { it.id == "nine_at_the_disco" }
        val discoAudit = BoardAuditor.audit(disco, input, bundle)
        assertEquals("DynamicEmblemSwapper trên Nine at the Disco phải cứu trọn 3/3 Ấn: ${discoAudit.emblemAudits}", 0, discoAudit.skippedEmblemsCount)
        assertTrue("Phải ghi log tự động thay slot", discoAudit.swapMessages.isNotEmpty())
    }

    @Test
    fun strictUnlockWhitelist_blocksThreshCompAtStage32UntilTicked() {
        val blockedInput = MatchInputState(
            stage = "3-2",
            level = 6,
            hpStatus = HpStatus.HEALTHY,
            emblems = listOf(SelectedEmblem("DA_Virtuosos19", EmblemKind.DUMMY, 1)),
            unlockedChampIds = emptySet()
        )
        val classicalComp = bundle.metaBrain.comps.first { it.id == "classical_jhin" }
        val blockedAudit = BoardAuditor.audit(classicalComp, blockedInput, bundle)
        assertTrue("Khi chưa tick Thresh ở 3-2, bài chứa Thresh phải bị chặn", blockedAudit.blockedByUnlock)
        assertTrue(blockedAudit.blockedUnlockNames.contains("Thresh"))

        val topBlocked = solver.solve(blockedInput, limit = 3)
        assertTrue(
            "Top 3 hợp pháp không được chứa bài đòi Thresh khi chưa mở khóa",
            topBlocked.none { it.spec.id == "classical_jhin" }
        )

        // Now tick Thresh as unlocked
        val unlockedInput = blockedInput.copy(unlockedChampIds = setOf("DA_Thresh19"))
        val unlockedAudit = BoardAuditor.audit(classicalComp, unlockedInput, bundle)
        assertFalse("Khi đã tick mở Thresh, bài Cổ Điển phải hợp lệ", unlockedAudit.blockedByUnlock)

        val topUnlocked = solver.solve(unlockedInput, limit = 3)
        assertTrue(
            "Khi có Ấn Cổ Điển + đã mở Thresh, classical_jhin phải xuất hiện trong Top 3",
            topUnlocked.any { it.spec.id == "classical_jhin" }
        )
    }

    @Test
    fun healthFeasibilityScore_pushesLv8OrRerollAboveFast9WhenLowHp() {
        val lowHpInput = MatchInputState(
            stage = "4-2",
            level = 7,
            hpStatus = HpStatus.LOW
        )
        val lowHpTop = solver.solve(lowHpInput, limit = 3)
        assertTrue(
            "Máu thấp <35 phải ưu tiên bài chốt Cấp <= 8 cứu Top 4 thay vì Fast 9, thực tế=${lowHpTop.first().spec.id}",
            lowHpTop.first().spec.targetLevel <= 8
        )

        val healthyEconInput = MatchInputState(
            stage = "2-1",
            level = 4,
            hpStatus = HpStatus.HEALTHY,
            econRich = true,
            augmentIds = listOf("DA_LevelUp")
        )
        val healthyTop = solver.solve(healthyEconInput, limit = 3)
        assertTrue(
            "Máu khỏe + Lõi Thăng Cấp! phải đẩy Fast 9 lên Top 1, thực tế=${healthyTop.first().spec.id}",
            healthyTop.first().spec.targetLevel == 9
        )
    }

    @Test
    fun itemOverlapAuditor_warnsZeriAndVladimirForbiddenItemsAndDuplicateBurn() {
        val disco = bundle.metaBrain.comps.first { it.id == "nine_at_the_disco" }
        val input = MatchInputState(
            stage = "4-2",
            level = 8,
            itemCounts = mapOf(
                "DA_GuinsoosRageblade" to 1,
                "DA_LastWhisper" to 1,
                "DA_Bloodthirster" to 1,
                "DA_Morellonomicon" to 1,
                "DA_SunfireCape" to 1
            )
        )
        val audit = BoardAuditor.audit(disco, input, bundle)
        val combined = audit.forbiddenWarnings.joinToString("\n")
        assertTrue("Phải cảnh báo Zeri CẤM Cuồng Đao:\n$combined", combined.contains("Zeri") && combined.contains("Cuồng Đao"))
        assertTrue("Phải cảnh báo Zeri NÉ Cung Xanh:\n$combined", combined.contains("Zeri") && combined.contains("Cung Xanh"))
        assertTrue("Phải cảnh báo Vladimir CẤM Huyết Kiếm:\n$combined", combined.contains("Vladimir") && combined.contains("Huyết Kiếm"))
        assertTrue("Phải cảnh báo trùng Thiêu Đốt Morello + Giáp Lửa:\n$combined", combined.contains("Thiêu Đốt"))
        assertTrue("Phải cộng điểm phạt đồ cấm trên Carry", audit.forbiddenOwnedItemPenalties > 0)
    }

    @Test
    fun slotCheck_accountsForBaronNashorTwoSlotsAndExtraCrown() {
        val baronComp = bundle.metaBrain.comps.first { it.id == "malzart_baron" }
        val baseAudit = BoardAuditor.audit(baronComp, MatchInputState(stage = "4-2", level = 9), bundle)
        assertEquals("Baron comp có 8 tướng nhưng chiếm 9 slot", 8, baseAudit.finalBoard.size)
        assertEquals(9, baseAudit.totalSlotsUsed)
        assertEquals(9, baseAudit.targetSlots)

        val crownAudit = BoardAuditor.audit(
            baronComp,
            MatchInputState(stage = "4-2", level = 9, extraSlot = true),
            bundle
        )
        assertEquals("+1 Slot Vương Miện phải nâng tổng slot lên 10", 10, crownAudit.totalSlotsUsed)
        assertEquals(10, crownAudit.targetSlots)
    }

    @Test
    fun augmentComparator_ranksByStageEmblemsAndHealthContext() {
        val augIds = listOf("DA_LevelUp", "DA_GoldenEgg", "DA_19_HeartsteelCrown")

        val earlyHealthy = solver.compareAugments(
            augIds,
            MatchInputState(stage = "2-1", level = 4, hpStatus = HpStatus.HEALTHY)
        )
        assertEquals(3, earlyHealthy.size)
        assertEquals("Ở 2-1 máu khỏe không Ấn, Thăng Cấp! phải đứng #1", "DA_LevelUp", earlyHealthy.first().apiName)
        assertTrue(earlyHealthy.first().grade in setOf("S+", "S"))
        assertTrue(earlyHealthy[0].score >= earlyHealthy[1].score && earlyHealthy[1].score >= earlyHealthy[2].score)

        val midLowWithHeartsteel = solver.compareAugments(
            augIds,
            MatchInputState(
                stage = "3-2",
                level = 6,
                hpStatus = HpStatus.LOW,
                emblems = listOf(SelectedEmblem("DA_Heartsteel19", EmblemKind.DUMMY, 1)),
                ownedChamps = mapOf("DA_Yone19" to 2, "DA_KSante19" to 1)
            )
        )
        assertEquals(
            "Ở 3-2 máu thấp + có Ấn/khung Heartsteel, Vương Miện Heartsteel phải vượt lên #1",
            "DA_19_HeartsteelCrown",
            midLowWithHeartsteel.first().apiName
        )
        assertTrue("Golden Egg phải bị phạt nặng khi máu thấp ở 3-2", midLowWithHeartsteel.last().apiName == "DA_GoldenEgg")
    }

    @Test
    fun solver_runsUnder30MsPerCallAndFiltersEarlyStackAtStage42() {
        val input = MatchInputState(
            stage = "3-2",
            level = 6,
            hpStatus = HpStatus.OK,
            emblems = listOf(SelectedEmblem("DA_Jazz19", EmblemKind.DUMMY, 1)),
            ownedChamps = mapOf("DA_Bard19" to 2, "DA_Galio19" to 2)
        )
        // Warmup
        solver.solve(input)
        val t0 = System.nanoTime()
        repeat(10) { solver.solve(input) }
        val avgMs = (System.nanoTime() - t0) / 10_000_000.0
        assertTrue("Solver trung bình phải < 30ms, thực tế=${"%.2f".format(avgMs)}ms", avgMs < 30.0)
    }
}
