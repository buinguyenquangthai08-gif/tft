package com.tftcompanion.overlay.capture

import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.Image
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Debug
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.provider.Settings
import android.util.Log
import android.view.WindowManager
import androidx.core.app.NotificationCompat
import com.tftcompanion.overlay.R
import com.tftcompanion.overlay.coach.CoachResult
import com.tftcompanion.overlay.coach.GeminiCoachClient
import com.tftcompanion.overlay.coach.MatchSessionMemory
import com.tftcompanion.overlay.coach.SelectedEmblem
import com.tftcompanion.overlay.core.prefs.CoachPrefs
import com.tftcompanion.overlay.data.CDragonRepository
import com.tftcompanion.overlay.data.StaticGameData
import com.tftcompanion.overlay.overlay.OverlayController
import com.tftcompanion.overlay.ui.MainActivity
import com.tftcompanion.overlay.ui.ProjectionPromptActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import kotlin.math.roundToInt

/**
 * Foreground Service chế độ kép an toàn tuyệt đối (Android 14/15 — targetSdk 35):
 * - Bật được ngay Bong Bóng Nổi (`specialUse`) để Tick Ấn -> Chốt Bài mà không cần MediaProjection.
 * - Khi người dùng bấm Chụp/Quét màn hình lần đầu, xin quyền MediaProjection 1 chạm qua
 *   [ProjectionPromptActivity], nâng cấp sang `FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION` TRƯỚC
 *   `getMediaProjection()`, và đăng ký `MediaProjection.Callback` TRƯỚC `createVirtualDisplay()`.
 * - Chụp On-Demand 1 khung hình (không loop liên tục), scale <= 1280px, JPEG q=80, luôn close/recycle ngay.
 */
