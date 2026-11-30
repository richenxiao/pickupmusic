package com.shiyin.music.data.ai

import com.google.gson.Gson
import com.shiyin.music.data.Track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LyricsTargetResolverTest {
    private fun track(id: Long, title: String, artist: String = "九维", album: String = "趣味小常识") =
        Gson().fromJson(
            """{"id":$id,"title":"$title","artist":"$artist","album":"$album","folder":"Music"}""",
            Track::class.java,
        ) as Track

    @Test
    fun `点名的歌本地唯一时锁定曲库里的真实歌手与专辑`() {
        val target = track(9, "我的瓷 (feat. Fac-D12, Jahjahway)")
        val out = LyricsTargetResolver.lockContext("搜索我的瓷这首歌的歌词") { listOf(target) }
        assertEquals(
            "[本地歌词目标] 《我的瓷 (feat. Fac-D12, Jahjahway)》 — 九维 · 专辑《趣味小常识》。这是本轮唯一歌词目标；重试、联网搜索和保存都必须沿用，不得换成其他歌手或同名歌曲。",
            out,
        )
    }

    @Test
    fun `本地没有或多首同名时不锁定不让模型硬猜`() {
        assertNull(LyricsTargetResolver.lockContext("搜索我的瓷这首歌的歌词") { emptyList() })
        val a = track(1, "我的瓷", artist = "九维")
        val b = track(2, "我的瓷", artist = "别人")
        assertNull(LyricsTargetResolver.lockContext("搜索我的瓷这首歌的歌词") { listOf(a, b) })
    }

    @Test
    fun `非歌词消息不误锁歌词目标`() {
        assertNull(LyricsTargetResolver.lockContext("播放我的瓷这首歌") { emptyList() })
    }
}
