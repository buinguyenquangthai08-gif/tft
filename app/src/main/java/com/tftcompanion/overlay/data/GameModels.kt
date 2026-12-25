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

enum class StreakType(val labelVi: String) {
    NONE("Đánh Đều"),
    WIN("Chuỗi Thắng"),
    LOSS("Chuỗi Thua")
}

enum class GoldBucket(val labelVi: String) {
    LOW_LT20("<20g"),
    MID_20_50("20–50g"),
    HIGH_GT50(">50g")
}

enum class EmblemKind(val shortVi: String, val labelVi: String) {
    DUMMY("Đá", "Ấn Người Đá / Hình Nhân"),
    LOOSE("Rời", "Ấn Rời (Lắp Tướng)")
}

enum class TraitLadderBranch(val shortVi: String, val titleVi: String) {
    BRANCH_A_9_PIVOT("Nhánh A", "Leo 9 Tộc/Hệ + Mở Smeech → Xoay Exodia"),
    BRANCH_B_13_JAZZ_SMEECH("Nhánh B", "Cày 13–14 Tộc/Hệ + Đánh Thẳng Jazz Smeech"),
    BRANCH_C_CASHOUT_13_PIVOT("Nhánh C", "Nổ Hũ 13 Tộc/Hệ (Găng AS + Sao Chép) → Xoay 5g")
}

data class TraitInfo(
    val id: String,
    val nameVi: String,
    val nameEn: String,
    val breakpoints: List<Int>,
    val isUnique: Boolean,
    val countsByStarLevel: Boolean = false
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
) {
    val slotSize: Int get() = teamSize
}

data class ItemInfo(
    val apiName: String,
    val nameVi: String,
    val nameEn: String,
    val category: ItemCategory,
    val recipe: List<String> = emptyList()
)

