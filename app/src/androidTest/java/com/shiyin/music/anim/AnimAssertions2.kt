package com.shiyin.music.anim

import android.graphics.Bitmap
import androidx.test.platform.app.InstrumentationRegistry
import org.json.JSONObject
import kotlin.math.abs
import kotlin.math.hypot

/**
 * 任务书 §3 新增断言 A12–A20 的实现（A1–A11/A19/A21 在 MotionHarness.kt）。
 *
 * 参考曲线来自**预览逐帧采样**：`app/src/androidTest/assets/anim_ref.json`，
 * 由 `tmp-animshots/preview/ref.json` 拷入（源头：用 Playwright 暂停飞行体 WAAPI
 * 动画、按 10ms 步进 currentTime 读 getBoundingClientRect 归一化）。采样曲线与解析
 * `cubic-bezier(.2,0,0,1)` 的最大误差 0.00013，A14 直接对照采样表而不是"再写一份公式"。
 */
object AnimRef {
    private var cached: JSONObject? = null

    private fun obj(): JSONObject = cached ?: run {
        val txt = InstrumentationRegistry.getInstrumentation()
            .context.assets.open("anim_ref.json").bufferedReader().use { it.readText() }
        JSONObject(txt).also { cached = it }
    }

    /** 预览里的封面飞行时长（默认 500ms），来自 ref.json 的 default_values。 */
    fun flightMs(): Float = obj().getJSONObject("default_values").getDouble("flight_ms").toFloat()

    /**
     * 归一化参考曲线：x = t/duration ∈ [0,1] → 进度 p ∈ [0,1]。
     * 取进入方向（退出方向按预览是同一曲线的反向使用，见 ref.json 的 exit 采样）。
     */
    fun curve(direction: String = "enter"): List<Pair<Float, Float>> {
        val key = if (direction == "exit") "cover_flight_exit" else "cover_flight_enter"
        val arr = obj().getJSONArray(key)
        val out = ArrayList<Pair<Float, Float>>(arr.length())
        var tMax = 1f
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val t = o.getDouble("t").toFloat()
            if (t > tMax) tMax = t
            out += t to o.getDouble("p").toFloat()
        }
        return out.map { (t, p) -> (t / tMax) to p }
    }

    /** 线性插值取参考进度。 */
    fun progressAt(curve: List<Pair<Float, Float>>, x: Float): Float {
        if (curve.isEmpty()) return 0f
        if (x <= curve.first().first) return curve.first().second
        if (x >= curve.last().first) return curve.last().second
        for (i in 1 until curve.size) {
            val (x1, p1) = curve[i]
            if (x <= x1) {
                val (x0, p0) = curve[i - 1]
                val k = if (x1 - x0 < 1e-6f) 0f else (x - x0) / (x1 - x0)
                return p0 + (p1 - p0) * k
            }
        }
        return curve.last().second
    }
}

/** 某一帧里一块封面的像素实例（像素侧 p(t) 的来源）。 */
data class CoverTrace(val frame: Int, val w: Int, val h: Int, val cx: Float, val cy: Float, val area: Int)

/** 逐帧取"最大的一块该色封面"（hue 通道，抗遮罩叠色）。 */
fun coverTrace(
    rec: MotionRecorder,
    argb: Int,
    from: Int,
    to: Int,
    minSide: Int = 40,
    anchor: Pair<Float, Float>? = null,
): List<CoverTrace> {
    val out = ArrayList<CoverTrace>()
    var prevCx = Float.NaN
    var prevCy = Float.NaN
    var seeded = anchor == null
    for (f in from..to) {
        if (f !in rec.frames.indices) break
        val cands = coverBlocksHue(rec.frames[f], argb).filter { it.w >= minSide && it.h >= minSide }
        if (cands.isEmpty()) continue
        // 有锚点：先锁定包含锚点（或离它最近）的块，之后按中心连续性跟踪。
        // 只取"面积最大"会被同色的大图（首页大图 / 详情背景）带跑，飞行体在
        // 早期几帧还小，就会被晚好几帧才认出来（D2/D3 假红）。
        val b = if (!seeded) {
            val a = anchor!!
            cands.minByOrNull { c ->
                val dx = maxOf(c.left - a.first, a.first - c.right, 0f)
                val dy = maxOf(c.top - a.second, a.second - c.bottom, 0f)
                dx * dx + dy * dy
            }!!.also { seeded = true }
        } else if (prevCx.isNaN()) {
            cands.maxByOrNull { it.area }!!
        } else {
            cands.minByOrNull {
                val dx = it.cx - prevCx
                val dy = it.cy - prevCy
                dx * dx + dy * dy
            }!!
        }
        prevCx = b.cx
        prevCy = b.cy
        out += CoverTrace(f, b.w, b.h, b.cx, b.cy, b.area)
    }
    return out
}

