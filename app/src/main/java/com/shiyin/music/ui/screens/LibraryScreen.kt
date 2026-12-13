package com.shiyin.music.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.Image
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import com.shiyin.music.ui.components.rememberCandidateArt
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import sh.calvin.reorderable.ReorderableCollectionItemScope
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shiyin.music.MainViewModel
import com.shiyin.music.Tab
import com.shiyin.music.data.Track
import com.shiyin.music.data.formatDuration
import com.shiyin.music.ui.components.CoverArt
import com.shiyin.music.ui.components.CoverRatio
import com.shiyin.music.ui.components.SwipeToPin
import com.shiyin.music.ui.components.clickableNoRipple
import com.shiyin.music.ui.drawCounted
import com.shiyin.music.ui.contentAlphaDraw
import com.shiyin.music.ui.backAlphaDraw
import com.shiyin.music.ui.scrimAlphaDraw
import com.shiyin.music.ui.components.CoverArtMosaic
import com.shiyin.music.ui.components.DialogAction
import com.shiyin.music.ui.components.DialogActionsRow
import com.shiyin.music.ui.components.EqBars
import com.shiyin.music.ui.components.OIcon
import com.shiyin.music.ui.components.PillButton
import com.shiyin.music.ui.components.TrackRow
import com.shiyin.music.ui.components.body
import com.shiyin.music.ui.components.coverPalette
import com.shiyin.music.ui.components.heading
import com.shiyin.music.ui.components.rememberAlbumArt
import com.shiyin.music.ui.components.rememberAlbumArtState
import com.shiyin.music.ui.components.shadowLg
import com.shiyin.music.ui.components.shadowMd
import com.shiyin.music.ui.components.shadowSm
import com.shiyin.music.ui.components.trackSubtitle
import com.shiyin.music.ui.icons.Lucide
import com.shiyin.music.ui.theme.Caprasimo
import com.shiyin.music.ui.theme.LocalOrganic
import com.shiyin.music.ui.theme.Motion
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

/** v1.7 unified per-row ⋮ button. */
@Composable
fun TrackMenuButton(vm: MainViewModel, track: Track) {
    val c = LocalOrganic.current
    Box(
        Modifier
            .size(34.dp)
            .clip(CircleShape)
            .clickable { vm.trackMenuFor = track.id },
        contentAlignment = Alignment.Center,
    ) { OIcon(Lucide.MoreVertical, 17.dp, c.n500) }
}

/**
 * 列表 / 网格 / 详情 / 转场共用：自定义封面 > 手选专辑 > 当前歌曲顺序产生的默认封面。
 * 默认封面少于五首是第一首，五首及以上为前四个不同专辑的四拼图。
 */
@Composable
fun PlaylistCoverContent(
    vm: MainViewModel,
    pid: String,
    tracks: List<Track>,
    size: Dp,
    shape: Shape,
    fillToParent: Boolean = false,
    highResolution: Boolean = true,
) {
    val pl = vm.playlists.firstOrNull { it.id == pid }
    val chosenTrack = remember(pl?.coverAlbumId, tracks) {
        pl?.coverAlbumId?.let { aid -> tracks.firstOrNull { it.albumId == aid } }
    }
    val customUri = pl?.coverUri?.takeIf { it.isNotBlank() }
    val coverTracks = remember(tracks) { com.shiyin.music.data.PlaylistOrderRules.coverTracks(tracks) }
    when {
        customUri != null -> PlaylistCustomCover(customUri, size, shape, fillToParent)
        chosenTrack != null -> CoverArt(chosenTrack, size, shape, fillToParent = fillToParent)
        else -> CoverArtMosaic(coverTracks, size, shape, fillToParent, highResolution = highResolution)
    }
}

@Composable
fun PlaylistCover(vm: MainViewModel, pid: String, size: Dp, shape: Shape) {
    val tracks = remember(pid, vm.playlistTracks[pid]) { vm.playlistTrackList(pid) }
    PlaylistCoverContent(vm, pid, tracks, size, shape, highResolution = size >= 180.dp)
}

/**
 * 歌单**自定义封面**（`file://` 本地图 或 `http(s)://` 链接）的**唯一渲染出口**。
 *
 * 三处调用点（列表封面 / 网格封面 / 详情大图）共用，避免同样的取图+占位写三遍。
 * 图还没解码出来（或链接裂了）时铺一块**占位底色**，**不回退 mosaic**——回退会让用户
 * 以为"没换成功"，而占位色明确表示"这里本该是一张图"。
 */
@Composable
private fun PlaylistCustomCover(uri: String, size: Dp, shape: Shape, fillToParent: Boolean) {
    val c = LocalOrganic.current
    val bmp = rememberCandidateArt(uri, size)
    val box = if (fillToParent) Modifier.fillMaxSize() else Modifier.size(size).clip(shape)
    if (bmp != null) {
        Image(bitmap = bmp, contentDescription = null, contentScale = ContentScale.Crop, modifier = box)
    } else {
        Box(box.background(c.n200))
    }
}

/**
 * Width-filling variant for grid cells: the cover stretches to its parent's
 * width and a 1:1 aspect ratio, rather than a fixed dp size.
 */
@Composable
fun PlaylistCoverFill(vm: MainViewModel, pid: String, shape: Shape) {
    val tracks = remember(pid, vm.playlistTracks[pid]) { vm.playlistTrackList(pid) }
    Box(
        Modifier
            .fillMaxWidth()
            .aspectRatio(1f)
            .clip(shape),
    ) {
        PlaylistCoverContent(vm, pid, tracks, 320.dp, RoundedCornerShape(0.dp), fillToParent = true)
    }
}

