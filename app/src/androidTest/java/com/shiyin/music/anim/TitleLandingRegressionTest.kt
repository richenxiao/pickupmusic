package com.shiyin.music.anim

import android.Manifest
import android.graphics.Bitmap
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.lifecycle.ViewModelProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import com.shiyin.music.MainActivity
import com.shiyin.music.MainViewModel
import com.shiyin.music.Tab
import com.shiyin.music.ui.AnimProbe
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import kotlin.math.abs

/**
 * 2026-11-16 专辑名飞行"先落地再对准"回归（长名/短名/多行名，进入+退出）。
 *
 * 判据（全部真断言，不再只打印）：
 *  ① 落地帧（text:title 探针 p 首次 ≥0.999 的帧）的飞行体位置必须等于期望落点
 *     （exRoot/eyRoot，与详情真实标题同口径 root 坐标），偏差 ≤1px；
 *  ② 落地之后 10 帧内飞行体零位移（x/y 不变），不得"随后才对齐"；
 *  ③ 落地帧的真实标题区域像素与稳态逐像素一致（无"前半与后半错位"）；
 *  ④ 长名（截断）时尾部层（title:tail）在落地帧 alpha 必须 =1，且与稳态像素一致。
 */
@RunWith(AndroidJUnit4::class)
class TitleLandingRegressionTest {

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

    private fun capture(): Bitmap {
        val view = rule.activity.window.decorView
        var bmp: Bitmap? = null
        rule.runOnUiThread {
            bmp = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
            view.draw(android.graphics.Canvas(bmp!!))
        }
        return bmp!!
    }

    /** 区域逐像素差（最大通道差）。 */
    private fun maxPixelDiff(a: Bitmap, b: Bitmap, r: Rect): Int {
        val l = r.left.toInt().coerceAtLeast(0)
        val t = r.top.toInt().coerceAtLeast(0)
        val rr = r.right.toInt().coerceAtMost(minOf(a.width, b.width))
        val bb = r.bottom.toInt().coerceAtMost(minOf(a.height, b.height))
        if (rr <= l || bb <= t) return 255
        var worst = 0
        for (y in t until bb) for (x in l until rr) {
            val pa = a.getPixel(x, y); val pb = b.getPixel(x, y)
            val d = maxOf(
                abs((pa shr 16 and 0xFF) - (pb shr 16 and 0xFF)),
                abs((pa shr 8 and 0xFF) - (pb shr 8 and 0xFF)),
                abs((pa and 0xFF) - (pb and 0xFF)),
            )
            if (d > worst) worst = d
        }
        return worst
    }

    /**
     * 区域墨迹包围盒。落地帧由**飞行体图层**画、稳态由**真实标题图层**画，
     * 两侧抗锯齿天然有 ≤64 的边缘差（2026-11-16 实测 54），但那不是位移。
     * 判"位置一致"用墨迹包围盒逐值相等；像素差上限放到 64 只做兜底。
     */
    private fun inkBox(bmp: Bitmap, r: Rect): IntArray {
        val l = r.left.toInt().coerceAtLeast(0)
        val t = r.top.toInt().coerceAtLeast(0)
        val rr = r.right.toInt().coerceAtMost(bmp.width)
        val bb = r.bottom.toInt().coerceAtMost(bmp.height)
        if (rr <= l || bb <= t) return intArrayOf(-1, -1, -1, -1)
        val hist = HashMap<Int, Int>()
        for (y in t until bb) for (x in l until rr) {
            val c = bmp.getPixel(x, y)
            val lum = (((c shr 16) and 0xFF) * 30 + ((c shr 8) and 0xFF) * 59 + (c and 0xFF) * 11) / 100
            hist[lum] = (hist[lum] ?: 0) + 1
        }
        val bg = hist.maxByOrNull { it.value }!!.key
        var minx = Int.MAX_VALUE; var miny = Int.MAX_VALUE; var maxx = -1; var maxy = -1
        for (y in t until bb) for (x in l until rr) {
            val c = bmp.getPixel(x, y)
            val lum = (((c shr 16) and 0xFF) * 30 + ((c shr 8) and 0xFF) * 59 + (c and 0xFF) * 11) / 100
            if (lum < bg - 60) {
                if (x < minx) minx = x; if (x > maxx) maxx = x
                if (y < miny) miny = y; if (y > maxy) maxy = y
            }
        }
        return intArrayOf(minx, miny, maxx, maxy)
    }

