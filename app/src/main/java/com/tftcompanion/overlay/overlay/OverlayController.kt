package com.tftcompanion.overlay.overlay

import android.content.Context
import android.graphics.PixelFormat
import android.os.Build
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import com.tftcompanion.overlay.coach.SelectedEmblem
import com.tftcompanion.overlay.data.StaticGameData

/**
 * Quản lý `BubbleView` (46dp) và `CoachPanelView` (2 tab, 55–68% chiều rộng ngang).
 * - Mặc định LUÔN gắn `FLAG_NOT_FOCUSABLE` để không chiếm focus bàn phím/nút Back của TFT Mobile.
 * - Chỉ tạm gỡ `FLAG_NOT_FOCUSABLE` khi người dùng chạm vào ô nhập text trên panel, xong gắn lại ngay.
 */
class OverlayController(
    private val context: Context,
    private val onLongPressQuickScan: (
        emblems: List<SelectedEmblem>,
        unlocked: List<String>,
        chips: Set<String>,
        note: String
    ) -> Unit,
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
    private val onEmblemCountChanged: (Int) -> Unit
) {
    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager

    private var bubbleView: BubbleView? = null
    private var panelView: CoachPanelView? = null
    private var bubbleParams: WindowManager.LayoutParams? = null
    private var panelParams: WindowManager.LayoutParams? = null

    private var isAttached = false
    private var isPanelOpen = false
    private var isLoading = false
    private var hasUnread = false
    private var emblemCount = 0
    private var staticData = StaticGameData()

    fun attach(initialData: StaticGameData) {
        staticData = initialData
        if (isAttached) {
            panelView?.bindStaticData(initialData)
            return
        }

        val screen = screenSize()
        val bp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = dp(8)
            y = (screen.second * 0.25f).toInt()
        }

        val bubble = BubbleView(
            context = context,
            onTap = { togglePanel() },
            onLongPressScan = {
                val p = panelView
                onLongPressQuickScan(
                    p?.currentEmblems().orEmpty(),
                    p?.currentUnlocked().orEmpty(),
                    p?.currentChips().orEmpty(),
                    p?.currentNote().orEmpty()
                )
            },
            onDragBy = { dx, dy -> moveBubbleBy(dx, dy) },
            onDragEnd = { snapBubbleToEdge() }
        )

        windowManager.addView(bubble, bp)
        bubbleView = bubble
        bubbleParams = bp
        isAttached = true
        bubble.updateVisuals(isLoading, hasUnread, emblemCount)

        // Pre-build CoachPanelView (GONE) để giữ nguyên trạng thái Ấn đã tick xuyên suốt trận
        val panel = CoachPanelView(
            context = context,
            onRequestFocusable = { setPanelFocusable(it) },
            onEmblemCountChanged = { count ->
                emblemCount = count
                bubbleView?.updateVisuals(isLoading, hasUnread, emblemCount)
                onEmblemCountChanged(count)
            },
            onAskFromEmblems = onAskFromEmblems,
            onScanScreenAndAsk = onScanScreenAndAsk,
            onFollowUpSend = onFollowUpSend,
            onNewMatch = {
                hasUnread = false
                emblemCount = 0
                bubbleView?.updateVisuals(isLoading, hasUnread, emblemCount)
                onNewMatch()
            },
            onCollapse = { collapsePanel() }
        ).apply {
            bindStaticData(staticData)
            visibility = View.GONE
        }

        val pp = buildPanelLayoutParams(screen.first, screen.second)
        windowManager.addView(panel, pp)
        panelView = panel
        panelParams = pp
    }

    fun updateStaticData(data: StaticGameData) {
        staticData = data
        panelView?.bindStaticData(data)
    }

    fun setHiddenForCapture(hidden: Boolean) {
        bubbleView?.visibility = if (hidden) View.INVISIBLE else View.VISIBLE
        if (hidden) {
            panelView?.visibility = View.GONE
            setPanelFocusable(false)
        } else if (isPanelOpen) {
            panelView?.visibility = View.VISIBLE
        }
    }

    fun setLoading(message: String) {
        isLoading = true
        bubbleView?.updateVisuals(loading = true, unread = hasUnread, selectedEmblems = emblemCount)
        panelView?.showLoading(message)
    }

    fun showResult(markdown: String, model: String, usedGrounding: Boolean, autoExpand: Boolean = true) {
        isLoading = false
        panelView?.showResult(markdown, model, usedGrounding)
        if (autoExpand && !isPanelOpen) {
            expandPanel(targetTab = 1)
        } else if (!isPanelOpen) {
            hasUnread = true
        }
        bubbleView?.updateVisuals(loading = false, unread = hasUnread, selectedEmblems = emblemCount)
    }

    fun showError(message: String, autoExpand: Boolean = true) {
        isLoading = false
        panelView?.showError(message)
        if (autoExpand && !isPanelOpen) {
            expandPanel(targetTab = 1)
        }
        bubbleView?.updateVisuals(loading = false, unread = hasUnread, selectedEmblems = emblemCount)
    }

    fun onConfigurationChanged() {
        if (!isAttached) return
        val (sw, sh) = screenSize()
        bubbleParams?.let { bp ->
            bp.y = bp.y.coerceIn(dp(12), (sh - dp(BubbleView.BUBBLE_SIZE_DP.toInt())).coerceAtLeast(dp(12)))
            snapBubbleToEdge()
        }
        panelParams?.let { pp ->
            val updated = buildPanelLayoutParams(sw, sh)
            pp.width = updated.width
            pp.height = updated.height
            panelView?.let { windowManager.updateViewLayout(it, pp) }
        }
    }

    fun detach() {
        panelView?.let {
            it.releaseKeyboardFocus()
            safeRemove(it)
        }
        bubbleView?.let { safeRemove(it) }
        panelView = null
        bubbleView = null
        panelParams = null
        bubbleParams = null
        isAttached = false
        isPanelOpen = false
    }

    private fun togglePanel() {
        if (isPanelOpen) collapsePanel() else expandPanel(targetTab = null)
    }

    private fun expandPanel(targetTab: Int?) {
        val panel = panelView ?: return
        val (sw, sh) = screenSize()
        panelParams?.let { pp ->
            val updated = buildPanelLayoutParams(sw, sh)
            pp.width = updated.width
            pp.height = updated.height
            windowManager.updateViewLayout(panel, pp)
        }
        panel.visibility = View.VISIBLE
        if (targetTab != null) panel.switchTab(targetTab)
        isPanelOpen = true
        hasUnread = false
        bubbleView?.updateVisuals(loading = isLoading, unread = false, selectedEmblems = emblemCount)
    }

    private fun collapsePanel() {
        panelView?.let {
            it.releaseKeyboardFocus()
            it.visibility = View.GONE
        }
        isPanelOpen = false
    }

    private fun setPanelFocusable(focusable: Boolean) {
        val panel = panelView ?: return
        val pp = panelParams ?: return
        val currentlyFocusable = (pp.flags and WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE) == 0
        if (currentlyFocusable == focusable) return

        pp.flags = if (focusable) {
            pp.flags and WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE.inv()
        } else {
            pp.flags or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
        }
        windowManager.updateViewLayout(panel, pp)
    }

    private fun buildPanelLayoutParams(screenW: Int, screenH: Int): WindowManager.LayoutParams {
        val isLandscape = screenW >= screenH
        val targetW = if (isLandscape) (screenW * 0.64f).toInt() else (screenW * 0.94f).toInt()
        val targetH = if (isLandscape) (screenH * 0.90f).toInt() else (screenH * 0.72f).toInt()

        return WindowManager.LayoutParams(
            targetW.coerceIn(dp(300), screenW - dp(16)),
            targetH.coerceIn(dp(260), screenH - dp(16)),
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.CENTER
            softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
    }

    private fun moveBubbleBy(dx: Int, dy: Int) {
        val bp = bubbleParams ?: return
        val bubble = bubbleView ?: return
        val (sw, sh) = screenSize()
        val size = dp(BubbleView.BUBBLE_SIZE_DP.toInt())
        bp.x = (bp.x + dx).coerceIn(0, (sw - size).coerceAtLeast(0))
        bp.y = (bp.y + dy).coerceIn(0, (sh - size).coerceAtLeast(0))
        windowManager.updateViewLayout(bubble, bp)
    }

    private fun snapBubbleToEdge() {
        val bp = bubbleParams ?: return
        val bubble = bubbleView ?: return
        val (sw, _) = screenSize()
        val size = dp(BubbleView.BUBBLE_SIZE_DP.toInt())
        val margin = dp(6)
        bp.x = if (bp.x + size / 2 < sw / 2) margin else (sw - size - margin).coerceAtLeast(margin)
        windowManager.updateViewLayout(bubble, bp)
    }

    private fun screenSize(): Pair<Int, Int> {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val b = windowManager.currentWindowMetrics.bounds
            b.width().coerceAtLeast(320) to b.height().coerceAtLeast(240)
        } else {
            val dm = context.resources.displayMetrics
            dm.widthPixels.coerceAtLeast(320) to dm.heightPixels.coerceAtLeast(240)
        }
    }

    private fun safeRemove(view: View) {
        try {
            windowManager.removeView(view)
        } catch (_: IllegalArgumentException) {
        }
    }

    private fun dp(value: Int): Int = (value * context.resources.displayMetrics.density).toInt()
}
