package com.shiyin.music.nav

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.ViewModelProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.rule.GrantPermissionRule
import com.shiyin.music.MainActivity
import com.shiyin.music.MainViewModel
import com.shiyin.music.Tab
import com.shiyin.music.data.albumKeyOf
import com.shiyin.music.ui.DetailType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * 播放页打开详情后的返回栈回归测试（对应 tmp-animshots/PLAYER_DETAIL_NAV_REPORT.md）。
 *
 * 修复前实测状态链（真机探针）：
 * ```
 * goArtistOf … playerOpen=true openedDetail=Album:…
 * closeOverlays() 后 playerOpen=false          ← 播放页被销毁
 * openDetailInternal type=Artist … opened=Album:…   ← 因"已有详情"被静默拒绝 ⇒ 停在专辑详情
 * BACK-IN opened=Album/Artist … playerOpen=false
 * BACK-OUT opened=null playerOpen=false        ← 落到 tab 页，不是播放页
 * ```
 *
 * 修好之后要同时满足两件事：
 *  1. 从播放页点歌手名/歌名，**详情真的开出来**（底下已开着专辑详情时也要让位，不能静默拒绝）；
 *  2. 关掉这份详情要**回播放页**（`playerBackFor` 记的路），不是回 tab 页。
 *
 * 同 BackStackRegressionTest：驱动真实 VM 入口，然后等组合层把转场跑完（`detailBusy` 落回 false）
 * 再断言。
 */
@RunWith(AndroidJUnit4::class)
class PlayerDetailNavRegressionTest {

    @get:Rule(order = 0)
    val permission: GrantPermissionRule =
        GrantPermissionRule.grant(android.Manifest.permission.READ_MEDIA_AUDIO)

    @get:Rule(order = 1)
    val rule = createAndroidComposeRule<MainActivity>()

    private fun boot(): MainViewModel {
        val v = ViewModelProvider(rule.activity)[MainViewModel::class.java]
        rule.runOnUiThread {
            v.finishScan()
            if (!v.hasMediaPermission) v.onPermissionGranted()
        }
        rule.waitForIdle()
        rule.waitUntil(60_000) { v.tracksRaw.isNotEmpty() }
        settle(v)
        return v
    }

    private fun settle(vm: MainViewModel) {
        rule.waitForIdle()
        rule.waitUntil(15_000) { !vm.detailBusy }
        rule.waitForIdle()
    }

    private fun ui(block: () -> Unit) = rule.runOnUiThread(block)

    private fun singleArtistAlbum(vm: MainViewModel): Pair<String, com.shiyin.music.data.Track> {
        val keys = vm.tracksRaw.map { albumKeyOf(it.album, it.artist, it.albumId) }.distinct()
        for (k in keys) {
            val tracks = vm.albumOrder(k)
            if (tracks.isEmpty()) continue
            if (vm.albumArtistSet(tracks).filter { it.isNotBlank() }.size != 1) continue
            // goArtistOf 走的是**曲目自己的** artist 串（splitArtists），多歌手会弹选择器
            // 而不开详情——挑一首单歌手的曲目，才能验证"点歌手名开出歌手页"。
            val one = tracks.firstOrNull {
                com.shiyin.music.data.MediaScanner.splitArtists(it.artist).size == 1
            } ?: continue
            return k to one
        }
        throw AssertionError("夹具库里找不到单歌手专辑+单歌手曲目，无法验证播放页详情导航")
    }

    private val rect = Rect(10f, 10f, 110f, 110f)

    /** 打开播放页（不真的播音频：这些用例只验证导航状态）。 */
    private fun openPlayer(vm: MainViewModel) {
        ui { vm.playerOpen = true }
        settle(vm)
    }

    /** A：播放页 → 歌手名 → 歌手页 → 返回 → 播放页。 */
    @Test
    fun playerToArtist_backReturnsToPlayer() {
        val vm = boot()
        val (_, track) = singleArtistAlbum(vm)
        openPlayer(vm)

        ui { vm.goArtistOf(track.id, rect) }
        settle(vm)
        assertEquals("点歌手名必须真的开出歌手页", DetailType.Artist, vm.openedDetail?.type)

        ui { vm.requestCloseDetail() }
        settle(vm)
        assertNull("关掉歌手页后不该还留着详情", vm.openedDetail)
        assertTrue("关掉从播放页打开的详情要回播放页", vm.playerOpen)
    }