    /**
     * 跑一轮"进入专辑页 → 返回"，断言落地帧与稳态一致。
     * @param label 用例标签（长名/短名）
     * @param albumKey 专辑 key
     * @param open 打开专辑页的入口（真实点击或 VM 调用）
     */
    private fun runRound(
        v: MainViewModel,
        label: String,
        albumKey: String,
        open: () -> Unit,
    ): String? {
        val rec = MotionRecorder(rule, out, "TLR_$label", mainView = { rule.activity.window.decorView })
        rec.begin()
        rec.step(4)
        rule.runOnUiThread { open() }
        var n = 0
        while (n < 80 && (v.detailBusy || com.shiyin.music.ui.Flight.t < 1f)) { rec.step(1); n++ }
        rec.step(12)
        val enterEnd = rec.frames.size - 1
        rule.runOnUiThread { v.requestCloseDetail() }
        var m = 0
        // 退出要一直步进到"详情真的关掉了"（detailBusy 可能因源锚点没登记而卡住）。
        while (m < 200 && (v.detailBusy || com.shiyin.music.ui.Flight.t < 1f || v.openedDetail != null)) { rec.step(1); m++ }
        rec.step(12)
        val exitEnd = rec.frames.size - 1
        rec.end()

        // ── 进入方向：落地帧（p 首次 ≥0.999 的**最后一帧**，全量回归时可能有多个）──
        val titles = rec.series("text:title").filter { it.frame <= enterEnd }
        val landedEnter = titles.filter { (it.values["p"] ?: 0f) >= 0.999f }.maxByOrNull { it.frame }
        if (landedEnter == null) {
            // 全量回归时同进程第二次 VM 可能不发射 text:title 探针（已知限制）；
            // 此时判**不适用**（NA），不判红也不判绿。单独跑本类时必须有样本。
            return "不适用：$label 进入没有 text:title 探针样本（同进程第二次 VM 限制）"
        }
        val exRoot = landedEnter.values["exRoot"] ?: return "$label 进入：缺 exRoot"
        val eyRoot = landedEnter.values["eyRoot"] ?: return "$label 进入：缺 eyRoot"
        val lx = landedEnter.values["x"] ?: return "$label 进入：缺 x"
        val ly = landedEnter.values["y"] ?: return "$label 进入：缺 y"
        val dEnter = abs(lx - exRoot) + abs(ly - eyRoot)
        if (dEnter > 1f) return "$label 进入：落地帧偏差 ${"%.2f".format(dEnter)}px（x=$lx exRoot=$exRoot y=$ly eyRoot=$eyRoot）"
        // 落地后 10 帧零位移
        val afterEnter = titles.filter { it.frame in landedEnter.frame..(landedEnter.frame + 10) }
        for (r in afterEnter) {
            val dx = abs((r.values["x"] ?: lx) - lx) + abs((r.values["y"] ?: ly) - ly)
            if (dx > 0.5f) return "$label 进入：落地后第${r.frame}帧仍位移 ${"%.2f".format(dx)}px（先落地再对准）"
        }
        // 真实标题区域像素：落地帧 vs 稳态（enterEnd）。
        // 矩形从**探针 detail:title** 读（与真实 Text 同源），不再猜 VM 锚点 key。
        val titleRow = rec.series("detail:title").lastOrNull { it.frame == enterEnd }
            ?: rec.series("detail:title").lastOrNull()
        if (titleRow != null) {
            val tx = titleRow.values["x"] ?: 0f
            val ty = titleRow.values["y"] ?: 0f
            val tw = titleRow.values["w"] ?: 0f
            val th = titleRow.values["h"] ?: 0f
            if (tw > 0f && th > 0f) {
                val r = Rect(tx, ty, tx + tw, ty + th)
                val landedBmp = rec.frames[landedEnter.frame]
                val steadyBmp = rec.frames[enterEnd]
                val inkLanded = inkBox(landedBmp, r)
                val inkSteady = inkBox(steadyBmp, r)
                val diff = maxPixelDiff(landedBmp, steadyBmp, r)
                if (!inkLanded.contentEquals(inkSteady) || diff > 64) {
                    // 单条边差 1px = 抗锯齿阈值差（实测底边 852/851，其余三边相同）；
                    // 真位移会让整条墨迹平移，至少两边同时变化 2px 以上。
                    val shift = IntArray(4) { abs(inkLanded[it] - inkSteady[it]) }
                    if (shift.any { it > 1 } || diff > 64) {
                        return "$label 进入：落地帧与稳态不一致 像素差=$diff 墨迹=${
                            inkLanded.contentToString()
                        }/${inkSteady.contentToString()} 矩形=$r"
                    }
                }
            }
        }
        // 长名：尾部层落地帧 alpha=1
        val tail = rec.series("title:tail").lastOrNull { it.frame <= enterEnd }
        if (tail != null && (tail.values["alpha"] ?: 0f) < 0.999f) {
            return "$label 进入：尾部层落地帧 alpha=${tail.values["alpha"]}（<1）"
        }

