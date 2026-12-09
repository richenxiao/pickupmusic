package com.shiyin.music.ui.detail.state

import com.shiyin.music.Tab
import com.shiyin.music.ui.DetailRef

/**
 * 详情导航的纯 Kotlin 单写者模型（架构 v1.1 §5；Phase 1.2 起步，P1.3 栈化）。
 *
 * **内部唯一事实**：每个 tab 一个 `List<Entry>` 栈 + 一个 `transition`。
 * 每层保存：目标（`DetailRef` = 类型+id）、滚动位置、起点锚点 key。
 * 旧字段 `behind / below / promote / returnTo` 保留为**派生只读视图**。
 *
 * 用户 2026-11-14 裁决（覆盖 1.1 特征测试里的旧行为）：
 *  1. 每次 `open` 都压栈；**栈顶已是同一目标时拒绝**（防双击；A→X→A 仍允许）。
 *  2. 栈深上限 **20**（[MAX_DEPTH]，集中在这一处），溢出丢弃最底层。
 *     返回时恢复该层保存的滚动位置（[State.openedScroll]）。
 *  3. `exitFadeOnly` 只在**起点锚点不存在**（被回收/列表刷新）时触发；
 *     封面滚出屏幕但锚点仍存在 ⇒ 仍飞行（[closeTop] 的 hasOrigin）。
 *  4. `closeTop` 只弹一层、不重开；`switchTab` 清空所有栈；busy 开关默认关。
 *
 * 不变量：I1（单一事实来源）、I2（单写者）、I9（可 JVM 单测）。
 */
