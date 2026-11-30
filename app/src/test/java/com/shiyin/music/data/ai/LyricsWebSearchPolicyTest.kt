package com.shiyin.music.data.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 歌词查询必须保留歌手这一事实约束，首轮无结果时才能改变检索策略。 */
class LyricsWebSearchPolicyTest {
    @Test
    fun `空壳导航页不算可保存的完整网页证据`() {
        val source = TavilyService.SearchSource(
            "轮回 - 龍胆紫", "https://lyrics.example.test/empty",
            rawContent = "首页 艺术家 歌曲 专辑 登录 注册 搜索 上一首 下一首 广告 联系我们 隐私政策",
        )
        assertTrue(com.shiyin.music.data.lyrics.LlmLyricsGuard.sourceGroundingIssue(
            "第一句\n第二句\n第三句\n第四句", "轮回", "龍胆紫", listOf(source),
        ) != null)
    }

    @Test
    fun `构造带歌手与歌词意图的查询`() {
        assertEquals("轮回 龍胆紫 lrc 歌词", WebSearchPolicy.lyricsQuery("轮回", "龍胆紫", 0))
        assertEquals("轮回 龍胆紫 完整歌词", WebSearchPolicy.lyricsQuery("轮回", "龍胆紫", 1))
        assertEquals("轮回 龍胆紫 歌词 文本", WebSearchPolicy.lyricsQuery("轮回", "龍胆紫", 2))
    }

    @Test
    fun `已经包含检索意图不重复堆叠关键词`() {
        assertEquals("轮回 龍胆紫 lrc 歌词", WebSearchPolicy.lyricsQuery("轮回 lrc 歌词", "龍胆紫", 0))
    }

    @Test
    fun `同曲不同歌手的页面不能成为保存证据`() {
        val wrong = TavilyService.SearchSource(
            "轮回 - 其他歌手 歌词", "https://lyrics.example.test/wrong",
            rawContent = "轮回\n其他歌手\n第一句\n第二句\n第三句\n第四句",
        )
        assertTrue(com.shiyin.music.data.lyrics.LlmLyricsGuard.sourceGroundingIssue(
            "第一句\n第二句\n第三句\n第四句", "轮回", "龍胆紫", listOf(wrong),
        ) != null)
    }

    @Test
    fun `曲名歌手正确且来自完整网页的歌词允许核验`() {
        val correct = TavilyService.SearchSource(
            "轮回 - 龍胆紫 歌词", "https://lyrics.example.test/right",
            rawContent = "轮回\n龍胆紫\n第一句\n第二句\n第三句\n第四句",
        )
        assertEquals(null, com.shiyin.music.data.lyrics.LlmLyricsGuard.sourceGroundingIssue(
            "第一句\n第二句\n第三句\n第四句", "轮回", "龍胆紫", listOf(correct),
        ))
    }

    @Test
    fun `保存可以指定本轮实际读取的页面而不是选另一个错歌页面`() {
        val wrong = TavilyService.SearchSource("轮回 - 龍胆紫", "https://example.test/wrong", rawContent = "第一句")
        val right = TavilyService.SearchSource("轮回 - 龍胆紫", "https://example.test/right", rawContent = "第一句\n第二句\n第三句\n第四句")
        assertEquals(right, com.shiyin.music.data.lyrics.LlmLyricsGuard.bestEvidenceSource(
            "轮回", "龍胆紫", listOf(wrong, right), preferredUrl = right.url,
        ))
    }

    @Test
    fun `同曲证据优先选择带时间戳 LRC 的页面`() {
        val plain = TavilyService.SearchSource(
            "轮回 - 龍胆紫 歌词", "https://example.test/plain",
            rawContent = "轮回\n龍胆紫\n第一句\n第二句\n第三句\n第四句\n第五句",
        )
        val lrc = TavilyService.SearchSource(
            "轮回 - 龍胆紫 歌词", "https://example.test/lrc",
            rawContent = "轮回\n龍胆紫\n[00:01.00]第一句\n[00:02.00]第二句\n[00:03.00]第三句\n[00:04.00]第四句\n[00:05.00]第五句",
        )
        assertEquals(lrc, com.shiyin.music.data.lyrics.LlmLyricsGuard.bestEvidenceSource(
            "轮回", "龍胆紫", listOf(plain, lrc),
        ))
    }
}
