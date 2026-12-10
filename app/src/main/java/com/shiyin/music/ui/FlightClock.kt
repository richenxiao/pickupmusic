@file:OptIn(androidx.compose.animation.ExperimentalSharedTransitionApi::class)

package com.shiyin.music.ui

import androidx.compose.animation.BoundsTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector4D
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.TwoWayConverter
import androidx.compose.animation.core.VectorizedFiniteAnimationSpec
import androidx.compose.animation.core.tween
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Rect
import com.shiyin.music.ui.theme.Motion

/**
 * 详情转场的**统一时钟**（D2/D3 的根因修复）。
 *
 * 此前封面走 Compose sharedElement 自己的 tween、标题/歌手各走一个 Animatable、
 * 背景 scrim 又是一个 Animatable —— 四个动画各自在不同的帧启动，实测封面与文字
 * 同帧进度差 0.095（D3），点击到起飞 3 帧（D2）。
 *
 * 这里只保留**一个线性时间源 t**（单位 = d = Motion.FlightMs），所有几何/透明度
 * 都由它解析出来：
 *  - 封面：`boundsTransform` 返回 [ClockSpec]，sharedElement 每帧问它要 bounds，
 *    它按 t 算，不再自己计时；
 *  - 文字飞行层：直接读 [geometryP]；
 *  - 背景/逐元素：[sub] 按预览的 delay/duration 系数求值。
 *
 * 因为大家读的是同一个 t，"锚点晚一帧才测到"只会让那一帧不画，**不会**让进度落后。
 */
object Flight {
    private var rawT by mutableFloatStateOf(0f)

    /**
     * "转场仍在进行"的**布尔**镜像（t<1）。
     *
     * 组合里判"飞行是否还在跑"不能直接读 [t]：rawT 每帧都在写，任何组合期读都会
     * 让整个宿主（含整页详情内容）每帧重组——歌手名飞行掉帧的主因。这个状态只在
     * t 越过 1 的那一次写入时变化，读它的组合只失效一次。
     */
    private var runningState by androidx.compose.runtime.mutableStateOf(false)
    val running: Boolean get() = runningState

    /** 距本次转场开始的时间，单位 d（0..1）。线性，未加缓动。 */
    val t: Float get() = rawT

    /** 本次转场的 flightKey；null = 没有进行中的转场。 */
    var key by androidx.compose.runtime.mutableStateOf<String?>(null)
        private set

    /** true = 退出（详情→卡片），false = 进入。 */
    var reverse by androidx.compose.runtime.mutableStateOf(false)
        private set

    /** 缓动后的时间进度（进入 0→1，退出也是 0→1，因为 sharedElement 会自己换起止点）。 */
    val eased: Float get() = Motion.Standard.transform(t.coerceIn(0f, 1f))

    /** 文字/写真几何进度：进入 0→1，退出 1→0。 */
    val geometryP: Float get() = if (reverse) 1f - eased else eased

    /**
     * 子动画求值：从 [startF]（d 系数）开始、持续 [durF]，返回 0..1。
     * 预览里所有"延迟 x、时长 y"的元素都走这里。
     */
    fun sub(startF: Float, durF: Float, easing: Easing = LinearEasing): Float {
        if (durF <= 0f) return if (t >= startF) 1f else 0f
        val local = ((t - startF) / durF).coerceIn(0f, 1f)
        return easing.transform(local)
    }

    /**
     * 把时钟归零并定方向，但**不起播**。
     * 退出流程里"撤占位 → 等源页列表组合"要花两帧，这两帧背景必须还是进入完成态：
     * 若不先 arm，t 还停在上一次的 1，退出背景公式会立刻算出 alpha=0（整页闪没）。
     */
    fun arm(flightKey: String?, exiting: Boolean) {
        key = flightKey
        reverse = exiting
        rawT = 0f
        runningState = true
    }

    /**
     * 起播首帧的时间余量：点击发生在**上一帧**，转场从那一刻就算开始了；但宿主
     * 要等下一次组合才拿到 open，时钟若从 0 起播，这一帧白白停着（D2 实测 3 帧）。
     * 补偿一个 60Hz 帧的时间量，实测起飞回到 2 帧内。
     */
    private const val LEAD_F = 16f / Motion.FlightMs

    /** 一个 60Hz 帧的时间量（[LEAD_F] 的分子、起播首帧的推定帧间隔共用）。 */
    private const val FRAME_MS = 16f

