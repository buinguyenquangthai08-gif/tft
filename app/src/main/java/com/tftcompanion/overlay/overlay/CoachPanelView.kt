package com.tftcompanion.overlay.overlay

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.os.Handler
import android.os.Looper
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.tftcompanion.overlay.core.util.TextNorm
import com.tftcompanion.overlay.data.AugmentTier
import com.tftcompanion.overlay.data.EmblemKind
import com.tftcompanion.overlay.data.GoldBucket
import com.tftcompanion.overlay.data.HpStatus
import com.tftcompanion.overlay.data.ItemCategory
import com.tftcompanion.overlay.data.StreakType
import com.tftcompanion.overlay.data.TraitLadderBranch
import com.tftcompanion.overlay.data.UnlockMutexRules
import com.tftcompanion.overlay.data.UnlockType
import com.tftcompanion.overlay.engine.EmblemAuditStatus
import com.tftcompanion.overlay.engine.SessionController

/**
 * Bảng Chiến Thuật PRO 4 Tab (100% Offline, < 25ms solve, Zero-Limit Input):
 * - Tab 1: `1. Đầu Trận & Lõi` (Kỳ Ngộ, So sánh 3 Lõi/Tạo Tác/Ánh Sáng, Chọn Nhánh Lõi, 32 Mở Khóa)
 * - Tab 2: `2. Ấn, Đồ & Sân` (Stage/Cấp 4..11/Máu/Chuỗi/Vàng + Ấn/Đồ/Tướng KHÔNG GIỚI HẠN)
 * - Tab 3: `3. Chốt Bài Top 1` (Top 3 Max-EV + Ghim Mini-HUD + Kiểm Toán 6 Lớp + Unlock Board + CraftSolver)
 * - Tab 4: `4. Công Cụ VIP` (Matchup Tracker + Roll Odds Lv1–11 + Bách Khoa 19.2b)
 */
