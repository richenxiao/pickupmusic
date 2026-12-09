package com.shiyin.music.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.ui.layout.layout
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.layout.boundsInWindow as boundsInWindowExt
import androidx.compose.ui.platform.LocalContext
import androidx.mediarouter.app.SystemOutputSwitcherDialogController
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import com.shiyin.music.LyState
import com.shiyin.music.MainViewModel
import com.shiyin.music.data.formatDuration
import com.shiyin.music.ui.components.LyricsMorphSpec
import com.shiyin.music.ui.components.CoverRatio
import com.shiyin.music.ui.components.OIcon
import androidx.compose.ui.platform.testTag
import com.shiyin.music.ui.components.body
import com.shiyin.music.ui.components.coverPalette
import com.shiyin.music.ui.components.heading
import com.shiyin.music.ui.components.rememberAlbumArt
import com.shiyin.music.ui.components.rememberCoverPalette
import com.shiyin.music.ui.components.shadowLg
import com.shiyin.music.ui.components.shadowMd
import com.shiyin.music.ui.icons.Lucide
import com.shiyin.music.ui.playerRestAnchor
import com.shiyin.music.ui.playerTextAnchor
import com.shiyin.music.ui.theme.Caprasimo
import com.shiyin.music.ui.theme.LocalOrganic
import androidx.compose.ui.composed
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.media3.common.Player as XPlayer
import kotlinx.coroutines.launch

/**
 * 顶栏**浮层**给滚动内容留的避让高度 = 按钮 40dp + 上边 6dp。
 *
 * 留着它是为了"首屏观感与改动前逐像素一致"；上滚之后内容会从浮层**后面**经过（不被切）。
 */
private val PLAYER_TOPBAR_BLOCK = 46.dp

/** 歌词卡片「识别中→已有歌词」的缓动(高度过渡 + 逐行上浮共用)。 */
private val RevealEase = CubicBezierEasing(0.2f, 0.8f, 0.2f, 1f)

/** 播放页控件：不显示圆形涟漪，按下轻微缩小，松手回到原尺寸。 */
private fun Modifier.playerPressScale(
    interactionSource: MutableInteractionSource,
): Modifier = composed {
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.90f else 1f, label = "playerPressScale")
    graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

/** 五组共享元素：转场中由顶层覆盖层绘制，原位副本暂时隐藏（目标测得后才隐藏）。
 *  注意必须用 this（保住调用方已有的 size/fillMaxWidth 等尺寸链）——写成
 *  Modifier.playerRestAnchor 会另起一条链，把 74dp 播放键塌成 28dp 图标大小。 */
private fun Modifier.playerMiniSlot(
    vm: MainViewModel,
    transition: com.shiyin.music.ui.PlayerMiniTransition,
    target: () -> androidx.compose.ui.geometry.Rect?,
    record: (androidx.compose.ui.geometry.Rect) -> Unit,
): Modifier = this.playerRestAnchor(transition, record).graphicsLayer {
    if (!vm.playerCoverHidden && !vm.playerFlightFading && target() != null) {
        val p = transition.progress
        if (p < 0.999f) alpha = 0f
    }
}

/** 非共享 chrome：42%–100% 上浮淡入（退出反向，与设计预览同一节奏）。 */
private fun Modifier.playerChrome(
    vm: MainViewModel,
    transition: com.shiyin.music.ui.PlayerMiniTransition,
    riseDp: Float = 16f,
): Modifier = graphicsLayer {
    if (!vm.playerCoverHidden && !vm.playerFlightFading) {
        val p = transition.progress
        val a = ((p - 0.42f) / 0.58f).coerceIn(0f, 1f)
        alpha = a
        translationY = (1f - a) * riseDp.dp.toPx()
    }
}

