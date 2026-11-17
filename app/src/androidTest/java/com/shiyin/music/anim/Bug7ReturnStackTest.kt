package com.shiyin.music.anim

import android.Manifest
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.ViewModelProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import com.shiyin.music.MainActivity
import com.shiyin.music.MainViewModel
import com.shiyin.music.Tab
import com.shiyin.music.data.albumKeyOf
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * 任务 B（2026-11-17）：BUG-7 返回落点序列。
 *
 * [首页 · 专辑A · 歌手1 · 专辑A] 连按返回：每一次都要回到**上一层**，最后一次回列表。
 * 另外验证三条（K=2 折返、切标签清栈、同根因的返回链）。
 */
@RunWith(AndroidJUnit4::class)
class Bug7ReturnStackTest {

    @get:Rule(order = 0)
    val permission: GrantPermissionRule = GrantPermissionRule.grant(Manifest.permission.READ_MEDIA_AUDIO)

    @get:Rule(order = 1)
    val rule = createAndroidComposeRule<MainActivity>()

    private val ctx get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val out get() = File(ctx.getExternalFilesDir(null), "animshots").apply { mkdirs() }

    private fun boot(): MainViewModel {
        val v = ViewModelProvider(rule.activity)[MainViewModel::class.java]
        rule.runOnUiThread {
            v.finishScan()
            if (!v.hasMediaPermission) v.onPermissionGranted()
        }
        rule.waitForIdle()
        rule.waitUntil(60_000) { v.tracksRaw.isNotEmpty() }
        return v
    }

    private fun settle(v: MainViewModel) {
        runCatching { rule.waitUntil(4_000) { v.detailBusy } }
        rule.waitUntil(15_000) { !v.detailBusy }
        // 升位是在退出协程尾部写 setDetail 的：宿主要再走一次重组才会看到"新前台"，
        // 不等这一帧就按下一次返回，宿主里的 open 仍是 null ⇒ 退出协程根本不会起。
        rule.waitForIdle()
    }

    private fun openHomeAlbum(v: MainViewModel, key: String) {
        rule.runOnUiThread { v.tab = Tab.Home; v.openHomeAlbumDetail(key, "home-album-home-recent-$key") }
        settle(v)
    }

    private fun openArtist(v: MainViewModel, key: String) {
        rule.runOnUiThread { v.goAlbumArtistOf(key) }
        settle(v)
    }

    private fun openAlbumFromArtist(v: MainViewModel, key: String) {
        rule.runOnUiThread { v.openAlbumFromArtistFlight(key, 56f, 28f) }
        settle(v)
    }

    private fun back(v: MainViewModel): String? {
        rule.runOnUiThread { v.requestCloseDetail() }
        settle(v)
        return v.openedDetail?.flightKey
    }

    @Test
    fun backWalksTheStackHomeAlbumArtistAlbum() {
        val v = boot()
        val m = Fixtures.seed(ctx, v)
        val t = v.tracksRaw.firstOrNull { it.albumId > 0 && it.album == m.albumTitle }
        val albKey = t?.let { albumKeyOf(it.album, it.artist, it.albumId) } ?: m.albumKey
        val artist = v.albumArtistSet(v.albumOrder(albKey)).firstOrNull()
            ?: throw AssertionError("BUG7 红：夹具专辑没有歌手")

        openHomeAlbum(v, albKey)
        val home = v.openedDetail?.flightKey
        openArtist(v, albKey)
        val artistKey = v.openedDetail?.flightKey
            ?: throw AssertionError("BUG7 红：专辑页→歌手没打开")
        openAlbumFromArtist(v, albKey)
        val album2 = v.openedDetail?.flightKey
        println("BUG7 开层 home=$home artist=$artistKey album2=$album2")

        val b1 = back(v)
        val b2 = back(v)
        val b3 = back(v)
        val seq = listOf(b1, b2, b3)
        println("BUG7 返回序列=$seq 期望=[$artistKey, $home, null]")
        if (b1 != artistKey) throw AssertionError("BUG7 红：第1次返回应回歌手页，实得 $b1")
        if (b2 != home) throw AssertionError("BUG7 红：第2次返回应回首页专辑层，实得 $b2")
        if (b3 != null) throw AssertionError("BUG7 红：第3次返回应回列表，实得 $b3")
    }

