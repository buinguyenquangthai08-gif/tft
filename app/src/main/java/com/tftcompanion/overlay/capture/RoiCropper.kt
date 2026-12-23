package com.tftcompanion.overlay.capture

import android.graphics.Bitmap
import com.tftcompanion.overlay.core.model.NormalizedRect
import kotlin.math.roundToInt

data class PixelRect(
    val left: Int,
    val top: Int,
    val width: Int,
    val height: Int
)

/**
 * Chuyển đổi tọa độ ROI chuẩn hóa (0.0..1.0) sang pixel thực tế trên khung hình chụp
 * hoặc màn hình overlay, có trừ phần viền cutout nếu được truyền vào.
 */
object RoiCropper {
    fun toPixelRect(
        rect: NormalizedRect,
        frameWidth: Int,
        frameHeight: Int,
        insetLeft: Int = 0,
        insetTop: Int = 0,
        insetRight: Int = 0,
        insetBottom: Int = 0
    ): PixelRect {
        require(frameWidth > 0 && frameHeight > 0) { "Kích thước khung hình phải > 0" }
        val usableW = (frameWidth - insetLeft - insetRight).coerceAtLeast(1)
        val usableH = (frameHeight - insetTop - insetBottom).coerceAtLeast(1)
        val safe = rect.normalized()

        val l = (insetLeft + (safe.left * usableW).roundToInt()).coerceIn(0, frameWidth - 1)
        val t = (insetTop + (safe.top * usableH).roundToInt()).coerceIn(0, frameHeight - 1)
        val r = (insetLeft + (safe.right * usableW).roundToInt()).coerceIn(l + 1, frameWidth)
        val b = (insetTop + (safe.bottom * usableH).roundToInt()).coerceIn(t + 1, frameHeight)
        return PixelRect(l, t, r - l, b - t)
    }

    /**
     * Tính kích thước capture đã scale xuống để giữ RAM thấp mà vẫn bảo toàn tỷ lệ khung hình.
     */
    fun computeScaledSize(
        sourceWidth: Int,
        sourceHeight: Int,
        maxLongEdge: Int = DEFAULT_MAX_CAPTURE_EDGE
    ): Pair<Int, Int> {
        require(sourceWidth > 0 && sourceHeight > 0) { "Kích thước nguồn phải > 0" }
        val longEdge = maxOf(sourceWidth, sourceHeight)
        if (longEdge <= maxLongEdge) {
            return makeEven(sourceWidth) to makeEven(sourceHeight)
        }
        val scale = maxLongEdge.toFloat() / longEdge.toFloat()
        val w = (sourceWidth * scale).roundToInt().coerceAtLeast(2)
        val h = (sourceHeight * scale).roundToInt().coerceAtLeast(2)
        return makeEven(w) to makeEven(h)
    }

    /**
     * Crop vùng ROI thành Bitmap tạm và đảm bảo luôn gọi `recycle()` ngay sau khi block kết thúc.
     */
    inline fun <T> withCroppedBitmap(
        source: Bitmap,
        rect: NormalizedRect,
        block: (Bitmap) -> T
    ): T {
        val px = toPixelRect(rect, source.width, source.height)
        val cropped = Bitmap.createBitmap(source, px.left, px.top, px.width, px.height)
        return try {
            block(cropped)
        } finally {
            if (!cropped.isRecycled && cropped !== source) {
                cropped.recycle()
            }
        }
    }

    private fun makeEven(value: Int): Int {
        val clamped = value.coerceAtLeast(2)
        return if (clamped % 2 == 0) clamped else clamped - 1
    }

    const val DEFAULT_MAX_CAPTURE_EDGE = 1280
}
