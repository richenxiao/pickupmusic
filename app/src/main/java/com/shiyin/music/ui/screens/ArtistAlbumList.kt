package com.shiyin.music.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.spring
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.shiyin.music.MainViewModel
import com.shiyin.music.data.Track
import com.shiyin.music.ui.components.CoverArt
import com.shiyin.music.ui.components.OIcon
import com.shiyin.music.ui.components.PillButton
import com.shiyin.music.ui.components.body
import com.shiyin.music.ui.components.heading
import com.shiyin.music.ui.components.shadowSm
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import com.shiyin.music.ui.icons.Lucide
import com.shiyin.music.ui.theme.LocalOrganic
import com.shiyin.music.ui.theme.OrganicColors
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Full album list for an artist, with classification (Single/EP/Album).
 *
 * v1.3.3b 改版(定调):
 *  - 去掉「最新优先/最早优先」切换 → 改「编辑」按钮:编辑模式下手动拖拽排序 +
 *    「AI 排时间」按钮(联网取各专辑/EP/单曲发布时间,按时间先后排)。
 *  - 分类隔行已区分专辑/EP/单曲 → 行下不再标「XX类型 XX首」,改标 20XX(年份,
 *    无日期不标)。
 *  - 顺序优先级:手动排序(artist_album_order 表)> 发布日期 > 专辑名。
 */
