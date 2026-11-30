package com.shiyin.music.data.ai

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 指定 URL 读取是独立的工具：不能把用户给的网址再拆成关键词搜索。 */
class WebFetchToolTest {
    private val cfg = LlmProviderConfig(key = "test", displayName = "测试", baseUrl = "https://example.invalid")

    private fun call(id: String, key: String, args: String) =
        LlmToolResponse(null, listOf(LlmToolCall(id, key, args)), 1, 1, 0, null)
    private fun reply(text: String) = LlmToolResponse(text, emptyList<LlmToolCall>(), 1, 1, 0, null)

    @Test
    fun `工具结果回显保留 assistant 显式 content 防止严格供应商拒绝`() = runBlocking {
        var first = true
        val transcript = mutableListOf<String>()
        AgentTools.dispatch(
            cfg, "key", "搜索我的瓷这首歌的歌词",
            contextBlock = "[本地歌词目标] 《我的瓷》 — 九维。不得换成李荣浩。",
            searchSourcesCall = { _, _ -> TavilyService.SearchOutcome("【我的瓷】(https://lyrics.example.test/wodeci)", emptyList()) },
            toolCall = { _, messages, _, _, _ ->
                transcript += messages.toString()
                if (first) {
                    first = false
                    LlmToolResult.Ok(call("web-id", AgentTools.WEB_SEARCH, """{"query":"我的瓷 九维 lrc 歌词"}"""))
                } else LlmToolResult.Ok(reply("已找到九维的候选歌词。"))
            },
        )
        assertTrue("必须真正进入工具结果回灌轮：$transcript", transcript.size >= 2)
        assertTrue("实际回显内容：$transcript", transcript[1].contains("\"role\":\"assistant\",\"content\":\"\",\"tool_calls\""))
    }

    @Test
    fun `找到同曲 LRC 且用户要看时直接本地展示不再回灌模型`() = runBlocking {
        val lrc = (1..6).joinToString("\n") { "[00:0$it.00] 第${it}句" }
        var modelCalls = 0
        val result = AgentTools.dispatch(
            cfg, "key", "搜索我的瓷这首歌的歌词，搜索到了给我看一遍。我觉得没问题了再填入本地音乐库的那首歌里面",
            contextBlock = "[本地歌词目标] 《我的瓷》 — 九维。不得换成李荣浩。",
            searchSourcesCall = { _, _ -> TavilyService.SearchOutcome(
                "我的瓷候选", listOf(TavilyService.SearchSource(
                    "我的瓷 - 九维 歌词", "https://lyrics.example.test/wodeci",
                    rawContent = "页面说明\n我的瓷\n九维\n$lrc",
                )),
            ) },
            toolCall = { _, _, _, _, _ ->
                modelCalls++
                LlmToolResult.Ok(call("search", AgentTools.WEB_SEARCH, """{"query":"我的瓷 九维 lrc 歌词"}"""))
            },
        )
        assertEquals(1, modelCalls)
        assertTrue(result.chatReply.orEmpty().contains("[00:06.00] 第6句"))
        assertTrue(result.webSources.single().url.endsWith("/wodeci"))
    }

    @Test
    fun `web_fetch 取到 LRC 且用户要看时同样直接本地展示`() = runBlocking {
        val lrc = (1..6).joinToString("\n") { "[00:0$it.00] 第${it}句" }
        var modelCalls = 0
        val result = AgentTools.dispatch(
            cfg, "key", "把这个页面的歌词给我看一遍 https://lyrics.example.test/wodeci",
            contextBlock = "[本地歌词目标] 《我的瓷》 — 九维。不得换成李荣浩。",
            fetchCall = { _, _ -> TavilyService.ExtractOutcome(
                sources = listOf(TavilyService.SearchSource(
                    "我的瓷 - 九维 歌词", "https://lyrics.example.test/wodeci",
                    rawContent = "页面说明\n我的瓷\n九维\n$lrc",
                )),
            ) },
            toolCall = { _, _, _, _, _ ->
                modelCalls++
                LlmToolResult.Ok(call("fetch", AgentTools.WEB_FETCH, """{"url":"https://lyrics.example.test/wodeci"}"""))
            },
        )
        assertEquals(1, modelCalls)
        assertTrue(result.chatReply.orEmpty().contains("[00:06.00] 第6句"))
    }

