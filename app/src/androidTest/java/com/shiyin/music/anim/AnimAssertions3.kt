package com.shiyin.music.anim

import com.shiyin.music.ui.AnimProbe
import kotlin.math.abs
import kotlin.math.hypot

/**
 * A23–A25：**只认飞行层自己的探针**的断言（重建基线用）。
 *
 * 背景（必须留在这里，否则下次又会写出同一个盲区）：上一轮的 A1/A6/A12 从像素里取
 * "面积最大的同色块"当飞行体。飞行层压根没组合时，终点那张**静止**的封面正好是最大块
 * ⇒ 断言拿到一条"不动的轨迹"……A1 只看"是否单调/是否直线"，静止也算单调，于是全绿。
 * 两份数据（像素 + 探针）当时是**一致地指向"封面没飞"**，错的是断言。
 *
 * 所以这组断言的口径是：
 * - 飞行层是否组合过 → 只看 `flight:state` 的 src/dst rect（A23）；
 * - 封面飞行体 → 探针 rect（真实用于绘制的那份）**加上**相邻帧间确实在位移的像素块，
 *   且两者逐帧对得上（A24）——单看任何一个都能被"静止的终点封面"骗过去；
 * - 文字飞行体 → 探针 x/y 必须真的在动（A25）。
 *
 * 样本数为 0 一律判红。
 */

/** A23 转场窗口内 `flight:state` 必须至少有一帧是"飞行层已组合"。 */
fun assertFlightLayerComposed(id: String, rec: MotionRecorder, from: Int, to: Int): String? {
    val rows = rec.series("flight:state").filter { it.frame in from..to }
    SampleLog.put("A23", rows.size)
    if (rows.isEmpty()) {
        return "A23[$id] 窗口 $from..$to 内没有任何 flight:state 探针（0 样本）—— 宿主没走到或探针没挂上"
    }
    val valid = rows.filter { (it.values["sl"] ?: -1f) >= 0f && (it.values["dl"] ?: -1f) >= 0f }
    if (valid.isEmpty()) {
        return "A23[$id] $from..$to 共 ${rows.size} 帧，飞行层**从未组合**（src/dst rect 全为 -1）"
    }
    return null
}

/** 封面飞行体的探针轨迹（frame → 中心），来源就是绘制用的那份 rect。 */
fun coverFlyerTrack(rec: MotionRecorder): List<Triple<Int, Float, Float>> =
    rec.series("flight:cover").mapNotNull { r ->
        val l = r.values["l"] ?: return@mapNotNull null
        val t = r.values["t"] ?: return@mapNotNull null
        val rr = r.values["r"] ?: return@mapNotNull null
        val b = r.values["b"] ?: return@mapNotNull null
        Triple(r.frame, (l + rr) / 2f, (t + b) / 2f)
    }

/**
 * A24 封面确实在飞：三件事同时成立，缺一判红。
 *  1. 探针 rect 有效且**在动**（起止宽度或位置变化 ≥8px）；
 *  2. 像素侧能连续跟踪到同一块色块，并且相邻帧之间确实位移（≥2 帧位移 ≥2px）；
 *  3. 探针与像素**逐帧对得上**（同一帧两者中心差 ≤ [tolDp]dp）—— 这一条专门抓
 *     "探针在飞、像素上那块封面其实是终点那张静止的"。
 */
