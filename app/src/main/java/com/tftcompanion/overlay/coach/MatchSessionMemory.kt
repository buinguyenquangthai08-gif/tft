package com.tftcompanion.overlay.coach

/**
 * Bộ nhớ ngữ cảnh siêu nhẹ cho 1 ván đấu (chỉ lưu tối đa 6 lượt TEXT gần nhất).
 * TUYỆT ĐỐI không lưu ảnh JPEG cũ trong RAM để giữ PSS < 60 MB.
 */
class MatchSessionMemory(
    private val maxTurns: Int = DEFAULT_MAX_TURNS
) {
    private val turns = ArrayList<ChatTurn>(maxTurns)

    fun snapshot(): List<ChatTurn> = turns.toList()

    fun appendPair(userSummary: String, modelResponse: String) {
        val cleanUser = userSummary.trim().take(MAX_TURN_CHARS)
        val cleanModel = modelResponse.trim().take(MAX_MODEL_CHARS)
        if (cleanUser.isNotEmpty()) turns.add(ChatTurn("user", cleanUser))
        if (cleanModel.isNotEmpty()) turns.add(ChatTurn("model", cleanModel))
        while (turns.size > maxTurns) {
            turns.removeAt(0)
        }
    }

    fun clear() {
        turns.clear()
    }

    companion object {
        const val DEFAULT_MAX_TURNS = 6
        private const val MAX_TURN_CHARS = 1200
        private const val MAX_MODEL_CHARS = 4500

        /**
         * Đóng gói văn bản có cấu trúc gửi Gemini từ các Ấn, Tướng mở khóa, Chip bối cảnh và câu hỏi.
         */
        fun buildUserPrompt(
            setName: String,
            patch: String,
            selectedEmblems: List<SelectedEmblem>,
            unlockedChampions: List<String>,
            contextChips: Set<String>,
            note: String,
            followUp: String = "",
            hasScreenshot: Boolean = false
        ): String = buildString {
            appendLine("=== BỐI CẢNH TRẬN ĐẤU ($setName • $patch) ===")
            appendLine("Nguồn dữ liệu: " + if (hasScreenshot) "Ảnh chụp màn hình TFT Mobile + Dữ liệu tick tay" else "Dữ liệu tick tay (không có ảnh)")

            if (selectedEmblems.isEmpty()) {
                appendLine("Ấn đang có: Không tick Ấn nào" + if (hasScreenshot) " (hãy tự đọc thêm nếu thấy trong ảnh)." else ".")
            } else {
                appendLine("Ấn đang có (ưu tiên cao nhất):")
                selectedEmblems.forEach { e ->
                    appendLine("- ${e.nameVi} / ${e.traitNameEn} x${e.count} [${e.source.promptLabel}]")
                }
            }

            if (unlockedChampions.isEmpty()) {
                appendLine("Tướng khóa đã tick mở: KHÔNG CÓ (áp dụng Strict Unlock Whitelist — cấm tự nhét tướng khóa tích từ đầu trận trừ khi thấy rõ đã mở trong ảnh).")
            } else {
                appendLine("Tướng khóa ĐÃ MỞ KHÓA (được phép dùng): ${unlockedChampions.joinToString(", ")}")
            }

            if (contextChips.isNotEmpty()) {
                appendLine("Trạng thái nhanh: ${contextChips.joinToString(" | ")}")
            }

            val cleanNote = note.trim()
            if (cleanNote.isNotEmpty()) {
                appendLine("Ghi chú thêm: $cleanNote")
            }

            val cleanFollow = followUp.trim()
            if (cleanFollow.isNotEmpty()) {
                appendLine("Yêu cầu / câu hỏi mới nhất: $cleanFollow")
            } else if (hasScreenshot) {
                appendLine("Hãy phân tích ảnh chụp màn hình kết hợp dữ liệu trên để chốt đường Top 1 (hoặc xếp hạng 3 Lõi/Tạo Tác nếu đang ở màn chọn).")
            } else {
                appendLine("Từ các Ấn và bối cảnh trên, hãy chốt đường chạm Top 1 dễ và cao nhất (tuân thủ đủ 6 cổng kiểm toán).")
            }
        }.trim()
    }
}