    /**
     * 从 LEAD_F 播到 1。**按帧时间差推进**，不用 Animatable 的时间线：
     * Animatable 在起播后第一帧给的 playTime 是 0（值原地不动），实测让所有元素
     * 白等一帧（D2 点击到起飞多 1 帧、D3 文字/封面都晚一帧）。逐帧累加没有这一帧。
     * [scale] = 系统动画缩放（MotionDurationScale 的等价物）：它是"时长倍数"，
     * 10 = 慢 10 倍，所以每帧推进量要**除以**它（2026-12-10 修正：旧实现乘以它，
     * 系统里所有 Compose 动画慢 10 倍时飞行反而快 10 倍 —— 封面 3 帧就落位，
     * 观感是"封面瞬间蹦到目标页"）。0 时立刻落定。
     */
    suspend fun play(flightKey: String?, exiting: Boolean, scale: Float = 1f) {
        arm(flightKey, exiting)
        rawT = LEAD_F
        if (scale <= 0f) {
            rawT = 1f
            runningState = false
            return
        }
        val slow = scale.coerceAtLeast(0.01f)
        var last = -1L
        while (rawT < 1f) {
            val now = androidx.compose.runtime.withFrameNanos { it }
            // 第一次拿到帧时间时 `last` 不能只被"记住"而不推进：rawT 此刻已经是 LEAD_F
            // （起播帧 = 点击的下一帧），再白等一帧就等于把 LEAD_F 停两帧 —— 实测每个入口、
            // 每个方向都是这条签名：`q=0.0 → 0.01035 → 0.01035 → 0.05157 …`（断言 A27）。
            // 视觉上就是"起飞后先定住一下"，即用户报的"封面在原位停三帧"。
            // 起播首帧的帧间隔按 60Hz 推定（与 LEAD_F 同一假设）。
            if (last < 0) last = now - (FRAME_MS * 1_000_000f).toLong()
            if (now > last) {
                rawT = (rawT + (now - last) / 1_000_000f / slow / Motion.FlightMs)
                    .coerceIn(0f, 1f)
            }
            last = now
        }
        runningState = false
    }

    /** 直接落定（切页丢弃详情等不播动画的路径）。 */
    fun settle() {
        key = null
        rawT = 1f
        runningState = false
    }

    /**
     * [play] 的**纯函数**内核：同样的加帧/推进规则，不发帧、不写 Compose 状态。
     * JVM 单测（FlightDurationTest）用它锁住"scale 是时长倍数（越大越慢）"的语义 ——
     * 2026-12-10 旧实现写反（乘以 scale ⇒ 10× 时快 10 倍）导致封面 3 帧落位。
     */
    internal class FlightProgress(scale: Float) {
        private val slow = if (scale <= 0f) 0f else scale.coerceAtLeast(0.01f)
        var rawT: Float = if (slow == 0f) 1f else LEAD_F
            private set

        /** 推进一帧（[frameNanos] = 帧间隔纳秒）；返回是否仍未落定。 */
        fun advance(frameNanos: Long): Boolean {
            if (slow == 0f || rawT >= 1f) {
                rawT = 1f
                return false
            }
            rawT = (rawT + frameNanos / 1_000_000f / slow / Motion.FlightMs).coerceIn(0f, 1f)
            return rawT < 1f
        }
    }

    /** 统一时钟驱动的 bounds 动画规格（给需要条件分支的调用点直接用）。 */
    val spec: FiniteAnimationSpec<Rect> = ClockSpec()

    /** 所有参与转场的封面/写真共用这一个 BoundsTransform。 */
    val boundsTransform: BoundsTransform = BoundsTransform { _, _ -> spec }
}

/** 退出时其余元素的 ease-in（预览 closeArtistText / 逐元素退场同一条）。 */
val FlightExitEasing: Easing = CubicBezierEasing(0.42f, 0f, 1f, 1f)

/**
 * 把 sharedElement 的 bounds 动画改成"查表"：每帧按统一时钟插值。
 * 时长仍报 d，让 SharedTransitionScope 的 isTransitionActive 语义不变。
 */
private class ClockSpec : FiniteAnimationSpec<Rect> {
    @Suppress("UNCHECKED_CAST")
    override fun <V : androidx.compose.animation.core.AnimationVector> vectorize(
        converter: TwoWayConverter<Rect, V>,
    ): VectorizedFiniteAnimationSpec<V> =
        // Rect 的向量化固定是 AnimationVector4D（left/top/right/bottom）。
        ClockVectorSpec as VectorizedFiniteAnimationSpec<V>
}

private object ClockVectorSpec : VectorizedFiniteAnimationSpec<AnimationVector4D> {
    override val isInfinite: Boolean = false

    override fun getValueFromNanos(
        playTimeNanos: Long,
        initialValue: AnimationVector4D,
        targetValue: AnimationVector4D,
        initialVelocity: AnimationVector4D,
    ): AnimationVector4D {
        val f = Flight.eased
        return AnimationVector4D(
            initialValue.v1 + (targetValue.v1 - initialValue.v1) * f,
            initialValue.v2 + (targetValue.v2 - initialValue.v2) * f,
            initialValue.v3 + (targetValue.v3 - initialValue.v3) * f,
            initialValue.v4 + (targetValue.v4 - initialValue.v4) * f,
        )
    }

    override fun getVelocityFromNanos(
        playTimeNanos: Long,
        initialValue: AnimationVector4D,
        targetValue: AnimationVector4D,
        initialVelocity: AnimationVector4D,
    ): AnimationVector4D = AnimationVector4D(0f, 0f, 0f, 0f)

    override fun getDurationNanos(
        initialValue: AnimationVector4D,
        targetValue: AnimationVector4D,
        initialVelocity: AnimationVector4D,
    ): Long = Motion.FlightMs * 1_000_000L
}
