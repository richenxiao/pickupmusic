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
 * 2026-12-06 用户报障：迷你播放器 ↔ 播放页 → 播放页 → 专辑 → 再点迷你播放器（重开）。
 *
 * 两份证据：
 *  · 播放页→专辑的飞行期间播放页整层 alpha（sheetFade 曲线，应连续下降而不是一帧缺失）；
 *  · 重开播放页首帧 slide（应=1 收起态，而不是 0 完成态）。
 */
@RunWith(AndroidJUnit4::class)
class MiniPlayerToAlbumAndReopenProbeTest {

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
    fun fromPlayerTapReopenFromMini() {
        val v = boot()
        val m = Fixtures.seed(ctx, v)
        val tid = m.trackIds.first()
        val track = v.trackById(tid) ?: return
        val key = com.shiyin.music.data.albumKeyOf(track.album, track.artist, track.albumId)

        // 1) 音乐库专辑页 → 展开播放页
        rule.runOnUiThread {
            v.libChip = "albums"; v.tab = Tab.Library
            v.openLibraryAlbumDetail(key, com.shiyin.music.ui.libFlightKey("album:$key"))
        }
        rule.waitUntil(30_000) { v.openedDetail?.type == DetailType.Album && !v.detailBusy }
        runCatching { rule.waitForIdle() }

        rule.runOnUiThread { v.play(tid); v.playerOpen = true }
        repeat(60) { rule.mainClock.advanceTimeByFrame() }
        println("MPA 首次展开 playerOpen=${v.playerOpen} coverRect=${v.playerCoverRectScreen}")

        // 2) 播放页 → 专辑（逐帧录：检查飞行期间 sheet 是否出现 alpha 缺失帧）
        val rec = MotionRecorder(rule, out, "MPA", mainView = { rule.activity.window.decorView })
        rec.begin()
        rec.step(3)
        rule.runOnUiThread { v.startPlayerCoverFlight(tid, key) }
        var w = 0
        while (w < 240 && (v.playerOpen || com.shiyin.music.ui.Flight.t < 1f)) {
            rec.step(1); w++
        }
        rec.step(20)
        rec.end()

        val rows = rec.rows.filter { it.key == "player:overlay" }.associate { it.frame to it.values }
        val present = rec.series("player:overlay").map { it.frame }.sorted()
        val expected = (present.firstOrNull() ?: 0)..(present.lastOrNull() ?: 0)
        val missing = expected.filter { it !in present }
        println("MPA 飞行帧范围=${expected.first}..${expected.last} 有player:overlay样本=${present.size} 缺失帧=$missing")
        present.take(14).forEach { f -> println("MPA  overlay f=$f ${rows[f]}") }
        rec.frames.forEach { it.recycle() }; rec.frames.clear()

        // 3) 等关闭收尾
        repeat(160) { rule.mainClock.advanceTimeByFrame() }
        println("MPA 进入专辑后 playerOpen=${v.playerOpen} opened=${v.openedDetail?.type} coverHidden=${v.playerCoverHidden} fading=${v.playerFlightFading}")

        // 4) 再点迷你播放器（重开）——首帧 slide 必须是 1（收起），否则就是完成态虚影
        val rec2 = MotionRecorder(rule, out, "MPR", mainView = { rule.activity.window.decorView })
        rec2.begin()
        rule.runOnUiThread { v.playerOpen = true }
        repeat(30) { rec2.step(1) }
        rec2.end()
        val ov = rec2.series("player:overlay")
        println("MPR 重开 overlay样本=${ov.size}")
        ov.take(8).forEach { println("MPR  overlay ${it.frame} ${it.values}") }
        println("MPR 结论 slide0=${ov.firstOrNull()?.values?.get("slide")} slide1=${ov.getOrNull(1)?.values?.get("slide")}")
        rec2.frames.forEach { it.recycle() }; rec2.frames.clear()
        rule.mainClock.autoAdvance = true
    }
}