@Composable
fun PlayerScreen(
    vm: MainViewModel,
    transition: com.shiyin.music.ui.PlayerMiniTransition,
) {
    val c = LocalOrganic.current
    val rootView = androidx.compose.ui.platform.LocalView.current
    // 迷你↔全屏文字飞行锚点（与首页↔专辑同一口径：真实样式+可用宽度）。
    val playerDensity = androidx.compose.ui.platform.LocalDensity.current
    val playerTitleLayout = remember { mutableStateOf<androidx.compose.ui.text.TextLayoutResult?>(null) }
    val playerArtistLayout = remember { mutableStateOf<androidx.compose.ui.text.TextLayoutResult?>(null) }
    // 每次打开播放页都复位：上一次飞行被打断时可能停在"封面已隐藏"。
    LaunchedEffect(Unit) { vm.playerCoverHidden = false }
    // v5.2 Bug1: Activity context for SystemOutputSwitcherDialogController.showDialog —
    // must be captured in the composable body (the clickable lambda isn't a composable
    // scope), and must be the Activity context (LocalContext in Compose = the host
    // Activity), not a Service/Application context. showDialog fires system intents.
    val ctx = LocalContext.current
    val track = vm.trackById(vm.player.currentId) ?: return
    // v3.0: real album-art tint (Spotify-style). Falls back to the fixed
    // palette until/in case there's no cover; cross-fades to the album's actual
    // colors once the bitmap is loaded, with a short tween so the transition
    // never snaps. This replaces the always-on green/orange default block — the
    // page now adopts the cover's mood, and drops the fixed background entirely.
    val raw = rememberCoverPalette(track)
    val artBg by androidx.compose.animation.animateColorAsState(raw.first, androidx.compose.animation.core.tween(320), label = "pbg")
    val artFg by androidx.compose.animation.animateColorAsState(raw.second, androidx.compose.animation.core.tween(320), label = "pfg")
    val dimC = artFg.copy(alpha = 0.55f)
    val btnBg = artFg.copy(alpha = 0.14f)

    LaunchedEffect(vm.player.currentId, vm.playerOpen) {
        android.util.Log.d("LyricsLoadDebug", "LaunchedEffect fired currentId=${vm.player.currentId} playerOpen=${vm.playerOpen}")
        if (vm.playerOpen) vm.loadLyricsFor(track.id)
    }

    // v22: 显示坐标 —— 拆分模式下进度条/时间要显示"当前这首"的区间，而不是整轨文件
    // （45 分钟）。非拆分模式下 displayDurationMs() 就是 player.durationMs，行为不变。
    val durMs = if (vm.player.displayDurationMs() > 0) vm.player.displayDurationMs() else track.durationMs
    // v1.3.x 帧率:pct 读 positionMs,原写在函数体顶层→整播放页每 300ms 重组
    // (morph 动画期间叠加=Slow UI 帧)。移进下方 Column 内容层(进度条消费点),
    // 重组作用域收窄到滚动内容 lambda;cover/transport 等可跳过子节点不重跑。

    // 2026-11-15：播放页改为主窗口内的覆盖层（AppRoot），不再有 ModalBottomSheet
    // 包裹 ⇒ **下拉收起手势随之移除**；退出只走返回键/左上角按钮（AppRoot 的
    // BackHandler → requestPlayerExit），播 220ms 下滑淡出。本组件仍不自己接管
    // 纵向手势：封面/歌词的滚动走各自滚动容器，避免再次踩到手写拖拽仲裁。
    //
    // v5.2 hotfix: TWO nested verticalScrolls on the same scrollState was the
    // regression that made the player sheet unresponsive — the outer Column
    // had a .verticalScroll(scrollState) AND the inner content Column also
    // had one, sharing the same `scrollState`. Compose does not support that
    // (the outer scroll swallows all pointer events before they reach the
    // inner one, leaving the inner list visually frozen and the sheet unable
    // to transition). Removed the outer scroll so only the inner content
    // Column scrolls — matching the v5.1 structure.
    val scrollState = rememberScrollState()
    // 下拉退出闸门（2026-11-19）：起手位置不设上限，但只在内容还在顶部时接管向下拖动
    // ——内容滚下来之后，向下拖是"往回滚"，不能被当成收起手势。
    // 用普通 var（指针回调里读，不需要重组）。
    androidx.compose.runtime.LaunchedEffect(scrollState) {
        androidx.compose.runtime.snapshotFlow { scrollState.value <= 0 }
            .collect { vm.playerScrollAtTop = it }
    }

    // ⚠️ 2026-10-19 用户："播放页元素向上时候，顶部会对专辑元素**截断**……我希望两侧的按钮是
    // **固定的**，它的专辑元素在上面也能显示，而不是像现在有一个**界限**，过来就会遮蔽元素"。
    //
    // 原来是一个 Column：顶栏 Row 与滚动区是**兄弟** —— 滚动区被裁在顶栏下沿，封面上滚到那里
    // 就被硬生生切掉（截图里人的头没了就是这么来的）。
    //
    // 现在换成 Box：**滚动内容铺满整块**，顶栏作为**浮层**画在它上面（按钮自带 surface 圆底，
    // 压在封面上照样看得清）。于是封面可以一直滚到状态栏下沿，而不是撞到一条看不见的墙上。
    // 首屏位置没变：内容上留 顶栏(40) + 6 的避让，封面自身再留 16 —— 与改动前逐像素一致。
    Box(
        Modifier
            .fillMaxSize()
            // v1.3.x morph P2(§3.3-5):morph 展开/收起期间播放页内容淡出
            // 1→0.3(只淡出不滑出,§4 偏差5)。graphicsLayer 块内延迟读 VM 透传的
            // progress,不触发重组;progress==0(歌词本关)恒为 alpha 1。
            .graphicsLayer {
                val mp = vm.morph.progress.value
                alpha = 1f - 0.7f * ((mp / LyricsMorphSpec.PLAYER_DIM_END).coerceIn(0f, 1f))
            }
            .background(c.bg)
            // ⚠️ 2026-10-20 用户："我没有要求改歌词卡片……不必须的还原成基线的样子"。
            // **底部**导航栏留白放回滚动容器**之外**（= 基线位置）：它跟"封面滑到屏幕顶"
            // 这个叠放目标无关（那件事只跟**顶部**有关），不属于"叠放必需"，故还原。
            // 写在 `.background` **之后** ⇒ 背景仍铺到屏幕最底，只有内容被让开。
            .navigationBarsPadding(),
    ) {
        Column(
            Modifier
                .fillMaxSize()
                // ⚠️ 顺序要紧（定稿）：
                //  ① **先 verticalScroll**，再把 insets / 左右留白 / 顶部避让**放进滚动内容里**
                //     —— 它们会随内容一起滚走，所以封面能从按钮后面一路滑出屏幕顶端，
                //     中间没有被 padding 造成的"硬边界"；
                //  ② 背景仍由外层 Box 铺满全屏（含状态栏/导航栏区域），不会露出空白带。
                //  ③ **顶部** statusBarsPadding 必须留在滚动内容里：放到外面的话视口被裁在
                //     状态栏下沿，封面又撞上一条硬边界 —— 这一处是叠放所必需的。
                .verticalScroll(scrollState)
                .statusBarsPadding()
                .padding(horizontal = 24.dp)
                .padding(top = PLAYER_TOPBAR_BLOCK),
        ) {
            // cover — fill width, no background decoration
            // v3.0: removed the square aspectRatio container + ContentScale.Fit
            // that left gaps showing the page bg behind the cover. Now the image
            // fills the width directly with no background behind it.
            // v1.5.0 封面比例（拍板）：播放页**恒定按原始比例**显示
            //（钳 0.5~2.0，不依赖设置开关）——内嵌封面本身可能是横版/竖版，旧版
            // FillWidth 会把它拉成"长长的"；极端比例超出钳制时用钳后槽 + Fit，
            // 两侧补**固定黑/白**（随主题，需求方明确不要取色填充——"取色反而不好看"）。
            val art = rememberAlbumArt(track, com.shiyin.music.ui.components.ArtCache.AlbumCoverDp)
            val artRatio = CoverRatio.ratioOf(art?.width ?: 0, art?.height ?: 0)
            val slotRatio = CoverRatio.slotRatio(artRatio)
            val barColor = if (c.isDark) Color.Black else Color.White
            if (art != null) {
                val clamped = slotRatio != null && artRatio != null && slotRatio != artRatio
                Box(
                    Modifier
                        .fillMaxWidth()
                        .padding(top = 16.dp, bottom = 22.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    if (clamped) {
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .aspectRatio(slotRatio!!)
                                .playerMiniSlot(vm, transition, { transition.playerCover }) { transition.playerCover = it }
                                .shadowLg(RoundedCornerShape(16.dp))
                                .clip(RoundedCornerShape(16.dp))
                                .background(barColor),
                            contentAlignment = Alignment.Center,
                        ) {
                            Image(
                                art, null,
                                modifier = Modifier.fillMaxSize(),
                                contentScale = ContentScale.Fit,
                            )
                        }
                    } else {
                        Image(
                            art, null,
                            modifier = Modifier
                                .fillMaxWidth()
                                // C：主窗口飞行层已在同一矩形放好后，同帧隐藏本封面。
                                // **alpha 必须在 shadowLg 外层**：阴影是独立绘制节点，
                                // 挂在 alpha 里侧时封面藏了、阴影还留在原位，成一个空心
                                // 圆角框（用户 2026-11-14 截图）。
                                .playerMiniSlot(vm, transition, { transition.playerCover }) {
                                    transition.playerCover = it
                                }
                                .graphicsLayer {
                                    val a = if (vm.playerCoverHidden) 0f else 1f
                                    alpha = a
                                    // 探针：飞行"同帧隐藏"判据 —— 起飞帧本封面必须为 0。
                                    if (com.shiyin.music.ui.AnimProbe.enabled) {
                                        com.shiyin.music.ui.AnimProbe.record(
                                            "player:coverAlpha",
                                            mapOf("alpha" to a),
                                        )
                                    }
                                }
                                .shadowLg(RoundedCornerShape(16.dp))
                                .clip(RoundedCornerShape(16.dp))
                                // P1：记录封面在**屏幕坐标**下的矩形，供主窗口
                                // 手写跨窗口飞行层使用（不使用窗口位图）。
                                .onGloballyPositioned { coords ->
                                    // positionInScreen 在 1.8.2 不存在：窗口内位置 +
                                    // 本窗口 DecorView 的屏幕原点（sheet 是独立窗口）。
                                    val p = coords.positionInWindow()
                                    val loc = IntArray(2)
                                    rootView.getLocationOnScreen(loc)
                                    // 覆盖层展开/收起时整页在位移：positionInWindow 含这层变换，
                                    // 减掉后记的是"展开态"矩形（飞行起点必须与静止封面一致）。
                                    val ty = vm.playerOverlayTranslateY
                                    vm.playerCoverRectScreen = Rect(
                                        loc[0] + p.x, loc[1] + p.y - ty,
                                        loc[0] + p.x + coords.size.width,
                                        loc[1] + p.y + coords.size.height - ty,
                                    )
                                }
                                .clickable {
                                    val key = com.shiyin.music.data.albumKeyOf(track.album, track.artist, track.albumId)
                                    com.shiyin.music.ui.Diag.d("FlyDebug", "player cover click track=${track.id} album=$key enabled=${com.shiyin.music.ui.theme.Motion.PlayerCoverFlightEnabled}")
                                    if (com.shiyin.music.ui.theme.Motion.PlayerCoverFlightEnabled) {
                                        vm.startPlayerCoverFlight(track.id, key)
                                    } else {
                                        vm.openAlbumAfterPlayerExit(key)
                                    }
                                },
                            contentScale = ContentScale.FillWidth,
                        )
                    }
                }
            } else {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f)
                        .padding(top = 16.dp, bottom = 22.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    val (placeholderBg, placeholderFg) = coverPalette(track.paletteIndex)
                    BoxWithConstraints(
                        Modifier
                            .fillMaxSize()
                            .shadowLg(RoundedCornerShape(16.dp))
                            .graphicsLayer { alpha = if (vm.playerCoverHidden) 0f else 1f }
                            .clip(RoundedCornerShape(16.dp))
                            .background(placeholderBg)
                            .playerMiniSlot(vm, transition, { transition.playerCover }) { transition.playerCover = it }
                            // 无位图也有稳定封面：与真实分支同一份屏幕矩形与专辑点击入口。
                            .onGloballyPositioned { coords ->
                                val p = coords.positionInWindow()
                                val loc = IntArray(2)
                                rootView.getLocationOnScreen(loc)
                                val ty = vm.playerOverlayTranslateY
                                vm.playerCoverRectScreen = Rect(
                                    loc[0] + p.x, loc[1] + p.y - ty,
                                    loc[0] + p.x + coords.size.width,
                                    loc[1] + p.y + coords.size.height - ty,
                                )
                            }
                            .testTag("player_cover")
                            .clickable {
                                val key = com.shiyin.music.data.albumKeyOf(track.album, track.artist, track.albumId)
                                if (com.shiyin.music.ui.theme.Motion.PlayerCoverFlightEnabled) {
                                    vm.startPlayerCoverFlight(track.id, key)
                                } else {
                                    vm.openAlbumAfterPlayerExit(key)
                                }
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            track.initial,
                            fontFamily = Caprasimo,
                            style = body(maxWidth.value * 0.36f, FontWeight.Normal, placeholderFg)
                                .copy(fontFamily = Caprasimo),
                        )
                    }
                }
            }

            // title block (v1.1: title -> album w/ highlight, artist -> artist page; v1.7: circle fav)
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(bottom = 18.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text(
                        track.title,
                        // 2026-12-03 用户拍板：歌名改用 Figtree Bold（与迷你栏同一字族）。
                        // 原 heading(24)=Caprasimo 只有英文展示字形、无 CJK——中文歌名一直
                        // 在回退系统粗体，且迷你↔全屏飞行两端字体不同，落地帧必跳。
                        // 字号/字重/行高保持不变，只换字族。
                        style = body(24f, FontWeight.Bold, c.text)
                            .copy(lineHeight = (24f * 1.12f).sp),
                        maxLines = 1,
                        onTextLayout = { playerTitleLayout.value = it },
                        // v5.2 #66: 长歌名跑马灯——停 6s 后循环滚出未显示部分（火车过隧道）。
                        modifier = Modifier
                            .playerMiniSlot(vm, transition, { transition.playerTitle }) { transition.playerTitle = it }
                            .playerTextAnchor(transition, playerTitleLayout) { transition.playerTitleAnchor = it }
                            .then(
                                // 只延迟真实文字的绘制，不改布局尺寸：跑马灯初始 pass 仍把
                                // 完整终态锚点交给飞行层，随后不绘制并跳过它的滚动动画。
                                // 到 p≈1 才恢复真实静态标题，避免落地瞬间跑两次布局。
                                if (transition.progress in 0.001f..0.999f) {
                                    Modifier.layout { measurable, constraints ->
                                        val placeable = measurable.measure(constraints)
                                        layout(placeable.width, placeable.height) {}
                                    }
                                } else Modifier,
                            )
                            .clip(RoundedCornerShape(6.dp))
                            .clickable {
                                // §8：点歌名与点封面同样飞进专辑，落定后再滚动到当前曲目。
                                val key = com.shiyin.music.data.albumKeyOf(
                                    track.album, track.artist, track.albumId,
                                )
                                if (com.shiyin.music.ui.theme.Motion.PlayerCoverFlightEnabled) {
                                    vm.startPlayerCoverFlight(track.id, key, focusTrack = true)
                                } else {
                                    vm.goAlbumOf(track.id, highlight = true)
                                }
                            }
                            .basicMarquee(initialDelayMillis = 6000, repeatDelayMillis = 6000),
                    )
                    // R1：播放页 → 歌手页只飞**歌手名**。起点锚点按固定 key 归档，
                    // 进出两个方向读同一份（与专辑页头部歌手名同一条机制）。
                    // 多歌手会弹选择器、不开详情，因此只登记唯一歌手。
                    val artistFlightKey = remember(track.artist) {
                        com.shiyin.music.data.MediaScanner.splitArtists(track.artist)
                            .singleOrNull()?.let { "player-artist-$it" }
                    }
                    // 按实例归属注销（见 Album/Hero 同名注释）：播放页可能与专辑页下面的
                    // 同名锚点并存一瞬，旧实例不能删掉新实例刚登记的那一份。
                    val playerAnchorOwner = remember { Any() }
                    val artistSrcAnchor = Modifier.onGloballyPositioned { coords ->
                        val raw = coords.boundsInRoot()
                        // 覆盖层展开/收起会让整页位移（boundsInRoot 含这层变换）：减掉后
                        // 登记的是"展开态"坐标，否则播放页的起点锚可能停在屏幕外
                        // （实测未补偿时 y=2600，进入飞行会从屏外起步）。
                        val ty = vm.playerOverlayTranslateY
                        val b = androidx.compose.ui.geometry.Rect(
                            raw.left, raw.top - ty, raw.right, raw.bottom - ty,
                        )
                        // 2026-11-15：按「实体+角色」再登记一份（播放页 → 歌手页 与
                        // 专辑页 → 歌手页 共用同一套歌手名飞行引擎）。
                        com.shiyin.music.data.MediaScanner.splitArtists(track.artist)
                            .singleOrNull()?.let { nm ->
                                vm.putArtistNameAnchor(
                                    nm, com.shiyin.music.ui.ArtistRole.Player,
                                    com.shiyin.music.ui.ArtistNameAnchor(
                                        rect = androidx.compose.ui.geometry.Rect(
                                            b.left, b.top, b.right, b.bottom,
                                        ),
                                        fontSizeSp = 14.5f,
                                        color = c.n600,
                                        weight = androidx.compose.ui.text.font.FontWeight.Normal,
                                        lineHeightSp = null,
                                        maxLines = 1,
                                        availWidthPx = b.width,
                                    ),
                                    playerAnchorOwner,
                                )
                            }
                        val fk = artistFlightKey ?: return@onGloballyPositioned
                        val a = com.shiyin.music.ui.TextAnchor(
                            b.left, b.top, b.width, b.height, 14.5f,
                        )
                        if (vm.srcTitleAnchors[fk] != a) vm.srcTitleAnchors[fk] = a
                    }
                    // 播放页离开组合 ⇒ 注销「实体+角色」锚点。否则播放页→歌手页→返回时
                    // 退出会拿播放页的**陈旧坐标**当落点（用户实测：名字没有落点）。
                    // 进入方向的起点由 goArtistOf 在关闭前快照（vm.pendingArtistNameSrc）。
                    val artistAnchorName = remember(track.artist) {
                        com.shiyin.music.data.MediaScanner.splitArtists(track.artist).singleOrNull()
                    }
                    // 按实例归属注销（见 Album/Hero 同名注释）：播放页可能与专辑页下面的
                    // 同名锚点并存一瞬，旧实例不能删掉新实例刚登记的那一份。
                    val latestPlayerName =
                        androidx.compose.runtime.rememberUpdatedState(artistAnchorName)
                    androidx.compose.runtime.DisposableEffect(Unit) {
                        onDispose {
                            latestPlayerName.value?.let {
                                vm.dropArtistNameAnchor(
                                    it, com.shiyin.music.ui.ArtistRole.Player, playerAnchorOwner,
                                )
                            }
                        }
                    }
                    Text(
                        track.artist,
                        style = body(14.5f, FontWeight.Normal, c.n600),
                        maxLines = 1,
                        onTextLayout = { playerArtistLayout.value = it },
                        modifier = Modifier
                            .playerMiniSlot(vm, transition, { transition.playerArtist }) { transition.playerArtist = it }
                            .playerTextAnchor(transition, playerArtistLayout) { transition.playerArtistAnchor = it }
                            .clip(RoundedCornerShape(6.dp))
                            .clickable { vm.goArtistOf(track.id, vm.playerCoverRectScreen) }
                            .then(artistSrcAnchor)
                            .basicMarquee(initialDelayMillis = 6000, repeatDelayMillis = 6000),
                    )
                }
                // v22: 收藏按钮的「加号变勾号」动画需要一个 interactionSource 才能拿到按下态
                // （按下轻微缩小、松手弹回）。同一个 source 同时交给点击处理与 FavIcon。
                val favSrc = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
                Box(
                    Modifier
                        // 2026-10-26（用户："按钮可以再大一点"）：28 → 38dp 触区、图标 26 → 30dp。
                        // 盒子刻意比图标大一圈：状态翻转时那记 1.25 倍弹跳（FavIcon 里的 pop）
                        // 要放得下，否则会被这行 clip(CircleShape) 裁掉。
                        .size(38.dp)
                        .clip(CircleShape)
                        .combinedClickable(
                            interactionSource = favSrc,
                            // J5（2026-10-27）：**关掉涟漪**。用户："点赞按钮点了之后会有个虚影的
                            // 反馈……点下去会有影子一样的颜色提示反馈范围，这个不好看。"
                            // 无底色按钮上的涟漪就是"一个孤零零的圆圈"，本仓库早有同一结论
                            // （见 PressFeedback.kt 的类注释，歌词页那几个按钮也是 indication = null）。
                            // 反馈并没丢：FavIcon 自己按 interactionSource 做 0.88 缩放 + spring 回弹，
                            // 加上状态翻转那记 1.25 弹跳 —— 感知够，且不会多出一个视觉块。
                            indication = null,
                            onClick = { vm.toggleFav(track.id) },
                            onLongClick = { vm.saveSheetFor = track.id },
                        ),
                    // Keyline 对齐（2026-11-30）：图标右缘贴右侧基准线——原本图标在 38dp
                    // 热区里居中，视觉右缘比封面/进度条的内边距缩进 ~4dp。触区尺寸不变。
                    contentAlignment = Alignment.CenterEnd,
                ) {
                    com.shiyin.music.ui.components.FavIcon(
                        vm.isFav(track.id), 30.dp, c.n500, interactionSource = favSrc,
                        modifier = Modifier
                            .offset(x = 1.25.dp)
                            .playerMiniSlot(vm, transition, { transition.playerFav }) { transition.playerFav = it },
                    )
                }
            }

            // progress
            // v5.3: 进度条支持拖动 scrub。原实现只有 detectTapGestures(点按跳转)，
            // 按住拖动滑块无任何响应。用 awaitEachGesture 统一处理 按下→拖动→抬起:
            // 按下/拖动期间把 scrubFraction 覆盖到手指位置(让滑块实时跟手),抬起时
            // commit 一次 seekToFraction。scrub 期间忽略播放器 ticker 写回的
            // positionMs,避免滑块被每帧拉回播放位置。
            var scrubFraction by remember { mutableStateOf<Float?>(null) }
            val pct = if (durMs > 0) (vm.player.displayPositionMs().toFloat() / durMs).coerceIn(0f, 1f) else 0f
            // v1.3.10 B1①(实测反馈"推进动画卡顿"):`positionMs` 每 **300ms** 才更新一次
            // (PlayerController.TICK_MS=300),直接 `pos/dur` 会让进度条每 300ms 跳一格。
            // 在两次 tick 之间做**指数逼近**持续推进:目标每 300ms 抬一次,条面每帧平滑追上。
            //  · 只在实际播放时跑(暂停/停止即退出循环,不在后台空转烧电);
            //  · 目标差距大(seek/换曲)→ 直接对齐,不演"慢慢滑过去"的假动画(那样看起来才像卡);
            //  · 时间常数 70ms ≈ 3 帧走完大半,跟手且看不出滞后。
            // 时间文本仍显示真实位置(见下方 shownPosMs),插值只作用于**条面**。
            val playing = vm.player.isPlaying
            var smoothPct by remember { mutableStateOf(pct) }
            LaunchedEffect(playing, durMs) {
                if (durMs <= 0 || !playing) return@LaunchedEffect
                var lastNanos = 0L
                while (true) {
                    androidx.compose.runtime.withFrameNanos { now ->
                        val dtMs = if (lastNanos == 0L) 16.0 else (now - lastNanos) / 1_000_000.0
                        lastNanos = now
                        val target =
                            (vm.player.displayPositionMs().toFloat() / durMs).coerceIn(0f, 1f)
                        val gap = target - smoothPct
                        smoothPct = if (kotlin.math.abs(gap) > 0.04f) target
                        else smoothPct + gap * (1f - kotlin.math.exp(-dtMs / 70.0).toFloat())
                    }
                }
            }
            val shownPct = scrubFraction ?: if (playing) smoothPct else pct
            val shownPosMs = (scrubFraction?.let { it * durMs } ?: vm.player.displayPositionMs()).toLong()
            // 2026-12-03 实测录屏取证：转场期间（playerChrome 上浮+淡入时）thumb 圆球
            // 不渲染、落地后才"凭空补上"（用户："落地即为结束，不能再渲染其他元素"）。
            // 根因是 thumb 在填充轨道**之外**靠 BoxWithConstraints+offset 自定位，
            // 转场组合/clip 窗口期间这个独立分支的定位会丢帧。
            // 修法：把 thumb 挪进填充轨道 Box 的 EndCenter——它的位置恒等于填充右缘，
            // 与轨道同生同灭，天然不可能"轨道在、thumb 不在"。scrub 放大/光晕逻辑不变。
            Box(
                Modifier
                    .fillMaxWidth()
                    // 第6轮:触摸范围=条本身显示范围(6dp)。原 12dp 隐形触区误触
                    // (真机实测)。滑块 15dp 用 requiredSize 强制保留原尺寸——
                    // 注意 `Modifier.size()` 是 enforceIncoming=true,会被这里的
                    // 6dp 高度约束压成 15×6 的扁椭圆(Box 的"不裁剪"只管绘制、
                    // 不改约束),必须用 requiredSize 才能真溢出。
                    .height(6.dp)  // v1.3.3: 22dp→12dp;第6轮: 12dp→6dp(=条高)
                    .pointerInput(durMs) {
                        // v1.5.0:方向仲裁改走 SeekGestureArbiter 状态机(纯逻辑,见同包)。
                        // 历史:v1.3.x 修复⑭把"全向 consume"改成"显式只响应水平分量";
                        // v1.3.x 反馈⑭第2轮再收紧斜向判据。但旧实现 dragging 一旦锁存
                        // 就没有退场分支——某帧横向分量偶然满足即锁成 scrub,之后用户明显
                        // 转纵滑也无法退出 → "上下滑动内容还是容易误触进度条"。
                        // 现改为**非对称状态机**:纵向过 slop 且 |dy|>|dx| 即 CANCELLED(不可复活,
                        // 事件冒泡给外层纵滑);横向过 slop 且 |dx|>|dy|×ratio 才 DRAGGING(锁定防抖)。
                        // 保留"轻点跳转":全程各向位移 < slop 的点击按 down 的 x seek。
                        val arbiter = SeekGestureArbiter(viewConfiguration.touchSlop)
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            arbiter.onDown()
                            var maxDy = 0f
                            while (true) {
                                val event = awaitPointerEvent()
                                val ch = event.changes.firstOrNull { it.id == down.id } ?: break
                                val dx = ch.position.x - down.position.x
                                val dy = ch.position.y - down.position.y
                                if (kotlin.math.abs(dy) > maxDy) maxDy = kotlin.math.abs(dy)
                                when (arbiter.onMove(dx, dy)) {
                                    SeekGesturePhase.DRAGGING -> {
                                        scrubFraction = (ch.position.x / size.width).coerceIn(0f, 1f)
                                        ch.consume()
                                    }
                                    // CANCELLED 后不消费、不更新,空转到手指抬起;
                                    // 事件全程未消费,自然冒泡给外层纵滑(不提前 break,
                                    // 以免漏掉 UP 影响后续手势)。
                                    SeekGesturePhase.CANCELLED -> Unit
                                    SeekGesturePhase.PENDING -> Unit
                                }
                                if (!ch.pressed) break
                            }
                            // 松手结算:DRAGGING → 提交 seek;纯轻点(各向位移 < slop)→ 点按 seek;
                            // CANCELLED/纵向滑动 → 不处理(事件已冒泡)。
                            if (arbiter.phase == SeekGesturePhase.DRAGGING) {
                                scrubFraction?.let {
                                    // 松手把条面对齐到 scrub 值再 null,消除"条面瞬跳回旧 smoothPct
                                    // 再由指数逼近拉回"的可见跳变;seek 落地后真实位置≈scrub 值,
                                    // smoothPct 从此接力,差距小→平滑收敛(即"阻尼感")。
                                    smoothPct = it
                                    vm.player.seekToDisplayFraction(it)
                                }
                            } else if (maxDy < viewConfiguration.touchSlop) {
                                vm.player.seekToDisplayFraction(
                                    (down.position.x / size.width).coerceIn(0f, 1f),
                                )
                            }
                            scrubFraction = null
                        }
                    },
                contentAlignment = Alignment.CenterStart,
            ) {
                // ⚠️ playerChrome 不能挂在 6dp 容器上：graphicsLayer 的 alpha</<1 会
                // 把内容合成到**节点大小的离屏 layer**，thumb 15dp 凸出 6dp 边界的部分
                // 全部被裁——转场期间"thumb 不渲染、落地后才蹦出来"的根因
                // （2026-12-03 橙色连通域取证：转场帧只有 11px 高的填充条，无 30px 圆球）。
                // 所以轨道与 thumb 各带一份同参数 chrome（同步淡入上浮），
                // thumb 的 chrome 挂在 15dp 高的包装上，离屏 layer 完整包住圆球。
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .playerChrome(vm, transition, riseDp = 13f)
                        .clip(RoundedCornerShape(3.dp))
                        .background(c.n200)
                )
                Box(
                    Modifier
                        .fillMaxWidth()
                        // 布局高 = thumb 直径：chrome 的离屏 layer 以它为准，圆球不再被裁。
                        // ⚠️ 必须 requiredHeight（enforceIncoming=false）：父容器是 6dp 高，
                        // 普通 height(15.dp) 会被传入约束压回 6dp，layer 还是 6dp——
                        // thumb 凸出部分照样被裁（探针+连通域双重取证，2026-12-03）。
                        .requiredHeight(15.dp)
                        .playerChrome(vm, transition, riseDp = 13f),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    // 填充轨道（6dp，垂直居中于 15dp 包装）
                    Box(
                        Modifier
                            .fillMaxWidth(shownPct)
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(c.accent)
                    )
                    // v1.5.0 B1④:scrub 期间 thumb 放大 + 光晕,松手 spring 收回。
                    // 跟手原则不变(scrub 位置直取手指值,无滤抖/延迟);动效只在状态切换上。
                    val isScrubbing = scrubFraction != null
                    val thumbSize by animateDpAsState(
                        if (isScrubbing) 20.dp else 15.dp,
                        spring(stiffness = Spring.StiffnessMediumLow),
                        label = "thumbSize",
                    )
                    val glowAlpha by animateFloatAsState(
                        if (isScrubbing) 0.18f else 0f,
                        tween(180),
                        label = "glow",
                    )
                    // 2026-12-09（第2轮）：thumb 的**位置由布局直接算**，不再靠一层
                    // fillMaxWidth(shownPct) 的容器去"托住"它。
                    // 上一轮试图用 widthIn(min=15.dp) 兜进度 0：容器宽 0 时子约束仍被
                    // 父级 0 宽压回去，圆球中心正好落在轨道左缘，被 15dp 高包装上的
                    // playerChrome 离屏层从左裁掉一半 ⇒ 过渡中始终是半圆，落地才补全
                    // （用户第二次报障）。现在：中心 = 轨道宽 × 进度，再夹到
                    // [半径, 宽-半径] 内 —— 任何进度（含 0 与 100%）圆球都完整落在
                    // 轨道可见区内，与容器宽度是否为 0 无关，转场期间同样成立。
                    Box(Modifier.fillMaxWidth().requiredHeight(15.dp)) {
                        Box(
                            Modifier
                                .layout { measurable, constraints ->
                                    val placeable = measurable.measure(
                                        constraints.copy(minWidth = 0, minHeight = 0),
                                    )
                                    val trackW = constraints.maxWidth
                                    val cx = trackW * shownPct
                                    val maxX = (trackW - placeable.width).coerceAtLeast(0)
                                    val x = (cx - placeable.width / 2f)
                                        .roundToInt().coerceIn(0, maxX)
                                    layout(trackW, placeable.height) {
                                        placeable.placeRelative(x, 0)
                                    }
                                }
                                .requiredSize(thumbSize),
                            contentAlignment = Alignment.Center,
                        ) {
                            // 光晕(先画=底层)
                            Box(
                                Modifier
                                    .requiredSize(thumbSize + 16.dp)
                                    .clip(CircleShape)
                                    .background(c.accent.copy(alpha = glowAlpha))
                            )
                            // thumb
                            Box(
                                Modifier
                                    .requiredSize(thumbSize)
                                    .clip(CircleShape)
                                    .background(c.accent)
                            )
                        }
                    }
                }
            }
            // v1.3.x 实测反馈(两次):时间行与进度条**挨得太近**——加 12dp 上间距
            // (原来只有进度条 Box 底部到文字的自然间距,视觉上贴在一起)。
            Row(
                Modifier
                    .fillMaxWidth()
                    .playerChrome(vm, transition, riseDp = 13f)
                    .padding(top = 12.dp, bottom = 14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(formatDuration(shownPosMs / 1000), style = body(12f, FontWeight.Normal, c.n600))
                Text(formatDuration(durMs / 1000), style = body(12f, FontWeight.Normal, c.n600))
            }

            // transport controls
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(bottom = 16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // 端点按路径坐标 + 描边补偿画布留白：Shuffle 左缘 = (2 - 2.75/2) × 19/24。
                PlayerTransportIcon(
                    size = 42.dp,
                    align = Alignment.CenterStart,
                    icon = Lucide.Shuffle,
                    iconSize = 19.dp,
                    tint = if (vm.player.shuffleFlag) c.a700 else c.n500,
                    iconModifier = Modifier.offset(x = (-0.59).dp),
                    modifier = Modifier.playerChrome(vm, transition),
                    onClick = { vm.player.toggleShuffle() },
                )
                PlayerTransportIcon(
                    size = 52.dp,
                    icon = Lucide.SkipBack,
                    iconSize = 26.dp,
                    tint = c.text,
                    modifier = Modifier.playerChrome(vm, transition),
                    onClick = { vm.player.prev() },
                )
                val playSource = remember { MutableInteractionSource() }
                Box(
                    Modifier
                        .size(74.dp)
                        .playerMiniSlot(vm, transition, { transition.playerPlay }) { transition.playerPlay = it }
                        .playerPressScale(playSource)
                        .shadowMd(CircleShape)
                        .clip(CircleShape)
                        .background(c.accent)
                        .clickable(
                            interactionSource = playSource,
                            indication = null,
                            onClick = { vm.player.toggle() },
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    OIcon(
                        if (vm.player.isPlaying) Lucide.Pause else Lucide.Play,
                        28.dp, Color.White,
                        modifier = if (vm.player.isPlaying) Modifier else Modifier.offset(x = 2.dp),
                    )
                }
                PlayerTransportIcon(
                    size = 52.dp,
                    icon = Lucide.SkipForward,
                    iconSize = 26.dp,
                    tint = c.text,
                    modifier = Modifier.playerChrome(vm, transition),
                    onClick = { vm.player.next() },
                )
                PlayerTransportIcon(
                    size = 42.dp,
                    align = Alignment.CenterEnd,
                    icon = if (vm.player.repeatMode == XPlayer.REPEAT_MODE_ONE) Lucide.Repeat1 else Lucide.Repeat,
                    iconSize = 19.dp,
                    tint = if (vm.player.repeatMode != XPlayer.REPEAT_MODE_OFF) c.a700 else c.n500,
                    iconModifier = Modifier.offset(x = 1.68.dp),
                    modifier = Modifier.playerChrome(vm, transition),
                    onClick = { vm.player.cycleRepeat() },
                )
            }

            // 底部工具栏：最左 Speaker 墨迹左缘贴齐基准线（与封面/进度条/Shuffle 同一 24dp
            // 基准）；最右 ListQueue 在尖端对齐的基础上额外右移 2.5dp 作视觉补偿——其视觉
            // 主体是左侧三条横线，按尖端死卡会让整块图标观感偏左；补偿后横线右端落在
            // 基准线上、三角尖端探出基准线约 2dp。
            // 中间 0~4 个按钮等间距（中心距严格相等），两端位置不随数量变化。
            // 所有图标在各自 40dp 热区内严格居中、无 iconModifier offset；
            // 热区允许自然溢出到外层 24dp padding 中，不影响点击。
            Layout(
                content = {
                    PlayerBarIcon(
                        Lucide.Speaker, 21.dp,
                        iconExtra = Modifier.playerMiniSlot(vm, transition, { transition.playerSpeaker }) { transition.playerSpeaker = it },
                    ) {
                        SystemOutputSwitcherDialogController.showDialog(ctx)
                    }
                    vm.playerShortcuts.forEach { action ->
                        PlayerBarIcon(action.icon, 20.dp) {
                            when (action) {
                                com.shiyin.music.ui.PlayerShortcutAction.INFO -> vm.trackInfoOpen = true
                                com.shiyin.music.ui.PlayerShortcutAction.SAVE_TO_PLAYLIST -> vm.saveSheetFor = track.id
                                com.shiyin.music.ui.PlayerShortcutAction.ALBUM ->
                                    if (track.album != com.shiyin.music.data.NO_ALBUM) vm.goAlbumOf(track.id, highlight = false)
                                com.shiyin.music.ui.PlayerShortcutAction.ARTIST -> vm.goArtistOf(track.id)
                                com.shiyin.music.ui.PlayerShortcutAction.SLEEP -> vm.pMenuView = "timer"
                                com.shiyin.music.ui.PlayerShortcutAction.SPEED -> vm.pMenuView = "speed"
                                com.shiyin.music.ui.PlayerShortcutAction.KEY -> vm.pMenuView = "key"
                                com.shiyin.music.ui.PlayerShortcutAction.KARAOKE ->
                                    if (vm.karaokeEnabled) vm.pMenuView = "karaoke"
                                com.shiyin.music.ui.PlayerShortcutAction.LYRICS_SOURCE -> vm.lyricsSourcePicker = true
                                com.shiyin.music.ui.PlayerShortcutAction.HIDE_TRACK -> vm.toggleTrackHidden(track.id)
                            }
                        }
                    }
                    PlayerBarIcon(Lucide.ListQueue, 21.dp) { vm.qSheetOpen = !vm.qSheetOpen; vm.qEdit = false }
                },
                modifier = Modifier.fillMaxWidth().playerChrome(vm, transition, riseDp = 19f),
            ) { measurables, constraints ->
                val count = measurables.size
                if (count == 0) return@Layout layout(0, 0) {}
                val placeables = measurables.map { it.measure(constraints.copy(minWidth = 0, minHeight = 0)) }
                val buttonWidth = placeables.first().width
                val buttonHeight = placeables.first().height
                val totalWidth = constraints.maxWidth.toFloat()
                // 墨迹边缘换算（24×24 viewport、stroke 2.75、round cap，21dp 缩放比 21/24）：
                //   Speaker 路径 x∈[4,20]   → 墨迹 [2.625, 21.375] × 21/24，左墨迹 2.297dp
                //   ListQueue 尖端路径 x=21 → 右墨迹 22.375 × 21/24 = 19.578dp（距图标左缘）
                // 图标在 40dp 热区内居中，图标左缘距热区左缘 (40-21)/2 = 9.5dp。
                // 左端：Speaker 左墨迹 = 0        → 热区 x = -(9.5 + 2.297)
                // 右端：尖端对齐 = 总宽 - (9.5 + 19.578)，再 +2.5dp 视觉补偿
                val leftHotX = -(9.5f + 2.297f).dp.toPx()
                val rightHotX = totalWidth - (9.5f + 19.578f).dp.toPx() + 2.5.dp.toPx()
                val step = if (count > 1) (rightHotX - leftHotX) / (count - 1).toFloat() else 0f
                layout(totalWidth.toInt(), buttonHeight) {
                    placeables.forEachIndexed { i, placeable ->
                        placeable.placeRelative((leftHotX + step * i).roundToInt(), 0)
                    }
                }
            }

            LyricsPeekCard(
                vm, artBg, artFg, dimC, btnBg,
                Modifier.playerChrome(vm, transition, riseDp = 24f),
            )
        }

        // ⚠️ 顶栏是**外层 Box 的最后一个子项**（后绘制 = 叠在滚动内容之上），**不在滚动容器里**。
        // 2026-10-19 我把它错插进了下面 `LyricsPeekCard` 的内部 —— 于是播放页顶栏整个不见了、
        // 两个按钮跑到歌词卡片底部。用户截图确认后修正到此处。
        // 位置/大小/样式与原版一字不改；insets 与留白自带（外层 Box 只额外承担了
        // 底部导航栏让位，见上面的 .navigationBarsPadding）。
        Row(
            Modifier
                .fillMaxWidth()
                .playerChrome(vm, transition)
                .statusBarsPadding()
                .padding(horizontal = 24.dp)
                .padding(top = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(c.surface)
                    // 2026-11-18 用户：恢复「左上角按钮 → 快速渐进退出」。直接置
                    // playerOpen=false 是瞬没（几版前丢的）；requestPlayerExit 走覆盖层
                    // 自己的 220ms 下滑 + 淡出——比下拉手势更干脆，两条入口本来就是分开的。
                    .clickable { vm.requestPlayerExit() },
                contentAlignment = Alignment.Center,
            ) { OIcon(Lucide.ChevronDown, 19.dp, c.text) }
            Text(
                "·",
                style = body(12.5f, FontWeight.Normal, c.n400).copy(letterSpacing = 1.5.sp),
                modifier = Modifier.weight(1f),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
            Box(
                Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(c.surface)
                    .clickable { vm.pMenuView = "root" },
                contentAlignment = Alignment.Center,
            ) { OIcon(Lucide.MoreVertical, 18.dp, c.text) }
        }
    }
}