    @Test
    fun `来源没有时间戳正文时发给模型的结果不得声称已取到歌词`() = runBlocking {
        val transcript = mutableListOf<String>()
        var first = true
        val result = AgentTools.dispatch(
            cfg, "key", "搜索我的瓷这首歌的歌词",
            contextBlock = "[本地歌词目标] 《我的瓷》 — 九维。",
            searchSourcesCall = { _, _ -> TavilyService.SearchOutcome(
                "只有简介", listOf(TavilyService.SearchSource(
                    "我的瓷 - 九维 介绍页", "https://lyrics.example.test/wodeci",
                    rawContent = "我的瓷是九维专辑趣味小常识里的一首歌，暂无歌词。",
                )),
            ) },
            fetchCall = { _, _ -> TavilyService.ExtractOutcome(error = "无网络") },
            toolCall = { _, messages, _, _, onDelta ->
                transcript += messages.toString()
                if (first) {
                    first = false
                    LlmToolResult.Ok(call("search", AgentTools.WEB_SEARCH, """{"query":"我的瓷 九维 lrc 歌词"}"""))
                } else {
                    onDelta("这些来源没有取到带时间戳的完整歌词，如实说明。", null)
                    LlmToolResult.Ok(reply("这些来源没有取到带时间戳的完整歌词，如实说明。"))
                }
            },
        )
        assertTrue(transcript.size >= 2)
        val toolRound = transcript[1]
        assertFalse("无 LRC 时不得声称正文已保留在本地：$toolRound", toolRound.contains("已保留在本地"))
        assertTrue("必须明示没有取到时间戳正文：$toolRound", toolRound.contains("没有任何一个来源提取到"))
        assertEquals("这些来源没有取到带时间戳的完整歌词，如实说明。", result.chatReply)
    }

    @Test
    fun `本地歌词目标参与自动换词时保留真实歌手`() = runBlocking {
        val queries = mutableListOf<String>()
        var first = true
        AgentTools.dispatch(
            cfg, "key", "搜索我的瓷这首歌的歌词",
            contextBlock = "[本地歌词目标] 《我的瓷》 — 九维。不得换成李荣浩。",
            searchSourcesCall = { _, query ->
                queries += query
                if (queries.size == 1) TavilyService.SearchOutcome(null, emptyList())
                else TavilyService.SearchOutcome("【我的瓷】(https://lyrics.example.test/wodeci)", emptyList())
            },
            toolCall = { _, _, _, _, _ ->
                if (first) {
                    first = false
                    LlmToolResult.Ok(call("search", AgentTools.WEB_SEARCH, """{"query":"我的瓷 九维 lrc 歌词"}"""))
                } else LlmToolResult.Ok(reply("已按九维继续查找。"))
            },
        )
        assertTrue(queries.size >= 2)
        assertTrue("自动换词不得换歌手：$queries", queries.all { !it.contains("李荣浩") })
        assertTrue(queries.any { it.contains("九维") })
    }

