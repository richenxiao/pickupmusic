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

    private fun vm(): MainViewModel = ViewModelProvider(rule.activity)[MainViewModel::class.java]

    private fun boot(): MainViewModel {
        val v = vm()
        rule.runOnUiThread {
            v.finishScan()
            if (!v.hasMediaPermission) v.onPermissionGranted()
        }
        rule.waitForIdle()
        rule.waitUntil(60_000) { v.tracksRaw.isNotEmpty() }
        return v
    }

    private fun visibleText(title: String) =
        rule.onAllNodesWithText(text = title).fetchSemanticsNodes().indices
            .map { rule.onAllNodesWithText(text = title)[it] }
            .firstOrNull {
                val r = it.getUnclippedBoundsInRoot()
                r.left.value >= 0f && r.right.value <= 360f && r.top.value >= 0f && r.bottom.value <= 800f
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
        println("SPIKE-E3 rowBounds=${row.getUnclippedBoundsInRoot()}")

        val rec = MotionRecorder(rule, out, "E3")
        rec.begin()
        row.performClick()
        rec.step(50) { f, bmp ->
            if (f in intArrayOf(0, 1, 2, 5, 10, 20, 30, 49)) {
                println(
                    "SPIKE-E3 in f=%02d coverBlocks=%s opened=%s".format(
                        f, findBlocks(bmp, Fixtures.COVER), v.openedDetail != null,
                    )
                )
            }
        }
        val rowsOfText = rec.series("text:title")
        println("SPIKE-E3 titleProbeRows=${rowsOfText.size} first=${rowsOfText.firstOrNull()?.values} last=${rowsOfText.lastOrNull()?.values}")

        val coverTrack = (0..49).mapNotNull { f ->
            rec.blocks(f, Fixtures.COVER).maxByOrNull { it.area }?.let { it.cx to it.cy }
        }
        println("SPIKE-E3 coverTrackPts=${coverTrack.size} first=${coverTrack.firstOrNull()} last=${coverTrack.lastOrNull()}")
        println("SPIKE-E3 A1=${assertTrack("cover", coverTrack, 2f)}")
        println("SPIKE-E3 A2=${assertText("title", rec, "text:title")}")
        println("SPIKE-E3 A6=${assertSingleCover("cover", rec, Fixtures.COVER, 0, 49)}")

        // 退出：先用 VM 的关详情接口把退出链路跑通（真实返回键会另行作为入口验证）。
        // 实测 `onBackPressedDispatcher.onBackPressed()` 在本组合下不触发关闭，原因待查。
        rec.step(1)
        val exitBase = rec.frames.size
        rule.runOnUiThread { v.requestCloseDetail() }
        rec.step(50) { f, bmp ->
            val rel = f - exitBase
            if (rel in intArrayOf(0, 2, 5, 10, 20, 40, 49)) {
                println(
                    "SPIKE-E3 out rel=%02d coverBlocks=%s opened=%s".format(
                        rel, findBlocks(bmp, Fixtures.COVER), v.openedDetail != null,
                    )
                )
            }
        }
        rec.end()

        // 退出侧：封面必须飞回列表行（回到起点附近），且结束后屏上无飞行残留。
        val exitPts = (exitBase until rec.frames.size).mapNotNull { f ->
            findBlocks(rec.frames[f], Fixtures.COVER).maxByOrNull { it.area }?.let { it.cx to it.cy }
        }
        println("SPIKE-E3 exitPts=${exitPts.size} first=${exitPts.firstOrNull()} last=${exitPts.lastOrNull()}")
        println("SPIKE-E3 exit A1=${assertTrack("coverExit", exitPts, 2f)}")
        val endBlocks = findBlocks(rec.frames.last(), Fixtures.COVER)
        println("SPIKE-E3 exit endBlocks=$endBlocks (期望：回到列表行=1 块，或已消失=0 块)")
        println("SPIKE-E3 framesAt=$out")
    }
}