@SuppressLint("ViewConstructor")
class CoachPanelView(
    context: Context,
    private val session: SessionController,
    private val onCollapse: () -> Unit,
    private val onPinMiniHud: (String) -> Unit,
    private val onInputFocusRequested: (Boolean, View?) -> Unit,
    private val onBadgeCountChanged: (Int) -> Unit
) : LinearLayout(context) {

    private val sd = session.bundle.staticData
    private val mb = session.bundle.metaBrain
    private val uiHandler = Handler(Looper.getMainLooper())

    // 2-step reset confirm
    private var confirmResetArmed = false
    private lateinit var resetBtn: TextView
    private val resetDisarmRunnable = Runnable {
        confirmResetArmed = false
        if (::resetBtn.isInitialized) {
            resetBtn.text = "🔄"
            resetBtn.setTextColor(UiStyle.TEXT_SECONDARY)
            resetBtn.background = UiStyle.box(UiStyle.BG_CHIP, UiStyle.dp(context, 8), UiStyle.STROKE_SUBTLE, UiStyle.dp(context, 1))
        }
    }

    // Tab 1 states
    private var compareMode = 0 // 0=Augment, 1=Artifact, 2=Radiant
    private var compareQuery = ""
    private var tab1UnlockFilter = 0 // 0=All, 1=EARLY_STACK, 2=INSTANT_1_ROUND
    private var tab1UnlockQuery = ""

    // Tab 2 states
    private var defaultEmblemKind = EmblemKind.DUMMY
    private var emblemQuery = ""
    private var itemCatTab = ItemCategory.COMPONENT
    private var itemQuery = ""
    private var champQuery = ""
    private var champCostFilter = 0

    // Tab 3 states
    private var showLevel8Preview = false

    // Shared chrome
    private val tabButtons = ArrayList<TextView>()
    private val contentScroll = ScrollView(context)
    private val contentContainer = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(UiStyle.dp(context, 8), UiStyle.dp(context, 6), UiStyle.dp(context, 8), UiStyle.dp(context, 8))
    }
    private val stickyBar = LinearLayout(context)
    private val stickyText = UiStyle.text(context, "", sp = 11f, color = UiStyle.TEXT_PRIMARY, bold = true)
    private val vipRenderer = TabVipRenderer(
        context = context,
        session = session,
        rerender = { renderActiveTab() },
        makeSearchBox = { h, init, cb -> makeSearchBox(h, init, cb) },
        onBadgeUpdated = { updateStickyAndBadge() }
    )

    init {
        orientation = LinearLayout.VERTICAL
        background = UiStyle.box(
            fillColor = UiStyle.BG_GLASS,
            radiusPx = UiStyle.dp(context, 14),
            strokeColor = Color.parseColor("#77FBBF24"),
            strokePx = UiStyle.dp(context, 1.2f)
        )
        isClickable = true
        isFocusable = false

        buildHeader()
        contentScroll.addView(
            contentContainer,
            ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        )
        addView(contentScroll, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        buildStickyBar()

        refreshFromSession()
    }

    fun refreshFromSession() {
        vipRenderer.syncLevelFromSession()
        updateStickyAndBadge()
        updateTabHeaderStyles()
        renderActiveTab()
    }

    private fun releaseFocus() {
        clearFocus()
        onInputFocusRequested(false, null)
    }

    private fun buildHeader() {
        val header = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(UiStyle.dp(context, 5), UiStyle.dp(context, 5), UiStyle.dp(context, 5), UiStyle.dp(context, 5))
            background = UiStyle.box(UiStyle.BG_HEADER, UiStyle.dp(context, 13))
        }
        SessionController.TAB_TITLES.forEachIndexed { idx, lbl ->
            val btn = UiStyle.chip(
                context, lbl, selected = idx == session.activeTab,
                activeBg = Color.parseColor("#44F59E0B"), activeStroke = UiStyle.GOLD,
                sp = 9.5f, hPadDp = 3, vPadDp = 5
            ) {
                releaseFocus()
                session.activeTab = idx
                if (idx == 3) vipRenderer.syncLevelFromSession()
                updateTabHeaderStyles()
                renderActiveTab()
                contentScroll.scrollTo(0, 0)
            }
            tabButtons.add(btn)
            header.addView(btn, LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = UiStyle.dp(context, 3)
            })
        }

        resetBtn = UiStyle.chip(context, "🔄", false, sp = 10f, hPadDp = 7, vPadDp = 5) {
            releaseFocus()
            handleResetClick()
        }
        header.addView(resetBtn, UiStyle.lpWrap(endDp = 3, ctx = context))

        val closeBtn = UiStyle.chip(context, "✕", false, sp = 10.5f, hPadDp = 8, vPadDp = 5) {
            releaseFocus()
            onCollapse()
        }
        header.addView(closeBtn)

        addView(header, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
    }

    private fun handleResetClick() {
        if (!confirmResetArmed) {
            confirmResetArmed = true
            resetBtn.text = "Xác nhận?"
            resetBtn.setTextColor(UiStyle.ORANGE)
            resetBtn.background = UiStyle.box(UiStyle.BG_GOLD_SOFT, UiStyle.dp(context, 8), UiStyle.ORANGE, UiStyle.dp(context, 1.3f))
            uiHandler.removeCallbacks(resetDisarmRunnable)
            uiHandler.postDelayed(resetDisarmRunnable, 2500L)
        } else {
            uiHandler.removeCallbacks(resetDisarmRunnable)
            confirmResetArmed = false
            resetBtn.text = "🔄"
            resetBtn.setTextColor(UiStyle.TEXT_SECONDARY)
            resetBtn.background = UiStyle.box(UiStyle.BG_CHIP, UiStyle.dp(context, 8), UiStyle.STROKE_SUBTLE, UiStyle.dp(context, 1))
            session.resetMatch()
            compareQuery = ""
            emblemQuery = ""
            itemQuery = ""
            champQuery = ""
            tab1UnlockQuery = ""
            showLevel8Preview = false
            refreshFromSession()
        }
    }

    private fun updateTabHeaderStyles() {
        tabButtons.forEachIndexed { idx, tv ->
            val sel = idx == session.activeTab
            tv.setTextColor(if (sel) UiStyle.GOLD else UiStyle.TEXT_SECONDARY)
            tv.paint.isFakeBoldText = sel
            tv.background = UiStyle.box(
                fillColor = if (sel) Color.parseColor("#44F59E0B") else UiStyle.BG_CHIP,
                radiusPx = UiStyle.dp(context, 8),
                strokeColor = if (sel) UiStyle.GOLD else UiStyle.STROKE_SUBTLE,
                strokePx = UiStyle.dp(context, if (sel) 1.5f else 1f)
            )
        }
    }

    private fun buildStickyBar() {
        stickyBar.apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(UiStyle.dp(context, 10), UiStyle.dp(context, 6), UiStyle.dp(context, 10), UiStyle.dp(context, 6))
            background = UiStyle.box(Color.parseColor("#F2112240"), UiStyle.dp(context, 10), UiStyle.GOLD, UiStyle.dp(context, 1.2f))
            setOnClickListener {
                releaseFocus()
                session.activeTab = 2
                updateTabHeaderStyles()
                renderActiveTab()
                contentScroll.scrollTo(0, 0)
            }
        }
        stickyBar.addView(stickyText, LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        stickyBar.addView(
            UiStyle.text(context, "Xem Chốt Bài →", 10.5f, UiStyle.GOLD, bold = true),
            LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                marginStart = UiStyle.dp(context, 8)
            }
        )
        addView(stickyBar, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            setMargins(UiStyle.dp(context, 6), 0, UiStyle.dp(context, 6), UiStyle.dp(context, 6))
        })
    }

    private fun updateStickyAndBadge() {
        val top = session.topResults.firstOrNull()
        stickyText.text = if (top != null) {
            val branchSuffix = if (session.state.hasTraitLadder && session.state.traitLadderBranch != null) {
                " / ${session.state.traitLadderBranch!!.shortVi}"
            } else ""
            "🎯 #1: ${top.spec.nameVi}$branchSuffix (${top.spec.playstyle.labelVi} • ${top.matchPercent}%)"
        } else "Đang tính toán..."
        onBadgeCountChanged(session.badgeCount())
    }

    private fun renderActiveTab() {
        contentContainer.removeAllViews()
        // Sticky bar visible on BOTH Tab 1 and Tab 2!
        stickyBar.visibility = if (session.activeTab == 0 || session.activeTab == 1) View.VISIBLE else View.GONE
        when (session.activeTab) {
            0 -> renderTab1OpenAndAugments()
            1 -> renderTab2Resources()
            2 -> renderTab3Result()
            else -> vipRenderer.renderInto(contentContainer)
        }
    }

    // ==================== TAB 1: ĐẦU TRẬN & LÕI ====================
    private fun renderTab1OpenAndAugments() {
        val st = session.state

        // Block A: Opening Encounter
        val encCard = UiStyle.card(context).apply {
            addView(UiStyle.text(context, "A. Kỳ Ngộ Đầu Trận (Opening Encounter)", 11f, UiStyle.GOLD, bold = true))
            val chips = mb.openEncounters.map { enc ->
                UiStyle.chip(
                    context, enc.labelVi, st.encounterId == enc.id,
                    UiStyle.BG_PURPLE_SOFT, UiStyle.PURPLE, 9.5f, 3, 4
                ) {
                    session.updateState { cur ->
                        cur.copy(
                            encounterId = enc.id,
                            extraSlot = if (enc.id == "crown_slot") true else cur.extraSlot
                        )
                    }
                    refreshFromSession()
                }
            }
            addView(UiStyle.buildChipFlow(context, chips, columns = 4, gapDp = 3), UiStyle.lpMatchWrap(3, 2, context))
            mb.encountersById[st.encounterId]?.hintVi?.let { hint ->
                addView(UiStyle.text(context, "ℹ $hint", 9.8f, if (st.encounterId == "reroll_sub") UiStyle.ORANGE else UiStyle.CYAN))
            }
        }
        contentContainer.addView(encCard, UiStyle.lpMatchWrap(0, 6, context))

        // Block B: 3-Mode Comparator (Augment | Artifact | Radiant) — FULL untruncated descriptions!
        val cmpCard = UiStyle.card(context, UiStyle.BG_CARD, UiStyle.GOLD).apply {
            addView(UiStyle.text(context, "B. So Sánh 3 Lựa Chọn (Chọn thứ 4 tự thay #3 • Full mô tả)", 11f, UiStyle.GOLD, bold = true))
            val modeRow = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
            listOf("Lõi Nâng Cấp", "Tạo Tác", "Đồ Ánh Sáng").forEachIndexed { idx, lbl ->
                modeRow.addView(
                    UiStyle.chip(context, lbl, compareMode == idx, UiStyle.BG_CHIP_ACTIVE, UiStyle.GOLD, 10f, 4, 4) {
                        compareMode = idx; compareQuery = ""; renderActiveTab()
                    },
                    LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                        if (idx > 0) marginStart = UiStyle.dp(context, 4)
                    }
                )
            }
            addView(modeRow, UiStyle.lpMatchWrap(3, 4, context))

            when (compareMode) {
                0 -> renderAugmentComparator(this)
                1 -> renderItemComparator(this, ItemCategory.ARTIFACT, session.compareArtifactIds)
                else -> renderItemComparator(this, ItemCategory.RADIANT, session.compareRadiantIds)
            }
        }
        contentContainer.addView(cmpCard, UiStyle.lpMatchWrap(0, 6, context))

        // Block C: Special Rule-Changing Augments & Owned Augments (up to 4)
        val specialCard = UiStyle.card(context).apply {
            addView(UiStyle.text(context, "C. Lõi Đang Sở Hữu (${st.augmentIds.size}/4) & Chọn Nhánh", 11f, UiStyle.GOLD, bold = true))
            if (st.augmentIds.isEmpty()) {
                addView(UiStyle.text(context, "Chưa chốt lõi nào — dùng nút \"✅ Chốt lõi này\" ở Khối B.", 9.8f, UiStyle.TEXT_MUTED))
            } else {
                st.augmentIds.forEach { aid ->
                    val info = sd.augmentsById[aid] ?: return@forEach
                    val row = LinearLayout(context).apply {
                        orientation = LinearLayout.HORIZONTAL
                        gravity = Gravity.CENTER_VERTICAL
                    }
                    row.addView(UiStyle.text(context, "✓ ${info.nameVi} (${info.tier.labelVi})", 10.2f, UiStyle.GREEN, bold = true), LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                    row.addView(UiStyle.chip(context, "×", false, sp = 10f, hPadDp = 7, vPadDp = 2) {
                        session.updateState { it.copy(augmentIds = it.augmentIds.filterNot { id -> id == aid }) }
                        refreshFromSession()
                    })
                    addView(row, UiStyle.lpMatchWrap(2, 1, context))
                }
            }

            if (st.hasTraitLadder) {
                val rec = com.tftcompanion.overlay.engine.MaxTraitBoardSolver.recommendTraitLadderBranch(st)
                val branchBox = UiStyle.card(context, UiStyle.BG_GOLD_SOFT, UiStyle.GOLD).apply {
                    addView(UiStyle.text(context, "🪜 Chọn Nhánh Thứ Hạng Tộc Hệ (★ = Khuyên dùng):", 10.2f, UiStyle.GOLD, bold = true))
                    TraitLadderBranch.entries.forEach { br ->
                        val isRec = br == rec
                        val sel = (st.traitLadderBranch ?: rec) == br
                        val label = "${if (isRec) "★ " else ""}[${br.shortVi}] ${br.titleVi}"
                        addView(
                            UiStyle.chip(context, label, sel, UiStyle.BG_CHIP_ACTIVE, UiStyle.GOLD, 9.6f, 6, 4) {
                                session.updateState { it.copy(traitLadderBranch = br) }
                                refreshFromSession()
                            },
                            UiStyle.lpMatchWrap(2, 1, context)
                        )
                    }
                }
                addView(branchBox, UiStyle.lpMatchWrap(4, 2, context))
            }

            st.activePrismaticTourId?.let { ptId ->
                val q = mb.prismaticTourQuests.firstOrNull { ptId.startsWith(it.augmentPrefix) }
                if (q != null) {
                    val qBox = UiStyle.card(context, UiStyle.BG_PURPLE_SOFT, UiStyle.PURPLE).apply {
                        addView(UiStyle.text(context, "💎 Tiến độ ${q.nameVi}", 10.2f, UiStyle.PURPLE, bold = true))
                        addView(UiStyle.text(context, q.requirementsVi, 9.6f, UiStyle.TEXT_PRIMARY))
                        addView(UiStyle.text(context, "Mẹo: ${q.tipVi}", 9.4f, UiStyle.CYAN))
                    }
                    addView(qBox, UiStyle.lpMatchWrap(4, 2, context))
                }
            }

            if (st.hasNo3Star) {
                addView(UiStyle.text(context, "⚠️ Ưu Đãi Nhân Bản đang bật: CẤM lên 3★ → Solver tự động đẩy khỏi Reroll!", 9.8f, UiStyle.ORANGE, bold = true), UiStyle.lpMatchWrap(3, 0, context))
            }
        }
        contentContainer.addView(specialCard, UiStyle.lpMatchWrap(0, 6, context))

        // Block D: Quick Unlock Whitelist (32 champs + Akali mutex + dilution warning)
        val unlockCard = UiStyle.card(context).apply {
            addView(UiStyle.text(context, "D. Tướng Khóa Đã Mở (${st.unlockedChampIds.size}/32) — Chưa tick = CHƯA MỞ", 11f, UiStyle.ORANGE, bold = true))
            val highUnlocked = st.unlockedChampIds.count { cid ->
                val c = sd.champsById[cid]
                c != null && c.cost in 4..5
            }
            if (highUnlocked >= 3) {
                addView(
                    UiStyle.text(context, "⚠️ Mở nhiều tướng 4–5g không dùng sẽ làm loãng tỉ lệ ra bài chính trong shop!", 9.6f, UiStyle.ORANGE, bold = true),
                    UiStyle.lpMatchWrap(2, 2, context)
                )
            }
            val filterRow = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
            listOf(0 to "Tất cả", 1 to "🔒 Tích sớm", 2 to "⚡ Mở 1 vòng").forEachIndexed { idx, (code, lbl) ->
                filterRow.addView(
                    UiStyle.chip(context, lbl, tab1UnlockFilter == code, UiStyle.BG_CHIP_ACTIVE, UiStyle.CYAN, 9.5f, 3, 3) {
                        tab1UnlockFilter = code; renderActiveTab()
                    },
                    LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                        if (idx > 0) marginStart = UiStyle.dp(context, 3)
                    }
                )
            }
            addView(filterRow, UiStyle.lpMatchWrap(2, 4, context))
            val gridHost = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
            val renderUnlockGrid = {
                gridHost.removeAllViews()
                val qNorm = TextNorm.normalizeVi(tab1UnlockQuery)
                val chips = sd.unlockables.filter { ch ->
                    val fOk = when (tab1UnlockFilter) {
                        1 -> ch.unlockType == UnlockType.EARLY_STACK
                        2 -> ch.unlockType == UnlockType.INSTANT_1_ROUND
                        else -> true
                    }
                    fOk && (qNorm.isEmpty() || TextNorm.normalizeVi(ch.nameVi).contains(qNorm) || TextNorm.normalizeVi(ch.nameEn).contains(qNorm))
                }.sortedWith(compareBy({ it.unlockType != UnlockType.EARLY_STACK }, { it.cost }, { it.nameVi }))
                    .map { ch ->
                        val unlocked = ch.apiName in st.unlockedChampIds
                        val excluded = UnlockMutexRules.isMutuallyExcluded(st.unlockedChampIds, ch.apiName)
                        val lbl = when {
                            excluded -> "✕ ${ch.nameVi}"
                            unlocked -> "✓ ${ch.nameVi}"
                            ch.unlockType == UnlockType.EARLY_STACK -> "🔒 ${ch.nameVi}"
                            else -> "⚡ ${ch.nameVi}"
                        }
                        UiStyle.chip(
                            context, lbl, selected = unlocked,
                            activeBg = UiStyle.BG_GREEN_SOFT,
                            activeStroke = if (excluded) UiStyle.RED else if (unlocked) UiStyle.GREEN else UiStyle.ORANGE,
                            sp = 9.2f, hPadDp = 2, vPadDp = 4
                        ) {
                            if (!excluded) {
                                session.toggleUnlock(ch.apiName)
                                refreshFromSession()
                            }
                        }.apply {
                            if (excluded) setTextColor(UiStyle.RED)
                        }
                    }
                gridHost.addView(UiStyle.buildChipFlow(context, chips, columns = 4, gapDp = 3))
            }
            addView(makeSearchBox("Tìm tướng khóa (vd: akali, alune, thresh)...", tab1UnlockQuery) { q ->
                tab1UnlockQuery = q; renderUnlockGrid()
            }, UiStyle.lpMatchWrap(0, 4, context))
            renderUnlockGrid()
            addView(gridHost)
        }
        contentContainer.addView(unlockCard, UiStyle.lpMatchWrap(0, 4, context))
    }

    private fun renderAugmentComparator(parent: LinearLayout) {
        if (session.compareAugmentIds.isNotEmpty()) {
            val ranked = session.solver.compareAugments(session.compareAugmentIds, session.state)
            ranked.forEachIndexed { idx, r ->
                val bonusSign = if (r.contextBonus >= 0) "+${r.contextBonus}" else "${r.contextBonus}"
                val card = UiStyle.card(context, UiStyle.BG_CARD_ALT, UiStyle.gradeColor(r.grade)).apply {
                    val top = LinearLayout(context).apply {
                        orientation = LinearLayout.HORIZONTAL
                        gravity = Gravity.CENTER_VERTICAL
                    }
                    top.addView(
                        UiStyle.text(context, "#${idx + 1} [${r.grade}] ${r.nameVi} (${r.baseScore} $bonusSign = ${r.score})", 10.2f, UiStyle.gradeColor(r.grade), bold = true),
                        LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                    )
                    top.addView(UiStyle.chip(context, "×", false, sp = 9.5f, hPadDp = 6, vPadDp = 2) {
                        session.compareAugmentIds.remove(r.apiName); renderActiveTab()
                    })
                    addView(top)
                    if (r.descFullVi.isNotBlank()) {
                        addView(UiStyle.text(context, r.descFullVi, 9.5f, UiStyle.TEXT_PRIMARY), UiStyle.lpMatchWrap(2, 1, context))
                    }
                    addView(UiStyle.text(context, "💡 ${r.reasonVi}", 9.3f, UiStyle.TEXT_SECONDARY))
                    addView(
                        UiStyle.chip(context, "✅ Chốt lõi này", true, UiStyle.BG_GREEN_SOFT, UiStyle.GREEN, 9.8f, 8, 3) {
                            session.commitCompareAugment(r.apiName)
                            refreshFromSession()
                        },
                        UiStyle.lpMatchWrap(3, 0, context)
                    )
                }
                parent.addView(card, UiStyle.lpMatchWrap(0, 4, context))
            }
        }
        val listHost = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        val renderList = {
            listHost.removeAllViews()
            val qNorm = TextNorm.normalizeVi(compareQuery)
            val pool = sd.augments.filter {
                qNorm.isEmpty() || TextNorm.normalizeVi(it.nameVi).contains(qNorm) || TextNorm.normalizeVi(it.nameEn).contains(qNorm)
            }.sortedByDescending { mb.augmentRatingsById.containsKey(it.apiName) }.take(12)
            val chips = pool.map { a ->
                val sel = a.apiName in session.compareAugmentIds
                val tierCol = when (a.tier) {
                    AugmentTier.PRISMATIC -> UiStyle.PURPLE; AugmentTier.GOLD -> UiStyle.GOLD; AugmentTier.SILVER -> UiStyle.TEXT_SECONDARY
                }
                UiStyle.chip(context, (if (sel) "✓ " else "") + a.nameVi, sel, UiStyle.BG_GOLD_SOFT, tierCol, 9.5f, 4, 4) {
                    session.addCompareChoice(session.compareAugmentIds, a.apiName)
                    renderActiveTab()
                }
            }
            listHost.addView(UiStyle.buildChipFlow(context, chips, columns = 2, gapDp = 3))
        }
        parent.addView(makeSearchBox("Tìm Lõi không dấu (vd: thu hang, tang von, prismatic)...", compareQuery) { q ->
            compareQuery = q; renderList()
        }, UiStyle.lpMatchWrap(0, 4, context))
        renderList()
        parent.addView(listHost)
    }

    private fun renderItemComparator(parent: LinearLayout, category: ItemCategory, selectedIds: MutableList<String>) {
        if (selectedIds.isNotEmpty()) {
            val ranked = session.solver.compareSpecialItems(selectedIds, session.state, session.topResults.firstOrNull())
            ranked.forEachIndexed { idx, r ->
                val card = UiStyle.card(context, UiStyle.BG_CARD_ALT, UiStyle.gradeColor(r.grade)).apply {
                    val top = LinearLayout(context).apply {
                        orientation = LinearLayout.HORIZONTAL
                        gravity = Gravity.CENTER_VERTICAL
                    }
                    top.addView(UiStyle.text(context, "#${idx + 1} [${r.grade}] ${r.nameVi} (${r.score}/100)", 10.2f, UiStyle.gradeColor(r.grade), bold = true), LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                    top.addView(UiStyle.chip(context, "×", false, sp = 9.5f, hPadDp = 6, vPadDp = 2) {
                        selectedIds.remove(r.apiName); renderActiveTab()
                    })
                    addView(top)
                    addView(UiStyle.text(context, "Tướng cầm mạnh nhất: ${r.bestHolderVi} • ${r.reasonVi}", 9.5f, UiStyle.TEXT_PRIMARY))
                    addView(
                        UiStyle.chip(context, "✅ Chốt vào kho đồ (Tab 2)", true, UiStyle.BG_GREEN_SOFT, UiStyle.GREEN, 9.8f, 8, 3) {
                            session.commitCompareItem(r.apiName, selectedIds)
                            refreshFromSession()
                        },
                        UiStyle.lpMatchWrap(3, 0, context)
                    )
                }
                parent.addView(card, UiStyle.lpMatchWrap(0, 4, context))
            }
        }
        val host = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
        val renderList = {
            host.removeAllViews()
            val qNorm = TextNorm.normalizeVi(compareQuery)
            val chips = sd.items.filter {
                it.category == category && (qNorm.isEmpty() || TextNorm.normalizeVi(it.nameVi).contains(qNorm) || TextNorm.normalizeVi(it.nameEn).contains(qNorm))
            }.take(24).map { it ->
                val sel = it.apiName in selectedIds
                UiStyle.chip(context, (if (sel) "✓ " else "") + it.nameVi, sel, UiStyle.BG_CYAN_SOFT, UiStyle.CYAN, 9.3f, 3, 4) {
                    session.addCompareChoice(selectedIds, it.apiName)
                    renderActiveTab()
                }
            }
            host.addView(UiStyle.buildChipFlow(context, chips, columns = 3, gapDp = 3))
        }
        parent.addView(makeSearchBox("Tìm ${category.labelVi} không dấu...", compareQuery) { q ->
            compareQuery = q; renderList()
        }, UiStyle.lpMatchWrap(0, 4, context))
        renderList()
        parent.addView(host)
    }

    // ==================== TAB 2: ẤN, ĐỒ & SÂN (ZERO-LIMIT) ====================
    private fun renderTab2Resources() {
        val st = session.state

        // Block A: Context (Stage, Level 4..11, HP, Streak, Gold, +1 Slot)
        val ctxCard = UiStyle.card(context).apply {
            addView(UiStyle.text(context, "A. Bối Cảnh (${st.stage} • Cấp ${st.level} • ${st.hpStatus.labelVi})", 11f, UiStyle.GOLD, bold = true))
            addView(horizontalChips(listOf("2-1", "2-5", "3-2", "3-5", "4-2", "5-1", "6-1"), st.stage) { s ->
                session.updateState { it.copy(stage = s) }; refreshFromSession()
            }, UiStyle.lpMatchWrap(2, 3, context))

            val lvChips = (4..11).map { lv ->
                UiStyle.chip(context, "C$lv", st.level == lv, UiStyle.BG_CHIP_ACTIVE, UiStyle.GOLD, 9.5f, 2, 3) {
                    session.updateState { it.copy(level = lv) }; refreshFromSession()
                }
            }
            addView(UiStyle.buildChipFlow(context, lvChips, columns = 8, gapDp = 2), UiStyle.lpMatchWrap(0, 3, context))

            val hpRow = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
            HpStatus.entries.forEachIndexed { idx, hp ->
                hpRow.addView(
                    UiStyle.chip(context, hp.labelVi, st.hpStatus == hp, if (hp == HpStatus.LOW) UiStyle.BG_RED_SOFT else UiStyle.BG_CHIP_ACTIVE, if (hp == HpStatus.LOW) UiStyle.RED else UiStyle.GOLD, 9.5f, 3, 3) {
                        session.updateState { it.copy(hpStatus = hp) }; refreshFromSession()
                    },
                    LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { if (idx > 0) marginStart = UiStyle.dp(context, 3) }
                )
            }
            addView(hpRow, UiStyle.lpMatchWrap(0, 3, context))

            val sgRow = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
            StreakType.entries.forEach { s ->
                sgRow.addView(
                    UiStyle.chip(context, s.labelVi, st.streak == s, UiStyle.BG_CHIP_ACTIVE, UiStyle.CYAN, 9.2f, 2, 3) {
                        session.updateState { it.copy(streak = s) }; refreshFromSession()
                    },
                    LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = UiStyle.dp(context, 2) }
                )
            }
            GoldBucket.entries.forEach { g ->
                sgRow.addView(
                    UiStyle.chip(context, g.labelVi, st.goldBucket == g, UiStyle.BG_GOLD_SOFT, UiStyle.GOLD, 9.2f, 2, 3) {
                        session.updateState { it.copy(goldBucket = g, econRich = g == GoldBucket.HIGH_GT50) }; refreshFromSession()
                    },
                    LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = UiStyle.dp(context, 2) }
                )
            }
            addView(sgRow, UiStyle.lpMatchWrap(0, 3, context))

            addView(
                UiStyle.chip(context, "+1 Slot (Vương Miện Chiến Thuật)", st.extraSlot, UiStyle.BG_PURPLE_SOFT, UiStyle.PURPLE, 9.8f, 6, 3) {
                    session.updateState { it.copy(extraSlot = !it.extraSlot) }; refreshFromSession()
                }
            )
        }
        contentContainer.addView(ctxCard, UiStyle.lpMatchWrap(0, 6, context))

        // Block B: Unlimited Emblems (chip tap = ALWAYS +1; summary tag has toggle Đá<->Rời, −, ×)
        val embCard = UiStyle.card(context).apply {
            addView(UiStyle.text(context, "B. Ấn (${st.emblems.sumOf { it.count }}) — Không giới hạn • Chạm chip luôn +1", 11f, UiStyle.GOLD, bold = true))
            val kindRow = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
            kindRow.addView(UiStyle.chip(context, "Mặc định: Ấn Đá", defaultEmblemKind == EmblemKind.DUMMY, UiStyle.BG_CHIP_ACTIVE, UiStyle.CYAN, 9.8f) {
                defaultEmblemKind = EmblemKind.DUMMY; renderActiveTab()
            }, LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = UiStyle.dp(context, 4) })
            kindRow.addView(UiStyle.chip(context, "Mặc định: Ấn Rời", defaultEmblemKind == EmblemKind.LOOSE, UiStyle.BG_GOLD_SOFT, UiStyle.GOLD, 9.8f) {
                defaultEmblemKind = EmblemKind.LOOSE; renderActiveTab()
            }, LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            addView(kindRow, UiStyle.lpMatchWrap(3, 3, context))

            if (st.emblems.isNotEmpty()) {
                val strip = HorizontalScrollView(context).apply { isHorizontalScrollBarEnabled = false }
                val row = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
                st.emblems.forEach { emb ->
                    val name = sd.traitsById[emb.traitId]?.nameVi ?: emb.traitId
                    val col = if (emb.kind == EmblemKind.LOOSE) UiStyle.GOLD else UiStyle.CYAN
                    row.addView(makeTagWithControls(
                        label = "$name [${emb.kind.shortVi}] ×${emb.count}",
                        color = col,
                        onLabelClick = {
                            val nk = if (emb.kind == EmblemKind.DUMMY) EmblemKind.LOOSE else EmblemKind.DUMMY
                            session.updateState { cur ->
                                val list = cur.emblems.map {
                                    if (it.traitId == emb.traitId && it.kind == emb.kind) it.copy(kind = nk) else it
                                }
                                cur.copy(emblems = list)
                            }
                            refreshFromSession()
                        },
                        onMinus = { session.updateState { it.decrementEmblem(emb.traitId, emb.kind) }; refreshFromSession() },
                        onRemove = {
                            session.updateState { it.copy(emblems = it.emblems.filterNot { e -> e.traitId == emb.traitId && e.kind == emb.kind }) }
                            refreshFromSession()
                        }
                    ), UiStyle.lpWrap(endDp = 4, ctx = context))
                }
                strip.addView(row)
                addView(strip, UiStyle.lpMatchWrap(0, 4, context))
            }

            val host = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
            val renderEmbs = {
                host.removeAllViews()
                val qNorm = TextNorm.normalizeVi(emblemQuery)
                val chips = sd.emblems.filter {
                    qNorm.isEmpty() || TextNorm.normalizeVi(it.traitNameVi).contains(qNorm) || TextNorm.normalizeVi(it.traitNameEn).contains(qNorm)
                }.map { e ->
                    val total = st.emblems.filter { it.traitId == e.traitId }.sumOf { it.count }
                    UiStyle.chip(context, e.traitNameVi + if (total > 0) " ×$total" else "", total > 0, UiStyle.BG_GOLD_SOFT, UiStyle.GOLD, 9.5f, 3, 4) {
                        session.addEmblem(e.traitId, defaultEmblemKind)
                        refreshFromSession()
                    }
                }
                host.addView(UiStyle.buildChipFlow(context, chips, columns = 4, gapDp = 3))
            }
            addView(makeSearchBox("Tìm Ấn không dấu...", emblemQuery) { q -> emblemQuery = q; renderEmbs() }, UiStyle.lpMatchWrap(0, 4, context))
            renderEmbs()
            addView(host)
        }
        contentContainer.addView(embCard, UiStyle.lpMatchWrap(0, 6, context))

        // Block C: Unlimited Items (max 9 each, chip tap = ALWAYS +1, tag has − / ×)
        val itemCard = UiStyle.card(context).apply {
            addView(UiStyle.text(context, "C. Trang Bị (${st.itemCounts.values.sum()} món) — Chạm chip luôn +1 (tối đa 9/món)", 11f, UiStyle.CYAN, bold = true))
            if (st.itemCounts.isNotEmpty()) {
                val strip = HorizontalScrollView(context).apply { isHorizontalScrollBarEnabled = false }
                val row = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
                st.itemCounts.entries.forEach { (iid, cnt) ->
                    val name = sd.itemsById[iid]?.nameVi ?: iid
                    row.addView(makeTagWithControls(
                        label = "$name ×$cnt",
                        color = UiStyle.CYAN,
                        onLabelClick = {},
                        onMinus = { session.updateState { it.decrementItem(iid) }; refreshFromSession() },
                        onRemove = { session.updateState { it.copy(itemCounts = it.itemCounts - iid) }; refreshFromSession() }
                    ), UiStyle.lpWrap(endDp = 4, ctx = context))
                }
                strip.addView(row)
                addView(strip, UiStyle.lpMatchWrap(3, 4, context))
            }
            val catRow = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
            listOf(ItemCategory.COMPONENT to "Mảnh Đồ", ItemCategory.CRAFTED to "Đồ Đã Ghép", ItemCategory.ARTIFACT to "Tạo Tác & Ánh Sáng").forEachIndexed { idx, (cat, lbl) ->
                val sel = itemCatTab == cat || (cat == ItemCategory.ARTIFACT && itemCatTab == ItemCategory.RADIANT)
                catRow.addView(UiStyle.chip(context, lbl, sel, UiStyle.BG_CYAN_SOFT, UiStyle.CYAN, 9.5f, 3, 4) {
                    itemCatTab = cat; renderActiveTab()
                }, LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { if (idx > 0) marginStart = UiStyle.dp(context, 3) })
            }
            addView(catRow, UiStyle.lpMatchWrap(2, 4, context))

            val host = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
            val renderItems = {
                host.removeAllViews()
                val qNorm = TextNorm.normalizeVi(itemQuery)
                val chips = sd.items.filter { it ->
                    val catOk = if (itemCatTab == ItemCategory.ARTIFACT) it.category == ItemCategory.ARTIFACT || it.category == ItemCategory.RADIANT else it.category == itemCatTab
                    catOk && (qNorm.isEmpty() || TextNorm.normalizeVi(it.nameVi).contains(qNorm) || TextNorm.normalizeVi(it.nameEn).contains(qNorm))
                }.map { it ->
                    val cnt = st.itemCounts[it.apiName] ?: 0
                    UiStyle.chip(context, it.nameVi + if (cnt > 0) " ×$cnt" else "", cnt > 0, UiStyle.BG_CYAN_SOFT, UiStyle.CYAN, 9.3f, 2, 4) {
                        session.addItem(it.apiName)
                        refreshFromSession()
                    }
                }
                host.addView(UiStyle.buildChipFlow(context, chips, columns = 3, gapDp = 3))
            }
            addView(makeSearchBox("Tìm mảnh/đồ không dấu...", itemQuery) { q -> itemQuery = q; renderItems() }, UiStyle.lpMatchWrap(0, 4, context))
            renderItems()
            addView(host)
        }
        contentContainer.addView(itemCard, UiStyle.lpMatchWrap(0, 6, context))

        // Block D: Unlimited Owned Champions (tap upgrades 1★->2★->3★, stays 3★; tags have − / ×)
        val champCard = UiStyle.card(context).apply {
            addView(UiStyle.text(context, "D. Tướng Đang Có (${st.ownedChamps.size}) — Chạm: 1★→2★→3★ (giữ 3★)", 11f, UiStyle.GREEN, bold = true))
            if (st.ownedChamps.isNotEmpty()) {
                val strip = HorizontalScrollView(context).apply { isHorizontalScrollBarEnabled = false }
                val row = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
                st.ownedChamps.entries.forEach { (cid, stars) ->
                    val name = sd.champsById[cid]?.nameVi ?: cid
                    row.addView(makeTagWithControls(
                        label = "$name ${"★".repeat(stars)}",
                        color = UiStyle.GOLD,
                        onLabelClick = {},
                        onMinus = { session.updateState { it.downgradeChamp(cid) }; refreshFromSession() },
                        onRemove = { session.updateState { it.copy(ownedChamps = it.ownedChamps - cid) }; refreshFromSession() }
                    ), UiStyle.lpWrap(endDp = 4, ctx = context))
                }
                strip.addView(row)
                addView(strip, UiStyle.lpMatchWrap(3, 4, context))
            }
            val costRow = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
            listOf(0 to "Tất cả", 1 to "1g", 2 to "2g", 3 to "3g", 4 to "4g", 5 to "5g", 7 to "7g").forEachIndexed { idx, (c, lbl) ->
                costRow.addView(UiStyle.chip(context, lbl, champCostFilter == c, UiStyle.BG_CHIP_ACTIVE, UiStyle.costColor(c), 9.2f, 2, 3) {
                    champCostFilter = c; renderActiveTab()
                }, LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { if (idx > 0) marginStart = UiStyle.dp(context, 2) })
            }
            addView(costRow, UiStyle.lpMatchWrap(2, 4, context))

            val host = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
            val renderChamps = {
                host.removeAllViews()
                val qNorm = TextNorm.normalizeVi(champQuery)
                val chips = sd.champions.filter { ch ->
                    (champCostFilter == 0 || ch.cost == champCostFilter) &&
                        (qNorm.isEmpty() || TextNorm.normalizeVi(ch.nameVi).contains(qNorm) || TextNorm.normalizeVi(ch.nameEn).contains(qNorm))
                }.map { ch ->
                    val stars = st.ownedChamps[ch.apiName] ?: 0
                    UiStyle.chip(
                        context, ch.nameVi + if (stars > 0) " ${"★".repeat(stars)}" else "",
                        stars > 0, UiStyle.BG_GOLD_SOFT, UiStyle.costColor(ch.cost), 9.2f, 2, 4
                    ) {
                        session.updateState { it.upgradeChamp(ch.apiName) }
                        refreshFromSession()
                    }.apply { setTextColor(if (stars > 0) UiStyle.GOLD else UiStyle.costColor(ch.cost)) }
                }
                host.addView(UiStyle.buildChipFlow(context, chips, columns = 4, gapDp = 3))
            }
            addView(makeSearchBox("Tìm tướng không dấu...", champQuery) { q -> champQuery = q; renderChamps() }, UiStyle.lpMatchWrap(0, 4, context))
            renderChamps()
            addView(host)
        }
        contentContainer.addView(champCard, UiStyle.lpMatchWrap(0, 4, context))
    }

    // ==================== TAB 3: CHỐT BÀI TOP 1 ====================
    private fun renderTab3Result() {
        val results = session.topResults
        if (results.isEmpty()) {
            contentContainer.addView(UiStyle.text(context, "Chưa có kết quả.", 12f, UiStyle.TEXT_MUTED))
            return
        }
        val st = session.state

        // Top 3 Max-EV Cards + 📌 Ghim Mini-HUD
        val topRow = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        results.forEachIndexed { idx, res ->
            val sel = idx == session.selectedCompIdx
            val card = UiStyle.card(
                context,
                fill = if (sel) Color.parseColor("#442563EB") else UiStyle.BG_CARD,
                stroke = if (sel) UiStyle.GOLD else UiStyle.STROKE_SUBTLE
            ).apply {
                addView(UiStyle.text(context, "#${idx + 1} [${res.spec.tier}] ${res.spec.playstyle.labelVi}", 9.5f, UiStyle.gradeColor(res.spec.tier), bold = true))
                addView(UiStyle.text(context, res.spec.nameVi, 10f, UiStyle.TEXT_PRIMARY, bold = true))
                addView(UiStyle.text(context, "${res.reasonTagVi} • EV ${res.score.total.toInt()}", 9f, UiStyle.GREEN))
                addView(
                    UiStyle.chip(context, "📌 Ghim", session.pinnedCompId == res.spec.id, UiStyle.BG_GOLD_SOFT, UiStyle.GOLD, 9f, 5, 2) {
                        onPinMiniHud(res.spec.id)
                    },
                    UiStyle.lpMatchWrap(3, 0, context)
                )
                setOnClickListener {
                    session.selectedCompIdx = idx; showLevel8Preview = false; renderActiveTab()
                }
            }
            topRow.addView(card, LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f).apply {
                if (idx > 0) marginStart = UiStyle.dp(context, 4)
            })
        }
        contentContainer.addView(topRow, UiStyle.lpMatchWrap(0, 6, context))

        val solved = results[session.selectedCompIdx]
        val audit = solved.audit
        val spec = solved.spec

        if (st.hpStatus == HpStatus.LOW) {
            contentContainer.addView(UiStyle.card(context, UiStyle.BG_RED_SOFT, UiStyle.RED).apply {
                addView(UiStyle.text(context, "🚨 KẾ HOẠCH CỨU TOP 4 (MÁU <35)", 11f, UiStyle.RED, bold = true))
                addView(UiStyle.text(context, spec.stageGuides.lowHpPivot, 10.2f, UiStyle.TEXT_PRIMARY))
            }, UiStyle.lpMatchWrap(0, 6, context))
        }

        // Khối 1: Clean Final Board
        contentContainer.addView(UiStyle.card(context).apply {
            val h = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
            val title = if (showLevel8Preview && spec.targetLevel >= 9) "1. Bàn Giữ Máu Cấp 8 (${spec.level8Board.size} tướng)"
            else "1. Bàn Đích Sạch Cấp ${spec.targetLevel} (${audit.totalSlotsUsed}/${audit.targetSlots} slot)"
            h.addView(UiStyle.text(context, title, 11f, UiStyle.GOLD, bold = true), LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            if (spec.targetLevel >= 9) {
                h.addView(UiStyle.chip(context, if (showLevel8Preview) "Xem Bàn ${spec.targetLevel}" else "Bàn Giữ Máu 8", showLevel8Preview, UiStyle.BG_CYAN_SOFT, UiStyle.CYAN, 9.2f, 5, 2) {
                    showLevel8Preview = !showLevel8Preview; renderActiveTab()
                })
            }
            addView(h, UiStyle.lpMatchWrap(0, 3, context))
            if (showLevel8Preview && spec.targetLevel >= 9) {
                spec.level8Board.forEachIndexed { i, cid ->
                    val ch = sd.champsById[cid] ?: return@forEachIndexed
                    val own = st.ownedChamps[cid] ?: 0
                    addView(UiStyle.text(context, "${i + 1}. ${ch.nameVi} (${ch.cost}g) · ${ch.traitsVi.joinToString(" · ")}${if (own > 0) " [Có ${"★".repeat(own)}]" else ""}", 10f, if (own > 0) UiStyle.GREEN else UiStyle.TEXT_PRIMARY))
                }
            } else {
                audit.finalBoard.forEachIndexed { i, u ->
                    val stars = if (u.ownedStars > 0) " [Có ${"★".repeat(u.ownedStars)}]" else ""
                    val slotTag = if (u.champion.slotSize > 1) " [${u.champion.slotSize} Slot]" else ""
                    val uTag = when {
                        u.needsEarlyStack -> " [Cần tích sớm!]"
                        u.needsInstantUnlock -> " [Mở 1 vòng]"
                        else -> ""
                    }
                    val col = when {
                        u.needsEarlyStack -> UiStyle.RED; u.ownedStars > 0 -> UiStyle.GREEN; u.needsInstantUnlock -> UiStyle.ORANGE; else -> UiStyle.TEXT_PRIMARY
                    }
                    addView(UiStyle.text(context, "${i + 1}. ${u.champion.nameVi} (${u.champion.cost}g)$slotTag [${u.champion.traitsVi.joinToString(" · ")}] — ${roleVi(u.role)}$stars$uTag", 10.2f, col))
                }
            }
        }, UiStyle.lpMatchWrap(0, 6, context))

        // Khối 2: Live Trait Math & Emblem Audit
        contentContainer.addView(UiStyle.card(context).apply {
            addView(UiStyle.text(context, "2. Kiểm Toán Hệ & Ấn (Live Math)", 11f, UiStyle.GOLD, bold = true))
            val regText = audit.regularTraits.filter { it.isActive || it.count >= 2 }.joinToString(" • ") {
                val starNote = if (it.countsByStarLevel) "★" else ""
                "${if (it.isActive) "✓" else "◦"} ${it.nameVi} ${it.count}$starNote${if (it.activeBreakpoint > 0) "/${it.activeBreakpoint}" else ""}"
            }
            addView(UiStyle.text(context, "Hệ Thường (${audit.regularTraits.count { it.isActive }} kích hoạt): ${regText.ifBlank { "—" }}", 9.8f, UiStyle.CYAN))
            if (audit.uniqueTraits.isNotEmpty()) {
                addView(UiStyle.text(context, "Hệ Độc Nhất (không tính Jazz/Smeech/Thứ Hạng): ${audit.uniqueTraits.joinToString(" · ") { it.nameVi }}", 9.3f, UiStyle.TEXT_MUTED))
            }
            audit.swapMessages.forEach { addView(UiStyle.text(context, it, 9.8f, UiStyle.CYAN, bold = true)) }
            audit.emblemAudits.forEach { ea ->
                val c = when (ea.status) {
                    EmblemAuditStatus.ACTIVE_OK -> UiStyle.GREEN; EmblemAuditStatus.SWAPPED_TO_FIT -> UiStyle.CYAN; EmblemAuditStatus.SKIPPED_WITH_REASON -> UiStyle.ORANGE
                }
                addView(UiStyle.text(context, ea.reasonVi, 10f, c, bold = true))
            }
        }, UiStyle.lpMatchWrap(0, 6, context))

        // Khối 3: Dynamic Unlock Boards & Stage Roadmap
        contentContainer.addView(UiStyle.card(context).apply {
            addView(UiStyle.text(context, "3. Đội Hình Mở Khóa Động & Lộ Trình (${st.stage})", 11f, UiStyle.GOLD, bold = true))
            audit.smeechUnlockPlan?.let { sm ->
                addView(UiStyle.card(context, UiStyle.BG_GOLD_SOFT, UiStyle.ORANGE).apply {
                    addView(UiStyle.text(context, "⚡ BÀN MỞ KHÓA SMEECH (${sm.totalSlots} slot • ${sm.activeRegularTraitIds.size} Hệ Thường • 0 tướng khóa):", 10f, UiStyle.ORANGE, bold = true))
                    addView(UiStyle.text(context, sm.board.joinToString(" · ") { it.nameVi }, 9.8f, UiStyle.TEXT_PRIMARY, bold = true))
                    addView(UiStyle.text(context, sm.noteVi, 9.4f, UiStyle.TEXT_SECONDARY))
                }, UiStyle.lpMatchWrap(2, 3, context))
            }
            audit.traitLadderPlan?.let { tl ->
                addView(UiStyle.card(context, UiStyle.BG_PURPLE_SOFT, UiStyle.PURPLE).apply {
                    addView(UiStyle.text(context, "🪜 LỘ TRÌNH THỨ HẠNG [${tl.branch.shortVi}]: ${tl.branch.titleVi}", 10f, UiStyle.GOLD, bold = true))
                    addView(UiStyle.text(context, tl.warningNoReward10to12Vi, 9.4f, UiStyle.RED, bold = true))
                    tl.aluneHintVi?.let { addView(UiStyle.text(context, it, 9.5f, UiStyle.ORANGE, bold = true)) }
                    addView(UiStyle.text(context, "• Cấp ${tl.level7Plan.level} (${tl.level7Plan.activeRegularTraitIds.size} hệ): ${tl.level7Plan.board.joinToString(" · ") { it.nameVi }}", 9.4f, UiStyle.TEXT_PRIMARY))
                    addView(UiStyle.text(context, "• Cấp ${tl.level9Plan.level} (${tl.level9Plan.activeRegularTraitIds.size} hệ): ${tl.level9Plan.board.joinToString(" · ") { it.nameVi }}", 9.4f, UiStyle.GREEN))
                    addView(UiStyle.text(context, "• Cấp ${tl.level10Plan.level} (${tl.level10Plan.activeRegularTraitIds.size} hệ): ${tl.level10Plan.board.joinToString(" · ") { it.nameVi }}", 9.4f, UiStyle.CYAN))
                    addView(UiStyle.text(context, tl.branchActionVi, 9.3f, UiStyle.TEXT_SECONDARY))
                }, UiStyle.lpMatchWrap(2, 3, context))
            }
            audit.vladimirSoloTankVi?.let { addView(UiStyle.text(context, it, 9.8f, UiStyle.ORANGE, bold = true), UiStyle.lpMatchWrap(1, 2, context)) }
            audit.guFengXayahHintVi?.let { addView(UiStyle.text(context, it, 9.8f, UiStyle.CYAN, bold = true), UiStyle.lpMatchWrap(1, 2, context)) }

            val curS = st.stage.substringBefore("-").toIntOrNull() ?: 2
            listOf(2 to ("Stage 2" to spec.stageGuides.stage2), 3 to ("Stage 3" to spec.stageGuides.stage3), 4 to ("Stage 4" to spec.stageGuides.stage4), 5 to ("Stage 5+" to spec.stageGuides.stage5))
                .forEach { (n, p) ->
                    val act = n == curS || (n == 5 && curS >= 5)
                    addView(UiStyle.text(context, "${if (act) "▶ " else "• "}${p.first}: ${p.second}", 9.8f, if (act) UiStyle.GREEN else UiStyle.TEXT_SECONDARY, bold = act))
                }
            if (audit.temporaryHolders.isNotEmpty()) {
                addView(UiStyle.text(context, "Tướng đệm bạn đang tick (chỉ bán xả):", 9.8f, UiStyle.ORANGE, bold = true), UiStyle.lpMatchWrap(3, 1, context))
                audit.temporaryHolders.forEach { th -> addView(UiStyle.text(context, "  • ${th.champion.nameVi} ${"★".repeat(th.stars)}: ${th.sellAdviceVi}", 9.4f, UiStyle.TEXT_SECONDARY)) }
            }
        }, UiStyle.lpMatchWrap(0, 6, context))

        // Khối 4: ComponentCraftSolver + BiS + Red Zero-Overlap Warnings
        contentContainer.addView(UiStyle.card(context).apply {
            addView(UiStyle.text(context, "4. Ghép Mảnh Đồ & Cảnh Báo CẤM/NÉ", 11f, UiStyle.GOLD, bold = true))
            val cp = audit.craftPlan
            if (cp.craftNow.isNotEmpty()) {
                addView(UiStyle.text(context, "🔨 Ghép NGAY từ mảnh đang có:", 10f, UiStyle.GREEN, bold = true), UiStyle.lpMatchWrap(2, 1, context))
                cp.craftNow.forEach { s ->
                    addView(UiStyle.text(context, "  • ${s.itemNameVi} (${s.compANameVi} + ${s.compBNameVi}) → ${s.targetUnitNameVi}${if (s.isBis) " [BIS]" else ""}", 9.6f, UiStyle.TEXT_PRIMARY))
                }
            }
            if (cp.leftoverComponents.isNotEmpty() || cp.carouselPick.isNotEmpty()) {
                val leftStr = cp.leftoverComponents.entries.joinToString(", ") { "${it.value}× ${sd.itemsById[it.key]?.nameVi ?: it.key}" }
                if (leftStr.isNotBlank()) addView(UiStyle.text(context, "🎯 Mảnh còn dư: $leftStr", 9.6f, UiStyle.CYAN), UiStyle.lpMatchWrap(2, 0, context))
                if (cp.carouselPick.isNotEmpty()) addView(UiStyle.text(context, "   • Ưu tiên Đi Chợ: ${cp.carouselPick.joinToString(", ")}", 9.4f, UiStyle.GREEN))
                if (cp.carouselAvoid.isNotEmpty()) addView(UiStyle.text(context, "   • TRÁNH nhặt thêm: ${cp.carouselAvoid.joinToString(", ")}", 9.4f, UiStyle.RED))
            }
            audit.looseEmblemAssignments.forEach { addView(UiStyle.text(context, "🏅 $it", 9.8f, UiStyle.CYAN, bold = true), UiStyle.lpMatchWrap(2, 0, context)) }
            audit.hitmakerTipVi?.let { addView(UiStyle.text(context, it, 9.6f, UiStyle.GOLD, bold = true), UiStyle.lpMatchWrap(2, 0, context)) }
            addView(UiStyle.text(context, "⚔️ Bộ 3 món BIS:", 10f, UiStyle.GOLD, bold = true), UiStyle.lpMatchWrap(3, 1, context))
            audit.unitItemPlans.forEach { plan ->
                val txt = plan.items.joinToString(" · ") { if (it.owned) "✅ ${it.nameVi}" else if (it.craftable) "🔧 ${it.nameVi}" else it.nameVi }
                addView(UiStyle.text(context, "• ${plan.unitNameVi} (${roleVi(plan.role)}): $txt", 9.7f, UiStyle.TEXT_PRIMARY))
            }
            if (audit.forbiddenWarnings.isNotEmpty()) {
                addView(UiStyle.card(context, UiStyle.BG_RED_SOFT, UiStyle.RED).apply {
                    addView(UiStyle.text(context, "🚫 CẤM / NÉ (Zero-Overlap Audit):", 10f, UiStyle.RED, bold = true))
                    audit.forbiddenWarnings.forEach { addView(UiStyle.text(context, "• $it", 9.5f, UiStyle.TEXT_PRIMARY)) }
                }, UiStyle.lpMatchWrap(4, 0, context))
            }
        }, UiStyle.lpMatchWrap(0, 6, context))

        // Khối 5: Positioning
        contentContainer.addView(UiStyle.card(context).apply {
            addView(UiStyle.text(context, "5. Xếp Bài Sống Còn", 11f, UiStyle.GOLD, bold = true))
            spec.positioningTips.forEach { addView(UiStyle.text(context, "• $it", 9.8f, UiStyle.TEXT_SECONDARY)) }
        }, UiStyle.lpMatchWrap(0, 4, context))
    }

    // ==================== HELPERS ====================
    private fun makeTagWithControls(
        label: String,
        color: Int,
        onLabelClick: () -> Unit,
        onMinus: () -> Unit,
        onRemove: () -> Unit
    ): LinearLayout = LinearLayout(context).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(UiStyle.dp(context, 7), UiStyle.dp(context, 2), UiStyle.dp(context, 4), UiStyle.dp(context, 2))
        background = UiStyle.box(UiStyle.BG_CARD_ALT, UiStyle.dp(context, 12), color, UiStyle.dp(context, 1.1f))
        addView(UiStyle.text(context, label, 9.8f, color, bold = true).apply { setOnClickListener { onLabelClick() } })
        addView(UiStyle.text(context, "  −", 12f, UiStyle.ORANGE, bold = true).apply { setOnClickListener { onMinus() } })
        addView(UiStyle.text(context, "  ×", 11.5f, UiStyle.RED, bold = true).apply { setOnClickListener { onRemove() } })
    }

    private fun horizontalChips(options: List<String>, selected: String, onSelect: (String) -> Unit): LinearLayout =
        LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            options.forEachIndexed { idx, opt ->
                addView(
                    UiStyle.chip(context, opt, opt == selected, UiStyle.BG_CHIP_ACTIVE, UiStyle.GOLD, 9.5f, 3, 4) { onSelect(opt) },
                    LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { if (idx > 0) marginStart = UiStyle.dp(context, 3) }
                )
            }
        }

    private fun makeSearchBox(hint: String, initialText: String, onChanged: (String) -> Unit): View {
        val row = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        val et = EditText(context).apply {
            this.hint = hint
            setHintTextColor(UiStyle.TEXT_MUTED)
            setTextColor(UiStyle.TEXT_PRIMARY)
            textSize = 11f
            isSingleLine = true
            setText(initialText)
            setSelection(initialText.length)
            setPadding(UiStyle.dp(context, 8), UiStyle.dp(context, 5), UiStyle.dp(context, 8), UiStyle.dp(context, 5))
            background = UiStyle.box(UiStyle.BG_CARD_ALT, UiStyle.dp(context, 7), UiStyle.STROKE_SUBTLE, UiStyle.dp(context, 1))
            imeOptions = EditorInfo.IME_ACTION_DONE
            setOnClickListener { onInputFocusRequested(true, this) }
            setOnFocusChangeListener { _, hasFocus -> onInputFocusRequested(hasFocus, if (hasFocus) this else null) }
            setOnEditorActionListener { _, actionId, _ ->
                if (actionId == EditorInfo.IME_ACTION_DONE || actionId == EditorInfo.IME_ACTION_SEARCH) {
                    releaseFocus(); true
                } else false
            }
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
                override fun afterTextChanged(s: Editable?) { onChanged(s?.toString().orEmpty()) }
            })
        }
        val clearBtn = UiStyle.chip(context, "×", false, sp = 11f, hPadDp = 7, vPadDp = 4) {
            et.setText("")
            onChanged("")
        }
        row.addView(et, LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        row.addView(clearBtn, LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            marginStart = UiStyle.dp(context, 4)
        })
        return row
    }

    private fun roleVi(role: String): String = when (role.uppercase()) {
        "TANK" -> "Tank"; "FIGHTER" -> "Đấu sĩ"; "SUPPORT" -> "Hỗ trợ"; "CARRY" -> "Carry"; else -> role
    }
}
