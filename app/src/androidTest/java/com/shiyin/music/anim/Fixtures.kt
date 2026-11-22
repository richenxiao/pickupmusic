package com.shiyin.music.anim

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import com.shiyin.music.MainViewModel
import com.shiyin.music.data.db.AlbumInfoOverrideEntity
import com.shiyin.music.data.db.AppDatabase
import com.shiyin.music.data.db.ArtistImageOverrideEntity
import com.shiyin.music.data.db.PlaylistEntity
import com.shiyin.music.data.db.PlaylistTrackEntity
import com.shiyin.music.data.albumKeyOf
import kotlinx.coroutines.runBlocking
import java.io.File

/**
 * 逐帧检测用的测试夹具。
 *
 * 为什么必须用夹具：像素证据要求在截图里按**已知颜色**找色块。模拟器里真实曲目没有纯色
 * 封面/写真，测出来的位置无从判定。所以给少数几条数据打上纯色标记。
 *
 * 最小改动：不动应用逻辑，只写应用本来就支持的三种"用户自定义"入口——
 *  · 专辑封面 → `album_art_cache.url`（ArtCache 解析链第一优先级）
 *  · 歌手写真 → `artist_image_override`
 *  · 歌单封面 → `playlist.coverUri`
 * 三者都是 file:// 本地图，离线、确定性。
 */
object Fixtures {

    /** 专辑封面标记色（品红）。 */
    const val COVER = 0xFFFF00FF.toInt()

    /** 歌手写真标记色（青）。 */
    const val ARTIST = 0xFF00FFFF.toInt()

    /** 第二歌手写真标记色（绿）—— A7「只飞被点那行」需要一个**不动**的参照块。 */
    const val ARTIST2 = 0xFF33FF66.toInt()

    /** 第二张专辑封面标记色（橙）—— E1 用，避免首页「最近播放 + 每日推荐」同一张专辑出现两次。 */
    const val COVER2 = 0xFFFF8800.toInt()

    /** 歌单封面标记色（黄）。 */
    const val PLAYLIST = 0xFFFFFF00.toInt()

    const val PLAYLIST_ID = "fixture_pl"
    const val PLAYLIST_NAME = "FIXTURE 歌单"

    /**
     * A11 长名夹具：首页卡片上省略、详情页 2–3 行的专辑名。
     *
     * 通过 album_info_override.albumName 把曲数第二多的专辑**改名**（显示层覆盖，
     * 与用户手动改名同一条链路），让 A11/E1 有"卡片一行放不下、详情页换行"的输入。
     */
    const val LONG_NAME = "help ever hurt never 趣味小常识极长的专辑名称测试用例二三行"

    /** A11 对照组：短名（卡片和详情都不截断）。原专辑名回填用。 */
    var savedShortName: String = ""
        private set
    var longNameAlbumId: Long = 0L
        private set

    data class Marker(
        val albumId: Long,
        val albumKey: String,
        val albumTitle: String,
        val artistName: String,
        val playlistId: String,
        val trackIds: List<Long>,
        /** 歌手栏顶部两位（第一位=被点入口，第二位=A7 的参照行）。 */
        val artists: List<String> = emptyList(),
        /** 第二张专辑（橙色封面）：首页入口用，保证不在「最近播放」里重复出现。 */
        val album2Key: String = "",
        val album2Title: String = "",
    )

    private fun solidPng(ctx: Context, name: String, color: Int, size: Int = 512): String {
        val dir = File(ctx.filesDir, "fixtures")
        dir.mkdirs()
        val f = File(dir, "$name.png")
        if (!f.exists()) {
            val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            bmp.eraseColor(color)
            f.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            bmp.recycle()
        }
        return Uri.fromFile(f).toString()
    }

    fun coverMarkerUri(ctx: Context): String = solidPng(ctx, "cover", COVER)

    fun cover2MarkerUri(ctx: Context): String = solidPng(ctx, "cover2", COVER2)

    fun cover3MarkerUri(ctx: Context): String = solidPng(ctx, "cover3", ARTIST2)

