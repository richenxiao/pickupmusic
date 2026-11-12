package com.shiyin.music.anim

import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.compose.ui.test.onRoot
import com.shiyin.music.ui.AnimProbe
import java.io.File
import kotlin.math.abs
import kotlin.math.hypot

/** 截图里一块同色区域（像素证据的基本单位）。 */
data class Block(val left: Int, val top: Int, val right: Int, val bottom: Int) {
    val cx: Float get() = (left + right) / 2f
    val cy: Float get() = (top + bottom) / 2f
    val w: Int get() = right - left
    val h: Int get() = bottom - top
    val area: Int get() = w * h
    override fun toString() = "Block(cx=%.0f cy=%.0f %dx%d)".format(cx, cy, w, h)
}

/**
 * 逐帧录制器。
 *
 * 时钟：`mainClock.autoAdvance = false`，每步 `advanceTimeByFrame()`（16ms 一帧）。
 * 这样帧是确定的，和设备卡不卡无关；真机帧率另议（本任务不测性能）。
 *
 * 两类证据都在这里产出：
 *  · 像素证据 —— [frames] 里的截图，按纯色找块（[findBlocks]）；
 *  · 探针证据 —— [rows]，读自绘制路径内部（见 AnimProbe）。
 */
class MotionRecorder(
    private val rule: AndroidComposeTestRule<*, *>,
    private val outDir: File? = null,
    private val tag: String = "rec",
    /**
     * 指定截图来源视图（通常是 `activity.window.decorView`）。
     *
     * 为什么需要：播放页是**独立窗口**，屏上同时存在两个 Compose root，
     * `onRoot()` 会报 "Expected exactly 1 node but found 2"。直接画主窗口的
     * DecorView 还能顺带保证"只测主窗口里的飞行层"。
     */
    private val mainView: (() -> android.view.View?)? = null,
) {
    val frames = ArrayList<Bitmap>()
    val rows get() = AnimProbe.rows()

    private fun capture(): Bitmap {
        val v = mainView?.invoke()
        if (v != null && v.width > 0 && v.height > 0) {
            val bmp = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
            val canvas = android.graphics.Canvas(bmp)
            rule.runOnUiThread { v.draw(canvas) }
            return bmp
        }
        return rule.onRoot().captureToImage().asAndroidBitmap()
    }

    /** 开始冻结时钟并打开探针。 */
    fun begin() {
        rule.mainClock.autoAdvance = false
        AnimProbe.clear()
        AnimProbe.frame = 0
        AnimProbe.enabled = true
    }

    /** 逐帧推进；每帧先写帧号再走一帧，截图后才回调（回调里能拿到这一帧的位图）。 */
    fun step(n: Int, onFrame: ((Int, Bitmap) -> Unit)? = null) {
        repeat(n) {
            val f = frames.size
            AnimProbe.frame = f
            rule.mainClock.advanceTimeByFrame()
            val bmp = capture()
            frames += bmp
            if (outDir != null) {
                File(outDir, "%s_%03d.png".format(tag, f)).outputStream().use {
                    bmp.compress(Bitmap.CompressFormat.PNG, 100, it)
                }
            }
            onFrame?.invoke(f, bmp)
        }
    }

    fun end() {
        AnimProbe.enabled = false
        AnimProbe.frame = -1
        // 落盘探针：红灯要能指着"哪一帧哪个值"说话，不能只有一句结论。
        dumpProbe()
    }

    /** 把本次录制的所有探针行写到 `outDir/probe_<tag>.txt`（adb pull 可取）。 */
    fun dumpProbe() {
        val dir = outDir ?: return
        val f = java.io.File(dir, "probe_$tag.txt")
        f.bufferedWriter().use { w ->
            for (r in rows) {
                val sb = StringBuilder()
                sb.append(r.frame).append('\t').append(r.key).append('\t')
                sb.append(r.values.entries.joinToString(" ") { (k, v) -> "$k=$v" })
                w.write(sb.toString())
                w.newLine()
            }
        }
        println("PROBE[$tag] 探针已写入 ${f.absolutePath}（${rows.size} 行）")
    }

    // ── 探针查询 ─────────────────────────────────────────────
    fun series(key: String): List<AnimProbe.Row> = rows.filter { it.key == key }.sortedBy { it.frame }

    fun value(key: String, name: String): List<Pair<Int, Float>> =
        series(key).mapNotNull { r -> r.values[name]?.let { r.frame to it } }

    // ── 像素查询 ─────────────────────────────────────────────
    fun blocks(frameIdx: Int, argb: Int, tol: Int = 48, minArea: Int = 120): List<Block> =
        findBlocks(frames[frameIdx], argb, tol, minArea)
}

/**
 * 按颜色找连通块。降采样 step 像素再 4 邻域泛洪，够用且快。
 * minArea 用来滤掉抗锯齿边缘的零散像素。
 */
fun findBlocks(bmp: Bitmap, argb: Int, tol: Int = 48, minArea: Int = 120, step: Int = 2): List<Block> {
    val tr = argb shr 16 and 0xFF
    val tg = argb shr 8 and 0xFF
    val tb = argb and 0xFF
    return components(bmp, minArea, step) { p ->
        val d = abs((p shr 16 and 0xFF) - tr) + abs((p shr 8 and 0xFF) - tg) + abs((p and 0xFF) - tb)
        d <= tol
    }
}

/**
 * 按**色相**找块：飞行/淡出过程中纯色会被整体 alpha 稀释（例如 0.4 的青色叠在米色上
 * 变成浅青），绝对 RGB 距离会漏掉它，但色相不变。E5 的退出段整页淡出，必须用这套。
 */
