package com.shiyin.music.ui

import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection

/**
 * 2026-10-30 统一详情覆盖层的共享 key 与转场工具。
 *
 * key 必须带来源前缀，且两端字面一致；专辑/歌单/歌手各自一段，避免任何两处同时匹配。
 */
internal fun homeCoverKey(id: String) = "cover-home-$id"
internal fun homeTitleKey(id: String) = "title-home-$id"
internal fun homeArtistKey(id: String) = "artist-home-$id"

/**
 * 首页同一专辑可能同时出现在「最近播放」和「每日推荐」两个槽位。
 * 共享 key 必须带**卡片实例**前缀，否则详情会匹配到未点击的那张卡
 * （实测：点最近播放的 Interact，封面却从每日推荐的 Interact 起飞）。
 */
internal fun homeFlightKey(slot: String, albumKey: String) = "home-$slot-$albumKey"

/** 音乐库列表/网格的专辑飞行 key（同一专辑在列表与网格不会同时出现）。 */
internal fun libFlightKey(itemKey: String) = "lib-$itemKey"

/**
 * 首页快捷块（「我的喜欢」）飞进歌单详情的 key。
 *
 * 点它开的就是那个歌单详情，所以源是快捷块本身（52dp 爱心封面）——不是"没有封面源"。
 */
internal fun homeShortcutFlightKey(pid: String) = "home-shortcut-$pid"

/** 覆盖层进入/静止/退出三阶段；用于其余元素的错开动画与退出编排。 */
internal enum class OverlayPhase { Entering, Idle, Exiting }

/**
 * 标题飞行的**共享切分**：前 [prefixLen] 个字由飞行体画，其余交给详情端真实标题。
 *
 * 为什么必须共享：飞行体与真实标题是两次独立排版，各画一半必然在交界处对不齐
 * （实测第一行尾部与真实标题整差错开 20px，交接那帧突跳）。改成"尾部就是真实标题
 * 本身、只把前缀设成透明"后，尾部全程由真实排版绘制，位置不可能偏。
 *
 * [tailAlpha] 是尾部（真实标题后半段）的不透明度：进入 0.4d 后渐显、退出 0.35d 内淡出。
 */
data class TextFlyState(
    val prefixLen: Int,
    val tailAlpha: Float,
)

enum class DetailType { Album, Playlist, Artist }

/** 统一详情覆盖层的目标；sourceTab 决定详情打开期间是否要抑制音乐库内部的详情。 */
data class DetailRef(
    val type: DetailType,
    val id: String,
    /** 本次飞行的卡片实例 key（区分同一专辑的多个入口卡片）。 */
    val flightKey: String,
    val sourceTab: com.shiyin.music.Tab,
    /** 源元素起始宽度/圆角（歌手头像：列表 56/28、网格 130/12）。 */
    val startWidthPx: Float = 56f,
    val startRadiusDp: Float = 28f,
    /** 播放页入口：详情大封面用这张曲目的封面（合集/albumId≤0 保证两端同图）。 */
    val coverTrackId: Long? = null,
    /** 播放页入口的跨窗口封面飞行：详情封面先隐藏，由主窗口手写飞行层接管。 */
    val manualCover: Boolean = false,
    /** 本入口的歌手名参与文字飞行（home 卡片）：此时详情歌手名不能套错开位移。 */
    val artistFlies: Boolean = false,
    /** 手写封面来自歌手页专辑卡（不是播放页 sheet）：不隐藏/关闭播放页。 */
    val manualNoSheet: Boolean = false,
    /**
     * 起点右上/右下圆角（dp）。-1 = 四角统一 [startRadiusDp]。
     *
     * 只有**非对称源**才需要：首页「我的喜欢」快捷块的图标贴着胶囊卡左缘——
     * 左侧两角被卡片 8dp 圆角裁圆、右侧两角在卡内部是**直角**（用户 2026-11-14：
     * "转场需要处理起点与终点不同的圆角几何，不能简单使用统一圆角半径"）。
     * 飞行层按四角各自插值到终点统一圆角，起飞帧不再突变。
     */
    val startCornerTRDp: Float = -1f,
    val startCornerBRDp: Float = -1f,
    /**
     * 2026-11-12：这份引用重新成为当前页时，要按 MainViewModel.artistUiState 快照恢复滚动。
     * 只给"被别的详情压下去、之后又回来的歌手页"打标（返回恢复）；新开一张不带标。
     * ⚠️ 必须留在**最后一个参数**：openDetailInternal 是按位置构造它的。
     */
    val restoreScroll: Boolean = false,
)

