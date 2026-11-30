package com.shiyin.music.data.ai

import com.google.gson.Gson
import com.shiyin.music.data.Track
import com.shiyin.music.data.ai.skills.SaveLyricsSkill
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 歌词写入只认真实保存结果：没有落库、切歌或取消均不得展示成功附件。 */
class SaveLyricsSkillTest {
    companion object {
        private const val DEFAULT_EVIDENCE = "[00:01.00] 第一句\n[00:02.00] 第二句\n[00:03.00] 第三句\n[00:04.00] 第四句\n[00:05.00] 第五句"
    }

    private val cfg = LlmProviderConfig(key = "test", displayName = "测试", baseUrl = "https://example.invalid")
    private val track = Gson().fromJson("""{"id":7,"title":"测试歌","artist":"测试歌手"}""", Track::class.java)
    private val lyrics = "[00:01.00] 第一句\n[00:02.00] 第二句\n[00:03.00] 第三句\n[00:04.00] 第四句\n[00:05.00] 第五句"

    private class Fake(
        private val current: Track?,
        private val outcome: AgentEngine.LyricsImportOutcome,
    ) : FakeSkillContext() {
        val imports = mutableListOf<Triple<Long, String, String>>()
        override fun currentTrack(): Track? = current
        override fun webEvidenceSources(): List<TavilyService.SearchSource> = current?.let {
            listOf(TavilyService.SearchSource(
                "${it.title} ${it.artist} 歌词", "https://lyrics.example.test/song",
                rawContent = outcome.savedText.ifBlank { DEFAULT_EVIDENCE },
            ))
        } ?: emptyList()
        override suspend fun importLyricsForCurrentTrack(name: String, text: String, targetId: Long): AgentEngine.LyricsImportOutcome {
            imports += Triple(targetId, name, text)
            return outcome
        }
    }

    private fun saved(track: Track, text: String = lyrics) = AgentEngine.LyricsImportOutcome(
        mediaId = track.id, title = track.title, artist = track.artist,
        source = "联网", savedText = text, lineCount = 5,
    )

    private fun run(ctx: Fake, text: String = lyrics) = runBlocking {
        SaveLyricsSkill.execute(ctx, mapOf("text" to text, "source" to "联网", "source_url" to "https://lyrics.example.test/song"), cfg, "") { _, _ -> }
    }

    @Test
    fun `真实写入成功才返回结构化歌词附件`() {
        val ctx = Fake(track, saved(track))
        val result = run(ctx)
        assertTrue(result.success)
        assertEquals(track.id, result.lyrics?.mediaId)
        assertEquals(lyrics, result.lyrics?.savedText)
        assertEquals(track.id, ctx.imports.single().first)
    }

    @Test
    fun `写入失败不展示附件或成功文案`() {
        val ctx = Fake(track, AgentEngine.LyricsImportOutcome(mediaId = track.id, success = false, error = "磁盘写入失败"))
        val result = run(ctx)
        assertFalse(result.success)
        assertNull(result.lyrics)
        assertTrue(result.summary.contains("磁盘写入失败"))
    }

    @Test
    fun `目标已切歌时不得写入当前另一首歌`() {
        val other = Gson().fromJson("""{"id":8,"title":"另一首"}""", Track::class.java)
        val ctx = Fake(track, AgentEngine.LyricsImportOutcome(mediaId = track.id, success = false, error = "目标歌曲已切换"))
        val result = run(ctx)
        assertFalse(result.success)
        assertNull(result.lyrics)
        assertEquals(track.id, ctx.imports.single().first)
        assertEquals(8L, other.id)
    }

    @Test
    fun `取消穿透且没有成功附件`() {
        val ctx = object : FakeSkillContext() {
            override fun currentTrack(): Track = track
            override fun webEvidenceSources(): List<TavilyService.SearchSource> = listOf(
                TavilyService.SearchSource("${track.title} ${track.artist}", "https://lyrics.example.test/song", rawContent = lyrics),
            )
            override suspend fun importLyricsForCurrentTrack(name: String, text: String, targetId: Long): AgentEngine.LyricsImportOutcome {
                throw CancellationException("stop")
            }
        }
        var cancelled = false
        try { runBlocking { SaveLyricsSkill.execute(ctx, mapOf("text" to lyrics, "source_url" to "https://lyrics.example.test/song"), cfg, "") { _, _ -> } } }
        catch (_: CancellationException) { cancelled = true }
        assertTrue(cancelled)
    }