fun findBlocksHue(
    bmp: Bitmap,
    argb: Int,
    hueTol: Float = 22f,
    minSat: Float = 0.30f,
    minArea: Int = 300,
    step: Int = 2,
): List<Block> {
    val targetHue = hueOf(argb shr 16 and 0xFF, argb shr 8 and 0xFF, argb and 0xFF)
    return components(bmp, minArea, step) { p ->
        val r = p shr 16 and 0xFF; val g = p shr 8 and 0xFF; val b = p and 0xFF
        val max = maxOf(r, g, b); val min = minOf(r, g, b)
        if (max < 40) return@components false
        val sat = (max - min).toFloat() / max
        if (sat < minSat) return@components false
        val h = hueOf(r, g, b)
        var d = abs(h - targetHue)
        if (d > 180f) d = 360f - d
        d <= hueTol
    }
}

private fun hueOf(r: Int, g: Int, b: Int): Float {
    val max = maxOf(r, g, b); val min = minOf(r, g, b)
    val d = (max - min).toFloat()
    if (d == 0f) return 0f
    val h = when (max) {
        r -> 60f * (((g - b) / d) % 6f)
        g -> 60f * (((b - r) / d) + 2f)
        else -> 60f * (((r - g) / d) + 4f)
    }
    return if (h < 0f) h + 360f else h
}

private fun components(bmp: Bitmap, minArea: Int, step: Int, hitAt: (Int) -> Boolean): List<Block> {
    // 一次性取整张像素：逐点 getPixel 是 JNI 调用，360x800 的网格每帧三十万次，太慢。
    val all = IntArray(bmp.width * bmp.height)
    bmp.getPixels(all, 0, bmp.width, 0, 0, bmp.width, bmp.height)
    val w = bmp.width / step
    val h = bmp.height / step
    val hit = BooleanArray(w * h)
    for (gy in 0 until h) {
        val srcRow = gy * step * bmp.width
        val dstRow = gy * w
        for (gx in 0 until w) {
            if (hitAt(all[srcRow + gx * step])) hit[dstRow + gx] = true
        }
    }
    val seen = BooleanArray(w * h)
    val out = ArrayList<Block>()
    val stack = ArrayDeque<Int>()
    for (start in hit.indices) {
        if (!hit[start] || seen[start]) continue
        var minX = Int.MAX_VALUE; var minY = Int.MAX_VALUE
        var maxX = -1; var maxY = -1
        var count = 0
        stack.clear(); stack.addLast(start); seen[start] = true
        while (stack.isNotEmpty()) {
            val idx = stack.removeLast()
            val x = idx % w; val y = idx / w
            count++
            if (x < minX) minX = x; if (x > maxX) maxX = x
            if (y < minY) minY = y; if (y > maxY) maxY = y
            // 4 邻域
            if (x > 0) { val n = idx - 1; if (hit[n] && !seen[n]) { seen[n] = true; stack.addLast(n) } }
            if (x < w - 1) { val n = idx + 1; if (hit[n] && !seen[n]) { seen[n] = true; stack.addLast(n) } }
            if (y > 0) { val n = idx - w; if (hit[n] && !seen[n]) { seen[n] = true; stack.addLast(n) } }
            if (y < h - 1) { val n = idx + w; if (hit[n] && !seen[n]) { seen[n] = true; stack.addLast(n) } }
        }
        if (count * step * step >= minArea) {
            out += Block(minX * step, minY * step, (maxX + 1) * step, (maxY + 1) * step)
        }
    }
    return out
}

/** 真正的封面块：排除画面边缘/抗锯齿留下的细条（实测 298x2 的青色细条被 A6 当成第二张封面）。 */
fun coverBlocks(bmp: Bitmap, argb: Int): List<Block> =
    findBlocks(bmp, argb).filter { it.w >= 12 && it.h >= 12 && it.area >= 900 }

/** 淡出/半透明场景的封面块（色相通道）——E5 退出整页淡出时必须用它。 */
fun coverBlocksHue(bmp: Bitmap, argb: Int): List<Block> =
    findBlocksHue(bmp, argb).filter { it.w >= 12 && it.h >= 12 && it.area >= 900 }

// ── 断言 ────────────────────────────────────────────────────────────────
// 每条返回 null 表示通过，否则返回一句话说明失败在哪一帧、差多少。

/** A1 轨迹：飞行体从 S 到 T，进度逐帧单调不减；单帧跳变 ≤ 总路径×0.35；偏离直线 ≤ max(24dp,15%|ST|)。
 *
 * 关于跳变阈值：任务书原写"相邻帧跳变 ≤ 平均步长的 3 倍"。实测**不成立**——
 * 曲线是 cubic-bezier(0.2,0,0,1)（Motion.Standard），中段斜率可达全段均值的 3~4 倍，
 * 拿 3×均值当上界会把正常的缓动中段判成"瞬移"（E3 实测：48 帧均值 15.9px，
 * 中段单帧 60~75px，截图看是连续放大上移，不是跳）。改为按**总路径比例**设界：
 * 真正的瞬移是一帧走完几乎整条路径（~100%），0.35× 仍能稳稳抓到，且与缓动无关。
 */
