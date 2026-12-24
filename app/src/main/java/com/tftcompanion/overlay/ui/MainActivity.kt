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
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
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
 * MainActivity siêu tối giản (tối đa 4 thẻ):
 * 1. Cấu hình Gemini API (Key ẩn/hiện/dán, Model chips + tự nhập, Grounding toggle, Test kết nối).
 * 2. Trạng thái Dữ liệu Mùa 19+, RAM PSS & Quyền Overlay/Thông báo (chỉ hiện nút cấp khi thiếu).
 * 3. Công tắc "Bật sẵn chế độ Quét màn hình 1 chạm" (tùy chọn).
 * 4. Nút chính "Bắt đầu / Dừng Bong Bóng Nổi" (mở được ngay cả khi chưa cấp MediaProjection!).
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
    private lateinit var modelEdit: EditText
    private lateinit var flashChip: TextView
    private lateinit var proChip: TextView
    private lateinit var groundingSwitch: Switch
    private lateinit var testApiBtn: TextView
    private lateinit var testApiStatus: TextView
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
                // Vẫn cho mở bong bóng dùng Tick Ấn!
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
            setPadding(0, dp(8), 0, dp(6))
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

        // Model chips + custom input
        val chipRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(2), 0, dp(6))
        }
        flashChip = smallBtn(CoachPrefs.DEFAULT_MODEL, "#0284C7") {
            modelEdit.setText(CoachPrefs.DEFAULT_MODEL)
            coachPrefs.modelName = CoachPrefs.DEFAULT_MODEL
            updateModelChipStyles()
        }.apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(6) }
        }
        proChip = smallBtn(CoachPrefs.PRO_MODEL, "#1E293B") {
            modelEdit.setText(CoachPrefs.PRO_MODEL)
            coachPrefs.modelName = CoachPrefs.PRO_MODEL
            updateModelChipStyles()
        }.apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        chipRow.addView(flashChip)
        chipRow.addView(proChip)
        aiCard.addView(chipRow)

        modelEdit = EditText(this).apply {
            hint = "Hoặc tự nhập tên model mới..."
            setText(coachPrefs.modelName)
            setHintTextColor(Color.parseColor("#64748B"))
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f)
            setSingleLine(true)
            setPadding(dp(10), dp(7), dp(10), dp(7))
            background = bg("#0F172A", "#475569", 8)
            addTextChangedListener(simpleWatcher {
                coachPrefs.modelName = it
                updateModelChipStyles()
            })
        }
        aiCard.addView(modelEdit)
        updateModelChipStyles()

        // Grounding switch
        val groundRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(8), 0, dp(8))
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

        // Card 4 / Primary Action Button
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
        testApiStatus.text = "Đang kiểm tra kết nối..."
        uiScope.launch {
            val res = geminiClient.testConnection(coachPrefs.apiKey, coachPrefs.modelName)
            testApiBtn.isEnabled = true
            when (res) {
                is CoachResult.Success -> {
                    testApiStatus.setTextColor(Color.parseColor("#4ADE80"))
                    testApiStatus.text = "✓ Kết nối thành công (${res.model})"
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

    private fun updateModelChipStyles() {
        val cur = modelEdit.text?.toString()?.trim().orEmpty()
        flashChip.background = bg(if (cur == CoachPrefs.DEFAULT_MODEL) "#0284C7" else "#1E293B", "#475569", 8)
        proChip.background = bg(if (cur == CoachPrefs.PRO_MODEL) "#4F46E5" else "#1E293B", "#475569", 8)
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
