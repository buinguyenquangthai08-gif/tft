package com.tftcompanion.overlay.ui

import android.app.Activity
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.ext.SdkExtensions
import android.provider.MediaStore
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.tftcompanion.overlay.R
import com.tftcompanion.overlay.capture.CaptureService
import com.tftcompanion.overlay.capture.CaptureStateHolder
import com.tftcompanion.overlay.core.model.RoiGroup
import com.tftcompanion.overlay.core.model.RoiPreset
import com.tftcompanion.overlay.core.prefs.RoiStore
import java.io.File
import java.io.FileOutputStream
import kotlin.math.abs

/**
 * Màn hình căn chỉnh 4 nhóm ROI ở chế độ xoay ngang fullscreen.
 * Bắt buộc có nút chọn ảnh chụp màn hình game TFT từ Thư viện qua System Photo Picker
 * (không xin quyền đọc toàn bộ bộ nhớ ảnh), giải mã RGB_565 + inSampleSize để nhẹ RAM.
 */
class CalibrationActivity : Activity() {

    private lateinit var roiStore: RoiStore
    private lateinit var editorView: RoiEditorView
    private lateinit var toolbarScroll: HorizontalScrollView
    private lateinit var modeButton: TextView
    private lateinit var presetButton: TextView
    private val groupButtons = mutableMapOf<RoiGroup, TextView>()
    private var presetIndex = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        roiStore = RoiStore(this)
        enterFullscreenImmersive()

        val root = FrameLayout(this).apply {
            setBackgroundColor(Color.parseColor("#020617"))
        }

        editorView = RoiEditorView(this, roiStore.load())
        root.addView(
            editorView,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
        )

        toolbarScroll = buildToolbar()
        root.addView(toolbarScroll, toolbarLayoutParams(top = true))

