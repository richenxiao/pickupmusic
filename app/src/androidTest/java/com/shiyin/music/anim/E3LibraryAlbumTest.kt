package com.shiyin.music.anim

import android.Manifest
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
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
 * E3 音乐库 → 专辑：进入 + 退出逐帧检测。
 * 先做这一个入口，把检测器跑通再铺开矩阵。
 */
@RunWith(AndroidJUnit4::class)
class E3LibraryAlbumTest {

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
        return v
    }

    /** 挑一个真的落在屏幕内的同文本节点（横向行/pager 邻页的节点在树里但不可见）。 */
    private fun visibleText(title: String) =
        rule.onAllNodesWithText(text = title).fetchSemanticsNodes().indices
            .map { rule.onAllNodesWithText(text = title)[it] }
            .firstOrNull {
                val r = it.getUnclippedBoundsInRoot()
                r.left.value >= 0f && r.right.value <= 360f && r.top.value >= 0f && r.bottom.value <= 800f
            }

    /** 冻结时钟下必须**推进帧**条件才会变；最多 cap 帧，超了就报出来。 */
    private fun stepUntil(
        rec: MotionRecorder,
        cap: Int,
        what: String,
        done: () -> Boolean,
    ): Int {
        var n = 0
        while (!done() && n < cap) {
            rec.step(1)
            n++
        }
        println("SPIKE-E3 stepUntil($what) 用了 $n 帧 ${if (done()) "OK" else "**超上限**"}")
        return n
    }

    @Test
    fun enterAndExit() {
        val v = boot()
        val m = Fixtures.seed(ctx, v)
        println("SPIKE-E3 marker=$m")

        rule.runOnUiThread { v.tab = Tab.Library }
        rule.waitForIdle()
        val row = visibleText(m.albumTitle) ?: run {
            println("SPIKE-E3 SKIP: 视口内找不到 '${m.albumTitle}'")
            return
        }
        println("SPIKE-E3 rowBounds=${row.getUnclippedBoundsInRoot()} motionScale 见下")

        val rec = MotionRecorder(rule, out, "E3")
        rec.begin()
        row.performClick()

        // ── 进入 ──
        // 必须**先走 2 帧**：`detailBusy = true` 是在点击后的 LaunchedEffect 里才置位的，
        // 点击当帧它还是 false，直接等 `!detailBusy` 会立刻"已解除"，进场只录到几帧。
        rec.step(2)
        println("SPIKE-E3 点击后2帧 busy=${v.detailBusy} opened=${v.openedDetail != null}")
        stepUntil(rec, 150, "enter-idle") { !v.detailBusy }
        rec.step(5)
        val enterEnd = rec.frames.size

        // 飞行体轨迹**只认飞行层探针**：像素"最大色块"在飞行层没组合时就是终点那张
        // 静止封面，A1 对静止也判绿 —— 2026-11 那轮假绿的成因。
        val enterPts = coverFlyerTrack(rec).filter { it.first in 0 until enterEnd }.map { it.second to it.third }
        println("SPIKE-E3 enter coverPts=${enterPts.size} first=${enterPts.firstOrNull()} last=${enterPts.lastOrNull()}")
        println("SPIKE-E3 enter A1=${assertTrack("cover", enterPts, 2f)}")
        println("SPIKE-E3 enter A2=${assertText("title", rec, "text:title")}")
        println("SPIKE-E3 enter A6=${assertSingleCover("cover", rec, Fixtures.COVER, enterEnd / 3, enterEnd - 1)}")
        println("SPIKE-E3 enter A3=${assertStaggerEnter(rec, tolFrames = 4)}")
        println("SPIKE-E3 enter A23飞行层=${assertFlightLayerComposed("E3", rec, 0, enterEnd - 1)}")
        println("SPIKE-E3 enter A24封面真飞=${assertCoverFlyerReal("E3", rec, Fixtures.COVER, 0, enterEnd - 1, 2f)}")
        println("SPIKE-E3 enter A25文字真飞=${assertTextFlyerReal("E3", rec, "text:title", 0, enterEnd - 1)}")
        println("SPIKE-E3 enter 样本 flight:state=${rec.series("flight:state").size} flight:cover=${rec.series("flight:cover").size} text:title=${rec.series("text:title").size}")
        val lastEnter = findBlocks(rec.frames[enterEnd - 1], Fixtures.COVER)
        println("SPIKE-E3 enter 末帧封面=$lastEnter opened=${v.openedDetail != null}")

        // ── 退出 ──
        // 同上：先走 2 帧让退出编排把 detailBusy 置位，再等它落定。
        val exitBase = rec.frames.size
        rule.runOnUiThread { v.requestCloseDetail() }
        rec.step(2)
        println("SPIKE-E3 关闭后2帧 busy=${v.detailBusy} opened=${v.openedDetail != null}")
        stepUntil(rec, 150, "exit-idle") { !v.detailBusy }
        rec.step(20)
        rec.end()

        val exitPts = coverFlyerTrack(rec).filter { it.first in exitBase until rec.frames.size }.map { it.second to it.third }
        for (f in exitBase until rec.frames.size) {
            val b = findBlocks(rec.frames[f], Fixtures.COVER).maxByOrNull { it.area }
            println("E3 exit f=$f block=$b")
        }
        println("SPIKE-E3 exit coverPts=${exitPts.size} first=${exitPts.firstOrNull()} last=${exitPts.lastOrNull()}")
        println("SPIKE-E3 exit A1=${assertTrack("coverExit", exitPts, 2f)}")
        println("SPIKE-E3 exit A4=${assertStaggerExit(rec, exitBase)}")
        println("SPIKE-E3 exit A23飞行层=${assertFlightLayerComposed("E3exit", rec, exitBase, rec.frames.size - 1)}")
        println("SPIKE-E3 exit A24封面真飞=${assertCoverFlyerReal("E3exit", rec, Fixtures.COVER, exitBase, rec.frames.size - 1, 2f)}")
        val endBlocks = findBlocks(rec.frames.last(), Fixtures.COVER)
        println("SPIKE-E3 exit 末帧封面=$endBlocks （期望回到列表行附近，或已消失）")
        println("SPIKE-E3 framesAt=$out")
    }

    /**
     * 白块复现（任务 A）：冷缓存下 音乐库→专辑，逐帧检测**目的地封面槽**是否有白底占位。
     *
     * 冷缓存是用户真机的触发条件（位图未就绪）：清空内存缓存后，详情封面的
     * `rememberAlbumArt` 要重新读盘/联网，期间容器（背景 + 占位字母）会露出来。
     * 判据：详情封面矩形内出现大面积近白像素即红。
     */
    @Test
    fun whiteBlockColdCache() {
        val v = boot()
        val m = Fixtures.seed(ctx, v)
        // 冷缓存：模拟真机"详情侧位图还没就绪"。
        com.shiyin.music.ui.components.ArtCache.clearAll(ctx)
        rule.runOnUiThread { v.tab = Tab.Library }
        rule.waitForIdle()
        val row = visibleText(m.albumTitle) ?: run {
            println("WB SKIP: 找不到专辑行")
            return
        }
        val rec = MotionRecorder(rule, out, "WB")
        rec.begin()
        row.performClick()
        rec.step(2)
        var n = 0
        while (v.detailBusy && n < 150) { rec.step(1); n++ }
        rec.step(10)
        rec.end()
        // 目的地封面槽（root 坐标 px）来自 detail:coverPos 探针。
        val pos = rec.series("detail:coverPos").lastOrNull() ?: run {
            println("WB 红: 没有 detail:coverPos 探针")
            return
        }
        val L = (pos.values["left"] ?: 0f).toInt()
        val T = (pos.values["top"] ?: 0f).toInt()
        val R = (pos.values["right"] ?: 0f).toInt()
        val B = (pos.values["bottom"] ?: 0f).toInt()
        println("WB dst=$L,$T-$R,$B")
        var worstFrame = -1
        var worstRatio = 0f
        for (f in 0 until rec.frames.size) {
            val bmp = rec.frames[f]
            val l = L.coerceAtLeast(0); val t = T.coerceAtLeast(0)
            val r = R.coerceAtMost(bmp.width); val b = B.coerceAtMost(bmp.height)
            if (r <= l || b <= t) continue
            val w = r - l; val h = b - t
            val px = IntArray(w * h)
            bmp.getPixels(px, 0, w, l, t, w, h)
            var white = 0
            for (p in px) {
                val rr = p shr 16 and 0xFF; val gg = p shr 8 and 0xFF; val bb = p and 0xFF
                if (rr > 235 && gg > 235 && bb > 235) white++
            }
            val ratio = white.toFloat() / px.size
            if (ratio > worstRatio) { worstRatio = ratio; worstFrame = f }
        }
        println("WB 结果: worstFrame=$worstFrame whiteRatio=%.3f".format(worstRatio))
        println("WB ${if (worstRatio > 0.05) "红: 详情封面槽第${worstFrame}帧出现白底占位 (${(worstRatio * 100).toInt()}%)" else "绿"}")
    }

    /** X2：大封面滚出视野后再返回 —— 必须仍正常关闭（A10 的正向对照）。 */
    @Test
    fun x2_scrollOutThenExit() {
        val v = boot()
        val m = Fixtures.seed(ctx, v)
        rule.runOnUiThread { v.tab = Tab.Library }
        rule.waitForIdle()
        val row = visibleText(m.albumTitle) ?: run {
            println("SPIKE-E3X2 SKIP: 视口内找不到 '${m.albumTitle}'")
            return
        }
        val rec = MotionRecorder(rule, out, "E3X2")
        rec.begin()
        row.performClick()
        rec.step(2)
        var n = 0
        while (v.detailBusy && n < 150) { rec.step(1); n++ }
        rec.step(5)
        // 往下滚 3 次让大封面出视野。
        repeat(3) {
            rule.onRoot().performTouchInput { swipeUp(startY = 1200f, endY = 300f) }
            rec.step(12)
        }
        val coverGone = coverBlocks(rec.frames.last(), Fixtures.COVER).none { it.w >= 300 && it.h >= 300 }
        println("SPIKE-E3X2 滚动后大封面已移出视野=$coverGone")
        val exitBase = rec.frames.size
        rule.runOnUiThread { v.requestCloseDetail() }
        rec.step(3)
        var k = 0
        while (v.detailBusy && k < 200) { rec.step(1); k++ }
        rec.step(30)
        rec.end()
        val closed = v.openedDetail == null
        val a10 = assertOffscreenExit(rec, Fixtures.COVER, exitBase)
        println(
            "MATRIX[E3] X2=${if (coverGone && closed && a10 == null) "绿" else "红"} " +
                "滚动生效=${if (coverGone) "ok" else "未滚出"} 返回生效=${if (closed) "ok" else "未关闭"} A10=$a10 " +
                "样本=${rec.series("detail:coverPos").size}"
        )
    }
}
