package com.tftcompanion.overlay.engine

import com.tftcompanion.overlay.data.MatchInputState
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Suite 4/7: ComponentCraftAndOverlapTest
 */
class ComponentCraftAndOverlapTest {
    private val bundle = TestBundleLoader.bundle

    @Test
    fun fiveRodsOneTearOneBelt_craftsValidItemsAndForbidsBtGunbladeOnVladimir() {
        val comp = bundle.metaBrain.comps.first { it.id == "blood_and_thunder" }
        val input = MatchInputState(
            stage = "4-2", level = 8,
            itemCounts = mapOf(
                "DA_Component_NeedlesslyLargeRod" to 5,
                "DA_Component_TearOfTheGoddess" to 1,
                "DA_Component_GiantsBelt" to 1,
                "DA_Bloodthirster" to 1,
                "DA_HextechGunblade" to 1
            )
        )
        val audit = BoardAuditor.audit(comp, input, bundle)
        val cp = audit.craftPlan
        assertTrue("Phải gợi ý ghép đồ ngay từ 5 Gậy + 1 Nước Mắt + 1 Đai", cp.craftNow.isNotEmpty())
        assertTrue("Không được gợi ý Kiếm Súng/Huyết Kiếm cho Vladimir",
            cp.craftNow.none { it.targetUnitId == "DA_Vladimir19" && it.itemId in setOf("DA_Bloodthirster", "DA_HextechGunblade") }
        )
        assertTrue("Phải báo dư chính xác Gậy Quá Khổ", (cp.leftoverComponents["DA_Component_NeedlesslyLargeRod"] ?: 0) >= 1)
        val warns = audit.forbiddenWarnings.joinToString("\n")
        assertTrue("Phải cảnh báo Vladimir cấm Huyết Kiếm / Kiếm Súng:\n$warns",
            warns.contains("Vladimir") && warns.contains("Huyết Kiếm") && warns.contains("Kiếm Súng")
        )
    }

    @Test
    fun warnsZeri_tfTangoDuplicateBurn_andZeroManaUnits() {
        val disco = bundle.metaBrain.comps.first { it.id == "nine_at_the_disco" }
        val dAudit = BoardAuditor.audit(
            disco,
            MatchInputState(
                stage = "4-2", level = 9,
                itemCounts = mapOf("DA_GuinsoosRageblade" to 1, "DA_LastWhisper" to 1, "DA_BlueBuff" to 1)
            ),
            bundle
        )
        val dw = dAudit.forbiddenWarnings.joinToString("\n")
        assertTrue("Zeri cấm Cuồng Đao:\n$dw", dw.contains("Zeri") && dw.contains("Cuồng Đao"))
        assertTrue("Zeri né Cung Xanh:\n$dw", dw.contains("Zeri") && dw.contains("Cung Xanh"))
        assertTrue("Zeri/Mundo 0/0 Mana cấm Bùa Xanh:\n$dw", dw.contains("0/0 Mana") && dw.contains("Bùa Xanh"))

        val tfComp = bundle.metaBrain.comps.first { it.id == "greatest_tricks_tf" }
        val tAudit = BoardAuditor.audit(
            tfComp,
            MatchInputState(stage = "4-2", level = 8, itemCounts = mapOf("DA_Morellonomicon" to 1)),
            bundle
        )
        val tw = tAudit.forbiddenWarnings.joinToString("\n")
        assertTrue("TF + Tango Partner cấm chồng Đốt/Quỷ Thư:\n$tw", tw.contains("Tango") && tw.contains("Quỷ Thư"))
    }
}