    @Test
    fun `强制联网模型只口头答应时必须继续强制工具调用`() = runBlocking {
        val choices = mutableListOf<String>()
        var searchDone = false
        var calls = 0
        val result = AgentTools.dispatch(
            cfg, "key", "测试你从网络获取歌词的能力", forceSearch = true,
            searchSourcesCall = { _, _ ->
                searchDone = true
                TavilyService.SearchOutcome("【雨爱 - 杨丞琳】(https://lyrics.example.test/rain)\n真实歌词正文", emptyList())
            },
            toolCall = { _, _, _, toolChoice, onDelta ->
                calls++
                choices += toolChoice
                when {
                    !searchDone && toolChoice.contains(AgentTools.WEB_SEARCH) && calls > 1 ->
                        LlmToolResult.Ok(call("search", AgentTools.WEB_SEARCH, """{"query":"雨爱 杨丞琳 lrc 歌词"}"""))
                    !searchDone -> {
                        onDelta("我这就去搜。", null)
                        LlmToolResult.Ok(reply("我这就去搜。"))
                    }
                    else -> {
                        onDelta("已从网络读取候选歌词。", null)
                        LlmToolResult.Ok(reply("已从网络读取候选歌词。"))
                    }
                }
            },
        )
        assertTrue("第一轮没有工具时不能结束回合: $choices; reply=${result.chatReply}", calls >= 2)
        assertTrue("后续仍须强制 web_search: $choices", choices[1].contains(AgentTools.WEB_SEARCH))
        assertEquals("已从网络读取候选歌词。", result.chatReply)
    }

    @Test
    fun `强制联网遇到链接时第一轮选择抓页不是关键词搜索`() = runBlocking {
        val choices = mutableListOf<String>()
        AgentTools.dispatch(
            cfg, "key", "https://example.test/song 这个链接有歌词吗", forceSearch = true,
            fetchCall = { _, _ -> TavilyService.ExtractOutcome(error = "目标站点拒绝访问") },
            toolCall = { _, _, _, toolChoice, onDelta ->
                choices += toolChoice
                if (choices.size == 1) {
                    onDelta("已尝试读取。", null)
                    LlmToolResult.Ok(reply("已尝试读取。"))
                } else {
                    LlmToolResult.Ok(call("fetch", AgentTools.WEB_FETCH, """{"url":"https://example.test/song"}"""))
                }
            },
        )
        assertTrue(choices.first().contains(AgentTools.WEB_FETCH))
        assertFalse(choices.first().contains("\"name\":\"web_search\""))
    }

    @Test
    fun `指定页限流后自动换源检索不把失败页当歌词`() = runBlocking {
        val url = "https://sonichits.com/video/example"
        val alternate = "https://lyrics.example.test/alternate"
        val searches = mutableListOf<String>()
        var first = true
        val transcript = mutableListOf<String>()
        AgentTools.dispatch(
            cfg, "key", "读取这个网页的歌词 $url", contextBlock = "[当前歌词目标] 轮回 — 龍胆紫",
            fetchCall = { _, _ -> TavilyService.ExtractOutcome(error = "目标站点返回 429，当前请求被限流；未读到正文，将尝试其他来源。") },
            searchSourcesCall = { _, query ->
                searches += query
                TavilyService.SearchOutcome("【轮回 - 龍胆紫】($alternate)\n真实歌词正文", emptyList())
            },
            toolCall = { _, messages, _, _, onDelta ->
                transcript += messages.toString()
                if (first) {
                    first = false
                    LlmToolResult.Ok(call("fetch", AgentTools.WEB_FETCH, """{"url":"$url"}"""))
                } else {
                    onDelta("指定页被限流，已检查其他来源。", null)
                    LlmToolResult.Ok(reply("指定页被限流，已检查其他来源。"))
                }
            },
        )
        assertTrue(searches.isNotEmpty())
        assertTrue(searches.first().contains("龍胆紫"))
        assertTrue(transcript[1].contains("真实歌词正文"))
        assertTrue(transcript[1].contains("429"))
    }

    @Test
    fun `Tavily 无正文时用 Jina 渲染兜底且保留原始来源 url`() = runBlocking {
        val url = "https://sonichits.com/video/example"
        val outcome = TavilyService.extractDetailed(
            "key", listOf(url),
            tavilyCall = { _, _ -> TavilyService.ExtractOutcome(error = "目标链接读取失败") },
            readerCall = { readerUrl ->
                assertTrue(readerUrl.startsWith("https://r.jina.ai/http"))
                "Title: 轮回 - 龍胆紫\nMarkdown Content:\n一九八九年五月五我出生\n第二句真实歌词"
            },
        )
        assertEquals(url, outcome.sources.single().url)
        assertTrue(outcome.sources.single().rawContent.contains("一九八九年五月五我出生"))
    }

