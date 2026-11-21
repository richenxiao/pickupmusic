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
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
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
    fun albumArtistExitDoesNotRecomposeUnderlyingAlbumPerFrame() {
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
        rule.runOnUiThread { v.goAlbumArtistOfName(m.albumKey, name!!) }
        rule.waitUntil(30_000) { v.openedDetail?.type == DetailType.Artist && !v.detailBusy }
        rule.waitForIdle()

        val rec = MotionRecorder(rule, tag = "EXIT_RECOMP", mainView = { rule.activity.window.decorView })
        rec.begin()
        rec.step(2)
        val startFrame = rec.frames.size
        val hostBase = com.shiyin.music.perf.PerfCount.hostComps
        val albumBase = com.shiyin.music.perf.PerfCount.albumDetailComps
        rule.runOnUiThread { v.requestCloseDetail() }
        repeat(100) {
            rec.step(1)
            if (v.openedDetail?.type == DetailType.Album && !v.detailBusy && Flight.t >= 1f) return@repeat
        }
        val host = com.shiyin.music.perf.PerfCount.hostComps - hostBase
        val album = com.shiyin.music.perf.PerfCount.albumDetailComps - albumBase
        val timing = "t=${"%.3f".format(Flight.t)} host=${com.shiyin.music.perf.PerfCount.hostComps} album=${com.shiyin.music.perf.PerfCount.albumDetailComps}"
        val rows = rec.series("text:title").filter { it.frame >= startFrame }
        val compositions = rec.series("text:title:composition").filter { it.frame >= startFrame }
        val pages = rec.series("page:alpha").filter { it.frame >= startFrame }
        val buttons = rec.series("detail:#3").filter { it.frame >= startFrame }
        val evidence = "退出 host重组=$host album重组=$album 飞行帧=${rows.size} 飞行组合样本=${compositions.size} 按钮=${buttons.map { it.frame to it.values }} $timing"
        println("RECOMP $evidence")
        assertTrue("没有退出飞行样本，$evidence", rows.isNotEmpty())
        assertTrue("没有字重探针，无法证明退出测量覆盖，$evidence", compositions.isNotEmpty())
        assertTrue("下层专辑页随退出淡出逐帧重组，$evidence", album <= 8)
        assertTrue("宿主随退出淡出逐帧重组，$evidence", host <= 12)
        rec.frames.forEach { it.recycle() }
        rec.frames.clear()
        rec.end()
        rule.mainClock.autoAdvance = true
    }

    @Test
    fun playerArtistUsesSameSingleLayerTimingAsApprovedAlbumEntry() {
        val v = boot()
        val m = Fixtures.seed(ctx, v)
        val track = m.trackIds.mapNotNull(v::trackById).firstOrNull {
            com.shiyin.music.data.MediaScanner.splitArtists(it.artist).size == 1
        } ?: throw AssertionError("没有单歌手夹具曲目")
        val name = com.shiyin.music.data.MediaScanner.splitArtists(track.artist).first()
        rule.runOnUiThread {
            v.play(track.id)
            v.playerOpen = true
        }
        rule.waitUntil(30_000) {
            v.artistNameAnchor(name, com.shiyin.music.ui.ArtistRole.Player) != null &&
                v.playerCoverRectScreen != null
        }
        val rec = MotionRecorder(rule, tag = "PLAYER_SINGLE", mainView = { rule.activity.window.decorView })
        rec.begin()
        rec.step(2)
        rule.runOnUiThread { v.goArtistOf(track.id, v.playerCoverRectScreen) }
        repeat(100) {
            rec.step(1)
            if (!v.detailBusy && Flight.t >= 1f) return@repeat
        }
        val pages = rec.series("page:alpha")
        val compositions = rec.series("text:title:composition")
        val scales = rec.series("text:title:scale")
        val rows = rec.series("text:title")
        val activePages = pages.mapNotNull { row ->
            row.values["a"]?.takeIf { it > 0.01f && it < 0.99f }?.let { row.frame to it }
        }
        val crossfade = compositions.any { row ->
            val p = row.values["p"] ?: return@any false
            val light = 1f - p
            val heavy = p
            light > 0.01f && heavy > 0.01f && light + heavy > 1.01f
        }
        val evidence = "播放页入口 页alpha=${activePages.take(12)} 飞行组合=${compositions.size} scale=$scales"
        println("RECOMP $evidence")
        assertTrue("播放页入口没有实际飞行样本", rows.isNotEmpty())
        assertTrue("播放页入口没有单页淡入", activePages.isNotEmpty())
        assertTrue("播放页入口仍使用双层字重交叉，$evidence", !crossfade)
        assertEquals("播放页入口仍走旧 TextFlyer 探针", 0, scales.size)
        rec.frames.forEach { it.recycle() }
        rec.frames.clear()
        rec.end()
        rule.mainClock.autoAdvance = true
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
