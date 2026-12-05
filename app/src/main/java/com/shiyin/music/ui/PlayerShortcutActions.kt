package com.shiyin.music.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.ui.graphics.vector.ImageVector
import com.shiyin.music.ui.icons.Lucide

/** 播放页底栏中间可配置的快捷动作。图标与「歌曲更多菜单」逐项一致。 */
enum class PlayerShortcutAction(val id: String, val label: String, val icon: ImageVector) {
    INFO("info", "歌曲信息", Lucide.InfoSquare),
    SAVE_TO_PLAYLIST("save_playlist", "保存到歌单", Lucide.ListPlus),
    ALBUM("album", "查看专辑", Lucide.Disc),
    ARTIST("artist", "查看歌手", Lucide.User),
    SLEEP("sleep", "睡眠定时", Lucide.Clock),
    SPEED("speed", "播放速度", Icons.Filled.Speed),
    KEY("key", "升降 Key", Lucide.ClefTreble),
    KARAOKE("karaoke", "伴唱", Lucide.MicVocal),
    LYRICS_SOURCE("lyrics_source", "歌词来源", Lucide.Captions),
    HIDE_TRACK("hide_track", "隐藏此曲", Icons.Filled.VisibilityOff);

    companion object {
        fun fromId(id: String): PlayerShortcutAction? = entries.firstOrNull { it.id == id }
        fun decode(raw: String): List<PlayerShortcutAction> {
            // 显式空串 = 用户主动全不选（0 个快捷按钮），与"缺省值"区分：
            // 缺省由 SettingsStore 的默认值 "info" 兜底，不会走到这里。
            if (raw.isBlank()) return emptyList()
            return raw.split(',').mapNotNull { fromId(it.trim()) }.distinct().take(4)
        }
        fun encode(list: List<PlayerShortcutAction>): String = list.joinToString(",") { it.id }
    }
}