class CaptureService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val mainHandler = Handler(Looper.getMainLooper())
    private val geminiClient = GeminiCoachClient()
    private val sessionMemory = MatchSessionMemory()

    private lateinit var coachPrefs: CoachPrefs
    private lateinit var cDragonRepo: CDragonRepository
    private lateinit var windowManager: WindowManager
    private lateinit var overlayController: OverlayController
    private var staticData = StaticGameData()

    private var mediaProjection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null
    private var captureWidth = 0
    private var captureHeight = 0
    private var isBusy = false

    private var pendingScanRequest: PendingScanPayload? = null

    private data class PendingScanPayload(
        val emblems: List<SelectedEmblem>,
        val unlocked: List<String>,
        val chips: Set<String>,
        val note: String,
        val followUp: String
    )

    private val projectionCallback = object : MediaProjection.Callback() {
        override fun onStop() {
            Log.i(TAG, "MediaProjection stopped by system/user")
            releaseProjectionOnly()
            updateSnapshot { it.copy(captureReady = false, statusMessage = "Quyền chụp màn hình đã tắt") }
        }

        override fun onCapturedContentResize(width: Int, height: Int) {
            if (width > 0 && height > 0) {
                mainHandler.post { resizeCaptureSurface(width, height) }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        coachPrefs = CoachPrefs(this)
        cDragonRepo = CDragonRepository(this)
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        staticData = cDragonRepo.loadBestAvailable()
        createNotificationChannel()

        overlayController = OverlayController(
            context = this,
            onLongPressQuickScan = { emblems, unlocked, chips, note ->
                handleScanAndAsk(emblems, unlocked, chips, note, followUp = "")
            },
            onAskFromEmblems = { emblems, unlocked, chips, note ->
                handleTextOnlyAsk(emblems, unlocked, chips, note, followUp = "")
            },
            onScanScreenAndAsk = { emblems, unlocked, chips, note, followUp ->
                handleScanAndAsk(emblems, unlocked, chips, note, followUp)
            },
            onFollowUpSend = { emblems, unlocked, chips, note, followUp ->
                handleTextOnlyAsk(emblems, unlocked, chips, note, followUp)
            },
            onNewMatch = {
                sessionMemory.clear()
                updateSnapshot { it.copy(hasUnreadResult = false, selectedEmblemCount = 0, statusMessage = "Ván mới") }
            },
            onEmblemCountChanged = { count ->
                updateSnapshot { it.copy(selectedEmblemCount = count) }
            }
        )
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopServiceGracefully()
                return START_NOT_STICKY
            }

            ACTION_REFRESH_STATIC -> {
                staticData = cDragonRepo.loadBestAvailable()
                overlayController.updateStaticData(staticData)
                return START_NOT_STICKY
            }

            ACTION_CAPTURE_DENIED -> {
                pendingScanRequest = null
                overlayController.showError("Bạn chưa cấp quyền chụp màn hình. Vẫn có thể dùng 'Chốt Bài Từ Ấn'.")
                return START_NOT_STICKY
            }

            ACTION_START_OVERLAY -> {
                if (!Settings.canDrawOverlays(this)) {
                    stopSelf()
                    return START_NOT_STICKY
                }
                startForegroundOverlayOnly(buildNotification("Đang chạy nền (nhấn bong bóng để mở Coach)"))
                staticData = cDragonRepo.loadBestAvailable()
                overlayController.attach(staticData)
                updateSnapshot {
                    it.copy(
                        overlayRunning = true,
                        captureReady = mediaProjection != null,
                        lastPssMb = readPssMb(),
                        statusMessage = if (mediaProjection != null) "Sẵn sàng quét 1 chạm" else "Chế độ Tick Ấn (chạm chụp sẽ xin quyền)"
                    )
                }
                return START_NOT_STICKY
            }

            ACTION_ENABLE_CAPTURE -> {
                if (!Settings.canDrawOverlays(this)) {
                    stopSelf()
                    return START_NOT_STICKY
                }
                // Bắt buộc startForeground(MEDIA_PROJECTION) TRƯỚC getMediaProjection() (Android 14/15)
                startForegroundMediaProjection(buildNotification("Sẵn sàng Quét màn hình 1 chạm (thụ động)"))
                val resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED)
                val resultData: Intent? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(EXTRA_RESULT_DATA, Intent::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(EXTRA_RESULT_DATA)
                }

                if (resultCode != Activity.RESULT_OK || resultData == null) {
                    overlayController.attach(staticData)
                    pendingScanRequest = null
                    return START_NOT_STICKY
                }

                if (mediaProjection == null) {
                    initMediaProjection(resultCode, resultData)
                }
                overlayController.attach(staticData)
                updateSnapshot {
                    it.copy(
                        overlayRunning = true,
                        captureReady = mediaProjection != null,
                        lastPssMb = readPssMb(),
                        statusMessage = "Đã bật Quét màn hình 1 chạm"
                    )
                }

                val pending = pendingScanRequest
                pendingScanRequest = null
                val scanNow = intent.getBooleanExtra(EXTRA_SCAN_AFTER_GRANT, false)
                if (scanNow && pending != null && mediaProjection != null) {
                    mainHandler.postDelayed({
                        handleScanAndAsk(pending.emblems, pending.unlocked, pending.chips, pending.note, pending.followUp)
                    }, 220L)
                }
                return START_NOT_STICKY
            }

            else -> {
                if (!CaptureStateHolder.state.value.overlayRunning) stopSelf()
                return START_NOT_STICKY
            }
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        overlayController.onConfigurationChanged()
        if (virtualDisplay != null) {
            val (w, h) = currentDisplaySize()
            resizeCaptureSurface(w, h)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        releaseProjectionOnly()
        overlayController.detach()
        serviceScope.cancel()
        CaptureStateHolder.reset()
        super.onDestroy()
    }

    private fun handleTextOnlyAsk(
        emblems: List<SelectedEmblem>,
        unlocked: List<String>,
        chips: Set<String>,
        note: String,
        followUp: String
    ) {
        if (isBusy) return
        val promptText = MatchSessionMemory.buildUserPrompt(
            setName = staticData.setName.ifBlank { "Mùa hiện tại" },
            patch = staticData.patch.ifBlank { "Live" },
            selectedEmblems = emblems,
            unlockedChampions = unlocked,
            contextChips = chips,
            note = note,
            followUp = followUp,
            hasScreenshot = false
        )
        dispatchToGemini(promptText, jpegBytes = null, loadingMsg = "Đang chốt đường Top 1 từ Ấn...")
    }

    private fun handleScanAndAsk(
        emblems: List<SelectedEmblem>,
        unlocked: List<String>,
        chips: Set<String>,
        note: String,
        followUp: String
    ) {
        if (isBusy) return
        if (mediaProjection == null || imageReader == null) {
            pendingScanRequest = PendingScanPayload(emblems, unlocked, chips, note, followUp)
            val promptIntent = Intent(this, ProjectionPromptActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                putExtra(ProjectionPromptActivity.EXTRA_SCAN_AFTER_GRANT, true)
            }
            startActivity(promptIntent)
            return
        }

        isBusy = true
        updateSnapshot { it.copy(isLoadingAi = true, statusMessage = "Đang chụp màn hình...") }
        serviceScope.launch {
            // Ẩn tạm panel + bong bóng ~120ms để ảnh chụp TFT sạch 100%
            overlayController.setHiddenForCapture(true)
            delay(120L)

            var jpegBytes: ByteArray? = null
            try {
                jpegBytes = withContext(Dispatchers.Default) { captureSingleJpeg() }
            } finally {
                overlayController.setHiddenForCapture(false)
            }

            if (jpegBytes == null || jpegBytes.isEmpty()) {
                isBusy = false
                updateSnapshot { it.copy(isLoadingAi = false, lastPssMb = readPssMb(), statusMessage = "Không lấy được khung hình") }
                overlayController.showError("Chưa chụp được màn hình TFT. Hãy thử lại sau 1 giây.")
                return@launch
            }

            val promptText = MatchSessionMemory.buildUserPrompt(
                setName = staticData.setName.ifBlank { "Mùa hiện tại" },
                patch = staticData.patch.ifBlank { "Live" },
                selectedEmblems = emblems,
                unlockedChampions = unlocked,
                contextChips = chips,
                note = note,
                followUp = followUp,
                hasScreenshot = true
            )
            // Đặt lại isBusy = false để gọi dispatchToGemini cleanly
            isBusy = false
            dispatchToGemini(promptText, jpegBytes = jpegBytes, loadingMsg = "Đang phân tích ảnh + Ấn qua AI...")
        }
    }

    private fun dispatchToGemini(promptText: String, jpegBytes: ByteArray?, loadingMsg: String) {
        if (isBusy) return
        val apiKey = coachPrefs.apiKey
        val model = coachPrefs.modelName
        val grounding = coachPrefs.useGrounding
        val thinkingLevel = coachPrefs.thinkingLevel

        isBusy = true
        overlayController.setLoading("$loadingMsg (${thinkingLevel.apiLevel})")
        updateSnapshot { it.copy(isLoadingAi = true, statusMessage = loadingMsg) }

        serviceScope.launch {
            var localJpeg = jpegBytes
            val result = try {
                geminiClient.askCoach(
                    apiKey = apiKey,
                    model = model,
                    useGrounding = grounding,
                    thinkingLevel = thinkingLevel,
                    history = sessionMemory.snapshot(),
                    promptText = promptText,
                    jpegBytes = localJpeg
                )
            } finally {
                // Giải phóng ngay mảng JPEG sau khi gửi xong để RAM không tích tụ
                localJpeg = null
            }

            isBusy = false
            val pssMb = readPssMb()
            when (result) {
                is CoachResult.Success -> {
                    // Chỉ lưu TEXT vào MatchSessionMemory (KHÔNG lưu ảnh!)
                    sessionMemory.appendPair(promptText, result.text)
                    val thinkTag = if (result.fallbackNoThinking) "No-Think fallback" else result.thinkingLevel.apiLevel
                    overlayController.showResult(result.text, "${result.model} • $thinkTag", result.usedGrounding, autoExpand = true)
                    updateSnapshot {
                        it.copy(isLoadingAi = false, hasUnreadResult = false, lastPssMb = pssMb, statusMessage = "Đã nhận phân tích (${result.model})")
                    }
                }

                is CoachResult.Error -> {
                    overlayController.showError(result.messageVi, autoExpand = true)
                    updateSnapshot {
                        it.copy(isLoadingAi = false, lastPssMb = pssMb, statusMessage = result.messageVi)
                    }
                }
            }
        }
    }

    /**
     * Lấy đúng 1 khung hình RGBA từ ImageReader(maxImages=2), scale <= 1280px, nén JPEG q=80.
     * Bắt buộc close Image và recycle mọi Bitmap trong `finally`.
     */
    private suspend fun captureSingleJpeg(): ByteArray? {
        val reader = imageReader ?: return null
        var image: Image? = null
        // Đợi tối đa 2 lần thử nếu compositor chưa đẩy frame mới sau khi ẩn panel
        for (attempt in 0..2) {
            image = reader.acquireLatestImage()
            if (image != null) break
            delay(80L)
        }
        val frame = image ?: return null
        var fullBitmap: Bitmap? = null
        var scaledBitmap: Bitmap? = null
        return try {
            val plane = frame.planes.firstOrNull() ?: return null
            val width = frame.width
            val height = frame.height
            val pixelStride = plane.pixelStride
            val rowStride = plane.rowStride
            val rowPaddingBytes = (rowStride - pixelStride * width).coerceAtLeast(0)
            val bufferWidth = width + (rowPaddingBytes / pixelStride)

            fullBitmap = Bitmap.createBitmap(bufferWidth, height, Bitmap.Config.ARGB_8888)
            plane.buffer.rewind()
            fullBitmap.copyPixelsFromBuffer(plane.buffer)

            val cropped = if (bufferWidth != width) {
                Bitmap.createBitmap(fullBitmap, 0, 0, width, height)
            } else {
                fullBitmap
            }
            if (cropped !== fullBitmap) {
                fullBitmap.recycle()
                fullBitmap = cropped
            }

            val longEdge = maxOf(width, height)
            scaledBitmap = if (longEdge > MAX_JPEG_EDGE) {
                val scale = MAX_JPEG_EDGE.toFloat() / longEdge.toFloat()
                val sw = (width * scale).roundToInt().coerceAtLeast(2)
                val sh = (height * scale).roundToInt().coerceAtLeast(2)
                Bitmap.createScaledBitmap(cropped, sw, sh, true)
            } else {
                cropped
            }

            ByteArrayOutputStream().use { out ->
                scaledBitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)
                out.toByteArray()
            }
        } catch (e: Exception) {
            Log.e(TAG, "captureSingleJpeg failed", e)
            null
        } finally {
            if (scaledBitmap != null && scaledBitmap !== fullBitmap && !scaledBitmap.isRecycled) {
                scaledBitmap.recycle()
            }
            if (fullBitmap != null && !fullBitmap.isRecycled) {
                fullBitmap.recycle()
            }
            frame.close()
        }
    }

    private fun initMediaProjection(resultCode: Int, data: Intent): Boolean {
        return try {
            val mgr = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            val proj = mgr.getMediaProjection(resultCode, data) ?: return false
            proj.registerCallback(projectionCallback, mainHandler)

            val (dw, dh) = currentDisplaySize()
            val (sw, sh) = scaledCaptureSize(dw, dh)
            captureWidth = sw
            captureHeight = sh

            val reader = ImageReader.newInstance(sw, sh, PixelFormat.RGBA_8888, IMAGE_READER_MAX_IMAGES)
            val vd = proj.createVirtualDisplay(
                VIRTUAL_DISPLAY_NAME,
                sw,
                sh,
                resources.displayMetrics.densityDpi,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                reader.surface,
                null,
                mainHandler
            )
            mediaProjection = proj
            imageReader = reader
            virtualDisplay = vd
            true
        } catch (e: Exception) {
            Log.e(TAG, "Failed to init MediaProjection", e)
            false
        }
    }

    private fun resizeCaptureSurface(srcW: Int, srcH: Int) {
        val vd = virtualDisplay ?: return
        val (sw, sh) = scaledCaptureSize(srcW, srcH)
        if (sw == captureWidth && sh == captureHeight) return

        val oldReader = imageReader
        val newReader = ImageReader.newInstance(sw, sh, PixelFormat.RGBA_8888, IMAGE_READER_MAX_IMAGES)
        captureWidth = sw
        captureHeight = sh
        imageReader = newReader
        vd.resize(sw, sh, resources.displayMetrics.densityDpi)
        vd.setSurface(newReader.surface)
        oldReader?.close()
    }

    private fun scaledCaptureSize(srcW: Int, srcH: Int): Pair<Int, Int> {
        val longEdge = maxOf(srcW, srcH)
        if (longEdge <= MAX_JPEG_EDGE) return even(srcW) to even(srcH)
        val scale = MAX_JPEG_EDGE.toFloat() / longEdge.toFloat()
        return even((srcW * scale).roundToInt()) to even((srcH * scale).roundToInt())
    }

    private fun even(v: Int): Int {
        val c = v.coerceAtLeast(2)
        return if (c % 2 == 0) c else c - 1
    }

    private fun currentDisplaySize(): Pair<Int, Int> =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val b = windowManager.currentWindowMetrics.bounds
            b.width().coerceAtLeast(2) to b.height().coerceAtLeast(2)
        } else {
            val dm = resources.displayMetrics
            dm.widthPixels.coerceAtLeast(2) to dm.heightPixels.coerceAtLeast(2)
        }

    private fun releaseProjectionOnly() {
        virtualDisplay?.release()
        virtualDisplay = null
        imageReader?.close()
        imageReader = null
        mediaProjection?.let {
            try { it.unregisterCallback(projectionCallback) } catch (_: Exception) {}
            it.stop()
        }
        mediaProjection = null
    }

    private fun stopServiceGracefully() {
        releaseProjectionOnly()
        overlayController.detach()
        sessionMemory.clear()
        CaptureStateHolder.reset()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun startForegroundOverlayOnly(notification: Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun startForegroundMediaProjection(notification: Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun readPssMb(): Float = try {
        Debug.getPss() / 1024f
    } catch (_: Throwable) {
        0f
    }

    private fun updateSnapshot(block: (CaptureSnapshot) -> CaptureSnapshot) {
        CaptureStateHolder.update(block)
    }

    private fun createNotificationChannel() {
        val mgr = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val ch = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.notification_channel_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = getString(R.string.notification_channel_desc)
            setShowBadge(false)
        }
        mgr.createNotificationChannel(ch)
    }

    private fun buildNotification(text: String): Notification {
        val openIntent = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val stopIntent = PendingIntent.getService(
            this, 1, Intent(this, CaptureService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_overlay_badge)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(text)
            .setContentIntent(openIntent)
            .setOngoing(true)
            .addAction(0, "Dừng", stopIntent)
            .build()
    }

    companion object {
        private const val TAG = "CaptureService"
        private const val CHANNEL_ID = "tft_companion_coach"
        private const val NOTIFICATION_ID = 1001
        private const val VIRTUAL_DISPLAY_NAME = "TFTCompanionOnDemand"
        private const val IMAGE_READER_MAX_IMAGES = 2
        private const val MAX_JPEG_EDGE = 1280
        private const val JPEG_QUALITY = 80

        const val ACTION_START_OVERLAY = "com.tftcompanion.overlay.action.START_OVERLAY"
        const val ACTION_ENABLE_CAPTURE = "com.tftcompanion.overlay.action.ENABLE_CAPTURE"
        const val ACTION_CAPTURE_DENIED = "com.tftcompanion.overlay.action.CAPTURE_DENIED"
        const val ACTION_REFRESH_STATIC = "com.tftcompanion.overlay.action.REFRESH_STATIC"
        const val ACTION_STOP = "com.tftcompanion.overlay.action.STOP"

        const val EXTRA_RESULT_CODE = "extra_result_code"
        const val EXTRA_RESULT_DATA = "extra_result_data"
        const val EXTRA_SCAN_AFTER_GRANT = "extra_scan_after_grant"
    }
}
