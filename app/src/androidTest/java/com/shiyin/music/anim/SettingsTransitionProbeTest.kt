package com.shiyin.music.anim

import android.Manifest
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.ViewModelProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import com.shiyin.music.FilesView
import com.shiyin.music.MainActivity
import com.shiyin.music.MainViewModel
import org.junit.Rule
import org.junit.Test
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import org.junit.runner.RunWith
import java.io.File
import kotlin.math.abs

/**
 * 2026-11-15 FlClash 方案 B（设置页常驻栈）逐帧验收。
 *
 * 判据（对齐 DESIGN-2026-11-15 §5）：
 *  1/2/3 进入与返回：栈顶 tx 单调（进 W→0，出 0→W），被盖页单调（进 0→-0.3W，出 -0.3W→0）
 *  4 无空白帧（相邻帧亮度跃变 ≤8）、屏外右侧（tx>1）的页至多 1 层（无第三个瞬态页）
 *  5 返回后一级页滚动位置不变（元素 bounds 复测）
 *  6 落定后渲染层数 == 栈深（无重复层）
 *  7 进出同一条 p 公式：push 的 tx 集合与 pop 的 tx 集合同域
 *
 * 输出 PROBE[SET] 行，红绿如实。
 */
@RunWith(AndroidJUnit4::class)
class SettingsTransitionProbeTest {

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

    private fun lum(b: android.graphics.Bitmap): Float {
        val px = IntArray(b.width * b.height)
        b.getPixels(px, 0, b.width, 0, 0, b.width, b.height)
        var sum = 0.0
        var i = 0
        while (i < px.size) {
            val c = px[i]
            sum += ((c shr 16 and 0xFF) * 299 + (c shr 8 and 0xFF) * 587 + (c and 0xFF) * 114) / 1000.0
            i += 16
        }
        return (sum / (px.size / 16)).toFloat()
    }

    private data class Fr(val f: Int, val topTx: Float, val belowTx: Float?, val n: Int, val p: Float)