fun assertCoverFlyerReal(
    id: String,
    rec: MotionRecorder,
    argb: Int,
    from: Int,
    to: Int,
    density: Float,
    minSide: Int = 24,
    tolDp: Float = 10f,
): String? {
    val rows = rec.series("flight:cover").filter { it.frame in from..to }
    SampleLog.put("A24", rows.size)
    if (rows.size < 2) {
        return "A24[$id] 飞行层探针样本不足 (${rows.size}) —— 飞行层从未画过封面"
    }
    fun rect(r: AnimProbe.Row): FloatArray? {
        val l = r.values["l"] ?: return null
        val t = r.values["t"] ?: return null
        val rr = r.values["r"] ?: return null
        val b = r.values["b"] ?: return null
        return floatArrayOf(l, t, rr, b)
    }
    val r0 = rect(rows.first()) ?: return "A24[$id] 首条 flight:cover 缺 rect 字段"
    val r1 = rect(rows.last()) ?: return "A24[$id] 末条 flight:cover 缺 rect 字段"
    val w0 = r0[2] - r0[0]
    val w1 = r1[2] - r1[0]
    val moved = abs(w1 - w0) + abs(r0[1] - r1[1]) + abs(r0[0] - r1[0])
    if (moved < 8f) {
        return "A24[$id] 探针 rect 全程没动 %.0f×%.0f → %.0f×%.0f（飞行体原地不动）".format(
            w0, r0[3] - r0[1], w1, r1[3] - r1[1],
        )
    }

    // 像素侧：该色的**色块 bbox**（与探针 rect 同一物）。逐帧都要找到，缺帧即红。
    //
    // 为什么不用 coverTrace 的色相通道 + 中心连续性跟踪：实测（E3 帧 4–7）飞行体
    // 中途会被拆成若干碎片，跟踪器跟到碎片上，中心比探针滞后最多 53px —— 假红。
    // 直接取纯色 bbox，同一批帧上与探针 rect 中心差 ≤1px（见 tmp-animshots/e3probe）。
    val px = ArrayList<Triple<Int, Float, Float>>()
    val missing = ArrayList<Int>()
    // 只检查**飞行层真的画过封面**的帧（有 flight:cover 探针行）。
    // 旧的 `from..to` 把落地之后的帧也算进来：飞行体已经撤掉，像素上当然没有封面，
    // 于是"落地后剩余帧"被误判成"像素上没有飞行体"（E11 exit 修好记录窗口后出现 7 帧假红）。
    val probeFrames = rows.map { it.frame }.distinct().sorted()
    for (f in probeFrames) {
        if (f !in rec.frames.indices) break
        // tol 与 area 门槛跟 A6/coverBlocks 保持同一口径，否则并集 bbox 会把边缘抗锯齿
        // 像素也算进来、比探针滞后（实测 tol=72 时 E1/E4 帧 4→5 位移差 36–55px）。
        //
        // 2026-11-15：改用**色相**口径。歌手写真底部压暗改到飞行层里画（与详情页同一条
        // 渐变）之后，写真下 25% 被乘上黑色 —— 纯色距离口径把这一段整块判成"不是写真"，
        // 色块 bbox 只剩上面 3/4，中心系统性上移 0.288×h（实测 E5 帧 7 起 dy/高度恒为
        // +0.288，帧 84 退场压暗归零后立刻回到 0 —— 是检测口径失效，不是像素在动）。
        // 乘以标量不改变色相，也不改变饱和度，所以色相口径对该渐变免疫。
        val all = findBlocksHue(rec.frames[f], argb, hueTol = 22f, minSat = 0.30f)
            .filter { it.w >= minSide && it.h >= minSide && it.area >= 900 }
        // 同一颜色可能还有**没参与转场**的静态块（E11 歌手页「热门」行里就摆着同一张
        // 专辑封面）。旧实现把所有块做并集 bbox，静态块会把中心拉偏（实测差 217px）。
        // 只取与探针矩形相交的块：飞行体碎片仍在其内，远处的静态块被排除。
        val pr = rows.firstOrNull { it.frame == f }?.let { rect(it) }
        val bs = if (pr == null) all else all.filter {
            it.right >= pr[0] && it.left <= pr[2] && it.bottom >= pr[1] && it.top <= pr[3]
        }
        if (bs.isEmpty()) { missing += f; continue }
        val l = bs.minOf { it.left }; val t = bs.minOf { it.top }
        val r = bs.maxOf { it.right }; val b = bs.maxOf { it.bottom }
        px += Triple(f, (l + r) / 2f, (t + b) / 2f)
    }
    if (missing.isNotEmpty()) {
        return "A24[$id] 有 ${missing.size} 帧找不到飞行体色块（第${missing.first()}帧起）—— 像素上没有飞行体"
    }
    if (px.size < 3) {
        return "A24[$id] 像素侧可跟踪色块样本不足 (${px.size}/${to - from + 1}) —— 飞行体在像素上不存在"
    }
    var shifts = 0
    px.zipWithNext { a, b -> if (hypot(b.second - a.second, b.third - a.third) >= 2f) shifts++ }
    if (shifts < 2) {
        return "A24[$id] 像素块全程不动（相邻帧位移≥2px 的帧数=$shifts/${px.size - 1}）"
    }

    // 逐帧对齐：探针说的位移，必须就是像素上那块色块的位移。
    //
    // 只比**位移**，不比绝对坐标：探针 rect 与"色块 bbox"的取法天然差几像素（圆角、抗锯齿、
    // 阈值），比绝对坐标会因为这点约定差异假红；而"静止的那块"与"在飞的探针"之间位移差
    // 是几十像素，一步就露馅。同色块不止一个（叠影）时并集 bbox 的位移必然落后于探针，也会被抓到；
    // "两块同色"本身由 A6/A21 判，这里不重复判。
    val probeByFrame = rows.associate { it.frame to rect(it) }
    var compared = 0
    var worstErr = 0f
    var worstAt = ""
    for (i in 1 until px.size) {
        val a = px[i - 1]
        val b = px[i]
        val pa = probeByFrame[a.first] ?: continue
        val pb = probeByFrame[b.first] ?: continue
        val pdx = (pb[0] + pb[2]) / 2f - (pa[0] + pa[2]) / 2f
        val pdy = (pb[1] + pb[3]) / 2f - (pa[1] + pa[3]) / 2f
        if (kotlin.math.hypot(pdx, pdy) < 2f) continue
        compared++
        val ddx = b.second - a.second
        val ddy = b.third - a.third
        val err = kotlin.math.hypot(ddx - pdx, ddy - pdy)
        if (err > worstErr) { worstErr = err; worstAt = "${a.first}->${b.first}" }
    }
    SampleLog.put("A24位移对", compared)
    SampleLog.put("A24最大位移差", worstErr.toInt())
    if (compared < 2) {
        return "A24[$id] 飞行层位移 ≥2px 的相邻帧对只有 $compared 对 —— 量不出「像素在跟着飞」"
    }
    val tolPx = tolDp * density
    if (worstErr > tolPx) {
        val sb = StringBuilder("A24[$id] 逐帧对照（帧 飞行层中心 像素块中心）：")
        for (t in px) {
            val q = probeByFrame[t.first] ?: continue
            sb.append(
                " [" + t.first + " (" + "%.0f".format((q[0] + q[2]) / 2f) + "," +
                    "%.0f".format((q[1] + q[3]) / 2f) + ") (" +
                    "%.0f".format(t.second) + "," + "%.0f".format(t.third) + ")]",
            )
        }
        println(sb.toString())
        return "A24[$id] 第$worstAt 帧：探针与像素块的位移差 " +
            "%.0f".format(worstErr) + "px > " + "%.0f".format(tolPx) + "px（像素上那块没跟着飞行体走）"
    }
    return null
}

