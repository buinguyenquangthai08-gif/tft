package com.tftcompanion.overlay.capture

import java.nio.ByteBuffer
import kotlin.math.abs

data class FrameDiffResult(
    val mad: Float,
    val isDuplicate: Boolean,
    val isFirstFrame: Boolean
)

/**
 * Phát hiện khung hình trùng lặp trực tiếp trên buffer RGBA (zero Bitmap allocation).
 * Sử dụng lưới xám cố định 64x36 (~2.3 KB) để tính Mean Absolute Difference (MAD).
 */
class FrameDiffer(
    private val gridWidth: Int = DEFAULT_GRID_WIDTH,
    private val gridHeight: Int = DEFAULT_GRID_HEIGHT,
    private val duplicateThreshold: Float = DEFAULT_DUPLICATE_THRESHOLD
) {
    private val sampleCount = gridWidth * gridHeight
    private val previousLuma = IntArray(sampleCount)
    private val currentLuma = IntArray(sampleCount)
    private var hasPrevious = false

    fun reset() {
        hasPrevious = false
    }

    /**
     * Đọc trực tiếp từ [ByteBuffer] của `Image.Plane[0]` (RGBA_8888).
     */
    fun compareRgbaBuffer(
        buffer: ByteBuffer,
        width: Int,
        height: Int,
        rowStride: Int,
        pixelStride: Int
    ): FrameDiffResult {
        if (width <= 0 || height <= 0 || rowStride <= 0 || pixelStride < 3) {
            return FrameDiffResult(mad = 255f, isDuplicate = false, isFirstFrame = !hasPrevious)
        }
        val basePos = buffer.position()
        val limit = buffer.limit()
        var idx = 0
        for (gy in 0 until gridHeight) {
            val y = ((gy + 0.5f) * height / gridHeight).toInt().coerceIn(0, height - 1)
            val rowOffset = basePos + y * rowStride
            for (gx in 0 until gridWidth) {
                val x = ((gx + 0.5f) * width / gridWidth).toInt().coerceIn(0, width - 1)
                val pxOffset = rowOffset + x * pixelStride
                if (pxOffset + 2 < limit) {
                    val r = buffer.get(pxOffset).toInt() and 0xFF
                    val g = buffer.get(pxOffset + 1).toInt() and 0xFF
                    val b = buffer.get(pxOffset + 2).toInt() and 0xFF
                    currentLuma[idx] = (77 * r + 150 * g + 29 * b) shr 8
                } else {
                    currentLuma[idx] = 0
                }
                idx++
            }
        }
        return finishComparison()
    }

    /**
     * Overload mảng byte phục vụ unit test JVM thuần.
     */
    fun compareRgbaBytes(
        rgba: ByteArray,
        width: Int,
        height: Int,
        rowStride: Int = width * 4,
        pixelStride: Int = 4
    ): FrameDiffResult {
        return compareRgbaBuffer(ByteBuffer.wrap(rgba), width, height, rowStride, pixelStride)
    }

    private fun finishComparison(): FrameDiffResult {
        if (!hasPrevious) {
            System.arraycopy(currentLuma, 0, previousLuma, 0, sampleCount)
            hasPrevious = true
            return FrameDiffResult(mad = 255f, isDuplicate = false, isFirstFrame = true)
        }

        var sumDiff = 0L
        for (i in 0 until sampleCount) {
            sumDiff += abs(currentLuma[i] - previousLuma[i])
        }
        val mad = sumDiff.toFloat() / sampleCount.toFloat()
        val isDuplicate = mad < duplicateThreshold
        if (!isDuplicate) {
            System.arraycopy(currentLuma, 0, previousLuma, 0, sampleCount)
        }
        return FrameDiffResult(mad = mad, isDuplicate = isDuplicate, isFirstFrame = false)
    }

    companion object {
        const val DEFAULT_GRID_WIDTH = 64
        const val DEFAULT_GRID_HEIGHT = 36
        const val DEFAULT_DUPLICATE_THRESHOLD = 2.5f
    }
}
