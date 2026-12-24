package com.tftcompanion.overlay.overlay

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import kotlin.math.abs

/**
 * Bong bóng nổi ~46dp, kéo thả mượt & tự hít mép trái/phải.
 * CHỈ chạm 1 lần để mở/thu gọn bảng chiến thuật (KHÔNG có nhấn giữ chụp màn hình).
 */
@SuppressLint("ViewConstructor")
class BubbleView(
    context: Context,
    private val onTap: () -> Unit,
    private val onDrag: (dx: Int, dy: Int) -> Unit,
    private val onDragEnd: () -> Unit
) : View(context) {

    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
    private var downRawX = 0f
    private var downRawY = 0f
    private var lastRawX = 0f
    private var lastRawY = 0f
    private var dragging = false

    private var badgeCount = 0
    private var panelOpen = false

    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#E60F172A")
        style = Paint.Style.FILL
    }
    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#FFFBBF24")
        style = Paint.Style.STROKE
        strokeWidth = UiStyle.dp(context, 2.2f).toFloat()
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#FFFBBF24")
        textAlign = Paint.Align.CENTER
        isFakeBoldText = true
        textSize = UiStyle.dp(context, 12.5f).toFloat()
    }
    private val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#FF22C55E")
        style = Paint.Style.FILL
    }
    private val badgeTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textAlign = Paint.Align.CENTER
        isFakeBoldText = true
        textSize = UiStyle.dp(context, 9.5f).toFloat()
    }

    fun updateState(emblemCount: Int, isOpen: Boolean) {
        badgeCount = emblemCount
        panelOpen = isOpen
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = width / 2f
        val cy = height / 2f
        val r = (minOf(width, height) / 2f) - UiStyle.dp(context, 3f)

        bgPaint.color = if (panelOpen) Color.parseColor("#F01E293B") else Color.parseColor("#E60D1526")
        canvas.drawCircle(cx, cy, r, bgPaint)
        ringPaint.color = if (panelOpen) Color.parseColor("#FF38BDF8") else Color.parseColor("#FFFBBF24")
        canvas.drawCircle(cx, cy, r, ringPaint)

        val label = if (panelOpen) "✕" else "TFT"
        val baseline = cy - (textPaint.descent() + textPaint.ascent()) / 2f
        canvas.drawText(label, cx, baseline, textPaint)

        if (!panelOpen && badgeCount > 0) {
            val bx = width - UiStyle.dp(context, 9f).toFloat()
            val by = UiStyle.dp(context, 9f).toFloat()
            val br = UiStyle.dp(context, 8f).toFloat()
            canvas.drawCircle(bx, by, br, badgePaint)
            val bBase = by - (badgeTextPaint.descent() + badgeTextPaint.ascent()) / 2f
            canvas.drawText(badgeCount.toString(), bx, bBase, badgeTextPaint)
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downRawX = event.rawX
                downRawY = event.rawY
                lastRawX = event.rawX
                lastRawY = event.rawY
                dragging = false
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                val totalDx = abs(event.rawX - downRawX)
                val totalDy = abs(event.rawY - downRawY)
                if (!dragging && (totalDx > touchSlop || totalDy > touchSlop)) {
                    dragging = true
                }
                if (dragging) {
                    val dx = (event.rawX - lastRawX).toInt()
                    val dy = (event.rawY - lastRawY).toInt()
                    lastRawX = event.rawX
                    lastRawY = event.rawY
                    onDrag(dx, dy)
                }
                return true
            }
            MotionEvent.ACTION_UP -> {
                if (dragging) {
                    onDragEnd()
                } else {
                    onTap()
                }
                dragging = false
                return true
            }
            MotionEvent.ACTION_CANCEL -> {
                dragging = false
                return true
            }
        }
        return super.onTouchEvent(event)
    }
}
