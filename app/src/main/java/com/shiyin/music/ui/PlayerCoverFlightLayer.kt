package com.shiyin.music.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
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
 * 播放页层上的「手写封面飞行」绘制。
 *
 * 状态由详情宿主（DetailOverlayHost）写入 PlayerCoverFlightState；本层只负责画，
 * 不改 VM 状态。进度换算与原宿主实现逐字一致：
 *   p = (Flight.eased - e0) / (1 - e0)，e0 = 起飞帧的统一时钟进度；
 * 没有统一时钟在跑时（反向入口）退回 Animatable。矩形从源（播放页封面）插值到目标
 * （详情封面），圆角 16dp，占位封面按 max(宽,高) 的方形居中绘制，与原 Canvas 一致。
 */
@Composable
fun PlayerCoverFlightLayer(
    vm: MainViewModel,
    flight: PlayerCoverFlightState?,
) {
    val f = flight ?: return
    val src = vm.playerCoverRectScreen ?: return
    // active 在武装时就置位（此时目标页还没量到落点）；目标矩形一到位就从源矩形起飞。
    // 未到位前按源矩形原地画，与 sheet 里的真实封面逐像素重合，观感上"封面未曾离开"。
    val tgt = f.tgt ?: src
    val track = vm.playerCoverTrackId?.let { vm.trackById(it) } ?: return
    val palette = com.shiyin.music.ui.components.coverPalette(track.paletteIndex)
    val bmp = f.bmp
    // 与宿主 playerCoverFlightPlan 同一判据：源矩形 + 目标矩形 + 有封面可画。
    // 注意 active 由宿主在「playerCoverHidden 置位」时一起写入，之后才清，所以
    // sheet 淡出到关窗之间飞行体都在画（不在这里判断 active）。
    val plan = playerCoverFlightPlan(bmp != null, true, true, true)
    if (!plan.canFly) return

    val onFlightClock = Flight.key != null && !vm.playerReturnToExistingDetail && !vm.artistReturnFlight
    val manualAnim by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (f.active) 1f else 0f,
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
                        size = Size(side, side),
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
