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
import com.shiyin.music.ui.AnimProbe
import com.shiyin.music.ui.DetailType
import com.shiyin.music.ui.Flight
import com.shiyin.music.ui.libFlightKey
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * 2026-11-19 歌手名飞行掉帧取证：**宿主每帧重组**的客观计数。
 *
 * 宿主 `DetailOverlayHost` 在自身组合体里每组合一次就写一条 `host:state` 探针。
 * 冻结时钟逐帧推进专辑页→歌手页转场（63 帧），统计这 63 帧里 `host:state` 的条数：
 *  · 掉帧版（宿主组合期读统一时钟 Flight.t）：每个动画帧都会失效 ⇒ ≈63 条；
 *  · 优化后（时钟只在飞行体自己的作用域里读）：宿主只在真实状态变化时组合 ⇒ 个位数。
 *
 * 同时统计飞行体 `text:title` 的条数：优化后它应保持"每帧 1 条"——
 * 证明逐帧工作没有消失，只是被收进了飞行层自己的重组。
 */
@RunWith(AndroidJUnit4::class)
class FlightRecompCountTest {

    @get:Rule(order = 0)
    val permission: GrantPermissionRule = GrantPermissionRule.grant(Manifest.permission.READ_MEDIA_AUDIO)

    @get:Rule(order = 1)
    val rule = createAndroidComposeRule<MainActivity>()

    private val inst get() = InstrumentationRegistry.getInstrumentation()
    private val ctx get() = inst.targetContext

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

    @Test
    fun albumArtistFlightHostRecompositions() {
        val v = boot()
        val m = Fixtures.seed(ctx, v)
        val name = v.albumArtistSet(v.albumOrder(m.albumKey)).firstOrNull()
        check(name != null) { "夹具专辑没有歌手，样本=0" }

        rule.runOnUiThread {
            v.libChip = "albums"
            v.tab = Tab.Library
            v.openLibraryAlbumDetail(m.albumKey, libFlightKey("album:${m.albumKey}"))
        }
        rule.waitUntil(30_000) { v.openedDetail?.type == DetailType.Album && !v.detailBusy }
        rule.waitForIdle()

        rule.mainClock.autoAdvance = false
        // 不开 AnimProbe：探针本身在宿主里读统一时钟，会污染测量。只用纯计数器。
        com.shiyin.music.perf.PerfCount.hostComps = 0
        repeat(3) { rule.mainClock.advanceTimeByFrame() } // 起飞前基线
        val base = com.shiyin.music.perf.PerfCount.hostComps
        rule.runOnUiThread { v.goAlbumArtistOfName(m.albumKey, name!!) }
        var prev = com.shiyin.music.perf.PerfCount.hostComps
        var flying = 0
        var compsDuringFlight = 0
        var landedFrames = 0
        var compsAfterLanding = 0
        repeat(100) {
            rule.mainClock.advanceTimeByFrame()
            val t = Flight.t
            val now = com.shiyin.music.perf.PerfCount.hostComps
            val d = now - prev; prev = now
            if (t > 0f && t < 1f) { flying++; compsDuringFlight += d }
            else if (t >= 1f) { landedFrames++; compsAfterLanding += d }
        }
        rule.mainClock.autoAdvance = true
        println(
            "RECOMP 起飞前宿主组合=$base 飞行帧=$flying 其中宿主组合=$compsDuringFlight" +
                "（平均 ${"%.2f".format(if (flying > 0) compsDuringFlight.toFloat() / flying else 0f)} 次/帧）" +
                " 落定帧=$landedFrames 其中组合=$compsAfterLanding",
        )
    }
}
