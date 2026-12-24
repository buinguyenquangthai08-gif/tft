package com.tftcompanion.overlay.coach

import android.graphics.Color
import android.graphics.Typeface
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.style.BackgroundColorSpan
import android.text.style.ForegroundColorSpan
import android.text.style.RelativeSizeSpan
import android.text.style.StyleSpan

/**
 * Parser Markdown siêu nhẹ thuần `SpannableStringBuilder` (0 thư viện ngoài).
 * Hỗ trợ: tiêu đề vàng kim, **đậm**, *nghiêng*, danh sách 1..N, gạch đầu dòng và badge màu cho Tier/từ khóa.
 */
object SimpleMarkdownFormatter {
    private val COLOR_GOLD = Color.parseColor("#FACC15")
    private val COLOR_CYAN = Color.parseColor("#38BDF8")
    private val COLOR_TEXT = Color.parseColor("#F1F5F9")
    private val COLOR_BULLET = Color.parseColor("#94A3B8")

    private val BADGE_RULES = listOf(
        Regex("\\[(?:Tier\\s*)?S\\+\\]|\\bS\\+") to (Color.parseColor("#DC2626") to Color.WHITE),
        Regex("\\[(?:Tier\\s*)?S\\]") to (Color.parseColor("#16A34A") to Color.WHITE),
        Regex("\\[(?:Tier\\s*)?A\\]") to (Color.parseColor("#0284C7") to Color.WHITE),
        Regex("\\[(?:Tier\\s*)?B\\]") to (Color.parseColor("#D97706") to Color.WHITE),
        Regex("\\[(?:Tier\\s*)?C\\]") to (Color.parseColor("#475569") to Color.WHITE),
        Regex("\\b(CẤM|NÉ)\\b") to (Color.parseColor("#7F1D1D") to Color.parseColor("#FECACA")),
        Regex("\\b(Top 1|CHỐT CHỌN NGAY)\\b") to (Color.parseColor("#854D0E") to Color.parseColor("#FEF08A")),
        Regex("\\b(Cấp\\s*(?:8|9|10))\\b") to (Color.parseColor("#1E3A8A") to Color.parseColor("#BFDBFE"))
    )

    fun format(rawMarkdown: String): SpannableStringBuilder {
        val out = SpannableStringBuilder()
        val lines = rawMarkdown.replace("\r\n", "\n").split("\n")

        lines.forEachIndexed { idx, rawLine ->
            val trimmed = rawLine.trimEnd()
            val start = out.length

            when {
                trimmed.startsWith("#") -> {
                    val heading = trimmed.trimStart('#').trim()
                    appendInline(out, heading)
                    out.setSpan(StyleSpan(Typeface.BOLD), start, out.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                    out.setSpan(ForegroundColorSpan(COLOR_GOLD), start, out.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                    out.setSpan(RelativeSizeSpan(1.08f), start, out.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                }

                isSectionLine(trimmed) -> {
                    appendInline(out, trimmed.trimStart('-', '•', ' '))
                    out.setSpan(StyleSpan(Typeface.BOLD), start, out.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                    out.setSpan(ForegroundColorSpan(COLOR_GOLD), start, out.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                }

                trimmed.trimStart().startsWith("- ") || trimmed.trimStart().startsWith("* ") -> {
                    val indent = if (trimmed.startsWith("  ")) "  • " else "• "
                    val content = trimmed.trimStart().substring(2)
                    out.append(indent)
                    out.setSpan(ForegroundColorSpan(COLOR_BULLET), start, out.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                    appendInline(out, content)
                }

                else -> {
                    appendInline(out, trimmed)
                }
            }

            if (idx < lines.lastIndex) out.append("\n")
        }

        // Tô màu badge nổi bật cho các từ khóa chiến thuật
        val fullText = out.toString()
        for ((regex, colors) in BADGE_RULES) {
            val (bg, fg) = colors
            for (match in regex.findAll(fullText)) {
                out.setSpan(BackgroundColorSpan(bg), match.range.first, match.range.last + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                out.setSpan(ForegroundColorSpan(fg), match.range.first, match.range.last + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                out.setSpan(StyleSpan(Typeface.BOLD), match.range.first, match.range.last + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
        }
        return out
    }

    private fun isSectionLine(line: String): Boolean {
        val t = line.trimStart('-', '•', ' ')
        return t.startsWith("🎯") || t.startsWith("📋") || t.startsWith("✅") ||
            t.startsWith("⏱") || t.startsWith("⚔") || t.startsWith("📍") ||
            t.startsWith("**CHỐT") || t.startsWith("**🎯") || t.startsWith("**📋") ||
            t.startsWith("**✅") || t.startsWith("**⏱") || t.startsWith("**⚔") || t.startsWith("**📍")
    }

    private fun appendInline(out: SpannableStringBuilder, text: String) {
        var i = 0
        val n = text.length
        while (i < n) {
            // **bold**
            if (i + 1 < n && text[i] == '*' && text[i + 1] == '*') {
                val end = text.indexOf("**", i + 2)
                if (end > i + 2) {
                    val s = out.length
                    out.append(text.substring(i + 2, end))
                    out.setSpan(StyleSpan(Typeface.BOLD), s, out.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                    out.setSpan(ForegroundColorSpan(COLOR_TEXT), s, out.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                    i = end + 2
                    continue
                }
            }
            // `code`
            if (text[i] == '`') {
                val end = text.indexOf('`', i + 1)
                if (end > i + 1) {
                    val s = out.length
                    out.append(text.substring(i + 1, end))
                    out.setSpan(ForegroundColorSpan(COLOR_CYAN), s, out.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                    i = end + 1
                    continue
                }
            }
            // *italic*
            if (text[i] == '*') {
                val end = text.indexOf('*', i + 1)
                if (end > i + 1) {
                    val s = out.length
                    out.append(text.substring(i + 1, end))
                    out.setSpan(StyleSpan(Typeface.ITALIC), s, out.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                    out.setSpan(ForegroundColorSpan(Color.parseColor("#CBD5E1")), s, out.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                    i = end + 1
                    continue
                }
            }
            out.append(text[i])
            i++
        }
    }
}