fun assertTrack(id: String, pts: List<Pair<Float, Float>>, density: Float): String? {
    SampleLog.put("A1", pts.size)
    if (pts.size < 3) return "A1[$id] 采样点不足 (${pts.size})"
    val (sx, sy) = pts.first()
    val (tx, ty) = pts.last()
    val len = hypot(tx - sx, ty - sy)
    if (len < 1f) return "A1[$id] 起终点重合，看不出轨迹"
    val ux = (tx - sx) / len; val uy = (ty - sy) / len
    val prog = pts.map { ((it.first - sx) * ux + (it.second - sy) * uy) }
    val steps = prog.zipWithNext { a, b -> b - a }
    val tolDev = maxOf(24f * density, 0.15f * len)

    steps.forEachIndexed { i, d ->
        if (d < -0.005f * len) return "A1[$id] 第${i + 1}帧进度倒退 %.2fpx".format(-d)
    }
    steps.forEachIndexed { i, d ->
        if (d > len * 0.35f) return "A1[$id] 第${i + 1}帧跳变 %.1fpx > 总路径 %.0f×0.35".format(d, len)
    }
    pts.forEachIndexed { i, (x, y) ->
        val dev = abs(-(x - sx) * uy + (y - sy) * ux)
        if (dev > tolDev) return "A1[$id] 第${i}帧偏离直线 %.1fpx @(%.0f,%.0f) > 容差 %.1fpx（首=(%.0f,%.0f) 末=(%.0f,%.0f)）"
            .format(dev, x, y, tolDev, sx, sy, tx, ty)
    }
    return null
}

/** A2 文字：字号单调趋向终点；可见实例数 ≤1；色相单向。 */
fun assertText(id: String, rec: MotionRecorder, key: String): String? {
    val s = rec.value(key, "sx")
    SampleLog.put("A2", s.size)
    if (s.size < 3) return "A2[$id] 探针样本不足 (${s.size})"
    val vals = s.map { it.second }
    val rising = vals.last() > vals.first()
    vals.zipWithNext { a, b ->
        if (rising && b < a - 1e-3f) return "A2[$id] 字号缩放回退 @$a→$b"
        if (!rising && b > a + 1e-3f) return "A2[$id] 字号缩放回退 @$a→$b"
    }
    // 单调还不够：中点直接跳到终点值也必须抓到 —— 用相邻帧步长上界。
    val steps = vals.zipWithNext { a, b -> abs(b - a) }
    val avg = steps.average().toFloat()
    val span = abs(vals.last() - vals.first())
    steps.forEachIndexed { i, d ->
        if (span > 1e-3f && d > maxOf(avg * 3f, span * 0.5f)) {
            return "A2[$id] 第${i + 1}帧缩放突变 %.3f（总跨度 %.3f）".format(d, span)
        }
    }
    return null
}

/**
 * A5 落地无突变：文字飞行**最后一帧**的落点，与详情端静止标题的位置（终态锚点）相差
 * 不得超过 max(1px, 总路径×3%)。
 *
 * 为什么不是"必须 p≈1"：文字飞行层在 `animateTo(1f)` 返回后的同一帧就被移除，
 * p=1.0 那一帧往往根本没被绘制，最后一帧记录到的 p 通常是 0.97~0.99。要求 p≈1
 * 会让 A5 对**每一种**注入都报红（实测自检五条全被 A5 抓到，等于它没在分辨任何东西）。
 * 改用"残差 ≤ 3%路径"：M5 注入的 20dp 偏移在 320dpi 上是 40px，远大于该容差。
 */
fun assertLanding(rec: MotionRecorder, key: String): String? {
    val s = rec.series(key)
    SampleLog.put("A5", s.size)
    if (s.isEmpty()) return "A5[$key] 无探针记录"
    val last = s.last()
    val p = last.values["p"] ?: return "A5[$key] 探针缺 p"
    val x = last.values["x"] ?: return "A5[$key] 探针缺 x"
    val y = last.values["y"] ?: return "A5[$key] 探针缺 y"
    // 按方向取锚：p≈1 是进入落定 → 对终态锚点；p≈0 是退出飞回 → 对起点锚点。
    val ex: Float
    val ey: Float
    if (p >= 0.5f) {
        ex = last.values["ex"] ?: return "A5[$key] 探针缺 ex"
        ey = last.values["ey"] ?: return "A5[$key] 探针缺 ey"
    } else {
        ex = last.values["sx0"] ?: return "A5[$key] 探针缺 sx0"
        ey = last.values["sy0"] ?: return "A5[$key] 探针缺 sy0"
    }
    val first = s.first()
    val pathLen = hypot(
        (if (p >= 0.5f) ex else first.values["ex"] ?: ex) - (first.values["x"] ?: ex),
        (if (p >= 0.5f) ey else first.values["ey"] ?: ey) - (first.values["y"] ?: ey),
    )
    val d = hypot(x - ex, y - ey)
    val tol = maxOf(1f, pathLen * 0.03f)
    return if (d > tol) {
        "A5[$key] 落点残差 %.1fpx > 容差 %.1fpx（p=%.3f 路径长=%.0f）".format(d, tol, p, pathLen)
    } else {
        null
    }
}

/**
 * A1（文字版）：把探针记录的 (x,y) 当作轨迹点交给 [assertTrack]。
 * M1 注入的是**歌手名的轨迹偏离**，必须对文字序列判 A1 —— 只对封面像素判会漏掉它。
 */
fun trackPoints(rec: MotionRecorder, key: String): List<Pair<Float, Float>> {
    val s = rec.series(key)
    val xs = s.associate { it.frame to it.values["x"] }
    return s.mapNotNull { r ->
        val x = xs[r.frame] ?: return@mapNotNull null
        val y = r.values["y"] ?: return@mapNotNull null
        x to y
    }
}

/**
 * 同上，但**只取 [from, to] 帧窗内的点**。
 *
 * 必须按帧窗裁剪：同一条文字探针在一次录制里会被**两条方向相反**的飞行复用（进入 + 退出），
 * 不裁的话 A1 会把「进入末点 → 退出首点」当成一次倒退（实测 3.97px 假红）。
 */
fun trackPoints(rec: MotionRecorder, key: String, from: Int, to: Int): List<Pair<Float, Float>> {
    val s = rec.series(key).filter { it.frame in from..to }
    val xs = s.associate { it.frame to it.values["x"] }
    return s.mapNotNull { r ->
        val x = xs[r.frame] ?: return@mapNotNull null
        val y = r.values["y"] ?: return@mapNotNull null
        x to y
    }
}

