package com.tftcompanion.overlay.overlay

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import com.tftcompanion.overlay.capture.CaptureStatus
import kotlin.math.abs

/**
 * Bong bóng nổi siêu nhẹ vẽ thuần bằng Canvas (không inflate XML / ảnh nặng).
 * - Chạm nhanh: đóng/mở MiniPanelView.
 * - Nhấn giữ: quét 1 chạm ngay.
 * - Kéo thả: di chuyển vị trí, thả tay sẽ dính gọn về mép trái/phải.
 */
@SuppressLint("ViewConstructor")
class BubbleView(
    context: Context,
    private val onTap: () -> Unit,
    private val onLongPress: () -> Unit,
    private val onDragBy: (dx: Int, dy: Int) -> Unit,
    private val onDragEnd: () -> Unit
) : View(context) {

    private var statusColor: Int = Color.parseColor("#94A3B8")
    private var badgeText: String = "TFT"

    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#E60F172A")
        style = Paint.Style.FILL
    }
    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = statusColor
        style = Paint.Style.STROKE
        strokeWidth = dp(3f)
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = dp(12f)
        textAlign = Paint.Align.CENTER
        isFakeBoldText = true
    }

    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
    private val longPressTimeout = ViewConfiguration.getLongPressTimeout().toLong()
    private var downRawX = 0f
    private var downRawY = 0f
    private var lastRawX = 0f
    private var lastRawY = 0f
    private var isDragging = false
    private var longPressTriggered = false

    private val longPressRunnable = Runnable {
        if (!isDragging) {
            longPressTriggered = true
            onLongPress()
        }
    }

    fun setStatus(status: CaptureStatus, autoMode: Boolean) {
        statusColor = when (status) {
            CaptureStatus.AUTO_RUNNING -> Color.parseColor("#22C55E")
            CaptureStatus.SCANNING -> Color.parseColor("#38BDF8")
            CaptureStatus.SKIPPED_DUP -> Color.parseColor("#EAB308")
            CaptureStatus.ERROR -> Color.parseColor("#EF4444")
            CaptureStatus.READY -> if (autoMode) Color.parseColor("#22C55E") else Color.parseColor("#60A5FA")
            CaptureStatus.STOPPED -> Color.parseColor("#94A3B8")
        }
        badgeText = if (autoMode) "ON" else "TFT"
        ringPaint.color = statusColor
        invalidate()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val size = dp(BUBBLE_SIZE_DP).toInt()
        setMeasuredDimension(size, size)
    }

    override fun onDraw(canvas: Canvas) {
        val cx = width * 0.5f
        val cy = height * 0.5f
        val radius = (minOf(width, height) * 0.5f) - dp(3f)
        canvas.drawCircle(cx, cy, radius, bgPaint)
        canvas.drawCircle(cx, cy, radius, ringPaint)
        val textY = cy - (textPaint.descent() + textPaint.ascent()) * 0.5f
        canvas.drawText(badgeText, cx, textY, textPaint)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downRawX = event.rawX
                downRawY = event.rawY
                lastRawX = event.rawX
                lastRawY = event.rawY
                isDragging = false
                longPressTriggered = false
                postDelayed(longPressRunnable, longPressTimeout)
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                val dxTotal = event.rawX - downRawX
                val dyTotal = event.rawY - downRawY
                if (!isDragging && (abs(dxTotal) > touchSlop || abs(dyTotal) > touchSlop)) {
                    isDragging = true
                    removeCallbacks(longPressRunnable)
                }
                if (isDragging) {
                    val dx = (event.rawX - lastRawX).toInt()
                    val dy = (event.rawY - lastRawY).toInt()
                    lastRawX = event.rawX
                    lastRawY = event.rawY
                    if (dx != 0 || dy != 0) onDragBy(dx, dy)
                }
                return true
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                removeCallbacks(longPressRunnable)
                if (isDragging) {
                    onDragEnd()
                } else if (event.actionMasked == MotionEvent.ACTION_UP && !longPressTriggered) {
                    onTap()
                }
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    private fun dp(value: Float): Float = value * resources.displayMetrics.density

    companion object {
        const val BUBBLE_SIZE_DP = 52f
    }
}
