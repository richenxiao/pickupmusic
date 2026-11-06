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
    for (f in from..to) {
        if (f !in rec.frames.indices) break
        val bs = findBlocks(rec.frames[f], argb, tol = 72).filter { it.w >= minSide && it.h >= minSide }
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

    // 逐帧对齐：探针说的位移，必须就是像素上那块色块的位移（绝对坐标只当兜底判据）。
    val probeByFrame = rows.associate { it.frame to rect(it) }
    var compared = 0
    var movedPairs = 0
    var worstAbs = 0f
    for (i in 1 until px.size) {
        val a = px[i - 1]
        val b = px[i]
        val pa = probeByFrame[a.first] ?: continue
        val pb = probeByFrame[b.first] ?: continue
        val pacx = (pa[0] + pa[2]) / 2f; val pacy = (pa[1] + pa[3]) / 2f
        val pbcx = (pb[0] + pb[2]) / 2f; val pbcy = (pb[1] + pb[3]) / 2f
        val dAbs = maxOf(
            hypot(a.second - pacx, a.third - pacy),
            hypot(b.second - pbcx, b.third - pbcy),
        )
        if (dAbs > worstAbs) worstAbs = dAbs
        if (dAbs > tolDp * density) {
            val sb = StringBuilder("A24[$id] 逐帧对照（帧 飞行层中心 像素块中心）：")
            for (t in px) {
                val q = probeByFrame[t.first] ?: continue
                sb.append(
                    " [%d (%.0f,%.0f) (%.0f,%.0f)]".format(
                        t.first, (q[0] + q[2]) / 2f, (q[1] + q[3]) / 2f, t.second, t.third,
                    ),
                )
            }
            println(sb.toString())
            val m2 = "A24[$id] 第${b.first}帧：飞行层 rect 中心(%.0f,%.0f)，该色色块中心(%.0f,%.0f)，" +
                "差 %.0fpx > %.0fpx（同色的块不止飞行体：终点静态封面/卡片封面也可见）"
            return m2.format(pbcx, pbcy, b.second, b.third, dAbs, tolDp * density)
        }
        val pdx = pbcx - pacx; val pdy = pbcy - pacy
        if (hypot(pdx, pdy) < 2f) continue
        movedPairs++
        compared++
        val err = hypot((b.second - a.second) - pdx, (b.third - a.third) - pdy)
        if (err > tolDp * density) {
            val msg = "A24[$id] 第${a.first}→${b.first}帧：飞行层位移(%.1f,%.1f)=%.0fpx，" +
                "像素块位移(%.1f,%.1f)=%.0fpx，差 %.0fpx > %.0fpx"
            return msg.format(
                pdx, pdy, hypot(pdx, pdy), b.second - a.second, b.third - a.third,
                hypot(b.second - a.second, b.third - a.third), err, tolDp * density,
            )
        }
    }
    SampleLog.put("A24位移对", compared)
    SampleLog.put("A24最大绝对差", worstAbs.toInt())
    if (movedPairs < 2) {
        return "A24[$id] 飞行层位移 ≥2px 的相邻帧对只有 $movedPairs 对 —— 量不出「像素在跟着飞」"
    }
    return null
}

/** A25 文字飞行体确实在飞：探针 x/y 相邻帧必须有位移。样本数为 0 判红。 */
fun assertTextFlyerReal(id: String, rec: MotionRecorder, key: String, from: Int, to: Int): String? {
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