@Composable
fun BackButton(onClick: () -> Unit) {
    val c = LocalOrganic.current
    Box(
        Modifier
            .size(38.dp)
            .clip(CircleShape)
            .background(c.surface)
            // v1.3.10 需求 A20:去涟漪——用户点名"返回键也有灰块反馈,很丑"。
            // BackButton 是设置子页/歌手页等共用的返回键,改这一处即全站返回键生效。
            .clickableNoRipple(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { OIcon(Lucide.ChevronLeft, 18.dp, c.text) }
}

private val screenPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 22.dp, bottom = 130.dp)

/** v1.2.0 #6: 歌手页折叠头尺寸——hero 写真背景层高 / 定格顶栏高。 */
private val artistHeroH = 320.dp
private val artistBarH = 52.dp

/**
 * 2026-12: 歌手写真**源矩形**（位图像素坐标）——「等比铺满 + 纵向偏移」裁切口径。
 *
 * 歌手页静态写真、AppRoot 飞行层、框选页三者共用：[vcrop] 给出一个拜 UIKit `contentOffset`
 * 灵感的偏移量（0 = 顶部对齐，0.5 = 居中，1 = 底部对齐），然后按**等比**取源矩形：
 *  · [targetAspect] > 位图宽高比（如横向写真铺进 4:5 的栏位）：按高度取满，横向居中，
 *    上下没有可挪的余量 ⇒ bias 不生效（与原 Crop 行为一致）。
 *  · 否则按宽度取满，纵向余量 = 位图高度 - 宽度/目标宽高比，bias 决定落在哪一段。
 * 数值写 float（不取整），三个调用点各自取整，避免"静态/飞行/预览"之间出现 1px 级别差。
 */
internal fun artistImageSrcRect(
    imgW: Int,
    imgH: Int,
    targetAspect: Float,
    bias: Float,
): androidx.compose.ui.geometry.Rect {
    if (imgW <= 0 || imgH <= 0 || targetAspect <= 0f) {
        return androidx.compose.ui.geometry.Rect(0f, 0f, imgW.toFloat(), imgH.toFloat())
    }
    val bmpAspect = imgW.toFloat() / imgH.toFloat()
    return if (bmpAspect > targetAspect) {
        val srcW = imgH * targetAspect
        val x = (imgW - srcW) * 0.5f
        androidx.compose.ui.geometry.Rect(x, 0f, x + srcW, imgH.toFloat())
    } else {
        val srcH = imgW / targetAspect
        val y = (imgH - srcH) * bias.coerceIn(0f, 1f)
        androidx.compose.ui.geometry.Rect(0f, y, imgW.toFloat(), y + srcH)
    }
}

/**
 * 2026-12: 歌手写真纵向框选灰度（0f~1f）。
 * [viewAspect] = 歌手页写真栏位（[artistHeroH] × 屏宽）的宽高比。
 * 图比栏位更宽（横向写真）时纵向没有余量 —— 此时框选无意义，直接给 0.5（居中）。
 */
internal fun artistImageBiasMax(imgW: Int, imgH: Int, viewAspect: Float): Float {
    if (imgW <= 0 || imgH <= 0 || viewAspect <= 0f) return 0.5f
    return if (imgW.toFloat() / imgH.toFloat() > viewAspect) 0.5f else 1f
}

/** [artistImageSrcRect] 的 Modifier 版绘制端（框选页 / 选择写真预览共用）。 */
internal fun Modifier.drawArtistImage(
    bmp: androidx.compose.ui.graphics.ImageBitmap,
    bias: Float,
): Modifier = drawWithContent {
    val targetAspect = if (size.height > 0f) size.width / size.height else 1f
    val r = artistImageSrcRect(bmp.width, bmp.height, targetAspect, bias)
    drawImage(
        image = bmp,
        srcOffset = androidx.compose.ui.unit.IntOffset(r.left.toInt(), r.top.toInt()),
        srcSize = androidx.compose.ui.unit.IntSize(
            r.width.toInt().coerceAtLeast(1),
            r.height.toInt().coerceAtLeast(1),
        ),
        dstOffset = androidx.compose.ui.unit.IntOffset.Zero,
        dstSize = androidx.compose.ui.unit.IntSize(
            size.width.toInt().coerceAtLeast(1),
            size.height.toInt().coerceAtLeast(1),
        ),
    )
}

/**
 * v1.2.0 #7: 音乐库 fast-scroll 滑动条。
 *
 * 大库（上千首）拖列表内容太慢——这里改成 drag-to-index：拖 thumb 到哪，
 * 列表直接 [androidx.compose.foundation.lazy.LazyListState.scrollToItem] 到对应
 * index，一拖到底即跳末尾。
 *
 * 轨放在 LazyColumn 的 20dp 右内边距槽（[screenPadding] end=20）里：行尾的
 * ⋮/chevron 在那 20dp 内缩区，故轨不压到任何可点按钮。内容不超过视口
 * （无需滚动）时整条不渲染，零点击区占用。
 *
 * thumb 显示位置用「(首可见 index + 该 item 已滚比例) / 总数」近似——等高列表
 * 精准，非等高足以快速定位；拖动期间改由 thumb 自身位置驱动 scrollToItem，跟手。
 */
@Composable
private fun FastScrollRail(
    listState: androidx.compose.foundation.lazy.LazyListState,
    modifier: Modifier = Modifier,
) {
    val c = LocalOrganic.current
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val layoutInfo = listState.layoutInfo
    val total = layoutInfo.totalItemsCount
    // 内容不超过视口 → 无需 fast scroll，不渲染（避免零余点击区压到下层）。
    if (!(listState.canScrollForward || listState.canScrollBackward) || total <= 1) return

    val viewportPx = (layoutInfo.viewportEndOffset - layoutInfo.viewportStartOffset).coerceAtLeast(0)
    val thumbHDp = 30.dp
    val railWDp = 3.dp
    val thumbWDp = 14.dp
    val touchWDp = 16.dp
    val thumbPx = with(density) { thumbHDp.toPx() }
    val movablePx = (viewportPx - thumbPx).coerceAtLeast(0f)

    // 读 live total（layoutInfo 是 state-backed），避免 capture 旧值。
    val viewProgress by remember {
        derivedStateOf {
            val t = listState.layoutInfo.totalItemsCount
            if (t <= 1) 0f else {
                val fi = listState.firstVisibleItemIndex
                val fo = listState.firstVisibleItemScrollOffset
                val first = listState.layoutInfo.visibleItemsInfo.firstOrNull()
                val fine = if (first != null && first.size > 0) fo.toFloat() / first.size else 0f
                ((fi + fine) / t).coerceIn(0f, 1f)
            }
        }
    }

    var isDragging by remember { mutableStateOf(false) }
    var dragPos by remember { mutableFloatStateOf(0f) } // drag 期间 thumb 顶 px
    val thumbTopPx = if (isDragging) dragPos else viewProgress * movablePx
    // v1.2.0 #7: 空闲淡出、滚动/拖动时淡入（Spotify 式）。isScrollInProgress 在滚动
    // 起停时翻转，驱动 alpha 220ms 渐变；detectHorizontalDragGestures 只认水平拖拽，竖向
    // 列表滚动不被 hijack，故触摸区常驻也无妨——从 gutter 起拖即淡入跟手。
    val visible = isDragging || listState.isScrollInProgress
    val railAlpha by animateFloatAsState(if (visible) 1f else 0f, tween(220), label = "railAlpha")

    Box(
        modifier
            .fillMaxHeight()
            .width(touchWDp)
            .graphicsLayer { alpha = railAlpha }
            .pointerInput(total) {
                val railPx = size.height.toFloat()
                val mv = (railPx - thumbPx).coerceAtLeast(0f)
                detectDragGestures(
                    onDragStart = { offset ->
                        isDragging = true
                        dragPos = (offset.y - thumbPx / 2f).coerceIn(0f, mv)
                        val idx = ((dragPos / mv) * total).toInt().coerceIn(0, total - 1)
                        scope.launch { listState.scrollToItem(idx) }
                    },
                    onDrag = { change, dragAmount ->
                        change.consume()
                        dragPos = (dragPos + dragAmount.y).coerceIn(0f, mv)
                        val idx = ((dragPos / mv) * total).toInt().coerceIn(0, total - 1)
                        scope.launch { listState.scrollToItem(idx) }
                    },
                    onDragEnd = { isDragging = false },
                    onDragCancel = { isDragging = false },
                )
            },
    ) {
        // 视觉轨（细竖线）
        Box(
            Modifier
                .align(Alignment.Center)
                .fillMaxHeight()
                .width(railWDp)
                .clip(CircleShape)
                .background(if (isDragging) c.n400 else c.n200),
        )
        // thumb（圆角条，跟手移动）
        Box(
            Modifier
                .align(Alignment.TopCenter)
                .offset { IntOffset(0, thumbTopPx.roundToInt()) }
                .size(width = thumbWDp, height = thumbHDp)
                .clip(CircleShape)
                .background(if (isDragging) c.n500 else c.n400),
        )
    }
}

@OptIn(androidx.compose.animation.ExperimentalSharedTransitionApi::class)
@Composable
fun LibraryScreen(
    vm: MainViewModel,
    // AppRoot 外层 SharedTransitionLayout 的 scope：音乐库列表/网格 → 统一详情覆盖层
    // 的飞行元素必须挂在这个 scope 里（覆盖层在 AppRoot）。
    outerSharedScope: androidx.compose.animation.SharedTransitionScope,
) {
    val c = LocalOrganic.current
    // 7-B: hoist the root LazyListState so AnimatedContent can tear down/rebuild
    // LibraryRoot across album/playlist/artist detail transitions without losing
    // the user's scroll position in the music library list.
    val rootListState = androidx.compose.foundation.lazy.rememberLazyListState()
    // 2026-10-30（阶段 2）：覆盖层占据详情面时，音乐库页在屏外，**绝不组合第二份详情**
    // （否则编辑态/菜单/高亮等全局状态会串）。rootListState 在 return 之前 remember，
    // 占位期间仍然存活，覆盖层关闭后列表滚动位置不丢。
    if (vm.detailSurfaceByTab[com.shiyin.music.Tab.Library] == true) {
        Box(androidx.compose.ui.Modifier.fillMaxSize().background(c.bg))
        return
    }
    val subKey = when {
        vm.plId != null -> "pl:${vm.plId}"
        vm.albumKey != null -> "alb:${vm.albumKey}"
        vm.artistKey != null -> "art:${vm.artistKey}"
        else -> "root"
    }
    // 2026-10-27 共享元素过渡（微缩封面 → 详情大封面）。
    // ⚠️ **必须显式往下传两个 scope**：compose 1.8.2 **没有** `LocalSharedTransitionScope`
    // （已 javap 全库确认），而 `sharedBounds` 同时需要 SharedTransitionScope 与
    // AnimatedVisibilityScope。`AnimatedContentScope` 继承自 `AnimatedVisibilityScope`
    // ⇒ content lambda 的 receiver 可直接当后者用。
    // 依据：docs/共享元素过渡-scope问题答案.md（含 javap 证据）。
    androidx.compose.animation.SharedTransitionLayout {
        val sharedScope = this          // ← 立刻捕获（嵌套 lambda 里 this@... 不好拿）
        AnimatedContent(
        targetState = subKey,
        transitionSpec = {
            // 2026-11-12 歌手页 ⇄ 专辑页：**不做整页交叉淡入**。
            // 实测（用户录屏 screen-20261112-030620.mp4 f17–f22）：这两页之间走的是
            // 上一版"旧页退场 + 新页延迟 90ms 进场"的淡化 ⇒ 双层半透明的窗口长达 300ms+，
            // 观感就是"专辑页整页淡入叠在歌手页上"（双重曝光、乱闪）。
            // 这段转场本来就有封面/专辑名的共享元素在飞，页面本身应该**直接换**：
            // 目标页第一帧就完全不透明（fadeIn 0ms），源页在同一帧被盖住。
            // 其余入口（root ⇄ 详情、歌单等）保持原来的淡化不动。
            val a = initialState
            val t = targetState
            val artistAlbumSwap =
                (a.startsWith("art:") && t.startsWith("alb:")) ||
                    (a.startsWith("alb:") && t.startsWith("art:"))
            if (artistAlbumSwap) {
                // 2026-11-12（按预览）：歌手页 ⇄ 专辑页 = **硬换页**，不淡入也不淡出。
                // 为什么连淡出也不要：退出层是画在新页**之上**的，只要它还在，就会
                // 出现"新旧两页同时可见"的那几帧（实测 f2–f3：专辑页半透明、底下
                // 歌手页的行清晰可见）。而这段转场本来就有封面/专辑名的共享元素做
                // 视觉衔接，页面本身不需要任何渐变。
                // 顺带解决"点击瞬间歌手页跳回顶部"：退出层当帧就没了，跳也看不见。
                androidx.compose.animation.EnterTransition.None togetherWith
                    androidx.compose.animation.ExitTransition.None
            } else {
                fadeIn(
                    animationSpec = tween(
                        durationMillis = Motion.EnterMs,
                        delayMillis = Motion.EnterDelayMs,
                        easing = Motion.EmphasizedDecelerate,
                    ),
                ) togetherWith fadeOut(
                    animationSpec = tween(
                        durationMillis = Motion.ExitMs,
                        easing = Motion.EmphasizedAccelerate,
                    ),
                )
            }
        },
        label = "libSub",
    ) { key ->
        // 2026-10-27：`animScope` = 本 lambda 的 receiver（AnimatedContentScope，
        // 它继承 AnimatedVisibilityScope）⇒ 与上面的 sharedScope 一起交给 sharedBounds。
        // ⚠️ 必须在 `when` **之前**取值：`when` 的 body 只接受分支，放语句是语法错误。
        val animScope = this
        when {
            // 2026-10-26：详情页容器补**不透明底**——与 AppRoot 的每页 `background(c.bg)`
            // 同一策略。缺它时转场期间（新旧页都在半透明）下层列表会透出来。
            key.startsWith("pl:") -> Box(Modifier.fillMaxSize().statusBarsPadding().background(c.bg)) {
                PlaylistDetail(vm, key.removePrefix("pl:"), sharedScope, animScope)
            }
            key.startsWith("alb:") -> Box(Modifier.fillMaxSize().statusBarsPadding().background(c.bg)) {
                AlbumDetail(vm, key.removePrefix("alb:"), sharedScope, animScope)
            }
            key.startsWith("art:") -> ArtistDetail(vm, key.removePrefix("art:"))  // 写真铺到 y=0,不加 statusBarsPadding
            else -> {
                Box(Modifier.fillMaxSize().statusBarsPadding()) {
                    LibraryRoot(vm, rootListState, sharedScope, animScope, outerSharedScope)
                    FastScrollRail(rootListState, Modifier.align(Alignment.CenterEnd))
                }
            }
        }
    }
    }   // ← 关闭 SharedTransitionLayout
}

/** 共享元素过渡的 key：**两端拼出来的字符串必须字面完全相等**（见下方两处调用点）。 */
private fun coverSharedKey(itemKey: String) = "cover:$itemKey"

/**
 * 列表项的 key → 共享元素 key。
 *
 * ⚠️ 坑：**列表项与详情侧的 key 前缀不一样** —— `LibItem.key` 是 `"album:<k>"`，
 * 而路由（AnimatedContent 的 targetState）是 `"alb:<k>"`。详情侧用的是 `coverSharedKey("alb:$key")`
 * ⇒ 这里必须把 `album:` 也规范化成 `alb:`，否则两端 key 对不上、过渡不触发。
 * （播放列表两侧都是 `pl:<id>`，本来就一致。）
 */
private fun coverSharedKeyFromItem(itemKey: String) = when {
    itemKey.startsWith("album:") -> coverSharedKey("alb:" + itemKey.removePrefix("album:"))
    else -> coverSharedKey(itemKey)
}

// ── root: chips + sort + mixed list/grid + songs ───────────────────────────
private data class LibItem(
    val title: String,
    val sub: String,
    val bg: Color,
    val fg: Color,
    val initial: String,
    val shape: Shape,
    val isHeart: Boolean = false,
    val pinned: Boolean = false,
    /** v1.5.0 右滑固定：持久化用的稳定 key（"pl:p3" / "album:<key>" / "artist:<名字>" / "song:<id>"）。 */
    val key: String = "",
    val cover: Track? = null,
    // v3.0: when set, render this row's cover via [PlaylistCover] (mosaic or
    // chosen album) instead of the legacy generative block.
    val mosaicForPid: String? = null,
    // v1.2.0 #6: 歌手行——有写真时圆形头像绑照片(无则回退首字母)。lazy fetch + 缓存。
    val photoName: String? = null,
    val onOpen: () -> Unit,
)

@Composable
@OptIn(androidx.compose.animation.ExperimentalSharedTransitionApi::class)
private fun LibraryRoot(
    vm: MainViewModel,
    listState: androidx.compose.foundation.lazy.LazyListState,
    // 2026-10-27 共享元素过渡：由 LibraryScreen 显式传下来的两个 scope（见那里注释）
    sharedScope: androidx.compose.animation.SharedTransitionScope,
    animScope: androidx.compose.animation.AnimatedVisibilityScope,
    outerSharedScope: androidx.compose.animation.SharedTransitionScope,
) {
    val c = LocalOrganic.current
    val chip = vm.libChip
    // 排序很贵（千级曲库每次重组都全量 collator 排序 + 再按固定位次排一遍）。
    // lib() 本身有签名缓存，但 sortedSongs()/sortedBy 每次都新建排好的列表——
    // 滚动重组、播放状态翻转、其他无关 mutableState 变化都会白跑两遍排序。
    // 输入（曲库内容 libRev、排序方向、固定集合）不变就直接复用上次结果。
    val songsBase = if (chip == "songs") vm.sortedSongs() else emptyList()
    // v1.5.0 右滑固定：固定先行 + **先固定者在上**——与 buildLibItems 末尾同一条规则（[pinnedRank]）
    val songs = remember(songsBase, vm.pinnedLibItems) {
        songsBase.sortedBy { vm.pinnedRank("song:${it.id}") }
    }
    val items = if (chip == "songs") emptyList() else buildLibItems(vm)

    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = screenPadding,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item(key = "header") {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("音乐库", style = heading(24), modifier = Modifier.weight(1f))
                Box(
                    Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .clickable { vm.tab = Tab.Search },
                    contentAlignment = Alignment.Center,
                ) { OIcon(Lucide.Search, 19.dp, c.text) }
                Box(
                    Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(c.surface)
                        .clickable { vm.createPlaylist() },
                    contentAlignment = Alignment.Center,
                ) { OIcon(Lucide.Plus, 18.dp, c.text) }
            }
        }
        item(key = "chips") {
            val chips = listOf("pls" to "歌单", "albums" to "专辑", "artists" to "歌手", "songs" to "歌曲")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for ((key, label) in chips) {
                    val selected = vm.libChip == key
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(999.dp))
                            .background(if (selected) c.accent else c.surface)
                            .clickable { vm.libChip = if (selected) null else key }
                            .padding(horizontal = 17.dp, vertical = 8.dp),
                    ) {
                        Text(label, style = body(13f, FontWeight.Bold, if (selected) Color.White else c.text))
                    }
                }
            }
        }
        item(key = "sort") {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Row(
                    Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { vm.libSortAz = !vm.libSortAz }
                        .padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OIcon(Lucide.ArrowUpDown, 14.dp, c.text)
                    Text(if (vm.libSortAz) "名称排序" else "最近添加", style = body(12.5f, FontWeight.Bold, c.text))
                }
                Spacer(Modifier.weight(1f))
                Box(
                    Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { vm.libViewGrid = !vm.libViewGrid }
                        .padding(6.dp),
                ) {
                    OIcon(if (vm.libViewGrid) Lucide.ListRows else Lucide.LayoutGrid, 16.dp, c.n600)
                }
            }
        }
        if (chip == "songs") {
            items(songs, key = { it.id }) { t ->
              // v1.5.0 右滑固定：歌曲行也走同一份包装
              SwipeToPin(
                pinned = vm.isLibItemPinned("song:${t.id}"),
                onPinnedChange = { p -> vm.setLibItemPinned("song:${t.id}", p) },
                modifier = Modifier.animateItem(placementSpec = androidx.compose.animation.core.tween(300, easing = androidx.compose.animation.core.LinearOutSlowInEasing)),
              ) {
                TrackRow(
                    track = t,
                    isCurrent = t.id == vm.player.currentId,
                    isPlaying = vm.player.isPlaying,
                    subtitle = trackSubtitle(t),
                    onClick = { vm.play(t.id) },
                    onLongClick = { vm.trackMenuFor = t.id },
                    trailing = { TrackMenuButton(vm, t) },
                    isHiddenTrack = vm.isHidden(t.id),
                    pinned = vm.isLibItemPinned("song:${t.id}"),
                )
              }
            }
        } else if (!vm.libViewGrid) {
            // v1.5.0 右滑固定：统一包装，手势/动画只有一份实现。
            // key = 稳定条目键 —— 固定后条目会被重排到顶部，有 key 才能让 Compose
            // 正确搬运（否则 SwipeToPin 里的 Animatable 会被复用给另一个条目）。
            items(items, key = { it.key.ifEmpty { it.title } }) { item ->
                SwipeToPin(
                    pinned = item.pinned,
                    onPinnedChange = { p -> vm.setLibItemPinned(item.key, p) },
                    // 定稿「喜欢歌单取消默认固定」⇒ 它也能右滑固定/取消，不再永久固定
                    enabled = item.key.isNotEmpty(),
                    modifier = Modifier.animateItem(placementSpec = androidx.compose.animation.core.tween(300, easing = androidx.compose.animation.core.LinearOutSlowInEasing)),
                ) { MixedListRow(vm, item, sharedScope, animScope, outerSharedScope) }
            }
        } else {
            items(items.chunked(2)) { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp), modifier = Modifier.padding(bottom = 2.dp)) {
                    row.forEach { item -> Box(Modifier.weight(1f)) { MixedGridCell(vm, item, outerSharedScope) } }
                    if (row.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

/**
 * v5.2: Resolve the Chinese type label ("专辑"/"EP"/"单曲") for an album as
 * it should appear in the music-library list subtitle. The manual override
 * (set via the "修改专辑信息" dialog) wins; otherwise the auto-classifier's
 * track-count/duration heuristic decides. Sourced from
 * [MainViewModel.albumTypeFor] which already folds override-then-heuristic
 * priority, so this is just the English → 中文 mapping for display.
 *
 * Why not call [classifyAlbum] with the tracks here directly: the override
 * lives in the ViewModel's `albumInfoOverrides` map, and the ViewModel
 * helper is the single resolver both the album-edit dialog and the library
 * list should share — two lookups would drift out of sync. The [tracks]
 * parameter is kept for API symmetry with [classifyAlbum] and as a future
 * hook, but [vm] is the authoritative source.
 */
private fun typeLabelFor(vm: MainViewModel, albumId: Long, tracks: List<Track>): String =
    when (vm.albumTypeFor(albumId)) {
        "Single" -> "单曲"
        "EP" -> "EP"
        "Album" -> "专辑"
        "Compilation" -> "合集"
        else -> {
            // albumTypeFor returned "" (albumId <= 0 or unknown) — fall back
            // to the trajectory of the tracks themselves so we never render
            // an empty prefix.
            categoryLabel(classifyAlbum(tracks, null))
        }
    }

@Composable
private fun buildLibItems(vm: MainViewModel): List<LibItem> {
    val c = LocalOrganic.current
    val chip = vm.libChip
    val prefix = { kind: String -> if (chip == null) "$kind · " else "" }
    val list = buildList {
        if (chip == null || chip == "pls") {
            vm.playlists.forEachIndexed { i, p ->
                val tracks = vm.playlistTrackList(p.id)
                val count = tracks.size
                if (p.id == "p3") {
                    add(
                        LibItem(
                            p.name, "${prefix("歌单")}$count 首", c.a400, Color.White, "♥",
                            RoundedCornerShape(10.dp), isHeart = true, pinned = vm.isLibItemPinned("pl:${p.id}"), key = "pl:${p.id}",
                        ) {
                            vm.openLibraryPlaylistDetail(
                                p.id, com.shiyin.music.ui.libFlightKey("pl:${p.id}"),
                            )
                        }
                    )
                } else {
                    val (bg, fg) = coverPalette(i)
                    add(
                        LibItem(
                            p.name, "${prefix("歌单")}$count 首", bg, fg, "♪", RoundedCornerShape(10.dp),
                            pinned = vm.isLibItemPinned("pl:${p.id}"), key = "pl:${p.id}", mosaicForPid = p.id,
                        ) {
                            vm.openLibraryPlaylistDetail(
                                p.id, com.shiyin.music.ui.libFlightKey("pl:${p.id}"),
                            )
                        }
                    )
                }
            }
        }
        if (chip == null || chip == "albums") {
            for ((key, ts) in vm.albumsMap()) {
                val first = ts.first()
                // v1.2.1: "专辑"筛选排除单曲(type==Single)——单曲不是专辑,不该出现在专辑列表。
                // chip==null(全部)时仍显示单曲(带"单曲"标签),只在"专辑"筛选时排除。
                // 用户可在「修改专辑信息」把单曲改标为专辑,override 优先,则不被排除。
                if (chip == "albums" && vm.albumTypeFor(first.albumId) == "Single") continue
                val (bg, fg) = coverPalette(first.paletteIndex)
                // v5.2: show the album's actual type as the subtitle prefix —
                // override wins (Album/EP/Single via the edit-info dialog),
                // falls back to the auto-classifier. Previously this was hard-
                // coded "专辑", so an album the user had re-categorized as
                // 单曲 still showed "专辑" in the music-library list — that
                // broke the visual contract the user set up via the editor.
                val typeLabel = typeLabelFor(vm, first.albumId, ts)
                add(
                    LibItem(
                        // 2026-10-28：歌手走**唯一归属入口**（每首都出现的作者），不再是
                        // `first.artist`。用户实测音乐库这条显示的是「合集 · 九维, 张三七」，
                        // 跟专辑详情页显示的客串名字（Ijapa）根本不是同一个 —— 两边各取
                        // 各的"第一首"，所以互相打架。
                        first.album, prefix(typeLabel) + vm.albumArtistLabel(ts), bg, fg,
                        first.album.first().uppercase(), RoundedCornerShape(8.dp), cover = first,
                        pinned = vm.isLibItemPinned("album:$key"), key = "album:$key",
                    ) {
                        vm.openLibraryAlbumDetail(
                            key, com.shiyin.music.ui.libFlightKey("album:$key"),
                        )
                    }
                )
            }
        }
        if (chip == null || chip == "artists") {
            // v1.5.0 A62：歌手栏用专用列表（隐藏客串歌手）；搜索/歌手页仍走 artistsMap
            vm.libraryArtistEntries().forEachIndexed { i, e ->
                val (bg, fg) = coverPalette(i + 1)
                add(
                    LibItem(
                        e.key, "${prefix("歌手")}${e.value.size} 首", bg, fg, e.key.first().uppercase(), CircleShape,
                        pinned = vm.isLibItemPinned("artist:${e.key}"), key = "artist:${e.key}", photoName = e.key,
                    ) {
                        vm.openArtist(e.key)
                    }
                )
            }
        }
    }
    val sorted = if (vm.libSortAz) {
        val collator = java.text.Collator.getInstance(java.util.Locale.CHINESE)
        list.sortedWith(compareBy(collator) { it.title })
    } else list
    val pinned = sorted.filter { it.pinned }
    val rest = sorted.filterNot { it.pinned }
    // pinned 区内部 **先固定者在上**（定稿更正；旧规格是"后固定者在上"）。
    // 定稿 另要求「喜欢歌单取消默认固定」⇒ 它不再有特权，与其它条目同一把尺子。
    return pinned.sortedBy { vm.pinnedRank(it.key.ifEmpty { it.title }) } + rest
}

@Composable
internal fun heartBrush(): Brush {
    val c = LocalOrganic.current
    return Brush.linearGradient(listOf(c.a400, c.s500))
}

/** v1.2.0 #6: 歌手头像内容——有写真(已获取/缓存)绑照片填满,无则首字母回退;进列表时 lazy fetch。
 *  v1.3.5: 圆框头像走 personOnly(不拿专辑封面/banner 兜底——横幅塞圆框截成半张脸),
 *  且经 alias 归一(合并过的歌手写真在规范名下,原名查不到)。宽图取上部裁(脸在上,
 *  居中裁会切头——"头像显示不全"的直接原因),方/竖图居中。
 *  v1.3.6: 提供方框版 [avatarImage] 供搜索页等圆框复用同一套裁剪逻辑。 */
@Composable
internal fun ArtistAvatarContent(vm: MainViewModel, name: String, fallbackInitial: String, fallbackFg: Color, fontSize: Float, loadSize: Dp = 130.dp) {
    androidx.compose.runtime.LaunchedEffect(name) { vm.fetchArtistAvatarPerson(name) }
    // v1.3.10: 加载失败(远端 URL 过期/失效)→ 清缓存重解析,不再永久空框。
    val bmp = rememberCandidateArt(
        vm.artistImage(name).ifBlank { null }, loadSize,
        onRemoteLoadFailed = { vm.invalidateArtistImage(name, personOnly = true) },
    )
    if (bmp != null) AvatarCropImage(bmp)
    else Text(fallbackInitial, fontFamily = Caprasimo, style = body(fontSize, FontWeight.Normal, fallbackFg).copy(fontFamily = Caprasimo))
}

/** 2026-12: 歌手页大写真——[artistImageSrcRect] 的绘制端（与旧 Image(Crop) 同口径 + 纵向偏移）。 */
@Composable
private fun ArtistHeroPhoto(
    bmp: androidx.compose.ui.graphics.ImageBitmap,
    bias: Float,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
) {
    Box(modifier.drawArtistImage(bmp, bias).then(
        if (contentDescription != null) {
            Modifier.semantics { this.contentDescription = contentDescription }
        } else Modifier
    ))
}

/** v1.3.5: 圆框头像统一裁剪——宽图取上部(脸在上),方/竖图居中;fillMaxSize 绘制。 */
@Composable
internal fun AvatarCropImage(bmp: androidx.compose.ui.graphics.ImageBitmap) {
    val wide = bmp.width > bmp.height * 1.2f
    val srcW: Float; val srcH: Float; val srcOffset: androidx.compose.ui.geometry.Offset
    if (wide) {
        srcH = bmp.height.toFloat(); srcW = srcH
        srcOffset = androidx.compose.ui.geometry.Offset(((bmp.width - srcW) / 2f).coerceAtLeast(0f), bmp.height * 0.05f)
    } else {
        val side = minOf(bmp.width, bmp.height).toFloat()
        srcW = side; srcH = side
        srcOffset = androidx.compose.ui.geometry.Offset(((bmp.width - side) / 2f).coerceAtLeast(0f), ((bmp.height - side) / 2f).coerceAtLeast(0f))
    }
    androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
        drawImage(
            image = bmp,
            srcOffset = androidx.compose.ui.unit.IntOffset(srcOffset.x.toInt(), srcOffset.y.toInt()),
            srcSize = androidx.compose.ui.unit.IntSize(srcW.toInt().coerceAtLeast(1), srcH.toInt().coerceAtLeast(1)),
            dstOffset = androidx.compose.ui.unit.IntOffset.Zero,
            dstSize = androidx.compose.ui.unit.IntSize(size.width.toInt(), size.height.toInt()),
        )
    }
}

@Composable
@OptIn(androidx.compose.animation.ExperimentalSharedTransitionApi::class)
private fun MixedListRow(
    vm: MainViewModel,
    item: LibItem,
    sharedScope: androidx.compose.animation.SharedTransitionScope,
    animScope: androidx.compose.animation.AnimatedVisibilityScope,
    outerSharedScope: androidx.compose.animation.SharedTransitionScope,
) {
    val c = LocalOrganic.current
    // 2026-10-30 阶段 3b：音乐库专辑行 → AppRoot 统一详情覆盖层。
    val flightKey = com.shiyin.music.ui.libFlightKey(item.key)
    val participates = vm.detailFlightKey == flightKey
    // 2026-11-05：M4 旧做法（强制源行保持可见）**必须删**——那会让列表行与详情封面
    // 同时持有一个 shared key，Compose 共享元素在 measure 里无限互推，主线程死循环
    // （已用看门狗抓到栈：SharedBoundsNode.measure → 无限 place/measure）。
    // 现改为详情层根部画一块同色方块（见 AlbumDetail 末尾的 INJ_DOUBLE_COVER 分支）。
    val visible = vm.openedDetail?.flightKey != flightKey
    // M6 注入：详情打开期间，把**被点行以外**的歌手行藏掉 → A7（其余行必须原地不动）报红。
    val hideAsOtherRow = com.shiyin.music.ui.AnimProbe.has(com.shiyin.music.ui.AnimProbe.INJ_OTHER_ROW_ALPHA0) &&
        item.photoName != null && !participates && vm.openedDetail != null
    val density = LocalDensity.current
    val screenWDp = LocalConfiguration.current.screenWidthDp
    val outerClip = remember(participates, screenWDp, density) {
        com.shiyin.music.ui.coverOverlayClip(
            startWidthPx = with(density) { 56.dp.toPx() },
            endWidthPx = with(density) { (screenWDp * 0.75f).dp.toPx() },
            startRadiusDp = when {
                item.photoName != null -> 28f
                item.cover != null && !item.isHeart -> 8f
                else -> 10f
            },
            endRadiusDp = 16f,
        )
    }
    Row(
        Modifier
            .fillMaxWidth()
            .graphicsLayer { if (hideAsOtherRow) alpha = 0f }
            .clip(RoundedCornerShape(12.dp))
            // J13（2026-10-27）：**关掉行点击的涟漪/阴影反馈**。用户："点击音乐库专辑时该行
            // 也会有阴影反馈，这个也去掉。" 三个入口（专辑/歌单/歌手）的点击**必然**触发一次
            // 页面转场 —— 那次转场本身就是反馈，涟漪只是在转场之前多糊一层灰。
            // 故这里**不替代、直接去掉**（无底色行上的涟漪 = PressFeedback.kt 类注释里
            // 说的"孤零零一个圆圈"，本仓库早有同一结论）。
            .clickable(
                indication = null,
                interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                onClick = if (item.photoName != null) {
                    {
                        vm.openLibraryArtistDetail(
                            item.title,
                            com.shiyin.music.ui.libFlightKey(item.key),
                            56f, 28f,
                        )
                    }
                } else item.onOpen,
            )
            .padding(horizontal = 4.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // v3.0: playlist rows use the mosaic / chosen-album cover.
        if (item.mosaicForPid != null) {
            Box(
                Modifier.size(56.dp)
                    .then(
                        if (participates) with(outerSharedScope) {
                            Modifier.sharedElementWithCallerManagedVisibility(
                                rememberSharedContentState(
                                    key = com.shiyin.music.ui.homeCoverKey(flightKey)
                                ),
                                visible = visible,
                                boundsTransform = com.shiyin.music.ui.Flight.boundsTransform,
                                clipInOverlayDuringTransition = outerClip,
                            )
                        } else Modifier
                    )
                    // 统一飞行层：接管期间藏源封面；同时登记起点矩形（所有行都登记，
                    // 参与标记要到点击那帧才有值）。
                    .graphicsLayer { alpha = if (vm.detailCoverHiddenKey == flightKey) 0f else 1f }
                    .onGloballyPositioned { coords ->
                        val b = coords.boundsInRoot()
                        val r = androidx.compose.ui.geometry.Rect(b.left, b.top, b.right, b.bottom)
                        if (vm.flightSrcRects[flightKey] != r) vm.flightSrcRects[flightKey] = r
                    }
            ) {
                PlaylistCover(vm, item.mosaicForPid, 56.dp, item.shape)
            }
        } else if (item.cover != null && !item.isHeart) {
            // 统一飞行层：飞行期隐藏源封面 + 登记起点矩形 + 绘制计数。
            //
            // 登记**必须无条件**（两个分支都挂）。只在 participates 分支登记时，点击帧
            // 的组合期读 vm.flightSrcRects 只会读到 null —— 参与标记虽在点击时置位，
            // 但源行要等到这一帧的布局期才回写，宿主已经先读过一次（实测：长名专辑
            // 点击帧 src 恒为 null，封面全程停在终点，即"封面完全不飞"）。
            val srcCoverMod = Modifier
                .graphicsLayer { alpha = if (vm.detailCoverHiddenKey == flightKey) 0f else 1f }
                .onGloballyPositioned { coords ->
                    val b = coords.boundsInRoot()
                    val r = androidx.compose.ui.geometry.Rect(b.left, b.top, b.right, b.bottom)
                    if (vm.flightSrcRects[flightKey] != r) vm.flightSrcRects[flightKey] = r
                }
            androidx.compose.runtime.DisposableEffect(flightKey) {
                onDispose { vm.flightSrcRects.remove(flightKey) }
            }
            if (participates) {
                // 阶段 3b：走 AppRoot 外层 scope 的统一覆盖层飞行。
                with(outerSharedScope) {
                    CoverArt(
                        item.cover, 56.dp, item.shape, fontSize = 22,
                        modifier = Modifier.sharedElementWithCallerManagedVisibility(
                            rememberSharedContentState(
                                key = com.shiyin.music.ui.homeCoverKey(flightKey)
                            ),
                            visible = visible,
                            boundsTransform = com.shiyin.music.ui.Flight.boundsTransform,
                            clipInOverlayDuringTransition = outerClip,
                        )
                            .then(srcCoverMod)
                            .drawCounted(
                                "srcCover:" + com.shiyin.music.ui.homeCoverKey(flightKey),
                                visible && vm.detailCoverHiddenKey != flightKey,
                            ),
                    )
                }
            } else {
                // 旧的库内 sharedBounds 保留到三类入口全部迁移完成（阶段 3 收尾再删）。
                with(sharedScope) {
                    CoverArt(
                        item.cover, 56.dp, item.shape, fontSize = 22,
                        modifier = Modifier
                            .sharedBounds(
                                rememberSharedContentState(key = coverSharedKeyFromItem(item.key)),
                                animatedVisibilityScope = animScope,
                                boundsTransform = androidx.compose.animation.BoundsTransform { _, _ ->
                                    tween(450, easing = Motion.EmphasizedDecelerate)
                                },
                            )
                            .then(srcCoverMod),
                    )
                }
            }
        } else if (item.photoName != null) {
            // 2026-11-07：歌手行头像改走 AppRoot 的统一飞行层（与专辑/歌单行同一套）。
            // 原先这里只有 sharedElement、源矩形从不登记 ⇒ 统一飞行层拿不到起点，
            // 整段转场由 SharedTransitionScope 的 ClockSpec 自己画；而那条路会在终点
            // 多画一份不透明整张写真（overlay 画元素内容，绕过 graphicsLayer 的 alpha，
            // 与首页封面双影同一个成因，见 HomeScreen 同一处注释）。
            androidx.compose.runtime.DisposableEffect(flightKey) {
                onDispose { vm.flightSrcRects.remove(flightKey) }
            }
            Box(
                Modifier
                    .size(56.dp)
                    .graphicsLayer { alpha = if (vm.detailCoverHiddenKey == flightKey) 0f else 1f }
                    .onGloballyPositioned { coords ->
                        val b = coords.boundsInRoot()
                        val r = androidx.compose.ui.geometry.Rect(b.left, b.top, b.right, b.bottom)
                        if (vm.flightSrcRects[flightKey] != r) vm.flightSrcRects[flightKey] = r
                    }
                    .shadowSm(item.shape).clip(item.shape).background(item.bg),
                contentAlignment = Alignment.Center,
            ) { ArtistAvatarContent(vm, item.photoName, item.initial, item.fg, 22f) }
        } else {
            // 「我的喜欢」空歌单 / 首字母占位行：与专辑/歌手行同一套协议 ——
            // 起点矩形无条件登记 + 飞行层接管期间藏起来。此前这一支两样都没有
            // ⇒ 统一飞行层拿不到起点，封面全程停在终点（"直接出现在终点、不飞"，
            // 用户 2026-11-14 录屏 V1-1；实测点击帧 orange 像素从 5k 直接跳 11.5 万）。
            Box(
                Modifier
                    .size(56.dp)
                    .then(
                        if (participates) with(outerSharedScope) {
                            Modifier.sharedElementWithCallerManagedVisibility(
                                rememberSharedContentState(
                                    key = com.shiyin.music.ui.homeCoverKey(flightKey)
                                ),
                                visible = visible,
                                boundsTransform = com.shiyin.music.ui.Flight.boundsTransform,
                                clipInOverlayDuringTransition = outerClip,
                            )
                        } else Modifier
                    )
                    .graphicsLayer { alpha = if (vm.detailCoverHiddenKey == flightKey) 0f else 1f }
                    .onGloballyPositioned { coords ->
                        val b = coords.boundsInRoot()
                        val r = androidx.compose.ui.geometry.Rect(b.left, b.top, b.right, b.bottom)
                        if (vm.flightSrcRects[flightKey] != r) vm.flightSrcRects[flightKey] = r
                    }
                    .shadowSm(item.shape)
                    .clip(item.shape)
                    // 「我的喜欢」不铺 palette 底：封面是固定位图（见 when 分支）。
                    .let { if (item.isHeart) it else it.background(item.bg) },
                contentAlignment = Alignment.Center,
            ) {
                when {
                    // 固定封面图铺满（与首页快捷块/网格/详情同一张图、同一条绘制出口）。
                    item.isHeart -> com.shiyin.music.ui.components.FavoritesCover(
                        Modifier.fillMaxSize(),
                    )
                    item.initial == "♪" -> OIcon(Lucide.ListMusic, 22.dp, item.fg)
                    else -> Text(item.initial, fontFamily = Caprasimo, style = body(22f, FontWeight.Normal, item.fg).copy(fontFamily = Caprasimo))
                }
            }
        }
        Column(Modifier.weight(1f)) {
            // 2026-11-17：源端真实样式（见 TextAnchor.style）。
            val libRowStyle = androidx.compose.runtime.remember(item.title) {
                androidx.compose.runtime.mutableStateOf<androidx.compose.ui.text.TextStyle?>(null)
            }
            Text(
                item.title,
                style = body(15f, FontWeight.SemiBold, c.text),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                onTextLayout = { libRowStyle.value = it.layoutInput.style },
                modifier = Modifier
                    // 2026-12-13（#7 歌手页→专辑页→返回音乐库）：**不能**用 participates 门控。
                    // 提升返回后 detailFlightKey 被清空（dfk=null），但退出时 hiddenKey 仍
                    // 等于本行 key；旧写法因 participates=false 干脆不挂 alpha ⇒ 行标题
                    // 全程亮着（用户截图蓝框）。隐藏只认 hiddenKey，与是否"参与"无关。
                    .graphicsLayer { alpha = if (vm.detailTextHiddenKey == flightKey) 0f else 1f }
                    // 起点锚点**无条件登记**并按 flightKey 归档：点击帧就能取到，
                    // 文字飞行体第一帧即出现（见 MainViewModel.srcTitleAnchors）。
                    .onGloballyPositioned { coords ->
                        val b = coords.boundsInRoot()
                        val a = com.shiyin.music.ui.TextAnchor(
                            b.left, b.top, b.width, b.height, 15f,
                            style = libRowStyle.value,
                        )
                        if (vm.srcTitleAnchors[flightKey] != a) vm.srcTitleAnchors[flightKey] = a
                    },
            )
            androidx.compose.runtime.DisposableEffect(flightKey) {
                onDispose { vm.srcTitleAnchors.remove(flightKey) }
            }
            // 定稿：图钉放**第二行（类型行）的第一个位置**，如 `📌 专辑*周杰伦`
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(top = 2.dp),
            ) {
                if (item.pinned) com.shiyin.music.ui.components.PinnedMark(Modifier.padding(end = 6.dp))
                Text(item.sub, style = body(12.5f, FontWeight.Normal, c.n600), maxLines = 1)
            }
        }
        OIcon(Lucide.ChevronRight, 17.dp, c.n400)
    }
}

@Composable
@OptIn(androidx.compose.animation.ExperimentalSharedTransitionApi::class)
private fun MixedGridCell(
    vm: MainViewModel,
    item: LibItem,
    outerSharedScope: androidx.compose.animation.SharedTransitionScope,
) {
    val c = LocalOrganic.current
    val flightKey = com.shiyin.music.ui.libFlightKey(item.key)
    val participates = vm.detailFlightKey == flightKey
    // 同上（M4 旧做法已删）：同一 shared key 两处同时可见 = 共享元素死循环。
    val visible = vm.openedDetail?.flightKey != flightKey
    val density = LocalDensity.current
    val screenWDp = LocalConfiguration.current.screenWidthDp
    val outerClip = remember(participates, screenWDp, density) {
        com.shiyin.music.ui.coverOverlayClip(
            startWidthPx = with(density) { if (item.cover != null) 130.dp.toPx() else 56.dp.toPx() },
            endWidthPx = with(density) { (screenWDp * 0.75f).dp.toPx() },
            startRadiusDp = 12f,
            endRadiusDp = 16f,
        )
    }
    // 统一飞行层起点矩形：与列表行同理，**无条件登记**（点击帧就要能取到）。
    val gridSrcCoverMod = Modifier
        .graphicsLayer { alpha = if (vm.detailCoverHiddenKey == flightKey) 0f else 1f }
        .onGloballyPositioned { coords ->
            val b = coords.boundsInRoot()
            val r = androidx.compose.ui.geometry.Rect(b.left, b.top, b.right, b.bottom)
            if (vm.flightSrcRects[flightKey] != r) vm.flightSrcRects[flightKey] = r
        }
    androidx.compose.runtime.DisposableEffect(flightKey) {
        onDispose { vm.flightSrcRects.remove(flightKey) }
    }
    Column(
        Modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(
                onClick = if (item.photoName != null) {
                    {
                        vm.openLibraryArtistDetail(
                            item.title,
                            com.shiyin.music.ui.libFlightKey(item.key),
                            130f, 12f,
                        )
                    }
                } else item.onOpen
            ),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // v3.0: playlist cells use the mosaic / chosen-album cover.
        if (item.mosaicForPid != null) {
            val fill: @Composable () -> Unit = {
                PlaylistCoverFill(vm, item.mosaicForPid, item.shape)
            }
            if (participates) {
                Box(
                    Modifier.fillMaxWidth().aspectRatio(1f).then(
                        with(outerSharedScope) {
                            Modifier.sharedElementWithCallerManagedVisibility(
                                rememberSharedContentState(
                                    key = com.shiyin.music.ui.homeCoverKey(flightKey)
                                ),
                                visible = visible,
                                boundsTransform = com.shiyin.music.ui.Flight.boundsTransform,
                                clipInOverlayDuringTransition = outerClip,
                            )
                        }
                    ).then(gridSrcCoverMod)
                ) { fill() }
            } else {
                Box(Modifier.fillMaxWidth().aspectRatio(1f).then(gridSrcCoverMod)) { fill() }
            }
        } else if (item.cover != null && !item.isHeart) {
            // 阶段 3b：网格里的专辑以前是首字色块，无法与详情封面做连续形变。
            // 与列表统一改成真实封面，并共享同一个飞行 key。
            Box(Modifier.fillMaxWidth().aspectRatio(1f).then(gridSrcCoverMod)) {
                CoverArt(
                    item.cover, 130.dp, item.shape, fontSize = 48, fillToParent = true,
                    modifier = if (participates) with(outerSharedScope) {
                        Modifier.sharedElementWithCallerManagedVisibility(
                            rememberSharedContentState(
                                key = com.shiyin.music.ui.homeCoverKey(flightKey)
                            ),
                            visible = visible,
                            boundsTransform = com.shiyin.music.ui.Flight.boundsTransform,
                            clipInOverlayDuringTransition = outerClip,
                        )
                    } else Modifier,
                )
            }
        } else {
            Box(
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f)
                    .then(gridSrcCoverMod)
                    .shadowSm(item.shape)
                    .clip(item.shape)
                    .let { if (item.isHeart) it else it.background(item.bg) },
                contentAlignment = Alignment.Center,
            ) {
                if (item.isHeart) {
                    // 固定封面图铺满网格格（同一张图、同一条绘制出口）。
                    // 不走下面的"底色 + 装饰圆 + 图标"那套 —— 那套是给 palette 底用的。
                    com.shiyin.music.ui.components.FavoritesCover(Modifier.fillMaxSize())
                } else {
                    Box(
                        Modifier
                            .size(130.dp)
                            .offset(x = 46.dp, y = (-44).dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.18f))
                    )
                    when {
                        item.initial == "♪" -> OIcon(Lucide.ListMusic, 48.dp, item.fg)
                        item.photoName != null -> ArtistAvatarContent(vm, item.photoName, item.initial, item.fg, 48f)
                        else -> Text(item.initial, fontFamily = Caprasimo, style = body(48f, FontWeight.Normal, item.fg).copy(fontFamily = Caprasimo))
                    }
                }
            }
        }
        Column {
            // 2026-11-17：源端真实样式（见 TextAnchor.style）。
            val libRowStyle2 = androidx.compose.runtime.remember(item.title) {
                androidx.compose.runtime.mutableStateOf<androidx.compose.ui.text.TextStyle?>(null)
            }
            Text(
                item.title,
                style = body(13.5f, FontWeight.SemiBold, c.text),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                onTextLayout = { libRowStyle2.value = it.layoutInput.style },
                modifier = Modifier
                    // 2026-12-13（#7 歌手页→专辑页→返回音乐库）：**不能**用 participates 门控。
                    // 提升返回后 detailFlightKey 被清空（dfk=null），但退出时 hiddenKey 仍
                    // 等于本行 key；旧写法因 participates=false 干脆不挂 alpha ⇒ 行标题
                    // 全程亮着（用户截图蓝框）。隐藏只认 hiddenKey，与是否"参与"无关。
                    .graphicsLayer { alpha = if (vm.detailTextHiddenKey == flightKey) 0f else 1f }
                    .onGloballyPositioned { coords ->
                        val b = coords.boundsInRoot()
                        val a = com.shiyin.music.ui.TextAnchor(
                            b.left, b.top, b.width, b.height, 13.5f,
                            style = libRowStyle2.value,
                        )
                        if (vm.srcTitleAnchors[flightKey] != a) vm.srcTitleAnchors[flightKey] = a
                    },
            )
            Text(item.sub, style = body(11.5f, FontWeight.Normal, c.n600), modifier = Modifier.padding(top = 2.dp), maxLines = 1)
        }
    }
}

