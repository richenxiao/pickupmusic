package com.shiyin.music

import com.shiyin.music.data.ai.AgentHistoryGroups
import com.shiyin.music.data.ai.agentAttachmentRequestText
import com.shiyin.music.data.ai.AgentAttachment
import com.shiyin.music.data.db.AgentConversationEntity
import java.util.Calendar
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AgentHistoryGroupsTest {
    private fun atDay(offset: Int, hour: Int = 12): Long = Calendar.getInstance().apply {
        set(2026, Calendar.DECEMBER, 3 + offset, hour, 0, 0); set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    private fun conv(id: String, at: Long, pinned: Int = 0, text: String = "识别这张图片") =
        AgentConversationEntity(
            id = id, title = "图片内容识别", pinned = pinned,
            createdAt = at, updatedAt = at, titleCustom = false, titlePending = false,
            messagesJson = text,
        )

    @Test
    fun `置顶独立于今天昨天与七天分组`() {
        val list = listOf(conv("a", atDay(-20), 1), conv("b", atDay(0)), conv("c", atDay(-1)), conv("d", atDay(-4)))
        val groups = AgentHistoryGroups.grouped(list, atDay(0, 23))
        assertEquals(listOf("置顶", "今天", "昨天", "7 天内"), groups.map { it.first })
        assertEquals("今天", AgentHistoryGroups.section(atDay(0, 0), atDay(0, 23)))
    }

    @Test
    fun `搜索不仅查标题也查对话正文`() {
        val item = conv("a", atDay(0), text = "请查询星野源的第二张专辑")
        assertTrue(AgentHistoryGroups.matches(item, "星野源"))
        assertTrue(AgentHistoryGroups.matches(item, "图片内容"))
        assertTrue(!AgentHistoryGroups.matches(item, "不存在的对象"))
    }

    @Test
    fun `无文字的图片请求先澄清而不是播放或搜索`() {
        val text = agentAttachmentRequestText("", listOf(AgentAttachment(
            "a", AgentAttachment.Kind.IMAGE, "1332.png", "image/png", 1,
            listOf("data:image/jpeg;base64,AA"),
        )))
        assertTrue(text.contains("clarify"))
        assertTrue(text.contains("不要猜测歌曲"))
        assertTrue(text.contains("不要播放、搜索"))
    }
}