    @Test
    fun `Jina 返回限流错误时如实报告而不是当成歌词`() = runBlocking {
        val outcome = TavilyService.extractDetailed(
            "key", listOf("https://sonichits.com/video/example"),
            tavilyCall = { _, _ -> TavilyService.ExtractOutcome(error = "网页没有提取到可读正文") },
            readerCall = { "Warning: Target URL returned error 429: Too Many Requests\n{\"error\":\"Too many requests\"}" },
        )
        assertTrue(outcome.sources.isEmpty())
        assertTrue(outcome.error.orEmpty().contains("限流") || outcome.error.orEmpty().contains("429"))
    }

    @Test
    fun `明确链接直接抓取原文并按工具调用回灌`() = runBlocking {
        val responses = ArrayDeque(listOf(
            call("fetch-url", AgentTools.WEB_FETCH, """{"url":"https://lyrics.example.test/lunhui"}"""),
            reply("已经读取页面。"),
        ))
        val transcript = mutableListOf<String>()
        val result = AgentTools.dispatch(
            cfg, "key", "读取这个网页 https://lyrics.example.test/lunhui",
            fetchCall = { _, url ->
                TavilyService.ExtractOutcome(listOf(TavilyService.SearchSource(
                    "轮回 - 龍胆紫", url, rawContent = "真实歌词正文",
                )))
            },
            toolCall = { _, messages, tools, _, onDelta ->
                transcript += messages.toString()
                if (responses.size == 2) assertTrue(tools.toString().contains(AgentTools.WEB_FETCH))
                val next = responses.removeFirst()
                next.content?.let { onDelta(it, null) }
                LlmToolResult.Ok(next)
            },
        )
        assertEquals("已经读取页面。", result.chatReply)
        assertTrue(transcript[1].contains("fetch-url"))
        assertEquals("https://lyrics.example.test/lunhui", result.webSources.single().url)
    }

    @Test
    fun `歌词深读优先带时间戳的候选页而不是只看搜索结果顺序`() = runBlocking {
        val plain1 = TavilyService.SearchSource("雨爱 - 杨丞琳 歌词", "https://lyrics.example.test/plain-1")
        val plain2 = TavilyService.SearchSource("雨爱 - 杨丞琳 歌词", "https://lyrics.example.test/plain-2")
        val lrc = TavilyService.SearchSource(
            "雨爱 - 杨丞琳 歌词", "https://lyrics.example.test/lrc",
            rawContent = "[00:01.00]第一句\n[00:02.00]第二句\n[00:03.00]第三句\n[00:04.00]第四句",
        )
        val fetched = mutableListOf<String>()
        var searchDone = false
        AgentTools.dispatch(
            cfg, "key", "给当前歌找歌词",
            searchSourcesCall = { _, _ ->
                searchDone = true
                TavilyService.SearchOutcome("雨爱候选页", listOf(plain1, plain2, lrc))
            },
            fetchCall = { _, url ->
                fetched += url
                TavilyService.ExtractOutcome(listOf(TavilyService.SearchSource("雨爱", url, rawContent = "页面正文")))
            },
            toolCall = { _, _, _, _, onDelta ->
                val next = if (!searchDone) call("search", AgentTools.WEB_SEARCH, """{"query":"雨爱 杨丞琳 lrc 歌词"}""") else reply("已读取候选页。")
                next.content?.let { onDelta(it, null) }
                LlmToolResult.Ok(next)
            },
        )
        assertEquals(listOf("https://lyrics.example.test/lrc", "https://lyrics.example.test/plain-1"), fetched.take(2))
    }

