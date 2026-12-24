package com.tftcompanion.overlay.overlay

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView

/**
 * Bộ helper UI thuần Android View siêu nhẹ (Dark Glass, tương phản cao trên nền TFT Mobile).
 */
object UiStyle {
    val BG_GLASS = Color.parseColor("#E80D1526")
    val BG_CARD = Color.parseColor("#CC162238")
    val BG_CARD_ALT = Color.parseColor("#B81E293B")
    val BG_HEADER = Color.parseColor("#F00A1020")
    val BG_CHIP = Color.parseColor("#FF1E293B")
    val BG_CHIP_ACTIVE = Color.parseColor("#FF2563EB")
    val BG_GOLD_SOFT = Color.parseColor("#33F59E0B")
    val BG_GREEN_SOFT = Color.parseColor("#3322C55E")
    val BG_RED_SOFT = Color.parseColor("#33EF4444")
    val BG_CYAN_SOFT = Color.parseColor("#3306B6D4")
    val BG_PURPLE_SOFT = Color.parseColor("#33A855F7")

    val STROKE_SUBTLE = Color.parseColor("#55475569")
    val GOLD = Color.parseColor("#FFFBBF24")
    val GREEN = Color.parseColor("#FF4ADE80")
    val RED = Color.parseColor("#FFF87171")
    val ORANGE = Color.parseColor("#FFFB923C")
    val CYAN = Color.parseColor("#FF22D3EE")
    val PURPLE = Color.parseColor("#FFC084FC")
    val TEXT_PRIMARY = Color.parseColor("#FFF8FAFC")
    val TEXT_SECONDARY = Color.parseColor("#FFCBD5E1")
    val TEXT_MUTED = Color.parseColor("#FF94A3B8")

    fun dp(ctx: Context, value: Int): Int =
        TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value.toFloat(),
            ctx.resources.displayMetrics
        ).toInt()

    fun dp(ctx: Context, value: Float): Int =
        TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value,
            ctx.resources.displayMetrics
        ).toInt()

    fun box(
        fillColor: Int,
        radiusPx: Int,
        strokeColor: Int = Color.TRANSPARENT,
        strokePx: Int = 0
    ): GradientDrawable = GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        cornerRadius = radiusPx.toFloat()
        setColor(fillColor)
        if (strokePx > 0) setStroke(strokePx, strokeColor)
    }

    fun text(
        ctx: Context,
        str: CharSequence,
        sp: Float = 12f,
        color: Int = TEXT_PRIMARY,
        bold: Boolean = false
    ): TextView = TextView(ctx).apply {
        text = str
        setTextSize(TypedValue.COMPLEX_UNIT_SP, sp)
        setTextColor(color)
        if (bold) paint.isFakeBoldText = true
    }

    fun chip(
        ctx: Context,
        label: String,
        selected: Boolean = false,
        activeBg: Int = BG_CHIP_ACTIVE,
        activeStroke: Int = GOLD,
        sp: Float = 10.5f,
        hPadDp: Int = 8,
        vPadDp: Int = 4,
        onClick: () -> Unit
    ): TextView = TextView(ctx).apply {
        text = label
        gravity = Gravity.CENTER
        setTextSize(TypedValue.COMPLEX_UNIT_SP, sp)
        setTextColor(if (selected) TEXT_PRIMARY else TEXT_SECONDARY)
        paint.isFakeBoldText = selected
        setPadding(dp(ctx, hPadDp), dp(ctx, vPadDp), dp(ctx, hPadDp), dp(ctx, vPadDp))
        background = box(
            fillColor = if (selected) activeBg else BG_CHIP,
            radiusPx = dp(ctx, 8),
            strokeColor = if (selected) activeStroke else STROKE_SUBTLE,
            strokePx = dp(ctx, if (selected) 1.5f else 1f)
        )
        setOnClickListener { onClick() }
    }

    fun searchInput(ctx: Context, hintText: String, onFocusChange: (Boolean) -> Unit): EditText =
        EditText(ctx).apply {
            hint = hintText
            setHintTextColor(TEXT_MUTED)
            setTextColor(TEXT_PRIMARY)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            isSingleLine = true
            setPadding(dp(ctx, 8), dp(ctx, 5), dp(ctx, 8), dp(ctx, 5))
            background = box(BG_CARD_ALT, dp(ctx, 7), STROKE_SUBTLE, dp(ctx, 1))
            setOnFocusChangeListener { _, hasFocus -> onFocusChange(hasFocus) }
            setOnClickListener { onFocusChange(true) }
        }

    fun card(ctx: Context, fill: Int = BG_CARD, stroke: Int = STROKE_SUBTLE): LinearLayout =
        LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(ctx, 8), dp(ctx, 7), dp(ctx, 8), dp(ctx, 7))
            background = box(fill, dp(ctx, 9), stroke, dp(ctx, 1))
        }

    fun lpMatchWrap(topDp: Int = 0, bottomDp: Int = 0, ctx: Context): LinearLayout.LayoutParams =
        LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply {
            topMargin = dp(ctx, topDp)
            bottomMargin = dp(ctx, bottomDp)
        }

    fun lpWrap(endDp: Int = 0, bottomDp: Int = 0, ctx: Context): LinearLayout.LayoutParams =
        LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        ).apply {
            marginEnd = dp(ctx, endDp)
            bottomMargin = dp(ctx, bottomDp)
        }

    fun spacer(ctx: Context, heightDp: Int): View = View(ctx).apply {
        layoutParams = LinearLayout.LayoutParams(1, dp(ctx, heightDp))
    }

    fun costColor(cost: Int): Int = when (cost) {
        1 -> Color.parseColor("#FF94A3B8")
        2 -> Color.parseColor("#FF4ADE80")
        3 -> Color.parseColor("#FF38BDF8")
        4 -> Color.parseColor("#FFC084FC")
        5 -> Color.parseColor("#FFFBBF24")
        7 -> Color.parseColor("#FFFB7185")
        else -> TEXT_SECONDARY
    }

    fun gradeColor(grade: String): Int = when (grade.uppercase()) {
        "S+" -> Color.parseColor("#FFF43F5E")
        "S" -> GOLD
        "A" -> Color.parseColor("#FF38BDF8")
        "B" -> GREEN
        else -> TEXT_MUTED
    }

    fun buildChipFlow(
        ctx: Context,
        chips: List<View>,
        columns: Int,
        gapDp: Int = 4
    ): LinearLayout {
        val container = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL }
        var row: LinearLayout? = null
        chips.forEachIndexed { idx, chipView ->
            if (idx % columns == 0) {
                row = LinearLayout(ctx).apply {
                    orientation = LinearLayout.HORIZONTAL
                    layoutParams = LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.WRAP_CONTENT
                    ).apply {
                        if (idx > 0) topMargin = dp(ctx, gapDp)
                    }
                }
                container.addView(row)
            }
            val lp = LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                if (idx % columns != 0) marginStart = dp(ctx, gapDp)
            }
            row?.addView(chipView, lp)
        }
        // Pad last row so columns align neatly
        val remainder = chips.size % columns
        if (remainder != 0 && row != null) {
            repeat(columns - remainder) {
                row?.addView(
                    View(ctx),
                    LinearLayout.LayoutParams(0, 1, 1f).apply { marginStart = dp(ctx, gapDp) }
                )
            }
        }
        return container
    }
}
