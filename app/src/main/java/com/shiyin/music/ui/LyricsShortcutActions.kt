package com.shiyin.music.ui

/**
 * 歌词本底栏动作。**四个固定槽位**：A B 【播放】 C D，播放键固定居中，
 * 其余按钮可放在任意槽位（槽位宽度、间距对称相等）。
 *
 * 数据模型就是四个槽位（0=A, 1=B, 2=C, 3=D，null=空位），拖动 = 放到哪个槽位就落在哪；
 * 落在已占用的槽位时与原来的按钮**交换**，不会出现"A 拖到 B 却把别人挤走/自己错位"。
 */
enum class LyricsShortcutAction(val id: String, val label: String) {
    MIC("mic", "伴唱麦克风"),
    FURIGANA("kana", "振假名"),
    TRANSLATE("translate", "翻译");

    data class Layout(val slots: List<LyricsShortcutAction?>) {
        init { require(slots.size == 4) }
    }

    companion object {
        fun fromId(id: String): LyricsShortcutAction? = entries.firstOrNull { it.id == id }

        /** 默认（历史底栏）：A=麦克风 B=あ C=空 D=譯。 */
        fun defaultLayout() = Layout(listOf(MIC, FURIGANA, null, TRANSLATE))

        /** 新格式：四个槽位逗号分隔，空位留空（`mic,,kana,translate`）。 */
        fun encode(l: Layout): String = l.slots.joinToString(",") { it?.id ?: "" }

        fun decode(raw: String): Layout {
            if (raw.isBlank()) return defaultLayout()
            val slots = MutableList<LyricsShortcutAction?>(4) { null }
            if ('|' in raw) {
                // 旧格式 `左,左|右,右` 迁移：左进 A/B，右进 C/D（保持用户当前排布）。
                val parts = raw.split('|', limit = 2)
                val left = parts.getOrNull(0).orEmpty().split(',').mapNotNull { fromId(it.trim()) }
                val right = parts.getOrNull(1).orEmpty().split(',').mapNotNull { fromId(it.trim()) }
                left.getOrNull(0)?.let { slots[0] = it }
                left.getOrNull(1)?.let { slots[1] = it }
                right.getOrNull(0)?.let { slots[2] = it }
                right.getOrNull(1)?.let { slots[3] = it }
            } else {
                raw.split(',').take(4).forEachIndexed { i, s -> slots[i] = fromId(s.trim()) }
            }
            // 去重
            val seen = HashSet<LyricsShortcutAction>()
            for (i in 0..3) {
                val a = slots[i] ?: continue
                if (!seen.add(a)) slots[i] = null
            }
            // 漏掉的按钮补进空槽，保证不会因配置丢按钮
            var k = 0
            for (a in entries) {
                if (a in seen) continue
                while (k < 4 && slots[k] != null) k++
                if (k < 4) { slots[k] = a; seen.add(a) }
            }
            return Layout(slots)
        }

        /** 把 [action] 放到槽位 [slot]（0..3）；目标被占用则与原位置**交换**。 */
        fun move(l: Layout, action: LyricsShortcutAction, slot: Int): Layout {
            if (slot !in 0..3) return l
            val from = l.slots.indexOf(action)
            if (from < 0 || from == slot) return l
            val s = l.slots.toMutableList()
            val occupied = s[slot]
            s[slot] = action
            s[from] = occupied
            return Layout(s)
        }
    }
}
