package com.shiyin.music.ui.detail.state

import com.shiyin.music.Tab
import com.shiyin.music.ui.DetailRef

/**
 * 详情导航的纯 Kotlin 单写者模型（架构 v1.1 §5；Phase 1.2 起步，P1.3 栈化）。
 *
 * **P1.3 栈语义（任务 3，暂不接入 UI）**：内部唯一事实是 `stacks`（每个 tab 一个
 * `List<DetailRef>` 栈）+ 一个 `transition`。旧字段
 * `behind / below / promote / returnTo` 保留为**派生只读视图**，供尚未迁移的调用方读取；
 * 它们不再可写。
 *
 * 与 1.1 特征测试的**有意偏差**（用户 2026-11-14 拍板）：
 *  1. 每次 `open` 都压栈，**但栈顶已是同一目标时拒绝**（重复点击同一张是幂等；
 *     A→X→A 仍允许，不去重历史层）。旧实现拒绝的是"已有任意详情时的非压栈打开"。
 *  2. `closeTop` 只弹一层，**不重开任何页面**（修可疑①：旧 returnTo 分支会把
 *     "无源直开时残留的那层"重新打开一遍，表现为"按一次返回却回到别的页"）。
 *  3. `switchTab` **清空所有页的栈**（修可疑④：旧实现只清 detailByTab，behind/
 *     returnTo/promote 残留到下一次打开）。
 *  4. 单槽返回 → 完整栈：A→歌手→B 连按两次返回依次回到歌手、A（旧实现 A 已不可达）。
 *  5. 栈深度上限 3：超过时丢弃**最底层**。
 *  6. 起点锚点不存在时退出一律整体淡出（`exitFadeOnly`），不得飞行。
 *  7. busy 有"受理即置位"开关，**默认关闭**（保持旧 UI 时序；开启时命令受理即 busy）。
 *
 * 不变量：I1（单一事实来源）、I2（单写者）、I9（可 JVM 单测）。
 */