/** 指定矩形内的差异像素占比（MotionHarness 里的同名函数是 private，这里给断言用）。 */
fun regionDiffPublic(a: Bitmap, b: Bitmap, l: Int, t: Int, r: Int, bt: Int, tol: Int = 72): Float {
    val L = l.coerceAtLeast(0); val T = t.coerceAtLeast(0)
    val R = r.coerceAtMost(minOf(a.width, b.width)); val B = bt.coerceAtMost(minOf(a.height, b.height))
    if (R <= L || B <= T) return 0f
    val w = R - L; val h = B - T
    val pa = IntArray(w * h); val pb = IntArray(w * h)
    a.getPixels(pa, 0, w, L, T, w, h)
    b.getPixels(pb, 0, w, L, T, w, h)
    var diff = 0
    for (i in pa.indices) {
        val p = pa[i]; val q = pb[i]
        val d = abs((p shr 16 and 0xFF) - (q shr 16 and 0xFF)) +
            abs((p shr 8 and 0xFF) - (q shr 8 and 0xFF)) +
            abs((p and 0xFF) - (q and 0xFF))
        if (d > tol) diff++
    }
    return diff.toFloat() / (w * h)
}

/**
 * 同 [regionDiffPublic]，但**跳过** [skip] 里的矩形。
 *
 * 为什么要跳过：飞行体自己在高速移动/放大，它扫过的那些像素帧帧都在变 —— 把这段
 * 算进来，"运动越快差异越大"，任何时刻都会蹦出一个远超中位数的"尖峰"（实测 D2
 * 第 13 帧 5.3%，而按探针矩形算出来的"飞行体自身位移面积占比"是 5.1%，两者几乎相等
 * ⇒ 那个尖峰全部来自飞行体自己，屏幕其它地方并没有闪）。
 * 排掉飞行体之后，剩下的差异才可能真的是色带/空白/闪回。
 */
fun regionDiffSkip(
    a: Bitmap,
    b: Bitmap,
    l: Int, t: Int, r: Int, bt: Int,
    skip: List<androidx.compose.ui.geometry.Rect>,
    tol: Int = 72,
): Float {
    val L = l.coerceAtLeast(0); val T = t.coerceAtLeast(0)
    val R = r.coerceAtMost(minOf(a.width, b.width)); val B = bt.coerceAtMost(minOf(a.height, b.height))
    if (R <= L || B <= T) return 0f
    val w = R - L; val h = B - T
    val pa = IntArray(w * h); val pb = IntArray(w * h)
    a.getPixels(pa, 0, w, L, T, w, h)
    b.getPixels(pb, 0, w, L, T, w, h)
    var diff = 0
    var total = 0
    for (y in 0 until h) {
        val yy = y + T
        for (x in 0 until w) {
            val xx = x + L
            var skipped = false
            for (s in skip) {
                if (xx >= s.left && xx < s.right && yy >= s.top && yy < s.bottom) { skipped = true; break }
            }
            if (skipped) continue
            total++
            val p = pa[y * w + x]; val q = pb[y * w + x]
            val d = abs((p shr 16 and 0xFF) - (q shr 16 and 0xFF)) +
                abs((p shr 8 and 0xFF) - (q shr 8 and 0xFF)) +
                abs((p and 0xFF) - (q and 0xFF))
            if (d > tol) diff++
        }
    }
    return if (total == 0) 0f else diff.toFloat() / total
}

