package com.tftcompanion.overlay.overlay

import android.content.Context
import android.graphics.PixelFormat
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.inputmethod.InputMethodManager
import com.tftcompanion.overlay.data.TftDataRepository

/**
 * Điều phối WindowManager cho Bong Bóng Nổi + Bảng Chiến Thuật 3 Tab.
 * Mặc định CoachPanelView LUÔN gắn FLAG_NOT_FOCUSABLE; chỉ tạm gỡ khi chạm ô tìm không dấu.
 */
class OverlayController(private val context: Context) {

    private val wm = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager

    private val bundle by lazy { TftDataRepository.loadSync(context) }

    private var bubbleView: BubbleView? = null
    private var bubbleParams: WindowManager.LayoutParams? = null
    private var panelView: CoachPanelView? = null
    private var panelParams: WindowManager.LayoutParams? = null
    private var panelVisible = false
    private var isFocusable = false

    fun showBubble() {
        if (bubbleView != null) return
        val size = UiStyle.dp(context, 46)
        val params = WindowManager.LayoutParams(
            size,
            size,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = UiStyle.dp(context, 10)
            y = UiStyle.dp(context, 120)
        }
        val view = BubbleView(
            context = context,
            onTap = { togglePanel() },
            onDrag = { dx, dy -> moveBubble(dx, dy) },
            onDragEnd = { snapBubbleToEdge() }
        )
        bubbleParams = params
        bubbleView = view
        runCatching { wm.addView(view, params) }
    }

    private fun togglePanel() {
        if (panelVisible) hidePanel() else showPanel()
    }

    private fun showPanel() {
        if (panelView == null) {
            val dm = context.resources.displayMetrics
            val screenW = dm.widthPixels
            val screenH = dm.heightPixels
            val isLandscape = screenW >= screenH
            val panelW = if (isLandscape) (screenW * 0.70f).toInt() else (screenW * 0.94f).toInt()
            val panelH = if (isLandscape) (screenH * 0.88f).toInt() else (screenH * 0.78f).toInt()

            val params = WindowManager.LayoutParams(
                panelW,
                panelH,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.CENTER
            }

            val view = CoachPanelView(
                context = context,
                bundle = bundle,
                onCollapse = { hidePanel() },
                onInputFocusRequested = { focusable, target -> setPanelFocusable(focusable, target) },
                onSelectionCountChanged = { count -> bubbleView?.updateState(count, panelVisible) }
            )
            panelParams = params
            panelView = view
            isFocusable = false
            runCatching { wm.addView(view, params) }
        } else {
            // Re-size cleanly on orientation changes
            val dm = context.resources.displayMetrics
            val isLandscape = dm.widthPixels >= dm.heightPixels
            panelParams?.let { p ->
                p.width = if (isLandscape) (dm.widthPixels * 0.70f).toInt() else (dm.widthPixels * 0.94f).toInt()
                p.height = if (isLandscape) (dm.heightPixels * 0.88f).toInt() else (dm.heightPixels * 0.78f).toInt()
                panelView?.let { runCatching { wm.updateViewLayout(it, p) } }
            }
            panelView?.visibility = View.VISIBLE
        }
        panelVisible = true
        setPanelFocusable(false, null)
        bubbleView?.updateState(panelView?.currentEmblemCount() ?: 0, true)
    }

    private fun hidePanel() {
        setPanelFocusable(false, null)
        panelView?.visibility = View.GONE
        panelVisible = false
        bubbleView?.updateState(panelView?.currentEmblemCount() ?: 0, false)
    }

    private fun setPanelFocusable(focusable: Boolean, target: View?) {
        val pv = panelView ?: return
        val params = panelParams ?: return
        if (focusable == isFocusable && !focusable) return
        isFocusable = focusable
        params.flags = if (focusable) {
            params.flags and WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE.inv()
        } else {
            params.flags or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
        }
        runCatching { wm.updateViewLayout(pv, params) }
        if (focusable && target != null) {
            target.requestFocus()
            target.post { imm.showSoftInput(target, InputMethodManager.SHOW_IMPLICIT) }
        } else {
            pv.windowToken?.let { token ->
                imm.hideSoftInputFromWindow(token, 0)
            }
        }
    }

    private fun moveBubble(dx: Int, dy: Int) {
        val bv = bubbleView ?: return
        val p = bubbleParams ?: return
        val dm = context.resources.displayMetrics
        p.x = (p.x + dx).coerceIn(0, maxOf(0, dm.widthPixels - p.width))
        p.y = (p.y + dy).coerceIn(0, maxOf(0, dm.heightPixels - p.height))
        runCatching { wm.updateViewLayout(bv, p) }
    }

    private fun snapBubbleToEdge() {
        val bv = bubbleView ?: return
        val p = bubbleParams ?: return
        val dm = context.resources.displayMetrics
        val mid = dm.widthPixels / 2
        val margin = UiStyle.dp(context, 6)
        p.x = if (p.x + p.width / 2 < mid) margin else maxOf(margin, dm.widthPixels - p.width - margin)
        runCatching { wm.updateViewLayout(bv, p) }
    }

    fun destroy() {
        panelView?.let { runCatching { wm.removeView(it) } }
        bubbleView?.let { runCatching { wm.removeView(it) } }
        panelView = null
        bubbleView = null
        panelParams = null
        bubbleParams = null
    }
}
