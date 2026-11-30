package com.shiyin.music.data.lyrics

/**
 * v1.3.x: agent websearch 歌词输出的内容守卫。
 *
 * 背景:LLM 拒绝回答时输出"抱歉,我无法提供歌词,因为版权…"——这段话会被
 * LrcParser 解析成"一行纯文本歌词"并当歌词导入(真机实测"AI 把道歉信显示
 * 成歌词")。模型的解释性长段落同理。这里在导入前做两层校验:
 *  ① 拒绝语识别 → 直接失败
 *  ② 歌词形态校验(多行短行结构) → 非歌词形态拒绝导入
 */
object LlmLyricsGuard {

    private val timestampLine = Regex("""^\s*\[\d{1,3}:\d{1,2}(?:[.:]\d{1,3})?]""")

    fun syncedLyricLineCount(text: String): Int = text.lines().count { timestampLine.containsMatchIn(it) }

    /** 至少四行带时间戳才算一份可用的同步 LRC，避免把页面里零散时间当歌词。 */
    fun hasSyncedLyrics(text: String): Boolean = syncedLyricLineCount(text) >= 4

    /** 从网页原文里提取可核验的同步 LRC；不足四行时间戳就返回 null，不用猜补。 */
    fun syncedLyricsText(text: String): String? {
        val kept = text.lines().map { it.trimEnd() }.filter { line ->
            val s = line.trim()
            s.isNotEmpty() && (
                timestampLine.containsMatchIn(s) ||
                    Regex("""^\[(?:ti|ar|al|by|offset|length)\s*:""", RegexOption.IGNORE_CASE).containsMatchIn(s)
                )
        }
        return kept.takeIf { syncedLyricLineCount(it.joinToString("\n")) >= 4 }?.joinToString("\n")
    }

    /**
     * 写入前的最后一道事实边界：拒绝明显的跨曲目拼接、歌词说明/续写提示和
     * 非单调时间轴。文本守卫不能证明整首歌词正确，只把能识别的可疑文本挡在库外。
     */
    fun trackRelevanceIssue(text: String, title: String, artist: String): String? {
        val lines = text.lines().map { it.trim() }.filter { it.isNotEmpty() }
        val otherSongHeading = Regex(
            """^\s*(?:[-—=*#]+\s*)?(?:歌曲|歌名|下一首|另一首|Song|Title)\s*[:：]""",
            RegexOption.IGNORE_CASE,
        )
        val continuation = Regex(
            """^(?:以下是|以下为|以下是续写|接上一首|继续歌词|补全歌词|根据记忆|希望这首)""",
        )
        lines.forEach { line ->
            val plain = line.replace(Regex("""^(?:\[\d{1,3}:\d{1,2}(?:[.:]\d{1,3})?])+"""), "").trim()
            if (otherSongHeading.containsMatchIn(plain)) return "歌词里混入了其他歌曲的段落，已停止保存。"
            if (continuation.containsMatchIn(plain)) return "歌词里混入了说明或续写内容，已停止保存。"
        }
        val targetArtistKey = artist.lowercase().filter { it.isLetterOrDigit() }
        val lrcArtists = Regex("""^\[ar:([^]]+)]""", RegexOption.IGNORE_CASE)
            .findAll(text).map { it.groupValues[1].lowercase().filter(Char::isLetterOrDigit) }.toList()
        if (targetArtistKey.isNotBlank() && lrcArtists.isNotEmpty() &&
            lrcArtists.none { it.contains(targetArtistKey) || targetArtistKey.contains(it) }) {
            return "歌词署名与当前歌手不一致，已停止保存。"
        }
        val times = lines.mapNotNull { line ->
            Regex("""^\[(\d{1,3}):(\d{1,2})(?:[.:](\d{1,3}))?]""").find(line)?.let {
                it.groupValues[1].toLong() * 60_000 + it.groupValues[2].toLong() * 1_000
            }
        }
        if (times.size >= 4 && times.zipWithNext().count { (a, b) -> b < a } >= 2) {
            return "歌词时间轴多次倒退，疑似拼接了不同歌曲，已停止保存。"
        }
        return null
    }

    /**
     * 只用本轮 Tavily 来源做证据核验：先从来源里选出与目标曲名/歌手相关的候选页，
     * 再要求保存文本的绝大多数行能在该来源原文里找到。规则不绑定任何歌曲。
     */
    private fun evidenceKey(s: String) = com.shiyin.music.data.search.FuzzySearch.normalize(s)
        .filter { it.isLetterOrDigit() }