    @Test
    fun `歌词相关查库只回灌给模型继续执行不能直接把曲库清单当最终回复`() = runBlocking {
        var first = true
        val result = AgentTools.dispatch(
            cfg, "key", "帮我找网上寻找雨爱的歌词，并写入这首歌的歌词本中",
            onSkill = { invocation ->
                if (invocation.key == "library_query") {
                    AgentEngine.SkillResult("曲库确认有《雨爱》— 杨丞琳。")
                } else null
            },
            toolCall = { _, messages, _, _, onDelta ->
                if (first) {
                    first = false
                    LlmToolResult.Ok(call("library", "library_query", """{"query":"雨爱"}"""))
                } else {
                    onDelta("已确认目标，继续联网找歌词。", null)
                    LlmToolResult.Ok(reply("已确认目标，继续联网找歌词。"))
                }
            },
        )
        assertFalse(result.skill?.key == "library_query")
        assertEquals("已确认目标，继续联网找歌词。", result.chatReply)
    }

    @Test
    fun `歌词搜索只有摘要时自动深读候选页并让保存拿到实时证据`() = runBlocking {
        val url = "https://lyrics.example.test/lunhui"
        val page = TavilyService.SearchSource("轮回 - 龍胆紫", url, content = "只有摘要", rawContent = "真实歌词正文")
        var evidenceAtSave = emptyList<TavilyService.SearchSource>()
        val transcript = mutableListOf<String>()
        var searchDone = false
        var fetchCalls = 0
        val result = AgentTools.dispatch(
            cfg, "key", "给当前歌找歌词", maxSearchRounds = 3,
            searchSourcesCall = { _, _ ->
                searchDone = true
                TavilyService.SearchOutcome("【轮回】($url)\n只有摘要", listOf(page.copy(rawContent = "")))
            },
            fetchCall = { _, _ ->
                fetchCalls++
                TavilyService.ExtractOutcome(listOf(page))
            },
            onWebEvidence = { evidenceAtSave = it },
            onSkill = { invocation ->
                AgentEngine.SkillResult(if (searchDone && evidenceAtSave.singleOrNull()?.rawContent == "真实歌词正文") "已核验后保存" else "没有完整来源，未保存", success = evidenceAtSave.isNotEmpty())
            },
            toolCall = { _, messages, _, _, onDelta ->
                transcript += messages.toString()
                val next = when {
                    !searchDone -> call("search", AgentTools.WEB_SEARCH, """{"query":"轮回 龍胆紫 lrc 歌词"}""")
                    transcript.none { it.contains("已核验后保存") || it.contains("没有完整来源") } -> call("save", "save_lyrics", """{"text":"真实歌词正文","source_url":"$url"}""")
                    else -> reply("保存结果已核对。")
                }
                next.content?.let { onDelta(it, null) }
                LlmToolResult.Ok(next)
            },
        )
        assertTrue("搜索结果只有摘要时必须自动深读", fetchCalls > 0)
        // 这是纯文本正文（没有时间戳），按事实只能告诉模型"没有提取到时间戳歌词"，
        // 不能说成"正文已保留在本地"；真实证据仍通过 onWebEvidence 交给保存技能。
        assertTrue(transcript[1].contains("没有任何一个来源提取到带时间戳的完整歌词正文"))
        assertTrue("保存成功后必须直接以真实技能结果收尾", result.skillResults.last().success)
        assertEquals("已核验后保存", result.chatReply)
    }

    @Test
    fun `抓取失败如实回传不调用保存`() = runBlocking {
        val responses = ArrayDeque(listOf(
            call("fetch-url", AgentTools.WEB_FETCH, """{"url":"https://lyrics.example.test/empty"}"""),
            reply("网页没有读到歌词。"),
        ))
        val result = AgentTools.dispatch(
            cfg, "key", "读取链接",
            fetchCall = { _, _ -> TavilyService.ExtractOutcome(error = "网页读取超时，请稍后重试。") },
            toolCall = { _, _, _, _, onDelta ->
                val next = responses.removeFirst()
                next.content?.let { onDelta(it, null) }
                LlmToolResult.Ok(next)
            },
        )
        assertEquals("网页没有读到歌词。", result.chatReply)
        assertTrue(result.webSources.isEmpty())
    }

