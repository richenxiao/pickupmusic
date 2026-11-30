package com.shiyin.music.data.ai.skills

import com.shiyin.music.data.ai.AgentEngine
import com.shiyin.music.data.ai.LlmProviderConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * v1.3.10 需求 A27:`save_lyrics` —— 把歌词文本落到**当前曲目**。
 *
 * 补的是"agent 被做成 workflow"的那个能力空洞:内置源(LRCLIB/网易云/LrcShare)搜不到时,
 * 模型本来可以用 web_search 去网上找,但**此前没有任何工具能把找到的歌词保存下来**——
 * 于是它只能回一句"内置源没有此资源"(真机实测:"死死限定住,那就是 workflow 不是 agent")。
 * 有了这个出口,链路才成立:内置源 → 都没有 → web_search 上网找 → save_lyrics 落地 → 说明来源。
 *
 * 只写歌词,且可撤销(歌词本里能删除/换源)——符合"不可逆操作才排除在 Agent 之外"的约定。
 */
object SaveLyricsSkill : AgentEngine.AgentSkill {

    override val key = "save_lyrics"
    override val description =
        "把歌词文本保存到曲库里的指定歌曲；查找和展示歌词不要求先播放。" +
            "没有明确指定歌曲时才默认当前播放曲目；用户给了歌名/歌手/专辑时必须用这些字段在曲库中定位，不得凭印象说不在库里。" +
            "**用在**:你已读取或检索到目标页面正文，并核对曲名和歌手之后——" +
            "text 可留空：系统会从指定 source_url 的本地证据里提取同曲 LRC；只有手动提供 text 时才使用模型给出的原文。优先保存带 [mm:ss.xx] 时间戳的 LRC；只有本轮确实没有 LRC 时才用纯文本。 " +
            "只保存目标曲名和歌手对应的真实歌词：严禁混入其他歌曲、跨网页拼接、凭记忆续写或用常识估算时间戳。" +
            "资料缺少某段时必须说缺少，不能编造；source_url 必须填实际取得该歌词的网页 URL，source 只写网站名。无法确认匹配时不要调用本工具。"
    override val parameters = """
        {"type":"object","properties":{
          "text":{"type":"string","description":"歌词原文；优先 LRC 带 [mm:ss.xx] 时间戳，只有本轮没有 LRC 时才用纯文本"},
          "source":{"type":"string","description":"来源标签,显示在歌词卡片(如 网站名)"},
          "source_url":{"type":"string","description":"实际取得这段歌词的网页 URL，必须来自本轮搜索或网页读取结果"},
          "title":{"type":"string","description":"要保存到的歌曲名；只有明确指定当前歌曲时才留空"},
          "artist":{"type":"string","description":"目标歌曲歌手，可选但强烈建议填写"},
          "album":{"type":"string","description":"目标歌曲所属专辑，可选，用于进一步精确匹配"}
        },"required":["source_url"]}
    """.trimIndent()

    override fun panelSteps(args: Map<String, String>) =
        listOf(AgentEngine.PanelStep("save", "保存找到的歌词"))