    /**
     * 需要在 Activity 起来之后调用（要先从 VM 拿真实曲目）。写完让 ArtCache 失效，
     * 否则 UI 可能沿用已经加载过的旧图。
     */
    fun seed(ctx: Context, vm: MainViewModel): Marker {
        val tracks = vm.tracksRaw.filter { it.albumId > 0 }
        require(tracks.isNotEmpty()) { "库里没有带 albumId 的曲目，无法铺夹具" }

        // 歌最多的专辑做纯色封面（也顺便能滚到封面出视野）。
        val byAlbum = tracks.groupBy { it.albumId }
        val coverTracks = byAlbum.maxByOrNull { it.value.size }!!.value
        val albumId = coverTracks.first().albumId
        val albumTitle = coverTracks.first().album
        val artistName = coverTracks.first().artist.ifBlank { "Unknown" }
        // 歌手写真：取歌手栏顶部两位（必须真实存在于 libraryArtistEntries，否则
        // 「歌手」筛选下根本找不到行）。第一位 = E5 入口，第二位 = A7 的参照行。
        val libArtists = vm.libraryArtistEntries().map { it.key }
        val firstArtist = if (artistName in libArtists) artistName else libArtists.firstOrNull()
        val artists = listOfNotNull(firstArtist, libArtists.firstOrNull { it != firstArtist })
        val plTracks = tracks.take(6)

        // 第二张专辑：曲数第二多的另一张，给它另一种纯色封面。首页「每日推荐」用它。
        //
        // 必须是**不在「最近播放」里**的专辑：否则同一张专辑会同时出现在首页的
        // 「最近播放」行和「每日推荐」卡上，屏幕上出现两个同色封面块 —— A6「飞行期间
        // 只能有一块封面」会把那张**没有参与转场**的静态卡判成叠影（实测 E1 帧 0：
        // (146,1164) 飞行体 + (620,738) 最近播放行第三张，同一张 F.T.W）。
        // 这不是动画缺陷，是夹具没造干净：原先只写了注释"保证不在最近播放里"，
        // 实际没做任何排除，而设备上这张专辑本来就有播放历史。
        val recentAlbumIds = vm.recentIds.mapNotNull { vm.trackById(it)?.albumId }.toSet()
        val otherAlbums = byAlbum.entries.filter { it.key != albumId }
        val album2Group = (
            otherAlbums.filter { it.key !in recentAlbumIds }.ifEmpty { otherAlbums }
                .maxByOrNull { it.value.size }
            )?.value
        if (album2Group != null) {
            val picked = album2Group.first().albumId
            if (picked in recentAlbumIds) {
                println("FIXTURE 警告：库里的第二张专辑全都在「最近播放」里，A6 会因同色静态卡假红")
            }
        }
        val album2First = album2Group?.first()
        val cover2Url = solidPng(ctx, "cover2", COVER2)

        val coverUrl = solidPng(ctx, "cover", COVER)
        val artistUrl = solidPng(ctx, "artist", ARTIST)
        val artist2Url = solidPng(ctx, "artist2", ARTIST2)
        val playlistUrl = solidPng(ctx, "playlist", PLAYLIST)

        runBlocking {
            val dao = AppDatabase.get(ctx).dao()
            // 先清掉上一轮夹具留下的封面覆盖：album2 是按"是否在最近播放里"选出来的，
            // 设备播放历史一变就可能换人；老那张专辑会一直挂着纯色封面 ⇒ 首页多出一块
            // 同色静态卡，A6 又假红。只清 coverUri 指向本夹具目录、且不是本次要写的那两张。
            val fixtureRoot = File(ctx.filesDir, "fixtures").absolutePath
            val keepIds = setOf(albumId, album2First?.albumId ?: -1L)
            dao.allAlbumInfoOverride()
                .filter {
                    it.coverUri.isNotBlank() && it.coverUri.contains(fixtureRoot) && it.albumId !in keepIds
                }
                .forEach { dao.deleteAlbumInfoOverride(it.albumId) }
            // 自定义专辑封面走 album_info_override.coverUri（**不是** album_art_cache：
            // 那张表是自动源/取色用的，解析链里排在"用户自定义"之后，写了也不生效——
            // 这是实测出来的：只写 album_art_cache 时详情显示的仍是内嵌真实封面）。
            dao.upsertAlbumInfoOverride(AlbumInfoOverrideEntity(albumId = albumId, coverUri = coverUrl))
            if (album2First != null) {
                // A11：主专辑显示层改成超长名（coverUri 不动，封面还是纯色品红）。
                // 只在第一次铺夹具时保存原短名，避免二次 seed 把 LONG_NAME 当短名存进去。
                if (savedShortName.isEmpty()) savedShortName = albumTitle
                longNameAlbumId = albumId
                dao.upsertAlbumInfoOverride(
                    AlbumInfoOverrideEntity(
                        albumId = albumId,
                        albumName = LONG_NAME,
                        coverUri = coverUrl,
                    )
                )
                dao.upsertAlbumInfoOverride(
                    AlbumInfoOverrideEntity(albumId = album2First.albumId, coverUri = cover2Url)
                )
            }
            artists.forEachIndexed { i, name ->
                dao.upsertArtistImageOverride(
                    ArtistImageOverrideEntity(name, if (i == 0) artistUrl else artist2Url, 1L)
                )
            }
            dao.upsertPlaylist(
                PlaylistEntity(id = PLAYLIST_ID, name = PLAYLIST_NAME, sortIdx = 0, coverUri = playlistUrl)
            )
            dao.upsertAllPlaylistTracks(
                plTracks.mapIndexed { i, t -> PlaylistTrackEntity(PLAYLIST_ID, t.id, i.toLong()) }
            )
        }

        com.shiyin.music.ui.components.ArtCache.invalidateAlbum(ctx, albumId)
        com.shiyin.music.ui.components.ArtCache.clearAll(ctx)

        return Marker(
            albumId = albumId,
            albumKey = albumKeyOf(LONG_NAME, artistName, albumId),
            albumTitle = LONG_NAME,
            artistName = artistName,
            playlistId = PLAYLIST_ID,
            trackIds = plTracks.map { it.id },
            artists = artists,
            album2Key = album2First?.let { albumKeyOf(it.album, it.artist, it.albumId) } ?: "",
            album2Title = album2First?.album ?: "",
        )
    }
}