    fun bestEvidenceSource(
        title: String,
        artist: String,
        sources: List<com.shiyin.music.data.ai.TavilyService.SearchSource>,
        preferredUrl: String? = null,
    ): com.shiyin.music.data.ai.TavilyService.SearchSource? {
        val titleKey = evidenceKey(title)
        val artistKey = evidenceKey(artist)
        return sources.map { source ->
            val rawEvidence = source.title + "\n" + source.content + "\n" + source.rawContent
            val evidence = evidenceKey(rawEvidence)
            var score = 0
            if (titleKey.isNotBlank() && evidence.contains(titleKey)) score += 3
            if (artistKey.isNotBlank() && evidence.contains(artistKey)) score += 2
            if (hasSyncedLyrics(rawEvidence)) score += 4
            if (preferredUrl != null && source.url == preferredUrl) score += 10
            source to score
        }.filter {
            // 同名不同歌手是最常见的错配；歌手未知时才退回曲名+正文核验。
            it.second >= if (artistKey.isBlank()) 3 else 5
        }.maxByOrNull { it.second }?.first
    }

    /** 本轮证据里是否已有同一目标歌曲的同步 LRC；有则纯文字只能作为说明，不能抢先落库。 */
    fun hasSyncedEvidence(
        title: String,
        artist: String,
        sources: List<com.shiyin.music.data.ai.TavilyService.SearchSource>,
    ): Boolean = sources.any { source ->
        val evidence = source.title + "\n" + source.content + "\n" + source.rawContent
        hasSyncedLyrics(evidence) && bestEvidenceSource(title, artist, listOf(source)) != null
    }

    fun sourceGroundingIssue(
        text: String,
        title: String,
        artist: String,
        sources: List<com.shiyin.music.data.ai.TavilyService.SearchSource>,
        preferredUrl: String? = null,
    ): String? {
        if (sources.isEmpty()) return "没有可核验的网页来源，未保存歌词。"
        val source = bestEvidenceSource(title, artist, sources, preferredUrl)
            ?: return "网页来源与《$title》（$artist）对不上，未保存歌词。"
        if (preferredUrl != null && source.url != preferredUrl) return "保存文本不是来自刚读取的指定网页，未保存歌词。"
        val evidence = evidenceKey(source.title + "\n" + source.content + "\n" + source.rawContent)
        val lines = text.lines().map { line ->
            line.replace(Regex("""^(?:\[\d{1,3}:\d{1,2}(?:[.:]\d{1,3})?])+"""), "").trim()
        }.filter { it.isNotEmpty() && !it.startsWith("[", true) }
        val checked = lines.mapNotNull { line ->
            val normalized = evidenceKey(line)
            normalized.takeIf { it.length >= 2 }?.let { it to evidence.contains(it) }
        }
        if (checked.isEmpty()) return "歌词没有可用于来源核验的正文，未保存。"
        val matched = checked.count { it.second }
        val minimum = if (source.rawContent.isNotBlank()) 0.85 else 0.60
        if (matched.toDouble() / checked.size < minimum) {
            return "保存内容与来源网页重合度不足（$matched/${checked.size} 行），疑似拼接或续写，未保存。"
        }
        return null
    }

    /** 拒绝语特征——模型说"我不给"的各种措辞(中英)。 */
    private val REFUSAL_PATTERNS = listOf(
        Regex("""抱歉|对不起|不好意思"""),
        Regex("""无法|不能|没办法|不予"""),
        Regex("""(提供|提供不了|生成|给出|复制|分享|展示)(歌词|完整歌词)"""),
        Regex("""(?i)(I can'?t|I cannot|I'm unable|sorry)[^.。!?！？]{0,40}(lyrics?|song)"""),
        Regex("""(?i)copyright|版权|受版权"""),
        Regex("""(?i)I (can only|apologize)"""),
    )

    /** 拒绝语判定:前 120 字符内命中 ≥2 个特征(拒绝语几乎总在开头)。 */
    fun isRefusal(text: String): Boolean {
        val head = text.take(120)
        return REFUSAL_PATTERNS.count { it.containsMatchIn(head) } >= 2
    }

    /** 失败原因里给用户看的拒绝语摘要(首句,截断)。 */
    fun refusalSummary(text: String): String {
        val first = text.lineSequence().firstOrNull { it.isNotBlank() }?.trim() ?: ""
        return first.take(40).ifEmpty { "模型拒绝了请求" }
    }

    /**
     * 歌词形态校验。真歌词的结构特征(与来源无关):
     *  - 行数 ≥ 4(歌一句一行,几行成段;单句/两行必不是歌)
     *  - 行长短:中位行长 ≤ 40 字符(副歌重复段、标点行也短)
     *  - 带时间戳([mm:ss.xx])直接放行(结构化 LRC 不可能是解释段落)
     * 解释性段落的特征恰恰相反:行数少、单行超长、无时间戳。
     */
    fun looksLikeLyrics(text: String): Boolean {
        val lines = text.lines().map { it.trim() }.filter { it.isNotEmpty() }
        if (lines.isEmpty()) return false
        // 有 ≥4 个时间戳行 → 结构化 LRC,放行
        val tagged = lines.count { it.contains(Regex("""\[\d{1,3}:\d{1,2}[.:]?\d{0,3}]""")) }
        if (tagged >= 4) return true
        if (lines.size < 4) return false
        val sorted = lines.map { it.length }.sorted()
        val median = sorted[sorted.size / 2]
        return median <= 40
    }
}
