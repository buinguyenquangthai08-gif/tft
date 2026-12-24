package com.tftcompanion.overlay.ui

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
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
import com.tftcompanion.overlay.core.prefs.RoiStore
import com.tftcompanion.overlay.data.CDragonRepository
import com.tftcompanion.overlay.data.MetaRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Màn hình điều khiển tối giản (thuần View, không AppCompat/Compose).
 * - Quản lý quyền Overlay, Thông báo, MediaProjection (consent 1 lần).
 * - Hiển thị trạng thái dữ liệu Patch/Meta (GĐ 2) + nút đồng bộ.
 * - Công tắc Cài đặt Debug ROI (mặc định TẮT 100% khi chơi TFT Mobile).
 */
class MainActivity : Activity() {

    private val uiScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var stateJob: Job? = null

    private lateinit var roiStore: RoiStore
    private lateinit var cDragonRepo: CDragonRepository
    private lateinit var metaRepo: MetaRepository

    private lateinit var overlayStatusText: TextView
    private lateinit var serviceStatusText: TextView
    private lateinit var metricsText: TextView
    private lateinit var dataStatusText: TextView
    private lateinit var syncDataButton: TextView
    private lateinit var startStopButton: TextView
    private lateinit var debugGuideSwitch: Switch

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        roiStore = RoiStore(this)
        cDragonRepo = CDragonRepository(this)
        metaRepo = MetaRepository(this)
        setContentView(buildContentView())
        observeCaptureState()
        renderCachedDataSummary()
    }

    override fun onResume() {
        super.onResume()
        refreshPermissionStatus()
        debugGuideSwitch.isChecked = roiStore.showDebugRoiGuides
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
                val serviceIntent = Intent(this, CaptureService::class.java).apply {
                    action = CaptureService.ACTION_START
                    putExtra(CaptureService.EXTRA_RESULT_CODE, resultCode)
                    putExtra(CaptureService.EXTRA_RESULT_DATA, data)
                }
                ContextCompat.startForegroundService(this, serviceIntent)
                Toast.makeText(this, "Đã bật bong bóng nổi TFT Companion", Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(this, "Bạn đã hủy cấp quyền chụp màn hình", Toast.LENGTH_SHORT).show()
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
            if (grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED) {
                launchMediaProjectionPrompt()
            } else {
                Toast.makeText(this, getString(R.string.notification_permission_needed), Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun buildContentView(): ScrollView {
        val scroll = ScrollView(this).apply {
            setBackgroundColor(Color.parseColor("#0F172A"))
        }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(24), dp(18), dp(24))
        }
        ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(dp(18) + bars.left, dp(20) + bars.top, dp(18) + bars.right, dp(24) + bars.bottom)
            insets
        }

        // Header
        root.addView(textView("TFT Companion", 24f, "#F8FAFC", bold = true))
        root.addView(
            textView(
                "v${BuildConfig.VERSION_NAME} • TFT Mobile (ẩn khung debug mặc định)",
                12.5f,
                "#94A3B8"
            ).apply { setPadding(0, dp(4), 0, dp(16)) }
        )

        // Overlay Status Card
        val statusCard = cardContainer()
        overlayStatusText = textView("Quyền Overlay: đang kiểm tra...", 13.5f, "#E2E8F0", bold = true)
        serviceStatusText = textView("Dịch vụ chụp: Đã dừng", 13.5f, "#CBD5E1").apply {
            setPadding(0, dp(6), 0, dp(6))
        }
        metricsText = textView("RAM PSS: -- MB • Chưa có khung hình", 12.5f, "#94A3B8")
        statusCard.addView(overlayStatusText)
        statusCard.addView(serviceStatusText)
        statusCard.addView(metricsText)
        root.addView(statusCard)

        // Primary actions
        startStopButton = actionButton("Bắt đầu bong bóng nổi", "#0284C7") {
            if (CaptureStateHolder.state.value.running) {
                startService(
                    Intent(this, CaptureService::class.java).apply { action = CaptureService.ACTION_STOP }
                )
            } else {
                startOverlayFlow()
            }
        }
        root.addView(startStopButton)

        root.addView(actionButton("Cấp quyền hiển thị trên ứng dụng khác", "#334155") {
            openOverlayPermissionSettings()
        })

        root.addView(actionButton("Căn chỉnh TFT Mobile (tuỳ chọn)", "#4F46E5") {
            startActivity(Intent(this, CalibrationActivity::class.java))
        })

        // Data Pipeline Card (Phase 2)
        val dataCard = cardContainer()
        dataCard.addView(textView("Dữ liệu Bản Vá & Meta (GĐ 2)", 13.5f, "#38BDF8", bold = true))
        dataStatusText = textView("Chưa tải dữ liệu cục bộ", 12f, "#CBD5E1").apply {
            setPadding(0, dp(6), 0, dp(10))
        }
        syncDataButton = actionButton("Cập nhật dữ liệu Patch & Meta", "#0F766E") {
            syncGameData()
        }.apply {
            (layoutParams as LinearLayout.LayoutParams).bottomMargin = 0
        }
        dataCard.addView(dataStatusText)
        dataCard.addView(syncDataButton)
        root.addView(dataCard)

        // Settings Card (Debug ROI toggle strictly OFF by default)
        val settingsCard = cardContainer()
        settingsCard.addView(textView("Cài đặt kiểm thử", 13.5f, "#FACC15", bold = true))
        val switchRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(8), 0, 0)
        }
        val switchLabel = textView(
            "Hiện khung nét đứt ROI debug trong game\n(Mặc định TẮT để không che màn hình)",
            12f,
            "#CBD5E1"
        ).apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        debugGuideSwitch = Switch(this).apply {
            isChecked = roiStore.showDebugRoiGuides
            setOnCheckedChangeListener { _, checked ->
                roiStore.showDebugRoiGuides = checked
                if (CaptureStateHolder.state.value.running) {
                    startService(
                        Intent(this@MainActivity, CaptureService::class.java).apply {
                            action = CaptureService.ACTION_REFRESH_ROIS
                        }
                    )
                }
            }
        }
        switchRow.addView(switchLabel)
        switchRow.addView(debugGuideSwitch)
        settingsCard.addView(switchRow)
        root.addView(settingsCard)

        // Safety & Auto-Detect Note
        val noteCard = cardContainer()
        noteCard.addView(textView("Cơ chế an toàn & Auto-Detect (< 80 MB RAM)", 13f, "#4ADE80", bold = true))
        noteCard.addView(
            textView(
                "• 100% thụ động: MediaProjection + cửa sổ nổi xuyên chạm FLAG_NOT_TOUCHABLE.\n" +
                    "• Mặc định ẩn sạch khung ROI; GĐ 3 sẽ tự động bắt Lõi & Shop qua OCR boundingBox.\n" +
                    "• Quét tướng trên sân bằng icon 2D + số sao ở bảng Sát Thương bên phải (không dùng model 3D).",
                12f,
                "#CBD5E1"
            ).apply { setPadding(0, dp(6), 0, 0) }
        )
        root.addView(noteCard)

        scroll.addView(root)
        return scroll
    }

    private fun renderCachedDataSummary() {
        val st = cDragonRepo.loadCachedStatic()
        val sig = cDragonRepo.loadCachedIconSignatures()
        val meta = metaRepo.loadCachedMeta()
        if (st == null && meta == null) {
            dataStatusText.text = "Chưa có cache. Bấm nút bên dưới để tải gói rút gọn (~240 KB)."
            return
        }
        dataStatusText.text = buildString {
            if (st != null) {
                append("Patch ${st.patch} • Mùa ${st.setNumber} (${st.setMutator})\n")
                append("Tướng: ${st.champions.size} | Lõi: ${st.augments.size} | Ấn: ${st.emblems.size}\n")
            }
            if (sig != null) {
                append("Chữ ký icon (dHash+Hist): ${sig.totalCount}\n")
            }
            if (meta != null) {
                val tag = if (meta.isSampleData) "mẫu" else meta.source
                append("Meta ($tag): ${meta.augments.size} lõi, ${meta.artifacts.size} tạo tác, ${meta.comps.size} bài")
            } else {
                append("Meta: chưa tải")
            }
        }
    }

    private fun syncGameData() {
        syncDataButton.isEnabled = false
        syncDataButton.text = "Đang đồng bộ..."
        uiScope.launch {
            val stRes = cDragonRepo.syncStaticAndIcons(force = false)
            val metaRes = metaRepo.syncMeta(force = false)
            renderCachedDataSummary()
            syncDataButton.isEnabled = true
            syncDataButton.text = "Cập nhật dữ liệu Patch & Meta"
            val summary = if (stRes.success && metaRes.success) {
                "OK • Patch ${stRes.patch} (Mùa ${stRes.setNumber}, ${stRes.iconCount} icon)"
            } else {
                "Trạng thái: ${stRes.message} | ${metaRes.message}"
            }
            Toast.makeText(this@MainActivity, summary, Toast.LENGTH_LONG).show()
        }
    }

    private fun observeCaptureState() {
        stateJob = uiScope.launch {
            CaptureStateHolder.state.collect { bindState(it) }
        }
    }

    private fun bindState(s: CaptureSnapshot) {
        serviceStatusText.text = "Dịch vụ chụp: ${s.status.labelVi}" +
            if (s.autoMode) " (~0.7 FPS)" else ""
        val ramStr = if (s.lastPssMb > 0f) String.format("%.1f MB", s.lastPssMb) else "-- MB"
        val sizeStr = if (s.capturedWidth > 0) "${s.capturedWidth}x${s.capturedHeight}" else "--"
        metricsText.text = buildString {
            append("RAM PSS: $ramStr | Khung: $sizeStr\n")
            append("Đã quét: ${s.processedCount} | Bỏ trùng: ${s.skippedCount}\n")
            append(s.lastMessage)
        }
        startStopButton.text = if (s.running) "Dừng bong bóng nổi" else "Bắt đầu bong bóng nổi"
        startStopButton.background = roundedBg(if (s.running) "#B91C1C" else "#0284C7")
    }

    private fun refreshPermissionStatus() {
        val granted = Settings.canDrawOverlays(this)
        overlayStatusText.text = if (granted) "Quyền Overlay: Đã cấp" else "Quyền Overlay: Chưa cấp"
        overlayStatusText.setTextColor(Color.parseColor(if (granted) "#4ADE80" else "#FACC15"))
    }

    private fun startOverlayFlow() {
        if (!Settings.canDrawOverlays(this)) {
            Toast.makeText(this, getString(R.string.overlay_permission_needed), Toast.LENGTH_LONG).show()
            openOverlayPermissionSettings()
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
            != PackageManager.PERMISSION_GRANTED
        ) {
            ActivityCompat.requestPermissions(
                this,
                arrayOf(Manifest.permission.POST_NOTIFICATIONS),
                REQ_NOTIFICATIONS
            )
            return
        }
        launchMediaProjectionPrompt()
    }

    private fun launchMediaProjectionPrompt() {
        val mgr = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        @Suppress("DEPRECATION")
        startActivityForResult(mgr.createScreenCaptureIntent(), REQ_MEDIA_PROJECTION)
    }

    private fun openOverlayPermissionSettings() {
        startActivity(
            Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))
        )
    }

    private fun cardContainer(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        val p = dp(14)
        setPadding(p, p, p, p)
        background = roundedBg("#1E293B", "#334155")
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = dp(12) }
    }

    private fun actionButton(label: String, hexColor: String, onClick: () -> Unit): TextView = TextView(this).apply {
        text = label
        gravity = Gravity.CENTER
        setTextColor(Color.WHITE)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
        paint.isFakeBoldText = true
        setPadding(dp(14), dp(12), dp(14), dp(12))
        background = roundedBg(hexColor)
        layoutParams = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = dp(10) }
        setOnClickListener { onClick() }
    }

    private fun textView(text: String, sp: Float, hexColor: String, bold: Boolean = false): TextView =
        TextView(this).apply {
            this.text = text
            setTextSize(TypedValue.COMPLEX_UNIT_SP, sp)
            setTextColor(Color.parseColor(hexColor))
            paint.isFakeBoldText = bold
        }

    private fun roundedBg(fillHex: String, strokeHex: String? = null): GradientDrawable = GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        cornerRadius = dp(12).toFloat()
        setColor(Color.parseColor(fillHex))
        if (strokeHex != null) setStroke(dp(1), Color.parseColor(strokeHex))
    }

    private fun dp(value: Int): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value.toFloat(), resources.displayMetrics).toInt()

    companion object {
        private const val REQ_MEDIA_PROJECTION = 1001
        private const val REQ_NOTIFICATIONS = 1002
    }
}
