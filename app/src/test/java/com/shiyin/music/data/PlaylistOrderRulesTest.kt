package com.shiyin.music.data

import com.shiyin.music.data.db.PlaylistTrackEntity
import org.junit.Assert.assertEquals
import org.junit.Test

class PlaylistOrderRulesTest {
    // JVM 桩里 Uri.EMPTY 为 null；与 NativeAlbumNamesTest 一样用 Gson 创建数据夹具。
    private fun track(id: Long, albumId: Long): Track = com.google.gson.Gson().fromJson(
        """{"id":$id,"albumId":$albumId,"album":"专辑$albumId","title":"曲$id","artist":"歌手"}""",
        Track::class.java,
    )

    @Test
    fun `默认封面小于五首只取当前第一首`() {
        val tracks = (1L..4L).map { track(it, it) }
        assertEquals(listOf(1L), PlaylistOrderRules.coverTracks(tracks).map { it.id })
        assertEquals(listOf(4L), PlaylistOrderRules.coverTracks(tracks.reversed()).map { it.id })
    }

    @Test
    fun `默认封面五首起按顺序取前四张不同专辑封面`() {
        val tracks = listOf(
            track(1, 10), track(2, 10), track(3, 20),
            track(4, 30), track(5, 40), track(6, 50),
        )
        assertEquals(listOf(1L, 3L, 4L, 5L), PlaylistOrderRules.coverTracks(tracks).map { it.id })
        assertEquals(
            listOf(6L, 1L, 3L, 4L),
            PlaylistOrderRules.coverTracks(listOf(tracks[5]) + tracks).map { it.id },
        )
    }

    @Test
    fun `无专辑编号的歌曲不会相互去重`() {
        val tracks = (1L..5L).map { track(it, 0) }
        assertEquals(listOf(1L, 2L, 3L, 4L), PlaylistOrderRules.coverTracks(tracks).map { it.id })
    }

    @Test
    fun `手动位置优先且老数据的添加时间保留稳定次序`() {
        val rows = listOf(
            PlaylistTrackEntity("p", 2, addedAt = 20),
            PlaylistTrackEntity("p", 1, addedAt = 10),
            PlaylistTrackEntity("p", 3, addedAt = 30, position = -1),
        )
        assertEquals(listOf(3L, 1L, 2L), PlaylistOrderRules.orderedIds(rows))
    }

    @Test
    fun `完整封面与拼格封面都请求足够清晰的解码档位`() {
        assertEquals(1024, PlaylistOrderRules.decodePx(0))
        assertEquals(1024, PlaylistOrderRules.decodePx(320))
        assertEquals(384, PlaylistOrderRules.decodePx(168))
        assertEquals(1024, PlaylistOrderRules.decodePx(384))
        assertEquals(160, PlaylistOrderRules.decodePx(56))
    }
}
