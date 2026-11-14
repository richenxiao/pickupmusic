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
                (r.right.value - r.left.value) >= 1f && (r.bottom.value - r.top.value) >= 1f && r.left.value >= 0f && r.right.value <= 360f && r.top.value >= 0f && r.bottom.value <= 800f
            }

    /** 真实触摸注入（px 坐标），与手工 adb tap 同一条链路。 */
    private fun rawClick(x: Float, y: Float) {
        val down = android.view.MotionEvent.obtain(0L, 0L, android.view.MotionEvent.ACTION_DOWN, x, y, 0)
        val up = android.view.MotionEvent.obtain(0L, 1L, android.view.MotionEvent.ACTION_UP, x, y, 0)
        rule.runOnUiThread {
            rule.activity.window.decorView.dispatchTouchEvent(down)
            rule.activity.window.decorView.dispatchTouchEvent(up)
        }
        down.recycle(); up.recycle()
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

    /**
     * 任务 B 验证：不对称图案封面在飞行全程**相对位置不变**（刚体卡片，无拉近/变形）。
     *
     * 封面夹具临时改写为「品红底 + 左 1/4 蓝带 + 右上 1/4 黄块」（蓝/黄都不会出现在
     * 背景里），在 q≈0/.25/.5/.75/1 五帧上量两个标记块的**相对质心**，进入/退出
     * 两个方向的五帧都必须一致；跑完删除图案文件，让下次 seed 恢复纯色夹具。
     */
    @Test
    fun patternConsistency() {
        val v = boot()
        val dir = java.io.File(ctx.filesDir, "fixtures").apply { mkdirs() }
        val f = java.io.File(dir, "cover.png")
        f.delete()
        val bmp = android.graphics.Bitmap.createBitmap(512, 512, android.graphics.Bitmap.Config.ARGB_8888)
        bmp.eraseColor(Fixtures.COVER)
        bmp.setPixels(IntArray(128 * 512) { 0xFF0000CC.toInt() }, 0, 128, 0, 0, 128, 512)
        bmp.setPixels(IntArray(128 * 128) { 0xFFFFFF00.toInt() }, 0, 128, 384, 0, 128, 128)
        f.outputStream().use { bmp.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
        bmp.recycle()
        com.shiyin.music.ui.components.ArtCache.clearAll(ctx)
        try {
            val m = Fixtures.seed(ctx, v)
            rule.runOnUiThread { v.tab = Tab.Library }
            rule.waitForIdle()
            val row = visibleText(m.albumTitle) ?: run {
                println("PAT SKIP: 找不到专辑行")
                return
            }
            val rec = MotionRecorder(rule, out, "PAT")
            rec.begin()
            row.performClick()
            rec.step(2)
            var n = 0
            while (v.detailBusy && n < 150) { rec.step(1); n++ }
            rec.step(5)
            val enterEnd = rec.frames.size
            rule.runOnUiThread { v.requestCloseDetail() }
            rec.step(2)
            n = 0
            while (v.detailBusy && n < 150) { rec.step(1); n++ }
            rec.step(10)
            rec.end()

            // 相对质心：在 flight:cover 矩形内找蓝带/黄块的质心，归一化到 [0,1]。
            fun centroid(frame: Int, l: Int, t: Int, r: Int, b: Int, isBlue: Boolean): Pair<Float, Float>? {
                val bmpF = rec.frames.getOrNull(frame) ?: return null
                val cl = (l + 2).coerceAtLeast(0); val ct = (t + 2).coerceAtLeast(0)
                val cr = (r - 2).coerceAtMost(bmpF.width); val cb = (b - 2).coerceAtMost(bmpF.height)
                if (cr <= cl || cb <= ct) return null
                var sx = 0.0; var sy = 0.0; var cnt = 0
                val px = IntArray(cr - cl)
                for (y in ct until cb) {
                    bmpF.getPixels(px, 0, cr - cl, cl, y, cr - cl, 1)
                    for (x in 0 until cr - cl) {
                        val p = px[x]
                        val rr = p shr 16 and 0xFF; val gg = p shr 8 and 0xFF; val bb = p and 0xFF
                        val hit = if (isBlue) (bb > 150 && rr < 60 && gg < 60)
                            else (rr > 235 && gg > 235 && bb < 30)
                        if (hit) { sx += x + cl; sy += y; cnt++ }
                    }
                }
                if (cnt < 20) return null
                return Pair(
                    (((sx / cnt) - l) / (r - l)).toFloat(),
                    (((sy / cnt) - t) / (b - t)).toFloat(),
                )
            }

            val rows = rec.series("flight:cover").filter { it.values["alb"] == 1f }
            var bad = 0
            for ((seg, range) in listOf("enter" to (0 until enterEnd), "exit" to (enterEnd until rec.frames.size))) {
                val segRows = rows.filter { it.frame in range }
                for (target in listOf(0f, 0.25f, 0.5f, 0.75f, 1f)) {
                    val row = segRows.minByOrNull { kotlin.math.abs((it.values["q"] ?: 0f) - target) } ?: continue
                    val l = (row.values["l"] ?: 0f).toInt(); val t = (row.values["t"] ?: 0f).toInt()
                    val r = (row.values["r"] ?: 0f).toInt(); val b = (row.values["b"] ?: 0f).toInt()
                    val blue = centroid(row.frame, l, t, r, b, true)
                    val yellow = centroid(row.frame, l, t, r, b, false)
                    val ok = blue != null && yellow != null &&
                        kotlin.math.abs(blue.first - 0.125f) < 0.06f && kotlin.math.abs(blue.second - 0.5f) < 0.06f &&
                        kotlin.math.abs(yellow.first - 0.875f) < 0.06f && kotlin.math.abs(yellow.second - 0.125f) < 0.06f
                    if (!ok) bad++
                    println("PAT $seg q=${row.values["q"]} f=${row.frame} blue=$blue yellow=$yellow ${if (ok) "ok" else "**偏位**"}")
                }
            }
            println("PAT ${if (bad == 0) "绿: 图案相对位置全程不变" else "红: $bad 帧图案偏位"}")
        } finally {
            f.delete()
            com.shiyin.music.ui.components.ArtCache.clearAll(ctx)
        }
    }

    /**
     * 退出落地封面消失（用户真机报：有概率）压力复现。
     *
     * 机理嫌疑：detailCoverHiddenKey 在宿主的 SideEffect 里写"null 还源"，
     * 若 t=1 与详情栈弹出同帧，SideEffect 再没机会执行，源行 alpha 恒 0。
     * 判据（每轮退出落定后）：① detailCoverHiddenKey == null；② 源行位置有封面块。
     */
    @Test
    fun exitLandingStress() {
        val v = boot()
        val m = Fixtures.seed(ctx, v)
        // 扫描完成页是**覆盖层**：不点「进入音乐库」时它挡住列表，坐标点击全部落在它上面
        // （2026-11-14 手工 dump 实证：真实点击能开详情，测试点击打不开）。
        runCatching { rule.waitUntil(8_000) { visibleText("进入音乐库") != null } }
        runCatching { visibleText("进入音乐库")?.performClick() }
        runCatching { rule.waitForIdle() }
        rule.runOnUiThread { v.tab = Tab.Library; v.libChip = "albums" }
        runCatching { rule.waitForIdle() }
        runCatching { rule.waitUntil(10_000) { visibleText(m.albumTitle) != null } }
        if (visibleText(m.albumTitle) == null) {
            println("STRESS SKIP: 找不到专辑行")
            return
        }
        var red = 0
        var clicksRetried = 0
        var unreachable = 0
        repeat(12) { round ->
            var opened = false
            var attempts = 0
            // 每次点击前**重新查询节点**：SemanticsNodeInteraction 绑在旧节点上，
            // 上一轮重组后原引用会失效 —— 首点被吞后拿它重试，等于打在死节点上，
            // 20s 等待必然超时（2026-11-14 对照包与当前包同时复现，BUG-9）。
            while (!opened && attempts < 3) {
                val rowNow = visibleText(m.albumTitle)
                if (rowNow == null) {
                    runCatching { rule.waitForIdle() }
                    attempts++
                    continue
                }
                // 用真实触摸注入（与手工点击同一条链路）。Espresso 的 performClick 在这台
                // 环境下对列表行不触发导航（手工 tap 能开，performClick 不能），属测试框架差异。
                val pt = runCatching { rowNow.fetchSemanticsNode().boundsInWindow.center }.getOrNull()
                if (pt != null) rawClick(pt.x, pt.y) else rowNow.performClick()
                opened = runCatching {
                    rule.waitUntil(15_000) { v.openedDetail != null && !v.detailBusy }
                    true
                }.getOrDefault(false)
                if (!opened) {
                    clicksRetried++
                    runCatching { rule.waitForIdle() }
                }
                attempts++
            }
            if (!opened) {
                unreachable++
                println("STRESS 第${round}轮 红: 连续 $attempts 次点击都没打开")
                return@repeat
            }
            rule.runOnUiThread { v.requestCloseDetail() }
            rule.waitUntil(15_000) { v.openedDetail == null && !v.detailBusy }
            rule.waitForIdle()
            val key = v.detailCoverHiddenKey
            if (key != null) {
                red++
                println("STRESS 第${round}轮 红: detailCoverHiddenKey 残留=$key")
            } else {
                println("STRESS 第${round}轮 ok")
            }
        }
        println(
            "STRESS ${if (red == 0 && unreachable == 0) "绿: 12轮退出后 hiddenKey 均已归还（首点重试=$clicksRetried）"
            else "红: hiddenKey 残留=$red 轮、打不开=$unreachable 轮（首点重试=$clicksRetried）"}"
        )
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
