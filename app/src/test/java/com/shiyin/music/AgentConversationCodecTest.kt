package com.shiyin.music

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

/**
 * v1.3.9: 对话历史反序列化 —— 锁死「点击历史对话闪退」。
 *
 * 根因:Gson 用 Unsafe 分配对象、不执行构造器,JSON 里缺失的字段(旧构建写的行、
 * 或后加的 processHistory/steps)会被置成 null 塞进 Kotlin 非空属性;UI 直接读
 * `msg.processHistory.size` / `msg.text` 即 NPE 崩溃。decodeAgentMessages 负责净化。
 */
class AgentConversationCodecTest {

    @Test
    fun `缺少 processHistory 与 steps 的旧行不会产生 null 字段`() {
        val oldJson = """[{"role":"user","text":"你好"},{"role":"agent","text":"回复"}]"""
        val msgs = decodeAgentMessages(oldJson)
        assertEquals(2, msgs.size)
        assertEquals("你好", msgs[0].text)
        // 关键:非空,UI 读 .size 不会 NPE
        assertNotNull(msgs[0].processHistory)
        assertEquals(0, msgs[0].processHistory.size)
        assertNotNull(msgs[0].text)
    }

    @Test
    fun `非法或空 JSON 返回空列表而不是抛异常`() {
        assertEquals(0, decodeAgentMessages("not a json").size)
        assertEquals(0, decodeAgentMessages("").size)
    }

    @Test
    fun `字段缺失时给出兜底值`() {
        val msgs = decodeAgentMessages("""[{"thinkingMs":1234}]""")
        assertEquals(1, msgs.size)
        assertEquals("agent", msgs[0].role)
        assertEquals("", msgs[0].text)
        assertEquals(1234L, msgs[0].thinkingMs)
    }

    @Test
    fun `完整往返保留步骤与过程历史`() {
        val json = """[{"role":"agent","text":"ok","steps":[{"id":"fetch","label":"联网","status":"DONE"}],
            "processHistory":[{"type":"thinking","label":"已思考（用时 2 秒）","durationMs":2000,"summary":"s"}]}]"""
        val msgs = decodeAgentMessages(json)
        assertEquals(1, msgs.size)
        assertEquals(1, msgs[0].steps?.size)
        assertEquals("fetch", msgs[0].steps?.first()?.id)
        assertEquals(1, msgs[0].processHistory.size)
        assertEquals(2000L, msgs[0].processHistory[0].durationMs)
    }

    @Test
    fun `歌词附件按真实保存结果往返旧消息没有附件`() {
        val json = """[{"role":"agent","text":"已保存","lyrics":{"mediaId":42,"title":"Pretender","artist":"Official髭男dism","source":"联网","savedText":"[00:01.00]第一行\n[00:02.00]第二行","lineCount":2,"success":true}},{"role":"agent","text":"旧消息"}]"""
        val msgs = decodeAgentMessages(json)
        val lyrics = msgs[0].lyrics
        assertEquals(42L, lyrics?.mediaId)
        assertEquals("联网", lyrics?.source)
        assertEquals("[00:01.00]第一行\n[00:02.00]第二行", lyrics?.savedText)
        assertEquals(2, lyrics?.lineCount)
        assertEquals(null, msgs[1].lyrics)
    }

    @Test
    fun `过程历史保留技能真实状态耗时与结果`() {
        val json = """[{"role":"agent","text":"完成","processHistory":[{"id":"skill:save_lyrics:1","type":"skill:save_lyrics","label":"保存找到的歌词","durationMs":321,"status":"DONE","summary":"写入 6 行","detail":"来源：联网"}]}]"""
        val step = decodeAgentMessages(json).single().processHistory.single()
        assertEquals("skill:save_lyrics:1", step.id)
        assertEquals("DONE", step.status)
        assertEquals(321L, step.durationMs)
        assertEquals("来源：联网", step.detail)
    }

    @Test
    fun `旧过程记录没有事件编号也能读取`() {
        val json = """[{"role":"agent","text":"完成","processHistory":[{"type":"web","label":"搜索"}]}]"""
        assertEquals("", decodeAgentMessages(json).single().processHistory.single().id)
    }

    @Test
    fun `真实网页来源保留非 http 链接不展示`() {
        val json = """[{"role":"agent","text":"完成","processHistory":[{"type":"web","label":"搜索","sources":[{"title":"原网页","url":"https://example.com/song"},{"title":"不安全","url":"javascript:alert(1)"}]}]}]"""
        val sources = decodeAgentMessages(json).single().processHistory.single().sources
        assertEquals(1, sources.size)
        assertEquals("https://example.com/song", sources.single().url)
    }

    @Test
    fun `失败歌词结果不会被解码成可展示附件`() {
        val msgs = decodeAgentMessages("""[{"role":"agent","text":"未保存","lyrics":{"mediaId":42,"title":"歌","savedText":"并非写入内容","success":false}}]""")
        assertEquals(null, msgs.single().lyrics)
    }
}
