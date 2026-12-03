package com.shiyin.music.data

import com.shiyin.music.data.db.PlaylistTrackEntity

/** 歌单顺序与默认封面共用的规则；UI 与转场层不得各自另算一份。 */
object PlaylistOrderRules {
    fun orderedIds(rows: List<PlaylistTrackEntity>): List<Long> =
        rows.sortedWith(compareBy<PlaylistTrackEntity> { it.position }.thenBy { it.addedAt }.thenBy { it.mediaId })
            .map { it.mediaId }

    /** 小于五首只显示第一首；五首及以上取前四个不同专辑封面。 */
    fun coverTracks(tracks: List<Track>): List<Track> {
        if (tracks.size < 5) return tracks.take(1)
        val seen = HashSet<Long>()
        val result = ArrayList<Track>(4)
        for (track in tracks) {
            val albumKey = if (track.albumId > 0) track.albumId else -track.id
            if (seen.add(albumKey)) result.add(track)
            if (result.size == 4) break
        }
        return result
    }

    /** 大图取 1024 缓存档；显式像素尺寸向上对齐到缓存档，避免半格模糊。 */
    fun decodePx(requestedPx: Int): Int {
        // 320dp 是详情大封面的请求值；即使 JVM 测试按 1× 密度传入 320px，也走大图档。
        if (requestedPx <= 0 || requestedPx >= 300) return 1024
        return when {
            requestedPx <= 160 -> 160
            else -> 384
        }
    }
}
