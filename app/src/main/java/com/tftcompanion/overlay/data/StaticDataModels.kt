package com.tftcompanion.overlay.data

data class ChampDef(
    val id: String,
    val vi: String,
    val en: String,
    val cost: Int,
    val traits: List<String>
)

data class TraitDef(
    val id: String,
    val vi: String,
    val en: String
)

data class ItemDef(
    val id: String,
    val vi: String,
    val en: String,
    val comp: List<String> = emptyList(),
    val tag: String = "craft"
)

data class AugmentDef(
    val id: String,
    val vi: String,
    val en: String
)

data class StaticGameData(
    val patch: String = "",
    val setNumber: Int = 0,
    val setMutator: String = "",
    val champions: List<ChampDef> = emptyList(),
    val traits: List<TraitDef> = emptyList(),
    val components: List<ItemDef> = emptyList(),
    val emblems: List<ItemDef> = emptyList(),
    val items: List<ItemDef> = emptyList(),
    val augments: List<AugmentDef> = emptyList()
)

data class IconSignature(
    val id: String,
    val nameVi: String,
    val dHashHex: String,
    val histogram: IntArray
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is IconSignature) return false
        return id == other.id && nameVi == other.nameVi &&
            dHashHex == other.dHashHex && histogram.contentEquals(other.histogram)
    }

    override fun hashCode(): Int {
        var result = id.hashCode()
        result = 31 * result + dHashHex.hashCode()
        result = 31 * result + histogram.contentHashCode()
        return result
    }
}

data class IconSignatureBank(
    val patch: String = "",
    val setNumber: Int = 0,
    val cropMargin: Float = 0.12f,
    val components: List<IconSignature> = emptyList(),
    val emblems: List<IconSignature> = emptyList(),
    val champions: List<IconSignature> = emptyList()
) {
    val totalCount: Int get() = components.size + emblems.size + champions.size
}