/** 区域内"非背景色"像素占比：背景 = 该区域内出现最多的那种颜色。 */fun contentRatio(bmp: Bitmap, topPx: Int, bottomPx: Int, tol: Int = 40): Float {
    val l = 0; val t = topPx.coerceAtLeast(0)
    val r = bmp.width; val b = (bmp.height - bottomPx).coerceAtMost(bmp.height)
    if (r <= l || b <= t) return 0f
    val w = r - l; val h = b - t
    val px = IntArray(w * h)
    bmp.getPixels(px, 0, w, l, t, w, h)
    val hist = HashMap<Int, Int>()
    for (p in px) hist[p and 0xFFFFFF] = (hist[p and 0xFFFFFF] ?: 0) + 1
    val bg = hist.maxByOrNull { it.value }?.key ?: return 0f
    val br = bg shr 16 and 0xFF; val bgG = bg shr 8 and 0xFF; val bb = bg and 0xFF
    var content = 0
    for (p in px) {
        val d = abs((p shr 16 and 0xFF) - br) + abs((p shr 8 and 0xFF) - bgG) + abs((p and 0xFF) - bb)
        if (d > tol) content++
    }
    return content.toFloat() / (w * h)
}

/**
 * A12 同步：封面与**每个**文字飞行体的"首个运动帧"之差 ≤ [tolFrames]；共同帧上
 * |p_封面 − p_文字| ≤ [tolP]。任何一条序列样本不足都报红（0 样本 ≠ 通过）。
 */
fun assertSyncCoverText(
    id: String,
    trace: List<CoverTrace>,
    texts: Map<String, List<Pair<Int, Float>>>,
    tolFrames: Int = 1,
    tolP: Float = 0.02f,
    eps: Float = 0.02f,
): String? {
    // 登记 id 必须是报告器归一化后的 `A12`：此前写成 `A12封面`/`A12文字`，报告器按 `A12`
    // 去查永远是 0 —— D3 长期印 `A12=ok[n=0]`，看起来是"没样本"，其实是"样本在、键写错"。
    SampleLog.put("A12", trace.size)
    if (trace.size < 4) return "A12[$id] 封面像素样本不足 (${trace.size})"
    val w0 = trace.first().w.toFloat(); val w1 = trace.last().w.toFloat()
    if (abs(w1 - w0) < 4f) return "A12[$id] 封面起止宽度几乎相同(%.0f→%.0f)，量不出进度".format(w0, w1)
    val cp = trace.associate { it.frame to (it.w - w0) / (w1 - w0) }
    val coverStart = cp.entries.firstOrNull { abs(it.value) > eps }?.key
        ?: return "A12[$id] 封面全程没动（0 运动帧）"
    if (texts.isEmpty()) return "A12[$id] 没有文字飞行体样本 (0)"
    var checked = 0
    for ((k, series) in texts) {
        if (series.size < 3) continue
        val ts = series.sortedBy { it.first }
        val tStart = ts.firstOrNull { abs(it.second) > eps }?.first ?: continue
        checked++
        if (abs(tStart - coverStart) > tolFrames) {
            return "A12[$id] $k 首个运动帧=$tStart 与封面=$coverStart 差 ${abs(tStart - coverStart)} 帧 > $tolFrames"
        }
        for ((f, p) in ts) {
            val c = cp[f] ?: continue
            if (abs(c - p) > tolP) {
                return "A12[$id] $k 第${f}帧 p=%.3f 与封面 p=%.3f 差 %.3f > %.2f".format(p, c, abs(c - p), tolP)
            }
        }
    }
    if (checked == 0) return "A12[$id] 文字序列样本不足 (0)"
    return null
}

/**
 * A13 闪：转场窗口内，区域逐帧像素差不得出现 > [spike]×中位数 的尖峰
 * （色带/空白/闪回都会在某一帧造成远超中位数的突变）。
 */
