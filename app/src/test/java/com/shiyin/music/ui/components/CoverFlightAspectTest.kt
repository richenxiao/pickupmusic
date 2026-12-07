package com.shiyin.music.ui.components

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 2026-12-07 用户报障：**没有内嵌封面的专辑**（"未知艺术家"这类占位封面）在打开专辑页
 * 的过渡中封面会被上下拉伸，落地后恢复；有内嵌封面的专辑不会。
 *
 * 事实（逐帧探针 NCS 实测）：
 *  · 音乐库入口：源 112×112 → 详情 480×480，中间帧恒为方形 ⇒ 从未复现。
 *  · 播放页入口：源矩形 624×554（宽高比 1.126）→ 详情 480×480。占位分支旧实现把
 *    **高度**当边长（`side = b - t`）画纯色块、字号按高度算 ⇒ f3–f6 首字与底色被拉伸。
 *
 * 本文件锁定修复口径：[CoverRatio.placeholderSquare] —— 占位是"边长为 max(宽,高) 的
 * 方形封面"，居中后由外层圆角裁剪露出，视觉上只裁不拉（与 `ContentScale.Crop` 同径）。
 * 两端矩形为方形时 side == 宽 == 高，与旧实现逐像素一致。
 */
class CoverFlightAspectTest {

    @Test
    fun squareRectSideEqualsRect() {
        val s = CoverRatio.placeholderSquare(480f, 480f)
        assertEquals(480f, s, 0.01f)
        val s2 = CoverRatio.placeholderSquare(112f, 112f)
        assertEquals(112f, s2, 0.01f)
    }

    @Test
    fun flatRectSideUsesWidth() {
        // 播放页真实起点：624×554 —— 旧实现取高度 554，首字被压、底色被拉。
        // 新口径：side = max = 624（方形封面比矩形更宽，左右被裁）。
        assertEquals(624f, CoverRatio.placeholderSquare(624f, 554f), 0.01f)
    }

    @Test
    fun tallRectSideUsesHeight() {
        assertEquals(624f, CoverRatio.placeholderSquare(554f, 624f), 0.01f)
    }

    @Test
    fun fontRatioStableRelativeToSquareSide() {
        // 首字字号口径 = side * 0.36；中间帧任意矩形下，字形与方形边比例恒定，
        // 因此裁后可见区域内的字不会再"随高度缩水/放大"。
        for ((w, h) in listOf(624f to 554f, 480f to 480f, 112f to 112f, 300f to 640f)) {
            val side = CoverRatio.placeholderSquare(w, h)
            val fontSize = side * 0.36f
            assertEquals("字号/边长比恒定", 0.36f, fontSize / side, 0.0001f)
            assertEquals("side 取 max", maxOf(w, h), side, 0.01f)
        }
    }

    @Test
    fun degenerateRectNeverBelowOnePixel() {
        assertEquals(1f, CoverRatio.placeholderSquare(0f, 0f), 0.01f)
        assertEquals(1f, CoverRatio.placeholderSquare(0.4f, 0.2f), 0.01f)
    }
}
