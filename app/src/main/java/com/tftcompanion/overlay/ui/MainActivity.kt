package com.tftcompanion.overlay.ui

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Debug
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import com.tftcompanion.overlay.data.TftDataRepository
import com.tftcompanion.overlay.overlay.UiStyle
import com.tftcompanion.overlay.service.OverlayService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Giao diện tối giản 2 thẻ (Zero-API, Zero-MediaProjection, RAM PSS < 40 MB):
 * - Thẻ 1: Trạng thái dữ liệu & Đồng bộ bản vá mới từ GitHub
 * - Thẻ 2: Quyền hiển thị trên ứng dụng khác & Bật/Tắt Bong Bóng Nổi
 */
class MainActivity : Activity() {

    private val uiScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private lateinit var statusLine: TextView
    private lateinit var syncStatusText: TextView
    private lateinit var syncBtn: TextView
    private lateinit var permStatusText: TextView
    private lateinit var permBtn: TextView
    private lateinit var toggleBubbleBtn: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        buildUi()
        OverlayService.onStateChanged = { running ->
            runOnUiThread { updateToggleButton(running) }
        }
        refreshStatus()
    }

    override fun onResume() {
        super.onResume()
        refreshStatus()
    }

    override fun onDestroy() {
        OverlayService.onStateChanged = null
        uiScope.cancel()
        super.onDestroy()
    }

    private fun buildUi() {
        val scroll = ScrollView(this).apply {
            setBackgroundColor(Color.parseColor("#FF0F172A"))
        }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(UiStyle.dp(context, 18), UiStyle.dp(context, 28), UiStyle.dp(context, 18), UiStyle.dp(context, 24))
        }

        root.addView(UiStyle.text(this, "TFT Companion", 24f, UiStyle.GOLD, bold = true))
        root.addView(
            UiStyle.text(
                this,
                "100% Offline • Zero-API • Không chụp màn hình • RAM siêu nhẹ",
                12.5f,
                UiStyle.TEXT_MUTED
            ),
            UiStyle.lpMatchWrap(2, 18, this)
        )

        // THẺ 1: TRẠNG THÁI & ĐỒNG BỘ DỮ LIỆU
        val card1 = UiStyle.card(this, Color.parseColor("#FF162238"), UiStyle.STROKE_SUBTLE).apply {
            setPadding(UiStyle.dp(context, 14), UiStyle.dp(context, 14), UiStyle.dp(context, 14), UiStyle.dp(context, 14))
        }
        card1.addView(UiStyle.text(this, "Trạng thái dữ liệu ngoại tuyến", 14.5f, UiStyle.GOLD, bold = true))
        statusLine = UiStyle.text(this, "Đang nạp dữ liệu...", 13f, UiStyle.TEXT_PRIMARY)
        card1.addView(statusLine, UiStyle.lpMatchWrap(8, 4, this))

        syncStatusText = UiStyle.text(this, "Sẵn sàng dùng offline 100% ngay sau khi cài.", 11.5f, UiStyle.TEXT_MUTED)
        card1.addView(syncStatusText, UiStyle.lpMatchWrap(0, 12, this))

        syncBtn = UiStyle.chip(
            this,
            "Đồng bộ bản vá mới từ GitHub",
            selected = true,
            activeBg = Color.parseColor("#FF1D4ED8"),
            activeStroke = UiStyle.CYAN,
            sp = 13.5f,
            hPadDp = 12,
            vPadDp = 11
        ) {
            triggerSync()
        }
        card1.addView(syncBtn, UiStyle.lpMatchWrap(0, 0, this))
        root.addView(card1, UiStyle.lpMatchWrap(0, 14, this))

        // THẺ 2: ĐIỀU KHIỂN OVERLAY
        val card2 = UiStyle.card(this, Color.parseColor("#FF162238"), UiStyle.STROKE_SUBTLE).apply {
            setPadding(UiStyle.dp(context, 14), UiStyle.dp(context, 14), UiStyle.dp(context, 14), UiStyle.dp(context, 14))
        }
        card2.addView(UiStyle.text(this, "Điều khiển Bong Bóng Nổi", 14.5f, UiStyle.GOLD, bold = true))
        permStatusText = UiStyle.text(this, "", 12.5f, UiStyle.TEXT_SECONDARY)
        card2.addView(permStatusText, UiStyle.lpMatchWrap(8, 8, this))

        permBtn = UiStyle.chip(
            this,
            "Cấp quyền hiển thị trên ứng dụng khác",
            selected = true,
            activeBg = Color.parseColor("#44F59E0B"),
            activeStroke = UiStyle.GOLD,
            sp = 13f,
            hPadDp = 12,
            vPadDp = 10
        ) {
            val intent = Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:$packageName")
            )
            startActivity(intent)
        }
        card2.addView(permBtn, UiStyle.lpMatchWrap(0, 12, this))

        toggleBubbleBtn = TextView(this).apply {
            gravity = Gravity.CENTER
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 15.5f)
            paint.isFakeBoldText = true
            setPadding(UiStyle.dp(context, 14), UiStyle.dp(context, 14), UiStyle.dp(context, 14), UiStyle.dp(context, 14))
            setOnClickListener { handleToggleBubble() }
        }
        card2.addView(toggleBubbleBtn, UiStyle.lpMatchWrap(0, 0, this))
        root.addView(card2, UiStyle.lpMatchWrap(0, 0, this))

        scroll.addView(root, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        setContentView(scroll)
    }

    private fun refreshStatus() {
        val bundle = TftDataRepository.loadSync(this)
        com.tftcompanion.overlay.nativecore.NativeTftCore.ensureInitialized(
            TftDataRepository.rawStaticJson,
            TftDataRepository.rawMetaJson
        )
        val sd = bundle.staticData
        val mb = bundle.metaBrain
        val pssMb = readPssMb()
        val eng = com.tftcompanion.overlay.nativecore.NativeTftCore.engineLabel
        statusLine.text =
            "Mùa ${sd.setNumber} • Patch ${sd.patch} • ${mb.comps.size} Bài • ${sd.emblems.size} Ấn • ${sd.augments.size} Lõi • $eng • RAM PSS: $pssMb MB"

        val hasOverlay = Settings.canDrawOverlays(this)
        if (hasOverlay) {
            permStatusText.text = "✓ Đã cấp quyền Hiển thị trên ứng dụng khác."
            permStatusText.setTextColor(UiStyle.GREEN)
            permBtn.visibility = View.GONE
        } else {
            permStatusText.text = "Chưa có quyền Hiển thị trên ứng dụng khác."
            permStatusText.setTextColor(UiStyle.ORANGE)
            permBtn.visibility = View.VISIBLE
        }
        updateToggleButton(OverlayService.isRunning)
    }

    private fun updateToggleButton(running: Boolean) {
        if (running) {
            toggleBubbleBtn.text = "Tắt Bong Bóng Nổi"
            toggleBubbleBtn.setTextColor(Color.WHITE)
            toggleBubbleBtn.background = UiStyle.box(Color.parseColor("#FFDC2626"), UiStyle.dp(this, 10))
        } else {
            toggleBubbleBtn.text = "Bật Bong Bóng Nổi"
            toggleBubbleBtn.setTextColor(Color.parseColor("#FF0F172A"))
            toggleBubbleBtn.background = UiStyle.box(UiStyle.GOLD, UiStyle.dp(this, 10))
        }
    }

    private fun handleToggleBubble() {
        if (OverlayService.isRunning) {
            OverlayService.stop(this)
            return
        }
        if (!Settings.canDrawOverlays(this)) {
            Toast.makeText(this, "Vui lòng cấp quyền hiển thị trên ứng dụng khác trước.", Toast.LENGTH_SHORT).show()
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1001)
        }
        OverlayService.start(this)
        updateToggleButton(true)
    }

    private fun triggerSync() {
        syncBtn.isEnabled = false
        syncBtn.text = "Đang kiểm tra bản vá mới..."
        uiScope.launch {
            val result = TftDataRepository.syncFromGitHub(this@MainActivity)
            syncStatusText.text = result.messageVi
            syncBtn.text = "Đồng bộ bản vá mới từ GitHub"
            syncBtn.isEnabled = true
            refreshStatus()
        }
    }

    private fun readPssMb(): String {
        val info = Debug.MemoryInfo()
        Debug.getMemoryInfo(info)
        return String.format("%.1f", info.totalPss / 1024.0)
    }
}
