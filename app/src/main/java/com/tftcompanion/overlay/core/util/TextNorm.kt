package com.tftcompanion.overlay.core.util

import java.text.Normalizer
import java.util.Locale

/**
 * Chuẩn hóa chuỗi tiếng Việt (bỏ dấu NFD + đ/Đ -> d) phục vụ Fuzzy Matching ở GĐ 3.
 */
object TextNorm {
    private val DIACRITICS_REGEX = Regex("\\p{InCombiningDiacriticalMarks}+")
    private val MULTI_SPACE_REGEX = Regex("\\s+")
    private val NON_ALNUM_REGEX = Regex("[^a-z0-9\\s]")

    fun normalizeVi(input: String): String {
        if (input.isBlank()) return ""
        val lowered = input.lowercase(Locale.ROOT)
            .replace('đ', 'd')
        val decomposed = Normalizer.normalize(lowered, Normalizer.Form.NFD)
        return decomposed
            .replace(DIACRITICS_REGEX, "")
            .replace(NON_ALNUM_REGEX, " ")
            .replace(MULTI_SPACE_REGEX, " ")
            .trim()
    }
}