/** 歌手详情（写真页）在覆盖层模式下的参数。 */
internal data class ArtistOverlaySpec(
    val heroKey: String,
    val visible: Boolean,
    val phase: OverlayPhase,
    val titleHidden: Boolean,
    val startWidthPx: Float,
    val startRadiusDp: Float,
    /** 退出时整页（含背景）淡出到 0；写真在共享 overlay 里继续飞回。 */
    val contentAlpha: Float = 1f,
    /**
     * 控制层（左上角返回键）退出时的 alpha，与 [contentAlpha] 分开。
     *
     * 控制层在共享 overlay 里（z=10），整页淡出时它不在页面 Box 的 alpha 里 ——
     * 挂在 contentAlpha 上就会在下一层页面已经露出来之后还浮在上面（用户 2026-11-18：
     * "切换到别的页面了，他还得等一会才消失"）。返回键走**立即开始、0.18d 淡完**，
     * 与专辑页接受过的修法一致（2026-11-10）。进入阶段由 Staggered 负责，这里恒为 1。
     */
    val backAlpha: Float = 1f,
    /**
     * 逐帧变化的 [backAlpha] / [contentAlpha]（2026-11-19 掉帧优化）：由宿主提供 λ、
     * 在 graphicsLayer 绘制期求值。传 Float 的话宿主每帧在组合期读统一时钟 ⇒ 宿主
     * 与整页每帧重组。非空时优先。
     */
    val backAlphaFn: (() -> Float)? = null,
    val contentAlphaFn: (() -> Float)? = null,
    /** 逐帧变化的 [scrimAlpha]（写真压暗），绘制期求值；非空时优先。 */
    val scrimAlphaFn: (() -> Float)? = null,
    /** P7：所属底栏页是否在前台且切页动画已停。为 false 时控制层不提到共享
     *  overlay（否则会钉在屏幕上，不随页面平移）。 */
    val pageActive: Boolean = true,
    /** 详情栈底层的歌手页：控制层留在页内，否则会压在专辑详情之上不消失。 */
    val hoist: Boolean = true,
    /** 播放页入口的手写飞行：飞行层落定前先隐藏详情写真，避免起点/终点同时出现。 */
    val coverHidden: Boolean = false,
    /**
     * 标题（歌手名）飞行的共享切分，与 [AlbumOverlaySpec.titleFly] 同一套语义：
     * 非空时真实大字只"透明掉前缀"，尾部（起点放不下的那截）由它自己按 tailAlpha
     * 画 —— 否则长名飞行全程只见前缀（用户 2026-11-14 录屏 V1-4"Dirty Moss 只显
     * Dirty Mo"）。此前歌手页没接这条通道，是三张详情页里唯一没接的。
     */
    val titleFly: TextFlyState? = null,
    /** 详情写真的屏幕矩形（主窗口手写飞行层的落点）。 */
    val onCoverAnchor: (androidx.compose.ui.geometry.Rect) -> Unit = {},
    /**
     * 写真底部压暗渐变的强度（0..1），由宿主按**统一转场时钟**算好传进来：
     * 进入 `sub(0, EnterBgDurF)`、退出 `1 - sub(ExitBgDelayF, ExitBgDurF)`、静止 1。
     *
     * 不能让页面自己用 Animatable 算：退出相位在这里会被当成 Idle 传入（整页淡出），
     * 自己算会直接 snap 到 1，压暗就"落地才突然出现 / 退场突然消失"。
     */
    val scrimAlpha: Float = 1f,
    val onTitleAnchor: (TextAnchor) -> Unit,
    val onBack: () -> Unit,
)

