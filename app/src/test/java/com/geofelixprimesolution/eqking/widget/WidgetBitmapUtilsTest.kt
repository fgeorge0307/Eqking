package com.geofelixprimesolution.eqking.widget

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetBitmapUtilsTest {

    @Test
    fun `computeMemoryCapBytes follows 6 x W x H formula`() {
        // Standard 1080x2400 screen -> 6 * 1080 * 2400 = 15,552,000 bytes
        assertEquals(15_552_000L, WidgetBitmapUtils.computeMemoryCapBytes(1080, 2400))
        // Non-positive dimensions return 0
        assertEquals(0L, WidgetBitmapUtils.computeMemoryCapBytes(0, 2400))
        assertEquals(0L, WidgetBitmapUtils.computeMemoryCapBytes(1080, -10))
    }

    @Test
    fun `scaleDimensionsToBudget preserves dimensions already within budget`() {
        val cap = WidgetBitmapUtils.computeMemoryCapBytes(1080, 2400)
        val (w, h) = WidgetBitmapUtils.scaleDimensionsToBudget(
            widthPx = 600,
            heightPx = 200,
            capBytes = cap,
            bytesPerPixel = 4L,
            distinctImageCount = 1
        )
        assertEquals(600, w)
        assertEquals(200, h)
    }

    @Test
    fun `scaleDimensionsToBudget downscales oversized bitmaps under per-image ceiling`() {
        val smallCap = 400_000L // ~400 KB total
        val (w, h) = WidgetBitmapUtils.scaleDimensionsToBudget(
            widthPx = 1000,
            heightPx = 500,
            capBytes = smallCap,
            bytesPerPixel = 4L,
            distinctImageCount = 2
        )
        val perImageCap = smallCap / 2
        assertTrue("Scaled bitmap bytes must fit under perImageCap", w.toLong() * h.toLong() * 4L <= perImageCap)
        assertTrue("Aspect ratio should remain ~2:1", w > h)
    }

    @Test
    fun `scaleDimensionsToBudget clamps non-positive inputs to at least 1px`() {
        val (w, h) = WidgetBitmapUtils.scaleDimensionsToBudget(
            widthPx = 0,
            heightPx = -5,
            capBytes = 10_000L
        )
        assertEquals(1, w)
        assertEquals(1, h)
    }
}
