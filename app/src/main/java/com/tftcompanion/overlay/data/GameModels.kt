package com.tftcompanion.overlay.data

import com.tftcompanion.overlay.core.util.MiniJson

enum class UnlockType {
    OPEN,
    INSTANT_1_ROUND,
    EARLY_STACK;

    companion object {
        fun fromRaw(raw: String): UnlockType = when (raw.uppercase()) {
            "INSTANT_1_ROUND" -> INSTANT_1_ROUND
            "EARLY_STACK" -> EARLY_STACK
            else -> OPEN
        }
    }
}

enum class ItemCategory(val labelVi: String) {
    COMPONENT("Mảnh Đồ"),
    CRAFTED("Đồ Đã Ghép"),
    ARTIFACT("Tạo Tác"),
    RADIANT("Ánh Sáng");

    companion object {
        fun fromRaw(raw: String): ItemCategory = when (raw.uppercase()) {
            "COMPONENT" -> COMPONENT
            "ARTIFACT" -> ARTIFACT
            "RADIANT" -> RADIANT
            else -> CRAFTED
        }
    }
}

enum class AugmentTier(val labelVi: String) {
    SILVER("Bạc"),
    GOLD("Vàng"),
    PRISMATIC("Kim Cương");

    companion object {
        fun fromRaw(raw: String): AugmentTier = when (raw.uppercase()) {
            "SILVER" -> SILVER
            "PRISMATIC" -> PRISMATIC
            else -> GOLD
        }
    }
}

enum class Playstyle(val labelVi: String) {
    FAST_9("Fast 9"),
    FAST_8("Fast 8"),
    REROLL_7("Slow Roll 7"),
    REROLL_6("Slow Roll 6"),
    VERTICAL("Tộc Dọc");

    companion object {
        fun fromRaw(raw: String): Playstyle = when (raw.uppercase()) {
            "FAST_9" -> FAST_9
            "REROLL_7" -> REROLL_7
            "REROLL_6" -> REROLL_6
            "VERTICAL" -> VERTICAL
            else -> FAST_8
        }
    }
}

enum class HpStatus(val labelVi: String) {
    HEALTHY("Khỏe >60"),
    OK("Ổn 35–60"),
    LOW("Thấp <35 (Cứu Top 4)")
}

enum class EmblemKind(val shortVi: String, val labelVi: String) {
    DUMMY("Đá", "Ấn Người Đá / Hình Nhân"),
    LOOSE("Rời", "Ấn Rời (Lắp Tướng)")
}

data class TraitInfo(
    val id: String,
    val nameVi: String,
    val nameEn: String,
    val breakpoints: List<Int>,
    val isUnique: Boolean
)

data class EmblemInfo(
    val apiName: String,
    val nameVi: String,
    val nameEn: String,
    val traitId: String,
    val traitNameVi: String,
    val traitNameEn: String
)

data class ChampionInfo(
    val apiName: String,
    val nameVi: String,
    val nameEn: String,
    val cost: Int,
    val teamSize: Int,
    val traitIds: List<String>,
    val traitsVi: List<String>,
    val mana: Int,
    val unlockType: UnlockType
)

data class ItemInfo(
    val apiName: String,
    val nameVi: String,
    val nameEn: String,
    val category: ItemCategory
)

data class AugmentInfo(
    val apiName: String,
    val nameVi: String,
    val nameEn: String,
    val tier: AugmentTier,
    val descShort: String,
    val tags: List<String>
)

data class StaticDataset(
    val patch: String,
    val setNumber: Int,
    val setName: String,
    val updatedAt: String,
    val traits: List<TraitInfo>,
    val emblems: List<EmblemInfo>,
    val champions: List<ChampionInfo>,
    val items: List<ItemInfo>,
    val augments: List<AugmentInfo>
) {
    val traitsById: Map<String, TraitInfo> by lazy { traits.associateBy { it.id } }
    val champsById: Map<String, ChampionInfo> by lazy { champions.associateBy { it.apiName } }
    val itemsById: Map<String, ItemInfo> by lazy { items.associateBy { it.apiName } }
    val emblemsByTraitId: Map<String, EmblemInfo> by lazy { emblems.associateBy { it.traitId } }
    val augmentsById: Map<String, AugmentInfo> by lazy { augments.associateBy { it.apiName } }
    val unlockables: List<ChampionInfo> by lazy { champions.filter { it.unlockType != UnlockType.OPEN } }
}

