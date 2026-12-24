package com.tftcompanion.overlay.overlay

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.view.Gravity
import android.view.ViewGroup
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import com.tftcompanion.overlay.engine.SessionController

/**
 * Tính năng VIP: Thanh ghim Interactive Comp Tracker siêu mỏng ở sát mép trên màn hình.
 * Không che bàn cờ hay cửa hàng. Chạm chip tướng 0 -> 1★ (xanh) -> 2★ (vàng), đồng bộ 2 chiều với Tab 2!
 */
@SuppressLint("ViewConstructor")
class MiniHudStripView(
    context: Context,
    private val session: SessionController,
    private val onExpandPanel: () -> Unit,
    private val onClosePin: () -> Unit,
    private val onStateSynced: () -> Unit
) : LinearLayout(context) {

    private val titleTv = UiStyle.text(context, "", 10.5f, UiStyle.GOLD, bold = true)
    private val craftTv = UiStyle.text(context, "", 9.5f, UiStyle.CYAN)
    private val chipsRow = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
    }

    init {
        orientation = LinearLayout.VERTICAL
        background = UiStyle.box(
            fillColor = Color.parseColor("#DD0A1020"),
            radiusPx = UiStyle.dp(context, 10),
            strokeColor = Color.parseColor("#88FBBF24"),
            strokePx = UiStyle.dp(context, 1)
        )
        setPadding(UiStyle.dp(context, 8), UiStyle.dp(context, 4), UiStyle.dp(context, 8), UiStyle.dp(context, 4))

        val topRow = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        topRow.addView(titleTv, LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        topRow.addView(
            UiStyle.chip(context, "Mở rộng", false, UiStyle.BG_CHIP, UiStyle.CYAN, 9.5f, 6, 2) {
                onExpandPanel()
            },
            LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                marginEnd = UiStyle.dp(context, 4)
            }
        )
        topRow.addView(
            UiStyle.chip(context, "✕", false, UiStyle.BG_CHIP, UiStyle.RED, 9.5f, 6, 2) {
                onClosePin()
            }
        )
        addView(topRow, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

        val scroll = HorizontalScrollView(context).apply { isHorizontalScrollBarEnabled = false }
        scroll.addView(chipsRow)
        addView(scroll, UiStyle.lpMatchWrap(2, 1, context))
        addView(craftTv, UiStyle.lpMatchWrap(0, 0, context))

        refresh()
    }

    fun refresh() {
        val comp = session.pinnedComp() ?: return
        titleTv.text = "📌 ${comp.spec.nameVi} (${comp.spec.playstyle.labelVi})"
        chipsRow.removeAllViews()

        comp.audit.finalBoard.forEach { u ->
            val stars = session.state.ownedChamps[u.champion.apiName] ?: 0
            val bg = when {
                stars >= 2 -> UiStyle.BG_GOLD_SOFT
                stars == 1 -> UiStyle.BG_GREEN_SOFT
                else -> UiStyle.BG_CHIP
            }
            val stroke = when {
                stars >= 2 -> UiStyle.GOLD
                stars == 1 -> UiStyle.GREEN
                else -> UiStyle.STROKE_SUBTLE
            }
            val starStr = if (stars > 0) " " + "★".repeat(stars) else ""
            val tv: TextView = UiStyle.chip(
                context,
                u.champion.nameVi + starStr,
                selected = stars > 0,
                activeBg = bg,
                activeStroke = stroke,
                sp = 9.5f,
                hPadDp = 6,
                vPadDp = 2
            ) {
                session.cycleMiniHudChamp(u.champion.apiName)
                refresh()
                onStateSynced()
            }
            if (stars >= 2) tv.setTextColor(UiStyle.GOLD)
            else if (stars == 1) tv.setTextColor(UiStyle.GREEN)
            else tv.setTextColor(UiStyle.TEXT_SECONDARY)

            chipsRow.addView(tv, UiStyle.lpWrap(endDp = 4, ctx = context))
        }

        val craft = comp.audit.craftPlan.craftNow.firstOrNull()
        craftTv.text = if (craft != null) {
            "🔨 Ghép tiếp: ${craft.itemNameVi} (${craft.compANameVi} + ${craft.compBNameVi}) → ${craft.targetUnitNameVi}"
        } else {
            val pick = comp.audit.craftPlan.carouselPick.joinToString(", ")
            if (pick.isNotBlank()) "🎯 Ưu tiên Đi Chợ: $pick" else "Đủ khung đồ cơ bản — xem chi tiết ở Tab 3."
        }
    }
}
