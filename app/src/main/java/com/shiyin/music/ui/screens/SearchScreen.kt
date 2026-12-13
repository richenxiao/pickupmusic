package com.shiyin.music.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import com.shiyin.music.ui.components.clickableNoRipple
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.shiyin.music.MainViewModel
import com.shiyin.music.data.search.FuzzySearch
import com.shiyin.music.ui.components.CoverArt
import com.shiyin.music.ui.components.OIcon
import com.shiyin.music.ui.components.TrackRow
import com.shiyin.music.ui.components.body
import com.shiyin.music.ui.components.coverPalette
import com.shiyin.music.ui.components.heading
import com.shiyin.music.ui.components.shadowSm
import com.shiyin.music.ui.icons.Lucide
import com.shiyin.music.ui.theme.Caprasimo
import com.shiyin.music.ui.theme.Figtree
import com.shiyin.music.ui.theme.LocalOrganic
import java.util.LinkedHashSet

/** v1.3.5: 搜索页歌手匹配下的热门专辑行数据(key=albumKey, plays 仅排序用不展示)。
 *  2026-12-12：artistLabel 用专辑归属口径(albumArtistLabel)，与专辑页头一致。 */
private data class TopAlbumHit(
    val key: String,
    val first: com.shiyin.music.data.Track,
    val typeZh: String,
    val plays: Int,
    val artistLabel: String,
)

