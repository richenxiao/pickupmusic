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

        val enterPts = (0 until enterEnd).mapNotNull { f ->
            findBlocks(rec.frames[f], Fixtures.COVER).maxByOrNull { it.area }?.let { it.cx to it.cy }
        }
        println("SPIKE-E3 enter coverPts=${enterPts.size} first=${enterPts.firstOrNull()} last=${enterPts.lastOrNull()}")
        println("SPIKE-E3 enter A1=${assertTrack("cover", enterPts, 2f)}")
        println("SPIKE-E3 enter A2=${assertText("title", rec, "text:title")}")
        println("SPIKE-E3 enter A6=${assertSingleCover("cover", rec, Fixtures.COVER, enterEnd / 3, enterEnd - 1)}")
        println("SPIKE-E3 enter A3=${assertStaggerEnter(rec, tolFrames = 4)}")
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

        val exitPts = (exitBase until rec.frames.size).mapNotNull { f ->
            findBlocks(rec.frames[f], Fixtures.COVER).maxByOrNull { it.area }?.let { it.cx to it.cy }
        }
        println("SPIKE-E3 exit coverPts=${exitPts.size} first=${exitPts.firstOrNull()} last=${exitPts.lastOrNull()}")
        println("SPIKE-E3 exit A1=${assertTrack("coverExit", exitPts, 2f)}")
        println("SPIKE-E3 exit A4=${assertStaggerExit(rec, exitBase)}")
        val endBlocks = findBlocks(rec.frames.last(), Fixtures.COVER)
        println("SPIKE-E3 exit 末帧封面=$endBlocks （期望回到列表行附近，或已消失）")
        println("SPIKE-E3 framesAt=$out")
    }
}
