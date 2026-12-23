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
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Màn hình điều khiển tối giản (thuần View, không AppCompat/Compose).
 * Quản lý quyền Overlay, Thông báo (Android 13+), consent MediaProjection (1 lần mỗi phiên)
 * và hiển thị trạng thái dịch vụ + RAM PSS trực tiếp.
 */
class MainActivity : Activity() {

    private val uiScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var stateJob: Job? = null

    private lateinit var overlayStatusText: TextView
    private lateinit var serviceStatusText: TextView
    private lateinit var metricsText: TextView
    private lateinit var startStopButton: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(buildContentView())
        observeCaptureState()
    }

    override fun onResume() {
        super.onResume()
        refreshPermissionStatus()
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
                "Bản MVP v${BuildConfig.VERSION_NAME} • Chế độ thụ động an toàn 100%",
                12.5f,
                "#94A3B8"
            ).apply { setPadding(0, dp(4), 0, dp(18)) }
        )

        // Status Card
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

        // Actions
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

        root.addView(actionButton("Mở Calibration vùng quét (xoay ngang)", "#4F46E5") {
            startActivity(Intent(this, CalibrationActivity::class.java))
        })

        root.addView(actionButton("Quét 1 chạm ngay", "#0F766E") {
            if (!CaptureStateHolder.state.value.running) {
                Toast.makeText(this, "Hãy bật dịch vụ trước", Toast.LENGTH_SHORT).show()
            } else {
                startService(
                    Intent(this, CaptureService::class.java).apply { action = CaptureService.ACTION_SCAN_ONCE }
                )
            }
        })

        // Safety note
        val noteCard = cardContainer().apply {
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(10) }
            layoutParams = lp
        }
        noteCard.addView(textView("Cam kết an toàn & nhẹ RAM (< 80 MB)", 13f, "#4ADE80", bold = true))
        noteCard.addView(
            textView(
                "• Chỉ chụp màn hình thụ động qua MediaProjection (1 chạm hoặc ~0.7 FPS có bỏ qua khung trùng).\n" +
                    "• Không đọc bộ nhớ game, không auto-tap, không AccessibilityService.\n" +
                    "• Lớp phủ điểm/khung dùng FLAG_NOT_TOUCHABLE để chạm xuyên 100% xuống game.\n" +
                    "• Trên Android 14/15, mỗi lần bật lại dịch vụ hệ thống sẽ hỏi quyền chụp màn hình một lần.",
                12f,
                "#CBD5E1"
            ).apply { setPadding(0, dp(6), 0, 0) }
        )
        root.addView(noteCard)

        scroll.addView(root)
        return scroll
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
        overlayStatusText.text = if (granted) {
            "Quyền Overlay: Đã cấp"
        } else {
            "Quyền Overlay: Chưa cấp"
        }
        overlayStatusText.setTextColor(
            Color.parseColor(if (granted) "#4ADE80" else "#FACC15")
        )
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
        val intent = Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:$packageName")
        )
        startActivity(intent)
    }

    private fun cardContainer(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        val p = dp(14)
        setPadding(p, p, p, p)
        background = roundedBg("#1E293B", "#334155")
        val lp = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = dp(14) }
        layoutParams = lp
    }

    private fun actionButton(label: String, hexColor: String, onClick: () -> Unit): TextView = TextView(this).apply {
        text = label
        gravity = Gravity.CENTER
        setTextColor(Color.WHITE)
        setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f)
        paint.isFakeBoldText = true
        setPadding(dp(14), dp(13), dp(14), dp(13))
        background = roundedBg(hexColor)
        val lp = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { bottomMargin = dp(10) }
        layoutParams = lp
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
