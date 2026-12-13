package com.shiyin.music.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.shiyin.music.MainViewModel
import com.shiyin.music.data.Track
import com.shiyin.music.data.audio.AudioTechnicalInfo
import com.shiyin.music.data.audio.AudioTechnicalInfoReader
import com.shiyin.music.data.stats.TrackListeningHistory
import com.shiyin.music.ui.components.OIcon
import com.shiyin.music.ui.components.body
import com.shiyin.music.ui.components.rememberCandidateArt
import com.shiyin.music.ui.icons.Lucide
import com.shiyin.music.ui.theme.LocalOrganic
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable
fun TrackInfoSheet(vm: MainViewModel, track: Track) {
    val c = LocalOrganic.current
    val context = androidx.compose.ui.platform.LocalContext.current
    var history by remember(track.id) { mutableStateOf(TrackListeningHistory()) }
    var technical by remember(track.id) { mutableStateOf(AudioTechnicalInfo()) }
    var bpm by remember(track.id) { mutableStateOf<Int?>(null) }
    var bpmLoading by remember(track.id) { mutableStateOf(false) }
    LaunchedEffect(track.id) {
        history = vm.trackListeningHistory(track.id)
        technical = AudioTechnicalInfoReader.read(context, track)
        val tagged = technical.bpm
        if (tagged != null) {
            bpm = tagged
        } else {
            bpm = com.shiyin.music.data.audio.BpmEstimator.cached(context, com.shiyin.music.data.audio.BpmEstimator.cacheKey(track))
            if (bpm == null) {
                bpmLoading = true
                bpm = com.shiyin.music.data.audio.BpmEstimator.estimate(context, track)
                bpmLoading = false
            }
        }
    }
    Column(
        Modifier.fillMaxWidth()
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(Modifier.align(Alignment.CenterHorizontally).size(width = 42.dp, height = 4.dp).clip(RoundedCornerShape(2.dp)).background(c.n400))
        // 2026-12-13 用户复报「三行都要彼此对齐」：主数值行不一定恰好是最高的那一行
        // （18sp vs 20sp 的行高由各自字体度量决定），因此光靠基线对齐不够——两行
        // 各自占位后，下面的辅助行仍会差几像素。
        val firstPeriod = history.firstListenedAt?.let { firstListeningPeriod(it) } ?: "等待第一次有效收听"
        val firstDate = history.firstListenedAt?.let {
            DateTimeFormatter.ofPattern("yyyy.MM.dd HH:mm").withZone(ZoneId.systemDefault()).format(Instant.ofEpochMilli(it))
        } ?: "尚无有效收听记录"
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(c.surface)
                .padding(horizontal = 20.dp, vertical = 16.dp),
        ) {
            Row(Modifier.fillMaxWidth()) {
                Text("第一次听", style = body(11f, FontWeight.Normal, c.n600), modifier = Modifier.weight(1f).padding(end = 16.dp))
                Text("累计播放", style = body(11f, FontWeight.Normal, c.n600), modifier = Modifier.weight(1f))
            }
            Spacer(Modifier.height(4.dp))
            Row(Modifier.fillMaxWidth()) {
                Text(
                    firstPeriod,
                    style = body(18f, FontWeight.Bold, c.text),
                    maxLines = 1,
                    modifier = Modifier.weight(1f).padding(end = 16.dp).alignByBaseline(),
                )
                Text(
                    "${history.playCount}次",
                    style = body(20f, FontWeight.Bold, c.accent),
                    modifier = Modifier.weight(1f).alignByBaseline(),
                )
            }
            Spacer(Modifier.height(4.dp))
            Row(Modifier.fillMaxWidth()) {
                Text(firstDate, style = body(11f, FontWeight.Normal, c.n600), modifier = Modifier.weight(1f).padding(end = 16.dp))
                Text("累计 ${formatChineseDuration(history.totalDurationMs)}", style = body(11f, FontWeight.Normal, c.n600), modifier = Modifier.weight(1f))
            }
        }

        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(c.surface).padding(20.dp)) {
            Text("歌曲详情", style = body(16f, FontWeight.Bold, c.text))
            Spacer(Modifier.height(14.dp))
            InfoRow("歌曲", track.title)
            InfoRow("艺人", track.artist)
            InfoRow("专辑", track.album)
            InfoRow("发行", vm.albumDateOf(track.albumId).takeIf { it.isNotBlank() }?.substringBefore('T') ?: "-")
            InfoRow("BPM", when {
                bpm != null -> "$bpm BPM"
                bpmLoading -> "测算中..."
                else -> "—"
            })
            InfoRow("时长", com.shiyin.music.data.formatDuration(track.durationMs / 1000L))
            Row(Modifier.fillMaxWidth().padding(vertical = 7.dp)) {
                Text("音质：", style = body(13f, FontWeight.Normal, c.n600), modifier = Modifier.padding(top = 4.dp).padding(end = 14.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.weight(1f)) {
                    technical.badges().forEach { badge ->
                        Text(
                            badge,
                            style = body(11f, FontWeight.SemiBold, c.a700),
                            modifier = Modifier.clip(RoundedCornerShape(7.dp)).border(1.dp, c.a700.copy(alpha = .25f), RoundedCornerShape(7.dp)).background(c.bg.copy(alpha = .45f)).padding(horizontal = 7.dp, vertical = 4.dp),
                        )
                    }
                }
            }
        }
        TrackArtistCard(vm, track)
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    val c = LocalOrganic.current
    Row(Modifier.fillMaxWidth().padding(vertical = 7.dp), verticalAlignment = Alignment.Top) {
        Text("$label：", style = body(13f, FontWeight.Normal, c.n600), modifier = Modifier.padding(end = 14.dp))
        Text(value, style = body(13f, FontWeight.Medium, c.text), modifier = Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun TrackArtistCard(vm: MainViewModel, track: Track) {
    val c = LocalOrganic.current
    val artist = track.artist
    LaunchedEffect(artist) { vm.fetchArtistAvatarPerson(artist) }
    val bmp = rememberCandidateArt(vm.artistImage(artist).ifBlank { null }, 300.dp)
    Box(Modifier.fillMaxWidth().aspectRatio(1.22f).clip(RoundedCornerShape(20.dp)).background(c.a900)) {
        if (bmp != null) AvatarCropImage(bmp)
        else Box(Modifier.matchParentSize(), contentAlignment = Alignment.Center) { OIcon(Lucide.User, 68.dp, c.n400) }
        Box(Modifier.matchParentSize().background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = .65f)))))
        Text(artist, style = body(20f, FontWeight.Bold, Color.White), modifier = Modifier.align(Alignment.BottomStart).padding(18.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

fun firstListeningPeriod(timestamp: Long): String = when (Instant.ofEpochMilli(timestamp).atZone(ZoneId.systemDefault()).hour) {
    in 5..8 -> "清晨的时刻"
    in 9..11 -> "上午的时光"
    in 12..13 -> "午后的开始"
    in 14..17 -> "下午的时光"
    in 18..19 -> "傍晚的时刻"
    in 20..22 -> "夜晚的时刻"
    else -> "深夜的时刻"
}
