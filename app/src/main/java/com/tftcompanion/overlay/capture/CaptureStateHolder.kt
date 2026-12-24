package com.tftcompanion.overlay.capture

import com.tftcompanion.overlay.core.model.BoardState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class CaptureStatus(val labelVi: String) {
    STOPPED("Đã dừng"),
    READY("Sẵn sàng"),
    AUTO_RUNNING("Auto quét"),
    SCANNING("Đang quét..."),
    SKIPPED_DUP("Bỏ qua khung trùng"),
    ERROR("Lỗi")
}

data class CaptureSnapshot(
    val running: Boolean = false,
    val autoMode: Boolean = false,
    val showDebugGuides: Boolean = false,
    val status: CaptureStatus = CaptureStatus.STOPPED,
    val capturedWidth: Int = 0,
    val capturedHeight: Int = 0,
    val lastMad: Float = 0f,
    val skippedCount: Int = 0,
    val processedCount: Int = 0,
    val lastPssMb: Float = 0f,
    val boardState: BoardState = BoardState(),
    val lastMessage: String = "Chưa bật chụp màn hình"
)

/**
 * Giữ trạng thái chạy nhẹ trong RAM để đồng bộ giữa CaptureService, BubbleView và MainActivity.
 * KHÔNG lưu consent token của MediaProjection tại đây.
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
