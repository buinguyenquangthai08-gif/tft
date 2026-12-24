package com.tftcompanion.overlay.overlay

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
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
import com.tftcompanion.overlay.data.HpStatus
import com.tftcompanion.overlay.data.ItemCategory
import com.tftcompanion.overlay.data.MatchInputState
import com.tftcompanion.overlay.data.SelectedEmblem
import com.tftcompanion.overlay.data.TftBundle
import com.tftcompanion.overlay.data.UnlockType
import com.tftcompanion.overlay.engine.EmblemAuditStatus
import com.tftcompanion.overlay.engine.OfflineTftSolver
import com.tftcompanion.overlay.engine.SolvedComp

/**
 * Bảng Chiến Thuật Nổi 3 Tab (100% Offline, < 20ms solve, thuần View/XML nhẹ).
 * - Tab 1: Tick Thế Trận (5 khối thu gọn + sticky bottom bar)
 * - Tab 2: Chốt Bài Top 1 (Top 3 Max-EV + 5 khối kiểm toán chi tiết)
 * - Tab 3: So Sánh 3 Lõi & Bách Khoa Mở Khóa Mùa 19
 */
@SuppressLint("ViewConstructor")
class CoachPanelView(
    context: Context,
    private val bundle: TftBundle,
    private val onCollapse: () -> Unit,
    private val onInputFocusRequested: (Boolean, View?) -> Unit,
    private val onSelectionCountChanged: (Int) -> Unit
) : LinearLayout(context) {

    private val solver = OfflineTftSolver(bundle)
    private val sd = bundle.staticData
    private val mb = bundle.metaBrain

    // --- State ---
    private var state = MatchInputState(stage = "2-1", level = 4, hpStatus = HpStatus.HEALTHY)
    private var activeTab = 0 // 0=Builder, 1=Result, 2=Wiki
    private var defaultEmblemKind = EmblemKind.DUMMY
    private var selectedCompIdx = 0
    private var showLevel8Preview = false
    private var currentResults: List<SolvedComp> = emptyList()

    // Collapse states for BuilderTab blocks
    private var expBlockA = true
    private var expBlockB = true
    private var expBlockC = false
    private var expBlockD = true
    private var expBlockE = false

    // Filter/search queries
    private var emblemQuery = ""
    private var augQuery = ""
    private var champQuery = ""
    private var champCostFilter = 0 // 0=All, 1,2,3,4,5,7
    private var itemCatTab = ItemCategory.COMPONENT
    private var itemQuery = ""

    // WikiTab states
    private val compareAugIds = ArrayList<String>()
    private var compareQuery = ""
    private var wikiUnlockQuery = ""
    private var wikiUnlockFilter = 0 // 0=All, 1=EARLY_STACK, 2=INSTANT_1_ROUND

    // --- View containers ---
    private val tabButtons = ArrayList<TextView>()
    private val contentScroll = ScrollView(context)
    private val contentContainer = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(UiStyle.dp(context, 8), UiStyle.dp(context, 6), UiStyle.dp(context, 8), UiStyle.dp(context, 8))
    }
    private val stickyBar = LinearLayout(context)
    private val stickyText = UiStyle.text(context, "", sp = 11.5f, color = UiStyle.TEXT_PRIMARY, bold = true)
    private val stickyAction = UiStyle.text(context, "Xem chi tiết →", sp = 11f, color = UiStyle.GOLD, bold = true)

    init {
        orientation = LinearLayout.VERTICAL
        background = UiStyle.box(
            fillColor = UiStyle.BG_GLASS,
            radiusPx = UiStyle.dp(context, 14),
            strokeColor = Color.parseColor("#66FBBF24"),
            strokePx = UiStyle.dp(context, 1.2f)
        )
        isClickable = true
        isFocusable = false

        buildHeader()
        contentScroll.addView(
            contentContainer,
            ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        )
        addView(
            contentScroll,
            LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
        )
        buildStickyBar()

        recompute()
        renderActiveTab()
    }

    fun currentEmblemCount(): Int = state.emblems.sumOf { it.count }

    private fun releaseFocus() {
        clearFocus()
        onInputFocusRequested(false, null)
    }

    private fun buildHeader() {
        val header = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(UiStyle.dp(context, 6), UiStyle.dp(context, 5), UiStyle.dp(context, 6), UiStyle.dp(context, 5))
            background = UiStyle.box(UiStyle.BG_HEADER, UiStyle.dp(context, 13))
        }
        val labels = listOf("1. Tick Thế Trận", "2. Chốt Bài Top 1", "3. Lõi & Mở Khóa")
        labels.forEachIndexed { idx, lbl ->
            val btn = UiStyle.chip(
                context,
                lbl,
                selected = idx == activeTab,
                activeBg = Color.parseColor("#44F59E0B"),
                activeStroke = UiStyle.GOLD,
                sp = 10.5f,
                hPadDp = 6,
                vPadDp = 5
            ) {
                releaseFocus()
                activeTab = idx
                updateTabHeaderStyles()
                renderActiveTab()
                contentScroll.scrollTo(0, 0)
            }
            tabButtons.add(btn)
            header.addView(btn, LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = UiStyle.dp(context, 4)
            })
        }

        val resetBtn = UiStyle.chip(
            context, "🔄", selected = false, sp = 11f, hPadDp = 8, vPadDp = 5
        ) {
            releaseFocus()
            resetMatch()
        }
        header.addView(resetBtn, LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            marginEnd = UiStyle.dp(context, 4)
        })

        val closeBtn = UiStyle.chip(
            context, "✕", selected = false, sp = 11f, hPadDp = 9, vPadDp = 5
        ) {
            releaseFocus()
            onCollapse()
        }
        header.addView(closeBtn)

        addView(header, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
    }

    private fun updateTabHeaderStyles() {
        tabButtons.forEachIndexed { idx, tv ->
            val sel = idx == activeTab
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
            setPadding(UiStyle.dp(context, 10), UiStyle.dp(context, 7), UiStyle.dp(context, 10), UiStyle.dp(context, 7))
            background = UiStyle.box(Color.parseColor("#F2112240"), UiStyle.dp(context, 11), UiStyle.GOLD, UiStyle.dp(context, 1.2f))
            setOnClickListener {
                releaseFocus()
                activeTab = 1
                updateTabHeaderStyles()
                renderActiveTab()
                contentScroll.scrollTo(0, 0)
            }
        }
        stickyBar.addView(stickyText, LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        stickyBar.addView(stickyAction, LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            marginStart = UiStyle.dp(context, 8)
        })
        addView(
            stickyBar,
            LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                setMargins(UiStyle.dp(context, 6), 0, UiStyle.dp(context, 6), UiStyle.dp(context, 6))
            }
        )
    }

    private fun resetMatch() {
        state = MatchInputState(stage = "2-1", level = 4, hpStatus = HpStatus.HEALTHY)
        selectedCompIdx = 0
        showLevel8Preview = false
        emblemQuery = ""
        augQuery = ""
        champQuery = ""
        itemQuery = ""
        compareAugIds.clear()
        recompute()
        renderActiveTab()
    }

    private fun recompute() {
        currentResults = solver.solve(state, limit = 3)
        if (selectedCompIdx >= currentResults.size) selectedCompIdx = 0
        val top = currentResults.firstOrNull()
        stickyText.text = if (top != null) {
            "🎯 Top 1 dễ nhất: ${top.spec.nameVi} (${top.matchPercent}% • ${top.spec.playstyle.labelVi})"
        } else {
            "Chưa có dữ liệu đội hình"
        }
        onSelectionCountChanged(currentEmblemCount())
    }

    private fun renderActiveTab() {
        contentContainer.removeAllViews()
        stickyBar.visibility = if (activeTab == 0) View.VISIBLE else View.GONE
        when (activeTab) {
            0 -> renderBuilderTab()
            1 -> renderResultTab()
            else -> renderWikiTab()
        }
    }

    // ==================== TAB 1: BUILDER ====================
    private fun renderBuilderTab() {
        // Block A: Stage, Level, HP
        addCollapsibleSection(
            "A. Stage ${state.stage} • Cấp ${state.level} • ${state.hpStatus.labelVi}",
            expBlockA,
            onToggle = { expBlockA = !expBlockA; renderActiveTab() }
        ) { body ->
            body.addView(UiStyle.text(context, "Vòng đấu (Stage):", 10.5f, UiStyle.TEXT_MUTED))
            body.addView(horizontalChips(listOf("2-1", "2-5", "3-2", "3-5", "4-2", "5-1"), state.stage) { s ->
                val autoLv = when (s) {
                    "2-1" -> 4; "2-5" -> 5; "3-2" -> 6; "3-5" -> 7; "4-2" -> 8; else -> 9
                }
                state = state.copy(stage = s, level = maxOf(state.level, if (s == "2-1") 4 else autoLv))
                recompute(); renderActiveTab()
            }, UiStyle.lpMatchWrap(2, 4, context))

            body.addView(UiStyle.text(context, "Cấp hiện tại:", 10.5f, UiStyle.TEXT_MUTED))
            body.addView(horizontalChips(listOf("4", "5", "6", "7", "8", "9"), state.level.toString()) { lv ->
                state = state.copy(level = lv.toInt())
                recompute(); renderActiveTab()
            }, UiStyle.lpMatchWrap(2, 4, context))

            body.addView(UiStyle.text(context, "Máu & Kinh tế:", 10.5f, UiStyle.TEXT_MUTED))
            val hpRow = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
            HpStatus.entries.forEachIndexed { idx, hp ->
                val activeBg = if (hp == HpStatus.LOW) UiStyle.BG_RED_SOFT else UiStyle.BG_CHIP_ACTIVE
                val activeStroke = if (hp == HpStatus.LOW) UiStyle.RED else UiStyle.GOLD
                val chip = UiStyle.chip(context, hp.labelVi, state.hpStatus == hp, activeBg, activeStroke, 10f, 6, 4) {
                    state = state.copy(hpStatus = hp)
                    recompute(); renderActiveTab()
                }
                hpRow.addView(chip, LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                    if (idx > 0) marginStart = UiStyle.dp(context, 4)
                })
            }
            body.addView(hpRow, UiStyle.lpMatchWrap(2, 4, context))

            val extraRow = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
            extraRow.addView(
                UiStyle.chip(context, "+1 Slot (Vương Miện)", state.extraSlot, UiStyle.BG_PURPLE_SOFT, UiStyle.PURPLE, 10f) {
                    state = state.copy(extraSlot = !state.extraSlot)
                    recompute(); renderActiveTab()
                },
                LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = UiStyle.dp(context, 4) }
            )
            extraRow.addView(
                UiStyle.chip(context, "Nhiều vàng / Lõi KT", state.econRich, UiStyle.BG_GOLD_SOFT, UiStyle.GOLD, 10f) {
                    state = state.copy(econRich = !state.econRich)
                    recompute(); renderActiveTab()
                },
                LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            )
            body.addView(extraRow, UiStyle.lpMatchWrap(0, 0, context))
        }

        // Block B: Emblem Picker
        val embCount = currentEmblemCount()
        addCollapsibleSection(
            "B. Tick Ấn (${if (embCount > 0) "$embCount đang chọn" else "0"}) — Chạm: x1 → x2 → Bỏ",
            expBlockB,
            onToggle = { expBlockB = !expBlockB; renderActiveTab() }
        ) { body ->
            // Toggle default kind
            val kindRow = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
            kindRow.addView(
                UiStyle.chip(context, "Ấn Người Đá / Hình Nhân", defaultEmblemKind == EmblemKind.DUMMY, UiStyle.BG_CHIP_ACTIVE, UiStyle.CYAN, 10f) {
                    defaultEmblemKind = EmblemKind.DUMMY; renderActiveTab()
                },
                LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = UiStyle.dp(context, 4) }
            )
            kindRow.addView(
                UiStyle.chip(context, "Ấn Rời (Lắp Tướng)", defaultEmblemKind == EmblemKind.LOOSE, UiStyle.BG_GOLD_SOFT, UiStyle.GOLD, 10f) {
                    defaultEmblemKind = EmblemKind.LOOSE; renderActiveTab()
                },
                LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
            )
            body.addView(kindRow, UiStyle.lpMatchWrap(0, 4, context))

            // Selected summary tags (tap toggles Đá <-> Rời; long/× removes)
            if (state.emblems.isNotEmpty()) {
                val stripScroll = HorizontalScrollView(context).apply { isHorizontalScrollBarEnabled = false }
                val strip = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
                state.emblems.forEach { emb ->
                    val name = sd.traitsById[emb.traitId]?.nameVi ?: emb.traitId
                    val tagColor = if (emb.kind == EmblemKind.LOOSE) UiStyle.GOLD else UiStyle.CYAN
                    val qty = if (emb.count > 1) " x${emb.count}" else ""
                    val tag = LinearLayout(context).apply {
                        orientation = LinearLayout.HORIZONTAL
                        gravity = Gravity.CENTER_VERTICAL
                        setPadding(UiStyle.dp(context, 7), UiStyle.dp(context, 3), UiStyle.dp(context, 4), UiStyle.dp(context, 3))
                        background = UiStyle.box(UiStyle.BG_CARD_ALT, UiStyle.dp(context, 12), tagColor, UiStyle.dp(context, 1.2f))
                    }
                    val lbl = UiStyle.text(context, "$name · ${emb.kind.shortVi}$qty", 10.5f, tagColor, bold = true).apply {
                        setOnClickListener {
                            val nextKind = if (emb.kind == EmblemKind.DUMMY) EmblemKind.LOOSE else EmblemKind.DUMMY
                            state = state.copy(emblems = state.emblems.map {
                                if (it.traitId == emb.traitId && it.kind == emb.kind) it.copy(kind = nextKind) else it
                            })
                            recompute(); renderActiveTab()
                        }
                    }
                    val rm = UiStyle.text(context, " ×", 11.5f, UiStyle.RED, bold = true).apply {
                        setOnClickListener {
                            state = state.copy(emblems = state.emblems.filterNot { it.traitId == emb.traitId && it.kind == emb.kind })
                            recompute(); renderActiveTab()
                        }
                    }
                    tag.addView(lbl)
                    tag.addView(rm)
                    strip.addView(tag, UiStyle.lpWrap(endDp = 5, ctx = context))
                }
                stripScroll.addView(strip)
                body.addView(stripScroll, UiStyle.lpMatchWrap(0, 5, context))
            }

            // Dynamic filtered grid
            val gridHost = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
            val renderEmblemGrid = {
                gridHost.removeAllViews()
                val qNorm = TextNorm.normalizeVi(emblemQuery)
                val filtered = sd.emblems.filter {
                    qNorm.isEmpty() ||
                        TextNorm.normalizeVi(it.traitNameVi).contains(qNorm) ||
                        TextNorm.normalizeVi(it.traitNameEn).contains(qNorm)
                }
                val chips = filtered.map { e ->
                    val existing = state.emblems.filter { it.traitId == e.traitId }
                    val total = existing.sumOf { it.count }
                    val suffix = if (total > 0) " x$total" else ""
                    UiStyle.chip(
                        context,
                        e.traitNameVi + suffix,
                        selected = total > 0,
                        activeBg = UiStyle.BG_GOLD_SOFT,
                        activeStroke = UiStyle.GOLD,
                        sp = 10f,
                        hPadDp = 4,
                        vPadDp = 5
                    ) {
                        cycleEmblem(e.traitId)
                        recompute(); renderActiveTab()
                    }
                }
                gridHost.addView(UiStyle.buildChipFlow(context, chips, columns = 4, gapDp = 4))
            }

            val search = makeSearchBox("Tìm Ấn không dấu (vd: dung, heart, do te)...", emblemQuery) { q ->
                emblemQuery = q
                renderEmblemGrid()
            }
            body.addView(search, UiStyle.lpMatchWrap(0, 5, context))
            renderEmblemGrid()
            body.addView(gridHost)
        }

        // Block C: Augment Picker (up to 3)
        addCollapsibleSection(
            "C. Lõi Nâng Cấp Đang Có (${state.augmentIds.size}/3)",
            expBlockC,
            onToggle = { expBlockC = !expBlockC; renderActiveTab() }
        ) { body ->
            if (state.augmentIds.isNotEmpty()) {
                val strip = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
                state.augmentIds.forEach { aid ->
                    val info = sd.augmentsById[aid] ?: return@forEach
                    val row = UiStyle.chip(
                        context,
                        "✓ ${info.nameVi} (${info.tier.labelVi})  ×",
                        selected = true,
                        activeBg = UiStyle.BG_GREEN_SOFT,
                        activeStroke = UiStyle.GREEN,
                        sp = 10.5f
                    ) {
                        state = state.copy(augmentIds = state.augmentIds.filterNot { it == aid })
                        recompute(); renderActiveTab()
                    }
                    strip.addView(row, UiStyle.lpMatchWrap(0, 3, context))
                }
                body.addView(strip, UiStyle.lpMatchWrap(0, 4, context))
            }

            val listHost = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
            val renderAugList = {
                listHost.removeAllViews()
                val qNorm = TextNorm.normalizeVi(augQuery)
                val pool = sd.augments.filter {
                    qNorm.isEmpty() ||
                        TextNorm.normalizeVi(it.nameVi).contains(qNorm) ||
                        TextNorm.normalizeVi(it.nameEn).contains(qNorm)
                }.sortedByDescending { mb.augmentRatingsById.containsKey(it.apiName) }.take(18)

                pool.forEach { a ->
                    val sel = a.apiName in state.augmentIds
                    val tierColor = when (a.tier) {
                        AugmentTier.PRISMATIC -> UiStyle.PURPLE
                        AugmentTier.GOLD -> UiStyle.GOLD
                        AugmentTier.SILVER -> UiStyle.TEXT_SECONDARY
                    }
                    val ratingGrade = mb.augmentRatingsById[a.apiName]?.baseTier?.let { " [$it]" } ?: ""
                    val row = UiStyle.card(
                        context,
                        fill = if (sel) UiStyle.BG_GREEN_SOFT else UiStyle.BG_CARD_ALT,
                        stroke = if (sel) UiStyle.GREEN else tierColor
                    ).apply {
                        addView(UiStyle.text(context, "${a.nameVi} · ${a.tier.labelVi}$ratingGrade", 10.5f, if (sel) UiStyle.GREEN else tierColor, bold = true))
                        if (a.descShort.isNotBlank()) {
                            addView(UiStyle.text(context, a.descShort, 9.5f, UiStyle.TEXT_MUTED))
                        }
                        setOnClickListener {
                            state = if (sel) {
                                state.copy(augmentIds = state.augmentIds.filterNot { it == a.apiName })
                            } else if (state.augmentIds.size < 3) {
                                state.copy(augmentIds = state.augmentIds + a.apiName)
                            } else {
                                state.copy(augmentIds = state.augmentIds.drop(1) + a.apiName)
                            }
                            recompute(); renderActiveTab()
                        }
                    }
                    listHost.addView(row, UiStyle.lpMatchWrap(0, 3, context))
                }
            }

            val search = makeSearchBox("Tìm Lõi không dấu (vd: tang von, thang cap, jazz)...", augQuery) { q ->
                augQuery = q
                renderAugList()
            }
            body.addView(search, UiStyle.lpMatchWrap(0, 5, context))
            renderAugList()
            body.addView(listHost)
        }

        // Block D: Unlock Whitelist & Owned Champions
        val ownedCnt = state.ownedChamps.count { it.value > 0 }
        addCollapsibleSection(
            "D. Mở Khóa (${state.unlockedChampIds.size}) & Tướng Đang Có ($ownedCnt)",
            expBlockD,
            onToggle = { expBlockD = !expBlockD; renderActiveTab() }
        ) { body ->
            body.addView(UiStyle.text(context, "1) Tướng khóa đã mở (chưa tick = CHƯA MỞ):", 10.5f, UiStyle.ORANGE, bold = true))
            val unlockChips = sd.unlockables.sortedWith(compareBy({ it.unlockType != UnlockType.EARLY_STACK }, { it.cost }, { it.nameVi })).map { ch ->
                val unlocked = ch.apiName in state.unlockedChampIds
                val border = when {
                    unlocked -> UiStyle.GREEN
                    ch.unlockType == UnlockType.EARLY_STACK -> UiStyle.ORANGE
                    else -> UiStyle.STROKE_SUBTLE
                }
                val prefix = if (unlocked) "✓ " else if (ch.unlockType == UnlockType.EARLY_STACK) "🔒 " else "⚡ "
                UiStyle.chip(
                    context,
                    "$prefix${ch.nameVi}",
                    selected = unlocked,
                    activeBg = UiStyle.BG_GREEN_SOFT,
                    activeStroke = border,
                    sp = 9.5f,
                    hPadDp = 3,
                    vPadDp = 4
                ) {
                    val next = state.unlockedChampIds.toMutableSet()
                    if (!next.add(ch.apiName)) next.remove(ch.apiName)
                    state = state.copy(unlockedChampIds = next)
                    recompute(); renderActiveTab()
                }.apply {
                    if (!unlocked && ch.unlockType == UnlockType.EARLY_STACK) {
                        background = UiStyle.box(UiStyle.BG_CHIP, UiStyle.dp(context, 8), UiStyle.ORANGE, UiStyle.dp(context, 1))
                    }
                }
            }
            body.addView(UiStyle.buildChipFlow(context, unlockChips, columns = 4, gapDp = 3), UiStyle.lpMatchWrap(3, 7, context))

            body.addView(UiStyle.text(context, "2) Tướng đang có (chạm: 1★ → 2★ → 3★ → Bỏ):", 10.5f, UiStyle.CYAN, bold = true))
            val costRow = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
            listOf(0 to "Tất cả", 1 to "1g", 2 to "2g", 3 to "3g", 4 to "4g", 5 to "5g", 7 to "7g").forEachIndexed { idx, (cost, lbl) ->
                val c = UiStyle.chip(context, lbl, champCostFilter == cost, UiStyle.BG_CHIP_ACTIVE, UiStyle.costColor(cost), 9.5f, 4, 3) {
                    champCostFilter = cost; renderActiveTab()
                }
                costRow.addView(c, LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                    if (idx > 0) marginStart = UiStyle.dp(context, 2)
                })
            }
            body.addView(costRow, UiStyle.lpMatchWrap(3, 4, context))

            val champGridHost = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
            val renderChamps = {
                champGridHost.removeAllViews()
                val qNorm = TextNorm.normalizeVi(champQuery)
                val pool = sd.champions.filter { ch ->
                    (champCostFilter == 0 || ch.cost == champCostFilter) &&
                        (qNorm.isEmpty() || TextNorm.normalizeVi(ch.nameVi).contains(qNorm) || TextNorm.normalizeVi(ch.nameEn).contains(qNorm))
                }
                val chips = pool.map { ch ->
                    val stars = state.ownedChamps[ch.apiName] ?: 0
                    val starText = if (stars > 0) " " + "★".repeat(stars) else ""
                    UiStyle.chip(
                        context,
                        ch.nameVi + starText,
                        selected = stars > 0,
                        activeBg = UiStyle.BG_GOLD_SOFT,
                        activeStroke = UiStyle.costColor(ch.cost),
                        sp = 9.5f,
                        hPadDp = 3,
                        vPadDp = 4
                    ) {
                        val nextStars = (stars + 1) % 4
                        val map = state.ownedChamps.toMutableMap()
                        if (nextStars == 0) map.remove(ch.apiName) else map[ch.apiName] = nextStars
                        state = state.copy(ownedChamps = map)
                        recompute(); renderActiveTab()
                    }.apply {
                        setTextColor(if (stars > 0) UiStyle.GOLD else UiStyle.costColor(ch.cost))
                    }
                }
                champGridHost.addView(UiStyle.buildChipFlow(context, chips, columns = 4, gapDp = 3))
            }
            body.addView(makeSearchBox("Tìm tướng không dấu...", champQuery) { q ->
                champQuery = q; renderChamps()
            }, UiStyle.lpMatchWrap(0, 4, context))
            renderChamps()
            body.addView(champGridHost)
        }

        // Block E: Item Picker
        val itemTotal = state.itemCounts.values.sum()
        addCollapsibleSection(
            "E. Trang Bị Đang Có ($itemTotal) — Chạm: x1 → x2 → Bỏ",
            expBlockE,
            onToggle = { expBlockE = !expBlockE; renderActiveTab() }
        ) { body ->
            val catRow = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
            val cats = listOf(
                ItemCategory.COMPONENT to "Mảnh Đồ",
                ItemCategory.CRAFTED to "Đồ Đã Ghép",
                ItemCategory.ARTIFACT to "Tạo Tác / Ánh Sáng"
            )
            cats.forEachIndexed { idx, (cat, lbl) ->
                val isSel = itemCatTab == cat || (cat == ItemCategory.ARTIFACT && itemCatTab == ItemCategory.RADIANT)
                catRow.addView(
                    UiStyle.chip(context, lbl, isSel, UiStyle.BG_CYAN_SOFT, UiStyle.CYAN, 10f, 4, 4) {
                        itemCatTab = cat; renderActiveTab()
                    },
                    LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                        if (idx > 0) marginStart = UiStyle.dp(context, 4)
                    }
                )
            }
            body.addView(catRow, UiStyle.lpMatchWrap(0, 5, context))

            val itemGridHost = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
            val renderItems = {
                itemGridHost.removeAllViews()
                val qNorm = TextNorm.normalizeVi(itemQuery)
                val pool = sd.items.filter { it ->
                    val catOk = if (itemCatTab == ItemCategory.ARTIFACT) {
                        it.category == ItemCategory.ARTIFACT || it.category == ItemCategory.RADIANT
                    } else it.category == itemCatTab
                    catOk && (qNorm.isEmpty() || TextNorm.normalizeVi(it.nameVi).contains(qNorm) || TextNorm.normalizeVi(it.nameEn).contains(qNorm))
                }
                val chips = pool.map { it ->
                    val cnt = state.itemCounts[it.apiName] ?: 0
                    val qty = if (cnt > 0) " x$cnt" else ""
                    UiStyle.chip(
                        context,
                        it.nameVi + qty,
                        selected = cnt > 0,
                        activeBg = UiStyle.BG_CYAN_SOFT,
                        activeStroke = UiStyle.CYAN,
                        sp = 9.5f,
                        hPadDp = 3,
                        vPadDp = 4
                    ) {
                        val nextCnt = (cnt + 1) % 3
                        val map = state.itemCounts.toMutableMap()
                        if (nextCnt == 0) map.remove(it.apiName) else map[it.apiName] = nextCnt
                        state = state.copy(itemCounts = map)
                        recompute(); renderActiveTab()
                    }
                }
                itemGridHost.addView(UiStyle.buildChipFlow(context, chips, columns = 3, gapDp = 3))
            }
            body.addView(makeSearchBox("Tìm đồ không dấu (vd: cuong dao, giap mau)...", itemQuery) { q ->
                itemQuery = q; renderItems()
            }, UiStyle.lpMatchWrap(0, 4, context))
            renderItems()
            body.addView(itemGridHost)
        }
    }

    // ==================== TAB 2: RESULT ====================
    private fun renderResultTab() {
        if (currentResults.isEmpty()) {
            contentContainer.addView(UiStyle.text(context, "Không tìm thấy đội hình phù hợp.", 12f, UiStyle.TEXT_MUTED))
            return
        }

        // Top 3 selector cards
        val topRow = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        currentResults.forEachIndexed { idx, res ->
            val sel = idx == selectedCompIdx
            val card = UiStyle.card(
                context,
                fill = if (sel) Color.parseColor("#442563EB") else UiStyle.BG_CARD,
                stroke = if (sel) UiStyle.GOLD else UiStyle.STROKE_SUBTLE
            ).apply {
                addView(UiStyle.text(context, "#${idx + 1} [${res.spec.tier}] ${res.spec.playstyle.labelVi}", 10f, UiStyle.gradeColor(res.spec.tier), bold = true))
                addView(UiStyle.text(context, res.spec.nameVi, 10.5f, UiStyle.TEXT_PRIMARY, bold = true).apply { maxLines = 2 })
                addView(UiStyle.text(context, "${res.reasonTagVi} • EV ${res.score.total.toInt()}", 9.5f, UiStyle.GREEN))
                setOnClickListener {
                    selectedCompIdx = idx
                    showLevel8Preview = false
                    renderActiveTab()
                }
            }
            topRow.addView(card, LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f).apply {
                if (idx > 0) marginStart = UiStyle.dp(context, 4)
            })
        }
        contentContainer.addView(topRow, UiStyle.lpMatchWrap(0, 6, context))

        val solved = currentResults[selectedCompIdx]
        val audit = solved.audit
        val spec = solved.spec

        // Low HP Rescue Alert
        if (state.hpStatus == HpStatus.LOW) {
            val alert = UiStyle.card(context, UiStyle.BG_RED_SOFT, UiStyle.RED).apply {
                addView(UiStyle.text(context, "🚨 KẾ HOẠCH CỨU TOP 4 (MÁU <35)", 11f, UiStyle.RED, bold = true))
                addView(UiStyle.text(context, spec.stageGuides.lowHpPivot, 10.5f, UiStyle.TEXT_PRIMARY))
            }
            contentContainer.addView(alert, UiStyle.lpMatchWrap(0, 6, context))
        }

        // Block 1: Final Board Clean (with Lv9 <-> Lv8 toggle if targetLevel == 9)
        val boardCard = UiStyle.card(context).apply {
            val titleRow = LinearLayout(context).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            val titleText = if (showLevel8Preview && spec.targetLevel == 9) {
                "1. Bàn Giữ Máu Cấp 8 (${spec.level8Board.size} tướng)"
            } else {
                "1. Bàn Đích Sạch Cấp ${spec.targetLevel} (${audit.totalSlotsUsed}/${audit.targetSlots} slot)"
            }
            titleRow.addView(UiStyle.text(context, titleText, 11.5f, UiStyle.GOLD, bold = true), LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            if (spec.targetLevel == 9) {
                titleRow.addView(
                    UiStyle.chip(
                        context,
                        if (showLevel8Preview) "Xem Bàn 9" else "Xem Giữ Máu 8",
                        selected = showLevel8Preview,
                        activeBg = UiStyle.BG_CYAN_SOFT,
                        activeStroke = UiStyle.CYAN,
                        sp = 9.5f,
                        hPadDp = 6,
                        vPadDp = 3
                    ) {
                        showLevel8Preview = !showLevel8Preview
                        renderActiveTab()
                    }
                )
            }
            addView(titleRow, UiStyle.lpMatchWrap(0, 4, context))

            if (showLevel8Preview && spec.targetLevel == 9) {
                spec.level8Board.forEachIndexed { i, cid ->
                    val ch = sd.champsById[cid] ?: return@forEachIndexed
                    val owned = state.ownedChamps[cid] ?: 0
                    val color = if (owned > 0) UiStyle.GREEN else UiStyle.TEXT_PRIMARY
                    val ownTag = if (owned > 0) " [Đã có ${"★".repeat(owned)}]" else ""
                    addView(UiStyle.text(context, "${i + 1}. ${ch.nameVi} (${ch.cost}g) · ${ch.traitsVi.joinToString(" · ")}$ownTag", 10.5f, color))
                }
            } else {
                audit.finalBoard.forEachIndexed { i, u ->
                    val stars = if (u.ownedStars > 0) " [Có ${"★".repeat(u.ownedStars)}]" else ""
                    val unlockTag = when {
                        u.needsEarlyStack -> " [Cần tích sớm!]"
                        u.needsInstantUnlock -> " [Mở 1 vòng]"
                        else -> ""
                    }
                    val slotTag = if (u.champion.teamSize > 1) " (${u.champion.teamSize} slot)" else ""
                    val swapTag = if (u.swappedInForTraitId != null && u.swappedInForTraitId != "EXTRA_SLOT") " 🔧" else ""
                    val lineColor = when {
                        u.needsEarlyStack -> UiStyle.RED
                        u.ownedStars > 0 -> UiStyle.GREEN
                        u.needsInstantUnlock -> UiStyle.ORANGE
                        else -> UiStyle.TEXT_PRIMARY
                    }
                    addView(
                        UiStyle.text(
                            context,
                            "${i + 1}. ${u.champion.nameVi} (${u.champion.cost}g$slotTag) [${u.champion.traitsVi.joinToString(" · ")}] — ${roleVi(u.role)}$stars$unlockTag$swapTag",
                            10.5f,
                            lineColor
                        ),
                        UiStyle.lpMatchWrap(1, 1, context)
                    )
                }
            }
        }
        contentContainer.addView(boardCard, UiStyle.lpMatchWrap(0, 6, context))

        // Block 2: 6-Layer Audit Box
        val auditCard = UiStyle.card(context).apply {
            addView(UiStyle.text(context, "2. Kiểm Toán Hệ & Ấn (6 Lớp)", 11.5f, UiStyle.GOLD, bold = true))
            val regText = audit.regularTraits.filter { it.isActive || it.count >= 2 }
                .joinToString("  •  ") {
                    val mark = if (it.isActive) "✓" else "◦"
                    "$mark ${it.nameVi} ${it.count}${if (it.activeBreakpoint > 0) "/${it.activeBreakpoint}" else ""}"
                }
            addView(UiStyle.text(context, "Hệ Thường (${audit.regularTraits.count { it.isActive }} kích hoạt): ${regText.ifBlank { "—" }}", 10f, UiStyle.CYAN), UiStyle.lpMatchWrap(3, 2, context))
            if (audit.uniqueTraits.isNotEmpty()) {
                val uniqText = audit.uniqueTraits.joinToString(" · ") { it.nameVi }
                addView(UiStyle.text(context, "Hệ Độc Nhất (không tính Jazz/Smeech): $uniqText", 9.5f, UiStyle.TEXT_MUTED), UiStyle.lpMatchWrap(0, 3, context))
            }
            audit.swapMessages.forEach { msg ->
                addView(UiStyle.text(context, msg, 10f, UiStyle.CYAN, bold = true), UiStyle.lpMatchWrap(1, 1, context))
            }
            if (audit.emblemAudits.isEmpty()) {
                addView(UiStyle.text(context, "Chưa tick Ấn ở Tab 1 — hệ thống tự tối ưu theo sức mạnh thuần meta.", 10f, UiStyle.TEXT_MUTED))
            } else {
                audit.emblemAudits.forEach { ea ->
                    val c = when (ea.status) {
                        EmblemAuditStatus.ACTIVE_OK -> UiStyle.GREEN
                        EmblemAuditStatus.SWAPPED_TO_FIT -> UiStyle.CYAN
                        EmblemAuditStatus.SKIPPED_WITH_REASON -> UiStyle.ORANGE
                    }
                    addView(UiStyle.text(context, ea.reasonVi, 10.5f, c, bold = true), UiStyle.lpMatchWrap(1, 1, context))
                }
            }
        }
        contentContainer.addView(auditCard, UiStyle.lpMatchWrap(0, 6, context))

        // Block 3: Stage Roadmap & Unlock Guide
        val stageCard = UiStyle.card(context).apply {
            addView(UiStyle.text(context, "3. Lộ Trình Theo Stage (Hiện tại: ${state.stage})", 11.5f, UiStyle.GOLD, bold = true))
            val curS = state.stage.substringBefore("-").toIntOrNull() ?: 2
            listOf(
                2 to ("Stage 2" to spec.stageGuides.stage2),
                3 to ("Stage 3" to spec.stageGuides.stage3),
                4 to ("Stage 4" to spec.stageGuides.stage4),
                5 to ("Stage 5+" to spec.stageGuides.stage5)
            ).forEach { (sNum, pair) ->
                val active = (sNum == curS) || (sNum == 5 && curS >= 5)
                addView(
                    UiStyle.text(
                        context,
                        "${if (active) "▶ " else "• "}${pair.first}: ${pair.second}",
                        10.2f,
                        if (active) UiStyle.GREEN else UiStyle.TEXT_SECONDARY,
                        bold = active
                    ),
                    UiStyle.lpMatchWrap(2, 1, context)
                )
            }
            if (audit.temporaryHolders.isNotEmpty()) {
                addView(UiStyle.text(context, "Tướng đệm bạn đang tick (chỉ bán xả, KHÔNG giữ bàn cuối):", 10f, UiStyle.ORANGE, bold = true), UiStyle.lpMatchWrap(4, 1, context))
                audit.temporaryHolders.forEach { th ->
                    addView(UiStyle.text(context, "  • ${th.champion.nameVi} ${"★".repeat(th.stars)}: ${th.sellAdviceVi}", 9.8f, UiStyle.TEXT_SECONDARY))
                }
            }
            if (audit.instantUnlockGuides.isNotEmpty()) {
                val uBox = UiStyle.card(context, UiStyle.BG_GOLD_SOFT, UiStyle.ORANGE).apply {
                    addView(UiStyle.text(context, "⚡ Mẹo mở khóa cần làm (chưa tick ở Tab 1):", 10.2f, UiStyle.ORANGE, bold = true))
                    audit.instantUnlockGuides.forEach { g ->
                        val name = sd.champsById[g.apiName]?.nameVi ?: g.apiName
                        addView(UiStyle.text(context, "• $name (Cấp ${g.minLevel}+ · ${g.recommendedStage}): ${g.cheapestTrickVi}", 9.8f, UiStyle.TEXT_PRIMARY))
                    }
                }
                addView(uBox, UiStyle.lpMatchWrap(4, 1, context))
            }
        }
        contentContainer.addView(stageCard, UiStyle.lpMatchWrap(0, 6, context))

        // Block 4: Items & Red Zero-Overlap Warnings
        val itemCard = UiStyle.card(context).apply {
            addView(UiStyle.text(context, "4. Ghép Đồ Nhân Chéo & Phân Bổ Ấn Rời", 11.5f, UiStyle.GOLD, bold = true))
            audit.looseEmblemAssignments.forEach { msg ->
                addView(UiStyle.text(context, "🏅 ${msg.replace("**", "")}", 10.5f, UiStyle.CYAN, bold = true), UiStyle.lpMatchWrap(2, 1, context))
            }
            audit.unitItemPlans.forEach { plan ->
                val itemText = plan.items.joinToString(" · ") { st ->
                    when {
                        st.owned -> "✅ ${st.nameVi}"
                        st.craftable -> "🔧 ${st.nameVi}"
                        else -> st.nameVi
                    }
                }
                addView(
                    UiStyle.text(context, "• ${plan.unitNameVi} (${roleVi(plan.role)}): $itemText", 10.2f, UiStyle.TEXT_PRIMARY),
                    UiStyle.lpMatchWrap(2, 1, context)
                )
            }
            if (audit.forbiddenWarnings.isNotEmpty()) {
                val redBox = UiStyle.card(context, UiStyle.BG_RED_SOFT, UiStyle.RED).apply {
                    addView(UiStyle.text(context, "⛔ MÓN CẤM / NÉ (Zero-Overlap Audit):", 10.5f, UiStyle.RED, bold = true))
                    audit.forbiddenWarnings.forEach { w ->
                        addView(UiStyle.text(context, "• $w", 9.8f, UiStyle.TEXT_PRIMARY), UiStyle.lpMatchWrap(1, 0, context))
                    }
                }
                addView(redBox, UiStyle.lpMatchWrap(5, 1, context))
            }
        }
        contentContainer.addView(itemCard, UiStyle.lpMatchWrap(0, 6, context))

        // Block 5: Positioning
        val posCard = UiStyle.card(context).apply {
            addView(UiStyle.text(context, "5. Xếp Bài Sống Còn", 11.5f, UiStyle.GOLD, bold = true))
            spec.positioningTips.forEach { tip ->
                addView(UiStyle.text(context, "• $tip", 10.2f, UiStyle.TEXT_SECONDARY), UiStyle.lpMatchWrap(2, 1, context))
            }
        }
        contentContainer.addView(posCard, UiStyle.lpMatchWrap(0, 4, context))
    }

    // ==================== TAB 3: WIKI & AUGMENT COMPARATOR ====================
    private fun renderWikiTab() {
        // Section 1: 3-Augment Comparator
        val compCard = UiStyle.card(context, UiStyle.BG_CARD, UiStyle.GOLD).apply {
            addView(UiStyle.text(context, "🏆 So Sánh 3 Lõi Theo Bối Cảnh (Stage ${state.stage})", 11.5f, UiStyle.GOLD, bold = true))
            addView(UiStyle.text(context, "Chạm chọn tối đa 3 lõi đang hiện trong game — tự chấm theo Ấn/Tướng/Đồ/Máu ở Tab 1.", 9.5f, UiStyle.TEXT_MUTED))

            if (compareAugIds.isNotEmpty()) {
                val results = solver.compareAugments(compareAugIds, state)
                val best = results.firstOrNull()
                if (best != null) {
                    val winBox = UiStyle.card(context, UiStyle.BG_GREEN_SOFT, UiStyle.GREEN).apply {
                        addView(UiStyle.text(context, "🏆 CHỐT CHỌN: ${best.nameVi} — [${best.grade}] (${best.score}/100)", 11f, UiStyle.GREEN, bold = true))
                    }
                    addView(winBox, UiStyle.lpMatchWrap(4, 3, context))
                }
                results.forEachIndexed { idx, r ->
                    val row = UiStyle.card(context, UiStyle.BG_CARD_ALT, UiStyle.gradeColor(r.grade)).apply {
                        val headerRow = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
                        headerRow.addView(
                            UiStyle.text(context, "${idx + 1}. [${r.grade}] ${r.nameVi} — ${r.score}/100", 10.5f, UiStyle.gradeColor(r.grade), bold = true),
                            LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                        )
                        headerRow.addView(UiStyle.text(context, "Bỏ ×", 10f, UiStyle.RED, bold = true).apply {
                            setOnClickListener {
                                compareAugIds.remove(r.apiName)
                                renderActiveTab()
                            }
                        })
                        addView(headerRow)
                        addView(UiStyle.text(context, r.reasonVi, 9.8f, UiStyle.TEXT_SECONDARY))
                    }
                    addView(row, UiStyle.lpMatchWrap(0, 3, context))
                }
            }

            val listHost = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
            val renderChoices = {
                listHost.removeAllViews()
                val qNorm = TextNorm.normalizeVi(compareQuery)
                val pool = sd.augments.filter {
                    qNorm.isEmpty() ||
                        TextNorm.normalizeVi(it.nameVi).contains(qNorm) ||
                        TextNorm.normalizeVi(it.nameEn).contains(qNorm)
                }.sortedByDescending { mb.augmentRatingsById.containsKey(it.apiName) }.take(10)

                val chips = pool.map { a ->
                    val sel = a.apiName in compareAugIds
                    UiStyle.chip(
                        context,
                        (if (sel) "✓ " else "") + a.nameVi,
                        selected = sel,
                        activeBg = UiStyle.BG_GOLD_SOFT,
                        activeStroke = UiStyle.GOLD,
                        sp = 9.5f,
                        hPadDp = 5,
                        vPadDp = 4
                    ) {
                        if (sel) compareAugIds.remove(a.apiName)
                        else if (compareAugIds.size < 3) compareAugIds.add(a.apiName)
                        else {
                            compareAugIds.removeAt(0)
                            compareAugIds.add(a.apiName)
                        }
                        renderActiveTab()
                    }
                }
                listHost.addView(UiStyle.buildChipFlow(context, chips, columns = 2, gapDp = 3))
            }
            addView(makeSearchBox("Tìm nhanh lõi không dấu để so sánh...", compareQuery) { q ->
                compareQuery = q; renderChoices()
            }, UiStyle.lpMatchWrap(4, 4, context))
            renderChoices()
            addView(listHost)
        }
        contentContainer.addView(compCard, UiStyle.lpMatchWrap(0, 8, context))

        // Section 2: Set 19 Unlock Encyclopedia
        val wikiCard = UiStyle.card(context).apply {
            addView(UiStyle.text(context, "📖 Bách Khoa Mở Khóa Mùa ${sd.setNumber} (${mb.unlockGuide.size} tướng)", 11.5f, UiStyle.GOLD, bold = true))
            val filterRow = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
            listOf(0 to "Tất cả", 1 to "🔒 Tích sớm", 2 to "⚡ Mở 1 vòng").forEachIndexed { idx, (code, lbl) ->
                filterRow.addView(
                    UiStyle.chip(context, lbl, wikiUnlockFilter == code, UiStyle.BG_CHIP_ACTIVE, UiStyle.CYAN, 10f, 4, 4) {
                        wikiUnlockFilter = code; renderActiveTab()
                    },
                    LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                        if (idx > 0) marginStart = UiStyle.dp(context, 4)
                    }
                )
            }
            addView(filterRow, UiStyle.lpMatchWrap(4, 4, context))

            val guideHost = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
            val renderGuides = {
                guideHost.removeAllViews()
                val qNorm = TextNorm.normalizeVi(wikiUnlockQuery)
                val list = mb.unlockGuide.filter { g ->
                    val ch = sd.champsById[g.apiName] ?: return@filter false
                    val fOk = when (wikiUnlockFilter) {
                        1 -> g.unlockType == UnlockType.EARLY_STACK
                        2 -> g.unlockType == UnlockType.INSTANT_1_ROUND
                        else -> true
                    }
                    fOk && (qNorm.isEmpty() || TextNorm.normalizeVi(ch.nameVi).contains(qNorm) || TextNorm.normalizeVi(ch.nameEn).contains(qNorm))
                }
                list.forEach { g ->
                    val ch = sd.champsById[g.apiName] ?: return@forEach
                    val unlocked = ch.apiName in state.unlockedChampIds
                    val isEarly = g.unlockType == UnlockType.EARLY_STACK
                    val badge = if (isEarly) "🔒 Tích sớm" else "⚡ Mở 1 vòng"
                    val badgeCol = if (isEarly) UiStyle.ORANGE else UiStyle.CYAN

                    val row = UiStyle.card(context, UiStyle.BG_CARD_ALT, if (unlocked) UiStyle.GREEN else badgeCol).apply {
                        val top = LinearLayout(context).apply {
                            orientation = LinearLayout.HORIZONTAL
                            gravity = Gravity.CENTER_VERTICAL
                        }
                        top.addView(
                            UiStyle.text(context, "${ch.nameVi} (${ch.cost}g) · $badge · Cấp ${g.minLevel}+", 10.5f, if (unlocked) UiStyle.GREEN else badgeCol, bold = true),
                            LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)
                        )
                        top.addView(
                            UiStyle.chip(
                                context,
                                if (unlocked) "✓ Đã mở" else "Đánh dấu mở",
                                selected = unlocked,
                                activeBg = UiStyle.BG_GREEN_SOFT,
                                activeStroke = UiStyle.GREEN,
                                sp = 9.5f,
                                hPadDp = 6,
                                vPadDp = 3
                            ) {
                                val next = state.unlockedChampIds.toMutableSet()
                                if (!next.add(ch.apiName)) next.remove(ch.apiName)
                                state = state.copy(unlockedChampIds = next)
                                recompute(); renderActiveTab()
                            }
                        )
                        addView(top)
                        addView(UiStyle.text(context, "Điều kiện: ${g.conditionVi}", 9.8f, UiStyle.TEXT_PRIMARY))
                        addView(UiStyle.text(context, "Mẹo nhanh (${g.recommendedStage}): ${g.cheapestTrickVi}", 9.5f, UiStyle.TEXT_SECONDARY))
                    }
                    guideHost.addView(row, UiStyle.lpMatchWrap(0, 4, context))
                }
            }
            addView(makeSearchBox("Tìm tướng khóa không dấu (vd: thresh, vlad, smeech)...", wikiUnlockQuery) { q ->
                wikiUnlockQuery = q; renderGuides()
            }, UiStyle.lpMatchWrap(0, 5, context))
            renderGuides()
            addView(guideHost)
        }
        contentContainer.addView(wikiCard, UiStyle.lpMatchWrap(0, 4, context))
    }

    // ==================== HELPERS ====================
    private fun addCollapsibleSection(
        title: String,
        expanded: Boolean,
        onToggle: () -> Unit,
        populate: (LinearLayout) -> Unit
    ) {
        val box = UiStyle.card(context)
        val header = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setOnClickListener {
                releaseFocus()
                onToggle()
            }
        }
        header.addView(UiStyle.text(context, title, 11f, UiStyle.GOLD, bold = true), LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        header.addView(UiStyle.text(context, if (expanded) "▾" else "▸", 13f, UiStyle.GOLD, bold = true))
        box.addView(header)
        if (expanded) {
            val body = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(0, UiStyle.dp(context, 5), 0, 0)
            }
            populate(body)
            box.addView(body)
        }
        contentContainer.addView(box, UiStyle.lpMatchWrap(0, 6, context))
    }

    private fun horizontalChips(
        options: List<String>,
        selected: String,
        onSelect: (String) -> Unit
    ): LinearLayout {
        val row = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        options.forEachIndexed { idx, opt ->
            row.addView(
                UiStyle.chip(context, opt, opt == selected, UiStyle.BG_CHIP_ACTIVE, UiStyle.GOLD, 10f, 4, 4) {
                    onSelect(opt)
                },
                LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                    if (idx > 0) marginStart = UiStyle.dp(context, 3)
                }
            )
        }
        return row
    }

    private fun makeSearchBox(
        hint: String,
        initialText: String,
        onChanged: (String) -> Unit
    ): EditText = UiStyle.searchInput(context, hint) { hasFocus ->
        if (hasFocus) onInputFocusRequested(true, null)
    }.apply {
        setText(initialText)
        setSelection(initialText.length)
        imeOptions = EditorInfo.IME_ACTION_DONE
        setOnClickListener { onInputFocusRequested(true, this) }
        setOnFocusChangeListener { _, hasFocus ->
            onInputFocusRequested(hasFocus, if (hasFocus) this else null)
        }
        setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_DONE || actionId == EditorInfo.IME_ACTION_SEARCH) {
                releaseFocus()
                true
            } else false
        }
        addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                onChanged(s?.toString().orEmpty())
            }
        })
    }

    private fun cycleEmblem(traitId: String) {
        val idx = state.emblems.indexOfFirst { it.traitId == traitId && it.kind == defaultEmblemKind }
        val list = state.emblems.toMutableList()
        if (idx >= 0) {
            val cur = list[idx]
            if (cur.count >= 2) {
                list.removeAt(idx)
            } else {
                list[idx] = cur.copy(count = cur.count + 1)
            }
        } else {
            list.add(SelectedEmblem(traitId, defaultEmblemKind, 1))
        }
        state = state.copy(emblems = list)
    }

    private fun roleVi(role: String): String = when (role.uppercase()) {
        "TANK" -> "Tank"
        "FIGHTER" -> "Đấu sĩ"
        "SUPPORT" -> "Hỗ trợ"
        "CARRY" -> "Carry"
        else -> role
    }
}