// ── playlist detail ────────────────────────────────────────────────────────
@Composable
@OptIn(androidx.compose.animation.ExperimentalSharedTransitionApi::class)
internal fun PlaylistDetail(
    vm: MainViewModel,
    pid: String,
    sharedScope: androidx.compose.animation.SharedTransitionScope,
    animScope: androidx.compose.animation.AnimatedVisibilityScope? = null,
    overlay: com.shiyin.music.ui.PlaylistOverlaySpec? = null,
) {
    val c = LocalOrganic.current
    val pl = vm.playlists.firstOrNull { it.id == pid } ?: return
    val tracks = vm.playlistTrackList(pid)
    val (bg, fg) = coverPalette(((pid.hashCode() and 0x7fffffff) % 8) + 1)
    val staggerTotal = minOf(4 + tracks.size, 12)
    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
    val headerCount = 5
    val reorderState = rememberReorderableLazyListState(lazyListState = listState) { from, to ->
        val fromTrack = from.index - headerCount
        val toTrack = to.index - headerCount
        if (fromTrack in tracks.indices && toTrack in tracks.indices) {
            vm.reorderPlaylistTrack(pid, fromTrack, toTrack)
        }
    }
    val density = androidx.compose.ui.platform.LocalDensity.current
    val screenWDp = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp
    val overlayClip = remember(overlay != null, screenWDp, density) {
        if (overlay != null) com.shiyin.music.ui.coverOverlayClip(
            startWidthPx = with(density) { 56.dp.toPx() },
            endWidthPx = with(density) { (screenWDp * 0.75f).dp.toPx() },
            startRadiusDp = 10f,
            endRadiusDp = 16f,
        ) else null
    }
    // 2026-10-26：用户自定义封面（file:// 本地图 / http(s) 链接）。为空 ⇒ 下面三条老路原样。
    val customCoverUri = pl.coverUri.takeIf { it.isNotBlank() }
    // v1.2.0 #6: 歌单详情重建为专辑页样式(大封面+名+播放按钮+曲目行),但曲目行显各自专辑封面
    // (showCover=true,歌单跨专辑);大封面为用户手选 or 4 拼 mosaic(跨专辑拼各自封面)。
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize().clipToBounds(),
        contentPadding = if (overlay != null) PaddingValues(
            start = 20.dp, end = 20.dp,
            top = 22.dp + androidx.compose.foundation.layout.WindowInsets.statusBars
                .asPaddingValues().calculateTopPadding(),
            bottom = 130.dp,
        ) else screenPadding,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // 顶栏:返回
        item {
            // ！注册必须在**最外层**：`renderInSharedTransitionScopeOverlay` 把自身以下的
            // 内容提到共享 overlay 里画，挂在它**外面**的 alpha 不会作用到那些像素。
            // 此前 Staggered 在外、注册在里 ⇒ 探针一直在报 alpha=0，屏幕上返回键却
            // 从没淡出过（用户 2026-11-18："切换到别的页面了，他还得等一会才消失"，
            // 逐帧 PNG 实测 t=0.42 仍是满不透明）。专辑页一直是对的：注册在 Box 上、
            // Staggered 在内容里。
            Box(
                if (overlay != null)
                    with(sharedScope) {
                        Modifier.renderInSharedTransitionScopeOverlay(
                            zIndexInOverlay = 10f,
                            // 同专辑页：播放页/歌词本盖上来时控制层留在页内，别钉在上面。
                            renderInOverlay = { !vm.playerOpen && !vm.tabSwitching },
                        )
                    }
                else Modifier
            ) {
                // 返回键：与专辑页同一口径 —— 退出时不参与反向错开、0.18d 淡完。
                Staggered(
                    overlay?.phase, index = 0, total = staggerTotal, enabled = overlay != null,
                    exitDelayF = 0f, exitDurF = 0.18f,
                ) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        BackButton {
                            if (overlay != null) overlay.onBack()
                            else { vm.plId = null; vm.plEdit = false; vm.restoreTabIfDrillFullyClosed() }
                        }
                    }
                }
            }
        }
        // 大封面(75% 宽 1:1):手选封面 / 4 拼 mosaic / 空占位
        item {
            // 封面元素存在性 + 布局位置（A10 与专辑页同口径）。
            androidx.compose.runtime.DisposableEffect(Unit) {
                com.shiyin.music.ui.AnimProbe.record("detail:coverPresent", mapOf("present" to 1f))
                onDispose {
                    com.shiyin.music.ui.AnimProbe.record("detail:coverPresent", mapOf("present" to 0f))
                }
            }
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                // J2（2026-10-27）：内置「我的喜欢」在**列表里是爱心封面**，详情页却掉进
                // mosaic 拼接 —— 同一个歌单两副面孔。用户："应该也是爱心。" 这里补上
                // 与列表侧**同一支** heartBrush()（不另画一套），底与图标一起换。
                val isHeartPl = pid == "p3"
                val rootView = androidx.compose.ui.platform.LocalView.current
                Box(
                    with(sharedScope) {
                        Modifier.fillMaxWidth(0.75f).aspectRatio(1f)
                            .graphicsLayer { alpha = if (overlay?.coverHidden == true) 0f else 1f }
                            .then(
                                if (overlay != null)
                                    Modifier.sharedElementWithCallerManagedVisibility(
                                            rememberSharedContentState(key = overlay.coverKey),
                                            // 始终挂载：滚动只把 bounds 动画变为瞬时（不再靠卸载躲形变，
                                            // 否则滚动开始/结束会来回触发转场，封面有概率消失）。
                                            // 切页整页滑动期间回页内渲染，否则共享元素在 overlay 层不跟页平移。
                                            visible = overlay.visible && !vm.tabSwitching,
                                            boundsTransform = androidx.compose.animation.BoundsTransform { _, _ ->
                                                if (overlay.scrolling) tween(0)
                                                else com.shiyin.music.ui.Flight.spec
                                            },
                                            clipInOverlayDuringTransition = requireNotNull(overlayClip),
                                        )
                                else Modifier
                            )
                            // 2026-11-15：歌单页封面**全程不画阴影**（用户拍板）：拼图/自定义
                            // 封面与大阴影的观感不一致，飞行期间与落地后都保持无影；静态
                            // 观感与列表入口因此统一。（旧逻辑只在飞行接管期间 +「我的喜欢」
                            // 去影，落地后其余歌单会补回 shadowLg。）

                            .clip(RoundedCornerShape(16.dp))
                            // 2026-11-13：与专辑页同一口径 —— 飞行层接管期间槽底背景必须透明。
                            // 只 alpha=0 挡不住绕过 graphicsLayer 的绘制路径（共享元素 overlay
                            // 把内容再画一遍）：实测 E4 第 4 帧终点已多画一个黄色大块 + 阴影。
                            .then(
                                if (isHeartPl) Modifier
                                else Modifier.background(
                                    if (overlay?.coverHidden == true) Color.Transparent else bg
                                )
                            )
                            .onGloballyPositioned { coords ->
                                val b = coords.boundsInRoot()
                                if (overlay != null) {
                                    val p = coords.positionInWindow()
                                    val loc = IntArray(2)
                                    rootView.getLocationOnScreen(loc)
                                    overlay.onCoverAnchor(
                                        androidx.compose.ui.geometry.Rect(
                                            loc[0] + p.x, loc[1] + p.y,
                                            loc[0] + p.x + coords.size.width,
                                            loc[1] + p.y + coords.size.height,
                                        )
                                    )
                                }
                                com.shiyin.music.ui.AnimProbe.record(
                                    "detail:coverPos",
                                    mapOf("top" to b.top, "left" to b.left, "bottom" to b.bottom, "right" to b.right),
                                )
                            }
                    },
                    contentAlignment = Alignment.Center,
                ) {
                    // 2026-11-13：与专辑页同一口径 —— 飞行层接管期间**不组合封面内容**，
                    // 而不是只 alpha=0：任何绕过它的绘制路径（共享元素 overlay 再画一遍）
                    // 都会在终点提前留一份封面。留同尺寸占位 ⇒ 落点矩形照旧被量到。
                    if (overlay?.coverHidden == true) {
                        // 故意不画
                    } else when {
                        // 自定义封面优先于"空歌单占位"——空歌单也能设封面，设了就显示。
                        // （没设过的用户 customCoverUri == null，走下面三条**原有**分支。）
                        customCoverUri != null -> PlaylistCustomCover(customCoverUri, 320.dp, RoundedCornerShape(0.dp), fillToParent = true)
                        // 「我的喜欢」：固定封面图铺满（与应用其余三处同一张图、同一条出口）。
                        // 此前是 heartBrush 底 + 122dp 白心矢量，飞行层另画一份 ⇒ 落地跳变。
                        isHeartPl -> com.shiyin.music.ui.components.FavoritesCover(Modifier.fillMaxSize())
                        else -> PlaylistCoverContent(vm, pid, tracks, 320.dp, RoundedCornerShape(0.dp), fillToParent = true)
                    }
                }
            }
        }
        // 歌单名
        item {
            // 退出时若本行已被滚出视野（LazyColumn 回收），同 id 元素**不存在**：
            // 按规则只能整体淡出，不能拿陈旧锚点伪装飞行。dispose 时把锚点清零。
            androidx.compose.runtime.DisposableEffect(Unit) {
                onDispose {
                    overlay?.onTitleAnchor(com.shiyin.music.ui.TextAnchor(0f, 0f, 0f, 0f, 0f))
                }
            }
            val plAvailWidth = with(androidx.compose.ui.platform.LocalDensity.current) {
                (androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp.dp - 40.dp).toPx()
            }
            val plLineHeightSp = 34f
            val lc = remember { intArrayOf(0) }
            val tBounds = remember { floatArrayOf(0f, 0f, 0f, 0f) }
            // 与专辑标题同一套共享切分：前缀透明交飞行体，尾部由真实标题画。
            val tf = overlay?.titleFly
            val prefixLenNow = tf?.prefixLen?.coerceIn(0, pl.name.length) ?: 0
            val titleAlphaNow = if (overlay?.titleHidden == true && tf == null) 0f else 1f
            val titleMod = if (overlay != null) Modifier
                .graphicsLayer {
                    alpha = titleAlphaNow
                    if (com.shiyin.music.ui.AnimProbe.enabled) {
                        com.shiyin.music.ui.AnimProbe.record(
                            "detail:title",
                            mapOf(
                                "fontSizeSp" to 30f,
                                "lineHeightSp" to plLineHeightSp,
                                "lineCount" to lc[0].toFloat(),
                                "alpha" to alpha,
                                "x" to tBounds[0], "y" to tBounds[1],
                                "w" to tBounds[2], "h" to tBounds[3],
                                "prefixLen" to prefixLenNow.toFloat(),
                            ),
                        )
                    }
                }
                .onGloballyPositioned { coords ->
                    val b = coords.boundsInRoot()
                    tBounds[0] = b.left; tBounds[1] = b.top; tBounds[2] = b.width; tBounds[3] = b.height
                    overlay.onTitleAnchor(
                        com.shiyin.music.ui.TextAnchor(
                            b.left, b.top, b.width, b.height, 30f,
                            lineHeightSp = plLineHeightSp,
                            maxLines = 3,
                            availWidthPx = plAvailWidth,
                        )
                    )
                }
            else Modifier
            Text(
                if (tf == null) androidx.compose.ui.text.AnnotatedString(pl.name)
                else androidx.compose.ui.text.AnnotatedString.Builder(pl.name).apply {
                    if (prefixLenNow > 0) {
                        addStyle(
                            androidx.compose.ui.text.SpanStyle(
                                color = androidx.compose.ui.graphics.Color.Transparent,
                            ),
                            0, prefixLenNow,
                        )
                    }
                    addStyle(
                        androidx.compose.ui.text.SpanStyle(color = c.text.copy(alpha = tf.tailAlpha)),
                        prefixLenNow, pl.name.length,
                    )
                }.toAnnotatedString(),
                style = body(30f, FontWeight.SemiBold, c.text).copy(lineHeight = plLineHeightSp.sp),
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
                modifier = titleMod,
                onTextLayout = { lc[0] = it.lineCount },
            )
        }
        // 副标题
        item {
            Staggered(overlay?.phase, index = 1, total = staggerTotal, enabled = overlay != null) {
                Text("${tracks.size} 首", style = body(16f, FontWeight.SemiBold, c.a700))
            }
        }
        // 操作栏:播放 + ⋮
        item {
            Staggered(overlay?.phase, index = 2, total = staggerTotal, enabled = overlay != null) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                if (vm.plEdit) {
                    PillButton("完成", onClick = { vm.plEdit = false }, bg = null, textColor = c.text, borderColor = c.divider)
                } else {
                    PillButton("播放", onClick = { vm.playPlaylist(pid) }, icon = Lucide.Play)
                    Box(Modifier.size(40.dp).clip(CircleShape).background(c.surface).clickable { vm.plMenuOpen = true }, contentAlignment = Alignment.Center) {
                        OIcon(Lucide.MoreVertical, 18.dp, c.text)
                    }
                }
            }
            }
        }
        if (tracks.isEmpty()) {
            item {
                Staggered(overlay?.phase, index = 3, total = staggerTotal, enabled = overlay != null) {
                    Text("歌单还是空的。长按任意歌曲即可加入歌单。", style = body(13f, FontWeight.Normal, c.n500))
                }
            }
        }
        // 曲目行:像专辑页 NumberedTrackRow,但 showCover=true(歌单跨专辑→显各自封面)
        itemsIndexed(tracks, key = { _, t -> t.id }) { i, t ->
            Staggered(overlay?.phase, index = 3 + i, total = staggerTotal, enabled = overlay != null) {
                if (!vm.plEdit) {
                    NumberedTrackRow(vm = vm, track = t, idx = i + 1, sub = t.artist, onClick = { vm.playPlaylist(pid, t.id) }, showMenu = true, showCover = true)
                } else {
                    ReorderableItem(state = reorderState, key = t.id) {
                        NumberedTrackRow(
                            vm = vm, track = t, idx = i + 1, sub = t.artist,
                            onClick = { vm.playPlaylist(pid, t.id) }, showCover = true, reorderScope = this,
                            editControls = {
                                Box(
                                    Modifier.size(36.dp).longPressDraggableHandle().clip(CircleShape).background(c.surface),
                                    contentAlignment = Alignment.Center,
                                ) { OIcon(Lucide.GripLines, 18.dp, c.n500) }
                            },
                        )
                    }
                }
            }
        }
    }

    // ── v3.0: playlist ⋮ menu sheet ────────────────────────────────────────
    if (vm.plMenuOpen) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { vm.plMenuOpen = false },
            containerColor = c.surface,
            title = { Text(pl.name, style = body(15f, FontWeight.ExtraBold, c.text)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (tracks.size > 1) {
                        MenuAction("调整歌曲顺序", Lucide.GripLines) { vm.plMenuOpen = false; vm.plEdit = true }
                    }
                    // 2026-10-21 图标审查：原为 `ListMusic`（歌单架，不是"改名"）→ `square-pen`。
                    MenuAction("重命名歌单", Lucide.SquarePen) { vm.plMenuOpen = false; vm.plRenameFor = pid }
                    // 2026-10-21 图标审查第 2 轮：原为 `Disc`（唱片，不是"换图"）→ 相片。
                    // 注：这就是用户选的 Lucide `image`（`Lucide.Photo` 存的就是它的 path）。
                    MenuAction("更换封面", Lucide.Photo) { vm.plMenuOpen = false; vm.plCoverPickerFor = pid }
                    // v1.2.0 #6: 内置「我的喜欢」(p3)不可删
                    if (pid != "p3") {
                        MenuAction("删除歌单", Lucide.Trash, tint = c.a700) { vm.plMenuOpen = false; vm.plDeleteFor = pid }
                    }
                }
            },
            confirmButton = {},
        )
    }

    // ── rename dialog ──────────────────────────────────────────────────────
    if (vm.plRenameFor == pid) {
        var newName by androidx.compose.runtime.remember { mutableStateOf(pl.name) }
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { vm.plRenameFor = null },
            containerColor = c.surface,
            title = { Text("重命名歌单", style = body(15f, FontWeight.ExtraBold, c.text)) },
            text = {
                androidx.compose.material3.OutlinedTextField(
                    value = newName,
                    onValueChange = { newName = it },
                    singleLine = true,
                    colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
                        focusedTextColor = c.text, unfocusedTextColor = c.text,
                        cursorColor = c.accent, focusedBorderColor = c.accent, unfocusedBorderColor = c.n400,
                    ),
                )
            },
            confirmButton = {
                DialogActionsRow(
                    listOf(
                        DialogAction("取消") { vm.plRenameFor = null },
                        DialogAction("确认", emphasized = true) {
                            if (newName.isNotBlank()) vm.renamePlaylist(pid, newName)
                            vm.plRenameFor = null
                        },
                    )
                )
            },
        )
    }

    // ⚠️ 相册选择器必须注册在下面 `if (vm.plCoverPickerFor == pid)` **之外**。
    // 那个块只在对话框打开时才组合；把 launcher 放进去的话，点「从相册选择」→ 对话框先关
    // → 该块离开组合 → launcher 注销 → **选图回调永远不回来**，表现为"点了没反应"。
    // （AppRoot 的专辑封面那边踩过同一个坑，见其血泪注释。）
    val plCoverPicker = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) vm.setPlaylistCoverFromFile(pid, uri)
        vm.plCoverPickerFor = null
    }

    // ── cover picker: choose an album from the playlist's tracks ────────────
    if (vm.plCoverPickerFor == pid) {
        // Collect distinct albums present in the playlist.
        val albumOptions = remember(tracks) {
            tracks.distinctBy { it.albumId }.sortedBy { it.album }
        }
        // Separate the "no cover" (mosaic) option from album choices.
        val currentCover = pl.coverAlbumId
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { vm.plCoverPickerFor = null },
            containerColor = c.surface,
            title = { Text("更换歌单封面", style = body(15f, FontWeight.ExtraBold, c.text)) },
            text = {
                AlbumCoverPickerContent(
                    candidates = albumOptions,
                    selectedAlbumId = currentCover,
                    onCandidate = {
                        vm.setPlaylistCover(pid, it.albumId)
                        vm.plCoverPickerFor = null
                    },
                    onPickLocal = {
                        plCoverPicker.launch(
                            androidx.activity.result.PickVisualMediaRequest(
                                androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageOnly,
                            ),
                        )
                    },
                    onSaveUrl = {
                        vm.setPlaylistCoverFromUrl(pid, it)
                        vm.plCoverPickerFor = null
                    },
                )
            },
            confirmButton = {
                // 与专辑弹窗**同一排**（少了「下一批」——歌单内专辑是本地的，不需要翻页）
                DialogActionsRow(
                    listOf(
                        DialogAction("恢复默认") {
                            vm.plCoverPickerFor = null
                            vm.clearPlaylistCover(pid)      // 两个字段一起清（专辑封面 + 自定义图/链接）
                        },
                        DialogAction("取消") { vm.plCoverPickerFor = null },
                    ),
                )
            },
        )
    }

    // ── delete confirmation ─────────────────────────────────────────────────
    if (vm.plDeleteFor == pid) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { vm.plDeleteFor = null },
            containerColor = c.surface,
            title = { Text("删除歌单", style = body(15f, FontWeight.ExtraBold, c.text)) },
            text = {
                Text("确定删除「${pl.name}」吗？此操作不可撤销，但歌曲本身不会被删除。", style = body(14f, FontWeight.Normal, c.n600))
            },
            confirmButton = {
                DialogActionsRow(
                    listOf(
                        DialogAction("取消") { vm.plDeleteFor = null },
                        DialogAction("删除", emphasized = true) {
                            vm.deletePlaylist(pid)
                            vm.plDeleteFor = null
                        },
                    )
                )
            },
        )
    }
}

@Composable
private fun MenuAction(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, tint: Color = LocalOrganic.current.text, onClick: () -> Unit) {
    val c = LocalOrganic.current
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        OIcon(icon, 18.dp, tint)
        Text(label, style = body(14f, FontWeight.SemiBold, tint))
    }
}