/** 播控按钮：固定原热区，不显示涟漪；图标与点击回调保持原样。 */
@Composable
private fun PlayerTransportIcon(
    size: androidx.compose.ui.unit.Dp,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    iconSize: androidx.compose.ui.unit.Dp,
    tint: Color,
    align: Alignment = Alignment.Center,
    iconModifier: Modifier = Modifier,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    Box(
        modifier
            .size(size)
            .playerPressScale(source)
            .clip(CircleShape)
            .clickable(interactionSource = source, indication = null, onClick = onClick),
        contentAlignment = align,
    ) { OIcon(icon, iconSize, tint, modifier = iconModifier) }
}

/** 底栏统一按钮：40dp 方形热区、纯线性图标，无背景与圆形涟漪。
 *  align/iconModifier 只校准视觉边缘，热区和点击行为不变。 */
@androidx.compose.runtime.Composable
private fun PlayerBarIcon(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    iconSize: androidx.compose.ui.unit.Dp = 20.dp,
    align: Alignment = Alignment.Center,
    iconModifier: Modifier = Modifier,
    modifier: Modifier = Modifier,
    iconExtra: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val c = LocalOrganic.current
    val source = remember { MutableInteractionSource() }
    Box(
        modifier
            .size(40.dp)
            .playerPressScale(source)
            .clip(RoundedCornerShape(12.dp))
            .clickable(interactionSource = source, indication = null, onClick = onClick),
        contentAlignment = align,
    ) { OIcon(icon, iconSize, c.n600, modifier = iconModifier.then(iconExtra)) }
}

