package com.shiyin.music.anim

import android.Manifest
import android.graphics.Bitmap
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.ViewModelProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import com.shiyin.music.MainActivity
import com.shiyin.music.MainViewModel
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * 2026-12-09 用户：播放页 → 点封面 → 专辑页，「过渡动画**一开始**就闪一下奶白」。
 *
 * 根因（代码）：飞行体原先只由详情宿主绘制，宿主在舞台里、位于播放页(z=20)之下。
 * 点封面后 sheet 先把大封面藏掉（alpha=0 → 封面位露出 PlayerScreen 自己的奶白底），
 * 飞行体却被整页奶油盖住看不见；等 sheet 按飞行时钟淡完（≈250ms），飞行体已经飞到
 * 半路 —— 观感就是「先闪一下奶白，封面再凭空出现在途中」。
 *
 * 判据（确定帧，MotionRecorder）：
 *  · 正控：点击前播放页必须已经布局封面（playerCoverRectScreen 已上报）；
 *  · 点击后 10 帧（≈160ms）内：全屏奶油占比不得接近整屏（闪白，基线上限 0.90）。
 */
@RunWith(AndroidJUnit4::class)
class PlayerToAlbumStartFlashTest {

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
        rule.waitForIdle()
        return v
    }

    private data class Fr(val f: Int, val cream: Int, val magenta: Int, val total: Int) {
        val creamR: Float get() = cream.toFloat() / total
        val magentaR: Float get() = magenta.toFloat() / total
    }

    private fun stat(f: Int, b: Bitmap): Fr {
        val w = b.width; val h = b.height
        val px = IntArray(w * h)
        b.getPixels(px, 0, w, 0, 0, w, h)
        var cream = 0; var magenta = 0; var total = 0
        var y = 0
        while (y < h) {
            var x = 0
            while (x < w) {
                val p = px[y * w + x]
                val r = p shr 16 and 0xFF; val g = p shr 8 and 0xFF; val bl = p and 0xFF
                if (kotlin.math.abs(r - 245) <= 18 && kotlin.math.abs(g - 234) <= 18 &&
                    kotlin.math.abs(bl - 216) <= 18
                ) cream++
                if (r > 180 && g < 140 && bl > 180) magenta++
                total++
                x += 3
            }
            y += 3
        }
        return Fr(f, cream, magenta, total)
    }

    private fun dumpSimple(tag: String, r: Fr, mark: Boolean) {
        println(
            "STARTFLASH %s f=%02d cream=%.3f magenta=%.3f%s".format(
                tag, r.f, r.creamR, r.magentaR, if (mark) "  <<<" else "",
            ),
        )
    }

    @Test
    fun 播放页点封面进入专辑_过渡一开始封面位不得先露底色() {
        val v = boot()
        val marker = Fixtures.seed(ctx, v)
        rule.waitForIdle()
        val track = v.tracksRaw.firstOrNull {
            com.shiyin.music.data.albumKeyOf(it.album, it.artist, it.albumId) == marker.albumKey
        }
        assertTrue("夹具专辑没有曲目", track != null)
        track!!

        // 1) 复刻用户路径：从音乐库直接播放一首带封面的歌、展开播放页（**不**先打开专辑详情，
        //    否则点封面走的是「反向飞回已开详情」路径，不是用户报障的「前向打开专辑」路径）。
        rule.runOnUiThread {
            v.libChip = "albums"; v.tab = com.shiyin.music.Tab.Library
        }
        rule.waitForIdle()
        rule.runOnUiThread { v.play(track.id); v.playerOpen = true }
        val rec = MotionRecorder(rule, out, "SF", mainView = { rule.activity.window.decorView })
        rec.begin()
        var w = 0
        while (w < 300 && v.playerCoverRectScreen == null) {
            rec.step(1); w++
        }
        println(
            "STARTFLASH 展开 playerOpen=${v.playerOpen} currentId=${v.player.currentId} " +
                "coverRect=${v.playerCoverRectScreen} frames=$w track=${track.id} album=${track.album} " +
                "opened=${v.openedDetail?.flightKey}",
        )
        rec.step(6)
        val clickFrame = rec.frames.size
        // 正控：点击前播放页封面必须已经布局并上报。
        assertTrue(
            "播放页封面没有布局：playerOpen=${v.playerOpen} currentId=${v.player.currentId}",
            v.playerCoverRectScreen != null,
        )
        val base = stat(clickFrame - 1, rec.frames[clickFrame - 1])
        println("STARTFLASH baseline cream=%.3f magenta=%.3f".format(base.creamR, base.magentaR))

        rule.runOnUiThread { v.startPlayerCoverFlight(track.id, marker.albumKey) }
        var n = 0
        while (n < 120 && (v.detailBusy || com.shiyin.music.ui.Flight.t < 1f)) {
            rec.step(1); n++
        }
        rec.step(10)
        rec.end()

        val rows = rec.frames.mapIndexed { i, b -> stat(i, b) }
        rows.forEach { dumpSimple("SF", it, it.f >= clickFrame && it.f <= clickFrame + 10) }
        val window = rows.filter { it.f in clickFrame..(clickFrame + 10) }
        assertTrue("没有录到点击后的帧", window.isNotEmpty())
        val maxCream = window.maxOf { it.creamR }
        val minMagenta = window.minOf { it.magentaR }
        println(
            "STARTFLASH 点击帧=$clickFrame 窗内 maxCream=%.3f minMagenta=%.3f".format(
                maxCream, minMagenta,
            ),
        )
        assertTrue(
            "闪白：点击后 10 帧内全屏奶油占比冲到 %.1f%%（基线 %.1f%%）".format(
                maxCream * 100, base.creamR * 100,
            ),
            maxCream < 0.90f,
        )
        rec.frames.forEach { it.recycle() }
        rec.frames.clear()
    }
}
