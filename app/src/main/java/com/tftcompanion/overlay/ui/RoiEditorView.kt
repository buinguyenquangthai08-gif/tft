package com.tftcompanion.overlay.ui

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.RectF
import android.view.MotionEvent
import android.view.View
import com.tftcompanion.overlay.core.model.NormalizedRect
import com.tftcompanion.overlay.core.model.RoiConfig
import com.tftcompanion.overlay.core.model.RoiGroup
import kotlin.math.hypot

/**
 * Canvas kéo thả & resize các vùng ROI đúng bố cục TFT Mobile (landscape).
 * Hỗ trợ ảnh chụp màn hình game TFT làm nền (RGB_565 downsampled).
 */
class RoiEditorView(
    context: Context,
    initialConfig: RoiConfig
) : View(context) {

    var roiConfig: RoiConfig = initialConfig
        set(value) {
            field = value
            invalidate()
        }

    var activeGroup: RoiGroup = RoiGroup.ITEMS
        set(value) {
            field = value
            invalidate()
        }

    var groupMode: Boolean = true
        set(value) {
            field = value
            invalidate()
        }

    private var backgroundBitmap: Bitmap? = null
    private var warningText: String? = null

    private val dstRect = RectF()
    private val rectBuf = RectF()

    private val bgPaint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val dimPaint = Paint().apply { color = Color.argb(60, 2, 6, 23) }
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val activeStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp(2.5f)
    }
    private val inactiveStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp(1.4f)
        pathEffect = DashPathEffect(floatArrayOf(dp(6f), dp(5f)), 0f)
    }
    private val handlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.WHITE
    }
    private val handleRingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp(2f)
    }
    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = dp(10.5f)
        isFakeBoldText = true
    }
    private val badgeBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.argb(195, 15, 23, 42)
    }
    private val warningPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#FDE047")
        textSize = dp(10.5f)
        isFakeBoldText = true
    }
    private val gridPaint = Paint().apply {
        color = Color.argb(32, 148, 163, 184)
        strokeWidth = dp(1f)
    }

    private enum class DragHandle { MOVE, TOP_LEFT, TOP_RIGHT, BOTTOM_LEFT, BOTTOM_RIGHT }

    private var dragHandle: DragHandle? = null
    private var dragIndex: Int = -1
    private var dragStartX = 0f
    private var dragStartY = 0f
    private var startRect: NormalizedRect? = null
    private var startGroupBox: NormalizedRect? = null

    fun setBackgroundScreenshot(bitmap: Bitmap?, aspectWarning: String? = null) {
        val old = backgroundBitmap
        backgroundBitmap = bitmap
        warningText = aspectWarning
        if (old != null && old !== bitmap && !old.isRecycled) {
            old.recycle()
        }
        invalidate()
    }

    fun releaseBackground() {
        val old = backgroundBitmap
        backgroundBitmap = null
        warningText = null
        if (old != null && !old.isRecycled) {
            old.recycle()
        }
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        val bg = backgroundBitmap
        if (bg != null && !bg.isRecycled) {
            dstRect.set(0f, 0f, w, h)
            canvas.drawBitmap(bg, null, dstRect, bgPaint)
            canvas.drawRect(dstRect, dimPaint)
        } else {
            canvas.drawColor(Color.parseColor("#020617"))
            drawReferenceGrid(canvas, w, h)
        }

        // Nhóm không chọn (nét đứt mờ)
        RoiGroup.entries.filter { it != activeGroup }.forEach { group ->
            val color = colorFor(group)
            inactiveStroke.color = Color.argb(140, Color.red(color), Color.green(color), Color.blue(color))
            fillPaint.color = Color.argb(16, Color.red(color), Color.green(color), Color.blue(color))
            roiConfig.rectsFor(group).forEachIndexed { idx, rect ->
                toScreenRect(rect, w, h, rectBuf)
                canvas.drawRoundRect(rectBuf, dp(5f), dp(5f), fillPaint)
                canvas.drawRoundRect(rectBuf, dp(5f), dp(5f), inactiveStroke)
                drawSmallLabel(canvas, rectBuf, shortLabel(group, idx))
            }
        }

        // Nhóm đang chọn
        val activeColor = colorFor(activeGroup)
        val activeRects = roiConfig.rectsFor(activeGroup)
        activeStroke.color = activeColor
        fillPaint.color = Color.argb(56, Color.red(activeColor), Color.green(activeColor), Color.blue(activeColor))

        activeRects.forEachIndexed { idx, rect ->
            toScreenRect(rect, w, h, rectBuf)
            canvas.drawRoundRect(rectBuf, dp(6f), dp(6f), fillPaint)
            canvas.drawRoundRect(rectBuf, dp(6f), dp(6f), activeStroke)
            drawSmallLabel(canvas, rectBuf, shortLabel(activeGroup, idx))
            if (!groupMode || activeRects.size == 1) {
                drawHandles(canvas, rectBuf, activeColor)
            }
        }

        if (groupMode && activeRects.size > 1) {
            val bbox = RoiConfig.boundingBoxOf(activeRects)
            toScreenRect(bbox, w, h, rectBuf)
            activeStroke.color = Color.WHITE
            canvas.drawRect(rectBuf, activeStroke)
            drawHandles(canvas, rectBuf, activeColor)
        }

        warningText?.let { msg ->
            val textW = warningPaint.measureText(msg)
            val pad = dp(8f)
            val boxTop = h - dp(34f)
            rectBuf.set(dp(10f), boxTop, dp(10f) + textW + pad * 2, boxTop + dp(22f))
            canvas.drawRoundRect(rectBuf, dp(6f), dp(6f), badgeBgPaint)
            canvas.drawText(msg, rectBuf.left + pad, rectBuf.top + dp(15f), warningPaint)
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        val w = width.toFloat().coerceAtLeast(1f)
        val h = height.toFloat().coerceAtLeast(1f)

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                val tx = event.x
                val ty = event.y
                val rects = roiConfig.rectsFor(activeGroup)
                val useGroupBox = groupMode && rects.size > 1

                if (useGroupBox) {
                    val bbox = RoiConfig.boundingBoxOf(rects)
                    val hit = hitTestRect(bbox, w, h, tx, ty)
                    if (hit != null) {
                        dragHandle = hit
                        dragIndex = -1
                        dragStartX = tx
                        dragStartY = ty
                        startGroupBox = bbox
                        parent?.requestDisallowInterceptTouchEvent(true)
                        return true
                    }
                } else {
                    for (idx in rects.indices.reversed()) {
                        val hit = hitTestRect(rects[idx], w, h, tx, ty)
                        if (hit != null) {
                            dragHandle = hit
                            dragIndex = idx
                            dragStartX = tx
                            dragStartY = ty
                            startRect = rects[idx]
                            parent?.requestDisallowInterceptTouchEvent(true)
                            return true
                        }
                    }
                }
                return false
            }

            MotionEvent.ACTION_MOVE -> {
                val handle = dragHandle ?: return false
                val dxNorm = (event.x - dragStartX) / w
                val dyNorm = (event.y - dragStartY) / h

                val box = startGroupBox
                val single = startRect
                if (box != null) {
                    val updatedBox = applyDrag(box, handle, dxNorm, dyNorm)
                    val count = roiConfig.rectsFor(activeGroup).size
                    val gapRatio = if (activeGroup == RoiGroup.AUGMENTS) 0.045f else 0.014f
                    roiConfig = roiConfig.withGroup(activeGroup, RoiConfig.splitHorizontal(updatedBox, count, gapRatio))
                    return true
                } else if (single != null && dragIndex >= 0) {
                    val updated = applyDrag(single, handle, dxNorm, dyNorm)
                    roiConfig = roiConfig.withRect(activeGroup, dragIndex, updated)
                    return true
                }
                return false
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                dragHandle = null
                dragIndex = -1
                startRect = null
                startGroupBox = null
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    private fun applyDrag(base: NormalizedRect, handle: DragHandle, dx: Float, dy: Float): NormalizedRect {
        val minSize = NormalizedRect.MIN_SIZE
        return when (handle) {
            DragHandle.MOVE -> base.movedBy(dx, dy)
            DragHandle.TOP_LEFT -> NormalizedRect(
                left = (base.left + dx).coerceIn(0f, base.right - minSize),
                top = (base.top + dy).coerceIn(0f, base.bottom - minSize),
                right = base.right,
                bottom = base.bottom
            ).normalized()

            DragHandle.TOP_RIGHT -> NormalizedRect(
                left = base.left,
                top = (base.top + dy).coerceIn(0f, base.bottom - minSize),
                right = (base.right + dx).coerceIn(base.left + minSize, 1f),
                bottom = base.bottom
            ).normalized()

            DragHandle.BOTTOM_LEFT -> NormalizedRect(
                left = (base.left + dx).coerceIn(0f, base.right - minSize),
                top = base.top,
                right = base.right,
                bottom = (base.bottom + dy).coerceIn(base.top + minSize, 1f)
            ).normalized()

            DragHandle.BOTTOM_RIGHT -> NormalizedRect(
                left = base.left,
                top = base.top,
                right = (base.right + dx).coerceIn(base.left + minSize, 1f),
                bottom = (base.bottom + dy).coerceIn(base.top + minSize, 1f)
            ).normalized()
        }
    }

    private fun hitTestRect(rect: NormalizedRect, w: Float, h: Float, tx: Float, ty: Float): DragHandle? {
        val l = rect.left * w
        val t = rect.top * h
        val r = rect.right * w
        val b = rect.bottom * h
        val radius = dp(HANDLE_HIT_DP)

        return when {
            hypot(tx - l, ty - t) <= radius -> DragHandle.TOP_LEFT
            hypot(tx - r, ty - t) <= radius -> DragHandle.TOP_RIGHT
            hypot(tx - l, ty - b) <= radius -> DragHandle.BOTTOM_LEFT
            hypot(tx - r, ty - b) <= radius -> DragHandle.BOTTOM_RIGHT
            tx in l..r && ty in t..b -> DragHandle.MOVE
            else -> null
        }
    }

    private fun drawHandles(canvas: Canvas, r: RectF, color: Int) {
        val radius = dp(7f)
        handleRingPaint.color = color
        val points = arrayOf(r.left to r.top, r.right to r.top, r.left to r.bottom, r.right to r.bottom)
        for ((x, y) in points) {
            canvas.drawCircle(x, y, radius, handlePaint)
            canvas.drawCircle(x, y, radius, handleRingPaint)
        }
    }

    private fun drawSmallLabel(canvas: Canvas, r: RectF, label: String) {
        val padX = dp(5f)
        val tw = labelPaint.measureText(label)
        val bh = dp(17f)
        val bx = r.left + dp(3f)
        val by = (r.top + dp(3f)).coerceAtMost((r.bottom - bh).coerceAtLeast(r.top))
        val bgRect = RectF(bx, by, bx + tw + padX * 2, by + bh)
        canvas.drawRoundRect(bgRect, dp(4f), dp(4f), badgeBgPaint)
        canvas.drawText(label, bx + padX, by + dp(12.5f), labelPaint)
    }

    private fun drawReferenceGrid(canvas: Canvas, w: Float, h: Float) {
        for (i in 1 until 10) {
            val x = w * i / 10f
            val y = h * i / 10f
            canvas.drawLine(x, 0f, x, h, gridPaint)
            canvas.drawLine(0f, y, w, y, gridPaint)
        }
    }

    private fun toScreenRect(norm: NormalizedRect, w: Float, h: Float, out: RectF) {
        out.set(norm.left * w, norm.top * h, norm.right * w, norm.bottom * h)
    }

    private fun shortLabel(group: RoiGroup, idx: Int): String = when (group) {
        RoiGroup.ROUND_STAGE -> "Vòng"
        RoiGroup.GOLD -> "Vàng"
        RoiGroup.LEVEL_XP -> "Cấp/XP"
        RoiGroup.ITEMS -> "Kho đồ"
        RoiGroup.TRAITS -> "Tộc/Hệ"
        RoiGroup.BOARD_DAMAGE -> "Bảng ST"
        RoiGroup.SHOP -> "Shop ${idx + 1}"
        RoiGroup.AUGMENTS -> "Lõi ${idx + 1}"
    }

    private fun colorFor(group: RoiGroup): Int = when (group) {
        RoiGroup.ROUND_STAGE -> Color.parseColor("#FB923C")
        RoiGroup.GOLD -> Color.parseColor("#FDE047")
        RoiGroup.LEVEL_XP -> Color.parseColor("#C084FC")
        RoiGroup.ITEMS -> Color.parseColor("#4ADE80")
        RoiGroup.TRAITS -> Color.parseColor("#2DD4BF")
        RoiGroup.BOARD_DAMAGE -> Color.parseColor("#F87171")
        RoiGroup.SHOP -> Color.parseColor("#FACC15")
        RoiGroup.AUGMENTS -> Color.parseColor("#38BDF8")
    }

    private fun dp(value: Float): Float = value * resources.displayMetrics.density

    companion object {
        private const val HANDLE_HIT_DP = 28f
    }
}
