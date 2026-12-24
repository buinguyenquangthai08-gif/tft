package com.tftcompanion.overlay.ui

import android.Manifest
import android.app.Activity
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Debug
import android.provider.Settings
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.tftcompanion.overlay.BuildConfig
import com.tftcompanion.overlay.R
import com.tftcompanion.overlay.capture.CaptureService
import com.tftcompanion.overlay.capture.CaptureSnapshot
import com.tftcompanion.overlay.capture.CaptureStateHolder
import com.tftcompanion.overlay.coach.CoachResult
import com.tftcompanion.overlay.coach.GeminiCoachClient
import com.tftcompanion.overlay.coach.ThinkingLevel
import com.tftcompanion.overlay.core.prefs.CoachPrefs
import com.tftcompanion.overlay.data.CDragonRepository
import com.tftcompanion.overlay.data.StaticGameData
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * MainActivity siêu tối giản (4 thẻ):
 * 1. Cấu hình AI Coach (Gemini API Key, Dropdown Model động + nút Tải từ API, ô Model ID tùy chỉnh,
 *    Mức suy luận Low/Medium/High, Google Search Grounding, Test API).
 * 2. Trạng thái Dữ liệu Mùa 19+, RAM PSS & Quyền Overlay/Thông báo.
 * 3. Công tắc "Bật sẵn chế độ Quét màn hình 1 chạm".
 * 4. Nút chính "Bắt đầu / Dừng Bong Bóng Nổi".
 */
class MainActivity : Activity() {

    private val uiScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val geminiClient = GeminiCoachClient()
    private var stateJob: Job? = null

    private lateinit var coachPrefs: CoachPrefs
    private lateinit var cDragonRepo: CDragonRepository
    private var staticData: StaticGameData = StaticGameData()

    private lateinit var apiKeyEdit: EditText
    private lateinit var showKeyBtn: TextView
    private lateinit var modelSpinner: Spinner
    private lateinit var fetchModelsBtn: TextView
    private lateinit var modelListStatus: TextView
    private lateinit var modelEdit: EditText
    private lateinit var heliumChip: TextView
    private val thinkingButtons = mutableMapOf<ThinkingLevel, TextView>()
    private lateinit var groundingSwitch: Switch
    private lateinit var testApiBtn: TextView
    private lateinit var testApiStatus: TextView

    private var modelItems: MutableList<String> = mutableListOf()
    private lateinit var modelAdapter: ArrayAdapter<String>
    private var suppressSpinnerEvent = false
    private var suppressEditWatcher = false
    private var keyVisible = false

