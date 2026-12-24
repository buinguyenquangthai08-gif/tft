package com.tftcompanion.overlay.overlay

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import com.tftcompanion.overlay.coach.EmblemSource
import com.tftcompanion.overlay.coach.QuickContextChips
import com.tftcompanion.overlay.coach.SelectedEmblem
import com.tftcompanion.overlay.coach.SimpleMarkdownFormatter
import com.tftcompanion.overlay.core.util.TextNorm
import com.tftcompanion.overlay.data.EmblemDef
import com.tftcompanion.overlay.data.StaticGameData
import com.tftcompanion.overlay.data.UnlockableChampion

/**
 * Bảng Chiến Thuật Nổi 2 Tab (nền tối bán trong suốt, thuần View/Kotlin, 0 thư viện UI ngoài):
 * - Tab 1: Chọn Ấn (Đá/Rời, x1/x2, tìm không dấu) + Tướng Khóa Đã Mở + Chip Bối Cảnh + 2 nút hành động.
 * - Tab 2: Hiển thị chiến thuật Top 1 (Markdown badge màu) + Thanh hỏi tiếp / quét lại.
 * - Quản lý động FLAG_NOT_FOCUSABLE: chỉ bật focus khi chạm vào EditText để mở bàn phím, xong trả lại ngay.
 */
