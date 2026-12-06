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
import com.shiyin.music.ui.Flight
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * 2026-12-06 用户报障①：播放页 → 点歌手名 → 歌手页，"不再有过渡动画"（原版"很丝滑"）。
 *
 * 只做取证，不判红绿（先拿数据定位，再按数据修）。
 * 路径：音乐库专辑页 → 播放页（从专辑页展开）→ 点播放页歌手名 → 歌手页。
 *
 * 逐帧记录：
 *  · text:title 探针（歌手名飞行体的 x/y/p/字号）——采样数为 0 = 飞行体从未组合；
 *  · host:titleFlyer（应画/实画/相位）；
 *  · 进入前 playback 的 Player/Hero 锚点、进入后 Hero 锚点。
 */
@RunWith(AndroidJUnit4::class)
class PlayerArtistTransitionProbeTest {

    @get:Rule(order = 0)
    val permission: GrantPermissionRule = GrantPermissionRule.grant(Manifest.permission.READ_MEDIA_AUDIO)

    @get:Rule(order = 1)
    val rule = createAndroidComposeRule<MainActivity>()

    private val inst get() = InstrumentationRegistry.getInstrumentation()
    private val ctx get() = inst.targetContext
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

    @Test
    fun playerArtistEnterFrames() {
        val v = boot()
        val m = Fixtures.seed(ctx, v)
        val albumTracks = v.albumOrder(m.albumKey)
        val albumNames = v.albumArtistSet(albumTracks).filter { it.isNotBlank() }
        val candidate = albumTracks.firstOrNull { t ->
            com.shiyin.music.data.MediaScanner.splitArtists(v.trackById(t.id)?.artist ?: "")
                .singleOrNull()?.let { it in albumNames } == true
        } ?: run { println("PAT 无法构造：夹具里没有单歌手曲目"); return }
        val tid = candidate.id
        val name = com.shiyin.music.data.MediaScanner
            .splitArtists(v.trackById(tid)?.artist ?: "").singleOrNull()!!

        // 1) 音乐库 → 专辑页（下方留一张专辑页，播放页从这里展开）
        rule.runOnUiThread {
            v.libChip = "albums"; v.tab = Tab.Library
            v.openLibraryAlbumDetail(
                m.albumKey, com.shiyin.music.ui.libFlightKey("album:${m.albumKey}"),
            )
        }
        rule.waitUntil(30_000) {
            v.openedDetail?.type == DetailType.Album && !v.detailBusy
        }
        runCatching { rule.waitForIdle() }

        // 2) 展开播放页（真实路径：playerOpen=true），等展开动画落定 + 锚点登记
        //    注意：播放页组合里有波形等无穷动画，waitForIdle/waitUntil 会卡在 idle 上
        //    （历史取证用例已踩过），这里一律手动逐帧推进。
        rule.runOnUiThread { v.play(tid); v.playerOpen = true }
        var w = 0
        while (w < 300 && (v.artistNameAnchor(name, com.shiyin.music.ui.ArtistRole.Player) == null ||
                v.playerCoverRectScreen == null)
        ) {
            rule.mainClock.advanceTimeByFrame(); w++
        }
        println(
            "PAT 展开后 Player锚=${v.artistNameAnchor(name, com.shiyin.music.ui.ArtistRole.Player)} " +
                "Album锚=${v.artistNameAnchor(name, com.shiyin.music.ui.ArtistRole.Album)} " +
                "coverRect=${v.playerCoverRectScreen} 等${w}帧",
        )

        // 3) 逐帧录制中触发"点歌手名"（与 PlayerScreen 点击同一个 VM 入口）
        val rec = MotionRecorder(rule, out, "PAT", mainView = { rule.activity.window.decorView })
        rec.begin()
        rec.step(3)
        val srcRect = v.playerCoverRectScreen
        rule.runOnUiThread { v.goArtistOf(tid, srcRect) }
        var n = 0
        while (n < 200 && (v.detailBusy || Flight.t < 1f ||
                v.openedDetail?.type != DetailType.Artist)
        ) {
            rec.step(1); n++
        }
        rec.step(8)
        rec.end()

        val titleRows = rec.series("text:title")
        val compRows = rec.series("text:title:composition")
        val hostRows = rec.series("host:titleFlyer")
        println("PAT 进入：${n}帧 text:title样本=${titleRows.size} composition样本=${compRows.size}")
        titleRows.take(6).forEach { println("PAT   title ${it.frame} ${it.values}") }
        titleRows.takeLast(3).forEach { println("PAT   title末 ${it.frame} ${it.values}") }
        hostRows.take(6).forEach { println("PAT   host ${it.frame} ${it.values}") }
        println("PAT 进入后 opened=${v.openedDetail?.type}/${v.openedDetail?.id} playerOpen=${v.playerOpen}")
        println("PAT 进入后 Player锚=${v.artistNameAnchor(name, com.shiyin.music.ui.ArtistRole.Player)} " +
            "Hero锚=${v.artistNameAnchor(name, com.shiyin.music.ui.ArtistRole.Hero)}")
        rec.frames.forEach { it.recycle() }; rec.frames.clear()
        rule.mainClock.autoAdvance = true

        // ── 第二轮：歌手页返回专辑页 → 再次从播放页点歌手名（用户报"不再有过渡"的路径）──
        // 用户 2026-12-06 补充的真实路径：
        //   1. 任一入口 → 播放页
        //   2. 播放页 → 歌手页
        //   3. 在歌手页**再次拉起播放页**
        //   4. 点播放页里的歌手名 → 再次进歌手页（这一步没有飞行动画）
        // 注意：第 3 步是从歌手页上直接打开播放页（不是先返回专辑页再开）。
        var waitLand = 0
        while (waitLand < 240 && (v.detailBusy || Flight.t < 1f)) {
            rule.mainClock.advanceTimeByFrame(); waitLand++
        }
        // 第 3 步：歌手页在下层，直接拉起播放页。
        rule.runOnUiThread { v.play(tid); v.playerOpen = true }
        var w2 = 0
        while (w2 < 300 && (v.artistNameAnchor(name, com.shiyin.music.ui.ArtistRole.Player) == null ||
                v.playerCoverRectScreen == null)
        ) {
            rule.mainClock.advanceTimeByFrame(); w2++
        }
        println(
            "PAT 第二轮 歌手页上拉播放页 等${w2}帧 opened=${v.openedDetail?.type}/${v.openedDetail?.id} " +
                "Player锚=${v.artistNameAnchor(name, com.shiyin.music.ui.ArtistRole.Player)} " +
                "Hero锚=${v.artistNameAnchor(name, com.shiyin.music.ui.ArtistRole.Hero)}",
        )

        // 2026-12-06 修正：拉起播放页后等它自己的 slide 落定（progress 到 1），
        // 否则 goArtistOf 发生在欢迎/关闭动画途中，与用户路径不符。
        // 展开完成的判据：播放页组合里没有暴露 slide，改看"会话稳定"——迷你端点击后
        // 固定推进 30 帧（≈500ms，覆盖 400ms 展开），期间不读任何会卡 idle 的状态。
        repeat(30) { rule.mainClock.advanceTimeByFrame() }
        println("PAT 第二轮 播放页展开后推进30帧 playerOpen=${v.playerOpen} detail=${v.openedDetail?.type} busy=${v.detailBusy}")

        val rec2 = MotionRecorder(rule, out, "PAT2", mainView = { rule.activity.window.decorView })
        rec2.begin()
        rec2.step(3)
        val srcRect2 = v.playerCoverRectScreen
        rule.runOnUiThread { v.goArtistOf(tid, srcRect2) }
        var n2 = 0
        while (n2 < 200 && (v.detailBusy || Flight.t < 1f ||
                v.openedDetail?.type != DetailType.Artist)
        ) {
            rec2.step(1); n2++
        }
        rec2.step(8)
        rec2.end()
        val t2 = rec2.series("text:title")
        val h2 = rec2.series("host:titleFlyer")
        println("PAT 第二轮 进入：${n2}帧 text:title样本=${t2.size}")
        t2.take(6).forEach { println("PAT2  title ${it.frame} ${it.values}") }
        h2.take(8).forEach { println("PAT2  host ${it.frame} ${it.values}") }
        println("PAT 第二轮 进入后 opened=${v.openedDetail?.type}/${v.openedDetail?.id} detailBehind=${v.detailBehind?.flightKey} stackBelow=${v.detailStackBelow?.flightKey} busy=${v.detailBusy}")
        rec2.frames.forEach { it.recycle() }; rec2.frames.clear()
        rule.mainClock.autoAdvance = true
    }
}