    @Test
    fun settingsStackTransition() {
        val v = boot()
        val density = ctx.resources.displayMetrics.density
        val w = ctx.resources.displayMetrics.widthPixels.toFloat()
        rule.runOnUiThread { v.openSettingsView() }
        rule.waitForIdle()

        // 判据 5 前置：一级页先滚动一段，记住「文件管理」行的位置。
        val rowNode = runCatching {
            rule.onAllNodes(androidx.compose.ui.test.hasText("文件管理"))[0].fetchSemanticsNode()
        }.getOrNull()
        val rowBefore = rowNode?.boundsInWindow?.top
        if (rowBefore != null) {
            rule.onRoot().performTouchInput {
                swipeUp(startY = 1100f, endY = 700f, durationMillis = 300)
            }
            rule.waitForIdle()
        }
        val rowScrolled = runCatching {
            rule.onAllNodes(androidx.compose.ui.test.hasText("文件管理"))[0].fetchSemanticsNode().boundsInWindow.top
        }.getOrNull()
        println("PROBE[SET] scroll rowBefore=$rowBefore rowAfterScroll=$rowScrolled")

        val rec = MotionRecorder(rule, out, "SET", mainView = { rule.activity.window.decorView })
        rec.begin()
        rec.step(3)

        val windows = LinkedHashMap<String, Pair<Int, Int>>()
        fun mark(name: String) { windows[name] = rec.frames.size to -1 }
        fun close(name: String) { windows[name] = windows[name]!!.first to rec.frames.size }

        // 设置 → 文件管理（push1）
        mark("push1")
        rule.runOnUiThread { v.navFilesTo(FilesView.FilesManage) }
        rec.step(45)
        close("push1")
        // 文件管理 → 文件夹管理（push2）
        mark("push2")
        rule.runOnUiThread { v.navFilesTo(FilesView.Folders) }
        rec.step(45)
        close("push2")
        // 返回 文件管理（pop1）
        mark("pop1")
        rule.runOnUiThread { v.navFilesBack() }
        rec.step(45)
        close("pop1")
        // 返回 设置（pop2）
        mark("pop2")
        rule.runOnUiThread { v.navFilesBack() }
        rec.step(45)
        close("pop2")

        // 快速连点（判据 4/6）：三层之间连续两次 push 再连续两次 pop
        mark("rapid")
        rule.runOnUiThread { v.navFilesTo(FilesView.FilesManage); v.navFilesTo(FilesView.Folders) }
        rec.step(12)
        rule.runOnUiThread { v.navFilesBack(); v.navFilesBack() }
        rec.step(45)
        close("rapid")
        rec.end()

        // ── 判读 ──
        // 探针同帧同 key 去重被"截帧重绘"的交错顺序绕过（同帧同 key 可能出现两条，
        // 值相同）——分析时按 (frame,key) 取最后一条。
        val rows = rec.rows.filter { it.key.startsWith("settings:stack") }
            .groupBy { it.frame to it.key }
            .map { it.value.last() }
        val byFrame = rows.groupBy { it.frame }
        val frs = byFrame.map { (f, rs) ->
            val top = rs.firstOrNull { (it.values["depth"] ?: -1f) == 0f }
            val below = rs.firstOrNull { (it.values["depth"] ?: -1f) == 1f }
            Fr(
                f,
                top?.values["tx"] ?: Float.NaN,
                below?.values["tx"],
                (rs.firstOrNull()?.values["n"] ?: 0f).toInt(),
                rs.firstOrNull()?.values["p"] ?: Float.NaN,
            )
        }.sortedBy { it.f }
        val frByIdx = frs.associateBy { it.f }

        fun mono(name: String, increasing: Boolean): String {
            val (a, b) = windows[name] ?: return "红-窗口缺失"
            var ts = (a until b).mapNotNull { frByIdx[it] }.filter { !it.topTx.isNaN() }
            if (increasing) {
                // pop 的归一化帧（被弹层移出、栈顶换成返回目标 tx=W→0）不参与单调判定；
                // 看"被弹层最后一帧"是否到 W。
                val endIdx = ts.indexOfLast { it.topTx >= w - 1f }
                if (endIdx >= 0) ts = ts.subList(0, endIdx + 1)
            }
            if (ts.size < 3) return "红-样本0"
            var violations = 0
            ts.zipWithNext { x, y ->
                val d = y.topTx - x.topTx
                if (if (increasing) d < -0.5f else d > 0.5f) violations++
            }
            val endOk = if (increasing) ts.last().topTx >= w - 1f else ts.last().topTx <= 1f
            return if (violations == 0 && endOk) "绿(n=${ts.size} ${ts.first().topTx.toInt()}→${ts.last().topTx.toInt()})"
            else "红(违例$violations 末帧=${ts.last().topTx.toInt()} 应${if (increasing) ">=W" else "<=0"})"
        }

        fun belowMono(name: String, increasing: Boolean): String {
            val (a, b) = windows[name] ?: return "红-窗口缺失"
            var ts = (a until b).mapNotNull { frByIdx[it] }.filter { it.belowTx != null }
            if (increasing) ts = ts.filter { it.p < 0.999f } // pop：去掉归一化帧
            if (ts.size < 3) return "红-样本0"
            var violations = 0
            ts.zipWithNext { x, y ->
                val d = (y.belowTx ?: 0f) - (x.belowTx ?: 0f)
                if (if (increasing) d < -0.5f else d > 0.5f) violations++
            }
            // push：被盖页终点 -0.3W；pop：终点 0。pop 的归一化帧（p 回到 1、
            // depth 身份切换）不参与判定 —— 只取 p<1 的飞行帧。
            val exp = (if (increasing) 0f else -0.3f * w)
            val endTx = ts.last().belowTx ?: Float.NaN
            val endOk = abs(endTx - exp) <= 2f
            return if (violations == 0 && endOk) "绿(末帧=${endTx.toInt()})"
            else "红(违例$violations 末帧=${endTx.toInt()} 应=$exp)"
        }

        println("PROBE[SET] W=$w")
        println("PROBE[SET] push1 栈顶单调进 ${mono("push1", false)}")
        println("PROBE[SET] push2 栈顶单调进 ${mono("push2", false)}")
        println("PROBE[SET] pop1  栈顶单调出 ${mono("pop1", true)}")
        println("PROBE[SET] pop2  栈顶单调出 ${mono("pop2", true)}")
        println("PROBE[SET] push2 被盖页视差 ${belowMono("push2", false)}")
        println("PROBE[SET] pop1  被盖页回位 ${belowMono("pop1", true)}")

        // 判据 4：无空白帧 + 屏外右侧至多 1 层
        var lumWorst = 0f
        var lumWorstAt = -1
        var prev: Float? = null
        rec.frames.forEachIndexed { i, bmp ->
            val l = lum(bmp)
            if (prev != null && abs(l - prev!!) > lumWorst) { lumWorst = abs(l - prev!!); lumWorstAt = i }
            prev = l
        }
        var extraLayers = 0
        for (f in frs) {
            val rs = byFrame[f.f] ?: continue
            val right = rs.count { (it.values["tx"] ?: 0f) > 1f && (it.values["tx"] ?: 0f) < w - 1f }
            // 转场中在"屏内途中"的页至多 1 层（栈顶/被弹层）
            if (right > 1) extraLayers++
        }
        println("PROBE[SET] 空白帧 worst lumJump=%.1f@f%d %s".format(lumWorst, lumWorstAt, if (lumWorst <= 8f) "绿" else "红"))
        println("PROBE[SET] 多途中层=$extraLayers ${if (extraLayers == 0) "绿" else "红"}")

        // 判据 5：返回后一级页滚动位置不变
        val rowAfterBack = runCatching {
            rule.onAllNodes(androidx.compose.ui.test.hasText("文件管理"))[0].fetchSemanticsNode().boundsInWindow.top
        }.getOrNull()
        println(
            "PROBE[SET] 滚动保持 rowScrolled=$rowScrolled rowAfterBack=$rowAfterBack " +
                (if (rowScrolled != null && rowAfterBack != null && abs(rowAfterBack - rowScrolled) < 4f) "绿" else "红"),
        )

        // 判据 6：落定层数 == 栈深
        val lastRows = byFrame[frs.last().f] ?: emptyList()
        val nNow = (lastRows.firstOrNull()?.values["n"] ?: -1f).toInt()
        val stackNow = v.filesStack.size
        println("PROBE[SET] 落定层数=$nNow 栈深=$stackNow view=${v.filesView} ${if (nNow == minOf(4, stackNow) && v.filesView == FilesView.Root) "绿" else "红"}")

        // 判据 7：进出同公式 —— push 的 (p,tx) 关系与 pop 的完全一致：tx=(1-p)W
        var mirrorBad = 0
        for (f in frs) {
            if (f.topTx.isNaN() || f.p.isNaN()) continue
            if (abs(f.topTx - (1f - f.p) * w) > 2f) mirrorBad++
        }
        println("PROBE[SET] 进出同公式 违例=$mirrorBad ${if (mirrorBad == 0) "绿" else "红"}")
    }
}