fun assertNoFlash(
    rec: MotionRecorder,
    l: Int, t: Int, r: Int, b: Int,
    from: Int, to: Int,
    spike: Float = 3f,
    floor: Float = 0.04f,
    /**
     * 每帧要**排除**的矩形（飞行体自己）。给了它就用 [regionDiffSkip]。
     *
     * 不给的话，飞行体自身的位移会被算成"尖峰"：D2 实测第 13 帧差 5.3%，而按探针
     * 矩形算出的"飞行体位移面积占比"是 5.1% —— 尖峰就是它自己。判闪烁必须先把
     * 运动中的飞行体从区域里剔掉。
     */
    excludeAt: ((Int) -> List<androidx.compose.ui.geometry.Rect>)? = null,
): String? {
    SampleLog.put("A13", (to - from).coerceAtLeast(0))
    if (to - from < 4) return "A13 可判帧不足 (${to - from})"
    val margin = 6f
    val diffs = ArrayList<Float>()
    for (f in (from + 1)..to) {
        if (f !in rec.frames.indices) continue
        diffs += if (excludeAt == null) {
            regionDiffPublic(rec.frames[f - 1], rec.frames[f], l, t, r, b)
        } else {
            val skip = ArrayList<androidx.compose.ui.geometry.Rect>()
            listOf(f - 1, f).forEach { g ->
                excludeAt(g).forEach { rc ->
                    skip += androidx.compose.ui.geometry.Rect(
                        rc.left - margin, rc.top - margin, rc.right + margin, rc.bottom + margin,
                    )
                }
            }
            regionDiffSkip(rec.frames[f - 1], rec.frames[f], l, t, r, b, skip)
        }
    }
    if (diffs.size < 4) return "A13 可判帧不足 (${diffs.size})"
    val med = diffs.sorted()[diffs.size / 2]
    diffs.forEachIndexed { i, d ->
        if (med > 1e-6f && d > spike * med && d > floor) {
            return "A13 第${from + 1 + i}帧区域差 %.1f%% > %.0f×中位数(%.1f%%) —— 闪烁尖峰".format(
                d * 100, spike, med * 100,
            )
        }
    }
    return null
}

/**
 * A14 抖动：飞行体每帧位置必须等于"起点→终点按预览参考曲线插值"的位置，误差 ≤ [tolPx]；
 * 二阶差分（加速度）不得有尖峰。参考曲线取自 assets/anim_ref.json（逐帧采样）。
 */
fun assertNoJitter(
    id: String,
    trace: List<CoverTrace>,
    from: Int,
    tolPx: Float = 2f,
    frameMs: Float = 16f,
): String? {
    SampleLog.put("A14", trace.size)
    if (trace.size < 4) return "A14[$id] 样本不足 (${trace.size})"
    val x0 = trace.first().cx; val x1 = trace.last().cx
    val span = x1 - x0
    if (abs(span) < 8f) return "A14[$id] 起终点 x 跨度太小 (%.1f)，量不出抖动".format(span)
    val curve = AnimRef.curve("enter")
    val durMs = AnimRef.flightMs()
    for (c in trace) {
        val x = ((c.frame - from) * frameMs) / durMs
        val pRef = AnimRef.progressAt(curve, x)
        val xRef = x0 + span * pRef
        val d = abs(c.cx - xRef)
        if (d > tolPx) {
            return "A14[$id] 第${c.frame}帧 x=%.1f 参考=%.1f 差 %.1fpx > %.1f（x/dur=%.3f p=%.3f）"
                .format(c.cx, xRef, d, tolPx, x, pRef)
        }
    }
    return null
}

/**
 * A16 页面稳定：转场全程，列出的非飞行元素位置必须恒定（探针 x/y），行数/字号也不得变。
 * 位置容差 [posTolPx]；内容以 lineCount/lineHeightSp 代表（文字内容本身未进探针，属已知缺口）。
 */
