package com.shiyin.music.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import com.shiyin.music.ui.components.clickableNoRipple
import com.shiyin.music.ui.drawCounted
import com.shiyin.music.ui.rectInRootUnclipped
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.shiyin.music.MainViewModel
import com.shiyin.music.Tab
import com.shiyin.music.data.NO_ALBUM
import com.shiyin.music.data.Track
import com.shiyin.music.data.albumKeyOf
import com.shiyin.music.ui.components.CoverArt
import com.shiyin.music.ui.components.OIcon
import com.shiyin.music.ui.components.body
import com.shiyin.music.ui.components.coverPalette
import com.shiyin.music.ui.components.heading
import com.shiyin.music.ui.components.shadowSm
import com.shiyin.music.ui.icons.Lucide
import com.shiyin.music.ui.theme.Caprasimo
import com.shiyin.music.ui.theme.LocalOrganic
import java.util.Calendar
import kotlinx.coroutines.launch

/**
 * 首页专辑入口：封面/标题/歌手名都是共享元素，飞向 AppRoot 的统一详情覆盖层。
 * 显隐由 vm.openedDetail 单点驱动；不再手写遮罩或 alpha 淡出。
 */
@OptIn(androidx.compose.animation.ExperimentalSharedTransitionApi::class)
@Composable
private fun HomeAlbumEntry(
    key: String,
    slot: String,
    vm: MainViewModel,
    sharedScope: androidx.compose.animation.SharedTransitionScope,
    modifier: Modifier = Modifier,
    content: @Composable (coverMod: Modifier, titleMod: Modifier, artistMod: Modifier, artistColor: Color) -> Unit,
) {
    val c = LocalOrganic.current
    val density = androidx.compose.ui.platform.LocalDensity.current
    val screenWDp = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp
    val flightKey = com.shiyin.music.ui.homeFlightKey(slot, key)
    val clip = remember(key, screenWDp, density) {
        com.shiyin.music.ui.coverOverlayClip(
            startWidthPx = with(density) { 106.dp.toPx() },
            endWidthPx = with(density) { (screenWDp * 0.75f).dp.toPx() },
            startRadiusDp = 8f,
            endRadiusDp = 16f,
        )
    }
    val visible = vm.openedDetail?.flightKey != flightKey
    // 只有本次参与转场的卡片才挂共享 modifier。否则同一 scope 里的每一张卡
    // （包括没打开的）都会产生共享节点，未匹配的节点会在 overlay 层里被画到
    // 覆盖层之上（实测：F.T.W 的「龍胆紫」浮在详情日期行上）。
    val participates = vm.detailFlightKey == flightKey
    val bounds = com.shiyin.music.ui.Flight.boundsTransform
    // 2026-11：封面飞行已由 AppRoot 的统一飞行层接管（点击帧即起飞，两端静态封面各自
    // 隐藏）。此时再挂 sharedElement 会**多画一份**：SharedTransitionScope 的 overlay
    // 画的是元素内容本身，绕过了上面那个 `graphicsLayer{alpha=0}`，于是终点位置出现一张
    // 恒定的整张封面（实测 E1/D1c：帧 0 起 480×480 @(120,252) 全程不动，探针却是 alpha=0）。
    // 配对路径的封面也一并摘掉（见 LibraryScreen / PlaylistDetail）。
    val coverMod = Modifier
        .then(
            Modifier
                // 统一飞行层接管期间藏起源封面（与详情端不同时可见）。
                .graphicsLayer { alpha = if (vm.detailCoverHiddenKey == flightKey) 0f else 1f }
            // 登记源封面矩形：点击那一刻的快照就是飞行起点（不等 sharedElement 注册）。
            // 必须**所有卡片**都登记 —— 参与标记是在点击时才有值的，等它出现再测就晚了。
            // 口径是"未裁剪矩形"：`boundsInRoot()` 在卡片被滚出可视区后与父级 clip 求交为空、
            // 返回零矩形，源锚点会塌到屏幕左上角（飞行体从上面起飞）。
            .onGloballyPositioned { coords ->
                val r = coords.rectInRootUnclipped()
                if (vm.flightSrcRects[flightKey] != r) vm.flightSrcRects[flightKey] = r
            }
            .drawCounted(
                "srcCover:" + com.shiyin.music.ui.homeCoverKey(flightKey),
                visible && vm.detailCoverHiddenKey != flightKey,
            )
    )
    // 返回栈里当前详情可能已换成另一实体；源文字是否隐藏只认本次飞行
    // 留下的 hiddenKey，不能再用 detailFlightKey 当额外开关，否则提前复现。
    //
    // 2026-12-13（#7 提前渲染）：源文字与飞行体必须由**同一个状态**（hiddenKey）决定
    // 可见性——源文字在绘制期读它决定 alpha，飞行体也在绘制期读它决定是否画
    // （见 DetailTextFlightLayer 的 alpha 门）。两边永远互补：不会同帧双画
    // （落地帧重影），也不会"飞行体已起、卡片文字还亮着"（提前渲染）。
    val titleMod = Modifier
        .graphicsLayer { alpha = if (vm.detailTextHiddenKey == flightKey) 0f else 1f }
        // 起点锚点按 flightKey 归档、无条件登记：点击帧即可取到（见 srcTitleAnchors）。
        // 未裁剪矩形（见 rectInRootUnclipped）：滚出视野后 boundsInRoot() 会塌成零矩形。
        // style 传真实 TextStyle（Figtree SemiBold 12.5sp）：退出方向的落地帧用它，
        // 落地那一帧才和卡片真实标题同字重/同字族，不会在撤飞行体时抖一下。
        .onGloballyPositioned { coords ->
            val b = coords.rectInRootUnclipped()
            val a = com.shiyin.music.ui.TextAnchor(
                b.left, b.top, b.width, b.height, 12.5f,
                style = body(12.5f, FontWeight.SemiBold, c.text),
                // 落地帧按**卡片真实槽位宽度**排版，而不是文字自身宽度（两者差几像素时
                // 末字会被省略成 …，落地后卡片却显示全名 —— 用户："落地的时候字会变动"）。
                availWidthPx = with(density) { 106.dp.toPx() },
            )
            if (vm.srcTitleAnchors[flightKey] != a) vm.srcTitleAnchors[flightKey] = a
        }
    val artistMod = Modifier
        .graphicsLayer { alpha = if (vm.detailTextHiddenKey == flightKey) 0f else 1f }
        .onGloballyPositioned { coords ->
            val b = coords.rectInRootUnclipped()
            val a = com.shiyin.music.ui.TextAnchor(
                b.left, b.top, b.width, b.height, 11f,
                // 同上：歌手名按 106dp 槽位排版（"Dirty Moss" 差 1px 会被省略成 "Dirty Mo…"）。
                availWidthPx = with(density) { 106.dp.toPx() },
            )
            if (vm.srcArtistAnchors[flightKey] != a) vm.srcArtistAnchors[flightKey] = a
        }
    androidx.compose.runtime.DisposableEffect(flightKey) {
        onDispose {
            vm.srcTitleAnchors.remove(flightKey)
            vm.srcArtistAnchors.remove(flightKey)
            vm.flightSrcRects.remove(flightKey)
        }
    }
    // 歌手名颜色：0=列表灰、1=详情棕，两端共用 vm 里的同一个进度。
    val artistColor = if (vm.detailArtistColorKey == key)
        androidx.compose.ui.graphics.lerp(c.n600, c.a700, vm.detailArtistColorProgress)
    else c.n600
    Column(
        modifier
            .width(106.dp)
            .clip(RoundedCornerShape(10.dp))
            .testTag("home_album_$flightKey")
            .clickableNoRipple { vm.openHomeAlbumDetail(key, flightKey) },
        verticalArrangement = Arrangement.spacedBy(7.dp),
    ) { content(coverMod, titleMod, artistMod, artistColor) }
}

