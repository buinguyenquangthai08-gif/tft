package com.tftcompanion.overlay.overlay

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.widget.LinearLayout
import android.widget.TextView
import com.tftcompanion.overlay.capture.CaptureSnapshot

/**
 * Menu điều khiển gọn nhẹ đi kèm BubbleView (nhận chạm nhưng FLAG_NOT_FOCUSABLE).
 * Tạo hoàn toàn bằng code View cơ bản để giảm chi phí inflate và RAM.
 */
@SuppressLint("ViewConstructor")
class MiniPanelView(
    context: Context,
    private val onScanOnce: () -> Unit,
    private val onToggleAuto: () -> Unit,
    private val onToggleGuides: () -> Unit,
    private val onOpenCalibration: () -> Unit,
    private val onStopService: () -> Unit,
    private val onClosePanel: () -> Unit
) : LinearLayout(context) {

    private val statusText: TextView
    private val autoButton: TextView
    private val guideButton: TextView

    init {
        orientation = VERTICAL
        val pad = dp(10)
        setPadding(pad, pad, pad, pad)
        background = roundedBg("#EE0F172A", strokeColor = "#334155")
        minimumWidth = dp(196)

        val header = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val title = TextView(context).apply {
            text = "TFT Companion"
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
            paint.isFakeBoldText = true
            layoutParams = LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f)
        }
        val closeBtn = TextView(context).apply {
            text = "✕"
            setTextColor(Color.parseColor("#CBD5E1"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
            setPadding(dp(8), dp(2), dp(4), dp(2))
            setOnClickListener { onClosePanel() }
        }
        header.addView(title)
        header.addView(closeBtn)
        addView(header)

        statusText = TextView(context).apply {
            setTextColor(Color.parseColor("#94A3B8"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            setPadding(0, dp(4), 0, dp(8))
        }
        addView(statusText)

        addView(actionButton("Quét 1 chạm", "#0284C7") { onScanOnce() })
        autoButton = actionButton("Bật Auto (0.7 FPS)", "#15803D") { onToggleAuto() }
        addView(autoButton)
        guideButton = actionButton("Hiện khung ROI", "#334155") { onToggleGuides() }
        addView(guideButton)
        addView(actionButton("Căn chỉnh ROI", "#475569") { onOpenCalibration() })
        addView(actionButton("Dừng dịch vụ", "#B91C1C") { onStopService() })
    }

    fun bind(snapshot: CaptureSnapshot) {
        val ramStr = if (snapshot.lastPssMb > 0f) String.format("%.1f MB", snapshot.lastPssMb) else "-- MB"
        statusText.text = buildString {
            append(snapshot.status.labelVi)
            append(" • RAM: ")
            append(ramStr)
            if (snapshot.processedCount > 0 || snapshot.skippedCount > 0) {
                append("\nQuét: ${snapshot.processedCount} | Bỏ trùng: ${snapshot.skippedCount}")
            }
        }
        autoButton.text = if (snapshot.autoMode) "Tắt Auto" else "Bật Auto (0.7 FPS)"
        autoButton.background = roundedBg(if (snapshot.autoMode) "#B45309" else "#15803D")
        guideButton.text = if (snapshot.showGuides) "Ẩn khung ROI" else "Hiện khung ROI"
    }

    private fun actionButton(label: String, hexColor: String, onClick: () -> Unit): TextView {
        return TextView(context).apply {
            text = label
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            paint.isFakeBoldText = true
            setPadding(dp(10), dp(7), dp(10), dp(7))
            background = roundedBg(hexColor)
            val lp = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(5)
            }
            layoutParams = lp
            setOnClickListener { onClick() }
        }
    }

    private fun roundedBg(fillHex: String, strokeColor: String? = null): GradientDrawable {
        return GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(8).toFloat()
            setColor(Color.parseColor(fillHex))
            if (strokeColor != null) {
                setStroke(dp(1), Color.parseColor(strokeColor))
            }
        }
    }

    private fun dp(value: Int): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value.toFloat(), resources.displayMetrics).toInt()
}
