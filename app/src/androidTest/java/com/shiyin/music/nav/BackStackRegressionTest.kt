package com.shiyin.music.nav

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
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * 详情层栈的返回栈回归测试（对应 tmp-animshots/D_FIX_REPORT.md）。
 *
 * 复现的缺陷：音乐库 → 专辑 → 点歌手名 → 歌手页 → 返回（回到专辑）→ **再返回无效**，
 * 要按第三次才回音乐库。
 *
 * 根因（真机实测状态链，见报告）：`goAlbumArtistOf` 进栈时同时写了
 * `detailReturnTo = 专辑` 与 `detailBehind = 专辑`；返回走 `promoteBehind()` 只兑现了
 * `detailBehind`，`detailReturnTo` 留在原地。下一次返回于是命中 `requestCloseDetail` 的
 * `returnTo` 分支，把**刚被提升的同一张专辑重新打开一遍** —— 画面逐像素相同，
 * 表现为"返回没反应"。
 *
 * 用例一律驱动 VM 入口（同项目 E8/E9/E10/E13 的做法：Compose 的点击在冻结时钟下点不动），
 * 然后**等组合层把转场跑完**（`detailBusy` 落回 false）再断言 —— 提升为前台那段是
 * AppRoot 真实执行的，测试不替它复刻，否则等于把缺陷藏起来。
 */
@RunWith(AndroidJUnit4::class)
class BackStackRegressionTest {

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

    /** 等这一轮转场真的跑完：`detailBusy` 由 AppRoot 在进入/退出飞行结束后置回 false。 */
    private fun settle(vm: MainViewModel) {
        rule.waitForIdle()
        rule.waitUntil(15_000) { !vm.detailBusy }
        rule.waitForIdle()
    }

    /** 挑一张"只有一个歌手"的专辑（多歌手会弹选择器，没有唯一的返回目标）。 */
    private fun singleArtistAlbum(vm: MainViewModel): String {
        val keys = vm.tracksRaw.map { albumKeyOf(it.album, it.artist, it.albumId) }.distinct()
        for (k in keys) {
            val tracks = vm.albumOrder(k)
            if (tracks.isEmpty()) continue
            if (vm.albumArtistSet(tracks).filter { it.isNotBlank() }.size == 1) return k
        }
        throw AssertionError("夹具库里找不到单歌手专辑，无法验证返回栈")
    }

    private fun ui(block: () -> Unit) = rule.runOnUiThread(block)

    private fun enterAlbum(vm: MainViewModel, albumKey: String, fromHome: Boolean) {
        ui {
            vm.tab = if (fromHome) Tab.Home else Tab.Library
            if (fromHome) vm.openHomeAlbumDetail(albumKey, "test-home-album-$albumKey")
            else vm.openLibraryAlbumDetail(albumKey, "test-lib-album-$albumKey")
        }
        settle(vm)
    }

    private fun enterArtist(vm: MainViewModel, albumKey: String) {
        ui { vm.goAlbumArtistOf(albumKey) }
        settle(vm)
    }

    private fun back(vm: MainViewModel) {
        ui { vm.requestCloseDetail() }
        settle(vm)
    }

    /** 音乐库 → 专辑 → 歌手 → 返回专辑 → 返回音乐库（缺陷主用例）。 */
    @Test
    fun albumToArtist_backTwice_mustPopTwoLayers() {
        val vm = boot()
        val albumKey = singleArtistAlbum(vm)

        enterAlbum(vm, albumKey, fromHome = false)
        assertEquals(DetailType.Album, vm.openedDetail?.type)
        assertNull("进专辑时不该有待兑现的返回目的", vm.detailReturnTo)

        enterArtist(vm, albumKey)
        assertEquals(DetailType.Artist, vm.openedDetail?.type)
        assertEquals("返回栈里应当是专辑", albumKey, vm.detailBehind?.id)

        // 返回①：把专辑提升为前台（AppRoot 真实执行）
        back(vm)
        assertEquals("返回①之后前台应当还是那张专辑", DetailType.Album, vm.openedDetail?.type)
        assertNull("返回栈已不再有待提升的一层", vm.detailBehind)
        assertNull(
            "提升兑现之后不得再留返回目的，否则下一次返回会把它重开一遍",
            vm.detailReturnTo,
        )

        // 返回②：必须真的退出专辑
        back(vm)
        assertNull("第二次返回必须退出专辑，而不是把它重新打开", vm.openedDetail)
    }

    /** 首页 → 专辑 → 歌手 → 返回专辑 → 返回首页。 */
    @Test
    fun homeToAlbumToArtist_backTwice_exitsDetail() {
        val vm = boot()
        val albumKey = singleArtistAlbum(vm)

        enterAlbum(vm, albumKey, fromHome = true)
        assertEquals(DetailType.Album, vm.openedDetail?.type)

        enterArtist(vm, albumKey)
        assertEquals(DetailType.Artist, vm.openedDetail?.type)

        back(vm)
        assertEquals(DetailType.Album, vm.openedDetail?.type)

        back(vm)
        assertNull("首页入口同样必须两下退干净", vm.openedDetail)
    }

    /** 专辑 → 歌手 → 返回 → 再次进入同一歌手 → 返回。 */
    @Test
    fun reEnterSameArtistAfterPromote_backTwice_exitsAlbum() {
        val vm = boot()
        val albumKey = singleArtistAlbum(vm)

        enterAlbum(vm, albumKey, fromHome = false)
        enterArtist(vm, albumKey)
        back(vm)
        assertEquals(DetailType.Album, vm.openedDetail?.type)

        // 再进同一歌手
        enterArtist(vm, albumKey)
        assertEquals(DetailType.Artist, vm.openedDetail?.type)
        assertNotNull("再次进栈应当重新登记返回栈", vm.detailBehind)

        back(vm)
        assertEquals(DetailType.Album, vm.openedDetail?.type)
        back(vm)
        assertNull("重复进栈之后也必须两下退干净", vm.openedDetail)
    }

    /** 连续快速进出：每一轮都必须退干净，且不留残余返回目的。 */
    @Test
    fun rapidOpenClose_neverLeavesDanglingReturnTo() {
        val vm = boot()
        val albumKey = singleArtistAlbum(vm)

        repeat(3) { round ->
            enterAlbum(vm, albumKey, fromHome = false)
            enterArtist(vm, albumKey)
            back(vm)
            assertEquals(DetailType.Album, vm.openedDetail?.type)
            back(vm)
            assertNull("第 ${round + 1} 轮之后详情应当已关净", vm.openedDetail)
            assertNull("第 ${round + 1} 轮之后不得残留返回目的", vm.detailReturnTo)
        }
    }
}
