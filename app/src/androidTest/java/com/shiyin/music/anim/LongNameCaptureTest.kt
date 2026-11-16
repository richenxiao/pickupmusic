package com.shiyin.music.anim

import android.Manifest
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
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

    /**
     * 首页入口变体（用户 2026-11-13 真机现象）：首页卡片窄，前缀断在单词中间
     * （"help ever hurt ne|ver"），尾部飞行中浮现时接缝豁口可见。
     * 把长名专辑写进「每日推荐」缓存（与 E1 同一机关），点卡片录进入+退出。
     */
    @Test
    fun captureLongNameHomeEnterExit() {
        val v = ViewModelProvider(rule.activity)[MainViewModel::class.java]
        rule.runOnUiThread {
            v.finishScan()
            if (!v.hasMediaPermission) v.onPermissionGranted()
        }
        rule.waitForIdle()
        rule.waitUntil(60_000) { v.tracksRaw.isNotEmpty() }
        val m = Fixtures.seed(ctx, v)
        // 「最近播放」是播放历史驱动的：其它用例播过的歌会把夹具专辑挤出前几位，
        // 实测基线有一次 15s 等不到卡片。先播一首夹具专辑的曲目，保证它进最近播放。
        rule.runOnUiThread { v.play(m.trackIds.first()) }
        rule.waitForIdle()
        // 2026-11-16 起「最近播放」是展示快照：只在用户点「首页」标签时重排。程序化切 tab
        // 不触发，测试必须显式刷新一次，否则卡片永远不会进 Home 列表。
        rule.runOnUiThread { v.tab = Tab.Home; v.refreshHomeRecentOrder() }
        rule.waitForIdle()
        val cardMatcher = rule.onNodeWithTag("home_album_home-recent-${m.albumKey}")
        runCatching {
            rule.waitUntil(20_000) { runCatching { cardMatcher.fetchSemanticsNode() }.isSuccess }
        }
        val pt = runCatching { cardMatcher.fetchSemanticsNode().boundsInWindow.center }.getOrNull()
        if (pt == null) {
            println("LNHOME 红：首页最近播放里找不到长名卡片")
            return
        }
        val rec = MotionRecorder(rule, out, "LNH", mainView = { rule.activity.window.decorView })
        rec.begin()
        rec.step(6)
        rawClick(pt.x, pt.y)
        rec.step(70)
        rule.runOnUiThread { v.requestCloseDetail() }
        rec.step(60)
        rec.end()
        File(out, "LNH_probe.txt").writeText(buildString {
            rec.rows.forEach { r ->
                append(r.frame).append('\t').append(r.key).append('\t')
                append(r.values.entries.joinToString(" ") { "${it.key}=${it.value}" })
                append('\n')
            }
        })
        // 尾部接缝（首页入口专属红绿，判据与 MatrixTest.assertTailSeam 同口径）。
        val tails = rec.series("title:tail")
        val titles = rec.series("text:title").associateBy { it.frame }
        var worst = 0f
        var wf = -1
        var n = 0
        for (t in tails) {
            if ((t.values["alpha"] ?: 0f) <= 0.05f) continue
            val f = titles[t.frame] ?: continue
            val x = f.values["x"] ?: continue
            val sx = f.values["sx"] ?: continue
            val w = f.values["segWTerm"] ?: continue
            val gap = kotlin.math.abs(x + w * sx - ((f.values["exRoot"] ?: continue) + w))
            if (gap > worst) { worst = gap; wf = t.frame }
            n++
        }
        val seamResult = if (n == 0) "红 样本0" else if (worst > 10f) "红 %.0fpx(帧%d)".format(worst, wf) else "绿 worst=%.0fpx".format(worst)
        println("LNHOME 尾缝=$seamResult 尾部可见帧=$n")
        println("LNHOME frames=${rec.frames.size} rows=${rec.rows.size}")
        if (n == 0 || worst > 10f) throw AssertionError("LNHOME 尾缝红：$seamResult")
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
            val err = "LONGNAME 红：视口内找不到长名专辑行（夹具未覆盖，判红而非只打印）"
            println(err)
            throw AssertionError(err)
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