data class AugmentInfo(
    val apiName: String,
    val nameVi: String,
    val nameEn: String,
    val tier: AugmentTier,
    val descShort: String,
    val tags: List<String>,
    val paramType: String = "NONE",
    val paramCount: Int = 0,
    val paramHeroId: String = ""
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
    val regularTraits: List<TraitInfo> by lazy { traits.filter { !it.isUnique } }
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

data class OpenEncounterInfo(
    val id: String,
    val labelVi: String,
    val hintVi: String,
    val tags: List<String>
)

data class TraitLadderStep(
    val traits: Int,
    val rewardVi: String,
    val isEmpty: Boolean
)

data class PrismaticTourQuestInfo(
    val augmentPrefix: String,
    val traitId: String,
    val nameVi: String,
    val requirementsVi: String,
    val tipVi: String
)

data class CashoutTableInfo(
    val id: String,
    val titleVi: String,
    val summaryVi: String,
    val rows: List<String>
)

data class RollOddsTableData(
    val bagSizes: Map<Int, Int>,
    val champsPerCost: Map<Int, Int>,
    val oddsByLevel: Map<Int, List<Int>>
)

data class MetaBrainDataset(
    val patch: String,
    val setNumber: Int,
    val updatedAt: String,
    val comps: List<MetaCompSpec>,
    val unlockGuide: List<UnlockGuideEntry>,
    val augmentRatings: List<AugmentRatingEntry>,
    val unitAntiOverlapRules: List<UnitAntiOverlapRule>,
    val traitAntiOverlapRules: List<TraitAntiOverlapRule>,
    val openEncounters: List<OpenEncounterInfo> = emptyList(),
    val traitLadderTable: List<TraitLadderStep> = emptyList(),
    val prismaticTourQuests: List<PrismaticTourQuestInfo> = emptyList(),
    val cashoutTables: List<CashoutTableInfo> = emptyList(),
    val rollOddsTable: RollOddsTableData = RollOddsTableData(emptyMap(), emptyMap(), emptyMap())
) {
    val unlockGuideById: Map<String, UnlockGuideEntry> by lazy { unlockGuide.associateBy { it.apiName } }
    val augmentRatingsById: Map<String, AugmentRatingEntry> by lazy { augmentRatings.associateBy { it.apiName } }
    val unitRulesById: Map<String, UnitAntiOverlapRule> by lazy { unitAntiOverlapRules.associateBy { it.apiName } }
    val encountersById: Map<String, OpenEncounterInfo> by lazy { openEncounters.associateBy { it.id } }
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

/**
 * Luật loại trừ chéo Set 19: Mở Akali K/DA khóa vĩnh viễn Akali True Damage (và ngược lại).
 */
object UnlockMutexRules {
    const val AKALI_KDA = "DA_AkaliKDA19"
    const val AKALI_TD = "DA_Akali_TrueDamage19"

    fun toggleUnlocked(current: Set<String>, targetId: String): Set<String> {
        val next = current.toMutableSet()
        if (!next.add(targetId)) {
            next.remove(targetId)
        } else {
            if (targetId == AKALI_KDA) next.remove(AKALI_TD)
            if (targetId == AKALI_TD) next.remove(AKALI_KDA)
        }
        return next
    }

    fun isMutuallyExcluded(unlocked: Set<String>, champId: String): Boolean =
        (champId == AKALI_KDA && AKALI_TD in unlocked) ||
            (champId == AKALI_TD && AKALI_KDA in unlocked)
}

data class AugmentParamState(
    val paramChampId: String = "",
    val paramChamp2Id: String = "",
    val paramEmblems: List<String> = emptyList(),
    val paramArtifactId: String = "",
    val traitLadderBranch: TraitLadderBranch? = null,
    val traitLadderRung: Int = 0
)

data class MatchInputState(
    val stage: String = "2-1",
    val level: Int = 4,
    val hpStatus: HpStatus = HpStatus.HEALTHY,
    val streak: StreakType = StreakType.NONE,
    val goldBucket: GoldBucket = GoldBucket.MID_20_50,
    val extraSlot: Boolean = false,
    val econRich: Boolean = false,
    val encounterId: String = "normal",
    val traitLadderBranch: TraitLadderBranch? = null,
    val sonaExtraTraitId: String? = null,
    val emblems: List<SelectedEmblem> = emptyList(),
    val augmentIds: List<String> = emptyList(), // up to 4 owned augments
    val augmentParams: Map<String, AugmentParamState> = emptyMap(),
    val unlockedChampIds: Set<String> = emptySet(),
    val ownedChamps: Map<String, Int> = emptyMap(), // apiName -> stars (1..3), UNLIMITED
    val itemCounts: Map<String, Int> = emptyMap()   // apiName -> count (1..9), UNLIMITED
) {
    val hasTraitLadder: Boolean get() = "DA_TraitLadder" in augmentIds
    val hasNo3Star: Boolean get() = "DA_DuplicatorDeal" in augmentIds
    val activePrismaticTourId: String?
        get() = augmentIds.firstOrNull { it.contains("PrismaticTour") }

    fun toRustStateJson(compareAugmentIds: List<String> = emptyList()): String {
        fun q(s: String): String = "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"") + "\""
        val sb = StringBuilder(512)
        sb.append('{')
        sb.append("\"stage\":").append(q(stage))
        sb.append(",\"level\":").append(level)
        sb.append(",\"hpStatus\":").append(q(hpStatus.name))
        sb.append(",\"streak\":").append(q(streak.name))
        sb.append(",\"goldBucket\":").append(q(goldBucket.name))
        sb.append(",\"extraSlot\":").append(extraSlot)
        sb.append(",\"econRich\":").append(econRich)
        sb.append(",\"encounterId\":").append(q(encounterId))
        sb.append(",\"traitLadderBranch\":").append(q(traitLadderBranch?.name.orEmpty()))
        sb.append(",\"sonaExtraTraitId\":").append(q(sonaExtraTraitId.orEmpty()))
        sb.append(",\"emblems\":[")
        emblems.forEachIndexed { i, e ->
            if (i > 0) sb.append(',')
            sb.append("{\"traitId\":").append(q(e.traitId))
                .append(",\"kind\":").append(q(e.kind.name))
                .append(",\"count\":").append(e.count).append('}')
        }
        sb.append("],\"augmentSelections\":[")
        augmentIds.forEachIndexed { i, aid ->
            if (i > 0) sb.append(',')
            val p = augmentParams[aid] ?: AugmentParamState()
            sb.append("{\"apiName\":").append(q(aid))
                .append(",\"paramChampId\":").append(q(p.paramChampId))
                .append(",\"paramChamp2Id\":").append(q(p.paramChamp2Id))
                .append(",\"paramEmblems\":[")
                .append(p.paramEmblems.joinToString(",") { q(it) })
                .append("],\"paramArtifactId\":").append(q(p.paramArtifactId))
                .append(",\"traitLadderBranch\":").append(q(p.traitLadderBranch?.name ?: traitLadderBranch?.name.orEmpty()))
                .append(",\"traitLadderRung\":").append(p.traitLadderRung).append('}')
        }
        sb.append("],\"unlockedChampIds\":[").append(unlockedChampIds.joinToString(",") { q(it) }).append(']')
        sb.append(",\"ownedChamps\":{")
        var first = true
        ownedChamps.forEach { (k, v) ->
            if (!first) sb.append(','); first = false
            sb.append(q(k)).append(':').append(v)
        }
        sb.append("},\"itemCounts\":{")
        first = true
        itemCounts.forEach { (k, v) ->
            if (!first) sb.append(','); first = false
            sb.append(q(k)).append(':').append(v)
        }
        sb.append("},\"compareAugmentIds\":[").append(compareAugmentIds.joinToString(",") { q(it) }).append(']')
        sb.append(",\"limit\":3}")
        return sb.toString()
    }

    /** Helper to add +1 emblem with zero cap */
    fun addEmblem(traitId: String, kind: EmblemKind): MatchInputState {
        val list = emblems.toMutableList()
        val idx = list.indexOfFirst { it.traitId == traitId && it.kind == kind }
        if (idx >= 0) {
            list[idx] = list[idx].copy(count = list[idx].count + 1)
        } else {
            list.add(SelectedEmblem(traitId, kind, 1))
        }
        return copy(emblems = list)
    }

    /** Decrement emblem by 1 (remove if reaches 0) */
    fun decrementEmblem(traitId: String, kind: EmblemKind): MatchInputState {
        val list = emblems.toMutableList()
        val idx = list.indexOfFirst { it.traitId == traitId && it.kind == kind }
        if (idx >= 0) {
            val cur = list[idx]
            if (cur.count <= 1) list.removeAt(idx) else list[idx] = cur.copy(count = cur.count - 1)
        }
        return copy(emblems = list)
    }

    /** Add +1 item (max 9 copies per item, NO total cap!) */
    fun addItem(itemId: String): MatchInputState {
        val next = itemCounts.toMutableMap()
        next[itemId] = ((next[itemId] ?: 0) + 1).coerceAtMost(9)
        return copy(itemCounts = next)
    }

    /** Decrement item by 1 (remove if reaches 0) */
    fun decrementItem(itemId: String): MatchInputState {
        val next = itemCounts.toMutableMap()
        val cur = next[itemId] ?: 0
        if (cur <= 1) next.remove(itemId) else next[itemId] = cur - 1
        return copy(itemCounts = next)
    }

    /** Increment champion star level: 0 -> 1 -> 2 -> 3 (stays at 3★, NEVER auto-deletes!) */
    fun upgradeChamp(champId: String): MatchInputState {
        val next = ownedChamps.toMutableMap()
        val cur = next[champId] ?: 0
        next[champId] = (cur + 1).coerceIn(1, 3)
        return copy(ownedChamps = next)
    }

    /** Decrement champion star level: 3 -> 2 -> 1 -> removed */
    fun downgradeChamp(champId: String): MatchInputState {
        val next = ownedChamps.toMutableMap()
        val cur = next[champId] ?: 0
        if (cur <= 1) next.remove(champId) else next[champId] = cur - 1
        return copy(ownedChamps = next)
    }
}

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
                isUnique = MiniJson.asBoolean(m["isUnique"]),
                countsByStarLevel = MiniJson.asBoolean(m["countsByStarLevel"])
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
            val sz = MiniJson.asInt(m["slotSize"], MiniJson.asInt(m["teamSize"], 1))
            ChampionInfo(
                apiName = MiniJson.asString(m["apiName"]),
                nameVi = MiniJson.asString(m["nameVi"]),
                nameEn = MiniJson.asString(m["nameEn"]),
                cost = MiniJson.asInt(m["cost"], 1),
                teamSize = sz,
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
                category = ItemCategory.fromRaw(MiniJson.asString(m["category"], "CRAFTED")),
                recipe = MiniJson.asList(m["recipe"]).map { MiniJson.asString(it) }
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
                tags = MiniJson.asList(m["tags"]).map { MiniJson.asString(it) },
                paramType = MiniJson.asString(m["paramType"], "NONE").ifBlank { "NONE" },
                paramCount = MiniJson.asInt(m["paramCount"], 0),
                paramHeroId = MiniJson.asString(m["paramHeroId"])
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
        val encounters = MiniJson.asList(root["openEncounters"]).map { el ->
            val m = MiniJson.asMap(el)
            OpenEncounterInfo(
                id = MiniJson.asString(m["id"]),
                labelVi = MiniJson.asString(m["labelVi"]),
                hintVi = MiniJson.asString(m["hintVi"]),
                tags = MiniJson.asList(m["tags"]).map { MiniJson.asString(it) }
            )
        }
        val ladderTable = MiniJson.asList(root["traitLadderTable"]).map { el ->
            val m = MiniJson.asMap(el)
            TraitLadderStep(
                traits = MiniJson.asInt(m["traits"]),
                rewardVi = MiniJson.asString(m["rewardVi"]),
                isEmpty = MiniJson.asBoolean(m["isEmpty"])
            )
        }
        val quests = MiniJson.asList(root["prismaticTourQuests"]).map { el ->
            val m = MiniJson.asMap(el)
            PrismaticTourQuestInfo(
                augmentPrefix = MiniJson.asString(m["augmentPrefix"]),
                traitId = MiniJson.asString(m["traitId"]),
                nameVi = MiniJson.asString(m["nameVi"]),
                requirementsVi = MiniJson.asString(m["requirementsVi"]),
                tipVi = MiniJson.asString(m["tipVi"])
            )
        }
        val cashouts = MiniJson.asList(root["cashoutTables"]).map { el ->
            val m = MiniJson.asMap(el)
            CashoutTableInfo(
                id = MiniJson.asString(m["id"]),
                titleVi = MiniJson.asString(m["titleVi"]),
                summaryVi = MiniJson.asString(m["summaryVi"]),
                rows = MiniJson.asList(m["rows"]).map { MiniJson.asString(it) }
            )
        }
        val roMap = MiniJson.asMap(root["rollOddsTable"])
        val bagSizes = MiniJson.asMap(roMap["bagSizes"]).entries.associate { (k, v) -> k.toInt() to MiniJson.asInt(v) }
        val perCost = MiniJson.asMap(roMap["champsPerCost"]).entries.associate { (k, v) -> k.toInt() to MiniJson.asInt(v) }
        val oddsByLv = MiniJson.asMap(roMap["oddsByLevel"]).entries.associate { (k, v) ->
            k.toInt() to MiniJson.asList(v).map { MiniJson.asInt(it) }
        }

        return MetaBrainDataset(
            patch = MiniJson.asString(root["patch"], "19.2b"),
            setNumber = MiniJson.asInt(root["setNumber"], 19),
            updatedAt = MiniJson.asString(root["updatedAt"]),
            comps = comps,
            unlockGuide = unlockGuide,
            augmentRatings = augmentRatings,
            unitAntiOverlapRules = unitRules,
            traitAntiOverlapRules = traitRules,
            openEncounters = encounters,
            traitLadderTable = ladderTable,
            prismaticTourQuests = quests,
            cashoutTables = cashouts,
            rollOddsTable = RollOddsTableData(bagSizes, perCost, oddsByLv)
        )
    }
}
