package com.shiyin.music.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shiyin.music.MainViewModel
import com.shiyin.music.ui.components.CoverRatio
import kotlin.math.roundToInt

/**
 * 「手写封面飞行」绘制层，挂在 AppRoot 根级（z 高于播放页 sheet）。
 *
 * 状态由详情宿主（DetailOverlayHost）写入 PlayerCoverFlightState；本层只负责画，
 * 不改 VM 状态。进度换算与原宿主实现逐字一致：
 *   p = (Flight.eased - e0) / (1 - e0)，e0 = 起飞帧的统一时钟进度；
 * 没有统一时钟在跑时（反向入口）退回 Animatable，由 started 闸门控制起跑。
 *
 * 2026-12-10 反噬修复（用户：下降过程抽搐、时小时大、正常与不正常重叠）：
 * 本层**生命周期只跟 active**，不再挂播放页 sheet —— sheet 在反向路径淡出 70ms
 * 就关闭，层随之消失，宿主层接力时两套 animateFloatAsState 差 1 帧 ⇒ 封面瞬间跳位；
 * 且 sheet 淡出途中宿主层透过半透明 sheet 再画一份 ⇒ 两张封面重叠。现在整张飞行
 * 从武装到落定只由本层画，宿主层在 active 期间不画（见 AppRoot drawManual）。
 *
 * 矩形从源（播放页封面）插值到目标（详情封面），圆角 16dp。两端先各自按位图宽高比
 * 做 contain 取「内容矩形」再插值：两端宽高比都等于位图时，中间任意帧的矩形宽高比
 * 恒定 —— 全程无形变（用户：「过渡中不要拉伸」）。占位封面按 max(宽,高) 方形居中。
 */