// ── album detail ───────────────────────────────────────────────────────────
@Composable
@OptIn(androidx.compose.animation.ExperimentalSharedTransitionApi::class)
internal fun AlbumDetail(
    vm: MainViewModel,
    key: String,
    sharedScope: androidx.compose.animation.SharedTransitionScope,
    // 音乐库内部路由必传；覆盖层走 caller-managed 可见性，不需要它。
    animScope: androidx.compose.animation.AnimatedVisibilityScope? = null,
    // 非 null = 挂在 AppRoot 的统一详情覆盖层里（阶段 2：首页 → 专辑）。
    overlay: com.shiyin.music.ui.AlbumOverlaySpec? = null,
) {
    if (com.shiyin.music.BuildConfig.DEBUG) com.shiyin.music.perf.PerfCount.albumDetailComps++
    val c = LocalOrganic.current
    val rootView = androidx.compose.ui.platform.LocalView.current
    // 只在「外部进入」（播放页/首页）时整页长大；库内列表点进去已有共享元素过渡，
    // 再叠整页缩放会让场景显得更大更不自然。标志取用即清，避免下次库内进入误播。
    // instantAppear：作为"已经在下面、现在被露出来"的那一层（详情栈底层 / 提升返回的
    // 目标层）时，第一帧就得是不透明原尺寸 —— 否则它底下露出的 tab 页会一起可见。
    val externalEnter = remember(key) {
        if (overlay != null) false else vm.albumExternalEnter
    } && overlay?.instantAppear != true
    var appear by remember(key) { mutableStateOf(!externalEnter) }
    androidx.compose.runtime.LaunchedEffect(key) {
        if (overlay == null) vm.albumExternalEnter = false
        appear = true
    }
    val pageScale by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (appear) 1f else 0.94f,
        animationSpec = tween(280, easing = Motion.EmphasizedDecelerate),
        label = "albumPageScale",
    )
    val pageAlpha by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (appear) 1f else 0f,
        animationSpec = tween(220),
        label = "albumPageAlpha",
    )
    val tracks = vm.albumOrder(key)
    if (tracks.isEmpty()) {
        // Album vanished (deleted/merged away): bounce back.
        androidx.compose.runtime.LaunchedEffect(key) { vm.albumKey = null }
        return
    }
    val first = tracks.first()
    // 其余元素错开的总数（只用于退出时的反序延迟；可见元素远少于全曲目数）。
    val staggerTotal = minOf(6 + tracks.size, 14)
    val (bg, fg) = coverPalette(first.paletteIndex)
    val totalMin = (tracks.sumOf { it.durationSec } / 60).toInt()
    // v1.2.2: 合集(Compilation)的曲目各自独立封面——落盘 key 走曲目级(track:mediaId),
    // 避免同 albumId 下后落盘曲目覆盖先落盘曲目的封面。正常专辑用专辑级(album:albumId)共享。
    val isCompilation = vm.albumTypeFor(first.albumId) == "Compilation"
    val trackCoverScope = if (isCompilation)
        com.shiyin.music.ui.components.ArtCache.CoverScope.TRACK
    else com.shiyin.music.ui.components.ArtCache.CoverScope.AUTO

    // v5.2 #72: 拖拽排序改用 sh.calvin.reorderable 库,不再手写 dragIndex/dragDelta/
    // dragVel/dragKeyId 状态机 + 自动滚屏协程。状态由下方 reorderState + ReorderableItem 接管。

    // v1.1: arriving from the player's title tap scrolls to and highlights the track
    // §11.5: 滚动位置必须跟专辑 id 走。rememberLazyListState() 在同一个覆盖层
    // 槽位里换专辑时会被复用，导致新专辑沿用上一张的滚动位置（封面落点被裁一半）。
    // D9：切页不再暂存/恢复详情，因此这里只保证"一 key 一份 state"，不记历史位置。
    val listState = androidx.compose.runtime.remember(key) {
        androidx.compose.foundation.lazy.LazyListState()
    }
    val focusTopOffsetPx = with(androidx.compose.ui.platform.LocalDensity.current) {
        150.dp.roundToPx()
    }
    // 头部 item 数必须按实际列表数：返回键早已移出 LazyColumn 成浮层，头部只剩
    // 封面/专辑名/歌手行/按钮 = 4（拆分草稿横幅在时 5）。此处曾写死 5，导致拖拽
    // from/to 整体错位一格（拖第 N 首动的是第 N-1 首）、编辑态 clamp 把第一首
    // 钉出可视区——"拖到哪儿都不对"。
    val headerCount = if (vm.albumIsSplit(key) && vm.albumSplitIsDraft(key)) 5 else 4
    androidx.compose.runtime.LaunchedEffect(vm.hlId, overlay?.phase) {
        val hl = vm.hlId ?: return@LaunchedEffect
        // §8.4：定位期间按返回立即打断滚动与脉冲并退出。
        if (overlay != null && overlay.phase == com.shiyin.music.ui.OverlayPhase.Exiting) {
            vm.hlId = null
            return@LaunchedEffect
        }
        // 等详情落定再滚，避免滚动与封面飞行互相抢帧。
        if (overlay != null && overlay.phase != com.shiyin.music.ui.OverlayPhase.Idle) {
            return@LaunchedEffect
        }
        val idx = tracks.indexOfFirst { it.id == hl }
        if (idx < 0) return@LaunchedEffect
        val target = headerCount + idx
        // §8：650ms easeOutCubic，目标行在屏上约 150dp，到底为止。
        val visible = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == target }
        if (visible != null) {
            animateScrollByMs(
                listState,
                (visible.offset - focusTopOffsetPx).toFloat(),
                650,
                androidx.compose.animation.core.CubicBezierEasing(0.215f, 0.61f, 0.355f, 1f),
            )
        } else {
            listState.animateScrollToItem(target, -focusTopOffsetPx)
        }
        // 脉冲 1000ms（行内按 0→30%→0 播放），结束后清除高亮状态。
        kotlinx.coroutines.delay(1000)
        vm.hlId = null
    }
    // 滚动状态上报：滚动中共享元素不参与转场（防止滚动时封面反复形变）。
    androidx.compose.runtime.LaunchedEffect(listState) {
        androidx.compose.runtime.snapshotFlow { listState.isScrollInProgress }
            .collect { vm.detailScrolling = it }
    }
    // §8.2：播放页已开着同一张专辑时，要在 sheet 遮挡下先回顶部，再飞封面进来。
    androidx.compose.runtime.LaunchedEffect(vm.playerReverseScrollTop) {
        if (vm.playerReverseScrollTop) {
            listState.scrollToItem(0)
            vm.playerReverseScrollTop = false
        }
    }

    // v5.2 #74: reorderable 状态。库 onMove 的 from/to.index 是 LazyColumn【全局 item
    // index】(含头部 item)，但 vm.reorderAlbumTrack 要的是 albumOrder 里的【曲目
    // index】。两者差 headerCount（上方按实际头部 item 数动态算出）。
    val reorderState = rememberReorderableLazyListState(lazyListState = listState) { from, to ->
        val fromTrack = from.index - headerCount
        val toTrack = to.index - headerCount
        android.util.Log.d("DragDebug", "onMove global from=${from.index} to=${to.index} | track from=$fromTrack to=$toTrack key=$key")
        if (fromTrack in tracks.indices && toTrack in tracks.indices) {
            vm.reorderAlbumTrack(key, fromTrack, toTrack)
        }
    }

    // v5.2 #78: 编辑模式下 clamp 滚动——不让列表滚到 header 区(封面/信息)。
    // 2026-12-11 修补：拖拽中**不** clamp。自动滚屏的 animateScrollBy 与这里的
    // scrollToItem 同是 Default 优先级 scroll，互砍 + 内容瞬移，表现就是拖到
    // 顶部附近时列表乱闪乱晃。松手后若停在 header 区，由 pair 变化再触发收拢。
    if (vm.albumEdit) {
        androidx.compose.runtime.LaunchedEffect(vm.albumEdit) {
            androidx.compose.runtime.snapshotFlow {
                listState.firstVisibleItemIndex to reorderState.isAnyItemDragging
            }.collect { (idx, dragging) ->
                if (!dragging && idx < headerCount) {
                    listState.scrollToItem(headerCount, 0)
                }
            }
        }
    }

    // 覆盖层模式下 host 不再加状态栏 padding；把它放进滚动内容的顶部留白，
    // 这样滚动时留白会随内容滚走，封面可以滚到状态栏下沿（与播放页一致）。
    val overlayStatusTop = if (overlay != null)
        androidx.compose.foundation.layout.WindowInsets.statusBars
            .asPaddingValues().calculateTopPadding()
    else 0.dp
    Box(Modifier.fillMaxSize()) {
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize().clipToBounds().graphicsLayer {
            scaleX = pageScale
            scaleY = pageScale
            alpha = pageAlpha * overlay.contentAlphaDraw()
        },
        // v1.3.3b: 专辑页顶部收紧——原共用 screenPadding(top=22)+spacedBy16,返回键和
        // 封面距状态栏过远,上方大片空白。专辑页专用 padding top=10 + spacedBy 12。
        // v1.3.5: 顶部 46→10dp(实测反馈"上方还有一片空白行,显得不协调"——要的是
        // 收紧上抬,不是下移)。状态栏的空隙由 AppRoot 的 statusBarsPadding 提供,
        // 这里只留返回键与状态栏的小间距。
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 62.dp + overlayStatusTop, bottom = 130.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // 12: 顶栏返回键已改为 LazyColumn 外的浮层（见本函数末尾）：
        // 滚动时它不动，封面/按钮从它下方经过，不会被首项切一条硬边界。
        // 12: large centered cover (~75% width)
        // v1.5.0 封面比例（拍板）：开关关 → 方形槽 + 非方形图 Fit +
        // **固定黑/白**填充（随主题；需求方明确不要取色填充——"取色反而不好看"）；
        // 开关开 → 按原始比例完整显示（钳 0.5~2.0），不再锁 1:1 裁两侧。
        item {
            // 封面元素存在性（A10）：滚出视野被回收时明确记 0，检测器据此区分
            // "起点在屏外（该飞）" 与 "元素不存在（可整层淡出）"，避免拿陈旧位置误判夹边。
            androidx.compose.runtime.DisposableEffect(Unit) {
                com.shiyin.music.ui.AnimProbe.record("detail:coverPresent", mapOf("present" to 1f))
                onDispose {
                    com.shiyin.music.ui.AnimProbe.record("detail:coverPresent", mapOf("present" to 0f))
                }
            }
            // 播放页入口：详情大封面跟随来源曲目（合集/albumId≤0 两端同图）。
            val coverTrack = overlay?.coverTrackId?.let { vm.trackById(it) } ?: first
            val artState = rememberAlbumArtState(coverTrack, com.shiyin.music.ui.components.ArtCache.AlbumCoverDp)
            // 落地时位图还没就绪：复用飞行层持有的同一张位图（同一个 ArtCache，
            // 任意尺寸桶），绝不先画一张白底占位（任务 A 要求 4）。
            val art = artState.art
                ?: com.shiyin.music.ui.components.ArtCache.getCachedAnySize(coverTrack)
                    ?.asImageBitmap()
            val ratio = CoverRatio.ratioOf(art?.width ?: 0, art?.height ?: 0)
            val slotRatio = if (vm.coverOriginalRatio) CoverRatio.slotRatio(ratio) else 1f
            // Fit 留边底色 = 固定黑（深色主题）/白（浅色主题），与唱片封套观感一致。
            val barColor = if (c.isDark) Color.Black else Color.White
            val density = androidx.compose.ui.platform.LocalDensity.current
            val screenWDp = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp
            val overlayClip = remember(overlay != null, screenWDp, density) {
                if (overlay != null) com.shiyin.music.ui.coverOverlayClip(
                    startWidthPx = with(density) { 106.dp.toPx() },
                    endWidthPx = with(density) { (screenWDp * 0.75f).dp.toPx() },
                    startRadiusDp = 8f,
                    endRadiusDp = 16f,
                ) else null
            }
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                Box(
                    with(sharedScope) {
                        Modifier
                            // 必须放在最外层：放在 background 之后只盖住图片、
                            // 槽底 barColor 仍会露成白色空框（实测退出残留）。
                            .graphicsLayer {
                                alpha = if (overlay?.coverHidden == true) 0f else 1f
                                // A21 探针：飞行层在飞时，详情静态封面不得同时可见（叠影）。
                                if (com.shiyin.music.ui.AnimProbe.enabled) {
                                    com.shiyin.music.ui.AnimProbe.record(
                                        "detail:coverAlpha",
                                        mapOf("alpha" to (if (overlay?.coverHidden == true) 0f else 1f)),
                                    )
                                }
                            }
                            .fillMaxWidth(0.75f)
                            .then(
                                if (slotRatio != null && slotRatio != 1f)
                                    Modifier.aspectRatio(slotRatio) else Modifier.aspectRatio(1f)
                            )
                            // 2026-10-27 共享元素（专辑链另一端）：key 必须与列表侧**字面一致**。
                            // 列表项的 key 是 `album:<k>`、详情侧路由 key 是 `alb:<k>`（前缀不同！）
                            // ⇒ 靠 [coverSharedKeyFromItem] / 这里的 `"alb:$key"` 规范化成同一个串。
                            // 2026-10-30 覆盖层：没有 AnimatedVisibilityScope，改走 caller-managed
                            // 可见性；圆角由自定义 OverlayClip 按当前 Rect 插值。
                            .then(
                                if (overlay != null)
                                    Modifier.sharedElementWithCallerManagedVisibility(
                                            rememberSharedContentState(key = overlay.coverKey),
                                            // 始终挂载：滚动只把 bounds 动画变为瞬时（不再靠卸载躲形变，
                                            // 否则滚动开始/结束会来回触发转场，封面有概率消失）。
                                            // 切页整页滑动期间回页内渲染，否则共享元素在 overlay 层不跟页平移。
                                            visible = overlay.visible && !vm.tabSwitching,
                                            boundsTransform = androidx.compose.animation.BoundsTransform { _, _ ->
                                                if (overlay.scrolling) tween(0)
                                                else com.shiyin.music.ui.Flight.spec
                                            },
                                            clipInOverlayDuringTransition = requireNotNull(overlayClip),
                                        )
                                else
                                    Modifier.sharedBounds(
                                        rememberSharedContentState(key = coverSharedKey("alb:$key")),
                                        animatedVisibilityScope = requireNotNull(animScope),
                                        boundsTransform = androidx.compose.animation.BoundsTransform { _, _ ->
                                            tween(450, easing = Motion.EmphasizedDecelerate)
                                        },
                                    )
                            )
                            // 2026-10-27：这 14dp 阴影**整个删掉**（原 `.shadowLg(...)`）。
                            // 上一轮改成"过渡期间不画"是错的诊断：`isTransitionActive` 在过渡
                            // **结束那一刻**才变 false ⇒ 观感变成"最后突然弹出一下阴影"。
                            // 用户要的是关掉，不是隐藏。⇒ 直接删。
                            .clip(RoundedCornerShape(16.dp))
                            // 2026-11-13：飞行层接管期间，这一笔槽底背景**也必须是透明**。
                            // Image 已经不组合了，但 background(barColor) 仍是一个白/黑圆角
                            // 矩形（浅色主题=白）；任何绕过 graphicsLayer(alpha=0) 的绘制都会
                            // 把它画出来 —— 用户截图里的"提前出现的白色背景卡片"就是它。
                            //
                            // 2026-11-14：位图未就绪/确认无封面时改用**列表同款调色板底色**
                            // （列表 CoverArt 用 coverPalette(paletteIndex)，见 Components.kt:1092）。
                            // 之前固定 barColor（浅色=纯白）⇒ 音乐库"橙粉底+M"进详情变"白底+M"
                            // （用户录屏 V1-2），冷加载期间还会先露一块白。真实位图的 Fit 留边
                            // 仍按 v1.5.0 拍板用固定黑/白。
                            .background(
                                when {
                                    overlay?.coverHidden == true -> Color.Transparent
                                    art == null -> bg
                                    else -> barColor
                                }
                            )
                            // 播放页跨窗口入口：回报屏幕矩形作为手写飞行层落点。
                            .onGloballyPositioned { coords ->
                                if (overlay != null) {
                                    val p = coords.positionInWindow()
                                    val loc = IntArray(2)
                                    rootView.getLocationOnScreen(loc)
                                    overlay.onCoverAnchor(
                                        androidx.compose.ui.geometry.Rect(
                                            loc[0] + p.x, loc[1] + p.y,
                                            loc[0] + p.x + coords.size.width,
                                            loc[1] + p.y + coords.size.height,
                                        )
                                    )
                                }
                                // A10 探针：详情封面的**布局位置**（root 坐标；滚出屏幕时为负）。
                                val b = coords.boundsInRoot()
                                com.shiyin.music.ui.AnimProbe.record(
                                    "detail:coverPos",
                                    mapOf("top" to b.top, "left" to b.left, "bottom" to b.bottom, "right" to b.right),
                                )
                            }
                    },
                    contentAlignment = Alignment.Center,
                ) {
                    // 2026-11-13：飞行层接管期间**不组合封面内容**，而不是只 alpha=0。
                    // alpha 只作用在元素自己这一层；任何绕过它的绘制路径（把元素提进
                    // SharedTransitionScope overlay、第二个宿主再画一遍）都会把封面再画
                    // 一次 —— 用户实测："预定位置提前渲染好的封面 + 飞行的封面"同屏两份。
                    // 留同尺寸占位 ⇒ 落点矩形照旧被量到，但内容在物理上不存在。
                    if (overlay?.coverHidden == true) {
                        // 故意不画
                    } else if (art != null) {
                        // 槽内贴合分支：非方形 → Fit（两侧露黑/白条）；近似方形 → Crop（原状）。
                        val fit = !CoverRatio.shouldCropInSquare(
                            CoverRatio.ratioOf(art.width, art.height)
                        )
                        androidx.compose.foundation.Image(
                            art, null,
                            modifier = Modifier.fillMaxSize(),
                            contentScale = if (fit)
                                androidx.compose.ui.layout.ContentScale.Fit
                            else androidx.compose.ui.layout.ContentScale.Crop,
                        )
                    } else if (artState.resolved) {
                        // 确认"这首确实没有封面"才画占位字母（任务 A：位图加载间隙绝不画白底）。
                        // 2026-11-16：与列表卡片/飞行体**同一份生成封面**——纯色底 + 专辑首字，
                        // 字号按覆盖宽度等比（0.36，与 CoverArt 的 fontSize 同一口径），
                        // 并删掉原来那张装饰圆：它只存在于详情页，导致同一张专辑三处三个样子。
                        Text(
                            first.initial,
                            fontFamily = Caprasimo,
                            style = body(
                                (screenWDp - 40f) * 0.75f * 0.36f,
                                FontWeight.Normal,
                                fg,
                            ).copy(fontFamily = Caprasimo),
                        )
                    }
                    // artState.resolved == false（还在加载）：留白（透明），绝不画白底占位。
                }
            }
        }
        // 12: album name — large bold.
        // v1.3.3b: 自适应字号——长名(如 "help ever hurt never")固定 30sp 会把单词
        // 丑陋地断在第二行开头。先按字符宽度估算一行放不放得下:放得下 30sp;放不下
        // 缩到能一行的字号(下限 20sp,再小失了标题气质);连 20sp 都要两行 → 允许
        // 两行、仍给 20sp。CJK≈1em/latin≈0.6em 估宽(与歌手页同法),0.92 安全系数。
        item {
            // 滚出视野被回收 = 同 id 元素不存在：清零锚点，退出只做整体淡出。
            androidx.compose.runtime.DisposableEffect(Unit) {
                onDispose {
                    overlay?.onTitleAnchor(com.shiyin.music.ui.TextAnchor(0f, 0f, 0f, 0f, 0f))
                }
            }
            val availWidthPx = with(androidx.compose.ui.platform.LocalDensity.current) {
                // LazyColumn 内容宽 = 屏宽 - 2*20dp(start/end padding)
                (androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp.dp - 40.dp).toPx()
            }
            val cjkCount = first.album.count { com.shiyin.music.data.normalize.CharUtil.isCjk(it.toString()) }
            val widthFactor = cjkCount * 1.0f + (first.album.length - cjkCount) * 0.62f
            val fitSize = (availWidthPx / widthFactor * 0.92f).let { px ->
                with(androidx.compose.ui.platform.LocalDensity.current) { px.toSp().value }
            }.coerceAtLeast(20f)
            val titleSize = if (fitSize >= 30f) 30f else fitSize.coerceAtLeast(20f)
            // v1.3.3b review#B4: 一律 maxLines=2——估宽(CJK 1em/latin 0.62em)偏小时,
            // 短名估得下 30sp 但实际渲染更宽,单行上限会末尾截字;两行上限对短名无
            // 副作用(仍一行),长名按需换行不截尾。
            // 2026-10-30：标题字体统一为 Figtree SemiBold（与首页卡片同字族同字重）。
            // 覆盖层里标题由独立文字飞行层承载，这里只负责测量锚点与飞行期间隐藏。
            // 2026-11：终态改用 maxLines=3（长名 2–3 行），并把**真实**行高与可用宽度
            // 一并交给飞行层做一次终态测量 —— 否则飞行体与真实标题的换行/行高不一致，
            // 落地交接会跳。
            val titleLineHeightSp = titleSize * 1.15f
            val lc = remember { intArrayOf(0) }
            val titleLayout = remember { arrayOfNulls<androidx.compose.ui.text.TextLayoutResult>(1) }
            val tBounds = remember { floatArrayOf(0f, 0f, 0f, 0f) }
            // 标题飞行的共享切分：有它时前缀由飞行体接管。
            // 2026-11-16：前缀的"隐藏"从"透明 SpanStyle"改为**画布裁剪**。透明 span 会把
            // 整串拆成两个 shaping run，跨 run 边界的推进量按整像素取整，尾部相对前缀整体
            // 偏 1px（交接帧实测 dx=-1，字形边缘差 213）。裁剪不产生第二套排版：真实标题
            // 永远是一份纯字符串，尾部位置与交接后逐像素一致；尾部淡入用 saveLayer alpha。
            val tf = overlay?.titleFly
            val prefixLenNow = tf?.prefixLen?.coerceIn(0, first.album.length) ?: 0
            val titleAlphaNow = if (overlay?.titleHidden == true && tf == null) 0f else 1f
            val tailClipMod = if (tf != null && prefixLenNow in 1 until first.album.length) Modifier
                .drawWithContent {
                    val lay = titleLayout[0]
                    if (lay == null) {
                        drawContent()
                        return@drawWithContent
                    }
                    val line = lay.getLineForOffset(prefixLenNow)
                    val bx = lay.getHorizontalPosition(prefixLenNow, usePrimaryDirection = true)
                    val lineTop = lay.getLineTop(line).toFloat()
                    val lineBottom = lay.getLineBottom(line).toFloat()
                    val w = size.width
                    val h = size.height
                    // 尾部区域 = 本行 [bx, w] + 本行以下整行。
                    val tailPath = androidx.compose.ui.graphics.Path().apply {
                        moveTo(bx, lineTop)
                        lineTo(w, lineTop)
                        lineTo(w, h)
                        lineTo(0f, h)
                        lineTo(0f, lineBottom)
                        lineTo(bx, lineBottom)
                        close()
                    }
                    val a = tf.tailAlpha.coerceIn(0f, 1f)
                    if (a < 1f) {
                        val paint = androidx.compose.ui.graphics.Paint().apply { alpha = a }
                        drawContext.canvas.saveLayer(
                            androidx.compose.ui.geometry.Rect(Offset.Zero, size),
                            paint,
                        )
                        clipPath(tailPath) {
                            this@drawWithContent.drawContent()
                        }
                        drawContext.canvas.restore()
                    } else {
                        clipPath(tailPath) {
                            this@drawWithContent.drawContent()
                        }
                    }
                }
            else Modifier
            val titleMod = if (overlay != null) Modifier
                .graphicsLayer {
                    alpha = titleAlphaNow
                    // A11：真实标题的终态参数（每帧记录，alpha 变化不依赖布局回调）。
                    if (com.shiyin.music.ui.AnimProbe.enabled) {
                        com.shiyin.music.ui.AnimProbe.record(
                            "detail:title",
                            mapOf(
                                "fontSizeSp" to titleSize,
                                "lineHeightSp" to titleLineHeightSp,
                                "lineCount" to lc[0].toFloat(),
                                "alpha" to alpha,
                                "x" to tBounds[0], "y" to tBounds[1],
                                "w" to tBounds[2], "h" to tBounds[3],
                                "prefixLen" to prefixLenNow.toFloat(),
                            ),
                        )
                    }
                }
                .onGloballyPositioned { coords ->
                    val b = coords.boundsInRoot()
                    tBounds[0] = b.left; tBounds[1] = b.top; tBounds[2] = b.width; tBounds[3] = b.height
                    overlay.onTitleAnchor(
                        com.shiyin.music.ui.TextAnchor(
                            b.left, b.top, b.width, b.height, titleSize,
                            lineHeightSp = titleLineHeightSp,
                            maxLines = 3,
                            availWidthPx = availWidthPx,
                        )
                    )
                }
            else Modifier
            Text(
                androidx.compose.ui.text.AnnotatedString(first.album),
                style = body(titleSize, FontWeight.SemiBold, c.text)
                    .copy(lineHeight = titleLineHeightSp.sp),
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
                modifier = titleMod.then(tailClipMod),
                onTextLayout = {
                    lc[0] = it.lineCount
                    titleLayout[0] = it
                },
            )
        }
        // 12: artist name — clickable (7-C). Use goArtistOf so multi-artist
        // album strings (e.g. "A & B") open the collaborator picker instead of
        // navigating to a non-existent single-artist page.
        // v1.3.5: 歌手名与日期左对齐成一条线(此前日期居中、与专辑名/歌手名错位,
        // "没对齐很乱");LazyColumn 内容本身左对齐,去掉居中即齐。
        // v1.3.6: 日期行不再紧贴歌手名——下移 10dp,落在歌手名与播放按钮行的中间
        // 呼吸位(定调"挨得太紧,往下一点才协调")。
        item {
            // 歌手行被滚出视野回收 = 同 id 元素不存在：退出不飞，清零锚点。
            androidx.compose.runtime.DisposableEffect(Unit) {
                onDispose {
                    overlay?.onArtistAnchor(com.shiyin.music.ui.TextAnchor(0f, 0f, 0f, 0f, 0f))
                }
            }
            Column {
                // 2026-10-28：**不能再用 `first.artist`** —— 那是「第 1 首曲目的原始作者串」，
                // 里面带着 feat 客串。用户实测专辑「趣味小常识」：第 1 首是
                // 「发不了了 (feat. Ijapa)」，作者串就是「九维, Ijapa」，于是**只客串一首**的
                // Ijapa 被显示成了整张专辑的主要贡献者。用户原话：
                // 「明明 ijapa 只参与一首歌，也被识别为专辑的主要贡献者了，这是错误的」。
                // 改用在**每首曲目上都出现**的作者，判据见 ArtistRole.albumArtists。
                // 2026-10-28：走**唯一的归属入口** vm.albumArtistLabel（手动覆盖优先，
                // 否则只认每首都出现的作者）。与音乐库/歌手页/首页同一判据，不再各算各的。
                val albumArtistLabel = remember(tracks, vm.albumInfoOverrides) {
                    vm.albumArtistLabel(tracks)
                }
                // 歌手名的尾部层通道（与标题同一套规格）：有它时"隐藏"只作用在前缀上，
                // 真实歌手名继续画尾部，尾部位置全程由真实排版决定。
                val artistStr = albumArtistLabel.ifBlank { first.artist }
                val af = overlay?.artistFly
                val artistPrefixLenNow = af?.prefixLen?.coerceIn(0, artistStr.length) ?: 0
                val artistAlphaNow = if (overlay?.artistHidden == true && af == null) 0f else 1f
                // 2026-10-30：歌手名字重统一为 Medium（500），两端同字族；
                // 颜色由共享进度从列表灰插值到详情棕。
                val artistColor = if (overlay != null)
                    androidx.compose.ui.graphics.lerp(c.n600, c.a700, vm.detailArtistColorProgress)
                else c.a700
                val artistAvailWidth = with(androidx.compose.ui.platform.LocalDensity.current) {
                    (androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp.dp - 40.dp).toPx()
                }
                val artistLc = remember { intArrayOf(0) }
                val artistLayout = remember { arrayOfNulls<androidx.compose.ui.text.TextLayoutResult>(1) }
                val artistBounds = remember { floatArrayOf(0f, 0f, 0f, 0f) }
                val artistShared = if (overlay != null) Modifier
                    .graphicsLayer {
                        alpha = artistAlphaNow
                        if (com.shiyin.music.ui.AnimProbe.enabled) {
                            com.shiyin.music.ui.AnimProbe.record(
                                "detail:artist",
                                mapOf(
                                    "fontSizeSp" to 16f,
                                    "lineHeightSp" to -1f,
                                    "lineCount" to artistLc[0].toFloat(),
                                    "alpha" to alpha,
                                    "x" to artistBounds[0], "y" to artistBounds[1],
                                    "w" to artistBounds[2], "h" to artistBounds[3],
                                    "prefixLen" to artistPrefixLenNow.toFloat(),
                                    // 2026-11-16 多创作者返回：飞行期间这一行是否被省略号截断。
                                    "ell" to (if (artistLayout[0]?.isLineEllipsized(0) == true) 1f else 0f),
                                    // A4：盯"返回交接时的颜色与可见性"（飞行字终态色必须 == 这里的稳态色）
                                    "cr" to (artistColor.red * 255f),
                                    "cg" to (artistColor.green * 255f),
                                    "cb" to (artistColor.blue * 255f),
                                    "cp" to vm.detailArtistColorProgress,
                                ),
                            )
                        }
                    }
                    .onGloballyPositioned { coords ->
                        val b = coords.boundsInRoot()
                        artistBounds[0] = b.left; artistBounds[1] = b.top
                        artistBounds[2] = b.width; artistBounds[3] = b.height
                        overlay.onArtistAnchor(
                            com.shiyin.music.ui.TextAnchor(
                                b.left, b.top, b.width, b.height, 16f,
                                lineHeightSp = null,
                                maxLines = 1,
                                availWidthPx = artistAvailWidth,
                            )
                        )
                    }
                else Modifier
                // E12：专辑页 → 歌手页，歌手名由统一飞行层的 **title 飞行体**飞过去
                // （歌手页的落点是写真左下角的大字）。源锚点按固定 key 归档：进、退两个
                // 方向读同一份；专辑页作为底层留在返回栈里，名字因此能飞回原位。
                // 只登记单一专辑歌手——多歌手会弹选择器，没有唯一的飞行目标。
                // **不要**在 dispose 时清掉它：E12 的点击一发生，专辑页就被移到返回栈
                // 底层并卸载，清理会把刚登记好的起点锚点一起带走（实测飞行体 0 样本、
                // 名字根本不起飞）。锚点按 flightKey 常驻，重新布局时会被覆写。
                val albumSingleArtist = remember(tracks) { vm.albumArtistSet(tracks).singleOrNull() }
                val artistFlightKey = albumSingleArtist?.let { "album-artist-$it" }
                // 2026-11-15：歌手名飞行锚点改成「实体+角色」登记 —— 多创作者专辑每一位
                // 名字各有一条锚点（artist|<名>|album），点谁飞谁；进入/退出读同一对锚点。
                val albumArtistNames = remember(tracks, artistStr) {
                    vm.albumArtistSet(tracks).filter { it.isNotBlank() }
                        .ifEmpty { listOf(artistStr) }
                }
                val artistNodeBounds = remember { floatArrayOf(0f, 0f, 0f, 0f) }
                // 专辑页离开组合 ⇒ 注销本页登记的歌手名锚点。按**实例**判定归属：
                // 返回交接时"底层实例 + 前台实例"并存一瞬，旧实例后走不能删掉新实例
                // 刚登记的锚点（引用计数版本实测会把播放页→歌手页的专辑锚点删没）。
                // owner 与 DisposableEffect 都只绑实例生命周期：若跟着名字列表重建，
                // 名字一变就会"先注销、但布局没重跑 ⇒ 锚点永远回不来"（实测 PEA 红）。
                val anchorOwner = remember { Any() }
                val latestArtistNames = androidx.compose.runtime.rememberUpdatedState(albumArtistNames)
                androidx.compose.runtime.DisposableEffect(Unit) {
                    onDispose {
                        latestArtistNames.value.forEach {
                            vm.dropArtistNameAnchor(it, com.shiyin.music.ui.ArtistRole.Album, anchorOwner)
                        }
                    }
                }
                val artistNamesReg = object {
                    fun run() {
                        val tl = artistLayout[0] ?: return
                        if (artistNodeBounds[2] <= 0f || tl.lineCount <= 0) return
                        val visibleEnd = tl.getLineEnd(tl.lineCount - 1, visibleEnd = true)
                        var cursor = 0
                        for (n in albumArtistNames) {
                            val i = artistStr.indexOf(n, cursor)
                            if (i < 0) continue
                            cursor = i + n.length
                            // 被省略号截掉的名字没有稳定落点 ⇒ 不登记（无锚点 = 不飞）。
                            if (cursor > visibleEnd) continue
                            val bf = tl.getBoundingBox(i)
                            val bl = tl.getBoundingBox(cursor - 1)
                            val l = artistNodeBounds[0] + minOf(bf.left, bl.left)
                            val t = artistNodeBounds[1] + minOf(bf.top, bl.top)
                            val r = artistNodeBounds[0] + maxOf(bf.right, bl.right)
                            val btm = artistNodeBounds[1] + maxOf(bf.bottom, bl.bottom)
                            val anchor = com.shiyin.music.ui.ArtistNameAnchor(
                                rect = androidx.compose.ui.geometry.Rect(l, t, r, btm),
                                fontSizeSp = 16f,
                                color = c.a700,
                                weight = androidx.compose.ui.text.font.FontWeight.Medium,
                                lineHeightSp = null,
                                maxLines = 1,
                                availWidthPx = artistAvailWidth,
                                // 2026-11-17：这一端真实样式（body = Figtree Medium）。
                                style = artistLayout[0]?.layoutInput?.style,
                            )
                            vm.putArtistNameAnchor(
                                n, com.shiyin.music.ui.ArtistRole.Album, anchor, anchorOwner,
                            )
                        }
                    }
                }
                val artistSrcAnchor = Modifier.onGloballyPositioned { coords ->
                    val b = coords.boundsInRoot()
                    artistNodeBounds[0] = b.left; artistNodeBounds[1] = b.top
                    artistNodeBounds[2] = b.width; artistNodeBounds[3] = b.height
                    artistNamesReg.run()
                    val fk = artistFlightKey ?: return@onGloballyPositioned
                    val a = com.shiyin.music.ui.TextAnchor(b.left, b.top, b.width, b.height, 16f)
                    if (vm.srcTitleAnchors[fk] != a) vm.srcTitleAnchors[fk] = a
                }
                // 2026-11-07：点击必须与**显示**同源。原来走 goArtistOf(first.id)，
                // 那是第 1 首曲目的原始作者串（「九维, Ijapa」），于是只客串一首的
                // Ijapa 也被列进选择器 —— 头部显示明明只有「九维」。
                val artistClick = if (artistAlphaNow == 0f || albumArtistNames.size > 1) Modifier
                    else Modifier.clickable { vm.goAlbumArtistOfName(key, albumArtistNames.first()) }
                // 多创作者：头部每一位名字都可点，按点击位置命中那一位。
                // 旧行为是整串点开弹选择器；用户 2026-11-15 拍板：点哪位就直接进哪位。
                val artistTapMulti = if (albumArtistNames.size > 1 && artistAlphaNow != 0f)
                    Modifier.pointerInput(artistStr, albumArtistNames) {
                        detectTapGestures { pos ->
                            val tl = artistLayout[0] ?: return@detectTapGestures
                            val off = tl.getOffsetForPosition(pos)
                            var cur = 0
                            for (n in albumArtistNames) {
                                val i = artistStr.indexOf(n, cur)
                                if (i < 0) continue
                                cur = i + n.length
                                if (off in i until cur) {
                                    vm.goAlbumArtistOfName(key, n)
                                    return@detectTapGestures
                                }
                            }
                        }
                    }
                else Modifier
                // 歌手名正在飞（home 卡片）：不能套 Staggered 的位移，否则
                // onGloballyPositioned 的终点锚点会跟着 22dp 上浮动画漂移。
                // 2026-11-15：多创作者专辑返回时，只把**正在飞的那一位**画成透明，
                // 同页其他名字保持原样（整行隐藏会让未飞的名字在落地帧突然弹出）。
                val artistMaskRange = remember(artistStr, overlay?.artistMaskName) {
                    val mn = overlay?.artistMaskName ?: return@remember null
                    if (mn.isBlank()) return@remember null
                    val i = artistStr.indexOf(mn)
                    if (i >= 0) i until (i + mn.length) else null
                }
                val artistLabelString = remember(
                    artistStr, af, artistPrefixLenNow, artistColor, artistMaskRange,
                ) {
                    androidx.compose.ui.text.AnnotatedString.Builder(artistStr).apply {
                        if (af != null) {
                            if (artistPrefixLenNow > 0) {
                                addStyle(
                                    androidx.compose.ui.text.SpanStyle(
                                        color = androidx.compose.ui.graphics.Color.Transparent,
                                    ),
                                    0, artistPrefixLenNow,
                                )
                            }
                            addStyle(
                                androidx.compose.ui.text.SpanStyle(
                                    color = artistColor.copy(alpha = af.tailAlpha),
                                ),
                                artistPrefixLenNow, artistStr.length,
                            )
                        }
                        artistMaskRange?.let { r ->
                            addStyle(
                                androidx.compose.ui.text.SpanStyle(
                                    color = androidx.compose.ui.graphics.Color.Transparent,
                                ),
                                r.first, r.last + 1,
                            )
                        }
                    }.toAnnotatedString()
                }
                val artistLabel: @Composable () -> Unit = {
                    Text(
                        artistLabelString,
                        style = body(16f, FontWeight.Medium, artistColor),
                        modifier = artistShared.then(artistClick).then(artistTapMulti).then(artistSrcAnchor),
                        maxLines = 1,
                        // 飞行期间只把这行画成 Clip：带透明 span 时 Ellipsis 会把整行截出
                        // 一个"…"（实测 w 274→272、ell=1，落地那帧省略号消失 = 未飞的名字
                        // 尾部弹出）。Clip 不改变行宽，也不产生省略号。
                        overflow = if (artistMaskRange != null) TextOverflow.Clip else TextOverflow.Ellipsis,
                        onTextLayout = {
                            artistLc[0] = it.lineCount
                            artistLayout[0] = it
                            if (com.shiyin.music.ui.AnimProbe.enabled) {
                                // 多创作者返回取证：这一行是否被省略号截断、约束多宽、几个字符、
                                // 有几个 span（透明区间）。"ell=1 且 spans>0" = 透明 span 触发了
                                // Ellipsis，"未飞的名字"会在落地帧多出尾部字符。
                                com.shiyin.music.ui.AnimProbe.record(
                                    "detail:artistLayout",
                                    mapOf(
                                        "maxW" to it.layoutInput.constraints.maxWidth.toFloat(),
                                        "ell" to (if (it.isLineEllipsized(0)) 1f else 0f),
                                        "w" to it.size.width.toFloat(),
                                        "n" to it.layoutInput.text.length.toFloat(),
                                        "spans" to artistLabelString.spanStyles.size.toFloat(),
                                        "s0" to (artistLabelString.spanStyles.firstOrNull()?.start?.toFloat() ?: -1f),
                                        "e0" to (artistLabelString.spanStyles.firstOrNull()?.end?.toFloat() ?: -1f),
                                        "a0" to (artistLabelString.spanStyles.firstOrNull()?.item?.color?.alpha ?: -1f),
                                    ),
                                )
                            }
                            artistNamesReg.run()
                        },
                    )
                }
                if (overlay != null && !overlay.artistFlies) {
                    Staggered(overlay.phase, index = 1, total = staggerTotal, enabled = true) {
                        artistLabel()
                    }
                } else {
                    artistLabel()
                }
                // 同步读 albumDateCache(VM init 全量加载,albumDateRevision 订阅刷新)。
                vm.albumDateRevision
                val releaseDate = vm.albumDateOf(first.albumId)
                // v1.3.6f: 类型前缀跟真实分类走(EP/单曲不再误标"专辑")——分类用
                // 曲目数启发式 + 手动类型覆盖(album_info_override.type,与歌手页
                // 专辑栏同一来源),合辑显示"合集"。
                val typeOverride = first.albumId.takeIf { it > 0 }?.let { vm.albumInfoOverrides[it]?.type }?.takeIf { it.isNotBlank() }
                val typeLabel = categoryLabel(classifyAlbum(tracks, typeOverride))
                if (releaseDate.isNotBlank()) {
                    Staggered(overlay?.phase, index = 2, total = staggerTotal, enabled = overlay != null) {
                        Text(
                            "$typeLabel · ${releaseDate.take(10)}",
                            style = body(12f, FontWeight.Normal, c.n600),
                            modifier = Modifier.padding(top = 10.dp),
                        )
                    }
                }
            }
        }
        // 6: action buttons — Play album + ⋮ entry to the menu (drag-sort,
        // text-sort, edit-info, change-cover). In edit mode the ⋮ hides and
        // the row shows 完成 / 恢复曲目号排序 instead. In batchMove mode
        // shows 取消 / 迁移到专辑 instead.
        item {
            Staggered(overlay?.phase, index = 3, total = staggerTotal, enabled = overlay != null) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                if (vm.batchMoveMode) {
                    PillButton(
                        "取消",
                        onClick = { vm.batchMoveMode = false; vm.batchMoveSelected = emptySet() },
                        bg = null, textColor = c.text, borderColor = c.divider,
                    )
                    PillButton(
                        "迁移到专辑",
                        onClick = { if (vm.batchMoveSelected.isNotEmpty()) vm.albumBatchMoveSheet = true },
                        bg = if (vm.batchMoveSelected.isNotEmpty()) c.accent else c.n400,
                        textColor = Color.White,
                    )
                } else if (vm.albumEdit) {
                    PillButton(
                        "完成",
                        onClick = { vm.albumEdit = false; vm.clearAlbumEditSnapshot() },
                        bg = null, textColor = c.text, borderColor = c.divider,
                    )
                    PillButton(
                        "恢复曲目号排序",
                        onClick = { vm.resetAlbumOrder(key) },
                        bg = null, textColor = c.a700, fontSize = 13f, padH = 14.dp,
                    )
                } else {
                    PillButton("播放", onClick = { vm.playAlbum(key) }, icon = Lucide.Play)
                    Box(
                        Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(c.surface)
                            .clickable { vm.albumMenuOpen = true },
                        contentAlignment = Alignment.Center,
                    ) { OIcon(Lucide.MoreVertical, 18.dp, c.text) }
                }
            }
            }
        }
        // ── v22: 拆分专辑 —— 顶部「完整专辑」入口（不带序号）───────────────────
        // 需求三的最终呈现形态：顶部用封面/LOGO 位代表整张专辑，而不是某首拆分单曲的
        // 序号占位；点它从文件开头完整播到结尾，不受任何拆分区间限制，计「专辑被播放
        // 一次」（kind='album'），绝不产生任何单曲事件。
        // v22 修补(实测反馈⑦): 左侧加唱片图标与下方歌曲序号对齐(原来封面图与序号
        // 列不对齐,看起来不整齐);删去副标题"完整版 · XX 首"。
        // 草稿态（有曲目还没定时间点）：给一条可点的提示条。未完成的曲目不显示在
        // 下方列表里，避免出现时长未知的幽灵行。
        if (vm.albumIsSplit(key) && vm.albumSplitIsDraft(key)) {
            item {
                val src = vm.splitSourceOfAlbum(key)
                Staggered(overlay?.phase, index = 4, total = staggerTotal, enabled = overlay != null) {
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                        .background(c.surface)
                        .clickable { if (src != null) vm.openSplitEditor(src) }
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    OIcon(Lucide.Info, 15.dp, c.a700)
                    Text(
                        "拆分未完成 · 继续编辑",
                        style = body(12.5f, FontWeight.Medium, c.a700),
                        modifier = Modifier.weight(1f),
                    )
                    OIcon(Lucide.ChevronRight, 15.dp, c.n500)
                }
                }
            }
        }
        itemsIndexed(tracks, key = { _, t -> t.id }) { i, t ->
            Staggered(overlay?.phase, index = 5 + i, total = staggerTotal, enabled = overlay != null) {
            if (vm.batchMoveMode) {
                // v5.2 #79: 批量迁移模式——左侧勾选框
                NumberedTrackRow(
                    vm = vm,
                    track = t,
                    idx = i + 1,
                    sub = t.artist,
                    onClick = { vm.toggleBatchMoveSelected(t.id) },
                    highlighted = vm.hlId == t.id,
                    showMenu = false,
                    checkboxSelected = t.id in vm.batchMoveSelected,
                )
            } else if (vm.albumEdit) {
                ReorderableItem(
                    state = reorderState,
                    key = t.id,
                ) {
                    NumberedTrackRow(
                        vm = vm,
                        track = t,
                        idx = i + 1,
                        sub = t.artist,
                        onClick = { vm.playAlbum(key, t.id) },
                        highlighted = vm.hlId == t.id,
                        showMenu = false,
                        reorderScope = this,
                        editControls = {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    Modifier.size(36.dp).longPressDraggableHandle()
                                        .clip(CircleShape).background(c.surface),
                                    contentAlignment = Alignment.Center,
                                ) { OIcon(Lucide.GripLines, 18.dp, c.n500) }
                            }
                        },
                    )
                }
            } else {
                NumberedTrackRow(
                    vm = vm,
                    track = t,
                    idx = i + 1,
                    sub = t.artist,
                    onClick = { vm.playAlbum(key, t.id) },
                    highlighted = vm.hlId == t.id,
                    showMenu = true,
                    coverScope = trackCoverScope,
                )
            }
            }
        }
        // ── v1.3.10 需求 A22:移除「完整专辑（整轨）」入口 ────────────────────
        // 真机实测:分轨之后这条整轨行在歌曲列表下方**显示错乱**,而且"未分轨版本
        // (整轨)"与分轨后的单曲在体验上并没有区别 → 决定**暂时不显示整轨入口**。
        // 原来的实现(v23 方案C:分节细线 + 眉题 + 缩进对齐)整段删除;
        // 专门的 SplitSectionDivider 也随之成为死代码,一并删掉。
        // 注意:整轨曲目本身**没有被删除**——它仍在 libById 里、专辑页的"播放整轨"
        // 能力(菜单里的整轨拆分为单曲等)也不受影响,只是不再单独列出一行。
        // 5: footer summary — "X 首 · XX 分钟" (left-aligned)
        item {
            Staggered(overlay?.phase, index = 6 + tracks.size, total = staggerTotal, enabled = overlay != null) {
                Text(
                    "${tracks.size} 首 · $totalMin 分钟",
                    style = body(12f, FontWeight.Normal, c.n600),
                    modifier = Modifier.fillMaxWidth(),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Start,
                )
            }
        }
    }
    // 顶栏返回键浮层：滚动时固定，内容从它下方经过。
    Box(
        Modifier
            .align(Alignment.TopStart)
            .statusBarsPadding()
            .padding(start = 20.dp, top = 10.dp)
            .graphicsLayer { alpha = overlay.contentAlphaDraw() }
            .then(
                if (overlay != null && !overlay.noSourceExit)
                    with(sharedScope) {
                        Modifier.renderInSharedTransitionScopeOverlay(
                            zIndexInOverlay = 10f,
                            // 播放页/歌词本盖上来时不能留在共享 overlay：那层在播放页之上，
                            // 会把详情页返回键钉在播放页/歌词本上（真机反馈的按钮叠层）。
                            renderInOverlay = { !vm.playerOpen && !vm.tabSwitching },
                        )
                    }
                else Modifier
            )
    ) {
        Staggered(
            overlay?.phase, index = 0, total = staggerTotal, enabled = overlay != null,
            // 返回键：退出时不参与反向错开、且更快淡出（用户："左上角返回键消失得不够快，
            // 有点拖沓"）。它是 index 0，反向错开下延迟最长、成了最后一个走的。
            exitDelayF = 0f, exitDurF = 0.18f,
        ) {
            // P7：非活动底层可显示返回键，但页面输入仍由前台转场拦截。
            if (overlay?.controlsVisible != false) {
            // 提升返回（歌手页 → 专辑 → 返回）时 phase=Idle，Staggered 不跑；
            // 这一层必须在**注册之内**（Staggered 的内容），alpha 才会作用到 overlay 像素。
            Box(Modifier.graphicsLayer {
                alpha = overlay.backAlphaDraw()
                if (com.shiyin.music.ui.AnimProbe.enabled) {
                    com.shiyin.music.ui.AnimProbe.record("album:back", mapOf("alpha" to alpha))
                }
            }) {
            BackButton {
                if (overlay != null) {
                    overlay.onBack()
                } else {
                    if (vm.albumEdit) vm.restoreAlbumOrderIfUncommitted(key)
                    vm.albumKey = null; vm.albumEdit = false
                    if (!vm.restoreTabIfDrillFullyClosed() && vm.artistKey == null) vm.clearArtistUiState()
                }
            }
            }
            }
        }
    }
    // M4 注入：飞行期间在**详情层根部**（不是封面 Box 里）多画一块封面色的方块 → 屏上
    // 同时存在两"张"封面，应被 A6（同一封面每帧可见色块数 ≤1）抓到。颜色由测试经
    // AnimProbe.injectColor 传入，应用代码不知道夹具颜色。
    // 2026-11-05：此前挂在封面 Box 内部，M4 用例必卡死；改为详情层独立 overlay Box。
    if (com.shiyin.music.ui.AnimProbe.has(com.shiyin.music.ui.AnimProbe.INJ_DOUBLE_COVER) &&
        com.shiyin.music.ui.AnimProbe.injectColor != 0 &&
        overlay != null && overlay.phase != com.shiyin.music.ui.OverlayPhase.Idle
    ) {
        Box(
            Modifier
                .align(Alignment.BottomStart)
                .padding(start = 12.dp, bottom = 120.dp)
                .size(120.dp)
                .background(androidx.compose.ui.graphics.Color(com.shiyin.music.ui.AnimProbe.injectColor))
        )
    }
    }

    // ── 7-D: 文本排序对话框 ────────────────────────────────────────────────
    if (vm.albumEditText) {
        var txt by androidx.compose.runtime.remember(key) { mutableStateOf("") }
        // v1.2.0: 默认显示当前歌曲按序号排列(1.歌名 2.歌名…),作只读提示;复制键方便拷给 AI 排序后粘回。
        val currentList = vm.albumOrder(key).mapIndexed { i, t -> "${i + 1}.${t.title}" }.joinToString("\n")
        val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { vm.albumEditText = false },
            containerColor = c.surface,
            title = { Text("输入排序文本", style = body(15f, FontWeight.ExtraBold, c.text)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        "每行一首，例如「1. 歌名A」「2 歌名B」。未列出歌曲自动追加到末尾。",
                        style = body(12f, FontWeight.Normal, c.n600),
                    )
                    androidx.compose.material3.OutlinedTextField(
                        value = txt,
                        onValueChange = { txt = it },
                        modifier = Modifier.fillMaxWidth().height(220.dp).verticalScroll(rememberScrollState()),
                        placeholder = {
                            Text(currentList, style = body(13f, FontWeight.Normal, c.n500), modifier = Modifier.fillMaxWidth())
                        },
                        textStyle = body(13f, FontWeight.Normal, c.text),
                        colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
                            focusedTextColor = c.text, unfocusedTextColor = c.text,
                            cursorColor = c.accent, focusedBorderColor = c.accent, unfocusedBorderColor = c.n400,
                        ),
                    )
                }
            },
            confirmButton = {
                DialogActionsRow(
                    listOf(
                        DialogAction("复制") {
                            clipboard.setText(androidx.compose.ui.text.AnnotatedString(currentList))
                            vm.showToast("已复制当前列表，可粘贴给 AI 再返回排序", null)
                        },
                        DialogAction("取消") { vm.albumEditText = false },
                        DialogAction("应用", emphasized = true) {
                            vm.applyAlbumOrderText(key, txt)
                            // v4.5: 全匹配成功 → apply 已落库，关框；有未匹配被暂存 → 关框
                            // 会让“取消返回修改”回不去文本，所以留框等确认窗决断。
                            if (vm.pendingOrder == null) vm.albumEditText = false
                        },
                    )
                )
            },
        )
    }

    // ── 7-D: 未匹配歌名确认（v4.5）────────────────────────────────────────
    // 仅当文本排序 applyAlbumOrderText 暂存了待确认顺序时显示(pendingSource="text")。
    // v1.3.3: Agent 写回(pendingSource="agent")的确认窗移到 AppRoot 全局层——本组合
    // 在 Agent 页打开时不在组合树里,Agent 场景的确认走全局窗。
    val pending = vm.pendingOrder
    if (pending != null && vm.pendingSource == "text") {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { vm.cancelPendingOrder() },
            containerColor = c.surface,
            title = { Text("部分歌名未能匹配", style = body(15f, FontWeight.ExtraBold, c.text)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "以下歌名未匹配到本专辑曲目：",
                        style = body(12.5f, FontWeight.Normal, c.text),
                    )
                    Text(
                        pending.second.joinToString("，"),
                        style = body(12.5f, FontWeight.Medium, c.a700),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Text(
                        "应用后这些行将被跳过，其余已识别曲目仍按你输入的顺序排列，未列出的曲目自动追加到末尾。",
                        style = body(12f, FontWeight.Normal, c.n600),
                    )
                }
            },
            confirmButton = {
                DialogActionsRow(
                    listOf(
                        DialogAction("取消返回修改") {
                            // 丢弃预览；保留 albumEditText=true 让用户继续改文本。
                            vm.cancelPendingOrder()
                        },
                        DialogAction("应用已识别部分", emphasized = true) {
                            vm.commitPendingOrder()
                            vm.albumEditText = false
                        },
                    )
                )
            },
        )
    }
}

