package com.shiyin.music.data.ai

import com.shiyin.music.data.Track

/** 歌词任务的本地目标锁定：曲名与歌手来自曲库，模型不能凭记忆换掉。 */
internal object LyricsTargetResolver {

    /** 用户消息里点出的歌名；《歌名》与“歌名这首歌”都识别。 */
    fun titleHint(userText: String): String? {
        val quoted = Regex("""《([^》]{1,48})》""").find(userText)?.groupValues?.get(1)
        if (!quoted.isNullOrBlank()) return quoted.trim()
        return Regex("""([\p{L}\p{N}]{2,32})这首歌""").find(userText)
            ?.groupValues?.get(1)?.trim()?.takeIf { it.isNotBlank() }
    }

    /**
     * 本地有且只有一个可信目标时生成锁定上下文。多首同名不猜，留给澄清；
     * 本地没有就返回 null，不影响“当前播放”原有兜底。
     */
    fun lockContext(userText: String, search: (String) -> List<Track>): String? {
        if (!Regex("歌词|lrc|lyrics", RegexOption.IGNORE_CASE).containsMatchIn(userText)) return null
        val title = titleHint(userText) ?: return null
        val target = search(title).singleOrNull() ?: return null
        return "[本地歌词目标] 《${target.title}》 — ${target.artist} · 专辑《${target.album}》。这是本轮唯一歌词目标；重试、联网搜索和保存都必须沿用，不得换成其他歌手或同名歌曲。"
    }
}
