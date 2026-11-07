package com.shiyin.music.anim

import android.Manifest
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performClick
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
 * E5 音乐库（歌手栏）→ 歌手页：进入 + 退出逐帧检测。
 *
 * 夹具给歌手栏顶部两位各写一张纯色写真（青=被点行、绿=参照行）：
 *  · 青块轨迹 → A1；每帧只一块 → A6；
 *  · 绿块全程在场且不动 → A7（只飞被点那行）；
 *  · 写真 z < 按钮 z、折叠后淡出 → A8。
 */
@RunWith(AndroidJUnit4::class)
class E5LibraryArtistTest {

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

    /**
     * 按文本找**真实可见的那一行**。
     *
     * 2026-11-07 实测坑：同一个歌手名能匹配到 3 个语义节点，前两个的实际矩形是
     * `(0,0,0,0)`（未撑开的占位/隐藏节点），但 `getUnclippedBoundsInRoot()` 会给出
     * 一个"看似合理"的非零矩形 ⇒ 旧写法选中它、点它的中心 = 点 **(0,0)**，
     * 整场转场根本没发生（`flight:state` 全程 0 行，帧 6 还停在歌手列表）。
     * 判据必须用 `boundsInRoot`（真实矩形）并排除退化尺寸。
     */
    private fun visibleText(title: String) =
        rule.onAllNodesWithText(text = title).fetchSemanticsNodes().indices
            .map { rule.onAllNodesWithText(text = title)[it] }
            .firstOrNull {
                val b = it.fetchSemanticsNode().boundsInRoot
                b.width > 24f && b.height > 12f &&
                    b.left >= 0f && b.right <= 720f && b.top >= 0f && b.bottom <= 1600f
            }

    private fun stepUntil(rec: MotionRecorder, cap: Int, what: String, done: () -> Boolean): Int {
        var n = 0
        while (!done() && n < cap) {
            rec.step(1)
            n++
        }
        println("E5 stepUntil($what) 用了 $n 帧 ${if (done()) "OK" else "**超上限**"}")
        return n
    }

    /**
     * 飞行体轨迹**只认飞行层探针**（`flight:cover`）。旧的"像素最大色块"在飞行层没组合时
     * 拿到的就是终点那张静止写真，对静止也判绿 —— 2026-11 那轮假绿的成因（见 AnimAssertions3）。
     */
    private fun flyerPts(rec: MotionRecorder, from: Int, to: Int) =
        coverFlyerTrack(rec).filter { it.first in from..to }.map { it.second to it.third }

    @Test
    fun enterAndExit() {
        val v = boot()
        val m = Fixtures.seed(ctx, v)
        println("E5 marker artists=${m.artists}")
        if (m.artists.size < 2) {
            println("E5 SKIP：歌手栏不足两位（${m.artists}）")
            return
        }
        rule.runOnUiThread {
            v.libChip = "artists"
            v.tab = Tab.Library
        }
        rule.waitForIdle()

        val tapped = visibleText(m.artists[0])
        val other = visibleText(m.artists[1])
        if (tapped == null || other == null) {
            println("E5 SKIP：视口内找不到两行歌手 tapped=$tapped other=$other")
            return
        }
        println("E5 tappedBounds=${tapped.getUnclippedBoundsInRoot()} otherBounds=${other.getUnclippedBoundsInRoot()}")
        // 诊断：按文本找到的节点到底有哪些、各自的 root 矩形是什么。
        // 2026-11-07 实测：点下去什么都没发生（flight:state 全程 0 行、帧 6 仍是歌手列表），
        // 说明点击落点不在那一行上 —— 先看清有几个同名节点、各自在哪。
        rule.onAllNodesWithText(m.artists[0]).fetchSemanticsNodes().forEachIndexed { i, n ->
            println("E5 node0[$i] boundsPx=${n.boundsInRoot}")
        }
        rule.onAllNodesWithText(m.artists[1]).fetchSemanticsNodes().forEachIndexed { i, n ->
            println("E5 node1[$i] boundsPx=${n.boundsInRoot}")
        }

        val rec = MotionRecorder(rule, out, "E5")
        rec.begin()
        tapped.performClick()

        rec.step(2)
        stepUntil(rec, 150, "enter-idle") { !v.detailBusy }
        rec.step(5)
        val enterEnd = rec.frames.size
        val enterPts = flyerPts(rec, 0, enterEnd - 1)
        println("E5 enter photoPts=${enterPts.size} first=${enterPts.firstOrNull()} last=${enterPts.lastOrNull()}")
        println("E5 enter A1=${assertTrack("artistPhoto", enterPts, 2f)}")
        println("E5 enter A6=${assertSingleCover("artistPhoto", rec, Fixtures.ARTIST, 0, enterEnd - 1)}")
        println("E5 enter A7=${assertOtherRowStatic(rec, Fixtures.ARTIST2, 0, enterEnd - 1, 2f)}")
        println("E5 enter A8=${assertPhotoUnderButtons(rec)}")
        println("E5 enter A23飞行层=${assertFlightLayerComposed("E5", rec, 0, enterEnd - 1)}")
        println("E5 enter A24写真真飞=${assertCoverFlyerReal("E5", rec, Fixtures.ARTIST, 0, enterEnd - 1, 2f)}")
        println("E5 enter A25文字真飞=${assertTextFlyerReal("E5", rec, "text:title", 0, enterEnd - 1)}")
        println("E5 enter 样本 flight:state=${rec.series("flight:state").size} flight:cover=${rec.series("flight:cover").size} text:title=${rec.series("text:title").size}")

        val exitBase = rec.frames.size
        rule.runOnUiThread { v.requestCloseDetail() }
        rec.step(2)
        stepUntil(rec, 150, "exit-idle") { !v.detailBusy }
        // 歌手页退出是整页淡出 + 写真飞回，`detailBusy` 会先于视觉结束解除；
        // 多录 45 帧，覆盖 fade 尾段与收回列表行。
        rec.step(45)
        rec.end()

        val exitPts = flyerPts(rec, exitBase, rec.frames.size - 1)
        println("E5 exit photoPts=${exitPts.size} first=${exitPts.firstOrNull()} last=${exitPts.lastOrNull()}")
        println("E5 exit A1=${assertTrack("artistPhotoExit", exitPts, 2f)}")
        println("E5 exit A7=${assertOtherRowStatic(rec, Fixtures.ARTIST2, exitBase, rec.frames.size - 1, 2f)}")
        println("E5 exit A23飞行层=${assertFlightLayerComposed("E5exit", rec, exitBase, rec.frames.size - 1)}")
        println("E5 exit A24写真真飞=${assertCoverFlyerReal("E5exit", rec, Fixtures.ARTIST, exitBase, rec.frames.size - 1, 2f)}")
        println("E5 framesAt=$out")
    }
}