    @Test
    fun `拒绝信和非歌词说明文不调用写入`() {
        val refusal = "抱歉，我无法提供完整歌词，因为版权限制。"
        val ctx = Fake(track, saved(track))
        assertFalse(run(ctx, refusal).success)
        assertTrue(ctx.imports.isEmpty())
        assertFalse(run(ctx, "这是关于歌曲的说明，不是歌词").success)
        assertTrue(ctx.imports.isEmpty())
    }

    @Test
    fun `清洗后的文本才是实际写入和预览文本`() {
        val raw = "```lrc\n来源：https://lyrics.example.com\n$lyrics\n```"
        val ctx = Fake(track, saved(track))
        val result = run(ctx, raw)
        assertTrue(result.success)
        assertFalse(ctx.imports.single().third.contains("lyrics.example.com"))
        assertFalse(result.lyrics?.savedText.orEmpty().contains("```"))
    }

    @Test
    fun `空壳广告页面不得当歌词证据写入`() {
        val target = Gson().fromJson("""{"id":7,"title":"轮回","artist":"龍胆紫"}""", Track::class.java)
        val ctx = object : FakeSkillContext() {
            override fun currentTrack(): Track = target
            override fun webEvidenceSources(): List<TavilyService.SearchSource> = listOf(
                TavilyService.SearchSource("轮回 龍胆紫 歌词 下载 广告", "https://ads.example.test", rawContent = "轮回 龍胆紫 歌词下载 立即点击 广告"),
            )
            override suspend fun importLyricsForCurrentTrack(name: String, text: String, targetId: Long) = saved(target)
        }
        val result = runBlocking { SaveLyricsSkill.execute(ctx, mapOf("text" to lyrics, "source_url" to "https://ads.example.test"), cfg, "") { _, _ -> } }
        assertFalse(result.success)
        assertTrue(result.summary.contains("无法") || result.summary.contains("不足") || result.summary.contains("对不上"))
    }

    @Test
    fun `指定来源 url 时不拿另一个同曲页面替代`() {
        val ctx = Fake(track, saved(track))
        val result = runBlocking {
            SaveLyricsSkill.execute(ctx, mapOf("text" to lyrics, "source_url" to "https://other.example.test/wrong"), cfg, "") { _, _ -> }
        }
        assertFalse(result.success)
        assertTrue(ctx.imports.isEmpty())
    }

    @Test
    fun `串入其他歌曲时拒绝写库`() {
        val mixed = lyrics + "\n[00:06.00] 漫步黄金年代的街头\n[00:07.00] Purple Soul UndaLoop"
        val target = Gson().fromJson("""{"id":7,"title":"轮回","artist":"龍胆紫"}""", Track::class.java)
        val ctx = Fake(target, saved(target))
        val result = run(ctx, mixed)
        assertFalse(result.success)
        assertTrue(ctx.imports.isEmpty())
        assertNull(result.lyrics)
    }

    @Test
    fun `已有同曲 LRC 证据时纯文字版本不得抢先保存`() {
        val plain = "第一句\n第二句\n第三句\n第四句\n第五句"
        val plainSource = TavilyService.SearchSource(
            "${track.title} ${track.artist} 歌词", "https://lyrics.example.test/plain",
            rawContent = "${track.title}\n${track.artist}\n$plain",
        )
        val lrcSource = TavilyService.SearchSource(
            "${track.title} ${track.artist} 歌词", "https://lyrics.example.test/lrc",
            rawContent = "${track.title}\n${track.artist}\n$lyrics",
        )
        val ctx = object : FakeSkillContext() {
            override fun currentTrack(): Track = track
            override fun webEvidenceSources() = listOf(plainSource, lrcSource)
            override suspend fun importLyricsForCurrentTrack(name: String, text: String, targetId: Long) = saved(track, text)
        }
        val result = runBlocking {
            SaveLyricsSkill.execute(
                ctx, mapOf("text" to plain, "source_url" to plainSource.url), cfg, "",
            ) { _, _ -> }
        }
        assertFalse(result.success)
        assertTrue(result.summary.contains("时间戳") || result.summary.contains("LRC"))
    }