/** A25 文字飞行体确实在飞：探针 x/y 相邻帧必须有位移。样本数为 0 判红。 */fun assertTextFlyerReal(id: String, rec: MotionRecorder, key: String, from: Int, to: Int): String? {
    val rows = rec.series(key).filter { it.frame in from..to }
    SampleLog.put("A25", rows.size)
    if (rows.size < 3) return "A25[$id:$key] 飞行体探针样本不足 (${rows.size})"
    val pts = rows.mapNotNull { r ->
        val x = r.values["x"] ?: return@mapNotNull null
        val y = r.values["y"] ?: return@mapNotNull null
        x to y
    }
    if (pts.size < 3) return "A25[$id:$key] 探针缺 x/y（${pts.size}）"
    var moves = 0
    pts.zipWithNext { a, b -> if (hypot(b.first - a.first, b.second - a.second) >= 1f) moves++ }
    if (moves < 2) {
        return "A25[$id:$key] 飞行体全程没动（相邻帧位移≥1px 的帧数=$moves/${pts.size - 1}）"
    }
    return null
}

/**
 * A24（矢量封面版）：封面不是**纯色位图**而是矢量绘制时，颜色块口径不成立——
 * 「我的喜欢」是 `heartBrush()` 渐变 + 白色实心心：渐变没有单一颜色，而且首页那张
 * 橙色夹具卡的色相与它重叠（30° vs 24–31°），色相匹配会把两张卡并成一块。
 *
 * 改用几何口径：**探针 rect 里必须一直有那张封面**。
 * 稳定不变量：心形在封面里的面积占比恒定（等比缩放），所以矩形内"接近纯白"的
 * 像素占比全程应 > [minWhite]，且逐帧稳定。空框 / 框里换了别的东西都会掉下去。
 */