/** 文字飞行锚点：root 坐标系下的布局矩形 + 字号（sp）+ 终态排版参数。 *
 * [lineHeightSp] / [maxLines] / [availWidthPx] 是**终态真实排版参数**：文字飞行必须用与
 * 详情页完全相同的样式、可用宽度和行数上限做一次测量，否则落地交接会出现缩放/换行差。
 * 起点（卡片）只需要矩形与字号，保持默认值即可。
 */
data class TextAnchor(
    val x: Float,
    val y: Float,
    val width: Float,
    val height: Float,
    val fontSizeSp: Float,
    /** 终态真实行高（sp）；null = 用系统默认行高。 */
    val lineHeightSp: Float? = null,
    /** 终态真实 maxLines（详情页 Text 的上限）。 */
    val maxLines: Int = 1,
    /** 终态真实排版可用宽度（px，不是文字自身宽度）。 */
    val availWidthPx: Float = width,
    /**
     * 这一端真实文字节点的**完整样式**（`TextLayoutResult.layoutInput.style`）。
     *
     * 飞行体以前一律用 `body()`（Figtree）手搓样式绘图，而详情端有些大字没有显式
     * fontFamily（走主题默认字体）——落地那一帧字族整块切换（用户 2026-11-17 报：
     * 飞行中的 M「中间尖不接地」，落地立刻变成另一种 M）。有了这个字段，飞行体两端
     * 各按真实字族排版，交接帧不再换字体。null = 未知，飞行体退回 `body()`。
     */
    val style: androidx.compose.ui.text.TextStyle? = null,
    /**
     * 这一端**实际绘制出的文字内容宽度**（px，`TextLayoutResult.size.width`）。
     *
     * 短歌名场景必须用它而不是布局槽位宽度做插值：槽位通常远比文字宽，用槽位宽度会让
     * 飞行体把文字中心误推到槽位中心（与真实端点差出几十 px）。默认 = width 保持旧语义。
     */
    val contentWidthPx: Float = width,
    /** 该端实际省略后的可见文本；飞行层必须使用它，不能拿完整文本硬裁到同一宽度。 */
    val visibleText: String? = null,
)

/** 歌单详情在覆盖层模式下的参数；标题飞行 + 封面共享，其余元素错开。 */
internal data class PlaylistOverlaySpec(
    val coverKey: String,
    val visible: Boolean,
    val phase: OverlayPhase,
    val titleHidden: Boolean,
    /** 标题飞行的共享切分；非空时真实标题只被"透明掉前缀"，尾部由它自己画。 */
    val titleFly: TextFlyState? = null,
    /** 详情列表正在滚动：此时两端共享元素不参与转场（避免滚动中反复形变）。 */
    val scrolling: Boolean = false,
    val pageActive: Boolean = true,
    /** 统一飞行层接管期间隐藏详情静态封面。 */
    val coverHidden: Boolean = false,
    /** 详情封面的屏幕矩形（手写飞行层落点）。 */
    val onCoverAnchor: (androidx.compose.ui.geometry.Rect) -> Unit = {},
    val onTitleAnchor: (TextAnchor) -> Unit,
    val onBack: () -> Unit,
)

