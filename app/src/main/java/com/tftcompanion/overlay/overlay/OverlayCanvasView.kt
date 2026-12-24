package com.tftcompanion.overlay.overlay

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.RectF
import android.view.View
import com.tftcompanion.overlay.capture.RoiCropper
import com.tftcompanion.overlay.core.model.NormalizedRect
import com.tftcompanion.overlay.core.model.RoiConfig
import java.util.Locale

/**
 * Lớp phủ xuyên chạm (BẮT BUỘC gắn FLAG_NOT_TOUCHABLE | FLAG_NOT_FOCUSABLE khi addView).
 * - Mặc định ẨN 100% khung nét đứt ROI (chỉ vẽ nếu showDebugGuides == true từ Cài đặt debug).
 * - Chỉ vẽ thẻ Gợi Ý Tier Lõi và viền sáng "MUA" trên Shop khi thực sự phát hiện đúng màn hình đó.
 */
class OverlayCanvasView(context: Context) : View(context) {
    private var roiConfig: RoiConfig? = null
    private var renderState: OverlayRenderState = OverlayRenderState.EMPTY

    private val rectBuf = RectF()
    private val cardBuf = RectF()
    private val pillBuf = RectF()

    // Paints for debug guides (hidden by default)
    private val debugStrokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp(1.8f)
        pathEffect = DashPathEffect(floatArrayOf(dp(7f), dp(5f)), 0f)
    }
    private val debugFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val debugTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = dp(10.5f)
        isFakeBoldText = true
    }

    // Paints for VIP Augment Tier cards & Shop highlights
    private val cardBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#EC0F172A")
        style = Paint.Style.FILL
    }
    private val cardBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp(2f)
    }
    private val tierPillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val tierTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = dp(12.5f)
        textAlign = Paint.Align.CENTER
        isFakeBoldText = true
    }
    private val statsTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#F8FAFC")
        textSize = dp(10.5f)
        isFakeBoldText = true
    }
    private val hintTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#CBD5E1")
        textSize = dp(10f)
    }
    private val shopGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp(3f)
    }
    private val shopFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    fun update(config: RoiConfig, state: OverlayRenderState) {
        roiConfig = config
        renderState = state
        visibility = if (state.hasAnythingToDraw) VISIBLE else GONE
        invalidate()
    }

    fun clearVipOverlays() {
        val next = renderState.copy(
            augmentBadges = emptyList(),
            shopHighlights = emptyList()
        )
        renderState = next
        visibility = if (next.hasAnythingToDraw) VISIBLE else GONE
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width
        val h = height
        if (w <= 0 || h <= 0) return

        // 1. Khung debug ROI chỉ vẽ khi người dùng bật thủ công trong Cài đặt
        if (renderState.showDebugGuides) {
            roiConfig?.let { drawDebugGuides(canvas, it, w, h) }
        }

        // 2. Thẻ Gợi Ý Tier Lõi đè phía trên boundingBox OCR
        for (badge in renderState.augmentBadges) {
            drawAugmentBadge(canvas, badge, w, h)
        }

        // 3. Viền sáng + badge "MUA" đè lên đúng ô tướng trong Shop
        for (hl in renderState.shopHighlights) {
            drawShopHighlight(canvas, hl, w, h)
        }
    }

    private fun drawAugmentBadge(canvas: Canvas, badge: AugmentBadge, frameW: Int, frameH: Int) {
        val px = RoiCropper.toPixelRect(badge.bounds, frameW, frameH)
        val accent = tierColor(badge.tier)

        val cardW = maxOf(px.width.toFloat(), dp(148f)).coerceAtMost(frameW - dp(12f))
        val cardH = dp(44f)
        val left = (px.left + px.width * 0.5f - cardW * 0.5f)
            .coerceIn(dp(6f), (frameW - cardW - dp(6f)).coerceAtLeast(dp(6f)))
        val preferredTop = px.top - cardH - dp(8f)
        val top = if (preferredTop >= dp(8f)) preferredTop else (px.top + dp(6f)).coerceAtMost(frameH - cardH - dp(8f))

        cardBuf.set(left, top, left + cardW, top + cardH)
        cardBorderPaint.color = accent
        canvas.drawRoundRect(cardBuf, dp(10f), dp(10f), cardBgPaint)
        canvas.drawRoundRect(cardBuf, dp(10f), dp(10f), cardBorderPaint)

        // Tier pill bên trái
        val pillW = dp(34f)
        pillBuf.set(cardBuf.left + dp(6f), cardBuf.top + dp(8f), cardBuf.left + dp(6f) + pillW, cardBuf.bottom - dp(8f))
        tierPillPaint.color = accent
        canvas.drawRoundRect(pillBuf, dp(7f), dp(7f), tierPillPaint)
        val tierBaseline = pillBuf.centerY() - (tierTextPaint.descent() + tierTextPaint.ascent()) * 0.5f
        canvas.drawText(badge.tier.label, pillBuf.centerX(), tierBaseline, tierTextPaint)

        // Dòng 1: AVP & Top 4%
        val textX = pillBuf.right + dp(8f)
        val statsLine = String.format(Locale.US, "AVP %.2f • T4 %.0f%%", badge.avp, badge.top4Percent)
        canvas.drawText(statsLine, textX, cardBuf.top + dp(18f), statsTextPaint)

        // Dòng 2: Gợi ý ngắn gọn
        val maxHintWidth = (cardBuf.right - textX - dp(6f)).coerceAtLeast(dp(40f))
        val hint = ellipsize(badge.hint.ifBlank { badge.name }, hintTextPaint, maxHintWidth)
        canvas.drawText(hint, textX, cardBuf.top + dp(34f), hintTextPaint)
    }

    private fun drawShopHighlight(canvas: Canvas, hl: ShopHighlight, frameW: Int, frameH: Int) {
        val px = RoiCropper.toPixelRect(hl.bounds, frameW, frameH)
        val accent = try {
            Color.parseColor(hl.accentHex)
        } catch (_: IllegalArgumentException) {
            Color.parseColor("#FACC15")
        }

        rectBuf.set(px.left.toFloat(), px.top.toFloat(), (px.left + px.width).toFloat(), (px.top + px.height).toFloat())
        shopFillPaint.color = Color.argb(38, Color.red(accent), Color.green(accent), Color.blue(accent))
        shopGlowPaint.color = accent
        canvas.drawRoundRect(rectBuf, dp(8f), dp(8f), shopFillPaint)
        canvas.drawRoundRect(rectBuf, dp(8f), dp(8f), shopGlowPaint)

        // Pill "MUA" góc trên
        val label = hl.badgeLabel
        val pillW = maxOf(dp(42f), tierTextPaint.measureText(label) + dp(14f))
        val pillH = dp(20f)
        val pLeft = rectBuf.centerX() - pillW * 0.5f
        val pTop = (rectBuf.top - pillH * 0.6f).coerceAtLeast(dp(4f))
        pillBuf.set(pLeft, pTop, pLeft + pillW, pTop + pillH)
        tierPillPaint.color = accent
        canvas.drawRoundRect(pillBuf, dp(6f), dp(6f), tierPillPaint)

        val oldColor = tierTextPaint.color
        val oldSize = tierTextPaint.textSize
        tierTextPaint.color = Color.parseColor("#0F172A")
        tierTextPaint.textSize = dp(10.5f)
        val baseline = pillBuf.centerY() - (tierTextPaint.descent() + tierTextPaint.ascent()) * 0.5f
        canvas.drawText(label, pillBuf.centerX(), baseline, tierTextPaint)
        tierTextPaint.color = oldColor
        tierTextPaint.textSize = oldSize
    }

    private fun drawDebugGuides(canvas: Canvas, cfg: RoiConfig, w: Int, h: Int) {
        drawDebugGroup(canvas, listOf(cfg.roundStage), w, h, "#FB923C", "Vòng")
        drawDebugGroup(canvas, listOf(cfg.gold), w, h, "#FDE047", "Vàng")
        drawDebugGroup(canvas, listOf(cfg.levelXp), w, h, "#C084FC", "Cấp/XP")
        drawDebugGroup(canvas, listOf(cfg.items), w, h, "#4ADE80", "Kho đồ")
        drawDebugGroup(canvas, listOf(cfg.traits), w, h, "#2DD4BF", "Tộc/Hệ")
        drawDebugGroup(canvas, listOf(cfg.boardDamage), w, h, "#F87171", "Bảng ST")
        drawDebugGroup(canvas, cfg.shop, w, h, "#FACC15", "Shop")
        drawDebugGroup(canvas, cfg.augments, w, h, "#38BDF8", "Lõi*")
    }

    private fun drawDebugGroup(
        canvas: Canvas,
        rects: List<NormalizedRect>,
        frameW: Int,
        frameH: Int,
        hexColor: String,
        prefix: String
    ) {
        val color = Color.parseColor(hexColor)
        debugStrokePaint.color = color
        debugFillPaint.color = Color.argb(20, Color.red(color), Color.green(color), Color.blue(color))
        rects.forEachIndexed { idx, norm ->
            val px = RoiCropper.toPixelRect(norm, frameW, frameH)
            rectBuf.set(px.left.toFloat(), px.top.toFloat(), (px.left + px.width).toFloat(), (px.top + px.height).toFloat())
            canvas.drawRoundRect(rectBuf, dp(5f), dp(5f), debugFillPaint)
            canvas.drawRoundRect(rectBuf, dp(5f), dp(5f), debugStrokePaint)
            val label = if (rects.size > 1) "$prefix ${idx + 1}" else prefix
            canvas.drawText(label, rectBuf.left + dp(5f), rectBuf.top + dp(13f), debugTextPaint)
        }
    }

    private fun tierColor(tier: TierRank): Int = when (tier) {
        TierRank.S_PLUS -> Color.parseColor("#EF4444")
        TierRank.S -> Color.parseColor("#22C55E")
        TierRank.A -> Color.parseColor("#38BDF8")
        TierRank.B -> Color.parseColor("#F59E0B")
        TierRank.C -> Color.parseColor("#64748B")
    }

    private fun ellipsize(text: String, paint: Paint, maxWidth: Float): String {
        if (paint.measureText(text) <= maxWidth) return text
        var end = text.length
        while (end > 1 && paint.measureText(text.substring(0, end) + "…") > maxWidth) {
            end--
        }
        return text.substring(0, end) + "…"
    }

    private fun dp(value: Float): Float = value * resources.displayMetrics.density
}