@Composable
private fun LyricsPeekCard(
    vm: MainViewModel,
    artBg: Color,
    artFg: Color,
    dimC: Color,
    btnBg: Color,
    modifier: Modifier = Modifier,
) {
    val c = LocalOrganic.current
    val track = vm.trackById(vm.player.currentId) ?: return
    val ly = vm.currentLyrics
    val lines = ly?.parsed?.lines ?: emptyList()
    // v1.3.x 歌词颜色档:卡片预览文字跟随档位(与 LyricsScreen 同一套规则)——
    // 原来 fg 传的是 artFg(UI 控件色,随封面),改了"歌词颜色"卡片纹丝不动(真机实测)。
    val lyricTextC = when (vm.lyricsColorMode) {
        "white" -> Color.White
        "black" -> Color(0xFF1A1A1E)
        else -> artFg
    }
    val context = LocalContext.current
    // 2026-10-26：原「导入 .lrc」按钮连同它的 SAF 选择器（pickTarget / lrcPicker /
    // launchPicker 三件套）一并删除——那颗 pill 已移除，这套管道再没有触发点，
    // 留着就是死代码。导入入口现在只有一处：来源弹窗的「本地 lrc 文件」
    // （AppRoot 的 LyricsSourcePickerDialog 里有它自己的独立选择器）。

    // 「识别中 → 已有歌词」的一次性转变:token 变化的那一帧 revealActive=true;SideEffect
    // 在**这一帧渲染之后**回写 handled,所以它天然只在一帧为真。逐行/来源标签靠"首次
    // 组合时读到它"决定是否播入场 —— 普通重组、重新进入(首帧 handled 已等于 token)
    // 都不会误播。
    val revealToken = vm.lyricsRevealToken
    var handledToken by remember { mutableIntStateOf(revealToken) }
    val revealActive = revealToken != handledToken
    SideEffect { if (revealActive) handledToken = revealToken }
    val hasLyrics = lines.isNotEmpty() && ly != null

    Column(
        modifier
            .fillMaxWidth()
            .padding(top = 22.dp, bottom = 28.dp)
            .shadowMd(RoundedCornerShape(28.dp))
            .clip(RoundedCornerShape(28.dp))
            .background(artBg)
            // C3: 歌词本打开期间隐藏卡片内容(系统启动动画隐喻:app 打开后图标位置
            // 变空,直到动画回到位置才显示图标)。alpha 是 progress 的连续纯函数(非
            // 二值开关),与 overlay 容器 alpha(fracRange(pp,0,0.08))交叉淡化,消除
            // "同帧切换"风险。mp=0 alpha=1(可见); mp≥0.05 alpha=0(隐藏)。两个 alpha
            // 之和恒>0.4,无空帧闪烁。收起中途打断(弹回)时 alpha 跟 progress 自动回退。
            // 放在 .background 之后:背景(artBg)不受 alpha 影响,卡片矩形始终在位
            // 作占位;只内容(HeaderRow/Preview/Pill)被淡化。
            .graphicsLayer {
                alpha = 1f - (vm.morph.progress.value / 0.05f).coerceIn(0f, 1f)
            }
            // v1.3.x morph P0(设计文档 §3.3-2):卡片 window 坐标 Rect 持续上报——
            // morph overlay 展开起点/收起终点取卡片实时位置(播放页滚动、切歌后
            // bounds 变化都实时跟随)。P0 只上报无消费者,行为零变化。
            .onGloballyPositioned { coords ->
                // 同封面/歌手名锚：boundsInWindow 含覆盖层整页位移，减掉后是展开态坐标。
                val b = coords.boundsInWindowExt()
                vm.lyricsCardBounds = b.translate(0f, -vm.playerOverlayTranslateY)
            }
            // v1.3.x morph P4(§2.6 连点防抖):已开着(含 morph 进行中)不重复置位
            .clickable { if (lines.isNotEmpty() && !vm.lyricsOn) vm.lyricsOn = true }
            .padding(horizontal = 20.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        com.shiyin.music.ui.components.LyricsCardHeaderRow(
            sourceLabel = if (ly != null) ly.sourceLabel else null,
            dimC = dimC,
            revealActive = revealActive,
        )
        // 高度过渡:内容区尺寸动画 —— 加载态下这个 Box 的高就是加载行的高,变成歌词后
        // 目标高是歌词实际高,animateContentSize 负责 460ms 平滑过渡。裁剪由外层 Column
        // 的 clip(28.dp) 承担,上浮的行不会画出卡片圆角。
        Box(
            Modifier
                .fillMaxWidth()
                .animateContentSize(tween(460, easing = RevealEase)),
        ) {
            if (hasLyrics) {
                val durMs = if (vm.player.durationMs > 0) vm.player.durationMs else track.durationMs
                val activeI = ly!!.parsed.activeIndex(vm.player.displayPositionMs(), durMs, ly.offsetMs)
                // v1.3.x: 去掉卡片底部的「展开歌词」胶囊(用户:点卡片本体就能展开,胶囊是
                // 冗余入口,还占掉能多显示几行歌词的空间);预览窗口 4 → 6 行。
                // fg 用 lyricTextC(跟随歌词颜色档),不再用 artFg(那是 UI 控件色)。
                com.shiyin.music.ui.components.LyricsCardPreview(
                    lines = lines.map { it.text },
                    activeIndex = activeI,
                    fg = lyricTextC,
                    fontSize = 19.sp,
                    lineHeight = 28.sp,
                    revealActive = revealActive,
                )
            } else {
                // ⚠️ 必须自己再包一层 Column:Box 的子项是**叠放**的,而这几段文案/胶囊
                // 原本是 Column 的兄弟(竖排 + 6dp 间距)。直接在 Box 里并列 → 全部叠在
                // 一起(真机实测:"这首歌暂无歌词"、提示文案、两颗胶囊互相压住)。
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    when (vm.lyState) {
                        // 加载行走下面覆盖层(才能做退场淡出),这里不再画一遍。
                        LyState.Searching -> Unit
                        LyState.Failed -> {
                            // v1.3.x: 匹配失败原因透传(agent websearch 的 HTTP 429/网络异常/未配置等);
                            // 普通匹配无原因 → 默认"未找到"文案 + 录音类提示。
                            Text(vm.lyFailReason ?: "未找到匹配的歌词", style = body(16f, FontWeight.ExtraBold, artFg), modifier = Modifier.padding(top = 2.dp))
                            if (vm.lyFailReason == null) {
                                Text(
                                    "录音、语音类文件通常没有歌词条目，可手动导入 .lrc",
                                    style = body(12.5f, FontWeight.Normal, dimC).copy(lineHeight = 18.sp),
                                )
                            }
                            // v1.3.10 需求 A32:「在线匹配歌词」放在**中间**(用户定稿:"在他们中间加一个")。
                            // 用 FlowRow 而不是 Row:pill 在窄屏一行放不下时会自动换行,不挤爆卡片。
                            // 2026-10-26:「导入 .lrc 文件」pill **删除**——「切换歌词来源」弹窗里
                            // 已有常驻的「本地 lrc 文件」入口，同一能力不必摆两处（用户明确要求）。
                            androidx.compose.foundation.layout.FlowRow(
                                Modifier.padding(top = 8.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Box(
                                    Modifier
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(btnBg)
                                        .clickable { vm.lyricsSourcePicker = true }
                                        .padding(horizontal = 16.dp, vertical = 10.dp)
                                ) { Text("切换歌词来源", style = body(12.5f, FontWeight.Bold, artFg)) }
                                Box(
                                    Modifier
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(btnBg)
                                        .clickable { vm.rematchAuto() }
                                        .padding(horizontal = 16.dp, vertical = 10.dp)
                                ) { Text("在线匹配歌词", style = body(12.5f, FontWeight.Bold, artFg)) }
                            }
                        }
                        LyState.Idle -> {
                            Text("这首歌暂无歌词", style = body(16f, FontWeight.ExtraBold, artFg), modifier = Modifier.padding(top = 2.dp))
                            // 2026-10-26：删过歌词的歌**永远不会再自动匹配**（持久化黑名单、跨重启），
                            // 而此前界面一个字都不说 ⇒ 用户只会觉得"少部分歌莫名其妙不自动匹配"。
                            // 用户拍板：**加说明 + 恢复入口**。
                            val autoBlocked = vm.isLyricsAutoBlocked(track.id)
                            Text(
                                if (autoBlocked) "你删过这首歌的歌词，已停止自动匹配"
                                else "按「歌名 + 歌手 + 时长」在线匹配，或导入同名 .lrc 文件",
                                style = body(12.5f, FontWeight.Normal, dimC).copy(lineHeight = 18.sp),
                            )
                            Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Box(
                                    Modifier
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(artFg)
                                        .clickable { vm.matchLyricsManually() }
                                        .padding(horizontal = 16.dp, vertical = 10.dp)
                                ) { Text("在线匹配歌词", style = body(12.5f, FontWeight.Bold, artBg)) }
                                // 恢复：把这首歌移出黑名单并立刻重试（复用"手动匹配"那条链路）。
                                // 只在被挡时出现——正常歌单摆一个会误导。
                                if (autoBlocked) {
                                    Box(
                                        Modifier
                                            .clip(RoundedCornerShape(999.dp))
                                            .background(btnBg)
                                            .clickable { vm.restoreLyricsAutoMatch(track.id) }
                                            .padding(horizontal = 16.dp, vertical = 10.dp)
                                    ) { Text("恢复自动匹配", style = body(12.5f, FontWeight.Bold, artFg)) }
                                }
                            }
                        }
                    }
                }
            }
            // 识别中的加载行:转变那一帧起退场(alpha 1→0 160ms;缩放 1→0.82 200ms),
            // 与歌词逐行入场、高度过渡同时进行。退场期间 AnimatedVisibility 仍占位,
            // 所以 animateContentSize 的起点就是加载态高度。
            //
            // 抽成独立 composable:这里在 Column 里的 Box 内,ColumnScope 的
            // AnimatedVisibility 扩展会遮蔽顶层重载并报 implicit receiver 错。
            LoadingRowExit(
                visible = !hasLyrics && vm.lyState == LyState.Searching,
                modifier = Modifier.align(Alignment.TopStart),
            ) {
                LyricsLoadingRow(
                    progressText = vm.lyProgressText ?: "正在匹配歌词…",
                    subtitle = "${track.title} · ${track.artist} · ${formatDuration(track.durationSec)}",
                    artFg = artFg, dimC = dimC, btnBg = btnBg,
                    onCancel = if (vm.lyProgressText != null) ({ vm.cancelLyricsSearch() }) else null,
                )
            }
        }
    }
}