private fun greetingBase(): String {
    val h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
    return when {
        h < 6 -> "夜深了"
        h < 12 -> "早上好"
        h < 18 -> "下午好"
        else -> "晚上好"
    }
}

private fun greetingFaces(): List<String> {
    val h = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)
    return when {
        h < 6 -> listOf("(˘ω˘)", "(¦3[▓▓]", "(｡-ω-)", "ｚｚＺ")
        h < 12 -> listOf("(◍•ᴗ•◍)✧", "(*´▽`*)ﾉ", "(｡･ω･｡)", "ヽ(•̀ω•́ )ゝ")
        h < 18 -> listOf("(ﾉ◕ヮ◕)ﾉ*:･ﾟ✧", "(๑•̀ㅂ•́)و✧", "ᕙ(⇀‸↼‶)ᕗ", "(＞ω＜)")
        else -> listOf("(´｡• ᵕ •｡`)", "(˶ᵔ ᵕ ᵔ˶)", "(｡•̀ᴗ-)✧", "(´∀｀)♡")
    }
}

/** Time-of-day bucket (0=late night, 1=morning, 2=afternoon, 3=evening) used
 *  as the key for the random-face `remember`. When the hour crosses a bucket
 *  boundary (e.g. noon → afternoon good-afternoon), both the greeting base and
 *  the kaomoji re-roll — so a long-lived HomeScreen still updates across midnight
 *  while the face stays stable during normal scrolling within a bucket. */
