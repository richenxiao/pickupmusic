package com.shiyin.music.data.log

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 用户主动导出的调试现场必须可复盘，但不能把 Key 带出去。 */
class AgentChatDumpToolTrailTest {
    @Test
    fun `包含完整消息与步骤但没有密钥形态`() {
        val json = AgentChatDump.build(
            messages = listOf(
                AgentChatDump.Msg(
                    "user", "https://example.test/song 这个链接有歌词吗", null, emptyList(), null,
                ),
                AgentChatDump.Msg(
                    "agent", "站点被限流，未保存", "thinking secret", listOf("web_fetch:https://example.test/song=FAILED(842ms)"), 3 to 4, thinkingMs = 8420,
                ),
            ),
            toolTrail = listOf("web_fetch:https://example.test/song=FAILED(842ms)"),
            samples = listOf(
                AgentDiag.Sample(
                    1, "web_fetch", "read", false,
                    errorCode = "HTTP 429", webHead = "api_key=tvly-abcdefghijklmnop",
                ),
            ),
            meta = AgentChatDump.Meta(
                "test", "emu", "sdk", "test-provider", "test-model", listOf("web_search", "web_fetch"), true,
            ),
            tsMs = 1,
        )
        assertTrue(json.contains("这个链接有歌词吗"))
        assertTrue(json.contains("web_fetch:https://example.test/song"))
        assertTrue(json.contains("\"thinkingMs\": 8420"))
        assertFalse(json.contains("tvly-abcdefghijklmnop"))
        assertFalse(json.contains("apiKey"))
    }
}