@androidx.compose.animation.ExperimentalSharedTransitionApi
@Composable
fun SearchScreen(
    vm: MainViewModel,
) {
    val c = LocalOrganic.current
    val query = vm.q
    val searchDensity = androidx.compose.ui.platform.LocalDensity.current
    // v4.3: fuzzy search — 繁简互通 / 空格灵活 / 编辑距离容错，结果按相关度排序。
    // lib() 带缓存，列表实例不变时 remember 直接命中缓存，输入过程零重复计算。
    val lib = vm.lib()
    val results = remember(query, lib) {
        if (query.isBlank()) emptyList() else FuzzySearch.search(lib, query)
    }
    // v1.2.0 #5: 搜专辑/EP/合集命中折叠成一张专辑卡（不显示专辑歌曲），单曲按曲目行
    // （歌名+歌手）。按 albumId 分组取最高分代表作；单曲与专辑卡按相关度混排。
    val displayItems = remember(results) {
        val grouped = LinkedHashMap<String, FuzzySearch.SearchHit>()
        val singles = ArrayList<FuzzySearch.SearchHit>()
        for (hit in results) {
            val t = hit.track
            val type = vm.albumTypeFor(t.albumId)
            // v1.2.0: 只有专辑名字段命中才折叠成专辑卡；标题/歌手命中按单曲行
            // 显示（露歌名，让人看出为何命中），不再「专辑名无查询词却排在前」。
            // v1.5.0 第三轮（用户）：**强相关才给专辑推荐**——专辑字段需子串及以上
            // 命中（albumBestScore ≥ 800）；模糊(600)/罗马字(0)命中的只按单曲行显示。
            val albumNameHit = hit.albumRanges.isNotEmpty() && hit.albumBestScore >= 800
            if (albumNameHit && t.albumId > 0 && (type == "Album" || type == "EP" || type == "Compilation")) {
                grouped.putIfAbsent("aid:${t.albumId}", hit)
            } else {
                singles.add(hit)
            }
        }
        val items = ArrayList<Pair<FuzzySearch.SearchHit, Boolean>>()
        singles.forEach { items.add(it to false) }
        grouped.values.forEach { items.add(it to true) }
        items.sortedByDescending { it.first.score }
    }
    // v1.2.0 #6: 艺人匹配(置顶行)——搜歌手名时第一个结果是圆头像歌手行,下面再列歌曲
    // v1.3.1: 复用 FuzzySearch 的繁简互通管线——"藤井风"能匹配"藤井風"(繁体)。
    // 2026-12-12 Album/Track 分离：候选池 = 曲目歌手(artistsMap keys) ∪ 全部专辑的
    // **专辑歌手归属**(albumArtistSet)。只当专辑歌手、名下没有曲目的人（合作专辑的
    // 主唱等）也能被搜到；点进歌手页后专辑栏本来就按 albumArtistSet 归属（同一口径），
    // 不会伪造出"曲目歌手"。
    val artistMatch = remember(query, lib) {
        val names = LinkedHashSet(vm.artistsMap().keys)
        for ((_, ts) in vm.albumsMap()) names.addAll(vm.albumArtistSet(ts))
        val keys = names.toList()
        val normQ = com.shiyin.music.data.search.FuzzySearch.normalize(query)
        keys.firstOrNull { com.shiyin.music.data.search.FuzzySearch.normalize(it) == normQ }
            ?: keys.firstOrNull {
                val n = com.shiyin.music.data.search.FuzzySearch.normalize(it)
                n.contains(normQ) || normQ.contains(n)
            }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 22.dp, bottom = 130.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item(key = "title") { Text("搜索", style = heading(30)) }
        item(key = "field") {
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(999.dp))
                    .background(c.surface)
                    .padding(horizontal = 18.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OIcon(Lucide.Search, 18.dp, c.n600)
                BasicTextField(
                    value = vm.q,
                    onValueChange = { vm.q = it },
                    textStyle = body(15f, FontWeight.Normal, c.text).copy(fontFamily = Figtree),
                    cursorBrush = SolidColor(c.accent),
                    singleLine = true,
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(
                        imeAction = androidx.compose.ui.text.input.ImeAction.Search,
                    ),
                    keyboardActions = androidx.compose.foundation.text.KeyboardActions(
                        onSearch = { if (vm.q.isNotBlank()) vm.commitSearch() },
                    ),
                    modifier = Modifier.weight(1f).testTag("search.field"),
                    decorationBox = { inner ->
                        Box {
                            if (vm.q.isEmpty()) {
                                Text("搜索歌曲、歌手", style = body(15f, FontWeight.Normal, c.n500))
                            }
                            inner()
                        }
                    },
                )
                if (vm.q.isNotEmpty()) {
                    Box(
                        Modifier.size(24.dp).clip(CircleShape).clickable { vm.q = "" },
                        contentAlignment = Alignment.Center,
                    ) { OIcon(Lucide.Close, 16.dp, c.n600) }
                }
            }
        }

        if (query.isNotBlank()) {
            if (artistMatch != null) {
                item(key = "artist-top") {
                    val (bg, fg) = coverPalette((artistMatch.hashCode() and 0x7fffffff) % 8 + 1)
                    // 注意：该名字可能只是专辑歌手（artistsMap 无此人）——歌手页现在
                    // 接受这类名字（热门区为空、专辑栏按 albumArtistSet 展示）。
                    val topArtistFlight = "search-top-artist-$artistMatch"
                    val topArtistParticipates = vm.detailFlightKey == topArtistFlight
                    androidx.compose.runtime.DisposableEffect(topArtistFlight) {
                        onDispose {
                            vm.flightSrcRects.remove(topArtistFlight)
                            vm.srcTitleAnchors.remove(topArtistFlight)
                        }
                    }
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                            .clickableNoRipple {
                                vm.commitSearch()
                                vm.openSearchArtistDetail(
                                    artistMatch, topArtistFlight,
                                    56f * searchDensity.density, 28f,
                                )
                            }
                            .padding(horizontal = 4.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(13.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            // 阴影/底色都在 alpha 层里面：flySrcCover 以 graphicsLayer 开头，
                            // 反过来时封面藏了、阴影还在，源位留下一个空心圆框。
                            Modifier.size(56.dp)
                                .flySrcCover(vm, topArtistFlight)
                                .shadowSm(CircleShape).clip(CircleShape).background(bg),
                            contentAlignment = Alignment.Center,
                        ) {
                            ArtistAvatarContent(vm, artistMatch, artistMatch.first().uppercase(), fg, 22f)
                        }
                        Column(Modifier.weight(1f)) {
                            // v1.5.0 第三轮（用户）：歌手行的歌手名也要标出匹配部分——
                            // 搜 You 时，歌手「揽佬SKAIISYOURGOD」里的 you 要高亮。
                            val artistAnnotated = remember(artistMatch, query, c.a600) {
                                buildAnnotatedString {
                                    append(artistMatch)
                                    com.shiyin.music.data.search.FuzzySearch.match(query, artistMatch)
                                        ?.ranges?.forEach { r ->
                                            if (r.first >= 0 && r.last < artistMatch.length) {
                                                addStyle(SpanStyle(color = c.a600, fontWeight = FontWeight.ExtraBold), r.first, r.last + 1)
                                            }
                                        }
                                }
                            }
                            // 2026-11-17：源端真实样式（fontFamily/字重/颜色）。歌手名飞行体两端各按真
                                // 实节点排版，落地帧不再换字体（见 TextAnchor.style）。
                                val topArtistStyle = androidx.compose.runtime.remember(artistMatch) {
                                    androidx.compose.runtime.mutableStateOf<androidx.compose.ui.text.TextStyle?>(null)
                                }
                                Text(
                                artistAnnotated,
                                style = body(15f, FontWeight.Bold, c.text),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                onTextLayout = { topArtistStyle.value = it.layoutInput.style },
                                modifier = Modifier
                                    .then(
                                        if (topArtistParticipates) Modifier.graphicsLayer {
                                            alpha = if (vm.detailTextHiddenKey == topArtistFlight) 0f else 1f
                                        } else Modifier
                                    )
                                    // 源锚点按 flightKey 归档、无条件登记（点击帧即可取到）。
                                    .onGloballyPositioned { coords ->
                                        val b = coords.boundsInRoot()
                                        val a = com.shiyin.music.ui.TextAnchor(
                                            b.left, b.top, b.width, b.height, 15f,
                                            style = topArtistStyle.value,
                                        )
                                        if (vm.srcTitleAnchors[topArtistFlight] != a) {
                                            vm.srcTitleAnchors[topArtistFlight] = a
                                        }
                                    },
                            )
                            Text("歌手", style = body(12.5f, FontWeight.Normal, c.n600), modifier = Modifier.padding(top = 2.dp))
                        }
                        OIcon(Lucide.ChevronRight, 17.dp, c.n400)
                    }
                }
                // v1.3.3: 歌手匹配时,在歌手行下面显示该歌手热度前三的专辑(按播放次数排序),
                // 再往下才是歌曲结果——让用户先看到歌手的热门专辑。
                // v1.3.3b review#B3: 归属口径改与歌手页一致(splitArtists 含该歌手即算,
                // 排除合集)——原 first.artist != artistMatch 精确比对会漏掉所有合作专辑
                // (first.artist="A, B" 搜 A 永远不等)。
                // v1.3.5 排版重做(定调):去掉"热门专辑"标题卡 + 播放次数;一专辑一行
                // (封面 + 名字 + 像 Spotify 那样名字下一行"专辑/EP/单曲 · 歌手名"),
                // 与下方歌曲行同一套行语言,不再三栏挤一排。
                item(key = "artist-albums") {
                    val artistAlbums = vm.albumsMap().entries
                        .mapNotNull { (key, tracks) ->
                            val first = tracks.firstOrNull() ?: return@mapNotNull null
                            // 2026-12-12 分离：归属判据改用 albumArtistSet（与歌手页/音乐库
                            // 同一口径——专辑歌手而非某首曲目的歌手），合作专辑一样归到主唱名下。
                            val owned = artistMatch in vm.albumArtistSet(tracks) &&
                                com.shiyin.music.ui.screens.classifyAlbum(tracks) != com.shiyin.music.ui.screens.AlbumCategory.Compilation
                            if (!owned) return@mapNotNull null
                            // v22: 热度口径 —— 过渡曲（intro/outro 等 ≤60s）不计入，
                            // 否则短曲会把真专辑顶到前面。该值只用于排序，不展示。
                            val heatPlays = tracks.sumOf { vm.heatCountFor(it.id) }
                            val cat = com.shiyin.music.ui.screens.classifyAlbum(tracks)
                            val typeStr = vm.albumTypeFor(first.albumId).ifBlank {
                                when (cat) {
                                    com.shiyin.music.ui.screens.AlbumCategory.Album -> "Album"
                                    com.shiyin.music.ui.screens.AlbumCategory.EP -> "EP"
                                    com.shiyin.music.ui.screens.AlbumCategory.Single -> "Single"
                                    else -> "Album"
                                }
                            }
                            val typeZh = when (typeStr) {
                                "Single" -> "单曲"; "EP" -> "EP"; "Compilation" -> "合集"; else -> "专辑"
                            }
                            TopAlbumHit(key, first, typeZh, heatPlays, vm.albumArtistLabel(tracks))
                        }
                        .sortedByDescending { it.plays }
                        .take(3)
                    Column(Modifier.padding(top = 2.dp)) {
                        for (h in artistAlbums) {
                            val albumFlight = "search-artist-album-${h.key}"
                            val albumParticipates = vm.detailFlightKey == albumFlight
                            androidx.compose.runtime.DisposableEffect(albumFlight) {
                                onDispose {
                                    vm.flightSrcRects.remove(albumFlight)
                                    vm.srcTitleAnchors.remove(albumFlight)
                                    vm.srcArtistAnchors.remove(albumFlight)
                                }
                            }
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    // P8：搜索入口只提供来源描述符，其余走统一覆盖层（不再切 tab）。
                                    .clickableNoRipple {
                                        vm.commitSearch()
                                        vm.openSearchAlbumDetail(h.key, albumFlight)
                                    }
                                    .padding(horizontal = 4.dp, vertical = 6.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                com.shiyin.music.ui.components.CoverArt(
                                    h.first, 46.dp, RoundedCornerShape(8.dp), fontSize = 18,
                                    // 阴影放在 alpha 层**里面**（flySrcCover 以 graphicsLayer 开头）：
                                        // 反过来会让内容藏了、阴影还在 → 起飞后源位留一个空心框。
                                        modifier = Modifier.flySrcCover(vm, albumFlight)
                                        .shadowSm(RoundedCornerShape(8.dp)),
                                )
                                Column(Modifier.weight(1f).flySrcRowText(vm, albumFlight)) {
                                    Text(
                                        h.first.album,
                                        style = body(14f, FontWeight.Bold, c.text),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier
                                            .then(
                                                if (albumParticipates) Modifier.graphicsLayer {
                                                    alpha = if (vm.detailTextHiddenKey == albumFlight) 0f else 1f
                                                } else Modifier
                                            )
                                            .onGloballyPositioned { coords ->
                                                val b = coords.boundsInRoot()
                                                val a = com.shiyin.music.ui.TextAnchor(
                                                    b.left, b.top, b.width, b.height, 14f,
                                                )
                                                if (vm.srcTitleAnchors[albumFlight] != a) {
                                                    vm.srcTitleAnchors[albumFlight] = a
                                                }
                                            },
                                    )
                                    // 前缀与歌手名分开成两个 Text：歌手名要单独登记起点锚点
                                    // （统一飞行层按锚点起飞），合成一个 Text 量不到它自己的框。
                                    Row(Modifier.padding(top = 2.dp)) {
                                        Text(
                                            "${h.typeZh} · ",
                                            style = body(11.5f, FontWeight.Normal, c.n600),
                                            maxLines = 1,
                                        )
                                        Text(
                                            h.artistLabel,
                                            style = body(11.5f, FontWeight.Normal, c.n600),
                                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.flySrcArtist(vm, albumFlight, 11.5f),
                                        )
                                    }
                                }
                                OIcon(Lucide.ChevronRight, 16.dp, c.n400, modifier = Modifier.flySrcRowText(vm, albumFlight))
                            }
                        }
                    }
                }
            }
            item { Text("${displayItems.size} 个结果", style = body(13f, FontWeight.Normal, c.n600)) }
            items(displayItems, key = { it.first.track.id }) { (hit, isAlbum) ->
                val t = hit.track
                if (isAlbum) {
                    // v1.2.0 #5: 专辑卡——专辑名 + 分类·歌手，点击进专辑（不播单曲、不列曲目）
                    val typeStr = vm.albumTypeFor(t.albumId)
                    val typeCn = when (typeStr) { "EP" -> "EP"; "Compilation" -> "合集"; else -> "专辑" }
                    // 2026-10-28：非合辑时走**唯一归属入口**（每首都出现的作者），
                    // 不再用代表曲目的 artist —— 与音乐库/专辑详情同一判据。
                    val artistDisplay = if (typeStr == "Compilation") "多位歌手"
                        else vm.albumArtistLabel(
                            vm.albumOrder(com.shiyin.music.data.albumKeyOf(t.album, t.artist, t.albumId)),
                        )
                    // v1.2.0: 专辑名命中区间高亮（如「伤心早餐店」里的「伤心」）
                    val albumAnnotated = remember(t.album, hit.albumRanges, c) {
                        buildAnnotatedString {
                            append(t.album)
                            for (r in hit.albumRanges) {
                                if (r.first >= 0 && r.last < t.album.length) {
                                    addStyle(SpanStyle(color = c.a600, fontWeight = FontWeight.ExtraBold), r.first, r.last + 1)
                                }
                            }
                        }
                    }
                    val resultAlbumKey =
                        com.shiyin.music.data.albumKeyOf(t.album, t.artist, t.albumId)
                    val resultAlbumFlight = "search-result-album-$resultAlbumKey"
                    val resultAlbumParticipates = vm.detailFlightKey == resultAlbumFlight
                    androidx.compose.runtime.DisposableEffect(resultAlbumFlight) {
                        onDispose {
                            vm.flightSrcRects.remove(resultAlbumFlight)
                            vm.srcTitleAnchors.remove(resultAlbumFlight)
                            vm.srcArtistAnchors.remove(resultAlbumFlight)
                        }
                    }
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                            .clickableNoRipple {
                                vm.commitSearch()
                                vm.openSearchAlbumDetail(resultAlbumKey, resultAlbumFlight)
                            }
                            .padding(horizontal = 4.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(13.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CoverArt(
                            t, 56.dp, RoundedCornerShape(8.dp), fontSize = 22,
                            // 同上：阴影在 alpha 层里面，藏封面时一起消失。
                            modifier = Modifier.flySrcCover(vm, resultAlbumFlight)
                                .shadowSm(RoundedCornerShape(8.dp)),
                        )
                        Column(Modifier.weight(1f).flySrcRowText(vm, resultAlbumFlight)) {
                            Text(
                                albumAnnotated,
                                style = body(15f, FontWeight.Bold, c.text),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier
                                    .then(
                                        if (resultAlbumParticipates) Modifier.graphicsLayer {
                                            alpha = if (vm.detailTextHiddenKey == resultAlbumFlight) 0f else 1f
                                        } else Modifier
                                    )
                                    .onGloballyPositioned { coords ->
                                        val b = coords.boundsInRoot()
                                        val a = com.shiyin.music.ui.TextAnchor(
                                            b.left, b.top, b.width, b.height, 15f,
                                        )
                                        if (vm.srcTitleAnchors[resultAlbumFlight] != a) {
                                            vm.srcTitleAnchors[resultAlbumFlight] = a
                                        }
                                    },
                            )
                            Row(Modifier.padding(top = 2.dp)) {
                                Text(
                                    "$typeCn · ",
                                    style = body(12.5f, FontWeight.Normal, c.n600),
                                    maxLines = 1,
                                )
                                Text(
                                    artistDisplay,
                                    style = body(12.5f, FontWeight.Normal, c.n600),
                                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.flySrcArtist(vm, resultAlbumFlight, 12.5f),
                                )
                            }
                        }
                        OIcon(
                            Lucide.ChevronRight, 17.dp, c.n400,
                            modifier = Modifier.flySrcRowText(vm, resultAlbumFlight),
                        )
                    }
                } else {
                    // v1.2.0 #5: 单曲行只显歌手名（去 folder）
                    TrackRow(
                        track = t,
                        isCurrent = t.id == vm.player.currentId,
                        isPlaying = vm.player.isPlaying,
                        subtitle = t.artist,
                        onClick = { vm.commitSearch(); vm.playFromList(displayItems.map { it.first.track }, t.id) },
                        onLongClick = { vm.trackMenuFor = t.id },
                        coverSize = 42.dp,
                        coverRadius = 13.dp,
                        titleHighlights = hit.titleRanges,
                        subtitleHighlights = hit.artistRanges,
                        trailing = { com.shiyin.music.ui.screens.TrackMenuButton(vm, t) },
                        isHiddenTrack = vm.isHidden(t.id),
                    )
                }
            }
        } else {
            if (vm.searchHistory.isNotEmpty()) {
                item {
                    Row(
                        Modifier.fillMaxWidth().padding(top = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("搜索历史", style = body(14f, FontWeight.ExtraBold, c.text))
                        Text(
                            "清除",
                            style = body(12.5f, FontWeight.Normal, c.n600),
                            modifier = Modifier.clickable { vm.clearSearchHistory() },
                        )
                    }
                }
                item {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(end = 4.dp),
                    ) {
                        items(vm.searchHistory) { term ->
                            Row(
                                Modifier
                                    .clip(RoundedCornerShape(999.dp))
                                    .background(c.surface)
                                    .clickable { vm.q = term }
                                    .padding(horizontal = 14.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                OIcon(Lucide.History, 14.dp, c.n600)
                                Text(term, style = body(13f, FontWeight.Medium, c.text), maxLines = 1)
                            }
                        }
                    }
                }
            }
            item { Text("按文件夹浏览", style = body(14f, FontWeight.ExtraBold, c.text), modifier = Modifier.padding(top = 4.dp)) }
            val folderTiles = vm.foldersMap().entries.toList()
            items(folderTiles.withIndex().chunked(2)) { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(11.dp), modifier = Modifier.padding(bottom = 0.dp)) {
                    row.forEach { (i, e) ->
                        val (bg, fg) = coverPalette(i)
                        Box(Modifier.weight(1f)) {
                            SearchTile(e.key, "${e.value.size} 个文件", bg, fg, circle = false) { vm.q = e.key }
                        }
                    }
                    if (row.size == 1) Spacer(Modifier.weight(1f))
                }
            }
            item { Text("歌手", style = body(14f, FontWeight.ExtraBold, c.text), modifier = Modifier.padding(top = 6.dp)) }
            val artistTiles = vm.artistsMap().entries.toList()
            items(artistTiles.withIndex().chunked(2)) { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(11.dp)) {
                    row.forEach { (i, e) ->
                        val (bg, fg) = coverPalette(i + 1)
                        Box(Modifier.weight(1f)) {
                            SearchTile(
                                e.key, "${e.value.size} 首", bg, fg,
                                circle = true, initial = e.key.first().uppercase(),
                            ) { vm.openArtist(e.key) }
                        }
                    }
                    if (row.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

/**
 * 入口迁移到统一飞行层（v1.5.0 第 5 轮）：源卡只做两件事——按 flightKey 登记起飞矩形、
 * 转场期间把自己藏起来，飞行本体由 DetailOverlayHost 画。
 *
 * 旧的 `sharedElementWithCallerManagedVisibility` 已全部删掉：共享元素覆盖层会把元素内容
 * 自己画一遍，**绕过**外层的 graphicsLayer(alpha=0)，于是终点会多出一份（叠影）。
 */
private fun Modifier.flySrcCover(vm: MainViewModel, flightKey: String): Modifier = this
    .graphicsLayer { alpha = if (vm.detailCoverHiddenKey == flightKey) 0f else 1f }
    .onGloballyPositioned { coords ->
        val b = coords.boundsInRoot()
        val r = androidx.compose.ui.geometry.Rect(b.left, b.top, b.right, b.bottom)
        if (vm.flightSrcRects[flightKey] != r) vm.flightSrcRects[flightKey] = r
    }

/** 文字源锚点：只登记几何（给飞行层画文字用），是否参与由详情侧的 artistFlies 决定。 */
private fun Modifier.flySrcArtist(vm: MainViewModel, flightKey: String, fontSize: Float): Modifier =
    this.onGloballyPositioned { coords ->
        val b = coords.boundsInRoot()
        val a = com.shiyin.music.ui.TextAnchor(b.left, b.top, b.width, b.height, fontSize)
        if (vm.srcArtistAnchors[flightKey] != a) vm.srcArtistAnchors[flightKey] = a
    }

/** 搜索专辑行文字：与飞行的专辑名同帧交接，副标题和箭头不得提前出现。 */
private fun Modifier.flySrcRowText(vm: MainViewModel, flightKey: String): Modifier =
    this.graphicsLayer {
        val early = com.shiyin.music.ui.AnimProbe.has(com.shiyin.music.ui.AnimProbe.INJ_SEARCH_ROW_EARLY)
        alpha = if (!early && vm.detailTextHiddenKey == flightKey) 0f else 1f
        com.shiyin.music.ui.AnimProbe.record(
            "search:row-text",
            mapOf(
                "alpha" to alpha,
                "hidden" to if (vm.detailTextHiddenKey == flightKey) 1f else 0f,
            ),
            text = flightKey,
        )
    }

@Composable
private fun SearchTile(
    name: String,
    sub: String,
    bg: Color,
    fg: Color,
    circle: Boolean,
    initial: String? = null,
    onClick: () -> Unit,
) {
    Box(
        Modifier
            .fillMaxWidth()
            .height(88.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(bg)
            .clickable(onClick = onClick),
    ) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 13.dp)) {
            Text(name, style = body(14.5f, FontWeight.ExtraBold, fg), maxLines = 1)
            Text(
                sub,
                style = body(11.5f, FontWeight.SemiBold, fg.copy(alpha = 0.75f)),
                modifier = Modifier.padding(top = 2.dp),
            )
        }
        // tilted decorative block, bottom-right
        Box(
            Modifier
                .align(Alignment.BottomEnd)
                .offset(x = 14.dp, y = 16.dp)
                .size(64.dp)
                .rotate(22f)
                .clip(if (circle) CircleShape else RoundedCornerShape(16.dp))
                .background(Color.White.copy(alpha = 0.25f)),
            contentAlignment = Alignment.Center,
        ) {
            if (initial != null) {
                Text(
                    initial,
                    fontFamily = Caprasimo,
                    style = body(26f, FontWeight.Normal, fg.copy(alpha = 0.7f)).copy(fontFamily = Caprasimo),
                    modifier = Modifier.rotate(-22f),
                )
            } else {
                OIcon(Lucide.Folder, 26.dp, fg.copy(alpha = 0.7f))
            }
        }
    }
}