@Composable
fun ArtistAlbumList(
    vm: MainViewModel,
    artistName: String,
    albums: Map<String, List<Track>>,
    onBack: () -> Unit,
    visible: Boolean = true,
    modifier: Modifier = Modifier,
    onProgress: ((Float) -> Unit)? = null,
    /** 2026-12-13：列表滚动位由父页持有（memory by 歌手快照），这里只负责接线与写回。 */
    listState: androidx.compose.foundation.lazy.LazyListState =
        androidx.compose.foundation.lazy.rememberLazyListState(),
    /**
     * 2026-12-13：点某张专辑。**必须在调用方先写快照再开专辑**——与横向专辑栏点卡
     * 同一条做法。展开列表在页内分支（overlay==null）没有持续写快照的 watcher，若这里
     * 直接 open，歌手页被提升/重建时读到旧快照（0/0）⇒ 列表在转场首帧跳回顶部，
     * 退出时专辑封面没有落点、动画抽搐（用户实测）。
     */
    onOpenAlbum: (String) -> Unit,
) {
    val c = LocalOrganic.current
    var editMode by remember { mutableStateOf(false) }
    var aiBusy by remember { mutableStateOf(false) }
    var aiStatus by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    // 订阅日期缓存(加载完/AI 写回后 bump)
    vm.albumDateRevision
    // v1.3.3b review#B1: 拖拽会话的本地顺序——saveArtistAlbumOrder 经 launch(Main)
    // 异步写 state,连续换位时回读可能拿不到刚写的值(竞态错位)。拖拽中直接读
    // dragOrder(本地同步状态),AI 排完/无拖拽时回读 VM。
    var dragOrder by remember(artistName) { mutableStateOf<List<String>?>(null) }
    val manualOrder = dragOrder ?: vm.artistAlbumOrders[artistName]

    // v9: manual type overrides (album_info_override.type) — Album → 专辑, etc.
    val typeOverrides = remember(vm.albumInfoOverrides) {
        vm.albumInfoOverrides
            .filterValues { it.type.isNotBlank() }
            .mapValues { (_, v) -> v.type }
    }

    // Classify (排序在下面按 manualOrder/date 重排,不再用 classifyAlbums 的内置排序)
    val classified = remember(albums, typeOverrides, vm.albumDateRevision, manualOrder) {
        val flat = albums.map { (key, tracks) ->
            val first = tracks.first()
            ClassifiedAlbum(
                key = key,
                tracks = tracks,
                category = classifyAlbum(tracks, first.albumId.takeIf { it > 0 }?.let { typeOverrides[it] }),
                firstTrack = first,
                trackCount = tracks.size,
                totalMinutes = (tracks.sumOf { it.durationSec } / 60).toInt(),
                releaseDate = if (first.albumId > 0) vm.albumDateOf(first.albumId) else "",
            )
        }
        // 顺序:手动 > 日期(新→旧,最新发布在最上——与音乐平台作品列表一致的"栈"
        // 直觉;无日期沉底) > 名称
        if (manualOrder != null) {
            val pos = manualOrder.withIndex().associate { (i, k) -> k to i }
            flat.sortedBy { pos[it.key] ?: Int.MAX_VALUE }
        } else {
            val dated = flat.filter { it.releaseDate.isNotBlank() }.sortedByDescending { it.releaseDate }
            val undated = flat.filter { it.releaseDate.isBlank() }.sortedBy { it.firstTrack.album }
            dated + undated
        }
    }

    // Group by category for section display
    val grouped = remember(classified) {
        classified.groupBy { it.category }
    }

    // v1.3.3b: 编辑模式拖拽排序——跨分类整列换位(手动顺序作用于全列,分类只是
    // 视觉分区;拖到别的分类区间同样生效,按顺序串整体存)。行高 ≈ 64dp+16 间距。
    val allKeys = classified.map { it.key }
    val rowHeightPx = with(androidx.compose.ui.platform.LocalDensity.current) { 80.dp.toPx() }
    var dragKey by remember { mutableStateOf<String?>(null) }
    var dragDelta by remember { mutableStateOf(0f) }
    val haptic = LocalHapticFeedback.current
    var settleJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    // 拖动预览画在列表之上（列表按顺序绘制，后面的行会盖住抬起行；用独立覆盖层保证恒在最上）。
    val rowTops = remember { HashMap<String, Float>() }
    var containerTopPx by remember { mutableStateOf(0f) }
    var dragStartTopPx by remember { mutableStateOf(0f) }
    var dragAccumY by remember { mutableStateOf(0f) }

    val visibleState = remember(artistName) { androidx.compose.animation.core.MutableTransitionState(visible) }
    visibleState.targetState = visible
    val listTransition = androidx.compose.animation.core.updateTransition(visibleState, label = "artistAlbumList")
    val listProgress by listTransition.animateFloat(
        transitionSpec = { spring(dampingRatio = 1f, stiffness = 380f) },
        label = "artistAlbumListProgress",
    ) { if (it) 1f else 0f }
    androidx.compose.runtime.LaunchedEffect(listProgress) { onProgress?.invoke(listProgress) }
    AnimatedVisibility(
        visibleState = visibleState,
        // 2026-12-11 用户复报（截图：退出专辑栏时先出一大块纯米色背景、再"跳"回歌手页）：
        // 底色原来挂在 AnimatedVisibility 的**容器** modifier 上——容器不参与 enter/exit
        // 滑出动画，内容滑走后整屏米色原地停留到动画结束，看起来就是"经过一大片纯背景"。
        // 把底色移到滑动内容（LazyColumn）上，整页（底+内容）一起滑，退出时直接连着
        // 露出下面的歌手页（与进入方向对称，类似导航栏切页的连贯感）。
        modifier = modifier.fillMaxSize(),
        enter = slideInHorizontally(
            animationSpec = spring(dampingRatio = 1f, stiffness = 380f),
            initialOffsetX = { it },
        ),
        exit = slideOutHorizontally(
            animationSpec = spring(dampingRatio = 1f, stiffness = 380f),
            targetOffsetX = { it },
        ),
    ) {
    Box(
        Modifier
            .fillMaxSize()
            .background(c.bg)
            .statusBarsPadding(),
    ) {
    LazyColumn(
        state = listState,
        // v1.3.6: 歌手页(ArtistDetail)整体不加 statusBarsPadding(写真铺 y=0),
        // 专辑栏作为其子页要在自己这层补——否则返回键顶到状态栏与系统时间挤
        // (实测反馈的正是这个)。补齐后与专辑页(AppRoot 加过 statusBarsPadding
        // + contentPadding top 10dp)的顶部完全同构。
        // 2026-12-11：页面底色在这里（随滑动内容一起移动），见上方 AnimatedVisibility 注释。
        modifier = Modifier.fillMaxSize()
            .onGloballyPositioned { containerTopPx = it.boundsInRoot().top }
            .testTag("artist_album_full_list"),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 130.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // Header: back + artist name + ⋮ 菜单
        item {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                BackButton(onBack)
                Text(artistName, style = heading(24), modifier = Modifier.weight(1f))
                // v1.3.5: ⋮ 点开弹菜单(定调"编辑应该是弹出选择,不是把功能
                // 放到下面")。三项:AI 排时间(联网取发布日期自动排序)、手动拖拽排序
                // (进编辑模式,行首出拖拽手柄)、恢复自动排序(清手动序+日期重排)。
                // 手动模式下按钮变 ✕ 收起编辑。
                var menuOpen by remember { mutableStateOf(false) }
                Box {
                    Box(
                        Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(if (editMode) c.accent else androidx.compose.ui.graphics.Color.Transparent)
                            .clickable {
                                if (editMode) { editMode = false; aiStatus = null } else menuOpen = true
                            },
                        contentAlignment = Alignment.Center,
                    ) { OIcon(if (editMode) Lucide.Close else Lucide.MoreVertical, 18.dp, if (editMode) androidx.compose.ui.graphics.Color.White else c.text) }
                    // v1.3.6c: 菜单底色跟主题(dark 下 M3 默认白底刺眼)
                    androidx.compose.material3.DropdownMenu(menuOpen, { menuOpen = false }, containerColor = c.surface) {
                        androidx.compose.material3.DropdownMenuItem(
                            text = { Text("AI 排时间", style = body(13f, FontWeight.Normal, c.text)) },
                            onClick = {
                                menuOpen = false
                                if (aiBusy) return@DropdownMenuItem
                                aiBusy = true; aiStatus = null
                                scope.launch {
                                    // v1.5.0（2026-10-12 真机实测"点了没反应"）：原来没有 try/finally——
                                    // 只要这一趟抛异常（网络超时/解析失败/DB 异常），`aiBusy = false` 就永远
                                    // 执行不到 → **标志永久卡 true → 这个菜单项从此点不动，且连报错都没有**。
                                    // 现在无论成败都复位，并把失败原因显示出来。
                                    var n = 0
                                    var lastProgress = ""
                                    try {
                                        val triples = grouped.values.flatten().map {
                                            Triple(it.key, it.firstTrack.albumId, it.firstTrack.album)
                                        }
                                        n = vm.fetchArtistAlbumDates(artistName, triples) {
                                            lastProgress = it
                                            aiStatus = it
                                        }
                                    } catch (e: Throwable) {
                                        aiStatus = "获取失败：${e.javaClass.simpleName}${e.message?.let { " · ${it.take(60)}" } ?: ""}"
                                        android.util.Log.w("Agent", "albumDates[$artistName]: 异常 ${e.message}", e)
                                    } finally {
                                        aiBusy = false
                                    }
                                    dragOrder = null
                                    // v1.5.0 A59:实测反馈"点了经常没反应"——根因是**成功路径零反馈**:
                                    // 原来 n>0 就把状态行清空,而"全部专辑都已有日期、直接重排"这条
                                    // 最常走的分支里,顺序往往本来就对 → 界面毫无变化,读起来就是"没反应"。
                                    // 现在成功也给一句明确结果,3 秒后自动收起(失败时保留,让用户看清原因)。
                                    // v1.5.0（2026-10-12 真机实测"点了下方是空的"）：原来成功提示**3 秒后自动收起**，
                                    // 用户看到时已经消失 → 读成"毫无反应"。改为**保留到下次操作**，并区分两种情形：
                                    // 有专辑本来就有日期时，它是"直接重排、没联网"，说清楚免得像没做事。
                                    aiStatus = when {
                                        n > 0 && lastProgress.contains("已有日期") ->
                                            "$n 张都已有日期，未联网查询 · 已按日期重排"
                                        n > 0 -> "已联网获取 $n 张的发布日期 · 已按时间重排"
                                        else -> (aiStatus.takeIf { !it.isNullOrBlank() } ?: "未能获取发布时间")
                                    }
                                    android.util.Log.i("Agent", "albumDates[$artistName]: 结束 n=$n status=$aiStatus")
                                }
                            },
                        )
                        androidx.compose.material3.DropdownMenuItem(
                            text = { Text("手动拖拽排序", style = body(13f, FontWeight.Normal, c.text)) },
                            onClick = { menuOpen = false; editMode = true },
                        )
                        androidx.compose.material3.DropdownMenuItem(
                            text = { Text("恢复自动排序", style = body(13f, FontWeight.Normal, c.text)) },
                            onClick = {
                                menuOpen = false
                                dragOrder = null
                                vm.clearArtistAlbumOrder(artistName)
                            },
                        )
                    }
                }
            }
        }

        // AI 排时间的进度行(菜单触发,顶部窄条显示状态;手动模式显示拖拽提示)
        if (aiBusy || aiStatus != null) {
            item {
                Text(
                    aiStatus ?: "AI 正在联网获取发布时间…",
                    style = body(12f, FontWeight.Normal, c.a700),
                )
            }
        }
        if (editMode) {
            item {
                Text(
                    "拖动行右侧手柄调整顺序。",
                    style = body(12f, FontWeight.Normal, c.n600),
                )
            }
        }

        // Category sections in order: Album → EP → Single
        val categories = listOf(
            AlbumCategory.Album to "专辑",
            AlbumCategory.EP to "EP",
            AlbumCategory.Single to "单曲",
        )

        for ((cat, label) in categories) {
            val items = grouped[cat] ?: continue
            if (items.isEmpty()) continue

            item { Text(label, style = body(14f, FontWeight.Bold, c.n700)) }
            items(items, key = { it.key }) { album ->
                val isDragging = dragKey == album.key
                Box(
                    Modifier
                        .then(if (isDragging) Modifier else Modifier.animateItem())
                        .onGloballyPositioned { rowTops[album.key] = it.boundsInRoot().top }
                        .graphicsLayer {
                            // 拖动时原位让出，真正跟随手指的是列表上方的 DragPreviewRow。
                            alpha = if (isDragging) 0f else 1f
                        }
                ) {
                    AlbumRow(
                        album, vm, c, editMode, allKeys, isDragging,
                        onOpen = { onOpenAlbum(album.key) },
                        onDragStart = {
                            settleJob?.cancel()
                            dragKey = album.key; dragDelta = 0f
                            dragStartTopPx = rowTops[album.key] ?: 0f
                            dragAccumY = 0f
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        },
                        onDrag = { dy ->
                            dragDelta += dy
                            dragAccumY += dy
                            // 过半行高换位(review#B1: 读本地 dragOrder 同步状态,不回读
                            // VM 的异步落账);换位只更新 dragOrder + 落库,重组即生效。
                            val half = rowHeightPx * 0.5f
                            val cur = dragOrder ?: vm.artistAlbumOrders[artistName] ?: allKeys
                            val idx = cur.indexOf(album.key)
                            if (idx < 0) return@AlbumRow
                            var order = cur
                            var i = idx
                            while (dragDelta > half && i < order.size - 1) {
                                order = order.toMutableList().apply { add(i + 1, removeAt(i)) }
                                i++
                                dragDelta -= rowHeightPx
                            }
                            while (dragDelta < -half && i > 0) {
                                order = order.toMutableList().apply { add(i - 1, removeAt(i)) }
                                i--
                                dragDelta += rowHeightPx
                            }
                            if (order !== cur) {
                                dragOrder = order
                                vm.saveArtistAlbumOrder(artistName, order)
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            }
                        },
                        onDragEnd = {
                            settleJob?.cancel()
                            val to = (rowTops[album.key] ?: (dragStartTopPx + dragAccumY)) - dragStartTopPx
                            settleJob = scope.launch {
                                animate(
                                    dragAccumY, to,
                                    animationSpec = spring(dampingRatio = 1f, stiffness = 700f),
                                ) { v, _ -> dragAccumY = v }
                                dragKey = null
                                dragAccumY = 0f
                                dragDelta = 0f
                            }
                        },
                    )
                }
            }
        }
    }

    // 拖动预览：独立于列表绘制，始终压在其余行之上；松手后弹回最终槽位再消失。
    val dragged = dragKey?.let { k -> classified.firstOrNull { it.key == k } }
    if (dragged != null) {
        // 预览卡只包住内容（56dp 封面高），不带行上下 4dp 内边距——否则压在别的行上时
        // 会在两张封面之间露出一条米色"夹层"。整体下移 4dp 让封面与真实行封面重合。
        val previewInset = with(androidx.compose.ui.platform.LocalDensity.current) { 4.dp.toPx() }
        DragPreviewRow(
            dragged, c,
            Modifier
                .offset {
                    IntOffset(
                        0,
                        (dragStartTopPx - containerTopPx + dragAccumY + previewInset).roundToInt(),
                    )
                }
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
        )
    }
    }
    }
}

