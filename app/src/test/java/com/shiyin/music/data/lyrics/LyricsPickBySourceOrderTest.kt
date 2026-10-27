package com.shiyin.music.data.lyrics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * J1（2026-10-27）"谁先带回时间轴谁先出"之后的**兜底挑选**回归锁。
 *
 * 背景：并发拉多个源，到达顺序 = 网络快慢，**与优先级无关**。带时间轴的结果一到达就被
 * 直接采用（不进这张表）；只有当**没有任何源**给出带时间轴的歌词时才会走到这里，
 * 此时必须按 [LyricsFetcher.pickBySourceOrder] 的 `order`（= 用户设的查询顺序 = 优先级）
 * 挑，而不是按"谁先到"挑 —— 否则慢一点的高优先级源就永远轮不到。
 */
class LyricsPickBySourceOrderTest {

    private val order = listOf("LRCLIB", "网易云音乐", "LrcShare")

    @Test
    fun `到达顺序与优先级无关时——按源顺序取，不按谁先到`() {
        // LrcShare 先返回、LRCLIB 后返回；优先级上 LRCLIB 更高 ⇒ 必须选 LRCLIB
        val arrived = linkedMapOf("LrcShare" to "c", "LRCLIB" to "a")
        assertEquals("LRCLIB" to "a", LyricsFetcher.pickBySourceOrder(order, arrived))
    }

    @Test
    fun `只到达低优先级源时——也返回它，总比没有好`() {
        val arrived = linkedMapOf("LrcShare" to "c")
        assertEquals("LrcShare" to "c", LyricsFetcher.pickBySourceOrder(order, arrived))
    }

    @Test
    fun `空表——返回 null（调用方据此判全都没结果）`() {
        assertNull(LyricsFetcher.pickBySourceOrder(order, emptyMap()))
    }

    @Test
    fun `表里有源但不在 order 里——忽略，返回 null`() {
        // 用户改过歌词源顺序/关掉了某个源 ⇒ order 与 arrived 的键可能对不上
        val arrived = linkedMapOf("某个已关闭的源" to "x")
        assertNull(LyricsFetcher.pickBySourceOrder(order, arrived))
    }

    @Test
    fun `单源——直接返回它`() {
        assertEquals(
            "LRCLIB" to "a",
            LyricsFetcher.pickBySourceOrder(listOf("LRCLIB"), linkedMapOf("LRCLIB" to "a")),
        )
    }

    @Test
    fun `order 为空——返回 null，不越界`() {
        assertNull(LyricsFetcher.pickBySourceOrder(emptyList(), linkedMapOf("LRCLIB" to "a")))
    }
}
