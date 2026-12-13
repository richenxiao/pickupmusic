package com.shiyin.music.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.EaseOutCubic
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.MutatorMutex
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.ScrollScope
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.shiyin.music.MainViewModel
import com.shiyin.music.ui.screens.PlayerScreen
import com.shiyin.music.ui.theme.Motion
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import com.shiyin.music.ui.components.ArtCache
import com.shiyin.music.ui.components.CoverArt
import com.shiyin.music.ui.components.CoverRatio
import com.shiyin.music.ui.components.FavIcon
import com.shiyin.music.ui.components.OIcon
import com.shiyin.music.ui.components.body
import com.shiyin.music.ui.components.coverPalette
import com.shiyin.music.ui.components.heading
import com.shiyin.music.ui.components.rememberAlbumArt
import com.shiyin.music.ui.components.shadowMd
import com.shiyin.music.ui.icons.Lucide
import com.shiyin.music.ui.theme.Caprasimo
import com.shiyin.music.ui.theme.LocalOrganic
import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.layout.ContentScale
import kotlin.math.roundToInt

/** 迷你栏锚点：转场前记录窗口坐标；转场一旦开始（anchorsFrozen）就不再跟随底栏移动。 */
fun Modifier.playerMiniAnchor(
    transition: PlayerMiniTransition,
    record: (Rect) -> Unit,
): Modifier = onGloballyPositioned { coords ->
    if (transition.anchorsFrozen) return@onGloballyPositioned
    val p = coords.positionInWindow()
    record(Rect(p.x, p.y, p.x + coords.size.width, p.y + coords.size.height))
}


/** 直接挂在 Text 上的锚点：从 onTextLayout 拿到真实 style/字号，从坐标拿矩形。
 *  转场期间（anchorsFrozen）迷你端不再更新，与 playerMiniAnchor 同一纪律。
 *  字号/行高读 TextUnit.value（sp 数值），不需要 density。
 *
 *  2026-12-12 修复（播放页进入标题溢出）：播放页标题/歌手带 `basicMarquee`，
 *  它为了滚动以**无界 maxWidth** 测量子文本（字节码实测 `maxWidth = 2^31-1`）：
 *  于是 layout.size.width 是整串自然宽（实测 676px）、constraints.maxWidth 是
 *  Int.MAX_VALUE，而真正的可见槽位只有 ~270px。飞行体按 contentWidth 插值宽度，
 *  进入动画尾段宽度逼近整串宽 → 标题画出标题槽、压住右侧收藏按钮（用户截图）。
 *  修复：可用宽度与内容宽度一律收敛到**本锚点节点的尺寸**（coords.size 是
 *  marquee/省略之后链路上的最终布局尺寸 = 真实槽位）；短标题不受影响
 *  （min 后仍等于自然宽）。 */
/**
 * 2026-12-13：飞行体宽度必须是「这段文字在**这个槽位**里能被看见的宽」。
 * `basicMarquee` 以无界 maxWidth 测量，TextLayoutResult.size 是整串自然宽；
 * 而 onGloballyPositioned 的节点尺寸也可能是内容宽。这里用 maxLines=1、
 * maxWidth=槽位宽再排一次，得到与静止显示（省略号）一致的可见宽度。
 * 槽位宽未知（0）时退回原值。
 */
fun Modifier.playerTextAnchor(
    transition: PlayerMiniTransition,
    layoutState: androidx.compose.runtime.State<androidx.compose.ui.text.TextLayoutResult?>,
    record: (TextAnchor) -> Unit,
): Modifier = this.onGloballyPositioned { coords ->
    if (transition.anchorsFrozen) return@onGloballyPositioned
    val layout = layoutState.value ?: return@onGloballyPositioned
    val p = coords.positionInWindow()
    val style = layout.layoutInput.style
    val slotW = coords.size.width.toFloat()
    record(
        TextAnchor(
            x = p.x,
            y = p.y,
            width = coords.size.width.toFloat(),
            height = coords.size.height.toFloat(),
            fontSizeSp = style.fontSize.value,
            lineHeightSp = if (style.lineHeight.isSp) style.lineHeight.value else null,
            maxLines = layout.layoutInput.maxLines,
            availWidthPx = minOf(layout.layoutInput.constraints.maxWidth.toFloat(), slotW),
            style = style,
            // 2026-12-13 复报：`layout.size.width` 会被 marquee 的整串自然宽顶大，
            // 飞行体按它插值宽度 → 长标题越过右侧按钮。收敛到槽位宽；
            // 超出部分由飞行体的 clipToBounds 裁掉（与静止页省略号同一视觉）。
            contentWidthPx = minOf(layout.size.width.toFloat(), slotW),
            visibleText = layout.layoutInput.text.text.substring(
                0,
                layout.getLineEnd(0, visibleEnd = true),
            ),
        ),
    )
}