@Composable
private fun Staggered(
    phase: com.shiyin.music.ui.OverlayPhase?,
    index: Int,
    total: Int,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    // 歌手页退出时写真要飞 1d；内容提前 0.3d 淡完会只剩一张写真在空页上。
    // 歌手页传 0.75，其余页面沿用定稿的 0.3。
    exitDurF: Float = Motion.ExitStaggerDurF,
    // 退出错开延迟系数：1 = 定稿的"越靠前越晚退"反向错开；
    // 0 = 不延迟、立刻开始退 —— 顶部返回键这类控制层要马上让位（用户："返回键消失得
    // 不够快，有点拖沓"：它是 index 0，反向错开下延迟最长，成了最后一个走的）。
    exitDelayF: Float = 1f,
    content: @Composable () -> Unit,
) {
    // 静止态直接渲染：错开动画层在 Idle 时若沿用入场 Animatable，元素被移出再
    // 组合（如切页后控制层恢复）会继承 0 alpha，表现为"按钮存在但看不见"。
    if (!enabled || phase == null || phase == com.shiyin.music.ui.OverlayPhase.Idle) {
        Box(modifier.graphicsLayer {
            com.shiyin.music.ui.AnimProbe.record(
                "detail:#$index",
                mapOf("alpha" to 1f, "rise" to 0f),
            )
        }) { content() }
        return
    }
    val d = Motion.FlightMs
    // 退出相位里**新组合出来**的元素必须以"可见"为起点：原先的初值是"非 Idle 就是入场起点
    // 的 0 / 22dp"，于是退出开始时重建的那批元素从 alpha=0 起步，整段退出都看不见
    // （实测 detail:#0 退出段 f60..f83 全程 alpha=0.00，只有 rise 在动），观感就是
    // "进入有上浮、退出直接消失"。进入相位不受影响，仍以 0 / 22dp 起步。
    val startVisible = phase == null || phase == com.shiyin.music.ui.OverlayPhase.Idle ||
        phase == com.shiyin.music.ui.OverlayPhase.Exiting
    val alpha = remember { androidx.compose.animation.core.Animatable(if (startVisible) 1f else 0f) }
    val rise = remember { androidx.compose.animation.core.Animatable(if (startVisible) 0f else Motion.EnterRiseDp.toFloat()) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    androidx.compose.runtime.LaunchedEffect(phase) {
        // 任务书 §1「时钟一致性」：原来用 `delay()` + `scope.launch` 排程。`delay` 走的是
        // 真实时间（主 looper），在 `mainClock.autoAdvance=false` 下**不会前进**，逐帧检测
        // 读到的时序与真机不是一回事。改成 `tween(delayMillis=)`：延迟和时长都由同一个
        // Compose 动画时钟驱动，真机行为不变（仍是"先等 delayMs 再播 dur"）。
        when (phase) {
            com.shiyin.music.ui.OverlayPhase.Entering -> {
                // M3 注入：详情元素从第 0 帧就 alpha=1（应被 A3 抓到）。
                val early = com.shiyin.music.ui.AnimProbe.has(com.shiyin.music.ui.AnimProbe.INJ_DETAIL_ALPHA_EARLY)
                val delayMs = (d * Motion.EnterStaggerStartF).toLong() + index * Motion.StaggerMs
                val dur = (d * Motion.EnterStaggerDurF).toInt()
                alpha.snapTo(if (early) 1f else 0f)
                rise.snapTo(Motion.EnterRiseDp.toFloat())
                scope.launch {
                    alpha.animateTo(
                        1f,
                        tween(dur, delayMillis = if (early) 0 else delayMs.toInt(), easing = Motion.Standard),
                    )
                }
                scope.launch {
                    rise.animateTo(
                        0f,
                        tween(dur, delayMillis = if (early) 0 else delayMs.toInt(), easing = Motion.Standard),
                    )
                }
            }
            com.shiyin.music.ui.OverlayPhase.Exiting -> {
                val rev = (total - 1 - index).coerceAtLeast(0) *
                    Motion.ExitStaggerGapMs * exitDelayF
                val dur = (d * exitDurF).toInt()
                scope.launch {
                    alpha.animateTo(0f, tween(dur, delayMillis = rev.toInt(), easing = Motion.EmphasizedAccelerate))
                }
                scope.launch {
                    rise.animateTo(
                        Motion.ExitSinkDp.toFloat(),
                        tween(dur, delayMillis = rev.toInt(), easing = Motion.EmphasizedAccelerate),
                    )
                }
            }
            com.shiyin.music.ui.OverlayPhase.Idle -> Unit
        }
    }
    Box(
        modifier.graphicsLayer {
            // 探针记录点就在驱动这一帧绘制的两个状态上（alpha/rise），不是另算一份。
            com.shiyin.music.ui.AnimProbe.record(
                "detail:#$index",
                mapOf("alpha" to alpha.value, "rise" to rise.value),
            )
            this.alpha = alpha.value
            translationY = rise.value.dp.toPx()
        }
    ) { content() }
}

/** 精确时长/缓动的列表滚动（LazyListState 没有公开的 animateScrollBy 指定动画版）。 */
private suspend fun animateScrollByMs(
    state: androidx.compose.foundation.lazy.LazyListState,
    delta: Float,
    durationMs: Int,
    easing: androidx.compose.animation.core.Easing,
) {
    if (kotlin.math.abs(delta) < 0.5f) return
    var prev = 0L
    androidx.compose.runtime.withFrameNanos { prev = it }
    var elapsed = 0f
    var last = 0f
    while (elapsed < durationMs) {
        androidx.compose.runtime.withFrameNanos { now ->
            elapsed += (now - prev) / 1_000_000f
            prev = now
        }
        val t = (elapsed / durationMs).coerceIn(0f, 1f)
        val p = easing.transform(t)
        state.scrollBy(delta * (p - last))
        last = p
    }
}

@Composable
private fun NumberedTrackRow(
    vm: MainViewModel,
    track: Track,
    idx: Int,
    sub: String,
    onClick: () -> Unit,
    highlighted: Boolean = false,
    showMenu: Boolean = false,
    showCover: Boolean = false,
    reorderScope: ReorderableCollectionItemScope? = null,
    editControls: (@Composable ReorderableCollectionItemScope.() -> Unit)? = null,
    checkboxSelected: Boolean? = null,
    coverScope: com.shiyin.music.ui.components.ArtCache.CoverScope = com.shiyin.music.ui.components.ArtCache.CoverScope.AUTO,
) {
    val c = LocalOrganic.current
    val isCur = track.id == vm.player.currentId
    // v5.2 隐藏曲:行变灰(透明度降到 0.45),标题颜色也压暗,让人一眼看出
    // 这是被跳过的曲。但行还在、能点,单曲点击照常播(因为需求方明确点了)。
    val hidden = vm.isHidden(track.id)
    // v5.2 隐藏曲:当前正在播的那首要保持满亮(跟 TrackRow 一致),只灰掉没在
    // 播的 hidden 曲。否则正在播的隐藏曲在专辑页会比 songs 列表里暗一截。
    val rowAlpha = if (hidden && !isCur) 0.45f else 1f
    // §8：定位脉冲 = 橙色背景 0→30%→0，1000ms（0→0.5 上升、0.5→1 回落）。
    val pulse = androidx.compose.runtime.remember { androidx.compose.animation.core.Animatable(0f) }
    androidx.compose.runtime.LaunchedEffect(highlighted) {
        if (highlighted) {
            pulse.snapTo(0f)
            pulse.animateTo(
                1f,
                androidx.compose.animation.core.tween(
                    1000,
                    easing = androidx.compose.animation.core.LinearEasing,
                ),
            )
        } else {
            pulse.snapTo(0f)
        }
    }
    val pulseTriangle = if (pulse.value <= 0.5f) pulse.value * 2f else (1f - pulse.value) * 2f
    val rowBg = if (highlighted) c.a300.copy(alpha = 0.30f * pulseTriangle) else Color.Transparent
    Column {
        Row(
            Modifier
                .fillMaxWidth()
                .graphicsLayer { alpha = rowAlpha }
                .clip(RoundedCornerShape(10.dp))
                .background(rowBg)
                .clickable(onClick = onClick)
                .padding(horizontal = 4.dp, vertical = 11.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (checkboxSelected != null) {
                // v5.2 #79: 批量迁移模式——左侧勾选框
                Box(
                    Modifier.size(26.dp).clip(CircleShape)
                        .background(if (checkboxSelected) c.accent else Color.Transparent)
                        .border(2.dp, if (checkboxSelected) c.accent else c.n400, CircleShape),
                    contentAlignment = Alignment.Center,
                ) { if (checkboxSelected) OIcon(Lucide.CheckBold, 14.dp, Color.White) }
            }
            Text(
                "$idx",
                style = body(14f, FontWeight.Bold, if (isCur) c.a700 else c.text),
                textAlign = TextAlign.Center,
                modifier = Modifier.width(20.dp),
            )
            if (showCover) {
                CoverArt(track, 40.dp, RoundedCornerShape(6.dp), modifier = Modifier.size(40.dp).shadowSm(RoundedCornerShape(6.dp)), coverScope = coverScope)
            }
            Column(Modifier.weight(1f)) {
                val titleColor = when {
                    isCur -> c.a700
                    hidden -> c.n500
                    else -> c.text
                }
                Text(
                    track.title,
                    style = body(15f, FontWeight.SemiBold, titleColor),
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
                Text(sub, style = body(12f, FontWeight.Normal, c.n600), modifier = Modifier.padding(top = 2.dp))
            }
            if (isCur) EqBars(vm.player.isPlaying)
            reorderScope?.let { scope -> editControls?.invoke(scope) }
            if (showMenu) TrackMenuButton(vm, track)
        }
        Box(
            Modifier
                .fillMaxWidth()
                .height(1.dp)
                .background(c.divider)
        )
    }
}

/**
 * v1.3.10 需求 A22:原「完整专辑（整轨）」入口的分节分隔线已随该入口一并删除
 * ——整轨行不再显示,分隔线自然没有存在意义(留着就是死代码)。
 */

/**
 * v1.2.0 #6: 歌手名自适应字号——短名(卢广仲)大字、长名(揽佬 SKAI ISYOURGOD)自动缩小或换两行。
 * onTextLayout 动态缩小:max 38sp → min 18sp, maxLines=2。展开时左下角白色 ExtraBold。
 */
@Composable
private fun AutoSizeArtistName(
    name: String,
    modifier: Modifier = Modifier,
    color: Color = Color.White,
    fontWeight: FontWeight = FontWeight.ExtraBold,
    maxLines: Int = 2,
    overflow: TextOverflow = TextOverflow.Ellipsis,
    minSp: Float = 22f,
    maxSp: Float = 38f,
    textAlign: TextAlign = TextAlign.Center,
) {
    var fontSize by remember(name) { mutableFloatStateOf(maxSp) }
    var ready by remember(name) { mutableStateOf(false) }
    Text(
        text = name,
        modifier = modifier.drawWithContent { if (ready) drawContent() },
        color = color,
        fontWeight = fontWeight,
        fontSize = fontSize.sp,
        lineHeight = (fontSize * 1.15f).sp,
        maxLines = maxLines,
        overflow = overflow,
        textAlign = textAlign,
        onTextLayout = { result ->
            if (result.hasVisualOverflow && fontSize > minSp) {
                fontSize -= 2f
                ready = false
            } else {
                ready = true
            }
        },
    )
}

// ── artist detail ──────────────────────────────────────────────────────────
@Composable
@OptIn(androidx.compose.animation.ExperimentalSharedTransitionApi::class)
internal fun ArtistDetail(
    vm: MainViewModel,
    name: String,
    sharedScope: androidx.compose.animation.SharedTransitionScope? = null,
    overlay: com.shiyin.music.ui.ArtistOverlaySpec? = null,
    /**
     * 详情栈**底层**那份歌手页要按快照恢复滚动（2026-11-12）。
     * 它是"歌手页 → 点专辑卡 → 专辑叠上去"时的源页：必须回到用户离开时那一眼，
     * 否则封面没有落点（用户图3/图4）。当前页那份（AppRoot:5235）保持默认（顶部）。
     */
    restoreSnapshot: Boolean = false,
) {
    val c = LocalOrganic.current
    val rootView = androidx.compose.ui.platform.LocalView.current
    val artistTracks = vm.artistsMap()[name]
    // 2026-12-12 Album/Track 分离：搜索置顶行现在也能命中**只当专辑歌手**的名字
    // (专辑归属命中但名下没有曲目)。这种名字照样进歌手页——热门列会为空，
    // 但专辑栏按 albumArtistSet 归属照常显示；只有两个口径都不认识的名字才关闭。
    val nameIsAlbumArtist = androidx.compose.runtime.remember(vm.lib(), name) {
        vm.albumsMap().values.any { ts -> name in vm.albumArtistSet(ts) }
    }
    if (artistTracks == null && !nameIsAlbumArtist) {
        androidx.compose.runtime.LaunchedEffect(name) {
            if (overlay != null) vm.requestCloseDetail() else vm.artistKey = null
        }
        return
    }
    val artistIdx = vm.artistsMap().keys.indexOf(name)
    val (bg, fg) = coverPalette(artistIdx + 1)
    val albums = androidx.compose.runtime.remember(vm.lib(), name) {
        vm.albumsMap().entries.filter { entry ->
            // 专辑归属与艺术家列表保持同一口径；不在滚动重组中重扫整个曲库。
            vm.albumArtistSet(entry.value).contains(name)
        }
    }
    // v1.3.3 返回恢复:局部状态改 VM 快照初值 + onDispose 写回——下钻专辑再返回时
    // 恢复展开/滚动位;完整退出歌手页由 RootBackHandler 清快照(clearArtistUiState),
    // 下次进入从顶部+折叠开始,不残留。remember {} 初值只对首次组合生效。
    //
    // 2026-11-11：**详情覆盖层入口不继承这份快照**（overlay != null）。快照只服务于
    // "音乐库 → 歌手页 → 下钻专辑 → 返回"那条**页内**链，而覆盖层入口（专辑页点歌手名、
    // 播放页点歌手名、音乐库/搜索的歌手行）是**新开一张页**，读到的却是页内链留下的旧位移：
    // 恢复出来的滚动量让 collapseProgress 首帧即为 1，歌手名直接落在顶栏折叠位 ——
    // AppRoot 从歌手页读到的名字落点因此是"顶栏那颗小字"而不是写真左下角的大字，
    // 用户报"专辑页点歌手名，飞到了下滑之后的小歌手名"。
    // 2026-11-12：除了"页内下钻"（overlay == null），作为详情栈**底层**重新组合的那份
    // （restoreSnapshot = true）也要读快照：它是"歌手页 → 点专辑卡 → 专辑压上来"的源页，
    // 必须回到点击那一刻，否则封面没有落点（用户图3/图4）。
    // 新开一张歌手页（goAlbumArtistOf / goArtistOf / 覆盖层入口）保持 351ba62 的语义：
    // 顶部 + 写真展开位，不继承任何旧位移。
    val savedUi = if (overlay == null || restoreSnapshot) vm.artistUiState(name)
    else com.shiyin.music.ui.ArtistUiState()
    var showAllAlbums by remember(name) { mutableStateOf(savedUi.showAllAlbums) }
    // 覆盖层模式下页内局部布尔不可见：VM 是三级页的唯一全局状态。
    // 页内入口保持 savedUi 恢复；覆盖层入口按 VM 保留三级层。
    val albumListVisible = if (overlay == null) showAllAlbums else vm.artistAlbumListOpen
    // v4.3: song list grows 5 at a time when the user taps 展开 — no longer a
    // single 展开→all toggle. Initial cap is 5 tracks.
    var songCap by remember(name) { mutableStateOf(savedUi.songCap) }
    val listState = androidx.compose.foundation.lazy.rememberLazyListState(
        savedUi.firstVisibleIndex, savedUi.firstVisibleOffset,
    )
    // 2026-12-12：横向专辑栏的滚动位置同样要按歌手保存/恢复（用户实测：滑到 B/C/D
    // 点开 D，专辑页进入瞬间歌手的专辑栏被重置回 A/B/C，退出时 D 的封面直接飞向
    // 左上角的重置位）。快照只按歌手归属，页内下钻/详情栈底层都走同一份。
    val albumRailState = androidx.compose.foundation.rememberScrollState(savedUi.albumRailScrollPx)
    // 2026-12-13：展开全部（AlbumList）纵向列表的滚动位同样按歌手保存/恢复。歌手作品
    // 很多时用户滚到靠下的专辑再点开，过去列表重建回顶部 ⇒ 退出时封面飞回"顶部重置位"
    // （用户："打开下面的专辑再返回就默认在顶了，导致没有返回下面的动画"）。提升本站后
    // ArtistDetail 会重建，LazyListState 必须靠快照而非 remember 留存。
    val albumListState = androidx.compose.foundation.lazy.rememberLazyListState(
        savedUi.albumListFirstIndex, savedUi.albumListFirstOffset,
    )
    // 2026-12-13：展开列表自己滚动时也要持续写快照。上面那条 snapshotFlow 只观察父列表
    // （artist_detail_list）——在展开列表里滚动并不会触发它，于是从靠下的专辑返回时快照里
    // 永远是 0/0、列表重建回顶部（本用例第一版正是这样红的）。
    androidx.compose.runtime.LaunchedEffect(albumListState) {
        androidx.compose.runtime.snapshotFlow {
            albumListState.firstVisibleItemIndex to albumListState.firstVisibleItemScrollOffset
        }.collect { (i, o) ->
            if (!vm.playerOpen && overlay != null) {
                vm.saveArtistUiState(
                    name,
                    com.shiyin.music.ui.ArtistUiState(
                        showAllAlbums, songCap,
                        listState.firstVisibleItemIndex, listState.firstVisibleItemScrollOffset,
                        albumRailState.value, i, o,
                    ),
                )
            }
        }
    }
    // 2026-12-09 D②：打开播放页会把歌手页的 LazyColumn 滚回顶部（名字从顶部居中被拉回
    // 展开位），用户看到"没有任何操作，页面自己动了"。播放页打开期间持续记住最后一次
    // **关闭态**的滚动位置，关闭播放页时恢复。
    var savedScrollIndex by remember(name) { mutableIntStateOf(savedUi.firstVisibleIndex) }
    var savedScrollOffset by remember(name) { mutableIntStateOf(savedUi.firstVisibleOffset) }
    androidx.compose.runtime.LaunchedEffect(listState) {
        androidx.compose.runtime.snapshotFlow {
            listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset
        }.collect { (i, o) ->
            if (!vm.playerOpen) {
                savedScrollIndex = i
                savedScrollOffset = o
                // 2026-12-10 定位（FlyDebug：退出落地换手时歌手页被销毁重建）：新实例
                // 在组合期读 vm.artistUiState(name) 恢复滚动，而快照此前只在页面
                // onDispose 时写 —— 销毁（读在前）与写回（dispose 在后）同帧赛跑，
                // 新实例常读到旧快照（0/0）⇒ 先以"顶部展开态"画一帧：大歌手名和
                // 操作栏以展开位漏在正在恢复滚动的列表上。这里让当前页滚动时就持续
                // 写快照，落地重建读到的永远是离开时那一眼。
                if (overlay != null) {
                    vm.saveArtistUiState(
                        name,
                        com.shiyin.music.ui.ArtistUiState(
                            showAllAlbums, songCap,
                            listState.firstVisibleItemIndex, listState.firstVisibleItemScrollOffset,
                            albumRailState.value,
                            albumListState.firstVisibleItemIndex, albumListState.firstVisibleItemScrollOffset,
                        ),
                    )
                }
            }
        }
    }
    androidx.compose.runtime.LaunchedEffect(vm.playerOpen) {
        if (!vm.playerOpen && (listState.firstVisibleItemIndex != savedScrollIndex ||
                listState.firstVisibleItemScrollOffset != savedScrollOffset)
        ) {
            listState.scrollToItem(savedScrollIndex, savedScrollOffset)
        }
    }
    // 离开组合(下钻专辑/完整退出)立即写回快照——写回是恢复的充分条件,清理由
    // RootBackHandler 在"完整退出"时统一做,两层职责分开。
    // v1.3.3b bug 修:完整退出歌手页后快照仍被写回——退出路径(RootBackHandler/顶栏
    // 返回)先置 artistKey=null 触发重组移除 ArtistDetail,onDispose 这才跑、把
    // showAllAlbums=true 又写回快照,清了等于没清("退出再进回到专辑列表"的根因)。
    // 修:onDispose 时若 artistKey 已不是本歌手(页面已退出),不写回,让清理生效。
    androidx.compose.runtime.DisposableEffect(name) {
        onDispose {
            if (vm.artistKey == name) {
                vm.saveArtistUiState(
                    name,
                    com.shiyin.music.ui.ArtistUiState(
                        showAllAlbums, songCap,
                        listState.firstVisibleItemIndex, listState.firstVisibleItemScrollOffset,
                        // 2026-12-12：横向专辑栏滚动位置一并写回（下钻专辑期间销毁重建、
                        // 返回 promoteBehind 换手都要回到用户离开时那一屏）。
                        albumRailState.value,
                        // 2026-12-13：展开全部列表的纵向滚动位一并写回。
                        albumListState.firstVisibleItemIndex, albumListState.firstVisibleItemScrollOffset,
                    ),
                )
            }
        }
    }

    // 专辑列表不再替换父页：歌手页继续作为底层，列表按设置子页同款位移覆盖。
    // 覆盖层模式下 BackHandler 由 VM 的 artistAlbumListOpen 统一收口。
    if (albumListVisible) {
        BackHandler {
            if (overlay == null) showAllAlbums = false else vm.closeArtistAlbumList()
        }
    }
    // 初始值按**真实开合状态**给（不是恒 0）：提升换手（歌手页→专辑退场、专辑栏开着）
    // 时新实例首帧就得是 1 —— 恒 0 的话那几帧里下面三处「专辑栏打开期间不许上 overlay」
    // 的门控全部失效，hoisted 的歌手名/操作栏会盖在专辑栏上闪出来（用户：
    // "歌手页的名字和操作按钮还是会在落地后漏出来"）。接线后 listProgress 的
    // LaunchedEffect 会立刻再推一次同值，无跳变。
    val albumListProgress = androidx.compose.runtime.remember {
        androidx.compose.runtime.mutableFloatStateOf(if (albumListVisible) 1f else 0f)
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        BoxWithConstraints(
            Modifier.fillMaxSize()
                .graphicsLayer { translationX = -0.3f * size.width * albumListProgress.floatValue }
        ) {
    // v1.2.0 #6: 写真大图背景层 + scrollOffset 驱动折叠头。向下滚动时上层 sheet 上移
    // ArtistImageResolver 解析（override→cache→Discogs 等自动源），URL 存独立
    // artist_image_cache/override 表，重启/重扫/更新不丢，自动源不覆盖手选。
    // 性能：折叠量走 graphicsLayer 内 deferred 读 listState，滚动时主体不重组，故不卡。
    androidx.compose.runtime.LaunchedEffect(name) { vm.fetchArtistAvatar(name) }
    val avatarUrl = vm.artistImage(name)
    // v1.3.10: 写真大图同样接自愈——远端 URL 失效时清缓存重解析,而不是永久空白。
    val avatarBmp = rememberCandidateArt(
        avatarUrl.ifBlank { null }, 360.dp,
        onRemoteLoadFailed = { vm.invalidateArtistImage(name, personOnly = false) },
    )
    val density = LocalDensity.current
    // 沉浸式: 外层已去掉 statusBarsPadding, 内容画到屏幕顶 y=0; 状态栏高度用于 overlay 定位
    val sbTopPx = WindowInsets.statusBars.asPaddingValues().calculateTopPadding().let { with(density) { it.toPx() } }
    val heroMaxPx = with(density) { artistHeroH.toPx() }
    // M7 注入：写真提到按钮（z=10）之上 → A8 报红。正常时写真画在页内，有效 z=0。
    val heroZ = if (com.shiyin.music.ui.AnimProbe.has(com.shiyin.music.ui.AnimProbe.INJ_PHOTO_ABOVE_BUTTONS)) 20f else 0f
    // (listState 已在上方与快照一起声明——v1.3.3 返回恢复)
    // collapseProgress: 0=展开,1=折叠; deferred 读 listState 无重组。
    // v1.2.1: 旧实现固定除以 heroH(320dp),短内容(可滚距离<heroH)滚到底 rawProgress 到不了 1,
    // 于是用 snap(spring)强拉到 1 → 1-2 首歌手"快到顶突然瞬移"、单首歌手"起点直跳终点"。
    // 改为按"实际可滚距离"映射满程,彻底删掉 snap:
    //   - 全部 item 可见(短内容)时可精确算总内容高,actualMaxScroll = max(0, 总高 - 视口)
    //   - effectiveMax = min(heroH, actualMaxScroll):长内容(非全部可见)算不出总高→回退 heroH,
    //     滚满 heroH 到顶(行为不变、丝滑);短内容满程=实际可滚距离,滚到底恰好到顶(无瞬移);
    //     单首/无专辑(不能滚)actualMaxScroll=0 → 恒 0 停展开位(无瞬移)
    val rawScrolled by remember {
        derivedStateOf {
            val info = listState.layoutInfo
            val first = info.visibleItemsInfo.firstOrNull()
            when {
                first != null && first.index == 0 ->
                    (-first.offset.toFloat()).coerceAtLeast(0f)
                listState.firstVisibleItemIndex > 0 -> heroMaxPx
                else -> 0f
            }
        }
    }
    val actualMaxScroll by remember {
        derivedStateOf {
            val info = listState.layoutInfo
            val visible = info.visibleItemsInfo
            val total = info.totalItemsCount
            if (visible.isNotEmpty() && total > 0 && visible.size >= total) {
                val contentH = visible.sumOf { it.size }.toFloat() +
                    info.beforeContentPadding + info.afterContentPadding
                (contentH - info.viewportSize.height).coerceAtLeast(0f)
            } else {
                heroMaxPx
            }
        }
    }
    val effectiveMax = minOf(heroMaxPx, actualMaxScroll)
    // 2026-11-12：返回升位时这份页面是**新组合**。列表要等首帧布局才落到快照恢复位，
    // 在那之前 collapseProgress 会算成 0 ⇒ 写真以"展开态"画一两帧再被收回去，
    // 用户看到的是"落地后歌手写真从上面弹出来"（且看起来像从落地的专辑卡位置飞出）。
    // 有快照恢复位时，布局就绪前一律按**快照推算的折叠度**画。
    // 2026-12-12 修补：原来一律按 1f（全折叠）画——滚动到中途的歌手页
    // （真实折叠度≈0.5）在"页内下钻专辑"/提升返回时新组合的头两帧会先以**全折叠**
    // 画（顶栏底色/返回键瞬间显形、写真瞬间消失），被正在淡入/淡出的专辑页透出来，
    // 用户看到红框顶栏区在进入和退出专辑页时各闪一下。现在用快照位推算：
    // 首项 index==0 时折叠度 = 保存的滚动距离 / 写真高；index>0 已经滚过写真 → 1f。
    val restoredScrolled = remember(name) {
        savedUi.firstVisibleIndex > 0 || savedUi.firstVisibleOffset > 0
    }
    val provisionalCollapse = remember(name, restoredScrolled, heroMaxPx) {
        when {
            !restoredScrolled -> 0f
            savedUi.firstVisibleIndex > 0 -> 1f
            else -> (savedUi.firstVisibleOffset.toFloat() / heroMaxPx.coerceAtLeast(1f))
                .coerceIn(0f, 1f)
        }
    }
    var collapseReady by remember(name) { mutableStateOf(!restoredScrolled) }
    androidx.compose.runtime.LaunchedEffect(name, listState) {
        if (collapseReady) return@LaunchedEffect
        androidx.compose.runtime.withFrameNanos { }
        androidx.compose.runtime.withFrameNanos { }
        collapseReady = true
    }
    val collapseProgress by remember {
        derivedStateOf {
            if (!collapseReady) provisionalCollapse
            else if (effectiveMax <= 0f) 0f
            else (rawScrolled / effectiveMax).coerceIn(0f, 1f)
        }
    }
    // v1.2.0 #6: 单标题一镜到底动画——只保留一个歌手名 Text,不进 LazyColumn(脱离滚动约束),
    // 用 graphicsLayer deferred 读 collapseProgress 驱动 translationX/Y + scale,从写真左下平滑位移
    // +缩放到顶栏居中。颜色 lerp 白→c.text(仅触发 Text 重绘,文字布局不变故廉价不卡)。展开
    // 中心 X 由 onGloballyPositioned 一次性测量:标题 overlay 布局位置固定,滚动中 graphicsLayer
    // 的 translation 是绘制期变换、不改布局坐标→不触发重测→不每帧重组(满足"动画中禁用实时测量")。
    val titleExpandedCenterY = heroMaxPx - with(density) { 44.dp.toPx() }
    val titleCollapsedCenterY = sbTopPx + with(density) { 12.dp.toPx() }
    var titleExpandedCenterX by remember(name) { mutableFloatStateOf(0f) }
    // ══ 固定层级(自底向上) ══
    // 1 Background(写真 y=0~heroH 固定, alpha 联动淡出)
    // 2 Content(LazyColumn 透明; contentPadding top=heroH → 内容恒从交界 heroH 处开始,短/长名一致,
    //   不再因歌手名占位高低导致短名按钮错位挡歌曲; c.bg 上滚覆盖写真)
    // 3 Button(overlay 交界, 跟内容纸同步滚 translationY=-progress*heroH, 淡出)
    // 4 Toolbar bg(渐变淡入) + Back button(黑圆淡出)
    // 5 Single Title(overlay, graphicsLayer 一镜到底)
    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .graphicsLayer { alpha = overlay.contentAlphaDraw() }
            .background(c.bg)
            .clipToBounds()
    ) {
        val screenW = with(density) { maxWidth.toPx() }
        // 阶段 3c：写真整体从源头像形变；圆角 28/12 → 0 由 OverlayClip 插值。
        val overlayClip = remember(overlay, screenW) {
            if (overlay != null) com.shiyin.music.ui.coverOverlayClip(
                startWidthPx = overlay.startWidthPx,
                endWidthPx = screenW,
                startRadiusDp = overlay.startRadiusDp,
                endRadiusDp = 0f,
            ) else null
        }
        // 写真底部的压暗渐变（0.75→1.0 处那两条黑）跟随**统一转场时钟**：
        // 进入 0→1（前半程）、退出 1→0（后段），落地保持 1。
        //
        // 2026-11-14：原来这里是一个独立 Animatable + LaunchedEffect(phase) ——
        // ① 它晚于飞行体 1–2 帧起跑；② 退出时宿主把相位当成 Idle 传进来（整页淡出，
        // 不做逐元素退场），LaunchedEffect 直接 snapTo(1f)，压暗在退场瞬间跳到满值。
        // 现在由 AppRoot 按 Flight 统一时钟算好（ArtistOverlaySpec.scrimAlpha），
        // 本页只读；不新增任何整屏蒙层。
        // 逐帧值在绘制期读（scrimAlphaDraw）：组合期读统一时钟会让本页每帧重组。
        // v1.2.0 #6: 字号按名长+语种(CJK≈1em / latin≈0.6em)一次算到一行排完——不靠系统自动
        // 换行(长名如 Tsutomu Mayuruna Kade Eino 会被丑陋地折两行)。0.88 安全系数保守防溢出,
        // coerce[16,30]。v1.2.1: 拉丁系数 0.52→0.6(M/H/O 等宽字母实际更宽,旧值对短名如 HOYO-Mix
        // 打到 34 上限后边缘溢出裁切末尾字符),上限 34→30 进一步留余量。remember 只随 name/screenW 重算。
        val expandedFontSize = remember(name, screenW) {
            val availSp = with(density) { (screenW - 44.dp.toPx()).toSp() }.value
            val cjk = name.count { com.shiyin.music.data.normalize.CharUtil.isCjk(it.toString()) }
            val widthFactor = cjk * 1.0f + (name.length - cjk) * 0.6f
            (availSp / widthFactor * 0.88f).coerceIn(16f, 30f)
        }
        val titleScale = 16f / expandedFontSize
        // ── 1 Background: 写真(第1张纸, 固定; y=0 含状态栏; alpha 联动淡出避免内容覆盖时硬切) ──
        Box(
            Modifier
                .fillMaxWidth()
                .height(artistHeroH)
                .align(Alignment.TopCenter)
                // 播放页入口的手写飞行：落定前隐藏写真，避免与飞行层重复。
                .graphicsLayer {
                    alpha = if (overlay?.coverHidden == true) 0f else 1f
                    if (com.shiyin.music.ui.AnimProbe.enabled) {
                        com.shiyin.music.ui.AnimProbe.record(
                            "detail:heroAlpha",
                            mapOf("alpha" to (if (overlay?.coverHidden == true) 0f else 1f)),
                        )
                    }
                }
                // 2026-11-07：写真飞行改由 AppRoot 统一飞行层接管，这里**不再挂 sharedElement**。
                // SharedTransitionScope 的 overlay 画的是元素内容本身，绕过上面那个
                // `graphicsLayer{alpha=0}` ⇒ 终点会多出一份不透明整张写真（与首页封面双影同因）。
                // 源侧（音乐库行 / 歌手页卡片）同时登记 flightSrcRects 提供起点。
                .onGloballyPositioned { coords ->
                    if (overlay != null) {
                        val p = coords.positionInWindow()
                        val loc = IntArray(2)
                        rootView.getLocationOnScreen(loc)
                        overlay.onCoverAnchor(
                            androidx.compose.ui.geometry.Rect(
                                loc[0] + p.x, loc[1] + p.y,
                                loc[0] + p.x + coords.size.width,
                                loc[1] + p.y + coords.size.height,
                            )
                        )
                    }
                }
                // M7 注入：仅在注入时把写真提进共享 overlay 并压到按钮之上。
                .then(
                    if (overlay != null && heroZ > 0f) with(requireNotNull(sharedScope)) {
                        Modifier.renderInSharedTransitionScopeOverlay(
                            zIndexInOverlay = heroZ,
                            // 专辑列表子页打开期间父页写真也不许上 overlay（独立页面语义）。
                            renderInOverlay = { overlay.visible && albumListProgress.floatValue < 0.02f },
                        )
                    } else Modifier
                )
                .graphicsLayer {
                    // 探针：记录**实际生效的层级**与写真当前 alpha（折叠时淡出）。
                    if (com.shiyin.music.ui.AnimProbe.enabled) {
                        com.shiyin.music.ui.AnimProbe.record(
                            "artist:photo",
                            mapOf(
                                "z" to heroZ,
                                "alpha" to (1f - collapseProgress).coerceIn(0f, 1f),
                                "collapse" to collapseProgress,
                            ),
                        )
                    }
                },
        ) {
            // 退出时写真内容跟着整页 alpha 淡出：源列表头像（无写真时是首字母圆）
            // 与详情写真不是同一张图，硬交接会在落点闪一下；淡出变成交叉过渡。
            Box(Modifier.fillMaxSize().graphicsLayer { alpha = overlay.contentAlphaDraw() }) {
                // 2026-12-09 D②：只有**没有真实写真**时才画生成封面（渐变+首字）。
                // 旧实现把它始终垫在写真下面：滚动折叠时写真按 collapse 淡出，底下这张
                // 生成封面就露出来了（用户截图：自己选的写真与「首字方块」重叠）。
                if (avatarBmp == null) {
                    Box(
                        Modifier.fillMaxSize().background(
                            Brush.verticalGradient(listOf(bg, bg.copy(alpha = 0.75f))),
                        ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            name.firstOrNull()?.toString() ?: "♪",
                            style = body(96f, FontWeight.Normal, c.text.copy(alpha = .16f)),
                        )
                    }
                }
                if (avatarBmp != null) {
                    // 折叠时写真随内容上推**完整淡出**（原来只降到 0.7，滚动中写真会从
                    // 列表行缝里透出来，看着像两层堆在一起）。淡出后由顶栏底色接管。
                    // 2026-12: 用户框选过的写真按 [artistImageSrcRect]（等比铺满 + 纵向偏移）
                    // 裁切；未框选（偏移=0.5）时与 ContentScale.Crop 逐像素一致，行为不变。
                    ArtistHeroPhoto(
                        bmp = avatarBmp,
                        bias = vm.artistImageBiasOf(name),
                        modifier = Modifier.fillMaxSize().graphicsLayer { alpha = (1f - collapseProgress).coerceIn(0f, 1f) },
                    )
                }
                Box(Modifier.fillMaxSize().drawBehind {
                    val sa = overlay.scrimAlphaDraw()
                    drawRect(
                        Brush.verticalGradient(
                            0f to Color.Transparent,
                            0.5f to Color.Transparent,
                            0.75f to Color.Black.copy(alpha = 0.35f * sa),
                            1f to Color.Black.copy(alpha = 0.55f * sa),
                        )
                    )
                }) {}
            }
        }

        // ── 2 Content: LazyColumn(透明; contentPadding top=heroH→内容恒从 heroH 交界处开始,
        //    不再因歌手名高低导致短名按钮错位); 热门 c.bg 顶部留 52dp 给按钮下半(一半写真一半内容) ──
    val defaultBottomContentPx = with(density) { 130.dp.toPx() }
    // 短页也要有完整的折叠行程。底部余量只在全部内容已经可见时补足：
    // 补足后最大滚动量 = 写真高度，折叠进度仍严格由真实滚动距离驱动。
    // 2026-12-12 修补：余量改由列表末尾一个 c.bg 不透明 item 承载（原来是透明
    // contentPadding）——短页内容纸比写真短，滚到一半时写真的下缘会从内容纸
    // 下沿透出一条（用户实测：1 首的歌手页滚动中底部露出写真）。统计与判定都
    // 排除这个垫底 item（恒为最后一项），否则高度自我参照、来回震荡。
    val bottomContentPx by androidx.compose.runtime.remember(listState, defaultBottomContentPx) {
        androidx.compose.runtime.derivedStateOf {
            val info = listState.layoutInfo
            val lastIdx = info.totalItemsCount - 1
            val paper = info.visibleItemsInfo.filter { it.index != lastIdx }
            if (info.totalItemsCount > 0 && paper.size >= lastIdx) {
                (info.viewportSize.height.toFloat() - paper.sumOf { it.size })
                    .coerceAtLeast(defaultBottomContentPx)
            } else {
                defaultBottomContentPx
            }
        }
    }
    // 热门/专辑/底部留白都属于同一张内容上卷纸，不能滚动到中途露出页面底色。
    LazyColumn(
        state = listState,
        // 列表容器必须透明，否则整页米色底会盖住前面的写真；内容行自身保持不透明上卷。
        modifier = Modifier.fillMaxSize().testTag("artist_detail_list"),
            contentPadding = PaddingValues(top = artistHeroH),
        ) {
            // 热门列只在名下真有曲目时出现；"只当专辑歌手"的名字直接以专辑栏开场。
            if (artistTracks != null) item {
                Column(Modifier.fillMaxWidth().background(c.bg).padding(top = 52.dp, bottom = 4.dp)) {
                    Staggered(
                        overlay?.phase, index = 2,
                        total = minOf(4 + (artistTracks?.size ?: 0), 12), enabled = overlay != null,
                    ) {
                        Text("热门", style = body(14f, FontWeight.Bold, c.n700), modifier = Modifier.padding(start = 16.dp, bottom = 4.dp))
                    }
                    // v1.2.0 #6: 歌曲按热度(播放次数)排序,不按识别早晚
                    // v22: 热度口径 —— intro/outro 这类 ≤60s 的过渡曲不计入排序
                    val sortedTracks = androidx.compose.runtime.remember(artistTracks, vm.playCounts, vm.albumPlayCounts) {
                        artistTracks.sortedByDescending { vm.heatCountFor(it.id) }
                    }
                    val displayTracks = if (sortedTracks.size > songCap) sortedTracks.take(songCap) else sortedTracks
                    displayTracks.forEachIndexed { i, t ->
                        Staggered(
                            overlay?.phase, index = 3 + i,
                            total = minOf(4 + (artistTracks?.size ?: 0), 12), enabled = overlay != null,
                        ) {
                        Box(Modifier.padding(horizontal = 16.dp)) {
                            // v1.3.10 需求 A15:热门行点播走 playArtistHot——队列按**热度序**
                            // (与上面这个列表的展示顺序同口径),而不是 playArtist 的专辑曲序。
                            NumberedTrackRow(vm = vm, track = t, idx = i + 1, sub = t.album, onClick = { vm.playArtistHot(name, t.id) }, showMenu = true, showCover = true)
                        }
                        }
                    }
                    if (sortedTracks.size > songCap) {
                        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.Center) {
                            PillButton("展开", onClick = { songCap = (songCap + 5).coerceAtMost(sortedTracks.size) }, bg = null, textColor = c.text, borderColor = c.divider)
                        }
                    }
                }
            }
            if (albums.isNotEmpty()) {
                item {
                    Column(Modifier.fillMaxWidth().background(c.bg).padding(horizontal = 16.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text("专辑", style = body(14f, FontWeight.Bold, c.n700))
                            // v1.3.6: 靠右(自然顶到内容区右缘,与列表对齐)且不标数量
                            // (定调:数字删掉,更干净)。触区给足(整行右半段可点)。
                            Box(
                                Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable {
                                        showAllAlbums = true
                                        vm.artistAlbumListOpen = true
                                    }
                                    .padding(horizontal = 8.dp, vertical = 6.dp),
                            ) {
                                Text("展开全部", style = body(12f, FontWeight.Bold, c.a700))
                            }
                        }
                    }
                }
                item {
                    Row(
                        Modifier.fillMaxWidth().background(c.bg).horizontalScroll(albumRailState).padding(start = 16.dp, end = 16.dp, top = 4.dp)
                            .testTag("artist_album_rail"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        for ((albKey, ts) in albums) {
                            val firstT = ts.first()
                            Column(Modifier.width(106.dp).clip(RoundedCornerShape(10.dp)).testTag("artist_album_$albKey").clickableNoRipple {
                                // 2026-11-11：点专辑栏任意一张卡都**新开一层专辑详情**（歌手页压在下面），
                                // 不再有"这张卡就是来时那张 ⇒ 当作返回"的特例 —— 那个特例走提升路径，
                                // 不播进入/退出飞行（用户："点专辑卡没有飞行动画，直接硬切"），而且提升的
                                // 退场动画会让 detailBusy 吞掉紧接着的那一下返回（"第一次返回没反应，
                                // 第二次直接回首页"）。
                                if (overlay != null) {
                                    // 详情栈底层会用同一份歌手页，先把滚动位置写回快照。
                                    vm.saveArtistUiState(
                                        name,
                                        com.shiyin.music.ui.ArtistUiState(
                                            showAllAlbums, songCap,
                                            listState.firstVisibleItemIndex,
                                            listState.firstVisibleItemScrollOffset,
                                            albumRailState.value,
                                            albumListState.firstVisibleItemIndex,
                                            albumListState.firstVisibleItemScrollOffset,
                                        ),
                                    )
                                    vm.openAlbumFromArtistFlight(albKey, with(density) { 106.dp.toPx() }, 8f)
                                } else {
                                    // 先把滚动位置写回快照，再走"提升歌手页 + 叠专辑层"。
                                    vm.saveArtistUiState(
                                        name,
                                        com.shiyin.music.ui.ArtistUiState(
                                            showAllAlbums, songCap,
                                            listState.firstVisibleItemIndex,
                                            listState.firstVisibleItemScrollOffset,
                                            albumRailState.value,
                                            albumListState.firstVisibleItemIndex,
                                            albumListState.firstVisibleItemScrollOffset,
                                        ),
                                    )
                                    vm.openAlbumFromInPageArtist(albKey, with(density) { 106.dp.toPx() }, 8f)
                                }
                            }, verticalArrangement = Arrangement.spacedBy(7.dp)) {
                                CoverArt(
                                    firstT, 106.dp, RoundedCornerShape(8.dp), fontSize = 38,
                                    modifier = Modifier
                                        // 专辑开着时这张卡在底层，封面/标题由飞行层承载，避免双份。
                                        // 返回飞行期间（artistReturnFlight）也保持隐藏：飞行层正飞回这里，
                                        // 若卡片同时显示就是同帧两张封面（§9.3 残影）。
                                        .graphicsLayer {
                                            // 手写飞行层就位（detailManualFlyerKey）之前保持卡片可见，
                                            // 否则起飞前那一两帧卡片空白、屏幕上没有任何封面。
                                            // 统一飞行层武装（detailCoverHiddenKey）时同样隐藏。
                                            alpha = if ((vm.detailFlightKey == "artist-album-$albKey" &&
                                                vm.detailManualFlyerKey == "artist-album-$albKey") ||
                                                vm.detailCoverHiddenKey == "artist-album-$albKey" ||
                                                vm.artistReturnFlight
                                            ) 0f else 1f
                                        }
                                        // **阴影必须在 alpha 层里面**：`shadowSm` 是独立的绘制节点，
                                        // 挂在 alpha 外层时内容藏了、阴影还在 —— 封面起飞后源位留下一个
                                        // 空心圆角方框（用户 2026-11-14 截图；录屏 f56 实测：边框亮度
                                        // 215 vs 底色 232）。放进 alpha 层，藏卡片时阴影一起消失。
                                        .shadowSm(RoundedCornerShape(8.dp))
                                        // 统一飞行层的起点（root 坐标）：无条件登记，点击帧即取。
                                        .onGloballyPositioned { coords ->
                                            val b = coords.boundsInRoot()
                                            val k = "artist-album-$albKey"
                                            val r = androidx.compose.ui.geometry.Rect(b.left, b.top, b.right, b.bottom)
                                            if (vm.flightSrcRects[k] != r) vm.flightSrcRects[k] = r
                                        },
                                )
                                Text(
                                    firstT.album,
                                    style = body(12.5f, FontWeight.Bold, c.text),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier
                                        .graphicsLayer {
                                            alpha = if (vm.detailTextHiddenKey == "artist-album-$albKey") 0f else 1f
                                        }
                                        // 专辑名的飞行起点：与首页卡片同一条机制（srcTitleAnchors 常驻登记）。
                                        // 歌手名**不**登记 —— 已经在歌手的页面里，名字不参与飞行。
                                        .onGloballyPositioned { coords ->
                                            val b = coords.boundsInRoot()
                                            val k = "artist-album-$albKey"
                                            val a = com.shiyin.music.ui.TextAnchor(b.left, b.top, b.width, b.height, 12.5f)
                                            if (vm.srcTitleAnchors[k] != a) vm.srcTitleAnchors[k] = a
                                        },
                                )
                                Text("${ts.size} 首", style = body(11f, FontWeight.Normal, c.n600), modifier = Modifier.offset(y = (-4).dp))
                            }
                        }
                    }
                }
            }
            // 底部留白也是不透明纸的一部分：盖住短页滚动中途可能露出的写真下缘。
            item { Spacer(Modifier.fillMaxWidth().height(80.dp).background(c.bg)) }
            item { Spacer(Modifier.fillMaxWidth().height(with(density) { bottomContentPx.toDp() }).background(c.bg)) }
        }

        // ── Button: overlay 交界(中心 heroH, 一半写真一半内容); translationY=-progress*heroH 跟内容纸同步滚; 淡出 ──
        // (写真半的 scrim/过渡带已移除——用户不希望看到阴影线)
        Box(
            Modifier.align(Alignment.TopEnd)
                .offset(y = with(density) { (heroMaxPx - 36.dp.toPx()).toDp() })
                .padding(end = 10.dp)
                .then(
                    if (overlay != null) with(requireNotNull(sharedScope)) {
                        // 写真在共享 overlay 里（静止态也在），控制层必须始终更高。
                        Modifier.renderInSharedTransitionScopeOverlay(
                            zIndexInOverlay = 10f,
                            renderInOverlay = { (overlay?.hoist ?: true) && !vm.tabSwitching &&
                                // 2026-12-10 用户复报⑤（截图：专辑列表页中间飘着 ⋮ 随机 ▶
                                // 一组按钮 = 歌手页操作栏）：歌手页提到共享 overlay 的元素
                                // （操作栏/返回键/标题）在"专辑列表子页"打开期间一律不许
                                // 画在 overlay —— 子页是独立页面，不能沾歌手页任何元素。
                                // 用动画进度而非布尔：关闭列表时等子页滑走再恢复层级，避免
                                // 关闭途中父页控件突然压在还在滑出的子页上。
                                albumListProgress.floatValue < 0.02f },
                        )
                    } else Modifier
                )
                .graphicsLayer {
                    val f = collapseProgress
                    alpha = (1f - f).coerceIn(0f, 1f) * overlay.contentAlphaDraw()
                    translationY = -f * heroMaxPx
                    // A8 探针：按钮层实际层级（与写真层比较）——写真必须始终在它下面。
                    if (com.shiyin.music.ui.AnimProbe.enabled) {
                        com.shiyin.music.ui.AnimProbe.record("artist:btn", mapOf("z" to 10f, "alpha" to alpha))
                    }
                },
        ) {
            // P7：整块（含 Staggered）随所属页显隐——只把 if 放进 Staggered 内容时，
            // 切页返回后 Staggered 参数未变被跳过，内容不会重新组合（操作栏消失）。
            if (overlay?.pageActive != false) {
            androidx.compose.runtime.key(overlay?.pageActive) {
            Staggered(
                overlay?.phase, index = 1, total = minOf(4 + (artistTracks?.size ?: 0), 12),
                enabled = overlay != null,
            ) {
                // v1.3.2: 队列全集放 remember——artistQueue 每次调用都遍历全部专辑做归属分类,
                // 之前直接写在组合里,播放/重组时反复重算,歌手页滑动动画明显掉帧。
                val actionBarTracks = remember(artistTracks) { vm.artistQueue(name) }
                ArtistActionBar(vm = vm, name = name, tracks = actionBarTracks)
            }
            }
            }
        }

        // ── 4 Toolbar bg(状态栏+toolbar 同步变色淡入) ──
        Box(
            Modifier.fillMaxWidth().height(with(density) { (sbTopPx + 48.dp.toPx()).toDp() })
                // 顶栏底色比折叠进度**提前**铺满（0.6 处即不透明）：写真淡出的同时
                // 底下的列表行始终落在纯底色上，不会出现"半透明行压在写真上"的堆叠感。
                .graphicsLayer { alpha = (collapseProgress * 1.6f).coerceIn(0f, 1f) }
                .background(c.bg),
        ) {}
        // ── 4 Back button(左, 始终可见; 黑圆展开折叠淡出→米白背景只留箭头; 图标白→c.text) ──
        Box(
            Modifier.align(Alignment.TopCenter).fillMaxWidth().height(48.dp)
                .offset(y = with(density) { (sbTopPx - 12.dp.toPx()).toDp() })
                .then(
                    if (overlay != null) with(requireNotNull(sharedScope)) {
                        Modifier.renderInSharedTransitionScopeOverlay(
                            zIndexInOverlay = 10f,
                            renderInOverlay = { (overlay?.hoist ?: true) && !vm.tabSwitching &&
                                // 2026-12-10 用户复报⑤（截图：专辑列表页中间飘着 ⋮ 随机 ▶
                                // 一组按钮 = 歌手页操作栏）：歌手页提到共享 overlay 的元素
                                // （操作栏/返回键/标题）在"专辑列表子页"打开期间一律不许
                                // 画在 overlay —— 子页是独立页面，不能沾歌手页任何元素。
                                // 用动画进度而非布尔：关闭列表时等子页滑走再恢复层级，避免
                                // 关闭途中父页控件突然压在还在滑出的子页上。
                                albumListProgress.floatValue < 0.02f },
                        )
                    } else Modifier
                )
                // 返回键用**自己的**退出 alpha：它在共享 overlay 里，不随整页 0.9d 淡出，
                // 否则歌手页已经让位、它还浮在下一层页面上（用户 2026-11-18）。
                .graphicsLayer {
                    // 2026-12-10 用户截图（两颗返回键重叠）：本节点在共享 overlay（z=10）
                    // 里，不吃父页容器的 -0.3w×专辑列表进度位移 —— 列表子页滑上来后它
                    // 原地不动、和子页自己的返回键叠在一起。这里按同一进度让位：淡出
                    // （子页有它自己的返回键）+ 在 overlay 模式下跟随父页一起左移。
                    val listP = albumListProgress.floatValue
                    alpha = overlay.backAlphaDraw() * (1f - listP).coerceIn(0f, 1f)
                    if (overlay != null) translationX = -0.3f * size.width * listP
                    if (com.shiyin.music.ui.AnimProbe.enabled) {
                        com.shiyin.music.ui.AnimProbe.record(
                            "artist:back",
                            mapOf("alpha" to alpha),
                        )
                    }
                },
        ) {
            Staggered(
                overlay?.phase, index = 0, total = minOf(4 + (artistTracks?.size ?: 0), 12),
                enabled = overlay != null,
                modifier = Modifier.fillMaxWidth().height(48.dp),
                exitDelayF = 0f, exitDurF = 0.18f,
            ) {
            if (overlay?.pageActive != false) {
            Box(
                Modifier.align(Alignment.CenterStart).padding(start = 12.dp)
                    .size(40.dp)
                    .clickable {
                        if (overlay != null) {
                            overlay.onBack()
                        } else {
                            vm.artistKey = null; vm.artistMerge = false
                            // v1.3.3 返回恢复:歌手页返回键——完整退出则清歌手快照(下次进入
                            // 从顶部开始)+ 回原 tab。
                            if (vm.albumKey == null && vm.plId == null) vm.clearArtistUiState()
                            vm.restoreTabIfDrillFullyClosed()
                        }
                    },
                contentAlignment = Alignment.Center,
            ) {
                Box(Modifier.fillMaxSize()
                    .graphicsLayer { alpha = (1f - collapseProgress).coerceIn(0f, 1f) }
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.30f))
                ) {}
                OIcon(
                    Lucide.ChevronLeft, 24.dp,
                    androidx.compose.ui.graphics.lerp(
                        if (avatarUrl.isNotBlank()) Color.White else c.text,
                        c.text,
                        collapseProgress,
                    ),
                )
            }
            }
        }
        }

        // ── 5 Single Title: 单 Text overlay, graphicsLayer 一镜到底 ──
        // 布局位置=展开(写真左下, Box 中心 heroH-36); graphicsLayer deferred 读 collapseProgress:
        // translationY→顶栏中心, translationX→屏幕水平中心, scale→折叠字号; 全程 alpha=1 无交叉淡入。
        Box(
            Modifier.fillMaxWidth().height(56.dp)
                .offset(y = with(density) { (titleExpandedCenterY - 28.dp.toPx()).toDp() })
                .padding(start = 16.dp, end = 12.dp)
                .then(
                    if (overlay != null) with(requireNotNull(sharedScope)) {
                        // 写真在共享 overlay 里；标题必须同层且 z 更高。
                        //
                        // 2026-11-15：**有尾部层时**（长名、且正在飞行）标题必须压到
                        // 封面飞行体（z=7）之上 —— 否则写真飞行体把真实标题整块盖住，
                        // 尾部按 tailAlpha 淡入也看不见，落地撤掉飞行体后第二行才一次性
                        // 出现（用户报"飞行文字抽动/变化"；实测落地帧墨迹包围盒
                        // +214px 宽 / +36px 高）。返回键/操作栏仍是 z=10，标题不会盖过它们。
                        // 短名（titleFly==null）保持原层级，行为不变。
                        Modifier.renderInSharedTransitionScopeOverlay(
                            zIndexInOverlay = if (overlay?.titleFly != null) 8.5f else 5f,
                            renderInOverlay = { (overlay?.hoist ?: true) && !vm.tabSwitching &&
                                // 2026-12-10 用户复报⑤（截图：专辑列表页中间飘着 ⋮ 随机 ▶
                                // 一组按钮 = 歌手页操作栏）：歌手页提到共享 overlay 的元素
                                // （操作栏/返回键/标题）在"专辑列表子页"打开期间一律不许
                                // 画在 overlay —— 子页是独立页面，不能沾歌手页任何元素。
                                // 用动画进度而非布尔：关闭列表时等子页滑走再恢复层级，避免
                                // 关闭途中父页控件突然压在还在滑出的子页上。
                                albumListProgress.floatValue < 0.02f },
                        )
                    } else Modifier
                ),
            contentAlignment = Alignment.CenterStart,
        ) {
            if (overlay?.pageActive != false) {
            // 2026-11：长名终态允许 2–3 行（文字飞行按真实换行分段）；短名仍是一行。
            val artistTitleLc = remember { intArrayOf(0) }
            // 2026-11-17：这一端真实文字的完整样式（fontFamily 等）。歌手页大字没有显式
            // fontFamily（主题默认字体），飞行体若仍按 Figtree 画，落地那一帧整块换字。
            val artistHeroStyle = remember {
                androidx.compose.runtime.mutableStateOf<androidx.compose.ui.text.TextStyle?>(null)
            }
            val artistTitleAvailW = with(density) { (screenW - 28.dp.toPx()) }
            val artistTitleLineHeightSp = expandedFontSize * 1.1f
            val artistTitleBounds = remember { floatArrayOf(0f, 0f, 0f, 0f) }
            // 标题飞行的共享切分（与专辑/歌单标题同一套）：飞行体只画起点放得下的前缀，
            // 尾部由这里按 tailAlpha 画 —— 歌手页此前没接这条通道，长名（如 Dirty Moss
            // 从窄源飞来）全程只见前缀，落地才整名复现（用户 2026-11-14 录屏 V1-4）。
            val artistTitleFly = overlay?.titleFly
            val artistTitlePrefixLen = artistTitleFly?.prefixLen?.coerceIn(0, name.length) ?: 0
            // 写真地址已知、位图尚在解码时也必须按白字准备；否则首帧把
            // c.text 写入真实样式和飞行锚点，图片到达后仍沿用深色。
            val artistTitleBaseColor = androidx.compose.runtime.remember(avatarUrl, c.text) {
                androidx.compose.runtime.derivedStateOf {
                    androidx.compose.ui.graphics.lerp(
                        if (avatarUrl.isNotBlank()) Color.White else c.text,
                        c.text,
                        collapseProgress,
                    )
                }
            }
            // 歌手页离开组合 ⇒ 注销 hero 锚点（返回飞行只认当前可见页面上的锚点）。
            // 按实例归属：只有自己登记的那一份才删（见 Album 同名注释）。
            val heroAnchorOwner = remember { Any() }
            val latestHeroName = androidx.compose.runtime.rememberUpdatedState(name)
            androidx.compose.runtime.DisposableEffect(Unit) {
                onDispose {
                    vm.dropArtistNameAnchor(
                        latestHeroName.value, com.shiyin.music.ui.ArtistRole.Hero, heroAnchorOwner,
                    )
                }
            }
            Text(
                if (artistTitleFly == null) androidx.compose.ui.text.AnnotatedString(name)
                else androidx.compose.ui.text.AnnotatedString.Builder(name).apply {
                    if (artistTitlePrefixLen > 0) {
                        addStyle(
                            androidx.compose.ui.text.SpanStyle(
                                color = androidx.compose.ui.graphics.Color.Transparent,
                            ),
                            0, artistTitlePrefixLen,
                        )
                    }
                    addStyle(
                        androidx.compose.ui.text.SpanStyle(
                            color = artistTitleBaseColor.value.copy(alpha = artistTitleFly.tailAlpha),
                        ),
                        artistTitlePrefixLen, name.length,
                    )
                }.toAnnotatedString(),
                color = artistTitleBaseColor.value,
                fontWeight = FontWeight.SemiBold,
                fontSize = expandedFontSize.sp,
                lineHeight = artistTitleLineHeightSp.sp,
                maxLines = 3,
                softWrap = true,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Start,
                modifier = Modifier
                    // 控件是否**真的组合出来**的探针：外层 Box 的探针（artist:btn/back）
                    // 在 pageActive 门之外，底层那份页面上照样记 alpha=1，
                    // 查"落地时名字/按钮不在"会假绿（实测踩过）。这一笔在大字里面。
                    .graphicsLayer {
                        if (com.shiyin.music.ui.AnimProbe.enabled) {
                            com.shiyin.music.ui.AnimProbe.record("artist:titleOn", mapOf("on" to 1f))
                        }
                    }
                    .onGloballyPositioned { coords ->
                        val cx = coords.positionInWindow().x + coords.size.width / 2f
                        if (cx > 0f) titleExpandedCenterX = cx
                        if (overlay != null) {
                            val b = coords.boundsInRoot()
                            artistTitleBounds[0] = b.left
                            artistTitleBounds[1] = b.top
                            artistTitleBounds[2] = b.width
                            artistTitleBounds[3] = b.height
                            // 标题的「视觉位置」= 布局位 + 折叠位移。滚动到顶部栏时若仍旧报展开位,
                            // 返回飞行会落到页面中部、再瞬移到顶栏（半透明大字残影）。
                            val p = collapseProgress
                            val dx = if (titleExpandedCenterX > 0f)
                                (screenW / 2f - titleExpandedCenterX) * p else 0f
                            val dy = (titleCollapsedCenterY - titleExpandedCenterY) * p
                            // 2026-12-09（任务 D①）：名字在折叠态由 graphicsLayer 的 scale 缩到 16sp，
                            // 但锚点此前只平移、不缩放 —— 飞行体按展开字号画，落地才被缩成小字，
                            // 用户看到"先飞大再缩小"。锚点同步缩放后，折叠态进入/退出都按真实字高飞。
                            val anchorScale = 1f + (titleScale - 1f) * p
                            val anchorCx = b.left + dx + b.width / 2f
                            val anchorCy = b.top + dy + b.height / 2f
                            // 2026-11-15：歌手名飞行锚点按「实体+角色」登记（artist|<名>|hero），
                            // 进入/退出共用这一条；颜色/字重/行高都是这一端真实值，飞行体
                            // 按它排版一次并在 p=1 与稳态逐像素重合。
                            vm.putArtistNameAnchor(
                                name, com.shiyin.music.ui.ArtistRole.Hero,
                                com.shiyin.music.ui.ArtistNameAnchor(
                                    rect = androidx.compose.ui.geometry.Rect(
                                        anchorCx - b.width * anchorScale / 2f,
                                        anchorCy - b.height * anchorScale / 2f,
                                        anchorCx + b.width * anchorScale / 2f,
                                        anchorCy + b.height * anchorScale / 2f,
                                    ),
                                    fontSizeSp = expandedFontSize * anchorScale,
                                    color = artistTitleBaseColor.value,
                                    weight = androidx.compose.ui.text.font.FontWeight.SemiBold,
                                    lineHeightSp = artistTitleLineHeightSp * anchorScale,
                                    maxLines = if (p > 0.5f) 1 else 3,
                                    availWidthPx = artistTitleAvailW,
                                    style = artistHeroStyle.value,
                                ),
                                heroAnchorOwner,
                            )
                            overlay.onTitleAnchor(
                                com.shiyin.music.ui.TextAnchor(
                                    anchorCx - b.width * anchorScale / 2f,
                                    anchorCy - b.height * anchorScale / 2f,
                                    b.width * anchorScale, b.height * anchorScale,
                                    expandedFontSize * anchorScale,
                                    lineHeightSp = artistTitleLineHeightSp * anchorScale,
                                    maxLines = if (p > 0.5f) 1 else 3,
                                    availWidthPx = artistTitleAvailW,
                                    style = artistHeroStyle.value,
                                )
                            )
                        }
                    }
                    .graphicsLayer {
                        // 有尾部层（titleFly）时标题本体不能整块隐藏：前缀由飞行体画，
                        // 尾部就靠这里画（与 AlbumDetail 的 titleAlphaNow 同一判据）。
                        //
                        // 2026-12-09（第2轮）：名字-only 飞行（播放页→已折叠/已展开的本歌手页）
                        // 期间，落点这份真实歌手名必须**空着**。它是"过渡元素"的终点，
                        // 只有飞行体真正落地那一帧才允许出现；此前它一直按 alpha=1 画着，
                        // 用户看到"还没落地落点已经有名字了"（两张截图：折叠态顶栏居中、
                        // 展开态写真左下）。飞行体在 p=1 那一帧仍在画，下一帧 VM 清空
                        // nameOnlyFlight，这里同帧恢复 —— 无缝交接，不会闪空。
                        val nameFlightGhost = vm.nameOnlyFlight
                        // 专辑列表子页展开时让位（2026-12-10 用户截图：两个 Dirty Moss
                        // 重叠 —— 标题在共享 overlay 里，不吃父页容器的 -0.3w 位移）。
                        val listP = albumListProgress.floatValue
                        alpha = (if (overlay?.titleHidden == true && artistTitleFly == null) 0f else 1f) *
                            (if (nameFlightGhost != null) 0f else 1f) *
                            overlay.contentAlphaDraw() *
                            (1f - listP).coerceIn(0f, 1f)
                        val p = collapseProgress
                        val tx = if (titleExpandedCenterX > 0f) (screenW / 2f - titleExpandedCenterX) * p else 0f
                        val ty = (titleCollapsedCenterY - titleExpandedCenterY) * p
                        if (overlay != null && com.shiyin.music.ui.AnimProbe.enabled) {
                            com.shiyin.music.ui.AnimProbe.record(
                                "detail:title",
                                mapOf(
                                    "fontSizeSp" to expandedFontSize,
                                    "lineHeightSp" to artistTitleLineHeightSp,
                                    "lineCount" to artistTitleLc[0].toFloat(),
                                    "alpha" to alpha,
                                    "x" to artistTitleBounds[0] + tx,
                                    "y" to artistTitleBounds[1] + ty,
                                    "w" to artistTitleBounds[2], "h" to artistTitleBounds[3],
                                ),
                            )
                        }
                        translationY = ty
                        // v1.2.1: titleExpandedCenterX 未测量(≤0,首帧/onGloballyPositioned 未触发)时
                        // 不平移——否则 translationX=screenW/2*p 会把标题左边缘推到屏幕中线,
                        // 右半截被外层 clipToBounds 裁切(短名如 HOYO-Mix 末尾 x 丢失即此因)。
                        // overlay 模式再叠加专辑列表进度位移（与父页容器同一条曲线）。
                        translationX = if (overlay != null) tx - 0.3f * size.width * listP else tx
                        // animation.core 的 Float lerp 是 internal 不可访问,手写等价插值: 1+(target-1)*p
                        val s = 1f + (titleScale - 1f) * p
                        scaleX = s
                        scaleY = s
                    },
                onTextLayout = { artistTitleLc[0] = it.lineCount; artistHeroStyle.value = it.layoutInput.style },
            )
            }
        }
        }
        }
        val openDensity = androidx.compose.ui.platform.LocalDensity.current
        ArtistAlbumList(
            vm = vm,
            artistName = name,
            albums = albums.associate { it.key to it.value },
            onBack = { if (overlay == null) showAllAlbums = false else vm.closeArtistAlbumList() },
            visible = albumListVisible,
            onProgress = { albumListProgress.floatValue = it },
            listState = albumListState,
            // 2026-12-13：与上面专辑栏点卡**同一条做法**——点开专辑的这一刻先把歌手页
            // 各处滚动位（含展开列表的纵向位置）写进快照，再去开专辑。否则歌手页在
            // 转场里被提升/重建时读到的还是 0/0，展开列表瞬间跳回顶部，退出时专辑封面
            // 没有落点（用户实测"动画抽搐"）。
            onOpenAlbum = { albKey ->
                vm.saveArtistUiState(
                    name,
                    com.shiyin.music.ui.ArtistUiState(
                        albumListVisible, songCap,
                        listState.firstVisibleItemIndex,
                        listState.firstVisibleItemScrollOffset,
                        albumRailState.value,
                        albumListState.firstVisibleItemIndex,
                        albumListState.firstVisibleItemScrollOffset,
                    ),
                )
                val rowWidthPx = with(openDensity) { 56.dp.toPx() }
                if (overlay != null) {
                    vm.openAlbumFromArtistFlight(albKey, rowWidthPx, 6f)
                } else {
                    vm.openAlbumFromInPageArtist(albKey, rowWidthPx, 6f)
                }
            },
        )
    }
    // v1.2.0 #6: 管理归属改 AlertDialog（参考专辑编辑样式，完成键恒显）
    if (vm.artistMerge) ArtistMergeDialog(vm = vm, name = name)
    if (vm.artistPhotoPickerFor == name) ArtistPhotoPickerDialog(vm = vm, name = name)
}

