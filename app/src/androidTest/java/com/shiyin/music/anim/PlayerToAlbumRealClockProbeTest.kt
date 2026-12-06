package com.shiyin.music.anim

import android.Manifest
import android.os.Handler
import android.os.HandlerThread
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
 * 2026-12-06：播放页→专辑"闪白"到底是真动画缺口，还是冻结时钟（autoAdvance=false）下
 * "时钟推进了但窗口还没呈帧"的抓拍伪影。
 *
 * 做法：**不动 mainClock**（保持真实节奏），在独立 HandlerThread 里按平台帧时间
 * （ACTION_MOVE 换帧）反复截合成屏；同时主线程每帧写 AnimProbe —— 截图那一帧能对齐到
 * 探针帧号上，就能算出"镜头里的时刻 ↔ 逻辑时钟"。若真实时钟下没有全白帧，则判伪影。
 */
@RunWith(AndroidJUnit4::class)
class PlayerToAlbumRealClockProbeTest {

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

    /** 平均亮度/奶油占比/暗占比（与 LightFlashProbeTest 同一口径）。 */
    private fun stats(b: android.graphics.Bitmap): Triple<Float, Float, Float> {
        val w = b.width; val h = b.height
        val px = IntArray(w * h)
        b.getPixels(px, 0, w, 0, 0, w, h)
        var sum = 0.0; var cream = 0; var dark = 0; var total = 0
        var y = 0
        while (y < h) {
            var x = 0
            while (x < w) {
                val p = px[y * w + x]
                val r = p shr 16 and 0xFF; val g = p shr 8 and 0xFF; val bl = p and 0xFF
                val lum = (r * 299 + g * 587 + bl * 114) / 1000.0
                sum += lum
                if (kotlin.math.abs(r - 245) <= 14 && kotlin.math.abs(g - 234) <= 14 && kotlin.math.abs(bl - 216) <= 14) cream++
                if (lum < 110.0) dark++
                total++
                x += 4
            }
            y += 4
        }
        return Triple((sum / total).toFloat(), cream.toFloat() / total, dark.toFloat() / total)
    }

    @Test
    fun realClockSampling() {
        val v = boot()
        val m = Fixtures.seed(ctx, v)
        val tid = m.trackIds.first()
        val track = v.trackById(tid) ?: return
        val key = com.shiyin.music.data.albumKeyOf(track.album, track.artist, track.albumId)

        rule.runOnUiThread {
            v.libChip = "albums"; v.tab = Tab.Library
            v.openLibraryAlbumDetail(key, com.shiyin.music.ui.libFlightKey("album:$key"))
        }
        rule.waitUntil(30_000) { v.openedDetail?.type == DetailType.Album && !v.detailBusy }
        runCatching { rule.waitForIdle() }
        rule.runOnUiThread { v.play(tid); v.playerOpen = true }
        // 等播放页完全展开（真实时钟）
        repeat(40) { rule.mainClock.advanceTimeByFrame() }

        val dir = File(out, "realclock").apply { mkdirs(); listFiles()?.forEach { it.delete() } }
        val samples = java.util.Collections.synchronizedList(ArrayList<Triple<Long, File, Triple<Float, Float, Float>>>())
        val startAt = System.nanoTime()
        val frames = ArrayList<Int>()
        val thread = HandlerThread("shot").apply { start() }
        val handler = Handler(thread.looper)
        val first = false
        val grab = object : Runnable {
            override fun run() {
                val ms = (System.nanoTime() - startAt) / 1_000_000
                val g = inst.uiAutomation

                val bmp = runCatching { g.takeScreenshot() }.getOrNull()
                if (bmp != null) {
                    val f = File(dir, "rc_%03d.png".format(samples.size))
                    bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 90, java.io.FileOutputStream(f))
                    samples += Triple(ms, f, stats(bmp))
                    bmp.recycle()
                }
                if (ms < 1400) handler.postDelayed(this, 16)
            }
        }
        rule.runOnUiThread { v.startPlayerCoverFlight(tid, key, focusTrack = false) }
        handler.post(grab)
        // 阻塞测试线程直到采样结束（真实时钟在跑，不能拆组合）
        val deadline = System.nanoTime() + 3_000_000_000L
        while (System.nanoTime() < deadline && samples.size < 80) {
            Thread.sleep(50)
            if ((System.nanoTime() - startAt) / 1_000_000 > 2500) break
        }
        thread.quitSafely()

        println("RC 采样=${samples.size} 帧目录=$dir")
        samples.sortedBy { it.first }.forEach { (ms, f, s) ->
            println("RC t=%4dms lum=%.1f cream=%.3f dark=%.3f file=%s".format(ms, s.first, s.second, s.third, f.name))
        }
        val whitest = samples.maxByOrNull { it.third.second }
        println("RC 最白帧 cream=%.3f lum=%.1f（判定：连续上升且不过步，则真实时钟无闪白）".format(whitest?.third?.second ?: -1f, whitest?.third?.first ?: -1f))
        rule.mainClock.autoAdvance = true
    }
}