    /**
     * A 的关键前置：**播放页底下已经开着专辑详情**（从专辑曲目进播放页的常规路径）时，
     * 点歌手名不能因为"已有详情"被静默拒绝 —— 那正是用户报的"进的是专辑详情"。
     */
    @Test
    fun playerToArtist_whileAlbumDetailOpen_stillOpensArtist() {
        val vm = boot()
        val (albumKey, track) = singleArtistAlbum(vm)

        ui { vm.tab = Tab.Library; vm.openLibraryAlbumDetail(albumKey, "t-lib-$albumKey") }
        settle(vm)
        assertEquals(DetailType.Album, vm.openedDetail?.type)

        openPlayer(vm)
        ui { vm.goArtistOf(track.id, rect) }
        settle(vm)
        assertEquals("底下开着专辑详情时，歌手页也必须开得出来", DetailType.Artist, vm.openedDetail?.type)

        ui { vm.requestCloseDetail() }
        settle(vm)
        assertTrue("返回要回播放页", vm.playerOpen)
    }

    /** B：播放页 → 歌名（封面飞行）→ 专辑详情 → 返回 → 播放页。 */
    @Test
    fun playerToAlbum_backReturnsToPlayer() {
        val vm = boot()
        val (albumKey, track) = singleArtistAlbum(vm)
        openPlayer(vm)

        ui { vm.startPlayerCoverFlight(track.id, albumKey, focusTrack = true) }
        settle(vm)
        assertEquals("点歌名要开出专辑详情", DetailType.Album, vm.openedDetail?.type)

        ui { vm.requestCloseDetail() }
        settle(vm)
        assertNull(vm.openedDetail)
        assertTrue("关掉从播放页打开的专辑详情要回播放页", vm.playerOpen)
    }

    /** C：返回播放页之后，还能再次打开同一歌手页。 */
    @Test
    fun afterReturningToPlayer_canOpenArtistAgain() {
        val vm = boot()
        val (_, track) = singleArtistAlbum(vm)
        openPlayer(vm)

        repeat(2) { round ->
            ui { vm.goArtistOf(track.id, rect) }
            settle(vm)
            assertEquals("第 ${round + 1} 次也要开出歌手页", DetailType.Artist, vm.openedDetail?.type)
            ui { vm.requestCloseDetail() }
            settle(vm)
            assertTrue("第 ${round + 1} 次返回要回播放页", vm.playerOpen)
        }
    }

    /** D：回到播放页后再返回，只关播放页 —— 不能多退一层。 */
    @Test
    fun backFromPlayer_afterArtistRoundTrip_closesOnlyPlayer() {
        val vm = boot()
        val (_, track) = singleArtistAlbum(vm)
        openPlayer(vm)

        ui { vm.goArtistOf(track.id, rect) }
        settle(vm)
        ui { vm.requestCloseDetail() }
        settle(vm)
        assertTrue("第一下返回：回播放页", vm.playerOpen)

        ui { vm.requestPlayerExit() }
        settle(vm)
        assertNull("第二下返回：只关播放页，不能再多退一层", vm.openedDetail)
    }

    /**
     * 反向保护：**不是**从播放页打开的详情，关掉它不该把播放页拽出来
     * （普通专辑详情 → 歌手页 → 返回，必须仍然是回到专辑详情）。
     */
    @Test
    fun detailNotFromPlayer_doesNotReopenPlayer() {
        val vm = boot()
        val (albumKey, _) = singleArtistAlbum(vm)

        ui { vm.tab = Tab.Library; vm.openLibraryAlbumDetail(albumKey, "t-lib-$albumKey") }
        settle(vm)
        assertEquals(false, vm.playerOpen)

        ui { vm.goAlbumArtistOf(albumKey) }
        settle(vm)
        assertEquals(DetailType.Artist, vm.openedDetail?.type)

        ui { vm.requestCloseDetail() }
        settle(vm)
        assertEquals("应回到专辑详情（上一轮修好的那条路径）", DetailType.Album, vm.openedDetail?.type)
        assertEquals("非播放页入口不得把播放页拽出来", false, vm.playerOpen)
    }
}
