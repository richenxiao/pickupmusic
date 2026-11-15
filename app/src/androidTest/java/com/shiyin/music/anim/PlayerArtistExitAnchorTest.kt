package com.shiyin.music.anim

import android.Manifest
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.ViewModelProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import com.shiyin.music.MainActivity
import com.shiyin.music.MainViewModel
import com.shiyin.music.Tab
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import kotlin.math.abs

/**
 * 2026-11-15 播放页 → 歌手页 → 返回：名字没有落点（退出锚点绑在已收起的播放页上）。
 *
 * 判据（逐帧探针）：
 *  1. 播放页是从专辑页展开的（专辑页在下方）：返回时名字必须落到**专辑页上该歌手的名字**；
 *  2. 播放页是从 tab 展开的（下方没有专辑页）：返回**不飞**（无 text:title 样本），整层淡出。
 */
@RunWith(AndroidJUnit4::class)
class PlayerArtistExitAnchorTest {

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

    private fun stepUntil(rec: MotionRecorder, cap: Int, done: () -> Boolean): Int {
        var n = 0
        while (n < cap && !done()) { rec.step(1); n++ }
        return n
    }

    private fun settle(v: MainViewModel, cap: Int = 180) {
        var n = 0
        while (n < cap && (v.detailBusy || com.shiyin.music.ui.Flight.t < 1f)) {
            rule.mainClock.advanceTimeByFrame(); n++
        }
        rule.waitForIdle()
    }

    @Test
    fun playerFromAlbum_exitLandsOnAlbumArtistName() {
        val v = boot()
        val m = Fixtures.seed(ctx, v)
        // 曲目必须取自**夹具专辑本身**：专辑页上要出现的就是这位歌手的名字，
// 否则拿别的专辑的歌手名去查锚点必然为 null（实测踩过：names=[Dirty Moss]，
// 测试却查 未知艺术家）。
        val albumTracks = v.albumOrder(m.albumKey)
        val label = v.albumArtistLabel(albumTracks)
        val albumNames = v.albumArtistSet(albumTracks).filter { it.isNotBlank() && label.contains(it) }
        val candidate = albumTracks.firstOrNull { t ->
            com.shiyin.music.data.MediaScanner.splitArtists(v.trackById(t.id)?.artist ?: "")
                .singleOrNull()?.let { it in albumNames } == true
        }
        if (candidate == null) {
            println("PEA 红：夹具专辑里没有单歌手曲目（names=$albumNames label=$label）"); return
        }
        val tid = candidate.id
        val name = com.shiyin.music.data.MediaScanner
            .splitArtists(v.trackById(tid)?.artist ?: "").singleOrNull()!!

        // 专辑页在下方（播放页从专辑页展开的常见路径）。
        rule.runOnUiThread {
            v.libChip = "albums"
            v.tab = Tab.Library
            v.openLibraryAlbumDetail(
                m.albumKey, com.shiyin.music.ui.libFlightKey("album:${m.albumKey}"),
            )
        }
        rule.waitUntil(30_000) {
            v.openedDetail?.type == com.shiyin.music.ui.DetailType.Album && !v.detailBusy
        }
        rule.waitForIdle()
        val albumAnchor = v.artistNameAnchor(name, com.shiyin.music.ui.ArtistRole.Album)
        println("PEA 专辑页名字锚=$albumAnchor（在下方=${v.openedDetail?.id}）")
        println(
            "PEA 诊断 name=$name names=${v.albumArtistSet(v.albumOrder(m.albumKey))} " +
                "label=${v.albumArtistLabel(v.albumOrder(m.albumKey))} keys=${v.artistNameAnchors.keys}",
        )
        if (albumAnchor == null) { println("PEA 红：专辑页没登记 $name 的名字锚点"); return }

        rule.runOnUiThread {
            v.play(tid)
            v.playerOpen = true
        }
        var waitPlayer = 0
        while (waitPlayer < 120 && v.artistNameAnchor(name, com.shiyin.music.ui.ArtistRole.Player) == null) {
            rule.mainClock.advanceTimeByFrame(); waitPlayer++
        }
        val playerAnchor = v.artistNameAnchor(name, com.shiyin.music.ui.ArtistRole.Player)
        println("PEA 播放页名字锚=$playerAnchor（等 $waitPlayer 帧）")
        if (playerAnchor == null) { println("PEA 红：播放页没登记名字锚点"); return }
        val srcRect = v.playerCoverRectScreen ?: Rect(48f, 252f, 672f, 876f)

        rule.runOnUiThread { v.goArtistOf(tid, srcRect) }
        settle(v)
        println("PEA 进入歌手页 opened=${v.openedDetail?.type}/${v.openedDetail?.id} playerOpen=${v.playerOpen}")
        // 播放页已收起：它的锚点必须被注销（否则退出会飞向陈旧坐标）。
        val playerAnchorAfter = v.artistNameAnchor(name, com.shiyin.music.ui.ArtistRole.Player)
        println("PEA 收起后播放页锚点=$playerAnchorAfter")
        if (playerAnchorAfter != null) println("PEA 红：播放页已离开组合，名字锚点仍未注销")

        val heroAnchorBeforeExit = v.artistNameAnchor(name, com.shiyin.music.ui.ArtistRole.Hero)
        println("PEA 退出前 hero 锚=$heroAnchorBeforeExit")
        val rec = MotionRecorder(rule, out, "PEA", mainView = { rule.activity.window.decorView })
        rec.begin()
        rec.step(2)
        val base = rec.frames.size
        rule.runOnUiThread { v.requestCloseDetail() }
        rec.step(2)
        val steps = stepUntil(rec, 140) {
            !v.detailBusy && com.shiyin.music.ui.Flight.t >= 1f &&
                v.openedDetail?.type == com.shiyin.music.ui.DetailType.Album
        }
        rec.step(6)
        val exitRows = rec.series("text:title").filter { it.frame >= base }
        val last = exitRows.lastOrNull()
        println("PEA 返回 用 $steps 帧 飞行样本=${exitRows.size} 末帧=$last")
        var red = false
        if (exitRows.isEmpty()) {
            println("PEA 红：返回没有飞行样本（应落到专辑页名字上）"); red = true
        } else {
            // 飞行体 x/y 是宿主坐标：用 p≈1 的首帧（= hero 锚）反推原点，
            // 再把 p≈0 末帧的 sx0/sy0（源锚，宿主坐标）换回 root 坐标比对。
            val first = exitRows.first()
            val lx0 = first.values["x"] ?: 0f
            val ly0 = first.values["y"] ?: 0f
            val lastRow = last!!
            val originX = (heroAnchorBeforeExit?.rect?.left ?: 0f) - lx0
            val originY = (heroAnchorBeforeExit?.rect?.top ?: 0f) - ly0
            val sx0 = (lastRow.values["sx0"] ?: Float.NaN) + originX
            val sy0 = (lastRow.values["sy0"] ?: Float.NaN) + originY
            println(
                "PEA 末帧 p=${lastRow.values["p"]} 落点root=($sx0,$sy0) " +
                    "专辑名字锚=${albumAnchor.rect.left},${albumAnchor.rect.top} origin=($originX,$originY)",
            )
            val d = if (sx0.isNaN()) -1f else
                abs(sx0 - albumAnchor.rect.left) + abs(sy0 - albumAnchor.rect.top)
            println("PEA 末帧源矩形与专辑名字锚偏差=$d")
            if (d < 0f || d > 6f) { println("PEA 红：退出落点不是专辑页上该歌手的名字（偏差=$d）"); red = true }
            val heroAfter = v.artistNameAnchor(name, com.shiyin.music.ui.ArtistRole.Hero)
            if (heroAfter != null) println("PEA 注意：返回后 hero 锚仍在（$heroAfter）")
        }
        println("PEA 结论=${if (red) "红" else "绿"}")
        rec.end(); rec.frames.forEach { it.recycle() }; rec.frames.clear()
        rule.mainClock.autoAdvance = true
    }

