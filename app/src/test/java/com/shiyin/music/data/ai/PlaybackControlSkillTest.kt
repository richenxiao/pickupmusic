package com.shiyin.music.data.ai

import com.google.gson.Gson
import com.shiyin.music.data.Track
import com.shiyin.music.data.ai.skills.PlayTrackSkill
import com.shiyin.music.data.ai.skills.PlaybackControlSkill
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * P0 缺口补测：`playback_control` 与 `play_track` 的技能层 L3 测试。
 *
 * 锁的都是真机缺陷的结构性回归：
 *  ① 确认卡「播放《X》」外壳不剥 → 找专辑落空 → "还没有选歌"；
 *  ② 已在放同一首被重复从头放（感想轮误触发）；「重新播放」又必须能重来；
 *  ③ 播放器未连接时技能回"开始播放"却听不到声音（无声 no-op）；
 *  ④ 弱模型把带目标的指令分发成 resume → 目标被丢；
 *  ⑤ play_track 在同名曲目里选错歌手。
 */
class PlaybackControlSkillTest {

    /** 未配置 key：AgentLibrarySearch 跳过 LLM 兜底，检索结果只由 Fake 曲目库决定。 */
    private val cfg = LlmProviderConfig(key = "test", displayName = "测试", baseUrl = "https://example.invalid")

    private fun track(id: Long, title: String, artist: String, album: String = "专辑X"): Track =
        Gson().fromJson(
            """{"id":$id,"title":"$title","artist":"$artist","album":"$album"}""",
            Track::class.java,
        )

    private data class PlayCall(val tracks: List<Track>, val startId: Long)

    private class Fake(
        val hits: List<Track> = emptyList(),
        val albums: Map<String, List<Track>> = emptyMap(),
        val current: Track? = null,
        val playing: Boolean = false,
        val ready: Boolean = true,
    ) : FakeSkillContext() {
        val plays = mutableListOf<PlayCall>()
        var pauses = 0; var resumes = 0; var nexts = 0; var prevs = 0
        var albumQueries = 0

        override fun searchTracks(query: String, limit: Int): List<Track> = hits.take(limit)
        override fun findAlbum(query: String): String? {
            albumQueries++
            return albums.keys.firstOrNull { it == query }
        }
        override fun albumTracksOf(key: String): List<Track> = albums[key].orEmpty()
        override fun currentTrack(): Track? = current
        override fun isPlaying(): Boolean = playing
        override fun playerReady(): Boolean = ready
        override fun playTracks(tracks: List<Track>, startId: Long) { plays += PlayCall(tracks, startId) }
        override fun pausePlayback() { pauses++ }
        override fun resumePlayback() { resumes++ }
        override fun nextTrack() { nexts++ }
        override fun previousTrack() { prevs++ }
    }

    private fun runControl(ctx: Fake, args: Map<String, String>) = runBlocking {
        PlaybackControlSkill.execute(ctx, args, cfg, "") { _, _ -> }
    }

    private fun runPlayTrack(ctx: Fake, args: Map<String, String>) = runBlocking {
        PlayTrackSkill.execute(ctx, args, cfg, "") { _, _ -> }
    }

    private val ftw = track(1, "F.T.W", "龍胆紫", "F.T.W")
    private val ftwAlbum = listOf(ftw, track(2, "直升机", "龍胆紫", "F.T.W"), track(3, "Be Water", "龍胆紫", "F.T.W"))

    // ── playback_control ────────────────────────────────────────────────────

    @Test
    fun `播放器未连接时拒绝执行且不假报成功`() {
        val ctx = Fake(hits = listOf(ftw), ready = false)
        val r = runControl(ctx, mapOf("action" to "play", "target" to "F.T.W"))
        assertFalse(r.success)
        assertTrue(r.summary.contains("播放器还没准备好"))
        assertTrue("未连接时不得调用播放", ctx.plays.isEmpty())
    }

    @Test
    fun `点名单曲精确命中立即播放`() {
        val ctx = Fake(hits = listOf(ftw))
        val r = runControl(ctx, mapOf("action" to "play", "target" to "F.T.W"))
        assertTrue(r.success)
        assertEquals(listOf(1L), ctx.plays.single().tracks.map { it.id })
        assertTrue(r.summary.contains("F.T.W"))
    }

    @Test
    fun `确认卡外壳剥离后命中单曲 - 不去找专辑`() {
        // 真机 bug:「播放《F.T.W》」带着外壳去找专辑永远落空 → "还没有选歌"
        val ctx = Fake(hits = listOf(ftw), albums = mapOf("F.T.W" to ftwAlbum))
        val r = runControl(ctx, mapOf("action" to "play", "target" to "播放《F.T.W》"))
        assertTrue(r.success)
        assertEquals("应只播单曲", listOf(1L), ctx.plays.single().tracks.map { it.id })
        assertEquals("外壳已剥、单曲命中,不该再查专辑", 0, ctx.albumQueries)
    }

    @Test
    fun `scope为album时播放整张专辑`() {
        val ctx = Fake(albums = mapOf("F.T.W" to ftwAlbum))
        val r = runControl(ctx, mapOf("action" to "play", "target" to "F.T.W", "scope" to "album"))
        assertTrue(r.success)
        assertEquals("队列应是整张 3 首", 3, ctx.plays.single().tracks.size)
        assertEquals(1L, ctx.plays.single().startId)
        assertTrue(r.summary.contains("共 3 首"))
    }

