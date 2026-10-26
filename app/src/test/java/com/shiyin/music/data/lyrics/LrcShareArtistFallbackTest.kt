package com.shiyin.music.data.lyrics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * LrcShare「先整串查、0 条才退主歌手」两段式的回归锁。
 *
 * 查询函数是**注入**的（生产环境注入真 HTTP、这里注入假实现）⇒ 三条语义都能在 JVM 单测里
 * 精确覆盖：命中不退查 / 0 条退查一次 / 硬失败（限流）立即收手不放大请求量。
 * **未对真实服务端验证**（拿不到 `ls_` key），真实响应见汇报里的补验方法。
 */
class LrcShareArtistFallbackTest {

    private val variants = listOf("AAA feat. XXX", "AAA")

    @Test
    fun `变体——整串优先，退查用主歌手`() {
        assertEquals(variants, LyricsFetcher.lrcShareArtistVariants("AAA feat. XXX"))
        assertEquals(listOf("AAA, XXX", "AAA"), LyricsFetcher.lrcShareArtistVariants("AAA, XXX"))
        assertEquals(listOf("AAA featuring XXX", "AAA"), LyricsFetcher.lrcShareArtistVariants("AAA featuring XXX"))
    }

    @Test
    fun `变体——单歌手且无 feat 时只有一个，不会多发请求`() {
        assertEquals(listOf("AAA"), LyricsFetcher.lrcShareArtistVariants("AAA"))
        assertEquals(listOf("AAA"), LyricsFetcher.lrcShareArtistVariants("  AAA  "))
    }

    @Test
    fun `变体——不拆斜杠（AC_DC 这类乐队名不能误拆）`() {
        assertEquals(listOf("AC/DC"), LyricsFetcher.lrcShareArtistVariants("AC/DC"))
    }

    @Test
    fun `变体——with 不是出场歌手，不产生退查`() {
        assertEquals(listOf("Anna with Bob"), LyricsFetcher.lrcShareArtistVariants("Anna with Bob"))
    }

    @Test
    fun `整串 0 条 → 退查命中`() {
        val calls = mutableListOf<String>()
        val r = LyricsFetcher.firstNonEmptyQuery<String>(variants) { a ->
            calls += a
            if (a == "AAA") listOf("hit") else emptyList()
        }
        assertEquals(listOf("hit"), r)
        assertEquals("应恰好两次请求，且顺序是整串在前", variants, calls)
    }

    @Test
    fun `整串命中 → 不退查`() {
        val calls = mutableListOf<String>()
        val r = LyricsFetcher.firstNonEmptyQuery<String>(variants) { a ->
            calls += a
            listOf("hit")
        }
        assertEquals(listOf("hit"), r)
        assertEquals("命中就收手，只发一次", listOf("AAA feat. XXX"), calls)
    }

    @Test
    fun `限流等硬失败 → 立即收手，不退查（不放大请求量）`() {
        val calls = mutableListOf<String>()
        val r = LyricsFetcher.firstNonEmptyQuery<String>(variants) { a ->
            calls += a
            null          // 生产环境 = 429 / 网络错
        }
        assertNull(r)
        assertEquals("硬失败后一次都不该多发", listOf("AAA feat. XXX"), calls)
    }

    @Test
    fun `两次都 0 条 → 返回 null（最多一次退查）`() {
        val calls = mutableListOf<String>()
        val r = LyricsFetcher.firstNonEmptyQuery<String>(variants) { a ->
            calls += a
            emptyList()
        }
        assertNull(r)
        assertEquals("最多两次，不无限重试", variants, calls)
    }
}
