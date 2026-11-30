package com.shiyin.music.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shiyin.music.MainViewModel
import com.shiyin.music.data.formatDuration
import com.shiyin.music.ui.components.OIcon
import com.shiyin.music.ui.components.body
import com.shiyin.music.ui.components.heading
import com.shiyin.music.ui.components.rememberCandidateArt
import com.shiyin.music.ui.icons.Lucide
import com.shiyin.music.ui.theme.LocalOrganic

/**
 * v4: 收听统计 — Spotify Wrapped-style weekly listening stats.
 * Shows: total listening time, top album, top artist, top track for the current week.
 * Data is aggregated from the play_event table.
 */
@Composable
fun ListeningStatsScreen(vm: MainViewModel) {
    val c = LocalOrganic.current
    // v1.3.8: 计算口径已抽到 data/stats/ListeningStats.kt,与 Agent 的 listening_stats
    // 技能**共用同一实现**——保证用户在统计页与 Agent 两个入口看到的数字是同一件事
    // (口径统一保护的不只是算法一致,还有"两个入口的答案必须是同一件事")。
    var stats by remember { mutableStateOf<com.shiyin.music.data.stats.ListeningOverview?>(null) }
    var statsRevision by androidx.compose.runtime.remember { androidx.compose.runtime.mutableIntStateOf(0) }
    val statsDao = com.shiyin.music.data.db.AppDatabase.get(androidx.compose.ui.platform.LocalContext.current).dao()
    androidx.compose.runtime.LaunchedEffect(Unit) {
        statsDao.playCountFlow().collect { statsRevision++ }
    }

    LaunchedEffect(statsRevision) {
        stats = vm.listeningOverview()
    }

    Column(Modifier.fillMaxSize().background(StatsColors.bg)) {
        Row(
            Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            BackButton { vm.statsOpen = false }
            Text("收听统计", style = heading(22), modifier = Modifier.weight(1f))
        }

        val overview = stats ?: return@Column
        val s = overview.weekly

        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(top = 8.dp, bottom = 156.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) {
            ListeningHeatmap(overview)
            ListeningDurationCard(overview)

            // Top tracks (歌曲最先)
            StatSection("本周最常听的歌曲", s.topTracks) { (mediaId, plays) ->
                val t = vm.trackById(mediaId)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (t != null) {
                        com.shiyin.music.ui.components.CoverArt(t, 44.dp)
                        Column(Modifier.weight(1f)) {
                            Text(t.title, style = body(14f, FontWeight.SemiBold, c.text), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(t.artist, style = body(12f, FontWeight.Normal, c.n500), maxLines = 1)
                        }
                    } else {
                        Text("已删除", style = body(14f, FontWeight.SemiBold, c.n400), modifier = Modifier.weight(1f))
                    }
                    Text("$plays 次", style = body(12f, FontWeight.Bold, c.n500))
                }
            }

            // Top albums
            StatSection("本周最常听的专辑", s.topAlbums) { (key, plays) ->
                val t = vm.lib().firstOrNull { tr ->
                    com.shiyin.music.data.albumKeyOf(tr.album, tr.artist, tr.albumId) == key
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (t != null) {
                        com.shiyin.music.ui.components.CoverArt(t, 44.dp)
                        Column(Modifier.weight(1f)) {
                            Text(t.album, style = body(14f, FontWeight.SemiBold, c.text), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(t.artist, style = body(12f, FontWeight.Normal, c.n500), maxLines = 1)
                        }
                    } else {
                        Text(key, style = body(14f, FontWeight.SemiBold, c.text), modifier = Modifier.weight(1f))
                    }
                    Text("$plays 次", style = body(12f, FontWeight.Bold, c.n500))
                }
            }

            // Top artists (最后)
            StatSection("本周最常听的艺人", s.topArtists) { (artist, plays) ->
                // v4.3: fixed — the inner Row now takes the free weight, so
                // "15 次" keeps its own space instead of being squeezed onto
                // a new line (previously displayed as a wrapped "15 次").
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        // v1.3.0: 显示歌手写真(与歌手页/资料库同一套 override→cache→自动源),
                        // 无写真回退 User 占位图标——此前这里恒为占位图标,写真已获取也不显示。
                        StatsArtistAvatar(vm, artist)
                        Text(artist, style = body(14f, FontWeight.SemiBold, c.text), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    }
                    Text("$plays 次", style = body(12f, FontWeight.Bold, c.n500), maxLines = 1)
                }
            }
        }
    }
}