class DetailController(
    initialTab: Tab = Tab.Home,
    /** 每次状态变化回调（VM 适配层用它把状态桥进 Compose 的 mutableStateOf）。 */
    private val onChange: ((State) -> Unit)? = null,
    /** busy 是否在命令受理的同一笔更新里置位。默认 false = 沿用现有 UI 时序。 */
    private val busyOnAccept: Boolean = false,
) {

    /** 与 AppRoot 三相位对应；Exiting = 返回已受理、等 onFlightSettled。 */
    enum class Transition { Idle, Entering, Exiting }

    /** 快照：一次命令后的全部导航状态（只读暴露，I1）。 */
    data class State(
        val tab: Tab,
        /** 每个 tab 自己的详情栈；空列表 = 该页无详情。栈顶 = 当前打开的详情。 */
        val stacks: Map<Tab, List<DetailRef>>,
        val transition: Transition,
        /** 正在退出的那层（退出期间栈顶可能已换成下层，动画仍要知道是谁）。 */
        val exitingKey: String? = null,
        /** 飞行层正在接管的卡片 key（源卡片必须藏起来，由 [DetailController.hiddenAnchors] 派生）。 */
        val flyerCoverKey: String? = null,
        /** 起点锚点不存在（或入口无源）：退出只允许整体淡出。 */
        val exitFadeOnly: Boolean = false,
        /** P1.3 过渡字段：AppRoot 的 busy 布尔（唯一写入点 setFlightBusy）。 */
        val flightBusy: Boolean = false,
        /** P1.3 过渡字段：本次飞行的卡片实例 key（唯一写入点 setFlightKey）。 */
        val flightKey: String? = null,
        /** 受理即置位开关（默认关）。 */
        val busyOnAccept: Boolean = false,
    ) {
        val stack: List<DetailRef> get() = stacks[tab] ?: emptyList()
        val opened: DetailRef? get() = stack.lastOrNull()

        // ── 旧字段的派生视图（只读，供未迁移的调用方读取）────────────────
        /** detailBehind：栈顶下面那一层（返回目的地）。 */
        val behind: DetailRef? get() = stack.getOrNull(stack.lastIndex - 1)
        /** detailStackBelow：进入飞行期间必须保持组合的源层。 */
        val below: DetailRef? get() = stack.getOrNull(stack.lastIndex - 1)
        /** detailPromoteBehind：退出后会露出下层（弹出后栈里仍有层）。 */
        val promote: Boolean get() = transition === Transition.Exiting && stack.isNotEmpty()
        /** detailReturnTo：旧"来时那张"。栈模型里它就是下一层；保留只为读取。 */
        val returnTo: DetailRef? get() = stack.getOrNull(stack.lastIndex - 1)

        /** 飞行忙碌：开关关闭时只看 UI 写入；开启时命令受理即置位。 */
        val busy: Boolean
            get() = flightBusy || (busyOnAccept && transition !== Transition.Idle)
    }

    private var s: State = State(
        tab = initialTab,
        stacks = emptyMap(),
        transition = Transition.Idle,
        busyOnAccept = busyOnAccept,
    )
        set(value) { field = value; onChange?.invoke(value) }

    val state: State get() = s
    val openedDetail: DetailRef? get() = s.opened
    val busy: Boolean get() = s.busy
    fun detailFor(t: Tab): DetailRef? = (s.stacks[t] ?: emptyList()).lastOrNull()

    /**
     * 派生（只读，不能独立写入，I1）：**本帧不许绘制的锚点**。
     *
     * 唯一口径：飞行期间源锚点与目的地锚点都不画（架构 I4/§5.3）。退出时用
     * [State.exitingKey]（栈顶已换成下层），进入时用栈顶。
     */
    fun hiddenAnchors(): Set<String> {
        val flyer = s.flyerCoverKey
        val k = when (s.transition) {
            Transition.Entering -> s.opened?.flightKey
            Transition.Exiting -> s.exitingKey
            Transition.Idle -> null
        }
        return setOfNotNull(k, flyer)
    }

    /** 飞行层接管时源卡片要藏的 key；null = 都可见。唯一写入点。 */
    fun setCoverHiddenByFlyer(key: String?) {
        if (s.flyerCoverKey == key) return
        s = s.copy(flyerCoverKey = key)
    }

    /** 飞行忙碌标志（P1.3 第 2 步）：AppRoot 的 busy 写入只经这一条命令。 */
    fun setFlightBusy(value: Boolean) {
        if (s.flightBusy == value) return
        s = s.copy(flightBusy = value)
    }

    /** 本次飞行的卡片实例 key（P1.3 第 3 步）：唯一写入点。 */
    fun setFlightKey(key: String?) {
        if (s.flightKey == key) return
        s = s.copy(flightKey = key)
    }

    /**
     * 打开详情：压栈；**栈顶已是同一目标时拒绝**（幂等），栈深超过 [MAX_DEPTH] 时丢弃最底层。
     *
     * [behind] / [returnTo] 是旧调用方的形状，已不参与决策（栈本身就是事实）；保留参数
     * 只为减少 Phase 2 接线时的调用点改动。
     * [direct] = 无源入口（openAlbumDetailDirect 等）：先清空当前 tab 的栈再压，
     * 与旧实现"先 openedDetail=null 再开"一致。
     *
     * 返回 false = 被忽略（busy 期间）。
     */
    fun open(
        target: DetailRef,
        behind: DetailRef? = null,
        returnTo: DetailRef? = null,
        direct: Boolean = false,
    ): Boolean {
        if (s.busy) return false
        // 栈顶已是同一目标：重复打开是幂等的，拒绝；A→X→A 仍允许（X 不在栈顶）。
        if (!direct && s.stack.lastOrNull()?.flightKey == target.flightKey) return false
        val old = if (direct) emptyList() else s.stack
        val pushed = (old + target).let { if (it.size > MAX_DEPTH) it.drop(it.size - MAX_DEPTH) else it }
        s = s.copy(
            stacks = s.stacks + (s.tab to pushed),
            transition = Transition.Entering,
            exitingKey = null,
            exitFadeOnly = false,
        )
        return true
    }

    /**
     * 返回键/返回按钮：**只弹一层**，不重开任何页面。
     *
     * [hasOrigin] = 该层的起点锚点此刻是否存在。false 时 `exitFadeOnly=true`，
     * UI 必须整体淡出而不是飞行（入口无源 / 元素已被回收）。
     *
     * 返回 false = 被忽略（busy 期间）或栈已空。
     */
    fun closeTop(hasOrigin: Boolean = true): Boolean {
        if (s.busy) return false
        val st = s.stack
        if (st.isEmpty()) return false
        val popped = st.last()
        s = s.copy(
            stacks = s.stacks + (s.tab to st.dropLast(1)),
            transition = Transition.Exiting,
            exitingKey = popped.flightKey,
            exitFadeOnly = !hasOrigin,
        )
        return true
    }

    /**
     * 切 tab：**清空所有页的栈**（修可疑④），不播退出动画；飞行中的转场作废。
     */
    fun switchTab(tab: Tab) {
        if (s.tab == tab && s.stacks.isEmpty()) return
        s = s.copy(
            tab = tab,
            stacks = emptyMap(),
            transition = Transition.Idle,
            exitingKey = null,
            exitFadeOnly = false,
        )
    }

    /** 飞行落定：transition 回 Idle（busy 释放由 UI 的 setFlightBusy 负责）。 */
    fun onFlightSettled() {
        s = s.copy(transition = Transition.Idle, exitingKey = null, exitFadeOnly = false)
    }

    companion object {
        /** 栈深度上限：超过时丢弃最底层。 */
        const val MAX_DEPTH = 3
    }
}
