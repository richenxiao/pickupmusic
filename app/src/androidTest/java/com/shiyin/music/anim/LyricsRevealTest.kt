package com.shiyin.music.anim

import android.Manifest
import android.graphics.Bitmap
import android.os.SystemClock
import android.view.InputDevice
import android.view.MotionEvent
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.ViewModelProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import com.shiyin.music.LyState
import com.shiyin.music.MainActivity
import com.shiyin.music.MainViewModel
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * 歌词卡片「识别中 → 已有歌词」入场动画的逐帧录制。
 *
 * 为什么不用 anim 包里的 [MotionRecorder]:
 *  1. 播放页活在 ModalBottomSheet 的**独立窗口**里,MotionRecorder 只画调用方给的那一个
 *     View(不给就 onRoot(),而这里有两个 root 会抛)。这里用 `uiAutomation.takeScreenshot()`
 *     抓整屏,两个窗口都在内。
 *  2. 播放页有**持续重组的源**(位置/进度每帧刷新),`waitForIdle` 永远等不到空闲
 *     (ComposeNotIdleException)。所以本测试在播放页打开之后完全不碰语义树/等待类 API:
 *     滚动用 `uiAutomation.injectInputEvent` 直接注入手势,状态只在 VM 上读。
 *
 * 时钟:mainClock.autoAdvance=false,每步 advanceTimeByFrame()。
 *
 * 输出:files/animshots/LR_NNN.png + LR_state.txt(每帧 token/lyState/行数/卡片 bounds,
 * 卡片高度曲线就是 cardH)。
 */
@RunWith(AndroidJUnit4::class)
class LyricsRevealTest {

    @get:Rule(order = 0)
    val permission: GrantPermissionRule = GrantPermissionRule.grant(Manifest.permission.READ_MEDIA_AUDIO)

    @get:Rule(order = 1)
    val rule = createAndroidComposeRule<MainActivity>()

    private val ctx get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val out get() = File(ctx.getExternalFilesDir(null), "animshots").apply { mkdirs() }

    /** 10 行歌词 —— 首屏可见 5 行(错开序号 0..8 内),其余不播。 */
    private val lrc = (1..10).joinToString("\n") {
        "[00:%02d.00]REVEAL %02d".format((it - 1) * 2, it)
    }

    @Test
    fun revealTransitionFrames() {
        val v = ViewModelProvider(rule.activity)[MainViewModel::class.java]
        rule.runOnUiThread {
            v.finishScan()
            if (!v.hasMediaPermission) v.onPermissionGranted()
        }
        rule.waitForIdle()
        rule.waitUntil(60_000) { v.tracksRaw.isNotEmpty() }
        val track = v.tracksRaw.firstOrNull { it.albumId > 0 } ?: v.tracksRaw.first()

        rule.runOnUiThread { v.play(track.id); v.playerOpen = true }
        // 播放页有持续重组源(位置/进度每帧刷新):waitForIdle 永不空闲,而且
        // mainClock.advanceTimeBy(ms) 会等空闲 → 挂死。全程改成手动逐帧推。
        rule.mainClock.autoAdvance = false
        pump(60)
        val deadline = System.currentTimeMillis() + 30_000
        while (System.currentTimeMillis() < deadline && v.lyState == LyState.Searching) {
            pump(20); Thread.sleep(100)
        }
        rule.runOnUiThread { v.deleteLyrics() }
        pump(20)

        // 歌词卡片在播放页最底部,先滚进视野(系统级注入手势,整屏坐标 720x1600)。
        var t = 0
        while (t < 8 && (v.lyricsCardBounds?.height ?: 0f) < 300f) {
            injectSwipeUp(x = 360f, fromY = 1300f, toY = 350f)
            pump(40)
            println("REVEAL swipe#$t bounds=${v.lyricsCardBounds}")
            t++
        }
        println("REVEAL setup: lyState=${v.lyState} cur=${v.currentLyrics?.mediaId} bounds=${v.lyricsCardBounds}")

        // 冻结播放位置:截图每帧要 ~100ms 真实时间,不冻结的话这首歌会真的往前唱,
        // activeI 推进 → 列表跟着滚,逐行入场的"第 i 行"就没法按帧对齐了。
        rule.runOnUiThread {
            v.player.seekToMs(0)
            if (v.player.isPlaying) v.player.toggle()
        }
        pump(10)
        rule.runOnUiThread { if (v.player.isPlaying) v.player.toggle() }
        pump(10)
        println("REVEAL freeze: playing=${v.player.isPlaying}")

        val state = StringBuilder()
        val rec = ScreenRecorder(rule, out, "LR")
        rec.begin()
        rec.step(4) { f, _ -> state.append(line(v, f)) }
        // ① 进入「识别中」—— 卡片显示转圈。
        rule.runOnUiThread { v.lyState = LyState.Searching }
        rec.step(5) { f, _ -> state.append(line(v, f)) }
        // ② 同一时刻拿到歌词 = 那一次「识别中→已有歌词」转变。importLrcContent 在赋歌词
        //    之后才把 lyState 置 Idle,所以赋歌词那一刻 lyState 仍是我刚设的 Searching,
        //    命中口径。(currentLyrics 的 setter 是 private,这是唯一可用的外部入口。)
        rule.runOnUiThread { v.importLrcContent("reveal_test.lrc", lrc, track.id) }
        rec.step(46) { f, _ -> state.append(line(v, f)) }
        rec.end()

        File(out, "LR_state.txt").writeText(state.toString())
        println("REVEAL done frames=${rec.frames.size} token=${v.lyricsRevealToken} dir=${out.absolutePath}")
    }