class DetailController(
    initialTab: Tab = Tab.Home,
    /** 每次状态变化回调（VM 适配层用它把状态桥进 Compose 的 mutableStateOf）。 */
    private val onChange: ((State) -> Unit)? = null,
    /** busy 是否在命令受理的同一笔更新里置位。默认 false = 沿用现有 UI 时序。 */
    private val busyOnAccept: Boolean = false,
    /**
     * 同一实体在栈里允许出现的次数上限 K（用户 2026-11-17 定稿）。
     *
     * 再点第 K 次时**不再压栈**，而是回到它最近一次出现的那一层，并丢弃其上所有层。
     * 默认 2；JVM 用例对 K=2 和 K=3 都要通过（所以这里是参数，不是写死的分支）。
     */
    private val maxOccurrences: Int = MAX_OCCURRENCES,
) {

    /** 与 AppRoot 三相位对应；Exiting = 返回已受理、等 onFlightSettled。 */
    enum class Transition { Idle, Entering, Exiting }

    /** 栈里的一层：目标 + 该层自己的滚动位置 + 起点锚点 key。 */
    data class Entry(
        val ref: DetailRef,
        /** 该层被打开时的起点锚点 key（源卡片）；null = 无源，退出一律淡出。 */
        val originKey: String? = null,
        /** 该层滚到的位置（px）；返回提升回该层时恢复。 */
        val scroll: Int = 0,
    )

    /** 快照：一次命令后的全部导航状态（只读暴露，I1）。 */
    data class State(
        val tab: Tab,
        /** 每个 tab 自己的详情栈；空列表 = 该页无详情。栈顶 = 当前打开的详情。 */
        val stacks: Map<Tab, List<Entry>>,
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
        val stack: List<Entry> get() = stacks[tab] ?: emptyList()
        val openedEntry: Entry? get() = stack.lastOrNull()
        val opened: DetailRef? get() = openedEntry?.ref
        /** 返回提升回该层时要恢复的滚动位置。 */
        val openedScroll: Int get() = openedEntry?.scroll ?: 0

        // ── 旧字段的派生视图（只读，供未迁移的调用方读取）────────────────
        /** detailBehind：栈顶下面那一层（返回目的地）。 */
        val behind: DetailRef? get() = stack.getOrNull(stack.lastIndex - 1)?.ref
        /** detailStackBelow：进入飞行期间必须保持组合的源层。 */
        val below: DetailRef? get() = stack.getOrNull(stack.lastIndex - 1)?.ref
        /** detailPromoteBehind：退出后会露出下层（弹出后栈里仍有层）。 */
        val promote: Boolean get() = transition === Transition.Exiting && stack.isNotEmpty()
        /** detailReturnTo：旧"来时那张"。栈模型里它就是下一层；保留只为读取。 */
        val returnTo: DetailRef? get() = stack.getOrNull(stack.lastIndex - 1)?.ref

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
    fun detailFor(t: Tab): DetailRef? = (s.stacks[t] ?: emptyList()).lastOrNull()?.ref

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

    /** 记录栈顶这一层当前的滚动位置（返回提升回它时恢复）。 */
    fun updateTopScroll(scroll: Int) {
        val st = s.stack
        val top = st.lastOrNull() ?: return
        if (top.scroll == scroll) return
        s = s.copy(stacks = s.stacks + (s.tab to st.dropLast(1) + top.copy(scroll = scroll)))
    }

    /**
     * 栈顶同一层的**原地重进**（2026-12-06 报障①，第 4 步专用）。
     *
     * 播放页 → 歌手页 → 再拉起播放页 → 再点播放页的歌手名：目标层已是栈顶，
     * [open] 按规则 1 拒绝压栈，但它脚下的源层换了（第一次是专辑页，这次是播放页），
     * 旧 originKey 指向专辑页的名字锚点 —— 不换就是"没有飞行、播放页硬切消失"。
     * 这里只替换顶层的起点锚点，不动层数/滚动；是否补播进入由调用方决定。
     */
    fun replaceTopOrigin(entry: Entry) {
        val st = s.stack
        if (st.isEmpty()) return
        val cur = st.last()
        if (cur.ref.flightKey != entry.ref.flightKey) return
        s = s.copy(stacks = s.stacks + (s.tab to st.dropLast(1) + entry))
    }

    /**
     * 同一实体的**原地换实例**（2026-12-09 D② 飞行修复）：播放页点同一个歌手名时，
     * 目标页已在栈顶，但 flightKey 从 album-artist-X 换成 player-artist-X。
     * 保留层数/滚动，只把顶层 Entry 换成新 ref，让宿主按新 flightKey 重播进入飞行
     * ——而不是压出第二个同实体层（E 的两次返回）或硬切（无飞行）。
     */
    fun replaceTopEntry(entry: Entry) {
        val st = s.stack
        if (st.isEmpty()) return
        val top = st.last()
        if (top.ref.type != entry.ref.type || top.ref.id != entry.ref.id) return
        s = s.copy(stacks = s.stacks + (s.tab to st.dropLast(1) + entry))
    }

    /** 原地重进后补一笔 Entering（不增层）：宿主据此把 shown 重置并按新起点重播。 */
    fun markEntering() {
        s = s.copy(transition = Transition.Entering, exitingKey = null, exitFadeOnly = false)
    }

    /**
     * 打开详情：压栈；**栈顶已是同一目标时拒绝**（幂等），栈深超过 [MAX_DEPTH] 时丢弃最底层。
     *
     * [originKey] = 起点锚点 key（无源入口传 null，退出一律整体淡出）。
     * [behind] / [returnTo] 是旧调用方的形状，已不参与决策；保留参数只为减少接线改动。
     * [direct] = 无源入口：先清空当前 tab 的栈再压。
     *
     * 返回 false = 被忽略（busy 期间 / 栈顶重复）。
     */
    fun open(
        target: DetailRef,
        originKey: String? = null,
        behind: DetailRef? = null,
        returnTo: DetailRef? = null,
        direct: Boolean = false,
    ): Boolean {
        if (s.busy) return false
        val old = if (direct) emptyList() else s.stack
        // 规则 1：栈顶就是它 → 忽略（防双击）。
        if (old.lastOrNull()?.ref?.flightKey == target.flightKey) return false
        // 规则 2：同一实体已出现 K 次 → 回到最近一次出现的那一层，丢弃其上所有层，不新增层。
        val occurrences = old.count { it.ref.flightKey == target.flightKey }
        if (occurrences >= maxOccurrences) {
            val at = old.indexOfLast { it.ref.flightKey == target.flightKey }
            s = s.copy(
                stacks = s.stacks + (s.tab to old.take(at + 1)),
                transition = Transition.Idle,
                exitingKey = null,
                exitFadeOnly = false,
            )
            return true
        }
        // 规则 3：未达 K → 压栈；超过 20 层丢最底层（保险）。
        val pushed = (old + Entry(target, originKey))
            .let { if (it.size > MAX_DEPTH) it.drop(it.size - MAX_DEPTH) else it }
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
     * UI 必须整体淡出。锚点存在（即使元素已滚出屏幕）⇒ 仍飞行。
     *
     * 返回 false = 被忽略（busy 期间）或栈已空。
     */
    fun closeTop(hasOrigin: Boolean = true): Boolean {
        if (s.busy) return false
        val st = s.stack
        if (st.isEmpty()) return false
        val popped = st.last()
        // 2026-12-09 任务 E：同一实体（type+id）可能因入口不同被相邻压了两层
        // （例如歌手页 A 从专辑进入后，又从播放页点同一个歌手名进来：flightKey
        // 变成 player-artist-A）。只弹一层会把底下同实体的那层“升位”上来，
        // 画面看起来没动 —— 用户看到的就是“歌手页要按两次返回才退出”。
        // 一次返回必须离开当前这一页：把相邻的同实体层一并收起。
        // 不相邻的重复（A→B→A）不受影响，仍保留历史。
        var remaining = st.dropLast(1)
        while (remaining.isNotEmpty()) {
            val top = remaining.last()
            if (top.ref.type == popped.ref.type && top.ref.id == popped.ref.id) {
                remaining = remaining.dropLast(1)
            } else {
                break
            }
        }
        s = s.copy(
            stacks = s.stacks + (s.tab to remaining),
            transition = Transition.Exiting,
            exitingKey = popped.ref.flightKey,
            exitFadeOnly = !hasOrigin,
        )
        return true
    }

    /** 只切换"当前 tab"，**保留**各页已有的栈（阶段二接线用；切标签清空走 [switchTab]）。 */
    fun setTab(tab: Tab) {
        if (s.tab == tab) return
        s = s.copy(tab = tab)
    }

    /** 切 tab：**清空所有页的栈**（修可疑④），不播退出动画；飞行中的转场作废。 */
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
        /** 栈深度上限：超过时丢弃最底层（用户 2026-11-14 裁决：3 → 20）。 */
        const val MAX_DEPTH = 20
        /** 同一实体允许出现的次数上限（用户 2026-11-17 定稿）。 */
        const val MAX_OCCURRENCES = 2
    }
}
