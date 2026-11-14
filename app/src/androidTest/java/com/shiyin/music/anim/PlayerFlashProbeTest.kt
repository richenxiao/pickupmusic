package com.shiyin.music.anim

import android.graphics.Bitmap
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
import java.io.FileOutputStream

import android.Manifest

/**
 * 2026-11-15 播放页 → 专辑：合成屏逐帧取证。
 *
 * 播放页是**独立窗口**，主窗口 decorView 截不到；`adb screenrecord` / emulator 录制在
 * 本机模拟器上都只写出一帧静止画面（实测三次，帧间 diff 恒为 0）。这里改用
 * `uiAutomation.takeScreenshot()`（合成后的整屏，含所有窗口）+ **真实时钟**
 *（`mainClock.autoAdvance` 保持默认 true）从测试线程连续抓帧，主线程照常跑动画。
 */
@RunWith(AndroidJUnit4::class)
class PlayerFlashProbeTest {

    @get:Rule(order = 0)
    val permission: GrantPermissionRule = GrantPermissionRule.grant(Manifest.permission.READ_MEDIA_AUDIO)

    @get:Rule(order = 1)
    val rule = createAndroidComposeRule<MainActivity>()

    private val inst get() = InstrumentationRegistry.getInstrumentation()
    private val ctx get() = inst.targetContext
    private val out get() = File(ctx.getExternalFilesDir(null), "animshots").apply { mkdirs() }

    @Test
    fun playerAlbumComposedFrames() {
        val v = ViewModelProvider(rule.activity)[MainViewModel::class.java]
        rule.runOnUiThread {
            v.finishScan()
            if (!v.hasMediaPermission) v.onPermissionGranted()
        }
        rule.waitForIdle()
        rule.waitUntil(60_000) { v.tracksRaw.isNotEmpty() }
        val m = Fixtures.seed(ctx, v)
        rule.runOnUiThread { v.setThemeMode("light") }
        runCatching { rule.waitUntil(10_000) { !v.darkTheme } }
        rule.runOnUiThread { v.tab = Tab.Home }
        rule.waitForIdle()
        // 上一个真实 UI 会话可能把专辑详情留在恢复栈里；reverse-to-existing 会走另一条分支，
        // 不是本轮要验的"新开专辑"闪白路径。先清干净。
        rule.runOnUiThread { v.requestCloseDetail() }
        for (i in 1..120) {
            rule.mainClock.advanceTimeByFrame()
            if (v.openedDetail == null && !v.detailBusy) break
            Thread.sleep(10)
        }
        println("PROBE[playerFlash] preState opened=${v.openedDetail} busy=${v.detailBusy}")

        // 夹具曲目没有内嵌封面（art==null 的占位分支不可点，manualBmp 也为空 → FALLBACK）。
        // 闪白路径必须走真实有封面的曲目：取媒体库里第一条带专辑的曲目。
        // 必须挑**真的有内嵌封面**的曲目：没有封面的曲目 art==null（占位分支不可点、
        // manualBmp 也为空 → FALLBACK），闪白路径根本不会启动。
        val withArt = v.tracksRaw.filter { it.albumId > 0 }.mapNotNull { t ->
            val bmp = runCatching {
                kotlinx.coroutines.runBlocking { com.shiyin.music.ui.components.ArtCache.load(ctx, t, 256) }
            }.getOrNull()
            if (bmp != null) t else null
        }
        println("PROBE[playerFlash] tracksWithArt=${withArt.map { "${it.id}:${it.title}" }}")
        val trackId = withArt.firstOrNull()?.id ?: m.trackIds.first()
        rule.runOnUiThread { v.play(trackId) }
        rule.waitForIdle()
        // 用注入点击打开 sheet（真实入口），不要直接置 playerOpen —— 后者在组合首帧就为 true，
        // sheet 的 show() 可能拿不到可见帧，Rect 会停在屏幕外 (y=1852)。
        fun rawClick(x: Float, y: Float) {
            val down = android.view.MotionEvent.obtain(0L, 0L, android.view.MotionEvent.ACTION_DOWN, x, y, 0)
            val up = android.view.MotionEvent.obtain(0L, 1L, android.view.MotionEvent.ACTION_UP, x, y, 0)
            rule.runOnUiThread {
                rule.activity.window.decorView.dispatchTouchEvent(down)
                rule.activity.window.decorView.dispatchTouchEvent(up)
            }
            down.recycle(); up.recycle()
        }
        rawClick(250f, 1298f)
        // sheet 打开后组合里有无穷动画（波形等），waitForIdle/waitUntil 都会卡在 idle 上 ——
        // 之前几条用例报 "playerCoverRectScreen == null" 就是这个原因。改成手动逐帧推进。
        var rect = false
        for (i in 1..400) {
            rule.mainClock.advanceTimeByFrame()
            if (v.playerCoverRectScreen != null) { rect = true; break }
            Thread.sleep(25)
        }
        println("PROBE[playerFlash] sheetComposed=$rect rect=${v.playerCoverRectScreen}")
        if (!rect) return

        val track = v.trackById(trackId) ?: return
        println("PROBE[playerFlash] track=$trackId albumId=${track.albumId} album=${track.album} artist=${track.artist}")
        println("PROBE[playerFlash] cached=${com.shiyin.music.ui.components.ArtCache.getCachedAnySize(track)}")
        println("PROBE[playerFlash] load=${runCatching { kotlinx.coroutines.runBlocking { com.shiyin.music.ui.components.ArtCache.load(ctx, track, 1024) } }.getOrNull()}")
        val key = com.shiyin.music.data.albumKeyOf(track.album, track.artist, track.albumId)
        val dir = File(out, "playerFlash").apply { mkdirs() }
        dir.listFiles()?.forEach { it.delete() }

        fun shot(i: Int, ts: Long) {
            val bmp = runCatching { inst.uiAutomation.takeScreenshot() }.getOrNull() ?: return
            runCatching {
                FileOutputStream(File(dir, "pf_%03d_%04d.png".format(i, ts)))
                    .use { bmp.compress(Bitmap.CompressFormat.PNG, 90, it) }
            }
            bmp.recycle()
        }

        shot(0, 0)
        rule.runOnUiThread { v.startPlayerCoverFlight(trackId, key) }
        val log = StringBuilder()
        for (i in 1..45) {
            rule.mainClock.advanceTimeByFrame()
            Thread.sleep(20)
            shot(i, i * 16L)
            log.append("%d open=%s hidden=%s fading=%s t=%.3f\n".format(
                i, v.playerOpen, v.playerCoverHidden, v.playerFlightFading,
                com.shiyin.music.ui.Flight.t,
            ))
        }
        File(dir, "state.txt").writeText(log.toString())
        println("PROBE[playerFlash] frames=45 dir=$dir")
        println("PROBE[playerFlash] final open=${v.playerOpen} hidden=${v.playerCoverHidden}")
    }
}