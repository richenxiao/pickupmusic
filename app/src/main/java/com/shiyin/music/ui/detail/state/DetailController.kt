package com.shiyin.music.ui.detail.state

import com.shiyin.music.Tab
import com.shiyin.music.ui.DetailRef

/**
 * 详情导航的纯 Kotlin 单写者模型（架构 v1.1 §5，Phase 1.2）。
 *
 * 职责：把 MainViewModel 里 8 个多写者状态（openedDetail / detailBusy / detailReturnTo /
 * detailBehind / detailStackBelow / detailPromoteBehind / 按页的 detailByTab / busy 空窗）
 * 收敛为**一个状态对象 + 四条命令**（不变量 I1/I2/I9）。不依赖 Compose，可 JVM 单测。
 *
 * 行为基准 = Phase 1.1 特征测试（DetailNavCharacterizationTest）实测的现有行为，
 * **沿用当前行为、不重新设计**（架构 §5.3）。与现有实现的已知分歧只有一处，且是
 * 刻意的：busy 在**命令受理的同一笔状态更新里**置位/解除——现有实现由 AppRoot 的
 * LaunchedEffect 在点击帧的下一帧才置位，中间有一帧空窗（特征测试实测可命中，
 * "点击后立即返回会绕过忽略规则"的成因）；Phase 1.3 接入时由用户拍板是否保留此变化。
 *
 * 字段含义逐条对照现有 VM（特征测试六元组同名）：
 *  · [State.detailByTab] —— P7 的 per-tab 详情；`openedDetail` = detailByTab[tab]；
 *  · [State.behind] —— `detailBehind`：返回目的地（提升用）。open 时单点落值
 *    （behind 参数，**无参也覆盖为 null**，与 openDetailInternal 现状一致），提升完成清零；
 *  · [State.below] —— `detailStackBelow`：飞行期间必须保持组合的源层（视觉），
 *    **进入飞行落定即清零**（H4）；
 *  · [State.promote] —— `detailPromoteBehind`：返回动作已受理、退出飞行结束后抬回 behind；
 *  · [State.returnTo] —— `detailReturnTo`：现有入口设置 behind 的调用方同时设它；
 *    closeTop 在 behind 为空时消费它（把那一层**重新打开一遍**，特征测试 S7 已固化）。
 */
