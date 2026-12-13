package com.shiyin.music.data.ai

import com.shiyin.music.data.db.AgentConversationEntity
import java.util.Calendar

/** 对话标题与历史分组：以用户要办的事命名，而不是把首句换种说法。 */
object AgentConversationTitle {
    const val MAX_CHARS = 18

    fun prompt(firstRequest: String): String = """
你负责给 AI 对话历史写标题。请把用户首条需求概括为能区分这段对话的短名词短语。
好的示例：「曲目排序任务准备」「星野源第二专辑查询」「图片内容识别」「阅读PDF文档」。
不要照抄用户原话，不要写「用户要求」「我想」「请帮我」「你可以」，不要写完整问句。
保留歌曲、歌手、专辑、文件、话题或情绪等具体信息；作品名可保留《》。
日常聊天也要根据实际话题命名，例如「雨夜听歌心情」「周末宅家计划」，不要统一写成「日常闲聊」「音乐咨询」「图片分析」。
最多18个字，只输出标题，不加引号、序号、句号或解释。

用户首条需求：
${firstRequest.take(1500)}
""".trimStart()

    fun sanitize(raw: String?): String? {
        var line = raw.orEmpty().lineSequence()
            .map { it.trim().removePrefix("标题：").removePrefix("标题:") }
            .firstOrNull { it.isNotBlank() }?.trim().orEmpty()
            .removePrefix("\"").removePrefix("「").removePrefix("《").removeSuffix("》")
            .trimEnd('。', '.', '！', '!', '？', '?').trim()
        if (line.endsWith("」") && line.indexOf('「') == -1) line = line.dropLast(1)
        if (line.endsWith("\"") && line.indexOf('"') == -1) line = line.dropLast(1)
        if (line.isBlank() || line.length > 40) return null
        if (line.startsWith("用户") || line.contains('/')) return null
        return if (line.length > MAX_CHARS) line.take(MAX_CHARS - 1) + "…" else line
    }
}

/** 历史页的搜索与日期段是纯规则，方便为边界写脱机测试。 */
object AgentHistoryGroups {
    fun searchText(conv: AgentConversationEntity): String =
        conv.title + "\n" + conv.messagesJson

    fun matches(conv: AgentConversationEntity, query: String): Boolean =
        query.isBlank() || searchText(conv).contains(query.trim(), ignoreCase = true)

    fun snippet(conv: AgentConversationEntity, query: String, radius: Int = 22): String? {
        if (query.isBlank()) return null
        val messages = runCatching {
            val array = org.json.JSONArray(conv.messagesJson)
            (0 until array.length()).joinToString("\n") { array.getJSONObject(it).optString("text") }
        }.getOrDefault(conv.messagesJson)
        val start = messages.indexOf(query.trim(), ignoreCase = true)
        if (start < 0) return null
        val from = (start - radius).coerceAtLeast(0)
        val end = (start + query.trim().length + radius).coerceAtMost(messages.length)
        return (if (from > 0) "…" else "") + messages.substring(from, end).replace('\n', ' ') +
            (if (end < messages.length) "…" else "")
    }

    /** 搜索结果中命中的关键词加粗；只改命中词，不改原片段。 */
    fun highlight(
        text: String,
        query: String,
        color: androidx.compose.ui.graphics.Color,
    ): androidx.compose.ui.text.AnnotatedString {
        val needle = query.trim()
        if (needle.isEmpty()) return androidx.compose.ui.text.AnnotatedString(text)
        val start = text.indexOf(needle, ignoreCase = true)
        if (start < 0) return androidx.compose.ui.text.AnnotatedString(text)
        val end = start + needle.length
        return androidx.compose.ui.text.AnnotatedString.Builder(text).apply {
            addStyle(
                androidx.compose.ui.text.SpanStyle(fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, color = color),
                start, end,
            )
        }.toAnnotatedString()
    }

    fun section(updatedAt: Long, now: Long): String {
        val today = Calendar.getInstance().apply { timeInMillis = now; startOfDay() }
        val date = Calendar.getInstance().apply { timeInMillis = updatedAt; startOfDay() }
        val days = ((today.timeInMillis - date.timeInMillis) / 86_400_000L).toInt()
        return when {
            days <= 0 -> "今天"
            days == 1 -> "昨天"
            days < 7 -> "7 天内"
            else -> "更早"
        }
    }

    private fun Calendar.startOfDay() {
        set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }

    fun grouped(list: List<AgentConversationEntity>, now: Long): List<Pair<String, List<AgentConversationEntity>>> {
        val result = LinkedHashMap<String, MutableList<AgentConversationEntity>>()
        for (conv in list) {
            val section = if (conv.pinned == 1) "置顶" else section(conv.updatedAt, now)
            result.getOrPut(section) { mutableListOf() }.add(conv)
        }
        return result.map { it.key to it.value.toList() }
    }
}