// ── artist action bar (圆形播放 + 随机播放 + ⋯ 菜单) ───────────────────────────
// 管理归属/选择写真等收进 ⋯ 菜单，避免操作栏杂乱。
@Composable
private fun ArtistActionBar(vm: MainViewModel, name: String, tracks: List<Track>, modifier: Modifier = Modifier) {
    val c = LocalOrganic.current
    var menuOpen by remember { mutableStateOf(false) }
    Row(
        modifier.padding(vertical = 10.dp),
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // 更多菜单: 纯图标(橙色);弹主题化 AlertDialog(非白底 DropdownMenu)——选择写真/管理归属。
        Box(contentAlignment = Alignment.Center) {
            Box(
                Modifier.size(44.dp).clickable { menuOpen = true },
                contentAlignment = Alignment.Center,
            ) { OIcon(Lucide.MoreVertical, 22.dp, c.accent) }
            if (menuOpen) {
                androidx.compose.material3.AlertDialog(
                    onDismissRequest = { menuOpen = false },
                    containerColor = c.surface,
                    title = { Text("更多操作", style = body(15f, FontWeight.ExtraBold, c.text)) },
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            // 2026-10-21 图标审查第 2 轮：原为 `User`（人像）→ 人像+放大镜（找图）。
                            MenuAction("选择写真", Lucide.UserRoundSearch) { menuOpen = false; vm.openArtistPhotoPicker(name) }
                            // 2026-10-21 图标审查：原为 `Users`（一群体人像，说的是"人"）→
                            // `user-round-cog`（人像+齿轮＝"管理这一位"）。
                            MenuAction("管理归属", Lucide.UserRoundCog) { menuOpen = false; vm.artistMerge = !vm.artistMerge }
                        }
                    },
                    confirmButton = {},
                )
            }
        }
        // 随机播放: 纯图标,橙色(统一风格)。队列=歌手全集且带 artist: key(resyncQueue 保持范围)
        Box(
            Modifier.size(44.dp).clickable { vm.playRandom(tracks.map { it.id }, "artist:$name") },
            contentAlignment = Alignment.Center,
        ) { OIcon(Lucide.Shuffle, 22.dp, c.accent) }
        // 主播放键: 实心圆形强调色(放大,视觉主按钮,最右); shadow 悬浮立体感(胶布贴)
        // v1.3.2: 走 playArtist(歌手全集队列),不是全局 play(全库队列)
        // 2026-11-17 用户报障:起播曲应为**热度最高**的那首,而不是列表第一首(最近录入)。
        Box(
            Modifier.size(52.dp).shadow(8.dp, CircleShape).clip(CircleShape).background(c.accent)
                .clickable {
                    val hottest = tracks.maxByOrNull { vm.heatCountFor(it.id) }
                    hottest?.let { vm.playArtist(name, it.id) }
                },
            contentAlignment = Alignment.Center,
        ) { OIcon(Lucide.Play, 24.dp, c.bg) }
    }
}