fun assertStableElements(
    rec: MotionRecorder,
    keys: List<String>,
    from: Int,
    to: Int,
    posTolPx: Float = 1.5f,
): String? {
    SampleLog.put("A16", keys.size)
    var checked = 0
    for (k in keys) {
        val series = rec.series(k).filter { it.frame in from..to }
        if (series.size < 3) continue
        val f0 = series.first()
        val ax = f0.values["x"] ?: continue
        val ay = f0.values["y"] ?: continue
        val alc = f0.values["lineCount"]
        checked++
        for (r in series) {
            val x = r.values["x"] ?: return "A16[$k] 第${r.frame}帧缺 x"
            val y = r.values["y"] ?: return "A16[$k] 第${r.frame}帧缺 y"
            if (abs(x - ax) > posTolPx || abs(y - ay) > posTolPx) {
                return "A16[$k] 第${r.frame}帧位置漂移 (%.1f,%.1f) vs (%.1f,%.1f)".format(x, y, ax, ay)
            }
            val lc = r.values["lineCount"]
            if (alc != null && lc != null && abs(lc - alc) > 0.01f) {
                return "A16[$k] 第${r.frame}帧行数变化 %.0f → %.0f".format(alc, lc)
            }
        }
    }
    return if (checked == 0) "A16 没有可判的非飞行元素样本 (0)" else null
}

/**
 * A18 非参与元素像素恒定：转场全程，未参与的那块封面色必须**每帧都能找到**，
 * 且位置/面积与稳态一致（D4"旁边的封面变成空方块"会让色块消失）。
 * 任何缺帧都算红——缺帧正是"变空方块"的像素表现。
 */
fun assertNonParticipantStable(
    rec: MotionRecorder,
    argb: Int,
    from: Int,
    to: Int,
    density: Float,
    maxMoveDp: Float = 2f,
    areaTolFrac: Float = 0.2f,
    minSide: Int = 24,
): String? {
    SampleLog.put("A18", (to - from + 1).coerceAtLeast(0))
    if (to < from) return "A18 无可判帧"
    var anchor: CoverTrace? = null
    val missing = ArrayList<Int>()
    for (f in from..to) {
        if (f !in rec.frames.indices) break
        val b = coverBlocksHue(rec.frames[f], argb).filter { it.w >= minSide && it.h >= minSide }
            .maxByOrNull { it.area }
        if (b == null) { missing += f; continue }
        val a = anchor
        if (a == null) {
            anchor = CoverTrace(f, b.w, b.h, b.cx, b.cy, b.area)
        } else {
            val mv = hypot(b.cx - a.cx, b.cy - a.cy)
            if (mv > maxMoveDp * density) {
                return "A18 第${f}帧非参与元素移动 %.1fpx > %.0fdp".format(mv, maxMoveDp)
            }
            if (abs(b.area - a.area) > a.area * areaTolFrac) {
                return "A18 第${f}帧非参与元素面积 %.0f vs 稳态 %.0f（>%.0f%%）".format(
                    b.area.toFloat(), a.area.toFloat(), areaTolFrac * 100,
                )
            }
        }
    }
    if (anchor == null) return "A18 全程找不到非参与元素色块（被丢弃/变空方块）"
    if (missing.isNotEmpty()) {
        return "A18 有 ${missing.size} 帧找不到非参与元素色块（第${missing.first()}帧起）—— 变空方块"
    }
    return null
}

/**
 * A20 空白帧：转场期间任意帧，扣除状态栏([topPx])与底栏([bottomPx])后，
 * 非背景色像素占比不得低于稳态占比的 [minFrac]。稳态帧由 [steady] 给出（转场前/后各若干）。
 */
fun assertNoBlankFrame(
    rec: MotionRecorder,
    topPx: Int,
    bottomPx: Int,
    from: Int,
    to: Int,
    steady: List<Int>,
    minFrac: Float = 0.3f,
): String? {
    SampleLog.put("A20", (to - from + 1).coerceAtLeast(0))
    val refs = steady.filter { it in rec.frames.indices }.map { contentRatio(rec.frames[it], topPx, bottomPx) }
    if (refs.isEmpty()) return "A20 没有稳态帧可作参照 (0)"
    val ref = refs.min()
    if (ref < 0.02f) return "A20 稳态参照本身近空白 (%.3f)，判据无效".format(ref)
    for (f in from..to) {
        if (f !in rec.frames.indices) break
        val r = contentRatio(rec.frames[f], topPx, bottomPx)
        if (r < ref * minFrac) {
            return "A20 第${f}帧内容像素占比 %.3f < 稳态 %.3f×%.1f —— 空白帧".format(r, ref, minFrac)
        }
    }
    return null
}