@Composable
fun PlayerCoverFlightLayer(
    vm: MainViewModel,
    flight: PlayerCoverFlightState?,
) {
    val f = flight ?: return
    // 调用方按 active 挂载；这里再自保一次，状态与组合解耦时也不误画。
    if (!f.active) return
    // 永不悬停兜底（2026-12-10 用户复报③：退出后大封面永久悬停）：武装后最有可能是
    // 某条被打断的路径把 active 留在 true 且没有任何一次 LAND 可跑。这里按**帧数**
    // 兜底（不用真实时间：测试逐帧推进、真机 60Hz 口径一致），预算按系统动画缩放
    // 放宽（正常流程最长 = 前向 800ms 等落点 + 500ms×scale 飞行）。
    LaunchedEffect(f.active) {
        if (!f.active) return@LaunchedEffect
        val scale = kotlin.coroutines.coroutineContext[androidx.compose.ui.MotionDurationScale]
            ?.scaleFactor ?: 1f
        val budget = (240 + 80 * scale).toInt()
        var n = 0
        while (n < budget && f.active) {
            androidx.compose.runtime.withFrameNanos { }
            n++
        }
        if (f.active) {
            com.shiyin.music.ui.Diag.d("FlyDebug", "flight WATCHDOG 退场 frames=$n started=${f.started}")
            f.active = false
            f.started = false
        }
    }
    val srcRaw = f.src ?: vm.playerCoverRectScreen ?: return
    // active 在武装时就置位（此时目标页还没量到落点）；目标矩形一到位就从源矩形起飞。
    // 未到位前按源矩形原地画，与 sheet 里的真实封面逐像素重合，观感上"封面未曾离开"。
    val tgtRaw = f.tgt ?: srcRaw
    val track = vm.playerCoverTrackId?.let { vm.trackById(it) } ?: return
    val palette = com.shiyin.music.ui.components.coverPalette(track.paletteIndex)
    val bmp = f.bmp

    val onFlightClock = Flight.key != null && !vm.playerReturnToExistingDetail && !vm.artistReturnFlight
    val manualAnim by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (f.started) 1f else 0f,
        animationSpec = androidx.compose.animation.core.tween(
            com.shiyin.music.ui.theme.Motion.FlightMs,
            easing = com.shiyin.music.ui.theme.Motion.Standard,
        ),
        label = "playerCoverFlightLayer",
    )
    val p = if (onFlightClock) {
        val e0 = f.e0.coerceIn(0f, 0.9f)
        ((Flight.eased - e0) / (1f - e0)).coerceIn(0f, 1f)
    } else {
        manualAnim
    }

    // 两端各自 contain 出「内容矩形」：源端若是钳比例槽（Fit 留边），起点对齐到
    // 实际可见的封面内容而不是槽位；目标端同理。两端同宽高比 ⇒ 插值全程不拉伸。
    val bmpAspect = bmp?.let { it.width.toFloat() / it.height.toFloat() } ?: 1f
    fun contentOf(r: Rect): Rect {
        val w = r.width; val h = r.height
        var cw = w; var ch = cw / bmpAspect
        if (ch > h) { ch = h; cw = ch * bmpAspect }
        val cx = (r.left + r.right) / 2f
        val cy = (r.top + r.bottom) / 2f
        return Rect(cx - cw / 2f, cy - ch / 2f, cx + cw / 2f, cy + ch / 2f)
    }
    val src = contentOf(srcRaw)
    val tgt = contentOf(tgtRaw)

    if (com.shiyin.music.ui.AnimProbe.enabled) {
        com.shiyin.music.ui.AnimProbe.record(
            "player:sharedFlight",
            mapOf(
                "p" to p,
                "e0" to f.e0,
                "eased" to Flight.eased,
                "t" to Flight.t,
                "onClock" to (if (onFlightClock) 1f else 0f),
                "tgtSet" to (if (f.tgt != null) 1f else 0f),
                "w" to (src.width + (tgt.width - src.width) * p),
                "h" to (src.height + (tgt.height - src.height) * p),
            ),
        )
    }
    val letter = track.initial
    val rootView = LocalView.current
    var origin by remember { mutableStateOf(Offset.Zero) }
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()

    Box(
        Modifier.fillMaxSize().onGloballyPositioned { coords ->
            val pos = coords.positionInWindow()
            val loc = IntArray(2)
            rootView.getLocationOnScreen(loc)
            origin = Offset(loc[0] + pos.x, loc[1] + pos.y)
        },
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val l = src.left + (tgt.left - src.left) * p - origin.x
            val t = src.top + (tgt.top - src.top) * p - origin.y
            val r = src.right + (tgt.right - src.right) * p - origin.x
            val b = src.bottom + (tgt.bottom - src.bottom) * p - origin.y
            val radius = 16.dp.toPx()
            val path = Path().apply {
                addRoundRect(RoundRect(Rect(l, t, r, b), radius, radius))
            }
            clipPath(path) {
                if (bmp != null) {
                    drawImage(
                        image = bmp.asImageBitmap(),
                        srcOffset = IntOffset.Zero,
                        srcSize = IntSize(bmp.width, bmp.height),
                        dstOffset = IntOffset(l.roundToInt(), t.roundToInt()),
                        dstSize = IntSize(
                            (r - l).roundToInt().coerceAtLeast(1),
                            (b - t).roundToInt().coerceAtLeast(1),
                        ),
                    )
                } else {
                    val side = CoverRatio.placeholderSquare(r - l, b - t)
                    val mcx = (l + r) / 2f
                    val mcy = (t + b) / 2f
                    drawRect(
                        palette.first,
                        topLeft = Offset(mcx - side / 2f, mcy - side / 2f),
                        size = androidx.compose.ui.geometry.Size(side, side),
                    )
                    if (letter.isNotEmpty()) {
                        val layout = measurer.measure(
                            AnnotatedString(letter),
                            style = TextStyle(
                                fontFamily = com.shiyin.music.ui.theme.Caprasimo,
                                fontSize = (side / density.density * 0.36f).sp,
                                color = palette.second,
                            ),
                        )
                        drawText(
                            layout,
                            topLeft = Offset(
                                mcx - layout.size.width / 2f,
                                mcy - layout.size.height / 2f,
                            ),
                        )
                    }
                }
            }
        }
    }
}