/** 帧 [f] 在 [anchor] 矩形内的暗像素占比（文字一定是暗色）。 */
private fun darkRatio(
    rec: MotionRecorder,
    anchor: com.shiyin.music.ui.TextAnchor,
    f: Int,
): Float {
    if (f < 0 || f >= rec.frames.size) return 0f
    val b = rec.frames[f]
    val x0 = anchor.x.toInt().coerceAtLeast(0)
    val y0 = anchor.y.toInt().coerceAtLeast(0)
    val x1 = (anchor.x + anchor.width).toInt().coerceAtMost(b.width)
    val y1 = (anchor.y + anchor.height).toInt().coerceAtMost(b.height)
    if (x1 <= x0 || y1 <= y0) return 0f
    // 一次 getPixels 取整块：逐点 getPixel 是 JNI 调用，几千点也会明显拖慢测试。
    val w = x1 - x0
    val h = y1 - y0
    val px = IntArray(w * h)
    b.getPixels(px, 0, w, x0, y0, w, h)
    var dark = 0
    for (p in px) {
        val lum = (android.graphics.Color.red(p) * 299 + android.graphics.Color.green(p) * 587 +
            android.graphics.Color.blue(p) * 114) / 1000
        if (lum < 110) dark++
    }
    return dark.toFloat() / px.size
}

/**
 * A26 的反向自检：点击前那一帧，同一个矩形里**必须**真的有字。
 *
 * 没有这条，A26 可能是"矩形取歪了/名字根本不在那儿"的假绿。
 */
fun darkPresent(
    rec: MotionRecorder,
    anchor: com.shiyin.music.ui.TextAnchor,
    from: Int,
    to: Int,
): String? {
    SampleLog.put("A26", (to - from + 1).coerceAtLeast(0))
    if (anchor.width <= 0f || anchor.height <= 0f) return "A26 自检：源锚点尺寸为 0（未登记）"
    for (f in from..to) {
        if (darkRatio(rec, anchor, f) > 0.006f) return null
    }
    return "A26 自检：[$from,$to] 帧里源位置一直是空的 —— 矩形取歪了或名字不在那儿，A26 的绿不算数"
}

/** A6 同一封面每帧可见色块数 ≤1。 */
fun assertSingleCover(id: String, rec: MotionRecorder, argb: Int, from: Int, to: Int): String? {
    SampleLog.put("A6", (to - from + 1).coerceAtLeast(0))
    for (f in from..to) {
        val bs = coverBlocks(rec.frames[f], argb)
        if (bs.size > 1) return "A6[$id] 第${f}帧出现 ${bs.size} 块封面 $bs"
    }
    return null
}

/**
 * A6 的**基线版**：飞行期间同色块数不得超过"点击前那一帧"的块数。
 *
 * 为什么需要另一版：`assertSingleCover` 硬编码"只能有 1 块"，可同一个颜色本来就可能
 * 合法地出现在屏幕别处 —— 实测 E11 歌手页的「热门」两行就是**同一张专辑**的封面，
 * 于是第 0 帧合法地有 3 块（热门两行 + 专辑栏那张卡，后者随即被飞行体接管）。
 * 那是静态 UI 不是叠影，可硬编码版会判红。
 *
 * 判据换成"起飞后不得**多出一份**"：真叠影（起点/终点同时可见、或多画一份 overlay 副本，
 * 见首页那次 480×480 双影）必然让块数 +1，照样抓得到；而合法静态副本一直是那么多。
 * 调用方必须**先录一帧点击前的画面**当基线（[baselineFrame]）。
 */
fun assertNoNewCover(
    id: String,
    rec: MotionRecorder,
    argb: Int,
    baselineFrame: Int,
    from: Int,
    to: Int,
): String? {
    SampleLog.put("A6", (to - from + 1).coerceAtLeast(0))
    val base = coverBlocks(rec.frames[baselineFrame], argb).size
    for (f in from..to) {
        val bs = coverBlocks(rec.frames[f], argb)
        if (bs.size > base) {
            return "A6[$id] 第${f}帧同色封面块 ${bs.size} 个 > 点击前基线 $base 个 $bs（多出一份=叠影）"
        }
    }
    return null
}

/**
 * A3 进入时详情元素不得提前出现：第 index 个元素在 `0.3d + index*45ms` 之前 alpha 应 ≤0.02。
 * 实测依据：`Staggered` 的进入延迟就是 `(d*EnterStaggerStartF + index*StaggerMs)`。
 * 容差 [tolFrames] 帧，用来吸收"第一个采样帧"的边界。
 */
fun assertStaggerEnter(rec: MotionRecorder, frameMs: Float = 16f, tolFrames: Int = 2): String? {
    val d = com.shiyin.music.ui.theme.Motion.FlightMs.toFloat()
    val keys = rec.rows.map { it.key }.filter { it.startsWith("detail:#") }.distinct()
    var checked = 0
    if (keys.isEmpty()) return "A3 没有 detail:#* 探针记录 —— Staggered 没被走到或探针没挂上"
    for (k in keys) {
        val index = k.removePrefix("detail:#").toIntOrNull() ?: continue
        val series = rec.value(k, "alpha").sortedBy { it.first }
        if (series.isEmpty()) continue
        checked += series.size
        // 允许出现的最早帧 = (0.3d + index*45ms) / 帧时长
        val allowMs = d * com.shiyin.music.ui.theme.Motion.EnterStaggerStartF +
            index * com.shiyin.music.ui.theme.Motion.StaggerMs
        val allowFrame = (allowMs / frameMs).toInt() - tolFrames
        series.forEach { (f, a) ->
            if (f < allowFrame && a > 0.02f) {
                return "A3[$k] 第${f}帧 alpha=%.3f 已可见，但最早应到第${allowFrame}帧".format(a)
            }
        }
    }
    SampleLog.put("A3", checked)
    return null
}

