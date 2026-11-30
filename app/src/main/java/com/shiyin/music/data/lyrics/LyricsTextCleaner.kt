package com.shiyin.music.data.lyrics

/** 联网歌词导入前的保守清洗：只处理确定的外壳与整行网站推广，不猜删歌词正文。 */
object LyricsTextCleaner {
    private val sourceLines = Regex(
        """^(?:歌词|本歌词|文本歌词)?(?:来源|转自|转载|来自|网站|网址|下载|版权归属|版权归)\s*[:：]?\s*.*$""",
        RegexOption.IGNORE_CASE,
    )
    private val promotionLines = Regex(
        """^(?:感谢(?:支持|访问)|欢迎(?:访问|来到)|更多精彩|请关注|扫码|本站|www\.|https?://).*$""",
        RegexOption.IGNORE_CASE,
    )
    private val knownSiteLines = Regex(
        """^(?:歌词|LRC歌词)?(?:由|来自)?\s*(?:歌词迷|歌词网|歌词吧|网易云音乐|QQ音乐|酷狗音乐|酷我音乐|Musixmatch|Genius)(?:提供|整理|制作|歌词网)?\s*$""",
        RegexOption.IGNORE_CASE,
    )

    fun clean(text: String): String {
        val stripped = text.trim().removePrefix("```lrc").removePrefix("```LRC")
            .removePrefix("```text").removePrefix("```").removeSuffix("```").trim()
        return stripped.lines().map { it.trimEnd() }
            .filterNot { line ->
                val s = line.trim()
                s.isNotEmpty() && (sourceLines.matches(s) || promotionLines.matches(s) || knownSiteLines.matches(s))
            }
            .joinToString("\n").trim()
    }
}
