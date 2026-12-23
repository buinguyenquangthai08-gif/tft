package com.tftcompanion.overlay.core.util

import org.junit.Assert.assertEquals
import org.junit.Test

class TextNormTest {

    @Test
    fun normalizeViRemovesDiacriticsAndConvertsDStroke() {
        assertEquals("dau truong chan ly", TextNorm.normalizeVi("Đấu Trường Chân Lý"))
        assertEquals("kiem hiep", TextNorm.normalizeVi("Kiếm Hiệp!"))
        assertEquals("loi nang cap 1", TextNorm.normalizeVi("  Lõi   Nâng Cấp #1 "))
    }

    @Test
    fun normalizeViHandlesBlankInput() {
        assertEquals("", TextNorm.normalizeVi("   "))
    }
}
