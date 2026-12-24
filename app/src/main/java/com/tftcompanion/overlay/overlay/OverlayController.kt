package com.tftcompanion.overlay.overlay

import android.content.Context
import android.graphics.PixelFormat
import android.os.Build
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import com.tftcompanion.overlay.capture.CaptureSnapshot
import com.tftcompanion.overlay.core.model.RoiConfig

/**
 * Quản lý vòng đời 3 cửa sổ WindowManager:
 * 1. [OverlayCanvasView]: LUÔN gắn FLAG_NOT_TOUCHABLE | FLAG_NOT_FOCUSABLE để chạm xuyên 100% xuống game.
 *    Mặc định ẩn khung debug ROI — chỉ vẽ thẻ Tier Lõi / viền Shop khi phát hiện hoặc khi bật Debug thủ công.
 * 2. [BubbleView]: nhận chạm kéo thả / chạm nhanh / nhấn giữ, vẫn FLAG_NOT_FOCUSABLE.
 * 3. [MiniPanelView]: nhận chạm điều khiển, vẫn FLAG_NOT_FOCUSABLE.
 */
class OverlayController(
    private val context: Context,
    private val onScanOnce: () -> Unit,
    private val onToggleAuto: () -> Unit,
    private val onOpenCalibration: () -> Unit,
    private val onStopService: () -> Unit
) {
    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager

    private var canvasView: OverlayCanvasView? = null
    private var bubbleView: BubbleView? = null
    private var panelView: MiniPanelView? = null

    private var bubbleParams: WindowManager.LayoutParams? = null
    private var panelParams: WindowManager.LayoutParams? = null
    private var isAttached = false
    private var isPanelOpen = false
    private var lastSnapshot = CaptureSnapshot()
    private var lastRenderState = OverlayRenderState.EMPTY

    fun attach(roiConfig: RoiConfig, showDebugGuides: Boolean) {
        lastRenderState = lastRenderState.copy(showDebugGuides = showDebugGuides)
        if (isAttached) {
            updateOverlay(roiConfig, lastRenderState)
            return
        }

        val screen = screenSize()

        // 1. Lớp Canvas vẽ xuyên chạm (BẮT BUỘC FLAG_NOT_TOUCHABLE | FLAG_NOT_FOCUSABLE)
        val overlayCanvas = OverlayCanvasView(context).apply {
            update(roiConfig, lastRenderState)
        }
        val canvasLp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        windowManager.addView(overlayCanvas, canvasLp)
        canvasView = overlayCanvas

        // 2. Bong bóng nổi kéo thả
        val bubbleLp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = dp(12)
            y = (screen.second * 0.28f).toInt()
        }
        val bubble = BubbleView(
            context = context,
            onTap = { togglePanel() },
            onLongPress = { onScanOnce() },
            onDragBy = { dx, dy -> moveBubbleBy(dx, dy) },
            onDragEnd = { snapBubbleToEdge() }
        )
        windowManager.addView(bubble, bubbleLp)
        bubbleView = bubble
        bubbleParams = bubbleLp

        isAttached = true
        updateState(lastSnapshot)
    }

    fun updateState(snapshot: CaptureSnapshot) {
        lastSnapshot = snapshot
        bubbleView?.setStatus(snapshot.status, snapshot.autoMode)
        panelView?.bind(snapshot)
    }

    fun updateOverlay(roiConfig: RoiConfig, renderState: OverlayRenderState) {
        lastRenderState = renderState
        canvasView?.update(roiConfig, renderState)
    }

    fun updateDebugGuides(roiConfig: RoiConfig, showDebugGuides: Boolean) {
        lastRenderState = lastRenderState.copy(showDebugGuides = showDebugGuides)
        canvasView?.update(roiConfig, lastRenderState)
    }

    fun clearVipOverlays() {
        lastRenderState = lastRenderState.copy(augmentBadges = emptyList(), shopHighlights = emptyList())
        canvasView?.clearVipOverlays()
    }

    fun onConfigurationChanged(roiConfig: RoiConfig) {
        if (!isAttached) return
        val bp = bubbleParams ?: return
        val screen = screenSize()
        val maxY = (screen.second - dp(BubbleView.BUBBLE_SIZE_DP.toInt())).coerceAtLeast(0)
        bp.y = bp.y.coerceIn(dp(16), maxY)
        snapBubbleToEdge()
        if (isPanelOpen) positionPanelNearBubble()
        canvasView?.update(roiConfig, lastRenderState)
    }

    fun closePanel() {
        if (!isPanelOpen) return
        panelView?.let { safeRemove(it) }
        panelView = null
        panelParams = null
        isPanelOpen = false
    }

    fun detach() {
        closePanel()
        bubbleView?.let { safeRemove(it) }
        canvasView?.let { safeRemove(it) }
        bubbleView = null
        canvasView = null
        bubbleParams = null
        lastRenderState = OverlayRenderState.EMPTY
        isAttached = false
    }

    private fun togglePanel() {
        if (isPanelOpen) {
            closePanel()
            return
        }
        val panel = MiniPanelView(
            context = context,
            onScanOnce = {
                onScanOnce()
                closePanel()
            },
            onToggleAuto = { onToggleAuto() },
            onOpenCalibration = {
                closePanel()
                onOpenCalibration()
            },
            onStopService = {
                closePanel()
                onStopService()
            },
            onClosePanel = { closePanel() }
        ).apply {
            bind(lastSnapshot)
        }
        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
        }
        panelView = panel
        panelParams = lp
        isPanelOpen = true
        windowManager.addView(panel, lp)
        positionPanelNearBubble()
    }

    private fun moveBubbleBy(dx: Int, dy: Int) {
        val bp = bubbleParams ?: return
        val bubble = bubbleView ?: return
        val (screenW, screenH) = screenSize()
        val bubbleSize = dp(BubbleView.BUBBLE_SIZE_DP.toInt())
        bp.x = (bp.x + dx).coerceIn(0, (screenW - bubbleSize).coerceAtLeast(0))
        bp.y = (bp.y + dy).coerceIn(0, (screenH - bubbleSize).coerceAtLeast(0))
        windowManager.updateViewLayout(bubble, bp)
        if (isPanelOpen) positionPanelNearBubble()
    }

    private fun snapBubbleToEdge() {
        val bp = bubbleParams ?: return
        val bubble = bubbleView ?: return
        val (screenW, _) = screenSize()
        val bubbleSize = dp(BubbleView.BUBBLE_SIZE_DP.toInt())
        val margin = dp(8)
        bp.x = if (bp.x + bubbleSize / 2 < screenW / 2) {
            margin
        } else {
            (screenW - bubbleSize - margin).coerceAtLeast(margin)
        }
        windowManager.updateViewLayout(bubble, bp)
        if (isPanelOpen) positionPanelNearBubble()
    }

    private fun positionPanelNearBubble() {
        val bp = bubbleParams ?: return
        val pp = panelParams ?: return
        val panel = panelView ?: return
        val (screenW, screenH) = screenSize()
        val bubbleSize = dp(BubbleView.BUBBLE_SIZE_DP.toInt())
        val panelW = dp(208)
        val panelH = dp(224)
        val gap = dp(8)

        pp.x = if (bp.x + bubbleSize / 2 < screenW / 2) {
            (bp.x + bubbleSize + gap).coerceAtMost((screenW - panelW).coerceAtLeast(0))
        } else {
            (bp.x - panelW - gap).coerceAtLeast(0)
        }
        pp.y = bp.y.coerceIn(dp(12), (screenH - panelH).coerceAtLeast(dp(12)))
        windowManager.updateViewLayout(panel, pp)
    }

    private fun screenSize(): Pair<Int, Int> {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = windowManager.currentWindowMetrics.bounds
            bounds.width() to bounds.height()
        } else {
            val dm = context.resources.displayMetrics
            dm.widthPixels to dm.heightPixels
        }
    }

    private fun safeRemove(view: View) {
        try {
            windowManager.removeView(view)
        } catch (_: IllegalArgumentException) {
            // View đã bị gỡ trước đó
        }
    }

    private fun dp(value: Int): Int = (value * context.resources.displayMetrics.density).toInt()
}
