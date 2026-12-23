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
import com.tftcompanion.overlay.core.model.NormalizedRect
import com.tftcompanion.overlay.core.prefs.RoiStore
import com.tftcompanion.overlay.overlay.OverlayController
import com.tftcompanion.overlay.ui.CalibrationActivity
import com.tftcompanion.overlay.ui.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.nio.ByteBuffer

/**
 * Foreground Service chụp màn hình thụ động bằng MediaProjection chuẩn Android 14/15 (targetSdk 35):
 * - Gọi startForeground(FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION) TRƯỚC getMediaProjection().
 * - Đăng ký MediaProjection.Callback TRƯỚC createVirtualDisplay().
 * - Xử lý onCapturedContentResize() bằng resize()/setSurface() thay vì tạo lại VirtualDisplay.
 * - Không cache token qua restart, không khởi động từ BOOT_COMPLETED.
 * - Dùng maxImages=2, luôn close() Image và recycle() Bitmap tạm ngay trong finally.
 */
class CaptureService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val mainHandler = Handler(Looper.getMainLooper())
    private val frameDiffer = FrameDiffer()

    private lateinit var roiStore: RoiStore
    private lateinit var windowManager: WindowManager
    private lateinit var overlayController: OverlayController

    private var mediaProjection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null
    private var autoScanJob: Job? = null
    private var isProcessingFrame = false
    private var captureWidth = 0
    private var captureHeight = 0

    private val projectionCallback = object : MediaProjection.Callback() {
        override fun onStop() {
            Log.i(TAG, "MediaProjection đã dừng bởi hệ thống/người dùng")
            stopServiceGracefully("Phiên chụp màn hình đã kết thúc")
        }

        override fun onCapturedContentResize(width: Int, height: Int) {
            if (width <= 0 || height <= 0) return
            mainHandler.post { resizeCaptureSurface(width, height) }
        }
    }

    override fun onCreate() {
        super.onCreate()
        roiStore = RoiStore(this)
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        createNotificationChannel()
        overlayController = OverlayController(
            context = this,
            onScanOnce = { requestScan(force = true) },
            onToggleAuto = { toggleAutoMode() },
            onToggleGuides = { toggleGuides() },
            onOpenCalibration = { openCalibration() },
            onStopService = { stopServiceGracefully("Đã tắt overlay") }
        )
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopServiceGracefully("Đã dừng dịch vụ")
                return START_NOT_STICKY
            }

            ACTION_SCAN_ONCE -> {
                if (mediaProjection != null) requestScan(force = true)
                return START_NOT_STICKY
            }

            ACTION_REFRESH_ROIS -> {
                overlayController.updateGuides(roiStore.load(), roiStore.showRoiGuides)
                return START_NOT_STICKY
            }

            ACTION_START -> {
                // Bắt buộc gọi startForeground với type mediaProjection TRƯỚC khi lấy MediaProjection (API 34/35)
                startForegroundWithType(buildNotification("Đang chạy nền an toàn (chế độ thụ động)"))

                if (!Settings.canDrawOverlays(this)) {
                    stopServiceGracefully("Thiếu quyền hiển thị trên ứng dụng khác")
                    return START_NOT_STICKY
                }

                val resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED)
                val resultData: Intent? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(EXTRA_RESULT_DATA, Intent::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(EXTRA_RESULT_DATA)
                }

                if (resultCode != Activity.RESULT_OK || resultData == null) {
                    stopServiceGracefully("Chưa có quyền chụp màn hình")
                    return START_NOT_STICKY
                }

                if (mediaProjection != null) {
                    // Token Android 14+ là single-use: không tái tạo phiên đang chạy bằng intent cũ
                    overlayController.attach(roiStore.load(), roiStore.showRoiGuides)
                    return START_NOT_STICKY
                }

                if (!initMediaProjection(resultCode, resultData)) {
                    stopServiceGracefully("Không thể khởi tạo MediaProjection")
                    return START_NOT_STICKY
                }

                val guidesVisible = roiStore.showRoiGuides
                overlayController.attach(roiStore.load(), guidesVisible)
                val pssMb = readPssMb()
                CaptureStateHolder.update {
                    it.copy(
                        running = true,
                        autoMode = false,
                        showGuides = guidesVisible,
                        status = CaptureStatus.READY,
                        capturedWidth = captureWidth,
                        capturedHeight = captureHeight,
                        lastPssMb = pssMb,
                        lastMessage = "Sẵn sàng • ${captureWidth}x${captureHeight}"
                    )
                }
                overlayController.updateState(CaptureStateHolder.state.value)
                return START_NOT_STICKY
            }

            else -> {
                if (mediaProjection == null) {
                    stopSelf()
                }
                return START_NOT_STICKY
            }
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        overlayController.onConfigurationChanged()
        overlayController.updateGuides(roiStore.load(), roiStore.showRoiGuides)
        if (virtualDisplay != null) {
            val (w, h) = currentDisplaySize()
            resizeCaptureSurface(w, h)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        autoScanJob?.cancel()
        autoScanJob = null
        releaseProjectionResources()
        overlayController.detach()
        serviceScope.cancel()
        CaptureStateHolder.reset()
        super.onDestroy()
    }

    private fun initMediaProjection(resultCode: Int, data: Intent): Boolean {
        return try {
            val mgr = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            val projection = mgr.getMediaProjection(resultCode, data) ?: return false
            // Bắt buộc đăng ký callback TRƯỚC createVirtualDisplay() (Android 14+)
            projection.registerCallback(projectionCallback, mainHandler)

            val (dispW, dispH) = currentDisplaySize()
            val (scaledW, scaledH) = RoiCropper.computeScaledSize(dispW, dispH)
            captureWidth = scaledW
            captureHeight = scaledH

            val reader = ImageReader.newInstance(scaledW, scaledH, PixelFormat.RGBA_8888, IMAGE_READER_MAX_IMAGES)
            val densityDpi = resources.displayMetrics.densityDpi
            val vd = projection.createVirtualDisplay(
                VIRTUAL_DISPLAY_NAME,
                scaledW,
                scaledH,
                densityDpi,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                reader.surface,
                null,
                mainHandler
            )

            mediaProjection = projection
            imageReader = reader
            virtualDisplay = vd
            true
        } catch (e: SecurityException) {
            Log.e(TAG, "SecurityException khi khởi tạo MediaProjection", e)
            false
        } catch (e: IllegalStateException) {
            Log.e(TAG, "IllegalStateException khi khởi tạo MediaProjection", e)
            false
        }
    }

    private fun resizeCaptureSurface(sourceWidth: Int, sourceHeight: Int) {
        val vd = virtualDisplay ?: return
        val (scaledW, scaledH) = RoiCropper.computeScaledSize(sourceWidth, sourceHeight)
        if (scaledW == captureWidth && scaledH == captureHeight) return

        val oldReader = imageReader
        val newReader = ImageReader.newInstance(scaledW, scaledH, PixelFormat.RGBA_8888, IMAGE_READER_MAX_IMAGES)
        captureWidth = scaledW
        captureHeight = scaledH
        imageReader = newReader
        frameDiffer.reset()

        vd.resize(scaledW, scaledH, resources.displayMetrics.densityDpi)
        vd.setSurface(newReader.surface)
        oldReader?.close()

        CaptureStateHolder.update {
            it.copy(
                capturedWidth = scaledW,
                capturedHeight = scaledH,
                lastMessage = "Đã đổi khung chụp: ${scaledW}x${scaledH}"
            )
        }
        overlayController.updateState(CaptureStateHolder.state.value)
    }

    private fun toggleAutoMode() {
        val currentlyAuto = CaptureStateHolder.state.value.autoMode
        if (currentlyAuto) {
            autoScanJob?.cancel()
            autoScanJob = null
            CaptureStateHolder.update {
                it.copy(autoMode = false, status = CaptureStatus.READY, lastMessage = "Đã tạm dừng Auto")
            }
            overlayController.updateState(CaptureStateHolder.state.value)
            return
        }

        autoScanJob?.cancel()
        frameDiffer.reset()
        CaptureStateHolder.update {
            it.copy(autoMode = true, status = CaptureStatus.AUTO_RUNNING, lastMessage = "Auto ~0.7 FPS (skip khung trùng)")
        }
        overlayController.updateState(CaptureStateHolder.state.value)

        autoScanJob = serviceScope.launch {
            while (isActive) {
                requestScan(force = false)
                delay(roiStore.captureIntervalMs)
            }
        }
    }

    private fun toggleGuides() {
        val next = !roiStore.showRoiGuides
        roiStore.showRoiGuides = next
        val cfg = roiStore.load()
        overlayController.updateGuides(cfg, next)
        CaptureStateHolder.update { it.copy(showGuides = next) }
        overlayController.updateState(CaptureStateHolder.state.value)
    }

    private fun openCalibration() {
        val intent = Intent(this, CalibrationActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        startActivity(intent)
    }

    private fun requestScan(force: Boolean) {
        if (isProcessingFrame) return
        val reader = imageReader ?: return
        isProcessingFrame = true

        serviceScope.launch {
            val outcome = withContext(Dispatchers.Default) {
                var image: Image? = null
                try {
                    image = reader.acquireLatestImage() ?: return@withContext null
                    val plane = image.planes.firstOrNull() ?: return@withContext null
                    val diff = frameDiffer.compareRgbaBuffer(
                        buffer = plane.buffer,
                        width = image.width,
                        height = image.height,
                        rowStride = plane.rowStride,
                        pixelStride = plane.pixelStride
                    )
                    if (!force && diff.isDuplicate) {
                        return@withContext ScanOutcome(
                            skipped = true,
                            mad = diff.mad,
                            width = image.width,
                            height = image.height,
                            roiSummary = "Khung hình trùng (MAD=${String.format("%.2f", diff.mad)})"
                        )
                    }

                    // Crop riêng từng vùng nhỏ từ ByteBuffer (KHÔNG tạo Bitmap full-screen) và recycle ngay.
                    val cfg = roiStore.load()
                    var croppedCount = 0
                    val sampleRois = cfg.augments + cfg.shop + listOf(cfg.items, cfg.roundGold)
                    for (roi in sampleRois) {
                        val bmp = extractRoiBitmap(
                            buffer = plane.buffer,
                            frameWidth = image.width,
                            frameHeight = image.height,
                            rowStride = plane.rowStride,
                            pixelStride = plane.pixelStride,
                            roi = roi
                        )
                        try {
                            if (bmp != null) {
                                // GĐ 3 sẽ đưa bmp vào ML Kit OCR hoặc dHash/Histogram ngay tại đây
                                croppedCount++
                            }
                        } finally {
                            if (bmp != null && !bmp.isRecycled) bmp.recycle()
                        }
                    }

                    ScanOutcome(
                        skipped = false,
                        mad = diff.mad,
                        width = image.width,
                        height = image.height,
                        roiSummary = "Đã kiểm tra $croppedCount ROI (đã recycle bitmap)"
                    )
                } finally {
                    image?.close()
                }
            }

            isProcessingFrame = false
            val pssMb = readPssMb()
            if (outcome != null) {
                CaptureStateHolder.update { cur ->
                    val nextStatus = when {
                        outcome.skipped -> CaptureStatus.SKIPPED_DUP
                        cur.autoMode -> CaptureStatus.AUTO_RUNNING
                        else -> CaptureStatus.READY
                    }
                    cur.copy(
                        status = nextStatus,
                        capturedWidth = outcome.width,
                        capturedHeight = outcome.height,
                        lastMad = outcome.mad,
                        skippedCount = if (outcome.skipped) cur.skippedCount + 1 else cur.skippedCount,
                        processedCount = if (!outcome.skipped) cur.processedCount + 1 else cur.processedCount,
                        lastPssMb = pssMb,
                        lastMessage = outcome.roiSummary
                    )
                }
                overlayController.updateState(CaptureStateHolder.state.value)
            }
        }
    }

    /**
     * Trích xuất trực tiếp 1 vùng ROI nhỏ từ RGBA ByteBuffer thành Bitmap kích thước đúng ROI
     * để tránh cấp phát Bitmap toàn màn hình tốn RAM.
     */
    private fun extractRoiBitmap(
        buffer: ByteBuffer,
        frameWidth: Int,
        frameHeight: Int,
        rowStride: Int,
        pixelStride: Int,
        roi: NormalizedRect
    ): Bitmap? {
        if (frameWidth <= 0 || frameHeight <= 0 || pixelStride < 3) return null
        val px = RoiCropper.toPixelRect(roi, frameWidth, frameHeight)
        if (px.width <= 0 || px.height <= 0) return null

        val pixels = IntArray(px.width * px.height)
        val basePos = buffer.position()
        val limit = buffer.limit()
        var dstIdx = 0
        for (y in px.top until (px.top + px.height)) {
            val rowOffset = basePos + y * rowStride
            for (x in px.left until (px.left + px.width)) {
                val srcIdx = rowOffset + x * pixelStride
                if (srcIdx + 2 < limit) {
                    val r = buffer.get(srcIdx).toInt() and 0xFF
                    val g = buffer.get(srcIdx + 1).toInt() and 0xFF
                    val b = buffer.get(srcIdx + 2).toInt() and 0xFF
                    pixels[dstIdx] = (0xFF shl 24) or (r shl 16) or (g shl 8) or b
                } else {
                    pixels[dstIdx] = 0xFF000000.toInt()
                }
                dstIdx++
            }
        }
        return Bitmap.createBitmap(pixels, px.width, px.height, Bitmap.Config.ARGB_8888)
    }

    private fun currentDisplaySize(): Pair<Int, Int> {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = windowManager.currentWindowMetrics.bounds
            bounds.width().coerceAtLeast(2) to bounds.height().coerceAtLeast(2)
        } else {
            val dm = resources.displayMetrics
            dm.widthPixels.coerceAtLeast(2) to dm.heightPixels.coerceAtLeast(2)
        }
    }

    private fun readPssMb(): Float {
        return try {
            Debug.getPss() / 1024f
        } catch (_: Throwable) {
            0f
        }
    }

    private fun stopServiceGracefully(reason: String) {
        Log.i(TAG, "Dừng CaptureService: $reason")
        autoScanJob?.cancel()
        autoScanJob = null
        releaseProjectionResources()
        overlayController.detach()
        CaptureStateHolder.reset()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun releaseProjectionResources() {
        virtualDisplay?.release()
        virtualDisplay = null
        imageReader?.close()
        imageReader = null
        mediaProjection?.let {
            try {
                it.unregisterCallback(projectionCallback)
            } catch (_: Exception) {
            }
            it.stop()
        }
        mediaProjection = null
    }

    private fun startForegroundWithType(notification: Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun createNotificationChannel() {
        val mgr = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.notification_channel_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = getString(R.string.notification_channel_desc)
            setShowBadge(false)
        }
        mgr.createNotificationChannel(channel)
    }

    private fun buildNotification(text: String): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, CaptureService::class.java).apply { action = ACTION_STOP },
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

    private data class ScanOutcome(
        val skipped: Boolean,
        val mad: Float,
        val width: Int,
        val height: Int,
        val roiSummary: String
    )

    companion object {
        private const val TAG = "CaptureService"
        private const val CHANNEL_ID = "tft_companion_capture"
        private const val NOTIFICATION_ID = 1001
        private const val VIRTUAL_DISPLAY_NAME = "TFTCompanionCapture"
        private const val IMAGE_READER_MAX_IMAGES = 2

        const val ACTION_START = "com.tftcompanion.overlay.action.START"
        const val ACTION_STOP = "com.tftcompanion.overlay.action.STOP"
        const val ACTION_SCAN_ONCE = "com.tftcompanion.overlay.action.SCAN_ONCE"
        const val ACTION_REFRESH_ROIS = "com.tftcompanion.overlay.action.REFRESH_ROIS"

        const val EXTRA_RESULT_CODE = "extra_result_code"
        const val EXTRA_RESULT_DATA = "extra_result_data"
    }
}