data class BoardMemberSpec(
    val apiName: String,
    val role: String,
    val priority: Int,
    val swappable: Boolean
)

data class StageGuides(
    val stage2: String,
    val stage3: String,
    val stage4: String,
    val stage5: String,
    val lowHpPivot: String
)

data class MetaCompSpec(
    val id: String,
    val nameVi: String,
    val playstyle: Playstyle,
    val tier: String,
    val avgPlacement: Double,
    val top1Rate: Double,
    val targetLevel: Int,
    val level8Board: List<String>,
    val finalBoard: List<BoardMemberSpec>,
    val coreTraits: List<String>,
    val emblemSynergies: Map<String, Int>,
    val preferredAugmentTags: List<String>,
    val coreItemsByUnit: Map<String, List<String>>,
    val positioningTips: List<String>,
    val stageGuides: StageGuides
)

data class UnlockGuideEntry(
    val apiName: String,
    val unlockType: UnlockType,
    val minLevel: Int,
    val conditionVi: String,
    val cheapestTrickVi: String,
    val recommendedStage: String
)

data class AugmentRatingEntry(
    val apiName: String,
    val baseTier: String,
    val scoresByStage: Map<String, Int>,
    val synergyTags: List<String>,
    val reasonVi: String
)

data class UnitAntiOverlapRule(
    val apiName: String,
    val tags: List<String>,
    val forbiddenItems: List<String>,
    val notesVi: String
)

data class TraitAntiOverlapRule(
    val traitId: String,
    val minCount: Int,
    val tags: List<String>,
    val forbiddenItems: List<String>,
    val notesVi: String
)

data class MetaBrainDataset(
    val patch: String,
    val setNumber: Int,
    val updatedAt: String,
    val comps: List<MetaCompSpec>,
    val unlockGuide: List<UnlockGuideEntry>,
    val augmentRatings: List<AugmentRatingEntry>,
    val unitAntiOverlapRules: List<UnitAntiOverlapRule>,
    val traitAntiOverlapRules: List<TraitAntiOverlapRule>
) {
    val unlockGuideById: Map<String, UnlockGuideEntry> by lazy { unlockGuide.associateBy { it.apiName } }
    val augmentRatingsById: Map<String, AugmentRatingEntry> by lazy { augmentRatings.associateBy { it.apiName } }
    val unitRulesById: Map<String, UnitAntiOverlapRule> by lazy { unitAntiOverlapRules.associateBy { it.apiName } }
}

data class TftBundle(
    val staticData: StaticDataset,
    val metaBrain: MetaBrainDataset
)

data class SelectedEmblem(
    val traitId: String,
    val kind: EmblemKind,
    val count: Int = 1
)

data class MatchInputState(
    val stage: String = "2-1",
    val level: Int = 4,
    val hpStatus: HpStatus = HpStatus.HEALTHY,
    val extraSlot: Boolean = false,
    val econRich: Boolean = false,
    val emblems: List<SelectedEmblem> = emptyList(),
    val augmentIds: List<String> = emptyList(),
    val unlockedChampIds: Set<String> = emptySet(),
    val ownedChamps: Map<String, Int> = emptyMap(), // apiName -> stars (1..3)
    val itemCounts: Map<String, Int> = emptyMap()   // apiName -> count (1..2)
)