/** 全屏播放页的容器只裁窗口、不做缩放/平移，positionInWindow 就是静止坐标。 */
fun Modifier.playerRestAnchor(
    transition: PlayerMiniTransition,
    record: (Rect) -> Unit,
): Modifier = onGloballyPositioned { coords ->
    val p = coords.positionInWindow()
    record(Rect(p.x, p.y, p.x + coords.size.width, p.y + coords.size.height))
}

/** MiniPlayer ↔ 全屏播放页的唯一时钟与实测端点。 */
class PlayerMiniTransition(
    val slide: Animatable<Float, AnimationVector1D>,
) {
    val progress: Float get() = (1f - slide.value).coerceIn(0f, 1f)

    var miniCard by mutableStateOf<Rect?>(null)
    var nav by mutableStateOf<Rect?>(null)
    var miniCover by mutableStateOf<Rect?>(null)
    var playerCover by mutableStateOf<Rect?>(null)
    var miniTitle by mutableStateOf<Rect?>(null)
    var playerTitle by mutableStateOf<Rect?>(null)
    var miniArtist by mutableStateOf<Rect?>(null)
    var playerArtist by mutableStateOf<Rect?>(null)
    /** 文字飞行锚点（与首页↔专辑同一口径）：两端真实样式+可用宽度，交接帧不换字体。 */
    var miniTitleAnchor by mutableStateOf<TextAnchor?>(null)
    var playerTitleAnchor by mutableStateOf<TextAnchor?>(null)
    var miniArtistAnchor by mutableStateOf<TextAnchor?>(null)
    var playerArtistAnchor by mutableStateOf<TextAnchor?>(null)
    var miniPlay by mutableStateOf<Rect?>(null)
    var playerPlay by mutableStateOf<Rect?>(null)
    var miniSpeaker by mutableStateOf<Rect?>(null)
    var playerSpeaker by mutableStateOf<Rect?>(null)
    var miniFav by mutableStateOf<Rect?>(null)
    var playerFav by mutableStateOf<Rect?>(null)

    /** 转场进行中冻结迷你端锚点，防止底栏下移把源矩形拖着走。 */
    var anchorsFrozen: Boolean = false
}

private fun lerp(a: Float, b: Float, t: Float) = a + (b - a) * t

private fun subRange(t: Float, start: Float, end: Float): Float =
    ((t - start) / (end - start)).coerceIn(0f, 1f)

/** 预览唯一时序：进入 400ms、退出 380ms、easeOutCubic；手势松手才用柔和弹簧。 */
internal val PlayerSettleSpring = spring<Float>(dampingRatio = 0.88f, stiffness = 380f)
internal val PlayerEnterTween = tween<Float>(durationMillis = 400, easing = EaseOutCubic)
internal val PlayerExitTween = tween<Float>(durationMillis = 380, easing = EaseOutCubic)

/** 顶层唯一一份共享元素；原位元素在转场中只测量、不绘制。 */
@Composable
private fun BoxScope.SharedRect(
    transition: PlayerMiniTransition,
    source: Rect?,
    target: Rect?,
    z: Float,
    startScale: ((source: Rect, target: Rect) -> Float)? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    if (source == null || target == null || target.width <= 0f || target.height <= 0f) return
    val density = LocalDensity.current
    Box(
        Modifier
            .requiredSize(with(density) { target.width.toDp() }, with(density) { target.height.toDp() })
            .graphicsLayer {
                val p = transition.progress
                translationX = lerp(source.left, target.left, p)
                translationY = lerp(source.top, target.top, p)
                val s = lerp(startScale?.invoke(source, target) ?: (source.width / target.width), 1f, p)
                scaleX = s
                scaleY = s
                transformOrigin = TransformOrigin(0f, 0f)
                alpha = if (p < 0.999f) 1f else 0f
            }
            .zIndex(z),
        content = content,
    )
}