    @Test
    fun `歌词同轮成功保存一次后直接收尾不能重复写入或复述全文`() = runBlocking {
        var saves = 0
        var rounds = 0
        val longLyrics = (1..66).joinToString("\n") { "[00:${(it % 60).toString().padStart(2, '0')}.00]第${it}行" }
        val result = AgentTools.dispatch(
            cfg, "key", "把《权衡中》的歌词保存到歌曲中",
            onSkill = { invocation ->
                if (invocation.key == "save_lyrics") {
                    saves++
                    AgentEngine.SkillResult("已保存《权衡中》的歌词。", success = true)
                } else null
            },
            toolCall = { _, _, _, _, _ ->
                rounds++
                if (rounds == 1) LlmToolResult.Ok(call("save-1", "save_lyrics", """{"title":"权衡中","text":"歌词","source_url":"https://lyrics.example.test/a"}"""))
                else if (rounds == 2) LlmToolResult.Ok(call("save-2", "save_lyrics", """{"title":"权衡中","text":"歌词","source_url":"https://lyrics.example.test/a"}"""))
                else LlmToolResult.Ok(reply("已经保存：\n```lrc\n$longLyrics\n```"))
            },
        )
        assertEquals(1, saves)
        assertEquals("已保存《权衡中》的歌词。", result.chatReply)
    }

    @Test
    fun `保存目标的查库结果只能留在工具轨迹不能成为最终回复`() = runBlocking {
        var first = true
        val result = AgentTools.dispatch(
            cfg, "key", "保存在专辑里面",
            onSkill = { invocation ->
                if (invocation.key == "library_query") {
                    AgentEngine.SkillResult("《权衡中》 — 九维 · 专辑《趣味小常识》")
                } else null
            },
            toolCall = { _, messages, _, _, onDelta ->
                if (first) {
                    first = false
                    LlmToolResult.Ok(call("library", "library_query", """{"query":"权衡中 九维"}"""))
                } else {
                    onDelta("已确认歌曲目标，继续保存。", null)
                    LlmToolResult.Ok(reply("已确认歌曲目标，继续保存。"))
                }
            },
        )
        assertNull(result.skill)
        assertFalse(result.skillResults.isEmpty())
        assertEquals("已确认歌曲目标，继续保存。", result.chatReply)
    }

    @Test
    fun `歌词任务查库结果必须回灌不能替代后续歌词处理`() = runBlocking {
        var first = true
        val transcript = mutableListOf<String>()
        val result = AgentTools.dispatch(
            cfg, "key", "把《发不了了》的歌词保存到《趣味小常识》专辑",
            onSkill = { invocation ->
                if (invocation.key == "library_query") {
                    AgentEngine.SkillResult("曲库确认有《发不了了 (feat. Ijapa)》— 九维，专辑《趣味小常识》。")
                } else null
            },
            toolCall = { _, messages, _, _, onDelta ->
                transcript += messages.toString()
                if (first) {
                    first = false
                    LlmToolResult.Ok(call("library", "library_query", """{"query":"发不了了 九维 趣味小常识"}"""))
                } else {
                    onDelta("已确认保存目标，继续核对歌词来源。", null)
                    LlmToolResult.Ok(reply("已确认保存目标，继续核对歌词来源。"))
                }
            },
        )
        assertNull(result.skill)
        assertTrue(transcript[1].contains("发不了了 (feat. Ijapa)"))
        assertEquals("已确认保存目标，继续核对歌词来源。", result.chatReply)
    }