/** 专辑详情在覆盖层模式下的共享/编排参数；音乐库内部路由传 null。 */
internal data class AlbumOverlaySpec(
    val coverKey: String,
    /** 详情端共享封面是否可见（openedDetail == 本专辑）。退出时为 false。 */
    val visible: Boolean,
    val phase: OverlayPhase,
    /** 文字飞行期间详情端标题/歌手名分别隐藏（各自可能不飞）。 */
    val titleHidden: Boolean,
    /** 标题飞行的共享切分；非空时真实标题只被"透明掉前缀"，尾部由它自己画。 */
    val titleFly: TextFlyState? = null,
    val artistHidden: Boolean,
    /**
     * 歌手名飞行的共享切分，与 [titleFly] 同一套语义与同一条时间线（进入 delay 0.4d /
     * dur 0.5d 淡入，退出 0.35d 淡出）。
     *
     * 为什么必须与标题**分开**一个字段：歌手名有自己的隐藏判据（见 artistHiddenNow），
     * 两者是否在飞互相独立。合用一个字段会让"标题没飞、歌手名在飞"时歌手名没有尾部
     * 通道 —— 超出的字无处可画直接消失（长歌手名退出落地才卡一下变 `…` 的根因）。
     */
    val artistFly: TextFlyState? = null,
    /**
     * 正在由歌手名飞行层承载的**那一位**创作者名字：专辑页只把这段字符画成透明，
     * 同一行里的其他创作者名字保持原样。
     *
     * 为什么不是 `artistHidden = true`（整行隐藏）：多创作者专辑返回时，飞行体只带
     * A，整行隐藏会让 B 一直不可见、落地那一帧突然弹出（实测逐帧：B 墨迹
     * 0 → 1423px 单帧跳变）。只透明 A 的字符区间，B 全程稳定。
     */
    val artistMaskName: String? = null,
    /** home 入口的歌手名在飞：详情歌手名不要套 Staggered（位移会污染锚点）。 */
    val artistFlies: Boolean = false,
    /** 无起点退出（播放页入口）：整层淡出，返回键不再提层，跟随整体 alpha。 */
    val noSourceExit: Boolean = false,
    /** 播放页跨窗口入口：详情封面用这张曲目；飞行期间先隐藏，落定再显示。 */
    val coverTrackId: Long? = null,
    val coverHidden: Boolean = false,
    /** 无起点退出：详情内容整体 alpha（与 scrim 同步），直接作用在 LazyColumn 上。 */
    val contentAlpha: Float = 1f,
    /**
     * 返回键自己的退出 alpha。**必须落在共享 overlay 注册之内**才有效（见
     * ArtistOverlaySpec.backAlpha 的说明）：注册外面的 alpha 管不到被提上去的像素。
     *
     * 普通退出由 Staggered 的 Exiting 分支负责（exitDelayF=0/exitDurF=0.18），这里保持 1；
     * **提升返回**（歌手页 → 点专辑卡 → 返回）时 phase 被强制成 Idle，Staggered 不动，
     * 只能由这个字段驱动，否则返回键会满不透明地飘在歌手页上直到页面撤掉
     * （用户 2026-11-18："歌手页打开专辑再退出，那个退出按钮还是退的很慢"）。
     */
    val backAlpha: Float = 1f,
    /** 逐帧变化的 backAlpha/contentAlpha，绘制期求值（见 ArtistOverlaySpec 同名字段）。 */
    val backAlphaFn: (() -> Float)? = null,
    val contentAlphaFn: (() -> Float)? = null,
    /** 详情列表正在滚动：共享元素不参与转场。 */
    val scrolling: Boolean = false,
    /** P7：所属底栏页是否在前台且切页已停。 */
    val pageActive: Boolean = true,
    /** 底层页面仍不活动，但返回键应随页面一起露出，不能等提升完成再组合。 */
    val controlsVisible: Boolean = pageActive,
    /**
     * 这一份是"已经在下面、现在被露出来"的那一层（详情栈底层 / 提升返回的目标层）：
     * 跳过 AlbumDetail 的整页 appear 动画，第一帧就完全不透明 + 原尺寸。
     *
     * 不这么做，新组合出来的底层会以 alpha 0→1、缩放 0.94→1 淡入，而它底下就是 tab 页
     * ⇒ 退场那几帧能看到"专辑页与音乐库列表叠在一起"（用户报："乱切到其他页面"）。
     */
    val instantAppear: Boolean = false,
    /** P7：所属页在切页动画中的横向位移（绘制/布局期读取）。 */
    /** 详情封面在屏幕坐标下的矩形（主窗口手写飞行层的落点）。 */
    val onCoverAnchor: (androidx.compose.ui.geometry.Rect) -> Unit = {},
    val onTitleAnchor: (TextAnchor) -> Unit,
    val onArtistAnchor: (TextAnchor) -> Unit,
    val onBack: () -> Unit,
)

