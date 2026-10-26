package com.shiyin.music.data.lyrics

/**
 * **出场歌手标记（feat.）的剥离**——歌词源匹配的**唯一**实现。
 *
 * 背景：本地曲目常带 `AAA（feat. XXX）`，而源站可能只记 `AAA`（或反之）。此前
 * 只有 LrcShare 的**目录预筛**会剥 feat.，三个源的**候选打分**都不剥 ⇒
 * "预筛放行、打分却匹配不上"。这里收口成一处，各处继承。
 *
 * 规则（刻意严格，宁可不剥也不能误剥——误剥会把两首不同的歌判成同一首）：
 *  1. 只认 `feat` / `featuring` / `ft`，**大小写不限**；
 *  2. `ft` **必须带点**才算（`ft.` ✓ / 裸 `ft` ✗）——避免把 `soft`、`left` 里的 ft 当标记；
 *  3. **绝不剥 `with`**（`Dance with Me` 是歌名本身；旧 `ArtistNormalizer` 剥 with，勿照搬）；
 *  4. 标记前面**必须有内容**（`Featuring You` 这种以标记开头的歌名一字不动）；
 *  5. `ft.` 前面紧邻**数字**时不剥（`6 ft. apart` 是长度单位，不是出场歌手）；
 *  6. 标记必须是**独立词**（前面不能是字母数字，否则 `softened` 里的 ft 会被误判）；
 *  7. 剥离范围 = **从标记到结尾**；若标记前是开括号（`([【（`），一并去掉那个括号。
 *
 * 全角同样支持：`．`（全角点）、`：`（标记后接全角冒号，如 `feat：XXX`）。
 */
object FeatNotation {

    /** 标记候选：(1) 词本身 (2) 后面是否跟了点（半角 `.` 或全角 `．`）。 */
    private val MARKER = Regex(
        """(?<![A-Za-z0-9])(feat|featuring|ft)([.．])?""",
        RegexOption.IGNORE_CASE,
    )

    /** 开括号——标记若紧跟在它后面，剥离时要连它一起去掉。 */
    private const val OPEN_BRACKETS = "(（[【"

    /**
     * 剥掉尾部出场歌手标记。**找不到符合条件的标记时原样返回**（只 trim 首尾空白）。
     */
    fun strip(raw: String): String {
        val s = raw.trim()
        if (s.isEmpty()) return s
        var cut = -1
        for (m in MARKER.findAll(s)) {
            val start = m.range.first
            val prefix = s.substring(0, start)
            if (prefix.isBlank()) continue                       // 规则 4
            val word = m.groupValues[1].lowercase()
            val dotted = m.groupValues[2].isNotEmpty()
            if (word == "ft" && !dotted) continue                // 规则 2
            // 规则 5：ft. 前面紧邻数字 ⇒ 长度单位
            if (word == "ft" && prefix.trimEnd().lastOrNull()?.isDigit() == true) continue
            cut = start
            break
        }
        if (cut < 0) return s
        var head = s.substring(0, cut).trimEnd()
        // 规则 7：连标记前的开括号一起去掉（`AAA（feat. X）` → `AAA`）
        head = head.trimEnd(*OPEN_BRACKETS.toCharArray()).trimEnd()
        return if (head.isBlank()) s else head
    }
}
