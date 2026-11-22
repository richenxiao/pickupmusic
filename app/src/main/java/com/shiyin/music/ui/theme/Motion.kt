package com.shiyin.music.ui.theme

import androidx.compose.animation.core.CubicBezierEasing

/**
 * 全局动效 token。
 *
 * 为什么要有这个文件：项目里动画时长散落在各处（250/200/150/260/240/180/160...），
 * 每加一个动画就多一套参数，质感无法统一。后续所有新增动画的时长/曲线都应从这里取。
 *
 * 曲线取自 Material 3 的 Emphasized 族（Android 14 FadeForwards 同源）：
 *  - EmphasizedDecelerate: 进场用，起步快、收尾缓
 *  - EmphasizedAccelerate: 退场用，起步缓、收尾快
 * 两者配对使用才有"呼吸感"，单用一个会显得生硬。
 *
 * ### K-A（2026-10-27）：**不要**再自己加"动画时长闸门"——Compose 已经自带
 *
 * 任务里要求"照 FlClash 的 `motionDuration` 加一道闸，系统『移除动画』开关一开就归零"，
 * 并断言"本项目完全没有，属于无障碍缺陷"。**这个前提不成立**：
 *
 *  · Flutter **需要**手写这道闸（框架不管）；
 *  · Compose **自带**：`androidx.compose.ui.MotionDurationScale` 这个 coroutine-context
 *    元素由 Android 实现 `androidx.compose.ui.platform.MotionDurationScaleImpl` 提供，
 *    它读的就是 `Settings.Global.ANIMATOR_DURATION_SCALE`。`Transition` / `Animatable` /
 *    `animate*AsState` **全部**按它缩放播放时长 ⇒ 系统把动画缩放设成 0 时，
 *    Compose 动画**自动**变成 0 时长。
 *
 *  证据（本仓库依赖里确认存在，非推测）：对 gradle 缓存中的 compose AAR 做只读扫描，
 *  命中 `MotionDurationScale.class` / `MotionDurationScale$Key.class` /
 *  `platform/MotionDurationScaleImpl.class`（compose-ui 1.8.2）。
 *
 * ⇒ 加闸门是**重复劳动**，还会让"时长"有两个真源（配置 + 系统），日后必然打架。
 *   所以本文件**只加这条说明、不加代码**；真正要测的是"开了『移除动画』之后转场是否
 *   瞬时完成"，那属于真机验收项。完整结论见 docs/requirements-live.md 的 K-A。
 */
object Motion {
    // ── 时长：全部取自 Material 3 官方 duration 刻度 ──
    // 官方刻度：Short 50/100/150/200，Medium 250/300/350/400，
    //          Long 450/500/550/600，ExtraLong 700/800/900/1000。
    // 不要用刻度外的数值（如 140、260、240）—— 那会让后续每个动画各自为政，
    // 质感无法统一，这正是项目现在的毛病。

    /** 进场时长 = Medium2。300ms 足够让眼睛跟上，又不会让用户觉得慢。 */
    const val EnterMs = 300

    /** 退场时长 = Short3。退场必须比进场快 —— 人眼对"消失"的容忍度远低于"出现"。 */
    const val ExitMs = 150

    /** 进场延迟。这段延迟就是"交接窗口"，让旧页先走一步，避免双层叠加。 */
    const val EnterDelayMs = 90

    // ── 转场位移：单位是"屏宽的**分之一**"（**越小位移越大**）──
    // 2026-10-27 实测反馈：1/12（≈30dp）"感觉不出来" → 放到 1/6（≈60dp）后**反而更差**
    // （两页反向滑动 + 半透明交叉互相打架）。**缩回 1/12**：这是实测过最不坏的值，
    // 再大就打架。真要"看得见的高级感"，该换的是转场**形式**（推进式/共享元素），
    // 不是继续加位移。
    /** 进场位移 = 屏宽 / 12（≈30dp@360dp 屏）。 */
    const val EnterSlideDiv = 12

    /** 退场位移 = 屏宽 / 24 —— 取进场的一半，形成视差（老页退得慢，新页进得快）。 */
    const val ExitSlideDiv = 24

    // ── 曲线：与 material3.tokens.MotionTokens 官方值逐位一致 ──
    /** 进场曲线（官方 EasingEmphasizedDecelerate） */
    val EmphasizedDecelerate = CubicBezierEasing(0.05f, 0.7f, 0.1f, 1f)

    /** 退场曲线（官方 EasingEmphasizedAccelerate） */
    val EmphasizedAccelerate = CubicBezierEasing(0.3f, 0f, 0.8f, 0.15f)

    /** 通用曲线（官方 EasingStandard），用于不强调进/退方向的中性动画 */
    val Standard = CubicBezierEasing(0.2f, 0f, 0f, 1f)

    /** 短时退出：与歌词页已有的退场曲线一致。 */
    val QuickExit = CubicBezierEasing(0.4f, 0f, 1f, 1f)

    // ── 2026-10-30 封面转场定稿（原型：拾音：封面转场预览.html）──────────────
    // 所有时长/缓动/错开只在这里定义，首页与音乐库两条路径共用一份。
    // 原型里的 d = 封面飞行时长，其余节奏全部是 d 的系数。

    /** 封面/写真飞行时长 d。 */
    const val FlightMs = 500

    /** 进入时其余元素的错开间隔。 */
    const val StaggerMs = 45L

    /** 进入：其余元素从 0.3d 开始，每个 0.55d。 */
    const val EnterStaggerStartF = 0.3f
    const val EnterStaggerDurF = 0.55f

    /** 进入：详情背景在前 0.5d 内线性淡入。 */
    const val EnterBgDurF = 0.5f

    /**
     * 歌手页→专辑：底色要立刻盖住歌手页（原型里源页是直接换掉的），
     * 否则飞行途中会看到歌手页列表与专辑详情两层透叠。
     */
    const val ArtistEnterBgDurF = 0.2f

    /** 退出：其余元素从 t=0 开始，每个最多错开 15ms，时长 0.3d。 */
    const val ExitStaggerGapMs = 15L
    const val ExitStaggerDurF = 0.3f

    /** 退出：背景延迟 0.25d、用 0.75d 线性淡出。 */
    const val ExitBgDelayF = 0.25f
    const val ExitBgDurF = 0.75f

    /** 退出时其余元素可略带的下沉量。 */
    const val ExitSinkDp = 14

    /** 进入时其余元素的上浮距离。 */
    const val EnterRiseDp = 22

    /** 底栏切页：三张卡片整体平移。 */
    const val TabSwitchMs = 320

    /** 底栏选中项：放大倍数 / 时长 / 回弹曲线；颜色过渡。 */
    const val NavScale = 1.28f
    const val NavScaleMs = 350
    const val NavColorMs = 250
    val NavBounce = CubicBezierEasing(0.34f, 1.56f, 0.64f, 1f)

    /**
     * P1 跨窗口封面飞行总开关。关闭时点播放页封面完全退回旧行为
     * （等 sheet 收起再直显专辑详情），不留飞行层、不改 sheet 透明度。
     */
    const val PlayerCoverFlightEnabled = true

    /** 飞行层放到起点后、隐藏 sheet 封面之前的等待（d 的系数）。默认 ~0（只等一帧）。 */
    const val PlayerSheetHoldF = 0.0f

    /** 播放页 sheet 非封面内容（标题/进度条/按钮）淡出时长（d 的系数）。 */
    const val PlayerSheetContentFadeF = 0.14f
}