    private fun line(v: MainViewModel, f: Int): String {
        val b = v.lyricsCardBounds
        return "$f token=${v.lyricsRevealToken} lyState=${v.lyState} " +
            "lines=${v.currentLyrics?.parsed?.lines?.size ?: 0} " +
            "top=${b?.top ?: -1f} bottom=${b?.bottom ?: -1f} h=${b?.height ?: -1f}\n"
    }

    /** 手动推进 n 帧(不等待空闲——播放页永远不会空闲)。 */
    private fun pump(n: Int) {
        repeat(n) { rule.mainClock.advanceTimeByFrame() }
    }

    /** 整屏坐标注入一次上滑(系统级注入,不受"播放页是独立窗口"影响)。 */
    private fun injectSwipeUp(x: Float, fromY: Float, toY: Float, steps: Int = 20, stepMs: Long = 16) {
        val inst = InstrumentationRegistry.getInstrumentation()
        val t0 = SystemClock.uptimeMillis()
        fun send(action: Int, y: Float, t: Long) {
            val ev = MotionEvent.obtain(t0, t, action, x, y, 0)
            ev.source = InputDevice.SOURCE_TOUCHSCREEN
            inst.uiAutomation.injectInputEvent(ev, true)
            ev.recycle()
            Thread.sleep(stepMs)
        }
        send(MotionEvent.ACTION_DOWN, fromY, t0)
        var t = t0
        for (i in 1..steps) {
            t += stepMs
            send(MotionEvent.ACTION_MOVE, fromY + (toY - fromY) * i / steps, t)
        }
        t += stepMs
        send(MotionEvent.ACTION_UP, toY, t)
    }
}

/** 整屏逐帧截图器(冻结 mainClock;每步抓一帧整屏)。 */
private class ScreenRecorder(
    private val rule: AndroidComposeTestRule<*, *>,
    private val outDir: File,
    private val tag: String,
) {
    val frames = ArrayList<Bitmap>()

    fun begin() {
        rule.mainClock.autoAdvance = false
    }

    fun step(n: Int, onFrame: ((Int, Bitmap) -> Unit)? = null) {
        repeat(n) {
            val f = frames.size
            rule.mainClock.advanceTimeByFrame()
            val bmp = InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()
            frames += bmp
            File(outDir, "%s_%03d.png".format(tag, f)).outputStream().use {
                bmp.compress(Bitmap.CompressFormat.PNG, 100, it)
            }
            onFrame?.invoke(f, bmp)
        }
    }

    fun end() {
        rule.mainClock.autoAdvance = true
    }
}