@SuppressLint("ViewConstructor")
class CoachPanelView(
    context: Context,
    private val onRequestFocusable: (focusable: Boolean) -> Unit,
    private val onEmblemCountChanged: (count: Int) -> Unit,
    private val onAskFromEmblems: (
        emblems: List<SelectedEmblem>,
        unlocked: List<String>,
        chips: Set<String>,
        note: String
    ) -> Unit,
    private val onScanScreenAndAsk: (
        emblems: List<SelectedEmblem>,
        unlocked: List<String>,
        chips: Set<String>,
        note: String,
        followUp: String
    ) -> Unit,
    private val onFollowUpSend: (
        emblems: List<SelectedEmblem>,
        unlocked: List<String>,
        chips: Set<String>,
        note: String,
        followUp: String
    ) -> Unit,
    private val onNewMatch: () -> Unit,
    private val onCollapse: () -> Unit
) : LinearLayout(context) {

    private var staticData: StaticGameData = StaticGameData()
    private var defaultEmblemSource: EmblemSource = EmblemSource.GOLEM
    private val selectedEmblems = LinkedHashMap<String, SelectedEmblem>()
    private val unlockedChampions = LinkedHashSet<String>()
    private val selectedChips = LinkedHashSet<String>()
    private var unlocksExpanded = false
    private var currentTab = 0

    // Header
    private lateinit var tab1Btn: TextView
    private lateinit var tab2Btn: TextView
    private lateinit var tab1Container: LinearLayout
    private lateinit var tab2Container: LinearLayout

    // Tab 1 widgets
    private lateinit var golemToggleBtn: TextView
    private lateinit var looseToggleBtn: TextView
    private lateinit var selectedTagsScroll: HorizontalScrollView
    private lateinit var selectedTagsRow: LinearLayout
    private lateinit var emblemSearchEdit: EditText
    private lateinit var emblemGridContainer: LinearLayout
    private lateinit var unlockHeaderBtn: TextView
    private lateinit var unlockBodyContainer: LinearLayout
    private lateinit var unlockSearchEdit: EditText
    private lateinit var unlockGridContainer: LinearLayout
    private lateinit var stageChipRow: LinearLayout
    private lateinit var situationChipRow: LinearLayout
    private lateinit var noteEdit: EditText

    // Tab 2 widgets
    private lateinit var loadingBanner: LinearLayout
    private lateinit var loadingText: TextView
    private lateinit var errorBanner: TextView
    private lateinit var resultScroll: ScrollView
    private lateinit var resultText: TextView
    private lateinit var metaFooterText: TextView
    private lateinit var followUpEdit: EditText

    init {
        orientation = VERTICAL
        background = roundedBg("#F00B1120", strokeHex = "#334155", radiusDp = 14)
        setPadding(dp(10), dp(8), dp(10), dp(10))

        // Chạm vùng trống trong panel thì tắt focus EditText và trả lại FLAG_NOT_FOCUSABLE
        setOnTouchListener { _, ev ->
            if (ev.actionMasked == MotionEvent.ACTION_DOWN && !isFocusInEditText()) {
                releaseKeyboardFocus()
            }
            false
        }

        addView(buildHeaderBar())
        tab1Container = buildTab1()
        tab2Container = buildTab2()
        addView(tab1Container, LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f))
        addView(tab2Container, LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f))
        switchTab(0)
    }

    fun bindStaticData(data: StaticGameData) {
        staticData = data
        rebuildEmblemGrid()
        rebuildUnlockGrid()
        updateUnlockHeader()
    }

    fun switchTab(index: Int) {
        currentTab = index
        releaseKeyboardFocus()
        tab1Container.visibility = if (index == 0) View.VISIBLE else View.GONE
        tab2Container.visibility = if (index == 1) View.VISIBLE else View.GONE
        tab1Btn.background = roundedBg(if (index == 0) "#0284C7" else "#1E293B", if (index == 0) "#7DD3FC" else "#334155", 8)
        tab2Btn.background = roundedBg(if (index == 1) "#D97706" else "#1E293B", if (index == 1) "#FDE047" else "#334155", 8)
    }

    fun showLoading(message: String) {
        switchTab(1)
        loadingBanner.visibility = View.VISIBLE
        loadingText.text = message
        errorBanner.visibility = View.GONE
    }

    fun showResult(markdown: String, model: String, usedGrounding: Boolean) {
        switchTab(1)
        loadingBanner.visibility = View.GONE
        errorBanner.visibility = View.GONE
        resultText.text = SimpleMarkdownFormatter.format(markdown)
        val groundTag = if (usedGrounding) "Google Search Live" else "Không search"
        metaFooterText.text = "Model: $model • $groundTag • ${staticData.setName}"
        resultScroll.post { resultScroll.fullScroll(View.FOCUS_UP) }
    }

    fun showError(message: String) {
        switchTab(1)
        loadingBanner.visibility = View.GONE
        errorBanner.visibility = View.VISIBLE
        errorBanner.text = "⚠ $message"
    }

    fun resetMatchState() {
        selectedEmblems.clear()
        unlockedChampions.clear()
        selectedChips.clear()
        emblemSearchEdit.setText("")
        unlockSearchEdit.setText("")
        noteEdit.setText("")
        followUpEdit.setText("")
        loadingBanner.visibility = View.GONE
        errorBanner.visibility = View.GONE
        resultText.text = "Đã xóa dữ liệu ván cũ. Hãy tick Ấn hoặc nhấn giữ bong bóng để Quét 1 chạm."
        metaFooterText.text = "${staticData.setName} • ${staticData.patch}"
        rebuildSelectedTags()
        rebuildEmblemGrid()
        rebuildUnlockGrid()
        updateUnlockHeader()
        rebuildContextChips()
        onEmblemCountChanged(0)
        switchTab(0)
    }

    fun currentEmblems(): List<SelectedEmblem> = selectedEmblems.values.toList()
    fun currentUnlocked(): List<String> = unlockedChampions.toList()
    fun currentChips(): Set<String> = selectedChips.toSet()
    fun currentNote(): String = noteEdit.text?.toString().orEmpty()

    fun releaseKeyboardFocus() {
        val focused = findFocus()
        if (focused is EditText) {
            val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
            imm.hideSoftInputFromWindow(focused.windowToken, 0)
            focused.clearFocus()
        }
        onRequestFocusable(false)
    }

    private fun isFocusInEditText(): Boolean = findFocus() is EditText

    private fun buildHeaderBar(): LinearLayout {
        val bar = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, dp(7))
        }
        tab1Btn = pillButton("1. Chọn Ấn & Quét", "#0284C7") { switchTab(0) }.apply {
            layoutParams = LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(5) }
        }
        tab2Btn = pillButton("2. Chiến Thuật Top 1", "#1E293B") { switchTab(1) }.apply {
            layoutParams = LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(6) }
        }
        val newBtn = pillButton("Ván mới", "#334155") {
            resetMatchState()
            onNewMatch()
        }.apply {
            layoutParams = LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(5) }
        }
        val closeBtn = pillButton("✕", "#7F1D1D") {
            releaseKeyboardFocus()
            onCollapse()
        }.apply {
            minWidth = dp(34)
        }
        bar.addView(tab1Btn)
        bar.addView(tab2Btn)
        bar.addView(newBtn)
        bar.addView(closeBtn)
        return bar
    }

    private fun buildTab1(): LinearLayout {
        val container = LinearLayout(context).apply { orientation = VERTICAL }
        val scroll = ScrollView(context).apply {
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f)
            isVerticalScrollBarEnabled = true
        }
        val body = LinearLayout(context).apply {
            orientation = VERTICAL
            setPadding(0, 0, dp(2), dp(6))
        }

        // Selected emblems summary tags
        selectedTagsRow = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        selectedTagsScroll = HorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = false
            visibility = View.GONE
            setPadding(0, 0, 0, dp(6))
            addView(selectedTagsRow)
        }
        body.addView(selectedTagsScroll)

        // Segmented toggle: Golem vs Loose emblem
        val sourceRow = LinearLayout(context).apply {
            orientation = HORIZONTAL
            setPadding(0, 0, 0, dp(6))
        }
        golemToggleBtn = pillButton("Ấn Người Đá / Hình Nhân", "#0369A1") {
            defaultEmblemSource = EmblemSource.GOLEM
            updateSourceToggleStyles()
        }.apply {
            layoutParams = LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(5) }
        }
        looseToggleBtn = pillButton("Ấn Rời (lắp tướng)", "#1E293B") {
            defaultEmblemSource = EmblemSource.LOOSE
            updateSourceToggleStyles()
        }.apply {
            layoutParams = LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f)
        }
        sourceRow.addView(golemToggleBtn)
        sourceRow.addView(looseToggleBtn)
        body.addView(sourceRow)
        updateSourceToggleStyles()

        // Search emblems (accent-free)
        emblemSearchEdit = focusableEditText("Tìm Ấn không dấu (vd: dung, toc, heart)...") {
            rebuildEmblemGrid()
        }
        body.addView(emblemSearchEdit, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = dp(6)
        })

        // Emblem grid (4 cols landscape)
        emblemGridContainer = LinearLayout(context).apply { orientation = VERTICAL }
        body.addView(emblemGridContainer)

        // Collapsible Unlock Whitelist Picker
        unlockHeaderBtn = pillButton("Tướng khóa đã mở (0) ▼", "#1E293B") {
            unlocksExpanded = !unlocksExpanded
            unlockBodyContainer.visibility = if (unlocksExpanded) View.VISIBLE else View.GONE
            updateUnlockHeader()
        }.apply {
            gravity = Gravity.START or Gravity.CENTER_VERTICAL
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(8)
                bottomMargin = dp(4)
            }
        }
        body.addView(unlockHeaderBtn)

        unlockBodyContainer = LinearLayout(context).apply {
            orientation = VERTICAL
            visibility = View.GONE
        }
        unlockSearchEdit = focusableEditText("Tìm tướng mở khóa (vd: thresh, vlad, smeech)...") {
            rebuildUnlockGrid()
        }
        unlockBodyContainer.addView(unlockSearchEdit, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = dp(5)
        })
        unlockGridContainer = LinearLayout(context).apply { orientation = VERTICAL }
        unlockBodyContainer.addView(unlockGridContainer)
        body.addView(unlockBodyContainer)

        // Quick Context Chips
        body.addView(sectionLabel("Bối cảnh nhanh (chạm bật/tắt)"))
        stageChipRow = LinearLayout(context).apply { orientation = HORIZONTAL }
        body.addView(HorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = false
            setPadding(0, 0, 0, dp(4))
            addView(stageChipRow)
        })
        situationChipRow = LinearLayout(context).apply { orientation = HORIZONTAL }
        body.addView(HorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = false
            setPadding(0, 0, 0, dp(6))
            addView(situationChipRow)
        })
        rebuildContextChips()

        // Optional 1-line note
        noteEdit = focusableEditText("Ghi chú (vd: 36 vàng cấp 6, có Tăng Vốn)...") {}
        body.addView(noteEdit, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))

        scroll.addView(body)
        container.addView(scroll)

        // Bottom pinned 2 primary action buttons
        val bottomActions = LinearLayout(context).apply {
            orientation = HORIZONTAL
            setPadding(0, dp(8), 0, 0)
        }
        val emblemOnlyBtn = pillButton("⚡ Chốt Bài Từ Ấn", "#D97706", textSp = 12.5f) {
            releaseKeyboardFocus()
            onAskFromEmblems(currentEmblems(), currentUnlocked(), currentChips(), currentNote())
        }.apply {
            setPadding(dp(10), dp(11), dp(10), dp(11))
            layoutParams = LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(6) }
        }
        val scanAndAskBtn = pillButton("📸 Quét Màn Hình + Ấn", "#0284C7", textSp = 12.5f) {
            releaseKeyboardFocus()
            onScanScreenAndAsk(currentEmblems(), currentUnlocked(), currentChips(), currentNote(), "")
        }.apply {
            setPadding(dp(10), dp(11), dp(10), dp(11))
            layoutParams = LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f)
        }
        bottomActions.addView(emblemOnlyBtn)
        bottomActions.addView(scanAndAskBtn)
        container.addView(bottomActions)

        return container
    }

    private fun buildTab2(): LinearLayout {
        val container = LinearLayout(context).apply { orientation = VERTICAL }

        loadingBanner = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            visibility = View.GONE
            setPadding(dp(10), dp(8), dp(10), dp(8))
            background = roundedBg("#1E293B", "#38BDF8", 8)
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(6)
            }
        }
        loadingBanner.addView(ProgressBar(context).apply {
            layoutParams = LayoutParams(dp(20), dp(20)).apply { marginEnd = dp(8) }
        })
        loadingText = TextView(context).apply {
            text = "Đang phân tích bản vá live..."
            setTextColor(Color.parseColor("#E0F2FE"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            paint.isFakeBoldText = true
        }
        loadingBanner.addView(loadingText)
        container.addView(loadingBanner)

        errorBanner = TextView(context).apply {
            visibility = View.GONE
            setTextColor(Color.parseColor("#FECACA"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setPadding(dp(10), dp(8), dp(10), dp(8))
            background = roundedBg("#450A0A", "#DC2626", 8)
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(6)
            }
        }
        container.addView(errorBanner)

        resultScroll = ScrollView(context).apply {
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f)
            background = roundedBg("#0F172A", "#1E293B", 10)
            setPadding(dp(10), dp(8), dp(10), dp(8))
        }
        val resultInner = LinearLayout(context).apply { orientation = VERTICAL }
        resultText = TextView(context).apply {
            text = "Chưa có kết quả.\n• Tick Ấn ở Tab 1 → bấm ⚡ Chốt Bài Từ Ấn.\n• Hoặc nhấn giữ bong bóng 0.4s để 📸 Quét màn hình tức thì."
            setTextColor(Color.parseColor("#E2E8F0"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 13.5f)
            setLineSpacing(dp(2).toFloat(), 1.18f)
        }
        metaFooterText = TextView(context).apply {
            setTextColor(Color.parseColor("#64748B"))
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f)
            setPadding(0, dp(10), 0, dp(4))
        }
        resultInner.addView(resultText)
        resultInner.addView(metaFooterText)
        resultScroll.addView(resultInner)
        container.addView(resultScroll)

        // Follow-up bar
        val followRow = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(7), 0, 0)
        }
        followUpEdit = focusableEditText("Hỏi thêm: mở Vladimir rồi, lõi 3 ra ấn X...") {}.apply {
            imeOptions = EditorInfo.IME_ACTION_SEND
            setOnEditorActionListener { _, actionId, _ ->
                if (actionId == EditorInfo.IME_ACTION_SEND) {
                    sendFollowUp()
                    true
                } else false
            }
            layoutParams = LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(5) }
        }
        val sendBtn = pillButton("Gửi", "#16A34A") { sendFollowUp() }.apply {
            setPadding(dp(12), dp(9), dp(12), dp(9))
            layoutParams = LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(5) }
        }
        val rescanBtn = pillButton("📸 Quét lại", "#0284C7") {
            val q = followUpEdit.text?.toString().orEmpty()
            followUpEdit.setText("")
            releaseKeyboardFocus()
            onScanScreenAndAsk(currentEmblems(), currentUnlocked(), currentChips(), currentNote(), q)
        }.apply {
            setPadding(dp(10), dp(9), dp(10), dp(9))
        }
        followRow.addView(followUpEdit)
        followRow.addView(sendBtn)
        followRow.addView(rescanBtn)
        container.addView(followRow)

        return container
    }

    private fun sendFollowUp() {
        val q = followUpEdit.text?.toString()?.trim().orEmpty()
        if (q.isEmpty()) return
        followUpEdit.setText("")
        releaseKeyboardFocus()
        onFollowUpSend(currentEmblems(), currentUnlocked(), currentChips(), currentNote(), q)
    }

    private fun updateSourceToggleStyles() {
        val isGolem = defaultEmblemSource == EmblemSource.GOLEM
        golemToggleBtn.background = roundedBg(if (isGolem) "#0369A1" else "#1E293B", if (isGolem) "#38BDF8" else "#334155", 8)
        looseToggleBtn.background = roundedBg(if (!isGolem) "#B45309" else "#1E293B", if (!isGolem) "#FACC15" else "#334155", 8)
    }

    private fun rebuildSelectedTags() {
        selectedTagsRow.removeAllViews()
        if (selectedEmblems.isEmpty()) {
            selectedTagsScroll.visibility = View.GONE
            return
        }
        selectedTagsScroll.visibility = View.VISIBLE
        selectedEmblems.values.forEach { sel ->
            val bg = if (sel.source == EmblemSource.LOOSE) "#78350F" else "#0C4A6E"
            val stroke = if (sel.source == EmblemSource.LOOSE) "#FACC15" else "#38BDF8"
            val tagWrap = LinearLayout(context).apply {
                orientation = HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                background = roundedBg(bg, stroke, 12)
                setPadding(dp(8), dp(4), dp(6), dp(4))
                layoutParams = LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
                    marginEnd = dp(5)
                }
            }
            val labelTv = TextView(context).apply {
                text = sel.tagLabel()
                setTextColor(Color.WHITE)
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                paint.isFakeBoldText = true
                // Bấm vào tag để đổi nhanh giữa Đá <-> Rời
                setOnClickListener {
                    val toggled = if (sel.source == EmblemSource.GOLEM) EmblemSource.LOOSE else EmblemSource.GOLEM
                    selectedEmblems[sel.apiName] = sel.copy(source = toggled)
                    rebuildSelectedTags()
                    rebuildEmblemGrid()
                }
            }
            val rmTv = TextView(context).apply {
                text = " ×"
                setTextColor(Color.parseColor("#CBD5E1"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
                setPadding(dp(2), 0, dp(2), 0)
                setOnClickListener {
                    selectedEmblems.remove(sel.apiName)
                    rebuildSelectedTags()
                    rebuildEmblemGrid()
                    onEmblemCountChanged(totalEmblemCount())
                }
            }
            tagWrap.addView(labelTv)
            tagWrap.addView(rmTv)
            selectedTagsRow.addView(tagWrap)
        }
    }

    private fun rebuildEmblemGrid() {
        emblemGridContainer.removeAllViews()
        val query = TextNorm.normalizeVi(emblemSearchEdit.text?.toString().orEmpty())
        val filtered = staticData.emblems.filter { e ->
            query.isEmpty() ||
                TextNorm.normalizeVi(e.traitNameVi).contains(query) ||
                TextNorm.normalizeVi(e.nameVi).contains(query) ||
                TextNorm.normalizeVi(e.traitNameEn).contains(query)
        }

        if (filtered.isEmpty()) {
            emblemGridContainer.addView(TextView(context).apply {
                text = "Không tìm thấy Ấn khớp \"$query\""
                setTextColor(Color.parseColor("#94A3B8"))
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
                setPadding(dp(4), dp(6), dp(4), dp(6))
            })
            return
        }

        val cols = 4
        filtered.chunked(cols).forEach { rowItems ->
            val row = LinearLayout(context).apply {
                orientation = HORIZONTAL
                layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                    bottomMargin = dp(4)
                }
            }
            rowItems.forEachIndexed { idx, emb ->
                val chip = buildEmblemChip(emb).apply {
                    layoutParams = LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply {
                        if (idx < cols - 1) marginEnd = dp(4)
                    }
                }
                row.addView(chip)
            }
            repeat(cols - rowItems.size) {
                row.addView(View(context), LayoutParams(0, 1, 1f))
            }
            emblemGridContainer.addView(row)
        }
    }

    private fun buildEmblemChip(emb: EmblemDef): TextView {
        val sel = selectedEmblems[emb.apiName]
        val bgHex = when (sel?.source) {
            EmblemSource.LOOSE -> "#78350F"
            EmblemSource.GOLEM -> "#0C4A6E"
            null -> "#1E293B"
        }
        val strokeHex = when (sel?.source) {
            EmblemSource.LOOSE -> "#FACC15"
            EmblemSource.GOLEM -> "#38BDF8"
            null -> "#334155"
        }
        val label = if (sel != null) {
            val qty = if (sel.count > 1) " x${sel.count}" else ""
            "${emb.traitNameVi}$qty"
        } else {
            emb.traitNameVi
        }
        return TextView(context).apply {
            text = label
            gravity = Gravity.CENTER
            maxLines = 1
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            paint.isFakeBoldText = sel != null
            setPadding(dp(4), dp(8), dp(4), dp(8))
            background = roundedBg(bgHex, strokeHex, 8)
            setOnClickListener {
                val cur = selectedEmblems[emb.apiName]
                when {
                    cur == null -> selectedEmblems[emb.apiName] = SelectedEmblem(
                        apiName = emb.apiName,
                        nameVi = emb.nameVi,
                        traitNameVi = emb.traitNameVi,
                        traitNameEn = emb.traitNameEn,
                        source = defaultEmblemSource,
                        count = 1
                    )
                    cur.count == 1 -> selectedEmblems[emb.apiName] = cur.copy(count = 2)
                    else -> selectedEmblems.remove(emb.apiName)
                }
                rebuildSelectedTags()
                rebuildEmblemGrid()
                onEmblemCountChanged(totalEmblemCount())
            }
        }
    }

    private fun rebuildUnlockGrid() {
        unlockGridContainer.removeAllViews()
        val query = TextNorm.normalizeVi(unlockSearchEdit.text?.toString().orEmpty())
        val filtered = staticData.unlockableChampions.filter { c ->
            query.isEmpty() ||
                TextNorm.normalizeVi(c.nameVi).contains(query) ||
                TextNorm.normalizeVi(c.nameEn).contains(query)
        }

        val cols = 4
        filtered.chunked(cols).forEach { rowItems ->
            val row = LinearLayout(context).apply {
                orientation = HORIZONTAL
                layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                    bottomMargin = dp(4)
                }
            }
            rowItems.forEachIndexed { idx, ch ->
                val chip = buildChampChip(ch).apply {
                    layoutParams = LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply {
                        if (idx < cols - 1) marginEnd = dp(4)
                    }
                }
                row.addView(chip)
            }
            repeat(cols - rowItems.size) {
                row.addView(View(context), LayoutParams(0, 1, 1f))
            }
            unlockGridContainer.addView(row)
        }
    }

    private fun buildChampChip(ch: UnlockableChampion): TextView {
        val active = unlockedChampions.contains(ch.nameVi)
        val strokeHex = when {
            active -> "#4ADE80"
            ch.cost >= 5 -> "#FACC15"
            ch.cost == 4 -> "#C084FC"
            ch.cost == 3 -> "#38BDF8"
            else -> "#334155"
        }
        return TextView(context).apply {
            text = "${ch.nameVi} (${ch.cost}g)"
            gravity = Gravity.CENTER
            maxLines = 1
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.2f)
            paint.isFakeBoldText = active
            setPadding(dp(3), dp(7), dp(3), dp(7))
            background = roundedBg(if (active) "#14532D" else "#1E293B", strokeHex, 7)
            setOnClickListener {
                if (active) unlockedChampions.remove(ch.nameVi) else unlockedChampions.add(ch.nameVi)
                rebuildUnlockGrid()
                updateUnlockHeader()
            }
        }
    }

    private fun updateUnlockHeader() {
        val arrow = if (unlocksExpanded) "▲" else "▼"
        unlockHeaderBtn.text = "Tướng khóa đã mở (${unlockedChampions.size}) $arrow"
    }

    private fun rebuildContextChips() {
        stageChipRow.removeAllViews()
        QuickContextChips.STAGES.forEach { label ->
            stageChipRow.addView(contextChip(label))
        }
        situationChipRow.removeAllViews()
        QuickContextChips.SITUATIONS.forEach { label ->
            situationChipRow.addView(contextChip(label))
        }
    }

    private fun contextChip(label: String): TextView {
        val active = selectedChips.contains(label)
        return TextView(context).apply {
            text = label
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.8f)
            paint.isFakeBoldText = active
            setPadding(dp(9), dp(5), dp(9), dp(5))
            background = roundedBg(if (active) "#4F46E5" else "#1E293B", if (active) "#A5B4FC" else "#334155", 10)
            layoutParams = LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
                marginEnd = dp(5)
            }
            setOnClickListener {
                if (active) selectedChips.remove(label) else selectedChips.add(label)
                rebuildContextChips()
            }
        }
    }

    private fun focusableEditText(hintText: String, onTextChanged: () -> Unit): EditText = EditText(context).apply {
        hint = hintText
        setHintTextColor(Color.parseColor("#64748B"))
        setTextColor(Color.WHITE)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
        setSingleLine(true)
        inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
        imeOptions = EditorInfo.IME_ACTION_DONE
        setPadding(dp(10), dp(7), dp(10), dp(7))
        background = roundedBg("#0F172A", "#475569", 8)

        setOnTouchListener { v, ev ->
            if (ev.actionMasked == MotionEvent.ACTION_UP) {
                onRequestFocusable(true)
                v.post {
                    v.requestFocus()
                    val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
                    imm.showSoftInput(v, InputMethodManager.SHOW_IMPLICIT)
                }
            }
            false
        }
        setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                releaseKeyboardFocus()
                true
            } else false
        }
        addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
            override fun afterTextChanged(s: Editable?) { onTextChanged() }
        })
    }

    private fun sectionLabel(title: String): TextView = TextView(context).apply {
        text = title
        setTextColor(Color.parseColor("#94A3B8"))
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.8f)
        paint.isFakeBoldText = true
        setPadding(dp(2), dp(6), 0, dp(3))
    }

    private fun pillButton(label: String, bgHex: String, textSp: Float = 11.5f, onClick: () -> Unit): TextView =
        TextView(context).apply {
            text = label
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, textSp)
            paint.isFakeBoldText = true
            setPadding(dp(9), dp(7), dp(9), dp(7))
            background = roundedBg(bgHex, "#475569", 8)
            setOnClickListener { onClick() }
        }

    private fun roundedBg(fillHex: String, strokeHex: String, radiusDp: Int): GradientDrawable =
        GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(radiusDp).toFloat()
            setColor(Color.parseColor(fillHex))
            setStroke(dp(1), Color.parseColor(strokeHex))
        }

    private fun totalEmblemCount(): Int = selectedEmblems.values.sumOf { it.count }

    private fun dp(value: Int): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value.toFloat(), resources.displayMetrics).toInt()
}
