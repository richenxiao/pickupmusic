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
import java.io.File

/**
 * 2026-12-07 用户报障：专辑封面尺寸异常。
 *
 * 异常路径（必须完整）：
 *   播放一首 → 点 MiniPlayer 进播放页 → 点播放页封面进专辑页 → 点专辑页歌手名进歌手页
 *   → 退出歌手页回专辑页。回专辑那一刻，专辑封面会先以明显偏大的尺寸闪一下。
 * 正常对照：首页 → 专辑页 → 歌手页 → 返回专辑页。
 *
 * 逐帧取证：detail:coverPos（专辑页封面布局矩形）、flight:state 的 d*（飞行落点）、
 * manual（飞行层当前矩形）、page:alpha / player:overlay（播放页是否残留）。
 */
@RunWith(AndroidJUnit4::class)
class AlbumCoverSizeAfterArtistReturnProbeTest {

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
        rule.runOnUiThread { v.setThemeMode("light") }
        runCatching { rule.waitUntil(10_000) { !v.darkTheme } }
        return v
    }

    private fun coverRect(rows: List<com.shiyin.music.ui.AnimProbe.Row>, frame: Int): Pair<Float, Float>? {
        val r = rows.lastOrNull { it.frame == frame && it.key == "detail:coverPos" } ?: return null
        val l = r.values["left"] ?: return null
        val t = r.values["top"] ?: return null
        val rr = r.values["right"] ?: return null
        val b = r.values["bottom"] ?: return null
        return (rr - l) to (b - t)
    }

    @Test
    fun anomalousPath() {
        val v = boot()
        val m = Fixtures.seed(ctx, v)
        val tid = m.trackIds.first()

        rule.runOnUiThread { v.play(tid); v.playerOpen = true }
        repeat(45) { rule.mainClock.advanceTimeByFrame() }

        rule.runOnUiThread { v.startPlayerCoverFlight(tid, m.albumKey) }
        var w1 = 0
        while (w1 < 300 && (v.detailBusy || com.shiyin.music.ui.Flight.t < 1f ||
                v.openedDetail?.type != DetailType.Album)
        ) { rule.mainClock.advanceTimeByFrame(); w1++ }
        repeat(30) { rule.mainClock.advanceTimeByFrame() }
        println("ACS 进入专辑 opened=${v.openedDetail?.type} playerOpen=${v.playerOpen}")

        rule.runOnUiThread { v.goAlbumArtistOf(m.albumKey) }
        var w2 = 0
        while (w2 < 300 && (v.detailBusy || com.shiyin.music.ui.Flight.t < 1f ||
                v.openedDetail?.type != DetailType.Artist)
        ) { rule.mainClock.advanceTimeByFrame(); w2++ }
        repeat(30) { rule.mainClock.advanceTimeByFrame() }
        println("ACS 进入歌手 opened=${v.openedDetail?.flightKey} behind=${v.detailBehind?.type}")

        val rec = MotionRecorder(rule, out, "ACS", mainView = { rule.activity.window.decorView })
        rec.begin()
        rec.step(3)
        val base = rec.frames.size
        rule.runOnUiThread { v.requestCloseDetail() }
        var w3 = 0
        while (w3 < 240 && (v.detailBusy || com.shiyin.music.ui.Flight.t < 1f)) {
            rec.step(1); w3++
        }
        rec.step(30)
        rec.end()
        val rows = rec.rows
        val frames = (base - 2) until rec.frames.size
        // 另存一份"退场开始前/中段"的帧，便于人工看图对比是否还有大封面。
        println("ACS 帧目录=${rec.frames.size} 帧")
        println("ACS 退出歌手 base=$base end=${rec.frames.size} 等${w3}帧")
        for (f in frames) {
            val cw = coverRect(rows, f)?.let { "${it.first}x${it.second}(ar=%.3f)".format(it.first / it.second) }
            val fs = rows.lastOrNull { it.frame == f && it.key == "flight:state" }?.values
            val man = rows.lastOrNull { it.frame == f && it.key == "manual" }?.values
            val covAlpha = rows.lastOrNull { it.frame == f && it.key == "detail:coverAlpha" }?.values
            val pa = rows.lastOrNull { it.frame == f && it.key == "page:alpha" }?.values
            val ov = rows.lastOrNull { it.frame == f && it.key == "player:overlay" }?.values
            println(
                "ACS f=$f coverW=$cw coverAlpha=$covAlpha pageA=$pa manual=$man dst=${fs?.let { "l=${it["dl"]} t=${it["dt"]} r=${it["dr"]} b=${it["db"]}" }} t=${fs?.get("t1")} playerOv=$ov",
            )
        }
        val rects = frames.mapNotNull { coverRect(rows, it) }
        val steady = rects.lastOrNull()
        val maxW = rects.maxByOrNull { it.first / it.second }
        println("ACS 结论：稳态=$steady 最扁=$maxW 拉伸=${maxW != null && steady != null && (maxW.first / maxW.second) < (steady.first / steady.second) * 0.95f}")
        rec.frames.forEach { it.recycle() }; rec.frames.clear()
        rule.mainClock.autoAdvance = true
    }

    @Test
    fun normalPath() {
        val v = boot()
        val m = Fixtures.seed(ctx, v)
        rule.runOnUiThread {
            v.libChip = "albums"; v.tab = Tab.Library
            v.openLibraryAlbumDetail(m.albumKey, com.shiyin.music.ui.libFlightKey("album:${m.albumKey}"))
        }
        rule.waitUntil(30_000) { v.openedDetail?.type == DetailType.Album && !v.detailBusy }
        runCatching { rule.waitForIdle() }
        rule.runOnUiThread { v.goAlbumArtistOf(m.albumKey) }
        var w = 0
        while (w < 300 && (v.detailBusy || com.shiyin.music.ui.Flight.t < 1f ||
                v.openedDetail?.type != DetailType.Artist)
        ) { rule.mainClock.advanceTimeByFrame(); w++ }
        repeat(30) { rule.mainClock.advanceTimeByFrame() }

        val rec = MotionRecorder(rule, out, "ACSN", mainView = { rule.activity.window.decorView })
        rec.begin(); rec.step(3)
        val base = rec.frames.size
        rule.runOnUiThread { v.requestCloseDetail() }
        var w2 = 0
        while (w2 < 240 && (v.detailBusy || com.shiyin.music.ui.Flight.t < 1f)) { rec.step(1); w2++ }
        rec.step(30); rec.end()
        val arr = ((base - 2) until rec.frames.size).mapNotNull { coverRect(rec.rows, it)?.let { r -> "%.2f".format(r.first / r.second) } }
        println("ACSN 正常 封面宽高比序列=${arr.take(40)}")
        rec.frames.forEach { it.recycle() }; rec.frames.clear()
        rule.mainClock.autoAdvance = true
    }
}
