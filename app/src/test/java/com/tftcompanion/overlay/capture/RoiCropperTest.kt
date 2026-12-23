package com.tftcompanion.overlay.capture

import com.tftcompanion.overlay.core.model.NormalizedRect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RoiCropperTest {

    @Test
    fun toPixelRectMapsFullScreenAccurately() {
        val rect = NormalizedRect(0.25f, 0.5f, 0.75f, 1.0f)
        val px = RoiCropper.toPixelRect(rect, frameWidth = 1000, frameHeight = 500)
        assertEquals(250, px.left)
        assertEquals(250, px.top)
        assertEquals(500, px.width)
        assertEquals(250, px.height)
    }

    @Test
    fun toPixelRectRespectsInsets() {
        val rect = NormalizedRect(0f, 0f, 1f, 1f)
        val px = RoiCropper.toPixelRect(
            rect,
            frameWidth = 1200,
            frameHeight = 600,
            insetLeft = 80,
            insetTop = 20,
            insetRight = 40,
            insetBottom = 20
        )
        assertEquals(80, px.left)
        assertEquals(20, px.top)
        assertEquals(1080, px.width)
        assertEquals(560, px.height)
    }

    @Test
    fun computeScaledSizeCapsLongEdgeAndPreservesAspect() {
        val (w, h) = RoiCropper.computeScaledSize(sourceWidth = 2400, sourceHeight = 1080, maxLongEdge = 1280)
        assertEquals(1280, w)
        assertEquals(576, h)
        assertTrue(w % 2 == 0 && h % 2 == 0)
    }

    @Test
    fun computeScaledSizeKeepsSmallerFrame() {
        val (w, h) = RoiCropper.computeScaledSize(sourceWidth = 1000, sourceHeight = 500, maxLongEdge = 1280)
        assertEquals(1000, w)
        assertEquals(500, h)
    }
}
