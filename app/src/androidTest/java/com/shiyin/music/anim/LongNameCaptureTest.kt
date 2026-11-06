package com.shiyin.music.anim

import android.Manifest
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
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

/**
 * 长名专辑（A11 夹具）进入/退出的逐帧截图，供人工看动画（不出 GIF 断言）。
 * 输出：/sdcard/Android/data/<pkg>/files/animshots/LN_XXX.png
 *
 * 同时导出**两份同源数据**（第 0 节：像素 bbox 与飞行体 rect 必须能对上）：
 *  · LN_XXX.png —— 每帧 decorView 位图（像素证据）
 *  · LN_probe.txt —— 每帧的 flight:cover / 绘制计数 / Flight 时钟状态（探针证据）
 *  · LN_state.txt —— 每帧的档位（detailBusy / detailCoverHiddenKey / 源矩形）
 */
@RunWith(AndroidJUnit4::class)
class LongNameCaptureTest {

    @get:Rule(order = 0)
    val permission: GrantPermissionRule = GrantPermissionRule.grant(Manifest.permission.READ_MEDIA_AUDIO)

    @get:Rule(order = 1)
    val rule = createAndroidComposeRule<MainActivity>()

    private val ctx get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val out get() = File(ctx.getExternalFilesDir(null), "animshots").apply { mkdirs() }

    private fun rawClick(x: Float, y: Float) {
        val down = android.view.MotionEvent.obtain(0L, 0L, android.view.MotionEvent.ACTION_DOWN, x, y, 0)
        val up = android.view.MotionEvent.obtain(0L, 1L, android.view.MotionEvent.ACTION_UP, x, y, 0)
        rule.runOnUiThread {
            rule.activity.window.decorView.dispatchTouchEvent(down)
            rule.activity.window.decorView.dispatchTouchEvent(up)
        }
        down.recycle(); up.recycle()
    }

    @Test
    fun captureLongNameEnterExit() {
        val v = ViewModelProvider(rule.activity)[MainViewModel::class.java]
        rule.runOnUiThread {
            v.finishScan()
            if (!v.hasMediaPermission) v.onPermissionGranted()
        }
        rule.waitForIdle()
        rule.waitUntil(60_000) { v.tracksRaw.isNotEmpty() }
        val m = Fixtures.seed(ctx, v)
        rule.runOnUiThread { v.libChip = "albums"; v.tab = Tab.Library }
        rule.waitForIdle()

        val nodes = rule.onAllNodesWithText(text = Fixtures.LONG_NAME).fetchSemanticsNodes()
        var best: androidx.compose.ui.test.SemanticsNodeInteraction? = null
        var bestPt: Pair<Float, Float>? = null
        for (i in nodes.indices) {
            val n = rule.onAllNodesWithText(text = Fixtures.LONG_NAME)[i]
            val r = runCatching { n.getUnclippedBoundsInRoot() }.getOrNull() ?: continue
            if (r.left.value >= 0f && r.right.value <= 360f && r.top.value >= 0f && r.bottom.value <= 800f) {
                best = n
                val c = runCatching { n.fetchSemanticsNode().boundsInWindow.center }.getOrNull()
                if (c != null) bestPt = c.x to c.y
            }
        }
        if (best == null || bestPt == null) {
            println("LONGNAME 红：视口内找不到长名专辑行")
            return
        }
        println("LONGNAME marker=$m")
        println("LONGNAME flightKey=${m.albumKey} srcRect=${v.flightSrcRects[m.albumKey]}")

        val state = StringBuilder()
        val rec = MotionRecorder(rule, out, "LN", mainView = { rule.activity.window.decorView })
        rec.begin()
        rec.step(6) { f, _ -> state.append("$f t=${com.shiyin.music.ui.Flight.t} key=${com.shiyin.music.ui.Flight.key} busy=${v.detailBusy} hidden=${v.detailCoverHiddenKey} op=${v.openedDetail?.flightKey}\n") }
        println("LONGNAME clickFrame=${rec.frames.size} pt=$bestPt")
        rawClick(bestPt.first, bestPt.second)
        rec.step(70) { f, _ -> state.append("$f t=${com.shiyin.music.ui.Flight.t} key=${com.shiyin.music.ui.Flight.key} busy=${v.detailBusy} hidden=${v.detailCoverHiddenKey} op=${v.openedDetail?.flightKey}\n") }
        rule.runOnUiThread { v.requestCloseDetail() }
        rec.step(60) { f, _ -> state.append("$f t=${com.shiyin.music.ui.Flight.t} key=${com.shiyin.music.ui.Flight.key} busy=${v.detailBusy} hidden=${v.detailCoverHiddenKey} op=${v.openedDetail?.flightKey}\n") }
        rec.end()

        File(out, "LN_probe.txt").writeText(buildString {
            rec.rows.forEach { r ->
                append(r.frame).append('\t').append(r.key).append('\t')
                append(r.values.entries.joinToString(" ") { "${it.key}=${it.value}" })
                append('\n')
            }
        })
        File(out, "LN_state.txt").writeText(state.toString())
        println("LONGNAME frames=${rec.frames.size} dir=${out.absolutePath}")
    }
}