    @Test
    fun `同轮联网与保存工具的结果都按 id 回灌`() = runBlocking {
        val url = "https://lyrics.example.test/lunhui"
        val page = TavilyService.SearchSource("轮回 - 龍胆紫", url, rawContent = "真实歌词正文")
        val transcript = mutableListOf<String>()
        var first = true
        val result = AgentTools.dispatch(
            cfg, "key", "找歌词并导入",
            fetchCall = { _, _ -> TavilyService.ExtractOutcome(listOf(page)) },
            onSkill = { AgentEngine.SkillResult("保存失败：内容不完整", success = false) },
            toolCall = { _, messages, _, _, onDelta ->
                transcript += messages.toString()
                if (first) {
                    first = false
                    LlmToolResult.Ok(LlmToolResponse(null, listOf(
                        LlmToolCall("fetch-id", AgentTools.WEB_FETCH, """{"url":"$url"}"""),
                        LlmToolCall("save-id", "save_lyrics", """{"text":"真实歌词正文","source_url":"$url"}"""),
                    ), 1, 1, 0, null))
                } else {
                    onDelta("已如实报告未保存。", null)
                    LlmToolResult.Ok(reply("已如实报告未保存。"))
                }
            },
        )
        assertTrue(transcript[1].contains("fetch-id"))
        assertTrue(transcript[1].contains("save-id"))
        assertTrue(transcript[1].contains("保存失败：内容不完整"))
        assertEquals("已如实报告未保存。", result.chatReply)
    }

    @Test
    fun `歌词首轮为空自动保留歌手换完整歌词重试`() = runBlocking {
        val queries = mutableListOf<String>()
        var first = true
        val transcript = mutableListOf<String>()
        AgentTools.dispatch(
            cfg, "key", "给当前歌找歌词", contextBlock = "[当前歌词目标] 轮回 — 龍胆紫",
            searchSourcesCall = { _, query ->
                queries += query
                if (queries.size == 1) TavilyService.SearchOutcome(null, emptyList())
                else TavilyService.SearchOutcome("【轮回 - 龍胆紫】(https://lyrics.example.test/lunhui)\n真实歌词正文", emptyList())
            },
            toolCall = { _, messages, _, _, onDelta ->
                transcript += messages.toString()
                if (first) {
                    first = false
                    LlmToolResult.Ok(call("search", AgentTools.WEB_SEARCH, """{"query":"轮回 龍胆紫 lrc 歌词"}"""))
                } else {
                    onDelta("已换词找到候选。", null)
                    LlmToolResult.Ok(reply("已换词找到候选。"))
                }
            },
        )
        assertEquals(listOf("轮回 龍胆紫 lrc 歌词", "轮回 龍胆紫 完整歌词"), queries)
        assertTrue(transcript[1].contains("真实歌词正文"))
    }

    @Test
    fun `长网页正文回灌不在四千字处截断但仍有硬上限`() = runBlocking {
        val longLyrics = (1..200).joinToString("\n") { "[00:${(it % 60).toString().padStart(2, '0')}.00] 第${it}行真实歌词正文" }
        var first = true
        val transcript = mutableListOf<String>()
        AgentTools.dispatch(
            cfg, "key", "读取长网页",
            fetchCall = { _, url -> TavilyService.ExtractOutcome(listOf(TavilyService.SearchSource("目标歌曲", url, rawContent = longLyrics))) },
            toolCall = { _, messages, _, _, onDelta ->
                transcript += messages.toString()
                if (first) {
                    first = false
                    LlmToolResult.Ok(call("long", AgentTools.WEB_FETCH, """{"url":"https://lyrics.example.test/long"}"""))
                } else {
                    onDelta("已读取。", null)
                    LlmToolResult.Ok(reply("已读取。"))
                }
            },
        )
        assertTrue(transcript[1].contains("第100行真实歌词正文"))
        assertTrue(transcript[1].length < 35_000)
    }

    @Test
    fun `只允许 http https 并限制地址数量与页面长度`() {
        assertEquals("https://example.test/a", TavilyService.validHttpUrl(" https://example.test/a "))
        assertNull(TavilyService.validHttpUrl("file:///sdcard/private"))
        assertNull(TavilyService.validHttpUrl("javascript:alert(1)"))
        assertNull(TavilyService.validHttpUrl("https://user:password@example.test/a"))
        assertTrue(TavilyService.cleanExtractedText("<script>广告</script><p>真实歌词</p>").contains("真实歌词"))
        assertFalse(TavilyService.cleanExtractedText("<script>广告</script>").contains("广告"))
        assertTrue(TavilyService.cleanExtractedText("12345", maxChars = 3).length <= 3)
    }
}