fun assertCoverFlyerRealVector(
    id: String,
    rec: MotionRecorder,
    from: Int,
    to: Int,
    minWhite: Float = 0.02f,
): String? {
    val rows = rec.series("flight:cover").filter { it.frame in from..to }
    SampleLog.put("A24", rows.size)
    if (rows.size < 2) {
        return "A24[$id] 飞行层探针样本不足 (${rows.size}) —— 飞行层从未画过封面"
    }
    fun rect(r: AnimProbe.Row): FloatArray? {
        val l = r.values["l"] ?: return null
        val t = r.values["t"] ?: return null
        val rr = r.values["r"] ?: return null
        val b = r.values["b"] ?: return null
        return floatArrayOf(l, t, rr, b)
    }
    val r0 = rect(rows.first()) ?: return "A24[$id] 首条 flight:cover 缺 rect 字段"
    val r1 = rect(rows.last()) ?: return "A24[$id] 末条 flight:cover 缺 rect 字段"
    val w0 = r0[2] - r0[0]
    val w1 = r1[2] - r1[0]
    val moved = abs(w1 - w0) + abs(r0[1] - r1[1]) + abs(r0[0] - r1[0])
    if (moved < 8f) {
        return "A24[$id] 探针 rect 全程没动 %.0f×%.0f → %.0f×%.0f（飞行体原地不动）".format(
            w0, r0[3] - r0[1], w1, r1[3] - r1[1],
        )
    }
    var checked = 0
    var minFrac = 1f
    var maxFrac = 0f
    for (r in rows) {
        val f = r.frame
        if (f !in rec.frames.indices) continue
        val q = rect(r) ?: continue
        val bmp = rec.frames[f]
        val l = q[0].toInt().coerceAtLeast(0)
        val t = q[1].toInt().coerceAtLeast(0)
        val rr = q[2].toInt().coerceAtMost(bmp.width)
        val b = q[3].toInt().coerceAtMost(bmp.height)
        if (rr - l < 8 || b - t < 8) continue
        val w = rr - l
        val h = b - t
        val px = IntArray(w * h)
        bmp.getPixels(px, 0, w, l, t, w, h)
        var white = 0
        for (p in px) {
            if (((p shr 16) and 0xFF) >= 230 && ((p shr 8) and 0xFF) >= 230 && (p and 0xFF) >= 230) white++
        }
        val frac = white.toFloat() / px.size
        if (frac < minFrac) minFrac = frac
        if (frac > maxFrac) maxFrac = frac
        checked++
        if (frac < minWhite) {
            return "A24[$id] 第${f}帧飞行层矩形 %.0f×%.0f 内白色像素占比 %.2f%% < %.1f%% " +
                "—— 矩形里没有那张爱心封面（空框或换了别的东西）".format(
                    q[2] - q[0], q[3] - q[1], frac * 100, minWhite * 100,
                )
        }
    }
    SampleLog.put("A24位移对", checked)
    if (checked < 3) return "A24[$id] 可判帧不足 ($checked)"
    // 借用这个诊断格记录白心占比区间（千分比），便于一眼看出"是不是同一张图在缩放"。
    SampleLog.put("A24最大位移差", (maxFrac * 1000).toInt())
    return null
}

/**
 * A27 飞行不得"中段卡帧"：飞行窗口内，飞行层矩形不得在**内部进度**上出现相邻两帧完全不动。
 *
 * 为什么需要：`Flight.play()` 用 `var last = -1L` 起手，循环第一帧只记时间、不推进 rawT ——
 * 于是 rawT 会在 LEAD_F 上**停两帧**。实测**每个入口、每个方向**都是同一条签名：
 * `q=0.0 → 0.01035 → 0.01035 → 0.05157 …`（见 `tmp-animshots/stall/`）。后果是飞行整体
 * 晚一帧、且起飞后视觉上先定住一下 —— 用户报的"封面在原位停三帧"就是从这来的。
 *
 * **端点上静止是允许的**，只有中段卡帧算红：
 *  · `q ≤ 0`：退出流程 arm 之后要等源页列表组合，那几帧本来就停在起点
 *    （`FlightClock.arm` 注释里写明的有意设计，实测 3 帧）；
 *  · `q ≥ 1`：落定后停在终点。
 */
fun assertNoFlyerStall(id: String, rec: MotionRecorder, from: Int, to: Int): String? {
    val rows = rec.series("flight:cover").filter { it.frame in from..to }
    SampleLog.put("A27", rows.size)
    if (rows.size < 4) return "A27[$id] 飞行体样本不足 (${rows.size})"
    // 同一帧会出现两行（一次绘制两遍），先按帧号去重，否则"同帧两行"会被当成卡帧。
    val byFrame = LinkedHashMap<Int, AnimProbe.Row>()
    rows.forEach { byFrame.putIfAbsent(it.frame, it) }
    val fs = byFrame.keys.sorted()
    var checked = 0
    for (i in 1 until fs.size) {
        val a = byFrame[fs[i - 1]] ?: continue
        val b = byFrame[fs[i]] ?: continue
        val qa = a.values["q"] ?: continue
        val qb = b.values["q"] ?: continue
        if (qa <= 0f || qa >= 1f || qb >= 1f) continue
        checked++
        val same = listOf("l", "t", "r", "b").all { k ->
            val va = a.values[k] ?: return@all false
            val vb = b.values[k] ?: return@all false
            va == vb
        }
        if (same) {
            return "A27[$id] 第${fs[i - 1]}→${fs[i]}帧飞行体完全不动（q=%.5f，飞行中段卡帧）".format(qa)
        }
    }
    if (checked < 3) return "A27[$id] 可判帧对不足 ($checked)"
    return null
}
