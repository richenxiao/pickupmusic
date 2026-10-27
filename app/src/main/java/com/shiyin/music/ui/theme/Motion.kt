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
}