class DetailController(
    initialTab: Tab = Tab.Home,
    /** 每次状态变化回调（VM 适配层用它把状态桥进 Compose 的 mutableStateOf）。 */
    private val onChange: ((State) -> Unit)? = null,
) {

    /** 快照：一次命令后的全部导航状态（只读暴露，I1；busy 由 transition 派生，不独立写入）。 */
    data class State(
        val tab: Tab,
        val detailByTab: Map<Tab, DetailRef?>,
        val behind: DetailRef?,
        val below: DetailRef?,
        val promote: Boolean,
        val returnTo: DetailRef?,
        val transition: Transition,
        /** 正在退出的那份详情（退出期间 opened 已为 null，动画仍需知道是谁）。 */
        val exitingKey: String? = null,
        /** 飞行层正在接管的卡片 key（源卡片必须藏起来，由 [hiddenAnchors] 派生）。 */
        val flyerCoverKey: String? = null,
        /**
         * P1.3 过渡字段：AppRoot 的 busy 布尔由这里持有（唯一写入点 [setFlightBusy]）。
         * 现有实现由 AppRoot 在点击帧的下一帧才置位；行为不变，故**不**由 transition 派生。
         * 待 Phase 2 收敛为 `transition !is Idle`。
         */
        val flightBusy: Boolean = false,
        /** P1.3 过渡字段：本次飞行的卡片实例 key（唯一写入点 [setFlightKey]）。 */
        val flightKey: String? = null,
    ) {
        val opened: DetailRef? get() = detailByTab[tab]
        val busy: Boolean get() = transition !== Transition.Idle
    }

    /** 与 AppRoot 三相位对应；Exiting=返回已受理、等 onFlightSettled。 */
    enum class Transition { Idle, Entering, Exiting }

    private var s: State = State(
        tab = initialTab,
        detailByTab = emptyMap(),
        behind = null,
        below = null,
        promote = false,
        returnTo = null,
        transition = Transition.Idle,
    )
        set(value) { field = value; onChange?.invoke(value) }

    val state: State get() = s
    val openedDetail: DetailRef? get() = s.opened
    val busy: Boolean get() = s.busy
    fun detailFor(t: Tab): DetailRef? = s.detailByTab[t]

    /**
     * 派生（只读，不能独立写入，I1）：**本帧不许绘制的锚点**。
     *
     * 唯一口径：飞行期间源锚点与目的地锚点都不画（架构 I4/§5.3）。现有实现把这套规则
     * 散在 AppRoot 的 SideEffect / 各详情页的 coverHidden 里，Phase 1.3 收敛到这一个函数。
     * 空集 = 没有飞行，所有锚点正常绘制。
     */
    fun hiddenAnchors(): Set<String> {
        val flyer = s.flyerCoverKey
        if (s.transition === Transition.Idle) return setOfNotNull(flyer)
        val k = s.opened?.flightKey ?: s.exitingKey ?: return setOfNotNull(flyer)
        return setOfNotNull(k, flyer)
    }

    /**
     * 飞行层接管时源卡片要藏的 key；null = 都快照可见。
     *
     * 这是 `detailCoverHiddenKey` 的**唯一写入点**（P1.3 第 1 步）：原先由 AppRoot 的
     * SideEffect 直接写 VM，再由 onDispose 兜底归还；现在都走这条命令，派生值只读。
     */
    fun setCoverHiddenByFlyer(key: String?) {
        if (s.flyerCoverKey == key) return
        s = s.copy(flyerCoverKey = key)
    }

    /**
     * 飞行忙碌标志（P1.3 第 2 步）：AppRoot 原先把 `vm.detailBusy` 直接写 VM（8 处），
     * 现在只经这一个命令进入 controller。**保持原时序**——进入 `true` 仍在 LaunchedEffect
     * 真正起跑那一帧，落定 `false` 仍在 finally/撤层那一帧；不提前到命令受理帧。
     */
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
     * 打开详情。behind != null 表示"叠在当前已打开的详情之上"（压栈）——仅当
     * behind 与当前打开的那张**同 flightKey** 才放行（现有 stacking 判据）。
     * returnTo：null = 保持现有 returnTo 不变（openDetailInternal 现状不触碰它，
     * 残留即残留；设 behind 的入口都显式传 returnTo=同一张）。
     *
     * direct：镜像 openAlbumDetailDirect / openArtistDetailDirect 的"无源入口"——
     * busy 期间照旧拒绝，但**先把当前打开的详情清掉再开**（不播退出动画、behind 落
     * null），绕过"已有详情非压栈"守卫。
     *
     * 返回 false = 被忽略（busy 期间 / 已有详情且非压栈且非 direct）。
     */
    fun open(
        target: DetailRef,
        behind: DetailRef? = null,
        returnTo: DetailRef? = null,
        direct: Boolean = false,
    ): Boolean {
        if (direct) {
            if (s.busy) return false
            s = s.copy(detailByTab = s.detailByTab + (s.tab to null))
        }
        val stacking = behind != null && s.opened?.flightKey == behind.flightKey
        if (s.busy || (s.opened != null && !stacking)) return false
        s = s.copy(
            detailByTab = s.detailByTab + (s.tab to target),
            behind = behind,
            below = if (stacking) behind else null,
            promote = false,
            returnTo = returnTo ?: s.returnTo,
            transition = Transition.Entering,
            exitingKey = null,
        )
        return true
    }

    /**
     * 返回键/返回按钮/关闭。与 requestCloseDetail 同一决策序，busy 期间忽略：
     * ① behind 非空 → 受理提升：promote=true、opened 置空、**returnTo 当场清零**
     *    （不清的话，下一次返回会把刚抬回来的这层"重新打开一遍"——"返回没反应"成因）；
     * ② behind 空而 returnTo 非空 → 把 returnTo 那张**重新打开一遍**（现状，S7 固化：
     *    openAlbumDetailDirect 等无源入口不动 returnTo，残留由此分支消费）；
     * ③ 都空 → 普通退出。
     */
    fun closeTop(): Boolean {
        if (s.busy) return false
        val behind = s.behind
        if (behind != null) {
            s = s.copy(
                detailByTab = s.detailByTab + (s.tab to null),
                promote = true,
                returnTo = null,
                transition = Transition.Exiting,
                exitingKey = s.opened?.flightKey,
            )
            return true
        }
        val back = s.returnTo
        if (back != null) {
            // 与 requestCloseDetail 现状一致：**先清当前 opened 再重开**那一层
            // （App 里也是 `openedDetail = null` 后再 openDetailInternal(back)）；
            // 不先清会被"已有详情非压栈"守卫拒掉。behind 落 null ⇒ 普通前台详情。
            s = s.copy(
                detailByTab = s.detailByTab + (s.tab to null),
                returnTo = null,
                transition = Transition.Idle,
                exitingKey = null,
            )
            return open(back)
        }
        if (s.opened != null) {
            s = s.copy(
                detailByTab = s.detailByTab + (s.tab to null),
                transition = Transition.Exiting,
                exitingKey = s.opened?.flightKey,
            )
        }
        return true
    }

    /**
     * 切 tab：**切走即丢弃**（1a 现状）——除新 tab 外所有页的详情当场清空、不播退出
     * 动画；飞行中的详情属于被丢弃的页 ⇒ 飞行作废、busy 解除（AppRoot try/finally 的
     * busy 释放）。behind/below/returnTo/promote 照现状**不清**（discardOtherDetails
     * 只清 detailByTab 与 surface；残留行为原样保留，见特征测试与报告的"可疑行为"清单）。
     */
    fun switchTab(tab: Tab) {
        val dropped = s.detailByTab.filterKeys { it != tab }.keys
        val busyDropped = s.busy && s.tab != tab
        s = s.copy(
            tab = tab,
            detailByTab = if (dropped.isEmpty()) s.detailByTab else s.detailByTab - dropped,
            transition = if (busyDropped) Transition.Idle else s.transition,
            exitingKey = null,
        )
    }

    /**
     * 飞行落定（进入与退出共用一次调用）：
     *  · 退出 + promote → behind 抬回前台（不重播进入动画）、behind/promote 清零；
     *  · 进入 → below 清零（H4：源层飞行结束才处理）；
     *  · transition 一律回 Idle（busy 解除）。
     */
    fun onFlightSettled() {
        s = when {
            s.transition == Transition.Exiting && s.promote && s.behind != null ->
                s.copy(
                    detailByTab = s.detailByTab + (s.tab to s.behind),
                    behind = null,
                    below = null,
                    promote = false,
                    transition = Transition.Idle,
                    exitingKey = null,
                )
            s.transition == Transition.Exiting && s.promote ->
                s.copy(below = null, promote = false, transition = Transition.Idle, exitingKey = null)
            else -> s.copy(below = null, transition = Transition.Idle, exitingKey = null)
        }
    }
}
