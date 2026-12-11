package com.shiyin.music.ui

import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.drawText
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

/**
 * 2026-12-11 解耦第 4 步（续）：**列表入口封面飞行渲染后端**。
 *
 * 从 DetailOverlayHost 内联的 ~330 行 Canvas 原样搬出：矩形插值、四角半径、
 * 占位方图、位图 Crop/歌手纵向框选、矢量「我的喜欢」、探针记录全部逐字保留。
 * 宿主只提供已决策/已测量的输入（flySrc/flyDst/素材/测量器/时钟读数函数），
 * 本层不做任何"飞不飞"的判定——那由宿主状态与 DetailTransitionPlanner 决定。
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
internal fun DetailCoverFlightLayer(
    vm: com.shiyin.music.MainViewModel,
    current: DetailRef,
    flyHiding: Boolean,
    flySrc: androidx.compose.ui.geometry.Rect?,
    flyDst: androidx.compose.ui.geometry.Rect?,
    flyToken: Any,
    flyPlaceholder: Pair<androidx.compose.ui.graphics.Color, androidx.compose.ui.graphics.Color>?,
    flyPlaceholderLetter: String,
    favVectorArt: Boolean,
    favPainter: Painter,
    flyTiles: List<Pair<ImageBitmap, androidx.compose.ui.geometry.Rect>>,
    flyerMeasurer: TextMeasurer,
    heroScrimNow: () -> Float,
    sharedScope: SharedTransitionScope,
    colors: com.shiyin.music.ui.theme.OrganicColors,
) {
        // 统一飞行层（列表入口）：封面按统一时钟从卡片矩形飞到详情矩形。
        // 与文字层同 p、同帧起跑；两端静态封面此时都已隐藏，不会叠影。
        if (flyHiding) {
            // 2026-11-19 掉帧优化：统一时钟只在**封面飞行层自己的作用域**里读。
            // 组合期读 Flight 会让宿主每帧重组（宿主又带着整页内容）；收进这个小子树后
            // 宿主不再逐帧失效，逐帧工作只发生在飞行 Canvas 这一层。
            OnFlightEased { flyQ, flightReverse ->
            // 写真底部压暗的同一帧值：飞行 Canvas 与详情页写真必须同源同帧
            // （见 heroScrimNow 的说明）。非歌手页不画这一笔。
            val heroScrimForFlyer =
                if (current.type == com.shiyin.music.ui.DetailType.Artist) heroScrimNow() else 0f
            val a = if (flightReverse) {
                vm.flightExitFrom ?: flyDst!!
            } else flySrc!!
            val b = if (flightReverse) {
                vm.flightExitTo ?: flySrc!!
            } else flyDst!!
            Box(
                with(sharedScope) {
                    Modifier.fillMaxSize().renderInSharedTransitionScopeOverlay(
                        zIndexInOverlay = 7f,
                        renderInOverlay = { true },
                    )
                }
            ) {
                Canvas(Modifier.fillMaxSize()) {
                    val q = flyQ
                    // 绘制计数：飞行体 / 源封面 / 详情封面用不同 id，飞行帧必须
                    // 飞行体=1 份、两端=0 份（D1/D4/D5 叠影判据）。
                    com.shiyin.music.ui.AnimProbe.draw(
                        "flyerCover:" + com.shiyin.music.ui.homeCoverKey(current.flightKey),
                        flyToken,
                    )
                    val l = a.left + (b.left - a.left) * q
                    val t = a.top + (b.top - a.top) * q
                    val r = a.right + (b.right - a.right) * q
                    val bt = a.bottom + (b.bottom - a.bottom) * q
                    // 专辑：**整卡等比放大**（2026-11-13 拍板，对照 HTML 预览）。
                    // 位置、宽、高、圆角由同一个进度驱动；源卡片与目标封面都是 1:1，
                    // 矩形插值自然保持方形，内部内容随卡片整体缩放、图案不变。
                    // 圆角按屏幕像素从源卡片圆角插到目标圆角（8dp→16dp），不随缩放放大缩小。
                    // 同一进度同时驱动，缓动无过冲，尺寸始终在源..目标之间。
                    val fl = l
                    val ft = t
                    val fr = r
                    val fb = bt
                    val rsDp = current.startRadiusDp
                    val rsTR = if (current.startCornerTRDp >= 0f) current.startCornerTRDp else rsDp
                    val rsBR = if (current.startCornerBRDp >= 0f) current.startCornerBRDp else rsDp
                    val reDp = if (current.type == com.shiyin.music.ui.DetailType.Artist) 0f else 16f
                    val qq = if (com.shiyin.music.ui.Flight.reverse) 1f - q else q
                    // 四角**各自插值**：起点可以是非对称形状（首页快捷块的图标贴胶囊卡左缘，
                    // 左圆右直），终点统一圆角——每个角从自己的起点半径连续过渡到终点半径，
                    // 起飞/落地帧不会有角形突变（用户 2026-11-14：不能简单用统一圆角半径）。
                    fun cornerDp(from: Float) = from + (reDp - from) * qq
                    val rTLDp = cornerDp(rsDp)
                    val rTRDp = cornerDp(rsTR)
                    val rBRDp = cornerDp(rsBR)
                    val rBLDp = cornerDp(rsDp)
                    val radiusDp = rTLDp
                    // 「我的喜欢」走 Painter 直绘（专辑走 drawImage，落点本就取整）。飞行末帧若停在
                    // 599.99/759.99 这种亚像素矩形上，重采样结果与落地后的静态封面差 1px 以上，
                    // 落定瞬间会抖一下。这里与专辑路径统一口径：绘制矩形取整。
                    // 探针仍记原始值（其余断言按原值判定，±0.5px 内不影响）。
                    val gl = if (favVectorArt) fl.roundToInt().toFloat() else fl
                    val gt = if (favVectorArt) ft.roundToInt().toFloat() else ft
                    val gr = if (favVectorArt) fr.roundToInt().toFloat() else fr
                    val gb = if (favVectorArt) fb.roundToInt().toFloat() else fb
                    val path = androidx.compose.ui.graphics.Path().apply {
                        addRoundRect(
                            androidx.compose.ui.geometry.RoundRect(
                                androidx.compose.ui.geometry.Rect(gl, gt, gr, gb),
                                topLeft = androidx.compose.ui.geometry.CornerRadius(rTLDp.dp.toPx(), rTLDp.dp.toPx()),
                                topRight = androidx.compose.ui.geometry.CornerRadius(rTRDp.dp.toPx(), rTRDp.dp.toPx()),
                                bottomRight = androidx.compose.ui.geometry.CornerRadius(rBRDp.dp.toPx(), rBRDp.dp.toPx()),
                                bottomLeft = androidx.compose.ui.geometry.CornerRadius(rBLDp.dp.toPx(), rBLDp.dp.toPx()),
                            )
                        )
                    }
                    if (com.shiyin.music.ui.AnimProbe.enabled) {
                        com.shiyin.music.ui.AnimProbe.record(
                            "flight:cover",
                            mapOf(
                                "q" to q,
                                "l" to fl, "t" to ft, "r" to fr, "b" to fb,
                                "w" to (fr - fl), "h" to (fb - ft),
                                "rad" to radiusDp,
                                "rtr" to rTRDp, "rbr" to rBRDp,
                                "alb" to (if (current.type == com.shiyin.music.ui.DetailType.Album) 1f else 0f),
                            ),
                        )
                    }
                    clipPath(path) {
                        if (favVectorArt) {
                            // 与静态封面同一个 drawable，铺满飞行矩形（ContentScale.Crop 在
                            // 方形矩形上与直接铺满等价，而飞行起止矩形都是方形）。
                            translate(left = gl, top = gt) {
                                with(favPainter) {
                                    draw(
                                        size = androidx.compose.ui.geometry.Size(gr - gl, gb - gt),
                                    )
                                }
                            }
                        } else if (flyPlaceholder != null) {
                            // 生成封面（专辑无位图）：纯色底 + 专辑首字，字号按**方形边**的
                            // 0.36 —— 与列表卡片（CoverArt fontSize = size*0.36）和详情页
                            // 占位（同一比例）在起终点逐像素一致，落地不跳。
                            //
                            // 2026-12-07 用户报障「未知艺术家封面转场纵向拉伸」：
                            // 两端是 1:1 槽位，但中间帧矩形的宽高各自独立插值（播放页
                            // 起点就是 624×554），旧实现把**高度**当边长：字号随高度走、
                            // 纯色块直接铺满非方形矩形 ⇒ 首字与底色被非等比拉长。
                            // 修法与位图分支的 ContentScale.Crop 同一口径：把占位当作
                            // **side×side 的方形封面**（side = max(宽,高)），居中对齐矩形
                            // 中心，由外层 clipPath 裁掉溢出部分。两端方形时与旧实现
                            // 逐像素一致。
                            val sidePx = if (com.shiyin.music.ui.AnimProbe.has(
                                    com.shiyin.music.ui.AnimProbe.INJ_PLACEHOLDER_HEIGHT,
                                )
                            ) (gb - gt).coerceAtLeast(1f)
                            else com.shiyin.music.ui.components.CoverRatio
                                .placeholderSquare(gr - gl, gb - gt)
                            val pcx = (gl + gr) / 2f
                            val pcy = (gt + gb) / 2f
                            drawRect(
                                color = flyPlaceholder.first,
                                topLeft = androidx.compose.ui.geometry.Offset(
                                    pcx - sidePx / 2f, pcy - sidePx / 2f,
                                ),
                                size = androidx.compose.ui.geometry.Size(sidePx, sidePx),
                            )
                            if (flyPlaceholderLetter.isNotEmpty()) {
                                val res = flyerMeasurer.measure(
                                    androidx.compose.ui.text.AnnotatedString(flyPlaceholderLetter),
                                    style = androidx.compose.ui.text.TextStyle(
                                        fontFamily = com.shiyin.music.ui.theme.Caprasimo,
                                        fontSize = (sidePx / density * 0.36f).sp,
                                        color = flyPlaceholder.second,
                                    ),
                                )
                                drawText(
                                    res,
                                    topLeft = androidx.compose.ui.geometry.Offset(
                                        pcx - res.size.width / 2f,
                                        pcy - res.size.height / 2f,
                                    ),
                                )
                            }
                            if (com.shiyin.music.ui.AnimProbe.enabled) {
                                com.shiyin.music.ui.AnimProbe.record(
                                    "flight:placeholder",
                                    mapOf(
                                        "side" to sidePx,
                                        "w" to (gr - gl), "h" to (gb - gt),
                                        "letter" to flyPlaceholderLetter.length.toFloat(),
                                    ),
                                )
                            }
                        } else {
                            // 专辑：与歌单拼图同一出口 —— 位图铺满飞行矩形；矩形是方形时
                            // 就是整卡等比放大、图案不变（2026-11-13 拍板，对照 HTML）。
                            // 歌手写真：等比填充，只放大不拉伸（2026-11-12 拍板）。
                            // 两者是两套视觉需求，不要合并。
                            val isArtistOne = current.type == com.shiyin.music.ui.DetailType.Artist &&
                                flyTiles.size == 1
                            if (isArtistOne) {
                                // 歌手写真：**等比填充** —— 只放大不拉伸。旧实现在 56×56 →
                                // 360×310 之间做非等比拉伸（脸被压扁），用户："飞行过程中的
                                // 缩放效果不可接受"。这块与专辑是两套需求，不要合并。
                                // 2026-12 纵向框选：源窗口按 `artistImageSrcRect`（与本页静止
                                // 写真同一函数）取；bias 随进度从另一端（列表/播放页，都是居中
                                // Crop）过渡到本页的值 —— 起飞/落地帧与两端逐像素一致，中途只有
                                // 图内缓慢的纵向漂移。
                                val bmp = flyTiles[0].first
                                val rectAspect = (fr - fl) / (fb - ft).coerceAtLeast(1f)
                                val biasHere = vm.artistImageBiasOf(current.id)
                                val biasAt = 0.5f + (biasHere - 0.5f) * qq
                                val wins = com.shiyin.music.ui.screens.artistImageSrcRect(
                                    bmp.width, bmp.height, rectAspect, biasAt,
                                )
                                if (com.shiyin.music.ui.AnimProbe.enabled) {
                                    com.shiyin.music.ui.AnimProbe.record(
                                        "flight:img",
                                        mapOf(
                                            "kind" to 0f,
                                            "w" to (fr - fl), "h" to (fb - ft),
                                            "l" to fl, "t" to ft,
                                            "bias" to biasAt,
                                            "srcTop" to wins.top,
                                        ),
                                    )
                                }
                                drawImage(
                                    image = bmp,
                                    srcOffset = androidx.compose.ui.unit.IntOffset(
                                        wins.left.toInt(), wins.top.toInt(),
                                    ),
                                    srcSize = androidx.compose.ui.unit.IntSize(
                                        wins.width.toInt().coerceAtLeast(1),
                                        wins.height.toInt().coerceAtLeast(1),
                                    ),
                                    dstOffset = androidx.compose.ui.unit.IntOffset(
                                        fl.roundToInt(), ft.roundToInt(),
                                    ),
                                    dstSize = androidx.compose.ui.unit.IntSize(
                                        (fr - fl).roundToInt().coerceAtLeast(1),
                                        (fb - ft).roundToInt().coerceAtLeast(1),
                                    ),
                                )
                            } else {
                                // 2026-11-15：统一 ContentScale.Crop 口径 —— 位图按槽位
                                // 宽高比**中心裁切**后铺满，不再直接拉伸。歌单拼图在 1–2
                                // 张时每片是 2:1 的竖切片，旧实现把方形位图拉进 2:1 槽位
                                // （用户："飞行被压扁"）。两端列表/详情都是 Image(Crop)，
                                // 飞行层裁而不拉才与两端一致（方形槽位时裁切是无操作）。
                                for ((bmp, frac) in flyTiles) {
                                    val tl = fl + (fr - fl) * frac.left
                                    val tt = ft + (fb - ft) * frac.top
                                    val tr = fl + (fr - fl) * frac.right
                                    val tb = ft + (fb - ft) * frac.bottom
                                    val slotW = (tr - tl).coerceAtLeast(1f)
                                    val slotH = (tb - tt).coerceAtLeast(1f)
                                    val slotAspect = slotW / slotH
                                    val bmpAspect = bmp.width.toFloat() / bmp.height.toFloat()
                                    val cropW: Int
                                    val cropH: Int
                                    val fit = current.type == com.shiyin.music.ui.DetailType.Album &&
                                        !com.shiyin.music.ui.components.CoverRatio
                                            .shouldCropInSquare(bmpAspect)
                                    if (fit) {
                                        // 与详情页静态封面同一口径：非方形图 Fit + 固定黑/白留边，
                                        // 不再 Crop 成槽位比例（否则飞行中图被裁、落地又完整，观感是“拉伸”）。
                                        val bar = if (colors.isDark)
                                            androidx.compose.ui.graphics.Color.Black
                                        else androidx.compose.ui.graphics.Color.White
                                        drawRect(
                                            color = bar,
                                            topLeft = androidx.compose.ui.geometry.Offset(tl, tt),
                                            size = androidx.compose.ui.geometry.Size(slotW, slotH),
                                        )
                                        val sc = minOf(slotW / bmp.width, slotH / bmp.height)
                                        val dw = bmp.width * sc
                                        val dh = bmp.height * sc
                                        drawImage(
                                            image = bmp,
                                            srcOffset = androidx.compose.ui.unit.IntOffset.Zero,
                                            srcSize = androidx.compose.ui.unit.IntSize(bmp.width, bmp.height),
                                            dstOffset = androidx.compose.ui.unit.IntOffset(
                                                (tl + (slotW - dw) / 2f).roundToInt(),
                                                (tt + (slotH - dh) / 2f).roundToInt(),
                                            ),
                                            dstSize = androidx.compose.ui.unit.IntSize(
                                                dw.roundToInt().coerceAtLeast(1),
                                                dh.roundToInt().coerceAtLeast(1),
                                            ),
                                        )
                                        if (com.shiyin.music.ui.AnimProbe.enabled) {
                                            com.shiyin.music.ui.AnimProbe.record(
                                                "flight:img",
                                                mapOf("kind" to 2f, "w" to dw, "h" to dh, "l" to tl, "t" to tt),
                                            )
                                        }
                                        continue
                                    }
                                    if (bmpAspect > slotAspect) {
                                        cropH = bmp.height
                                        cropW = (bmp.height * slotAspect).roundToInt().coerceAtLeast(1)
                                    } else {
                                        cropW = bmp.width
                                        cropH = (bmp.width / slotAspect).roundToInt().coerceAtLeast(1)
                                    }
                                    if (com.shiyin.music.ui.AnimProbe.enabled && flyTiles.size > 1) {
                                        // 歌单拼图裁切口径探针：槽位宽高比 vs 裁切后宽高比
                                        // 必须逐帧一致（不等 = 拉伸压扁）。
                                        // 2026-11-22：再记槽位**分数坐标** —— 飞行拼图的布局必须与
                                        // 静态 CoverArtMosaic 同一套（1 张整幅 / 2 张上下横带 /
                                        // 3 张上双下通带 / 4 张 2×2），否则用户看到"飞行与落地不一样"。
                                        com.shiyin.music.ui.AnimProbe.record(
                                            "flight:tile",
                                            mapOf(
                                                "slotAspect" to slotAspect,
                                                "cropAspect" to (cropW.toFloat() / cropH.toFloat()),
                                                "slotW" to slotW, "slotH" to slotH,
                                                "n" to flyTiles.size.toFloat(),
                                                "slot" to flyTiles.indexOfFirst { it.second == frac }.toFloat(),
                                                "fl" to frac.left, "ft" to frac.top,
                                                "fr" to frac.right, "fb" to frac.bottom,
                                            ),
                                        )
                                    }
                                    drawImage(
                                        image = bmp,
                                        srcOffset = androidx.compose.ui.unit.IntOffset(
                                            (bmp.width - cropW) / 2,
                                            (bmp.height - cropH) / 2,
                                        ),
                                        srcSize = androidx.compose.ui.unit.IntSize(cropW, cropH),
                                        dstOffset = androidx.compose.ui.unit.IntOffset(tl.roundToInt(), tt.roundToInt()),
                                        dstSize = androidx.compose.ui.unit.IntSize(
                                            slotW.roundToInt().coerceAtLeast(1),
                                            slotH.roundToInt().coerceAtLeast(1),
                                        ),
                                    )
                                }
                            }
                        }
                        // 写真底部压暗：与详情页写真**同一支渐变、同一份进度**
                        // （heroScrimNow 是唯一真源）。有封面飞行时写真由本 Canvas 绘制，
                        // 这里不补这一笔，飞行期间底部就是纯亮色，落地帧渐变才第一次
                        // 出现 —— 用户 2026-11-15 复测："落地后一帧才完成渲染"。
                        // 渐变的相对位置按飞行矩形算，落定帧矩形 == 详情写真矩形 ⇒ 逐像素一致。
                        if (current.type == com.shiyin.music.ui.DetailType.Artist &&
                            flyTiles.size == 1
                        ) {
                            val sa = heroScrimForFlyer
                            if (sa > 0f) {
                                drawRect(
                                    brush = androidx.compose.ui.graphics.Brush.verticalGradient(
                                        0f to androidx.compose.ui.graphics.Color.Transparent,
                                        0.5f to androidx.compose.ui.graphics.Color.Transparent,
                                        0.75f to androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.35f * sa),
                                        1f to androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.55f * sa),
                                        startY = ft,
                                        endY = fb,
                                    ),
                                    topLeft = androidx.compose.ui.geometry.Offset(fl, ft),
                                    size = androidx.compose.ui.geometry.Size(
                                        (fr - fl).coerceAtLeast(0f),
                                        (fb - ft).coerceAtLeast(0f),
                                    ),
                                )
                            }
                        }
                    }
                }
            }
            }   // OnFlightEased
        }
}