    @Test
    fun `确实没有 LRC 时纯文字可以保存`() {
        val plain = "第一句\n第二句\n第三句\n第四句\n第五句"
        val plainSource = TavilyService.SearchSource(
            "${track.title} ${track.artist} 歌词", "https://lyrics.example.test/plain",
            rawContent = "${track.title}\n${track.artist}\n$plain",
        )
        val ctx = object : FakeSkillContext() {
            override fun currentTrack(): Track = track
            override fun webEvidenceSources() = listOf(plainSource)
            override suspend fun importLyricsForCurrentTrack(name: String, text: String, targetId: Long) = saved(track, text)
        }
        val result = runBlocking {
            SaveLyricsSkill.execute(
                ctx, mapOf("text" to plain, "source_url" to plainSource.url), cfg, "",
            ) { _, _ -> }
        }
        assertTrue(result.success)
    }

    @Test
    fun `按歌名专辑定位库内曲目保存不要求先播放`() {
        val target = Gson().fromJson(
            """{"id":9,"title":"发不了了 (feat. Ijapa)","artist":"九维","album":"趣味小常识"}""",
            Track::class.java,
        )
        val lrc = "[00:01.00]第一句\n[00:02.00]第二句\n[00:03.00]第三句\n[00:04.00]第四句"
        val source = TavilyService.SearchSource(
            "发不了了 (feat. Ijapa) 九维 歌词", "https://lyrics.example.test/stopwater",
            rawContent = "发不了了 (feat. Ijapa)\n九维\n$lrc",
        )
        val imports = mutableListOf<Long>()
        val ctx = object : FakeSkillContext() {
            override fun searchTracks(query: String, limit: Int) =
                if (query.contains("发不了了")) listOf(target) else emptyList()
            override fun webEvidenceSources() = listOf(source)
            override suspend fun importLyricsForCurrentTrack(name: String, text: String, targetId: Long): AgentEngine.LyricsImportOutcome {
                imports += targetId
                return AgentEngine.LyricsImportOutcome(
                    targetId, target.title, target.artist, name, text, lineCount = 4,
                )
            }
        }
        val result = runBlocking {
            SaveLyricsSkill.execute(ctx, mapOf(
                "text" to lrc, "source_url" to source.url,
                "title" to "发不了了", "artist" to "九维", "album" to "趣味小常识",
            ), cfg, "") { _, _ -> }
        }
        assertTrue(result.summary, result.success)
        assertEquals(listOf(9L), imports)
    }

    @Test
    fun `不发送歌词正文也能从本地证据直接提取同曲 LRC 保存`() {
        val lrc = (1..6).joinToString("\n") { "[00:0$it.00] 第${it}句" }
        val source = TavilyService.SearchSource(
            "我的瓷 九维 歌词", "https://lyrics.example.test/wodeci",
            rawContent = "页面说明\n我的瓷\n九维\n$lrc\n广告链接",
        )
        val imports = mutableListOf<Triple<Long, String, String>>()
        val ctx = object : FakeSkillContext() {
            override fun currentTrack() = track
            override fun webEvidenceSources() = listOf(source)
            override suspend fun importLyricsForCurrentTrack(name: String, text: String, targetId: Long): AgentEngine.LyricsImportOutcome {
                imports += Triple(targetId, name, text)
                return AgentEngine.LyricsImportOutcome(targetId, track.title, track.artist, name, text, 6)
            }
        }
        val result = runBlocking {
            SaveLyricsSkill.execute(ctx, mapOf("source_url" to source.url), cfg, "") { _, _ -> }
        }
        assertTrue(result.summary, result.success)
        assertEquals(lrc, imports.single().third)
    }
}