object TftJsonParser {
    fun parseStatic(raw: String): StaticDataset {
        val root = MiniJson.asMap(MiniJson.parse(raw))
        val traits = MiniJson.asList(root["traits"]).map { el ->
            val m = MiniJson.asMap(el)
            TraitInfo(
                id = MiniJson.asString(m["id"]),
                nameVi = MiniJson.asString(m["nameVi"]),
                nameEn = MiniJson.asString(m["nameEn"]),
                breakpoints = MiniJson.asList(m["breakpoints"]).map { MiniJson.asInt(it) },
                isUnique = MiniJson.asBoolean(m["isUnique"])
            )
        }
        val emblems = MiniJson.asList(root["emblems"]).map { el ->
            val m = MiniJson.asMap(el)
            EmblemInfo(
                apiName = MiniJson.asString(m["apiName"]),
                nameVi = MiniJson.asString(m["nameVi"]),
                nameEn = MiniJson.asString(m["nameEn"]),
                traitId = MiniJson.asString(m["traitId"]),
                traitNameVi = MiniJson.asString(m["traitNameVi"]),
                traitNameEn = MiniJson.asString(m["traitNameEn"])
            )
        }
        val champions = MiniJson.asList(root["champions"]).map { el ->
            val m = MiniJson.asMap(el)
            ChampionInfo(
                apiName = MiniJson.asString(m["apiName"]),
                nameVi = MiniJson.asString(m["nameVi"]),
                nameEn = MiniJson.asString(m["nameEn"]),
                cost = MiniJson.asInt(m["cost"], 1),
                teamSize = MiniJson.asInt(m["teamSize"], 1),
                traitIds = MiniJson.asList(m["traitIds"]).map { MiniJson.asString(it) },
                traitsVi = MiniJson.asList(m["traitsVi"]).map { MiniJson.asString(it) },
                mana = MiniJson.asInt(m["mana"], 0),
                unlockType = UnlockType.fromRaw(MiniJson.asString(m["unlockType"], "OPEN"))
            )
        }
        val items = MiniJson.asList(root["items"]).map { el ->
            val m = MiniJson.asMap(el)
            ItemInfo(
                apiName = MiniJson.asString(m["apiName"]),
                nameVi = MiniJson.asString(m["nameVi"]),
                nameEn = MiniJson.asString(m["nameEn"]),
                category = ItemCategory.fromRaw(MiniJson.asString(m["category"], "CRAFTED"))
            )
        }
        val augments = MiniJson.asList(root["augments"]).map { el ->
            val m = MiniJson.asMap(el)
            AugmentInfo(
                apiName = MiniJson.asString(m["apiName"]),
                nameVi = MiniJson.asString(m["nameVi"]),
                nameEn = MiniJson.asString(m["nameEn"]),
                tier = AugmentTier.fromRaw(MiniJson.asString(m["tier"], "GOLD")),
                descShort = MiniJson.asString(m["descShort"]),
                tags = MiniJson.asList(m["tags"]).map { MiniJson.asString(it) }
            )
        }
        return StaticDataset(
            patch = MiniJson.asString(root["patch"], "19.2b"),
            setNumber = MiniJson.asInt(root["setNumber"], 19),
            setName = MiniJson.asString(root["setName"], "Prismatic Tour"),
            updatedAt = MiniJson.asString(root["updatedAt"]),
            traits = traits,
            emblems = emblems,
            champions = champions,
            items = items,
            augments = augments
        )
    }