    private lateinit var summaryLineText: TextView
    private lateinit var syncBtn: TextView
    private lateinit var permissionRow: LinearLayout
    private lateinit var overlayGrantBtn: TextView
    private lateinit var notifGrantBtn: TextView
    private lateinit var preEnableCaptureSwitch: Switch
    private lateinit var mainActionBtn: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        coachPrefs = CoachPrefs(this)
        cDragonRepo = CDragonRepository(this)
        staticData = cDragonRepo.loadBestAvailable()
        setContentView(buildContentView())
        observeState()
    }

    override fun onResume() {
        super.onResume()
        refreshPermissionsUi()
        renderSummaryLine(CaptureStateHolder.state.value)
    }

    override fun onDestroy() {
        stateJob?.cancel()
        uiScope.cancel()
        super.onDestroy()
    }

    @Deprecated("Dùng Activity API gốc để không kéo androidx.activity/appcompat")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQ_MEDIA_PROJECTION) {
            if (resultCode == RESULT_OK && data != null) {
                val svc = Intent(this, CaptureService::class.java).apply {
                    action = CaptureService.ACTION_ENABLE_CAPTURE
                    putExtra(CaptureService.EXTRA_RESULT_CODE, resultCode)
                    putExtra(CaptureService.EXTRA_RESULT_DATA, data)
                    putExtra(CaptureService.EXTRA_SCAN_AFTER_GRANT, false)
                }
                ContextCompat.startForegroundService(this, svc)
                Toast.makeText(this, "Đã bật Bong Bóng + Quét màn hình 1 chạm", Toast.LENGTH_SHORT).show()
            } else {
                startOverlayOnly()
                Toast.makeText(this, "Mở bong bóng chế độ Tick Ấn (chưa bật chụp màn hình)", Toast.LENGTH_SHORT).show()
            }
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQ_NOTIFICATIONS) {
            refreshPermissionsUi()
        }
    }

    private fun buildContentView(): ScrollView {
        val scroll = ScrollView(this).apply { setBackgroundColor(Color.parseColor("#0F172A")) }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(20), dp(16), dp(24))
        }
        ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(dp(16) + bars.left, dp(16) + bars.top, dp(16) + bars.right, dp(24) + bars.bottom)
            insets
        }

        // Title
        root.addView(text("TFT Companion", 24f, "#F8FAFC", bold = true))
        root.addView(text("1-Tap AI Vision & Emblem Coach • v${BuildConfig.VERSION_NAME}", 12f, "#94A3B8").apply {
            setPadding(0, dp(2), 0, dp(14))
        })

        // Card 1: Gemini AI Coach config
        val aiCard = card()
        aiCard.addView(text("1. Cấu hình AI Coach (Gemini API)", 13.5f, "#FACC15", bold = true))

        val keyRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(8), 0, dp(8))
        }
        apiKeyEdit = EditText(this).apply {
            hint = "Dán Gemini API Key..."
            setText(coachPrefs.apiKey)
            setHintTextColor(Color.parseColor("#64748B"))
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
            setSingleLine(true)
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            setPadding(dp(10), dp(9), dp(10), dp(9))
            background = bg("#0F172A", "#475569", 8)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(5) }
            addTextChangedListener(simpleWatcher { coachPrefs.apiKey = it })
        }
        showKeyBtn = smallBtn("Hiện", "#334155") { toggleKeyVisibility() }.apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(5) }
        }
        val pasteBtn = smallBtn("Dán", "#0369A1") { pasteKeyFromClipboard() }
        keyRow.addView(apiKeyEdit)
        keyRow.addView(showKeyBtn)
        keyRow.addView(pasteBtn)
        aiCard.addView(keyRow)

        // Dropdown chọn Model + nút Tải danh sách Model từ API
        aiCard.addView(text("Chọn Model (tự ưu tiên gemini-helium / 4.x / 3.x)", 11.5f, "#94A3B8").apply {
            setPadding(0, 0, 0, dp(4))
        })
        val modelPickerRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, dp(4))
        }

        modelItems = ensureCurrentModelInList(coachPrefs.cachedModels)
        modelAdapter = object : ArrayAdapter<String>(this, android.R.layout.simple_spinner_item, modelItems) {
            override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
                return (super.getView(position, convertView, parent) as TextView).apply {
                    setTextColor(Color.WHITE)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f)
                    setSingleLine(true)
                    setPadding(dp(8), dp(8), dp(8), dp(8))
                }
            }

            override fun getDropDownView(position: Int, convertView: View?, parent: ViewGroup): View {
                return (super.getDropDownView(position, convertView, parent) as TextView).apply {
                    setBackgroundColor(Color.parseColor("#1E293B"))
                    setTextColor(Color.WHITE)
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f)
                    setPadding(dp(12), dp(11), dp(12), dp(11))
                }
            }
        }
        modelSpinner = Spinner(this).apply {
            adapter = modelAdapter
            background = bg("#0F172A", "#475569", 8)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(6) }
            onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
                override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                    if (suppressSpinnerEvent) return
                    val chosen = modelItems.getOrNull(position) ?: return
                    coachPrefs.modelName = chosen
                    suppressEditWatcher = true
                    modelEdit.setText(chosen)
                    modelEdit.setSelection(chosen.length)
                    suppressEditWatcher = false
                    updateQuickHeliumStyle()
                }

                override fun onNothingSelected(parent: AdapterView<*>?) = Unit
            }
        }
        fetchModelsBtn = smallBtn("Tải danh sách\nModel từ API", "#0284C7") {
            fetchModelsFromApi()
        }.apply {
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
            setPadding(dp(9), dp(6), dp(9), dp(6))
        }
        modelPickerRow.addView(modelSpinner)
        modelPickerRow.addView(fetchModelsBtn)
        aiCard.addView(modelPickerRow)

        modelListStatus = text("Đang hiển thị ${modelItems.size} model (cache cục bộ)", 10.5f, "#64748B").apply {
            setPadding(0, 0, 0, dp(6))
        }
        aiCard.addView(modelListStatus)

        // Nút chọn nhanh gemini-helium + ô nhập tay Model ID tùy chỉnh
        val customRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, dp(8))
        }
        modelEdit = EditText(this).apply {
            hint = "Model ID tùy chỉnh (vd: gemini-helium)"
            setText(coachPrefs.modelName)
            setHintTextColor(Color.parseColor("#64748B"))
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setSingleLine(true)
            setPadding(dp(10), dp(8), dp(10), dp(8))
            background = bg("#0F172A", "#475569", 8)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(6) }
            addTextChangedListener(simpleWatcher { typed ->
                if (suppressEditWatcher) return@simpleWatcher
                val clean = typed.trim().removePrefix("models/")
                if (clean.isNotEmpty()) {
                    coachPrefs.modelName = clean
                    syncSpinnerSelection(clean)
                    updateQuickHeliumStyle()
                }
            })
        }
        heliumChip = smallBtn("Helium", "#4F46E5") {
            selectModel(CoachPrefs.HELIUM_MODEL)
        }
        customRow.addView(modelEdit)
        customRow.addView(heliumChip)
        aiCard.addView(customRow)
        syncSpinnerSelection(coachPrefs.modelName)
        updateQuickHeliumStyle()

        // Mức suy luận (Thinking Level)
        aiCard.addView(text("Mức suy luận (Thinking Level • maxOutputTokens = 4096)", 11.5f, "#94A3B8").apply {
            setPadding(0, 0, 0, dp(5))
        })
        val thinkingRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, 0, 0, dp(8))
        }
        ThinkingLevel.entries.forEachIndexed { idx, level ->
            val btn = smallBtn(level.labelVi, "#1E293B") {
                coachPrefs.thinkingLevel = level
                updateThinkingStyles()
            }.apply {
                setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f)
                setPadding(dp(6), dp(8), dp(6), dp(8))
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    if (idx < ThinkingLevel.entries.lastIndex) marginEnd = dp(5)
                }
            }
            thinkingButtons[level] = btn
            thinkingRow.addView(btn)
        }
        aiCard.addView(thinkingRow)
        updateThinkingStyles()

        // Grounding switch
        val groundRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(2), 0, dp(8))
        }
        groundRow.addView(text("Google Search Grounding (cập nhật live patch)", 12f, "#E2E8F0").apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        groundingSwitch = Switch(this).apply {
            isChecked = coachPrefs.useGrounding
            setOnCheckedChangeListener { _, checked -> coachPrefs.useGrounding = checked }
        }
        groundRow.addView(groundingSwitch)
        aiCard.addView(groundRow)

        testApiBtn = smallBtn("Kiểm tra kết nối API", "#0F766E") { testGeminiConnection() }.apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            setPadding(dp(10), dp(10), dp(10), dp(10))
        }
        testApiStatus = text("", 11.5f, "#94A3B8").apply { setPadding(0, dp(5), 0, 0) }
        aiCard.addView(testApiBtn)
        aiCard.addView(testApiStatus)
        root.addView(aiCard)

        // Card 2: Data status & permissions
        val dataCard = card()
        dataCard.addView(text("2. Dữ liệu & Quyền", 13.5f, "#38BDF8", bold = true))
        summaryLineText = text("", 12.5f, "#E2E8F0", bold = true).apply { setPadding(0, dp(6), 0, dp(8)) }
        dataCard.addView(summaryLineText)

        syncBtn = smallBtn("Đồng bộ danh sách Ấn mới nhất", "#334155") { syncEmblemData() }.apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            setPadding(dp(10), dp(9), dp(10), dp(9))
        }
        dataCard.addView(syncBtn)

        permissionRow = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(8), 0, 0)
        }
        overlayGrantBtn = smallBtn("Cấp quyền hiển thị trên ứng dụng khác", "#B45309") {
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
        }.apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(6) }
        }
        notifGrantBtn = smallBtn("Cho phép Thông báo (Android 13+)", "#475569") {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ActivityCompat.requestPermissions(this@MainActivity, arrayOf(Manifest.permission.POST_NOTIFICATIONS), REQ_NOTIFICATIONS)
            }
        }.apply {
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        }
        permissionRow.addView(overlayGrantBtn)
        permissionRow.addView(notifGrantBtn)
        dataCard.addView(permissionRow)
        root.addView(dataCard)

        // Card 3: Pre-enable screen capture option
        val capCard = card()
        val capRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        capRow.addView(
            text("Bật sẵn chế độ Quét màn hình 1 chạm\n(Nếu tắt: mở bong bóng Tick Ấn ngay, chụp sẽ xin quyền sau)", 12f, "#E2E8F0").apply {
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
        )
        preEnableCaptureSwitch = Switch(this).apply {
            isChecked = coachPrefs.preEnableScreenCapture
            setOnCheckedChangeListener { _, checked -> coachPrefs.preEnableScreenCapture = checked }
        }
        capRow.addView(preEnableCaptureSwitch)
        capCard.addView(capRow)
        root.addView(capCard)

        // Card 4: Primary Action Button
        mainActionBtn = TextView(this).apply {
            text = "Bắt đầu Bong Bóng Nổi"
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 16f)
            paint.isFakeBoldText = true
            setPadding(dp(16), dp(16), dp(16), dp(16))
            background = bg("#0284C7", "#38BDF8", 14)
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                topMargin = dp(4)
            }
            setOnClickListener {
                if (CaptureStateHolder.state.value.overlayRunning) {
                    startService(Intent(this@MainActivity, CaptureService::class.java).apply { action = CaptureService.ACTION_STOP })
                } else {
                    launchBubbleFlow()
                }
            }
        }
        root.addView(mainActionBtn)

        scroll.addView(root)
        return scroll
    }

    private fun fetchModelsFromApi() {
        fetchModelsBtn.isEnabled = false
        modelListStatus.setTextColor(Color.parseColor("#94A3B8"))
        modelListStatus.text = "Đang tải danh sách model từ Gemini API..."
        uiScope.launch {
            val res = geminiClient.fetchAvailableModels(coachPrefs.apiKey)
            fetchModelsBtn.isEnabled = true
            if (res.success && res.models.isNotEmpty()) {
                coachPrefs.cachedModels = res.models
                val current = coachPrefs.modelName
                val merged = ensureCurrentModelInList(res.models)
                modelItems.clear()
                modelItems.addAll(merged)
                modelAdapter.notifyDataSetChanged()

                // Nếu model hiện tại chưa có trong danh sách trả về (nhưng API có gemini-helium), giữ nguyên lựa chọn hoặc sync
                if (res.models.contains(current)) {
                    syncSpinnerSelection(current)
                } else {
                    val preferred = res.models.first()
                    selectModel(preferred)
                }
                modelListStatus.setTextColor(Color.parseColor("#4ADE80"))
                modelListStatus.text = "✓ ${res.messageVi} (đã lưu cache)"
                Toast.makeText(this@MainActivity, res.messageVi, Toast.LENGTH_SHORT).show()
            } else {
                modelListStatus.setTextColor(Color.parseColor("#F87171"))
                modelListStatus.text = "✗ ${res.messageVi}"
            }
        }
    }

    private fun ensureCurrentModelInList(source: List<String>): MutableList<String> {
        val out = LinkedHashSet<String>()
        out.addAll(source)
        out.add(CoachPrefs.HELIUM_MODEL)
        val cur = coachPrefs.modelName
        if (cur.isNotBlank()) out.add(cur)
        return out.toMutableList()
    }

    private fun selectModel(modelId: String) {
        val clean = modelId.trim().removePrefix("models/")
        if (clean.isEmpty()) return
        coachPrefs.modelName = clean
        suppressEditWatcher = true
        modelEdit.setText(clean)
        modelEdit.setSelection(clean.length)
        suppressEditWatcher = false
        if (!modelItems.contains(clean)) {
            modelItems.add(0, clean)
            modelAdapter.notifyDataSetChanged()
        }
        syncSpinnerSelection(clean)
        updateQuickHeliumStyle()
    }

    private fun syncSpinnerSelection(modelId: String) {
        val idx = modelItems.indexOf(modelId)
        if (idx >= 0) {
            suppressSpinnerEvent = true
            modelSpinner.setSelection(idx, false)
            suppressSpinnerEvent = false
        }
    }

    private fun updateQuickHeliumStyle() {
        val isHelium = coachPrefs.modelName.equals(CoachPrefs.HELIUM_MODEL, ignoreCase = true)
        heliumChip.background = bg(
            if (isHelium) "#4F46E5" else "#1E293B",
            if (isHelium) "#A5B4FC" else "#475569",
            8
        )
    }

    private fun updateThinkingStyles() {
        val current = coachPrefs.thinkingLevel
        thinkingButtons.forEach { (level, btn) ->
            val active = level == current
            val fill = when {
                !active -> "#1E293B"
                level == ThinkingLevel.LOW -> "#0F766E"
                level == ThinkingLevel.MEDIUM -> "#0284C7"
                else -> "#B45309"
            }
            val stroke = if (active) "#F8FAFC" else "#334155"
            btn.background = bg(fill, stroke, 8)
        }
    }

    private fun launchBubbleFlow() {
        if (!Settings.canDrawOverlays(this)) {
            Toast.makeText(this, getString(R.string.overlay_permission_needed), Toast.LENGTH_LONG).show()
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
            return
        }
        if (coachPrefs.preEnableScreenCapture) {
            val mgr = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            @Suppress("DEPRECATION")
            startActivityForResult(mgr.createScreenCaptureIntent(), REQ_MEDIA_PROJECTION)
        } else {
            startOverlayOnly()
        }
    }

    private fun startOverlayOnly() {
        val svc = Intent(this, CaptureService::class.java).apply {
            action = CaptureService.ACTION_START_OVERLAY
        }
        ContextCompat.startForegroundService(this, svc)
        Toast.makeText(this, "Đã mở Bong Bóng Nổi TFT Companion", Toast.LENGTH_SHORT).show()
    }

    private fun observeState() {
        stateJob = uiScope.launch {
            CaptureStateHolder.state.collect { snap ->
                renderSummaryLine(snap)
                mainActionBtn.text = if (snap.overlayRunning) "Dừng Bong Bóng Nổi" else "Bắt đầu Bong Bóng Nổi"
                mainActionBtn.background = bg(
                    if (snap.overlayRunning) "#B91C1C" else "#0284C7",
                    if (snap.overlayRunning) "#FCA5A5" else "#38BDF8",
                    14
                )
            }
        }
    }

    private fun renderSummaryLine(snap: CaptureSnapshot) {
        val pss = if (snap.lastPssMb > 0f) snap.lastPssMb else (try { Debug.getPss() / 1024f } catch (_: Throwable) { 0f })
        val pssText = if (pss > 0f) String.format("%.1f MB", pss) else "-- MB"
        val setLabel = staticData.setName.ifBlank { "Mùa ?" }
        val patchLabel = staticData.patch.ifBlank { "--" }
        summaryLineText.text = "$setLabel • $patchLabel • ${staticData.emblems.size} Ấn • RAM PSS: $pssText"
    }

    private fun refreshPermissionsUi() {
        val overlayOk = Settings.canDrawOverlays(this)
        val notifOk = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        overlayGrantBtn.visibility = if (overlayOk) View.GONE else View.VISIBLE
        notifGrantBtn.visibility = if (notifOk) View.GONE else View.VISIBLE
        permissionRow.visibility = if (overlayOk && notifOk) View.GONE else View.VISIBLE
    }

    private fun syncEmblemData() {
        syncBtn.isEnabled = false
        syncBtn.text = "Đang đồng bộ..."
        uiScope.launch {
            val res = cDragonRepo.syncLatest(force = true)
            res.data?.let { staticData = it }
            renderSummaryLine(CaptureStateHolder.state.value)
            if (CaptureStateHolder.state.value.overlayRunning) {
                startService(Intent(this@MainActivity, CaptureService::class.java).apply { action = CaptureService.ACTION_REFRESH_STATIC })
            }
            syncBtn.isEnabled = true
            syncBtn.text = "Đồng bộ danh sách Ấn mới nhất"
            Toast.makeText(this@MainActivity, res.message, Toast.LENGTH_LONG).show()
        }
    }

    private fun testGeminiConnection() {
        testApiBtn.isEnabled = false
        testApiStatus.setTextColor(Color.parseColor("#94A3B8"))
        testApiStatus.text = "Đang kiểm tra kết nối (${coachPrefs.modelName})..."
        uiScope.launch {
            val res = geminiClient.testConnection(
                apiKey = coachPrefs.apiKey,
                model = coachPrefs.modelName,
                thinkingLevel = ThinkingLevel.LOW
            )
            testApiBtn.isEnabled = true
            when (res) {
                is CoachResult.Success -> {
                    val fb = if (res.fallbackNoThinking) " (tự bỏ thinkingConfig)" else ""
                    testApiStatus.setTextColor(Color.parseColor("#4ADE80"))
                    testApiStatus.text = "✓ Kết nối thành công (${res.model})$fb"
                }
                is CoachResult.Error -> {
                    testApiStatus.setTextColor(Color.parseColor("#F87171"))
                    testApiStatus.text = "✗ ${res.messageVi}"
                }
            }
        }
    }

    private fun toggleKeyVisibility() {
        keyVisible = !keyVisible
        val pos = apiKeyEdit.selectionStart
        apiKeyEdit.inputType = if (keyVisible) {
            InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
        } else {
            InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        }
        apiKeyEdit.setSelection(pos.coerceAtLeast(0))
        showKeyBtn.text = if (keyVisible) "Ẩn" else "Hiện"
    }

    private fun pasteKeyFromClipboard() {
        val cb = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val pasted = cb.primaryClip?.getItemAt(0)?.coerceToText(this)?.toString()?.trim().orEmpty()
        if (pasted.isEmpty()) {
            Toast.makeText(this, "Clipboard đang trống", Toast.LENGTH_SHORT).show()
            return
        }
        apiKeyEdit.setText(pasted)
        coachPrefs.apiKey = pasted
        Toast.makeText(this, "Đã dán API Key", Toast.LENGTH_SHORT).show()
    }

    private fun card(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        val p = dp(14)
        setPadding(p, p, p, p)
        background = bg("#1E293B", "#334155", 12)
        layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
            bottomMargin = dp(12)
        }
    }

    private fun smallBtn(label: String, fillHex: String, onClick: () -> Unit): TextView = TextView(this).apply {
        text = label
        gravity = Gravity.CENTER
        setTextColor(Color.WHITE)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
        paint.isFakeBoldText = true
        setPadding(dp(10), dp(8), dp(10), dp(8))
        background = bg(fillHex, "#475569", 8)
        setOnClickListener { onClick() }
    }

    private fun text(s: String, sp: Float, hex: String, bold: Boolean = false): TextView = TextView(this).apply {
        text = s
        setTextSize(TypedValue.COMPLEX_UNIT_SP, sp)
        setTextColor(Color.parseColor(hex))
        paint.isFakeBoldText = bold
    }

    private fun bg(fillHex: String, strokeHex: String, radiusDp: Int): GradientDrawable = GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        cornerRadius = dp(radiusDp).toFloat()
        setColor(Color.parseColor(fillHex))
        setStroke(dp(1), Color.parseColor(strokeHex))
    }

    private fun simpleWatcher(onChanged: (String) -> Unit): TextWatcher = object : TextWatcher {
        override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
        override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
        override fun afterTextChanged(s: Editable?) { onChanged(s?.toString().orEmpty()) }
    }

    private fun dp(v: Int): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), resources.displayMetrics).toInt()

    companion object {
        private const val REQ_MEDIA_PROJECTION = 1001
        private const val REQ_NOTIFICATIONS = 1002
    }
}