/** 拖动中的浮层行：只画内容，不接手势、不写锚点；独立于列表绘制以保证在最上层。 */
@Composable
private fun DragPreviewRow(
    album: ClassifiedAlbum,
    c: OrganicColors,
    modifier: Modifier = Modifier,
) {
    val first = album.firstTrack
    Row(
        modifier
            .clip(RoundedCornerShape(12.dp))
            .background(c.bg),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        CoverArt(
            first,
            56.dp,
            RoundedCornerShape(6.dp),
            fontSize = 20,
            modifier = Modifier.shadowSm(RoundedCornerShape(6.dp)),
        )
        Column(Modifier.weight(1f)) {
            Text(
                first.album,
                style = body(13.5f, FontWeight.Bold, c.text),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(yearOf(album.releaseDate), style = body(12f, FontWeight.Normal, c.n600))
        }
        Box(Modifier.size(34.dp), contentAlignment = Alignment.Center) {
            OIcon(Lucide.GripLines, 18.dp, c.n400)
        }
    }
}

/** 年份(20XX)——无日期返回空串。 */
private fun yearOf(iso: String): String =
    if (iso.length >= 4 && iso.take(4).all { it.isDigit() }) iso.take(4) else ""

@Composable
private fun AlbumRow(
    album: ClassifiedAlbum,
    vm: MainViewModel,
    c: OrganicColors,
    editMode: Boolean,
    allKeys: List<String>,
    isDragging: Boolean,
    onOpen: () -> Unit,
    onDragStart: () -> Unit,
    onDrag: (Float) -> Unit,
    onDragEnd: () -> Unit,
) {
    val first = album.firstTrack
    val year = yearOf(album.releaseDate)
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .testTag("artist_album_full_row_${album.key}")
            .clickable(enabled = !editMode, onClick = onOpen)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        CoverArt(
            first,
            56.dp,
            RoundedCornerShape(6.dp),
            fontSize = 20,
            modifier = Modifier
                .graphicsLayer {
                    val key = "artist-album-${album.key}"
                    if (vm.detailCoverHiddenKey == key ||
                        (vm.detailFlightKey == key && vm.detailManualFlyerKey == key)
                    ) alpha = 0f
                }
                // 2026-12-10 用户复报⑥：封面起飞后源位底部残留一个黑色圆角框。
                // shadowSm 是独立绘制节点，挂在 alpha 层**外面**时内容藏了、阴影还在。
                // 必须在 graphicsLayer 之后（里面）—— 与歌手页专辑卡同一条教训。
                .shadowSm(RoundedCornerShape(6.dp))
                .onGloballyPositioned { coords ->
                    // 2026-12-11：行侧锚点写进**独立命名空间**（行 vs 歌手页卡片曾同 key
                    // 逐帧交替覆写 ⇒ 飞行体目标乱跳）。读取统一走 vm.artistAnchorKey。
                    val b = coords.boundsInRoot()
                    val key = "artist-album-row-${album.key}"
                    val r = androidx.compose.ui.geometry.Rect(b.left, b.top, b.right, b.bottom)
                    if (vm.flightSrcRects[key] != r) vm.flightSrcRects[key] = r
                },
        )
        Column(Modifier.weight(1f)) {
            Text(
                first.album,
                style = body(13.5f, FontWeight.Bold, c.text),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .graphicsLayer {
                        if (vm.detailTextHiddenKey == "artist-album-${album.key}") alpha = 0f
                    }
                    .onGloballyPositioned { coords ->
                        val b = coords.boundsInRoot()
                        val key = "artist-album-row-${album.key}"
                        val a = com.shiyin.music.ui.TextAnchor(
                            b.left, b.top, b.width, b.height, 13.5f,
                            // 落地帧按真实卡片样式绘制（退出方向的终点是这张卡片）。
                            style = body(13.5f, FontWeight.Bold, c.text),
                        )
                        if (vm.srcTitleAnchors[key] != a) vm.srcTitleAnchors[key] = a
                    },
            )
            // v1.3.3b: 不再标「XX类型 XX首」(隔行已区分)——改标 20XX 年份,无日期不标。
            Text(
                year,
                style = body(12f, FontWeight.Normal, c.n600),
            )
        }
        // 编辑模式:长按右侧手柄竖向拖拽换位(与播放队列同手势,不劫持普通滚动)
        if (editMode) {
            Box(
                Modifier
                    .size(34.dp)
                    .pointerInput(album.key) {
                        detectDragGesturesAfterLongPress(
                            onDragStart = { onDragStart() },
                            onDrag = { change, dragAmount ->
                                change.consume()
                                onDrag(dragAmount.y)
                            },
                            onDragEnd = { onDragEnd() },
                            onDragCancel = { onDragEnd() },
                        )
                    },
                contentAlignment = Alignment.Center,
            ) { OIcon(Lucide.GripLines, 18.dp, c.n400) }
        }
        if (!editMode) OIcon(Lucide.ChevronRight, 18.dp, c.n400)
    }
}