    @Test
    fun playerFromTab_exitDoesNotFly() {
        val v = boot()
        Fixtures.seed(ctx, v)
        val tid = v.tracksRaw.firstOrNull {
            com.shiyin.music.data.MediaScanner.splitArtists(it.artist).size == 1
        }?.id ?: run { println("PEA 红：没有单歌手曲目"); return }
        val track = v.trackById(tid) ?: return
        val name = com.shiyin.music.data.MediaScanner.splitArtists(track.artist).first()
        // 确保下方没有详情页。
        rule.runOnUiThread {
            v.requestCloseDetail()
            v.tab = Tab.Home
        }
        runCatching { rule.waitUntil(15_000) { v.openedDetail == null && !v.detailBusy } }
        rule.runOnUiThread {
            v.play(tid)
            v.playerOpen = true
        }
        var w = 0
        while (w < 120 && v.artistNameAnchor(name, com.shiyin.music.ui.ArtistRole.Player) == null) {
            rule.mainClock.advanceTimeByFrame(); w++
        }
        println("PEA 播放页锚（tab 入口）=${v.artistNameAnchor(name, com.shiyin.music.ui.ArtistRole.Player)}")
        val srcRect = v.playerCoverRectScreen ?: Rect(48f, 252f, 672f, 876f)
        rule.runOnUiThread { v.goArtistOf(tid, srcRect) }
        settle(v)
        println("PEA(tab) 进入 opened=${v.openedDetail?.type}/${v.openedDetail?.id} playerOpen=${v.playerOpen}")

        val rec = MotionRecorder(rule, out, "PEA2", mainView = { rule.activity.window.decorView })
        rec.begin()
        rec.step(2)
        val base = rec.frames.size
        rule.runOnUiThread { v.requestCloseDetail() }
        rec.step(2)
        val steps = stepUntil(rec, 140) { !v.detailBusy && com.shiyin.music.ui.Flight.t >= 1f }
        rec.step(6)
        val exitRows = rec.series("text:title").filter { it.frame >= base }
        println("PEA(tab) 返回 用 $steps 帧 飞行样本=${exitRows.size} 首=${exitRows.firstOrNull()?.values} ")
        var red = false
        if (exitRows.isNotEmpty()) {
            println("PEA(tab) 红：下方没有页面却仍飞名字（落点无主）"); red = true
        }
        println("PEA(tab) 结论=${if (red) "红" else "绿"}")
        rec.end(); rec.frames.forEach { it.recycle() }; rec.frames.clear()
        rule.mainClock.autoAdvance = true
    }
}