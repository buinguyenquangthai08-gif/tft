package com.tftcompanion.overlay.ui

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.os.Bundle
import androidx.core.content.ContextCompat
import com.tftcompanion.overlay.capture.CaptureService

/**
 * Activity trong suốt giúp xin quyền MediaProjection 1 chạm ngay khi người dùng bấm chụp màn hình
 * trong game (mà không bắt quay về MainActivity).
 */
class ProjectionPromptActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val mgr = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        @Suppress("DEPRECATION")
        startActivityForResult(mgr.createScreenCaptureIntent(), REQ_CAPTURE)
    }

    @Deprecated("Dùng Activity API gốc để không kéo androidx.activity/appcompat")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQ_CAPTURE) {
            if (resultCode == RESULT_OK && data != null) {
                val triggerScan = intent.getBooleanExtra(EXTRA_SCAN_AFTER_GRANT, true)
                val svcIntent = Intent(this, CaptureService::class.java).apply {
                    action = CaptureService.ACTION_ENABLE_CAPTURE
                    putExtra(CaptureService.EXTRA_RESULT_CODE, resultCode)
                    putExtra(CaptureService.EXTRA_RESULT_DATA, data)
                    putExtra(CaptureService.EXTRA_SCAN_AFTER_GRANT, triggerScan)
                }
                ContextCompat.startForegroundService(this, svcIntent)
            } else {
                startService(
                    Intent(this, CaptureService::class.java).apply {
                        action = CaptureService.ACTION_CAPTURE_DENIED
                    }
                )
            }
        }
        finish()
        @Suppress("DEPRECATION")
        overridePendingTransition(0, 0)
    }

    companion object {
        private const val REQ_CAPTURE = 3001
        const val EXTRA_SCAN_AFTER_GRANT = "extra_scan_after_grant"
    }
}
