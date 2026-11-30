package com.shiyin.music.data.lyrics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 联网歌词导入前的保守清洗：只删明确的外壳/站点水印，不猜删正文。 */
class LyricsTextCleanerTest {
    @Test
    fun `剥代码围栏与明确站点水印但保留时间轴署名和正文`() {
        val raw = """```lrc
            |歌词来自 https://lyrics.example.com/song
            |[ar:Artist]
            |[00:00.00] 作词：A / 作曲：B
            |[00:02.00] 第一句正文
            |[00:04.00] 第二句正文
            |[00:06.00] 第三句正文
            |[00:08.00] 第四句正文
            |```""".trimMargin()
        val cleaned = LyricsTextCleaner.clean(raw)
        assertFalse(cleaned.contains("lyrics.example.com"))
        assertFalse(cleaned.contains("```"))
        assertTrue(cleaned.contains("[ar:Artist]"))
        assertTrue(cleaned.contains("[00:00.00] 作词：A / 作曲：B"))
        assertTrue(cleaned.contains("[00:08.00] 第四句正文"))
    }

    @Test
    fun `歌词中出现网址的完整短句不误删`() {
        val raw = "[00:01.00] https:// 是我们的暗号\n[00:02.00] 第二句\n[00:03.00] 第三句\n[00:04.00] 第四句"
        assertTrue(LyricsTextCleaner.clean(raw).contains("https:// 是我们的暗号"))
    }

    @Test
    fun `清洗后若不再是歌词形态应拒绝保存`() {
        val raw = "歌词来源：某歌词网\n网址：https://lyrics.example.com\n感谢支持本站"
        assertFalse(LlmLyricsGuard.looksLikeLyrics(LyricsTextCleaner.clean(raw)))
    }

    @Test
    fun `不同歌手的歌词段必须拒绝写入`() {
        val mixed = (1..8).joinToString("\n") { "[00:0$it.00] 正确的轮回歌词第${it}句" } +
            "\n[00:09.00] 漫步黄金年代的街头\n[00:10.00] Purple Soul UndaLoop\n[00:11.00] 龙胆紫再次带你回到那个时候的Flow"
        val evidence = mixed.substringBefore("[00:09.00]")
        val source = com.shiyin.music.data.ai.TavilyService.SearchSource(
            "轮回 龍胆紫 歌词", "https://lyrics.example.test/lunhui", rawContent = evidence,
        )
        assertTrue(LlmLyricsGuard.sourceGroundingIssue(mixed, "轮回", "龍胆紫", listOf(source)) != null)
        assertEquals(null, LlmLyricsGuard.sourceGroundingIssue(evidence, "轮回", "龍胆紫", listOf(source)))
    }

    @Test
    fun `同名歌词保留目标曲目署名和正常副歌`() {
        val text = (1..8).joinToString("\n") { "[00:0$it.00] 轮回里第${it}句真实歌词" }
        assertEquals(null, LlmLyricsGuard.trackRelevanceIssue(text, "轮回", "龍胆紫"))
    }

    @Test
    fun `显式拼接其他歌曲或续写提示一律拒绝`() {
        val text = "[00:01.00] 第一句\n[00:02.00] 第二句\n[00:03.00] 第三句\n[00:04.00] 第四句\n--- 歌曲：另一首 ---\n[00:05.00] 另一首歌词"
        assertTrue(LlmLyricsGuard.trackRelevanceIssue(text, "轮回", "龍胆紫") != null)
    }

    @Test
    fun `LRC 歌手署名与目标不一致拒绝目标一致保留`() {
        val wrong = "[ar:其他歌手]\n[00:01.00] 第一句\n[00:02.00] 第二句"
        val right = "[ar:龍胆紫]\n[00:01.00] 第一句\n[00:02.00] 第二句"
        assertTrue(LlmLyricsGuard.trackRelevanceIssue(wrong, "轮回", "龍胆紫") != null)
        assertEquals(null, LlmLyricsGuard.trackRelevanceIssue(right, "轮回", "龍胆紫"))
    }
}
