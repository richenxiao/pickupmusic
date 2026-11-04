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
) {
    val frames = ArrayList<Bitmap>()
    val rows get() = AnimProbe.rows()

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
            val bmp = rule.onRoot().captureToImage().asAndroidBitmap()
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
            val p = all[srcRow + gx * step]
            val d = abs((p shr 16 and 0xFF) - tr) + abs((p shr 8 and 0xFF) - tg) + abs((p and 0xFF) - tb)
            if (d <= tol) hit[dstRow + gx] = true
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
        if (dev > tolDev) return "A1[$id] 第${i}帧偏离直线 %.1fpx > 容差 %.1fpx".format(dev, tolDev)
    }
    return null
}

/** A2 文字：字号单调趋向终点；可见实例数 ≤1；色相单向。 */
fun assertText(id: String, rec: MotionRecorder, key: String): String? {
    val s = rec.value(key, "sx")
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
    if (s.isEmpty()) return "A5[$key] 无探针记录"
    val last = s.last()
    val p = last.values["p"] ?: return "A5[$key] 探针缺 p"
    val x = last.values["x"] ?: return "A5[$key] 探针缺 x"
    val y = last.values["y"] ?: return "A5[$key] 探针缺 y"
    val ex = last.values["ex"] ?: return "A5[$key] 探针缺 ex"
    val ey = last.values["ey"] ?: return "A5[$key] 探针缺 ey"
    val first = s.first()
    val pathLen = hypot(ex - (first.values["x"] ?: ex), ey - (first.values["y"] ?: ey))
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

/** A6 同一封面每帧可见色块数 ≤1。 */
fun assertSingleCover(id: String, rec: MotionRecorder, argb: Int, from: Int, to: Int): String? {
    for (f in from..to) {
        val bs = rec.blocks(f, argb)
        if (bs.size > 1) return "A6[$id] 第${f}帧出现 ${bs.size} 块封面 $bs"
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
    if (keys.isEmpty()) return "A3 没有 detail:#* 探针记录 —— Staggered 没被走到或探针没挂上"
    for (k in keys) {
        val index = k.removePrefix("detail:#").toIntOrNull() ?: continue
        val series = rec.value(k, "alpha").sortedBy { it.first }
        if (series.isEmpty()) continue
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
    return null
}

/** A4 退出时其余元素必须马上开始淡出（首 2 帧内 alpha 就要下降）。 */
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
            return "A4[$k] 退出后前 4 帧 alpha 未下降（首=%s）".format(series.take(4))
        }
    }
    return if (checked == 0) "A4 没有在退出时可见的 detail 元素可判" else null
}