    @Test
    fun thirdOccurrenceRewindsToLastOccurrence() {
        val v = boot()
        val m = Fixtures.seed(ctx, v)
        val t = v.tracksRaw.firstOrNull { it.albumId > 0 && it.album == m.albumTitle }
        val albKey = t?.let { albumKeyOf(it.album, it.artist, it.albumId) } ?: m.albumKey

        openHomeAlbum(v, albKey)
        val home = v.openedDetail?.flightKey
        openArtist(v, albKey)
        val artistKey = v.openedDetail?.flightKey
            ?: throw AssertionError("BUG7K 红：专辑页→歌手没打开")
        openAlbumFromArtist(v, albKey)
        val albumKey2 = v.openedDetail?.flightKey
            ?: throw AssertionError("BUG7K 红：歌手页→专辑没打开")
        openArtist(v, albKey)
        openAlbumFromArtist(v, albKey)
        // 栈此时是 [首页, 歌手, 专辑, 歌手, 专辑]；同一歌手第 3 次打开必须折返到
        // 最近一次出现（第 2 个歌手层）并丢弃其上的专辑层。
        rule.runOnUiThread { v.goAlbumArtistOf(albKey) }
        settle(v)
        println("BUG7K 折返后 opened=${v.openedDetail?.flightKey} 期望歌手=$artistKey 丢层=$albumKey2")
        if (v.openedDetail?.flightKey != artistKey) {
            throw AssertionError("BUG7K 红：第三次打开同一歌手应折返到它（实得 ${v.openedDetail?.flightKey}）")
        }
        val b1 = back(v)
        val b2 = back(v)
        val b3 = back(v)
        val b4 = back(v)
        println("BUG7K 折返后返回序列=[$b1, $b2, $b3, $b4] 期望=[$albumKey2, $artistKey, $home, null]")
        if (b1 != albumKey2) throw AssertionError("BUG7K 红：丢层后第一次返回应回到专辑层（实得 $b1）")
        if (b2 != artistKey) throw AssertionError("BUG7K 红：第二次返回应回歌手层（实得 $b2）")
        if (b3 != home) throw AssertionError("BUG7K 红：第三次返回应回首页专辑层（实得 $b3）")
        if (b4 != null) throw AssertionError("BUG7K 红：折返后层数应为 4，第 4 次返回回列表（实得 $b4）")
    }

    @Test
    fun tabSwitchClearsAllStacks() {
        val v = boot()
        val m = Fixtures.seed(ctx, v)
        val t = v.tracksRaw.firstOrNull { it.albumId > 0 && it.album == m.albumTitle }
        val albKey = t?.let { albumKeyOf(it.album, it.artist, it.albumId) } ?: m.albumKey

        openHomeAlbum(v, albKey)
        openArtist(v, albKey)
        openAlbumFromArtist(v, albKey)
        println("BUG7T 切标签前 opened=${v.openedDetail?.flightKey}")
        // 走 AppRoot 落定时真正调用的那一条（只改 vm.tab 不会触发清栈）。
        rule.runOnUiThread { v.tab = Tab.Library; v.discardOtherDetails(Tab.Library) }
        rule.waitForIdle()
        println("BUG7T 切标签后 opened=${v.openedDetail?.flightKey}")
        if (v.openedDetail != null) {
            throw AssertionError("BUG7T 红：切标签后仍留着旧详情 ${v.openedDetail?.flightKey}")
        }

        // 在新标签开一层：返回必须**直接回列表**（旧栈已被清空，不能回到切换前的层）。
        rule.runOnUiThread { v.openLibraryAlbumDetail(albKey, "lib-album:$albKey") }
        settle(v)
        val after = back(v)
        println("BUG7T 新标签开层后返回=$after")
        if (after != null) throw AssertionError("BUG7T 红：切标签后返回仍回到了旧层（$after）")
    }
}