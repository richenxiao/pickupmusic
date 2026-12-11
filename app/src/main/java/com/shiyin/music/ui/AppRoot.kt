package com.shiyin.music.ui

import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.EaseOutCubic
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.first
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.ui.layout.layout
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.foundation.Canvas
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.mediarouter.app.SystemOutputSwitcherDialogController
import com.shiyin.music.FilesView
import com.shiyin.music.MainViewModel
import com.shiyin.music.Tab
import com.shiyin.music.data.Track
import com.shiyin.music.data.formatDuration
import com.shiyin.music.ui.components.ArtCache
import com.shiyin.music.ui.components.CoverArt
import com.shiyin.music.ui.components.CoverTransition
import com.shiyin.music.ui.components.DialogAction
import com.shiyin.music.ui.components.DialogActionsRow
import com.shiyin.music.ui.components.FavIcon
import com.shiyin.music.ui.components.OIcon
import com.shiyin.music.ui.components.OrganicSlider
import com.shiyin.music.ui.components.OrganicSwitch
import com.shiyin.music.ui.components.PillButton
import com.shiyin.music.ui.components.RoundCheck
import com.shiyin.music.ui.components.SheetActionRow
import com.shiyin.music.ui.components.SheetDivider
import com.shiyin.music.ui.components.SheetOverlay
import com.shiyin.music.ui.components.SheetSongHeader
import com.shiyin.music.ui.components.body
import com.shiyin.music.ui.components.coverPalette
import com.shiyin.music.ui.components.heading
import com.shiyin.music.ui.components.rememberCandidateArt
import com.shiyin.music.ui.components.rememberCoverPalette
import com.shiyin.music.ui.components.shadowLg
import com.shiyin.music.ui.components.shadowMd
import com.shiyin.music.ui.icons.Lucide
import com.shiyin.music.ui.screens.HomeScreen
import com.shiyin.music.ui.screens.LibraryScreen
import com.shiyin.music.ui.screens.LyricsScreen
import com.shiyin.music.ui.screens.OnboardingScreen
import com.shiyin.music.ui.screens.PermStep
import com.shiyin.music.ui.screens.PlayerScreen
import com.shiyin.music.ui.screens.SearchScreen
import com.shiyin.music.ui.screens.SettingsHost
import com.shiyin.music.ui.theme.LocalOrganic
import com.shiyin.music.ui.theme.Motion
import kotlin.math.roundToInt
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import com.shiyin.music.ui.components.ThreeStopSegmentedControl

@OptIn(
    androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.animation.ExperimentalSharedTransitionApi::class,
)
@Composable
fun AppRoot(vm: MainViewModel) {
    val c = LocalOrganic.current
    Box(
        Modifier
            .fillMaxSize()
            .background(c.bg),
    ) {
        if (!vm.settingsLoaded) return@Box

        if (vm.isOnboarding) {
            Box(Modifier.statusBarsPadding().navigationBarsPadding()) {
                OnboardingScreen(vm)
            }
            return@Box
        }

        // Permission revoked (or auto-reset) after onboarding: show the
        // permission step again instead of an inexplicably empty library.
        if (!vm.hasMediaPermission) {
            Box(Modifier.statusBarsPadding().navigationBarsPadding()) {
                PermStep(vm)
            }
            return@Box
        }

        RootBackHandler(vm)

        LaunchedEffect(vm.playerOpen, vm.albumAfterPlayerExit) {
            val key = vm.albumAfterPlayerExit
            if (!vm.playerOpen && key != null) {
                vm.albumAfterPlayerExit = null
                vm.pendingLibraryReveal = false
                vm.albumExternalEnter = true
                vm.openAlbumDetailDirect(key)
            }
        }

        // ── 阶段 A 兜底：BottomNav 门控的解除保证 ────────────────────────────
        // 底栏的隐去条件用到 playerFlightFading / playerCoverHidden 这两条"飞行进行中"
        // 信号，它们平时由 sheet 内的 LaunchedEffect 在淡出走完时清掉。但那两条依赖
        // 组合存活：退出途中组合被拆（切页 / 关详情 / 进程被回收重建）时它们可能停在
        // true，底栏就再也不回来了——比原来的"提前露一下"严重得多。播放页已经关掉时，
        // 给一个远大于一次飞行（500ms）的兜底窗口，到了就强清。
        LaunchedEffect(vm.playerOpen) {
            if (!vm.playerOpen) {
                kotlinx.coroutines.delay(1500)
                vm.playerFlightFading = false
                vm.playerCoverHidden = false
            }
        }

        // v5.2: 设备图标实时更新——从系统输出切换器/任何二级 Activity 返回(ON_RESUME)
        // 时刷新当前输出设备。refreshActiveDevice 幂等：只在真实路由变了才改图标，所以
        // 即便用户只是打开过设备列表、没真切换，图标也不会误变（满足"没切换不触发"的要求）。
        val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
        androidx.compose.runtime.DisposableEffect(lifecycleOwner) {
            val obs = androidx.lifecycle.LifecycleEventObserver { _, e ->
                if (e == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                    vm.deviceRouter.refreshDeviceList()
                    vm.deviceRouter.refreshActiveDevice()
                    // v1.2.0 #9: 延迟再读一次——系统 Output Switcher 返回后路由可能
                    // 尚未就绪，即时读拿到旧值（仍显示蓝牙）；切回本机不触发 BT 断连、
                    // deviceChanges 不 fire，ON_RESUME 是唯一触发点，故在此补一发延迟重读。
                    vm.deviceRouter.refreshActiveDeviceSoon()
                }
            }
            lifecycleOwner.lifecycle.addObserver(obs)
            onDispose { lifecycleOwner.lifecycle.removeObserver(obs) }
        }

        // v4.3: Spotify-style push drawer — ONE Animatable drives both the main
        // content's push+scale and the drawer's slide, synchronously (easeOut).
        val sidebarEasing = CubicBezierEasing(0.4f, 0f, 0.2f, 1f)
        val sidebarProgress = remember { Animatable(if (vm.sidebarOpen) 1f else 0f) }
        LaunchedEffect(vm.sidebarOpen) {
            sidebarProgress.animateTo(
                if (vm.sidebarOpen) 1f else 0f,
                animationSpec = tween(if (vm.sidebarOpen) 300 else 250, easing = sidebarEasing),
            )
        }

        // 侧边栏右滑阈值——过阈值后交给上面的 LaunchedEffect 接管展开动画。
        // v1.3.3: 48→20dp——实测反馈右滑常没反应,阈值过高是主因之一。
        // (手势本体在下方内容 Box 的 Final-pass pointerInput 里,见 v1.3.5 注释。)
        val openThresholdPx = with(LocalDensity.current) { 20.dp.toPx() }

        // A track change can land on a song without lyrics while the
        // fullscreen lyric sheet is open — close it instead of a blank page.
        LaunchedEffect(vm.lyricsOn, vm.currentLyrics) {
            if (vm.lyricsOn && vm.currentLyrics?.parsed?.isEmpty != false) {
                vm.closeLyricsInstant()
            }
        }

        // 搜索框的 BasicTextField 拿到焦点后没有谁去释放；三页又常驻组合，
        // 切走之后窗口焦点一变（关 sheet/弹窗、转场落定），系统会把 IME 重新
        // 关联到这个仍持焦点的输入框 ⇒ 键盘在音乐库/歌手页等任何地方凭空弹出
        // （用户 2026-11-14 录屏 V2-1）。离开搜索页的当帧清掉它。
        // 2026-11-16：**覆盖层同样要清**。用户路径"搜索页→点专辑→进播放页→退出播放页"
        // 全程 tab 都是 Search，旧条件（只看 tab）一次都不触发；播放页关闭时窗口焦点
        // 一变，IME 立刻重新关联到仍持焦点的搜索框 ⇒ 键盘凭空弹出。
        // 只要搜索页被详情/播放页/歌词/Agent 盖住，就清焦点（覆盖层关掉也不恢复）。
        val focusManager = androidx.compose.ui.platform.LocalFocusManager.current
        val searchCovered = vm.playerOpen || vm.openedDetail != null ||
            vm.agentOpen || vm.lyricsOn || vm.qSheetOpen || vm.lySheet
        LaunchedEffect(vm.tab, searchCovered) {
            if (vm.tab != com.shiyin.music.Tab.Search || searchCovered) {
                focusManager.clearFocus(force = true)
            }
        }

        // main content
        // v1.2.0 #6: 各页面按页加 statusBarsPadding(首页/搜索/音乐库/设置等),歌手页(ArtistDetail)不加→
        // 写真铺到 y=0。Column 不加 top padding,彻底解耦:歌手页不受其他页高度影响(原条件 if 不重组)。
        // 底层主内容保留固定高度避让；播放页与共享元素覆盖层始终占满同一窗口。
        val playerMiniTransition = remember {
            PlayerMiniTransition(androidx.compose.animation.core.Animatable(1f))
        }
        // 播放页 ↔ 详情的封面飞行状态：详情宿主写、播放页层读（在 sheet 内容之上重画一份，
        // 消除「点封面后一进过渡闪一下奶白」，见 PlayerCoverFlightState 注释）。
        val playerCoverFlight = remember { com.shiyin.music.ui.PlayerCoverFlightState() }
        Box(Modifier.fillMaxSize()) {
            Box(
                Modifier
                    .fillMaxSize()
                    .navigationBarsPadding()
                // 不加 imePadding——它会随键盘把整个 Column(含 MiniPlayer/BottomNav)顶起,
                // "搜索页弹键盘顶飞底部导航栏"的根源。键盘盖住底部导航即可;要避让键盘的
                // 界面各自处理:AgentScreen 根 Column 自带 imePadding,播放 sheet 内容在
                // ModalBottomSheet 内部也单独 imePadding(输入框随键盘顶起靠它们)。
                .graphicsLayer {
                    val p = sidebarProgress.value
                    translationX = size.width * 0.5f * p
                    scaleX = 1f - 0.05f * p
                    scaleY = 1f - 0.06f * p
                    transformOrigin = TransformOrigin(0f, 0.5f) // pivot left, so scale+translate leaves no gap
                },
            ) {
            // v1.3.5: 手势挂在内容 Box 自身(不再叠 overlay——旧 overlay 叠最上层把
            // down 事件命中拦截,下方卡片全部点不了)。本手势用 **Final pass**:
            // 子节点(横滚卡片行/竖滚列表/clickable)在 Main pass 先处理,处理完轮到
            // 本手势——被消费(横滚正在滚)的事件直接放弃,不与任何滚动冲突;只有
            // 横滚行翻到最左顶格、LazyRow 不再消费(事件未消费)时,继续右滑才累计
            // 过阈值开抽屉。空白区无子节点消费,右滑照常开。这正是"滑到顶再右滑
            // 拉侧边栏,其余时候互不干扰"的语义。
            val onHomePage = vm.tab == com.shiyin.music.Tab.Home &&
                vm.albumKey == null && vm.artistKey == null && vm.plId == null && vm.folderKey == null &&
                !vm.settingsOpen && !vm.recentOpen && !vm.statsOpen && !vm.updatesOpen && !vm.agentOpen &&
                // 播放页覆盖层就在本手势 Box 里；不排除它的话，在播放页上右滑会拉开侧栏。
                !vm.playerOpen
            var bottomChromeHeightPx by remember { mutableIntStateOf(0) }
            val gestureBox = Modifier
                .fillMaxSize()
                .then(
                    if (vm.agentOpen) Modifier
                    else Modifier.padding(bottom = with(LocalDensity.current) { bottomChromeHeightPx.toDp() }),
                )
                .then(
                    if (onHomePage && sidebarProgress.value < 0.001f) Modifier
                        .pointerInput(openThresholdPx) {
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Final)
                                var netX = 0f; var absY = 0f
                                while (true) {
                                    val event = awaitPointerEvent(PointerEventPass.Final)
                                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                    // 别人消费过(横滚行/竖滚列表/长按)→ 放弃本次
                                    if (change.isConsumed) break
                                    netX += change.positionChange().x
                                    absY += kotlin.math.abs(change.positionChange().y)
                                    if (netX >= openThresholdPx && netX >= absY * 0.45f) {
                                        vm.sidebarOpen = true
                                        change.consume()
                                        break
                                    }
                                    if (!change.pressed) break
                                }
                            }
                        }
                    else Modifier
                )
            Box(gestureBox) {
                // 2026-12-09 D②：导航栏内边距挂在**页面舞台**上，而不是随 playerOpen 开关。
                // 旧写法打开播放页时把这条 padding 撤掉 ⇒ 页面视口突然变高、短歌手页的
                // LazyColumn 被 clamp 回顶部，名字自己从顶部居中掉回中间（用户截图 3）。
                androidx.compose.animation.SharedTransitionLayout(Modifier.fillMaxSize()) {
                    val sharedScope = this
                    Box(Modifier.fillMaxSize()) {
                    // 播放页的轻微压暗只作用于 tab 舞台；详情与它的共享飞行层
                    // 必须留在原层级，否则点封面时会先闪一块黑、回退时又遮住写真。
                    Box(
                        Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                alpha = if (vm.playerOpen && vm.openedDetail == null) {
                                    playerMiniTransition.progress * 0.12f
                                } else 0f
                            }
                            .background(Color.Black)
                            .zIndex(0.5f),
                    )
                    // v1.3.x:恢复原版交叉淡化转场(fadeIn+fadeOut)——slide 转场被
                    // 用户否决("切换途中错误渲染前一页元素"),换回淡入淡出。窗口底色
                    // 已由 values-night/themes.xml 覆盖深色、AppRoot 根 Box 铺 c.bg,
                    // fade 半透明期透出的是与主题同色的 c.bg(或同主题的 window 底),
                    // 不再透亮白窗口底。
                    // v1.3.x 第4项:设置一级页的滚动状态提升到 AnimatedContent 之上
                    // (这里),换路由销毁子页时不跟着销毁;SettingsRoot 用它做
                    // verticalScroll——返回后停在进入子页前的位置。按 view 分键,不共享。
                    val settingsScrollStates = remember { LinkedHashMap<String, ScrollState>() }
                    // P7 切页随动：pager 写"浮点页码"，详情层按它平移。
                    val pagerOffset = androidx.compose.runtime.remember {
                        androidx.compose.runtime.mutableFloatStateOf(
                            when (vm.tab) {
                                Tab.Home -> 0f
                                Tab.Search -> 1f
                                Tab.Library -> 2f
                            },
                        )
                    }
                    // 详情层当前渲染的是哪一页：切页期间仍是旧页（随页面滑出），
                    // 动画结束后才切到新页。
                    var detailTab by remember { mutableStateOf(vm.tab) }
                    val contentKey = when {
                        vm.agentOpen -> "agent"
                        vm.splitEditFor != null -> "split"
                        vm.settingsOpen -> "settings"
                        vm.recentOpen -> "recent"
                        vm.statsOpen -> "stats"
                        vm.updatesOpen -> "updates"
                        // 2026-10-29（A3b）：三个底栏 tab 合并成**一个**路由键。
                        // 关键：AnimatedContent 以 targetState 为 key 决定子页身份，
                        // 若按 `tab:Home` / `tab:Library` 分键，切 tab 就是"销毁旧页+建新页"——
                        // 离开的那页整棵被丢弃，反向回来要重建（首页首帧组合 ~100ms，
                        // gfxinfo 95th 117ms，就是用户报的"到首页顿一下"）。
                        // 合并成一个键后 tab 之间的切换不再进 AnimatedContent，
                        // 改由 TabPager 内部滚动完成，三页常驻不重建（FlClash 的 PageView 同款）。
                        else -> "tabs"
                    }
                    AnimatedContent(
                        targetState = contentKey,
                        transitionSpec = {
                            // 2026-10-29（A3）：对着 FlClash 的**源码**改。
                            //
                            // FlClash `lib/pages/home.dart` 的 `_FadeTabPage`：
                            //   FractionalTranslation(-delta) + Opacity(1 - |delta|)
                            //   delta = enabled ? offset : 0
                            // ⇒ **要么纯滑动（opacity 恒 1），要么纯淡化（位移被抵消成 0）**，
                            //   永远不同时做两件事。
                            //
                            // 拾音这里原本 `fadeIn/fadeOut` **和** `slideIn/slideOut` 同时跑：
                            // 两页一边各以半透明滑过对方、一边互相淡化 ⇒ 机械上必然出残影
                            // （改前实测帧：E:\tmp\pm_tab\s_010.png，标题被压成「音乐库好」）。
                            //
                            // 按 FlClash 的 scroll 模式：**只留位移，去掉全部 alpha**。
                            //
                            // ⚠️ 2026-10-29 追加修正：原来两页位移比例是**错的** ——
                            //   进场 屏宽/6（16%），退场 屏宽/24（**只有 2.5%**），两个方向、
                            //   两个速度。结果退场页几乎没走开，就整块压在新页下面 ⇒
                            //   用户看到的"切换途中残留很多元素"（切完则干净，实测 bbox=None）。
                            //   FlClash 用的是 PageView：两页各移动**一整屏宽**、并排交接、
                            //   同速同曲线，全程零重叠。这里照做：都用满宽 + 同一套时长/曲线。
                            if (initialState == "agent" && targetState == "tabs") {
                                // Agent 回首页是收起一张对话页，不再让首页横穿整屏。
                                slideInHorizontally(
                                    animationSpec = tween(Motion.EnterMs, easing = Motion.EmphasizedDecelerate),
                                    initialOffsetX = { -(it / 24).coerceAtLeast(1) },
                                ) + fadeIn(tween(180)) togetherWith slideOutHorizontally(
                                    animationSpec = tween(250, easing = Motion.EmphasizedDecelerate),
                                    targetOffsetX = { it / 6 },
                                ) + fadeOut(tween(180))
                            } else {
                            val forward = routeDepth(targetState) >= routeDepth(initialState)
                            val dir = if (forward) 1 else -1
                            slideInHorizontally(
                                animationSpec = tween(
                                    durationMillis = Motion.EnterMs,
                                    easing = Motion.EmphasizedDecelerate,
                                ),
                                initialOffsetX = { dir * it },
                            ) togetherWith slideOutHorizontally(
                                animationSpec = tween(
                                    durationMillis = Motion.EnterMs,
                                    easing = Motion.EmphasizedDecelerate,
                                ),
                                targetOffsetX = { -dir * it },
                            )
                            }
                        },
                        label = "screen",
                    ) { key ->
                        // v1.2.0 #6: 非歌手页加 statusBarsPadding(内容回到状态栏下);歌手页由 LibraryScreen 内部
                        // 处理(ArtistDetail 不加→写真 y=0)。解耦:歌手页不受这些页高度影响。
                        // v1.3.x:每页内容铺不透明 c.bg——交叉淡化时(fadeIn/fadeOut 半透明
                        // 期)新旧页元素在半透明下重叠错叠(用户:"切换途中错误渲染前一页元素")。
                        // 统一不透明背景让每页自成一个不透明平面,fade 透出的是同色 c.bg,
                        // 前景元素不再跨页交叉。
                        val pad = Modifier.fillMaxSize().statusBarsPadding().background(c.bg)
                        when {
                            key == "agent" -> Box(pad) { com.shiyin.music.ui.screens.AgentScreen(vm) }
                            // v22: 专辑整轨拆分为单曲 —— 独立的两步录入界面
                            key == "split" -> Box(pad) { com.shiyin.music.ui.screens.SplitEditorScreen(vm) }
                            // FlClash 方案 B（2026-11-15）：设置内部不再走 key 换页 ——
                            // contentKey 固定 "settings"，页栈由 SettingsStack 常驻渲染，
                            // 转场 = 单一进度 p 的整页位移 + 父页 30% 视差 + 10% 压暗。
                            key == "settings" -> Box(pad) {
                                com.shiyin.music.ui.screens.SettingsStack(
                                    vm,
                                    scrollStates = settingsScrollStates,
                                )
                            }
                            key == "recent" -> Box(pad) { com.shiyin.music.ui.screens.RecentPlaysScreen(vm) }
                            key == "stats" -> Box(pad) { com.shiyin.music.ui.screens.ListeningStatsScreen(vm) }
                            key == "updates" -> Box(pad) { com.shiyin.music.ui.screens.YourUpdatesScreen(vm) }
                            // A3b：三个 tab 走同一个常驻 pager（页内自己处理 padding/背景）
                            key == "tabs" -> TabPager(
                                vm, sharedScope, pagerOffset,
                                // 切页开始：详情宿主保持旧页实例随页面滑出；同时把返回键/
                                // 封面从共享 overlay 拉回页内（否则它们不跟页平移、钉在屏上）。
                                onSwitchStart = { vm.tabSwitching = true },
                            ) { fromIdx ->
                                // 落定：这时才把展示页切到新页并丢弃旧页详情。
                                // detailTab 变化 ⇒ 旧宿主销毁，回来时是干净的根页。
                                detailTab = vm.tab
                                vm.discardOtherDetails(vm.tab)
                                vm.tabSwitching = false
                                Diag.d("FlyDebug", "tabSettled from=$fromIdx to=${vm.tab}")
                            }
                            else -> LibraryScreen(vm, sharedScope)
                        }
                    }
                    // 统一详情覆盖层：在舞台之上、底栏/迷你条之下（二者是 Column 后续兄弟）。
                    // P7 切页随动：详情层不在 pager 里，靠 pagerOffset 自己平移。
                    // 2026-11-16（用户两次复测后拍板）：
                    //  · 切页过程中**专辑页要跟着整页一起滑走**，不能半路露出首页列表；
                    //  · 切完之后才丢弃，回来时是干净的根页。
                    // 做法：宿主按 `detailTab`（当前展示详情的那一页）分键 —— 切页期间
                    // detailTab 仍是旧页，宿主实例**原样保留**（shown/相位都不重建），
                    // 只是按 pagerOffset 平移，视觉上就是详情页随旧页滑出；
                    // TabPager 落定后才把 detailTab 切到新页并丢弃旧页详情（宿主随之销毁）。
                    val idxOf = { tb: Tab ->
                        when (tb) {
                            Tab.Home -> 0f
                            Tab.Search -> 1f
                            Tab.Library -> 2f
                        }
                    }
                    androidx.compose.runtime.key(detailTab) {
                        Box(
                            Modifier.fillMaxSize().graphicsLayer {
                                translationX = (idxOf(detailTab) - pagerOffset.floatValue) * size.width
                            },
                        ) {
                            DetailOverlayHost(vm, sharedScope, detailTab, playerCoverFlight = playerCoverFlight)
                        }
                    }
                    }   // ← inner Box（SharedTransitionLayout 的内容根）
                }       // ← SharedTransitionLayout
                // 页面仍在原 tab 舞台内，只有播放页与飞行层跨出底栏占位。

            }
            val cur = vm.trackById(vm.player.currentId)
            // v1.3.0: Agent 页是独立对话界面,不显示底部导航栏和 MiniPlayer。
            if (!vm.agentOpen) {
                // 底栏与迷你栏只负责底部叠放；它们始终占位，不再参与父级高度计算。
                Column(
                    Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .onSizeChanged { bottomChromeHeightPx = it.height }
                        .graphicsLayer {
                            // playerOpen=false 是关闭的终点，不再读取可能滞留的 slide 进度。
                            val navT = if (vm.playerOpen) {
                                (playerMiniTransition.progress / 0.38f).coerceIn(0f, 1f)
                            } else 0f
                            alpha = if (vm.playerOpen) 1f - navT else 1f
                            translationY = size.height * navT
                        }
                        .testTag("nav.chrome")
                        .onGloballyPositioned { coords ->
                            val np = coords.positionInWindow()
                            playerMiniTransition.nav = androidx.compose.ui.geometry.Rect(
                                np.x, np.y,
                                np.x + coords.size.width, np.y + coords.size.height,
                            )
                            if (com.shiyin.music.ui.AnimProbe.enabled) {
                                com.shiyin.music.ui.AnimProbe.record(
                                    "nav:pos",
                                    mapOf(
                                        "y" to coords.positionInWindow().y,
                                        "h" to coords.size.height.toFloat(),
                                        "chrome" to 0f,
                                        "open" to (if (vm.playerOpen) 1f else 0f),
                                        "coverHidden" to (if (vm.playerCoverHidden) 1f else 0f),
                                        "fading" to (if (vm.playerFlightFading) 1f else 0f),
                                        "promote" to (if (vm.detailPromoteBehind) 1f else 0f),
                                    ),
                                )
                            }
                        },
                ) {
                    if (cur != null) {
                        MiniPlayer(vm, cur, playerMiniTransition)
                    }
                    BottomNav(vm, animateSelection = false)
                }
            }
            }
            // 2026-12-09 D②：播放页是**根级 sibling**（不在带 navigationBarsPadding 的舞台里），
            // 满整窗绘制；舞台的视口/底栏占位不随 playerOpen 变化，展开/收起时歌手页不再抖。
            Box(Modifier.fillMaxSize().zIndex(20f)) {
                if (vm.playerOpen) {
                    PlayerMiniOverlay(vm, playerMiniTransition)
                    ToastHost(vm)
                }
                if (vm.playerOpen && !vm.playerCoverHidden && !vm.playerFlightFading) {
                    PlayerMiniTransitionOverlay(vm, playerMiniTransition)
                }
            }
            // 封面飞行层挂根级、z 高于 sheet：生命周期只跟 flight.active。
            // 反向路径 sheet 淡出 70ms 就关闭（open=false），挂在 sheet 里会被一起带走，
            // 宿主层接力时两套进度差一帧 ⇒ 用户看到的「抽搐/重叠」（2026-12-10）。
            // 可见性再加一条上下文闸门：只有播放页开着（前向）或反向飞行在途才许画 ——
            // 万一 active 被某条被打断的路径留在 true，也不允许在别的页面上悬停。
            Box(Modifier.fillMaxSize().zIndex(21f)) {
                if (playerCoverFlight.active &&
                    (vm.playerOpen || vm.playerReturnToExistingDetail)
                ) {
                    com.shiyin.music.ui.PlayerCoverFlightLayer(vm, playerCoverFlight)
                }
            }
        }

        // v4.3: Spotify-style push drawer — the main content above is pushed
        // right + scaled via graphicsLayer (driven by the same sidebarProgress
        // Animatable). The drawer slides in, and a subtle scrim dims the content.
        // Gate the whole stack on progress > 0 so that when the drawer is fully
        // closed the scrim + panel are removed from composition entirely —
        // leaving ZERO residual hit-test area over the main content. (Without
        // this guard, the always-present fillMaxSize scrim/panel intercepted
        // every touch on the underlying UI even when invisible.)
        if (sidebarProgress.value > 0.001f) {
            Box(
                Modifier
                    .fillMaxSize()
                    .then(if (vm.playerOpen) Modifier else Modifier.navigationBarsPadding())
                    .graphicsLayer { alpha = sidebarProgress.value * 0.35f }
                    .background(Color.Black)
                    .clickable(enabled = vm.sidebarOpen) { vm.sidebarOpen = false },
            )
            // drawer panel: 50 % width, rounded right edge, slides in from left
            Box(
                Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(0.5f)
                    .graphicsLayer {
                        translationX = -size.width * (1f - sidebarProgress.value)
                    }
                    .shadow(20.dp, RoundedCornerShape(topEnd = 28.dp, bottomEnd = 28.dp), clip = false)
                    .clip(RoundedCornerShape(topEnd = 28.dp, bottomEnd = 28.dp))
                    .background(c.surface)
                    .statusBarsPadding()
                    // v1.3.x 第1项:与主内容顶栏共用同一套顶部基准(见 TopBarTop/TopBarHeight)
                    // ——两边都是 statusBarsPadding + TopBarTop，品牌区与主顶栏等行高居中，
                    // 中心线自然对齐；不再各写各的 padding 靠肉眼凑。
                    .padding(horizontal = 20.dp)
                    .padding(top = com.shiyin.music.ui.components.TopBarTop),
            ) {
                // 2026-10-27（用户："最近播放的位置不要动，但调整一下这些功能中间的高度，
                // 稍微调大一点点"）：条目间距 16 → 20dp。**首个条目（最近播放）位置不受影响**
                // ——它由上方 BrandMark 的排布决定，这里只加大条目之间的间隙。
                Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
                    BrandMark()
                    // v4: sidebar restructured — 5 items, no file-management here.
                    // v1.3.x: Agent 提到"设置"前面(AI 是高频入口,不该排在最后),
                    // 图标 Sparkles(AI 语义)。条目间距 8→16dp(用户连续两轮要求加大)。
                    SidebarItem(Lucide.History, "最近播放") { vm.sidebarOpen = false; vm.recentOpen = true; vm.settingsOpen = false }
                    SidebarItem(Lucide.BarChart, "收听统计") { vm.sidebarOpen = false; vm.statsOpen = true; vm.settingsOpen = false }
                    SidebarItem(Lucide.Bell, "你的更新") { vm.sidebarOpen = false; vm.updatesOpen = true; vm.settingsOpen = false }
                    // v1.3.x: Agent 更名「拾光Agent」+ 换用定稿品牌图标
                    // (线稿即 res/drawable/ic_agent.xml)。
                    // vectorResource 直接把它变成 ImageVector，侧边栏签名不用改。
                    SidebarItem(
                        androidx.compose.ui.res.painterResource(com.shiyin.music.R.drawable.ic_agent),
                        "拾光Agent",
                    ) { vm.sidebarOpen = false; vm.agentOpen = true }
                    SidebarItem(Lucide.Settings, "设置") { vm.sidebarOpen = false; vm.openSettingsView(); vm.recentOpen = false; vm.statsOpen = false; vm.updatesOpen = false; vm.cleanEntry = false }
                    SidebarItem(Lucide.CircleInfo, "关于我们") { vm.sidebarOpen = false; vm.openSettingsView(); vm.navFilesTo(com.shiyin.music.FilesView.About) }
                }
            }
        }

        // v4.3: single-track edit dialog target (set from the track ⋮ menu)
        var trackEditFor by rememberSaveable { mutableStateOf<Long?>(null) }
        // v1.3.3 播放队列:独立 ModalBottomSheet(声明在播放 sheet 之后→后建窗口居上,
        // scrim 盖住播放页)。下拉/返回落在队列自己的 window:只收队列;队列收起后
        // 下拉/返回才轮到播放 sheet。沿用 v5.2 hotfix 3 的 sheetHasBeenVisible 闸门
        // ——rememberModalBottomSheetState 初始值就是 Hidden,不做闸门会在首次组合时
        // 立即触发 Hidden→关闭路径(重蹈"首次组合即误关"坑)。
        if (vm.qSheetOpen && vm.playerOpen) {
            val qSheetState = androidx.compose.material3.rememberModalBottomSheetState(
                skipPartiallyExpanded = true,
            )
            var qSheetHasBeenVisible by androidx.compose.runtime.remember { mutableStateOf(false) }
            androidx.compose.runtime.LaunchedEffect(qSheetState.currentValue, qSheetState.isVisible) {
                if (qSheetState.isVisible) qSheetHasBeenVisible = true
                if (qSheetHasBeenVisible && qSheetState.currentValue == androidx.compose.material3.SheetValue.Hidden && vm.qSheetOpen) {
                    vm.qSheetOpen = false
                    vm.qEdit = false
                }
            }
            androidx.compose.material3.ModalBottomSheet(
                onDismissRequest = { vm.qSheetOpen = false; vm.qEdit = false },
                sheetState = qSheetState,
                // v1.3.3b review#4: 删 sheetMaxWidth=M3 1.3+ 它同时约束 scrim 宽度,
                // 宽屏上 scrim 会不满宽(两侧播放页裸露可点)。项目其他 sheet 也不传。
                dragHandle = null,
                scrimColor = Color.Black.copy(alpha = 0.35f),
                containerColor = c.bg,
                shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
                // v5.2 同播放 sheet:置零默认 inset,系统栏由内容自己处理(底部导航栏
                // padding 在 QueueSheetContent 内),背景连续填充到屏幕底缘。
                contentWindowInsets = { WindowInsets(0, 0, 0, 0) },
            ) {
                // 高度由内容撑(替代原 SheetOverlay maxHeightFraction=0.64f):
                // LazyColumn 自带 maxHeight 约束,不足 0.64 屏时按内容收短。
                QueueSheetContent(vm)
            }
        }

        // v1.3.3 三点菜单:独立 ModalBottomSheet(与队列 sheet 同模式,声明在其后)。
        // 下拉/返回只收菜单;timer/speed 子页的返回在内容内由 vm.pMenuView 分支处理
        // (RootBackHandler 的 pMenuView 分支保留作 sheet 外层安全网)。
        if (vm.pMenuView != null && vm.playerOpen) {
            val mSheetState = androidx.compose.material3.rememberModalBottomSheetState(
                skipPartiallyExpanded = true,
            )
            var mSheetHasBeenVisible by androidx.compose.runtime.remember { mutableStateOf(false) }
            androidx.compose.runtime.LaunchedEffect(mSheetState.currentValue, mSheetState.isVisible) {
                if (mSheetState.isVisible) mSheetHasBeenVisible = true
                if (mSheetHasBeenVisible && mSheetState.currentValue == androidx.compose.material3.SheetValue.Hidden && vm.pMenuView != null) {
                    vm.pMenuView = null
                }
            }
            androidx.compose.material3.ModalBottomSheet(
                onDismissRequest = { vm.pMenuView = null },
                sheetState = mSheetState,
                // v1.3.3b review#4: 同队列 sheet——不传 sheetMaxWidth,scrim 满宽。
                dragHandle = null,
                scrimColor = Color.Black.copy(alpha = 0.35f),
                containerColor = c.bg,
                shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
                contentWindowInsets = { WindowInsets(0, 0, 0, 0) },
            ) {
                // v1.3.3b: 播放速度子页有自定义速度输入框——contentWindowInsets 置零后
                // sheet 不再自动避让 IME,内容包 imePadding 让输入框随键盘顶起。
                //
                // P2-D（定稿）：面板**抬高** —— 原先完全由内容决定高度，短的子页
                // （比如"升降 Key"）被用户嫌"非常矮"。
                // ⚠️ 2026-10-19 用户看到成品后指正：第一版写成**固定 60% 高**，结果短子页
                // **底下空出一大片**，布局很怪。改为**内容自适应 + 下限 + 上限**：
                //   · 下限 [MENU_MIN_HEIGHT]：短子页不再"非常矮"；
                //   · 上限 60% 屏高：长子页到顶就**在面板内滚动**，不撑破屏幕。
                // 高度由内容决定 ⇒ 不会再有"底部一大片空白"。
                val screenHDp = androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp.dp
                Column(
                    Modifier
                        .imePadding()
                        .heightIn(min = MENU_MIN_HEIGHT, max = screenHDp * MENU_MAX_HEIGHT_FRACTION),
                ) {
                    Column(
                        Modifier
                            .verticalScroll(rememberScrollState()),
                    ) { PlayerMenuSheetContent(vm) }
                }
            }
        }

        if (vm.trackInfoOpen && vm.playerOpen) {
            val infoSheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true)
            val infoTrack = vm.trackById(vm.player.currentId)
            if (infoTrack != null) {
                androidx.compose.material3.ModalBottomSheet(
                    onDismissRequest = { vm.trackInfoOpen = false },
                    sheetState = infoSheetState,
                    dragHandle = null,
                    scrimColor = Color.Black.copy(alpha = 0.35f),
                    containerColor = c.bg,
                    shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
                    contentWindowInsets = { WindowInsets(0, 0, 0, 0) },
                ) {
                    com.shiyin.music.ui.screens.TrackInfoSheet(vm, infoTrack)
                }
            } else {
                vm.trackInfoOpen = false
            }
        }

        // v1.3.x morph P1(设计文档 §3.1 删除清单):歌词本旧全屏 Dialog 整块删除
        // ——由同窗口 LyricsMorphOverlay 取代(挂播放 sheet 内容 Box,见上方)。
        // 随之失效:winRef/setDimAmount(ModalBottomSheet scrim 本就透明)、
        // MutableTransitionState/AnimatedVisibility 滑入滑出(morph 取代)、
        // LyricsDebug 日志。返回路由见 RootBackHandler lyricsOn 分支(已改收起动画)。

        // (PlayerMenuSheet / QueueSheet / 全屏歌词 overlay 已移入上方 ModalBottomSheet
        //  content，与播放页同一 popup 窗口，确保盖在播放页之上、可点击。)

        // v5.2 Bug1: 设备切换主路径改为 SystemOutputSwitcherDialogController.showDialog
        // （在 PlayerScreen / MiniPlayer 的设备按钮里直接调起系统 Output Switcher）。
        // 此处原先的自建设备 SheetOverlay 已移除——它复刻了系统已提供的设备选择，
        // 且其 setPreferredDevice 路径在 ColorOS 等定制 ROM 上不生效。DeviceRouter
        // 保留用于状态展示（当前输出图标/名称），不再承担"执行音频路由"职责；
        // preferred-device 机制（requestDeviceRouting/onCustomCommand）保留为 fallback。
        // 设备列表的初始填充由 MainViewModel init 的 refreshDeviceList() 负责，
        // 连接变化由 deviceChanges() collector 刷新，不依赖弹层。

        // top-priority sheets + toast
        TrackMenuSheet(vm) { trackEditFor = it }
        SaveToPlaylistSheet(vm)
        AlbumPickerSheet(vm)
        BatchMoveSheet(vm)
        AlbumMenuSheet(vm)
        AlbumEditDialogs(vm, trackEditFor) { trackEditFor = null }
        AlbumMoveSheet(vm)

        // v3.0: multi-artist picker (player → artist-name tap on a collab track)
        ArtistPickerDialog(vm)

        // v2.0: lyrics source picker — surfaced at the AppRoot level so it shows
        // whether the user is on the player screen (lyricsOn=false) or the
        // fullscreen lyrics overlay. Used by both the player menu (三点菜单)
        // and the PlayerScreen Failed-state card.
        LyricsSourcePickerDialog(vm)
        LyricsImportDialog(vm)

        // v1.3.3: Agent 写回的排序确认窗(AppRoot 全局层)。之前确认窗定义在专辑页组合里,
        // Agent 页打开时专辑页不在组合中——窗根本不出现,Agent「写回排序」永远等不到确认,
        // 用户看来就是"写回卡死"。文本排序弹窗自己的确认窗仍在 LibraryScreen(pendingSource="text")。
        val agentPending = vm.pendingOrder
        if (agentPending != null && vm.pendingSource == "agent") {
            androidx.compose.material3.AlertDialog(
                onDismissRequest = { vm.cancelPendingOrder() },
                containerColor = c.surface,
                title = { Text("部分曲目未确定顺序", style = body(15f, FontWeight.ExtraBold, c.text)) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("AI 未能确定以下曲目的官方位置:", style = body(12.5f, FontWeight.Normal, c.text))
                        Text(
                            agentPending.second.joinToString("，"),
                            style = body(12.5f, FontWeight.Medium, c.a700),
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Text(
                            "「应用」后它们按原相对顺序排在已排序曲目之后;「取消」则本次排序不写入。",
                            style = body(12f, FontWeight.Normal, c.n600),
                        )
                    }
                },
                confirmButton = {
                    DialogActionsRow(
                        listOf(
                            DialogAction("取消") { vm.cancelPendingOrder() },
                            DialogAction("应用", emphasized = true) { vm.commitPendingOrder() },
                        )
                    )
                },
            )
        }

        ToastHost(vm)
    }
}

@Composable
private fun ArtistPickerDialog(vm: MainViewModel) {
    val c = LocalOrganic.current
    val artists = vm.artistPickerFor
    if (artists == null || artists.isEmpty()) return
    // v1.3.x 头像修复(真机报障告:多作者选择弹窗头像框没识别到写真):原实现
    // 每行只有通用 User 图标,没接头像链路。歌手页同款两步:fetchArtistAvatar
    // 触发解析(override→cache→Discogs 自动源,cache 命中不触网)+ artistImage
    // 取 URL + rememberCandidateArt 出位图。URL 未就绪/无写真时回退 User 图标。
    androidx.compose.runtime.LaunchedEffect(artists) {
        for (name in artists) vm.fetchArtistAvatar(name)
    }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = { vm.artistPickerFor = null },
        containerColor = c.surface,
        title = { Text("选择歌手", style = body(15f, FontWeight.ExtraBold, c.text)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("这首歌曲有多位歌手，请选择要查看的歌手：", style = body(13f, FontWeight.Normal, c.n600))
                Spacer(Modifier.height(8.dp))
                for (name in artists) {
                    val avatarUrl = vm.artistImage(name)
                    val avatarBmp = com.shiyin.music.ui.components.rememberCandidateArt(
                        avatarUrl.ifBlank { null }, 40.dp,
                        // v1.3.10: 弹窗头像同样接自愈——失败就清缓存重解析(personOnly=false,
                        // 与上面的 fetchArtistAvatar 语义一致)。
                        onRemoteLoadFailed = { vm.invalidateArtistImage(name, personOnly = false) },
                    )
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { vm.artistPickerFor = null; vm.openArtistDetailDirect(name) }
                            .padding(horizontal = 12.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        if (avatarBmp != null) {
                            androidx.compose.foundation.Image(
                                bitmap = avatarBmp,
                                contentDescription = name,
                                modifier = Modifier
                                    .size(34.dp)
                                    .clip(CircleShape),
                                contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                            )
                        } else {
                            OIcon(Lucide.User, 18.dp, c.text)
                        }
                        Text(name, style = body(14f, FontWeight.SemiBold, c.text))
                    }
                }
            }
        },
        confirmButton = {
            DialogActionsRow(listOf(DialogAction("取消") { vm.artistPickerFor = null }))
        },
    )
}

@Composable
private fun LyricsSourcePickerDialog(vm: MainViewModel) {
    val c = LocalOrganic.current
    if (!vm.lyricsSourcePicker) return
    val context = androidx.compose.ui.platform.LocalContext.current
    val curSrc = vm.currentLyrics?.source
    // v1.3.x: 本地 .lrc 文件——SAF 选文件读文本后按当前曲目导入。target 在启动时捕获,
    // 选文件期间切歌不会挂错歌(importLrcContent 内还有 currentId==targetId 双保险)。
    val pickTarget = vm.player.currentId
    val lrcPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null && pickTarget != null) {
            try {
                val name = uri.lastPathSegment?.substringAfterLast('/')?.substringAfterLast(':') ?: "导入.lrc"
                val text = context.contentResolver.openInputStream(uri)?.bufferedReader()?.readText()
                if (text != null) vm.importLrcContent(name, text, pickTarget)
            } catch (_: Exception) { }
        }
    }
    // v1.3.x: agent websearch 需 LLM+联网搜索双配置——未配置时置灰(选项副文案已按需求要求移除)。
    val agentReady = vm.activeLlmConfig() != null && vm.tavilyApiKey.isNotBlank()
    androidx.compose.material3.AlertDialog(
        onDismissRequest = { vm.lyricsSourcePicker = false },
        containerColor = c.surface,
        title = { Text("选择歌词来源", style = body(15f, FontWeight.ExtraBold, c.text)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                // ── 在线歌词库(秒级,与自动匹配同链路) ──
                // v1.3.10 A29:用**当前可用源**(内置去掉关掉的 + 用户自定义源)
                for (src in com.shiyin.music.data.lyrics.LyricsFetcher.activeSources()) {
                    SourcePickerRow(
                        label = src,
                        active = src == curSrc,
                        enabled = true,
                        icon = lyricsSourceIcon(src),
                        iconSize = lyricsSourceIconSize(src),
                        tintIcon = src !in listOf("LRCLIB", "网易云音乐", com.shiyin.music.data.lyrics.LyricsFetcher.LRCSHARE),
                    ) {
                        vm.lyricsSourcePicker = false
                        vm.rematchSource(src)
                    }
                }
                // ── Agent 联网搜索(10-60 秒,两阶段进度+可取消,见播放页预览卡) ──
                SourcePickerRow(
                    label = "agent websearch",
                    active = curSrc == "agent websearch",
                    enabled = agentReady,
                    // 拾光 logo（用户指定）。**必须按主题选变体**——用户做了两版：
                    // `agent_brand`（浅色主题：米白盘）/ `agent_brand_dark`（深色主题：黑胶盘）。
                    // 此前这里用的是 `ic_agent`（纯黑 #000000）⇒ 深色主题下**认不清**（用户实测）。
                    // 同一套选法见 AgentScreen 的品牌标（`:2490`）。
                    icon = androidx.compose.ui.res.painterResource(
                        if (c.isDark) com.shiyin.music.R.drawable.agent_brand_dark
                        else com.shiyin.music.R.drawable.agent_brand,
                    ),
                    // J4：拾光 logo 的墨迹只占视口 64.4%（圆盘四周天然留白）⇒ 17dp 框里
                    // 看着只有 ~11dp。放大到 22dp 让墨迹高 ~14dp，与另外三家对齐（实测见
                    // [lyricsSourceIconSize] 的表）。
                    iconSize = 22.dp,
                ) {
                    vm.lyricsSourcePicker = false
                    vm.rematchWithAgentWeb()
                }
                // ── 本地 .lrc 文件(预览卡 Idle/Failed 态的快捷入口保留,此处为常驻入口) ──
                SourcePickerRow(
                    label = "本地 lrc 文件",
                    active = false,
                    enabled = pickTarget != null,
                    // 「文本文件」——.lrc 就是一个文本文件，语义直接对应
                    icon = androidx.compose.ui.graphics.vector.rememberVectorPainter(Lucide.FileText),
                    tintIcon = true,
                ) {
                    vm.lyricsSourcePicker = false
                    lrcPicker.launch(arrayOf("*/*"))
                }
                // ── 粘贴导入(原"导入歌词文本"根菜单行并入此处) ──
                SourcePickerRow(
                    label = "导入歌词文本",
                    active = false,
                    enabled = true,
                    // 「手输/粘贴文本」——本图标集里没有 clipboard/paste 类，铅笔是语义最贴的
                    icon = androidx.compose.ui.graphics.vector.rememberVectorPainter(Lucide.Pencil),
                    tintIcon = true,
                ) {
                    vm.lyricsSourcePicker = false
                    vm.lyricsImportDialog = true
                }
            }
        },
        confirmButton = {
            DialogActionsRow(listOf(DialogAction("取消") { vm.lyricsSourcePicker = false }))
        },
    )
}

/**
 * 歌词源名 → 行首图标。
 *
 * 内置三家有**现成的品牌图标**（2026-10-26 用户提供：LRCLIB / 网易云音乐 / LrcShare），
 * 原色渲染——**不 tint**，品牌色本身就是识别度（置灰时由 [SourcePickerRow] 统一转 n400）。
 * 用户自定义源没有品牌图 ⇒ 给中性的「数据源」图标，避免与内置三家的品牌图混淆。
 * 名字必须与 [com.shiyin.music.data.lyrics.LyricsFetcher.SOURCES] 里的字面量逐字一致。
 */
@Composable
private fun lyricsSourceIcon(src: String): androidx.compose.ui.graphics.painter.Painter = when (src) {
    "LRCLIB" -> androidx.compose.ui.res.painterResource(
        // J6（2026-10-27）：用户装机实测"选择歌词那个图标没做好适配，深色模式下展示
        // 浅色图标好看"。LRCLIB 的品牌标是 **#000042 方块 + 白字** —— 深色底上整块消失、
        // 只剩白色字母浮着。深色主题换**浅底深字**变体（几何逐字相同，只对调两个颜色）。
        // 网易云的品牌红 #D81E06 与 LrcShare 的品牌紫 #7B52A4 在两种主题下都可辨，不换。
        if (LocalOrganic.current.isDark) com.shiyin.music.R.drawable.ic_lyrics_lrclib_light
        else com.shiyin.music.R.drawable.ic_lyrics_lrclib
    )
    "网易云音乐" -> androidx.compose.ui.res.painterResource(com.shiyin.music.R.drawable.ic_lyrics_netease)
    com.shiyin.music.data.lyrics.LyricsFetcher.LRCSHARE ->
        androidx.compose.ui.res.painterResource(com.shiyin.music.R.drawable.ic_lyrics_lrcshare)
    else -> androidx.compose.ui.graphics.vector.rememberVectorPainter(Lucide.Database)
}

/**
 * J4（2026-10-27）：**同一个方框里各品牌图标看起来大小不一**的真正原因是**墨迹占框比例**
 * 不同，不是尺寸写错了。用 `tools/` 里的包围盒脚本实测（视口都是正方形，故按**墨迹高度**
 * 换算视觉等效尺寸，17dp 框）：
 *
 * | 图标 | 视口 | 墨迹 | 覆盖率(高) | 17dp 框下的墨迹高 |
 * |---|---|---|---|---|
 * | LRCLIB   | 175²   | 175.0×175.0 | 100.0% | 17.0dp |
 * | 网易云    | 1024²  | 921.6×921.6 |  90.0% | 15.3dp |
 * | LrcShare | 640²   | 542.5×471.8 |  73.7% | **12.5dp** ← 用户点名"也一样小" |
 * | 拾光      | 267.59²| 250.0×172.4 |  64.4% | **11.0dp** ← 用户点名"太小" |
 *
 * ⇒ LrcShare 放大到 20dp（墨迹高 14.7）、拾光 logo 放大到 22dp（墨迹高 14.2），
 * 与网易云的 15.3dp 对齐（差 ≤7%）。**不缩 LRCLIB/网易云**——用户没嫌它们大。
 * 另外 LrcShare 取 20dp 有个附带好处：20 ≤ 文字行高 ⇒ **该行行高不变**；
 * 拾光那行会高 2dp（22 > 文字行高），仅此一行。
 */
private fun lyricsSourceIconSize(src: String): androidx.compose.ui.unit.Dp = when (src) {
    com.shiyin.music.data.lyrics.LyricsFetcher.LRCSHARE -> 20.dp
    else -> 17.dp
}

/** v1.3.x: 歌词来源弹窗的选项行——激活项浅橙高亮底+强调色文字+勾(选择效果),
 *  禁用置灰;零水平内边距,行内容与弹窗标题左对齐。
 *
 * v1.6:可见性 private → internal,供 Agent 顶栏的模型选择菜单复用同一套选中态
 * (「a200 底 + 加粗 + 实心圆点」)——同一语言不在两处各写一遍。 */
@Composable
internal fun SourcePickerRow(
    label: String,
    active: Boolean,
    enabled: Boolean,
    /**
     * 行首图标。**不染色**（品牌图标自带配色，染了就没品牌识别）；
     * 置灰时统一 tint 成 n400。null = 不占位（AgentScreen 复用本行时沿用老样式）。
     */
    icon: androidx.compose.ui.graphics.painter.Painter? = null,
    /**
     * J4（2026-10-27）：图标方框边长。默认 17dp；品牌图**墨迹占框比例**各不相同，
     * 需要按实测补偿（见 [lyricsSourceIconSize]）——**框一样大 ≠ 看起来一样大**。
     */
    iconSize: androidx.compose.ui.unit.Dp = 17.dp,
    /** 矢量图标随主题取色；品牌图保持原色。禁用时统一置灰。 */
    tintIcon: Boolean = false,
    onClick: () -> Unit,
) {
    val c = LocalOrganic.current
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            // v1.3.10 需求 A31:选中态加实——底色 a100→a200。
            .background(if (active) c.a200 else Color.Transparent)
            .clickable(enabled = enabled, onClick = onClick)
            // ⚠️ **零水平内边距**——这是 A31 就定下的：行内容（图标）必须与弹窗标题左缘对齐。
            // 后来代码漂成了 horizontal = 10.dp，而弹窗标题另有一层 TextPadding ⇒ 图标比标题
            // 右缩 10dp。2026-10-27 用户："图标应该是和标题对齐的，你空那么多干嘛" ⇒ 改回 0。
            .padding(vertical = 11.dp),
        horizontalArrangement = Arrangement.spacedBy(11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // 2026-10-27（用户："为什么移动位置？图标应该是和标题对齐的"）：
        // 行首**不再留 9dp 的圆点空位**。加回图标后左侧变成「空位 + 图标 + 两处间距」，
        // 标签被整体推右、留白刺眼。现在：**图标贴行首** → 标签紧随其后 →
        // **选中圆点移到行尾**（A31 定的"实心圆点=选中"语义保留，只换位置，零浪费）。
        if (icon != null) {
            Image(
                painter = icon,
                contentDescription = null,
                modifier = Modifier.size(iconSize),
                colorFilter = when {
                    !enabled -> androidx.compose.ui.graphics.ColorFilter.tint(c.n400)
                    tintIcon -> androidx.compose.ui.graphics.ColorFilter.tint(c.text)
                    else -> null
                },
            )
        }
        Text(
            label,
            style = body(
                14f,
                // 选中态:更重的字重 + 更深的强调色
                if (active) FontWeight.ExtraBold else FontWeight.SemiBold,
                when {
                    !enabled -> c.n400
                    active -> c.a800
                    else -> c.n600
                },
            ),
            modifier = Modifier.weight(1f),
        )
        // 选中圆点：A31 定的"实心圆点=选中"语义**保留**，只是从行首挪到**行尾**
        // —— 行首那个位置要让给品牌图标，且不再需要"等宽空位"来对齐标签。
        if (active) Box(Modifier.size(8.dp).clip(CircleShape).background(c.accent))
    }
}

/** Bug4d fix: render the lyrics-import paste dialog at top level so it works
 *  from the player menu too (previously the dialog only lived inside
 *  LyricsScreen, which is unreachable when lyricsOn=false). Uses the playing
 *  track's cover-derived palette so it matches the rest of the lyrics UI. */
@Composable
private fun LyricsImportDialog(vm: MainViewModel) {
    if (!vm.lyricsImportDialog) return
    val track = vm.trackById(vm.player.currentId) ?: run {
        vm.lyricsImportDialog = false
        return
    }
    // v5.2 #73: 改用 LocalOrganic(c.*) 而非 MaterialTheme.colorScheme——后者只映射了
    // surface/onSurface,onSurfaceVariant/outline 仍是 lightColorScheme 默认(深色),在 app
    // 深色 surface 上 placeholder/border 看不清、整片黑漆漆。改用 c.* 与其他 app dialog
    // (如 LyricsSourcePickerDialog)一致,placeholder/border 在深色背景上可读。
    val c = LocalOrganic.current
    val containerColor = c.surface
    val onColor = c.text
    val onSurfaceVariant = c.n600
    val outlineColor = c.n400
    var importText by remember(track.id) { mutableStateOf("") }
    androidx.compose.material3.AlertDialog(
        onDismissRequest = { vm.lyricsImportDialog = false },
        containerColor = containerColor,
        title = { Text("导入歌词文本", style = body(15f, FontWeight.ExtraBold, onColor)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "粘贴歌词文本，支持 LRC 格式（[MM:SS.xxx]歌词）或纯文本。",
                    style = body(12.5f, FontWeight.Normal, onSurfaceVariant).copy(lineHeight = 18.sp),
                )
                androidx.compose.material3.OutlinedTextField(
                    value = importText,
                    onValueChange = { importText = it },
                    placeholder = { Text("在此粘贴歌词…", style = body(14f, FontWeight.Normal, onSurfaceVariant)) },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 120.dp, max = 300.dp),
                    colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
                        focusedTextColor = onColor,
                        unfocusedTextColor = onColor,
                        cursorColor = onColor,
                        focusedBorderColor = onColor,
                        unfocusedBorderColor = outlineColor,
                    ),
                )
            }
        },
        confirmButton = {
            DialogActionsRow(
                listOf(
                    DialogAction("取消") { vm.lyricsImportDialog = false },
                    DialogAction("导入", emphasized = true) {
                        if (importText.isNotBlank()) vm.importLrcContent("手动导入", importText, track.id)
                        vm.lyricsImportDialog = false
                    },
                )
            )
        },
    )
}

@Composable
private fun RootBackHandler(vm: MainViewModel) {
    BackHandler(
        enabled = vm.saveSheetFor != null || vm.albumPickerId != null || vm.albumMoveFor != null || vm.trackMenuFor != null || vm.pMenuView != null ||
            vm.qSheetOpen || vm.lySheet || vm.lyricsOn || vm.sleepMenu || vm.playerOpen ||
            vm.artistMerge || vm.albumKey != null || vm.artistKey != null || vm.folderKey != null || vm.plId != null ||
            vm.settingsOpen || vm.recentOpen || vm.statsOpen || vm.updatesOpen || vm.agentOpen || vm.splitEditFor != null ||
            vm.q.isNotEmpty() || vm.tab != Tab.Home || vm.devicePopupVisible || vm.sidebarOpen ||
            vm.albumBatchMoveSheet || vm.batchMoveMode || vm.openedDetail != null || vm.detailBusy,
    ) {
        when {
            vm.sidebarOpen -> vm.sidebarOpen = false
            vm.devicePopupVisible -> vm.devicePopupVisible = false
            vm.albumBatchMoveSheet -> vm.albumBatchMoveSheet = false
            vm.batchMoveMode -> { vm.batchMoveMode = false; vm.batchMoveSelected = emptySet() }
            vm.recentOpen -> vm.recentOpen = false
            vm.statsOpen -> vm.statsOpen = false
            vm.updatesOpen -> vm.updatesOpen = false
            vm.agentOpen -> vm.closeAgent()
            vm.splitEditFor != null -> vm.splitCancel()
            vm.saveSheetFor != null -> vm.saveSheetFor = null
            vm.lyricsImportDialog -> vm.lyricsImportDialog = false
            vm.lyricsSourcePicker -> vm.lyricsSourcePicker = false
            vm.albumPickerId != null -> vm.albumPickerId = null
            vm.albumMoveFor != null -> vm.albumMoveFor = null
            vm.trackMenuFor != null -> vm.trackMenuFor = null
            vm.pMenuView == "timer-custom" -> vm.pMenuView = "timer"
            vm.pMenuView == "timer" -> vm.pMenuView = "root"
            vm.pMenuView == "speed" -> vm.pMenuView = "root"
            vm.pMenuView == "key" -> vm.pMenuView = "root"
            vm.pMenuView == "karaoke" -> vm.pMenuView = "root"
            vm.pMenuView != null -> vm.pMenuView = null
            vm.qSheetOpen -> { vm.qSheetOpen = false; vm.qEdit = false }
            vm.lySheet -> vm.lySheet = false
            // v1.3.x morph P1(§3.6-1):物理返回键同走收起动画(overlay 完成监听
            // 到 0 才置 lyricsOn=false,同"动画完再销毁"模式)。
            vm.lyricsOn -> vm.requestLyricsExit()
            vm.sleepMenu -> vm.sleepMenu = false
            // 歌词关着时的系统返回关播放页,走 requestPlayerExit——播放页覆盖层自己的
            // BackHandler 先接住（逐级：歌词→二级面板→关闭）；这里作外层兜底，
            // 同样是"先播关闭动画、落定置 playerOpen=false"。
            // 原来直接置 false 是因为 sheet 窗口自己的返回回调抢走了手势、这里只作
            // 罕见兜底;返回回调穿透后这里成为主路径,必须补回动画,否则"播放页退出
            // 瞬间消失"只是换了个地方错。
            vm.playerOpen -> vm.requestPlayerExit()
            // 2026-10-30：返回优先级 播放页 > 详情覆盖层 > 页面；飞行中忽略。
            vm.detailBusy -> Unit
            vm.openedDetail != null -> vm.requestCloseDetail()
            vm.artistMerge -> vm.artistMerge = false
            vm.settingsOpen -> {
                if (vm.folderKey != null) {
                    // 文件夹内容页:清 folderKey + 弹栈回文件夹管理(不再直接写 Root)
                    vm.folderKey = null
                    vm.navFilesBack()
                } else if (vm.cleanEntry) {
                    // v1.3.5: 首页清理建议卡直接进的清理页——返回跳过"设置根"直接
                    // 回来源 tab(从哪来回哪)。退出设置即复位标记。
                    vm.cleanEntry = false
                    vm.sel = emptyMap()
                    vm.settingsOpen = false
                    vm.restoreTabIfDrillFullyClosed()
                } else {
                    // v1.3.x 第4项:统一走返回栈逐级退出(navFilesBack pop),
                    // 不再一律跳回设置根(那是"三级页手势返回跳过中间层"的根因)。
                    // 栈空(已在根)才关设置。
                    if (!vm.navFilesBack()) vm.settingsOpen = false
                    vm.sel = emptyMap()
                }
            }
            vm.plId != null -> { vm.plId = null; vm.plEdit = false; vm.restoreTabIfDrillFullyClosed() }
            vm.albumKey != null -> {
                vm.albumKey = null; vm.albumEdit = false; vm.albumEditText = false
                // v1.3.3 返回恢复:若下钻层已全清(如从首页进的专辑),tab 恢复原页面
                // (原来留在 Library → "回音乐库不回首页"的根因)。清歌手页快照时机也
                // 在这里:完整退出歌手页(artistKey 也空)清 artistUiState,不残留。
                if (!vm.restoreTabIfDrillFullyClosed() && vm.artistKey == null) vm.clearArtistUiState()
            }
            vm.artistKey != null -> {
                vm.artistKey = null
                // 完整退出歌手页(无更深层)→ 清该歌手的 UI 快照,下次进入从顶部开始;
                // 下钻专辑再返回时不会走到这(artistKey 非空),快照保留待恢复。
                if (vm.albumKey == null && vm.plId == null) vm.clearArtistUiState()
                vm.restoreTabIfDrillFullyClosed()
            }
            vm.q.isNotEmpty() -> vm.q = ""
            vm.tab != Tab.Home -> vm.tab = Tab.Home
        }
    }
}

// ── v1.3/v1.5 mini player: square card, bottom progress, device+fav+play ───

/** 迷你播放条封面边长(封面轨道与文字页前导留白共用,必须一致否则会错位)。 */
private val MiniCoverSize = 40.dp

/** v1.3.x 需求4:封面与歌名/歌手文字区之间的留白。
 *  原为 11dp,实测反馈"封面和歌名、歌手名之间距离太近",加大到 20dp;
 *  歌名↔歌手彼此仍保持原有紧凑行距(未动 Column 内两行)。 */
private val MiniCoverTextGap = 20.dp

/** 迷你↔全屏时序集中在 PlayerMiniTransition.kt（与 HTML 预览同一份规格）。 */

/** 转场中保留原位迷你栏供测量；打开即隐藏，直到展开态把绘制权还给播放页。 */
private fun Modifier.miniTransitionSlot(
    vm: MainViewModel,
    transition: PlayerMiniTransition,
    target: () -> androidx.compose.ui.geometry.Rect?,
): Modifier = graphicsLayer {
    if (vm.playerOpen && transition.progress < 0.999f) alpha = 0f
}

/** v1.3.x 需求4:松手切歌的位移阈值 = 信息区宽的 31%(约三分之一页,符合翻页直觉)。 */
private const val SETTLE_FRACTION = 0.31f

@Composable
private fun MiniPlayer(
    vm: MainViewModel,
    track: Track,
    transition: PlayerMiniTransition,
) {
    val c = LocalOrganic.current
    // v5.2 Bug1: Activity context for SystemOutputSwitcherDialogController.showDialog
    val ctx = LocalContext.current
    // v22: 显示坐标 —— 拆分单曲的进度按"当前这首"算，不是整轨文件
    val durMs = if (vm.player.displayDurationMs() > 0) vm.player.displayDurationMs() else track.durationMs
    val pct = if (durMs > 0) (vm.player.displayPositionMs().toFloat() / durMs).coerceIn(0f, 1f) else 0f
    Box(
        Modifier
            .testTag("mini.player")
            .miniTransitionSlot(vm, transition) { transition.miniCard }
            // 上滑展开播放页（2026-11-16 补回）：与点按同一个入口，展开动画由覆盖层
            // 自己播（从屏幕下沿滑入）。只吃纵向拖动，横向翻页不受影响。
            .pointerInput(Unit) {
                var acc = 0f
                detectVerticalDragGestures(
                    onDragStart = { acc = 0f },
                    onVerticalDrag = { ch, d -> ch.consume(); acc += d },
                    onDragEnd = {
                        if (acc < -48.dp.toPx()) vm.playerOpen = true
                        acc = 0f
                    },
                    onDragCancel = { acc = 0f },
                )
            }
            .padding(start = 12.dp, end = 12.dp, bottom = 8.dp)
            .fillMaxWidth()
            .shadowMd(RoundedCornerShape(12.dp))
            .clip(RoundedCornerShape(12.dp))
            .background(c.surface)
            .playerMiniAnchor(transition) { transition.miniCard = it },
    ) {
        // v1.3.x 需求4(横向分页重做 2026-09-15):切歌区域 = "左上一首·中当前·右下一首"
        // 三页常驻的横向分页。跟手 offsetX 是纯 graphicsLayer X 位移(逐帧 O(1)、零重组、
        // 无任何 Y 分量);松手过阈值/惯性阈值 → 沿 X 推完剩余行程后才提交 vm.player.next()
        // /prev()(提交后置,内容不在动画中途替换),未达阈值 → 沿 X 回到原位。
        // 同专辑封面稳定:当前曲与"拖动方向上的邻曲"albumId 相同时封面不随页位移(整轨
        // 静止),只有歌名/歌手横移;跨专辑时封面才随页一起横向替换。
        val density = androidx.compose.ui.platform.LocalDensity.current
        var infoWidthPx by remember { mutableIntStateOf(0) }
        val pages = remember(track.id) {
            // track 变化(任何切歌路径)重算三页——左=prev、中=当前、右=next(回绕补)。
            // 三页数据在动画开始前就已在手上,动画期间不查库、不重排。
            Triple(
                vm.player.prevTrackId()?.let { vm.trackById(it) },
                track,
                (vm.player.nextTrackId() ?: vm.player.wrappedNextTrackId())?.let { vm.trackById(it) },
            )
        }
        val scope = rememberCoroutineScope()
        // 单一真源:拖动与收尾动画都只写这一个 float state;读点全在 graphicsLayer 内
        // (延迟读),故逐帧位移不触发任何重组。
        var offsetX by remember(track.id) { mutableFloatStateOf(0f) }
        // 页宽 = 信息区实宽;首帧未测量前用 120dp 兜底,避免零位移/除零。
        val pageWidthState = rememberUpdatedState(
            with(density) { infoWidthPx.toFloat().coerceAtLeast(120.dp.toPx()) },
        )
        val velocityThresholdState = rememberUpdatedState(with(density) { 900.dp.toPx() })
        val pagesState = rememberUpdatedState(pages)
        // 沿 X 轴走完到 target:target==0 用弹簧回原位,否则用 tween 推完剩余行程。
        // 两者都只改 X 分量,结构上不可能产生纵向弹跳。
        val slidePage: suspend (Float, Float) -> Unit = { target, vel ->
            androidx.compose.animation.core.animate(
                initialValue = offsetX,
                targetValue = target,
                initialVelocity = vel,
                animationSpec = if (target == 0f) {
                    spring(dampingRatio = 0.78f, stiffness = 480f)
                } else {
                    tween(170, easing = CubicBezierEasing(0.22f, 0.72f, 0f, 1f))
                },
            ) { value, _ -> offsetX = value }
        }
        // 推到邻页位置后提交切歌。track.id 变化时 offsetX 由 remember(track.id) 随之重建
        // 为 0,新"当前页"正是刚推到中央的那一页,交接无跳帧;这里的显式复位是幂等兜底
        // (队列边界等 track 未变的异常情况下把视图拉回中央,不卡在邻页)。
        val commitThenReset: suspend (() -> Unit) -> Unit = { commit ->
            commit()
            delay(400)
            offsetX = 0f
        }
        Row(
            Modifier
                .fillMaxWidth()
                // v1.3.x 需求4(横向分页重做 2026-09-15):手势与位移全部由分页轨道承担,
                // 本 Row 只负责「信息区 + 按钮组」横向排布。原先「松手才判定、内容不跟手」
                // 的手势已删除——它与新轨道共存会双份消费同一个水平手势。
                .pointerInput(track.id) {
                    // 闭包只捕获稳定对象;页数据/阈值经 rememberUpdatedState 延迟读,
                    // 避免 pointerInput 因阈值变化重启而打断进行中的拖拽。
                    var dragging = false
                    var settleJob: Job? = null
                    val tracker = androidx.compose.ui.input.pointer.util.VelocityTracker()
                    detectHorizontalDragGestures(
                        onDragStart = {
                            settleJob?.cancel()
                            dragging = true
                            tracker.resetTracking()
                        },
                        onDragEnd = {
                            if (!dragging) return@detectHorizontalDragGestures
                            dragging = false
                            val v = tracker.calculateVelocity().x
                            val pageW = pageWidthState.value
                            val threshold = pageW * SETTLE_FRACTION
                            val velThreshold = velocityThresholdState.value
                            val cur = offsetX
                            val hasPrev = pagesState.value.first != null
                            val hasNext = pagesState.value.third != null
                            settleJob = scope.launch {
                                when {
                                    // 左滑(负位移)→ 下一首自右侧进入;右滑 → 上一首自左侧进入。
                                    (cur <= -threshold || v <= -velThreshold) && hasNext -> {
                                        slidePage(-pageW, v)
                                        commitThenReset { vm.player.next() }
                                    }
                                    (cur >= threshold || v >= velThreshold) && hasPrev -> {
                                        slidePage(pageW, v)
                                        commitThenReset { vm.player.prev() }
                                    }
                                    // 未达阈值 / 该方向无邻页:沿 X 平滑回原位(纯水平,无纵向弹跳)。
                                    else -> slidePage(0f, v)
                                }
                            }
                        },
                        onHorizontalDrag = { change, dragAmount ->
                            // 该方向没有邻页时不产生位移(不是回弹,是压根不动)。
                            val p = pagesState.value
                            offsetX = (offsetX + dragAmount).let { x ->
                                when {
                                    x < 0f && p.third == null -> 0f
                                    x > 0f && p.first == null -> 0f
                                    else -> x
                                }
                            }
                            if (change.positionChanged()) {
                                tracker.addPosition(change.uptimeMillis, change.position)
                                change.consume()
                            }
                        },
                    )
                }
                .padding(start = 10.dp, end = 10.dp, top = 8.dp, bottom = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(11.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // 分页轨道:三页(左=prev / 中=current / 右=next)各宽 = 信息区宽,横向平铺;
            // 相邻页靠 X 位移进入 clipToBounds 的可见区。
            BoxWithConstraints(
                Modifier
                    .weight(1f)
                    .clipToBounds()
                    .onSizeChanged { infoWidthPx = it.width },
            ) {
                val pageW = constraints.maxWidth.toFloat()
                val currentTrack = pages.second
                val prevPage = pages.first
                val nextPage = pages.third
                // 固定三槽:0=左(prev) 1=中(当前) 2=右(next)。槽位必须固定——若用
                // listOfNotNull 压掉空槽,"当前页"会落到槽 0 而被整体左移一整页。
                val slots = listOf(prevPage, currentTrack, nextPage)
                // v1.3.10 需求 A17:封面不再需要 prevSameAlbum/nextSameAlbum(它曾用来决定
                // 封面跟不跟页走)。现在封面**恒定不动**,跨专辑的切换由 CoverArt 的淡化承担,
                // 所以那对判断连同 currentAlbumId 一并删掉,不留死代码。
                // 文字页轨道:三页各宽 = 信息区宽,页位 = (槽 - 1) * 页宽,整体跟手 offsetX。
                // 页内前导留白 = 封面宽 + 间距,给独立的封面轨道让位。
                slots.forEachIndexed { slotIndex, pageTrack ->
                    if (pageTrack == null) return@forEachIndexed
                    val pageBaseX = (slotIndex - 1) * pageW
                    // key 必须含槽位!仅用 track.id 会在"上一首/下一首回绕到同一首"时
                    // 产生重复 key(单曲队列 + REPEAT_ALL:previousMediaItemIndex 回绕到
                    // 自身;双曲队列:prev 与 next 是同一首)——Compose 对同层重复 key
                    // 直接抛 IllegalArgumentException 崩溃。槽位唯一,加上即无碰撞;
                    // 同时保留"该槽换曲即重建"的语义。
                    key(slotIndex, pageTrack.id) {
                        Row(
                            Modifier
                                // 与封面轨道同为 CenterStart 锚点,保证两轨垂直居中对齐
                                // (文字两行比 40dp 封面矮时不会贴顶)。
                                .align(Alignment.CenterStart)
                                .graphicsLayer {
                                    // 延迟读 offsetX:拖动逐帧只重跑本 lambda,零重组。
                                    translationX = pageBaseX + offsetX
                                }
                                .width(with(density) { pageW.toDp() }),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Spacer(Modifier.width(MiniCoverSize + MiniCoverTextGap))
                            Column(
                                Modifier
                                    .weight(1f)
                                    // v1.3.x 需求5:去涟漪。
                                    .clickable(
                                        interactionSource = androidx.compose.foundation.interaction.MutableInteractionSource(),
                                        indication = null,
                                    ) { vm.playerOpen = true },
                            ) {
                                val titleLayout = remember { mutableStateOf<androidx.compose.ui.text.TextLayoutResult?>(null) }
                                val artistLayout = remember { mutableStateOf<androidx.compose.ui.text.TextLayoutResult?>(null) }
                                Text(
                                    pageTrack.title,
                                    style = body(13.5f, FontWeight.Bold, c.text),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    onTextLayout = { titleLayout.value = it },
                                    modifier = if (slotIndex == 1) {
                                        Modifier.miniTransitionSlot(vm, transition) { transition.miniTitle }
                                            .playerMiniAnchor(transition) { transition.miniTitle = it }
                                            .playerTextAnchor(transition, titleLayout) { transition.miniTitleAnchor = it }
                                    } else Modifier,
                                )
                                // v1.3.10: 补 overflow——原实现只有 maxLines,Compose 默认 Clip,
                                // "揽佬SKAI ISYOURGOD" 这类长名被硬裁成"揽佬SKAI"且无省略号,
                                // 看起来像名字只剩一半(实测反馈"歌手名显示不全")。与上一行同款省略号。
                                Text(
                                    pageTrack.artist,
                                    style = body(11.5f, FontWeight.Normal, c.n600),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    onTextLayout = { artistLayout.value = it },
                                    modifier = if (slotIndex == 1) {
                                        Modifier.miniTransitionSlot(vm, transition) { transition.miniArtist }
                                            .playerMiniAnchor(transition) { transition.miniArtist = it }
                                            .playerTextAnchor(transition, artistLayout) { transition.miniArtistAnchor = it }
                                    } else Modifier,
                                )
                            }
                        }
                    }
                }
                // ── 封面轨道:封面**位置固定,永不跟拖动走** ──────────────────────────
                // 设计意图(定稿 明确):左右滑切歌时"走的是歌名/歌手,封面不动"
                // ——所以封面的切换效果必须由 CoverArt 自己的**跨专辑交叉淡化**承担
                // (crossFade=true),而不是让它横移跟着页面替换。
                //
                // 因此三个槽位只按 pageBaseX 静态摆位(中间槽可见,左右槽在屏外),
                // **不加 offsetX**:拖动/回弹期间封面纹丝不动。
                // 邻槽仍然要被组合——它们的封面会在后台加载进内存 LruCache,
                // 于是提交切换后新封面第一帧就能拿到,淡化才有东西可淡(不会落到首字占位)。
                slots.forEachIndexed { slotIndex, pageTrack ->
                    if (pageTrack == null) return@forEachIndexed
                    val pageBaseX = (slotIndex - 1) * pageW
                    // 2026-12-07 用户报障：迷你栏封面的**翻面过渡**丢失了。
                    // 根因：eb6f2b30 把这里的 key 从"只含槽位"改成"槽位 + 曲目 id"，
                    // 换歌即重建 CoverArt 实例 → remember 里的 lastArt（上一张封面）被
                    // 清空 → CoverTransition.FLIP 的 `lastArt != null && 专辑已变` 永不成立，
                    // 退化成直换。恢复 v1.3.10 的既定语义：封面槽 key **只含槽位**，
                    // 实例常驻、lastArt 保留，跨专辑才有东西可翻。
                    // （v1.3.10 注释里的另一条理由同样重要：实例重建会让新曲封面未就绪时
                    //  落到"首字占位"，表现为 原封面→首字→新封面 的闪烁。）
                    key(slotIndex) {
                        Box(
                            Modifier
                                .align(Alignment.CenterStart)
                                .graphicsLayer { translationX = pageBaseX }
                                .miniTransitionSlot(vm, transition) { transition.miniCover }
                                .playerMiniAnchor(transition) {
                                    if (slotIndex == 1) transition.miniCover = it
                                }
                                .clickable { vm.playerOpen = true },
                        ) {
                            // v1.3.10 需求 A17:封面**固定不动**(见上方注释),跨专辑换封面
                            // 用**翻面**动画交代——需求方明确要的"翻面过渡效果"。
                            CoverArt(
                                pageTrack, MiniCoverSize, RoundedCornerShape(8.dp), fontSize = 16,
                                transition = CoverTransition.FLIP,
                            )
                        }
                    }
                }
            }
            Box(
                Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    // v5.2 Bug1: 主路径——调起系统 Output Switcher（非自建弹层）
                    .clickable { SystemOutputSwitcherDialogController.showDialog(ctx) },
                contentAlignment = Alignment.Center,
            ) {
                // v5.2: mini 设备按钮保持默认图标（实测反馈：随设备变图标反而违和、
                // 切蓝牙不变色。回退到恒显 Speaker，点击仍调系统 Output Switcher）。
                OIcon(
                    Lucide.Speaker, 17.dp, c.n600,
                    modifier = Modifier.miniTransitionSlot(vm, transition) { transition.miniSpeaker }
                        .playerMiniAnchor(transition) { transition.miniSpeaker = it },
                )
            }
            Box(
                Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .combinedClickable(
                        onClick = { vm.toggleFav(track.id) },
                        onLongClick = { vm.saveSheetFor = track.id },
                    ),
                contentAlignment = Alignment.Center,
            ) {
                FavIcon(
                    vm.isFav(track.id), 18.dp, c.n600,
                    modifier = Modifier.miniTransitionSlot(vm, transition) { transition.miniFav }
                        .playerMiniAnchor(transition) { transition.miniFav = it },
                )
            }
            Box(
                Modifier
                    .size(40.dp)
                    .miniTransitionSlot(vm, transition) { transition.miniPlay }
                    .playerMiniAnchor(transition) { transition.miniPlay = it }
                    .clip(CircleShape)
                    .background(c.accent)
                    .clickable { vm.player.toggle() },
                contentAlignment = Alignment.Center,
            ) {
                OIcon(if (vm.player.isPlaying) Lucide.Pause else Lucide.Play, 16.dp, Color.White)
            }
        }
        // bottom progress line, inset 10dp per v1.3
        Box(
            Modifier
                .align(Alignment.BottomStart)
                .padding(horizontal = 10.dp)
                .fillMaxWidth()
                .height(2.5.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(c.text.copy(alpha = 0.14f)),
        ) {
            Box(
                Modifier
                    .fillMaxWidth(pct)
                    .height(2.5.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(c.accent)
            )
        }
    }
}

@Composable
private fun BottomNav(vm: MainViewModel, animateSelection: Boolean = true) {
    val c = LocalOrganic.current
    // 2026-10-30 定稿：去掉"矩阵滑块"胶囊；选中态改为图标放大回弹 + 颜色过渡
    // （原型 #bar u：scale 1.28 / 350ms / cubic-bezier(.34,1.56,.64,1)；color 250ms）。
    val items = listOf(
        Triple(Tab.Home, Lucide.Home, "首页"),
        Triple(Tab.Search, Lucide.Search, "搜索"),
        Triple(Tab.Library, Lucide.Library, "音乐库"),
    )
    val activeIndex = if (vm.settingsOpen) -1 else items.indexOfFirst { it.first == vm.tab }
    BoxWithConstraints(
        Modifier
            .fillMaxWidth()
            // 宽条比例不变：水平 6dp 外边距、底部安全区由父级 navigationBarsPadding 负责；
            // 通栏直角改成大圆角长条，暖色主题底。
            .padding(start = 6.dp, end = 6.dp, top = 8.dp, bottom = 6.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(c.surface),
    ) {
        val gap = 2.dp
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(gap)) {
            for ((i, item) in items.withIndex()) {
                val (tab, icon, label) = item
                val active = i == activeIndex
                // 只放大图标（原型 #bar u），文字不跟着缩放，避免标签抖动/裁切。
                val tint by androidx.compose.animation.animateColorAsState(
                    targetValue = if (active) c.a700 else c.n500,
                    animationSpec = androidx.compose.animation.core.tween(Motion.NavColorMs),
                    label = "navTint",
                )
                val iconScale by androidx.compose.animation.core.animateFloatAsState(
                    targetValue = if (active) Motion.NavScale else 1f,
                    animationSpec = if (animateSelection) tween(
                        Motion.NavScaleMs,
                        easing = Motion.NavBounce,
                    ) else snap(),
                    label = "navScale",
                )
                Column(
                    Modifier
                        .weight(1f)
                        .height(48.dp)
                        .clip(RoundedCornerShape(14.dp))
                        // 2026-12-02 用户拍板：去掉选中项浅红底（"不好看"）——选中态
                        // 只靠图标放大回弹 + 颜色，不再铺底色。
                        .testTag("nav_" + tab.name.lowercase())
                        // 2026-10-23 用户：去掉触碰水波纹——浅色模式下太明显，
                        // 手指一碰就亮一片、比滑动胶囊先反应，视觉上抢戏。
                        .clickable(
                            interactionSource = remember {
                                androidx.compose.foundation.interaction.MutableInteractionSource()
                            },
                            indication = null,
                        ) {
                            // 2026-10-30：详情飞行中忽略切 tab。
                            if (vm.detailBusy) return@clickable
                            // D9：点当前页标签 = 返回（有详情时关闭它）。
                            // 点别的标签只切页；该页详情随页面一起滑出，落定后由
                            // TabPager 的 onSettled 丢弃（不再暂存/恢复）。
                            if (tab == vm.tab && vm.detailFor(tab) != null) {
                                vm.requestCloseDetail()
                                return@clickable
                            }
                            // v1.2.0 #6 修复：从歌手/专辑等下钻页点底部导航应回该 tab 根，
                            // 不能只切 tab（artistKey/albumKey 仍在 → 歌手页不退 → "没反应"）。
                            // 2026-11-16：离开页的详情**不在这里丢** —— 切页期间它随旧页
                            // 滑出，TabPager 落定后才丢弃（用户拍板：切页途中不要露出首页列表）。
                            // 2026-11-16：点「首页」= 重排一次「最近播放」；停留首页期间的
                            // 播放不再实时重排（否则退出专辑页时封面飞向新位置）。
                            if (tab == Tab.Home) vm.refreshHomeRecentOrder()
                            vm.tab = tab
                            vm.settingsOpen = false
                            // v1.3.3 返回恢复:用户主动切 tab → 作废记录的下钻来源 tab,
                            // 且主动离开歌手页也要清其快照(不残留)。
                            vm.discardPrevTab()
                            vm.clearArtistUiState()
                            vm.artistKey = null
                            vm.albumKey = null
                            vm.plId = null
                        },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    OIcon(
                        icon, 21.dp, tint,
                        modifier = Modifier.graphicsLayer {
                            scaleX = iconScale
                            scaleY = iconScale
                        },
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(label, style = body(10.5f, FontWeight.Bold, tint))
                }
            }
        }
    }
}

// ── v1.6/v1.7 track ⋮ menu ─────────────────────────────────────────────────
@Composable
private fun BoxScope.TrackMenuSheet(vm: MainViewModel, onEditTrack: (Long) -> Unit) {
    val c = LocalOrganic.current
    val track = vm.trackMenuFor?.let { vm.trackById(it) }
    SheetOverlay(visible = track != null, onDismiss = { vm.trackMenuFor = null }) {
        if (track == null) return@SheetOverlay
        Column(Modifier.padding(start = 10.dp, end = 10.dp, top = 16.dp, bottom = 10.dp)) {
            SheetSongHeader(track)
            SheetActionRow(Lucide.ListPlus, "保存到歌单") {
                vm.trackMenuFor = null
                vm.saveSheetFor = track.id
            }
            SheetActionRow(Lucide.ListQueue, "添加到播放队列") { vm.addToQueue(track.id) }
            if (track.album != com.shiyin.music.data.NO_ALBUM) {
                SheetActionRow(Lucide.Disc, "查看专辑") { vm.goAlbumOf(track.id, highlight = false) }
            }
            SheetActionRow(Lucide.User, "查看歌手") { vm.goArtistOf(track.id) }
            if (track.album == com.shiyin.music.data.NO_ALBUM) {
                SheetActionRow(Lucide.Disc, "归类到专辑") {
                    vm.trackMenuFor = null
                    vm.albumPickerId = track.id
                }
            }
            // v4.3: edit track info (title/artist/note) — display-level override
            SheetActionRow(Lucide.ListRows, "修改歌曲信息") {
                vm.trackMenuFor = null
                onEditTrack(track.id)
            }
            // v5.2 隐藏曲:整张播放时跳过、列表里变灰,但单曲点击仍能播。
            // 在 track 菜单里给一个开关让用户把不想听的曲灰掉。
            if (vm.isHidden(track.id)) {
                SheetActionRow(Icons.Filled.Visibility, "恢复播放", tint = c.a700) {
                    vm.toggleTrackHidden(track.id)
                    vm.trackMenuFor = null
                }
            } else {
                SheetActionRow(Icons.Filled.VisibilityOff, "隐藏此曲") {
                    vm.toggleTrackHidden(track.id)
                    vm.trackMenuFor = null
                }
            }
            SheetDivider()
            SheetActionRow(Lucide.Trash, "移入回收站", tint = c.a700) {
                vm.trackMenuFor = null
                vm.requestTrash(listOf(track.id))
            }
        }
    }
}

// ── v1.5/v1.6 player ⋮ menu with sleep-timer subview ───────────────────────
// v1.3.3: 外层 SheetOverlay 已移除——由 AppRoot 的独立 ModalBottomSheet 包裹本
// 内容(与 QueueSheet 同模式),手势/返回只作用菜单弹层、不动播放页。
// 子页跳转(timer/speed→root)仍在内容内用 vm.pMenuView 切换。

private const val BRAND_CN = "拾音"
private const val BRAND_EN = "PickUpMusic"

/** 「拾音」字号（sp）。 */
private const val BRAND_CN_SP = 26f

/** 「PickUpMusic」字号（sp）—— 与 [BRAND_CN_SP] 固定维持 26 : 15.5 的比例。 */
private const val BRAND_EN_SP = 15.5f

/** 中英两段之间的间距。 */
private val BRAND_GAP = 2.dp

/**
 * 副标题「PickUpMusic」的不透明度（定稿「修改1」）。
 *
 * 需求原话："「拾音」和「PickUpMusic」不是平级，英文是副标题…白色 alpha 0.78，
 * **比「拾音」淡一点点，不要灰很多，但肉眼要有区分度**"。
 *
 * 叠在深色抽屉底 `#2B2620` 上时，主题文字色（米白 #F2E9DA）按 0.78 透明度混出
 * ≈208/255 —— 落在用户给的 205–215 区间内。浅色叠 #EBDDC5 混出软深棕灰——
 * "黑但淡"，与「拾音」同色系（2026-10-23 用户定稿：两主题同配方）。
 */
private const val BRAND_EN_ALPHA = 0.78f

/**
 * 侧边栏品牌区：「拾音」为对齐**视觉底边**而上提的量。
 *
 * 汉字笔画底边天然比拉丁基线低约 0.1em —— 26sp 下约 2.6dp。
 * 验收标准是"「拾音」笔画最低点与 PickUpMusic 字母底边同一水平线（≤1px）"，
 * 所以这里是**上提**而不是下压。
 *
 * ⚠️ 这个值是**按 0.1em 估的**，尚未真机实测（2026-10-20 无可用设备）。整体缩放时同比缩小。
 */
private val BRAND_CN_LIFT = 2.6.dp

/**
 * 品牌标识在给定可用宽度下允许的**整体缩放比**（纯函数，JVM 单测见 `BrandMarkFitTest`）。
 *
 * 恒 ≤ 1；可用宽度不足时按**同一比例**把两段一起缩小，所以 26 : 15.5 的字号比例保持不变。
 * **不设缩放下限**：需求要求"低于下限也不许换行，继续缩小"，因此宽度多窄都只缩不折行。
 *
 * @param availPx 抽屉里留给品牌区的可用宽度（px）；≤ 0 视为无约束
 * @param naturalPx 两段按原字号排版后的自然总宽（px）
 */
internal fun brandMarkScale(availPx: Int, naturalPx: Int): Float {
    if (availPx <= 0 || naturalPx <= 0) return 1f
    return if (naturalPx <= availPx) 1f else availPx.toFloat() / naturalPx
}

/**
 * 侧边栏品牌标识：「拾音」+「PickUpMusic」，**永远单行**。
 *
 * - 两段都用 [FontFamily.Default]（定稿 指定：不用 `body()`/`heading()` 的自定义字体），
 *   纯白；「拾音」Bold、「PickUpMusic」SemiBold。
 * - **宽度适配**：先用 [rememberTextMeasurer] 量出两段的自然总宽，再用 [brandMarkScale] 求整体
 *   缩放比 —— 装得下按原尺寸，装不下一起缩，**永不换行**（`maxLines = 1` + `softWrap = false`）。
 * - 底边对齐用 `alignByBaseline()`，「拾音」再上提 [BRAND_CN_LIFT] 补偿汉字的视觉底边差。
 * - 外层 `Box` 固定 [com.shiyin.music.ui.components.TopBarHeight] 高、`CenterStart`：
 *   `alignByBaseline` 的子项**不参与** Row 的垂直对齐，直接写 Row 会让整组文字贴顶。
 */
@Composable
private fun BrandMark() {
    val c = LocalOrganic.current
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    // 2026-10-23 用户定稿：两主题同一配方——两行**同色系**（都是主题文字色），
    // 英文只淡一档（0.78）。浅色此前用 n500 暖灰，真机实测"一个全黑一个浅灰
    // 很奇怪"，与「拾音」不搭；n500 与 v1.4.0 同款但那是 13sp 细体，现 15.5sp
    // 粗体下色差被放大。文字色 0.78 叠米色底混出 ≈#4C4842 软深棕灰——"黑但淡"。
    val cnColor = c.text
    val enColor = c.text.copy(alpha = BRAND_EN_ALPHA)
    val cnStyle = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.Bold,
        fontSize = BRAND_CN_SP.sp,
        color = cnColor,
    )
    val enStyle = TextStyle(
        fontFamily = FontFamily.Default,
        fontWeight = FontWeight.SemiBold,
        fontSize = BRAND_EN_SP.sp,
        // 副标题比标题淡一点（定稿 修改1；v1.4.0 浅色即 n500）。
        color = enColor,
    )
    // 量宽用**与渲染完全相同的一份 style**（同一 fontScale / density），
    // 量出来的比例才可以直接套回渲染字号上。
    val gapPx = with(density) { BRAND_GAP.roundToPx() }
    val naturalPx = measurer.measure(AnnotatedString(BRAND_CN), cnStyle, softWrap = false).size.width +
        gapPx +
        measurer.measure(AnnotatedString(BRAND_EN), enStyle, softWrap = false).size.width

    BoxWithConstraints(
        Modifier
            .fillMaxWidth()
            .height(com.shiyin.music.ui.components.TopBarHeight),
        contentAlignment = Alignment.CenterStart,
    ) {
        val scale = brandMarkScale(
            availPx = if (constraints.hasBoundedWidth) constraints.maxWidth else 0,
            naturalPx = naturalPx,
        )
        Row {
            Text(
                BRAND_CN,
                style = cnStyle.copy(fontSize = (BRAND_CN_SP * scale).sp),
                maxLines = 1,
                softWrap = false,
                modifier = Modifier
                    .offset(y = -(BRAND_CN_LIFT * scale))
                    .alignByBaseline(),
            )
            Text(
                BRAND_EN,
                style = enStyle.copy(fontSize = (BRAND_EN_SP * scale).sp),
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.padding(start = BRAND_GAP).alignByBaseline(),
            )
        }
    }
}

/**
 * P2-D：播放页菜单面板的**高度规则**。
 *
 * ⚠️ 2026-10-19 用户看到成品后指正："页面元素与空白的布局和比例不管就直接抬高很影响界面观感的"。
 * 第一版把面板写成**固定 60% 高**，短子页（比如"升降 Key"）底下就空出一大片。
 * 改成：**内容自适应** + 下限 [MENU_MIN_HEIGHT]（短子页不至于"非常矮"）
 * + 上限 60% 屏高 [MENU_MAX_HEIGHT_FRACTION]（长子页到顶后在面板内滚动）。
 */
private val MENU_MIN_HEIGHT = 268.dp

/** 面板高度上限（占屏幕高度比例）—— 用户定 60%。 */
private const val MENU_MAX_HEIGHT_FRACTION = 0.6f

private fun playerMenuDepth(view: String): Int = when (view) {
    "root" -> 0
    "timer-custom" -> 2
    else -> 1
}

/**
 * P2-D：面板内容**底部留白** —— 需求要求"任何可点击控件不得位于屏幕底部内（导航栏高度 + 72dp）"。
 * 导航栏那一段由 `navigationBarsPadding()` 负责，这里再补 72dp。
 */
private val MENU_BOTTOM_SAFE_DP = 72.dp

@Composable
private fun PlayerMenuSheetContent(vm: MainViewModel) {
    val c = LocalOrganic.current
    val track = vm.trackById(vm.player.currentId)
    if (track == null) return
    // 进入/返回共用同一段 180ms 交接：旧页保留并轻移淡出，新页从另一侧接入；
    // 尺寸由 AnimatedContent 同一条时间线连续插值，避免旧页瞬撤 + 新页单独平移的顿挫。
    androidx.compose.animation.AnimatedContent(
        targetState = vm.pMenuView ?: "root",
        modifier = Modifier
            .navigationBarsPadding()
            .padding(start = 10.dp, end = 10.dp, top = 16.dp, bottom = MENU_BOTTOM_SAFE_DP),
        transitionSpec = {
            val early = com.shiyin.music.ui.AnimProbe.has(com.shiyin.music.ui.AnimProbe.INJ_MENU_INSTANT)
            if (early) {
                androidx.compose.animation.EnterTransition.None togetherWith
                    androidx.compose.animation.ExitTransition.None
            } else {
                val enter = playerMenuDepth(initialState) < playerMenuDepth(targetState)
            val easing = androidx.compose.animation.core.FastOutSlowInEasing
            val fade = androidx.compose.animation.core.tween<Float>(180, easing = easing)
            val slide = androidx.compose.animation.core.tween<androidx.compose.ui.unit.IntOffset>(
                180, easing = easing,
            )
            (androidx.compose.animation.fadeIn(fade) +
                androidx.compose.animation.slideInHorizontally(slide) { width -> if (enter) width / 12 else -width / 12 })
                .togetherWith(
                    androidx.compose.animation.fadeOut(fade) +
                        androidx.compose.animation.slideOutHorizontally(slide) { width -> if (enter) -width / 12 else width / 12 },
                )
                .using(androidx.compose.animation.SizeTransform(clip = true) { _, _ ->
                    androidx.compose.animation.core.tween(180, easing = easing)
                })
        }
        },
        contentKey = { it },
        label = "player-menu-page",
    ) { menuView ->
        Column(Modifier.fillMaxWidth()) {
            if (menuView != "timer" && menuView != "timer-custom" &&
                menuView != "speed" && menuView != "key" && menuView != "karaoke") {
                SheetSongHeader(track)
                SheetActionRow(Lucide.ListPlus, "保存到歌单") {
                    vm.pMenuView = null
                    vm.saveSheetFor = track.id
                }
                SheetActionRow(Lucide.InfoSquare, "歌曲信息") {
                    vm.pMenuView = null
                    vm.trackInfoOpen = true
                }
                if (track.album != com.shiyin.music.data.NO_ALBUM) {
                    SheetActionRow(Lucide.Disc, "查看专辑") { vm.goAlbumOf(track.id, highlight = false) }
                }
                SheetActionRow(Lucide.User, "查看歌手") { vm.goArtistOf(track.id) }
                // v1.3.x: "播放页设置"子页入口移除(定稿)——睡眠定时/
                // 播放速度直接放根菜单(带状态尾注,点击进各自子页);无缝播放/
                // 自动匹配歌词只留在系统设置页,不再在播放页镜像。
                SheetActionRow(
                    Lucide.Clock, "睡眠定时",
                    trailing = {
                        Text(vm.player.sleepStatusText(), style = body(12.5f, FontWeight.SemiBold, c.n500))
                        OIcon(Lucide.ChevronRight, 16.dp, c.n500)
                    },
                ) { vm.pMenuView = "timer" }
                SheetActionRow(
                    // 2026-10-21 用户："播放页编辑中播放速度选项**改回原来的图标**"
                    // ⇒ 从 `Lucide.Gauge` 换回 Compose 的 `Icons.Filled.Speed`。
                    // （之前是为了统一描边风格才换的 gauge，需求方明确否掉，以用户为准。）
                    Icons.Filled.Speed, "播放速度",
                    trailing = {
                        val spd = if (vm.playbackSpeed == 1.0f) "正常" else "%.2f×".format(vm.playbackSpeed)
                        Text(spd, style = body(12.5f, FontWeight.SemiBold, c.n500))
                        OIcon(Lucide.ChevronRight, 16.dp, c.n500)
                    },
                ) { vm.pMenuView = "speed" }
                // v1.5.0 定稿：**升降 Key 独立成一项**（原先挤在"播放速度"子页里，
                // 需求方明确指出它该有自己的入口 —— 它是独立的播放控制，不是速度的一个附属）。
                SheetActionRow(
                    // 2026-10-21 图标审查第 2 轮：原为 `SlidersBold`（滑块，读起来像 EQ/设置）→ 谱号。
                    Lucide.ClefTreble, "升降 Key",
                    // v1.5.0: BETA 铭牌 —— 变调仍受 Media3 Sonic 重采样限制（音质待改）。
                    badge = { com.shiyin.music.ui.components.BetaTag() },
                    trailing = {
                        Text(
                            com.shiyin.music.playback.KeyShift.label(vm.keyShift),
                            style = body(12.5f, FontWeight.SemiBold, c.n500),
                        )
                        OIcon(Lucide.ChevronRight, 16.dp, c.n500)
                    },
                ) { vm.pMenuView = "key" }
                // v1.5.0 伴唱（规格 §3.1 第二入口）：与歌词页麦克风按钮打开同一面板。
                // 未开启伴唱功能时整行隐藏（与歌词页入口的隐藏条件一致）。
                if (vm.karaokeEnabled) {
                    SheetActionRow(
                        // 2026-10-21 图标审查：原为 `Music`（音符，读不出"卡拉OK/人声"，
                        // 且 5 处伴唱入口全用它）。用户选定换成话筒语义的 `mic-vocal`。
                        Lucide.MicVocal, "伴唱",
                        // v1.5.0: BETA 铭牌 —— 分离效果与稳定性仍在打磨。
                        badge = { com.shiyin.music.ui.components.BetaTag() },
                        trailing = {
                            if (vm.karaokeState != com.shiyin.music.ui.components.KaraokeButtonState.Idle) {
                                Text(
                                    listOf("人声", "原曲", "伴奏")[vm.karaokeMixIndex],
                                    style = body(12.5f, FontWeight.SemiBold, c.n500),
                                )
                            }
                            OIcon(Lucide.ChevronRight, 16.dp, c.n500)
                        },
                    ) { vm.pMenuView = "karaoke" }
                }
                // v1.3.x: 图标 Captions(歌词/字幕语义)——原 ListPlus 与"保存到歌单"撞图标。
                SheetActionRow(Lucide.Captions, "歌词来源", trailing = {
                    Text(
                        vm.currentLyrics?.source ?: "未匹配",
                        style = body(12.5f, FontWeight.SemiBold, c.n500),
                    )
                    OIcon(Lucide.ChevronRight, 16.dp, c.n500)
                }) {
                    vm.pMenuView = null
                    vm.lyricsSourcePicker = true
                }
                // v1.3.x: "导入歌词文本"根菜单行移除——并入"歌词来源"弹窗第五项(粘贴弹窗
                // 本体保留,只挪入口)。
                // v5.2 隐藏曲:播放页菜单也提供同样开关,方便在听的时候即时跳过。
                if (vm.isHidden(track.id)) {
                    SheetActionRow(Icons.Filled.Visibility, "恢复播放", tint = c.a700) {
                        vm.pMenuView = null
                        vm.toggleTrackHidden(track.id)
                    }
                } else {
                    SheetActionRow(Icons.Filled.VisibilityOff, "隐藏此曲") {
                        vm.pMenuView = null
                        vm.toggleTrackHidden(track.id)
                    }
                }
                // v1.3.x: 睡眠定时/播放速度两行收进"播放页设置"子页,根菜单只留动作类入口。
                SheetDivider()
                SheetActionRow(Lucide.Trash, "移入回收站", tint = c.a700) {
                    vm.pMenuView = null
                    vm.requestTrash(listOf(track.id))
                }
            } else if (menuView == "timer-custom") {
                // v5.2: custom duration — hours + minutes sliders, defaults 0h 30m.
                var h by remember { mutableFloatStateOf(0f) }
                var m by remember { mutableFloatStateOf(30f) }
                val total = h.roundToInt() * 60 + m.roundToInt()
                Column {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(start = 4.dp, end = 4.dp, bottom = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .clickable { vm.pMenuView = "timer" },
                            contentAlignment = Alignment.Center,
                        ) { OIcon(Lucide.ChevronLeft, 17.dp, c.text) }
                        Text("自定义定时", style = body(15f, FontWeight.ExtraBold, c.text))
                        Spacer(Modifier.weight(1f))
                    }
                    Box(Modifier.fillMaxWidth().height(1.dp).background(c.divider))
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "${h.roundToInt()} 小时 ${m.roundToInt()} 分钟后停止",
                        style = body(14.5f, FontWeight.Normal, c.text),
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    )
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("小时", style = body(13f, FontWeight.Normal, c.n500), modifier = Modifier.width(36.dp))
                        // 连续滑块，无 steps → 无刻度点；取值时 roundToInt
                        OrganicSlider(
                            value = h,
                            onValueChange = { h = it.roundToInt().toFloat().coerceIn(0f, 10f) },
                            valueRange = 0f..10f,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            "${h.roundToInt()}",
                            style = body(13f, FontWeight.SemiBold, c.text),
                            modifier = Modifier.width(32.dp).padding(start = 8.dp),
                        )
                    }
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("分钟", style = body(13f, FontWeight.Normal, c.n500), modifier = Modifier.width(36.dp))
                        // 连续滑块，无 steps → 无刻度点；取值时 roundToInt
                        OrganicSlider(
                            value = m,
                            onValueChange = { m = it.roundToInt().toFloat().coerceIn(0f, 59f) },
                            valueRange = 0f..59f,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            "${m.roundToInt()}",
                            style = body(13f, FontWeight.SemiBold, c.text),
                            modifier = Modifier.width(32.dp).padding(start = 8.dp),
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "开始定时",
                        style = body(14.5f, FontWeight.SemiBold, if (total > 0) c.accent else c.n400),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(enabled = total > 0) {
                                vm.player.setSleepTimer(total)
                                vm.pMenuView = null
                            }
                            .padding(horizontal = 10.dp, vertical = 12.dp),
                    )
                }
            } else if (menuView == "timer") {
                // timer subview
                Column {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(start = 4.dp, end = 4.dp, bottom = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .clickable { vm.pMenuView = "root" },
                            contentAlignment = Alignment.Center,
                        ) { OIcon(Lucide.ChevronLeft, 17.dp, c.text) }
                        Text("睡眠定时", style = body(15f, FontWeight.ExtraBold, c.text))
                        Spacer(Modifier.weight(1f))
                        Text(vm.player.sleepStatusText(), style = body(12.5f, FontWeight.Normal, c.n500))
                    }
                    Box(Modifier.fillMaxWidth().height(1.dp).background(c.divider))
                    Spacer(Modifier.height(6.dp))
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { vm.player.setSleepEndOfTrack(); vm.pMenuView = null }
                            .padding(horizontal = 10.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("本曲结束后暂停", style = body(14.5f, FontWeight.Normal, c.text), modifier = Modifier.weight(1f))
                        if (vm.player.sleepMode == 2) {
                            OIcon(Lucide.CheckBold, 16.dp, c.accent)
                        }
                    }
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { vm.pMenuView = "timer-custom" }
                            .padding(horizontal = 10.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("自定义…", style = body(14.5f, FontWeight.Normal, c.text), modifier = Modifier.weight(1f))
                        OIcon(Lucide.ChevronRight, 16.dp, c.n500)
                    }
                    for (min in listOf(15, 30, 60)) {
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable { vm.player.setSleepTimer(min); vm.pMenuView = null }
                                .padding(horizontal = 10.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("$min 分钟后停止", style = body(14.5f, FontWeight.Normal, c.text), modifier = Modifier.weight(1f))
                            if (vm.player.sleepChosenMin == min && vm.player.sleepLeftSec > 0) {
                                OIcon(Lucide.CheckBold, 16.dp, c.accent)
                            }
                        }
                    }
                    Text(
                        "关闭定时",
                        style = body(14.5f, FontWeight.Normal, c.a700),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { vm.player.setSleepTimer(0); vm.pMenuView = null }
                            .padding(horizontal = 10.dp, vertical = 12.dp),
                    )
                }
            } else if (menuView == "speed") {
                // v2: 播放速度调节 — 0.05 步进滑块 + 自定义输入 + 复古/现代模式
                Column {
                    // 返回键：只用图标，不用文字
                    Row(Modifier.fillMaxWidth().padding(bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier.size(34.dp).clip(CircleShape).clickable { vm.pMenuView = "root" },
                            contentAlignment = Alignment.Center,
                        ) { OIcon(Lucide.ChevronLeft, 20.dp, c.n500) }
                        Spacer(Modifier.weight(1f))
                    }
                    // 当前速度大字显示（格式化避免浮点误差）
                    val speedDisplay = "%.2f×".format(vm.playbackSpeed)
                    Text(
                        speedDisplay,
                        style = heading(36, c.text),
                        modifier = Modifier.fillMaxWidth().padding(bottom = 18.dp),
                        textAlign = TextAlign.Center,
                    )
                    // 2026-10-22 用户："加速子页速度下面的小字描述去掉"——模式说明只保留
                    // 分段控件下方那一条，不再在速度数字下面重复一遍。
                    // 连续滑块，无 steps → 无刻度点；onValueChange 内 0.05 量化
                    var sliderVal by remember { mutableFloatStateOf(vm.playbackSpeed) }
                    // 注：动画指南 4.5 建议"拖动中只更新本地、松手才 setSpeed"以省掉每帧重组，
                    // 但那会改变"拖动时实时听到变速"的行为——指南自己要求先确认产品预期，
                    // 故本次**只换组件、不动提交时机**（保持原样实时生效）。
                    OrganicSlider(
                        value = sliderVal,
                        onValueChange = {
                            val stepped = com.shiyin.music.playback.quantizeSpeed(it)
                            sliderVal = stepped
                            vm.setSpeed(stepped)
                        },
                        valueRange = 0.5f..2.0f,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                    // 快捷按钮 + 自定义输入
                    Row(
                        Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val presets = listOf(1.0f, 1.1f, 1.2f, 2.0f)
                        for (p in presets) {
                            val isCur = kotlin.math.abs(vm.playbackSpeed - p) < 0.01f
                            Text(
                                if (p == 1.0f) "正常" else "%.1f×".format(p),
                                style = body(12.5f, if (isCur) FontWeight.ExtraBold else FontWeight.Normal, if (isCur) c.a700 else c.n600),
                                modifier = Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(if (isCur) c.n100 else Color.Transparent)
                                    .clickable { sliderVal = p; vm.setSpeed(p) }
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                            )
                        }
                        // 自定义输入框——软键盘「完成」(onDone) 或点「应用」均立即生效
                        var inputText by remember { mutableStateOf("") }
                        var inputError by remember { mutableStateOf(false) }
                        val applyInput = {
                            val stepped = com.shiyin.music.playback.parseSpeedInput(inputText)
                            if (stepped != null) {
                                sliderVal = stepped
                                vm.setSpeed(stepped)
                                inputText = ""
                                inputError = false
                            } else {
                                inputError = true
                            }
                        }
                        // ⚠️ 2026-10-21 修：这里原来用 `OutlinedTextField` 并硬压 `.height(36.dp)`。
                        // M3 的 `OutlinedTextField` **内部最小高度是 56dp**（label/placeholder 要给
                        // 浮动标签留位），被压到 36dp 后内容区被裁 —— 真机实测"内容一直没显示完整，
                        // 永远只显示一半"。改用 `BasicTextField`（与设置页「最多保留曲目」那行同一写法），
                        // 高度完全由外层 Box 决定；文字用 Box 的 CenterStart 垂直居中。
                        Box(
                            Modifier
                                .width(64.dp)
                                .height(36.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(c.n100)
                                .border(1.dp, if (inputError) c.a700 else c.n400, RoundedCornerShape(8.dp))
                                .padding(horizontal = 9.dp),
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            androidx.compose.foundation.text.BasicTextField(
                                value = inputText,
                                onValueChange = { raw ->
                                    inputText = raw.filter { it.isDigit() || it == '.' }
                                    inputError = false
                                },
                                singleLine = true,
                                textStyle = body(12.5f, FontWeight.Normal, if (inputError) c.a700 else c.text),
                                cursorBrush = androidx.compose.ui.graphics.SolidColor(c.accent),
                                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                                    keyboardType = androidx.compose.ui.text.input.KeyboardType.Decimal,
                                    imeAction = androidx.compose.ui.text.input.ImeAction.Done,
                                ),
                                keyboardActions = androidx.compose.foundation.text.KeyboardActions(
                                    onDone = { applyInput() },
                                ),
                                modifier = Modifier.fillMaxWidth(),
                                decorationBox = { inner ->
                                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.CenterStart) {
                                        if (inputText.isEmpty()) {
                                            Text("自定义", style = body(11f, FontWeight.Normal, c.n400), maxLines = 1)
                                        }
                                        inner()
                                    }
                                },
                            )
                        }
                        Text(
                            "应用",
                            style = body(12.5f, FontWeight.Bold, c.accent),
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { applyInput() }
                                .padding(horizontal = 8.dp, vertical = 8.dp),
                        )
                    }
                    // 2026-10-21 用户手绘定稿（对照页 滑块定稿图 已确认）：
                    //   上面一排**只放图标的方框**（磁带 / 播客）+ 下面**设置页同款分段控件**（文字）
                    //   + 控件下一行**随选项变化的说明**。
                    // 顺带解掉之前那处同页重复：播放速度行 = Gauge，而现代档原本也是 Gauge；
                    // 现在现代档是 podcast，不再撞。
                    val retroIdx = if (vm.retroSpeedMode) 0 else 1
                    com.shiyin.music.ui.components.IconBlockRow(
                        count = 2,
                        selectedIndex = retroIdx,
                        onSelect = { vm.setRetroMode(it == 0) },
                        modifier = Modifier.padding(top = 6.dp),
                    ) { i, onBlock ->
                        OIcon(
                            if (i == 0) Lucide.CassetteTape else Lucide.Podcast,
                            32.dp,
                            if (onBlock) c.bg else c.n600,
                        )
                    }
                    Spacer(Modifier.height(14.dp))
                    ThreeStopSegmentedControl(
                        labels = listOf("复古模式", "现代模式"),
                        selectedIndex = retroIdx,
                        onSelect = { vm.setRetroMode(it == 0) },
                    )
                    Text(
                        // 2026-10-21 用户："下方的小字不需要前面附上【XX：】—— 选谁就显示该选择的
                        // 特点，一目了然，不要画蛇添足。"（上面那格已经写着模式名了）
                        if (vm.retroSpeedMode) "变速的同时音调跟着变，像磁带"
                        else "变速但不变调",
                        style = body(12f, FontWeight.Normal, c.n500),
                        modifier = Modifier.fillMaxWidth().padding(top = 9.dp, start = 2.dp),
                    )
                    // v1.5.0：升降 Key **已移到它自己的子页**（定稿 要求独立），
                    // 这里不再重复放一份。
                }
            } else if (menuView == "key") {
                // v1.5.0 升降 Key —— **独立子页**（定稿 要求与"播放速度"分开）
                Column {
                    Row(Modifier.fillMaxWidth().padding(bottom = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier.size(34.dp).clip(CircleShape).clickable { vm.pMenuView = "root" },
                            contentAlignment = Alignment.Center,
                        ) { OIcon(Lucide.ChevronLeft, 20.dp, c.n500) }
                        Text("升降 Key", style = body(15f, FontWeight.ExtraBold, c.text))
                        Box(Modifier.size(6.dp))
                        // v1.5.0: BETA 铭牌 —— 变调受 Media3 Sonic 重采样限制，音质仍在改。
                        com.shiyin.music.ui.components.BetaTag()
                        Spacer(Modifier.weight(1f))
                    }
                    Text(
                        com.shiyin.music.playback.KeyShift.label(vm.keyShift),
                        style = heading(36, c.text),
                        modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp),
                        textAlign = TextAlign.Center,
                    )
                    Text(
                        "只改音高，速度不变（与播放速度互不影响）",
                        style = body(12f, FontWeight.Normal, c.n500),
                        modifier = Modifier.fillMaxWidth().padding(bottom = 18.dp),
                        textAlign = TextAlign.Center,
                    )
                    KeyShiftRow(vm, c)
                }
            } else if (menuView == "karaoke") {
                KaraokeMixPanel(vm)
            }
        }
    }
}

// ── v1.6/v1.7 play queue sheet ─────────────────────────────────────────────
// v1.3.3: 外层 SheetOverlay 已移除——由 AppRoot 的独立 ModalBottomSheet 包裹本
// 内容(独立 window,手势/返回只作用队列弹层)。内容层(拖拽排序/auto-scroll/
// 右滑移除)不依赖 overlay 结构,原样保留。
@Composable
private fun QueueSheetContent(vm: MainViewModel) {
    val c = LocalOrganic.current
        // read to subscribe to queue mutations
        vm.player.queueVersion
        val byId = vm.lib().associateBy { it.id }
        val current = vm.player.currentQueueEntry()?.let { byId[it.id] }
        val upcoming = vm.player.upcomingEntries().mapNotNull { e -> byId[e.id]?.let { e to it } }
        // v5.2 Bug6: drag-reorder state for the upcoming-rows portion of the
        // queue. Reusing the LibraryScreen album-track drag pattern — the
        // dragged row translates with the finger, swaps neighbors at the
        // half-item threshold, lifts as a 24dp-shadow card; the LazyColumn
        // auto-scrolls when the finger nears the top/bottom edge. -1 = idle.
        var qDragIndex by androidx.compose.runtime.remember { mutableIntStateOf(-1) }
        var qDragDelta by androidx.compose.runtime.remember { mutableFloatStateOf(0f) }
        // v5.2: 被拖项的 track id——auto-scroll 按 key 在 visibleItemsInfo 里定位它
        var qDragKeyId by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf<Long?>(null) }
        // v5.2 #61: 瞬时拖速（onDrag 更新，onDragEnd 归零），用于 auto-scroll 油门
        var qDragVel by androidx.compose.runtime.remember { mutableFloatStateOf(0f) }
        val qListState = rememberLazyListState()
        val density = LocalDensity.current
        val itemHeightPx = with(density) { 56.dp.toPx() }    // QueueRow ≈ 40dp cover + 18dp v-pad
        androidx.compose.runtime.LaunchedEffect(qDragIndex) {
            if (qDragIndex < 0) return@LaunchedEffect
            val edgePx = with(density) { 48.dp.toPx() }
            val frameMs = 32L
            val baseSpeed = 14f
            while (qDragIndex >= 0) {
                val info = qListState.layoutInfo
                val vs = info.viewportStartOffset
                val ve = info.viewportEndOffset
                // v5.2 #65: 提速——基速 8→14，系数 3→5，上限 36→64。
                val upcomingCount = vm.player.upcomingEntries().size
                val effSpeed = (baseSpeed + kotlin.math.abs(qDragVel) * 5f).coerceAtMost(64f)
                val dragged = qDragKeyId?.let { id ->
                    info.visibleItemsInfo.firstOrNull { it.key == id }
                }
                if (dragged != null && kotlin.math.abs(qDragDelta) > 4f) {
                    val rowTop = dragged.offset + qDragDelta
                    val rowBottom = dragged.offset + dragged.size + qDragDelta
                    when {
                        // v5.2 #58: 只在 upcoming 范围内滚——qDragIndex==0 不往上滚（不串到
                        // "正在播放"），qDragIndex==末尾不往下滚。拖动被限在接下来这几首之间。
                        rowTop < vs + edgePx && qDragIndex > 0 -> {
                            val s = ((vs + edgePx - rowTop) / edgePx).coerceIn(0f, 1f) * effSpeed
                            qListState.dispatchRawDelta(-s)
                        }
                        rowBottom > ve - edgePx && qDragIndex < upcomingCount - 1 -> {
                            val s = ((rowBottom - (ve - edgePx)) / edgePx).coerceIn(0f, 1f) * effSpeed
                            qListState.dispatchRawDelta(s)
                        }
                    }
                }
                kotlinx.coroutines.delay(frameMs)
            }
        }
        Column(Modifier.navigationBarsPadding().padding(start = 14.dp, end = 14.dp, top = 18.dp, bottom = 10.dp)) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp)
                    .padding(bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("播放队列", style = body(16f, FontWeight.ExtraBold, c.text), modifier = Modifier.weight(1f))
            }
            // v1.3.3: 独立 sheet 内列表高度自适应——不足 max 时按内容收短,超出滚动。
            LazyColumn(state = qListState, modifier = Modifier.heightIn(max = 400.dp)) {
                if (current != null) {
                    item {
                        Text(
                            "正在播放",
                            style = body(11.5f, FontWeight.ExtraBold, c.n600).copy(letterSpacing = 1.sp),
                            modifier = Modifier.padding(start = 6.dp, top = 2.dp, bottom = 4.dp),
                        )
                    }
                    item {
                        QueueRow(vm, current, isCurrent = true, entry = null)
                    }
                }
                if (upcoming.isNotEmpty()) {
                    item {
                        Text(
                            "接下来",
                            style = body(11.5f, FontWeight.ExtraBold, c.n600).copy(letterSpacing = 1.sp),
                            modifier = Modifier.padding(start = 6.dp, top = 10.dp, bottom = 4.dp),
                        )
                    }
                    itemsIndexed(upcoming, key = { _, (e, _) -> e.id }) { i, (entry, t) ->
                        // v5.2: isDragging 按 track id 判断(不用 i==qDragIndex)——
                        // swap 后 index 时序错一帧会导致被拖项视觉跳位。按 id 稳定。
                        val isDragging = qDragKeyId == t.id
                        // v5.2 Bug6: capture the dragged track's stable id at
                        // drag start. We pass that id (not the captured QueueEntry)
                        // into moveQueueEntryById, which re-resolves the *current*
                        // absolute media-item index from the underlying controller
                        // — so the drag survives chained swaps where entry.index
                        // would have gone stale. Capturing `t.id` is safe because
                        // pointerInput(Unit) keeps this lambda's closure alive for
                        // the whole gesture.
                        val dragId = t.id
                        Box(
                            Modifier
                                // v5.2: 被拖项不用 animateItem(靠 translationY 跟手),
                                // 其他项 animateItem 平滑让位——避免位置动画与跟手冲突漂移卡顿。
                                .then(if (isDragging) Modifier
                                    else Modifier.animateItem(placementSpec = androidx.compose.animation.core.tween(200)))
                                .graphicsLayer {
                                    translationY = if (isDragging) qDragDelta else 0f
                                }
                                .zIndex(if (isDragging) 1f else 0f)
                        ) {
                            QueueRow(
                                vm = vm, track = t, isCurrent = false, entry = entry,
                                dragHandle = true,
                                onSwipeRemove = { vm.player.removeQueueEntryById(t.id) },
                                onDrag = { dy ->
                                    qDragDelta += dy
                                    qDragVel = dy   // v5.2 #61: 瞬时拖速，喂给 auto-scroll 油门
                                    val half = itemHeightPx * 0.5f
                                    // Re-resolve the current queue layout on every
                                    // swap — the underlying MediaController queue
                                    // shifts as we moveMediaItem, so the captured
                                    // `upcoming` snapshot becomes stale. We re-read
                                    // upcomingEntries() (which queries the live
                                    // controller) and look up the swap target by
                                    // position, then call moveQueueEntryById with
                                    // the target's stable track id — which the
                                    // controller re-resolves to the new absolute
                                    // index itself.
                                    fun freshIds(): List<Long> =
                                        vm.player.upcomingEntries().map { it.id }
                                    while (qDragDelta > half) {
                                        val ids = freshIds()
                                        val to = qDragIndex + 1
                                        if (to >= ids.size) break
                                        vm.player.moveQueueEntryById(dragId, ids[to])
                                        qDragIndex = to
                                        qDragDelta -= itemHeightPx
                                    }
                                    while (qDragDelta < -half) {
                                        val ids = freshIds()
                                        val to = qDragIndex - 1
                                        if (to < 0) break
                                        vm.player.moveQueueEntryById(dragId, ids[to])
                                        qDragIndex = to
                                        qDragDelta += itemHeightPx
                                    }
                                    // v5.2 #63: 撞墙——限在 upcoming 范围。已到首项还往上拖、
                                    // 或到末项还往下拖时，夹住 delta 不超过半项，行停在原位不漂
                                    // 出"接下来"区域（不串到"正在播放"）。
                                    val curIds = freshIds()
                                    if (qDragIndex == 0 && qDragDelta < -half) qDragDelta = -half
                                    if (qDragIndex >= curIds.size - 1 && qDragDelta > half) qDragDelta = half
                                },
                                onDragStart = { qDragIndex = i; qDragDelta = 0f; qDragKeyId = dragId; qDragVel = 0f },
                                onDragEnd = { qDragIndex = -1; qDragDelta = 0f; qDragKeyId = null; qDragVel = 0f },
                            )
                        }
                    }
                }
            }
        }
}

@Composable
private fun QueueRow(
    vm: MainViewModel,
    track: Track,
    isCurrent: Boolean,
    entry: com.shiyin.music.playback.PlayerController.QueueEntry?,
    dragHandle: Boolean = false,
    onDrag: ((Float) -> Unit)? = null,
    onDragStart: (() -> Unit)? = null,
    onDragEnd: (() -> Unit)? = null,
    onSwipeRemove: (() -> Unit)? = null,
) {
    val c = LocalOrganic.current
    // v1.1: 右滑移除（仅 upcoming 行，onSwipeRemove != null）。与 grip handle 上的
    // 长按拖拽排序分轴共存：本手势只吃水平 drag，垂直滚动/长按拖拽不受影响。
    // 过阈值 → onSwipeRemove（列表移除项后由 animateItem 退场）；不过 → animateTo(0) 回弹。
    val thresholdPx = with(LocalDensity.current) { 96.dp.toPx() }
    val offsetX = remember(track.id) { Animatable(0f) }
    val scope = rememberCoroutineScope()
    Row(
        Modifier
            .fillMaxWidth()
            .graphicsLayer { translationX = offsetX.value }
            .then(if (onSwipeRemove != null) Modifier.pointerInput(track.id) {
                detectHorizontalDragGestures(
                    onDragEnd = {
                        scope.launch {
                            if (offsetX.value >= thresholdPx) onSwipeRemove?.invoke()
                            else offsetX.animateTo(0f, tween(160))
                        }
                    },
                    onHorizontalDrag = { change, dragAmount ->
                        change.consume()
                        scope.launch { offsetX.snapTo((offsetX.value + dragAmount).coerceAtLeast(0f)) }
                    },
                )
            } else Modifier)
            .clip(RoundedCornerShape(10.dp))
            .clickable(enabled = !isCurrent && !vm.qEdit) {
                entry?.let { vm.player.seekToQueueIndex(it.index) }
            }
            .padding(horizontal = 6.dp, vertical = 9.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (vm.qEdit && !isCurrent && entry != null) {
            Box(
                Modifier
                    .size(26.dp)
                    .clip(CircleShape)
                    .background(c.a100)
                    .clickable { vm.player.removeQueueEntry(entry) },
                contentAlignment = Alignment.Center,
            ) { OIcon(Lucide.Minus, 13.dp, c.a700) }
        }
        CoverArt(track, 40.dp, RoundedCornerShape(8.dp), fontSize = 16)
        Column(Modifier.weight(1f)) {
            Text(
                track.title,
                style = body(14f, FontWeight.SemiBold, if (isCurrent) c.a700 else c.text),
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Text(
                "${track.artist} · ${formatDuration(track.durationSec)}",
                style = body(12f, FontWeight.Normal, c.n600),
                modifier = Modifier.padding(top = 1.dp),
                maxLines = 1,
            )
        }
        if (isCurrent) {
            Box(
                Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .clickable { vm.player.toggle() },
                contentAlignment = Alignment.Center,
            ) {
                OIcon(if (vm.player.isPlaying) Lucide.Pause else Lucide.Play, 17.dp, c.a700)
            }
        } else if (dragHandle && onDrag != null && onDragStart != null && onDragEnd != null) {
            // v5.2 Bug6: long-press-and-drag on the grip handle reorders the
            // queue. Wired via detectDragGesturesAfterLongPress so the row
            // still accepts vertical scroll/drag for navigation when the user
            // isn't explicitly dragging — a plain detectDragGestures would
            // hijack every touch and break scrolling.
            Box(
                Modifier
                    .size(36.dp)
                    .clip(CircleShape)
                    .pointerInput(Unit) {
                        // Key = Unit (constant) so the gesture survives the
                        // MediaController moveMediaItem reassignments that
                        // happen mid-drag. If we keyed on entry.index the block
                        // would re-enter and cancel the in-flight drag every
                        // time the dragged track shifted one slot. The dragId
                        // (captured from QueueSheet's `t.id`) and freshIds()
                        // inside onDrag re-resolve state live from the
                        // controller, so we don't depend on `entry` here.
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
        } else {
            OIcon(Lucide.GripLines, 18.dp, c.n400)
        }
    }
}

// ── v1.5 save-to-playlist sheet ────────────────────────────────────────────
// v1.3.x 反馈:播放页打开时,SheetOverlay 挂在 AppRoot 主树会被播放页 ModalBottomSheet
// (独立 Popup 窗口)压在下面/渲染错位到"首页"。改:播放页打开时用独立 ModalBottomSheet
// (声明在播放 sheet 之后→后建窗口居上,与队列/菜单 sheet 同模式);平时用 SheetOverlay。
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun BoxScope.SaveToPlaylistSheet(vm: MainViewModel) {
    val c = LocalOrganic.current
    val targetId = vm.saveSheetFor
    if (vm.playerOpen) {
        // 播放页打开:独立 ModalBottomSheet,盖在播放页之上。
        if (targetId != null) {
            androidx.compose.material3.ModalBottomSheet(
                onDismissRequest = { vm.saveSheetFor = null },
                dragHandle = null,
                scrimColor = Color.Black.copy(alpha = 0.35f),
                containerColor = c.bg,
                shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
                contentWindowInsets = { WindowInsets(0, 0, 0, 0) },
            ) {
                SaveToPlaylistContent(vm, targetId)
            }
        }
    } else {
        // 平时(歌词本/列表页):SheetOverlay 即可。
        SheetOverlay(visible = targetId != null, onDismiss = { vm.saveSheetFor = null }) {
            if (targetId != null) SaveToPlaylistContent(vm, targetId)
        }
    }
}

@Composable
private fun SaveToPlaylistContent(vm: MainViewModel, targetId: Long) {
    val c = LocalOrganic.current
    Column(Modifier.padding(start = 18.dp, end = 18.dp, top = 18.dp, bottom = 14.dp)) {
        Text("保存到歌单", style = body(16f, FontWeight.ExtraBold, c.text), modifier = Modifier.padding(bottom = 4.dp))
        // v1.3.x 反馈:「新建歌单」入口置顶(Spotify 式)——先建后加,
        // 点一下创建新歌单并把当前歌直接加进去,不用先退出去建。
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .clickable { vm.createPlaylistAndAdd(targetId) }
                .padding(horizontal = 4.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(c.surface),
                contentAlignment = Alignment.Center,
            ) {
                OIcon(Lucide.Plus, 18.dp, c.n700)
            }
            Text("新建歌单", style = body(14.5f, FontWeight.Bold, c.accent))
        }
        for (p in vm.playlists) {
            val ids = vm.playlistTracks[p.id] ?: emptyList()
            val checked = targetId in ids
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .clickable { vm.togglePlaylistMembership(p.id, targetId) }
                    .padding(horizontal = 4.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(p.name, style = body(14.5f, FontWeight.Bold, c.text))
                    Text("${ids.size} 首", style = body(12f, FontWeight.Normal, c.n600), modifier = Modifier.padding(top = 1.dp))
                }
                RoundCheck(checked)
            }
        }
        PillButton(
            "完成",
            onClick = { vm.saveSheetFor = null },
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp),
            fontSize = 14.5f, padV = 12.dp,
        )
    }
}

// ── v2.0 album picker sheet (categorize single → album) ────────────────
@Composable
private fun BoxScope.AlbumPickerSheet(vm: MainViewModel) {
    val c = LocalOrganic.current
    val targetId = vm.albumPickerId
    val track = targetId?.let { vm.trackById(it) }
    SheetOverlay(visible = targetId != null && track != null, onDismiss = { vm.albumPickerId = null }) {
        if (track == null) return@SheetOverlay
        val albums = vm.albumsMap().entries.toList().sortedBy { (_, ts) -> ts.first().album }
        Column(Modifier.padding(start = 18.dp, end = 18.dp, top = 18.dp, bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("把「${track.title}」归类到专辑", style = body(16f, FontWeight.ExtraBold, c.text))
            if (albums.isEmpty()) {
                Text("暂无专辑", style = body(14f, FontWeight.Normal, c.n600))
            } else {
                LazyColumn(Modifier.heightIn(max = 320.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    items(albums, key = { it.key }) { (key, ts) ->
                        val first = ts.first()
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { vm.assignToAlbum(targetId, first.album, first.artist) }
                                .padding(vertical = 10.dp, horizontal = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            com.shiyin.music.ui.components.CoverArt(first, 40.dp, RoundedCornerShape(8.dp), fontSize = 16)
                            Column(Modifier.weight(1f)) {
                                Text(first.album, style = body(14f, FontWeight.SemiBold, c.text), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("${vm.albumArtistLabel(ts)} · ${ts.size} 首", style = body(12f, FontWeight.Normal, c.n600))
                            }
                        }
                    }
                }
            }
            PillButton(
                "取消",
                onClick = { vm.albumPickerId = null },
                modifier = Modifier.fillMaxWidth(),
                bg = null, textColor = c.text, borderColor = c.divider,
                fontSize = 14.5f, padV = 12.dp,
            )
        }
    }
}

// v5.2 #79: 批量迁移 sheet——列该歌手的真实专辑 + 新建专辑入口
@Composable
private fun BoxScope.BatchMoveSheet(vm: MainViewModel) {
    val c = LocalOrganic.current
    val firstTrack = vm.batchMoveSelected.firstOrNull()?.let { vm.trackById(it) }
    SheetOverlay(visible = vm.albumBatchMoveSheet && firstTrack != null, onDismiss = { vm.albumBatchMoveSheet = false }) {
        if (firstTrack == null) return@SheetOverlay
        val trackArtists = remember(firstTrack.id, firstTrack.artist) {
            com.shiyin.music.data.MediaScanner.splitArtists(firstTrack.artist).toSet()
        }
        val currentAlbumId = firstTrack.albumId
        val albums = vm.albumsMap().entries
            .filter { (_, ts) ->
                ts.first().albumId > 0 && ts.first().albumId != currentAlbumId &&
                    ts.any { trackArtists.any { a -> a in com.shiyin.music.data.MediaScanner.splitArtists(it.artist) } }
            }
            .sortedBy { (_, ts) -> ts.first().album }
        var showNewAlbumDialog by remember { mutableStateOf(false) }
        Column(Modifier.padding(start = 18.dp, end = 18.dp, top = 18.dp, bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("迁移 ${vm.batchMoveSelected.size} 首到专辑", style = body(16f, FontWeight.ExtraBold, c.text))
            if (albums.isEmpty()) {
                Text("该歌手暂无其他专辑，请新建", style = body(14f, FontWeight.Normal, c.n600))
            } else {
                LazyColumn(Modifier.heightIn(max = 320.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    items(albums, key = { it.key }) { (_, ts) ->
                        val first = ts.first()
                        Row(
                            Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    vm.albumBatchMoveSheet = false
                                    vm.batchMoveToAlbum(first.albumId)
                                }.padding(vertical = 10.dp, horizontal = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            com.shiyin.music.ui.components.CoverArt(first, 40.dp, RoundedCornerShape(8.dp), fontSize = 16)
                            Column(Modifier.weight(1f)) {
                                Text(first.album, style = body(14f, FontWeight.SemiBold, c.text), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("${vm.albumArtistLabel(ts)} · ${ts.size} 首", style = body(12f, FontWeight.Normal, c.n600))
                            }
                        }
                    }
                }
            }
            PillButton(
                "+ 新建专辑",
                onClick = { showNewAlbumDialog = true },
                modifier = Modifier.fillMaxWidth(),
                bg = null, textColor = c.a700, borderColor = c.a700, fontSize = 14.5f, padV = 12.dp,
            )
            PillButton(
                "取消",
                onClick = { vm.albumBatchMoveSheet = false },
                modifier = Modifier.fillMaxWidth(),
                bg = null, textColor = c.text, borderColor = c.divider, fontSize = 14.5f, padV = 12.dp,
            )
        }
        if (showNewAlbumDialog) {
            var newName by remember { mutableStateOf("") }
            androidx.compose.material3.AlertDialog(
                onDismissRequest = { showNewAlbumDialog = false },
                containerColor = c.surface,
                title = { Text("新建专辑", style = body(15f, FontWeight.ExtraBold, c.text)) },
                text = {
                    androidx.compose.material3.OutlinedTextField(
                        value = newName, onValueChange = { newName = it },
                        modifier = Modifier.fillMaxWidth(),
                        placeholder = { Text("输入新专辑名", style = body(14f, FontWeight.Normal, c.n600)) },
                        colors = androidx.compose.material3.OutlinedTextFieldDefaults.colors(
                            focusedTextColor = c.text, unfocusedTextColor = c.text,
                            cursorColor = c.accent, focusedBorderColor = c.accent, unfocusedBorderColor = c.n400,
                        ),
                    )
                },
                confirmButton = {
                    DialogActionsRow(
                        listOf(
                            DialogAction("取消") { showNewAlbumDialog = false },
                            DialogAction("创建并迁移", emphasized = true) {
                                if (newName.isNotBlank()) {
                                    vm.albumBatchMoveSheet = false
                                    showNewAlbumDialog = false
                                    vm.batchAssignToNewAlbum(newName.trim(), firstTrack.artist)
                                }
                            },
                        )
                    )
                },
            )
        }
    }
}

// ── v4.3: album-move sheet — re-parent a single into its real album ──────
// Same chrome as AlbumPickerSheet, but lists only REAL albums (albumId > 0):
// the target must be a concrete MediaStore album for the track to join it
// (virtual "归类" albums are name-based and can't host a real albumId).
@Composable
private fun BoxScope.AlbumMoveSheet(vm: MainViewModel) {
    val c = LocalOrganic.current
    val targetId = vm.albumMoveFor
    val track = targetId?.let { vm.trackById(it) }
    SheetOverlay(visible = targetId != null && track != null, onDismiss = { vm.albumMoveFor = null }) {
        if (track == null) return@SheetOverlay
        // v4.3: 只列「该曲目歌手」的专辑——用户迁周杰伦错识别单曲时只需周杰伦的专辑，
        // 列全库别的歌手的专辑纯属干扰。track.artist 在 lib() 里已被 split 成 "A, B" 形式，
        // 这里取 split 后的任一艺术家名做归属判断(支持多艺人合辑)。
        val trackArtists = remember(track.id, track.artist) {
            com.shiyin.music.data.MediaScanner.splitArtists(track.artist).toSet()
        }
        val albums = vm.albumsMap().entries
            .filter { (_, ts) ->
                val first = ts.first()
                first.albumId > 0 && first.albumId != track.albumId &&
                    ts.any { trackArtists.any { a -> a in com.shiyin.music.data.MediaScanner.splitArtists(it.artist) } }
            }
            .sortedBy { (_, ts) -> ts.first().album }
        Column(Modifier.padding(start = 18.dp, end = 18.dp, top = 18.dp, bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("把「${track.title}」迁移到专辑", style = body(16f, FontWeight.ExtraBold, c.text))
            Text("用于歌曲被误识别成独立专辑的情况，迁移后它将加入该专辑并共享封面。", style = body(12f, FontWeight.Normal, c.n600))
            if (albums.isEmpty()) {
                Text("该歌手暂无其他专辑", style = body(14f, FontWeight.Normal, c.n600))
            } else {
                LazyColumn(Modifier.heightIn(max = 360.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    items(albums, key = { it.key }) { (_, ts) ->
                        val first = ts.first()
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { vm.moveTrackToAlbum(targetId, first.albumId) }
                                .padding(vertical = 10.dp, horizontal = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            com.shiyin.music.ui.components.CoverArt(first, 40.dp, RoundedCornerShape(8.dp), fontSize = 16)
                            Column(Modifier.weight(1f)) {
                                Text(first.album, style = body(14f, FontWeight.SemiBold, c.text), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("${vm.albumArtistLabel(ts)} · ${ts.size} 首", style = body(12f, FontWeight.Normal, c.n600), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
            PillButton(
                "取消",
                onClick = { vm.albumMoveFor = null },
                modifier = Modifier.fillMaxWidth(),
                bg = null, textColor = c.text, borderColor = c.divider,
                fontSize = 14.5f, padV = 12.dp,
            )
        }
    }
}

// ── v1.5 toast with 更改 action ────────────────────────────────────────────
@Composable
private fun BoxScope.ToastHost(vm: MainViewModel) {
    val c = LocalOrganic.current
    val toast = vm.toast
    AnimatedVisibility(
        visible = toast != null,
        enter = fadeIn(tween(200)),
        exit = fadeOut(tween(200)),
        modifier = Modifier
            .align(Alignment.BottomCenter)
            .padding(bottom = 158.dp),
    ) {
        val data = toast ?: return@AnimatedVisibility
        Row(
            Modifier
                .shadowLg(RoundedCornerShape(999.dp))
                .clip(RoundedCornerShape(999.dp))
                .background(c.n900)
                .padding(start = 16.dp, top = 8.dp, bottom = 8.dp, end = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(data.text, style = body(12.5f, FontWeight.SemiBold, c.n100), maxLines = 1)
            if (data.changeTargetId != null) {
                Box(
                    Modifier
                        .clip(RoundedCornerShape(999.dp))
                        .background(c.n100.copy(alpha = 0.16f))
                        .clickable {
                            vm.saveSheetFor = data.changeTargetId
                            vm.toast = null
                        }
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                ) { Text("更改", style = body(12f, FontWeight.ExtraBold, c.a400)) }
            }
        }
    }
}

// ── v3.0: sidebar item ─────────────────────────────────────────────────────
@Composable
private fun SidebarItem(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) =
    SidebarItemRow(
        icon = { com.shiyin.music.ui.components.OIcon(icon, 20.dp, LocalOrganic.current.n700) },
        label = label,
        onClick = onClick,
    )

/**
 * 重载：矢量 drawable（`painterResource`）——拾光Agent 的品牌图标走这条。
 * 见 `OIcon(Painter…)` 注释：本 Compose 版本没有可用的 `vectorResource`。
 *
 * 槽位仍 20dp（行高与文字位置和 Lucide 行一致）；图标画 28.8dp 并
 * `wrapContentSize(unbounded)` 允许溢出——logo 是宽椭圆（内容 23.5×15.8 / 24），
 * 按 20dp 画出来上下只有 13.2dp，比邻居（Bell 18.98dp）矮三成。
 */
@Composable
private fun SidebarItem(icon: androidx.compose.ui.graphics.painter.Painter, label: String, onClick: () -> Unit) =
    SidebarItemRow(
        icon = {
            Box(Modifier.size(20.dp), contentAlignment = Alignment.Center) {
                com.shiyin.music.ui.components.OIcon(
                    icon, 28.8.dp, LocalOrganic.current.n700,
                    modifier = Modifier.wrapContentSize(unbounded = true),
                )
            }
        },
        label = label,
        onClick = onClick,
    )

@Composable
private fun SidebarItemRow(icon: @Composable () -> Unit, label: String, onClick: () -> Unit) {
    val c = LocalOrganic.current
    Row(
        Modifier
            .fillMaxWidth()
            .clip(androidx.compose.foundation.shape.RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        icon()
        Text(label, style = body(15f, FontWeight.SemiBold, c.text))
    }
}

// ── v4.3: album ⋮ menu (drag-sort / text-sort / edit-info / change-cover) ───
@Composable
private fun BoxScope.AlbumMenuSheet(vm: MainViewModel) {
    val c = LocalOrganic.current
    val albumId = vm.activeAlbumKey?.removePrefix("aid:")?.toLongOrNull()
    SheetOverlay(
        visible = vm.albumMenuOpen && albumId != null,
        onDismiss = { vm.albumMenuOpen = false },
        maxHeightFraction = 0.55f,
    ) {
        Column(Modifier.padding(start = 10.dp, end = 10.dp, top = 16.dp, bottom = 10.dp)) {
            Text(
                "专辑信息编辑",
                style = body(16f, FontWeight.ExtraBold, c.text),
                modifier = Modifier.padding(start = 8.dp, end = 8.dp, bottom = 12.dp),
            )
            Box(Modifier.fillMaxWidth().height(1.dp).background(c.divider))
            Spacer(Modifier.height(6.dp))
            // ── v22 修补: 拆分专辑禁用「调整歌曲顺序」(实测反馈③——专辑页排序
            // 与拆分编辑页的顺序是两套真源,专辑页改动会导致移动错乱;拆分后一切
            // 顺序以编辑页为准,想调顺序回编辑页拖)。
            if (!vm.albumIsSplit(vm.activeAlbumKey ?: "")) {
                SheetActionRow(Lucide.ArrowUpDown, "调整歌曲顺序") {
                    vm.albumMenuOpen = false
                    vm.albumEdit = true
                    vm.snapshotAlbumOrder()
                }
            }
            // v22 修补: 文本排序同禁——与拖拽排序同一错乱源(拆分顺序以编辑页为准)。
            if (!vm.albumIsSplit(vm.activeAlbumKey ?: "")) {
                SheetActionRow(Lucide.ListRows, "文本调整顺序") {
                    vm.albumMenuOpen = false
                    vm.albumEditText = true
                }
            }
            // 2026-10-21 图标审查：原为 `Settings`（齿轮=设置，不是"改专辑信息"）→ `square-pen`。
            SheetActionRow(Lucide.SquarePen, "修改专辑信息") {
                vm.albumMenuOpen = false
                // v1.2.2 diag: 确认对话框是否被打开、albumKey 长什么样(是 aid: 还是 album|artist)
                android.util.Log.d("ArtistEdit", "dialog OPEN albumKey=${vm.activeAlbumKey}")
                vm.albumEditInfo = true
            }
            SheetActionRow(Lucide.Disc, "更换专辑封面") {
                vm.albumMenuOpen = false
                vm.albumCoverEdit = true
            }
            // 2026-10-21 图标审查：原为 `Users`（一群体人像，说的是"人"不是"搬家"）→ `folder-input`。
            SheetActionRow(Lucide.FolderInput, "批量迁移歌曲") {
                vm.albumMenuOpen = false
                vm.batchMoveMode = true
                vm.batchMoveSelected = emptySet()
            }
            // ── v22: 专辑整轨拆分为单曲（放在 Agent 上面，用户指定位置）─────────
            // 显示条件：专辑类型为「单曲」即可，不设时长门槛 —— 8 分钟串烧、45 分钟
            // 全长整轨专辑都能用（后者只有 1 个文件，本身就被分类为单曲）。
            if (vm.canSplitAlbum(vm.activeAlbumKey ?: "")) {
                val src = vm.splitSourceOfAlbum(vm.activeAlbumKey ?: "")
                val already = vm.albumIsSplit(vm.activeAlbumKey ?: "")
                SheetActionRow(
                    // 2026-10-21 图标审查：未拆分时原为 `ListMusic`（歌单，不是"拆"）→ `split`。
                    // 已拆分态的 `Pencil`（编辑）保留 —— 那说的是"编辑"，本来就对。
                    if (already) Lucide.Pencil else Lucide.Split,
                    if (already) "编辑拆分" else "专辑整轨拆分为单曲",
                ) {
                    vm.albumMenuOpen = false
                    if (src != null) vm.openSplitEditor(src)
                }
                if (already && src != null) {
                    SheetActionRow(Lucide.RotateCcw, "取消拆分（合并回整轨）") {
                        vm.albumMenuOpen = false
                        vm.removeSplit(src)
                    }
                }
            }
            // v1.3.2: Agent 入口(图标与侧边栏一致)——打开对话页,Agent 打招呼 + 建议回复,
            // 不再局限于"识别排序"一种处理。v1.3.x: 更名「拾光Agent」+ 换品牌图标。
            SheetActionRow(
                androidx.compose.ui.res.painterResource(com.shiyin.music.R.drawable.ic_agent),
                "拾光Agent",
            ) {
                vm.albumMenuOpen = false
                vm.openAgentForAlbum(vm.activeAlbumKey ?: return@SheetActionRow)
            }
        }
    }
}

// ── v4.3: album edit dialogs — info / cover / rematch prompt / track edit ──

/**
 * v1.3.6: 发布日期选择器(修改专辑信息弹窗)——替代滑杆(0..2030 拉条不可用)。
 * 点开后弹**小号 AlertDialog 单选列表**(LazyColumn,Dialog 内容不受 DropdownMenu
 * 的 intrinsic 测量约束——两轮实机闪退的根因:DropdownMenu 对上万项做固有测量,
 * 先 LazyList 不支持,再 Column+scroll 撑出 340k px 高度 Constraints 爆表)。
 * 打开自动定位到当前值;0 显示「未设置」。
 */
@Composable
private fun DateField(
    label: String,
    value: Int,
    options: List<Int>,
    /** v1.5.0 A58：值为"未设置"(0) 时，下拉打开定位到哪个值——需求要求年份停在 2000，
     *  而不是停在第 0 项（那等于要从公元 1 年一路滚两千年）。 */
    unsetScrollTo: Int = 2000,
    modifier: Modifier = Modifier,
    onSelect: (Int) -> Unit,
) {
    val c = LocalOrganic.current
    var open by remember { mutableStateOf(false) }
    // v1.5.0 A58：值区改成**可直接键盘输入**的窄输入框（用户："未填入的位置应该去掉变成
    // 空白，点击即键盘输入"）；下拉改成右侧的 ^ 键。
    var text by remember(value) { mutableStateOf(if (value == 0) "" else "$value") }
    val maxV = options.maxOrNull() ?: 0
    Box(modifier) {
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(c.surface)
                .border(1.dp, c.divider, RoundedCornerShape(10.dp))
                .padding(start = 12.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(label, style = body(11f, FontWeight.Normal, c.n500))
            Spacer(Modifier.weight(1f))
            androidx.compose.foundation.text.BasicTextField(
                value = text,
                onValueChange = { raw ->
                    val digits = raw.filter { it.isDigit() }.take(4)
                    text = digits
                    val v = digits.toIntOrNull()
                    when {
                        v != null -> onSelect(v.coerceIn(0, maxV))
                        digits.isEmpty() -> onSelect(0)
                    }
                },
                singleLine = true,
                textStyle = body(12f, FontWeight.SemiBold, c.text),
                cursorBrush = androidx.compose.ui.graphics.SolidColor(c.accent),
                keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                    keyboardType = androidx.compose.ui.text.input.KeyboardType.Number,
                ),
                modifier = Modifier.width(44.dp),
                decorationBox = { inner ->
                    Box(contentAlignment = Alignment.CenterEnd) {
                        if (text.isEmpty()) {
                            Text("", style = body(12f, FontWeight.SemiBold, c.n400))
                        }
                        inner()
                    }
                },
            )
            Box(
                Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { open = true }
                    .padding(horizontal = 6.dp, vertical = 6.dp),
            ) { OIcon(Lucide.ChevronUp, 13.dp, c.n400) }
        }
        if (open) {
            // v1.5.0 A58：未设置(0) 时定位到 unsetScrollTo（年=2000），别再从头滚。
            val anchor = if (value == 0) {
                options.indexOf(unsetScrollTo).takeIf { it >= 0 } ?: 0
            } else {
                options.indexOf(value).coerceAtLeast(0)
            }
            val listState = androidx.compose.foundation.lazy.rememberLazyListState(
                initialFirstVisibleItemIndex = (anchor - 6).coerceAtLeast(0),
            )
            androidx.compose.material3.AlertDialog(
                onDismissRequest = { open = false },
                containerColor = c.surface,
                title = { Text("选择$label", style = body(14f, FontWeight.ExtraBold, c.text)) },
                text = {
                    // Dialog 里 LazyColumn 安全(无 intrinsic 测量压力),定位靠
                    // initialFirstVisibleItemIndex(选当前值往上留 6 项缓冲)。
                    androidx.compose.foundation.lazy.LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxWidth().heightIn(max = 360.dp),
                    ) {
                        items(options.size) { i ->
                            val v = options[i]
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { onSelect(v); open = false }
                                    .padding(horizontal = 8.dp, vertical = 11.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    if (v == 0) "未设置" else "$v",
                                    style = body(13.5f, if (v == value) FontWeight.ExtraBold else FontWeight.Normal, if (v == value) c.accent else c.text),
                                    modifier = Modifier.weight(1f),
                                )
                                if (v == value) OIcon(Lucide.Check, 15.dp, c.accent)
                            }
                        }
                    }
                },
                confirmButton = {
                    DialogActionsRow(listOf(DialogAction("取消") { open = false }))
                },
            )
        }
    }
}

/** 年月对应天数(年/月为 0 时按 31 给上限,滑着不卡顿)。 */
private fun daysInMonth(y: Int, m: Int): Int = when (m) {
    1, 3, 5, 7, 8, 10, 12 -> 31
    4, 6, 9, 11 -> 30
    2 -> if (y % 4 == 0 && (y % 100 != 0 || y % 400 == 0)) 29 else 28
    else -> 31
}

@Composable
private fun AlbumEditDialogs(vm: MainViewModel, trackEditFor: Long?, onTrackEditDismiss: () -> Unit) {
    val c = LocalOrganic.current
    val albumId = vm.activeAlbumKey?.removePrefix("aid:")?.toLongOrNull()
    // v1.2.2: 改支持所有专辑(含无共享 albumId 的合集)——不要求 albumId 非空,
    // 合集(albumKey 形如 "$album|$artist")也能改歌手。albumId 可能为 null。
    // 2026-10-22：name-keyed 专辑的**封面**覆盖也要能用 —— 走合成负 id
    // （overrideIdForAlbumKey，读写两侧同一函数）。此前 effAlbumId=0，
    // 三个封面入口全都静默 return，用户看到"换封面一点反应都没有"。
    val effAlbumId = albumId?.takeIf { it > 0 }
        ?: com.shiyin.music.data.overrideIdForAlbumKey(vm.activeAlbumKey ?: "")
    // ⚠️ 选图 launcher **必须注册在条件块之外**（2026-10-22 真机报障"本地图片换封面没反应"）：
    // 原实现声明在 `if (vm.albumCoverEdit)` 里，而「选相册」按钮先 albumCoverEdit=false
    // 再 picker.launch() —— 对话框先销毁、launcher 随之注销，选图结果回调**永远不回来**。
    // 注册在 AlbumEditDialogs 的稳定作用域里，对话框关掉也不影响回调送达。
    val coverPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null && effAlbumId != 0L) {
            // v22: 先落盘再存 file://（系统给 content:// 的读权限只到重启为止）
            vm.setAlbumCoverFromFile(effAlbumId, uri, vm.activeAlbumKey)
            vm.albumCoverEdit = false
        }
    }
    if (vm.activeAlbumKey != null) {
        // v4.3: 修改专辑信息 (album name / artist → album_info_override)
        if (vm.albumEditInfo) {
            val editTracks = vm.albumOrder(vm.activeAlbumKey!!)
            val first = editTracks.firstOrNull()
            if (first != null) {
                var name by rememberSaveable(vm.activeAlbumKey) { mutableStateOf(first.album) }
                // 2026-10-28：预填**专辑歌手**（走唯一入口 albumArtistLabel），不再是
                // `first.artist`。用户实测「专辑信息里都还有客串的名字」就是这一行造成的：
                // 第 1 首是「发不了了 (feat. Ijapa)」，预填出来就带着 Ijapa。
                var artist by rememberSaveable(vm.activeAlbumKey) {
                    mutableStateOf(vm.albumArtistLabel(editTracks))
                }
                // v9: pre-select the album's CURRENT effective category (manual
                // override if set, else the track-count heuristic) so the chips
                // reflect reality, not a blank default. "" = 自动 (no override).
                val effAlbumId = albumId ?: (if (first.albumId > 0) first.albumId else 0L)
                val currentType = remember(effAlbumId) { vm.albumTypeFor(effAlbumId) }
                var type by rememberSaveable(vm.activeAlbumKey) { mutableStateOf(currentType) }
                // v1.3.6: 发布日期编辑——年/月/日三个**下拉单选框**(旧版滑杆 0..2030
                // 拉到崩,大跨度数值滑杆根本不可用——定调)。未识别日期默认"未设
                // 置";选了年月日后按年月 clamp 天数;把"未设置"选回去即清空日期。
                // v1.3.6 崩溃修复:旧版 savedDate.substring(5,7) 在空串日期(未识别)
                // 上直接 StringIndexOutOfBounds 闪退——全部改 takeIf+长度守卫。
                val savedDate = remember(vm.activeAlbumKey, vm.albumDateRevision) {
                    if (effAlbumId > 0) vm.albumDateOf(effAlbumId) else ""
                }
                val initY = if (savedDate.length >= 4) savedDate.take(4).toIntOrNull() ?: 0 else 0
                val initM = if (savedDate.length >= 7) savedDate.substring(5, 7).toIntOrNull() ?: 0 else 0
                val initD = if (savedDate.length >= 10) savedDate.substring(8, 10).toIntOrNull() ?: 0 else 0
                var dateY by rememberSaveable(vm.activeAlbumKey) { mutableIntStateOf(initY) }
                var dateM by rememberSaveable(vm.activeAlbumKey) { mutableIntStateOf(initM) }
                var dateD by rememberSaveable(vm.activeAlbumKey) { mutableIntStateOf(initD) }
                androidx.compose.material3.AlertDialog(
                    onDismissRequest = { vm.albumEditInfo = false },
                    containerColor = c.surface,
                    title = { Text("修改专辑信息", style = body(15f, FontWeight.ExtraBold, c.text)) },
                    text = {
                        // v1.3.x: 内容高(名称/歌手/类型/日期),加滚动上限——避免 text 区
                        // 过高把按钮挤出可视区("设置超过按钮界面")。
                        Column(
                            Modifier
                                .heightIn(max = 420.dp)
                                .verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            OutlinedTextField(
                                value = name,
                                onValueChange = { name = it },
                                label = { Text("专辑名称") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            OutlinedTextField(
                                value = artist,
                                onValueChange = { artist = it },
                                label = { Text("专辑歌手") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            // v9: 类型 — overrides AlbumClassifier's track-count heuristic.
                            // Tap 自动 to clear the override (falls back to the heuristic).
                            Text("专辑类型", style = body(12f, FontWeight.Bold, c.n600))
                            FlowRow(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                val types = listOf(
                                    "自动" to "",
                                    "专辑" to "Album",
                                    "EP" to "EP",
                                    "单曲" to "Single",
                                    "合集" to "Compilation",
                                )
                                types.forEach { (label, value) ->
                                    FilterChip(
                                        selected = type == value,
                                        onClick = { type = value },
                                        label = { Text(label, style = body(12f, FontWeight.Normal, c.text)) },
                                    )
                                }
                            }
                            // v1.3.6: 发布日期编辑 UI——年/月/日三个下拉单选框(旧版
                            // 0..2030 滑杆对大跨度数值完全不可用,已废)。"未设置"可
                            // 从任何一个下拉选回(清空日期);年月定天数后日下拉项即
                            // 时收窄(31/30/29/28)。
                            Text("发布日期", style = body(12f, FontWeight.Bold, c.n600))
                            val dim = remember(dateY, dateM) { daysInMonth(dateY, dateM) }
                            if (dateD > dim) dateD = dim
                            // v1.3.6: 年上限随当前时间走(今天年份+1),不写死——
                            // App 用到 2031 年时年份选项自己长上去。
                            val curYear = java.util.Calendar.getInstance().get(java.util.Calendar.YEAR)
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                DateField("年", dateY, (0..(curYear + 1)).toList(), modifier = Modifier.weight(1.15f)) { dateY = it }
                                DateField("月", dateM, (0..12).toList(), unsetScrollTo = 1, modifier = Modifier.weight(1f)) { dateM = it }
                                DateField("日", dateD, (0..dim).toList(), unsetScrollTo = 1, modifier = Modifier.weight(1f)) { dateD = it }
                            }
                            // v1.5.0 A58：原来这里有一行"未设置(任一下拉选「未设置」即清除日期)"
                            // 的小字——用户："正常来说是新的覆盖旧的设置日期，说这个没意义"。
                            // 已删除（符合本项目"非必要不加小字"的纪律）。
                        }
                    },
                    confirmButton = {
                        DialogActionsRow(
                            listOf(
                                DialogAction("取消") { vm.albumEditInfo = false },
                                DialogAction("保存", emphasized = true) {
                                    vm.albumEditInfo = false
                                    // v1.2.2: 有共享 albumId → 走专辑级保存(含类型/重匹配);
                                    // 无(合集 albumKey 非 aid:) → 只改歌手(整组单曲级)。
                                    android.util.Log.d("ArtistEdit", "dialog save: albumKey=${vm.activeAlbumKey} albumId=$albumId effAlbumId=$effAlbumId name=${name.trim()} artist=${artist.trim()}")
                                    if (albumId != null) {
                                        vm.saveAlbumInfo(albumId, name.trim(), artist.trim(), type)
                                        vm.rematchPromptFor = "album:$albumId"
                                        // v1.3.5: 日期一并保存(全 0 → 空串=清除)
                                        if (effAlbumId > 0) {
                                            val iso = if (dateY > 0 && dateM > 0 && dateD > 0)
                                                "%04d-%02d-%02d".format(dateY, dateM, dateD) else ""
                                            if (iso != savedDate) vm.saveAlbumReleaseDate(effAlbumId, iso)
                                        }
                                    } else {
                                        vm.setAlbumArtist(vm.activeAlbumKey!!, artist.trim())
                                    }
                                },
                            )
                        )
                    },
                )
            }
        }

        // v4.3: 更换专辑封面 — v9 expanded into a candidate grid (iTunes top
        // matches) + 选相册 + 恢复默认. The same coverUri field holds both a
        // content:// picker uri and an https:// iTunes url; ArtCache.decodeUri
        // handles both, so pinning a remote candidate needs no new storage path.
        if (vm.albumCoverEdit) {
            val first = vm.albumOrder(vm.activeAlbumKey!!).firstOrNull()
            // launcher 已上移到 AlbumEditDialogs 顶部（见上方注释），这里直接用。
            val picker = coverPicker
            // Fetch iTunes candidates once per dialog open (keyed on the album's
            // first track id — stable across recompositions while dialog is open).
            var candidates by remember(first?.id) { mutableStateOf<List<ArtCache.Candidate>>(emptyList()) }
            var candidatesLoading by remember(first?.id) { mutableStateOf(true) }
            var candBatch by remember(first?.id) { mutableStateOf(0) }
            var candHasMore by remember(first?.id) { mutableStateOf(true) }
            var candLoadingMore by remember(first?.id) { mutableStateOf(false) }
            val candScope = rememberCoroutineScope()
            LaunchedEffect(first?.id) {
                candidatesLoading = true
                candBatch = 0
                candHasMore = true
                val r = first?.let { ArtCache.loadCandidates(it, offset = 0, limit = 8) } ?: emptyList()
                candidates = r
                candHasMore = r.size >= 8
                candidatesLoading = false
            }
            androidx.compose.material3.AlertDialog(
                onDismissRequest = { vm.albumCoverEdit = false },
                containerColor = c.surface,
                title = { Text("更换专辑封面", style = body(15f, FontWeight.ExtraBold, c.text)) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        if (first != null) {
                            // Candidate grid — FlowRow keeps self-sizing inside the dialog.
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .heightIn(max = 280.dp)
                                    .verticalScroll(rememberScrollState())
                            ) {
                                if (candidatesLoading) {
                                    Text("正在搜索候选封面…", style = body(12f, FontWeight.Normal, c.n500))
                                } else if (candidates.isEmpty()) {
                                    Text("未找到候选封面，可从相册选择。", style = body(12f, FontWeight.Normal, c.n500))
                                } else {
                                    FlowRow(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        verticalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        candidates.forEach { cand ->
                                            CandidateCover(cand) {
                                                vm.saveAlbumCover(effAlbumId, cand.artUrl, vm.activeAlbumKey)
                                                vm.albumCoverEdit = false
                                            }
                                        }
                                        if (candLoadingMore) {
                                            Text("加载中…", style = body(11f, FontWeight.Normal, c.n500), modifier = Modifier.padding(8.dp))
                                        }
                                    }
                                }
                            }
                            com.shiyin.music.ui.screens.AlbumCoverPickerContent(
                                candidates = emptyList(),
                                onCandidate = {},
                                onPickLocal = {
                                    picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                                },
                                onSaveUrl = {
                                    vm.saveAlbumCover(effAlbumId, it, vm.activeAlbumKey)
                                    vm.albumCoverEdit = false
                                },
                            )
                        }
                    }
                },
                // 「下一批」固定在按钮行右端(不随网格滚动),多图时不必下拉找。
                confirmButton = {
                    // v1.3.x: 四键统一横排右对齐——原 confirm/dismiss 双槽位会把
                    // "下一批"折到 Row(选相册/恢复默认/取消) 的上一行/下一行。
                    val acts = mutableListOf(
                        DialogAction("恢复默认") {
                            vm.albumCoverEdit = false
                            vm.clearAlbumCover(effAlbumId, vm.activeAlbumKey)
                        },
                        DialogAction("取消") { vm.albumCoverEdit = false },
                    )
                    if (first != null && !candidatesLoading && candidates.isNotEmpty() && candHasMore) {
                        acts.add(
                            DialogAction(
                                if (candLoadingMore) "加载中…" else "下一批",
                                emphasized = true,
                                enabled = !candLoadingMore,
                            ) {
                                candScope.launch {
                                    candLoadingMore = true
                                    val nb = candBatch + 1
                                    val r = first?.let { ArtCache.loadCandidates(it, offset = nb * 8, limit = 8) } ?: emptyList()
                                    val newOnes = r.filter { nc -> candidates.none { it.artUrl == nc.artUrl } }
                                    if (newOnes.isNotEmpty()) {
                                        candidates = candidates + newOnes
                                        candBatch = nb
                                    }
                                    candHasMore = r.size >= 8 && newOnes.isNotEmpty()
                                    candLoadingMore = false
                                }
                            }
                        )
                    }
                    DialogActionsRow(acts)
                },
            )
        }
    }

    // v4.3: 修改歌曲信息 (title/artist/note) — display-level override
    val editTrack = trackEditFor?.let { vm.trackById(it) }
    if (editTrack != null) {
        var title by remember(editTrack.id) { mutableStateOf(editTrack.title) }
        var artist by remember(editTrack.id) { mutableStateOf(editTrack.artist) }
        var note by remember(editTrack.id) { mutableStateOf("") }
        val movedAlbumId = vm.trackAlbumMoves[editTrack.id]
        androidx.compose.material3.AlertDialog(
            onDismissRequest = onTrackEditDismiss,
            containerColor = c.surface,
            title = { Text("修改歌曲信息", style = body(15f, FontWeight.ExtraBold, c.text)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("歌曲名称") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = artist, onValueChange = { artist = it }, label = { Text("歌手") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = note, onValueChange = { note = it }, label = { Text("备注（仅本地显示）") }, modifier = Modifier.fillMaxWidth())
                    // v4.3: 迁移专辑 — fix scan errors where a single was given
                    // its own albumId; move it into the real album here.
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("所属专辑", style = body(12f, FontWeight.Bold, c.n600))
                            Text(
                                if (movedAlbumId != null) "${editTrack.album}（已迁移）" else editTrack.album,
                                style = body(13f, FontWeight.Normal, c.text),
                                maxLines = 1, overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (movedAlbumId != null) {
                            androidx.compose.material3.TextButton(onClick = { vm.clearTrackAlbumMove(editTrack.id) }) {
                                Text("恢复", style = body(13f, FontWeight.SemiBold, c.n600))
                            }
                        }
                        androidx.compose.material3.TextButton(onClick = {
                            // 先收起本弹层，否则它会盖住迁移选择页
                            onTrackEditDismiss()
                            vm.albumMoveFor = editTrack.id
                        }) {
                            Text("迁移到…", style = body(13f, FontWeight.SemiBold, c.a700))
                        }
                    }
                }
            },
            confirmButton = {
                DialogActionsRow(
                    listOf(
                        DialogAction("取消") { onTrackEditDismiss() },
                        DialogAction("保存", emphasized = true) {
                            vm.saveTrackInfo(editTrack.id, title.trim(), artist.trim(), note.trim())
                            vm.rematchPromptFor = "track:${editTrack.id}"
                            onTrackEditDismiss()
                        },
                    )
                )
            },
        )
    }

    // v4.3: 修改后确认是否重新匹配资源（封面 / 歌词）
    val rematchTarget = vm.rematchPromptFor
    if (rematchTarget != null) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { vm.confirmRematch(rematchTarget, false) },
            containerColor = c.surface,
            title = { Text("是否重新匹配资源？", style = body(15f, FontWeight.ExtraBold, c.text)) },
            text = { Text("使用修改后的内容重新搜索封面与歌词等资源。选择「否」则仅保存修改内容。", style = body(13f, FontWeight.Normal, c.n600)) },
            confirmButton = {
                DialogActionsRow(
                    listOf(
                        DialogAction("否") { vm.confirmRematch(rematchTarget, false) },
                        DialogAction("是", emphasized = true) { vm.confirmRematch(rematchTarget, true) },
                    )
                )
            },
        )
    }
}

/** v9: a single iTunes candidate cover cell in the 更换专辑封面 picker grid.
 *  Loads the remote thumbnail async; tapping pins the artUrl via saveAlbumCover. */
@Composable
private fun CandidateCover(
    cand: ArtCache.Candidate,
    onPick: () -> Unit,
) {
    val c = LocalOrganic.current
    val bmp = rememberCandidateArt(cand.artUrl, 84.dp)
    val typeLabel = when (cand.collectionType) {
        "Album" -> "专辑"
        "Single" -> "单曲"
        "EP" -> "EP"
        "Compilation" -> "合辑"
        else -> ""
    }
    Column(
        Modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onPick)
            .padding(2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Box(
            Modifier
                .size(84.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(c.n200)
        ) {
            if (bmp != null) {
                Image(
                    bmp,
                    contentDescription = cand.albumName,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("···", style = body(16f, FontWeight.Bold, c.n400))
                }
            }
        }
        Text(
            cand.albumName.ifBlank { "未知" },
            style = body(10f, FontWeight.Normal, c.n600),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.width(84.dp),
        )
        if (typeLabel.isNotBlank()) {
            Text(typeLabel, style = body(9f, FontWeight.Bold, c.n500))
        }
    }
}

/**
 * v1.5.0 伴唱 §8：升降 Key 行（−6…+6 半音，含 0.5 步进；点中间数字复位）。
 *
 * **只放在「播放倍速」子页一处** —— 它是全局播放控制，和播放速度同级。
 * （2026-10-14 验收指出：原先速度子页与伴唱面板各放了一份，会被误读成两个独立功能。）
 *
 * 步进（需求要求增大精度后定的）：
 *  - **点 ±** → 走 **1 个半音**（快速找调，最常用）；
 *  - **长按 ±** → 走 **0.5 个半音**（微调，跟唱对不上原调那半格时用）。
 * 内部单位是**半音步数**（+1 步 = +0.5 半音），见 [com.shiyin.music.playback.KeyShift]。
 * 总音高 = 加速模式自带音高 × 2^(半音/12)，速度不变。
 */
@Composable
private fun KeyShiftRow(vm: MainViewModel, c: com.shiyin.music.ui.theme.OrganicColors) {
    val k = com.shiyin.music.playback.KeyShift
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(c.n100)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text("升降 Key", style = body(14f, FontWeight.ExtraBold, c.text))
            Text("点一下走 1 个半音 · 长按走 0.5", style = body(11f, FontWeight.Normal, c.n500))
        }
        Text(
            "−",
            style = body(18f, FontWeight.ExtraBold, if (vm.keyShift > k.MIN) c.n600 else c.n400),
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .combinedClickable(
                    enabled = vm.keyShift > k.MIN,
                    onClick = { vm.changeKeyShift(vm.keyShift - k.STEPS_PER_SEMITONE) },
                    onLongClick = { vm.changeKeyShift(vm.keyShift - 1) },
                )
                .padding(horizontal = 12.dp, vertical = 4.dp),
        )
        Text(
            k.label(vm.keyShift),
            style = body(15f, FontWeight.ExtraBold, if (vm.keyShift == 0) c.text else c.accent),
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .clickable { vm.changeKeyShift(0) }
                .padding(horizontal = 10.dp, vertical = 6.dp),
        )
        Text(
            "+",
            style = body(18f, FontWeight.ExtraBold, if (vm.keyShift < k.MAX) c.n600 else c.n400),
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .combinedClickable(
                    enabled = vm.keyShift < k.MAX,
                    onClick = { vm.changeKeyShift(vm.keyShift + k.STEPS_PER_SEMITONE) },
                    onLongClick = { vm.changeKeyShift(vm.keyShift + 1) },
                )
                .padding(horizontal = 12.dp, vertical = 4.dp),
        )
    }
}

/**
 * v1.5.0 伴唱「分轨」面板（规格 §3.3）。
 *
 * 入口两处，打开的是同一个面板：歌词页的伴唱麦克风按钮、播放页 ⋮ 菜单的「伴唱」项。
 *
 * A70（定稿）改口径：
 *  - **进面板默认「原曲」**，三档滑块**常显**；原来的「开启伴唱」门槛已删除
 *    （旧版未开启时滑块根本不出现，用户判定为"完全没有用的步骤"）。
 *  - 选「人声/伴奏」本身就会起分离 ⇒ 这里显示加载状态、**原曲继续唱着**，
 *    就绪后处理器 300ms 淡入所选档位。
 *  - 因此「关闭伴唱」按钮一并去掉：**选回「原曲」就是关闭**，两个入口做同一件事只会让人困惑。
 */
@Composable
private fun KaraokeMixPanel(vm: MainViewModel) {
    val c = LocalOrganic.current
    val selected = vm.karaokeMixIndex

    Column(Modifier.fillMaxWidth()) {
        // 返回行（与睡眠/速度子页同款：只用图标，不用文字）
        Row(
            Modifier.fillMaxWidth().padding(start = 4.dp, bottom = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier.size(34.dp).clip(CircleShape).clickable { vm.pMenuView = "root" },
                contentAlignment = Alignment.Center,
            ) { OIcon(Lucide.ChevronLeft, 20.dp, c.n500) }
            Text("伴唱", style = body(15f, FontWeight.ExtraBold, c.text))
            Box(Modifier.size(6.dp))
            com.shiyin.music.ui.components.BetaTag()
            Spacer(Modifier.weight(1f))
        }

        // 2026-10-21 用户手绘定稿（对照页已确认）：上面一排**只放图标的方框**，
        // 下面**设置页同款分段控件**显示**文字**。与「播放速度」子页同一个共享组件。
        // 保留原语义：**只有真的出声了整块才变橙**（加载中/未选中时橙块用灰色）。
        val visuals = KARAOKE_MODE_LABELS.indices.map {
            com.shiyin.music.ui.components.karaokeModeVisual(vm.karaokeState, selected, it)
        }
        com.shiyin.music.ui.components.IconBlockRow(
            count = KARAOKE_MODE_LABELS.size,
            selectedIndex = selected,
            onSelect = { vm.selectKaraokeMix(it) },
            blockColor = if (visuals.getOrNull(selected) == KModeVisual.READY) c.accent else c.n300,
        ) { i, onBlock ->
            val tint = if (onBlock) c.bg else c.n600
            when (i) {
                0 -> HeadWaveIcon(38.dp, tint)
                com.shiyin.music.ui.components.KARAOKE_ORIGINAL_INDEX -> OIcon(Lucide.Disc, 38.dp, tint)
                else -> OIcon(Lucide.AudioLines, 38.dp, tint)
            }
            // 选中未出声 = 图标外围转圈（2026-10-24：46dp 罩不住 38dp 的满幅图标——
            // 圈内缘只有 ~42dp，人头图标直接顶穿圆环。放大到 58dp，仍在 116dp 方块内）
            if (visuals.getOrNull(i) == KModeVisual.COMPUTING) KaraokeSpinRing(58.dp, c.accent)
        }
        Spacer(Modifier.height(14.dp))
        ThreeStopSegmentedControl(
            labels = KARAOKE_MODE_LABELS,
            selectedIndex = selected,
            onSelect = { vm.selectKaraokeMix(it) },
        )
    }
}

/** P2-D：三档的顺序（0=人声 1=原曲 2=伴奏）—— 与 `KaraokeMixControl` 的档位常量对应。 */
private val KARAOKE_MODE_LABELS = listOf("人声", "原曲", "伴奏")

/** P2-D：模式卡视觉（枚举类本身不能当值用，故用 typealias 少写一截包名）。 */
private typealias KModeVisual = com.shiyin.music.ui.components.KaraokeModeVisual

/**
 * P2-D：**带声波的人头剪影**（人声档）。
 *
 * 需求方明确"**不是麦克风**" —— 所以不画手持话筒，画一个人头 + 肩 + 右侧两道声波弧。
 */
@Composable
private fun HeadWaveIcon(diameter: androidx.compose.ui.unit.Dp, tint: Color) {
    androidx.compose.foundation.Canvas(Modifier.size(diameter)) {
        val w = size.width
        val h = size.height
        val stroke = w * 0.09f
        val style = androidx.compose.ui.graphics.drawscope.Stroke(
            stroke, cap = androidx.compose.ui.graphics.StrokeCap.Round,
        )
        // 这套锚点（头 0.34w / 声波 0.58w / 肩 0.58h）画出来的**墨迹外接框不在方框正中**：
        // 偏左 0.05w、偏下 0.0178h（几何推导，非目测）。外围那圈加载环是按**方框**居中的
        // ⇒ 环一套上来就露馅："左边贴合、右边空一截"（⌀58 环下实测左 6.8dp / 右 10.6dp）。
        // 故整体平移把墨迹摆正——**形状一个像素不动**，只改它在方框里的落点。
        val ox = w * 0.05f
        val oy = -h * 0.0178f
        val headCx = w * 0.34f + ox
        val headCy = h * 0.32f + oy
        // 头
        drawCircle(
            color = tint,
            radius = w * 0.19f,
            center = androidx.compose.ui.geometry.Offset(headCx, headCy),
        )
        // 肩：上半个椭圆弧（两端落在下部，中间鼓起）
        val shoulderW = w * 0.60f
        drawArc(
            color = tint,
            startAngle = 180f,
            sweepAngle = 180f,
            useCenter = false,
            topLeft = androidx.compose.ui.geometry.Offset(
                headCx - shoulderW / 2f, h * 0.58f + oy,
            ),
            size = androidx.compose.ui.geometry.Size(shoulderW, h * 0.70f),
            style = style,
        )
        // 右侧两道声波
        val waveCx = w * 0.58f + ox
        listOf(w * 0.15f, w * 0.28f).forEach { r ->
            drawArc(
                color = tint,
                startAngle = -50f,
                sweepAngle = 100f,
                useCenter = false,
                topLeft = androidx.compose.ui.geometry.Offset(waveCx - r, headCy - r),
                size = androidx.compose.ui.geometry.Size(r * 2, r * 2),
                style = style,
            )
        }
    }
}

/** P2-D：**图标边缘的加载旋转**（与翻译按钮/引导页同一套做法：一段 100° 的弧绕圈）。 */
@Composable
private fun KaraokeSpinRing(diameter: androidx.compose.ui.unit.Dp, color: Color) {
    val t = androidx.compose.animation.core.rememberInfiniteTransition(label = "karaoke_spin")
    val angle by t.animateFloat(
        0f, 360f,
        androidx.compose.animation.core.infiniteRepeatable(
            androidx.compose.animation.core.tween(
                1000, easing = androidx.compose.animation.core.LinearEasing,
            ),
            androidx.compose.animation.core.RepeatMode.Restart,
        ),
        label = "karaoke_angle",
    )
    androidx.compose.foundation.Canvas(Modifier.size(diameter)) {
        val w = 3.dp.toPx()
        drawArc(
            color = color,
            startAngle = angle - 90f,
            sweepAngle = 100f,
            useCenter = false,
            style = androidx.compose.ui.graphics.drawscope.Stroke(
                w, cap = androidx.compose.ui.graphics.StrokeCap.Round,
            ),
            topLeft = androidx.compose.ui.geometry.Offset(w / 2, w / 2),
            size = androidx.compose.ui.geometry.Size(size.width - w, size.height - w),
        )
    }
}

/**
 * 2026-10-29（A3b）：三个底栏 tab 页**常驻**，切 tab 只平移、不重建。
 *
 * 为什么要换掉 AnimatedContent：它以 targetState 为 key，切 tab = 销毁旧子树 +
 * 建新子树。反向回首页时 HomeScreen 要重新组合整棵树，实测 UI 线程卡顿，
 * 用户感知为"顿一下"。同一台模拟器、同一 debug 包、同一套点击脚本的前后对比
 * （`dumpsys gfxinfo`，force-stop 冷启动 → 点音乐库 → 点首页）：
 *   改前 95th 200~250ms / 99th 300ms / Slow UI thread 6~8
 *   改后 95th  32~ 40ms / 99th  34~ 44ms / Slow UI thread 3~4
 * Slow bitmap uploads 全程为 0 ⇒ 不是贴图上传，就是首帧组合。
 *
 * ⚠️ 2026-10-30 重写：**放弃 HorizontalPager**（第一版用了它，踩雷）。
 * pager 用 `key` 识别页面，跨页跳转（首页↔音乐库）要么让中间那页整块滑过去，
 * 要么像 FlClash 那样临时交换页序；而交换 = key 换位 = 这两页被销毁重建。
 * 实测（E:\tmp\a3b\75_after_back.png、76_tab_roundtrip.png）：首页 ↔ 音乐库
 * 来回一趟后，**首页的懒加载行内容丢失**——「最近播放」整块空、每日推荐少一张。
 * 用户报的正是这个：「首页点击专辑之后他就消失了」。
 *
 * 现在的做法是「手写舞台」：
 *  - 三页是 Box 的**三个固定子节点**，composition 顺序永不变 ⇒ 永不重建；
 *  - 三页是同一条横向胶片：由**单个 pageOffset** 统一驱动，同向同速平移；
 *  - 切页只改 `graphicsLayer.translationX`（只影响绘制，不触发重新测量）；
 *  - 不使用任何透明度叠加（残影来源）。
 * 观感与原型"三张卡片整体平移"一致：整屏滑动、零 alpha、同速同曲线 320ms。
 */
@OptIn(androidx.compose.animation.ExperimentalSharedTransitionApi::class)
@Composable
private fun TabPager(
    vm: com.shiyin.music.MainViewModel,
    sharedScope: androidx.compose.animation.SharedTransitionScope,
    /** 当前"浮点页码"（0=首页 1=搜索 2=音乐库），详情层据此跟着页面平移。 */
    pagerOffset: androidx.compose.runtime.MutableFloatState,
    /** 切页动画开始：旧页详情当场丢弃（1a）。 */
    onSwitchStart: () -> Unit,
    /** 切页动画结束：旧页详情这时才收起。 */
    onSettled: (fromIndex: Int) -> Unit,
) {
    val pages = remember { listOf(Tab.Home, Tab.Search, Tab.Library) }
    val target = pages.indexOf(vm.tab).coerceAtLeast(0)
    val c = LocalOrganic.current

    // 2026-10-31 用户反馈：整条胶片会把中间页也滑过屏幕（首页→音乐库会
    // 路过搜索页，看起来有残影）。改回"只让 from/to 两页参与"：
    // 两页同向同速整屏交接，其余页停在 ±3 屏宽外，不进入视口。
    var from by remember { mutableIntStateOf(target) }
    var to by remember { mutableIntStateOf(target) }
    val t = remember { Animatable(1f) }
    // 浮点页码：切页期间 from + (to-from)*t，静止时等于 to。
    // 只在动画里写，避免在 draw 阶段写状态。
    LaunchedEffect(from, to) {
        pagerOffset.floatValue = from.toFloat()
        androidx.compose.runtime.snapshotFlow { t.value }.collect { v ->
            pagerOffset.floatValue = from + (to - from) * v
        }
    }
    LaunchedEffect(target) {
        if (target == to && t.value >= 1f) return@LaunchedEffect
        val visible = if (t.value >= 0.5f) to else from
        if (visible == target) {
            from = target; to = target; t.snapTo(1f)
            pagerOffset.floatValue = target.toFloat()
            return@LaunchedEffect
        }
        val fromIdx = visible
        from = visible
        to = target
        // 1a：切页**开始那一刻**就丢弃旧页详情，并让 detailTab 立刻跟着切过去——
        // 旧页宿主当场销毁，详情既不飞回也不随页面平移；页面照常滑。
        onSwitchStart()
        t.snapTo(0f)
        t.animateTo(
            targetValue = 1f,
            animationSpec = tween(Motion.TabSwitchMs, easing = Motion.Standard),
        )
        pagerOffset.floatValue = target.toFloat()
        onSettled(fromIdx)
    }

    BoxWithConstraints(Modifier.fillMaxSize().clipToBounds()) {
        val w = constraints.maxWidth.toFloat()
        pages.forEachIndexed { i, tab ->
            Box(
                Modifier
                    .fillMaxSize()
                    // ⚠️ 必须在 layer lambda **内部**读 t.value：这样只是重绘，
                    // 不会每帧重组整个页面树。
                    .graphicsLayer {
                        val d = if (to >= from) 1f else -1f
                        translationX = when {
                            i == to && i == from -> 0f
                            i == to -> d * w * (1f - t.value)
                            i == from -> -d * w * t.value
                            // 中间页/其余页停在屏幕外，不经过视口。
                            else -> d * w * 3f
                        }
                    }
                    .zIndex(if (i == to) 2f else if (i == from) 1f else 0f)
            ) {
                // 每页自带不透明底：两页并排滑动时，底下那页不能透出来。
                Box(Modifier.fillMaxSize().background(c.bg)) {
                    when (tab) {
                        // Home / Search 与原来 AnimatedContent 分支里的 pad 一致；
                        // LibraryScreen 历来自己处理 statusBarsPadding（歌手详情写真要贴 y=0），
                        // 这里只补背景，不加 padding。
                        Tab.Home -> Box(Modifier.fillMaxSize().statusBarsPadding()) { HomeScreen(vm, sharedScope) }
                        Tab.Search -> Box(Modifier.fillMaxSize().statusBarsPadding()) { SearchScreen(vm) }
                        Tab.Library -> LibraryScreen(vm, sharedScope)
                    }
                }
            }
        }
    }
}

/**
 * 统一详情覆盖层（阶段 2：首页 → 专辑）。
 *
 * 生命周期：openedDetail != null 时进入；openedDetail 变 null 后**保留组合**直到
 * 共享元素飞行结束，再移除（caller-managed 显隐要求退出端在树里等到
 * isTransitionActive()==false）。飞行期间 vm.detailBusy=true，新的开关请求一律忽略。
 */
@OptIn(androidx.compose.animation.ExperimentalSharedTransitionApi::class)
@Composable
private fun DetailOverlayHost(
    vm: com.shiyin.music.MainViewModel,
    sharedScope: androidx.compose.animation.SharedTransitionScope,
    tab: com.shiyin.music.Tab,
    pageActive: Boolean = true,
    playerCoverFlight: com.shiyin.music.ui.PlayerCoverFlightState? = null,
) {
    // 2026-11-19 掉帧取证计数器（仅 debug）：宿主每组合一次 +1，供 FlightRecompCountTest 读数。
    if (com.shiyin.music.BuildConfig.DEBUG) com.shiyin.music.perf.PerfCount.hostComps++
    val c = LocalOrganic.current
    val rootView = androidx.compose.ui.platform.LocalView.current
    val open = vm.detailFor(tab)
    var shown by remember { mutableStateOf<com.shiyin.music.ui.DetailRef?>(null) }
    var phase by remember { mutableStateOf(com.shiyin.music.ui.OverlayPhase.Idle) }
    // 歌手页→专辑的详情栈：专辑退出后把底层歌手页提升为前台，但不重播进入动画。
    var promotedRef by remember { mutableStateOf<com.shiyin.music.ui.DetailRef?>(null) }
    val colorProgress = remember { androidx.compose.animation.core.Animatable(0f) }
    // 独立文字飞行层：终点字号渲染 + scale 缩放 + 颜色插值（sharedElement 对文字会重排）。
    var tgtTitle by remember { mutableStateOf<com.shiyin.music.ui.TextAnchor?>(null) }
    var tgtArtist by remember { mutableStateOf<com.shiyin.music.ui.TextAnchor?>(null) }
    var showTitleFlyer by remember { mutableStateOf(false) }
    /** 歌手名飞行层已经画出过第一帧的 flightKey（先画后藏：源端据此才隐藏原文字）。 */
    var artistNameFlyerDrawnKey by remember { mutableStateOf<String?>(null) }
    var showArtistFlyer by remember { mutableStateOf(false) }
    /** 文字飞行方向：true=进入（卡片→详情），false=退出（详情→卡片）。 */
    var flyerEntering by remember { mutableStateOf(true) }
    // 详情端文字隐藏：退出飞行结束后**保持隐藏**，直到覆盖层真正移除，
    // 避免详情标题在淡出尾段先复现（歌手名归位卡顿/重影的嫌疑点 c）。
    var detailSideTextHidden by remember { mutableStateOf(false) }
    // 退出飞行是否已经播完（详情→卡片的飞行结束）。只用于区分下面那条兜底判据的两种场景：
    //  · 退出刚起步、源行锚点还没登记 ⇒ 飞行体画不出来，此时必须显示真实标题（否则标题行整段空白）；
    //  · 飞行已经落地、飞行体被撤 ⇒ 文字已在卡片上，详情侧大字标题必须继续隐藏。
    // 兜底判据原先只看"飞行体画不出"，两种场景混在一起，于是退出落地后详情标题在源页之上
    // 滞留到覆盖层移除（实测 E1 帧 95–100 共 6 帧：标题墨迹 286→2065px）。
    var exitFlightDone by remember { mutableStateOf(false) }

    // 兜底归还（切页销毁宿主）：宿主按 tab 分键后，切页会把旧宿主整棵移出组合，
    // 它的转场协程随之取消，而退出流程的 busy 复位写在协程尾部 ⇒ 永远不执行。
    // busy 卡死会让之后所有底部导航/关闭请求被静默拒绝，必须在这里复位。
    val shownKeyNow by androidx.compose.runtime.rememberUpdatedState(shown?.flightKey)
    androidx.compose.runtime.DisposableEffect(Unit) {
        onDispose {
            vm.setFlightBusy(false)
            if (vm.detailTextHiddenKey == shownKeyNow) vm.detailTextHiddenKey = null
            if (vm.detailArtistTextHiddenKey == shownKeyNow) vm.detailArtistTextHiddenKey = null
        }
    }

    // ── M9/M10 注入用的逐帧倒计时（只在测试打开探针时运行，release 不转）──
    var m9Frames by remember { mutableStateOf(0) }
    var m10Frames by remember { mutableStateOf(0) }
    // 2026-11-15：倒计时要跑起来还必须"有注入"。否则这个 while(true) 每帧自唤醒，
    // Compose 永远不 idle —— 真实时间（autoAdvance=true）用例里所有 waitForIdle/
    // 语义树抓取全部超时（LOOPv6 实测）。探针 record 不受此影响（只看 enabled）。
    if (com.shiyin.music.ui.AnimProbe.enabled && com.shiyin.music.ui.AnimProbe.injection != 0) {
        androidx.compose.runtime.LaunchedEffect(Unit) {
            while (true) {
                androidx.compose.runtime.withFrameNanos { }
                if (m9Frames > 0) m9Frames--
                if (m10Frames > 0) m10Frames--
            }
        }
    }
    // 诊断时间线：相位与四个飞行旗标每次变更记一条独立行（key 带序号绕开去重）。
    // 只服务于"关闭被拒/busy 滞留"取证，release 下 enabled 恒 false。
    var hostTraceSeq by remember { mutableStateOf(0) }
    androidx.compose.runtime.LaunchedEffect(phase) {
        if (com.shiyin.music.ui.AnimProbe.enabled) {
            com.shiyin.music.ui.AnimProbe.record(
                "host:phase#${hostTraceSeq++}",
                mapOf(
                    "ts" to (System.currentTimeMillis() % 100000L).toFloat(),
                    "ph" to phase.ordinal.toFloat(),
                    "fl" to com.shiyin.music.ui.Flight.t,
                    "opened" to (if (open != null) 1f else 0f),
                    "shown" to (if (shown != null) 1f else 0f),
                ),
            )
        }
    }
    androidx.compose.runtime.LaunchedEffect(showTitleFlyer, showArtistFlyer, exitFlightDone, detailSideTextHidden) {
        if (com.shiyin.music.ui.AnimProbe.enabled) {
            com.shiyin.music.ui.AnimProbe.record(
                "host:flags#${hostTraceSeq++}",
                mapOf(
                    "ts" to (System.currentTimeMillis() % 100000L).toFloat(),
                    "sf" to (if (showTitleFlyer) 1f else 0f),
                    "sa" to (if (showArtistFlyer) 1f else 0f),
                    "exitDone" to (if (exitFlightDone) 1f else 0f),
                    "sideHidden" to (if (detailSideTextHidden) 1f else 0f),
                    "ph" to phase.ordinal.toFloat(),
                ),
            )
        }
    }
    androidx.compose.runtime.LaunchedEffect(phase) {
        if (phase == com.shiyin.music.ui.OverlayPhase.Exiting &&
            com.shiyin.music.ui.AnimProbe.enabled
        ) {
            if (com.shiyin.music.ui.AnimProbe.has(com.shiyin.music.ui.AnimProbe.INJ_RESIDUAL)) m9Frames = 45
            if (com.shiyin.music.ui.AnimProbe.has(com.shiyin.music.ui.AnimProbe.INJ_CLAMP_EDGE)) m10Frames = 8
        }
    }

    // ── P1 跨窗口封面飞行：播放页入口 ────────────────────────────────────
    val context = androidx.compose.ui.platform.LocalContext.current
    // 进程内 Compose 动画只在启动时读取一次系统动画缩放；排程用的 delay 必须
    // 用同一个系数，否则 10x/无障碍缩放时覆盖层会在淡出中途被移除。
    val motionScale = remember {
        android.provider.Settings.Global.getFloat(
            context.contentResolver,
            android.provider.Settings.Global.ANIMATOR_DURATION_SCALE,
            1f,
        ).coerceAtLeast(0.01f)
    }
    var tgtCover by remember { mutableStateOf<androidx.compose.ui.geometry.Rect?>(null) }
    // 统一飞行层（列表入口）：源=点击时登记的卡片封面矩形，目标=详情封面矩形。
    // Compose sharedElement 要等组合→布局→注册，实测比文字晚 2 帧起跑（D2/D3）；
    // 这条手写层在**点击帧**就能按统一时钟画，封面与文字同 p。
    var flySrc by remember { mutableStateOf<androidx.compose.ui.geometry.Rect?>(null) }
    /**
     * 2026-12-11：退出飞行体目标锚点在**起飞帧锁存**。锚点读取原来每帧现算
     * `vm.artistAnchorKey(flightKey)`（按专辑栏开合选边=行锚/卡片锚）；飞行途中
     * 若专辑栏被关掉（快速连按返回）或开合状态抖动，目标会在行锚与卡片锚之间
     * 改道 —— 文字半途飞向另一个位置（用户："仍乱飞"）。锁存后整段飞行只认起飞
     * 那一帧选定的那一侧；落地/回滚时清空。
     */
    var exitAnchorKey by remember { mutableStateOf<String?>(null) }
    /**
     * 2026-12-11（第二层）：连按返回会在飞行途中把专辑栏滑出去，行锚的**数值**随之
     * 每帧变化（日志实测 src.x 176→274→522）——只锁 key 不够，飞行体会追着滑走的行跑，
     * 看起来仍是"乱飞"。这里在起飞帧把目标锚点**整个快照**下来，整段飞行只认这份值；
     * 与行滑出动画的最终位置一致（起飞帧那一端就是目标端的当前画面）。
     */
    var exitTitleAnchor by remember { mutableStateOf<com.shiyin.music.ui.TextAnchor?>(null) }
    var flyDst by remember { mutableStateOf<androidx.compose.ui.geometry.Rect?>(null) }
    // 绘制计数用的节点身份（同节点一帧内被 draw 多次只算 1 份）。
    val flyToken = remember { Any() }
    var hostOriginScreen by remember { mutableStateOf<androidx.compose.ui.geometry.Offset?>(null) }
    // 文字锚点用 boundsInRoot（root 坐标）；文字飞行层挂在 host 的普通内容层，
    // offset 相对 host 内容原点 —— 必须减掉 host 在 root 中的原点，否则文字
    // 会整体偏移（实测落点比真实标题低一截，飞行结束后再跳回）。
    var hostOriginRoot by remember { mutableStateOf(androidx.compose.ui.geometry.Offset.Zero) }
    // 同步进入（D2）：open 出现的那一帧就把 ref 交给覆盖层。走 LaunchedEffect 要等
    // 本帧 effects 跑完、下一帧才重组，共享元素再下一帧才起跑 ⇒ 点击到起飞 3 帧。
    // 组合期写这几个 state 会触发同帧第二遍组合，帧数就省下来了。
    // 排除两条路径：已排定"丢弃"（切页回来看列表）与歌手页提升（不重播进入）。
    // 2026-12-06 报障①（第 4 步）：播放页 → 歌手页 → 再拉起播放页 → 再点播放页的歌手名。
    // 目标层已在栈顶（open==shown），VM 把顶层起点"重记"为播放页这一份并打一个
    // 重进 tick —— 这里把同一层原地重置（shown/相位/Flight），按新起点重播一次已验收
    // 的进入动画；否则就是"播放页关掉、歌手页直接出现"的硬切。
    var lastReentryTick by androidx.compose.runtime.remember { androidx.compose.runtime.mutableIntStateOf(0) }
    val reentryRequest = vm.detailReentryTick != lastReentryTick
    if (reentryRequest) lastReentryTick = vm.detailReentryTick
    if (open != null && (shown?.flightKey != open.flightKey || reentryRequest) &&
        tab !in vm.detailInstantCloseTabs &&
        promotedRef?.flightKey != open.flightKey
    ) {
        shown = open
        phase = com.shiyin.music.ui.OverlayPhase.Entering
        com.shiyin.music.ui.Flight.arm(open.flightKey, exiting = false)
        // 源封面 = 点击那一帧卡片的布局矩形（root 坐标 → 宿主坐标）。
        // 现查登记表；音乐库那类"详情打开即整页替换"的入口，卡片已在同一遍重组里
        // 被销毁、登记表那条被 onDispose 删掉，回退到点击那一刻存的快照。
        // M20：直接掐掉飞行层（flySrc 恒 null）——两端静态元素不再隐藏、飞行体从不组合。
        flySrc = if (com.shiyin.music.ui.AnimProbe.has(com.shiyin.music.ui.AnimProbe.INJ_FLYER_OFF)) {
            null
        } else {
            (vm.flightSrcRects[vm.artistAnchorKey(open.flightKey)]
                ?: vm.flightSrcRects[open.flightKey]
                ?: vm.flightEntryRects[open.flightKey])?.let { r ->
                val o = hostOriginRoot
                androidx.compose.ui.geometry.Rect(
                    r.left - o.x, r.top - o.y, r.right - o.x, r.bottom - o.y,
                )
            }
        }
        // 目标还没量到之前先按源画：第一帧就从卡片位置开始，不留空洞。
        flyDst = flySrc
        // 2026-12-10 用户拍板：歌手页 ↔ 专辑**只飞封面，不飞名字**。元素开关统一由
        // DetailFlightPolicy 判定（进入/退出同源，不再各自散写）。专辑页真实标题
        // 与普通页面一样随布局直接出现。
        val fliesTitle = com.shiyin.music.ui.DetailFlightPolicy.fliesTitle(open.flightKey)
        // 详情端两行字**从第一次组合就**进入"由飞行层承载"状态：隐藏真实标题的
        // 前缀、由飞行体画它。原先这条在 LaunchedEffect(open) 里置位，点击帧的
        // 真实标题还是 alpha=1（实测第 6 帧 alpha=1、第 7 帧才 0）—— 观感就是
        // "标题先出现在终点、再跳回起点飞"（E2）。
        // 只对**飞标题**的入口隐藏：飞 = 由飞行体承载（藏真身）；不飞（如歌手页↔专辑）
        // = 真实标题按普通布局直接显示。2026-12-10 回归：这里曾写成 && !fliesTitle，
        // 把首页等飞标题入口的真实标题提前显示了（未落地名字已在位）。
        detailSideTextHidden = (!open.manualCover || open.manualNoSheet) && fliesTitle
        flyerEntering = true
        // 清掉上一轮的**终点**锚点（同一帧的布局期会写回本次的真实值）：留着旧专辑的
        // 落点会让本次飞行体第一帧飞向错误位置。清在这里而不是效果里 —— 效果跑在
        // 布局之后，会把本帧刚量到的锚点又清掉，飞行体白白晚两帧（实测第 6/7 帧无
        // 飞行体、第 8 帧才出现）。
        tgtTitle = null
        tgtArtist = null
        showTitleFlyer = fliesTitle && (vm.titleAnchorOf(open.flightKey) != null ||
            artistNameOfFlightKey(open.flightKey)?.let { n ->
                artistSrcRoleOfFlightKey(open.flightKey)?.let { r ->
                    vm.artistNameAnchorEntering(n, r) != null
                }
            } == true)
        showArtistFlyer = vm.artistAnchorOf(open.flightKey) != null
        // 源页文字的隐藏**不能**在点击这一帧无条件写：此刻终点锚点刚被清空、飞行体
        // 还没组合出来（tgtTitle==null），源标题一藏，标题行就是一帧空白（浅色主题
        // 下表现成"闪白"，用户 2026-11-14 复测）。改由下面的 LaunchedEffect 统一
        // 判据：**等飞行体真的能画的那一帧**才藏（那时它与源标题逐像素重合，
        // 不会出现"两边文字同时可见"）。
    }
    var manualBmp by remember { mutableStateOf<android.graphics.Bitmap?>(null) }
    var manualActive by remember { mutableStateOf(false) }
    var manualReversed by remember { mutableStateOf(false) }
    var manualLandedRef by remember { mutableStateOf<com.shiyin.music.ui.DetailRef?>(null) }
    var manualStart by remember { mutableStateOf(false) }
    /** 起飞那一刻统一时钟的进度：播放页入口的封面飞行从这里换算，保证与背景同帧落定。 */
    var manualE0 by remember { mutableStateOf(0f) }
    // 用 composable 动画而不是 LaunchedEffect 里的 Animatable：前者会跟随系统
    // 动画缩放，10x 连拍时飞行才真的慢下来（否则验收不可信）。
    // 反向入口（播放页→已开着的专辑）没有 Flight 在跑，仍用这只 Animatable。
    val manualAnim by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (manualStart) 1f else 0f,
        animationSpec = tween(Motion.FlightMs, easing = Motion.Standard),
        label = "manualCoverFlight",
    )
    // 2026-11-15：**播放页 → 专辑**的封面飞行并入统一时钟 Flight（用户：manualProgress
    // 必须与 Flight 统一）。此前它是独立 Animatable，从"就绪帧"起跑 500ms，而背景/文字
    // 从点击帧起跑 —— 封面落点比背景完成晚 2–4 帧，正是"月光/闪白"窗口的来源之一。
    // 换算：p = (eased - e0) / (1 - e0)，e0 = 起飞帧的进度；首帧仍为 0（不跳），
    // 末帧恰在 Flight.t=1（与背景同帧落定）。
    val manualOnFlightClock = manualStart &&
        com.shiyin.music.ui.Flight.key != null &&
        !vm.playerReturnToExistingDetail && !vm.artistReturnFlight
    val manualProgress: Float = if (manualOnFlightClock) {
        val e0 = manualE0.coerceIn(0f, 0.9f)
        ((com.shiyin.music.ui.Flight.eased - e0) / (1f - e0)).coerceIn(0f, 1f)
    } else {
        manualAnim
    }

    // 无起点退出（播放页入口）：没有可飞的源封面，按定稿整层淡出：
    // 延迟 0.2d 开始，0.5d 线性/标准淡完；不飞封面、不逐元素退场。
    var wholeExitStarted by remember { mutableStateOf(false) }
    val wholeExitAlpha by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (wholeExitStarted) 0f else 1f,
        animationSpec = tween(
            (Motion.FlightMs * 0.5f).toInt(),
            easing = Motion.Standard,
        ),
        label = "wholeNoSourceExit",
    )
    // 歌手页退出：整页（背景+内容+标题）与写真同步淡出，写真仍在共享 overlay 里飞回。
    // 不能用逐元素 0.3d 快淡——那会只剩一张写真停在空页上。
    var artistExitStarted by remember { mutableStateOf(false) }
    val artistExitAlpha by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (artistExitStarted) 0f else 1f,
        animationSpec = tween(
            (Motion.FlightMs * 0.9f).toInt(),
            easing = Motion.Standard,
        ),
        label = "artistPageExit",
    )
    LaunchedEffect(shown?.flightKey, open?.flightKey) {
        val s = shown
        if (s != null && open == null && s.manualCover) {
            com.shiyin.music.ui.Diag.d("FlyDebug", "wholeExit begin")
            wholeExitStarted = false
            awaitMs((Motion.FlightMs * 0.2f * motionScale).toLong())
            wholeExitStarted = true
            com.shiyin.music.ui.Diag.d("FlyDebug", "wholeExit fade start")
        } else {
            wholeExitStarted = false
        }
    }
    LaunchedEffect(Unit) {
        androidx.compose.runtime.snapshotFlow { manualProgress }.collect { p ->
            if (manualActive) com.shiyin.music.ui.Diag.d("FlyDebug", "manualProgress=$p")
        }
    }

    LaunchedEffect(open?.flightKey, open?.manualCover) {
        val ref = open
        com.shiyin.music.ui.Diag.d("FlyDebug", "manualEffect ref=${ref?.flightKey} manual=${ref?.manualCover} coverTrack=${ref?.coverTrackId}")
        if (ref == null) {
            // 专辑→歌手页的返回飞行也复用这套 Canvas；不要在关详情时把它清掉。
            vm.detailManualFlyerKey = null
            // 2026-12-10 用户复报③：播放页大封面退出后**永久悬停在原位**。共享飞行层
            // 挂根级后，宿主里的 manualActive 那套清理豁免（artistReturn/promote）不能
            // 罩到它头上：共享层只服务"播放页封面交接"，任何详情关闭都必须让它退场，
            // 否则武装后被取消的效果（等落点窗口内被打断）会把 active 停在 true，
            // 层按 p=0 在源矩形原地画，永不消失。
            playerCoverFlight?.active = false
            playerCoverFlight?.started = false
            // 反向飞行在落定前被打断时 LAND 永远不会再来 —— ret 残留 true 会让下一次
            // 点封面"写同一个值 = 状态无变化"，反向效果不重启、封面不再飞。兜底复位。
            if (vm.playerReturnToExistingDetail) {
                vm.playerReturnToExistingDetail = false
                vm.playerReverseScrollTop = false
            }
            if (!vm.artistReturnFlight && !vm.detailPromoteBehind) {
                manualActive = false
                manualStart = false
                manualBmp = null
            }
            // 无起点退出由整层淡出接管，这里不要单独隐藏封面。
            return@LaunchedEffect
        }
        if (!ref.manualCover) {
            manualActive = false
            manualStart = false
            manualBmp = null
            return@LaunchedEffect
        }
        tgtCover = null
        manualBmp = null
        manualActive = false
        manualStart = false
        playerCoverFlight?.active = false
        playerCoverFlight?.started = false
        playerCoverFlight?.bmp = null
        playerCoverFlight?.src = null
        playerCoverFlight?.tgt = null
        val track = ref.coverTrackId?.let { vm.trackById(it) }
        if (track != null) {
            manualBmp = com.shiyin.music.ui.components.ArtCache.getCachedAnySize(track)
                ?: kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    com.shiyin.music.ui.components.ArtCache.load(context, track, 1024)
                }
        }
        // 2026-12-07 取证注入：按"无内嵌封面"处理（模拟器没有真实的未知艺术家专辑）。
        if (com.shiyin.music.ui.AnimProbe.has(com.shiyin.music.ui.AnimProbe.INJ_NO_COVER_SAMPLE)) {
            manualBmp = null
        }
        // 检测器自检位：把占位边长退回旧口径（矩形高度），非方形帧应被判红。
        if (com.shiyin.music.ui.AnimProbe.has(com.shiyin.music.ui.AnimProbe.INJ_PLACEHOLDER_HEIGHT)) {
            manualBmp = null
        }
        com.shiyin.music.ui.Diag.d(
            "FlyDebug",
            "manualEffect track=${track?.id} bmp=${manualBmp?.width}x${manualBmp?.height} srcRect=${vm.playerCoverRectScreen}",
        )
        if (!playerCoverFlightPlan(manualBmp != null, track != null, vm.playerCoverRectScreen != null, true).canFly) {
            // 缺少曲目或起点矩形时才放弃；确认没有位图时由生成封面飞行。
            com.shiyin.music.ui.Diag.d("FlyDebug", "manualEffect FALLBACK bmpNull=${manualBmp == null} rectNull=${vm.playerCoverRectScreen == null}")
            manualLandedRef = ref
            vm.playerFocusTrackId?.let { vm.hlId = it; vm.playerFocusTrackId = null }
            return@LaunchedEffect
        }
        // 先把飞行层放在起点；等一帧让它在主窗口就位，再同帧隐藏 sheet 封面并立即起飞。
        manualActive = true
        vm.detailManualFlyerKey = ref.flightKey
        // 与播放页层共享：从武装这一刻起，由播放页层在 sheet 内容之上画同一张封面。
        // t 尚未就绪前 tgt 为 null，飞行层按源矩形原地绘制（与 sheet 封面逐像素重合，
        // 视觉无变化）；e0 用武装这一刻的时钟，之后泛化插值保持连续。
        // 覆盖端在 sheet 之上 = 点封面后封面永不停帧（原来 sheet 先藏封面、飞行体却在
        // sheet 之下，中间几帧只剩奶油底，即用户报的「一进过渡就闪一下奶白」）。
        val e0AtArm = if (com.shiyin.music.ui.Flight.key == ref.flightKey) {
            com.shiyin.music.ui.Flight.eased
        } else {
            0f
        }
        playerCoverFlight?.bmp = manualBmp
        playerCoverFlight?.src = vm.playerCoverRectScreen
        playerCoverFlight?.tgt = null
        playerCoverFlight?.e0 = e0AtArm
        playerCoverFlight?.started = false
        playerCoverFlight?.active = true
        kotlinx.coroutines.withTimeoutOrNull(800L) {
            androidx.compose.runtime.snapshotFlow { tgtCover != null }.first { it }
        }
        if (tgtCover == null) {
            com.shiyin.music.ui.Diag.d("FlyDebug", "manualEffect FALLBACK tgtCover timeout")
            manualActive = false
            playerCoverFlight?.active = false
            manualLandedRef = ref
            vm.playerFocusTrackId?.let { vm.hlId = it; vm.playerFocusTrackId = null }
            return@LaunchedEffect
        }
        androidx.compose.runtime.withFrameNanos { }
        if (!ref.manualNoSheet) {
            vm.playerCoverHidden = true
            com.shiyin.music.ui.Diag.d("FlyDebug", "manualEffect HIDE SHEET tgtCover=$tgtCover")
            if (Motion.PlayerSheetHoldF > 0f) {
                awaitMs((Motion.FlightMs * Motion.PlayerSheetHoldF).toLong())
            }
        }
        // 起飞帧的统一时钟进度：封面从这里开始换算（见 manualProgress）。
        manualE0 = com.shiyin.music.ui.Flight.eased
        manualStart = true
        playerCoverFlight?.started = true
        com.shiyin.music.ui.Diag.d("FlyDebug", "manualEffect START progress=${manualProgress} e0=$manualE0")
        // 与播放页层共享本次前向飞行（见 PlayerCoverFlightState）：playerCoverHidden 置位
        // 之后 sheet 的大封面被藏掉，播放页层用同一份源矩形/目标矩形/位图/时钟在 sheet
        // 内容之上重画，封面位不再出现"只有奶白底"的几帧。
        playerCoverFlight?.active = true
        playerCoverFlight?.bmp = manualBmp
        playerCoverFlight?.tgt = tgtCover
        playerCoverFlight?.e0 = e0AtArm
    }

    // 专辑页→播放页→再点封面：详情已经开着，直接把 sheet 封面飞回详情封面。
    // 这里不碰 openedDetail，避免重开详情造成的默认返回动画/封面消失竞态。
    LaunchedEffect(vm.playerReturnToExistingDetail) {
        if (!vm.playerReturnToExistingDetail) return@LaunchedEffect
        // 详情唯一宿主就是当前展示页。open 的 sourceTab 是实体来源，可能在
        // 播放页→歌手页→专辑的途中沿用 Library，不能据此交给另一个 tab 的空宿主。
        if (tab != vm.tab) return@LaunchedEffect
        com.shiyin.music.ui.Diag.d(
            "FlyDebug",
            "reverse effect start track=${vm.playerCoverTrackId} src=${vm.playerCoverRectScreen} tgt=$tgtCover",
        )
        val track = vm.playerCoverTrackId?.let { vm.trackById(it) }
        var bmp = track?.let { com.shiyin.music.ui.components.ArtCache.getCachedAnySize(it) }
        if (bmp == null && track != null) {
            bmp = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                com.shiyin.music.ui.components.ArtCache.load(context, track, 1024)
            }
        }
        kotlinx.coroutines.withTimeoutOrNull(800L) {
            androidx.compose.runtime.snapshotFlow { tgtCover != null }.first { it }
        }
        // §8.2：等专辑在 sheet 遮挡下滚回顶部，再起飞。
        kotlinx.coroutines.withTimeoutOrNull(600L) {
            androidx.compose.runtime.snapshotFlow { !vm.playerReverseScrollTop }.first { it }
        }
        val src = vm.playerCoverRectScreen
        val tgt = tgtCover
        if (!playerCoverFlightPlan(bmp != null, track != null, src != null, tgt != null).canFly) {
            com.shiyin.music.ui.Diag.d("FlyDebug", "reverse FALLBACK bmp=${bmp != null} src=${src != null} tgt=${tgt != null}")
            vm.playerReturnToExistingDetail = false
            vm.playerReverseScrollTop = false
            vm.playerCoverHidden = true
            vm.detailCoverHiddenByPlayer = false
            playerCoverFlight?.active = false
            playerCoverFlight?.started = false
            vm.playerFocusTrackId?.let { vm.hlId = it; vm.playerFocusTrackId = null }
            return@LaunchedEffect
        }
        manualBmp = bmp
        manualActive = true
        manualStart = false
        // 2026-12-10 用户复报：专辑页开着时展开播放页、再点封面回专辑，仍闪一下奶白。
        // 这条反向分支之前没有共享飞行状态：sheet 封面与详情封面在同一帧被同时藏掉，
        // 而飞行体只在 sheet **下面**的宿主层画 ⇒ 中间几帧封面位只剩 sheet 奶油底
        // （逐帧实测 cover 占比 0.018、cream 0.951）。这里与正向同一口径交给播放页层。
        playerCoverFlight?.bmp = bmp
        playerCoverFlight?.src = src
        playerCoverFlight?.tgt = tgt
        playerCoverFlight?.e0 = 0f
        playerCoverFlight?.started = false
        playerCoverFlight?.active = true
        // 先让共享层组合画出 p=0 的第一帧（与 sheet 封面逐像素重叠），下一帧才藏封面。
        // 同一个状态写入里同时"藏封面"会早一帧：sheet 封面是绘制期读旗标（立即消失），
        // 共享层需要一次重组才出现 ⇒ 中间仍空一帧（逐帧实测 f8 cream=0.951）。
        // detailCoverHiddenByPlayer 在点击帧就已置位（VM 侧），这里保持 true 即可。
        androidx.compose.runtime.withFrameNanos { }
        vm.playerCoverHidden = true
        vm.detailCoverHiddenByPlayer = true
        manualStart = true
        playerCoverFlight?.started = true
        com.shiyin.music.ui.Diag.d("FlyDebug", "reverse START src=$src tgt=$tgt")
    }

    // 专辑→歌手页：从专辑大封面飞回歌手页那张专辑卡（目标矩形在打开时已存）。
    LaunchedEffect(vm.artistReturnFlight) {
        if (!vm.artistReturnFlight) return@LaunchedEffect
        // P7：只有详情所属页的 host 处理返回飞行。
        if (tab != vm.detailSourceTab) return@LaunchedEffect
        val srcAlbum = tgtCover
        val dstCard = vm.playerCoverRectScreen
        val track = vm.playerCoverTrackId?.let { vm.trackById(it) }
        var bmp = track?.let { com.shiyin.music.ui.components.ArtCache.getCachedAnySize(it) }
        if (bmp == null && track != null) {
            bmp = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                com.shiyin.music.ui.components.ArtCache.load(context, track, 1024)
            }
        }
        if (!playerCoverFlightPlan(bmp != null, track != null, srcAlbum != null, dstCard != null).canFly) {
            vm.artistReturnFlight = false
            return@LaunchedEffect
        }
        manualBmp = bmp
        manualReversed = true
        manualActive = true
        manualStart = false
        androidx.compose.runtime.withFrameNanos { }
        vm.detailCoverHiddenByPlayer = true
        manualStart = true
        com.shiyin.music.ui.Diag.d("FlyDebug", "artistReturn START $srcAlbum -> $dstCard")
    }

    // 保险：飞行层已撤（manualActive=false）但详情封面仍被遮住时强制显示。
    // 落定那一帧如果因为重组/取消没跑到，会出现"详情打开了但封面是空的"。
    LaunchedEffect(manualActive, manualStart, shown?.flightKey, phase) {
        val cur = shown ?: return@LaunchedEffect
        if (phase == com.shiyin.music.ui.OverlayPhase.Idle && !manualActive && !manualStart &&
            cur.manualCover && manualLandedRef?.flightKey != cur.flightKey && !vm.artistReturnFlight
        ) {
            kotlinx.coroutines.delay(120)
            if (!manualActive && !manualStart && manualLandedRef?.flightKey != cur.flightKey) {
                manualLandedRef = cur
            }
        }
    }

    // 飞行到落点：显示详情封面、撤掉手写飞行层。
    LaunchedEffect(manualProgress, manualStart) {
        if (manualStart && manualProgress >= 0.999f) {
            com.shiyin.music.ui.Diag.d("FlyDebug", "manualEffect LAND shown=${shown?.flightKey} refEq=${manualLandedRef === shown} reverse=${vm.playerReturnToExistingDetail} artistReturn=${vm.artistReturnFlight}")
            manualActive = false
            manualStart = false
            playerCoverFlight?.active = false
            if (vm.artistReturnFlight) {
                vm.artistReturnFlight = false
                manualReversed = false
                // 详情即将被移除；保持封面隐藏直到提升歌手页，避免大封面又闪一下。
            } else if (vm.playerReturnToExistingDetail) {
                vm.detailCoverHiddenByPlayer = false
                vm.playerReturnToExistingDetail = false
            } else {
                manualLandedRef = shown
            }
            // 交接输入已兑现（飞行落定/回退完成），清掉一次行程的源曲目+源矩形，
            // 防止之后的"歌手页→专辑"提升返回误读（2026-12-07 的原始目的）。
            vm.finishPlayerCoverHandoff()
            // §8：点歌名入口——封面落定后再滚动到当前曲目并脉冲。
            vm.playerFocusTrackId?.let {
                vm.hlId = it
                vm.playerFocusTrackId = null
            }
        }
    }

    // 歌手名颜色进度同步到 VM：首页卡片与详情文字共用同一个值。
    LaunchedEffect(colorProgress) {
        androidx.compose.runtime.snapshotFlow { colorProgress.value }
            .collect { vm.detailArtistColorProgress = it }
    }

    // 兜底：详情已落定却还是灰。进入/升位那条颜色动画绑定在"飞行起飞"上
    // （snapshotFlow { Flight.key == target && Flight.t > 0 }），一旦这次打开没起播
    // （打断后归位、锚点缺失）或升位转换被宿主漏掉，colorProgress 会停在 0 ——
    // 专辑页歌手名就永久灰着（用户 2026-11-17 真机复现：连按返回回到专辑页名字不是橙色）。
    // 落定态统一补回 1；退出中（open==null）不碰。
    LaunchedEffect(open?.flightKey, phase, vm.detailPromoteBehind) {
        if (open != null &&
            phase == com.shiyin.music.ui.OverlayPhase.Idle &&
            !vm.detailPromoteBehind
        ) {
            if (colorProgress.value < 0.999f) {
                colorProgress.animateTo(
                    1f,
                    tween(Motion.FlightMs, easing = Motion.Standard),
                )
            }
            // 同步兜底：openDetailInternal 会把 VM 侧进度归 0；若本地 Animatable 本来
            // 已是 1（上一轮升位没灰过），上面的 animateTo 是空操作、snapshotFlow 也不会
            // 再发值 ⇒ VM 永远停在 0，专辑页歌手名就一直是灰的。落定态强制对齐一次。
            vm.detailArtistColorProgress = colorProgress.value
        }
    }

    // 2026-12-09 报障（用户截图：专辑页歌手名是灰的，正常应为橙色，偶发、随时能碰到）：
    // 歌手名颜色只有一个来源 —— 0..1 的共享进度，灰 = 进度停在 0。上面两条修复都要求
    // 「宿主进入过一次落定态」，但只要下面两件事之一发生，进度就会永久停在 0，且没有任何
    // 动画会把它拉回来：
    //   ① 宿主在颜色动画途中离场（切 tab / 退后台）—— Animatable 随宿主一起丢弃，回来
    //      后 remember 重新从 0 开始；而这一层的 Flight 早已跑完，进入分支里
    //      snapshotFlow { Flight.key == 目标 && Flight.t > 0 }.first{} 永远等不到，
    //      相位卡在 Entering，落定兜底（要求 Idle）不执行。
    //   ② openDetailInternal 把 VM 进度归 0，本地 Animatable 却已是 1 —— animateTo(1f)
    //      变成空操作、snapshotFlow 不再发值，VM 就一直是 0。
    // 这里加一条**与相位无关的看门狗**：这一层真的起飞了就不做任何事；若 2s 内始终没有
    // 它的飞行在跑，说明没有任何颜色过渡可播，直接把进度落到终态并把 VM 一起对齐
    // （snapTo 到已经是 1 的值不会发快照，必须显式写一次 VM）。
    LaunchedEffect(open?.flightKey, vm.detailPromoteBehind) {
        val o = open ?: return@LaunchedEffect
        val key = o.flightKey
        val started = kotlinx.coroutines.withTimeoutOrNull(2000L) {
            androidx.compose.runtime.snapshotFlow {
                (com.shiyin.music.ui.Flight.running && com.shiyin.music.ui.Flight.key == key) ||
                    phase == com.shiyin.music.ui.OverlayPhase.Exiting
            }.first { it }
        }
        if (started == null) {
            colorProgress.snapTo(1f)
            vm.detailArtistColorProgress = 1f
        }
    }

    // 同步退出：open 变 null 的那一帧就切到 Exiting 并藏详情文字。
    // 走 LaunchedEffect 的话本帧仍是"进入完成态"（真实标题 alpha=1、背景全亮），
    // 下一帧才变 —— 观感是退出第一帧内容闪一下再消失（X1/X2）。
    // 只切相位与可见性；真正的起飞时机仍在退场流程里（要等源页列表重新组合出来）。
    if (open == null && shown != null && phase != com.shiyin.music.ui.OverlayPhase.Exiting &&
        tab !in vm.detailInstantCloseTabs
    ) {
        val closing = shown!!
        phase = com.shiyin.music.ui.OverlayPhase.Exiting
        com.shiyin.music.ui.Flight.arm(closing.flightKey, exiting = true)
        // 退出起点 = 详情封面当前位置；终点 = 进入时记下的源卡片矩形。
        // 源页此刻已被占位，重新组合要两帧，因此终点用进入时那份快照；
        // 结束前若源行已经登记了新矩形（滚动过）就用新的。
        //
        // 2026-11-14：退出时**现查锚点登记表**并写回 flySrc，不再沿用宿主里残留的
        // 上一层快照。残留值会打向错误矩形：专辑→歌手（只飞名字、无封面源）把
        // flySrc 置 null，再点专辑卡又把它换成专辑栏卡矩形；之后歌手层退出若沿用
        // 残留，写真会飞向专辑栏卡甚至更早一层的卡片（用户录屏 V2-3"封面错乱
        // 飞回首页位置"）；提升回来的专辑退出时残留为 null ⇒ 封面整段不飞、只有
        // 字飞（V2-4）。现查：本层登记过起点矩形才武装封面飞行，没有就不飞封面
        // （页面淡出已足够交代）。
        // 2026-12-10 用户要求：歌手页→专辑的**提升返回**封面也要落回歌手页的专辑卡
        // （此前只飞名字）。起点 = 专辑页封面最后一次实测矩形（tgtCover/flyDst，
        // 专辑页在前台时由 onCoverAnchor 写入）；终点 = 歌手页专辑卡常驻登记的矩形。
        // 2026-12-07 的旧病灶仍要防：写真矩形 0,0,720,640 曾泄漏成起点 → 封面整屏
        // 闪一下。封面宽不可能接近整屏（实测 480 vs 720），按此丢弃可疑矩形。
        flySrc = (vm.flightSrcRects[vm.artistAnchorKey(closing.flightKey)]
            ?: vm.flightSrcRects[closing.flightKey]
            ?: vm.flightEntryRects[closing.flightKey])
            ?.let { r ->
                val o = hostOriginRoot
                androidx.compose.ui.geometry.Rect(
                    r.left - o.x, r.top - o.y, r.right - o.x, r.bottom - o.y,
                )
            }
        if (vm.detailPromoteBehind) {
            val dst = flyDst
            if (dst == null || dst.width >= rootView.width * 0.9f) {
                tgtCover = null
                flyDst = null
                flySrc = null
            }
        }
        vm.flightExitFrom = flyDst
        vm.flightExitTo = flySrc
        // 元素开关统一由 DetailFlightPolicy 判定（与进入同源）。
        val fliesTitle = com.shiyin.music.ui.DetailFlightPolicy.fliesTitle(closing.flightKey)
        // 不飞标题的退出一律从起飞帧就隐藏真实标题：否则淡出期间两层页面的文字
        // 交叉叠着淡（用户复报⑥："退出过程中专辑的名字会闪"）。
        detailSideTextHidden = com.shiyin.music.ui.DetailFlightPolicy.hideDetailTitleOnExit(closing.flightKey)
        // 起飞帧锁存目标锚点（见 exitAnchorKey / exitTitleAnchor 注释）：整段飞行
        // 既不按开合状态改道，也不追着正在滑出的行跑。
        exitAnchorKey = vm.artistAnchorKey(closing.flightKey)
        exitTitleAnchor = vm.titleAnchorOf(exitAnchorKey!!)
        exitFlightDone = false
        flyerEntering = false
        // 与进入侧同一个教训：这两个开关若留给 LaunchedEffect 去置位，退出第 1–3 帧
        // 真实标题已藏、飞行体还没组合 ⇒ 标题行整段空白（实测帧 76–78 空白、帧 79 才回来）。
        showTitleFlyer = fliesTitle && (vm.titleAnchorOf(exitAnchorKey!!) != null ||
            artistNameOfFlightKey(closing.flightKey)?.let { n ->
                // 退出：只认当前可见页面上的同名锚点（专辑页优先）。
                vm.artistNameAnchorExiting(n) != null
            } == true)
        showArtistFlyer = vm.artistAnchorOf(closing.flightKey) != null
        // 同进入侧：源页文字的隐藏与飞行体组合同帧写入，避免"两边文字同时亮一帧"。
        vm.detailTextHiddenKey = closing.flightKey.takeIf {
            // 封面已滚出详情时只飞封面；源页专辑名不参与过渡，不能藏到落地后刷新。
            fliesTitle && (tgtCover == null || (tgtCover!!.width > 0f && tgtCover!!.height > 0f &&
                tgtCover!!.bottom > 0f && tgtCover!!.top < rootView.height) ||
            closing.type == com.shiyin.music.ui.DetailType.Artist)
        }
        vm.detailArtistTextHiddenKey = closing.flightKey
    }

    // 文字飞行 + 统一时钟：标题/歌手共用 Flight.geometryP，与封面同帧同进度。
    // key 带上重进 tick：第 4 步原地重进时 open 的引用不变，没有它不会再起一次飞行。
    androidx.compose.runtime.LaunchedEffect(open, vm.detailReentryTick) {
        val target = open
        if (target != null) {
            // 详情栈返回（提升为前台）**不是打开**：这一层本来就一直在组合，绝不能
            // 再播一次进入飞行。漏掉这一条时，飞行体会拿上一层（专辑）残留的起点矩形，
            // 把歌手写真从专辑卡片位置放大到写真位再消失（用户 2026-11-12 逐帧录屏）。
            // 提升分支的收尾（相位/配色/不重播）在下一个 LaunchedEffect(open) 里。
            if (promotedRef?.flightKey == target.flightKey) return@LaunchedEffect
            // 进入的可见性/锚点已在组合期置好（见上方同步进入块），这里只跑时钟。
            //
            // ── H1：就绪后才起飞 ────────────────────────────────────────────
            // 目标页此刻已经组合好了（压栈路径下它以 alpha=0 叠在源页之上，源页原样可见），
            // 这里再等它**关键元素测量完成**（封面/写真锚点 + 标题锚点）才启动时钟。
            // 等待期间屏幕 == 点击前那一刻，所以不会出现空白帧，也不会有第三页露出来。
            //
            // 上限 150ms：超时就用占位色先飞。预览里其实**没有**"就绪"这个概念
            // （artwork 是同步 mock，HTML 243/246 点击帧就同步动画），等待是我们为真机
            // 加的鲁棒性 —— 所以它绝不能反过来变成新的停滞。
            // M22 注入：把就绪人为推后 12 帧；注入时不受 150ms 上限约束，为的是让整个
            // 等待窗口真的出现在录制里。
            val m22 = com.shiyin.music.ui.AnimProbe.has(
                com.shiyin.music.ui.AnimProbe.INJ_SLOW_READY,
            )
            var m22Hold = if (m22) 12 else 0
            if (m22) com.shiyin.music.perf.AnimPerf.tag(target.flightKey, "wait-ready M22")
            val capMs = if (m22) 12 * 16L + 150L else 150L
            var waitedMs = 0L
            // 只对**压栈**路径（详情叠详情，E12 那条）等就绪。列表入口（首页/音乐库/搜索）
            // 的锚点在点击帧就已登记，本来就没有"没就绪"这一态；给它们加等待等于凭空多几帧
            // —— 任务书要求"点击后第 1 帧就起飞"，所以这里必须圈死在压栈路径上。
            while (vm.detailStackBelow != null && waitedMs < capMs &&
                vm.openedDetail?.flightKey == target.flightKey &&
                (m22Hold > 0 || tgtCover == null || tgtTitle == null)
            ) {
                awaitMs(16)
                waitedMs += 16
                if (m22Hold > 0) m22Hold--
            }
            if (waitedMs > 0) {
                com.shiyin.music.perf.AnimPerf.tag(target.flightKey, "ready+${waitedMs}ms")
            }
            // 等待期间目标详情可能已经把自己关掉了（歌手页数据缺失时会 requestCloseDetail，
            // 见 LibraryScreen 的 ArtistDetail）。那就别再播这一段飞行。
            if (vm.openedDetail?.flightKey != target.flightKey) return@LaunchedEffect
            // JankStats 取证（perf/AnimPerf.kt）：这一段="起飞→落定"，标签随每一帧
            // 一起落进 filesDir/anim/jank.log，并开一段异步 Trace 供 systrace 对照。
            // 用异步段而不是 beginSection：这里跨挂起点，线程不保证相同。
            val section = com.shiyin.music.perf.AnimPerf.beginTransition(target.flightKey)
            com.shiyin.music.perf.AnimPerf.tag(target.flightKey, "flight-enter")
            try {
                com.shiyin.music.ui.Flight.play(target.flightKey, exiting = false, scale = motionScale)
            } finally {
                com.shiyin.music.perf.AnimPerf.endTransition(target.flightKey, section)
                com.shiyin.music.perf.AnimPerf.clearTag()
            }
            // 交班前**多留一帧**：play() 在 t 到 1 的那一帧的帧回调里返回，而该帧的组合
            // 早已按 t≈0.9998 画完 —— 直接撤层的话，飞行体最后一帧的字号是 19.9999sp，
            // 终端串宽 514px，而真实标题是精确 20sp（538px），交接处凭空差 24px
            // （实测：同一子串 19.9/19.99/19.9999sp 量得 514，20.0sp 才是 538）。
            // 多等一帧让飞行体以**精确 t=1** 再画一帧，交接即逐像素对齐。
            androidx.compose.runtime.withFrameNanos { }
            // 同退出侧：撤飞行层与两端文字解隐合并成同一次状态写入，避免真机上错帧出空帧。
            vm.detailTextHiddenKey = null
            vm.detailArtistTextHiddenKey = null
            // 播放页入口的起点快照只用这一次进入；落地即清，防止后续别的入口误用。
            vm.pendingArtistNameSrc = null
            showTitleFlyer = false
            showArtistFlyer = false
            exitAnchorKey = null
            exitTitleAnchor = null
            detailSideTextHidden = false
            // H4：源层在**飞行结束后**才处理。压栈的源详情页到这一刻才从组合里撤掉；
            // 提前撤就是真机上那条"源页内容一帧内整体消失、随后只剩空页"。
            // 经 VM 命令写（单一写者），UI 不得直接赋值。
            vm.clearStackBelow()
        } else if (shown != null) {
            // 退出的相位/可见性已在组合期置好；退出时钟/退出文字在下面的退场流程里
            // 启动：那边要先等源页列表组合出来，两边必须同一帧起跑。
        }
    }

    // 源卡片两行字的隐藏跟随"飞行体真的在画"：终点锚点缺失时不能让源文字凭空消失
    // （否则标题行空一帧 = 浅色主题下的"闪白"）。进入/退出一视同仁。
    val flyKey = open?.flightKey ?: shown?.flightKey
    // 隐藏条件在下方与真实文字飞行体共用同一组判据。

    LaunchedEffect(open) {
        val d = Motion.FlightMs
        val target = open
        if (target != null) {
            if (promotedRef != null && promotedRef!!.flightKey == target.flightKey) {
                promotedRef = null
                shown = target
                phase = com.shiyin.music.ui.OverlayPhase.Idle
                vm.setDetailSurface(tab, true)
                vm.setFlightBusy(false)
                // 提升为前台**不重播进入动画**（否则整页再淡入一次），但配色是另一回事：
                // 退出方向已经把 colorProgress 动画到 0（歌手名变灰），这里不补回去就永远停在灰。
                // 用与进入同一条曲线补 0→1，就是"返回时名字颜色渐变回橙色"。
                launch { colorProgress.animateTo(1f, tween(d, easing = Motion.Standard)) }
                return@LaunchedEffect
            }
            if (vm.consumeDetailInstantClose(tab)) {
                shown = null
                phase = com.shiyin.music.ui.OverlayPhase.Idle
                vm.setDetailSurface(tab, false)
                vm.setFlightBusy(false)
                vm.detailArtistColorKey = null
                vm.setFlightKey(null)
                vm.detailArtistTextHiddenKey = null
                exitAnchorKey = null
                exitTitleAnchor = null
                detailSideTextHidden = false
                colorProgress.snapTo(0f)
                return@LaunchedEffect
            }
            shown = target
            phase = com.shiyin.music.ui.OverlayPhase.Entering
            artistExitStarted = false
            vm.detailCoverHiddenByPlayer = false
            // 进入飞行期间源页必须继续组合：共享元素的起点就在源页列表行里，
            // 提前把 detailSurface 置 true 会把整页换成空白 Box，起点同帧消失，
            // 封面只能瞬移到目标位（"音乐库没飞"）。落定后再占位（见下）。
            vm.detailSourceTab = target.sourceTab
            vm.setFlightBusy(true)
            // 颜色与几何**同一帧起跑**：压栈路径 Flight.play 要等终点锚点（H1，≤150ms）
            // 才播；颜色若从点击帧先跑，两端真实文字会先于飞行体变色（用户录屏
            // V1-4"变色速率错乱"）。等 Flight 开始推进的当帧再动。
            launch {
                androidx.compose.runtime.snapshotFlow {
                    com.shiyin.music.ui.Flight.key == target.flightKey &&
                        com.shiyin.music.ui.Flight.t > 0f
                }.first { it }
                colorProgress.animateTo(1f, tween(d, easing = Motion.Standard))
            }
            // 封面落地即允许返回；错开元素可继续入场，但不能再把返回锁到全部播完。
            launch {
                androidx.compose.runtime.snapshotFlow { com.shiyin.music.ui.Flight.t }
                    .first { it >= 1f }
                // 不切 Idle：未播完的错开元素保留当前值；返回时才切 Exiting。
                vm.setDetailSurface(tab, true)
                vm.setFlightBusy(false)
            }
            // 其余元素最后一个（可见项约到 index 8）开始 + 0.55d 后再解除锁。
            // try/finally：中途被取消（切页/关详情）也必须释放 busy，否则之后所有点击都会被静默拒绝。
            try {
                // 任务书 §1「时钟一致性」：原为 kotlinx.coroutines.delay —— 走真实时间，
                // 逐帧检测（冻结 mainClock）下永不前进 ⇒ detailBusy 恒 true ⇒ 之后所有
                // 关闭请求被 openDetailInternal 静默拒绝（实测：按返回没反应）。改按帧等。
                awaitMs(
                    ((d * Motion.EnterStaggerStartF +
                        8 * Motion.StaggerMs +
                        d * Motion.EnterStaggerDurF + 60f) * motionScale).toLong()
                )
                phase = com.shiyin.music.ui.OverlayPhase.Idle
                // 进入落定后才占位（避免源端在转场注册前被卸载）
                vm.setDetailSurface(tab, true)
            } finally {
                vm.setFlightBusy(false)
            }
        } else if (shown != null) {
            if (vm.consumeDetailInstantClose(tab)) {
                shown = null
                phase = com.shiyin.music.ui.OverlayPhase.Idle
                vm.setDetailSurface(tab, false)
                vm.setFlightBusy(false)
                vm.detailArtistColorKey = null
                vm.setFlightKey(null)
                vm.detailArtistTextHiddenKey = null
                exitAnchorKey = null
                exitTitleAnchor = null
                detailSideTextHidden = false
                colorProgress.snapTo(0f)
                return@LaunchedEffect
            }
            // 相位与时钟已在组合期归零（见上方同步退出块）。撤占位/等源页列表的两帧里，
            // 背景公式读的 t 必须是 0，否则退出背景会瞬间算成 alpha=0 整页闪没。
            phase = com.shiyin.music.ui.OverlayPhase.Exiting
            // 退出飞行同样需要源页在场（封面要飞回列表行）。先撤占位，并等一帧
            // 让音乐库页真正组合出列表行——否则目标和可见性在同一帧翻转，
            // 共享元素找不到目标，观感就是"内容淡出后封面瞬移回列表"。
            // 提升返回（歌手页→专辑退场）**不撤占位**：封面的落点卡片就在下面那份歌手页里，
            // 它一直在组合；撤占位只会让背后的音乐库整页重新组合（大列表，真机数百毫秒），
            // 而这一层退场根本用不到它。用户 2026-11-18："歌手名、按钮全都不显示，过 1s 才
            // 加载处理"——那 1s 里有一大半耗在这两帧等音乐库重新组合上。
            if (vm.detailSurfaceByTab[tab] == true && !vm.detailPromoteBehind) {
                vm.setDetailSurface(tab, false)
                androidx.compose.runtime.withFrameNanos { }
                androidx.compose.runtime.withFrameNanos { }
            }
            val exitingRef = shown!!
            // 源页列表已组合出来 —— 封面退出转场与文字退出在**这一帧**一起起跑。
            // 源锚点已按 flightKey 归档；宽度/高度为 0 = 该行已滚出视野
            // （dispose 时摘除归档），不拿陈旧锚点伪装飞行。
            //
            // 2026-12-10 定位（"名字乱飞/双影/抖动"的确凿根因）：下面三处重新武装
            // **绕过了 DetailFlightPolicy**。歌手页↔专辑策略是"只飞封面不飞名字"，
            // 组合期已按策略把 showTitleFlyer 置 false；但退场流程里源行锚点直到
            // 源页重新组合后才登记，这里只判"锚点到了没有"就把 showTitleFlyer 重新
            // 置 true ⇒ 飞行体（entering=false、带起点矩形）在整个退场过程中组合出来，
            // 而源行真实名字按策略保持可见 —— 同一串字被画两遍（FlyDebug 实测：
            // EXITFLAGS showTitleFlyer=false 之后 0.14s 起 TEXTFLYER entering=false
            // 连续组合十余帧）。策略必须与组合期同源，这里一并过闸。
            val fliesTitleExit = com.shiyin.music.ui.DetailFlightPolicy.fliesTitle(exitingRef.flightKey)
            if (fliesTitleExit && vm.titleAnchorOf(exitAnchorKey ?: vm.artistAnchorKey(exitingRef.flightKey)) != null &&
                tgtTitle?.let { it.width > 0f && it.height > 0f } == true
            ) showTitleFlyer = true
            if (fliesTitleExit && vm.artistAnchorOf(exitingRef.flightKey) != null &&
                tgtArtist?.let { it.width > 0f && it.height > 0f } == true
            ) showArtistFlyer = true
            // 歌手名退出：目标页（专辑页）在**这两帧等待期间**才重新组合出来，
            // 它的名字锚点此刻才登记。早一步判定会拿到 null ⇒ 整段不飞。
            if (fliesTitleExit) {
                artistNameOfFlightKey(exitingRef.flightKey)?.let { n ->
                    if (vm.artistNameAnchorExiting(n) != null) showTitleFlyer = true
                }
            }
            launch {
                // JankStats 取证：退出段同样打标签（进入/退出各自一条，便于对照）。
                val section = com.shiyin.music.perf.AnimPerf.beginTransition(exitingRef.flightKey)
                com.shiyin.music.perf.AnimPerf.tag(exitingRef.flightKey, "flight-exit")
                try {
                    com.shiyin.music.ui.Flight.play(exitingRef.flightKey, exiting = true, scale = motionScale)
                } finally {
                    com.shiyin.music.perf.AnimPerf.endTransition(exitingRef.flightKey, section)
                    com.shiyin.music.perf.AnimPerf.clearTag()
                }
                // 同上：多留一帧，让飞行体以精确 t=1（= 回到卡片终态）再画一帧才撤层。
                androidx.compose.runtime.withFrameNanos { }
                // 撤飞行层与"给卡片文字解隐"必须是**同一次状态写入**。
                // 解隐原先只靠 LaunchedEffect(showTitleFlyer,…) 观察标志变化后写 VM key：
                // 真机上这两笔会落到不同帧 ⇒ 出现一帧"飞行体已撤、卡片文字还隐着"的空帧，
                // 观感就是落地后卡片标题/歌手名闪一下（虚拟时钟逐帧推进时这笔同帧完成，录不出来）。
                vm.detailTextHiddenKey = null
                vm.detailArtistTextHiddenKey = null
                showTitleFlyer = false
                showArtistFlyer = false
                exitAnchorKey = null
                exitTitleAnchor = null
                // 落地完成：兜底判据从此不再把详情侧真实标题放出来（见 exitFlightDone 注释）。
                exitFlightDone = true
                // 这里**不能**清 tgtTitle/tgtArtist：退出时飞行体的起点锚就是详情标题的
                // 当前位置，而详情标题的 onGloballyPositioned 只在布局变化时才回调 —— 清掉
                // 之后它不会再补一次，退出前 3 帧 showTitleFlyer=true 却没有终点锚 ⇒ 标题行
                // 整段空白（实测帧 76–78 空白、帧 79 才回来）。下一次进入的开头会重新清+量。
            }
            artistExitStarted = exitingRef.type == com.shiyin.music.ui.DetailType.Artist
            // 播放页入口没有共享源：整层淡出（延迟 0.2d + 0.5d），不飞封面、
            // 不逐元素退场；也不等待不存在的 isTransitionActive。
            // 播放页入口没有共享源：整层淡出。歌手页返回虽然也是手写封面，
            // 但专辑要等封面飞回卡片后再移除，走正常退场时长。
            val noSourceCover = exitingRef.manualCover && !vm.detailPromoteBehind
            com.shiyin.music.ui.Diag.d("FlyDebug", "exit open=null shown=${exitingRef.flightKey} manual=${exitingRef.manualCover} noSource=$noSourceCover")
            vm.setFlightBusy(true)
            // 同进入侧：退出时钟也要先等源页列表组合出来（两帧）才起播，颜色同帧跟上。
            // 提升返回（歌手页→专辑页）**不要**把名字灰回去：专辑页的歌手名稳态就是
            // 强调色 a700，灰到 0 再补回 1 就是用户看到的"落地变灰、0.2s 后再渐变回橙"。
            // 名字在飞行期间已被隐藏（belowDetail 的 artistHidden），保持 1 端即可，
            // 提升时 animateTo(1) 自然变成空操作。
            if (!vm.detailPromoteBehind) {
                launch {
                    androidx.compose.runtime.snapshotFlow {
                        com.shiyin.music.ui.Flight.key == exitingRef.flightKey &&
                            com.shiyin.music.ui.Flight.t > 0f
                    }.first { it }
                    colorProgress.animateTo(0f, tween(d, easing = Motion.Standard))
                }
            }
            if (noSourceCover) {
                // 等整层 fader 真正到 0 再移除（fader 时长随系统动画缩放）。
                // 固定毫秒在 10x / 无障碍缩放下会在淡出中途把详情抽走。
                kotlinx.coroutines.withTimeoutOrNull(
                    (Motion.FlightMs * 2f * motionScale).toLong() + 200L
                ) {
                    androidx.compose.runtime.snapshotFlow { wholeExitAlpha }
                        .first { it <= 0.001f }
                }
            } else {
                awaitMs(((d + 80L) * motionScale).toLong())
                kotlinx.coroutines.withTimeoutOrNull((1500L * motionScale).toLong()) {
                    androidx.compose.runtime.snapshotFlow { sharedScope.isTransitionActive }
                        .first { !it }
                }
            }
            shown = null
            com.shiyin.music.ui.Diag.d("FlyDebug", "exit REMOVE shown=null wholeAlpha=$wholeExitAlpha")
            vm.detailCoverHiddenByPlayer = false
            phase = com.shiyin.music.ui.OverlayPhase.Idle
            vm.setDetailSurface(tab, false)
            vm.setFlightBusy(false)
            vm.detailArtistColorKey = null
            vm.setFlightKey(null)
            vm.detailArtistTextHiddenKey = null
            detailSideTextHidden = false
            // 详情栈底层：专辑退场完成后把歌手页提升为前台（同一份页面，不再播进入动画）。
            // 经 VM 命令写（单一写者），UI 不得直接赋值。
            val behind = vm.consumePromoteBehind()
            if (behind != null) {
                promotedRef = behind
                shown = behind
                phase = com.shiyin.music.ui.OverlayPhase.Idle
                vm.setDetail(tab, behind)
                vm.setDetailSurface(tab, true)
                vm.setFlightBusy(false)
                vm.setFlightKey(null)
                vm.detailArtistColorKey = behind.id
            }
        }
    }

    // M9/M10 注入层：残影 / 被夹回屏幕边缘的封面。
    // 必须放在 `shown == null` 的 early return **之前** —— M9 要证明的就是"退出结束后还有残留"。
    if (com.shiyin.music.ui.AnimProbe.enabled) {
        if (m9Frames > 0 && com.shiyin.music.ui.AnimProbe.has(com.shiyin.music.ui.AnimProbe.INJ_RESIDUAL)) {
            Box(Modifier.fillMaxSize().zIndex(100f)) {
                Box(
                    Modifier.align(Alignment.BottomEnd).padding(24.dp).size(120.dp)
                        .background(androidx.compose.ui.graphics.Color(com.shiyin.music.ui.AnimProbe.injectColor))
                )
            }
        }
        if (m10Frames > 0 && com.shiyin.music.ui.AnimProbe.has(com.shiyin.music.ui.AnimProbe.INJ_CLAMP_EDGE)) {
            Box(Modifier.fillMaxSize().zIndex(100f)) {
                Box(
                    Modifier.align(Alignment.TopCenter).size(120.dp)
                        .background(androidx.compose.ui.graphics.Color(com.shiyin.music.ui.AnimProbe.injectColor))
                )
            }
        }
    }

    val current = shown ?: return
    // 无起点退出时不要逐元素/scrim 各自退场，统一由 wholeExitAlpha 整层淡出。
    val noSourceExiting = open == null && current.manualCover && !vm.detailPromoteBehind
    // 详情栈返回（歌手页→专辑→返回）：源页要**原样留在屏幕上直到封面飞回卡片**，
    // 不能提前淡出成"整页淡出到歌手页"（用户 2026-11-12："我在下面点击的专辑，
    // 那就要改在退出后飞回原来的地方，而不是淡出到歌手页面"）。底层歌手页此刻
    // 已在组合（见 promoteTarget），奶油底必须保持不透明，否则两层会叠化。
    val promotingExit = open == null && vm.detailPromoteBehind
    val visualPhase = if (noSourceExiting || promotingExit)
        com.shiyin.music.ui.OverlayPhase.Idle else phase

    // ── 标题飞行的共享切分（必须与详情真实标题用同一份）──────────────────
    // 飞行体只画前缀，尾部件由详情端真实标题自己画（见 TextFlyState 的说明）。
    val albumTracks = if (current.type == com.shiyin.music.ui.DetailType.Album)
        vm.albumOrder(current.id) else emptyList()
    val titleText = when (current.type) {
        com.shiyin.music.ui.DetailType.Album -> albumTracks.firstOrNull()?.album.orEmpty()
        com.shiyin.music.ui.DetailType.Playlist ->
            vm.playlists.firstOrNull { it.id == current.id }?.name.orEmpty()
        com.shiyin.music.ui.DetailType.Artist -> current.id
        else -> ""
    }
    val artistText = if (current.type == com.shiyin.music.ui.DetailType.Album && albumTracks.isNotEmpty())
        vm.albumArtistLabel(albumTracks) else ""
    val flyerMeasurer = androidx.compose.ui.text.rememberTextMeasurer()
    val srcTitleAnchor = exitTitleAnchor
        ?: vm.titleAnchorOf(vm.artistAnchorKey(current.flightKey))
        ?: vm.titleAnchorOf(current.flightKey)
    // ── 歌手名飞行（2026-11-15 重做）────────────────────────────────────────
    // 专辑页 → 歌手页、播放页 → 歌手页共用。锚点按「实体+角色」登记，进入/退出是同一对
    // 锚点反向使用；两端都不在屏内 = 不飞（滚动出去的头部不参与）。
    val artistFlightName = when {
        current.type == com.shiyin.music.ui.DetailType.Artist &&
            current.flightKey.startsWith("album-artist-") ->
            current.flightKey.removePrefix("album-artist-")
        current.type == com.shiyin.music.ui.DetailType.Artist &&
            current.flightKey.startsWith("player-artist-") ->
            current.flightKey.removePrefix("player-artist-")
        // 2026-11-17：搜索/音乐库的歌手入口也走同一套名字飞行引擎。
        // 它们此前落到 TextFlyer（Figtree 手搓样式），而歌手页大字没有显式 fontFamily
        // （主题默认字体）——落地那一帧字族整块切换（用户报"M 中间尖不接地"）。
        current.type == com.shiyin.music.ui.DetailType.Artist &&
            current.flightKey.startsWith("search-top-artist-") ->
            current.flightKey.removePrefix("search-top-artist-")
        current.type == com.shiyin.music.ui.DetailType.Artist &&
            current.flightKey.startsWith("lib-") ->
            // lib- 飞行键是库条目 key（"lib-artist:<名字>"），剥完只剩条目 key，
            // 飞行体会把 "artist:未知艺术家" 整串画出来（用户报"飞行中显示变量"）。
            // 直接用实体 id——它就是真实歌手名。
            current.id
        else -> null
    }
    val artistFlightSrcRole = when {
        current.flightKey.startsWith("album-artist-") -> com.shiyin.music.ui.ArtistRole.Album
        current.flightKey.startsWith("player-artist-") -> com.shiyin.music.ui.ArtistRole.Player
        else -> null
    }
    val artistFlightCfg = androidx.compose.ui.platform.LocalConfiguration.current
    val artistFlightDensity = androidx.compose.ui.platform.LocalDensity.current
    val artistFlightScreenW = with(artistFlightDensity) { artistFlightCfg.screenWidthDp.dp.toPx() }
    val artistFlightScreenH = with(artistFlightDensity) { artistFlightCfg.screenHeightDp.dp.toPx() }
    fun anchorOnScreen(r: androidx.compose.ui.geometry.Rect?): Boolean =
        r != null && r.width > 0f && r.height > 0f &&
            r.bottom > 0f && r.top < artistFlightScreenH && r.right > 0f && r.left < artistFlightScreenW
    val artistNameSrcAnchor = if (artistFlightName != null) {
        val a = if (visualPhase == com.shiyin.music.ui.OverlayPhase.Exiting) {
            // 退出：只认当前可见页面上的同名锚点；播放页已收起 ⇒ 落到专辑页的名字上，
            // 两边都没有 ⇒ null（不飞，整层淡出）。
            vm.artistNameAnchorExiting(artistFlightName)
        } else {
            // 进入：优先本角色锚点；播放页入口回落到关闭前取走的快照。
            artistFlightSrcRole?.let { vm.artistNameAnchorEntering(artistFlightName, it) }
        }
        a?.takeIf { anchorOnScreen(it.rect) }
    } else null
    val artistNameDstAnchor = artistFlightName?.let {
        vm.artistNameAnchor(it, com.shiyin.music.ui.ArtistRole.Hero)
    }?.takeIf { anchorOnScreen(it.rect) }
    // 2026-11-17：搜索/音乐库入口没有「实体+角色」锚点，用两端真实文字节点的 TextAnchor
    // 现场合成一对 —— 样式（fontFamily/字重/颜色）全来自节点，交给同一个名字飞行引擎。
    fun synthArtistAnchor(
        a: com.shiyin.music.ui.TextAnchor?,
        fallbackColor: androidx.compose.ui.graphics.Color,
    ): com.shiyin.music.ui.ArtistNameAnchor? = a?.let {
        com.shiyin.music.ui.ArtistNameAnchor(
            rect = androidx.compose.ui.geometry.Rect(it.x, it.y, it.x + it.width, it.y + it.height),
            fontSizeSp = it.fontSizeSp,
            color = it.style?.color ?: fallbackColor,
            weight = it.style?.fontWeight ?: androidx.compose.ui.text.font.FontWeight.SemiBold,
            lineHeightSp = it.lineHeightSp,
            maxLines = it.maxLines,
            availWidthPx = it.availWidthPx,
            style = it.style,
        )
    }
    val artistNameSrcFinal = artistNameSrcAnchor ?: synthArtistAnchor(srcTitleAnchor, c.text)
    val artistNameDstFinal = artistNameDstAnchor ?: synthArtistAnchor(tgtTitle, c.text)
    val isArtistNameFlight = artistFlightName != null &&
        artistNameSrcFinal != null && anchorOnScreen(artistNameSrcFinal.rect) &&
        artistNameDstFinal != null && anchorOnScreen(artistNameDstFinal.rect)
    // 专辑页与播放页入口共用单层飞行体和已验收的叠页时序；无下层时由背景淡入接管。
    val newAlbumArtistFlight = current.flightKey.startsWith("album-artist-") ||
        current.flightKey.startsWith("player-artist-")
    // 2026-11-15（保留既有行为）：详情页封面滚出视野后退出，只飞封面；专辑名/歌手名
    // 起点已不在屏内 ⇒ 不飞（否则会从屏外某个陈旧矩形飞回来）。进入方向不受影响
    // （源就是刚点的卡片，必在屏内）。
    fun textAnchorRect(a: com.shiyin.music.ui.TextAnchor?): androidx.compose.ui.geometry.Rect? =
        a?.let { androidx.compose.ui.geometry.Rect(it.x, it.y, it.x + it.width, it.y + it.height) }
    val titleSrcOnScreen = anchorOnScreen(textAnchorRect(srcTitleAnchor))
    val artistSrcOnScreen = anchorOnScreen(textAnchorRect(vm.artistAnchorOf(current.flightKey)))
    // 详情封面已滚出视野时，退出**只飞封面**：专辑名/歌手名一律不飞（用户拍板，
    // 2026-11-15 保留既有行为）。没有封面的详情（歌手页）不受这条影响。
    val detailHasCover = current.type == com.shiyin.music.ui.DetailType.Album ||
        current.type == com.shiyin.music.ui.DetailType.Playlist
    val detailCoverOnScreen = !detailHasCover || tgtCover == null || anchorOnScreen(tgtCover)
    LaunchedEffect(
        showTitleFlyer, showArtistFlyer, tgtTitle, tgtArtist, flyKey,
        titleSrcOnScreen, detailCoverOnScreen, isArtistNameFlight, flyerEntering,
    ) {
        vm.detailTextHiddenKey =
            if (showTitleFlyer && tgtTitle?.let { it.width > 0f && it.height > 0f } == true &&
                (isArtistNameFlight || flyerEntering || (titleSrcOnScreen && detailCoverOnScreen))
            ) flyKey else null
        vm.detailArtistTextHiddenKey =
            if (showArtistFlyer && tgtArtist?.let { it.width > 0f && it.height > 0f } == true) flyKey else null
    }
    // （2026-11-19 掉帧优化删）tauNow / progress 不再在宿主组合期读 Flight：
    // 这些值每帧都在写，宿主的任何组合期读都会让整页详情内容跟着每帧重组。
    // 飞行体（ArtistNameFlyer / TextFlyer）在自己的作用域里读，宿主不再订阅。
    // 起点（卡片/列表行）宽度里**放得下多少字**：超出部分在起点根本看不见（卡片是单行
    // 省略号），因此那截（尾部）不由飞行体承担 —— 它是预览 HTML `splitFor` 的口径。
    val titlePrefixLen: Int = remember(flyerMeasurer, titleText, srcTitleAnchor) {
        srcTitleAnchor?.let {
            if (it.width > 0f && it.fontSizeSp > 0f) {
                flyerPrefixLen(
                    flyerMeasurer, titleText, it.fontSizeSp, it.width,
                    androidx.compose.ui.text.font.FontWeight.SemiBold,
                )
            } else titleText.length
        } ?: titleText.length
    }
    val titleTruncated = titlePrefixLen < titleText.length
    // 退出方向："尾部层/前缀透明"必须等飞行体**真的能画**。退出第 1–2 帧源行锚点还没登记
    // （源页刚组合出来），飞行体组合不出来；此时若已经把真实标题藏掉，标题行会整段空白
    // （实测帧 76–77 空白、帧 79 才回来）。进入方向不需要这条 —— 进入时终点本来就该是空的。
    val flyerReadyForHandoff = visualPhase != com.shiyin.music.ui.OverlayPhase.Exiting ||
        (showTitleFlyer && tgtTitle != null && srcTitleAnchor != null)
    // 尾部层（预览 `tfly`）：起点放不下的那截**从不参与飞行**，从第一帧就停在落点最终
    // 位置上，只做透明度 —— 进入 delay 0.4d、dur 0.5d 线性淡入；退出 0.35d 线性淡出。
    // 因为尾部不动，就不存在"等尾部对齐"的抽动；飞行体只需落到自己的前缀槽位上。
    val titleFlyState: com.shiyin.music.ui.TextFlyState? =
        // 只有**进入**用尾部层（尾部在终点按透明度浮现，缝隙收敛后才出现）。
        // 退出不用尾部层：卡片本来只显示"前缀+…"，尾部在退出的第一帧起就不参与，
        // 由飞行体单独把前缀（带省略号）飞回卡片 —— 落地与卡片逐像素一致。
        // 反过来做（尾部在退出时淡出）实测无解：gp 收口只剩 2 帧（"啪"一下），
        // 线性 0.35d 淡出则前缀扫过尾部时三行叠成一团（2026-11-13 实帧）。
        // 2026-11-15 残留收口：相位是**唯一**生死判据 —— Idle = 落定/取消/打断后，
        // 任何残留旗标（清理协程被竞态跳过）都不能再让尾部层生效。
        if (phase != com.shiyin.music.ui.OverlayPhase.Idle &&
            flyerEntering && titleTruncated && tgtTitle != null && detailSideTextHidden &&
            com.shiyin.music.ui.Flight.key == current.flightKey && flyerReadyForHandoff &&
            // 2026-11-15：歌手名飞行改由新引擎整段承载（双层字重交叉），不再有
            // "前缀飞行 + 尾部层"切分；这里必须关掉尾部层，否则同一串字被画两遍。
            !isArtistNameFlight
        ) {
            // 2026-11-14：按注释写的时序（delay 0.4d、dur 0.5d）执行，替换掉实测调出的
            // 0.93–0.99 —— 那版尾部只在最后 6% 的飞行里现身，其余全程只见前缀，用户
            // 看到"Dirty Moss 飞行中只剩 Dirty Mo"（V1-4：飞行子内容不可缩减或丢失）。
            // 2026-11-15：歌手页曾把尾部起点推到 0.78d —— 那是标题层（z=5）被封面飞行体
            // （z=7）盖住时的权宜；标题层提到 8.5 之后尾部本就在飞行中可见，0.78d 反而
            // 让整行字在最后一帧才补全（f36→f37 包围盒 +215px 跳变）。实测 f19 起飞行体
            // 已覆盖尾部落点（尾部区域像素 = 写真色），提前淡入不会"白字浮在奶油底上"，
            // 因此回到与退出方向一致的 0.4d/0.5d。
            // 2026-11-16 复发根因：尾部用**时间进度** sub(0.4f,0.5f)，前缀用**几何进度**
            // geometryP（缓动）。缓动让前缀前快后慢，尾部却按线性时间在 0.4d 就淡入，
            // 前缀还没落到终态位置 ⇒ 用户看到"前半与后半错位，随后才对齐"。
            // 修法：尾部淡入跟随**几何进度**（与前缀同一时钟）。起点定在 0.972 而不是
            // 0.90：实测长名入页时 dp 每 1% 约对应 3.5px，0.90 淡入尾部与前缀还差 35px
            // （LNHOME 尾缝红），必须等剩余行程 ≤10px 才让尾部可见。
            val gp = com.shiyin.music.ui.Flight.geometryP
            val tailAlpha = ((gp - 0.972f) / 0.028f).coerceIn(0f, 1f)
            if (com.shiyin.music.ui.AnimProbe.enabled) {
                com.shiyin.music.ui.AnimProbe.record(
                    "title:tail",
                    mapOf("alpha" to tailAlpha, "gp" to com.shiyin.music.ui.Flight.geometryP),
                )
            }
            // 2026-11-16 落地帧收口：gp 到 1 时把前缀的透明 span 撤掉，让真实标题回到
            // "整串一段"的排版。跨 span（[0,n) 透明 + [n,end) 着色）会拆 Android 的
            // shaping run，尾部整体相对前缀偏 1px（交接帧实测 dx=-1，尾部字形边缘差 213）。
            // 这一帧前缀由飞行体同一位置重复绘制（已实测与真实标题逐像素相同），
            // 因此撤 span 后与下一帧（tf=null）完全一致，落地即终点。
            val prefixLenForTitle = if (gp >= 1f) 0 else titlePrefixLen
            com.shiyin.music.ui.TextFlyState(
                prefixLen = prefixLenForTitle,
                tailAlpha = tailAlpha,
            )
        } else null
    // 退出方向："隐藏真实标题"必须等飞行体**真的能画**。退出第 1–2 帧源行锚点还没登记
    // （源页刚组合出来），飞行体组合不出来；此时若已经把真实标题藏掉，标题行会整段空白
    // （实测帧 76–77 空白、帧 79 才回来）。进入方向不需要这条 —— 进入时终点本来就该是空的。
    // 判据要与飞行体的**组合条件**完全一致（见下方统一飞行层：showTitleFlyer && tgtTitle &&
    // srcTitleAnchor），否则会出现"真实标题已藏、飞行体还没画"的一帧空洞（实测帧 78 头部 0 墨迹）。
    val titleFlyerComposable = showTitleFlyer && tgtTitle != null && srcTitleAnchor != null &&
        (flyerEntering || (titleSrcOnScreen && detailCoverOnScreen))
    // 退出相位里详情侧大字标题**一律**保持隐藏：不管 `detailSideTextHidden` 与
    // `shown = null`（撤层）是不是同一帧生效，都不能让它在源页之上露一次。
    // 实测（E1 首页→专辑 退出）：飞行末帧 93 → 帧 94 静止 → 帧 95 起详情标题整块回来，
    // 标题墨迹 286→2065px、包围盒 y865–881 隆到 y771–881，一直挂到帧 100 才消失（6 帧）。
    // 用户原话："落地后名字还会突发恶疾一样闪一下"。
    // 唯一的例外是退出**刚起步**那两帧（源行锚点还没登记、飞行体画不出）——那时要显示真实
    // 标题，否则标题行整段空白；`exitFlightDone` 把"还没起飞"与"已经落地"分开。
    // 有尾部层时**不能**整块隐藏详情文字：尾部要靠它画（前缀透明、尾部按 tailAlpha 淡入淡出）。
    // 没有尾部层（未截断，飞行体画全文）时，退出相位一律隐藏，免得落地后详情大字标题
    // 在源页之上滞留（实测 E1 帧 95–100 共 6 帧）。
    val titleHiddenNow = ((detailSideTextHidden ||
        visualPhase == com.shiyin.music.ui.OverlayPhase.Exiting) && titleFlyState == null) &&
        !(visualPhase == com.shiyin.music.ui.OverlayPhase.Exiting &&
            !titleFlyerComposable && !exitFlightDone)
    // 详情端**歌手名**的隐藏与标题尾部层**无关**：歌手名在详情端没有尾部层通道，只要存在
    // 歌手名飞行体，它就必须整体隐藏 —— 否则同一串文字被画两遍（飞行体 + 详情端真身），
    // 观感是字形叠加、变粗、横向错位、阴影叠加，进入与返回都会出现。
    // 2026-11-09 回归：把 titleHiddenNow 绑上"有尾部层就不隐藏"后，长标题（必然有尾部层）
    // 使 titleHiddenNow 恒 false，歌手名于是整段飞行都被画了两遍。此处按歌手名自己的
    // 判据独立计算，不再复用标题那条。
    val srcArtistAnchorForHide = vm.artistAnchorOf(current.flightKey)
    val artistHiddenNow = (detailSideTextHidden ||
        visualPhase == com.shiyin.music.ui.OverlayPhase.Exiting) &&
        !(visualPhase == com.shiyin.music.ui.OverlayPhase.Exiting &&
            !(showArtistFlyer && tgtArtist != null && srcArtistAnchorForHide != null) && !exitFlightDone)

    // ── 歌手名的尾部层通道（与标题同一套规格） ─────────────────────────────
    // 起点（卡片/列表行）那行的宽度里放得下几个字：超出的那截在起点根本看不见，
    // 因此不由飞行体承担 —— 与标题完全同一个口径（预览 splitFor）。
    val artistPrefixLen: Int = remember(flyerMeasurer, artistText, srcArtistAnchorForHide) {
        srcArtistAnchorForHide?.let {
            if (it.width > 0f && it.fontSizeSp > 0f) {
                flyerPrefixLen(
                    flyerMeasurer, artistText, it.fontSizeSp, it.width,
                    androidx.compose.ui.text.font.FontWeight.Medium,
                )
            } else artistText.length
        } ?: artistText.length
    }
    val artistTruncated = artistPrefixLen < artistText.length
    // 时序与标题逐字一致：进入 delay 0.4d / dur 0.5d 线性淡入；退出 0.35d 线性淡出。
    // 尾部全程停在落点最终位置上，只做透明度 —— 所以不存在"等尾部对齐"的抽动。
    val artistFlyState: com.shiyin.music.ui.TextFlyState? =
        // 与标题同一条规则（见 titleFlyState 上方注释）：尾部层只在进入时启用。
        if (phase != com.shiyin.music.ui.OverlayPhase.Idle &&
            flyerEntering && artistTruncated && tgtArtist != null && detailSideTextHidden &&
            com.shiyin.music.ui.Flight.key == current.flightKey &&
            (visualPhase != com.shiyin.music.ui.OverlayPhase.Exiting ||
                (showArtistFlyer && tgtArtist != null && srcArtistAnchorForHide != null))
        ) {
            com.shiyin.music.ui.TextFlyState(
                // 与标题尾部同一条规则：跟随**几何进度**（与前缀同一时钟），
                // 不用时间进度 sub() —— 否则缓动让前缀前快后慢，尾部提前淡入、错位。
                // 0.972 起淡入：等剩余行程 ≤10px，避免可见的双影接缝。
                prefixLen = artistPrefixLen,
                tailAlpha = ((com.shiyin.music.ui.Flight.geometryP - 0.972f) / 0.028f).coerceIn(0f, 1f),
            )
        } else null

    // ── 统一飞行层（列表入口）：封面不再等 sharedElement 注册，点击帧即起飞 ──
    // 位图取详情页同一份（专辑 = 首曲封面），保证飞行体与落点像素一致。
    val flyCoverTrack = when (current.type) {
        com.shiyin.music.ui.DetailType.Album ->
            current.coverTrackId?.let { vm.trackById(it) } ?: vm.albumOrder(current.id).firstOrNull()
        else -> null
    }
    val flyArtState = if (flyCoverTrack != null) {
        com.shiyin.music.ui.components.rememberAlbumArtState(
            flyCoverTrack, com.shiyin.music.ui.components.ArtCache.AlbumCoverDp,
        )
    } else null
    val flyArt = flyArtState?.art
    // 2026-11-16（真机反馈）：无封面专辑**没有位图可飞** ⇒ flyTiles 为空 ⇒ 整段转场
    // 封面不飞（进入时详情封面还被隐藏，只剩文字在动），退场时详情大占位封面留在屏上
    // 慢慢淡出，用户看到"残留/鬼影"。这里把"确认没有封面"也当作一种封面内容：
    // 飞行体按同一套生成封面（纯色底 + 专辑首字，0.36 比例）绘制，两端照常隐藏。
    val flyNoArt = flyCoverTrack != null && flyArt == null && flyArtState?.resolved == true &&
        // 2026-12-07 取证注入：在没有真实无封面专辑的设备上复现占位飞行。
        !com.shiyin.music.ui.AnimProbe.has(com.shiyin.music.ui.AnimProbe.INJ_NO_COVER_SAMPLE) &&
        !com.shiyin.music.ui.AnimProbe.has(com.shiyin.music.ui.AnimProbe.INJ_PLACEHOLDER_HEIGHT)
    val flyPlaceholder: Pair<androidx.compose.ui.graphics.Color, androidx.compose.ui.graphics.Color>? =
        if (current.type == com.shiyin.music.ui.DetailType.Album && flyNoArt && flyCoverTrack != null) {
            com.shiyin.music.ui.components.coverPalette(flyCoverTrack.paletteIndex)
        } else null
    val flyPlaceholderLetter = flyCoverTrack?.initial.orEmpty()
    // 歌手写真：与详情页用**同一个 URL、同一个尺寸**取图（详情页是 360dp），
    // 这样 `rememberCandidateArt` 的首帧同步内存命中与详情页一致 —— 飞行第一帧就有位图，
    // 不会出现"只有名字在飞、写真不动"。URL 由 vm.artistImage 给（夹具/override 已写过）。
    val flyArtistArt = if (current.type == com.shiyin.music.ui.DetailType.Artist) {
        com.shiyin.music.ui.components.rememberCandidateArt(
            vm.artistImage(current.id).ifBlank { null }, 360.dp,
        )
    } else null
    // 默认封面与静态页共用同一规则；自定义/手选封面不被排序覆盖。
    val flyPlTracks = if (current.type == com.shiyin.music.ui.DetailType.Playlist) {
        remember(current.id, vm.playlistTracks[current.id]) {
            com.shiyin.music.data.PlaylistOrderRules.coverTracks(vm.playlistTrackList(current.id))
        }
    } else emptyList()
    val flyCoverPx = with(androidx.compose.ui.platform.LocalDensity.current) { 320.dp.roundToPx() }
    val flyTileDp = with(androidx.compose.ui.platform.LocalDensity.current) {
        com.shiyin.music.data.PlaylistOrderRules.decodePx(flyCoverPx).toDp()
    }
    val flyA0 = flyPlTracks.getOrNull(0)?.let { com.shiyin.music.ui.components.rememberAlbumArt(it, flyTileDp) }
    val flyA1 = flyPlTracks.getOrNull(1)?.let { com.shiyin.music.ui.components.rememberAlbumArt(it, flyTileDp) }
    val flyA2 = flyPlTracks.getOrNull(2)?.let { com.shiyin.music.ui.components.rememberAlbumArt(it, flyTileDp) }
    val flyA3 = flyPlTracks.getOrNull(3)?.let { com.shiyin.music.ui.components.rememberAlbumArt(it, flyTileDp) }
    // 与 PlaylistCover 同一规则：设过「封面专辑」就只用那一张，没设才按默认规则。
    val flyPlChosen = remember(current.id, vm.playlists, vm.playlistTracks[current.id]) {
        val pl = vm.playlists.firstOrNull { it.id == current.id }
        pl?.coverAlbumId?.let { aid ->
            vm.playlistTrackList(current.id).firstOrNull { it.albumId == aid }
        }
    }
    val flyChosenArt = flyPlChosen?.let { com.shiyin.music.ui.components.rememberAlbumArt(it, flyTileDp) }
    // 与 PlaylistCover 同样的优先级：自定义封面 > 手选封面专辑 > 拼图。
    val flyPlUri = remember(current.id, vm.playlists) {
        vm.playlists.firstOrNull { it.id == current.id }?.coverUri?.takeIf { it.isNotBlank() }
    }
    val flyUriArt = if (flyPlUri != null) {
        com.shiyin.music.ui.components.rememberCandidateArt(flyPlUri, 320.dp)
    } else null
    val FULL = androidx.compose.ui.geometry.Rect(0f, 0f, 1f, 1f)
    val flyTiles: List<Pair<androidx.compose.ui.graphics.ImageBitmap, androidx.compose.ui.geometry.Rect>> =
        when (current.type) {
            com.shiyin.music.ui.DetailType.Album ->
                flyArt?.let { listOf(it to FULL) } ?: emptyList()
            com.shiyin.music.ui.DetailType.Playlist -> {
                if (flyUriArt != null) {
                    listOf(flyUriArt to FULL)
                } else if (flyChosenArt != null) {
                    listOf(flyChosenArt to FULL)
                } else {
                    val slots = when (flyPlTracks.size) {
                        1 -> listOf(FULL)
                        2 -> listOf(
                            androidx.compose.ui.geometry.Rect(0f, 0f, 1f, .5f),
                            androidx.compose.ui.geometry.Rect(0f, .5f, 1f, 1f),
                        )
                        3 -> listOf(
                            androidx.compose.ui.geometry.Rect(0f, 0f, .5f, .5f),
                            androidx.compose.ui.geometry.Rect(.5f, 0f, 1f, .5f),
                            androidx.compose.ui.geometry.Rect(0f, .5f, 1f, 1f),
                        )
                        else -> listOf(
                            androidx.compose.ui.geometry.Rect(0f, 0f, .5f, .5f),
                            androidx.compose.ui.geometry.Rect(.5f, 0f, 1f, .5f),
                            androidx.compose.ui.geometry.Rect(0f, .5f, .5f, 1f),
                            androidx.compose.ui.geometry.Rect(.5f, .5f, 1f, 1f),
                        )
                    }
                    // 未解码的封面只留空，不能把后面的封面顺位提前：槽位始终属于曲目，
                    // 与静态 CoverArtMosaic 一样由曲目数决定，而不是由已就绪位图数决定。
                    listOf(flyA0, flyA1, flyA2, flyA3).mapIndexedNotNull { i, art ->
                        art?.let { it to slots[i] }
                    }
                }
            }
            com.shiyin.music.ui.DetailType.Artist ->
                flyArtistArt?.let { listOf(it to FULL) } ?: emptyList()
            else -> emptyList()
        }
    // 「我的喜欢」的封面是一张**固定位图**（res/drawable-nodpi/cover_favorites.png），
    // 静态封面与这里的飞行体画的是同一个 drawable —— 飞行最后一帧与落地后第一帧同图，
    // 落地不跳变。（2026-11-09 之前这里是 heartBrush 渐变 + 白色矢量心现画，与静态侧的
    // 绘制不是同一份，飞行落地时必然跳一下。）
    val favVectorArt =
        current.type == com.shiyin.music.ui.DetailType.Playlist && current.id == "p3"
    val favPainter = androidx.compose.ui.res.painterResource(
        com.shiyin.music.R.drawable.cover_favorites,
    )
    // pageActive：只有前台那一页的宿主可以画飞行层。每页都常驻一个宿主，
    // 两个宿主各画一份就会在卡片位置留一个静态副本（实测 E4 退出 112×112 残影）。
    val flyArmed = pageActive && flySrc != null && flyDst != null &&
        com.shiyin.music.ui.Flight.key == current.flightKey &&
        // 读 running（布尔镜像）而不是 Flight.t：后者每帧都在写，组合期读会让整个
        // 宿主（含整页内容）每帧重组 —— 歌手名飞行掉帧的头号来源。
        com.shiyin.music.ui.Flight.running
    val flyHiding = flyArmed && (flyTiles.isNotEmpty() || favVectorArt || flyPlaceholder != null)
    // 飞行层接管时两端静态封面都藏起来：源卡片看 detailCoverHiddenKey，详情页看 coverHidden。
    androidx.compose.runtime.SideEffect {
        vm.setCoverHiddenByFlyer(if (flyHiding) current.flightKey else null)
    }
    // SideEffect 只在成功组合后执行；退出落定与详情栈弹出同帧时，宿主直接移出组合，
    // "写回 null"那次永远没机会跑 ⇒ 源行封面 alpha 恒 0（用户实测：退出落地后封面/
    // 写真有概率消失，专辑、歌手两个入口同通道）。谁藏的谁还：移出组合时兜底归还。
    androidx.compose.runtime.DisposableEffect(current.flightKey) {
        onDispose {
            if (vm.detailCoverHiddenKey == current.flightKey) vm.setCoverHiddenByFlyer(null)
        }
    }
    // 详情封面的最终隐藏条件：飞行**一武装**就藏（不等 flyTiles 就绪）。
    // 等 flyTiles 会晚一帧，那一帧里终点已经有整张详情封面 ⇒ 点击帧同色块两块（实测 E1 帧 0：
    // 480×480 终点封面 + 212×212 卡片封面）。源卡片那一侧仍按 flyHiding（要等飞行体能画了
    // 再藏，否则卡片位置会先空一帧）。
    //
    // 2026-11-14（用户复测"闪白"）：**退出方向**不能沿用这条 —— 退出第一帧源页列表
    // 还没重组出来、飞行体画不出来，此时把详情大封面藏掉，整屏就只剩奶油底（实测
    // 退出触发帧 coverAlpha=0、全屏奶油占比 +0.20、亮度 +25.9）＝用户看到的闪白。
    // 退出改为：飞行体真在画（flyHiding）才藏；落地后（t≥1）继续藏到覆盖层移除 ——
    // 不藏的话 t=1 那一帧大封面会在终点复现，观感是"飞回去之后又弹回来一下"
    // （实测退出末段 111–116 帧）。无源退出（播放页入口）仍整层淡出，不适用本条。
    val detailCoverHiddenNow =
        if (visualPhase == com.shiyin.music.ui.OverlayPhase.Exiting && !noSourceExiting) {
            // 没武装封面飞行（本层没有起点矩形）时不要落地藏 —— 那会在大封面原位突然
            // 消失一下；整页淡出已足够交代。
            flyHiding || (flySrc != null && !com.shiyin.music.ui.Flight.running)
        } else {
            flyArmed
        }
    if (com.shiyin.music.ui.AnimProbe.enabled) {
        com.shiyin.music.ui.AnimProbe.record(
            "flight:state",
            mapOf(
                "src" to (if (flySrc != null) 1f else 0f),
                "dst" to (if (flyDst != null) 1f else 0f),
                "art" to (if (flyTiles.isNotEmpty()) 1f else 0f),
                "ph" to (if (flyPlaceholder != null) 1f else 0f),
                "key" to (if (com.shiyin.music.ui.Flight.key == current.flightKey) 1f else 0f),
                "rev" to (if (com.shiyin.music.ui.Flight.reverse) 1f else 0f),
                "sl" to (flySrc?.left ?: -1f), "st" to (flySrc?.top ?: -1f),
                "sr" to (flySrc?.right ?: -1f), "sb" to (flySrc?.bottom ?: -1f),
                "dl" to (flyDst?.left ?: -1f), "dt" to (flyDst?.top ?: -1f),
                "dr" to (flyDst?.right ?: -1f), "db" to (flyDst?.bottom ?: -1f),
                // 诊断：退出第 1 帧标题整段空白时，到底卡在哪一个前置条件上。
                "tt" to (if (tgtTitle != null) 1f else 0f),
                "sa" to (if (vm.titleAnchorOf(current.flightKey) != null) 1f else 0f),
                "sf" to (if (showTitleFlyer) 1f else 0f),
                "h2" to (if (detailSideTextHidden) 1f else 0f),
                // 诊断：首页入口点击帧出现"两块同色封面"时，卡在哪一个前置条件上。
                "fa" to (if (flyArmed) 1f else 0f),
                "ch" to (if (detailCoverHiddenNow) 1f else 0f),
                "pa" to (if (pageActive) 1f else 0f),
                "t1" to com.shiyin.music.ui.Flight.t,
            ),
        )
    }
    // 背景淡入淡出同样由统一时钟求值（预览：进入前 0.5d 线性；退出延迟 0.25d、0.75d 线性）。
    // 在 graphicsLayer 块内求值，逐帧只失效绘制层，不触发整页重组。
    fun scrimNow(): Float {
        // 详情→详情的**压栈**转场不用奶油底"淡入遮罩"：源页本身就是另一个不透明
        // 详情页，改由**目标层自己带着奶油底整体淡入**盖住源页（见内容层 alpha 与
        // background）。此前用一层独立奶油 scrim 全屏盖上去、目标内容 45% 后才淡入，
        // 中间会出现一段"整屏纯奶油、什么都没有"的空窗 —— 用户在两段录屏里都把它
        // 报成"闪白"（2026-11-14 逐帧实测：奶油占比单帧 +0.26 硬跳）。
        if (vm.detailStackBelow != null) return 0f
        // 详情栈返回（promote）：同理，源页内容整页淡出、直接露出底层详情页，
        // 不再经过奶油遮罩。
        if (promotingExit) return 0f
        return when (visualPhase) {
        com.shiyin.music.ui.OverlayPhase.Entering -> com.shiyin.music.ui.Flight.sub(
            0f,
            if (vm.detailFastScrim) Motion.ArtistEnterBgDurF else Motion.EnterBgDurF,
        )
        com.shiyin.music.ui.OverlayPhase.Exiting -> {
            // M8 注入：背景第 0 帧就开始淡（应被 A4 的背景时序抓到）。
            val delayF = if (com.shiyin.music.ui.AnimProbe.has(
                    com.shiyin.music.ui.AnimProbe.INJ_BG_EARLY,
                )
            ) 0f else Motion.ExitBgDelayF
            1f - com.shiyin.music.ui.Flight.sub(delayF, Motion.ExitBgDurF)
        }
        else -> 1f
        }
    }
    /**
     * 歌手写真底部压暗的强度（0..1）。**唯一真源**：
     *  · 详情页写真 —— 作为 `ArtistOverlaySpec.scrimAlpha`；
     *  · 统一飞行 Canvas —— 有封面飞行时写真由飞行体绘制，它必须画同一支渐变，
     *    否则飞行期间底部没有压暗、落地帧才第一次出现（2026-11-15 用户复测）。
     *
     * 两处读同一个 `Flight` 状态，所以同帧同值；终态（落地/静止）恒为 1。
     */
    fun heroScrimNow(): Float = when (visualPhase) {
        com.shiyin.music.ui.OverlayPhase.Entering -> com.shiyin.music.ui.Flight.sub(
            0f,
            if (vm.detailFastScrim) Motion.ArtistEnterBgDurF else Motion.EnterBgDurF,
        )
        com.shiyin.music.ui.OverlayPhase.Exiting ->
            1f - com.shiyin.music.ui.Flight.sub(Motion.ExitBgDelayF, Motion.ExitBgDurF)
        else -> 1f
    }

    Box(
        Modifier.fillMaxSize().onGloballyPositioned {
            val p = it.positionInWindow()
            val loc = IntArray(2)
            rootView.getLocationOnScreen(loc)
            hostOriginScreen = androidx.compose.ui.geometry.Offset(
                loc[0] + p.x, loc[1] + p.y,
            )
            val rb = it.boundsInRoot()
            hostOriginRoot = androidx.compose.ui.geometry.Offset(rb.left, rb.top)
        }
    ) {
        // ── 详情层栈的下一层（源详情页）────────────────────────────────────
        // 通用：**任意详情都能当"下面那层"**，不再是"只有歌手页能当底层"的特判。
        // 这一层在转场全程保持组合、保持不透明、不参与飞行（phase=Idle、不接 onBack、
        // pageActive=false 免得它自己画飞行层），飞行结束后由进入流程清掉
        // （H4：目标层叠在源层之上，飞行结束后才处理源层）。
        //
        // 取值顺序：detailStackBelow（新的压栈源层）优先，为 null 时回落到 detailBehind
        // —— E11/E13 那条"歌手页当底层"的老路径仍走 detailBehind，行为与改动前逐帧一致，
        // 这样本轮能"只用 E12 验证"，不会顺手改到别的入口。
        //
        // 2026-11-10 补：**提升返回**时目标层也要现在就组合出来。此前它要等退场结束才
        // 提升，而退场期间页面已经淡出 ⇒ 中间 2–3 帧露出来的是 tab 页
        // （用户报："过渡有乱切到其他页面的情况"，实测音乐库列表）。
        // 2026-11-19 掉帧优化：逐帧 alpha 用稳定 λ（spec 里传 λ 而非 Float）。
        // 宿主组合期不读统一时钟 ⇒ 下层面/返回键不随转场每帧重组。
        val belowContentAlphaFn = androidx.compose.runtime.remember(newAlbumArtistFlight) {
            {
                if (newAlbumArtistFlight && vm.detailStackBelow != null)
                    1f - com.shiyin.music.ui.Flight.sub(0f, 0.25f)
                else 1f
            }
        }
        // 返回交接两键不是交叉淡入淡出：目标按钮必须立即可见，旧按钮在首个有效帧让位。
        val belowBackAlphaFn = androidx.compose.runtime.remember(newAlbumArtistFlight, promotingExit) {
            {
                if (promotingExit) 1f
                else if (newAlbumArtistFlight && vm.detailStackBelow != null)
                    1f - com.shiyin.music.ui.Flight.sub(0f, 0.25f)
                else 1f
            }
        }
        val promotingBackAlphaFn = androidx.compose.runtime.remember(promotingExit) {
            { if (promotingExit) 1f - com.shiyin.music.ui.Flight.sub(0f, 0.18f) else 1f }
        }
        val artistBackAlphaFn = androidx.compose.runtime.remember(open == null) {
            { if (open == null) 0f else 1f }
        }
        // 写真压暗同样逐帧在变：λ 交给页面在绘制期求值（否则歌手页每帧随参数重组）。
        val heroScrimFn = androidx.compose.runtime.remember(visualPhase, vm.detailFastScrim) {
            { heroScrimNow() }
        }
        val promoteTarget = if (open == null && vm.detailPromoteBehind) vm.detailBehind else null
        val belowDetail = vm.detailStackBelow ?: promoteTarget
        if (belowDetail != null && (vm.detailStackBelow != null || promoteTarget != null)) {
            // 压栈路径：任意类型都渲染。
            // 这一层自己必须有不透明底色：详情页内容本身没有背景（奶油底是 host 的 scrim），
            // 而退出方向 scrim 会淡到 0 ⇒ 不加这一笔，退场那几帧底下就是 tab 页
            // （实测：专辑页文字与音乐库列表叠在一起）。
            Box(Modifier.fillMaxSize().background(c.bg)) {
                when (belowDetail.type) {
                    com.shiyin.music.ui.DetailType.Album -> com.shiyin.music.ui.screens.AlbumDetail(
                        vm,
                        belowDetail.id,
                        sharedScope,
                        animScope = null,
                        overlay = com.shiyin.music.ui.AlbumOverlaySpec(
                            coverKey = com.shiyin.music.ui.homeCoverKey(belowDetail.flightKey),
                            visible = true,
                            phase = com.shiyin.music.ui.OverlayPhase.Idle,
                            titleHidden = false,
                            // 2026-11-15：歌手名飞行只透明**正在飞的那一位**，不再整行隐藏。
                            // 整行隐藏时多创作者专辑的其他名字会一直缺席、落地同帧弹出
                            // （逐帧实测 B 的墨迹 0→1423px 单帧跳变 = 用户说的"闪一下"）。
                            artistHidden = false,
                            // 提升返回（歌手页→专辑页）：飞行体带着名字飞回来，专辑页上
                            // 那一位的字符区间置透明，避免"静态名 + 飞行字"重影；
                            // 同页其他创作者名字全程保持原样。进入方向同样只透明那一位，
                            // 但要等飞行层画出第一帧（先画后藏，避免空一帧）。
                            artistMaskName = if (
                                current.type == com.shiyin.music.ui.DetailType.Artist &&
                                isArtistNameFlight &&
                                com.shiyin.music.ui.Flight.key == current.flightKey &&
                                // 飞行层画最后一帧（t=1 的终态字）时，真身仍保持透明 —— 否则
                                // 落地帧"飞行字 + 真身"同帧双画（实测墨量 1.11×，一闪）。
                                (com.shiyin.music.ui.Flight.running ||
                                    (showTitleFlyer && phase != com.shiyin.music.ui.OverlayPhase.Idle)) &&
                                (promoteTarget != null ||
                                    (vm.detailStackBelow != null &&
                                        // 3b：飞行体组合出来的**同一帧**就隐藏起点文字 ——
                                        // 它在 p=0 用源端真样式画在源矩形上，与起点逐像素重合，
                                        // 不会出现空一帧。旧路径仍等飞行体首帧画完再藏。
                                        ((newAlbumArtistFlight &&
                                            phase != com.shiyin.music.ui.OverlayPhase.Idle &&
                                            showTitleFlyer) ||
                                            artistNameFlyerDrawnKey == current.flightKey)))
                            ) artistFlightName else null,
                            coverTrackId = belowDetail.coverTrackId,
                            pageActive = false,
                            controlsVisible = true,
                            // 3b（专辑→歌手）：专辑页上除飞行体外的全部元素（大标题、
                            // 播放键、曲目、封面）在前 25% 淡完 —— 早于歌手页写真开始
                            // 淡入（15%），任何一帧都不会"大标题 + 写真"同时 >30%。
                            // 其余入口（含提升返回）保持 1f。
                            // 2026-11-19：逐帧值改走 contentAlphaFn（绘制期求值），
                            // 不再每帧在宿主组合期读时钟、把整页专辑重组合。
                            contentAlphaFn = belowContentAlphaFn,
                            // 进入歌手页时旧返回键随源页前 25% 让位；提升返回时立刻以完整透明度露出。
                            backAlphaFn = belowBackAlphaFn,
                            // 这一层"本来就在下面"，要么被目标页盖着、要么正被露出来：
                            // 第一帧就必须不透明原尺寸，不能播 appear 淡入（否则透出 tab 页）。
                            instantAppear = true,
                            onTitleAnchor = {},
                            onArtistAnchor = {},
                            onBack = {},
                        ),
                    )
                    com.shiyin.music.ui.DetailType.Playlist ->
                        com.shiyin.music.ui.screens.PlaylistDetail(
                            vm,
                            belowDetail.id,
                            sharedScope,
                            animScope = null,
                            overlay = com.shiyin.music.ui.PlaylistOverlaySpec(
                                coverKey = com.shiyin.music.ui.homeCoverKey(belowDetail.flightKey),
                                visible = true,
                                phase = com.shiyin.music.ui.OverlayPhase.Idle,
                                titleHidden = false,
                                pageActive = false,
                                onTitleAnchor = {},
                                onBack = {},
                            ),
                        )
                    com.shiyin.music.ui.DetailType.Artist ->
                        com.shiyin.music.ui.screens.ArtistDetail(
                            vm,
                            belowDetail.id,
                            sharedScope,
                            // 底层那份 = 被专辑页压在下面的歌手页：按快照回到点击时那一眼
                            restoreSnapshot = true,
                            overlay = com.shiyin.music.ui.ArtistOverlaySpec(
                                heroKey = com.shiyin.music.ui.homeCoverKey(belowDetail.flightKey),
                                visible = true,
                                phase = com.shiyin.music.ui.OverlayPhase.Idle,
                                titleHidden = false,
                                startWidthPx = belowDetail.startWidthPx,
                                startRadiusDp = belowDetail.startRadiusDp,
                                contentAlpha = 1f,
                                // 提升返回（歌手页→专辑退场）期间必须把控件组合出来：专辑页
                                // 0.55d（275ms）就淡完了，之后到翻页那一下之间露出的就是这一层
                                // ——pageActive=false 时歌手名/操作栏/返回键全都不存在，
                                // 用户 2026-11-18 截图"刚落地时歌手名、按钮全都不显示"。
                                // 翻页时新实例按同一份滚动快照渲染（restoreScroll=true），
                                // 内容接得上。压栈路径（detailStackBelow）仍是 false。
                                pageActive = promoteTarget != null,
                                hoist = false,
                                onTitleAnchor = {},
                                onBack = {},
                            ),
                        )
                }
            }
        } else if (belowDetail != null &&
            belowDetail.type == com.shiyin.music.ui.DetailType.Artist
        ) {
            // 老路径（E11/E13 的歌手页底层）：与改动前完全一致，未并入上面的通用分支。
            com.shiyin.music.ui.screens.ArtistDetail(
                vm,
                belowDetail.id,
                sharedScope,
                restoreSnapshot = true,
                overlay = com.shiyin.music.ui.ArtistOverlaySpec(
                    heroKey = com.shiyin.music.ui.homeCoverKey(belowDetail.flightKey),
                    visible = true,
                    phase = com.shiyin.music.ui.OverlayPhase.Idle,
                    titleHidden = false,
                    startWidthPx = belowDetail.startWidthPx,
                    startRadiusDp = belowDetail.startRadiusDp,
                    contentAlpha = 1f,
                    pageActive = pageActive,
                    hoist = false,
                    onTitleAnchor = {},
                    onBack = {},
                ),
            )
        }
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    alpha = scrimNow() * (if (noSourceExiting) wholeExitAlpha else 1f)
                    // A4 背景时序探针：记录**实际驱动绘制**的背景不透明度。
                    if (com.shiyin.music.ui.AnimProbe.enabled) {
                        com.shiyin.music.ui.AnimProbe.record(
                            "overlay:scrim",
                            mapOf("alpha" to alpha, "phase" to visualPhase.ordinal.toFloat()),
                        )
                    }
                }
                .background(c.bg)
        )
        // 页面自身的不透明底色：压栈进入/提升退出时，**这一层**跟着页面一起淡入淡出，
        // 且必须压在下层详情之上、内容之下。此前底色由独立的奶油 scrim 承担，scrim
        // 一旦不参与（压栈/提升），专辑页的透明区域就会直接透出下层歌手页的写真
        // （实测退出 f=8 奶油占比单帧 −0.235）——这正是用户报的"闪白"。
        // 2026-11-19 掉帧优化：页面整页 alpha 改在 graphicsLayer 块内求值。
        // 组合期读 Flight 会让宿主（含整页详情）每帧重组 —— 这正是歌手名飞行
        // 掉帧的主因。绘制期读只失效这一层，页面内容不参与重组。
        fun pageAlphaCalc(): Float = when {
            // 3b（专辑→歌手）：歌手页写真/背景在 15%~60% 之间淡入（旧路径 0~65%）。
            // 与下层专辑内容"25% 前淡完"配合，交叠窗口内两页都接近不可见。
            vm.detailStackBelow != null ->
                if (newAlbumArtistFlight) com.shiyin.music.ui.Flight.sub(0.15f, 0.45f)
                else com.shiyin.music.ui.Flight.sub(0f, 0.65f)
            promotingExit -> 1f - com.shiyin.music.ui.Flight.sub(0f, 0.55f)
            current.flightKey.startsWith("player-artist-") && open != null ->
                com.shiyin.music.ui.Flight.sub(0f, Motion.ArtistEnterBgDurF)
            else -> 1f
        }
        if (com.shiyin.music.ui.AnimProbe.enabled) {
            // 3b 证据：两页交叠窗口的真实 alpha（专辑内容 / 歌手页整页）。
            com.shiyin.music.ui.AnimProbe.record(
                "3b:pages",
                mapOf(
                    "albumA" to if (vm.detailStackBelow != null && newAlbumArtistFlight)
                        1f - com.shiyin.music.ui.Flight.sub(0f, 0.25f) else 1f,
                    "artistA" to pageAlphaCalc(),
                    "p" to com.shiyin.music.ui.Flight.geometryP,
                    "t" to com.shiyin.music.ui.Flight.t,
                ),
            )
        }
        if (com.shiyin.music.ui.AnimProbe.enabled) {
            com.shiyin.music.ui.AnimProbe.record(
                "host:state",
                mapOf(
                    "phase" to phase.ordinal.toFloat(),
                    "shown" to (if (shown != null) 1f else 0f),
                    "surface" to (if (vm.detailSurfaceByTab[tab] == true) 1f else 0f),
                    "pageA" to pageAlphaCalc(),
                    "scrim" to scrimNow(),
                    "t" to com.shiyin.music.ui.Flight.t,
                ),
            )
        }
        // 载体奶油底**只服务压栈/提升**这两条"两页叠着"的路径；普通入口的奶油底
        // 由下方 scrim 从 0 淡入承担。若这里无条件画满，点击帧整屏会被瞬间铺成奶油
        // （实测：首页入口点击帧亮度 +17.2、播放页入口 +19.3）——那正是用户报的闪白。
        Box(
            Modifier.fillMaxSize()
                .graphicsLayer {
                    alpha = if (vm.detailStackBelow != null || promotingExit) pageAlphaCalc() else 0f
                }
                .background(c.bg)
        )
        Box(
            Modifier
                .fillMaxSize()
                // v1.5.x：状态栏留白不再包在 host 外层 —— 专辑/歌单把它放进
                // LazyColumn 的 contentPadding，滚动时留白随内容滚走，封面可以
                // 像播放页一样滚到状态栏下沿，不会被一条硬边界切掉。
                // 歌手写真本来就是 y=0 铺到状态栏下。
                .then(
                    // 飞行期间拦截所有指针事件：连点卡片不能穿透到详情里的曲目行/播放键。
                    if (vm.detailBusy) Modifier.pointerInput(vm.detailBusy) {
                        awaitPointerEventScope {
                            while (true) {
                                awaitPointerEvent(PointerEventPass.Initial)
                                    .changes.forEach { it.consume() }
                            }
                        }
                    } else Modifier
                )
                // 页面内容的淡入淡出**只作用于页面**（见下面的内层 Box）；飞行体常显。
        ) {
            // 2026-11-12（参考 GIF「歌手页打开、退出对应专辑页动画」）：
            // ① 压栈进入：源页先被奶油底盖住、目标页在后半段淡入 —— 任何一帧都只有一页；
            // ② 详情栈返回：源页内容先整页淡出（只剩飞行封面），底层页随 scrim 让出。
            // 飞行层（封面）不在这个 alpha 里：它从第一帧就画，页面内容后到。
            Box(
                Modifier.fillMaxSize().graphicsLayer {
                    alpha = pageAlphaCalc()
                    if (com.shiyin.music.ui.AnimProbe.enabled) {
                        com.shiyin.music.ui.AnimProbe.record(
                            "page:alpha",
                            mapOf(
                                "a" to alpha,
                                "stack" to (if (vm.detailStackBelow != null) 1f else 0f),
                                "prom" to (if (promotingExit) 1f else 0f),
                            ),
                        )
                    }
                }
            ) {
            when (current.type) {
                com.shiyin.music.ui.DetailType.Album -> com.shiyin.music.ui.screens.AlbumDetail(
                    vm,
                    current.id,
                    sharedScope,
                    animScope = null,
                    overlay = com.shiyin.music.ui.AlbumOverlaySpec(
                        coverKey = com.shiyin.music.ui.homeCoverKey(current.flightKey),
                        visible = open?.flightKey == current.flightKey,
                        phase = visualPhase,
                        noSourceExit = noSourceExiting,
                        pageActive = pageActive,
                        titleHidden = titleHiddenNow,
                        titleFly = titleFlyState,
                        // 音乐库入口歌手名不飞：不要跟着标题一起隐藏，
                        // 否则要等标题飞完才出现（用户实测"渲染很慢/卡卡的"）。
                        // 飞的话用**歌手名自己的**判据（见 artistHiddenNow），不要复用标题那条。
                        artistHidden = artistHiddenNow && current.artistFlies,
                        artistFly = artistFlyState,
                        artistFlies = current.artistFlies,
                        coverTrackId = current.coverTrackId,
                        // 手写飞行未落定前从第一帧就隐藏详情封面（避免进入闪一帧）；
                        // 落定引用相同才显示。播放页反向飞回时用独立 flag 隐藏。
                        // 用 flightKey 比较（而不是引用身份）：同一详情被重新包一层
                        // DetailRef 时引用会变，曾经导致封面永久隐藏。
                        coverHidden = (current.manualCover &&
                            manualLandedRef?.flightKey != current.flightKey) ||
                            vm.detailCoverHiddenByPlayer ||
                            detailCoverHiddenNow,
                        scrolling = vm.detailScrolling,
                        contentAlpha = if (noSourceExiting) wholeExitAlpha else 1f,
                        // 提升返回（歌手页 → 专辑 → 返回）：phase 被强制成 Idle，
                        // Staggered 不跑，返回键只能由这个 alpha 驱动（0.18d，与普通退出同口径）。
                        // 否则它会满不透明地停在被露出来的歌手页上直到页面撤掉。
                        backAlphaFn = promotingBackAlphaFn,
                        onCoverAnchor = { rect ->
                            // 2026-12-07 报障：只有"正在被打开的那一页"才能把自己的封面矩形
                            // 写成飞行落点。退场（open==null，含歌手页→专辑的提升返回）时
                            // 页面仍在组合、锚点照常回调，写进来就会把**别的页**的矩形
                            // （实测是歌手页写真 0,0,720,640）当成专辑封面落点 → 飞行层把
                            // 封面画成偏大且纵向拉伸的矩形。落点只认进入方向。
                            if (open != null) {
                                tgtCover = rect
                                // 只在详情仍在前台时更新落点：退出过程中详情页会重排/滚动，
                                // 用它当落点会让飞行体在起飞帧跳到错误位置（E4 实测跳 323px）。
                                val o = hostOriginScreen ?: androidx.compose.ui.geometry.Offset.Zero
                                flyDst = androidx.compose.ui.geometry.Rect(
                                    rect.left - o.x, rect.top - o.y, rect.right - o.x, rect.bottom - o.y,
                                )
                            }
                        },
                        onTitleAnchor = { tgtTitle = it },
                        onArtistAnchor = { tgtArtist = it },
                        onBack = { vm.requestCloseDetail() },
                    ),
                )
                com.shiyin.music.ui.DetailType.Playlist -> com.shiyin.music.ui.screens.PlaylistDetail(
                    vm,
                    current.id,
                    sharedScope,
                    animScope = null,
                    overlay = com.shiyin.music.ui.PlaylistOverlaySpec(
                        coverKey = com.shiyin.music.ui.homeCoverKey(current.flightKey),
                        visible = open?.flightKey == current.flightKey,
                        phase = phase,
                        titleHidden = titleHiddenNow,
                        titleFly = titleFlyState,
                        scrolling = vm.detailScrolling,
                        coverHidden = detailCoverHiddenNow,
                        onCoverAnchor = { rect ->
                            if (open != null) {
                                tgtCover = rect
                                val o = hostOriginScreen ?: androidx.compose.ui.geometry.Offset.Zero
                                flyDst = androidx.compose.ui.geometry.Rect(
                                    rect.left - o.x, rect.top - o.y, rect.right - o.x, rect.bottom - o.y,
                                )
                            }
                        },
                        pageActive = pageActive,
                        onTitleAnchor = { tgtTitle = it },
                        onBack = { vm.requestCloseDetail() },
                    ),
                )
                com.shiyin.music.ui.DetailType.Artist -> com.shiyin.music.ui.screens.ArtistDetail(
                    vm,
                    current.id,
                    sharedScope,
                    // 返回升位（歌手页→专辑→返回）：这份页面是**重新成为当前页**，不是新开，
                    // 必须按离开时的快照恢复滚动（引用自带的 restoreScroll 由返回路径打标）。
                    // 新开入口（goArtistOf/goAlbumArtistOf/库内歌手行）引用不带标，仍从顶部开始。
                    restoreSnapshot = current.restoreScroll,
                    overlay = com.shiyin.music.ui.ArtistOverlaySpec(
                        heroKey = com.shiyin.music.ui.homeCoverKey(current.flightKey),
                        visible = open?.flightKey == current.flightKey,
                        // 退出时不再逐元素快淡：整页 alpha 淡出，写真继续飞回。
                        phase = if (phase == com.shiyin.music.ui.OverlayPhase.Exiting)
                            com.shiyin.music.ui.OverlayPhase.Idle else phase,
                        titleHidden = detailSideTextHidden ||
                            vm.detailTextHiddenKey == current.flightKey,
                        startWidthPx = current.startWidthPx,
                        startRadiusDp = current.startRadiusDp,
                        contentAlpha = if (open == null) artistExitAlpha else 1f,
                        // 返回键不跟整页 0.9d 走：它在共享 overlay 里，下一层页面已经露出
                        // 之后还会浮在上面（用户 2026-11-18）。0.18d = 与专辑页同一条已验收口径。
                        backAlphaFn = artistBackAlphaFn,
                        pageActive = pageActive,
                        // 播放页/歌词本开着时，本页控制层（返回键/大字/操作栏）不能留在共享
                        // overlay 里——共享 overlay 在播放页之上，会把歌手页的按钮钉在
                        // 播放页和歌词本上（真机反馈：一堆按钮元素叠在一起）。
                        hoist = !vm.playerOpen,
                        // 播放页入口：手写飞行落定前隐藏写真，落定后显示。
                        // 列表入口（音乐库/歌手页卡片）走统一飞行层：一武装就藏写真，
                        // 与专辑封面同一条判据，避免起点/终点同时可见。
                        // 2026-12-09 任务 B：目标页静态封面只在**手写飞行层真的起跑后**才隐藏。
                        // 旧实现从点击帧就藏（manualCover && 未落地），而手动层要等位图/目标锚点
                        // 才武装 —— 中间那段专辑页只剩奶油底，用户看到"一进过渡就闪一下米白"。
                        coverHidden = (current.manualCover && manualActive &&
                            manualLandedRef?.flightKey != current.flightKey) ||
                            detailCoverHiddenNow,
                        // 歌手名飞行的尾部通道：与专辑/歌单标题同一套（V1-4）。
                        titleFly = if (current.type == com.shiyin.music.ui.DetailType.Artist)
                            titleFlyState else null,
                        // 写真底部压暗：与奶油底 scrim **同一个表达式、同一个时钟**
                        // （AppRoot.kt 的 scrimNow()）。页面自己用 Animatable 算会晚起跑，
                        // 且退出相位在这里被当作 Idle ⇒ 压暗瞬间跳到满值。
                        //
                        // 2026-11-15：抽成 heroScrimNow() —— 手写飞行 Canvas 也必须画同一支
                        // 渐变（否则有封面飞行时，飞行期间写真底部是纯亮色、落地帧渐变才第一
                        // 次出现，用户报"落地后一帧才完成"）。两处必须同源、同帧。
                        scrimAlphaFn = heroScrimFn,
                        onCoverAnchor = { rect ->
                            // 同专辑页：退场时（含歌手页提升返回）本页仍会回调锚点，
                            // 不能把它写成飞行落点，否则会把歌手写真矩形当成封面落点。
                            if (open != null) {
                                tgtCover = rect
                                // 只在详情仍在前台时更新落点：退出过程中详情页会重排/滚动，
                                // 用它当落点会让飞行体在起飞帧跳到错误位置（E4 实测跳 323px）。
                                val o = hostOriginScreen ?: androidx.compose.ui.geometry.Offset.Zero
                                flyDst = androidx.compose.ui.geometry.Rect(
                                    rect.left - o.x, rect.top - o.y, rect.right - o.x, rect.bottom - o.y,
                                )
                            }
                        },
                        onTitleAnchor = { tgtTitle = it },
                        onBack = { vm.requestCloseDetail() },
                    ),
                )
                else -> Unit
            }
            }
        }
        // P1：播放页跨窗口封面飞行层（唯一飞行来源；详情封面此时隐藏）。
        val srcRect = vm.playerCoverRectScreen
        // 前向入口是播放页：宿主在 sheet 之下，不必重复绘制（播放页层用共享状态画）。
        // 反向路径也由共享层全程负责（2026-12-10：共享层改挂根级、生命周期只跟
        // flight.active，sheet 关闭不再把它带走）——宿主与共享层各持一只
        // animateFloatAsState、起跑差一帧，同画就是用户看到的「两张封面重叠、
        // 时小时大」。sharedActive 期间宿主不画；提升返回（artistReturnFlight）
        // 不武装共享层，仍由宿主负责。
        val sharedActive = playerCoverFlight?.active == true
        val forwardToPlayer = current.manualCover && open != null
        val drawManual = manualActive && !forwardToPlayer && !sharedActive
        val manualTrack = vm.playerCoverTrackId?.let { vm.trackById(it) }
            ?: shown?.coverTrackId?.let { vm.trackById(it) }
        val manualPalette = manualTrack?.let { com.shiyin.music.ui.components.coverPalette(it.paletteIndex) }
        val manualPlan = playerCoverFlightPlan(
            hasBitmap = manualBmp != null,
            hasCoverTrack = manualTrack != null,
            hasSourceRect = srcRect != null,
            hasTargetRect = tgtCover != null,
        )
        if (drawManual && manualPlan.canFly && srcRect != null && tgtCover != null) {
            val bmp = manualBmp
            val manualPlaceholder = manualPalette
            val manualLetter = manualTrack?.initial.orEmpty()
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
                                        "palette" to (manualTrack?.paletteIndex?.toFloat() ?: -1f),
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
                                        val bar = if (c.isDark)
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
        // 独立文字飞行层：在封面飞行层（z=7）之上（歌手名 z=8）、返回键（z=10）之下。
        // 探针：飞行层的"应画/实画"与相位 —— 落地后（Idle）仍在画 = 残留缺陷的直接证据。
        if (com.shiyin.music.ui.AnimProbe.enabled) {
            com.shiyin.music.ui.AnimProbe.record(
                "host:titleFlyer",
                mapOf(
                    "draw" to (if (phase != com.shiyin.music.ui.OverlayPhase.Idle &&
                        showTitleFlyer && tgtTitle != null && srcTitleAnchor != null) 1f else 0f),
                    "sf" to (if (showTitleFlyer) 1f else 0f),
                    "ph" to phase.ordinal.toFloat(),
                    "t" to com.shiyin.music.ui.Flight.t,
                    "keyMatch" to (if (com.shiyin.music.ui.Flight.key == current.flightKey) 1f else 0f),
                ),
            )
        }
        // 2026-11-15 残留收口：Idle 一律不画 —— 落地/取消/打断后即使 showTitleFlyer
        // 被竞态滞留，这里也画不出来（真机缺陷：专辑页残留小号专辑名黑字）。
        if (phase != com.shiyin.music.ui.OverlayPhase.Idle &&
            showTitleFlyer && isArtistNameFlight
        ) {
            // 歌手名：新引擎（ScaleToBounds 思路）—— 排版一次，只做位移/缩放/透明度，
            // 细体→粗体按同一 p 交叉、颜色随 p 插值；进入与退出共用同一对「实体+角色」锚点。
            val flyerLayer = with(sharedScope) {
                Modifier.renderInSharedTransitionScopeOverlay(
                    zIndexInOverlay = 8f,
                    renderInOverlay = { pageActive },
                )
            }
            Box(flyerLayer) {
                com.shiyin.music.ui.ArtistNameFlyer(
                    src = artistNameSrcFinal!!,
                    dst = artistNameDstFinal!!,
                    text = artistFlightName ?: "",
                    origin = hostOriginRoot,
                    onFirstDraw = { artistNameFlyerDrawnKey = current.flightKey },
                    // 3b：只有「专辑页→歌手页」走单层（其余入口仍是两层字重交叉）。
                    singleLayer = newAlbumArtistFlight,
                )
            }
        } else if (phase != com.shiyin.music.ui.OverlayPhase.Idle &&
            showTitleFlyer && tgtTitle != null && srcTitleAnchor != null &&
            !isArtistNameFlight && (flyerEntering || (titleSrcOnScreen && detailCoverOnScreen))
        ) {
            val isArtist = current.type == com.shiyin.music.ui.DetailType.Artist
            // 歌手页的歌曲列表/按钮被提到了共享 overlay（z=2）；文字飞行层若留在
            // 普通层会被它们盖住（用户看到“只有图片在动”）。
            // z=8：必须在封面飞行层（z=7）**之上** —— 歌手名的落点在写真左下角，
            // 全程与写真矩形重叠，低于 7 会被写真盖住（用户实测 2026-11-13；
            // HTML 预览里文字飞行体也是后创建、压在封面飞行体之上）。返回键 z=10 仍最顶。
            val flyerLayer = if (isArtist)
                with(sharedScope) {
                    Modifier.renderInSharedTransitionScopeOverlay(
                        zIndexInOverlay = 8f,
                        renderInOverlay = { pageActive },
                    )
                }
            else Modifier
            Box(flyerLayer) {
                TextFlyer(
                    label = "title",
                    src = srcTitleAnchor,
                    tgt = tgtTitle!!,
                    text = titleText,
                    // 歌手名的**另一端颜色**必须与那一端真实文字一致，否则落地会闪一下：
                    // 专辑页头部那颗是强调色（详情打开态），播放页那颗是次要灰。
                    // 之前一律用 c.text（黑）⇒ 退出时"白 → 黑 → 落地变橙"（用户实测）。
                    srcColor = when {
                        !isArtist -> c.text
                        current.flightKey.startsWith("album-artist-") -> c.a700
                        current.flightKey.startsWith("player-artist-") &&
                            com.shiyin.music.ui.Flight.reverse -> c.a700
                        else -> c.n600
                    },
                    // 歌手名落点是写真左下角的白色大字（§4.3/§5.2），颜色要连续渐变到白。
                    tgtColor = if (isArtist) androidx.compose.ui.graphics.Color.White else c.text,
                    weight = androidx.compose.ui.text.font.FontWeight.SemiBold,
                    origin = hostOriginRoot,
                    entering = flyerEntering,
                    prefixLen = titlePrefixLen,
                    // 与两端真实文字同字重：首页专辑卡是 Bold；源端真实样式
                    // 尚未登记前才回退到旧默认，不能一律按 SemiBold 测量。
                    sourceWeight = srcTitleAnchor.style?.fontWeight
                        ?: androidx.compose.ui.text.font.FontWeight.SemiBold,
                )
            }
        }
        val srcArtistAnchor = vm.artistAnchorOf(current.flightKey)
        if (phase != com.shiyin.music.ui.OverlayPhase.Idle &&
            showArtistFlyer && tgtArtist != null && srcArtistAnchor != null &&
            (flyerEntering || (artistSrcOnScreen && detailCoverOnScreen))
        ) {
            Box {
                TextFlyer(
                    label = "artist",
                    src = srcArtistAnchor,
                    tgt = tgtArtist!!,
                    text = artistText,
                    srcColor = c.n600,
                    tgtColor = c.a700,
                    weight = androidx.compose.ui.text.font.FontWeight.Medium,
                    origin = hostOriginRoot,
                    entering = flyerEntering,
                    // 与标题同一套预览口径：飞行体只画"起点放得下的那截"。超出的尾部
                    // 交给详情端歌手名自己画（artistFly 通道：前缀透明 + 尾部按 tailAlpha
                    // 淡入淡出），于是长歌手名不再等落地才卡一下变 `…`。
                    prefixLen = artistPrefixLen,
                    // 退出落地帧画在卡片歌手名上：用源端真实样式（Medium 11sp），
                    // 否则落地那一帧字重从 Medium 跳到 SemiBold 回退值，撤层时抖一下。
                    sourceWeight = srcArtistAnchor.style?.fontWeight
                        ?: androidx.compose.ui.text.font.FontWeight.SemiBold,
                )
            }
        }
        // 2026-12-09 D②：名字-only 飞行 —— 同歌手页已折叠在顶部时，从播放页点名字
        // 只让名字从播放页位置飞到顶部居中，不进入 Entering 相位、不重播整页、
        // 不动歌曲列表/折叠状态。独立于统一 Flight 引擎，避免牵连其他元素。
        val nameOnly = vm.nameOnlyFlight
        var nameOnlyP by androidx.compose.runtime.remember { androidx.compose.runtime.mutableFloatStateOf(1f) }
        androidx.compose.runtime.LaunchedEffect(nameOnly?.tick) {
            val req = nameOnly ?: return@LaunchedEffect
            nameOnlyP = 0f
            val totalMs = (Motion.FlightMs * motionScale).coerceAtLeast(1f)
            var startNs = -1L
            while (nameOnlyP < 1f) {
                val now = androidx.compose.runtime.withFrameNanos { it }
                if (startNs < 0) startNs = now
                nameOnlyP = ((now - startNs) / 1_000_000f / totalMs).coerceIn(0f, 1f)
            }
            androidx.compose.runtime.withFrameNanos { }
            vm.nameOnlyFlight = null
        }
        if (nameOnly != null) {
            val q = Motion.Standard.transform(nameOnlyP)
            val s = nameOnly.src
            val d = nameOnly.dst
            val left = s.rect.left + (d.rect.left - s.rect.left) * q - hostOriginRoot.x
            val top = s.rect.top + (d.rect.top - s.rect.top) * q - hostOriginRoot.y
            val fs = s.fontSizeSp + (d.fontSizeSp - s.fontSizeSp) * q
            val col = androidx.compose.ui.graphics.lerp(s.color, d.color, q)
            Box(
                Modifier
                    .offset { androidx.compose.ui.unit.IntOffset(left.roundToInt(), top.roundToInt()) }
                    .zIndex(9f),
            ) {
                androidx.compose.material3.Text(
                    nameOnly.text,
                    style = com.shiyin.music.ui.components.body(
                        fs,
                        androidx.compose.ui.text.font.FontWeight.SemiBold,
                        col,
                    ).copy(fontFamily = d.style?.fontFamily ?: s.style?.fontFamily),
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
    }
}

/**
 * 一次算出「卡片上看得见几个字」（前缀长度）：飞行体画这些字，其余交给详情真实标题。
 *
 * 规格 = 预览的 splitFor：对字符数二分，取最大的 n 使 `full[0,n) + "…"` 在**卡片样式**
 * 下单行排得下（softWrap=false，避免二分过程中换行导致宽度非单调）。整段没截断时返回
 * 全文长度 —— 此时不需要尾部层，也不需要省略号。
 */
private fun flyerPrefixLen(
    measurer: androidx.compose.ui.text.TextMeasurer,
    text: String,
    cardFontSizeSp: Float,
    cardWidthPx: Float,
    weight: androidx.compose.ui.text.font.FontWeight,
): Int {
    if (text.isEmpty()) return 0
    val w = cardWidthPx.roundToInt().coerceAtLeast(1)
    val style = com.shiyin.music.ui.components.body(cardFontSizeSp, weight, androidx.compose.ui.graphics.Color.Black)
    val full = measurer.measure(
        text = androidx.compose.ui.text.AnnotatedString(text),
        style = style,
        overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
        softWrap = true,
        maxLines = 1,
        constraints = androidx.compose.ui.unit.Constraints(maxWidth = w),
    )
    if (!full.hasVisualOverflow && !full.isLineEllipsized(0)) return text.length
    var lo = 1
    var hi = text.length
    while (lo < hi) {
        val mid = (lo + hi + 1) / 2
        val px = measurer.measure(
            androidx.compose.ui.text.AnnotatedString(text.substring(0, mid) + "…"),
            style = style,
            softWrap = false,
            maxLines = 1,
        ).size.width
        if (px <= w) lo = mid else hi = mid - 1
    }
    return lo
}

/**
 * 诊断用：把第一段的文字在给定字号下量一遍。定位"宽度不随字号线性变化"的悬崖。
 * 只在探针打开时被调用（release 不跑）。
 */
private fun sweepW(
    segs: List<FlyerSeg>,
    measurer: androidx.compose.ui.text.TextMeasurer,
    weight: androidx.compose.ui.text.font.FontWeight,
    color: androidx.compose.ui.graphics.Color,
    sizeSp: Float,
): Float = if (segs.isEmpty()) -1f else measurer.measure(
    androidx.compose.ui.text.AnnotatedString(segs[0].text),
    style = com.shiyin.music.ui.components.body(sizeSp, weight, color)
        .copy(lineHeight = (sizeSp * 1.15f).sp),
    softWrap = false,
    maxLines = 1,
).size.width.toFloat()

/** 文字飞行的一段：前缀在**终端布局**里落在某一行（一段 = 一行）。 */
private data class FlyerSeg(
    val line: Int,
    val text: String,
    /** 终端布局里该行的行首 x（px，相对文字块左上角）。 */
    val lineLeft: Float,
    /** 终端布局里该行的 top（px，相对文字块左上角）。 */
    val lineTop: Float,
    /** 该段文字在**起始字号**下排在卡片单行里的宽度（px）——起点侧的 x 偏移用。 */
    val widthAtStart: Float,
)

/** 一帧里某一段的绘制位置。 */
private data class FlyerPaint(
    val x: Float,
    val y: Float,
    val seg: FlyerSeg,
    val ellipsis: Boolean = false,
)

/**
 * 文字飞行（长名零跳变版）。
 *
 * 规格来源：预览源码 splitFor / lineSegs / tfly。要点：
 *  1. 终态**一次测量**：详情页真实样式 + 真实可用宽度 + maxLines，得到每行起止字符、
 *     行位置、行高；飞行期间不再重排（只按段渲染）。
 *  2. **只有前缀由本飞行体画**。前缀长度 [prefixLen] 由宿主一次算好，并同时交给详情端
 *     真实标题（见 [com.shiyin.music.ui.TextFlyState]）—— 两端必须用同一份切分结果。
 *     此前飞行体自己画一份"尾部"，与真实标题是两次独立排版，实测终端位置差 20px
 *     （第一行尾部与真实标题错开整整一个字），交接那帧必跳。
 *  3. 前缀按终态换行切段；字号/行高/颜色按进度用**真实 sp** 插值（无 graphicsLayer 缩放）。
 *     位置 = 锚点 + (行内偏移 em) × 当前字号：行首偏移在起点侧是"该段在卡片字号下的
 *     宽度 / f1"、终点侧是"终端行首 / f2"，因此 p=1 时**逐字落在真实标题的行首**。
 *  4. 省略号在头 0.35 程内消失（退出末 0.35 程渐显）。
 *  5. 落地交接：飞完与真实文字同帧切换，且两端字重一致（见调用点）。
 */
@Composable
private fun TextFlyer(
    label: String,
    src: com.shiyin.music.ui.TextAnchor,
    tgt: com.shiyin.music.ui.TextAnchor,
    text: String,
    srcColor: androidx.compose.ui.graphics.Color,
    tgtColor: androidx.compose.ui.graphics.Color,
    weight: androidx.compose.ui.text.font.FontWeight,
    origin: androidx.compose.ui.geometry.Offset,
    entering: Boolean,
    /** 由飞行体承载的前缀字符数；其余字符由详情端真实标题画（尾部层）。 */
    prefixLen: Int,
    sourceWeight: androidx.compose.ui.text.font.FontWeight =
        androidx.compose.ui.text.font.FontWeight.SemiBold,
) {
    // 与 ArtistNameFlyer 同一条纪律：统一时钟在**飞行体自己的作用域**里读，
    // 宿主在组合期不再订阅 Flight，每帧只有这个小组合重组。
    val progress: Float = com.shiyin.music.ui.Flight.geometryP
    /** 线性时间进度（0..1，与方向无关的"已走过比例"），省略号/尾部时序用它。 */
    val tau: Float = com.shiyin.music.ui.Flight.t.coerceIn(0f, 1f)
    if (tgt.width <= 0f || text.isEmpty()) return
    val p = progress.coerceIn(0f, 1f)
    val density = LocalDensity.current
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    val inj = com.shiyin.music.ui.AnimProbe.injection
    // M11：终态字号偏小 8%。
    val termFontSizeSp = tgt.fontSizeSp * if (com.shiyin.music.ui.AnimProbe.has(
            com.shiyin.music.ui.AnimProbe.INJ_TERMINAL_FONT_SMALL,
        )) 0.92f else 1f
    val termLineHeightSp = tgt.lineHeightSp

    // ── 1. 终态一次测量（绝不逐帧重排）──────────────────────────────────
    val termStyle = com.shiyin.music.ui.components.body(termFontSizeSp, weight, tgtColor)
        .let { if (termLineHeightSp != null) it.copy(lineHeight = termLineHeightSp.sp) else it }
    val termWidthPx = tgt.availWidthPx.roundToInt().coerceAtLeast(1)
    val term = remember(measurer, text, termFontSizeSp, weight, termWidthPx, tgt.maxLines, termLineHeightSp) {
        measurer.measure(
            text = androidx.compose.ui.text.AnnotatedString(text),
            style = termStyle,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            softWrap = true,
            maxLines = tgt.maxLines,
            constraints = androidx.compose.ui.unit.Constraints(maxWidth = termWidthPx),
        )
    }
    // ── 2. 卡片真实样式（起点侧偏移的度量样式）──────────────────────────
    val cardStyle = com.shiyin.music.ui.components.body(src.fontSizeSp, sourceWeight, srcColor)

    // ── 3. 前缀按终态真实换行切段（**只有前缀**由飞行体画，尾部留在终点淡入）──────
    // 预览 HTML 的模型：起点宽度放不下的那截（尾部）从不参与飞行，从第一帧就停在落点
    // 最终位置上，只做透明度变化；因此不存在"等尾部对齐"这一步，也就没有落地前的抽动。
    val n = prefixLen.coerceIn(0, text.length)
    val truncated = n < text.length
    val segs = remember(term, text, n, weight, src.fontSizeSp, srcColor, sourceWeight, cardStyle) {
        val out = ArrayList<FlyerSeg>()
        if (n > 0) {
            for (k in 0 until term.lineCount) {
                val ls = term.getLineStart(k)
                val le = term.getLineEnd(k, visibleEnd = true)
                if (le <= ls) continue
                val pe = minOf(le, n)
                if (pe <= ls) continue
                // 起点侧偏移：本行第一个字之前的所有字，在卡片字号下排成单行有多宽。
                val wStart = if (ls == 0) 0f else measurer.measure(
                    androidx.compose.ui.text.AnnotatedString(text.substring(0, ls)),
                    style = cardStyle, softWrap = false, maxLines = 1,
                ).size.width.toFloat()
                out += FlyerSeg(
                    line = k,
                    text = text.substring(ls, pe),
                    lineLeft = term.getLineLeft(k),
                    lineTop = term.getLineTop(k).toFloat(),
                    widthAtStart = wStart,
                )
            }
        }
        out
    }

    // ── 4. 逐帧插值（真实 sp，无缩放）──────────────────────────────────
    val srcLineHeightSp = if (termLineHeightSp != null)
        termLineHeightSp / tgt.fontSizeSp * src.fontSizeSp else 0f
    var fontSizeNow = src.fontSizeSp + (termFontSizeSp - src.fontSizeSp) * p
    var lineHeightNow = if (termLineHeightSp != null)
        srcLineHeightSp + (termLineHeightSp - srcLineHeightSp) * p else null
    // （2026-11-09 删）这里原有一段"尾部可见窗口内把字号强制跳到终态值"的补丁：
    // 前缀由飞行体画、尾部由详情端真实标题画，渲染器在终态字号处有非线性台阶，
    // 逼近时前缀比终端布局窄 ≈ 一个字，与静止尾部之间裂开空隙。整段飞行后没有第二份
    // 排版，不存在接缝，这段强制跳变只会让飞行中的标题突然涨大/缩小（用户实测）。
    if (com.shiyin.music.ui.AnimProbe.has(com.shiyin.music.ui.AnimProbe.INJ_TITLE_FONT_JUMP) && p >= 0.5f) {
        fontSizeNow = termFontSizeSp
        lineHeightNow = termLineHeightSp
    }
    val color = androidx.compose.ui.graphics.lerp(srcColor, tgtColor, p)
    val lhForStyle = lineHeightNow
    val nowStyle = com.shiyin.music.ui.components.body(fontSizeNow, weight, color)
        .let { if (lhForStyle != null) it.copy(lineHeight = lhForStyle.sp) else it }
    // 省略号：进入前 0.35 程淡出；退出末 0.35 程淡入（tau = 已走过的线性比例）。
    val ellipsisAlpha = if (!truncated) 0f
    else if (entering) (1f - tau / 0.35f).coerceIn(0f, 1f)
    else ((tau - 0.65f) / 0.35f).coerceIn(0f, 1f)

    // M12：飞行期间始终一行（落点直接压到第 0 行）。
    val forceSingleLine = com.shiyin.music.ui.AnimProbe.has(com.shiyin.music.ui.AnimProbe.INJ_SINGLE_LINE)

    // 段位置：锚点两段都是真实布局的左上角，偏移用**em** 表达、再乘当前字号——
    // 于是 p=0 精确落在卡片行首、p=1 逐字落在真实标题的行首/行顶（不靠 cumX 累加）。
    val paintedYs = ArrayList<Int>()
    val prefixPaint = ArrayList<FlyerPaint>()
    val lastSeg = segs.lastOrNull()

    segs.forEach { sg ->
        // 起点侧：本行第一个字之前的所有字，在卡片字号下排成单行的宽度（em）。
        val sxEm = sg.widthAtStart / src.fontSizeSp.coerceAtLeast(0.01f)
        // 终点侧：真实终端布局的行首 / 行顶（em，按终端字号换算）。
        val txEm = (if (forceSingleLine) 0f else sg.lineLeft) / termFontSizeSp.coerceAtLeast(0.01f)
        val tyEm = (if (forceSingleLine) 0f else sg.lineTop) / termFontSizeSp.coerceAtLeast(0.01f)
        val xEm = sxEm + (txEm - sxEm) * p
        val yEm = tyEm * p
        val px = (src.x + (tgt.x - src.x) * p) + xEm * fontSizeNow - origin.x
        var py = (src.y + (tgt.y - src.y) * p) + yEm * fontSizeNow - origin.y
        if (label == "title" &&
            com.shiyin.music.ui.AnimProbe.has(com.shiyin.music.ui.AnimProbe.INJ_TITLE_DETOUR)
        ) {
            // 三角形凸起：两端为 0、中点最大 60dp（两端必须为 0，否则 A1 的起终点连线歪斜）。
            py += 60f * density.density * (1f - kotlin.math.abs(2f * p - 1f))
        }
        if (com.shiyin.music.ui.AnimProbe.has(com.shiyin.music.ui.AnimProbe.INJ_LANDING_JUMP) && p >= 0.99f) {
            py += 20f * density.density
        }
        paintedYs += (py + origin.y).roundToInt()
        // 省略号不再由飞行体画（见下方绘制段说明）——整段飞行下它无法落在前缀末尾。
        prefixPaint += FlyerPaint(px, py, sg, ellipsis = false)
    }

    // ── 5. 探针（画的就是这一帧的值）→ A11 / A2 / A1 / A5 ───────────────
    val x0 = prefixPaint.firstOrNull()?.x ?: (src.x - origin.x)
    val y0 = prefixPaint.firstOrNull()?.y ?: (src.y - origin.y)
    val lhNow = lineHeightNow
    if (com.shiyin.music.ui.AnimProbe.enabled) {
        com.shiyin.music.ui.AnimProbe.record(
            "text:$label",
            mapOf(
                "p" to p,
                "x" to x0,
                "y" to y0,
                // 探针：飞行体这一帧实际使用的文字颜色（0..1 分量）。
                // 只用于"颜色连续性"检测（橙→白→橙的落地闪色），不参与绘制决策。
                "cr" to color.red,
                "cg" to color.green,
                "cb" to color.blue,
                "sx" to (fontSizeNow / tgt.fontSizeSp).coerceAtLeast(0.01f),
                "sy" to (
                    if (lhNow != null && termLineHeightSp != null && termLineHeightSp > 0f)
                        lhNow / termLineHeightSp
                    else fontSizeNow / tgt.fontSizeSp
                    ),
                // 期望落点（终态第 0 行，不含注入）：A5"落地无突变"拿最后一帧 x/y 对它。
                "ex" to (tgt.x + term.getLineLeft(0) - origin.x),
                "ey" to (tgt.y + term.getLineTop(0) - origin.y),
                // 起点锚点：退出方向（p 1→0）的最后一帧落点在这里，A5 按方向取锚。
                "sx0" to (src.x - origin.x),
                "sy0" to (src.y - origin.y),
                // A11：与详情真实文字探针同口径（root 坐标）。
                "exRoot" to (tgt.x + term.getLineLeft(0)),
                "eyRoot" to (tgt.y + term.getLineTop(0)),
                // 诊断：飞行体自己量到的前缀宽度（终端样式）与它画出来的 x/y。
                "segWTerm" to (
                    if (segs.isEmpty()) -1f else measurer.measure(
                        androidx.compose.ui.text.AnnotatedString(segs[0].text),
                        style = termStyle, softWrap = false, maxLines = 1,
                    ).size.width.toFloat()
                    ),
                "segWNow" to (
                    if (segs.isEmpty()) -1f else measurer.measure(
                        androidx.compose.ui.text.AnnotatedString(segs[0].text),
                        style = nowStyle, softWrap = false, maxLines = 1,
                    ).size.width.toFloat()
                    ),
                "segN" to segs.size.toFloat(),
                "prefixLenUsed" to n.toFloat(),
                // 诊断：同一子串在若干字号下的实测宽度（定位"宽度不随字号线性"的悬崖）。
                "w18" to sweepW(segs, measurer, weight, tgtColor, 18f),
                "w19" to sweepW(segs, measurer, weight, tgtColor, 19f),
                "w199" to sweepW(segs, measurer, weight, tgtColor, 19.9f),
                "w1999" to sweepW(segs, measurer, weight, tgtColor, 19.99f),
                "w199999" to sweepW(segs, measurer, weight, tgtColor, 19.9999f),
                "w20" to sweepW(segs, measurer, weight, tgtColor, 20f),
                "w200001" to sweepW(segs, measurer, weight, tgtColor, 20.0001f),
                "w21" to sweepW(segs, measurer, weight, tgtColor, 21f),
                "wSemiBold20" to (
                    if (segs.isEmpty()) -1f else measurer.measure(
                        androidx.compose.ui.text.AnnotatedString(segs[0].text),
                        style = com.shiyin.music.ui.components.body(
                            20f, androidx.compose.ui.text.font.FontWeight.SemiBold, tgtColor,
                        ),
                        softWrap = false, maxLines = 1,
                    ).size.width.toFloat()
                    ),
                "wNormal20" to (
                    if (segs.isEmpty()) -1f else measurer.measure(
                        androidx.compose.ui.text.AnnotatedString(segs[0].text),
                        style = com.shiyin.music.ui.components.body(
                            20f, androidx.compose.ui.text.font.FontWeight.Normal, tgtColor,
                        ),
                        softWrap = false, maxLines = 1,
                    ).size.width.toFloat()
                    ),
                "termW0" to term.size.width.toFloat(),
                "termLine0End" to (if (term.lineCount > 0) term.getLineEnd(0, visibleEnd = true).toFloat() else -1f),
                "termLine0Left" to (if (term.lineCount > 0) term.getLineLeft(0) else -1f),
                "termLine0Top" to (if (term.lineCount > 0) term.getLineTop(0).toFloat() else -1f),
                "fontSizeSp" to fontSizeNow,
                "lineHeightSp" to (lhNow ?: -1f),
                "termFontSizeSp" to termFontSizeSp,
                "termLineHeightSp" to (termLineHeightSp ?: -1f),
                "lineCount" to paintedYs.distinct().size.toFloat(),
                "termLineCount" to term.lineCount.toFloat(),
                "tw" to tgt.width,
                "th" to tgt.height,
                "color" to (
                    ((color.red * 255f).toInt() shl 16) or
                        ((color.green * 255f).toInt() shl 8) or
                        (color.blue * 255f).toInt()
                    ).toFloat(),
            ),
            text,
        )
    }
    com.shiyin.music.ui.Diag.d(
        "TextFlyer",
        "$label p=$p src=(${src.x.toInt()},${src.y.toInt()},${src.width.toInt()}x${src.height.toInt()}) " +
            "tgt=(${tgt.x.toInt()},${tgt.y.toInt()},${tgt.width.toInt()}x${tgt.height.toInt()}) " +
            "n=$n/${text.length} segs=${segs.size} lines=${term.lineCount} fs=$fontSizeNow",
    )
    // ── 6. 绘制 ──────────────────────────────────────────────────────────
    // 落地帧一律用与真实终点**同字符串、同样式、同宽约束**的纯文本绘制：
    // 前缀与尾部一起画（此时尾部 alpha 已≈1），与真实文字逐像素一致。
    // 绝不能在这里再切 span：跨 span 会拆 shaping run，推进量按整像素取整，
    // 相对真实文字偏 1px（2026-11-16 交接帧实测前缀最大通道差 54）。
    // 退出方向的终点是**卡片**（src），不是详情大标题（tgt）——2026-12-06 前这里是
    // 「偏移仍用 tgt.x/y + 卡片省略文本」，最后一帧把文字从卡片行首瞬移到大标题位置
    // 再撤层，正是用户报的"专辑页退回首页落地后又抽动一下"。
    val landed = if (entering) p >= 1f - 1e-4f else p <= 1e-4f
    if (landed) {
        val land = if (entering) tgt else src
        val landStyle = if (entering) {
            termStyle.copy(color = color)
        } else {
            src.style?.copy(color = color)
                ?: com.shiyin.music.ui.components.body(src.fontSizeSp, sourceWeight, color)
        }
        val wDp = with(density) { land.availWidthPx.toDp() }
        Box(
            Modifier
                .offset {
                    androidx.compose.ui.unit.IntOffset(
                        (land.x - origin.x).roundToInt(),
                        (land.y - origin.y).roundToInt(),
                    )
                }
                .then(if (wDp.value > 0f) Modifier.width(wDp) else Modifier)
        ) {
            androidx.compose.material3.Text(
                androidx.compose.ui.text.AnnotatedString(text),
                style = landStyle,
                softWrap = true,
                maxLines = land.maxLines,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
            )
        }
        return
    }
    // 飞行途中：逐段绘制。**字号始终取终态值**，起点尺寸差异用 scale 表达
    // （s = 当前字号 / 终态字号，p=1 时 s=1）。于是：
    //  · 前缀宽度在落地时严格等于终点槽位宽度（与尾部无缝衔接），
    //  · 换行全程按终态排版（长名不会飞着飞着重排）。
    // 段偏移仍按 em 插值：第 k 段从"第一行末尾"展开滑到自己那一行（预览 lineSegs 的逻辑）。
    val sNow = (fontSizeNow / termFontSizeSp).coerceAtLeast(0.01f)
    val ell = ellipsisAlpha
    val baseColor = color
    val lastSegIndex = segs.lastIndex
    prefixPaint.forEachIndexed { i, pc ->
        // 省略号附在**前缀飞行体**末尾，时序照预览：进入 0→0.35d 淡出、退出 0.65d→d 淡入。
        val withEll = truncated && i == lastSegIndex
        val ann = if (withEll) {
            androidx.compose.ui.text.AnnotatedString.Builder(pc.seg.text + "…").apply {
                addStyle(
                    androidx.compose.ui.text.SpanStyle(
                        color = baseColor.copy(alpha = baseColor.alpha * ell),
                    ),
                    pc.seg.text.length,
                    pc.seg.text.length + 1,
                )
            }.toAnnotatedString()
        } else {
            androidx.compose.ui.text.AnnotatedString(pc.seg.text)
        }
        Box(
            Modifier
                .offset { androidx.compose.ui.unit.IntOffset(pc.x.roundToInt(), pc.y.roundToInt()) }
                .graphicsLayer {
                    scaleX = sNow
                    scaleY = sNow
                    transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0f)
                }
        ) {
            androidx.compose.material3.Text(
                ann,
                style = termStyle.copy(color = baseColor),
                softWrap = false,
                maxLines = 1,
            )
        }
    }
}

/**
 * 路由深度：**只用来判断转场方向**（深度变大 = 前进，变小 = 后退），
 * 转场时决定位移朝左还是朝右。刻意只做粗粒度分层——够决定左右即可，不需要精确。
 *
 * 漏了某个 key 会落到 `else -> 0`，最坏情况是**方向反了**，不会崩。
 */
/** 歌手名飞行 flightKey → 实体名（album-artist-<名> / player-artist-<名>）。 */
private fun artistNameOfFlightKey(key: String?): String? = when {
    key == null -> null
    key.startsWith("album-artist-") -> key.removePrefix("album-artist-")
    key.startsWith("player-artist-") -> key.removePrefix("player-artist-")
    else -> null
}

/** 歌手名飞行 flightKey → 源端角色。 */
private fun artistSrcRoleOfFlightKey(key: String?): String? = when {
    key == null -> null
    key.startsWith("album-artist-") -> com.shiyin.music.ui.ArtistRole.Album
    key.startsWith("player-artist-") -> com.shiyin.music.ui.ArtistRole.Player
    else -> null
}

private fun routeDepth(key: String): Int = when {
    // A3b：tab 之间已不走 AnimatedContent（由 TabPager 滚动），这里是相对非 tab 路由的深度
    key == "tabs" -> 0
    key == "recent" || key == "stats" || key == "updates" || key == "agent" -> 1
    key == "split" -> 1
    key == "settings" -> 1
    else -> 0
}

/**
 * 只在**本子树**里读统一时钟（2026-11-19 掉帧优化）。
 *
 * 宿主（DetailOverlayHost）在组合期直接读 Flight.t/eased 会让整个宿主连锁每帧重组，
 * 连带其下的详情页内容。把时钟读收进这个小组件：逐帧失效范围只剩它和它的 content。
 * 仍是**组合期**读（与封面共享元素、文字飞行体同一帧口径，D3 依赖这个相位）。
 */
@Composable
private fun OnFlightEased(content: @Composable (q: Float, reverse: Boolean) -> Unit) {
    val q = com.shiyin.music.ui.Flight.eased
    val rev = com.shiyin.music.ui.Flight.reverse
    content(q, rev)
}