/**
 * 写真选择器共用的「横滑专辑候选 + 本地图片/链接」区域。
 * 歌手、歌单、专辑只提供候选与保存动作，布局不在各处重写。
 */
@Composable
internal fun AlbumCoverPickerContent(
    candidates: List<Track>,
    selectedAlbumId: Long? = null,
    onCandidate: (Track) -> Unit,
    onPickLocal: () -> Unit,
    onSaveUrl: (String) -> Unit,
) {
    val c = LocalOrganic.current
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (candidates.isNotEmpty()) {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                candidates.forEach { track ->
                    CoverArt(
                        track,
                        64.dp,
                        RoundedCornerShape(8.dp),
                        fontSize = 22,
                        modifier = Modifier
                            .shadowSm(RoundedCornerShape(8.dp))
                            .then(
                                if (track.albumId == selectedAlbumId)
                                    Modifier.border(2.dp, c.accent, RoundedCornerShape(8.dp))
                                else Modifier
                            )
                            .clickable { onCandidate(track) },
                    )
                }
            }
        }
        var linkUrl by remember { mutableStateOf("") }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(
                Modifier.size(40.dp).clip(CircleShape).background(c.n200).clickable(onClick = onPickLocal),
                contentAlignment = Alignment.Center,
            ) { OIcon(Lucide.Plus, 20.dp, c.text) }
            androidx.compose.material3.OutlinedTextField(
                value = linkUrl,
                onValueChange = { linkUrl = it },
                label = { Text("图片链接", style = body(12f, FontWeight.Normal, c.n500)) },
                singleLine = true,
                modifier = Modifier.weight(1f),
                textStyle = body(13f, FontWeight.Normal, c.text),
                colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
                    focusedTextColor = c.text, unfocusedTextColor = c.text, cursorColor = c.accent,
                    focusedBorderColor = c.accent, unfocusedBorderColor = c.n400,
                    focusedLabelColor = c.accent, unfocusedLabelColor = c.n500,
                ),
            )
            androidx.compose.material3.TextButton(onClick = {
                if (linkUrl.isNotBlank()) onSaveUrl(linkUrl.trim())
            }) { Text("保存", style = body(14f, FontWeight.Bold, c.accent)) }
        }
    }
}

