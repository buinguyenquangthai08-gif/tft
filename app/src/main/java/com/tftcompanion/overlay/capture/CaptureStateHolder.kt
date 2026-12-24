package com.tftcompanion.overlay.capture

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class CaptureSnapshot(
    val overlayRunning: Boolean = false,
    val captureReady: Boolean = false,
    val isLoadingAi: Boolean = false,
    val hasUnreadResult: Boolean = false,
    val selectedEmblemCount: Int = 0,
    val lastPssMb: Float = 0f,
    val statusMessage: String = "Sẵn sàng"
)

/**
 * Giữ trạng thái chạy siêu nhẹ trong RAM để đồng bộ giữa CaptureService, BubbleView và MainActivity.
 * KHÔNG lưu consent token của MediaProjection hay ảnh JPEG cũ.
 */
object CaptureStateHolder {
    private val _state = MutableStateFlow(CaptureSnapshot())
    val state: StateFlow<CaptureSnapshot> = _state.asStateFlow()

    fun update(transform: (CaptureSnapshot) -> CaptureSnapshot) {
        _state.value = transform(_state.value)
    }

    fun reset() {
        _state.value = CaptureSnapshot()
    }
}