/**
 * A4 退出编排：
 *  ① 退出开始时至少有一个可见的详情元素在**前 2 帧内**开始淡出（证明退场动画立刻起了）；
 *  ② 没有任何元素 alpha 回升；
 *  ③ 背景（scrim）必须**等 0.25d 之后**才开始淡 —— 前 6 帧 alpha ≥ 0.95，且之后必须真的降到 <0.5。
 *
 * ③ 是 M8 的判据：M8 让背景第 0 帧就淡，前几帧 alpha 会明显低于 1。
 */
fun assertExitOrder(rec: MotionRecorder, exitBase: Int): String? {
    val keys = rec.rows.map { it.key }.filter { it.startsWith("detail:#") }.distinct()
    if (keys.isEmpty()) return "A4 没有 detail:#* 探针记录"
    var started = false
    var visible = 0
    for (k in keys) {
        val series = rec.value(k, "alpha").sortedBy { it.first }.filter { it.first >= exitBase }
        if (series.size < 3) continue
        if (series.first().second < 0.5f) continue
        visible++
        series.zipWithNext { a, b ->
            if (b.second > a.second + 0.01f) {
                return "A4[$k] 退出中 alpha 回升 @${a.second}→${b.second}"
            }
        }
        if (series.take(3).any { it.second < series.first().second - 0.01f }) started = true
    }
    if (visible == 0) return "A4 没有在退出时可见的 detail 元素可判"
    if (!started) return "A4 没有任何元素在前 2 帧内开始淡出"

    val scrim = rec.value("overlay:scrim", "alpha").sortedBy { it.first }
        .filter { it.first >= exitBase }
    if (scrim.size < 4) return "A4 背景探针样本不足 (${scrim.size})"
    val head = scrim.filter { it.first <= exitBase + 5 }
    val low = head.firstOrNull { it.second < 0.95f }
    if (low != null) {
        return "A4 背景在第${low.first}帧(退出后${low.first - exitBase}帧)已降到 %.2f，应等 0.25d".format(low.second)
    }
    if (scrim.last().second > 0.5f) {
        return "A4 背景到退出末帧仍未淡出 (%.2f)".format(scrim.last().second)
    }
    return null
}

/** 兼容旧调用：只判元素部分。 */
fun assertStaggerExit(rec: MotionRecorder, exitBase: Int): String? {
    val keys = rec.rows.map { it.key }.filter { it.startsWith("detail:#") }.distinct()
    if (keys.isEmpty()) return "A4 没有 detail:#* 探针记录"
    var checked = 0
    for (k in keys) {
        val series = rec.value(k, "alpha").sortedBy { it.first }.filter { it.first >= exitBase }
        if (series.size < 3) continue
        checked++
        // 退出开始时该元素应处于可见态（否则这条对它无意义）
        if (series.first().second < 0.5f) continue
        val dropped = series.take(4).any { it.second < series.first().second - 0.01f }
        if (!dropped) {
            SampleLog.put("A4", checked)
            return "A4[$k] 退出后前 4 帧 alpha 未下降（首=%s）".format(series.take(4))
        }
    }
    SampleLog.put("A4", checked)
    return if (checked == 0) "A4 没有在退出时可见的 detail 元素可判" else null
}

/** 两帧差异像素占比（用于"画面是否已稳定"）。 */
fun frameDiffRatio(a: Bitmap, b: Bitmap, topExcludePx: Int = 0, tol: Int = 72): Float {
    if (a.width != b.width || a.height != b.height) return 1f
    val w = a.width
    val h = a.height
    val pa = IntArray(w * h); val pb = IntArray(w * h)
    a.getPixels(pa, 0, w, 0, 0, w, h)
    b.getPixels(pb, 0, w, 0, 0, w, h)
    var diff = 0
    var total = 0
    for (y in topExcludePx until h) {
        val row = y * w
        for (x in 0 until w) {
            total++
            val p = pa[row + x]; val q = pb[row + x]
            val d = abs((p shr 16 and 0xFF) - (q shr 16 and 0xFF)) +
                abs((p shr 8 and 0xFF) - (q shr 8 and 0xFF)) +
                abs((p and 0xFF) - (q and 0xFF))
            if (d > tol) diff++
        }
    }
    return if (total == 0) 1f else diff.toFloat() / total
}

/**
 * A9 退出干净：退出结束后的帧必须和**进入前**那一帧几乎逐像素一致（背景不残留、无飞行体）。
 * 顶端 120px（状态栏时钟）不计入；差异像素占比 ≤ [maxDiff]。
 */
fun assertExitClean(rec: MotionRecorder, topExcludePx: Int = 120, maxDiff: Float = 0.02f, baselineIndex: Int = 0): String? {
    SampleLog.put("A9", rec.frames.size)
    if (rec.frames.size < 4) return "A9 帧数不足"
    val before = rec.frames[baselineIndex.coerceIn(0, rec.frames.size - 1)]
    val after = rec.frames.last()
    if (before.width != after.width || before.height != after.height) return "A9 截图尺寸不一致"
    val w = before.width
    val h = before.height
    val a = IntArray(w * h); val b = IntArray(w * h)
    before.getPixels(a, 0, w, 0, 0, w, h)
    after.getPixels(b, 0, w, 0, 0, w, h)
    var diff = 0
    var total = 0
    var minX = w; var maxX = 0; var minY = h; var maxY = 0
    for (y in topExcludePx until h) {
        val row = y * w
        for (x in 0 until w) {
            total++
            val p = a[row + x]; val q = b[row + x]
            val d = abs((p shr 16 and 0xFF) - (q shr 16 and 0xFF)) +
                abs((p shr 8 and 0xFF) - (q shr 8 and 0xFF)) +
                abs((p and 0xFF) - (q and 0xFF))
            if (d > 72) {
                diff++
                if (x < minX) minX = x
                if (x > maxX) maxX = x
                if (y < minY) minY = y
                if (y > maxY) maxY = y
            }
        }
    }
    val ratio = if (total == 0) 1f else diff.toFloat() / total
    return if (ratio > maxDiff) {
        "A9 退出后与进入前差异 %.2f%% > %.2f%%（残留/未归位；差异区 x=%d..%d y=%d..%d）"
            .format(ratio * 100, maxDiff * 100, minX, maxX, minY, maxY)
    } else null
}

