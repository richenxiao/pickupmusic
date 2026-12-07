package com.shiyin.music.ui

import androidx.compose.ui.draw.drawWithContent

/**
 * 转场逐帧检测探针。
 *
 * 为什么要有它：真机/模拟器逐帧截图只能证明"画面在变"，证不出"字号是否单调""颜色是否
 * 单向渐变""某元素是否提前出现"。这些必须读**实际用于绘制的值**——不是另算一份。
 * 所以探针的记录点放在绘制路径内部（`TextFlyer`、`Staggered`），记录的就是那几个
 * 正在驱动这一帧的变量。
 *
 * 时钟：帧号由测试在每次 `advanceTimeByFrame()` 之前写入 [frame]，
 * 这样每条记录都能落到确定的帧上，与设备卡不卡无关。
 *
 * 对 release 的影响：默认关。[enabled] 为 false 时 [record] 立刻返回，绘制路径只多一次
 * boolean 判断；注入位全为 0 时各注入分支都不进入。**release 行为不变**。
 */
object AnimProbe {

    /** 总开关。release 里恒为 false，只有测试会打开。 */
    @Volatile
    var enabled: Boolean = false

    /** 当前帧号，由测试每帧写入。测试未接管时为 -1。 */
    @Volatile
    var frame: Int = -1

    /** 故障注入位掩码，默认 0＝不注入（自检用，见下方 INJ_*）。 */
    @Volatile
    var injection: Int = 0

    /**
     * 注入用的纯色（ARGB）。由测试写入夹具的标记色；0 = 不画。
     * 这样"双封面/写真压按钮"这类注入不必把测试颜色硬编码进应用代码。
     */
    @Volatile
    var injectColor: Int = 0

    data class Row(
        val frame: Int,
        val key: String,
        val values: Map<String, Float>,
        val text: String? = null,
    )

    private val lock = Any()
    private val rows = ArrayList<Row>()

    fun record(key: String, values: Map<String, Float>, text: String? = null) {
        if (!enabled) return
        synchronized(lock) {
            // 同一帧内同一 key 只留一条：graphicsLayer/draw 闭包一帧可能跑多次，
            // 不去重会把"一行一帧"变成"一行若干条"，断言按帧对齐就错了。
            val last = rows.lastOrNull()
            if (last != null && last.frame == frame && last.key == key) {
                rows[rows.size - 1] = Row(frame, key, values, text)
            } else {
                rows.add(Row(frame, key, values, text))
            }
        }
    }

    fun rows(): List<Row> = synchronized(lock) { ArrayList(rows) }

    // ── 绘制计数器（D1/D4/D5 叠影判据）────────────────────────────────────
    // 每个真实绘制点每帧登记一次 id；同一 id 在一帧内出现 >1 次 = 同一元素被画了两份
    // （两份都半透明也算）。与像素判据配合使用：像素证明"看到两个"，计数证明"画了两个"。
    private val drawCounts = HashMap<String, Int>()
    private val frameTokens = HashSet<Any>()
    private var drawFrame = Int.MIN_VALUE

    /**
     * [token] 是**绘制节点身份**（每个 composable 实例一个）。同一节点一帧内被
     * draw 多次（应用一遍 + 测试截帧一遍、或 graphicsLayer 重绘）只算 1 次；
     * 同一 id 出现两个不同 token 才是真的画了两份。
     */
    fun draw(id: String, token: Any) {
        if (!enabled) return
        synchronized(lock) {
            if (drawFrame != frame) {
                drawFrame = frame
                drawCounts.clear()
                frameTokens.clear()
            }
            if (!frameTokens.add(token)) return
            val n = (drawCounts[id] ?: 0) + 1
            drawCounts[id] = n
            // 这里**不能**走 record() 的同帧去重：同帧同 id 的第二个节点正是要抓的叠影。
            rows.add(Row(frame, "draw:$id", mapOf("n" to n.toFloat())))
        }
    }

    /** 某 id 每帧的最大绘制次数（帧号 → 次数）。 */
    fun maxDraws(id: String): Map<Int, Int> = rows()
        .filter { it.key == "draw:$id" }
        .groupBy { it.frame }
        .mapValues { (_, rs) -> rs.maxOf { (it.values["n"] ?: 0f).toInt() } }

    fun clear() = synchronized(lock) { rows.clear() }

    /** 取某 key 的全部记录，按写入顺序。 */
    fun rowsOf(key: String): List<Row> = rows().filter { it.key == key }

