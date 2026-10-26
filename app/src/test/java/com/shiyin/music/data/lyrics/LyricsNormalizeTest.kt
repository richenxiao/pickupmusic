package com.shiyin.music.data.lyrics

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 歌词匹配的**归一化 + 歌手集合比对**回归锁。
 *
 * 起因（用户原话）："lrcshare 可能没有 featuring，而我带了 feat 的匹配不上"，
 * 并要求"其他资源也得看看有没有这个问题"。
 * 三条反例是**硬要求**：`Dance with Me` / `6 ft. apart` / `Featuring You` 一字不剥
 * ——误剥会把两首不同的歌判成同一首，比漏召回更糟。
 */
class LyricsNormalizeTest {

    // ── 曲名 ────────────────────────────────────────────────────────────────

    @Test
    fun `曲名_无括号的 feat 尾巴要剥掉`() {
        assertEquals("aaa", LyricsFetcher.normText("AAA feat. XXX"))
    }

    @Test
    fun `曲名_括号形式本来就通`() {
        assertEquals("aaa", LyricsFetcher.normText("AAA（feat. XXX）"))
        assertEquals("aaa", LyricsFetcher.normText("AAA (feat. XXX)"))
    }

    @Test
    fun `曲名_全角点与全角冒号`() {
        assertEquals("aaa", LyricsFetcher.normText("AAA feat．XXX"))
        assertEquals("aaa", LyricsFetcher.normText("AAA feat：XXX"))
    }

    @Test
    fun `曲名_featuring 与 ft_带点`() {
        assertEquals("aaa", LyricsFetcher.normText("AAA featuring XXX"))
        assertEquals("aaa", LyricsFetcher.normText("AAA ft. XXX"))
    }

    @Test
    fun `曲名_反例一律不剥`() {
        // 注：这些期望值是**当前 normalize 的真实输出**（它去空格/转小写/繁转简，但**不去标点**）。
        assertEquals("dancewithme", LyricsFetcher.normText("Dance with Me"))
        assertEquals("6ft.apart", LyricsFetcher.normText("6 ft. apart"))
        assertEquals("featuringyou", LyricsFetcher.normText("Featuring You"))
        assertEquals("leftbehind", LyricsFetcher.normText("Left Behind"))
    }

    // ── 歌手 ────────────────────────────────────────────────────────────────

    @Test
    fun `歌手_无括号的 feat 尾巴要剥掉`() {
        assertEquals("aaa", LyricsFetcher.normArtist("AAA feat. XXX"))
    }

    @Test
    fun `歌手_反例不剥`() {
        assertEquals("dancewithme", LyricsFetcher.normArtist("Dance with Me"))
        assertEquals("6ftapart", LyricsFetcher.normArtist("6 ft. apart"))
    }

    @Test
    fun `歌手_拆分成集合——顺序无关`() {
        assertEquals(setOf("aaa", "xxx"), LyricsFetcher.artistTokens("AAA feat. XXX"))
        assertEquals(setOf("aaa", "xxx"), LyricsFetcher.artistTokens("AAA/XXX"))
        assertEquals(setOf("aaa", "xxx"), LyricsFetcher.artistTokens("XXX & AAA"))
        assertEquals(setOf("aaa"), LyricsFetcher.artistTokens("AAA"))
        assertEquals(emptySet<String>(), LyricsFetcher.artistTokens(""))
    }
}
