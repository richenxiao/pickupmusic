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
import com.shiyin.music.ui.DetailType
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * 2026-12-06 报障①的返回侧风险：第 4 步从播放页重进歌手页后，behind 就是歌手页自己，
 * 返回若升位同一层会弹不掉。取证：返回一次必须离开歌手页、两次回到被播放页盖住的原页。
 */
@RunWith(AndroidJUnit4::class)
class PlayerArtistStep4BackProbeTest {

    @get:Rule(order = 0)
    val permission: GrantPermissionRule = GrantPermissionRule.grant(Manifest.permission.READ_MEDIA_AUDIO)

    @get:Rule(order = 1)
    val rule = createAndroidComposeRule<MainActivity>()

    private val ctx get() = InstrumentationRegistry.getInstrumentation().targetContext

    private fun boot(): MainViewModel {
        val v = ViewModelProvider(rule.activity)[MainViewModel::class.java]
        rule.runOnUiThread {
            v.finishScan()
            if (!v.hasMediaPermission) v.onPermissionGranted()
        }
        rule.waitForIdle()
        rule.waitUntil(60_000) { v.tracksRaw.isNotEmpty() }
        rule.runOnUiThread { v.setThemeMode("light") }
        runCatching { rule.waitUntil(10_000) { !v.darkTheme } }
        return v
    }

    private fun settleOpen(v: MainViewModel, limit: Int = 300) {
        var w = 0
        while (w < limit && (v.detailBusy || com.shiyin.music.ui.Flight.t < 1f ||
                v.openedDetail?.type != DetailType.Artist)
        ) { rule.mainClock.advanceTimeByFrame(); w++ }
        repeat(20) { rule.mainClock.advanceTimeByFrame() }
    }

    @Test
    fun backTwiceFromReentry() {
        val v = boot()
        val m = Fixtures.seed(ctx, v)
        val albumTracks = v.albumOrder(m.albumKey)
        val tid = albumTracks.first().id
        val name = com.shiyin.music.data.MediaScanner.splitArtists(v.trackById(tid)?.artist ?: "")
            .singleOrNull() ?: run { println("S4B 夹具无单歌手曲目"); return }

        // 第 1 步：专辑页 → 播放页
        rule.runOnUiThread {
            v.libChip = "albums"; v.tab = Tab.Library
            v.openLibraryAlbumDetail(m.albumKey, com.shiyin.music.ui.libFlightKey("album:${m.albumKey}"))
        }
        rule.waitUntil(30_000) { v.openedDetail?.type == DetailType.Album && !v.detailBusy }
        runCatching { rule.waitForIdle() }
        rule.runOnUiThread { v.play(tid); v.playerOpen = true }
        repeat(40) { rule.mainClock.advanceTimeByFrame() }

        // 第 2 步：播放页 → 歌手页
        rule.runOnUiThread { v.goArtistOf(tid, v.playerCoverRectScreen) }
        settleOpen(v)
        println("S4B 第一次进歌手 opened=${v.openedDetail?.flightKey} playerOpen=${v.playerOpen}")

        // 第 3 步：歌手页再拉起播放页；第 4 步：再点歌手名（重进）
        rule.runOnUiThread { v.playerOpen = true }
        repeat(40) { rule.mainClock.advanceTimeByFrame() }
        rule.runOnUiThread { v.goArtistOf(tid, v.playerCoverRectScreen) }
        settleOpen(v)
        println("S4B 重进后 opened=${v.openedDetail?.flightKey} behind=${v.detailBehind?.flightKey} tick=${v.detailReentryTick}")

        // 返回一次：必须离开歌手页；等提升动画落定后再读稳态
        var w = 0
        rule.runOnUiThread { v.requestCloseDetail() }
        while (w < 240 && (v.detailBusy || com.shiyin.music.ui.Flight.t < 1f)) {
            rule.mainClock.advanceTimeByFrame(); w++
        }
        repeat(30) { rule.mainClock.advanceTimeByFrame() }
        println("S4B 返回一次后 opened=${v.openedDetail?.flightKey} behind=${v.detailBehind?.flightKey} busy=${v.detailBusy} 等${w}帧")

        // 再返回一次：应离开专辑页回到音乐库根页（不能原地重现歌手页）
        var w2 = 0
        rule.runOnUiThread { v.requestCloseDetail() }
        while (w2 < 240 && (v.detailBusy || com.shiyin.music.ui.Flight.t < 1f)) {
            rule.mainClock.advanceTimeByFrame(); w2++
        }
        repeat(30) { rule.mainClock.advanceTimeByFrame() }
        println("S4B 返回两次后 opened=${v.openedDetail?.flightKey} behind=${v.detailBehind?.flightKey} busy=${v.detailBusy} 等${w2}帧")
        rule.mainClock.autoAdvance = true
    }
}
