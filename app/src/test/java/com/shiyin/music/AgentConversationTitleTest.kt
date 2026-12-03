package com.shiyin.music

import com.shiyin.music.data.ai.AgentConversationTitle
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AgentConversationTitleTest {
    @Test
    fun `标题去掉包装并保持一行`() {
        assertEquals("查找《落叶归根》歌词", AgentConversationTitle.sanitize("标题：查找《落叶归根》歌词。\n其他解释"))
        assertEquals("识别用户上传图片", AgentConversationTitle.sanitize("「识别用户上传图片」"))
    }

    @Test
    fun `标题过长时截断而非照抄需求`() {
        assertEquals(18, AgentConversationTitle.sanitize("这是一个长度明显超过十八个字的对话标题需要被截断")?.length)
        assertNull(AgentConversationTitle.sanitize(""))
        assertNull(AgentConversationTitle.sanitize(null))
    }
}