private object StatsColors {
    val bg = androidx.compose.ui.graphics.Color(0xFFF5E9D3)
    val card = androidx.compose.ui.graphics.Color(0xFFEADBC0)
    val text = androidx.compose.ui.graphics.Color(0xFF24201C)
    val muted = androidx.compose.ui.graphics.Color(0xFF7A6F63)
    val accent = androidx.compose.ui.graphics.Color(0xFFB86832)
    val heat = listOf(0xFFE1D2B7, 0xFFFDE3BA, 0xFFFBC77E, 0xFFFAA543, 0xFFF58216).map { androidx.compose.ui.graphics.Color(it) }
}

fun formatChineseDuration(ms: Long): String {
    val minutes = ms / 60_000L
    val hours = minutes / 60L
    return if (hours > 0) "$hours 小时 ${minutes % 60} 分钟" else "$minutes 分钟"
}

@Composable
private fun ListeningHeatmap(overview: com.shiyin.music.data.stats.ListeningOverview) {
    val year = java.time.LocalDate.now().year
    val grid = remember(year) { com.shiyin.music.data.stats.yearGrid(year) }
    val today = remember { java.time.LocalDate.now() }
    var selected by remember { mutableStateOf(today) }
    val scroll = rememberScrollState()
    LaunchedEffect(scroll.maxValue) { if (scroll.maxValue > 0) scroll.scrollTo(scroll.maxValue) }
    val selectedMs = overview.dailyMs[selected] ?: 0L
    Column(Modifier.fillMaxWidth()) {
        Text("$year 年度收听热力图", style = body(14f, FontWeight.Bold, StatsColors.text))
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth()) {
            // 月份行 21dp + 7 行各 18dp 格 + 4dp 间距，与右侧逐行严格同中线。
            Column(Modifier.padding(top = 21.dp)) {
                repeat(7) { row ->
                    Box(Modifier.height(18.dp).padding(bottom = 0.dp), contentAlignment = Alignment.CenterStart) {
                        if (row == 0 || row == 2 || row == 4 || row == 6) {
                            Text(listOf("一", "三", "五", "日")[row / 2], style = body(10f, FontWeight.Medium, StatsColors.muted), modifier = Modifier.width(16.dp))
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                }
            }
            Column(Modifier.horizontalScroll(scroll).weight(1f)) {
                Box(Modifier.height(21.dp)) {
                    Row {
                        var lastMonth = 0
                        grid.forEach { week ->
                            val month = week.firstNotNullOfOrNull { date -> date }?.monthValue ?: lastMonth
                            Box(Modifier.width(22.dp), contentAlignment = Alignment.BottomStart) {
                                if (month != lastMonth) Text("${month}月", style = body(9f, FontWeight.Normal, StatsColors.muted), maxLines = 1)
                            }
                            lastMonth = month
                        }
                    }
                }
                Row {
                    grid.forEach { week ->
                        Column {
                            week.forEach { date ->
                                val ms = date?.let { overview.dailyMs[it] } ?: 0L
                                Box(
                                    Modifier.padding(bottom = 4.dp, end = 4.dp)
                                        .size(18.dp)
                                        .clip(RoundedCornerShape(5.dp))
                                        .background(if (date == null) androidx.compose.ui.graphics.Color.Transparent else StatsColors.heat[com.shiyin.music.data.stats.heatLevel(ms)])
                                        .then(if (date == null) Modifier else Modifier.clickable { selected = date }),
                                )
                            }
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "${selected.monthValue}月${selected.dayOfMonth}日 · " + if (selectedMs > 0L) "${selectedMs / 60_000L} 分钟" else "当日未收听",
                style = body(11f, FontWeight.Medium, StatsColors.muted),
                modifier = Modifier.weight(1f),
            )
            Text("少", style = body(9f, FontWeight.Normal, StatsColors.muted))
            StatsColors.heat.forEach { color ->
                Box(Modifier.padding(start = 3.dp).size(9.dp).clip(RoundedCornerShape(2.dp)).background(color))
            }
            Text(" 多", style = body(9f, FontWeight.Normal, StatsColors.muted))
        }
    }
}

@Composable
private fun ListeningDurationCard(overview: com.shiyin.music.data.stats.ListeningOverview) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(StatsColors.card).padding(18.dp)) {
        Text("收听时长", style = body(13f, FontWeight.Bold, StatsColors.text))
        Spacer(Modifier.height(18.dp))
        Text("本周", style = body(11f, FontWeight.Medium, StatsColors.muted), modifier = Modifier.align(Alignment.CenterHorizontally))
        Text(formatChineseDuration(overview.weekMs), style = heading(28).copy(color = StatsColors.accent), modifier = Modifier.align(Alignment.CenterHorizontally).padding(top = 5.dp, bottom = 18.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            listOf("今天" to overview.todayMs, "本月" to overview.monthMs).forEach { (label, ms) ->
                Column(Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(androidx.compose.ui.graphics.Color(0xFFE1D1B4)).padding(vertical = 14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(label, style = body(11f, FontWeight.Medium, StatsColors.muted))
                    Text(formatChineseDuration(ms), style = body(14f, FontWeight.Bold, StatsColors.text), modifier = Modifier.padding(top = 5.dp), maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun <T> StatSection(title: String, items: List<Pair<T, Int>>, row: @Composable (Pair<T, Int>) -> Unit) {
    val c = LocalOrganic.current
    if (items.isEmpty()) return
    Column(Modifier.fillMaxWidth()) {
        Text(title, style = body(13f, FontWeight.ExtraBold, StatsColors.text).copy(letterSpacing = 0.5.sp),
            modifier = Modifier.padding(bottom = 8.dp))
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(StatsColors.card).padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            items.forEach { row(it) }
        }
    }
}

/** v1.3.0: 收听统计歌手头像——复用资料库/歌手页的写真加载链(vm.fetchArtistAvatar →
 *  ArtistImageResolver override→cache→自动源,rememberCandidateArt 磁盘缓存出图)。
 *  无写真时保持原 User 占位图标。
 *  v1.3.5: 改用 fetchArtistAvatarPerson(personOnly)——圆框头像不拿专辑封面/banner
 *  兜底(封面横幅塞圆框会把人截成半张,"头像显示不全");经 alias 归一取图(别名合并
 *  的歌手写真存在规范名下,原名查不到 → "写真明明有却占位"的另一半根因)。
 *  v1.3.5: 宽图(背景/横幅类)圆裁时**取上部**——人脸在照片上部,居中裁会把头切掉
 *  (后位歌手"显示不全"的直接原因;前三名碰巧是方图/近方图所以没暴露)。方/竖图
 *  仍居中。 */
@Composable
private fun StatsArtistAvatar(vm: MainViewModel, name: String) {
    val c = LocalOrganic.current
    LaunchedEffect(name) { vm.fetchArtistAvatarPerson(name) }
    // v1.3.10: 加载失败(远端 URL 过期/失效)→ 清缓存重解析,不再永久空框。
    val bmp = rememberCandidateArt(
        vm.artistImage(name).ifBlank { null }, 40.dp,
        onRemoteLoadFailed = { vm.invalidateArtistImage(name, personOnly = true) },
    )
    Box(Modifier.size(40.dp).clip(CircleShape).background(c.n200), contentAlignment = Alignment.Center) {
        if (bmp != null) {
            // 与资料库列表头像同一套裁剪(宽图取上部,方/竖图居中)
            AvatarCropImage(bmp)
        } else {
            OIcon(Lucide.User, 20.dp, c.n600)
        }
    }
}