        setContentView(root)
        updateToolbarStyles()
        loadCachedBackgroundIfPresent()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) enterFullscreenImmersive()
    }

    @Deprecated("Sử dụng System Photo Picker không cần thêm thư viện androidx.activity")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQ_PICK_IMAGE && resultCode == RESULT_OK) {
            val uri = data?.data ?: return
            loadScreenshotFromUri(uri)
        }
    }

    override fun onDestroy() {
        editorView.releaseBackground()
        super.onDestroy()
    }

    private fun buildToolbar(): HorizontalScrollView {
        val bar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(8), dp(6), dp(8), dp(6))
            background = pillBg("#D90F172A", "#475569")
        }

        RoiGroup.entries.forEach { group ->
            val btn = chipButton(group.labelVi) {
                editorView.activeGroup = group
                repositionToolbarForGroup(group)
                updateToolbarStyles()
            }
            groupButtons[group] = btn
            bar.addView(btn)
        }

        bar.addView(dividerView())

        modeButton = chipButton("Nhóm") {
            editorView.groupMode = !editorView.groupMode
            updateToolbarStyles()
        }
        bar.addView(modeButton)

        bar.addView(chipButton("Chọn ảnh") { openSystemPhotoPicker() })
        bar.addView(chipButton("Xóa nền") { clearBackgroundScreenshot() })

        presetButton = chipButton("Preset: 20:9") {
            val presets = RoiPreset.entries
            presetIndex = (presetIndex + 1) % presets.size
            val chosen = presets[presetIndex]
            editorView.roiConfig = roiStore.reset(chosen)
            presetButton.text = "Preset: ${chosen.labelVi}"
            Toast.makeText(this, "Đã áp dụng preset ${chosen.labelVi}", Toast.LENGTH_SHORT).show()
        }
        bar.addView(presetButton)

        bar.addView(dividerView())

        bar.addView(chipButton("Lưu", "#16A34A") {
            roiStore.save(editorView.roiConfig)
            if (CaptureStateHolder.state.value.running) {
                startService(
                    Intent(this, CaptureService::class.java).apply {
                        action = CaptureService.ACTION_REFRESH_ROIS
                    }
                )
            }
            Toast.makeText(this, getString(R.string.calibration_saved), Toast.LENGTH_SHORT).show()
            finish()
        })

        bar.addView(chipButton("Đóng", "#B91C1C") { finish() })

        return HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            addView(bar)
        }
    }

    private fun updateToolbarStyles() {
        groupButtons.forEach { (group, btn) ->
            val active = group == editorView.activeGroup
            btn.background = pillBg(if (active) "#0284C7" else "#1E293B", if (active) "#7DD3FC" else "#334155")
        }
        val canGroupToggle = editorView.activeGroup == RoiGroup.AUGMENTS || editorView.activeGroup == RoiGroup.SHOP
        modeButton.visibility = if (canGroupToggle) View.VISIBLE else View.GONE
        modeButton.text = if (editorView.groupMode) "Kéo nhóm" else "Từng ô"
        modeButton.background = pillBg(if (editorView.groupMode) "#4F46E5" else "#334155", "#64748B")
    }

    /**
     * Tự chuyển thanh công cụ xuống dưới khi căn chỉnh thanh Vòng/Vàng ở sát cạnh trên màn hình.
     */
    private fun repositionToolbarForGroup(group: RoiGroup) {
        val top = group != RoiGroup.ROUND_GOLD
        toolbarScroll.layoutParams = toolbarLayoutParams(top)
    }

    private fun toolbarLayoutParams(top: Boolean): FrameLayout.LayoutParams {
        return FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.WRAP_CONTENT,
            FrameLayout.LayoutParams.WRAP_CONTENT,
            (if (top) Gravity.TOP else Gravity.BOTTOM) or Gravity.CENTER_HORIZONTAL
        ).apply {
            topMargin = dp(8)
            bottomMargin = dp(8)
            marginStart = dp(8)
            marginEnd = dp(8)
        }
    }

    private fun openSystemPhotoPicker() {
        val hasPhotoPicker = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU ||
            (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
                SdkExtensions.getExtensionVersion(Build.VERSION_CODES.R) >= 2)

        val intent = if (hasPhotoPicker) {
            Intent(MediaStore.ACTION_PICK_IMAGES).apply {
                type = "image/*"
            }
        } else {
            Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type = "image/*"
            }
        }
        @Suppress("DEPRECATION")
        startActivityForResult(intent, REQ_PICK_IMAGE)
    }

    private fun loadScreenshotFromUri(uri: Uri) {
        val decoded = decodeSampledRgb565(uri, MAX_BG_EDGE)
        if (decoded == null) {
            Toast.makeText(this, "Không đọc được ảnh đã chọn", Toast.LENGTH_SHORT).show()
            return
        }

        // Lưu bản xem trước nhẹ vào cacheDir để mở lại Calibration vẫn còn ảnh nền
        try {
            val cacheFile = backgroundCacheFile()
            FileOutputStream(cacheFile).use { out ->
                decoded.compress(Bitmap.CompressFormat.JPEG, 82, out)
            }
        } catch (_: Throwable) {
            // Không chặn nếu ghi cache thất bại
        }

        editorView.setBackgroundScreenshot(decoded, computeAspectWarning(decoded))
        Toast.makeText(this, "Đã nạp ảnh nền (${decoded.width}x${decoded.height})", Toast.LENGTH_SHORT).show()
    }

    private fun loadCachedBackgroundIfPresent() {
        val file = backgroundCacheFile()
        if (!file.exists()) return
        val opts = BitmapFactory.Options().apply {
            inPreferredConfig = Bitmap.Config.RGB_565
        }
        val bmp = BitmapFactory.decodeFile(file.absolutePath, opts) ?: return
        editorView.setBackgroundScreenshot(bmp, computeAspectWarning(bmp))
    }

    private fun clearBackgroundScreenshot() {
        editorView.releaseBackground()
        val file = backgroundCacheFile()
        if (file.exists()) file.delete()
        Toast.makeText(this, "Đã xóa ảnh nền", Toast.LENGTH_SHORT).show()
    }

    private fun decodeSampledRgb565(uri: Uri, maxEdge: Int): Bitmap? {
        val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, boundsOpts)
        }
        val rawW = boundsOpts.outWidth
        val rawH = boundsOpts.outHeight
        if (rawW <= 0 || rawH <= 0) return null

        var sample = 1
        while (maxOf(rawW / sample, rawH / sample) > maxEdge) {
            sample *= 2
        }

        val decodeOpts = BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.RGB_565
        }
        return contentResolver.openInputStream(uri)?.use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOpts)
        }
    }

    private fun computeAspectWarning(bmp: Bitmap): String? {
        val dm = resources.displayMetrics
        val viewRatio = maxOf(dm.widthPixels, dm.heightPixels).toFloat() /
            minOf(dm.widthPixels, dm.heightPixels).coerceAtLeast(1).toFloat()
        val imgRatio = maxOf(bmp.width, bmp.height).toFloat() /
            minOf(bmp.width, bmp.height).coerceAtLeast(1).toFloat()
        return if (abs(viewRatio - imgRatio) > 0.08f) {
            "Lưu ý: tỷ lệ ảnh khác màn hình (${bmp.width}x${bmp.height})"
        } else {
            null
        }
    }

    private fun backgroundCacheFile(): File = File(cacheDir, BG_CACHE_FILENAME)

    private fun enterFullscreenImmersive() {
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.systemBars())
    }

    private fun chipButton(text: String, bgHex: String = "#1E293B", onClick: () -> Unit): TextView {
        return TextView(this).apply {
            this.text = text
            setTextColor(Color.WHITE)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f)
            paint.isFakeBoldText = true
            setPadding(dp(10), dp(6), dp(10), dp(6))
            background = pillBg(bgHex, "#475569")
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                marginEnd = dp(5)
            }
            layoutParams = lp
            setOnClickListener { onClick() }
        }
    }

    private fun dividerView(): View = View(this).apply {
        setBackgroundColor(Color.parseColor("#475569"))
        layoutParams = LinearLayout.LayoutParams(dp(1), dp(20)).apply {
            marginStart = dp(3)
            marginEnd = dp(8)
        }
    }

    private fun pillBg(fillHex: String, strokeHex: String): GradientDrawable = GradientDrawable().apply {
        shape = GradientDrawable.RECTANGLE
        cornerRadius = dp(8).toFloat()
        setColor(Color.parseColor(fillHex))
        setStroke(dp(1), Color.parseColor(strokeHex))
    }

    private fun dp(value: Int): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value.toFloat(), resources.displayMetrics).toInt()

    companion object {
        private const val REQ_PICK_IMAGE = 2001
        private const val MAX_BG_EDGE = 1600
        private const val BG_CACHE_FILENAME = "calibration_bg.jpg"
    }
}