private fun timeBucket(h: Int = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)): Int =
    when {
        h < 6 -> 0
        h < 12 -> 1
        h < 18 -> 2
        else -> 3
    }

@OptIn(androidx.compose.animation.ExperimentalSharedTransitionApi::class)
@Composable
fun HomeScreen(vm: MainViewModel, sharedScope: androidx.compose.animation.SharedTransitionScope) {
    val c = LocalOrganic.current
    val context = androidx.compose.ui.platform.LocalContext.current
    val lib = vm.lib()
    Column(
        Modifier
            .fillMaxSize()
            // v1.3.3 返回恢复:滚动位置用 VM 常驻 state——进专辑销毁重建后位置保留。
            .verticalScroll(vm.homeScroll)
            // v1.3.x 第1项:与侧边栏品牌区共用同一顶部基准(见 components.TopBarTop/Height),
            // 两处中心线一致。
            .padding(top = com.shiyin.music.ui.components.TopBarTop),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        // top bar — v3.0: hamburger menu (sidebar)
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .height(com.shiyin.music.ui.components.TopBarHeight),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // v1.3.6c: 三线与"下午好"同一起点线——图标 24dp 紧贴文字(文字左缘=
            // 图标右缘,0 gap;用户要的是"下午好对着三线");触区由 Compose 的
            // minimumInteractiveComponentSize 自动外扩到 ~48dp(点击不丢)。三线
            // 左缘=20dp 网格边距=下方卡片左缘。
            Box(
                Modifier
                    .size(28.dp)
                    .clickable { vm.sidebarOpen = true },
                contentAlignment = Alignment.CenterStart,
            ) { OIcon(Lucide.MenuWide, 24.dp, c.text) }
            val bucket = timeBucket()
            // v4.3: 颜文字按时间槽锁定 —— 同一时间槽内跨 tab 切换、旋转、进出页面均保持
            // 同一个颜文字（rememberSaveable 持久化），仅当跨过时间段边界（bucket 变化）
            // 时才重新随机更换。首次进入不触发二次随机。
            var face by rememberSaveable { mutableStateOf(greetingFaces().random()) }
            val prevBucket = remember { mutableStateOf(bucket) }
            LaunchedEffect(bucket) {
                if (prevBucket.value != bucket) {
                    prevBucket.value = bucket
                    face = greetingFaces().random()
                }
            }
            val gt = "${greetingBase()} $face"
            // v1.3.6c: "下午好"与三线垂直居中——26sp 文字的行高(约 34dp)比 24dp
            // 图标高,CenterVertically 下字形视觉偏上 2-3dp;往下挪 2dp 让字形
            // 中轴与三线中轴真正对齐(用户:"下午好要对着三线才行")。
            Text(gt, style = heading(26), modifier = Modifier.weight(1f).padding(start = 6.dp).offset(y = 2.dp))
        }

        // v2: 2×2 shortcut grid (removed 深夜书桌 + 通勤路上)
        val p0 = coverPalette(0); val p3 = coverPalette(3); val p4 = coverPalette(4)
        // v1.3.x 第8项:入口图标改用项目图标体系(Lucide)的矢量——「全部歌曲」「最近播放」
        // 此前分别是 ♪ / ◷ 两个文字字形，字号小、笔画细、在小尺寸下发虚，与整页图标语言
        // 不统一。♥ / ⇄ 的字形本身清晰，保持不动。
        data class Cut(
            val icon: String,
            val label: String,
            val bg: Color,
            val fg: Color,
            val vector: androidx.compose.ui.graphics.vector.ImageVector? = null,
            /** 有详情飞行的快捷块：与 VM 的 flightKey 对应，用于文字源锚点。 */
            val flightKey: String? = null,
            val onClick: () -> Unit,
        )
        val cuts = listOf(
            Cut("♥", "我的喜欢", p0.first, p0.second, flightKey = com.shiyin.music.ui.homeShortcutFlightKey("p3")) {
                vm.openHomePlaylistDetail("p3")
            },
            // 「全部歌曲」= 完整曲库/歌曲集合语义 → ListMusic(曲目列表)。
            Cut("♪", "全部歌曲", p4.first, p4.second, Lucide.ListMusic) {
                // v1.3.3 返回恢复:主动切 tab 作废下钻来源记录,防返回错误恢复。
                vm.discardPrevTab()
                vm.tab = Tab.Library; vm.libChip = "songs"; vm.plId = null; vm.albumKey = null; vm.artistKey = null; vm.settingsOpen = false
            },
            Cut("⇄", "随机播放", p3.first, p3.second) { vm.playRandom() },
            // v1.3.6: 清理建议 → 最近播放(定调;清理建议在设置里仍有入口)。
            // 「最近播放」= 播放历史/最近使用语义 → History(时钟+回溯箭头)。
            Cut("◷", "最近播放", c.a200, c.a800, Lucide.History) { vm.recentOpen = true; vm.settingsOpen = false },
        )
        Column(
            Modifier.padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(9.dp),
        ) {
            cuts.chunked(2).forEach { rowCuts ->
                Row(horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                    rowCuts.forEach { cut ->
                        Row(
                            Modifier
                                .weight(1f)
                                .height(52.dp)
                                .shadowSm(RoundedCornerShape(8.dp))
                                .clip(RoundedCornerShape(8.dp))
                                .background(c.surface)
                                .clickableNoRipple(onClick = cut.onClick),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            // 「我的喜欢」的封面就是那块 52dp 方块本身（不在里面再画图标）。
                            // 2026-11-09 起是**固定位图** `cover_favorites.png`，经
                            // `FavoritesCover` 这一个出口绘制，与应用里另外三处
                            // （音乐库列表 / 网格 / 详情）用的是同一张图同一条绘制路径 ——
                            // 飞行与落地同图，落地不再跳变。
                            val isFavCover =
                                cut.flightKey == com.shiyin.music.ui.homeShortcutFlightKey("p3")
                            Box(
                                Modifier
                                    .size(52.dp)
                                    .then(if (isFavCover) Modifier else Modifier.background(cut.bg))
                                    // 有详情覆盖层的快捷块：封面也按专辑卡同一套协议登记
                                    // （无条件登记源矩形、飞行层接管期间藏起来、记绘制计数）。
                                    .then(
                                        if (cut.flightKey == null) Modifier
                                        else Modifier
                                            .graphicsLayer {
                                                alpha = if (vm.detailCoverHiddenKey == cut.flightKey) 0f else 1f
                                            }
                                            .onGloballyPositioned { coords ->
                                                val r = coords.rectInRootUnclipped()
                                                val k = cut.flightKey!!
                                                if (vm.flightSrcRects[k] != r) vm.flightSrcRects[k] = r
                                            }
                                            .drawCounted(
                                                "srcCover:" + com.shiyin.music.ui.homeCoverKey(cut.flightKey!!),
                                                vm.detailCoverHiddenKey != cut.flightKey,
                                            )
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                // v1.3.x 第8项:有矢量图标时用矢量(Lucide 体系,线宽/留白
                                // 与其他图标一致、缩放不发虚);没有才回退到 Caprasimo 字形。
                                when {
                                    // 固定封面图铺满这块 52dp 方块（容器尺寸与改动前一致）。
                                    isFavCover -> com.shiyin.music.ui.components.FavoritesCover(
                                        Modifier.fillMaxSize(),
                                    )
                                    cut.vector != null -> OIcon(cut.vector, 24.dp, cut.fg)
                                    else -> Text(cut.icon, fontFamily = Caprasimo, style = body(20f, FontWeight.Normal, cut.fg).copy(fontFamily = Caprasimo))
                                }
                            }
                            Text(
                                cut.label,
                                style = body(12.5f, FontWeight.ExtraBold, c.text),
                                maxLines = 1,
                                modifier = Modifier
                                    .padding(end = 8.dp)
                                    // 「我的喜欢」有详情覆盖层：标签作为文字飞行源锚点，
                                    // 和首页专辑卡的标题同一套协议（按 flightKey 归档、
                                    // 无条件登记 —— 点击帧就能取到）。
                                    .then(
                                        if (cut.flightKey != null && vm.detailFlightKey == cut.flightKey) {
                                            Modifier.graphicsLayer {
                                                alpha = if (vm.detailTextHiddenKey == cut.flightKey) 0f else 1f
                                            }
                                        } else Modifier
                                    )
                                    .then(
                                        if (cut.flightKey != null) Modifier
                                            .onGloballyPositioned { coords ->
                                                val b = coords.rectInRootUnclipped()
                                                val a = com.shiyin.music.ui.TextAnchor(
                                                    b.left, b.top, b.width, b.height, 12.5f,
                                                    style = body(12.5f, FontWeight.ExtraBold, c.text),
                                                )
                                                val k = cut.flightKey!!
                                                if (vm.srcTitleAnchors[k] != a) vm.srcTitleAnchors[k] = a
                                            }
                                        else Modifier
                                    ),
                            )
                        }
                    }
                }
            }
        }

        // v2: recent — grouped by album, singles as individual cards
        val recentEntries = run {
            // v22: 用 vm.trackById —— 「完整专辑」容器曲目不在 lib() 里（只进 libById），
            // 用 lib() 映射会让专辑播放从首页「最近播放」里消失。
            // 2026-11-16：用 homeRecentIds（快照）而非 recentIds —— 停留首页期间播放
            // 不实时重排，避免退出专辑页时封面飞向新位置。
            vm.homeRecentIds.mapNotNull { vm.trackById(it) }
        }
        // 缓存数据一到就显示；各封面独立从内存/磁盘渐进出现，不再等整组预载。
        val coldStarting = vm.tracksRaw.isEmpty()
        if (coldStarting) {
            HomeSectionSkeleton("最近播放")
        }
        if (recentEntries.isNotEmpty() && !coldStarting) {
            // Group by albumKey, dedupe albums, preserve most-recent-play order
            val albumGroups = LinkedHashMap<String, MutableList<Track>>()
            val singles = ArrayList<Track>()
            for (t in recentEntries) {
                if (t.album == NO_ALBUM) {
                    singles.add(t)
                } else {
                    val key = albumKeyOf(t.album, t.artist, t.albumId)
                    albumGroups.getOrPut(key) { mutableListOf() }.add(t)
                }
            }
            // Sort album groups by their most recent play timestamp
            val albumKeys = albumGroups.keys.toList()
            val sortedAlbums = recentEntries.mapNotNull { t ->
                val key = albumKeyOf(t.album, t.artist, t.albumId)
                if (key in albumGroups) key else null
            }.distinct().mapNotNull { key ->
                albumGroups[key]?.let { ts -> key to ts }
            }
            // Sort singles by most recent play order
            val sortedSingles = recentEntries.filter { it.album == NO_ALBUM }.distinctBy { it.id }

            if (sortedAlbums.isNotEmpty() || sortedSingles.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("最近播放", style = heading(20), modifier = Modifier.padding(horizontal = 20.dp))
                    Row(
                        Modifier
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 20.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp),
                    ) {
                        // Album cards
                        for ((key, ts) in sortedAlbums) {
                            val first = ts.first()
                            HomeAlbumEntry(key, "recent", vm, sharedScope) { coverMod, titleMod, artistMod, artistColor ->
                                CoverArt(first, 106.dp, RoundedCornerShape(8.dp), fontSize = 38, modifier = coverMod)
                                Text(
                                    first.album,
                                    // 标题：与详情同字族同字重（Figtree SemiBold），只变大小。
                                    style = body(12.5f, FontWeight.SemiBold, c.text),
                                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                                    modifier = titleMod,
                                )
                                Text(
                                    // 与详情页同一判据：用整张专辑的曲目算归属，
                                    // 不能用「最近播放」的子集（否则两端艺术家名可能不同）。
                                    vm.albumArtistLabel(vm.albumOrder(key)),
                                    style = body(11f, FontWeight.Medium, artistColor),
                                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.offset(y = (-4).dp).then(artistMod),
                                )
                            }
                        }
                        // Single track cards
                        for (t in sortedSingles) {
                            Column(
                                Modifier
                                    .width(106.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickableNoRipple { vm.play(t.id) },
                                verticalArrangement = Arrangement.spacedBy(7.dp),
                            ) {
                                CoverArt(t, 106.dp, RoundedCornerShape(8.dp), fontSize = 38, modifier = Modifier)
                                Text(
                                    t.title,
                                    style = body(12.5f, FontWeight.Bold, if (t.id == vm.player.currentId) c.a700 else c.text),
                                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    t.artist,
                                    style = body(11f, FontWeight.Normal, c.n600),
                                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.offset(y = (-4).dp),
                                )
                            }
                        }
                    }
                }
            }
        }
            // v5.2 #70: 每日推荐——最近播放下方,按日随机推荐专辑、不连日重复
            DailyRecommendSection(vm, sharedScope)
        Spacer(Modifier.height(4.dp))
    }
}

