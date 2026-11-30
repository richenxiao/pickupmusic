package com.shiyin.music.data.audio

import org.junit.Assert.assertTrue
import org.junit.Test

class BpmEstimatorTest {
    @Test fun `synthetic 120 bpm click track is detected near 120`() {
        val rate = 11_025
        val samples = FloatArray(rate * 20)
        val interval = rate / 2 // 120 BPM
        var pos = 0
        while (pos < samples.size) {
            val len = minOf(rate / 10, samples.size - pos)
            for (i in 0 until len) samples[pos + i] = 0.8f * kotlin.math.exp(-i / (rate / 40f))
            pos += interval
        }
        val bpm = BpmEstimator.estimateFromPcm(samples, rate)
        assertTrue("expected ~120, got $bpm", bpm != null && kotlin.math.abs(bpm - 120) <= 3)
    }

    @Test fun `silence returns null`() {
        assertTrue(BpmEstimator.estimateFromPcm(FloatArray(11_025 * 20), 11_025) == null)
    }
}
