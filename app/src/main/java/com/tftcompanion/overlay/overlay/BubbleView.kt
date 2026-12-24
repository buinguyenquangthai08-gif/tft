package com.tftcompanion.overlay.overlay

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.view.MotionEvent
import android.view.View
import kotlin.math.abs

/**
 * Bong bóng nổi siêu gọn (46dp), vẽ thuần Canvas:
 * - Chạm 1 lần (Tap): mở / thu gọn CoachPanelView.
 * - Nhấn giữ 0.4s (Long Press): Quét màn hình tức thì (1-Tap Quick Scan).
 * - Kéo thả tự do, thả tay tự hít mép trái/phải màn hình.
 * - Viền xoay loading chỉ chạy animation khi `isLoading = true` (0% CPU lúc nghỉ).
 */
@SuppressLint("ViewConstructor")
class BubbleView(
    context: Context,
    private val onTap: () -> Unit,
    private val onLongPressScan: () -> Unit,
    private val onDragBy: (dx: Int, dy: Int) -> Unit,
    private val onDragEnd: () -> Unit
) : View(context) {

    private var isLoading = false
    private var hasUnread = false
    private var emblemCount = 0
    private var spinAngle = 0f

    private val arcRect = RectF()
    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#E60F172A")
        style = Paint.Style.FILL
    }
    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#22C55E")
        style = Paint.Style.STROKE
        strokeWidth = dp(2.5f)
    }
    private val spinPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#38BDF8")
        style = Paint.Style.STROKE
        strokeWidth = dp(3f)
        strokeCap = Paint.Cap.ROUND
    }
    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = dp(11.5f)
        textAlign = Paint.Align.CENTER
        isFakeBoldText = true
    }
    private val badgeTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#0F172A")
        textSize = dp(9.5f)
        textAlign = Paint.Align.CENTER
        isFakeBoldText = true
    }

    private val touchSlop = android.view.ViewConfiguration.get(context).scaledTouchSlop
    private var downRawX = 0f
    private var downRawY = 0f
    private var lastRawX = 0f
    private var lastRawY = 0f
    private var isDragging = false
    private var longPressFired = false

    private val longPressRunnable = Runnable {
        if (!isDragging) {
            longPressFired = true
            onLongPressScan()
        }
    }

    fun updateVisuals(loading: Boolean, unread: Boolean, selectedEmblems: Int) {
        isLoading = loading
        hasUnread = unread
        emblemCount = selectedEmblems
        ringPaint.color = when {
            loading -> Color.parseColor("#334155")
            unread -> Color.parseColor("#FACC15")
            else -> Color.parseColor("#22C55E")
        }
        invalidate()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val size = dp(BUBBLE_SIZE_DP).toInt()
        setMeasuredDimension(size, size)
    }

    override fun onDraw(canvas: Canvas) {
        val cx = width * 0.5f
        val cy = height * 0.5f
        val radius = minOf(width, height) * 0.5f - dp(4f)

        canvas.drawCircle(cx, cy, radius, bgPaint)
        canvas.drawCircle(cx, cy, radius, ringPaint)

        if (isLoading) {
            arcRect.set(cx - radius, cy - radius, cx + radius, cy + radius)
            canvas.drawArc(arcRect, spinAngle, 100f, false, spinPaint)
            spinAngle = (spinAngle + 8f) % 360f
            postInvalidateOnAnimation()
        }

        val label = if (isLoading) "AI" else "TFT"
        val textY = cy - (textPaint.descent() + textPaint.ascent()) * 0.5f
        canvas.drawText(label, cx, textY, textPaint)

        // Chấm trạng thái / số lượng Ấn góc trên phải
        val dotX = cx + radius * 0.68f
        val dotY = cy - radius * 0.68f
        if (emblemCount > 0) {
            val br = dp(8.5f)
            dotPaint.color = if (hasUnread) Color.parseColor("#FACC15") else Color.parseColor("#38BDF8")
            canvas.drawCircle(dotX, dotY, br, dotPaint)
            val by = dotY - (badgeTextPaint.descent() + badgeTextPaint.ascent()) * 0.5f
            canvas.drawText(if (emblemCount > 9) "9+" else emblemCount.toString(), dotX, by, badgeTextPaint)
        } else {
            dotPaint.color = if (hasUnread) Color.parseColor("#FACC15") else Color.parseColor("#22C55E")
            canvas.drawCircle(dotX, dotY, dp(4.5f), dotPaint)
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
                isDragging = false
                longPressFired = false
                postDelayed(longPressRunnable, LONG_PRESS_MS)
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                if (!isDragging && (abs(event.rawX - downRawX) > touchSlop || abs(event.rawY - downRawY) > touchSlop)) {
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
                } else if (event.actionMasked == MotionEvent.ACTION_UP && !longPressFired) {
                    onTap()
                }
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    private fun dp(value: Float): Float = value * resources.displayMetrics.density

    companion object {
        const val BUBBLE_SIZE_DP = 46f
        private const val LONG_PRESS_MS = 400L
    }
}