/**
 * 扁平四层中的第 4 层：五个共享元素各只有这一份绘制，层级不受页面容器裁切影响。
 * 封面 z=8，播放 z=7，其余 z=6；封面会真实遮住途中经过的文字。
 */
@Composable
fun PlayerMiniTransitionOverlay(
    vm: MainViewModel,
    transition: PlayerMiniTransition,
) {
    val c = LocalOrganic.current
    val track = vm.trackById(vm.player.currentId) ?: return
    val density = LocalDensity.current
    val coverTarget = transition.playerCover
    Box(Modifier.fillMaxSize()) {
        transition.miniCard?.let { card ->
            val duration = if (vm.player.displayDurationMs() > 0) vm.player.displayDurationMs() else track.durationMs
            val fraction = if (duration > 0) (vm.player.displayPositionMs().toFloat() / duration).coerceIn(0f, 1f) else 0f
            Box(
                Modifier
                    .requiredSize(with(density) { card.width.toDp() }, with(density) { card.height.toDp() })
                    .graphicsLayer {
                        val p = transition.progress
                        translationX = card.left
                        translationY = card.top
                        alpha = 1f - subRange(p, 0.05f, 0.45f)
                        // 真实迷你卡片带 shadowMd(6dp)（用户截图指认的底部投影）——
                        // 替身必须带同一份阴影并随 alpha 一起淡没，否则起飞/落地时
                        // 卡片投影凭空消失/出现。shape 必须显式给（阴影默认按矩形画）。
                        shadowElevation = 6.dp.toPx() * (1f - subRange(p, 0.05f, 0.45f))
                        shape = RoundedCornerShape(12.dp)
                    }
                    .background(c.surface, RoundedCornerShape(12.dp))
                    .zIndex(0.5f),
            )
            Box(
                Modifier
                    .requiredSize(with(density) { (card.width - 20.dp.toPx()).toDp() }, 2.5.dp)
                    .graphicsLayer {
                        val p = transition.progress
                        translationX = card.left + 10.dp.toPx()
                        translationY = card.bottom - 2.5.dp.toPx()
                        alpha = 1f - subRange(p, 0f, 0.22f)
                    }
                    .clip(RoundedCornerShape(2.dp))
                    .zIndex(1f),
            ) {
                Box(Modifier.fillMaxSize().background(c.text.copy(alpha = 0.14f)))
                Box(Modifier.fillMaxSize(fraction).background(c.accent))
            }
        }

        SharedRect(transition, transition.miniSpeaker, transition.playerSpeaker, z = 6f) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                OIcon(Lucide.Speaker, 21.dp, c.n600)
            }
        }
        SharedRect(transition, transition.miniFav, transition.playerFav, z = 6f) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                FavIcon(vm.isFav(track.id), 30.dp, c.n500)
            }
        }
        if (transition.miniPlay != null && transition.playerPlay != null) {
            val mini = transition.miniPlay!!
            val target = transition.playerPlay!!
            Box(
                Modifier
                    .requiredSize(with(density) { target.width.toDp() }, with(density) { target.height.toDp() })
                    .graphicsLayer {
                        val p = transition.progress
                        val s = lerp(mini.width / target.width, 1f, p)
                        transformOrigin = TransformOrigin(0f, 0f)
                        scaleX = s
                        scaleY = s
                        translationX = lerp(mini.left, target.left, p)
                        translationY = lerp(mini.top, target.top, p)
                        alpha = if (p < 0.999f) 1f else 0f
                        // 迷你栏播放键无阴影、播放页是 shadowMd(6dp)：阴影随 p 渐变，
                        // 否则起飞瞬间"凭空出现一团阴影"（用户实测的"莫名阴影"）。
                        // 注意 graphicsLayer 阴影在缩放前坐标系，与圆角同理要除以 s。
                        shadowElevation = lerp(0f, 6.dp.toPx(), p) / s.coerceAtLeast(0.01f)
                        // ⚠️ 阴影是矩形包围盒：不显式给 shape 会画出"橙色圆 + 方形灰框"
                        // （实测 2026-12-03 f013 帧，播放键下一圈方块）。
                        shape = CircleShape
                    }
                    .zIndex(7f)
                    .clip(CircleShape)
                    .background(c.accent),
                contentAlignment = Alignment.Center,
            ) {
                OIcon(
                    if (vm.player.isPlaying) Lucide.Pause else Lucide.Play,
                    28.dp,
                    Color.White,
                    modifier = if (vm.player.isPlaying) Modifier else Modifier.offset(x = 2.dp),
                )
            }
        }
        PlayerTextFlyer(
            transition = transition,
            src = transition.miniTitleAnchor,
            tgt = transition.playerTitleAnchor,
            text = track.title,
            weight = FontWeight.Bold,
            z = 6f,
        )
        PlayerTextFlyer(
            transition = transition,
            src = transition.miniArtistAnchor,
            tgt = transition.playerArtistAnchor,
            text = track.artist,
            weight = FontWeight.Normal,
            z = 6f,
        )
        SharedRect(transition, transition.miniCover, transition.playerCover, z = 8f) {
            // 与静态页保持同一份封面裁切逻辑；外层只负责统一缩放，禁止拉成非等比。
            // 大图桶未就绪时沿用任何已缓存尺寸（与 CoverArt 的跨尺寸回退同规则）；
            // 避免专辑页有图、迷你共享飞行替身却短帧回落到占位或旧图。
            val artState = com.shiyin.music.ui.components.rememberAlbumArtState(track, ArtCache.AlbumCoverDp)
            val art = artState.art
            val (bg, fg) = coverPalette(track.paletteIndex)
            val ratio = art?.let { CoverRatio.ratioOf(it.width, it.height) }
            val slotRatio = CoverRatio.slotRatio(ratio)
            val showFitPad = ratio != null && slotRatio != null && ratio != slotRatio
            val barColor = if (c.isDark) Color.Black else Color.White
            Box(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val p = transition.progress
                        // 与两端静止态严格对齐：
                        // - 迷你栏无阴影；p=0 时必须没有阴影
                        // - 播放页静止态是 shadowLg(14dp)；p=1 时必须正好 14dp
                        // ⚠️ graphicsLayer 的阴影与 clip shape 都在**缩放前**坐标系：
                        // 外层 SharedRect 把目标尺寸(~320dp)整体 scale≈0.125 缩到迷你大小，
                        // 不补偿的话 8dp 圆角在屏幕上只剩 8×0.125≈1dp（看着就是直角，
                        // 起飞瞬间"方形→圆角"的跳变根源）；阴影同理。两者都除以当前
                        // scale，让屏幕上的圆角恒为 8dp→16dp、阴影恒为 0→14dp 渐变。
                        val s = run {
                            val mini = transition.miniCover
                            val tgt = transition.playerCover
                            if (mini != null && tgt != null && tgt.width > 0f) {
                                lerp(mini.width / tgt.width, 1f, p)
                            } else 1f
                        }
                        shadowElevation = lerp(0f, 14.dp.toPx(), p) / s.coerceAtLeast(0.01f)
                        clip = true
                        shape = RoundedCornerShape((lerp(8f, 16f, p) / s.coerceAtLeast(0.01f)).dp)
                    }
                    .background(if (art == null) bg else if (showFitPad) barColor else Color.Transparent),
                contentAlignment = Alignment.Center,
            ) {
                if (art != null) {
                    Image(
                        art, null, Modifier.fillMaxSize(),
                        contentScale = if (showFitPad) ContentScale.Fit else ContentScale.Crop,
                    )
                } else {
                    Text(track.initial, color = fg, fontFamily = Caprasimo, fontSize = ((coverTarget?.height ?: 0f) / density.density * 0.36f).sp)
                }
            }
        }
    }
}

