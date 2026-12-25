package com.tftcompanion.overlay.overlay

import android.content.Context
import android.graphics.PixelFormat
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.inputmethod.InputMethodManager
import com.tftcompanion.overlay.data.TftDataRepository
import com.tftcompanion.overlay.engine.SessionController

/**
 * Điều phối WindowManager cho BubbleView + MiniHudStripView + CoachPanelView 4 Tab.
 * Mặc định CoachPanelView LUÔN gắn FLAG_NOT_FOCUSABLE; chỉ tạm gỡ khi chạm ô tìm kiếm không dấu.
 */
class OverlayController(private val context: Context) {

    private val wm = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager

    private val session by lazy {
        val bundle = TftDataRepository.loadSync(context)
        SessionController(bundle, TftDataRepository.rawStaticJson, TftDataRepository.rawMetaJson)
    }

    private var bubbleView: BubbleView? = null
    private var bubbleParams: WindowManager.LayoutParams? = null
    private var miniHudView: MiniHudStripView? = null
    private var miniHudParams: WindowManager.LayoutParams? = null
    private var panelView: CoachPanelView? = null
    private var panelParams: WindowManager.LayoutParams? = null
    private var panelVisible = false
    private var isFocusable = false

    fun showBubble() {
        if (bubbleView != null) return
        val size = UiStyle.dp(context, 44)
        val params = WindowManager.LayoutParams(
            size, size,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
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
        hideMiniHudOnly()
        val dm = context.resources.displayMetrics
        val isLandscape = dm.widthPixels >= dm.heightPixels
        val panelW = if (isLandscape) (dm.widthPixels * 0.76f).toInt() else (dm.widthPixels * 0.95f).toInt()
        val panelH = if (isLandscape) (dm.heightPixels * 0.92f).toInt() else (dm.heightPixels * 0.86f).toInt()

        if (panelView == null) {
            val params = WindowManager.LayoutParams(
                panelW, panelH,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.CENTER
            }
            val view = CoachPanelView(
                context = context,
                session = session,
                onCollapse = { hidePanel() },
                onPinMiniHud = { compId ->
                    session.pinnedCompId = compId
                    hidePanel()
                    showMiniHud()
                },
                onInputFocusRequested = { focusable, target -> setPanelFocusable(focusable, target) },
                onBadgeCountChanged = { cnt -> bubbleView?.updateState(cnt, panelVisible) }
            )
            panelParams = params
            panelView = view
            isFocusable = false
            runCatching { wm.addView(view, params) }
        } else {
            panelParams?.let { p ->
                p.width = panelW
                p.height = panelH
                panelView?.let { runCatching { wm.updateViewLayout(it, p) } }
            }
            panelView?.refreshFromSession()
            panelView?.visibility = View.VISIBLE
        }
        panelVisible = true
        setPanelFocusable(false, null)
        bubbleView?.updateState(session.badgeCount(), true)
    }

    private fun hidePanel() {
        setPanelFocusable(false, null)
        panelView?.visibility = View.GONE
        panelVisible = false
        bubbleView?.updateState(session.badgeCount(), false)
        if (session.pinnedCompId != null) showMiniHud()
    }

    private fun showMiniHud() {
        if (session.pinnedCompId == null) return
        val dm = context.resources.displayMetrics
        val hudW = (dm.widthPixels * if (dm.widthPixels >= dm.heightPixels) 0.70f else 0.94f).toInt()
        if (miniHudView == null) {
            val params = WindowManager.LayoutParams(
                hudW,
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
                y = UiStyle.dp(context, 4)
            }
            val view = MiniHudStripView(
                context = context,
                session = session,
                onExpandPanel = { showPanel() },
                onClosePin = {
                    session.pinnedCompId = null
                    hideMiniHudOnly()
                },
                onStateSynced = {
                    panelView?.refreshFromSession()
                    bubbleView?.updateState(session.badgeCount(), panelVisible)
                }
            )
            miniHudParams = params
            miniHudView = view
            runCatching { wm.addView(view, params) }
        } else {
            miniHudParams?.let { p ->
                p.width = hudW
                miniHudView?.let { runCatching { wm.updateViewLayout(it, p) } }
            }
            miniHudView?.refresh()
            miniHudView?.visibility = View.VISIBLE
        }
    }

    private fun hideMiniHudOnly() {
        miniHudView?.visibility = View.GONE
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
            pv.windowToken?.let { imm.hideSoftInputFromWindow(it, 0) }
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
        val margin = UiStyle.dp(context, 6)
        p.x = if (p.x + p.width / 2 < dm.widthPixels / 2) margin else maxOf(margin, dm.widthPixels - p.width - margin)
        runCatching { wm.updateViewLayout(bv, p) }
    }

    fun destroy() {
        miniHudView?.let { runCatching { wm.removeView(it) } }
        panelView?.let { runCatching { wm.removeView(it) } }
        bubbleView?.let { runCatching { wm.removeView(it) } }
        miniHudView = null
        panelView = null
        bubbleView = null
        miniHudParams = null
        panelParams = null
        bubbleParams = null
        session.shutdown()
    }
}
