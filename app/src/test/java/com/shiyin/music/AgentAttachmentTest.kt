package com.shiyin.music

import com.google.gson.Gson
import com.shiyin.music.data.ai.AgentAttachment
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * v1.4.x Agent 附件：历史降级 / 编解码 / 视觉模型名单。
 *
 * 发送载荷（base64）不进持久化、不进历史上下文——这两条是 token 与 DB 体积的命根；
 * 缩略图与元数据要能经 Gson 写入 + 字面键名解码完整往返。
 */
class AgentAttachmentTest {

    private fun img(id: String = "a1", pages: List<String> = listOf("data:image/jpeg;base64,AAAA")) =
        AgentAttachment(
            id = id, kind = AgentAttachment.Kind.IMAGE, displayName = "photo.jpg",
            mimeType = "image/jpeg", sizeBytes = 12345L, pageDataUrls = pages,
            thumbDataUrl = "data:image/jpeg;base64,BBBB",
        )

    private fun pdf(id: String = "p1") = AgentAttachment(
        id = id, kind = AgentAttachment.Kind.PDF, displayName = "谱子.pdf",
        mimeType = "application/pdf", sizeBytes = 99999L,
        pageDataUrls = listOf("data:image/jpeg;base64,1", "data:image/jpeg;base64,2"),
        pageCount = 7, thumbDataUrl = "data:image/jpeg;base64,CCCC",
    )

    @Test
    fun `historyLabel 图片与 PDF 文案`() {
        assertEquals("图片「photo.jpg」", img().historyLabel())
        assertEquals("PDF「谱子.pdf」（共7页，已附前2页）", pdf().historyLabel())
    }

    @Test
    fun `持久化剥载荷后 Gson 往返恢复元数据与缩略图`() {
        val msgs = listOf(
            MainViewModel.AgentMessage("user", "看看这张", attachments = listOf(img(), pdf())),
        )
        // 与 persistAgentConversation 同一动作：发送载荷剥掉再写
        val stripped = msgs.map { m ->
            m.copy(attachments = m.attachments.map { it.copy(pageDataUrls = emptyList()) })
        }
        val json = Gson().toJson(stripped)
        val back = decodeAgentMessages(json)
        assertEquals(1, back.size)
        val atts = back[0].attachments
        assertEquals(2, atts.size)
        assertEquals("a1", atts[0].id)
        assertEquals(AgentAttachment.Kind.IMAGE, atts[0].kind)
        assertEquals("photo.jpg", atts[0].displayName)
        assertEquals("data:image/jpeg;base64,BBBB", atts[0].thumbDataUrl)
        assertTrue(atts[0].pageDataUrls.isEmpty())
        assertEquals(7, atts[1].pageCount)
        assertEquals("谱子.pdf", atts[1].displayName)
        assertTrue(atts[1].pageDataUrls.isEmpty())
    }

    @Test
    fun `旧版无附件字段的 JSON 解码不炸`() {
        val json = """[{"role":"user","text":"你好"}]"""
        val back = decodeAgentMessages(json)
        assertEquals(1, back.size)
        assertTrue(back[0].attachments.isEmpty())
    }
}
