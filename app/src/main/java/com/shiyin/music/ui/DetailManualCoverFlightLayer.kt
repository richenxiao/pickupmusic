package com.shiyin.music.ui

import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.drawText
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

/**
 * 2026-12-11 解耦第 4 步（续2）：**播放页手写封面飞行渲染后端**。
 *
 * 从 DetailOverlayHost 内联的 Canvas 原样搬出（跨窗口播放页 ↔ 详情封面的
 * 反向/提升返回路径）。位图/占位、歌手纵向框选、探针记录逐字保留；宿主只传
 * 已决策的 drawManual / 计划 / 矩形与素材，本层不做"飞不飞"的判定。
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
internal fun DetailManualCoverFlightLayer(
    vm: com.shiyin.music.MainViewModel,
    current: DetailRef,
    drawManual: Boolean,
    manualBmp: android.graphics.Bitmap?,
    manualProgress: Float,
    manualPlan: PlayerCoverFlightPlan,
    srcRect: androidx.compose.ui.geometry.Rect?,
    tgtCover: androidx.compose.ui.geometry.Rect?,
    manualPalette: Pair<androidx.compose.ui.graphics.Color, androidx.compose.ui.graphics.Color>?,
    manualPaletteIndex: Int?,
    manualLetter: String,
    manualReversed: Boolean,
    hostOriginScreen: androidx.compose.ui.geometry.Offset?,
    flyerMeasurer: TextMeasurer,
    sharedScope: SharedTransitionScope,
) {
        if (drawManual && manualPlan.canFly && srcRect != null && tgtCover != null) {
            val bmp = manualBmp
            val manualPlaceholder = manualPalette
            val tgt = tgtCover!!
            val origin = hostOriginScreen ?: androidx.compose.ui.geometry.Offset.Zero
            val p = manualProgress
            if (com.shiyin.music.ui.AnimProbe.enabled) {
                // 探针：手写飞行层**实际用于绘制**的进度与矩形（屏幕坐标）。
                com.shiyin.music.ui.AnimProbe.record(
                    "manual",
                    mapOf(
                        "p" to p,
                        "l" to srcRect.left + (tgt.left - srcRect.left) * p,
                        "t" to srcRect.top + (tgt.top - srcRect.top) * p,
                        "r" to srcRect.right + (tgt.right - srcRect.right) * p,
                        "b" to srcRect.bottom + (tgt.bottom - srcRect.bottom) * p,
                        "tl" to tgt.left, "tt" to tgt.top, "tr" to tgt.right, "tb" to tgt.bottom,
                    ),
                )
            }
            // 反向/提升返回：宿主仍在原层级（SharedTransitionLayout overlay，z=7），行为不变。
            Box(
                with(sharedScope) {
                    Modifier.fillMaxSize().renderInSharedTransitionScopeOverlay(
                        zIndexInOverlay = 7f,
                        renderInOverlay = { true },
                    )
                },
            ) {
                Canvas(Modifier.fillMaxSize()) {
                    // 2026-12-07 探针：这层（播放页封面交接）在**任何**帧里画过没有。
                    // 退场时它还活着 = 状态的写入方又不认真学习。
                    if (com.shiyin.music.ui.AnimProbe.enabled) {
                        com.shiyin.music.ui.AnimProbe.record(
                            "manual:draw",
                            mapOf("active" to 1f, "rev" to (if (manualReversed) 1f else 0f)),
                        )
                    }
                    val fromRect = if (manualReversed) tgt else srcRect
                    val toRect = if (manualReversed) srcRect else tgt
                    val l = fromRect.left + (toRect.left - fromRect.left) * p - origin.x
                    val t = fromRect.top + (toRect.top - fromRect.top) * p - origin.y
                    val r = fromRect.right + (toRect.right - fromRect.right) * p - origin.x
                    val b = fromRect.bottom + (toRect.bottom - fromRect.bottom) * p - origin.y
                    val radius = 16.dp.toPx()
                    val path = androidx.compose.ui.graphics.Path().apply {
                        addRoundRect(
                            androidx.compose.ui.geometry.RoundRect(
                                androidx.compose.ui.geometry.Rect(l, t, r, b),
                                androidx.compose.ui.geometry.CornerRadius(radius, radius),
                            )
                        )
                    }
                    clipPath(path) {
                        if (manualPlan.drawBitmap && bmp != null) {
                            // 2026-12 纵向框选：歌手写真入口按 `artistImageSrcRect`
                            // （与歌手页静止写真同一函数）取源窗口；bias 随进度从播放页端
                            // （居中 Crop）过渡到歌手页端，起飞/落地与两端逐像素一致。
                            // 其它类型（专辑等）维持原口径：整图铺满裁剪矩形。
                            val isArtistManual =
                                current.type == com.shiyin.music.ui.DetailType.Artist
                            val wins = if (isArtistManual) {
                                val rectAspect = (r - l) / (b - t).coerceAtLeast(1f)
                                val biasHere = vm.artistImageBiasOf(current.id)
                                val pb = if (manualReversed) 1f - p else p
                                com.shiyin.music.ui.screens.artistImageSrcRect(
                                    bmp.width, bmp.height, rectAspect,
                                    0.5f + (biasHere - 0.5f) * pb,
                                )
                            } else {
                                androidx.compose.ui.geometry.Rect(
                                    0f, 0f, bmp.width.toFloat(), bmp.height.toFloat(),
                                )
                            }
                            drawImage(
                                image = bmp.asImageBitmap(),
                                srcOffset = androidx.compose.ui.unit.IntOffset(
                                    wins.left.toInt(), wins.top.toInt(),
                                ),
                                srcSize = androidx.compose.ui.unit.IntSize(
                                    wins.width.toInt().coerceAtLeast(1),
                                    wins.height.toInt().coerceAtLeast(1),
                                ),
                                dstOffset = androidx.compose.ui.unit.IntOffset(
                                    l.roundToInt(), t.roundToInt(),
                                ),
                                dstSize = androidx.compose.ui.unit.IntSize(
                                    (r - l).roundToInt().coerceAtLeast(1),
                                    (b - t).roundToInt().coerceAtLeast(1),
                                ),
                            )
                        } else if (manualPlan.drawPlaceholder && manualPlaceholder != null) {
                            // 与统一飞行层同一口径（2026-12-07「未知艺术家封面拉伸」）：
                            // 占位是方形的 CoverArt，两端 1:1 但中间帧矩形宽高独立插值
                            // （播放页起点 624×554）。旧实现用**高度**当边长 ⇒ 首字被压、
                            // 底色被拉。修法：side = max(宽,高) 的方形封面居中对齐矩形中心，
                            // 外层 clipPath 裁掉溢出；两端方形时与旧实现逐像素一致。
                            val side = if (com.shiyin.music.ui.AnimProbe.has(
                                    com.shiyin.music.ui.AnimProbe.INJ_PLACEHOLDER_HEIGHT,
                                )
                            ) (b - t).coerceAtLeast(1f)
                            else com.shiyin.music.ui.components.CoverRatio
                                .placeholderSquare(r - l, b - t)
                            val mcx = (l + r) / 2f
                            val mcy = (t + b) / 2f
                            drawRect(
                                manualPlaceholder.first,
                                topLeft = androidx.compose.ui.geometry.Offset(
                                    mcx - side / 2f, mcy - side / 2f,
                                ),
                                size = androidx.compose.ui.geometry.Size(side, side),
                            )
                            if (manualLetter.isNotEmpty()) {
                                val layout = flyerMeasurer.measure(
                                    androidx.compose.ui.text.AnnotatedString(manualLetter),
                                    style = androidx.compose.ui.text.TextStyle(
                                        fontFamily = com.shiyin.music.ui.theme.Caprasimo,
                                        fontSize = (side / density * 0.36f).sp,
                                        color = manualPlaceholder.second,
                                    ),
                                )
                                drawText(
                                    layout,
                                    topLeft = androidx.compose.ui.geometry.Offset(
                                        mcx - layout.size.width / 2f,
                                        mcy - layout.size.height / 2f,
                                    ),
                                )
                            }
                            if (com.shiyin.music.ui.AnimProbe.enabled) {
                                com.shiyin.music.ui.AnimProbe.record(
                                    "manual:placeholder",
                                    mapOf(
                                        "palette" to (manualPaletteIndex?.toFloat() ?: -1f),
                                        "w" to (r - l), "h" to (b - t),
                                        "side" to side,
                                    ),
                                )
                            }
                        }
                    }
                }
            }
        }
}
