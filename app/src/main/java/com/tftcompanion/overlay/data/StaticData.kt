package com.tftcompanion.overlay.data

data class EmblemDef(
    val apiName: String,
    val nameVi: String,
    val nameEn: String,
    val traitNameVi: String,
    val traitNameEn: String
)

data class UnlockableChampion(
    val apiName: String,
    val nameVi: String,
    val nameEn: String,
    val cost: Int,
    val traitsVi: List<String> = emptyList()
)

data class StaticGameData(
    val patch: String = "",
    val setNumber: Int = 0,
    val setName: String = "",
    val emblems: List<EmblemDef> = emptyList(),
    val unlockableChampions: List<UnlockableChampion> = emptyList(),
    val updatedAt: String = ""
)
