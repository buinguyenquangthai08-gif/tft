package com.tftcompanion.overlay.capture

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FrameDifferTest {

    private fun solidRgba(width: Int, height: Int, r: Int, g: Int, b: Int, rowStride: Int = width * 4): ByteArray {
        val data = ByteArray(rowStride * height)
        for (y in 0 until height) {
            val rowOff = y * rowStride
            for (x in 0 until width) {
                val px = rowOff + x * 4
                data[px] = r.toByte()
                data[px + 1] = g.toByte()
                data[px + 2] = b.toByte()
                data[px + 3] = 255.toByte()
            }
        }
        return data
    }

    @Test
    fun firstFrameIsNeverSkippedAndIdenticalSecondFrameIsSkipped() {
        val differ = FrameDiffer(duplicateThreshold = 2.5f)
        val frame = solidRgba(128, 72, 40, 80, 120)

        val first = differ.compareRgbaBytes(frame, 128, 72)
        assertTrue(first.isFirstFrame)
        assertFalse(first.isDuplicate)

        val second = differ.compareRgbaBytes(frame, 128, 72)
        assertFalse(second.isFirstFrame)
        assertTrue(second.isDuplicate)
        assertEquals(0f, second.mad, 0.001f)
    }

    @Test
    fun significantChangeIsDetectedEvenWithRowPadding() {
        val differ = FrameDiffer(duplicateThreshold = 2.5f)
        val width = 128
        val height = 72
        val paddedStride = width * 4 + 32 // mô phỏng GPU row padding

        val dark = solidRgba(width, height, 10, 10, 10, paddedStride)
        val bright = solidRgba(width, height, 200, 200, 200, paddedStride)

        differ.compareRgbaBytes(dark, width, height, rowStride = paddedStride)
        val changed = differ.compareRgbaBytes(bright, width, height, rowStride = paddedStride)
        assertFalse(changed.isDuplicate)
        assertTrue(changed.mad > 150f)

        val dupAfterChange = differ.compareRgbaBytes(bright, width, height, rowStride = paddedStride)
        assertTrue(dupAfterChange.isDuplicate)
    }

    @Test
    fun resetTreatsNextFrameAsFirst() {
        val differ = FrameDiffer()
        val frame = solidRgba(64, 36, 100, 100, 100)
        differ.compareRgbaBytes(frame, 64, 36)
        differ.reset()
        val afterReset = differ.compareRgbaBytes(frame, 64, 36)
        assertTrue(afterReset.isFirstFrame)
        assertFalse(afterReset.isDuplicate)
    }
}