/**
 * 迷你↔全屏的文字飞行：与首页↔专辑（TextFlyer）同一套纪律——
 *  1. 两端各按**真实字族/字号/字重**排版（锚点带完整 TextStyle），交接帧不换字体；
 *  2. 字号按真实 sp 插值（不用 graphicsLayer 缩放），位置 = 锚点 lerp + em 偏移；
 *  3. 终态一次测量（绝不逐帧重排），落地帧用与真实标题同字符串/同样式/同宽约束绘制；
 *  4. 起飞帧使用 MiniPlayer 实际省略文本，进入播放页时才逐步展开后缀；返回时反向收束；
 *  5. p(t) 只在本组合内读，宿主不逐帧重组。
 */
@Composable
private fun BoxScope.PlayerTextFlyer(
    transition: PlayerMiniTransition,
    src: TextAnchor?,
    tgt: TextAnchor?,
    text: String,
    weight: FontWeight,
    z: Float,
) {
    if (src == null || tgt == null || text.isEmpty()) return
    if (tgt.width <= 0f || tgt.fontSizeSp <= 0f || src.fontSizeSp <= 0f) return
    val p = transition.progress
    val density = LocalDensity.current
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    val srcStyleBase = src.style ?: body(src.fontSizeSp, weight, Color.Unspecified)
    val tgtStyleBase = tgt.style ?: body(tgt.fontSizeSp, weight, Color.Unspecified)
    val srcStyle = srcStyleBase.copy(fontWeight = weight, fontSize = src.fontSizeSp.sp)
    val tgtStyle = tgtStyleBase.copy(fontWeight = weight, fontSize = tgt.fontSizeSp.sp)
    val termWidthPx = tgt.availWidthPx.roundToInt().coerceAtLeast(1)
    // 终态一次测量：与真实标题同字符串/同样式/同宽约束，落地帧逐像素一致。
    val term = remember(measurer, text, tgtStyle, termWidthPx, tgt.maxLines) {
        measurer.measure(
            text = androidx.compose.ui.text.AnnotatedString(text),
            style = tgtStyle,
            overflow = TextOverflow.Ellipsis,
            softWrap = false,
            maxLines = tgt.maxLines,
            constraints = androidx.compose.ui.unit.Constraints(maxWidth = termWidthPx),
        )
    }
    // 起点直接使用真实 MiniPlayer 的省略结果，不能拿完整文本在飞行层重新硬裁。
    // visibleText 不含 Compose 绘制的省略号，需要手动补上，并在后缀展开时淡出。
    val srcText = src.visibleText?.takeIf { it.isNotEmpty() } ?: text
    val hasEllipsis = srcText.length < text.length
    val srcSuffix = if (hasEllipsis) text.substring(srcText.length) else ""
    val color = androidx.compose.ui.graphics.lerp(
        srcStyle.color.takeIf { it.isSpecified } ?: LocalOrganic.current.text,
        tgtStyle.color.takeIf { it.isSpecified } ?: LocalOrganic.current.text,
        p,
    )
    val suffixAlpha = (p / 0.65f).coerceIn(0f, 1f)
    val ellipsisAlpha = 1f - suffixAlpha
    // 飞行体宽度按两端**内容宽度**插值：短歌名的槽位远比文字宽，用槽位会把文字中心
    // 推离真实端点（退出落地时标题向左跳一截——实测 2026-12-03）。
    val srcW = (if (src.contentWidthPx > 0f) src.contentWidthPx else src.width).coerceAtLeast(1f)
    val tgtW = (if (tgt.contentWidthPx > 0f) tgt.contentWidthPx else tgt.width).coerceAtLeast(1f)
    val widthNowDp = with(density) { lerp(srcW, tgtW, p).toDp() }
    val fontSizeNow = lerp(src.fontSizeSp, tgt.fontSizeSp, p)
    val nowStyle = tgtStyle.copy(fontSize = fontSizeNow.sp, color = color)
    // 构建带省略号的 AnnotatedString：srcText + "…"(淡出) + suffix(淡入)
    val ann = if (hasEllipsis && suffixAlpha < 1f) {
        val displayText = srcText + "…" + srcSuffix
        androidx.compose.ui.text.AnnotatedString.Builder(displayText).apply {
            // 省略号：从完全不透明到透明
            addStyle(
                androidx.compose.ui.text.SpanStyle(color = color.copy(alpha = color.alpha * ellipsisAlpha)),
                srcText.length,
                srcText.length + 1,
            )
            // 后缀：从透明到不透明
            addStyle(
                androidx.compose.ui.text.SpanStyle(color = color.copy(alpha = color.alpha * suffixAlpha)),
                srcText.length + 1,
                displayText.length,
            )
        }.toAnnotatedString()
    } else if (hasEllipsis) {
        // 后缀已完全显示，不需要省略号
        androidx.compose.ui.text.AnnotatedString(text)
    } else {
        androidx.compose.ui.text.AnnotatedString(text)
    }
    Box(
        Modifier
            .align(Alignment.TopStart)
            .offset {
                androidx.compose.ui.unit.IntOffset(
                    lerp(src.x, tgt.x, p).roundToInt(),
                    lerp(src.y, tgt.y, p).roundToInt(),
                )
            }
            .requiredSize(widthNowDp, with(density) { lerp(src.height, tgt.height, p).toDp() })
            // 2026-12-13 用户复报「进入动画期间标题横向溢出」：盒子宽度已收敛到标题槽位，
            // 但内部 Text 是 softWrap=false —— 文字自然宽大于盒子时会**溢出绘制**（没裁剪），
            // 长标题仍压到右侧收藏键上。这里按盒子裁剪，飞行体永远不出槽位。
            .clipToBounds()
            .graphicsLayer { alpha = if (p < 0.999f) 1f else 0f }
            .zIndex(z),
        contentAlignment = Alignment.CenterStart,
    ) {
        Text(
            ann,
            style = nowStyle,
            softWrap = false,
            maxLines = 1,
            overflow = TextOverflow.Clip,
        )
    }
}

