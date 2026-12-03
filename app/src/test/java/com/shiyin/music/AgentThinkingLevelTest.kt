package com.shiyin.music

import com.shiyin.music.data.ai.AgentAttachment
import com.shiyin.music.data.ai.AgentThinkingLevel
import com.shiyin.music.data.ai.agentAttachmentRequestText
import org.junit.Assert.assertEquals
import org.junit.Test

class AgentThinkingLevelTest {
    @Test
    fun `五档固定且映射到递增真实请求预算`() {
        assertEquals(listOf("Low", "Medium", "High", "xHigh", "Max"), AgentThinkingLevel.entries.map { it.label })
        assertEquals(listOf(2048, 4096, 6144, 8192, 12288), AgentThinkingLevel.entries.map { it.maxTokens })
        assertEquals(AgentThinkingLevel.Medium, AgentThinkingLevel.fromOrdinal(99))
    }

    @Test
    fun `文档正文只拼进模型请求不污染用户气泡`() {
        val document = AgentAttachment(
            id = "d", kind = AgentAttachment.Kind.TEXT, displayName = "notes.txt",
            mimeType = "text/plain", sizeBytes = 20, pageDataUrls = emptyList(),
            textContent = "第一段\n第二段",
        )
        assertEquals(
            "总结这份文档\n\n[文件「notes.txt」正文]\n第一段\n第二段",
            agentAttachmentRequestText("总结这份文档", listOf(document)),
        )
    }

    @Test
    fun `历史附件与正文文档同时降级`() {
        val oldImage = AgentAttachment(
            id = "i", kind = AgentAttachment.Kind.IMAGE, displayName = "photo.jpg",
            mimeType = "image/jpeg", sizeBytes = 1, pageDataUrls = emptyList(),
        )
        val document = AgentAttachment(
            id = "d", kind = AgentAttachment.Kind.TEXT, displayName = "old.txt",
            mimeType = "text/plain", sizeBytes = 1, pageDataUrls = emptyList(),
            textContent = "正文",
        )
        assertEquals(
            "看这张\n[附件: 图片「photo.jpg」]\n\n[文件「old.txt」正文]\n正文",
            agentAttachmentRequestText("看这张", listOf(oldImage, document)),
        )
    }
}