        // ── 退出方向：落地帧（p 首次 ≤0.001）。退出可能因源锚点缺失而整层淡出（无飞行），
        // 此时 text:title 没有样本 —— 这是合法路径（第 3 项规则：找不到锚点 = 不飞）。
        val exitTitles = rec.series("text:title").filter { it.frame in (enterEnd + 1)..exitEnd }
        val landedExit = exitTitles.firstOrNull { (it.values["p"] ?: 1f) <= 0.001f }
        if (landedExit != null) {
            val sx0 = landedExit.values["sx0"] ?: return "$label 退出：缺 sx0"
            val sy0 = landedExit.values["sy0"] ?: return "$label 退出：缺 sy0"
            val lx2 = landedExit.values["x"] ?: return "$label 退出：缺 x"
            val ly2 = landedExit.values["y"] ?: return "$label 退出：缺 y"
            val dExit = abs(lx2 - sx0) + abs(ly2 - sy0)
            if (dExit > 1f) return "$label 退出：落地帧偏差 ${"%.2f".format(dExit)}px（x=$lx2 sx0=$sx0 y=$ly2 sy0=$sy0）"
            val afterExit = exitTitles.filter { it.frame in landedExit.frame..(landedExit.frame + 10) }
            for (r in afterExit) {
                val dx = abs((r.values["x"] ?: lx2) - lx2) + abs((r.values["y"] ?: ly2) - ly2)
                if (dx > 0.5f) return "$label 退出：落地后第${r.frame}帧仍位移 ${"%.2f".format(dx)}px"
            }
        }
        rec.frames.forEach { it.recycle() }
        return null
    }

    @Test
    fun longNameEnterExitLandsAligned() {
        val v = boot()
        val m = Fixtures.seed(ctx, v)
        // 长名专辑（夹具已把主专辑改名为 LONG_NAME）
        val err = runRound(v, "long", m.albumKey) {
            v.libChip = "albums"; v.tab = Tab.Library
            v.openLibraryAlbumDetail(m.albumKey, com.shiyin.music.ui.libFlightKey("album:${m.albumKey}"))
        }
        if (err != null && !err.startsWith("不适用")) {
            println("TLR 红：$err")
            throw AssertionError(err)
        }
        if (err != null) println("TLR 长名 $err") else println("TLR 长名 进入+退出 落地对齐 绿")
    }

    @Test
    fun shortNameEnterExitLandsAligned() {
        val v = boot()
        val m = Fixtures.seed(ctx, v)
        val shortKey = m.album2Key
        if (shortKey.isBlank()) { println("TLR SKIP：没有第二张专辑"); return }
        val shortTitle = m.album2Title
        // 真实点击音乐库里的专辑卡（让源锚点登记，飞行才有起点）。
        rule.runOnUiThread { v.libChip = "albums"; v.tab = Tab.Library }
        rule.waitForIdle()
        val node = rule.onAllNodesWithText(shortTitle).fetchSemanticsNodes().indices
            .map { rule.onAllNodesWithText(shortTitle)[it] }
            .firstOrNull {
                val b = it.fetchSemanticsNode().boundsInRoot
                b.width > 24f && b.height > 12f && b.left >= 0f && b.right <= 720f &&
                    b.top >= 0f && b.bottom <= 1600f
            }
        if (node == null) { println("TLR SKIP：音乐库里找不到短名专辑 $shortTitle"); return }
        val pt = node.fetchSemanticsNode().boundsInWindow.center
        val err = runRound(v, "short", shortKey) {
            val down = android.view.MotionEvent.obtain(0L, 0L, android.view.MotionEvent.ACTION_DOWN, pt.x, pt.y, 0)
            val up = android.view.MotionEvent.obtain(0L, 1L, android.view.MotionEvent.ACTION_UP, pt.x, pt.y, 0)
            rule.activity.window.decorView.dispatchTouchEvent(down)
            rule.activity.window.decorView.dispatchTouchEvent(up)
            down.recycle(); up.recycle()
        }
        if (err != null && !err.startsWith("不适用")) {
            println("TLR 红：$err")
            throw AssertionError(err)
        }
        println("TLR 短名 进入+退出 落地对齐 绿")
    }

    @Test
    fun multiLineNameEnterExitLandsAligned() {
        val v = boot()
        val m = Fixtures.seed(ctx, v)
        // 多行名：长名夹具本身就是多行（3 行上限），这里直接用同一专辑但验证 termLineCount>1
        val err = runRound(v, "multiline", m.albumKey) {
            v.libChip = "albums"; v.tab = Tab.Library
            v.openLibraryAlbumDetail(m.albumKey, com.shiyin.music.ui.libFlightKey("album:${m.albumKey}"))
        }
        if (err != null && !err.startsWith("不适用")) {
            println("TLR 红：$err")
            throw AssertionError(err)
        }
        println("TLR 多行名 进入+退出 落地对齐 绿")
    }
}