    override suspend fun execute(
        ctx: AgentEngine.SkillContext,
        args: Map<String, String>,
        config: LlmProviderConfig,
        tavilyKey: String,
        onStep: (String, AgentEngine.StepStatus) -> Unit,
    ): AgentEngine.SkillResult = withContext(Dispatchers.IO) {
        onStep("save", AgentEngine.StepStatus.RUNNING)
        fun fail(msg: String): AgentEngine.SkillResult {
            onStep("save", AgentEngine.StepStatus.FAILED)
            return AgentEngine.SkillResult(msg, success = false)
        }

        val title = args["title"]?.trim().orEmpty()
        val track = if (title.isBlank()) {
            ctx.currentTrack() ?: return@withContext fail("没有指定要保存到哪首歌，曲库中也未能确定目标。")
        } else {
            val candidates = AgentLibrarySearch.resolve(ctx, config, title, 12)
            val artist = args["artist"]?.trim().orEmpty()
            val album = args["album"]?.trim().orEmpty()
            fun normalized(s: String) = com.shiyin.music.data.search.FuzzySearch.normalize(s).filter { it.isLetterOrDigit() }
            val albumMatches = if (album.isBlank()) candidates else candidates.filter {
                normalized(it.album) == normalized(album)
            }
            if (album.isNotBlank() && albumMatches.isEmpty()) return@withContext fail(
                "曲库中没有找到《$title》所属专辑《$album》的对应条目，未保存。",
            )
            val artistMatches = if (artist.isBlank()) albumMatches else albumMatches.filter {
                normalized(it.artist).contains(normalized(artist))
            }
            artistMatches.singleOrNull() ?: return@withContext fail(
                if (candidates.isEmpty()) "曲库中未找到「$title」，无法确定保存目标；未保存。"
                else "曲库中「$title」的目标不唯一或与歌手/专辑不符，未保存；请指定歌手和专辑。",
            )
        }
        val preferredUrl = com.shiyin.music.data.ai.TavilyService.validHttpUrl(args["source_url"].orEmpty())
        if (preferredUrl == null) {
            return@withContext fail("没有提供实际读取歌词的网页链接，未保存。请先读取完整网页再核对保存。")
        }
        val evidenceSource = com.shiyin.music.data.lyrics.LlmLyricsGuard.bestEvidenceSource(
            track.title, track.artist, ctx.webEvidenceSources(), preferredUrl,
        )?.takeIf { it.url == preferredUrl }
            ?: return@withContext fail("指定网页与《${track.title}》（${track.artist}）对不上，未保存歌词。请换词搜索或读取其他候选页，不要用错歌凑数。")
        val explicitText = args["text"]?.trim().orEmpty()
        val text = com.shiyin.music.data.lyrics.LyricsTextCleaner.clean(
            if (explicitText.isNotBlank()) explicitText else {
                com.shiyin.music.data.lyrics.LlmLyricsGuard.syncedLyricsText(evidenceSource.rawContent)
                    ?: return@withContext fail("这个来源里没有可提取的时间戳歌词，未保存。请提供歌词原文，或换带 LRC 的来源。")
            },
        )
        com.shiyin.music.data.lyrics.LlmLyricsGuard.trackRelevanceIssue(text, track.title, track.artist)
            ?.let { return@withContext fail(it) }
        com.shiyin.music.data.lyrics.LlmLyricsGuard.sourceGroundingIssue(
            text, track.title, track.artist, listOf(evidenceSource), preferredUrl,
        )?.let { return@withContext fail(it) }
        if (!com.shiyin.music.data.lyrics.LlmLyricsGuard.hasSyncedLyrics(text) &&
            com.shiyin.music.data.lyrics.LlmLyricsGuard.hasSyncedEvidence(
                track.title, track.artist, ctx.webEvidenceSources(),
            )
        ) {
            return@withContext fail("本轮已经找到同一歌曲带时间戳的 LRC，请优先读取并保存 LRC；确实没有 LRC 时才保存纯文字。")
        }
        if (text.length < 10) return@withContext fail("拿到的歌词内容太短,我没敢当歌词保存。")
        if (com.shiyin.music.data.lyrics.LlmLyricsGuard.isRefusal(text)) {
            return@withContext fail("搜索到的是拒绝提供歌词的内容,没有保存。")
        }
        if (!com.shiyin.music.data.lyrics.LlmLyricsGuard.looksLikeLyrics(text)) {
            return@withContext fail("这段内容不像歌词,没有保存。")
        }
        val parsed = runCatching { com.shiyin.music.data.lyrics.LrcParser.parse(text) }.getOrNull()
        if (parsed == null || parsed.isEmpty) return@withContext fail("这段内容解析不出歌词行,没有保存。")
        val source = evidenceSource.url.removePrefix("https://").removePrefix("http://").substringBefore('/')
        val outcome = ctx.importLyricsForCurrentTrack(source, text, track.id)
        if (!outcome.success || outcome.savedText.isBlank()) {
            return@withContext fail(outcome.error ?: "歌词没有写入成功,请稍后再试。")
        }
        android.util.Log.i("Agent", "save_lyrics: 《${track.title}》来源=$source ${outcome.lineCount} 行")
        onStep("save", AgentEngine.StepStatus.DONE)
        AgentEngine.SkillResult(
            "已把《${track.title}》的歌词保存到歌词本(来源:$source,${outcome.lineCount} 行)。" +
                "不对的话可以在歌词本里换源或删除。",
            lyrics = outcome,
        )
    }
}
