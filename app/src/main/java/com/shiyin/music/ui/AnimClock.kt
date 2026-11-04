package com.shiyin.music.ui

import androidx.compose.runtime.withFrameNanos

/**
 * 按**帧**等待 [ms] 毫秒，用来替代 `kotlinx.coroutines.delay(ms)`。
 *
 * 为什么必须替：`delay()` 走真实时间（主 looper 的定时器），在逐帧检测里
 * （`mainClock.autoAdvance = false`）**完全不前进**。于是"进入落定后才解除 detailBusy"
 * 这类用 delay 做的闸门永远不触发 —— 实测后果是 `detailBusy` 恒为 true，而
 * `openDetailInternal` 对 busy 一律静默拒绝，表现为**按返回没反应**、
 * 所有退出变体都测不了。
 *
 * `withFrameNanos` 由 Compose 的帧时钟驱动：真机上是每个 vsync、测试里是
 * `advanceTimeByFrame()`，两边都前进。
 *
 * ⚠️ 时长仍需调用方自己乘 `motionScale`：帧时钟**不**受系统"动画缩放"影响，
 * 而动画时长受。不乘的话，系统动画缩放 >1 时闸门会先于动画解除（旧代码用
 * `delay(ms * motionScale)` 正是为了对齐这一点），行为会被改坏。
 */
suspend fun awaitMs(ms: Long) {
    if (ms <= 0L) return
    val start = withFrameNanos { it }
    var now = start
    while (now - start < ms * 1_000_000L) {
        now = withFrameNanos { it }
    }
}