    @Test
    fun `同一首已在播放时不重复从头放`() {
        val ctx = Fake(hits = listOf(ftw), current = ftw, playing = true)
        val r = runControl(ctx, mapOf("action" to "play", "target" to "F.T.W"))
        assertTrue(r.success)
        assertTrue(r.summary.contains("已经在放了"))
        assertTrue("已在放同一首时不得重放", ctx.plays.isEmpty())
    }

    @Test
    fun `明确要求重新播放时从头再放`() {
        val ctx = Fake(hits = listOf(ftw), current = ftw, playing = true)
        val r = runControl(ctx, mapOf("action" to "play", "target" to "F.T.W", "restart" to "true"))
        assertTrue(r.success)
        assertEquals("restart 必须真的从头再放", 1, ctx.plays.size)
    }

    @Test
    fun `目标不存在时如实说不放别的歌`() {
        val ctx = Fake(hits = emptyList())
        val r = runControl(ctx, mapOf("action" to "play", "target" to "不存在"))
        assertFalse(r.success)
        assertTrue(r.summary.contains("确实没有"))
        assertTrue("找不到时不得放任何歌", ctx.plays.isEmpty())
    }

    @Test
    fun `暂停与继续`() {
        val playing = Fake(current = ftw, playing = true)
        val r1 = runControl(playing, mapOf("action" to "pause"))
        assertTrue(r1.success); assertEquals(1, playing.pauses)

        val paused = Fake(current = ftw, playing = false)
        val r2 = runControl(paused, mapOf("action" to "resume"))
        assertTrue(r2.success); assertEquals(1, paused.resumes)
    }

    @Test
    fun `没有选歌时继续播放给可读失败`() {
        val ctx = Fake(current = null, playing = false)
        val r = runControl(ctx, mapOf("action" to "resume"))
        assertFalse(r.success)
        assertTrue(r.summary.contains("还没有选歌"))
        assertEquals(0, ctx.resumes)
    }

    @Test
    fun `没有精确同名时放最接近的一首并如实说明 - 不得报还没有选歌`() {
        // 真机 bug(2026-11-25):best-guess 路径的 done 没落 return,执行穿透到下面
        // 的 when 块,被「还没有选歌」顶掉 —— 歌明明已经在放,用户却看到「还没有选歌」。
        val near = track(9, "F T W 现场版", "龍胆紫")
        val ctx = Fake(hits = listOf(near))
        val r = runControl(ctx, mapOf("action" to "play", "target" to "F.T.W"))
        assertTrue("放了近似曲目必须是成功回执:${r.summary}", r.success)
        assertEquals("近似曲目必须真的进队列", listOf(9L), ctx.plays.single().tracks.map { it.id })
        assertTrue("回执要如实说放的是哪首:${r.summary}", r.summary.contains("最接近"))
        assertFalse("歌在放时不得说「还没有选歌」:${r.summary}", r.summary.contains("还没有选歌"))
    }

    @Test
    fun `带目标却被分发成resume时按播放处理`() {
        // 27fdb54c 真机修复的回归锁:目标存在时 resume 不得走"继续播放"分支丢目标
        val ctx = Fake(hits = listOf(ftw))
        val r = runControl(ctx, mapOf("action" to "resume", "target" to "F.T.W"))
        assertTrue(r.success)
        assertEquals(listOf(1L), ctx.plays.single().tracks.map { it.id })
        assertFalse("不得回「还没有选歌」", r.summary.contains("还没有选歌"))
    }

    // ── play_track ──────────────────────────────────────────────────────────

    @Test
    fun `按歌名播放已选定曲目`() {
        val ctx = Fake(hits = listOf(ftw))
        val r = runPlayTrack(ctx, mapOf("title" to "F.T.W"))
        assertTrue(r.success)
        assertEquals(listOf(1L), ctx.plays.single().tracks.map { it.id })
        assertTrue(r.summary.contains("F.T.W"))
    }

    @Test
    fun `同名曲目按歌手选对`() {
        val a = track(10, "晴天", "龍胆紫")
        val b = track(11, "晴天", "杨丞琳")
        val ctx = Fake(hits = listOf(a, b))
        val r = runPlayTrack(ctx, mapOf("title" to "晴天", "artist" to "杨丞琳"))
        assertTrue(r.success)
        assertEquals("同名时应选歌手匹配的那首", listOf(11L), ctx.plays.single().tracks.map { it.id })
    }

    @Test
    fun `找不到时给可读失败不播放`() {
        val ctx = Fake(hits = emptyList())
        val r = runPlayTrack(ctx, mapOf("title" to "不存在"))
        assertFalse(r.success)
        assertTrue(ctx.plays.isEmpty())
    }

    @Test
    fun `播放器未连接时不播放`() {
        val ctx = Fake(hits = listOf(ftw), ready = false)
        val r = runPlayTrack(ctx, mapOf("title" to "F.T.W"))
        assertFalse(r.success)
        assertTrue(ctx.plays.isEmpty())
    }

    @Test
    fun `空歌名时直接失败`() {
        val ctx = Fake(hits = listOf(ftw))
        val r = runPlayTrack(ctx, emptyMap())
        assertFalse(r.success)
        assertTrue(ctx.plays.isEmpty())
    }
}
