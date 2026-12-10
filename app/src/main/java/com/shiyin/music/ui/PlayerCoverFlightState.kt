package com.shiyin.music.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Rect

/**
 * 播放页 → 详情的「手写封面飞行」状态（单写者 = AppRoot/DetailOverlayHost 的手动飞行层）。
 *
 * 2026-12-09 用户：播放页点封面进专辑，「过渡动画一开始就闪一下奶白」。
 * 飞行体原先只由详情宿主绘制，宿主在舞台里、位于播放页(z=20)之下；点封面后 sheet
 * 先把大封面藏掉（封面位露出 PlayerScreen 自己的整页奶油底），飞行体被 sheet 盖住，
 * 等 sheet 按飞行时钟淡完（≈250ms）飞行体已经飞到半路。播放页层现在读同一份状态、
 * 在 sheet 内容**之上**再画一份，封面位逐像素连续（见 PlayerMiniTransition）。
 */
class PlayerCoverFlightState {
    /** 手动飞行层已武装（原 DetailOverlayHost 的 manualActive）。 */
    var active by mutableStateOf(false)

    /** 本次飞行要画的封面位图（无内嵌封面时为 null，由生成封面占位绘制）。 */
    var bmp by mutableStateOf<android.graphics.Bitmap?>(null)

    /**
     * 源封面矩形（屏幕坐标）的**武装帧快照**。不能读 vm.playerCoverRectScreen 的活值：
     * sheet 关闭后 PlayerScreen 停笔，活值可能被其它入口改写或清空。
     */
    var src by mutableStateOf<Rect?>(null)

    /** 目标封面矩形（屏幕坐标，与 MainViewModel.playerCoverRectScreen 同一坐标系）。 */
    var tgt by mutableStateOf<Rect?>(null)

    /** 起飞帧的统一时钟进度（原 manualE0）：播放页层按同一换算得到逐帧 p。 */
    var e0 by mutableStateOf(0f)

    /**
     * 反向路径专用：false = 已武装但停在源矩形原地（等取图/等落点/等滚回顶部），
     * true = p 开始推进。与 active 分开，武装等待期间封面不提前动。
     */
    var started by mutableStateOf(false)
}
