package com.shiyin.music.data.db

import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 2026-12-08 用户：「管理和修正太过模糊，我需要你分成具体的，这样才方便用户开关」。
 *
 * 原 `EDITS` 一项把六类互不相干的用户资产捆在一个开关里（曲目信息修正、歌手合并、
 * 歌单、曲序、忽略文件夹、回收站）—— 用户无法只带歌单不带回收站。
 *
 * 本文件锁定拆分后的**互斥性**：每个新分类只搬运自己那部分，勾一个不会顺带带上别人。
 */
class BackupCategorySplitTest {

    private fun full() = BackupManager.BackupData(
        exportedAt = 0L,
        albumOverride = listOf(AlbumOverrideEntity(mediaId = 1, albumName = "甲专辑", artistName = "甲")),
        albumInfoOverride = listOf(AlbumInfoOverrideEntity(albumId = 1)),
        trackInfoOverride = listOf(TrackInfoOverrideEntity(mediaId = 1)),
        trackAlbumMove = listOf(TrackAlbumMoveEntity(mediaId = 1, albumId = 2)),
        artists = listOf(ArtistEntity(name = "甲")),
        songArtist = listOf(SongArtistEntity(mediaId = 1, artistId = 1)),
        artistAliases = listOf(ArtistAliasEntity(fromName = "甲 feat. 乙", toName = "甲")),
        readingOverride = emptyList(),
        externalReadingEvidence = emptyList(),
        artistImageCache = emptyList(),
        artistImageOverride = emptyList(),
        playlists = listOf(PlaylistEntity(id = "fav", name = "我的喜欢", sortIdx = 0)),
        playlistTracks = listOf(PlaylistTrackEntity(playlistId = "fav", mediaId = 1, addedAt = 0)),
        albumOrders = listOf(AlbumOrderEntity(albumKey = "a", orderedIds = "1,2")),
        artistAlbumOrders = listOf(ArtistAlbumOrderEntity(artistName = "甲", albumKeys = "a")),
        ignoredFolders = listOf(IgnoredFolderEntity(path = "/x")),
        trashedTracks = listOf(
            TrashedTrackEntity(mediaId = 9, title = "删掉的歌", artist = "甲", folder = "/x", sizeBytes = 1, trashedAt = 0),
        ),
        albumSplit = listOf(AlbumSplitEntity(sourceMediaId = 1, sourcePath = "/x/a.flac")),
        splitTrack = listOf(SplitTrackEntity(sourceMediaId = 1, ordinal = 1, title = "第一段")),
    )

    @Test
    fun trackEditsOnly() {
        val d = BackupManager.applyCategories(full(), setOf(BackupCategory.EDITS.id))
        assertTrue("曲目信息修正要在", d.albumInfoOverride.isNotEmpty())
        assertTrue("单曲改名要在", d.trackInfoOverride.isNotEmpty())
        assertTrue("曲目迁专辑要在", d.trackAlbumMove.isNotEmpty())
        // 其余五类必须不在
        assertTrue("歌手合并不该跟着走", d.artists.isEmpty())
        assertTrue("别名不该跟着走", d.artistAliases.isNullOrEmpty())
        assertTrue("歌单不该跟着走", d.playlists.isEmpty())
        assertTrue("曲序不该跟着走", d.albumOrders.isEmpty())
        assertTrue("忽略文件夹不该跟着走", d.ignoredFolders.isEmpty())
        assertTrue("回收站不该跟着走", d.trashedTracks.isNullOrEmpty())
    }

    @Test
    fun artistMergeOnly() {
        val d = BackupManager.applyCategories(full(), setOf(BackupCategory.ARTISTS.id))
        assertTrue(d.artists.isNotEmpty())
        assertTrue(d.songArtist.isNotEmpty())
        assertTrue(d.artistAliases!!.isNotEmpty())
        assertTrue(d.playlists.isEmpty())
        assertTrue(d.albumInfoOverride.isEmpty())
        assertTrue(d.albumOrders.isEmpty())
    }

    @Test
    fun playlistsOnly() {
        val d = BackupManager.applyCategories(full(), setOf(BackupCategory.PLAYLISTS.id))
        assertTrue(d.playlists.isNotEmpty())
        assertTrue(d.playlistTracks.isNotEmpty())
        assertTrue(d.artists.isEmpty())
        assertTrue(d.albumOrders.isEmpty())
        assertTrue(d.trashedTracks.isNullOrEmpty())
    }

    @Test
    fun ordersOnly() {
        val d = BackupManager.applyCategories(full(), setOf(BackupCategory.ORDERS.id))
        assertTrue(d.albumOrders.isNotEmpty())
        assertTrue(d.artistAlbumOrders.isNotEmpty())
        assertTrue(d.playlists.isEmpty())
        assertTrue(d.artists.isEmpty())
    }

    @Test
    fun ignoredFoldersOnly() {
        val d = BackupManager.applyCategories(full(), setOf(BackupCategory.FOLDERS.id))
        assertTrue(d.ignoredFolders.isNotEmpty())
        assertTrue(d.albumInfoOverride.isEmpty())
        assertTrue(d.trashedTracks.isNullOrEmpty())
    }

    @Test
    fun trashOnly() {
        val d = BackupManager.applyCategories(full(), setOf(BackupCategory.TRASH.id))
        assertTrue(d.trashedTracks!!.isNotEmpty())
        assertTrue(d.ignoredFolders.isEmpty())
        assertTrue(d.playlists.isEmpty())
    }

    @Test
    fun allSixTogetherRestoreOldEditsBehaviour() {
        // 六项全勾 == 旧 EDITS 的全部内容（迁移期的等价性证明）
        val six = setOf(
            BackupCategory.EDITS.id, BackupCategory.ARTISTS.id, BackupCategory.PLAYLISTS.id,
            BackupCategory.ORDERS.id, BackupCategory.FOLDERS.id, BackupCategory.TRASH.id,
        )
        val d = BackupManager.applyCategories(full(), six)
        assertTrue(d.albumInfoOverride.isNotEmpty() && d.trackInfoOverride.isNotEmpty())
        assertTrue(d.artists.isNotEmpty() && d.artistAliases!!.isNotEmpty())
        assertTrue(d.playlists.isNotEmpty() && d.playlistTracks.isNotEmpty())
        assertTrue(d.albumOrders.isNotEmpty() && d.artistAlbumOrders.isNotEmpty())
        assertTrue(d.ignoredFolders.isNotEmpty())
        assertTrue(d.trashedTracks!!.isNotEmpty())
    }
}
