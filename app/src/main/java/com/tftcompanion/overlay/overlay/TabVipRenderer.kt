package com.tftcompanion.overlay.overlay

import android.app.AlertDialog
import android.content.Context
import android.graphics.Color
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import com.tftcompanion.overlay.core.util.TextNorm
import com.tftcompanion.overlay.data.UnlockMutexRules
import com.tftcompanion.overlay.data.UnlockType
import com.tftcompanion.overlay.engine.RollOddsCalculator
import com.tftcompanion.overlay.engine.SessionController
import com.tftcompanion.overlay.nativecore.NativeTftCore

/**
 * Tab 4 (`4. Công Cụ VIP`) — Zero-Rebuild View Pool + ưu tiên gọi lõi Rust (`NativeTftCore`):
 * - 4A: MatchupTracker (7 thẻ cố định cập nhật tại chỗ)
 * - 4B: RollOddsCalculator (11 nút cấp + 6 nút giá tạo 1 lần, cập nhật kết quả tại chỗ)
 * - 4C: Bách Khoa Hũ Thưởng 19.2b & 32 Mở Khóa (32 thẻ tạo 1 lần, lọc bằng visibility)
 */
class TabVipRenderer(
    private val context: Context,
    private val session: SessionController,
    private val makeSearchBox: (String, String, (String) -> Unit) -> View,
    private val onUnlockToggled: () -> Unit
) {
    private var subTab = 0 // 0=Matchup, 1=RollOdds, 2=Encyclopedia
    private var builtRoot: LinearLayout? = null
    private val subTabChips = ArrayList<TextView>(3)
    private lateinit var subMatchup: LinearLayout
    private lateinit var subRoll: LinearLayout
    private lateinit var subWiki: LinearLayout

    // 4A pooled refs
    private lateinit var matchupInfoTv: TextView
    private lateinit var matchupRecentTv: TextView
    private val oppRows = ArrayList<OppRowRef>(7)

    // 4B state + pooled refs
    private var rollLv = session.state.level.coerceIn(1, 11)
    private var rollCost = 4
    private var rollTarget = 3
    private var rollOwned = 0
    private var rollContested = 0
    private var rollGold = 40
    private lateinit var rollHeaderTv: TextView
    private lateinit var rollChanceTv: TextView
    private lateinit var rollGoldAvgTv: TextView
    private lateinit var rollShopRowTv: TextView
    private val rollLvChips = HashMap<Int, TextView>()
    private val rollCostChips = HashMap<Int, TextView>()
    private val rollStepperVals = HashMap<String, TextView>()

    // 4C state + pooled refs
    private var wikiSection = 0
    private var unlockQuery = ""
    private var unlockFilter = 0
    private val wikiNavChips = ArrayList<TextView>(4)
    private lateinit var wikiLadderPane: LinearLayout
    private lateinit var wikiPrismaticPane: LinearLayout
    private lateinit var wikiCashoutPane: LinearLayout
    private lateinit var wikiUnlockPane: LinearLayout
    private val unlockFilterChips = HashMap<Int, TextView>()
    private val unlockRowRefs = ArrayList<UnlockRowRef>(32)

    private class OppRowRef(
        val card: LinearLayout,
        val nameTv: TextView,
        val foughtBtn: TextView,
        val elimBtn: TextView
    )

    private class UnlockRowRef(
        val apiName: String,
        val unlockType: UnlockType,
        val normName: String,
        val card: LinearLayout,
        val titleTv: TextView,
        val toggleBtn: TextView
    )

    fun syncLevelFromSession() {
        rollLv = session.state.level.coerceIn(1, 11)
        if (builtRoot != null) refreshRollOdds()
    }

    fun getOrCreateRoot(): LinearLayout {
        builtRoot?.let {
            refreshAll()
            return it
        }
        val root = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        val bar = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        listOf("⚔️ Đối Thủ", "🎲 Tỉ Lệ Roll", "📖 Hũ & Mở Khóa").forEachIndexed { idx, lbl ->
            val tv = UiStyle.chip(context, lbl, subTab == idx, UiStyle.BG_GOLD_SOFT, UiStyle.GOLD, 10f, 4, 5) {
                subTab = idx
                updateSubTabVisibility()
            }
            subTabChips.add(tv)
            bar.addView(tv, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                if (idx > 0) marginStart = UiStyle.dp(context, 4)
            })
        }
        root.addView(bar, UiStyle.lpMatchWrap(0, 6, context))

        subMatchup = buildMatchupPane()
        subRoll = buildRollOddsPane()
        subWiki = buildWikiPane()
        root.addView(subMatchup)
        root.addView(subRoll)
        root.addView(subWiki)

        builtRoot = root
        refreshAll()
        return root
    }

    fun refreshAll() {
        if (builtRoot == null) return
        updateSubTabVisibility()
        refreshMatchup()
        refreshRollOdds()
        refreshUnlockRows()
    }

    private fun updateSubTabVisibility() {
        subTabChips.forEachIndexed { idx, tv ->
            val sel = idx == subTab
            tv.setTextColor(if (sel) UiStyle.GOLD else UiStyle.TEXT_SECONDARY)
            tv.paint.isFakeBoldText = sel
            tv.background = UiStyle.box(
                if (sel) UiStyle.BG_GOLD_SOFT else UiStyle.BG_CHIP,
                UiStyle.dp(context, 8),
                if (sel) UiStyle.GOLD else UiStyle.STROKE_SUBTLE,
                UiStyle.dp(context, if (sel) 1.5f else 1f)
            )
        }
        subMatchup.visibility = if (subTab == 0) View.VISIBLE else View.GONE
        subRoll.visibility = if (subTab == 1) View.VISIBLE else View.GONE
        subWiki.visibility = if (subTab == 2) View.VISIBLE else View.GONE
    }

    // ==================== 4A: MATCHUP TRACKER ====================
    private fun buildMatchupPane(): LinearLayout {
        val pane = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        val info = UiStyle.card(context, UiStyle.BG_CARD, UiStyle.CYAN)
        matchupInfoTv = UiStyle.text(context, "", 10.2f, UiStyle.CYAN, bold = true)
        matchupRecentTv = UiStyle.text(context, "", 9.5f, UiStyle.TEXT_MUTED)
        info.addView(matchupInfoTv)
        info.addView(matchupRecentTv)
        pane.addView(info, UiStyle.lpMatchWrap(0, 5, context))

        session.matchupTracker.opponents.forEach { opp ->
            val card = UiStyle.card(context, UiStyle.BG_CARD_ALT, UiStyle.STROKE_SUBTLE)
            val h = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            val nameTv = UiStyle.text(context, opp.name, 10.5f, UiStyle.TEXT_PRIMARY).apply {
                setOnClickListener {
                    val cur = session.matchupTracker.opponents.getOrNull(opp.id) ?: return@setOnClickListener
                    showRenameDialog(cur.id, cur.name, cur.compNote)
                }
            }
            val foughtBtn = UiStyle.chip(context, "⚔️ Vừa gặp", false, UiStyle.BG_CHIP, UiStyle.CYAN, 9.5f, 6, 3) {
                session.matchupTracker.markFought(opp.id)
                refreshMatchup()
            }
            val elimBtn = UiStyle.chip(context, "☠️ Loại", false, UiStyle.BG_RED_SOFT, UiStyle.RED, 9.5f, 6, 3) {
                session.matchupTracker.toggleEliminated(opp.id)
                refreshMatchup()
            }
            h.addView(nameTv, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            h.addView(foughtBtn, UiStyle.lpWrap(endDp = 4, ctx = context))
            h.addView(elimBtn)
            card.addView(h)
            oppRows.add(OppRowRef(card, nameTv, foughtBtn, elimBtn))
            pane.addView(card, UiStyle.lpMatchWrap(0, 4, context))
        }
        return pane
    }

    private fun refreshMatchup() {
        val tracker = session.matchupTracker
        val aliveIds = tracker.aliveOpponents().map { it.id }
        val recentIds = tracker.recentIds()
        val possibleNext = (NativeTftCore.predictMatchups(aliveIds, recentIds)
            ?: tracker.possibleNextOpponentIds().toList()).toSet()
        val excl = tracker.exclusionCount()
        val aliveCount = aliveIds.size + 1

        matchupInfoTv.text = "Còn $aliveCount người chơi • Loại trừ $excl nhà gần nhất • Tô cam = Có thể gặp vòng tới"
        val recentNames = recentIds.mapNotNull { id -> tracker.opponents.getOrNull(id)?.name }
        matchupRecentTv.text = "Vừa gặp: ${if (recentNames.isEmpty()) "Chưa có (pool mới/đã reset)" else recentNames.joinToString(" → ")}"

        tracker.opponents.forEachIndexed { idx, opp ->
            val ref = oppRows.getOrNull(idx) ?: return@forEachIndexed
            val isNext = !opp.eliminated && opp.id in possibleNext
            val stroke = when {
                opp.eliminated -> UiStyle.STROKE_SUBTLE
                isNext -> UiStyle.ORANGE
                else -> UiStyle.GREEN
            }
            val fill = when {
                opp.eliminated -> Color.parseColor("#660F172A")
                isNext -> Color.parseColor("#33FB923C")
                else -> UiStyle.BG_CARD_ALT
            }
            ref.card.background = UiStyle.box(fill, UiStyle.dp(context, 10), stroke, UiStyle.dp(context, 1.2f))
            val prefix = when {
                opp.eliminated -> "☠️ "
                isNext -> "🔥 "
                else -> "✓ "
            }
            ref.nameTv.text = "$prefix${opp.name}${if (opp.compNote.isNotBlank()) " (${opp.compNote})" else ""}"
            ref.nameTv.setTextColor(if (opp.eliminated) UiStyle.TEXT_MUTED else if (isNext) UiStyle.ORANGE else UiStyle.TEXT_PRIMARY)
            ref.nameTv.paint.isFakeBoldText = isNext
            ref.foughtBtn.visibility = if (opp.eliminated) View.GONE else View.VISIBLE
            ref.elimBtn.text = if (opp.eliminated) "Khôi phục" else "☠️ Loại"
            ref.elimBtn.setTextColor(if (opp.eliminated) UiStyle.RED else UiStyle.TEXT_SECONDARY)
        }
    }

    private fun showRenameDialog(id: Int, curName: String, curNote: String) {
        val box = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(UiStyle.dp(context, 16), UiStyle.dp(context, 8), UiStyle.dp(context, 16), UiStyle.dp(context, 4))
        }
        val nameIn = EditText(context).apply { hint = "Tên ngắn"; setText(curName) }
        val noteIn = EditText(context).apply { hint = "Bài đang chơi (VD: Jazz / Zeri)"; setText(curNote) }
        box.addView(nameIn)
        box.addView(noteIn)
        runCatching {
            AlertDialog.Builder(context, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle("Sửa thông tin đối thủ")
                .setView(box)
                .setPositiveButton("Lưu") { _, _ ->
                    session.matchupTracker.renameOpponent(id, nameIn.text.toString(), noteIn.text.toString())
                    refreshMatchup()
                }
                .setNegativeButton("Hủy", null)
                .show()
        }
    }

    // ==================== 4B: ROLL ODDS ====================
    private fun buildRollOddsPane(): LinearLayout {
        val pane = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        val resCard = UiStyle.card(context, UiStyle.BG_CARD, UiStyle.GOLD)
        rollHeaderTv = UiStyle.text(context, "", 10.5f, UiStyle.GOLD, bold = true)
        rollChanceTv = UiStyle.text(context, "", 13.5f, UiStyle.GREEN, bold = true)
        rollGoldAvgTv = UiStyle.text(context, "", 10f, UiStyle.TEXT_SECONDARY)
        rollShopRowTv = UiStyle.text(context, "", 9.5f, UiStyle.CYAN)
        resCard.addView(rollHeaderTv)
        resCard.addView(rollChanceTv, UiStyle.lpMatchWrap(3, 2, context))
        resCard.addView(rollGoldAvgTv)
        resCard.addView(rollShopRowTv, UiStyle.lpMatchWrap(2, 0, context))
        pane.addView(resCard, UiStyle.lpMatchWrap(0, 6, context))

        val ctrlCard = UiStyle.card(context)
        ctrlCard.addView(UiStyle.text(context, "Cấp độ (1–11):", 10f, UiStyle.TEXT_MUTED))
        val lvChips = (1..11).map { lv ->
            val tv = UiStyle.chip(context, "$lv", rollLv == lv, UiStyle.BG_CHIP_ACTIVE, UiStyle.GOLD, 9.5f, 3, 3) {
                rollLv = lv; refreshRollOdds()
            }
            rollLvChips[lv] = tv
            tv
        }
        ctrlCard.addView(UiStyle.buildChipFlow(context, lvChips, columns = 6, gapDp = 3), UiStyle.lpMatchWrap(2, 5, context))

        ctrlCard.addView(UiStyle.text(context, "Giá tướng:", 10f, UiStyle.TEXT_MUTED))
        val costChips = listOf(1, 2, 3, 4, 5, 7).map { c ->
            val tv = UiStyle.chip(context, "${c}g", rollCost == c, UiStyle.BG_CHIP_ACTIVE, UiStyle.costColor(c), 10f, 3, 3) {
                rollCost = c; refreshRollOdds()
            }
            rollCostChips[c] = tv
            tv
        }
        ctrlCard.addView(UiStyle.buildChipFlow(context, costChips, columns = 6, gapDp = 3), UiStyle.lpMatchWrap(2, 5, context))

        ctrlCard.addView(stepperRow("target", "Số bản sao cần (1–9):", { rollTarget = (rollTarget - 1).coerceAtLeast(1); refreshRollOdds() }, { rollTarget = (rollTarget + 1).coerceAtMost(9); refreshRollOdds() }), UiStyle.lpMatchWrap(1, 3, context))
        ctrlCard.addView(stepperRow("owned", "Bạn đã có:", { rollOwned = (rollOwned - 1).coerceAtLeast(0); refreshRollOdds() }, { rollOwned = (rollOwned + 1).coerceAtMost(20); refreshRollOdds() }), UiStyle.lpMatchWrap(1, 3, context))
        ctrlCard.addView(stepperRow("contested", "Đối thủ đang cầm:", { rollContested = (rollContested - 1).coerceAtLeast(0); refreshRollOdds() }, { rollContested = (rollContested + 1).coerceAtMost(25); refreshRollOdds() }), UiStyle.lpMatchWrap(1, 3, context))
        ctrlCard.addView(stepperRow("gold", "Vàng dự định roll:", { rollGold = (rollGold - 10).coerceAtLeast(0); refreshRollOdds() }, { rollGold = (rollGold + 10).coerceAtMost(120); refreshRollOdds() }), UiStyle.lpMatchWrap(1, 0, context))
        pane.addView(ctrlCard, UiStyle.lpMatchWrap(0, 6, context))
        return pane
    }

    private fun refreshRollOdds() {
        val table = session.bundle.metaBrain.rollOddsTable
        val res = NativeTftCore.calcRollOdds(rollLv, rollCost, rollTarget, rollOwned, rollContested, rollGold)
            ?: RollOddsCalculator.calculate(rollLv, rollCost, rollTarget, rollOwned, rollContested, rollGold, table)
        val oddsRow = RollOddsCalculator.oddsRowForLevel(rollLv, table)
        val srcTag = if (NativeTftCore.isInitialized) "Rust" else "JVM"
        rollHeaderTv.text = "🎲 Cấp $rollLv • ${rollCost}g • Còn ${res.remainingInBag} bản • Slot ${res.costSlotOddPercent}% [$srcTag]"
        rollChanceTv.text = "Cơ hội ra ≥ $rollTarget bản với ${rollGold}g: ${String.format("%.1f", res.chancePercent)}%"
        rollChanceTv.setTextColor(when {
            res.chancePercent >= 75 -> UiStyle.GREEN
            res.chancePercent >= 45 -> UiStyle.GOLD
            else -> UiStyle.RED
        })
        val g50 = if (res.goldFor50Percent > 0) "${res.goldFor50Percent}g" else "—"
        val g80 = if (res.goldFor80Percent > 0) "${res.goldFor80Percent}g" else "—"
        rollGoldAvgTv.text = "Vàng TB để đạt 50%: $g50  •  80%: $g80  •  (7g dùng chung cột 5g)"
        rollShopRowTv.text = "Tỉ lệ shop Cấp $rollLv: 1g=${oddsRow[0]}% • 2g=${oddsRow[1]}% • 3g=${oddsRow[2]}% • 4g=${oddsRow[3]}% • 5/7g=${oddsRow[4]}%"

        rollLvChips.forEach { (lv, tv) ->
            val sel = lv == rollLv
            tv.setTextColor(if (sel) UiStyle.GOLD else UiStyle.TEXT_SECONDARY)
            tv.background = UiStyle.box(if (sel) UiStyle.BG_CHIP_ACTIVE else UiStyle.BG_CHIP, UiStyle.dp(context, 8), if (sel) UiStyle.GOLD else UiStyle.STROKE_SUBTLE, UiStyle.dp(context, if (sel) 1.4f else 1f))
        }
        rollCostChips.forEach { (c, tv) ->
            val sel = c == rollCost
            val col = UiStyle.costColor(c)
            tv.setTextColor(if (sel) col else UiStyle.TEXT_SECONDARY)
            tv.background = UiStyle.box(if (sel) UiStyle.BG_CHIP_ACTIVE else UiStyle.BG_CHIP, UiStyle.dp(context, 8), if (sel) col else UiStyle.STROKE_SUBTLE, UiStyle.dp(context, if (sel) 1.4f else 1f))
        }
        rollStepperVals["target"]?.text = "$rollTarget"
        rollStepperVals["owned"]?.text = "$rollOwned"
        rollStepperVals["contested"]?.text = "$rollContested"
        rollStepperVals["gold"]?.text = "${rollGold}g"
    }

    private fun stepperRow(key: String, label: String, onMinus: () -> Unit, onPlus: () -> Unit): LinearLayout =
        LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(UiStyle.text(context, label, 10.2f, UiStyle.TEXT_SECONDARY), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            addView(UiStyle.chip(context, "−", false, sp = 12f, hPadDp = 10, vPadDp = 2) { onMinus() })
            val valTv = UiStyle.text(context, "", 11f, UiStyle.GOLD, bold = true).apply {
                gravity = Gravity.CENTER
                minWidth = UiStyle.dp(context, 42)
            }
            rollStepperVals[key] = valTv
            addView(valTv)
            addView(UiStyle.chip(context, "+", false, sp = 12f, hPadDp = 10, vPadDp = 2) { onPlus() })
        }

    // ==================== 4C: ENCYCLOPEDIA ====================
    private fun buildWikiPane(): LinearLayout {
        val mb = session.bundle.metaBrain
        val sd = session.bundle.staticData
        val pane = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }

        val nav = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        listOf("Thứ Hạng", "5 Kim Cương", "Hũ Thưởng", "32 Mở Khóa").forEachIndexed { idx, lbl ->
            val tv = UiStyle.chip(context, lbl, wikiSection == idx, UiStyle.BG_CYAN_SOFT, UiStyle.CYAN, 9.5f, 3, 4) {
                wikiSection = idx
                updateWikiVisibility()
            }
            wikiNavChips.add(tv)
            nav.addView(tv, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                if (idx > 0) marginStart = UiStyle.dp(context, 3)
            })
        }
        pane.addView(nav, UiStyle.lpMatchWrap(0, 6, context))

        wikiLadderPane = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        wikiLadderPane.addView(UiStyle.card(context, UiStyle.BG_CARD, UiStyle.GOLD).apply {
            addView(UiStyle.text(context, "🪜 Thứ Hạng Tộc Hệ (Mốc 2–14 · Patch 19.2b)", 11f, UiStyle.GOLD, bold = true))
            mb.traitLadderTable.forEach { st ->
                addView(UiStyle.text(context, "• ${st.traits} hệ: ${st.rewardVi}", 10f, if (st.isEmpty) UiStyle.RED else UiStyle.TEXT_PRIMARY, bold = st.traits in setOf(9, 10, 13, 14)), UiStyle.lpMatchWrap(1, 0, context))
            }
            addView(UiStyle.text(context, "💡 Mẹo 1 Ấn: Mở Alune (kẹp Sett · Kayn · Ezreal · K'Sante) để chạm mốc 13 hệ ở Cấp 9!", 10f, UiStyle.GREEN, bold = true), UiStyle.lpMatchWrap(4, 0, context))
        }, UiStyle.lpMatchWrap(0, 4, context))

        wikiPrismaticPane = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        mb.prismaticTourQuests.forEach { q ->
            wikiPrismaticPane.addView(UiStyle.card(context, UiStyle.BG_PURPLE_SOFT, UiStyle.PURPLE).apply {
                addView(UiStyle.text(context, "💎 ${q.nameVi}", 11f, UiStyle.GOLD, bold = true))
                addView(UiStyle.text(context, q.requirementsVi, 10f, UiStyle.TEXT_PRIMARY), UiStyle.lpMatchWrap(2, 1, context))
                addView(UiStyle.text(context, "Mẹo: ${q.tipVi}", 9.5f, UiStyle.CYAN))
            }, UiStyle.lpMatchWrap(0, 5, context))
        }

        wikiCashoutPane = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        mb.cashoutTables.forEach { tb ->
            wikiCashoutPane.addView(UiStyle.card(context).apply {
                addView(UiStyle.text(context, "🎁 ${tb.titleVi}", 11f, UiStyle.GOLD, bold = true))
                addView(UiStyle.text(context, tb.summaryVi, 9.8f, UiStyle.TEXT_PRIMARY), UiStyle.lpMatchWrap(2, 2, context))
                tb.rows.forEach { r -> addView(UiStyle.text(context, "  • $r", 9.5f, UiStyle.TEXT_SECONDARY)) }
            }, UiStyle.lpMatchWrap(0, 5, context))
        }

        wikiUnlockPane = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        val filterRow = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        listOf(0 to "Tất cả", 1 to "🔒 Tích sớm", 2 to "⚡ Mở 1 vòng").forEachIndexed { idx, (code, lbl) ->
            val tv = UiStyle.chip(context, lbl, unlockFilter == code, UiStyle.BG_CHIP_ACTIVE, UiStyle.CYAN, 9.5f, 4, 3) {
                unlockFilter = code
                refreshUnlockRows()
            }
            unlockFilterChips[code] = tv
            filterRow.addView(tv, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                if (idx > 0) marginStart = UiStyle.dp(context, 4)
            })
        }
        wikiUnlockPane.addView(filterRow, UiStyle.lpMatchWrap(0, 4, context))
        wikiUnlockPane.addView(makeSearchBox("Tìm 32 tướng khóa không dấu...", unlockQuery) { q ->
            unlockQuery = q
            refreshUnlockRows()
        }, UiStyle.lpMatchWrap(0, 4, context))

        mb.unlockGuide.forEach { g ->
            val ch = sd.champsById[g.apiName] ?: return@forEach
            val isEarly = g.unlockType == UnlockType.EARLY_STACK
            val card = UiStyle.card(context, UiStyle.BG_CARD_ALT, if (isEarly) UiStyle.ORANGE else UiStyle.CYAN)
            val top = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
            val titleTv = UiStyle.text(context, "${ch.nameVi} (${ch.cost}g) · ${if (isEarly) "🔒 Tích sớm" else "⚡ 1 vòng"} · Cấp ${g.minLevel}+", 10.2f, UiStyle.CYAN, bold = true)
            val toggleBtn = UiStyle.chip(context, "Đã mở?", false, UiStyle.BG_GREEN_SOFT, UiStyle.GREEN, 9.5f, 6, 2) {
                session.toggleUnlock(ch.apiName)
                refreshUnlockRows()
                onUnlockToggled()
            }
            top.addView(titleTv, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            top.addView(toggleBtn)
            card.addView(top)
            card.addView(UiStyle.text(context, "Điều kiện: ${g.conditionVi}", 9.6f, UiStyle.TEXT_PRIMARY))
            card.addView(UiStyle.text(context, "Mẹo (${g.recommendedStage}): ${g.cheapestTrickVi}", 9.4f, UiStyle.TEXT_SECONDARY))
            val norm = TextNorm.normalizeVi("${ch.nameVi} ${ch.nameEn}")
            unlockRowRefs.add(UnlockRowRef(ch.apiName, g.unlockType, norm, card, titleTv, toggleBtn))
            wikiUnlockPane.addView(card, UiStyle.lpMatchWrap(0, 4, context))
        }

        pane.addView(wikiLadderPane)
        pane.addView(wikiPrismaticPane)
        pane.addView(wikiCashoutPane)
        pane.addView(wikiUnlockPane)
        updateWikiVisibility()
        return pane
    }

    private fun updateWikiVisibility() {
        wikiNavChips.forEachIndexed { idx, tv ->
            val sel = idx == wikiSection
            tv.setTextColor(if (sel) UiStyle.CYAN else UiStyle.TEXT_SECONDARY)
            tv.background = UiStyle.box(if (sel) UiStyle.BG_CYAN_SOFT else UiStyle.BG_CHIP, UiStyle.dp(context, 8), if (sel) UiStyle.CYAN else UiStyle.STROKE_SUBTLE, UiStyle.dp(context, if (sel) 1.4f else 1f))
        }
        wikiLadderPane.visibility = if (wikiSection == 0) View.VISIBLE else View.GONE
        wikiPrismaticPane.visibility = if (wikiSection == 1) View.VISIBLE else View.GONE
        wikiCashoutPane.visibility = if (wikiSection == 2) View.VISIBLE else View.GONE
        wikiUnlockPane.visibility = if (wikiSection == 3) View.VISIBLE else View.GONE
    }

    private fun refreshUnlockRows() {
        unlockFilterChips.forEach { (code, tv) ->
            val sel = unlockFilter == code
            tv.setTextColor(if (sel) UiStyle.CYAN else UiStyle.TEXT_SECONDARY)
            tv.background = UiStyle.box(if (sel) UiStyle.BG_CHIP_ACTIVE else UiStyle.BG_CHIP, UiStyle.dp(context, 8), if (sel) UiStyle.CYAN else UiStyle.STROKE_SUBTLE, UiStyle.dp(context, if (sel) 1.4f else 1f))
        }
        val qNorm = TextNorm.normalizeVi(unlockQuery)
        val unlockedSet = session.state.unlockedChampIds
        unlockRowRefs.forEach { ref ->
            val fOk = when (unlockFilter) {
                1 -> ref.unlockType == UnlockType.EARLY_STACK
                2 -> ref.unlockType == UnlockType.INSTANT_1_ROUND
                else -> true
            }
            val visible = fOk && (qNorm.isEmpty() || ref.normName.contains(qNorm))
            ref.card.visibility = if (visible) View.VISIBLE else View.GONE
            if (!visible) return@forEach

            val unlocked = ref.apiName in unlockedSet
            val excluded = UnlockMutexRules.isMutuallyExcluded(unlockedSet, ref.apiName)
            val isEarly = ref.unlockType == UnlockType.EARLY_STACK
            val col = when {
                excluded -> UiStyle.RED
                unlocked -> UiStyle.GREEN
                isEarly -> UiStyle.ORANGE
                else -> UiStyle.CYAN
            }
            ref.card.background = UiStyle.box(UiStyle.BG_CARD_ALT, UiStyle.dp(context, 10), col, UiStyle.dp(context, 1.1f))
            ref.titleTv.setTextColor(col)
            ref.toggleBtn.text = if (excluded) "Khóa chéo" else if (unlocked) "✓ Đã mở" else "Đã mở?"
            ref.toggleBtn.setTextColor(if (excluded) UiStyle.RED else if (unlocked) UiStyle.GREEN else UiStyle.TEXT_SECONDARY)
        }
    }
}