/**
 * v5.2 #70: 每日推荐——从音乐库随机推荐几张专辑,按日 seed 保证当天稳定、
 * 跨日不同;用 SharedPreferences 记最近 3 天选过的 key,正常不连日重复。
 * 专辑少(不够 5 张且无新鲜候选)的极端情况允许重复。
 */
@OptIn(androidx.compose.animation.ExperimentalSharedTransitionApi::class)
@Composable
private fun DailyRecommendSection(vm: MainViewModel, sharedScope: androidx.compose.animation.SharedTransitionScope) {
    val c = LocalOrganic.current
    val context = androidx.compose.ui.platform.LocalContext.current
    // 先取曲库（可能触发 lib() 重建与 libRev 自增），再用版本号做缓存键 ——
    // 只按 size 缓存时改名不改变 size，卡片会一直显示旧专辑名（2026-11-16 真机）。
    val lib = vm.lib()
    val libRev = vm.libRev
    val picks: List<Pair<String, Track>> = remember(libRev, lib.size) {
        val byAlbum = lib.filter { it.album != NO_ALBUM }
            .groupBy { albumKeyOf(it.album, it.artist, it.albumId) }
        if (byAlbum.isEmpty()) emptyList()
        else {
            val cal = java.util.Calendar.getInstance()
            val y = cal.get(java.util.Calendar.YEAR)
            val doy = cal.get(java.util.Calendar.DAY_OF_YEAR)
            val prefs = context.getSharedPreferences("daily_rec", android.content.Context.MODE_PRIVATE)
            val tag = "${y}_$doy"
            val recentShown = (1..3).flatMap { d ->
                val cc = cal.clone() as java.util.Calendar
                cc.add(java.util.Calendar.DAY_OF_YEAR, -d)
                prefs.getString("${cc.get(java.util.Calendar.YEAR)}_${cc.get(java.util.Calendar.DAY_OF_YEAR)}", "")
                    ?.split(",")?.filter { it.isNotBlank() } ?: emptyList()
            }.toSet()
            val cached = prefs.getString("picks_$tag", null)
            if (cached != null) {
                cached.split(",").mapNotNull { k -> byAlbum[k]?.let { k to it.first() } }
            } else {
                val rnd = java.util.Random(y.toLong() * 1000 + doy)
                val all = byAlbum.entries.map { it.key to it.value.first() }
                val fresh = all.filter { it.first !in recentShown }
                val pool = if (fresh.size >= 5) fresh else all
                val chosen = pool.shuffled(rnd).take(minOf(5, pool.size))
                prefs.edit().putString("picks_$tag", chosen.joinToString(",") { it.first }).apply()
                chosen
            }
        }
    }
    // 推荐位与最近播放同策略：内容先出，封面各自自然淡入。
    if (picks.isEmpty()) {
        if (vm.tracksRaw.isEmpty()) HomeSectionSkeleton("每日推荐")
        return
    }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("每日推荐", style = heading(20), modifier = Modifier.padding(horizontal = 20.dp))
        Row(
            Modifier
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            for ((key, t) in picks) {
                HomeAlbumEntry(key, "daily", vm, sharedScope) { coverMod, titleMod, artistMod, artistColor ->
                    CoverArt(t, 106.dp, RoundedCornerShape(8.dp), fontSize = 38, modifier = coverMod)
                    Text(
                        t.album,
                        style = body(12.5f, FontWeight.SemiBold, c.text),
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = titleMod,
                    )
                    Text(
                        vm.albumArtistLabel(vm.albumOrder(key)),
                        style = body(11f, FontWeight.Medium, artistColor),
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.offset(y = (-4).dp).then(artistMod),
                    )
                }
            }
        }
    }
}

/**
 * 冷启动骨架（2026-10-22 用户："首页 空 → 无封面 → 有封面，有点卡顿"）。
 *
 * 与真实卡片**同尺寸同排版**的灰块：曲库读出来之前先占位，读出来后封面也预载好了，
 * 于是"一进首页就是加载完成的样子"，不再是三段跳变。
 */
@Composable
private fun HomeSectionSkeleton(title: String) {
    val c = LocalOrganic.current
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(title, style = heading(20), modifier = Modifier.padding(horizontal = 20.dp))
        Row(
            Modifier.padding(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            repeat(3) {
                Column(Modifier.width(106.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    Box(
                        Modifier.size(106.dp).clip(RoundedCornerShape(8.dp)).background(c.n200),
                    )
                    Box(
                        Modifier.height(12.dp).fillMaxWidth(0.85f)
                            .clip(RoundedCornerShape(6.dp)).background(c.n200),
                    )
                    Box(
                        Modifier.height(10.dp).fillMaxWidth(0.55f)
                            .clip(RoundedCornerShape(5.dp)).background(c.n200),
                    )
                }
            }
        }
    }
}