/**
 * 第 3 层：播放页本体。它必须直接挂在 AppRoot 的根级 Box 里，拿完整窗口约束；
 * 底部导航/迷你栏只是它下面的兄弟层，绝不能通过 padding/Column 约束它的高度。
 */
@Composable
fun PlayerMiniOverlay(
    vm: MainViewModel,
    transition: PlayerMiniTransition,
) {
    val scope2 = rememberCoroutineScope()
    val slide = transition.slide
    val slideMutator = remember { MutatorMutex() }
    val slideScrollState = remember {
        object : ScrollScope {
            var pixels = 0f
            override fun scrollBy(pixels: Float): Float {
                this.pixels += pixels
                return pixels
            }
        }
    }
    fun closePlayerNow() {
        vm.playerOpen = false
        vm.sleepMenu = false
        vm.playerFlightFading = false
        vm.playerCoverHidden = false
        transition.anchorsFrozen = false
        // 2026-12-06 用户报障③：播放页→专辑→再点迷你播放器，"完成进入态虚影闪 0.2s"。
        // 根因：本类被提升到 AppRoot 顶层跨开关持久，slide 在"飞行接管关闭"时停在 0f
        // （=全开）；再次打开时组合首帧 progress=1，展开动效跑起来后才 snap/动画展开。
        // 旧版（e504c36c 之前的 remember { Animatable(1f) }）每次打开都从 1f 起步——
        // 这里把同一语义补回：关闭时立即复位到"收起"。
        if (slide.value < 1f) {
            kotlinx.coroutines.MainScope().launch {
                runCatching { slideMutator.mutateWith(slideScrollState) { slide.snapTo(1f) } }
            }
        }
    }
    val slideEvents = remember { Channel<PlayerSlideEvent>(Channel.CONFLATED) }

    LaunchedEffect(Unit) {
        for (event in slideEvents) {
            slideMutator.mutateWith(
                slideScrollState,
                priority = androidx.compose.foundation.MutatePriority.UserInput,
            ) {
                val delta = slideScrollState.pixels
                slideScrollState.pixels = 0f
                if (delta != 0f) {
                    slide.snapTo((slide.value + delta).coerceIn(0f, 1f))
                }
                val velocityY = event.endVelocityY ?: return@mutateWith
                if (slide.value > 0.28f || velocityY > 1500f) {
                    slide.animateTo(1f, PlayerSettleSpring)
                    closePlayerNow()
                } else {
                    slide.animateTo(0f, PlayerSettleSpring)
                }
            }
        }
    }
    LaunchedEffect(Unit) {
        slideMutator.mutateWith(slideScrollState) {
            transition.anchorsFrozen = true
            slide.snapTo(1f)
            slide.animateTo(0f, PlayerEnterTween)
        }
    }

    val sheetOnFlightClock = vm.playerCoverHidden &&
        !vm.playerReturnToExistingDetail && !vm.artistReturnFlight && Flight.key != null
    val sheetFadeAnim by animateFloatAsState(
        targetValue = if (vm.playerCoverHidden && !sheetOnFlightClock) 0f else 1f,
        animationSpec = tween(
            (Motion.FlightMs * Motion.PlayerSheetContentFadeF).toInt(),
            easing = Motion.Standard,
        ),
        label = "playerOverlayFade",
    )
    val sheetFade: Float = if (sheetOnFlightClock) {
        (1f - Flight.sub(0f, Motion.EnterBgDurF)).coerceIn(0f, 1f)
    } else {
        sheetFadeAnim
    }
    LaunchedEffect(sheetFade, sheetOnFlightClock) {
        Diag.d(
            "FlyDebug",
            "playerOverlay fade=$sheetFade coverHidden=${vm.playerCoverHidden} flightClock=$sheetOnFlightClock",
        )
        if (vm.playerCoverHidden && sheetFade <= 0.001f && !sheetOnFlightClock) {
            Diag.d("FlyDebug", "playerOverlay CLOSE")
            closePlayerNow()
        }
    }
    LaunchedEffect(sheetOnFlightClock) {
        if (!sheetOnFlightClock) return@LaunchedEffect
        androidx.compose.runtime.snapshotFlow { Flight.t }.first { it >= 1f }
        if (vm.playerCoverHidden) {
            Diag.d("FlyDebug", "playerOverlay CLOSE landed")
            closePlayerNow()
        }
    }

    SideEffect {
        // 2026-12-06 报障①/②：导航关闭播放页必须先走 closePlayerNow 的收尾——
        // 直接写 playerOpen=false 会把"已展开"的 slide 留到下一次从迷你栏打开，
        // 组合首帧就是完成态（用户报的"提前渲染完成进入的虚影"）。
        vm.playerCloseRitual = { closePlayerNow() }
        vm.playerExitRequest = {
            scope2.launch {
                slideMutator.mutateWith(slideScrollState) {
                    slide.animateTo(1f, PlayerExitTween)
                    closePlayerNow()
                }
            }
        }
    }
    DisposableEffect(Unit) {
        onDispose {
            vm.playerCloseRitual = null
            if (vm.playerExitRequest != null) vm.playerExitRequest = null
            vm.playerOverlayTranslateY = 0f
        }
    }
    BackHandler {
        when {
            vm.lyricsOn -> vm.requestLyricsExit()
            vm.pMenuView != null -> vm.pMenuView =
                if (vm.pMenuView == "timer-custom") "timer"
                else if (vm.pMenuView == "timer" || vm.pMenuView == "speed" ||
                    vm.pMenuView == "key" || vm.pMenuView == "karaoke") "root"
                else null
            vm.sleepMenu -> vm.sleepMenu = false
            else -> vm.requestPlayerExit()
        }
    }

    // 转场窗口裁切用的 Path：remember 到组合上，绘制期只 reset+重写坐标，不逐帧分配。
    val morphPath = remember { Path() }
    Box(
        Modifier
            .fillMaxSize()
            .zIndex(0f)
            .testTag("player.overlay")
            .pointerInput(vm.lyricsOn, vm.pMenuView, vm.sleepMenu) {
                if (vm.lyricsOn || vm.pMenuView != null || vm.sleepMenu) return@pointerInput
                awaitEachGesture {
                    val down = awaitFirstDown(
                        requireUnconsumed = false,
                        pass = PointerEventPass.Initial,
                    )
                    if (!vm.playerScrollAtTop) return@awaitEachGesture
                    val vt = VelocityTracker()
                    vt.addPosition(down.uptimeMillis, down.position)
                    var y = down.position.y
                    var acc = 0f
                    var started = false
                    while (true) {
                        val ev = awaitPointerEvent(PointerEventPass.Initial)
                        val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                        vt.addPosition(ch.uptimeMillis, ch.position)
                        val d = ch.position.y - y
                        y = ch.position.y
                        if (!ch.pressed) break
                        if (!started) {
                            acc += d
                            if (kotlin.math.abs(acc) > viewConfiguration.touchSlop) {
                                if (acc < 0f) break
                                started = true
                                ch.consume()
                            }
                            continue
                        }
                        ch.consume()
                        val h = size.height.coerceAtLeast(1)
                        slideScrollState.scrollBy(d / h)
                        slideEvents.trySend(PlayerSlideEvent())
                    }
                    if (!started) return@awaitEachGesture
                    val vy = vt.calculateVelocity().y
                    slideEvents.trySend(PlayerSlideEvent(endVelocityY = vy))
                }
            },
    ) {
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    // 播放页→专辑详情：sheet 容器与内容按统一时钟 1 - sub(0, EnterBgDurF)
                    // 淡出，与专辑页奶油底同一条曲线、同色互补（不透明奶油合成始终成立）——
                    // 这是 2026-11-15 根治"整段闪白"的做法，窗口留到封面落定才销毁
                    // （见下方 LaunchedEffect(sheetOnFlightClock)）。2026-12-05 曾在这条
                    // 入口加过 alpha=0 想消除双份画面，但 e504c36c 重写后播放页已不参与
                    // 详情飞行，该值只把播放页整层打没、又让出底层 tab 页 ⇒ 用户再报闪白，撤掉。
                    alpha = sheetFade
                    AnimProbe.record(
                        "player:overlay",
                        mapOf(
                            "slide" to transition.slide.value,
                            "alpha" to alpha,
                            "sheetFade" to sheetFade,
                        ),
                    )
                }
                // 容器只做"窗口裁切"，不做缩放/平移 —— 这样 PlayerScreen 里
                // playerRestAnchor 量到的 positionInWindow 恒为静止坐标，共享元素端点不漂移。
                // 视觉上与预览一致：圆角窗口从迷你卡矩形扩到全屏（预览里 chrome 在 p<0.42
                // 全透明，缩放内容本来看不见，所以裁窗口与缩放的可见效果相同，但锚点稳定）。
                .drawWithContent {
                    val p = transition.progress
                    val card = transition.miniCard
                    val morphing = card != null && !vm.playerCoverHidden &&
                        !vm.playerFlightFading && p < 0.999f
                    if (morphing && card != null) {
                        val left = card.left * (1f - p)
                        val top = card.top * (1f - p)
                        val right = card.right + (size.width - card.right) * p
                        val bottom = card.bottom + (size.height - card.bottom) * p
                        val corner = 12.dp.toPx() * (1f - p)
                        // 复用 remember 的 Path，每帧只改坐标——避免每帧分配新 Path
                        morphPath.reset()
                        morphPath.addRoundRect(RoundRect(left, top, right, bottom, corner, corner))
                        clipPath(morphPath) {
                            this@drawWithContent.drawContent()
                        }
                        AnimProbe.record(
                            "player:morph",
                            mapOf("p" to p, "l" to left, "t" to top, "r" to right, "b" to bottom),
                        )
                    } else {
                        // p>=0.999 / 静止展开态：完全不裁，画到窗口最底端。
                        drawContent()
                    }
                }
                // 2026-12-09 B 回归修复：播放页→专辑的交接期间，sheet 的奶油底**不能**跟着
                // alpha 淡出 —— 奶油是半透明合成，会把下面的专辑/飞行封面洗成一层白雾
                // （逐帧取色：封面从 (254,0,251) 被洗到 (251,48,245)/(250,95,238)）。
                // 交接期把底色改成透明，只让 sheet 内容淡出；专辑页自己的奶油底负责不透明。
                .background(if (sheetOnFlightClock) androidx.compose.ui.graphics.Color.Transparent else LocalOrganic.current.bg),
        ) {
            PlayerScreen(vm, transition)
            if (vm.lyricsOn) {
                com.shiyin.music.ui.screens.LyricsMorphOverlay(
                    vm, vm.morph, interactive = true,
                )
            }
            // ToastHost 由 AppRoot 根级单独叠加（保持它原有私有实现不外泄）。
        }
    }
}