/** 加载行退场包装(visible 由真变假时播 alpha 1→0 160ms + 缩放 1→0.82 200ms)。
 *  单独一个 composable 是为了让 `AnimatedVisibility` 解析到顶层重载 —— 卡片里
 *  ColumnScope 的同名扩展会遮蔽它。 */
@Composable
private fun LoadingRowExit(
    visible: Boolean,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    AnimatedVisibility(
        visible = visible,
        enter = EnterTransition.None,
        exit = fadeOut(tween(160)) + scaleOut(targetScale = 0.82f, animationSpec = tween(200)),
        modifier = modifier,
    ) { content() }
}

/**
 * 「识别中」的加载行(转圈 + 进度文案 + 取消)。
 *
 * 之所以从卡片里抽出来:它同时被两条路径用 —— 加载态直接渲染,以及"识别中→已有歌词"
 * 时作为覆盖层做退场淡出(那时 vm.lyState 已不是 Searching,不能再从状态里取)。
 */
@Composable
private fun LyricsLoadingRow(
    progressText: String,
    subtitle: String,
    artFg: Color,
    dimC: Color,
    btnBg: Color,
    onCancel: (() -> Unit)? = null,
) {
    Row(
        Modifier.padding(top = 8.dp, bottom = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val t = rememberInfiniteTransition(label = "lspin")
        val angle by t.animateFloat(
            0f, 360f,
            infiniteRepeatable(tween(1000, easing = LinearEasing), RepeatMode.Restart),
            label = "langle",
        )
        androidx.compose.foundation.Canvas(Modifier.size(26.dp).rotate(angle)) {
            val sw = 3.dp.toPx()
            drawCircle(color = btnBg, style = Stroke(sw), radius = (size.minDimension - sw) / 2)
            drawArc(
                color = artFg, startAngle = -90f, sweepAngle = 90f, useCenter = false,
                style = Stroke(sw, cap = StrokeCap.Round),
                topLeft = Offset(sw / 2, sw / 2),
                size = Size(size.width - sw, size.height - sw),
            )
        }
        Column {
            Text(progressText, style = body(14f, FontWeight.ExtraBold, artFg))
            Text(
                subtitle,
                style = body(11.5f, FontWeight.Normal, dimC),
                modifier = Modifier.padding(top = 2.dp),
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        // v1.3.x: 长耗时匹配(agent websearch,10-60 秒)提供取消——等待期间随时止损。
        if (onCancel != null) {
            Box(
                Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(btnBg)
                    .clickable { onCancel() }
                    .padding(horizontal = 14.dp, vertical = 8.dp),
            ) { Text("取消", style = body(12.5f, FontWeight.Bold, artFg)) }
        }
    }
}
