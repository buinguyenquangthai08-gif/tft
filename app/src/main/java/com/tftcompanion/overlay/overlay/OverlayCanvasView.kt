package com.tftcompanion.overlay.overlay

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.RectF
import android.view.View
import com.tftcompanion.overlay.capture.RoiCropper
import com.tftcompanion.overlay.core.model.RoiConfig

/**
 * Lớp vẽ trong suốt xuyên chạm (bắt buộc gắn FLAG_NOT_TOUCHABLE | FLAG_NOT_FOCUSABLE khi addView).
 * GĐ 1: vẽ khung xem trước ROI để đối chiếu trực tiếp trên TFT Mobile.
 * GĐ 4: vẽ badge điểm Lõi/Tạo Tác và khung đánh dấu tướng cần mua trong Shop.
 */
class OverlayCanvasView(context: Context) : View(context) {
    private var roiConfig: RoiConfig? = null
    private var showGuides: Boolean = false

    private val rectBuffer = RectF()
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp(2f)
        pathEffect = DashPathEffect(floatArrayOf(dp(8f), dp(5f)), 0f)
    }
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = dp(11f)
        isFakeBoldText = true
    }

    fun updateRoiGuides(config: RoiConfig, visible: Boolean) {
        roiConfig = config
        showGuides = visible
        visibility = if (visible) VISIBLE else GONE
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (!showGuides) return
        val cfg = roiConfig ?: return
        val w = width
        val h = height
        if (w <= 0 || h <= 0) return

        drawGroup(canvas, cfg.augments, w, h, COLOR_AUGMENT, "Lõi")
        drawGroup(canvas, cfg.shop, w, h, COLOR_SHOP, "Shop")
        drawGroup(canvas, listOf(cfg.items), w, h, COLOR_ITEMS, "Kho đồ")
        drawGroup(canvas, listOf(cfg.roundGold), w, h, COLOR_ROUND_GOLD, "Vòng/Vàng")
    }

    private fun drawGroup(
        canvas: Canvas,
        rects: List<com.tftcompanion.overlay.core.model.NormalizedRect>,
        frameW: Int,
        frameH: Int,
        color: Int,
        prefix: String
    ) {
        strokePaint.color = color
        fillPaint.color = Color.argb(26, Color.red(color), Color.green(color), Color.blue(color))
        rects.forEachIndexed { idx, norm ->
            val px = RoiCropper.toPixelRect(norm, frameW, frameH)
            rectBuffer.set(px.left.toFloat(), px.top.toFloat(), (px.left + px.width).toFloat(), (px.top + px.height).toFloat())
            canvas.drawRoundRect(rectBuffer, dp(6f), dp(6f), fillPaint)
            canvas.drawRoundRect(rectBuffer, dp(6f), dp(6f), strokePaint)
            val label = if (rects.size > 1) "$prefix ${idx + 1}" else prefix
            canvas.drawText(label, rectBuffer.left + dp(6f), rectBuffer.top + dp(14f), textPaint)
        }
    }

    private fun dp(value: Float): Float = value * resources.displayMetrics.density

    companion object {
        private val COLOR_AUGMENT = Color.parseColor("#38BDF8")
        private val COLOR_SHOP = Color.parseColor("#FACC15")
        private val COLOR_ITEMS = Color.parseColor("#4ADE80")
        private val COLOR_ROUND_GOLD = Color.parseColor("#FB923C")
    }
}