    fun parseMetaBrain(raw: String): MetaBrainDataset {
        val root = MiniJson.asMap(MiniJson.parse(raw))
        val comps = MiniJson.asList(root["comps"]).map { el ->
            val m = MiniJson.asMap(el)
            val sg = MiniJson.asMap(m["stageGuides"])
            val embMap = MiniJson.asMap(m["emblemSynergies"]).mapValues { MiniJson.asInt(it.value) }
            val itemsMap = MiniJson.asMap(m["coreItemsByUnit"]).mapValues { (_, v) ->
                MiniJson.asList(v).map { MiniJson.asString(it) }
            }
            MetaCompSpec(
                id = MiniJson.asString(m["id"]),
                nameVi = MiniJson.asString(m["nameVi"]),
                playstyle = Playstyle.fromRaw(MiniJson.asString(m["playstyle"])),
                tier = MiniJson.asString(m["tier"], "A"),
                avgPlacement = MiniJson.asDouble(m["avgPlacement"], 4.0),
                top1Rate = MiniJson.asDouble(m["top1Rate"], 15.0),
                targetLevel = MiniJson.asInt(m["targetLevel"], 8),
                level8Board = MiniJson.asList(m["level8Board"]).map { MiniJson.asString(it) },
                finalBoard = MiniJson.asList(m["finalBoard"]).map { u ->
                    val um = MiniJson.asMap(u)
                    BoardMemberSpec(
                        apiName = MiniJson.asString(um["apiName"]),
                        role = MiniJson.asString(um["role"], "SUPPORT"),
                        priority = MiniJson.asInt(um["priority"], 5),
                        swappable = MiniJson.asBoolean(um["swappable"], false)
                    )
                },
                coreTraits = MiniJson.asList(m["coreTraits"]).map { MiniJson.asString(it) },
                emblemSynergies = embMap,
                preferredAugmentTags = MiniJson.asList(m["preferredAugmentTags"]).map { MiniJson.asString(it) },
                coreItemsByUnit = itemsMap,
                positioningTips = MiniJson.asList(m["positioningTips"]).map { MiniJson.asString(it) },
                stageGuides = StageGuides(
                    stage2 = MiniJson.asString(sg["stage2"]),
                    stage3 = MiniJson.asString(sg["stage3"]),
                    stage4 = MiniJson.asString(sg["stage4"]),
                    stage5 = MiniJson.asString(sg["stage5"]),
                    lowHpPivot = MiniJson.asString(sg["lowHpPivot"])
                )
            )
        }
        val unlockGuide = MiniJson.asList(root["unlockGuide"]).map { el ->
            val m = MiniJson.asMap(el)
            UnlockGuideEntry(
                apiName = MiniJson.asString(m["apiName"]),
                unlockType = UnlockType.fromRaw(MiniJson.asString(m["unlockType"])),
                minLevel = MiniJson.asInt(m["minLevel"], 7),
                conditionVi = MiniJson.asString(m["conditionVi"]),
                cheapestTrickVi = MiniJson.asString(m["cheapestTrickVi"]),
                recommendedStage = MiniJson.asString(m["recommendedStage"])
            )
        }
        val augmentRatings = MiniJson.asList(root["augmentRatings"]).map { el ->
            val m = MiniJson.asMap(el)
            val scores = MiniJson.asMap(m["scoresByStage"]).mapValues { MiniJson.asInt(it.value) }
            AugmentRatingEntry(
                apiName = MiniJson.asString(m["apiName"]),
                baseTier = MiniJson.asString(m["baseTier"], "A"),
                scoresByStage = scores,
                synergyTags = MiniJson.asList(m["synergyTags"]).map { MiniJson.asString(it) },
                reasonVi = MiniJson.asString(m["reasonVi"])
            )
        }
        val unitRules = MiniJson.asList(root["unitAntiOverlapRules"]).map { el ->
            val m = MiniJson.asMap(el)
            UnitAntiOverlapRule(
                apiName = MiniJson.asString(m["apiName"]),
                tags = MiniJson.asList(m["tags"]).map { MiniJson.asString(it) },
                forbiddenItems = MiniJson.asList(m["forbiddenItems"]).map { MiniJson.asString(it) },
                notesVi = MiniJson.asString(m["notesVi"])
            )
        }
        val traitRules = MiniJson.asList(root["traitAntiOverlapRules"]).map { el ->
            val m = MiniJson.asMap(el)
            TraitAntiOverlapRule(
                traitId = MiniJson.asString(m["traitId"]),
                minCount = MiniJson.asInt(m["minCount"], 3),
                tags = MiniJson.asList(m["tags"]).map { MiniJson.asString(it) },
                forbiddenItems = MiniJson.asList(m["forbiddenItems"]).map { MiniJson.asString(it) },
                notesVi = MiniJson.asString(m["notesVi"])
            )
        }
        return MetaBrainDataset(
            patch = MiniJson.asString(root["patch"], "19.2b"),
            setNumber = MiniJson.asInt(root["setNumber"], 19),
            updatedAt = MiniJson.asString(root["updatedAt"]),
            comps = comps,
            unlockGuide = unlockGuide,
            augmentRatings = augmentRatings,
            unitAntiOverlapRules = unitRules,
            traitAntiOverlapRules = traitRules
        )
    }
}
