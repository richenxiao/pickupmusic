package com.shiyin.music.anim

import android.Manifest
import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.lifecycle.ViewModelProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.rule.GrantPermissionRule
import com.shiyin.music.MainActivity
import com.shiyin.music.MainViewModel
import com.shiyin.music.Tab
import com.shiyin.music.data.albumKeyOf
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * Spike：把两个问题分开取证——
 *  T1 直接调 VM 开详情：测试时钟能不能驱动共享元素飞行？
 *  T2 点卡片：冻结时钟后点击事件能不能送达（决定检测器能否用"真实交互"）。
 */
@RunWith(AndroidJUnit4::class)
class FlightClockSpikeTest {

    @get:Rule(order = 0)
    val permission: GrantPermissionRule = GrantPermissionRule.grant(Manifest.permission.READ_MEDIA_AUDIO)

    @get:Rule(order = 1)
    val rule = createAndroidComposeRule<MainActivity>()

    private val outDir: File by lazy {
        val ctx = androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().targetContext
        File(ctx.getExternalFilesDir(null), "animshots").apply { mkdirs() }
    }

    private fun boot(): MainViewModel {
        val vm = ViewModelProvider(rule.activity)[MainViewModel::class.java]
        rule.runOnUiThread {
            vm.finishScan()
            if (!vm.hasMediaPermission) vm.onPermissionGranted()
        }
        rule.waitForIdle()
        rule.waitUntil(60_000) { vm.tracksRaw.isNotEmpty() }
        rule.runOnUiThread { vm.tab = Tab.Home }
        rule.waitForIdle()
        return vm
    }

    private fun albumUnderTest(vm: MainViewModel): Triple<String, String, String> {
        val t = vm.tracksRaw.first { it.album.isNotBlank() }
        val key = albumKeyOf(t.album, t.artist, t.albumId)
        val flight = "home-recent-$key"
        println("SPIKE album='${t.album}' artist='${t.artist}' key=$key flight=$flight")
        return Triple(t.album, key, flight)
    }

    /** T1：不经过点击，直接开详情 —— 只测"时钟能否驱动飞行"。 */
    @Test
    fun t1_directOpenAdvancesUnderVirtualClock() {
        val vm = boot()
        val (_, key, flight) = albumUnderTest(vm)

        rule.mainClock.autoAdvance = false
        rule.runOnUiThread { vm.openHomeAlbumDetail(key, flight) }
        println("SPIKE t1 afterCall opened=${vm.openedDetail} busy=${vm.detailBusy}")

        val frames = step(vm, "t1", 48)
        report("t1", frames, vm)
    }

    /** T2：冻结时钟后点一个**在视口内**的条目 —— 只测"点击能否送达"。 */
    @Test
    fun t2_clickDeliversUnderFrozenClock() {
        val vm = boot()
        val t = vm.tracksRaw.first { it.album.isNotBlank() }
        val title = t.album

        // 首页那行是横向滚动 + 三页 pager：候选卡常落在视口外（实测 left=1100dp，
        // 屏宽只有 360dp），点它会落在空处。改用音乐库竖向列表里**可见**的行。
        rule.runOnUiThread { vm.tab = Tab.Library }
        rule.waitForIdle()

        val visible = visibleNode(title)
        println("SPIKE t2 tab=${vm.tab} visible=$visible bounds=${visible?.getUnclippedBoundsInRoot()}")

        if (visible == null) {
            println("SPIKE t2 SKIP: 视口内找不到 '$title' 节点")
            return
        }

        rule.mainClock.autoAdvance = false
        visible.performClick()
        println("SPIKE t2 afterClick opened=${vm.openedDetail} busy=${vm.detailBusy}")

        rule.mainClock.advanceTimeByFrame()
        println("SPIKE t2 after1frame opened=${vm.openedDetail} busy=${vm.detailBusy}")

        val frames = step(vm, "t2", 40)
        report("t2", frames, vm)
    }

    /** 在所有同文本节点里挑一个真实落在屏幕内的（横向滚动行/pager 的邻页节点都在树里但不可见）。 */
    private fun visibleNode(title: String): SemanticsNodeInteraction? {
        val nodes = rule.onAllNodesWithText(text = title)
        for (i in 0 until nodes.fetchSemanticsNodes().size) {
            val n = nodes[i]
            val r = n.getUnclippedBoundsInRoot()
            if (r.left.value >= 0f && r.right.value <= 360f && r.top.value >= 0f && r.bottom.value <= 800f) return n
        }
        return null
    }

    private fun step(vm: MainViewModel, tag: String, n: Int): List<Bitmap> {
        val frames = ArrayList<Bitmap>()
        repeat(n) { i ->
            rule.mainClock.advanceTimeByFrame()
            val bmp = rule.onRoot().captureToImage().asAndroidBitmap()
            frames += bmp
            if (i in intArrayOf(0, 1, 2, 8, 20, 47)) {
                println(
                    "SPIKE %s f=%02d mean=%.1f opened=%s busy=%s".format(
                        tag, i, mean(bmp), vm.openedDetail != null, vm.detailBusy,
                    )
                )
            }
        }
        return frames
    }

    private fun report(tag: String, frames: List<Bitmap>, vm: MainViewModel) {
        val diffs = frames.zipWithNext { a, b -> diffRatio(a, b) }
        val moving = diffs.count { it > 0.005f }
        println("SPIKE %s diffs=%s".format(tag, diffs.mapIndexed { i, d -> "%d:%.3f".format(i, d) }.joinToString(" ")))
        println(
            "SPIKE %s opened=%s busy=%s moved=%d/%d max=%s".format(
                tag, vm.openedDetail != null, vm.detailBusy, moving, diffs.size, diffs.maxOrNull(),
            )
        )
        println("SPIKE %s framesAt=$outDir".format(tag))
    }

    @Suppress("unused")
    private fun save(bmp: Bitmap, name: String) {
        File(outDir, name).outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun mean(bmp: Bitmap): Double {
        var sum = 0L
        var n = 0
        var y = 0
        while (y < bmp.height) {
            var x = 0
            while (x < bmp.width) {
                val p = bmp.getPixel(x, y)
                sum += (p shr 16 and 0xFF) + (p shr 8 and 0xFF) + (p and 0xFF)
                n += 3
                x += 16
            }
            y += 16
        }
        return if (n == 0) 0.0 else sum.toDouble() / n
    }

    private fun diffRatio(a: Bitmap, b: Bitmap): Float {
        if (a.width != b.width || a.height != b.height) return 1f
        var changed = 0
        var total = 0
        var y = 0
        while (y < a.height) {
            var x = 0
            while (x < a.width) {
                val pa = a.getPixel(x, y)
                val pb = b.getPixel(x, y)
                val dr = kotlin.math.abs((pa shr 16 and 0xFF) - (pb shr 16 and 0xFF))
                val dg = kotlin.math.abs((pa shr 8 and 0xFF) - (pb shr 8 and 0xFF))
                val db = kotlin.math.abs((pa and 0xFF) - (pb and 0xFF))
                if (dr + dg + db > 24) changed++
                total++
                x += 8
            }
            y += 8
        }
        return if (total == 0) 0f else changed.toFloat() / total
    }
}
