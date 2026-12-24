package com.tftcompanion.overlay.engine

import com.tftcompanion.overlay.data.ItemCategory
import com.tftcompanion.overlay.data.MatchInputState
import com.tftcompanion.overlay.data.MetaCompSpec
import com.tftcompanion.overlay.data.TftBundle

data class CraftSuggestion(
    val itemId: String,
    val itemNameVi: String,
    val targetUnitId: String,
    val targetUnitNameVi: String,
    val compANameVi: String,
    val compBNameVi: String,
    val isBis: Boolean
)

data class ComponentCraftPlan(
    val craftNow: List<CraftSuggestion>,
    val leftoverComponents: Map<String, Int>, // componentId -> remaining qty
    val carouselPick: List<String>,           // Vietnamese names
    val carouselAvoid: List<String>           // Vietnamese names
)

/**
 * Bộ giải ghép mảnh đồ không giới hạn (kể cả khi người dùng có 5–9 mảnh trùng nhau!).
 * Tôn trọng tuyệt đối danh sách `forbiddenItems` theo tướng & toàn đội (Zero-Overlap).
 */
object ComponentCraftSolver {

    private val BURN_ITEMS = setOf("DA_Morellonomicon", "DA_RedBuff", "DA_SunfireCape")

    fun solve(
        comp: MetaCompSpec,
        finalBoardUnitIds: Set<String>,
        input: MatchInputState,
        bundle: TftBundle
    ): ComponentCraftPlan {
        val sd = bundle.staticData
        val mb = bundle.metaBrain
        val items = sd.itemsById
        val champs = sd.champsById

        val bag = HashMap<String, Int>()
        val ownedFull = HashSet<String>()
        input.itemCounts.forEach { (id, cnt) ->
            if (cnt <= 0) return@forEach
            val info = items[id] ?: return@forEach
            if (info.category == ItemCategory.COMPONENT) {
                bag[id] = (bag[id] ?: 0) + cnt
            } else {
                ownedFull.add(id)
            }
        }

        val hasTeamBurn = ownedFull.any { it in BURN_ITEMS } ||
            finalBoardUnitIds.any { uid -> mb.unitRulesById[uid]?.tags?.contains("BUILT_IN_BURN") == true }
        var craftedBurn = hasTeamBurn

        // Build candidate crafts sorted by: BiS match on main carries/tanks first, then safe flexible items
        val craftedRecipes = sd.items.filter { it.category == ItemCategory.CRAFTED && it.recipe.size == 2 }
        val suggestions = ArrayList<CraftSuggestion>()

        // Pass 1: BiS recommendations on comp.coreItemsByUnit (strictly respecting forbidden rules)
        val prioritizedUnits = comp.coreItemsByUnit.entries.filter { it.key in finalBoardUnitIds || it.key in champs }
        for ((unitId, recItems) in prioritizedUnits) {
            val uRule = mb.unitRulesById[unitId]
            val forbidden = uRule?.forbiddenItems?.toSet().orEmpty()
            val unitName = champs[unitId]?.nameVi ?: unitId

            for (itemId in recItems) {
                if (itemId in forbidden) continue
                if (itemId in ownedFull) continue
                if (craftedBurn && itemId in BURN_ITEMS) continue
                val info = items[itemId] ?: continue
                if (info.recipe.size != 2) continue
                val a = info.recipe[0]
                val b = info.recipe[1]
                if (canConsume(bag, a, b)) {
                    consume(bag, a, b)
                    ownedFull.add(itemId)
                    if (itemId in BURN_ITEMS) craftedBurn = true
                    suggestions.add(
                        CraftSuggestion(
                            itemId = itemId,
                            itemNameVi = info.nameVi,
                            targetUnitId = unitId,
                            targetUnitNameVi = unitName,
                            compANameVi = items[a]?.nameVi ?: a,
                            compBNameVi = items[b]?.nameVi ?: b,
                            isBis = true
                        )
                    )
                }
            }
        }

        // Pass 2: Flexible non-forbidden crafts for remaining pairs (prioritizing avoiding duplicate burn/forbidden)
        val mainCarryId = comp.finalBoard.firstOrNull { it.role == "CARRY" }?.apiName
        val mainTankId = comp.finalBoard.firstOrNull { it.role == "TANK" }?.apiName
        val carryForbidden = mainCarryId?.let { mb.unitRulesById[it]?.forbiddenItems?.toSet() }.orEmpty()
        val tankForbidden = mainTankId?.let { mb.unitRulesById[it]?.forbiddenItems?.toSet() }.orEmpty()

        val safeFlexOrder = listOf(
            "DA_WarmogsArmor", "DA_GargoyleStoneplate", "DA_DragonsClaw", "DA_BrambleVest",
            "DA_JeweledGauntlet", "DA_InfinityEdge", "DA_SpearOfShojin", "DA_GiantSlayer",
            "DA_RabadonsDeathcap", "DA_Deathblade", "DA_StrikersFlail", "DA_EdgeOfNight",
            "DA_SpiritVisage", "DA_ProtectorsVow", "DA_HandOfJustice", "DA_TitansResolve",
            "DA_KrakensFury", "DA_BlueBuff", "DA_Bloodthirster", "DA_HextechGunblade",
            "DA_Morellonomicon", "DA_SunfireCape", "DA_RedBuff", "DA_Evenshroud", "DA_IonicSpark"
        )
        val flexPool = safeFlexOrder.mapNotNull { items[it] }.ifEmpty { craftedRecipes }

        var keepGoing = true
        while (keepGoing) {
            keepGoing = false
            for (info in flexPool) {
                if (info.recipe.size != 2) continue
                val a = info.recipe[0]
                val b = info.recipe[1]
                if (!canConsume(bag, a, b)) continue
                if (craftedBurn && info.apiName in BURN_ITEMS) continue

                val isTankItem = info.apiName in setOf(
                    "DA_WarmogsArmor", "DA_GargoyleStoneplate", "DA_DragonsClaw", "DA_BrambleVest",
                    "DA_SpiritVisage", "DA_ProtectorsVow", "DA_SunfireCape", "DA_Evenshroud", "DA_IonicSpark"
                )
                val targetId = if (isTankItem) mainTankId else mainCarryId
                val forb = if (isTankItem) tankForbidden else carryForbidden
                if (info.apiName in forb) continue

                consume(bag, a, b)
                if (info.apiName in BURN_ITEMS) craftedBurn = true
                suggestions.add(
                    CraftSuggestion(
                        itemId = info.apiName,
                        itemNameVi = info.nameVi,
                        targetUnitId = targetId.orEmpty(),
                        targetUnitNameVi = targetId?.let { champs[it]?.nameVi } ?: "Đội hình",
                        compANameVi = items[a]?.nameVi ?: a,
                        compBNameVi = items[b]?.nameVi ?: b,
                        isBis = false
                    )
                )
                keepGoing = true
                break
            }
        }

        val leftovers = bag.filterValues { it > 0 }.toSortedMap()

        // Carousel priorities: components needed to finish missing BiS items, avoiding heavily stacked leftovers!
        val neededCounts = HashMap<String, Int>()
        for ((uid, recItems) in prioritizedUnits) {
            val forb = mb.unitRulesById[uid]?.forbiddenItems?.toSet().orEmpty()
            for (iid in recItems) {
                if (iid in ownedFull || iid in forb) continue
                items[iid]?.recipe?.forEach { compId ->
                    neededCounts[compId] = (neededCounts[compId] ?: 0) + 1
                }
            }
        }
        val carouselPick = neededCounts.entries
            .sortedByDescending { (cid, need) -> need - (leftovers[cid] ?: 0) * 2 }
            .take(3)
            .mapNotNull { items[it.key]?.nameVi }

        val avoidSet = LinkedHashSet<String>()
        leftovers.entries.filter { it.value >= 2 }.sortedByDescending { it.value }.forEach {
            items[it.key]?.nameVi?.let { n -> avoidSet.add(n) }
        }
        if (avoidSet.isEmpty() && leftovers.isNotEmpty()) {
            val topLeft = leftovers.maxByOrNull { it.value }
            if (topLeft != null && topLeft.value >= 1 && (neededCounts[topLeft.key] ?: 0) == 0) {
                items[topLeft.key]?.nameVi?.let { avoidSet.add(it) }
            }
        }

        return ComponentCraftPlan(
            craftNow = suggestions,
            leftoverComponents = leftovers,
            carouselPick = carouselPick,
            carouselAvoid = avoidSet.take(3)
        )
    }

    private fun canConsume(bag: Map<String, Int>, a: String, b: String): Boolean =
        if (a == b) (bag[a] ?: 0) >= 2 else (bag[a] ?: 0) >= 1 && (bag[b] ?: 0) >= 1

    private fun consume(bag: MutableMap<String, Int>, a: String, b: String) {
        if (a == b) {
            bag[a] = (bag[a] ?: 0) - 2
        } else {
            bag[a] = (bag[a] ?: 0) - 1
            bag[b] = (bag[b] ?: 0) - 1
        }
    }
}