/**
 * A10 屏外退出：X2（封面已滚出视野）后按返回时——
 *  ① 探针证明退出开始时详情封面中心在屏幕外（真实位置，不是被夹边）；
 *  ② 退出前 2 帧不得出现贴边的封面色块（夹边/整体淡出都不合格）；
 *  ③ 之后必须看到封面块从屏外进来并落回列表行附近（不能"整体淡出/下滑"）。
 */
fun assertOffscreenExit(rec: MotionRecorder, argb: Int, exitBase: Int): String? {
    SampleLog.put("A10", (rec.frames.size - exitBase).coerceAtLeast(0))
    val pos = rec.series("detail:coverPos").filter { it.frame <= exitBase }.lastOrNull()
        ?: return "A10 没有 detail:coverPos 探针记录"
    val h = rec.frames.first().height.toFloat()
    // 元素存在性：滚出视野被 LazyColumn 回收后，同 id 元素**不存在**——按规则允许整层淡出。
    val present = rec.series("detail:coverPresent").filter { it.frame <= exitBase }.lastOrNull()
        ?.values?.get("present") ?: 0f
    if (present > 0.5f) {
        val top = pos.values["top"] ?: return "A10 探针缺 top"
        val bottom = pos.values["bottom"] ?: return "A10 探针缺 bottom"
        val centre = (top + bottom) / 2f
        if (centre in 0f..h) {
            return "A10 退出开始时封面中心 y=%.0f 仍在屏内（0..%.0f）—— 起点被夹住".format(centre, h)
        }
    }
    // 元素不存在时允许淡出，但**不允许伪造一个贴边的封面块**（M10 夹边注入仍须被抓到）。
    val from = exitBase + 1
    val to = exitBase + 2
    if (present > 0.5f) {
        for (f in from..to) {
            if (f >= rec.frames.size) break
            val edge = coverBlocksHue(rec.frames[f], argb).firstOrNull { it.top < 20 || it.bottom > rec.frames[f].height - 20 }
            if (edge != null) return "A10 第${f}帧封面被夹在屏幕边缘 $edge"
        }
    } else {
        // 元素已被回收（整体淡出）：退场前 10 帧内**不允许出现伪造的封面色块**。
        // 正常淡出时这一窗口里没有封面；M10 伪造的夹边块时序可能晚 1–2 帧，不能只看 +1/+2。
        // 小于 100×100 的块是背景页列表里本来就有的小封面（首页卡片/列表行），不算伪造。
        val end = minOf(exitBase + 10, rec.frames.size - 1)
        for (f in from..end) {
            val b = coverBlocksHue(rec.frames[f], argb)
                .filter { it.w >= 100 && it.h >= 100 }
                .maxByOrNull { it.area }
            if (b != null) return "A10 第${f}帧元素已不存在却画出了封面块 $b（伪造/夹边）"
        }
    }

    val later = (exitBase + 3 until rec.frames.size).mapNotNull { f ->
        val b = coverBlocksHue(rec.frames[f], argb)
            .filter { it.w >= 100 && it.h >= 100 }
            .maxByOrNull { it.area } ?: return@mapNotNull null
        Triple(f, b.cx, b.cy)
    }
    if (later.isEmpty()) return "A10 退出后封面再没出现（像是整体淡出/下滑，而不是飞回）"
    val last = later.last()
    if (last.third < 300f) return "A10 封面最后停在 y=%.0f，没落回列表行".format(last.third)
    return null
}

/**
 * A11 落地交接：飞行层终态与详情真实文字必须**同尺寸/同行数/同位置**，并且交接那一帧
 * 文字区域的像素差 ≤ [pixelMax]。
 *
 * 为什么是"取最接近终态的飞行帧 vs 最接近它的可见详情帧"：进入时详情文字在飞行结束后
 * 出现（帧号更大），退出时详情文字在飞行层出现前仍在（帧号更小）；两个方向用最近帧即
 * 可对齐同一交接点，不必让调用方区分方向。
 *
 * 0 样本一律报红（没测到 ≠ 通过）。
 */
