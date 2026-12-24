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

/**
 * Bộ render cho Tab 4 (`4. Công Cụ VIP`):
 * - 4A: MatchupTracker (7 đối thủ chuẩn pool matchmaking TFT + reset khi bị loại)
 * - 4B: RollOddsCalculator (Cấp 1–11, 1g–7g, tỉ lệ chính xác toán học)
 * - 4C: Bách Khoa Hũ Thưởng 19.2b & 32 Mở Khóa
 */
class TabVipRenderer(
    private val context: Context,
    private val session: SessionController,
    private val rerender: () -> Unit,
    private val makeSearchBox: (String, String, (String) -> Unit) -> View,
    private val onBadgeUpdated: () -> Unit
) {
    private var subTab = 0 // 0=Matchup, 1=RollOdds, 2=Encyclopedia

    // RollOdds state
    private var rollLv = session.state.level.coerceIn(1, 11)
    private var rollCost = 4
    private var rollTarget = 3
    private var rollOwned = 0
    private var rollContested = 0
    private var rollGold = 40

    // Encyclopedia state
    private var wikiSection = 0 // 0=TraitLadder, 1=PrismaticTour, 2=Cashouts, 3=Unlocks
    private var unlockQuery = ""
    private var unlockFilter = 0 // 0=All, 1=EARLY_STACK, 2=INSTANT_1_ROUND

    fun syncLevelFromSession() {
        rollLv = session.state.level.coerceIn(1, 11)
    }

    fun renderInto(container: LinearLayout) {
        val bar = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        listOf("⚔️ Đối Thủ", "🎲 Tỉ Lệ Roll", "📖 Hũ & Mở Khóa").forEachIndexed { idx, lbl ->
            bar.addView(
                UiStyle.chip(context, lbl, subTab == idx, UiStyle.BG_GOLD_SOFT, UiStyle.GOLD, 10f, 4, 5) {
                    subTab = idx
                    rerender()
                },
                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                    if (idx > 0) marginStart = UiStyle.dp(context, 4)
                }
            )
        }
        container.addView(bar, UiStyle.lpMatchWrap(0, 6, context))

        when (subTab) {
            0 -> renderMatchupTracker(container)
            1 -> renderRollOdds(container)
            else -> renderEncyclopedia(container)
        }
    }

    private fun renderMatchupTracker(container: LinearLayout) {
        val tracker = session.matchupTracker
        val possibleNext = tracker.possibleNextOpponentIds()
        val excl = tracker.exclusionCount()
        val aliveCount = tracker.aliveOpponents().size + 1

        val info = UiStyle.card(context, UiStyle.BG_CARD, UiStyle.CYAN).apply {
            addView(
                UiStyle.text(
                    context,
                    "Còn $aliveCount người chơi • Loại trừ $excl nhà gần nhất • Tô cam = Có thể gặp vòng tới",
                    10.2f, UiStyle.CYAN, bold = true
                )
            )
            val recentNames = tracker.recentIds().mapNotNull { id -> tracker.opponents.getOrNull(id)?.name }
            addView(
                UiStyle.text(
                    context,
                    "Vừa gặp: ${if (recentNames.isEmpty()) "Chưa có (pool mới/đã reset)" else recentNames.joinToString(" → ")}",
                    9.5f, UiStyle.TEXT_MUTED
                )
            )
        }
        container.addView(info, UiStyle.lpMatchWrap(0, 5, context))

        tracker.opponents.forEach { opp ->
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
            val row = UiStyle.card(context, fill, stroke).apply {
                val h = LinearLayout(context).apply {
                    orientation = LinearLayout.HORIZONTAL
                    gravity = Gravity.CENTER_VERTICAL
                }
                val title = buildString {
                    if (opp.eliminated) append("☠️ ")
                    else if (isNext) append("🔥 ")
                    else append("✓ ")
                    append(opp.name)
                    if (opp.compNote.isNotBlank()) append(" (${opp.compNote})")
                }
                val nameTv = UiStyle.text(
                    context, title, 10.5f,
                    if (opp.eliminated) UiStyle.TEXT_MUTED else if (isNext) UiStyle.ORANGE else UiStyle.TEXT_PRIMARY,
                    bold = isNext
                ).apply {
                    setOnClickListener { showRenameDialog(opp.id, opp.name, opp.compNote) }
                }
                h.addView(nameTv, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))

                if (!opp.eliminated) {
                    h.addView(
                        UiStyle.chip(context, "⚔️ Vừa gặp", false, UiStyle.BG_CHIP, UiStyle.CYAN, 9.5f, 6, 3) {
                            tracker.markFought(opp.id)
                            rerender()
                        },
                        UiStyle.lpWrap(endDp = 4, ctx = context)
                    )
                }
                h.addView(
                    UiStyle.chip(
                        context,
                        if (opp.eliminated) "Khôi phục" else "☠️ Loại",
                        selected = opp.eliminated,
                        activeBg = UiStyle.BG_RED_SOFT,
                        activeStroke = UiStyle.RED,
                        sp = 9.5f, hPadDp = 6, vPadDp = 3
                    ) {
                        tracker.toggleEliminated(opp.id)
                        rerender()
                    }
                )
                addView(h)
            }
            container.addView(row, UiStyle.lpMatchWrap(0, 4, context))
        }
    }

    private fun showRenameDialog(id: Int, curName: String, curNote: String) {
        val box = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(UiStyle.dp(context, 16), UiStyle.dp(context, 8), UiStyle.dp(context, 16), UiStyle.dp(context, 4))
        }
        val nameIn = EditText(context).apply {
            hint = "Tên ngắn (VD: Tên địch)"
            setText(curName)
        }
        val noteIn = EditText(context).apply {
            hint = "Bài đang chơi (VD: Jazz / Zeri)"
            setText(curNote)
        }
        box.addView(nameIn)
        box.addView(noteIn)
        runCatching {
            AlertDialog.Builder(context, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle("Sửa thông tin đối thủ")
                .setView(box)
                .setPositiveButton("Lưu") { _, _ ->
                    session.matchupTracker.renameOpponent(id, nameIn.text.toString(), noteIn.text.toString())
                    rerender()
                }
                .setNegativeButton("Hủy", null)
                .show()
        }
    }

    private fun renderRollOdds(container: LinearLayout) {
        val table = session.bundle.metaBrain.rollOddsTable
        val res = RollOddsCalculator.calculate(
            level = rollLv, cost = rollCost, targetCopies = rollTarget,
            ownedCopies = rollOwned, contestedCopies = rollContested,
            goldToRoll = rollGold, table = table
        )
        val oddsRow = RollOddsCalculator.oddsRowForLevel(rollLv, table)

        val resultCard = UiStyle.card(context, UiStyle.BG_CARD, UiStyle.GOLD).apply {
            addView(
                UiStyle.text(
                    context,
                    "🎲 Cấp $rollLv • Tướng ${rollCost}g • Còn ${res.remainingInBag} bản trong bể • Tỉ lệ slot: ${res.costSlotOddPercent}%",
                    10.5f, UiStyle.GOLD, bold = true
                )
            )
            addView(
                UiStyle.text(
                    context,
                    "Cơ hội ra ≥ $rollTarget bản sao với ${rollGold}g: ${String.format("%.1f", res.chancePercent)}%",
                    13.5f,
                    when {
                        res.chancePercent >= 75 -> UiStyle.GREEN
                        res.chancePercent >= 45 -> UiStyle.GOLD
                        else -> UiStyle.RED
                    },
                    bold = true
                ),
                UiStyle.lpMatchWrap(3, 2, context)
            )
            val g50 = if (res.goldFor50Percent > 0) "${res.goldFor50Percent}g" else "—"
            val g80 = if (res.goldFor80Percent > 0) "${res.goldFor80Percent}g" else "—"
            addView(
                UiStyle.text(context, "Vàng TB để đạt 50%: $g50  •  80%: $g80  •  (7g dùng chung cột 5g)", 10f, UiStyle.TEXT_SECONDARY)
            )
            addView(
                UiStyle.text(
                    context,
                    "Tỉ lệ shop Cấp $rollLv: 1g=${oddsRow[0]}% • 2g=${oddsRow[1]}% • 3g=${oddsRow[2]}% • 4g=${oddsRow[3]}% • 5/7g=${oddsRow[4]}%",
                    9.5f, UiStyle.CYAN
                ),
                UiStyle.lpMatchWrap(2, 0, context)
            )
        }
        container.addView(resultCard, UiStyle.lpMatchWrap(0, 6, context))

        val ctrlCard = UiStyle.card(context).apply {
            addView(UiStyle.text(context, "Cấp độ (1–11):", 10f, UiStyle.TEXT_MUTED))
            val lvChips = (1..11).map { lv ->
                UiStyle.chip(context, "$lv", rollLv == lv, UiStyle.BG_CHIP_ACTIVE, UiStyle.GOLD, 9.5f, 3, 3) {
                    rollLv = lv; rerender()
                }
            }
            addView(UiStyle.buildChipFlow(context, lvChips, columns = 6, gapDp = 3), UiStyle.lpMatchWrap(2, 5, context))

            addView(UiStyle.text(context, "Giá tướng:", 10f, UiStyle.TEXT_MUTED))
            val costChips = listOf(1, 2, 3, 4, 5, 7).map { c ->
                UiStyle.chip(context, "${c}g", rollCost == c, UiStyle.BG_CHIP_ACTIVE, UiStyle.costColor(c), 10f, 3, 3) {
                    rollCost = c; rerender()
                }
            }
            addView(UiStyle.buildChipFlow(context, costChips, columns = 6, gapDp = 3), UiStyle.lpMatchWrap(2, 5, context))

            addView(stepperRow("Số bản sao cần (1–9):", "$rollTarget", { rollTarget = (rollTarget - 1).coerceAtLeast(1); rerender() }, { rollTarget = (rollTarget + 1).coerceAtMost(9); rerender() }), UiStyle.lpMatchWrap(1, 3, context))
            addView(stepperRow("Bạn đã có:", "$rollOwned", { rollOwned = (rollOwned - 1).coerceAtLeast(0); rerender() }, { rollOwned = (rollOwned + 1).coerceAtMost(20); rerender() }), UiStyle.lpMatchWrap(1, 3, context))
            addView(stepperRow("Đối thủ đang cầm (contested):", "$rollContested", { rollContested = (rollContested - 1).coerceAtLeast(0); rerender() }, { rollContested = (rollContested + 1).coerceAtMost(25); rerender() }), UiStyle.lpMatchWrap(1, 3, context))
            addView(stepperRow("Vàng dự định roll:", "${rollGold}g", { rollGold = (rollGold - 10).coerceAtLeast(0); rerender() }, { rollGold = (rollGold + 10).coerceAtMost(120); rerender() }), UiStyle.lpMatchWrap(1, 0, context))
        }
        container.addView(ctrlCard, UiStyle.lpMatchWrap(0, 6, context))
    }

    private fun stepperRow(label: String, valText: String, onMinus: () -> Unit, onPlus: () -> Unit): LinearLayout =
        LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(UiStyle.text(context, label, 10.2f, UiStyle.TEXT_SECONDARY), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            addView(UiStyle.chip(context, "−", false, sp = 12f, hPadDp = 10, vPadDp = 2) { onMinus() })
            addView(UiStyle.text(context, valText, 11f, UiStyle.GOLD, bold = true).apply {
                gravity = Gravity.CENTER
                minWidth = UiStyle.dp(context, 42)
            })
            addView(UiStyle.chip(context, "+", false, sp = 12f, hPadDp = 10, vPadDp = 2) { onPlus() })
        }

    private fun renderEncyclopedia(container: LinearLayout) {
        val mb = session.bundle.metaBrain
        val sd = session.bundle.staticData
        val nav = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        listOf("Thứ Hạng", "5 Kim Cương", "Hũ Thưởng", "32 Mở Khóa").forEachIndexed { idx, lbl ->
            nav.addView(
                UiStyle.chip(context, lbl, wikiSection == idx, UiStyle.BG_CYAN_SOFT, UiStyle.CYAN, 9.5f, 3, 4) {
                    wikiSection = idx; rerender()
                },
                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                    if (idx > 0) marginStart = UiStyle.dp(context, 3)
                }
            )
        }
        container.addView(nav, UiStyle.lpMatchWrap(0, 6, context))

        when (wikiSection) {
            0 -> {
                val card = UiStyle.card(context, UiStyle.BG_CARD, UiStyle.GOLD).apply {
                    addView(UiStyle.text(context, "🪜 Thứ Hạng Tộc Hệ (Mốc 2–14 · Patch 19.2b)", 11f, UiStyle.GOLD, bold = true))
                    mb.traitLadderTable.forEach { st ->
                        val col = if (st.isEmpty) UiStyle.RED else UiStyle.TEXT_PRIMARY
                        addView(
                            UiStyle.text(context, "• ${st.traits} hệ: ${st.rewardVi}", 10f, col, bold = st.traits in setOf(9, 10, 13, 14)),
                            UiStyle.lpMatchWrap(1, 0, context)
                        )
                    }
                    addView(
                        UiStyle.text(context, "💡 Mẹo 1 Ấn: Mở Alune (kẹp Sett · Kayn · Ezreal · K'Sante) để chạm mốc 13 hệ ở Cấp 9!", 10f, UiStyle.GREEN, bold = true),
                        UiStyle.lpMatchWrap(4, 0, context)
                    )
                }
                container.addView(card, UiStyle.lpMatchWrap(0, 4, context))
            }
            1 -> {
                mb.prismaticTourQuests.forEach { q ->
                    val card = UiStyle.card(context, UiStyle.BG_PURPLE_SOFT, UiStyle.PURPLE).apply {
                        addView(UiStyle.text(context, "💎 ${q.nameVi}", 11f, UiStyle.GOLD, bold = true))
                        addView(UiStyle.text(context, q.requirementsVi, 10f, UiStyle.TEXT_PRIMARY), UiStyle.lpMatchWrap(2, 1, context))
                        addView(UiStyle.text(context, "Mẹo: ${q.tipVi}", 9.5f, UiStyle.CYAN))
                    }
                    container.addView(card, UiStyle.lpMatchWrap(0, 5, context))
                }
            }
            2 -> {
                mb.cashoutTables.forEach { tb ->
                    val card = UiStyle.card(context).apply {
                        addView(UiStyle.text(context, "🎁 ${tb.titleVi}", 11f, UiStyle.GOLD, bold = true))
                        addView(UiStyle.text(context, tb.summaryVi, 9.8f, UiStyle.TEXT_PRIMARY), UiStyle.lpMatchWrap(2, 2, context))
                        tb.rows.forEach { r ->
                            addView(UiStyle.text(context, "  • $r", 9.5f, UiStyle.TEXT_SECONDARY))
                        }
                    }
                    container.addView(card, UiStyle.lpMatchWrap(0, 5, context))
                }
            }
            else -> {
                val filterRow = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
                listOf(0 to "Tất cả", 1 to "🔒 Tích sớm", 2 to "⚡ Mở 1 vòng").forEachIndexed { idx, (code, lbl) ->
                    filterRow.addView(
                        UiStyle.chip(context, lbl, unlockFilter == code, UiStyle.BG_CHIP_ACTIVE, UiStyle.CYAN, 9.5f, 4, 3) {
                            unlockFilter = code; rerender()
                        },
                        LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                            if (idx > 0) marginStart = UiStyle.dp(context, 4)
                        }
                    )
                }
                container.addView(filterRow, UiStyle.lpMatchWrap(0, 4, context))
                val host = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
                val renderList = {
                    host.removeAllViews()
                    val qNorm = TextNorm.normalizeVi(unlockQuery)
                    mb.unlockGuide.filter { g ->
                        val ch = sd.champsById[g.apiName] ?: return@filter false
                        val fOk = when (unlockFilter) {
                            1 -> g.unlockType == UnlockType.EARLY_STACK
                            2 -> g.unlockType == UnlockType.INSTANT_1_ROUND
                            else -> true
                        }
                        fOk && (qNorm.isEmpty() || TextNorm.normalizeVi(ch.nameVi).contains(qNorm) || TextNorm.normalizeVi(ch.nameEn).contains(qNorm))
                    }.forEach { g ->
                        val ch = sd.champsById[g.apiName] ?: return@forEach
                        val unlocked = ch.apiName in session.state.unlockedChampIds
                        val excluded = UnlockMutexRules.isMutuallyExcluded(session.state.unlockedChampIds, ch.apiName)
                        val isEarly = g.unlockType == UnlockType.EARLY_STACK
                        val col = when {
                            excluded -> UiStyle.RED
                            unlocked -> UiStyle.GREEN
                            isEarly -> UiStyle.ORANGE
                            else -> UiStyle.CYAN
                        }
                        val row = UiStyle.card(context, UiStyle.BG_CARD_ALT, col).apply {
                            val top = LinearLayout(context).apply {
                                orientation = LinearLayout.HORIZONTAL
                                gravity = Gravity.CENTER_VERTICAL
                            }
                            top.addView(
                                UiStyle.text(context, "${ch.nameVi} (${ch.cost}g) · ${if (isEarly) "🔒 Tích sớm" else "⚡ 1 vòng"} · Cấp ${g.minLevel}+", 10.2f, col, bold = true),
                                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                            )
                            top.addView(
                                UiStyle.chip(
                                    context,
                                    if (excluded) "Khóa chéo" else if (unlocked) "✓ Đã mở" else "Đã mở?",
                                    selected = unlocked,
                                    activeBg = UiStyle.BG_GREEN_SOFT,
                                    activeStroke = UiStyle.GREEN,
                                    sp = 9.5f, hPadDp = 6, vPadDp = 2
                                ) {
                                    session.toggleUnlock(ch.apiName)
                                    onBadgeUpdated()
                                    rerender()
                                }
                            )
                            addView(top)
                            addView(UiStyle.text(context, "Điều kiện: ${g.conditionVi}", 9.6f, UiStyle.TEXT_PRIMARY))
                            addView(UiStyle.text(context, "Mẹo (${g.recommendedStage}): ${g.cheapestTrickVi}", 9.4f, UiStyle.TEXT_SECONDARY))
                        }
                        host.addView(row, UiStyle.lpMatchWrap(0, 4, context))
                    }
                }
                container.addView(makeSearchBox("Tìm 32 tướng khóa không dấu...", unlockQuery) { q ->
                    unlockQuery = q; renderList()
                }, UiStyle.lpMatchWrap(0, 4, context))
                renderList()
                container.addView(host)
            }
        }
    }
}
