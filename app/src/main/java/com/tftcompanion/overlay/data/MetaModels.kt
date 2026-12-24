package com.tftcompanion.overlay.data

import com.tftcompanion.overlay.overlay.TierRank

data class AugmentStat(
    val tier: TierRank,
    val avp: Float,
    val top4: Float,
    val pickRate: Float = 0f,
    val hint: String = "",
    val synergyTraits: List<String> = emptyList(),
    val antiOverlapTags: List<String> = emptyList()
)

data class ArtifactStat(
    val tier: TierRank,
    val avp: Float,
    val top4: Float,
    val hint: String = "",
    val bestHolders: List<String> = emptyList()
)

data class CompDef(
    val id: String,
    val name: String,
    val tier: TierRank,
    val avp: Float,
    val top4: Float,
    val playstyle: String,
    val coreUnits: List<String>,
    val flexUnits: List<String> = emptyList(),
    val keyItems: List<String> = emptyList(),
    val emblemTraits: List<String> = emptyList(),
    val antiOverlapTags: List<String> = emptyList(),
    val hint: String = ""
)

data class MetaStats(
    val patch: String = "",
    val setNumber: Int = 0,
    val source: String = "",
    val updatedAt: String = "",
    val isSampleData: Boolean = true,
    val augments: Map<String, AugmentStat> = emptyMap(),
    val artifacts: Map<String, ArtifactStat> = emptyMap(),
    val comps: List<CompDef> = emptyList()
)