fun assertHandoff(
    rec: MotionRecorder,
    flyerKey: String = "text:title",
    detailKey: String = "detail:title",
    posTolPx: Float = 2f,
    fontTolSp: Float = 0.4f,
    pixelMax: Float = 0.12f,
): String? {
    val fly = rec.series(flyerKey)
    val detail = rec.series(detailKey)
    SampleLog.put("A11", minOf(fly.size, detail.size))
    if (fly.isEmpty()) return "A11 无飞行探针样本 (0)"
    if (detail.isEmpty()) return "A11 无详情文字探针样本 (0)"
    val flyer = fly.maxByOrNull { it.values["p"] ?: -1f } ?: return "A11 飞行探针缺 p"
    val visible = detail.filter { (it.values["alpha"] ?: 0f) > 0.5f }
    if (visible.isEmpty()) return "A11 详情文字没有可见样本 (0)"
    val det = visible.minByOrNull { abs(it.frame - flyer.frame) }!!

    val dFont = det.values["fontSizeSp"] ?: return "A11 详情探针缺 fontSizeSp"
    val fFont = flyer.values["fontSizeSp"] ?: return "A11 飞行探针缺 fontSizeSp"
    if (abs(fFont - dFont) > maxOf(fontTolSp, dFont * 0.03f)) {
        return "A11 字号不一致：飞行 %.2f / 真实 %.2f".format(fFont, dFont)
    }
    val fLh = flyer.values["lineHeightSp"] ?: -1f
    val dLh = det.values["lineHeightSp"] ?: -1f
    if ((fLh >= 0f) != (dLh >= 0f)) return "A11 行高口径不一致：飞行 $fLh / 真实 $dLh"
    if (fLh >= 0f && dLh >= 0f && abs(fLh - dLh) > 0.35f) {
        return "A11 行高不一致：飞行 %.2f / 真实 %.2f".format(fLh, dLh)
    }
    val dLc = det.values["lineCount"] ?: 0f
    // 前缀模型（22ff828）：飞行体只带前缀（自身排版恒 1 行），行数一致性的正确口径是
    // 飞行体**终态测量**的行数 termLineCount 与真实标题一致；它比不出来才是接缝跳变。
    // 没有 termLineCount 的老探针回退到飞行体自身行数（整段飞行模型）。
    val fLc = flyer.values["termLineCount"] ?: flyer.values["lineCount"] ?: 0f
    if (dLc < 1f) return "A11 详情行数样本为 0"
    if (abs(fLc - dLc) > 0.01f) return "A11 行数不一致：飞行 %.0f 行 / 真实 %.0f 行".format(fLc, dLc)

    val dx = det.values["x"] ?: return "A11 详情探针缺 x"
    val dy = det.values["y"] ?: return "A11 详情探针缺 y"
    val dw = det.values["w"] ?: return "A11 详情探针缺 w"
    val dh = det.values["h"] ?: return "A11 详情探针缺 h"
    val fx = flyer.values["exRoot"] ?: return "A11 飞行探针缺 exRoot"
    val fy = flyer.values["eyRoot"] ?: return "A11 飞行探针缺 eyRoot"
    val fw = flyer.values["tw"] ?: return "A11 飞行探针缺 tw"
    val fh = flyer.values["th"] ?: return "A11 飞行探针缺 th"
    if (abs(fx - dx) > posTolPx || abs(fy - dy) > posTolPx) {
        return "A11 位置不一致：飞行(%.1f,%.1f) / 真实(%.1f,%.1f)".format(fx, fy, dx, dy)
    }
    if (abs(fw - dw) > posTolPx + 1f || abs(fh - dh) > posTolPx + 1f) {
        return "A11 尺寸不一致：飞行 %.1fx%.1f / 真实 %.1fx%.1f".format(fw, fh, dw, dh)
    }

    val fa = flyer.frame
    val fb = det.frame
    if (fa !in rec.frames.indices || fb !in rec.frames.indices) return "A11 交接帧截图缺失 (${fa},${fb})"
    val margin = 8
    val l = minOf(dx, fx).toInt() - margin
    val t = minOf(dy, fy).toInt() - margin
    val r = maxOf(dx + dw, fx + fw).toInt() + margin
    val b = maxOf(dy + dh, fy + fh).toInt() + margin
    val diff = regionDiff(rec.frames[fa], rec.frames[fb], l, t, r, b)
    // 再按 8% 字号缩小（M11）估算出的像素差远大于 0.12；正常残差只有几个百分点。
    println("A11 交接像素差=%.2f%%（帧 %d→%d，矩形 %d,%d-%d,%d）".format(diff * 100, fa, fb, l, t, r, b))
    return if (diff > pixelMax) {
        "A11 交接帧文字区像素差 %.1f%% > %.1f%%（帧 %d→%d）".format(diff * 100, pixelMax * 100, fa, fb)
    } else null
}

/** 两帧在指定矩形内的差异像素占比（RGB 曼哈顿差 > 72 记为不同）。 */
private fun regionDiff(a: Bitmap, b: Bitmap, l: Int, t: Int, r: Int, bt: Int): Float {
    val L = l.coerceAtLeast(0)
    val T = t.coerceAtLeast(0)
    val R = r.coerceAtMost(minOf(a.width, b.width))
    val B = bt.coerceAtMost(minOf(a.height, b.height))
    if (R <= L || B <= T) return 0f
    val w = R - L
    val h = B - T
    val pa = IntArray(w * h)
    val pb = IntArray(w * h)
    a.getPixels(pa, 0, w, L, T, w, h)
    b.getPixels(pb, 0, w, L, T, w, h)
    var diff = 0
    for (i in pa.indices) {
        val p = pa[i]
        val q = pb[i]
        val d = abs((p shr 16 and 0xFF) - (q shr 16 and 0xFF)) +
            abs((p shr 8 and 0xFF) - (q shr 8 and 0xFF)) +
            abs((p and 0xFF) - (q and 0xFF))
        if (d > 72) diff++
    }
    return diff.toFloat() / (w * h)
}

/** A7 只飞被点那行：进入期间，另一行歌手行（已知标记色）必须**每帧都在**且**原地不动**。
 *
 * 为什么用第二块纯色：只截被点那行的话，"别的行也动了"这种坏行为在像素上根本看不出来。
 * 隐藏/位移都会让这块色块消失或移动，两条都会命中。
 */
fun assertOtherRowStatic(
    rec: MotionRecorder,
    argb: Int,
    from: Int,
    to: Int,
    density: Float,
    maxMoveDp: Float = 2f,
): String? {
    if (to < from) return "A7 无可判帧"
    var anchor: Pair<Float, Float>? = null
    var seen = 0
    for (f in from..to) {
        val b = coverBlocksHue(rec.frames[f], argb).maxByOrNull { it.area } ?: continue
        seen++
        if (anchor == null) {
            anchor = b.cx to b.cy
        } else {
            val (x0, y0) = anchor!!
            val d = hypot(b.cx - x0, b.cy - y0)
            if (d > maxMoveDp * density) {
                return "A7 第${f}帧参照行移动 %.1fpx > %.0fdp".format(d, maxMoveDp)
            }
        }
    }
    if (seen == 0) return "A7 全程找不到参照行色块 —— 其余行被隐藏了"
    return null
}

