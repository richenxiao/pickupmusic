package com.shiyin.music.data.lyrics

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [LyricsFetcher.activeSources] 的**顺序**规则锁。
 *
 * 起因（用户实测）：默认把 LRCLIB 排第一，国内访问它慢 ⇒ 网易云明明有的资源也要等 8-10s。
 * 顺序可调之后必须保证两件事：**用户排的先后被尊重**、**没登记过的源不能插队**
 * （新加的内置源 / 新建的自定义源）。
 *
 * 写法说明：基准一律用「**空顺序表时的结果**」而不是 [LyricsFetcher.SOURCES]——因为
 * `activeSources()` 还会按"是否被关掉 / LrcShare 是否配了 Key"过滤，直接拿 SOURCES 比会假红。
 */
class LyricsSourceOrderTest {

    @After
    fun reset() {
        // 配置是全局 object，测完复位，避免污染别的用例
        LyricsSourceConfig.order = emptyList()
        LyricsSourceConfig.disabledBuiltins = emptySet()
        LyricsSourceConfig.customSources = emptyList()
    }

    private fun baseline(): List<String> {
        LyricsSourceConfig.order = emptyList()
        return LyricsFetcher.activeSources()
    }

    @Test
    fun `空顺序表 = 保持内置顺序（老用户行为不变）`() {
        val base = baseline()
        assertTrue("至少得有一个可用源", base.isNotEmpty())
        // 表里只剩"内置顺序过滤后的结果"——不该多、不该少、顺序一致
        assertEquals(LyricsFetcher.SOURCES.filter { it in base }, base)
    }

    @Test
    fun `把末位源提到最前——就真的排最前`() {
        val base = baseline()
        if (base.size < 2) return
        val last = base.last()
        LyricsSourceConfig.order = listOf(last) + base.dropLast(1)
        assertEquals(last, LyricsFetcher.activeSources().first())
        // 清空顺序表 ⇒ 回到内置顺序
        assertEquals(base, baseline())
    }

    @Test
    fun `没登记过的源追加到末尾、不插队`() {
        val base = baseline()
        if (base.size < 2) return
        val head = base.first()
        LyricsSourceConfig.order = listOf(head)
        val got = LyricsFetcher.activeSources()
        assertEquals("登记过的排最前", head, got.first())
        assertEquals("其余保持原有相对顺序（稳定排序）", base, got)
    }

    @Test
    fun `顺序表里的陌生名字既不凭空造源、也不打乱既有序`() {
        val base = baseline()
        LyricsSourceConfig.order = listOf("不存在的源") + base
        assertEquals(base, LyricsFetcher.activeSources())
    }
}
