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
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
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
import com.shiyin.music.ui.theme.Caprasimo
import com.shiyin.music.ui.theme.LocalOrganic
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

@Composable
fun PlayerScreen(vm: MainViewModel) {
    val c = LocalOrganic.current
    val rootView = androidx.compose.ui.platform.LocalView.current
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
                        // 中文没加粗的根因：`heading()` 用的 Caprasimo **只有 Normal 一个字重、
                        // 且不含 CJK 字形** —— 英文走 Caprasimo 的重体、中文却回退到系统**常规**体，
                        // 于是"英文粗、中文细"（用户实测播放页歌名太细）。
                        // 显式要求 Bold：Caprasimo 侧由 FontSynthesis 合成粗体，中文回退链也取
                        // 系统的粗体面 —— 与底栏标签（Figtree + FontWeight.Bold）同粗细。
                        style = heading(24).copy(fontWeight = FontWeight.Bold),
                        maxLines = 1,
                        // v5.2 #66: 长歌名跑马灯——停 6s 后循环滚出未显示部分（火车过隧道）。
                        modifier = Modifier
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
                        modifier = Modifier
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
                    contentAlignment = Alignment.Center,
                ) {
                    com.shiyin.music.ui.components.FavIcon(
                        vm.isFav(track.id), 30.dp, c.n500, interactionSource = favSrc,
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
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(c.n200)
                )
                Box(
                    Modifier
                        .fillMaxWidth(shownPct)
                        .height(6.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(c.accent)
                )
                // v1.4.0:必须显式竖直居中 —— BoxWithConstraints 默认 contentAlignment 是 TopStart,
                // 而滑块用 requiredSize(15.dp) 真的溢出父级 6dp 高度 → 它会被摆在盒子**顶部**,
                // 圆心比条身圆心低 (15-6)/2 = 4.5dp,视觉上"旋钮吊在进度条下方"。
                //
                // ⚠️ 必须用 CenterStart 而**不是 Center**:Center = BiasAlignment(0,0) 会**连水平
                // 一起居中**,把滑块先摆到条中央(50%),随后 `.offset(x = …*shownPct)` 再叠加上去
                // → 圆心实际落在「50% + 进度」。表现为"刚开始播,圆心就已经过半",进度接近末尾时
                // 圆心直接跑出条外看不见。CenterStart = BiasAlignment(-1, 0):水平靠 start、
                // 竖直居中,offset 便从条首起算,圆心才与填充头部重合。
                androidx.compose.foundation.layout.BoxWithConstraints(
                    Modifier.fillMaxWidth(),
                    contentAlignment = Alignment.CenterStart,
                ) {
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
                    // 外层 wrapper 用 requiredSize(thumbSize) 保住原定位语义
                    // (offset = (maxWidth - thumbSize) * shownPct,与 15dp 版本一致);
                    // 光晕 requiredSize(thumbSize + 16.dp) 在 wrapper 内居中,溢出部分
                    // 是绘制,不参与命中测试(触区仍由父级 6dp Box 的 pointerInput 决定)。
                    Box(
                        Modifier
                            .offset(x = (maxWidth - thumbSize) * shownPct)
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
            // v1.3.x 实测反馈(两次):时间行与进度条**挨得太近**——加 12dp 上间距
            // (原来只有进度条 Box 底部到文字的自然间距,视觉上贴在一起)。
            Row(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 14.dp), horizontalArrangement = Arrangement.SpaceBetween) {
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
                Box(
                    Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .clickable { vm.player.toggleShuffle() },
                    contentAlignment = Alignment.Center,
                ) { OIcon(Lucide.Shuffle, 19.dp, if (vm.player.shuffleFlag) c.a700 else c.n500) }
                Box(
                    Modifier
                        .size(52.dp)
                        .clip(CircleShape)
                        .clickable { vm.player.prev() },
                    contentAlignment = Alignment.Center,
                ) { OIcon(Lucide.SkipBack, 26.dp, c.text) }
                Box(
                    Modifier
                        .size(74.dp)
                        .shadowMd(CircleShape)
                        .clip(CircleShape)
                        .background(c.accent)
                        .clickable { vm.player.toggle() },
                    contentAlignment = Alignment.Center,
                ) {
                    OIcon(
                        if (vm.player.isPlaying) Lucide.Pause else Lucide.Play,
                        28.dp, Color.White,
                        modifier = if (vm.player.isPlaying) Modifier else Modifier.offset(x = 2.dp),
                    )
                }
                Box(
                    Modifier
                        .size(52.dp)
                        .clip(CircleShape)
                        .clickable { vm.player.next() },
                    contentAlignment = Alignment.Center,
                ) { OIcon(Lucide.SkipForward, 26.dp, c.text) }
                Box(
                    Modifier
                        .size(42.dp)
                        .clip(CircleShape)
                        .clickable { vm.player.cycleRepeat() },
                    contentAlignment = Alignment.Center,
                ) {
                    OIcon(
                        // v1.3.10 需求 A25:单曲循环用官方 repeat-1 图标,
                        // 不再在 Repeat 上叠一个 9sp 的"1"(叠字又糊又土)。
                        if (vm.player.repeatMode == XPlayer.REPEAT_MODE_ONE) Lucide.Repeat1 else Lucide.Repeat,
                        19.dp,
                        if (vm.player.repeatMode != XPlayer.REPEAT_MODE_OFF) c.a700 else c.n500,
                    )
                }
            }

            // 固定两端 + 中间自选（1..4）同一行，40dp 方形热区，纯线性图标、无底色。
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PlayerBarIcon(Lucide.Speaker, 21.dp) {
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
            }

            LyricsPeekCard(vm, artBg, artFg, dimC, btnBg)
        }

        // ⚠️ 顶栏是**外层 Box 的最后一个子项**（后绘制 = 叠在滚动内容之上），**不在滚动容器里**。
        // 2026-10-19 我把它错插进了下面 `LyricsPeekCard` 的内部 —— 于是播放页顶栏整个不见了、
        // 两个按钮跑到歌词卡片底部。用户截图确认后修正到此处。
        // 位置/大小/样式与原版一字不改；insets 与留白自带（外层 Box 只额外承担了
        // 底部导航栏让位，见上面的 .navigationBarsPadding）。
        Row(
            Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 24.dp).padding(top = 6.dp),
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

/** 底栏统一按钮：40dp 方形热区、圆角方形水波纹、纯线性图标，无背景光圈。 */
@androidx.compose.runtime.Composable
private fun PlayerBarIcon(icon: androidx.compose.ui.graphics.vector.ImageVector, iconSize: androidx.compose.ui.unit.Dp = 20.dp, onClick: () -> Unit) {
    val c = LocalOrganic.current
    Box(
        Modifier
            .size(40.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { OIcon(icon, iconSize, c.n600) }
}

@Composable
private fun LyricsPeekCard(vm: MainViewModel, artBg: Color, artFg: Color, dimC: Color, btnBg: Color) {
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
        Modifier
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