/**
 * A8 写真层级与淡出：写真必须始终在按钮层之下（z 小），且折叠滚动后写真淡出。
 *
 * z 由绘制路径记录（ArtistDetail 写真层 / 按钮层各自的 graphicsLayer），
 * 不是另算一份：写真层正常时画在页内（有效 z=0），按钮层在共享 overlay（z=10）。
 */
fun assertPhotoUnderButtons(rec: MotionRecorder): String? {
    val photo = rec.series("artist:photo")
    val btn = rec.series("artist:btn")
    SampleLog.put("A8", photo.size)
    if (photo.isEmpty()) return "A8 没有 artist:photo 探针记录"
    if (btn.isEmpty()) return "A8 没有 artist:btn 探针记录"
    val btnByFrame = btn.associate { it.frame to it }
    for (p in photo) {
        val b = btnByFrame[p.frame] ?: continue
        val pz = p.values["z"] ?: continue
        val bz = b.values["z"] ?: continue
        if (pz >= bz) return "A8 第${p.frame}帧写真 z=$pz ≥ 按钮 z=$bz（写真压住按钮）"
    }
    photo.firstOrNull { (it.values["collapse"] ?: 0f) > 0.9f && (it.values["alpha"] ?: 1f) > 0.2f }
        ?.let {
            return "A8 第${it.frame}帧写真已折叠 %.2f 但 alpha=%.2f 没淡出".format(
                it.values["collapse"], it.values["alpha"],
            )
        }
    return null
}

/**
 * A21 二次进入/全链路唯一封面：任意一帧，同 id 的大封面块不得超过 1 个。
 * 叠影的典型形态是"详情静态封面已经画出来 + 飞行层还在飞"两块同屏。
 */
fun assertSingleCoverAllFrames(rec: MotionRecorder, argb: Int, minSide: Int = 40): String? {
    SampleLog.put("A21", rec.frames.size)
    rec.frames.forEachIndexed { f, bmp ->
        val blocks = coverBlocks(bmp, argb).filter { it.w >= minSide && it.h >= minSide }
        if (blocks.size > 1) {
            return "A21 第${f}帧同色封面块 ${blocks.size} 个 $blocks（叠影/二次进入未重置）"
        }
    }
    return null
}

/**
 * A21（探针版，手写飞行入口）：飞行层进度 p ∈ (0.02, 0.98) 期间，详情静态封面/写真
 * 的 alpha 必须为 0。两块同时可见就是用户看到的"错位叠成两张"。
 */
fun assertNoDoubleCover(rec: MotionRecorder): String? {
    val manual = rec.series("manual")
    SampleLog.put("A21", manual.size)
    if (manual.isEmpty()) return "A21 没有手写飞行探针记录（0 样本）"
    val alphaByFrame = HashMap<Int, Float>()
    listOf("detail:coverAlpha", "detail:heroAlpha").forEach { k ->
        rec.series(k).forEach { r ->
            val a = r.values["alpha"] ?: return@forEach
            alphaByFrame[r.frame] = maxOf(alphaByFrame[r.frame] ?: 0f, a)
        }
    }
    for (r in manual) {
        val p = r.values["p"] ?: continue
        val a = alphaByFrame[r.frame] ?: continue
        if (p > 0.02f && p < 0.98f && a > 0.05f) {
            return "A21 第${r.frame}帧飞行层 p=%.2f 在飞，详情静态封面 alpha=%.2f 仍可见（叠影）"
                .format(p, a)
        }
    }
    return null
}

/**
 * A19 按压反馈：按下后的前几帧，卡片区域内像素必须与未按下时一致
 * （默认 indication 会画一大块灰色/涟漪横条，用户要求整条去掉）。
 */
fun assertPressNoShade(
    rec: MotionRecorder,
    left: Int,
    top: Int,
    right: Int,
    bottom: Int,
    baselineIndex: Int,
    pressFrom: Int,
    pressTo: Int,
    maxDiff: Float = 0.02f,
): String? {
    if (rec.frames.size <= pressTo) return "A19 帧数不足"
    SampleLog.put("A19", (pressTo - pressFrom + 1).coerceAtLeast(0))
    val base = rec.frames[baselineIndex.coerceIn(0, rec.frames.size - 1)]
    for (f in pressFrom..pressTo) {
        val r = regionDiff(base, rec.frames[f], left, top, right, bottom)
        if (r > maxDiff) {
            return "A19 第${f}帧按下区域差异 %.2f%% > %.2f%%（出现阴影/涟漪反馈）"
                .format(r * 100, maxDiff * 100)
        }
    }
    return null
}

/** 播放页手写飞行层：进度单调、无单帧跳跃、落定 p≈1。 */
fun assertManualFlight(rec: MotionRecorder): String? {
    val s = rec.value("manual", "p").sortedBy { it.first }
    SampleLog.put("A1", s.size)
    if (s.size < 3) return "A1[manual] 采样不足 (${s.size})"
    val vals = s.map { it.second }
    vals.zipWithNext { a, b ->
        if (b < a - 1e-3f) return "A1[manual] 进度倒退 @$a→$b"
    }
    vals.zipWithNext { a, b -> if (b - a > 0.35f) return "A1[manual] 单帧跳变 %.2f".format(b - a) }
    if (vals.last() < 0.95f) return "A1[manual] 落定 p=%.2f < 0.95".format(vals.last())
    return null
}