    // ── 故障注入（第 3 节自检）：每种对应一条已知坏行为，检测器必须抓到 ──
    /** M1 歌手名飞行轨迹前半段偏离 60dp 后再归位 → 应被 A1 抓到。 */
    const val INJ_TITLE_DETOUR = 1 shl 0
    /** M2 飞行中字号在中点直接跳到终点值 → 应被 A2 抓到。 */
    const val INJ_TITLE_FONT_JUMP = 1 shl 1
    /** M3 详情页按钮从第 0 帧就 alpha=1 → 应被 A3 抓到。 */
    const val INJ_DETAIL_ALPHA_EARLY = 1 shl 2
    /** M4 飞行期间详情页静态封面也可见（双封面）→ 应被 A6/A3 抓到。 */
    const val INJ_DOUBLE_COVER = 1 shl 3
    /** M5 落地交接时位置突变 20dp → 应被 A5 抓到。 */
    const val INJ_LANDING_JUMP = 1 shl 4
    /** M6 进入时把点击所在行以外的某行 alpha 置 0 → 应被 A7 抓到。 */
    const val INJ_OTHER_ROW_ALPHA0 = 1 shl 5
    /** M7 写真层级放到按钮之上 → 应被 A8 抓到。 */
    const val INJ_PHOTO_ABOVE_BUTTONS = 1 shl 6
    /** M8 退出时背景第 0 帧就开始淡 → 应被 A4（背景时序）抓到。 */
    const val INJ_BG_EARLY = 1 shl 7
    /** M9 退出结束后残留一个节点 → 应被 A9 抓到。 */
    const val INJ_RESIDUAL = 1 shl 8
    /** M10 屏外退出时把封面夹回屏幕边缘 → 应被 A10 抓到。 */
    const val INJ_CLAMP_EDGE = 1 shl 9
    /** M11 文字飞行终态字号比真实标题小 8% → 应被 A11 抓到。 */
    const val INJ_TERMINAL_FONT_SMALL = 1 shl 10
    /** M12 飞行期间始终排成一行、落地才换行 → 应被 A11 抓到。 */
    const val INJ_SINGLE_LINE = 1 shl 11
    /**
     * M20 关掉飞行层（`flySrc` 恒 null，两端静态元素不再隐藏、飞行体从不组合）
     * → 应被 A23"飞行层从未组合"抓到。这是 2026-11 那轮"封面根本没飞、断言却全绿"
     * 的复现：像素上仍能看到一块同色封面（就是终点那张静止的），只有飞行层探针能证伪。
     */
    const val INJ_FLYER_OFF = 1 shl 12

    /**
     * M22 把目标页的「就绪」人为推后 12 帧（H1 的就绪门控是显式状态，所以虚拟时钟下
     * 也测得到）。要求等待期间：源页像素与点击前完全一致、无空白帧、无第三页、
     * 迷你播放条不消失 → 应被 A26/A27/A28 抓到。
     */
    const val INJ_SLOW_READY = 1 shl 13

    /** 搜索专辑行文字跳过隐藏：用于证明检测的是实际 alpha，而非只读 VM key。 */
    const val INJ_SEARCH_ROW_EARLY = 1 shl 14

    /** 档位首帧强制从第 0 档滑向当前档：自检截图检测器是否真能看到滚动。 */
    const val INJ_SEGMENT_FROM_ZERO = 1 shl 15

    /** 菜单仍按目标页瞬切，不回显旧页：证明前后页交接检测器能抓旧缺陷。 */
    const val INJ_MENU_INSTANT = 1 shl 16

    /**
     * 2026-12-07 取证用：强制详情侧把飞行封面当作"**无内嵌封面**"（占位分支）。
     * 模拟器上没有真实的未知艺术家专辑（全部走 iTunes 兜底），要靠它复现
     * 「占位封面飞行被上下拉伸」的坏/好两条路径。只影响飞行层，不影响数据。
     */
    const val INJ_NO_COVER_SAMPLE = 1 shl 17

    /**
     * 2026-12-07 检测器自检：把占位飞行体边长退回**矩形高度**（旧实现口径）。
     * 非方形中间帧下应被 NCS 判出"首字/边长比例偏离 0.36"。默认不注入。
     */
    const val INJ_PLACEHOLDER_HEIGHT = 1 shl 18

    fun has(mask: Int): Boolean = injection and mask != 0
}

/**
 * 在真正绘制内容时登记一次 [id]（[visible] 为 false 时不登记 —— 被藏起来的元素
 * 仍然会走 draw 闭包，不能算"画了一份"）。
 */
@androidx.compose.runtime.Composable
fun androidx.compose.ui.Modifier.drawCounted(
    id: String?,
    visible: Boolean = true,
): androidx.compose.ui.Modifier {
    if (id == null || !AnimProbe.enabled) return this
    val token = androidx.compose.runtime.remember { Any() }
    return androidx.compose.ui.Modifier.drawWithContent {
        if (visible) AnimProbe.draw(id, token)
        drawContent()
    }
}
