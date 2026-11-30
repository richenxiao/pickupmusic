package com.shiyin.music.data.ai

import com.google.gson.JsonArray
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 多步工具循环：不是把一次技能摘要当最终回复，而是回灌给模型继续调用。 */
class AgentToolsMultiStepTest {
    private val cfg = LlmProviderConfig(key = "test", displayName = "测试", baseUrl = "https://example.invalid")

    private fun call(id: String, key: String, args: String = "{}") =
        LlmToolResponse(null, listOf(LlmToolCall(id, key, args)), 1, 1, 0, null)
    private fun reply(text: String) = LlmToolResponse(text, emptyList<LlmToolCall>(), 1, 1, 0, null)

    @Test
    fun `内置歌词源无结果后允许联网并保存歌词`() = runBlocking {
        val responses = ArrayDeque(listOf(
            call("fetch-id", "lyrics_fetch"),
            call("web-id", "web_search", """{"query":"Pretender lyrics"}"""),
            call("save-id", "save_lyrics", """{"text":"歌词","source_url":"https://lyrics.example.test/song"}"""),
            reply("已经找到并保存。"),
        ))
        val transcript = mutableListOf<String>()
        var modelCalls = 0
        val executed = mutableListOf<String>()
        val result = AgentTools.dispatch(
            cfg, "key", "找歌词并导入",
            onSkill = { invocation ->
                executed += invocation.key
                AgentEngine.SkillResult(if (invocation.key == "lyrics_fetch") "内置源没有" else "保存成功")
            },
            searchCall = { _, query -> "搜索结果：$query" },
            toolCall = ({ _, messages, _, _, onDelta ->
                modelCalls++
                transcript += messages.toString()
                if (responses.isEmpty()) {
                    transcript += "NO_MORE_RESPONSES"
                    LlmToolResult.Err(null, "test exhausted")
                } else {
                    LlmToolResult.Ok(responses.removeFirst().also {
                        transcript += "response=${it.content.orEmpty()}"
                        it.content?.let { text -> onDelta(text, null) }
                    })
                }
            }),
        )
        assertEquals(listOf("lyrics_fetch", "save_lyrics"), executed)
        assertEquals("保存成功应立即收尾，不再为复述结果多调一次模型", 3, modelCalls)
        assertEquals("保存成功", result.chatReply)
        assertEquals(2, result.skillResults.size)
        assertTrue(result.skillResults.last().success)
        val afterFetch = transcript[2]
        assertTrue("技能结果须回灌且 tool_call_id 配对", afterFetch.contains("fetch-id"))
        assertTrue("fetch 结果应进入第二轮", afterFetch.contains("内置源没有"))
        val afterSearch = transcript.first { it.contains("\"tool_call_id\":\"web-id\"") }
        assertTrue("web 结果应进入后续模型调用", afterSearch.contains("搜索结果：Pretender lyrics"))
    }

    @Test
    fun `技能取消原样穿透不继续调用模型`() = runBlocking {
        var modelCalls = 0
        var cancelled = false
        try {
            AgentTools.dispatch(
                cfg, "key", "找歌词",
                onSkill = { throw CancellationException("stop") },
                toolCall = { _, _, _, _, _ ->
                    modelCalls++
                    LlmToolResult.Ok(call("fetch-id", "lyrics_fetch"))
                },
            )
        } catch (_: CancellationException) { cancelled = true }
        assertTrue(cancelled)
        assertEquals(1, modelCalls)
    }

    @Test
    fun `连续技能调用有独立上限不会无限执行`() = runBlocking {
        var count = 0
        val result = AgentTools.dispatch(
            cfg, "key", "循环",
            onSkill = { count++; AgentEngine.SkillResult("继续") },
            toolCall = { _, _, _, _, _ -> LlmToolResult.Ok(call("id-$count", "lyrics_fetch")) },
        )
        assertTrue(result.failed)
        assertEquals(6, count)
        assertFalse(result.chatReply.orEmpty().contains("成功"))
    }

    @Test
    fun `不传执行回调时保留原单技能返回契约`() = runBlocking {
        val result = AgentTools.dispatch(
            cfg, "key", "查库",
            toolCall = { _, _, _, _, _ -> LlmToolResult.Ok(call("id", "library_query")) },
        )
        assertEquals("library_query", result.skill?.key)
        assertTrue(result.skillResults.isEmpty())
    }
}
