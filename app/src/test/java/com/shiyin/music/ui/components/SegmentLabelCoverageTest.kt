package com.shiyin.music.ui.components

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SegmentLabelCoverageTest {
    @Test
    fun `clicked target stays unselected until thumb reaches its label`() {
        assertTrue(segmentLabelCovered(index = 0, count = 5, thumbLeft = 0f, widthPx = 500f, insetPx = 6f))
        assertFalse(segmentLabelCovered(index = 3, count = 5, thumbLeft = 0f, widthPx = 500f, insetPx = 6f))
        assertFalse(segmentLabelCovered(index = 3, count = 5, thumbLeft = 190f, widthPx = 500f, insetPx = 6f))
        assertTrue(segmentLabelCovered(index = 3, count = 5, thumbLeft = 300f, widthPx = 500f, insetPx = 6f))
    }

    @Test
    fun `label coverage follows dragged thumb rather than selected index`() {
        assertFalse(segmentLabelCovered(index = 0, count = 3, thumbLeft = 150f, widthPx = 300f, insetPx = 6f))
        assertTrue(segmentLabelCovered(index = 2, count = 3, thumbLeft = 160f, widthPx = 300f, insetPx = 6f))
    }
}
