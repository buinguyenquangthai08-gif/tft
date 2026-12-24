package com.tftcompanion.overlay.coach

enum class ThinkingLevel(
    val apiLevel: String,
    val legacyBudget: Int,
    val labelVi: String
) {
    LOW("LOW", 512, "Nhanh (Low)"),
    MEDIUM("MEDIUM", 1536, "Cân bằng (Medium)"),
    HIGH("HIGH", 3072, "Sâu (High)");

    companion object {
        fun fromStored(raw: String?): ThinkingLevel = when (raw?.trim()?.uppercase()) {
            "LOW" -> LOW
            "HIGH" -> HIGH
            else -> MEDIUM
        }
    }
}

enum class EmblemSource(val shortVi: String, val promptLabel: String) {
    GOLEM("Đá", "Ấn trên Người Đá / Hình Nhân — KHÔNG tháo lắp lên tướng được"),
    LOOSE("Rời", "Ấn Rời — BẮT BUỘC chỉ rõ tướng cầm Ấn tối ưu")
}

data class SelectedEmblem(
    val apiName: String,
    val nameVi: String,
    val traitNameVi: String,
    val traitNameEn: String,
    val source: EmblemSource,
    val count: Int = 1
) {
    fun tagLabel(): String {
        val qty = if (count > 1) " x$count" else ""
        return "$traitNameVi (${source.shortVi})$qty"
    }
}

data class ChatTurn(
    val role: String, // "user" hoặc "model"
    val text: String
)

data class ModelListResult(
    val success: Boolean,
    val models: List<String>,
    val messageVi: String
)

sealed interface CoachResult {
    data class Success(
        val text: String,
        val model: String,
        val usedGrounding: Boolean,
        val thinkingLevel: ThinkingLevel = ThinkingLevel.MEDIUM,
        val fallbackNoThinking: Boolean = false
    ) : CoachResult

    data class Error(val messageVi: String, val httpCode: Int = 0) : CoachResult
}

object QuickContextChips {
    val STAGES = listOf("2-1", "3-2", "4-2", "Cấp 8", "Cấp 9")
    val SITUATIONS = listOf(
        "Máu thấp - Cứu Top 4",
        "Dư đồ Tank",
        "Dư đồ AD",
        "Dư đồ AP",
        "Lõi Kinh Tế"
    )
}
