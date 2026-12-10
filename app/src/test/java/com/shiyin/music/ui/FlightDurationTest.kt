package com.shiyin.music.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 2026-12-10 报障回归：模拟器 `animator_duration_scale=10` 时，播放页→专辑的
 * 封面飞行只有 3 帧就落位，观感是"封面瞬间蹦到专辑页、专辑静态封面提前出现"。
 *
 * 根因：Flight.play 的 [scale] 语义是"时长倍数"（10 = 慢 10 倍），旧实现每帧
 * **乘以**它 ⇒ 10× 时飞行快 10 倍，与系统里其它动画（变慢）相反。
 * 这里锁死纯函数语义，防止再次写反。
 */
class FlightDurationTest {

    /** 16ms 一帧、1× 缩放：FlightMs=500ms 应约 500/16≈31 帧到 1。 */
    @Test
    fun oneXAdvancesOneFlightMillisecondPerMillisecond() {
        val f = Flight.FlightProgress(scale = 1f)
        var frames = 0
        while (f.advance(16_000_000L) && frames < 10_000) frames++
        assertTrue("1× 应在 ~31 帧内落定，实际 $frames", frames in 25..40)
    }

    /** 10×（系统动画变慢 10 倍）时飞行也必须慢 10 倍：约 310 帧。 */
    @Test
    fun tenXIsSlowerNotFaster() {
        val f = Flight.FlightProgress(scale = 10f)
        var frames = 0
        while (f.advance(16_000_000L) && frames < 100_000) frames++
        assertTrue("10× 应约 310 帧（慢 10 倍），实际 $frames", frames in 260..360)
    }

    /** 0 缩放：立刻落定（无障碍"移除动画"）。 */
    @Test
    fun zeroScaleSettlesImmediately() {
        val f = Flight.FlightProgress(scale = 0f)
        assertEquals(1f, f.rawT, 0f)
    }
}