// ── artist photo picker (选择写真) ─────────────────────────────────────────
// 并行取所有源候选写真(各源 1 张),用户选一张→setArtistImageOverride 写覆盖(永久,
// 旧覆盖被替换)→artistImages 自动刷新;「恢复自动」=清覆盖回退自动源。
@Composable
private fun ArtistPhotoPickerDialog(vm: MainViewModel, name: String) {
    val c = LocalOrganic.current
    val candidates = vm.artistImageCandidates
    // 2026-12: 「框选」子页面开关（纵向位置裁剪）。与选择写真弹窗互斥显示。
    var cropOpen by remember(name) { mutableStateOf(false) }
    // v1.2.0 #6: 选本地文件作写真(拷到 app 内部存储持久化)
    val localPicker = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia()
    ) { uri -> if (uri != null) { vm.setArtistImageFromFile(name, uri); vm.artistPhotoPickerFor = null } }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = { vm.artistPhotoPickerFor = null },
        containerColor = c.surface,
        title = { Text("选择写真", style = body(15f, FontWeight.ExtraBold, c.text)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                // v1.2.0 #6: 该歌手旗下专辑封面(横向滚动,可选用作写真)
                val albumCoverTracks = remember(name) {
                    vm.albumsMap().entries.filter { e ->
                        vm.albumArtistSet(e.value).contains(name) &&
                        classifyAlbum(e.value) != AlbumCategory.Compilation
                    }.map { it.value.first() }.distinctBy { it.albumId }
                }
                AlbumCoverPickerContent(
                    candidates = albumCoverTracks,
                    onCandidate = {
                        vm.setArtistImageFromAlbumCover(name, it)
                        vm.artistPhotoPickerFor = null
                    },
                    onPickLocal = {
                        localPicker.launch(androidx.activity.result.PickVisualMediaRequest(androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                    onSaveUrl = {
                        vm.setArtistImageOverride(name, it)
                        vm.artistPhotoPickerFor = null
                    },
                )
                // 候选写真(各源并行增量返回)+ 搜索进度
                val pending = vm.artistPickerPending
                val total = vm.artistPickerTotal
                if (pending > 0) {
                    Text("搜索中… 已完成 ${total - pending}/${total} 源", style = body(12f, FontWeight.Normal, c.n500), modifier = Modifier.padding(vertical = 4.dp))
                }
                if (candidates.isEmpty() && pending > 0) {
                    Text("正在搜索候选写真…", style = body(13f, FontWeight.Normal, c.n500), modifier = Modifier.padding(vertical = 8.dp))
                } else if (candidates.isEmpty()) {
                    Text("未找到候选写真，可粘贴链接或选本地文件。", style = body(13f, FontWeight.Normal, c.n500), modifier = Modifier.padding(vertical = 8.dp))
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.heightIn(max = 260.dp).verticalScroll(rememberScrollState())) {
                        candidates.forEach { img ->
                            Row(
                                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable {
                                    vm.setArtistImageOverride(name, img.url); vm.artistPhotoPickerFor = null
                                }.padding(4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                val bmp = rememberCandidateArt(img.url, 72.dp)
                                Box(Modifier.size(72.dp).clip(RoundedCornerShape(8.dp)).background(c.n200), contentAlignment = Alignment.Center) {
                                    if (bmp != null) Image(bmp, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) else OIcon(Lucide.User, 28.dp, c.n400)
                                }
                                Column(Modifier.weight(1f)) {
                                    Text(img.source, style = body(13f, FontWeight.Bold, c.text), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    if (img.imageType.isNotBlank()) Text(img.imageType, style = body(11f, FontWeight.Normal, c.n500), maxLines = 1)
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            DialogActionsRow(
                listOf(
                    DialogAction("取消") { vm.artistPhotoPickerFor = null },
                    // 2026-12: 纵向框选入口（最右侧次操作，与主操作「恢复自动」并用同排）。
                    DialogAction("框选") {
                        if (vm.artistImage(name).isNotBlank()) cropOpen = true
                        else vm.showToast("先选一张写真再框选", null)
                    },
                    DialogAction("恢复自动", emphasized = true) {
                        vm.clearArtistImageAndBias(name)
                        vm.artistPhotoPickerFor = null
                    },
                )
            )
        },
    )
    // 2026-12: 上下框选页（全屏 Dialog）。取消只回选择写真弹窗；确认保存后
    // 连选择写真弹窗一起关掉，直接回到歌手页看效果（用户："方便看更改情况"）。
    val cropUrl = vm.artistImage(name)
    if (cropOpen && cropUrl.isNotBlank()) {
        ArtistPhotoCropDialog(
            imageUrl = cropUrl,
            initialBias = vm.artistImageBiasOf(name),
            onDismiss = { cropOpen = false },
            onConfirm = { bias ->
                vm.setArtistImageBias(name, bias, preferOverrideUrl = cropUrl)
                cropOpen = false
                vm.artistPhotoPickerFor = null
            },
        )
    }
}

// ── artist photo crop dialog（上下框选 · 纵向位置裁剪）────────────────────────
// 2026-12 新增：「选择写真」底部「框选」打开。极简界面——只有整图 + 与歌手页写真
// 完全同宽高比的亮框（框外半透明深色遮罩）+ 底部「取消/确认」。上下拖动移动框选窗口，
// 严格限制在图片实际上下边界内；确认后保存 verticalBias（0f=顶部 0.5=居中 1f=底部）。
@Composable
private fun ArtistPhotoCropDialog(
    imageUrl: String,
    initialBias: Float,
    onDismiss: () -> Unit,
    onConfirm: (Float) -> Unit,
) {
    val c = LocalOrganic.current
    // 与歌手页同一取图链路（同一 URL → 首帧同步内存缓存命中，打开即成图）。
    val bmp = rememberCandidateArt(imageUrl.ifBlank { null }, 720.dp)
    val screenW = with(LocalDensity.current) { LocalConfiguration.current.screenWidthDp.dp.toPx() }
    // 框与歌手页写真栏位的宽高比完全一致（见 [artistImageSrcRect]）。
    val viewAspect = if (screenW > 0f) screenW / with(LocalDensity.current) { artistHeroH.toPx() } else 1f
    var bias by remember { mutableFloatStateOf(initialBias.coerceIn(0f, 1f)) }
    // 用户本次是否动过——动过之后图解码完成也不重置，防止把已拖好的位置弹回。
    var userMoved by remember { mutableStateOf(false) }
    androidx.compose.ui.window.Dialog(
        onDismissRequest = onDismiss,
        properties = androidx.compose.ui.window.DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            Column(Modifier.fillMaxSize().navigationBarsPadding()) {
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    if (bmp == null) {
                        // 图还没解码出来（极短窗口）：不显示任何文字，只有底色。
                        Box(Modifier.fillMaxSize())
                    } else {
                        // 图就绪：只有用户还没动过时才按已保存偏移重算一次（remember 只认
                        // 图像尺寸/栏位比，不认后来才刷新的 DataStore 值）。
                        androidx.compose.runtime.LaunchedEffect(bmp) {
                            if (!userMoved) bias = initialBias.coerceIn(0f, 1f)
                        }
                        ArtistPhotoCropContent(
                            bmp = bmp,
                            bias = bias,
                            viewAspect = viewAspect,
                            onChange = { d ->
                                userMoved = true
                                bias = (bias + d).coerceIn(0f, artistImageBiasMax(bmp.width, bmp.height, viewAspect))
                            },
                        )
                    }
                }
                // 底部操作栏：仅「取消」「确认」，与弹窗暖色调按钮一致。
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.End),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    androidx.compose.material3.TextButton(onClick = onDismiss) {
                        Text("取消", style = body(14f, FontWeight.Normal, Color.White.copy(alpha = 0.8f)))
                    }
                    androidx.compose.material3.TextButton(onClick = { onConfirm(bias) }) {
                        Text("确认", style = body(14f, FontWeight.Bold, c.accent))
                    }
                }
            }
        }
    }
}

/**
 * 整图 + 框选窗口的绘制与拖动。布局：整图按 contain 铺满可用区域；框窗口 = 图片宽 ×
 * (图片宽 / viewAspect)，高与歌手页写真栏位同宽高比，纵向按 [bias] 在图片内移动。
 * 拖动换算：窗口在屏幕上的可移动像素量 ≠ bias 的 0~1 —— 按实际余量归一，拖到底恰好贴边。
 */
@Composable
private fun ArtistPhotoCropContent(
    bmp: androidx.compose.ui.graphics.ImageBitmap,
    bias: Float,
    viewAspect: Float,
    onChange: (Float) -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
        val availW = constraints.maxWidth.toFloat()
        val availH = constraints.maxHeight.toFloat()
        if (availW <= 0f || availH <= 0f || bmp.width <= 0 || bmp.height <= 0) return@BoxWithConstraints
        // 整图 contain 尺寸。
        val imgAspect = bmp.width.toFloat() / bmp.height.toFloat()
        val imgW = minOf(availW, availH * imgAspect)
        val imgH = imgW / imgAspect
        // 框窗口尺寸：宽 = 图片宽；高按歌手页写真栏位宽高比。
        val winW = imgW
        val winH = winW / viewAspect
        val maxShift = (imgH - winH).coerceAtLeast(0f)
        val shift = maxShift * bias.coerceIn(0f, 1f)
        // 交互口径（2026-12 用户："向上拉结果范围往下跑"）：**图固定、亮框随手走**。
        // 手指上移（dy<0）= 框往上 = bias 减小；框的移动范围被夹死在
        // [0, imgH-winH]，本来就出不了图片边界，不会出现"拖出图片"。
        BoxWithConstraints(
            Modifier
                .size(with(LocalDensity.current) { imgW.toDp() }, with(LocalDensity.current) { imgH.toDp() })
                .pointerInput(Unit) {
                    detectDragGestures(
                        onDragStart = {},
                        onDrag = { change, dragAmount ->
                            change.consume()
                            if (maxShift > 0f) onChange(dragAmount.y / maxShift)
                        },
                    )
                },
        ) {
            androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
                drawImage(
                    image = bmp,
                    srcOffset = androidx.compose.ui.unit.IntOffset.Zero,
                    srcSize = androidx.compose.ui.unit.IntSize(bmp.width, bmp.height),
                    dstOffset = androidx.compose.ui.unit.IntOffset.Zero,
                    dstSize = androidx.compose.ui.unit.IntSize(
                        size.width.toInt().coerceAtLeast(1),
                        size.height.toInt().coerceAtLeast(1),
                    ),
                )
                // 框外半透明深色遮罩：上下两块矩形拼成。
                val winTop = shift
                val winBottom = shift + winH
                val dark = Color.Black.copy(alpha = 0.62f)
                if (winTop > 0f) drawRect(dark, topLeft = Offset(0f, 0f), size = androidx.compose.ui.geometry.Size(size.width, winTop))
                if (winBottom < size.height) drawRect(dark, topLeft = Offset(0f, winBottom), size = androidx.compose.ui.geometry.Size(size.width, size.height - winBottom))
                drawRect(
                    color = Color.White.copy(alpha = 0.85f),
                    topLeft = Offset(0f, winTop),
                    size = androidx.compose.ui.geometry.Size(size.width, winH),
                    style = androidx.compose.ui.graphics.drawscope.Stroke(width = 2.dp.toPx()),
                )
            }
        }
    }
}

// ── artist merge dialog（参考专辑编辑 AlertDialog 样式；完成键恒显，无选择时置灰）─
@Composable
private fun ArtistMergeDialog(vm: MainViewModel, name: String) {
    val c = LocalOrganic.current
    val candidates = vm.artistsMap().keys.filter { it != name }
    var selected by remember { mutableStateOf(setOf<String>()) }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = { vm.artistMerge = false },
        containerColor = c.surface,
        title = { Text("合并歌手到「$name」", style = body(15f, FontWeight.ExtraBold, c.text)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "勾选其他歌手（可多选），他们名下的歌曲与专辑会全部归入「$name」。同一歌手被识别成多个名字时用（如 fujiikaze / 藤井风）。可在「设置 · 歌手合并记录」撤销。",
                    style = body(12f, FontWeight.Normal, c.n600).copy(lineHeight = 18.sp),
                )
                if (candidates.isEmpty()) {
                    Text("（暂无其他歌手可合并）", style = body(13f, FontWeight.Normal, c.n500))
                } else {
                    Column(
                        Modifier.fillMaxWidth().heightIn(max = 320.dp).verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        candidates.chunked(2).forEach { row ->
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                row.forEach { cand ->
                                    val isSelected = cand in selected
                                    Box(
                                        Modifier
                                            .clip(RoundedCornerShape(999.dp))
                                            .background(if (isSelected) c.a100 else c.s200)
                                            .border(if (isSelected) 1.5.dp else 0.dp, if (isSelected) c.a700 else Color.Transparent, RoundedCornerShape(999.dp))
                                            .clickable { selected = if (isSelected) selected - cand else selected + cand }
                                            .padding(horizontal = 15.dp, vertical = 9.dp),
                                    ) {
                                        Text(cand, style = body(13f, FontWeight.Bold, if (isSelected) c.a700 else c.s900), maxLines = 1)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            DialogActionsRow(
                listOf(
                    DialogAction("取消") { vm.artistMerge = false },
                    DialogAction(
                        if (selected.isNotEmpty()) "完成（${selected.size}）" else "完成",
                        emphasized = true,
                        enabled = selected.isNotEmpty(),
                    ) {
                        selected.forEach { vm.mergeArtist(it, name) }
                        selected = emptySet()
                        vm.artistMerge = false
                    },
                )
            )
        },
    )
}

/**
 * 音乐库**内部**路由深度：只用来判断转场方向（`root` → 详情 = 前进，详情 → `root` = 后退）。
 * 详情之间（专辑 ↔ 歌手）深度相同 → 视为前进，方向一致即可，不需要更细。
 * 与 AppRoot 的 `routeDepth` 同构，但作用域是库内子路由，故各留一份。
 */
private fun libRouteDepth(key: String): Int = if (key == "root") 0 else 1
