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
import android.widget.GridLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.tftcompanion.overlay.core.util.TextNorm
import com.tftcompanion.overlay.data.AugmentInfo
import com.tftcompanion.overlay.data.AugmentTier
import com.tftcompanion.overlay.data.ChampionInfo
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
 * Bảng Chiến Thuật PRO 4 Tab — Zero-Rebuild Anti-Lag View Pooling + Async Rust Core (`30ms` debounce).
 * - Khởi tạo 1 lần duy nhất toàn bộ 20 Ấn, 122 Đồ, 94 Tướng, 32 Mở Khóa, 8 Kỳ Ngộ, Stage/Cấp/Máu.
 * - Khi người dùng chạm bất kỳ chip nào: chỉ đổi màu/text đúng nút đó tức thì (< 1ms) trên Main Thread,
 *   rồi gọi Rust JNI nền trên `ExecutorService` và cập nhật lại Sticky Bar / Tab 3.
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

    // Header + Sticky Bar + 4 persistent tab containers
    private val tabButtons = ArrayList<TextView>(4)
    private val contentScroll = ScrollView(context)
    private val tabHost = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(UiStyle.dp(context, 8), UiStyle.dp(context, 6), UiStyle.dp(context, 8), UiStyle.dp(context, 8))
    }
    private lateinit var tab1Root: LinearLayout
    private lateinit var tab2Root: LinearLayout
    private lateinit var tab3Root: LinearLayout
    private lateinit var tab4Root: LinearLayout
    private val stickyBar = LinearLayout(context)
    private val stickyText = UiStyle.text(context, "", sp = 10.6f, color = UiStyle.TEXT_PRIMARY, bold = true)
    private val vipRenderer = TabVipRenderer(
        context = context,
        session = session,
        makeSearchBox = { h, init, cb -> makeSearchBox(h, init, cb) },
        onUnlockToggled = {
            refreshUnlockPool()
            scheduleSolveAndUpdate()
        }
    )

    // ==================== TAB 1 STATE & POOLS ====================
    private var compareMode = 0
    private var compareQuery = ""
    private var tab1UnlockFilter = 0
    private var tab1UnlockQuery = ""
    private val encounterChips = HashMap<String, TextView>()
    private lateinit var encounterHintTv: TextView
    private val compareModeChips = ArrayList<TextView>(3)
    private val compareCardsHost = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
    private val comparePoolChips = ArrayList<TextView>(24)
    private val comparePoolIds = ArrayList<String>(24)
    private lateinit var ownedAugHeaderTv: TextView
    private val ownedAugHost = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }
    private lateinit var unlockHeaderTv: TextView
    private lateinit var unlockDilutionTv: TextView
    private val unlockFilterChips = HashMap<Int, TextView>()
    private val unlockChips = HashMap<String, TextView>()
    private val unlockNorms = HashMap<String, String>()
    private val unlockTypes = HashMap<String, UnlockType>()

    // ==================== TAB 2 STATE & POOLS ====================
    private var defaultEmblemKind = EmblemKind.DUMMY
    private var emblemQuery = ""
    private var itemCatTab = ItemCategory.COMPONENT
    private var itemQuery = ""
    private var champQuery = ""
    private var champCostFilter = 0
    private lateinit var ctxHeaderTv: TextView
    private val stageChips = HashMap<String, TextView>()
    private val levelChips = HashMap<Int, TextView>()
    private val hpChips = HashMap<HpStatus, TextView>()
    private val streakChips = HashMap<StreakType, TextView>()
    private val goldChips = HashMap<GoldBucket, TextView>()
    private lateinit var extraSlotChip: TextView

    private lateinit var embHeaderTv: TextView
    private lateinit var embKindDummyChip: TextView
    private lateinit var embKindLooseChip: TextView
    private val embTagStrip = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
    private val embChips = HashMap<String, TextView>()
    private val embNorms = HashMap<String, String>()

    private lateinit var itemHeaderTv: TextView
    private val itemTagStrip = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
    private val itemCatChips = HashMap<ItemCategory, TextView>()
    private val itemChips = HashMap<String, TextView>()
    private val itemCats = HashMap<String, ItemCategory>()
    private val itemNorms = HashMap<String, String>()

    private lateinit var champHeaderTv: TextView
    private val champTagStrip = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
    private val champCostChips = HashMap<Int, TextView>()
    private val champChips = HashMap<String, TextView>()
    private val champCosts = HashMap<String, Int>()
    private val champNorms = HashMap<String, String>()

    // ==================== TAB 3 STATE & POOLS ====================
    private var showLevel8Preview = false
    private val topCards = ArrayList<TopCompCardRef>(3)
    private lateinit var enginePerfTv: TextView
    private lateinit var paramHintsCard: LinearLayout
    private lateinit var paramHintsTv: TextView
    private lateinit var lowHpCard: LinearLayout
    private lateinit var lowHpTv: TextView
    private lateinit var boardTitleTv: TextView
    private lateinit var boardToggleBtn: TextView
    private lateinit var boardBodyTv: TextView
    private lateinit var traitsBodyTv: TextView
    private lateinit var unlockStageTitleTv: TextView
    private lateinit var smeechBox: LinearLayout
    private lateinit var smeechTextTv: TextView
    private lateinit var ladderBox: LinearLayout
    private lateinit var ladderTextTv: TextView
    private lateinit var specialTipsTv: TextView
    private lateinit var stageBodyTv: TextView
    private lateinit var craftBodyTv: TextView
    private lateinit var warnBox: LinearLayout
    private lateinit var warnBodyTv: TextView
    private lateinit var posBodyTv: TextView

    private class TopCompCardRef(
        val card: LinearLayout,
        val titleTv: TextView,
        val nameTv: TextView,
        val subTv: TextView,
        val pinBtn: TextView
    )

    // Pre-filtered lists for parameterized augment sub-panels
    private val open1CostChamps: List<ChampionInfo> = sd.champions
        .filter { it.cost == 1 && it.unlockType == UnlockType.OPEN }
        .sortedBy { it.nameVi }
    private val open2CostChamps: List<ChampionInfo> = sd.champions
        .filter { it.cost == 2 && it.unlockType == UnlockType.OPEN }
        .sortedBy { it.nameVi }
    private val fiveCostChamps: List<ChampionInfo> = sd.champions
        .filter { it.cost == 5 && it.unlockType == UnlockType.OPEN }
        .sortedBy { it.nameVi }
    private val artifactItems = sd.items.filter { it.category == ItemCategory.ARTIFACT }.sortedBy { it.nameVi }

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
        tab1Root = buildTab1Once()
        tab2Root = buildTab2Once()
        tab3Root = buildTab3Once()
        tab4Root = vipRenderer.getOrCreateRoot()
        tabHost.addView(tab1Root)
        tabHost.addView(tab2Root)
        tabHost.addView(tab3Root)
        tabHost.addView(tab4Root)
        contentScroll.addView(
            tabHost,
            ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        )
        addView(contentScroll, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        buildStickyBar()

        refreshFromSession()
    }

    fun refreshFromSession() {
        updateTabHeaderStyles()
        refreshTab1InPlace()
        refreshTab2InPlace()
        refreshTab3InPlace()
        vipRenderer.syncLevelFromSession()
        vipRenderer.refreshAll()
        updateStickyAndBadge()
    }

    private fun scheduleSolveAndUpdate() {
        onBadgeCountChanged(session.badgeCount())
        session.scheduleRecompute(30L) {
            uiHandler.post {
                updateStickyAndBadge()
                if (session.activeTab == 2) refreshTab3InPlace()
                if (session.state.hasTraitLadder) refreshOwnedAugmentsOnly()
            }
        }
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
                if (idx == 2) refreshTab3InPlace()
                if (idx == 3) { vipRenderer.syncLevelFromSession(); vipRenderer.refreshAll() }
                updateTabHeaderStyles()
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
        header.addView(UiStyle.chip(context, "✕", false, sp = 10.5f, hPadDp = 8, vPadDp = 5) {
            releaseFocus()
            onCollapse()
        })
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
        val active = session.activeTab
        tabButtons.forEachIndexed { idx, tv ->
            val sel = idx == active
            tv.setTextColor(if (sel) UiStyle.GOLD else UiStyle.TEXT_SECONDARY)
            tv.paint.isFakeBoldText = sel
            tv.background = UiStyle.box(
                if (sel) Color.parseColor("#44F59E0B") else UiStyle.BG_CHIP,
                UiStyle.dp(context, 8),
                if (sel) UiStyle.GOLD else UiStyle.STROKE_SUBTLE,
                UiStyle.dp(context, if (sel) 1.5f else 1f)
            )
        }
        tab1Root.visibility = if (active == 0) View.VISIBLE else View.GONE
        tab2Root.visibility = if (active == 1) View.VISIBLE else View.GONE
        tab3Root.visibility = if (active == 2) View.VISIBLE else View.GONE
        tab4Root.visibility = if (active == 3) View.VISIBLE else View.GONE
        stickyBar.visibility = if (active == 0 || active == 1) View.VISIBLE else View.GONE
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
                refreshTab3InPlace()
                updateTabHeaderStyles()
                contentScroll.scrollTo(0, 0)
            }
        }
        stickyBar.addView(stickyText, LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        stickyBar.addView(
            UiStyle.text(context, "Xem Chốt Bài →", 10.2f, UiStyle.GOLD, bold = true),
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
        val ms = String.format("%.1fms", session.lastEvalTimeUs / 1000.0)
        stickyText.text = if (top != null) {
            val br = if (session.state.hasTraitLadder && session.state.traitLadderBranch != null) {
                " / ${session.state.traitLadderBranch!!.shortVi}"
            } else ""
            "🎯 #1: ${top.spec.nameVi}$br (${top.spec.playstyle.labelVi} • ${top.matchPercent}%) · ${session.lastEngineMode} $ms"
        } else "Đang tính toán..."
        onBadgeCountChanged(session.badgeCount())
    }

    // ==================== TAB 1 BUILD ONCE + IN-PLACE REFRESH ====================
    private fun buildTab1Once(): LinearLayout {
        val root = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }

        // Block A: Encounters
        val encCard = UiStyle.card(context)
        encCard.addView(UiStyle.text(context, "A. Kỳ Ngộ Đầu Trận (Opening Encounter)", 11f, UiStyle.GOLD, bold = true))
        val encBtns = mb.openEncounters.map { enc ->
            val tv = UiStyle.chip(context, enc.labelVi, false, UiStyle.BG_PURPLE_SOFT, UiStyle.PURPLE, 9.5f, 3, 4) {
                session.updateStateAsync(onResultReady = {
                    uiHandler.post {
                        updateStickyAndBadge()
                        if (session.activeTab == 2) refreshTab3InPlace()
                    }
                }) { cur ->
                    cur.copy(encounterId = enc.id, extraSlot = if (enc.id == "crown_slot") true else cur.extraSlot)
                }
                refreshEncounterPool()
                refreshContextChips()
            }
            encounterChips[enc.id] = tv
            tv
        }
        encCard.addView(UiStyle.buildChipFlow(context, encBtns, columns = 4, gapDp = 3), UiStyle.lpMatchWrap(3, 2, context))
        encounterHintTv = UiStyle.text(context, "", 9.8f, UiStyle.CYAN)
        encCard.addView(encounterHintTv)
        root.addView(encCard, UiStyle.lpMatchWrap(0, 6, context))

        // Block B: 3-Mode Comparator
        val cmpCard = UiStyle.card(context, UiStyle.BG_CARD, UiStyle.GOLD)
        cmpCard.addView(UiStyle.text(context, "B. So Sánh 3 Lựa Chọn (Chọn thứ 4 tự thay #3 • Full mô tả)", 11f, UiStyle.GOLD, bold = true))
        val modeRow = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        listOf("Lõi Nâng Cấp", "Tạo Tác", "Đồ Ánh Sáng").forEachIndexed { idx, lbl ->
            val tv = UiStyle.chip(context, lbl, compareMode == idx, UiStyle.BG_CHIP_ACTIVE, UiStyle.GOLD, 10f, 4, 4) {
                compareMode = idx
                compareQuery = ""
                refreshComparator()
            }
            compareModeChips.add(tv)
            modeRow.addView(tv, LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                if (idx > 0) marginStart = UiStyle.dp(context, 4)
            })
        }
        cmpCard.addView(modeRow, UiStyle.lpMatchWrap(3, 4, context))
        cmpCard.addView(compareCardsHost)
        cmpCard.addView(makeSearchBox("Tìm Lõi / Tạo Tác / Ánh Sáng không dấu...", "") { q ->
            compareQuery = q
            refreshCompareSearchPool()
        }, UiStyle.lpMatchWrap(0, 4, context))

        val poolGrid = GridLayout(context).apply { columnCount = 2 }
        repeat(24) { slot ->
            comparePoolIds.add("")
            val tv = UiStyle.chip(context, "", false, UiStyle.BG_GOLD_SOFT, UiStyle.GOLD, 9.3f, 3, 4) {
                val id = comparePoolIds.getOrNull(slot).orEmpty()
                if (id.isNotEmpty()) {
                    val list = when (compareMode) {
                        0 -> session.compareAugmentIds
                        1 -> session.compareArtifactIds
                        else -> session.compareRadiantIds
                    }
                    session.addCompareChoice(list, id)
                    refreshComparator()
                }
            }
            val lp = GridLayout.LayoutParams().apply {
                width = 0
                columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f)
                setMargins(UiStyle.dp(context, 2), UiStyle.dp(context, 2), UiStyle.dp(context, 2), UiStyle.dp(context, 2))
            }
            comparePoolChips.add(tv)
            poolGrid.addView(tv, lp)
        }
        cmpCard.addView(poolGrid)
        root.addView(cmpCard, UiStyle.lpMatchWrap(0, 6, context))

        // Block C: Owned Augments + Parameterized Dynamic Sub-Panel!
        val specialCard = UiStyle.card(context)
        ownedAugHeaderTv = UiStyle.text(context, "C. Lõi Đang Sở Hữu (0/4) & Tham Số Động", 11f, UiStyle.GOLD, bold = true)
        specialCard.addView(ownedAugHeaderTv)
        specialCard.addView(ownedAugHost)
        root.addView(specialCard, UiStyle.lpMatchWrap(0, 6, context))

        // Block D: 32 Unlockable Champions (pooled once!)
        val unlockCard = UiStyle.card(context)
        unlockHeaderTv = UiStyle.text(context, "D. Tướng Khóa Đã Mở (0/32) — Chưa tick = CHƯA MỞ", 11f, UiStyle.ORANGE, bold = true)
        unlockDilutionTv = UiStyle.text(context, "⚠️ Mở nhiều tướng 4–5g không dùng sẽ làm loãng tỉ lệ ra bài chính trong shop!", 9.6f, UiStyle.ORANGE, bold = true).apply {
            visibility = View.GONE
        }
        unlockCard.addView(unlockHeaderTv)
        unlockCard.addView(unlockDilutionTv, UiStyle.lpMatchWrap(2, 2, context))

        val filterRow = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        listOf(0 to "Tất cả", 1 to "🔒 Tích sớm", 2 to "⚡ Mở 1 vòng").forEachIndexed { idx, (code, lbl) ->
            val tv = UiStyle.chip(context, lbl, tab1UnlockFilter == code, UiStyle.BG_CHIP_ACTIVE, UiStyle.CYAN, 9.5f, 3, 3) {
                tab1UnlockFilter = code
                refreshUnlockPool()
            }
            unlockFilterChips[code] = tv
            filterRow.addView(tv, LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply {
                if (idx > 0) marginStart = UiStyle.dp(context, 3)
            })
        }
        unlockCard.addView(filterRow, UiStyle.lpMatchWrap(2, 4, context))
        unlockCard.addView(makeSearchBox("Tìm tướng khóa (vd: akali, alune, thresh)...", "") { q ->
            tab1UnlockQuery = q
            refreshUnlockPool()
        }, UiStyle.lpMatchWrap(0, 4, context))

        val unlockGrid = GridLayout(context).apply { columnCount = 4 }
        sd.unlockables
            .sortedWith(compareBy({ it.unlockType != UnlockType.EARLY_STACK }, { it.cost }, { it.nameVi }))
            .forEach { ch ->
                val tv = UiStyle.chip(context, ch.nameVi, false, UiStyle.BG_GREEN_SOFT, UiStyle.ORANGE, 9.1f, 2, 4) {
                    if (!UnlockMutexRules.isMutuallyExcluded(session.state.unlockedChampIds, ch.apiName)) {
                        session.toggleUnlock(ch.apiName)
                        refreshUnlockPool()
                        vipRenderer.refreshAll()
                        scheduleSolveAndUpdate()
                    }
                }
                val lp = GridLayout.LayoutParams().apply {
                    width = 0
                    columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f)
                    setMargins(UiStyle.dp(context, 1.5f), UiStyle.dp(context, 1.5f), UiStyle.dp(context, 1.5f), UiStyle.dp(context, 1.5f))
                }
                unlockChips[ch.apiName] = tv
                unlockNorms[ch.apiName] = TextNorm.normalizeVi("${ch.nameVi} ${ch.nameEn}")
                unlockTypes[ch.apiName] = ch.unlockType
                unlockGrid.addView(tv, lp)
            }
        unlockCard.addView(unlockGrid)
        root.addView(unlockCard, UiStyle.lpMatchWrap(0, 4, context))
        return root
    }

    private fun refreshTab1InPlace() {
        refreshEncounterPool()
        refreshComparator()
        refreshOwnedAugmentsOnly()
        refreshUnlockPool()
    }

    private fun refreshEncounterPool() {
        val selId = session.state.encounterId
        encounterChips.forEach { (id, tv) ->
            styleChip(tv, id == selId, UiStyle.BG_PURPLE_SOFT, UiStyle.PURPLE, UiStyle.TEXT_SECONDARY)
        }
        val hint = mb.encountersById[selId]?.hintVi.orEmpty()
        encounterHintTv.text = if (hint.isNotEmpty()) "ℹ $hint" else ""
        encounterHintTv.setTextColor(if (selId == "reroll_sub") UiStyle.ORANGE else UiStyle.CYAN)
    }

    private fun refreshComparator() {
        compareModeChips.forEachIndexed { idx, tv ->
            styleChip(tv, idx == compareMode, UiStyle.BG_CHIP_ACTIVE, UiStyle.GOLD, UiStyle.TEXT_SECONDARY)
        }
        compareCardsHost.removeAllViews() // Tiny: max 3 cards!
        when (compareMode) {
            0 -> {
                if (session.compareAugmentIds.isNotEmpty()) {
                    val ranked = session.solver.compareAugments(session.compareAugmentIds, session.state)
                    ranked.forEachIndexed { idx, r ->
                        val bonusSign = if (r.contextBonus >= 0) "+${r.contextBonus}" else "${r.contextBonus}"
                        val card = UiStyle.card(context, UiStyle.BG_CARD_ALT, UiStyle.gradeColor(r.grade))
                        val top = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
                        top.addView(UiStyle.text(context, "#${idx + 1} [${r.grade}] ${r.nameVi} (${r.baseScore} $bonusSign = ${r.score})", 10.1f, UiStyle.gradeColor(r.grade), bold = true), LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                        top.addView(UiStyle.chip(context, "×", false, sp = 9.5f, hPadDp = 6, vPadDp = 2) {
                            session.compareAugmentIds.remove(r.apiName); refreshComparator()
                        })
                        card.addView(top)
                        if (r.descFullVi.isNotBlank()) card.addView(UiStyle.text(context, r.descFullVi, 9.5f, UiStyle.TEXT_PRIMARY), UiStyle.lpMatchWrap(2, 1, context))
                        card.addView(UiStyle.text(context, "💡 ${r.reasonVi}", 9.3f, UiStyle.TEXT_SECONDARY))
                        card.addView(UiStyle.chip(context, "✅ Chốt lõi này", true, UiStyle.BG_GREEN_SOFT, UiStyle.GREEN, 9.8f, 8, 3) {
                            session.commitCompareAugment(r.apiName)
                            refreshOwnedAugmentsOnly()
                            refreshComparator()
                            updateStickyAndBadge()
                            refreshTab3InPlace()
                        }, UiStyle.lpMatchWrap(3, 0, context))
                        compareCardsHost.addView(card, UiStyle.lpMatchWrap(0, 4, context))
                    }
                }
            }
            else -> {
                val list = if (compareMode == 1) session.compareArtifactIds else session.compareRadiantIds
                if (list.isNotEmpty()) {
                    val ranked = session.solver.compareSpecialItems(list, session.state, session.topResults.firstOrNull())
                    ranked.forEachIndexed { idx, r ->
                        val card = UiStyle.card(context, UiStyle.BG_CARD_ALT, UiStyle.gradeColor(r.grade))
                        val top = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
                        top.addView(UiStyle.text(context, "#${idx + 1} [${r.grade}] ${r.nameVi} (${r.score}/100)", 10.1f, UiStyle.gradeColor(r.grade), bold = true), LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                        top.addView(UiStyle.chip(context, "×", false, sp = 9.5f, hPadDp = 6, vPadDp = 2) {
                            list.remove(r.apiName); refreshComparator()
                        })
                        card.addView(top)
                        card.addView(UiStyle.text(context, "Tướng cầm mạnh nhất: ${r.bestHolderVi} • ${r.reasonVi}", 9.5f, UiStyle.TEXT_PRIMARY))
                        card.addView(UiStyle.chip(context, "✅ Chốt vào kho đồ (Tab 2)", true, UiStyle.BG_GREEN_SOFT, UiStyle.GREEN, 9.8f, 8, 3) {
                            session.commitCompareItem(r.apiName, list)
                            refreshTab2InPlace()
                            refreshComparator()
                            updateStickyAndBadge()
                            refreshTab3InPlace()
                        }, UiStyle.lpMatchWrap(3, 0, context))
                        compareCardsHost.addView(card, UiStyle.lpMatchWrap(0, 4, context))
                    }
                }
            }
        }
        refreshCompareSearchPool()
    }

    private fun refreshCompareSearchPool() {
        val qNorm = TextNorm.normalizeVi(compareQuery)
        if (compareMode == 0) {
            val pool = sd.augments.filter {
                qNorm.isEmpty() || TextNorm.normalizeVi(it.nameVi).contains(qNorm) || TextNorm.normalizeVi(it.nameEn).contains(qNorm)
            }.sortedWith(compareByDescending<AugmentInfo> { it.paramType != "NONE" }.thenByDescending { mb.augmentRatingsById.containsKey(it.apiName) }).take(16)
            comparePoolChips.forEachIndexed { i, tv ->
                if (i < pool.size) {
                    val a = pool[i]
                    comparePoolIds[i] = a.apiName
                    val sel = a.apiName in session.compareAugmentIds
                    val col = when (a.tier) { AugmentTier.PRISMATIC -> UiStyle.PURPLE; AugmentTier.GOLD -> UiStyle.GOLD; AugmentTier.SILVER -> UiStyle.TEXT_SECONDARY }
                    val pMark = if (a.paramType != "NONE") "⚙ " else ""
                    tv.visibility = View.VISIBLE
                    tv.text = (if (sel) "✓ " else "") + pMark + a.nameVi
                    styleChip(tv, sel, UiStyle.BG_GOLD_SOFT, col, UiStyle.TEXT_PRIMARY)
                } else {
                    tv.visibility = View.GONE
                    comparePoolIds[i] = ""
                }
            }
        } else {
            val cat = if (compareMode == 1) ItemCategory.ARTIFACT else ItemCategory.RADIANT
            val list = if (compareMode == 1) session.compareArtifactIds else session.compareRadiantIds
            val pool = sd.items.filter {
                it.category == cat && (qNorm.isEmpty() || TextNorm.normalizeVi(it.nameVi).contains(qNorm) || TextNorm.normalizeVi(it.nameEn).contains(qNorm))
            }.take(24)
            comparePoolChips.forEachIndexed { i, tv ->
                if (i < pool.size) {
                    val it = pool[i]
                    comparePoolIds[i] = it.apiName
                    val sel = it.apiName in list
                    tv.visibility = View.VISIBLE
                    tv.text = (if (sel) "✓ " else "") + it.nameVi
                    styleChip(tv, sel, UiStyle.BG_CYAN_SOFT, UiStyle.CYAN, UiStyle.TEXT_PRIMARY)
                } else {
                    tv.visibility = View.GONE
                    comparePoolIds[i] = ""
                }
            }
        }
    }

    /**
     * Render max 4 owned augment cards + DYNAMIC PARAMETERIZED SUB-PANELS directly under each card!
     */
    private fun refreshOwnedAugmentsOnly() {
        val st = session.state
        ownedAugHeaderTv.text = "C. Lõi Đang Sở Hữu (${st.augmentIds.size}/4) & Tham Số Động"
        ownedAugHost.removeAllViews() // Tiny: at most 4 augment cards!

        if (st.augmentIds.isEmpty()) {
            ownedAugHost.addView(UiStyle.text(context, "Chưa chốt lõi nào — dùng nút \"✅ Chốt lõi này\" ở Khối B.", 9.8f, UiStyle.TEXT_MUTED))
            return
        }

        st.augmentIds.forEach { aid ->
            val info = sd.augmentsById[aid] ?: return@forEach
            val param = st.augmentParams[aid] ?: com.tftcompanion.overlay.data.AugmentParamState()
            val wrap = UiStyle.card(context, UiStyle.BG_CARD_ALT, if (info.paramType != "NONE") UiStyle.GOLD else UiStyle.GREEN)

            val top = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
            top.addView(UiStyle.text(context, "✓ ${info.nameVi} (${info.tier.labelVi})", 10.2f, UiStyle.GREEN, bold = true), LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            top.addView(UiStyle.chip(context, "×", false, sp = 10f, hPadDp = 7, vPadDp = 2) {
                session.updateState { cur ->
                    cur.copy(augmentIds = cur.augmentIds.filterNot { it == aid }, augmentParams = cur.augmentParams - aid)
                }
                refreshOwnedAugmentsOnly()
                updateStickyAndBadge()
                refreshTab3InPlace()
            })
            wrap.addView(top)

            // Dynamic inline parameter controls based on paramType!
            when (info.paramType) {
                "PICK_CHAMPION_1COST" -> {
                    wrap.addView(UiStyle.text(context, "Chọn tướng 1 vàng game phát (tự đánh dấu 3★/4★ miễn phí):", 9.4f, UiStyle.GOLD, bold = true), UiStyle.lpMatchWrap(3, 2, context))
                    val chips = open1CostChamps.map { ch ->
                        UiStyle.chip(context, ch.nameVi, param.paramChampId == ch.apiName, UiStyle.BG_GOLD_SOFT, UiStyle.GOLD, 9.1f, 2, 3) {
                            session.updateAugmentParam(aid) { it.copy(paramChampId = ch.apiName) }
                            refreshOwnedAugmentsOnly(); updateStickyAndBadge(); refreshTab3InPlace()
                        }
                    }
                    wrap.addView(UiStyle.buildChipFlow(context, chips, columns = 5, gapDp = 2))
                    if (param.paramChampId == "DA_Ziggs19") {
                        wrap.addView(UiStyle.text(context, "⚡ Ziggs → Tự mở khóa miễn phí Kobuko vòng 2-2/2-3 (Ziggs 2★ + 1 đồ)!", 9.3f, UiStyle.CYAN, bold = true), UiStyle.lpMatchWrap(2, 0, context))
                    }
                }
                "PICK_CHAMPION_2COST" -> {
                    wrap.addView(UiStyle.text(context, "Chọn tướng 2 vàng game phát (tự đánh dấu 3★/4★ miễn phí):", 9.4f, UiStyle.GOLD, bold = true), UiStyle.lpMatchWrap(3, 2, context))
                    val chips = open2CostChamps.map { ch ->
                        UiStyle.chip(context, ch.nameVi, param.paramChampId == ch.apiName, UiStyle.BG_GOLD_SOFT, UiStyle.GOLD, 9.1f, 2, 3) {
                            session.updateAugmentParam(aid) { it.copy(paramChampId = ch.apiName) }
                            refreshOwnedAugmentsOnly(); updateStickyAndBadge(); refreshTab3InPlace()
                        }
                    }
                    wrap.addView(UiStyle.buildChipFlow(context, chips, columns = 5, gapDp = 2))
                    if (param.paramChampId == "DA_Annie19") {
                        wrap.addView(UiStyle.text(context, "⚡ Annie → Tự mở khóa miễn phí Tibbers sớm!", 9.3f, UiStyle.CYAN, bold = true), UiStyle.lpMatchWrap(2, 0, context))
                    }
                }
                "PICK_CHAMPION_AND_EMBLEM" -> {
                    wrap.addView(UiStyle.text(context, "1. Chọn tướng 1g nhận được (3★ miễn phí):", 9.3f, UiStyle.GOLD, bold = true), UiStyle.lpMatchWrap(2, 1, context))
                    val cChips = open1CostChamps.map { ch ->
                        UiStyle.chip(context, ch.nameVi, param.paramChampId == ch.apiName, UiStyle.BG_GOLD_SOFT, UiStyle.GOLD, 8.9f, 2, 2) {
                            session.updateAugmentParam(aid) { it.copy(paramChampId = ch.apiName) }
                            refreshOwnedAugmentsOnly(); updateStickyAndBadge()
                        }
                    }
                    wrap.addView(UiStyle.buildChipFlow(context, cChips, columns = 5, gapDp = 2))
                    wrap.addView(UiStyle.text(context, "2. Chọn Ấn đi kèm (tự đẩy vào túi Ấn):", 9.3f, UiStyle.CYAN, bold = true), UiStyle.lpMatchWrap(3, 1, context))
                    wrap.addView(buildEmblemParamPicker(aid, maxCount = 1, current = param.paramEmblems))
                }
                "TRAIT_LADDER" -> {
                    val rec = session.recommendTraitLadderBranch()
                    wrap.addView(UiStyle.text(context, "1. Ấn ngẫu nhiên nhận được (tự cộng túi Ấn):", 9.3f, UiStyle.CYAN, bold = true), UiStyle.lpMatchWrap(3, 1, context))
                    wrap.addView(buildEmblemParamPicker(aid, maxCount = 1, current = param.paramEmblems))

                    wrap.addView(UiStyle.text(context, "2. Mốc quà đã ăn / đang nhắm (10–12 = KHÔNG QUÀ!):", 9.3f, UiStyle.ORANGE, bold = true), UiStyle.lpMatchWrap(3, 1, context))
                    val rungs = listOf(2, 3, 4, 5, 6, 7, 8, 9, 13, 14).map { r ->
                        UiStyle.chip(context, "$r", param.traitLadderRung == r, UiStyle.BG_PURPLE_SOFT, UiStyle.PURPLE, 9.2f, 2, 3) {
                            session.updateAugmentParam(aid) { it.copy(traitLadderRung = r) }
                            refreshOwnedAugmentsOnly(); updateStickyAndBadge()
                        }
                    }
                    wrap.addView(UiStyle.buildChipFlow(context, rungs, columns = 5, gapDp = 2))
                    wrap.addView(UiStyle.text(context, "⛔ Lưu ý: Mốc 10–12 KHÔNG CÓ PHẦN THƯỞNG — bắt buộc đẩy 13 hệ!", 9.0f, UiStyle.RED, bold = true), UiStyle.lpMatchWrap(1, 2, context))

                    wrap.addView(UiStyle.text(context, "3. Chọn Nhánh (★ = Khuyên dùng theo Ấn & Máu):", 9.3f, UiStyle.GOLD, bold = true))
                    TraitLadderBranch.entries.forEach { br ->
                        val isRec = br == rec
                        val sel = (param.traitLadderBranch ?: st.traitLadderBranch ?: rec) == br
                        wrap.addView(UiStyle.chip(context, "${if (isRec) "★ " else ""}[${br.shortVi}] ${br.titleVi}", sel, UiStyle.BG_CHIP_ACTIVE, UiStyle.GOLD, 9.3f, 5, 3) {
                            session.updateAugmentParam(aid) { it.copy(traitLadderBranch = br) }
                            refreshOwnedAugmentsOnly(); updateStickyAndBadge(); refreshTab3InPlace()
                        }, UiStyle.lpMatchWrap(2, 1, context))
                    }
                }
                "PICK_EMBLEMS" -> {
                    val cnt = info.paramCount.coerceAtLeast(1)
                    val extraNote = if (aid == "DA_WeStickTogether") " (+25% AS → tránh Cuồng Đao!)" else ""
                    wrap.addView(UiStyle.text(context, "Chọn $cnt Ấn nhận được (tự đẩy vào túi Ấn)$extraNote:", 9.3f, UiStyle.CYAN, bold = true), UiStyle.lpMatchWrap(2, 1, context))
                    wrap.addView(buildEmblemParamPicker(aid, maxCount = cnt, current = param.paramEmblems))
                }
                "HERO_AUGMENT" -> {
                    val heroName = sd.champsById[info.paramHeroId]?.nameVi ?: info.paramHeroId
                    wrap.addView(UiStyle.text(context, "🦸 Hero Augment: Đã khóa Carry $heroName & GHI ĐÈ bảng đồ từ Tank sang đồ sát thương!", 9.4f, UiStyle.GOLD, bold = true), UiStyle.lpMatchWrap(2, 0, context))
                }
                "PRISMATIC_TOUR_QUEST" -> {
                    val q = mb.prismaticTourQuests.firstOrNull { aid.startsWith(it.augmentPrefix) }
                    if (q != null) {
                        wrap.addView(UiStyle.text(context, "💎 ${q.requirementsVi}", 9.3f, UiStyle.TEXT_PRIMARY), UiStyle.lpMatchWrap(2, 1, context))
                        wrap.addView(UiStyle.text(context, "Mẹo: ${q.tipVi}", 9.1f, UiStyle.CYAN))
                    }
                }
                "PICK_ARTIFACT" -> {
                    wrap.addView(UiStyle.text(context, "Chọn Tạo Tác vừa mở (tự đưa vào kho đồ):", 9.3f, UiStyle.CYAN, bold = true), UiStyle.lpMatchWrap(2, 1, context))
                    val chips = artifactItems.take(15).map { art ->
                        UiStyle.chip(context, art.nameVi, param.paramArtifactId == art.apiName, UiStyle.BG_CYAN_SOFT, UiStyle.CYAN, 8.9f, 2, 2) {
                            session.updateAugmentParam(aid) { it.copy(paramArtifactId = art.apiName) }
                            refreshOwnedAugmentsOnly(); updateStickyAndBadge()
                        }
                    }
                    wrap.addView(UiStyle.buildChipFlow(context, chips, columns = 3, gapDp = 2))
                }
                "PICK_5COST_PAIR" -> {
                    wrap.addView(UiStyle.text(context, "Tick 2 tướng 5 vàng vừa nhận (xoay bài theo 5g ngay):", 9.3f, UiStyle.GOLD, bold = true), UiStyle.lpMatchWrap(2, 1, context))
                    val chips = fiveCostChamps.map { ch ->
                        val sel = param.paramChampId == ch.apiName || param.paramChamp2Id == ch.apiName
                        UiStyle.chip(context, ch.nameVi, sel, UiStyle.BG_GOLD_SOFT, UiStyle.GOLD, 8.9f, 2, 2) {
                            session.updateAugmentParam(aid) { p ->
                                when {
                                    p.paramChampId == ch.apiName -> p.copy(paramChampId = "")
                                    p.paramChamp2Id == ch.apiName -> p.copy(paramChamp2Id = "")
                                    p.paramChampId.isEmpty() -> p.copy(paramChampId = ch.apiName)
                                    else -> p.copy(paramChamp2Id = ch.apiName)
                                }
                            }
                            refreshOwnedAugmentsOnly(); updateStickyAndBadge()
                        }
                    }
                    wrap.addView(UiStyle.buildChipFlow(context, chips, columns = 4, gapDp = 2))
                }
            }

            ownedAugHost.addView(wrap, UiStyle.lpMatchWrap(3, 2, context))
        }

        if (st.hasNo3Star) {
            ownedAugHost.addView(UiStyle.text(context, "⚠️ Ưu Đãi Nhân Bản đang bật: CẤM lên 3★ → tự đẩy khỏi Reroll!", 9.6f, UiStyle.ORANGE, bold = true), UiStyle.lpMatchWrap(3, 0, context))
        }
    }

    private fun buildEmblemParamPicker(augmentId: String, maxCount: Int, current: List<String>): View {
        val chips = sd.emblems.map { emb ->
            val sel = emb.traitId in current
            UiStyle.chip(context, emb.traitNameVi, sel, UiStyle.BG_CYAN_SOFT, UiStyle.CYAN, 8.8f, 2, 2) {
                session.updateAugmentParam(augmentId) { p ->
                    val list = p.paramEmblems.toMutableList()
                    if (emb.traitId in list) {
                        list.remove(emb.traitId)
                    } else {
                        if (list.size >= maxCount && list.isNotEmpty()) list.removeAt(0)
                        list.add(emb.traitId)
                    }
                    p.copy(paramEmblems = list)
                }
                refreshOwnedAugmentsOnly(); updateStickyAndBadge(); refreshTab3InPlace()
            }
        }
        return UiStyle.buildChipFlow(context, chips, columns = 4, gapDp = 2)
    }

    private fun refreshUnlockPool() {
        val unlocked = session.state.unlockedChampIds
        unlockHeaderTv.text = "D. Tướng Khóa Đã Mở (${unlocked.size}/32) — Chưa tick = CHƯA MỞ"
        val highCnt = unlocked.count { sd.champsById[it]?.cost in 4..5 }
        unlockDilutionTv.visibility = if (highCnt >= 3) View.VISIBLE else View.GONE
        unlockFilterChips.forEach { (code, tv) ->
            styleChip(tv, tab1UnlockFilter == code, UiStyle.BG_CHIP_ACTIVE, UiStyle.CYAN, UiStyle.TEXT_SECONDARY)
        }
        val qNorm = TextNorm.normalizeVi(tab1UnlockQuery)
        unlockChips.forEach { (cid, tv) ->
            val ch = sd.champsById[cid] ?: return@forEach
            val ut = unlockTypes[cid] ?: UnlockType.INSTANT_1_ROUND
            val fOk = when (tab1UnlockFilter) {
                1 -> ut == UnlockType.EARLY_STACK
                2 -> ut == UnlockType.INSTANT_1_ROUND
                else -> true
            }
            val visible = fOk && (qNorm.isEmpty() || unlockNorms[cid].orEmpty().contains(qNorm))
            tv.visibility = if (visible) View.VISIBLE else View.GONE
            if (!visible) return@forEach
            val isUnl = cid in unlocked
            val isExcl = UnlockMutexRules.isMutuallyExcluded(unlocked, cid)
            tv.text = when {
                isExcl -> "✕ ${ch.nameVi}"
                isUnl -> "✓ ${ch.nameVi}"
                ut == UnlockType.EARLY_STACK -> "🔒 ${ch.nameVi}"
                else -> "⚡ ${ch.nameVi}"
            }
            val stroke = if (isExcl) UiStyle.RED else if (isUnl) UiStyle.GREEN else UiStyle.ORANGE
            styleChip(tv, isUnl, UiStyle.BG_GREEN_SOFT, stroke, if (isExcl) UiStyle.RED else UiStyle.TEXT_SECONDARY)
        }
    }

    // ==================== TAB 2 BUILD ONCE + IN-PLACE REFRESH ====================
    private fun buildTab2Once(): LinearLayout {
        val root = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }

        // Block A: Context
        val ctxCard = UiStyle.card(context)
        ctxHeaderTv = UiStyle.text(context, "A. Bối Cảnh", 11f, UiStyle.GOLD, bold = true)
        ctxCard.addView(ctxHeaderTv)

        val stageRow = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        listOf("2-1", "2-5", "3-2", "3-5", "4-2", "5-1", "6-1").forEachIndexed { idx, s ->
            val tv = UiStyle.chip(context, s, false, UiStyle.BG_CHIP_ACTIVE, UiStyle.GOLD, 9.5f, 3, 4) {
                session.updateStateAsync(onResultReady = { uiHandler.post { updateStickyAndBadge(); if (session.activeTab == 2) refreshTab3InPlace() } }) { it.copy(stage = s) }
                refreshContextChips()
            }
            stageChips[s] = tv
            stageRow.addView(tv, LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { if (idx > 0) marginStart = UiStyle.dp(context, 3) })
        }
        ctxCard.addView(stageRow, UiStyle.lpMatchWrap(2, 3, context))

        val lvBtns = (4..11).map { lv ->
            val tv = UiStyle.chip(context, "C$lv", false, UiStyle.BG_CHIP_ACTIVE, UiStyle.GOLD, 9.5f, 2, 3) {
                session.updateStateAsync(onResultReady = { uiHandler.post { updateStickyAndBadge(); vipRenderer.syncLevelFromSession() } }) { it.copy(level = lv) }
                refreshContextChips()
            }
            levelChips[lv] = tv
            tv
        }
        ctxCard.addView(UiStyle.buildChipFlow(context, lvBtns, columns = 8, gapDp = 2), UiStyle.lpMatchWrap(0, 3, context))

        val hpRow = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        HpStatus.entries.forEachIndexed { idx, hp ->
            val tv = UiStyle.chip(context, hp.labelVi, false, if (hp == HpStatus.LOW) UiStyle.BG_RED_SOFT else UiStyle.BG_CHIP_ACTIVE, if (hp == HpStatus.LOW) UiStyle.RED else UiStyle.GOLD, 9.5f, 3, 3) {
                session.updateStateAsync(onResultReady = { uiHandler.post { updateStickyAndBadge() } }) { it.copy(hpStatus = hp) }
                refreshContextChips()
            }
            hpChips[hp] = tv
            hpRow.addView(tv, LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { if (idx > 0) marginStart = UiStyle.dp(context, 3) })
        }
        ctxCard.addView(hpRow, UiStyle.lpMatchWrap(0, 3, context))

        val sgRow = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        StreakType.entries.forEach { s ->
            val tv = UiStyle.chip(context, s.labelVi, false, UiStyle.BG_CHIP_ACTIVE, UiStyle.CYAN, 9.1f, 2, 3) {
                session.updateStateAsync(onResultReady = { uiHandler.post { updateStickyAndBadge() } }) { it.copy(streak = s) }
                refreshContextChips()
            }
            streakChips[s] = tv
            sgRow.addView(tv, LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = UiStyle.dp(context, 2) })
        }
        GoldBucket.entries.forEach { g ->
            val tv = UiStyle.chip(context, g.labelVi, false, UiStyle.BG_GOLD_SOFT, UiStyle.GOLD, 9.1f, 2, 3) {
                session.updateStateAsync(onResultReady = { uiHandler.post { updateStickyAndBadge() } }) { it.copy(goldBucket = g, econRich = g == GoldBucket.HIGH_GT50) }
                refreshContextChips()
            }
            goldChips[g] = tv
            sgRow.addView(tv, LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = UiStyle.dp(context, 2) })
        }
        ctxCard.addView(sgRow, UiStyle.lpMatchWrap(0, 3, context))

        extraSlotChip = UiStyle.chip(context, "+1 Slot (Vương Miện Chiến Thuật)", false, UiStyle.BG_PURPLE_SOFT, UiStyle.PURPLE, 9.8f, 6, 3) {
            session.updateStateAsync(onResultReady = { uiHandler.post { updateStickyAndBadge() } }) { it.copy(extraSlot = !it.extraSlot) }
            refreshContextChips()
        }
        ctxCard.addView(extraSlotChip)
        root.addView(ctxCard, UiStyle.lpMatchWrap(0, 6, context))

        // Block B: Unlimited Emblems (built ONCE!)
        val embCard = UiStyle.card(context)
        embHeaderTv = UiStyle.text(context, "B. Ấn (0) — Không giới hạn • Chạm chip luôn +1", 11f, UiStyle.GOLD, bold = true)
        embCard.addView(embHeaderTv)
        val kindRow = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        embKindDummyChip = UiStyle.chip(context, "Mặc định: Ấn Đá", true, UiStyle.BG_CHIP_ACTIVE, UiStyle.CYAN, 9.8f) {
            defaultEmblemKind = EmblemKind.DUMMY; refreshEmblemKindRow()
        }
        embKindLooseChip = UiStyle.chip(context, "Mặc định: Ấn Rời", false, UiStyle.BG_GOLD_SOFT, UiStyle.GOLD, 9.8f) {
            defaultEmblemKind = EmblemKind.LOOSE; refreshEmblemKindRow()
        }
        kindRow.addView(embKindDummyChip, LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = UiStyle.dp(context, 4) })
        kindRow.addView(embKindLooseChip, LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        embCard.addView(kindRow, UiStyle.lpMatchWrap(3, 3, context))

        val embScroll = HorizontalScrollView(context).apply { isHorizontalScrollBarEnabled = false }
        embScroll.addView(embTagStrip)
        embCard.addView(embScroll, UiStyle.lpMatchWrap(0, 4, context))
        embCard.addView(makeSearchBox("Tìm Ấn không dấu...", "") { q -> emblemQuery = q; filterEmblemPool() }, UiStyle.lpMatchWrap(0, 4, context))

        val embGrid = GridLayout(context).apply { columnCount = 4 }
        sd.emblems.forEach { e ->
            val tv = UiStyle.chip(context, e.traitNameVi, false, UiStyle.BG_GOLD_SOFT, UiStyle.GOLD, 9.4f, 3, 4) {
                session.updateStateAsync(onResultReady = { uiHandler.post { updateStickyAndBadge() } }) { it.addEmblem(e.traitId, defaultEmblemKind) }
                refreshSingleEmblemChip(e.traitId)
                refreshEmblemTags()
            }
            embChips[e.traitId] = tv
            embNorms[e.traitId] = TextNorm.normalizeVi("${e.traitNameVi} ${e.traitNameEn}")
            val lp = GridLayout.LayoutParams().apply {
                width = 0
                columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f)
                setMargins(UiStyle.dp(context, 1.5f), UiStyle.dp(context, 1.5f), UiStyle.dp(context, 1.5f), UiStyle.dp(context, 1.5f))
            }
            embGrid.addView(tv, lp)
        }
        embCard.addView(embGrid)
        root.addView(embCard, UiStyle.lpMatchWrap(0, 6, context))

        // Block C: Unlimited Items (122 chips built ONCE!)
        val itemCard = UiStyle.card(context)
        itemHeaderTv = UiStyle.text(context, "C. Trang Bị (0 món) — Chạm chip luôn +1 (tối đa 9/món)", 11f, UiStyle.CYAN, bold = true)
        itemCard.addView(itemHeaderTv)
        val itemScroll = HorizontalScrollView(context).apply { isHorizontalScrollBarEnabled = false }
        itemScroll.addView(itemTagStrip)
        itemCard.addView(itemScroll, UiStyle.lpMatchWrap(3, 4, context))

        val catRow = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        listOf(ItemCategory.COMPONENT to "Mảnh Đồ", ItemCategory.CRAFTED to "Đồ Đã Ghép", ItemCategory.ARTIFACT to "Tạo Tác & Ánh Sáng").forEachIndexed { idx, (cat, lbl) ->
            val tv = UiStyle.chip(context, lbl, false, UiStyle.BG_CYAN_SOFT, UiStyle.CYAN, 9.5f, 3, 4) {
                itemCatTab = cat
                filterItemPool()
            }
            itemCatChips[cat] = tv
            catRow.addView(tv, LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { if (idx > 0) marginStart = UiStyle.dp(context, 3) })
        }
        itemCard.addView(catRow, UiStyle.lpMatchWrap(2, 4, context))
        itemCard.addView(makeSearchBox("Tìm mảnh/đồ không dấu...", "") { q -> itemQuery = q; filterItemPool() }, UiStyle.lpMatchWrap(0, 4, context))

        val itemGrid = GridLayout(context).apply { columnCount = 3 }
        sd.items.forEach { it ->
            val tv = UiStyle.chip(context, it.nameVi, false, UiStyle.BG_CYAN_SOFT, UiStyle.CYAN, 9.2f, 2, 4) {
                session.updateStateAsync(onResultReady = { uiHandler.post { updateStickyAndBadge() } }) { cur -> cur.addItem(it.apiName) }
                refreshSingleItemChip(it.apiName)
                refreshItemTags()
            }
            itemChips[it.apiName] = tv
            itemCats[it.apiName] = it.category
            itemNorms[it.apiName] = TextNorm.normalizeVi("${it.nameVi} ${it.nameEn}")
            val lp = GridLayout.LayoutParams().apply {
                width = 0
                columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f)
                setMargins(UiStyle.dp(context, 1.5f), UiStyle.dp(context, 1.5f), UiStyle.dp(context, 1.5f), UiStyle.dp(context, 1.5f))
            }
            itemGrid.addView(tv, lp)
        }
        itemCard.addView(itemGrid)
        root.addView(itemCard, UiStyle.lpMatchWrap(0, 6, context))

        // Block D: Unlimited Owned Champions (94 chips built ONCE!)
        val champCard = UiStyle.card(context)
        champHeaderTv = UiStyle.text(context, "D. Tướng Đang Có (0) — Chạm: 1★→2★→3★ (giữ 3★)", 11f, UiStyle.GREEN, bold = true)
        champCard.addView(champHeaderTv)
        val champScroll = HorizontalScrollView(context).apply { isHorizontalScrollBarEnabled = false }
        champScroll.addView(champTagStrip)
        champCard.addView(champScroll, UiStyle.lpMatchWrap(3, 4, context))

        val costRow = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        listOf(0 to "Tất cả", 1 to "1g", 2 to "2g", 3 to "3g", 4 to "4g", 5 to "5g", 7 to "7g").forEachIndexed { idx, (c, lbl) ->
            val tv = UiStyle.chip(context, lbl, false, UiStyle.BG_CHIP_ACTIVE, UiStyle.costColor(c), 9.2f, 2, 3) {
                champCostFilter = c
                filterChampPool()
            }
            champCostChips[c] = tv
            costRow.addView(tv, LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { if (idx > 0) marginStart = UiStyle.dp(context, 2) })
        }
        champCard.addView(costRow, UiStyle.lpMatchWrap(2, 4, context))
        champCard.addView(makeSearchBox("Tìm tướng không dấu...", "") { q -> champQuery = q; filterChampPool() }, UiStyle.lpMatchWrap(0, 4, context))

        val champGrid = GridLayout(context).apply { columnCount = 4 }
        sd.champions.forEach { ch ->
            val tv = UiStyle.chip(context, ch.nameVi, false, UiStyle.BG_GOLD_SOFT, UiStyle.costColor(ch.cost), 9.1f, 2, 4) {
                session.updateStateAsync(onResultReady = { uiHandler.post { updateStickyAndBadge() } }) { cur -> cur.upgradeChamp(ch.apiName) }
                refreshSingleChampChip(ch.apiName)
                refreshChampTags()
            }
            champChips[ch.apiName] = tv
            champCosts[ch.apiName] = ch.cost
            champNorms[ch.apiName] = TextNorm.normalizeVi("${ch.nameVi} ${ch.nameEn}")
            val lp = GridLayout.LayoutParams().apply {
                width = 0
                columnSpec = GridLayout.spec(GridLayout.UNDEFINED, 1f)
                setMargins(UiStyle.dp(context, 1.5f), UiStyle.dp(context, 1.5f), UiStyle.dp(context, 1.5f), UiStyle.dp(context, 1.5f))
            }
            champGrid.addView(tv, lp)
        }
        champCard.addView(champGrid)
        root.addView(champCard, UiStyle.lpMatchWrap(0, 4, context))
        return root
    }

    private fun refreshTab2InPlace() {
        refreshContextChips()
        refreshEmblemKindRow()
        embChips.keys.forEach { refreshSingleEmblemChip(it) }
        refreshEmblemTags()
        filterEmblemPool()
        itemChips.keys.forEach { refreshSingleItemChip(it) }
        refreshItemTags()
        filterItemPool()
        champChips.keys.forEach { refreshSingleChampChip(it) }
        refreshChampTags()
        filterChampPool()
    }

    private fun refreshContextChips() {
        val st = session.state
        ctxHeaderTv.text = "A. Bối Cảnh (${st.stage} • Cấp ${st.level} • ${st.hpStatus.labelVi})"
        stageChips.forEach { (s, tv) -> styleChip(tv, st.stage == s, UiStyle.BG_CHIP_ACTIVE, UiStyle.GOLD, UiStyle.TEXT_SECONDARY) }
        levelChips.forEach { (lv, tv) -> styleChip(tv, st.level == lv, UiStyle.BG_CHIP_ACTIVE, UiStyle.GOLD, UiStyle.TEXT_SECONDARY) }
        hpChips.forEach { (hp, tv) -> styleChip(tv, st.hpStatus == hp, if (hp == HpStatus.LOW) UiStyle.BG_RED_SOFT else UiStyle.BG_CHIP_ACTIVE, if (hp == HpStatus.LOW) UiStyle.RED else UiStyle.GOLD, UiStyle.TEXT_SECONDARY) }
        streakChips.forEach { (s, tv) -> styleChip(tv, st.streak == s, UiStyle.BG_CHIP_ACTIVE, UiStyle.CYAN, UiStyle.TEXT_SECONDARY) }
        goldChips.forEach { (g, tv) -> styleChip(tv, st.goldBucket == g, UiStyle.BG_GOLD_SOFT, UiStyle.GOLD, UiStyle.TEXT_SECONDARY) }
        styleChip(extraSlotChip, st.extraSlot, UiStyle.BG_PURPLE_SOFT, UiStyle.PURPLE, UiStyle.TEXT_SECONDARY)
    }

    private fun refreshEmblemKindRow() {
        styleChip(embKindDummyChip, defaultEmblemKind == EmblemKind.DUMMY, UiStyle.BG_CHIP_ACTIVE, UiStyle.CYAN, UiStyle.TEXT_SECONDARY)
        styleChip(embKindLooseChip, defaultEmblemKind == EmblemKind.LOOSE, UiStyle.BG_GOLD_SOFT, UiStyle.GOLD, UiStyle.TEXT_SECONDARY)
    }

    private fun refreshSingleEmblemChip(traitId: String) {
        val tv = embChips[traitId] ?: return
        val name = sd.traitsById[traitId]?.nameVi ?: traitId
        val total = session.state.emblems.filter { it.traitId == traitId }.sumOf { it.count }
        tv.text = if (total > 0) "$name ×$total" else name
        styleChip(tv, total > 0, UiStyle.BG_GOLD_SOFT, UiStyle.GOLD, UiStyle.TEXT_SECONDARY)
    }

    private fun refreshEmblemTags() {
        val list = session.state.emblems
        embHeaderTv.text = "B. Ấn (${list.sumOf { it.count }}) — Không giới hạn • Chạm chip luôn +1"
        embTagStrip.removeAllViews() // Small tag row only!
        list.forEach { emb ->
            val name = sd.traitsById[emb.traitId]?.nameVi ?: emb.traitId
            val col = if (emb.kind == EmblemKind.LOOSE) UiStyle.GOLD else UiStyle.CYAN
            embTagStrip.addView(makeTagWithControls(
                label = "$name [${emb.kind.shortVi}] ×${emb.count}",
                color = col,
                onLabelClick = {
                    val nk = if (emb.kind == EmblemKind.DUMMY) EmblemKind.LOOSE else EmblemKind.DUMMY
                    session.updateStateAsync(onResultReady = { uiHandler.post { updateStickyAndBadge() } }) { cur ->
                        cur.copy(emblems = cur.emblems.map { if (it.traitId == emb.traitId && it.kind == emb.kind) it.copy(kind = nk) else it })
                    }
                    refreshEmblemTags()
                },
                onMinus = {
                    session.updateStateAsync(onResultReady = { uiHandler.post { updateStickyAndBadge() } }) { it.decrementEmblem(emb.traitId, emb.kind) }
                    refreshSingleEmblemChip(emb.traitId); refreshEmblemTags()
                },
                onRemove = {
                    session.updateStateAsync(onResultReady = { uiHandler.post { updateStickyAndBadge() } }) { cur ->
                        cur.copy(emblems = cur.emblems.filterNot { it.traitId == emb.traitId && it.kind == emb.kind })
                    }
                    refreshSingleEmblemChip(emb.traitId); refreshEmblemTags()
                }
            ), UiStyle.lpWrap(endDp = 4, ctx = context))
        }
    }

    private fun filterEmblemPool() {
        val qNorm = TextNorm.normalizeVi(emblemQuery)
        embChips.forEach { (tid, tv) ->
            tv.visibility = if (qNorm.isEmpty() || embNorms[tid].orEmpty().contains(qNorm)) View.VISIBLE else View.GONE
        }
    }

    private fun refreshSingleItemChip(itemId: String) {
        val tv = itemChips[itemId] ?: return
        val name = sd.itemsById[itemId]?.nameVi ?: itemId
        val cnt = session.state.itemCounts[itemId] ?: 0
        tv.text = if (cnt > 0) "$name ×$cnt" else name
        styleChip(tv, cnt > 0, UiStyle.BG_CYAN_SOFT, UiStyle.CYAN, UiStyle.TEXT_SECONDARY)
    }

    private fun refreshItemTags() {
        val map = session.state.itemCounts
        itemHeaderTv.text = "C. Trang Bị (${map.values.sum()} món) — Chạm chip luôn +1 (tối đa 9/món)"
        itemTagStrip.removeAllViews()
        map.forEach { (iid, cnt) ->
            val name = sd.itemsById[iid]?.nameVi ?: iid
            itemTagStrip.addView(makeTagWithControls(
                label = "$name ×$cnt",
                color = UiStyle.CYAN,
                onLabelClick = {},
                onMinus = {
                    session.updateStateAsync(onResultReady = { uiHandler.post { updateStickyAndBadge() } }) { it.decrementItem(iid) }
                    refreshSingleItemChip(iid); refreshItemTags()
                },
                onRemove = {
                    session.updateStateAsync(onResultReady = { uiHandler.post { updateStickyAndBadge() } }) { it.copy(itemCounts = it.itemCounts - iid) }
                    refreshSingleItemChip(iid); refreshItemTags()
                }
            ), UiStyle.lpWrap(endDp = 4, ctx = context))
        }
    }

    private fun filterItemPool() {
        itemCatChips.forEach { (cat, tv) ->
            val sel = itemCatTab == cat || (cat == ItemCategory.ARTIFACT && itemCatTab == ItemCategory.RADIANT)
            styleChip(tv, sel, UiStyle.BG_CYAN_SOFT, UiStyle.CYAN, UiStyle.TEXT_SECONDARY)
        }
        val qNorm = TextNorm.normalizeVi(itemQuery)
        itemChips.forEach { (iid, tv) ->
            val c = itemCats[iid] ?: ItemCategory.CRAFTED
            val catOk = if (itemCatTab == ItemCategory.ARTIFACT) c == ItemCategory.ARTIFACT || c == ItemCategory.RADIANT else c == itemCatTab
            tv.visibility = if (catOk && (qNorm.isEmpty() || itemNorms[iid].orEmpty().contains(qNorm))) View.VISIBLE else View.GONE
        }
    }

    private fun refreshSingleChampChip(champId: String) {
        val tv = champChips[champId] ?: return
        val ch = sd.champsById[champId] ?: return
        val stars = session.state.ownedChamps[champId] ?: 0
        tv.text = if (stars > 0) "${ch.nameVi} ${"★".repeat(stars)}" else ch.nameVi
        styleChip(tv, stars > 0, UiStyle.BG_GOLD_SOFT, UiStyle.costColor(ch.cost), UiStyle.costColor(ch.cost))
        if (stars > 0) tv.setTextColor(UiStyle.GOLD)
    }

    private fun refreshChampTags() {
        val map = session.state.ownedChamps
        champHeaderTv.text = "D. Tướng Đang Có (${map.size}) — Chạm: 1★→2★→3★ (giữ 3★)"
        champTagStrip.removeAllViews()
        map.forEach { (cid, stars) ->
            val name = sd.champsById[cid]?.nameVi ?: cid
            champTagStrip.addView(makeTagWithControls(
                label = "$name ${"★".repeat(stars)}",
                color = UiStyle.GOLD,
                onLabelClick = {},
                onMinus = {
                    session.updateStateAsync(onResultReady = { uiHandler.post { updateStickyAndBadge() } }) { it.downgradeChamp(cid) }
                    refreshSingleChampChip(cid); refreshChampTags()
                },
                onRemove = {
                    session.updateStateAsync(onResultReady = { uiHandler.post { updateStickyAndBadge() } }) { it.copy(ownedChamps = it.ownedChamps - cid) }
                    refreshSingleChampChip(cid); refreshChampTags()
                }
            ), UiStyle.lpWrap(endDp = 4, ctx = context))
        }
    }

    private fun filterChampPool() {
        champCostChips.forEach { (c, tv) -> styleChip(tv, champCostFilter == c, UiStyle.BG_CHIP_ACTIVE, UiStyle.costColor(c), UiStyle.TEXT_SECONDARY) }
        val qNorm = TextNorm.normalizeVi(champQuery)
        champChips.forEach { (cid, tv) ->
            val cost = champCosts[cid] ?: 1
            val cOk = champCostFilter == 0 || cost == champCostFilter
            tv.visibility = if (cOk && (qNorm.isEmpty() || champNorms[cid].orEmpty().contains(qNorm))) View.VISIBLE else View.GONE
        }
    }

    // ==================== TAB 3 BUILD ONCE + IN-PLACE REFRESH ====================
    private fun buildTab3Once(): LinearLayout {
        val root = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }

        enginePerfTv = UiStyle.text(context, "", 9.3f, UiStyle.CYAN, bold = true)
        root.addView(enginePerfTv, UiStyle.lpMatchWrap(0, 3, context))

        val topRow = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL }
        repeat(3) { idx ->
            val card = UiStyle.card(context, UiStyle.BG_CARD, UiStyle.STROKE_SUBTLE)
            val titleTv = UiStyle.text(context, "", 9.4f, UiStyle.GOLD, bold = true)
            val nameTv = UiStyle.text(context, "", 10f, UiStyle.TEXT_PRIMARY, bold = true)
            val subTv = UiStyle.text(context, "", 8.9f, UiStyle.GREEN)
            val pinBtn = UiStyle.chip(context, "📌 Ghim", false, UiStyle.BG_GOLD_SOFT, UiStyle.GOLD, 9f, 5, 2) {
                session.topResults.getOrNull(idx)?.let { onPinMiniHud(it.spec.id) }
            }
            card.addView(titleTv); card.addView(nameTv); card.addView(subTv)
            card.addView(pinBtn, UiStyle.lpMatchWrap(3, 0, context))
            card.setOnClickListener {
                session.selectedCompIdx = idx
                showLevel8Preview = false
                refreshTab3InPlace()
            }
            topCards.add(TopCompCardRef(card, titleTv, nameTv, subTv, pinBtn))
            topRow.addView(card, LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f).apply {
                if (idx > 0) marginStart = UiStyle.dp(context, 4)
            })
        }
        root.addView(topRow, UiStyle.lpMatchWrap(0, 5, context))

        paramHintsCard = UiStyle.card(context, UiStyle.BG_PURPLE_SOFT, UiStyle.PURPLE)
        paramHintsTv = UiStyle.text(context, "", 9.6f, UiStyle.TEXT_PRIMARY, bold = true)
        paramHintsCard.addView(paramHintsTv)
        root.addView(paramHintsCard, UiStyle.lpMatchWrap(0, 5, context))

        lowHpCard = UiStyle.card(context, UiStyle.BG_RED_SOFT, UiStyle.RED)
        lowHpCard.addView(UiStyle.text(context, "🚨 KẾ HOẠCH CỨU TOP 4 (MÁU <35)", 10.8f, UiStyle.RED, bold = true))
        lowHpTv = UiStyle.text(context, "", 10f, UiStyle.TEXT_PRIMARY)
        lowHpCard.addView(lowHpTv)
        root.addView(lowHpCard, UiStyle.lpMatchWrap(0, 5, context))

        // Block 1: Final Board
        val b1 = UiStyle.card(context)
        val bh = LinearLayout(context).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        boardTitleTv = UiStyle.text(context, "", 11f, UiStyle.GOLD, bold = true)
        boardToggleBtn = UiStyle.chip(context, "Bàn Giữ Máu 8", false, UiStyle.BG_CYAN_SOFT, UiStyle.CYAN, 9.2f, 5, 2) {
            showLevel8Preview = !showLevel8Preview
            refreshTab3InPlace()
        }
        bh.addView(boardTitleTv, LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        bh.addView(boardToggleBtn)
        b1.addView(bh, UiStyle.lpMatchWrap(0, 3, context))
        boardBodyTv = UiStyle.text(context, "", 10f, UiStyle.TEXT_PRIMARY)
        b1.addView(boardBodyTv)
        root.addView(b1, UiStyle.lpMatchWrap(0, 5, context))

        // Block 2: Traits & Emblems
        val b2 = UiStyle.card(context)
        b2.addView(UiStyle.text(context, "2. Kiểm Toán Hệ & Ấn (Live Math)", 11f, UiStyle.GOLD, bold = true))
        traitsBodyTv = UiStyle.text(context, "", 9.7f, UiStyle.TEXT_PRIMARY)
        b2.addView(traitsBodyTv)
        root.addView(b2, UiStyle.lpMatchWrap(0, 5, context))

        // Block 3: Dynamic Unlock Boards & Stage Roadmap
        val b3 = UiStyle.card(context)
        unlockStageTitleTv = UiStyle.text(context, "", 11f, UiStyle.GOLD, bold = true)
        b3.addView(unlockStageTitleTv)
        smeechBox = UiStyle.card(context, UiStyle.BG_GOLD_SOFT, UiStyle.ORANGE)
        smeechTextTv = UiStyle.text(context, "", 9.5f, UiStyle.TEXT_PRIMARY)
        smeechBox.addView(smeechTextTv)
        b3.addView(smeechBox, UiStyle.lpMatchWrap(2, 3, context))
        ladderBox = UiStyle.card(context, UiStyle.BG_PURPLE_SOFT, UiStyle.PURPLE)
        ladderTextTv = UiStyle.text(context, "", 9.4f, UiStyle.TEXT_PRIMARY)
        ladderBox.addView(ladderTextTv)
        b3.addView(ladderBox, UiStyle.lpMatchWrap(2, 3, context))
        specialTipsTv = UiStyle.text(context, "", 9.6f, UiStyle.ORANGE, bold = true)
        b3.addView(specialTipsTv)
        stageBodyTv = UiStyle.text(context, "", 9.7f, UiStyle.TEXT_SECONDARY)
        b3.addView(stageBodyTv)
        root.addView(b3, UiStyle.lpMatchWrap(0, 5, context))

        // Block 4: Crafts & Anti-Overlap
        val b4 = UiStyle.card(context)
        b4.addView(UiStyle.text(context, "4. Ghép Mảnh Đồ & Cảnh Báo CẤM/NÉ", 11f, UiStyle.GOLD, bold = true))
        craftBodyTv = UiStyle.text(context, "", 9.6f, UiStyle.TEXT_PRIMARY)
        b4.addView(craftBodyTv)
        warnBox = UiStyle.card(context, UiStyle.BG_RED_SOFT, UiStyle.RED)
        warnBox.addView(UiStyle.text(context, "🚫 CẤM / NÉ (Zero-Overlap Audit):", 10f, UiStyle.RED, bold = true))
        warnBodyTv = UiStyle.text(context, "", 9.4f, UiStyle.TEXT_PRIMARY)
        warnBox.addView(warnBodyTv)
        b4.addView(warnBox, UiStyle.lpMatchWrap(4, 0, context))
        root.addView(b4, UiStyle.lpMatchWrap(0, 5, context))

        // Block 5: Positioning
        val b5 = UiStyle.card(context)
        b5.addView(UiStyle.text(context, "5. Xếp Bài Sống Còn", 11f, UiStyle.GOLD, bold = true))
        posBodyTv = UiStyle.text(context, "", 9.7f, UiStyle.TEXT_SECONDARY)
        b5.addView(posBodyTv)
        root.addView(b5, UiStyle.lpMatchWrap(0, 4, context))
        return root
    }

    private fun refreshTab3InPlace() {
        val results = session.topResults
        val ms = String.format("%.2f", session.lastEvalTimeUs / 1000.0)
        enginePerfTv.text = "⚡ Engine: ${session.lastEngineMode} Core • Thời gian giải: ${ms}ms • Zero-Rebuild UI"
        if (results.isEmpty()) return

        val st = session.state
        topCards.forEachIndexed { idx, ref ->
            val res = results.getOrNull(idx)
            if (res == null) {
                ref.card.visibility = View.GONE
            } else {
                ref.card.visibility = View.VISIBLE
                val sel = idx == session.selectedCompIdx
                ref.card.background = UiStyle.box(
                    if (sel) Color.parseColor("#442563EB") else UiStyle.BG_CARD,
                    UiStyle.dp(context, 10),
                    if (sel) UiStyle.GOLD else UiStyle.STROKE_SUBTLE,
                    UiStyle.dp(context, if (sel) 1.5f else 1f)
                )
                ref.titleTv.text = "#${idx + 1} [${res.spec.tier}] ${res.spec.playstyle.labelVi}"
                ref.titleTv.setTextColor(UiStyle.gradeColor(res.spec.tier))
                ref.nameTv.text = res.spec.nameVi
                ref.subTv.text = "${res.reasonTagVi} • EV ${res.score.total.toInt()}"
                styleChip(ref.pinBtn, session.pinnedCompId == res.spec.id, UiStyle.BG_GOLD_SOFT, UiStyle.GOLD, UiStyle.TEXT_SECONDARY)
            }
        }

        val hints = session.paramHintsVi
        paramHintsCard.visibility = if (hints.isNotEmpty()) View.VISIBLE else View.GONE
        paramHintsTv.text = hints.joinToString("\n")

        val solved = results[session.selectedCompIdx.coerceIn(0, results.lastIndex)]
        val audit = solved.audit
        val spec = solved.spec

        lowHpCard.visibility = if (st.hpStatus == HpStatus.LOW) View.VISIBLE else View.GONE
        lowHpTv.text = spec.stageGuides.lowHpPivot

        // Block 1
        boardToggleBtn.visibility = if (spec.targetLevel >= 9) View.VISIBLE else View.GONE
        boardToggleBtn.text = if (showLevel8Preview) "Xem Bàn ${spec.targetLevel}" else "Bàn Giữ Máu 8"
        if (showLevel8Preview && spec.targetLevel >= 9) {
            boardTitleTv.text = "1. Bàn Giữ Máu Cấp 8 (${spec.level8Board.size} tướng)"
            boardBodyTv.text = spec.level8Board.mapIndexedNotNull { i, cid ->
                val ch = sd.champsById[cid] ?: return@mapIndexedNotNull null
                val own = st.ownedChamps[cid] ?: 0
                "${i + 1}. ${ch.nameVi} (${ch.cost}g) · ${ch.traitsVi.joinToString(" · ")}${if (own > 0) " [Có ${"★".repeat(own)}]" else ""}"
            }.joinToString("\n")
        } else {
            boardTitleTv.text = "1. Bàn Đích Sạch Cấp ${spec.targetLevel} (${audit.totalSlotsUsed}/${audit.targetSlots} slot)"
            boardBodyTv.text = audit.finalBoard.mapIndexed { i, u ->
                val stars = if (u.ownedStars > 0) " [Có ${"★".repeat(u.ownedStars)}]" else ""
                val slotTag = if (u.champion.slotSize > 1) " [${u.champion.slotSize} Slot]" else ""
                val uTag = when { u.needsEarlyStack -> " [Cần tích sớm!]"; u.needsInstantUnlock -> " [Mở 1 vòng]"; else -> "" }
                "${i + 1}. ${u.champion.nameVi} (${u.champion.cost}g)$slotTag [${u.champion.traitsVi.joinToString(" · ")}] — ${roleVi(u.role)}$stars$uTag"
            }.joinToString("\n")
        }

        // Block 2
        val sb2 = StringBuilder()
        val regText = audit.regularTraits.filter { it.isActive || it.count >= 2 }.joinToString(" • ") {
            "${if (it.isActive) "✓" else "◦"} ${it.nameVi} ${it.count}${if (it.countsByStarLevel) "★" else ""}${if (it.activeBreakpoint > 0) "/${it.activeBreakpoint}" else ""}"
        }
        sb2.append("Hệ Thường (${audit.regularTraits.count { it.isActive }} kích hoạt): ${regText.ifBlank { "—" }}")
        if (audit.uniqueTraits.isNotEmpty()) {
            sb2.append("\nHệ Độc Nhất (không tính Jazz/Smeech/Thứ Hạng): ${audit.uniqueTraits.joinToString(" · ") { it.nameVi }}")
        }
        audit.swapMessages.forEach { sb2.append('\n').append(it) }
        audit.emblemAudits.forEach { sb2.append('\n').append(it.reasonVi) }
        traitsBodyTv.text = sb2.toString()

        // Block 3
        unlockStageTitleTv.text = "3. Đội Hình Mở Khóa Động & Lộ Trình (${st.stage})"
        val sm = audit.smeechUnlockPlan
        if (sm != null) {
            smeechBox.visibility = View.VISIBLE
            smeechTextTv.text = "⚡ BÀN MỞ SMEECH (${sm.totalSlots} slot • ${sm.activeRegularTraitIds.size} Hệ Thường • 0 tướng khóa):\n" +
                "${sm.board.joinToString(" · ") { it.nameVi }}\n${sm.noteVi}"
        } else smeechBox.visibility = View.GONE

        val tl = audit.traitLadderPlan
        if (tl != null) {
            ladderBox.visibility = View.VISIBLE
            val lines = ArrayList<String>()
            lines.add("🪜 THỨ HẠNG [${tl.branch.shortVi}]: ${tl.branch.titleVi}")
            lines.add(tl.warningNoReward10to12Vi)
            tl.aluneHintVi?.let { lines.add(it) }
            lines.add("• Cấp ${tl.level7Plan.level} (${tl.level7Plan.activeRegularTraitIds.size} hệ): ${tl.level7Plan.board.joinToString(" · ") { it.nameVi }}")
            lines.add("• Cấp ${tl.level9Plan.level} (${tl.level9Plan.activeRegularTraitIds.size} hệ): ${tl.level9Plan.board.joinToString(" · ") { it.nameVi }}")
            lines.add("• Cấp ${tl.level10Plan.level} (${tl.level10Plan.activeRegularTraitIds.size} hệ): ${tl.level10Plan.board.joinToString(" · ") { it.nameVi }}")
            lines.add(tl.branchActionVi)
            ladderTextTv.text = lines.joinToString("\n")
        } else ladderBox.visibility = View.GONE

        val tips = listOfNotNull(audit.vladimirSoloTankVi, audit.guFengXayahHintVi)
        specialTipsTv.visibility = if (tips.isNotEmpty()) View.VISIBLE else View.GONE
        specialTipsTv.text = tips.joinToString("\n")

        val curS = st.stage.substringBefore("-").toIntOrNull() ?: 2
        val stLines = listOf(2 to ("Stage 2" to spec.stageGuides.stage2), 3 to ("Stage 3" to spec.stageGuides.stage3), 4 to ("Stage 4" to spec.stageGuides.stage4), 5 to ("Stage 5+" to spec.stageGuides.stage5))
            .map { (n, p) -> "${if (n == curS || (n == 5 && curS >= 5)) "▶ " else "• "}${p.first}: ${p.second}" }
            .toMutableList()
        if (audit.temporaryHolders.isNotEmpty()) {
            stLines.add("Tướng đệm đang tick (bán xả):")
            audit.temporaryHolders.forEach { th -> stLines.add("  • ${th.champion.nameVi} ${"★".repeat(th.stars)}: ${th.sellAdviceVi}") }
        }
        stageBodyTv.text = stLines.joinToString("\n")

        // Block 4
        val sb4 = StringBuilder()
        val cp = audit.craftPlan
        if (cp.craftNow.isNotEmpty()) {
            sb4.append("🔨 Ghép NGAY từ mảnh đang có:\n")
            cp.craftNow.forEach { s ->
                sb4.append("  • ${s.itemNameVi} (${s.compANameVi} + ${s.compBNameVi}) → ${s.targetUnitNameVi}${if (s.isBis) " [BIS]" else ""}\n")
            }
        }
        if (cp.leftoverComponents.isNotEmpty() || cp.carouselPick.isNotEmpty()) {
            val leftStr = cp.leftoverComponents.entries.joinToString(", ") { "${it.value}× ${sd.itemsById[it.key]?.nameVi ?: it.key}" }
            if (leftStr.isNotBlank()) sb4.append("🎯 Mảnh còn dư: $leftStr\n")
            if (cp.carouselPick.isNotEmpty()) sb4.append("   • Ưu tiên Đi Chợ: ${cp.carouselPick.joinToString(", ")}\n")
            if (cp.carouselAvoid.isNotEmpty()) sb4.append("   • TRÁNH nhặt thêm: ${cp.carouselAvoid.joinToString(", ")}\n")
        }
        audit.looseEmblemAssignments.forEach { sb4.append("🏅 $it\n") }
        audit.hitmakerTipVi?.let { sb4.append("$it\n") }
        sb4.append("⚔️ Bộ 3 món BIS:\n")
        audit.unitItemPlans.forEach { plan ->
            val txt = plan.items.joinToString(" · ") { if (it.owned) "✅ ${it.nameVi}" else if (it.craftable) "🔧 ${it.nameVi}" else it.nameVi }
            sb4.append("• ${plan.unitNameVi} (${roleVi(plan.role)}): $txt\n")
        }
        craftBodyTv.text = sb4.toString().trimEnd()

        warnBox.visibility = if (audit.forbiddenWarnings.isNotEmpty()) View.VISIBLE else View.GONE
        warnBodyTv.text = audit.forbiddenWarnings.joinToString("\n") { "• $it" }

        // Block 5
        posBodyTv.text = spec.positioningTips.joinToString("\n") { "• $it" }
    }

    // ==================== HELPERS ====================
    private fun styleChip(tv: TextView, selected: Boolean, activeBg: Int, activeStroke: Int, inactiveText: Int) {
        tv.setTextColor(if (selected) activeStroke else inactiveText)
        tv.paint.isFakeBoldText = selected
        tv.background = UiStyle.box(
            fillColor = if (selected) activeBg else UiStyle.BG_CHIP,
            radiusPx = UiStyle.dp(context, 8),
            strokeColor = if (selected) activeStroke else UiStyle.STROKE_SUBTLE,
            strokePx = UiStyle.dp(context, if (selected) 1.4f else 1f)
        )
    }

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
        row.addView(et, LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        row.addView(UiStyle.chip(context, "×", false, sp = 11f, hPadDp = 7, vPadDp = 4) {
            et.setText(""); onChanged("")
        }, LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
            marginStart = UiStyle.dp(context, 4)
        })
        return row
    }

    private fun roleVi(role: String): String = when (role.uppercase()) {
        "TANK" -> "Tank"; "FIGHTER" -> "Đấu sĩ"; "SUPPORT" -> "Hỗ trợ"; "CARRY" -> "Carry"; else -> role
    }
}