/**
 * 元素在 root 坐标系里的**未裁剪**矩形。
 *
 * 为什么不能用 `boundsInRoot()`：它会与所有父级 clip 求交，元素一旦被滚出可视区，
 * 交集为空 → Compose 返回零矩形，源锚点塌到屏幕左上角，飞行体就"从上面飞起来"
 * （用户实测：源卡片滚到看不见标题/歌手名时点开，封面与文字从左上角起飞，违反自然感）。
 * 元素完全可见时两者相同；滚出视野时这里给出真实位置（可能整块在屏幕外），
 * 飞行体于是从它**真实所在的屏幕外位置**飞进/飞回。
 */
internal fun androidx.compose.ui.layout.LayoutCoordinates.rectInRootUnclipped(): Rect {
    val p = localToRoot(androidx.compose.ui.geometry.Offset.Zero)
    return Rect(p.x, p.y, p.x + size.width, p.y + size.height)
}

/**
 * 封面圆角随 bounds 线性插值：起点 8dp（首页卡片）→ 终点 16dp（详情封面）。
 * 用当前 rect 宽度反推进度，因此进入/退出共用同一套规则。
 *
 * 注意：Path 必须落在 lookahead 坐标系；[bounds] 已是该坐标系下的绝对矩形。
 */
@OptIn(ExperimentalSharedTransitionApi::class)
internal fun coverOverlayClip(
    startWidthPx: Float,
    endWidthPx: Float,
    startRadiusDp: Float,
    endRadiusDp: Float,
): SharedTransitionScope.OverlayClip = object : SharedTransitionScope.OverlayClip {
    override fun getClipPath(
        sharedContentState: SharedTransitionScope.SharedContentState,
        bounds: Rect,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Path {
        val span = (endWidthPx - startWidthPx).takeIf { it > 0.01f } ?: 1f
        val t = ((bounds.width - startWidthPx) / span).coerceIn(0f, 1f)
        val radiusPx = (startRadiusDp + (endRadiusDp - startRadiusDp) * t) * density.density
        return Path().apply {
            addRoundRect(RoundRect(bounds, CornerRadius(radiusPx, radiusPx)))
        }
    }
}

// ── 逐帧 alpha 的绘制期取值（2026-11-19 掉帧优化）────────────────────────
// 宿主提供的 Fn 在 graphicsLayer 绘制期求值；没有 Fn 时退回静态值。
// 组合期读统一时钟会让宿主与整页每帧重组（歌手名飞行掉帧的主因）。
internal fun ArtistOverlaySpec?.contentAlphaDraw(): Float =
    this?.contentAlphaFn?.invoke() ?: this?.contentAlpha ?: 1f

internal fun ArtistOverlaySpec?.backAlphaDraw(): Float =
    this?.backAlphaFn?.invoke() ?: this?.backAlpha ?: 1f

internal fun ArtistOverlaySpec?.scrimAlphaDraw(): Float =
    this?.scrimAlphaFn?.invoke() ?: this?.scrimAlpha ?: 1f

internal fun AlbumOverlaySpec?.contentAlphaDraw(): Float =
    this?.contentAlphaFn?.invoke() ?: this?.contentAlpha ?: 1f

internal fun AlbumOverlaySpec?.backAlphaDraw(): Float =
    this?.backAlphaFn?.invoke() ?: this?.backAlpha ?: 1f
