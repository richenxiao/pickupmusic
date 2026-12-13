package com.shiyin.music.ui

/**
 * 歌词本底栏可重排的动作。播放键固定居中，其余动作按 [Layout] 分列左右两侧
 * （最多各 2 个，即 A B [播放] C D 四个槽位）。只影响**显示位置**，按钮功能不变。
 */
enum class LyricsShortcutAction(val id: String, val label: String) {
    MIC("mic", "伴唱麦克风"),
    FURIGANA("kana", "振假名"),
    TRANSLATE("translate", "翻译");

    /** 左右两列的动作顺序（左列在播放键左，右列在右）。 */
    data class Layout(
        val left: List<LyricsShortcutAction>,
        val right: List<LyricsShortcutAction>,
    )

    companion object {
        fun fromId(id: String): LyricsShortcutAction? = entries.firstOrNull { it.id == id }

        /** 默认 = 现状：麦克风、振假名在左，翻译在右。 */
        fun defaultLayout() = Layout(listOf(MIC, FURIGANA), listOf(TRANSLATE))

        /** 线上格式：`左列id,左列id|右列id,右列id`；空串 = 默认。 */
        fun encode(l: Layout): String =
            l.left.joinToString(",") { it.id } + "|" + l.right.joinToString(",") { it.id }

        fun decode(raw: String): Layout {
            if (raw.isBlank()) return defaultLayout()
            fun side(s: String) = s.split(',').mapNotNull { fromId(it.trim()) }.distinct().take(2)
            val parts = raw.split('|', limit = 2)
            var left = side(parts.getOrNull(0).orEmpty())
            var right = side(parts.getOrNull(1).orEmpty()).filter { it !in left }
            // 配置里漏掉的动作补回（优先右列，其次左列），保证按钮不会凭配置丢失。
            for (a in entries) {
                if (a in left || a in right) continue
                if (right.size < 2) right = right + a else if (left.size < 2) left = left + a
            }
            return Layout(left, right)
        }

        /** 把一个动作移到目标列的指定位置（拖拽落点用）。每列最多 2 个，溢出时挤到另一列最前。 */
        fun move(l: Layout, action: LyricsShortcutAction, toLeft: Boolean, index: Int): Layout {
            var left = l.left - action
            var right = l.right - action
            if (toLeft) {
                val i = index.coerceIn(0, left.size)
                left = (left.toMutableList().also { it.add(i, action) })
                while (left.size > 2) right = listOf(left.removeAt(left.lastIndex)) + right
            } else {
                val i = index.coerceIn(0, right.size)
                right = (right.toMutableList().also { it.add(i, action) })
                while (right.size > 2) left = left + right.removeAt(0)
            }
            return Layout(left, right)
        }
    }
}
