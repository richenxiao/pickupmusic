package com.shiyin.music.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.shiyin.music.ui.theme.LocalOrganic

/**
 * v1.5.0: **轻量 Markdown 渲染** —— 全 App 唯一的 markdown 出口。
 *
 * 背景：发现更新时，弹层直接显示 GitHub Release 正文 —— 那是 markdown 源码
 * （`## ✨ 新增功能`、`**伴唱（BETA）**`、`- 条目`），原样贴进 `Text` 会把记号
 * 一并显示出来，真机观感相当乱。
 *
 * v1.5.0 末（2026-10-24）：先后出现「提示弹窗显示 `**` 记号」「拾光回复块级记号原样
 * 露出」两轮返工，根因是渲染实现有两套、各管各的。收口：**任何承载 markdown 的内容区
 * 一律经本文件渲染**（更新弹层 / 提示弹窗 / 拾光回复气泡），直用 `Text` 的写法被禁止。
 *
 * 这里只做**本项目实际会用到的那一小撮语法**，不做通用 Markdown：
 *  - `## 标题` → 小节标题
 *  - 整行加粗 `**小标题**` → 分组标题
 *  - `- ` / `* ` 开头 → 条目（圆点 + 悬挂缩进）
 *  - 行内 `**粗体**` / `*斜体*` / `` `代码` `` → 富文本片段
 *  - `---` → 分隔（渲染为空行）
 * 解析是**纯函数**，渲染在 [MarkdownLiteText]；解析有单测。
 */
object MarkdownLite {

    sealed interface Block {
        /** `## 标题`。 */
        data class Section(val title: String) : Block
        /** 整行加粗的小标题（如 `**伴唱（BETA）**`）。 */
        data class Group(val title: String) : Block
        /** `- 条目`。 */
        data class Bullet(val text: String) : Block
        /** ``` 围栏正文；歌词、JSON 等特殊内容不能被块级解析吞掉。 */
        data class Code(val text: String) : Block
        /** 普通段落。 */
        data class Paragraph(val text: String) : Block
    }

    /** 行内片段：是否加粗 / 是否斜体 / 是否等宽（`` `code` ``）。 */
    data class Span(val text: String, val bold: Boolean = false, val italic: Boolean = false, val mono: Boolean = false)

    fun parse(markdown: String): List<Block> {
        val out = mutableListOf<Block>()
        var inCodeFence = false
        val codeLines = mutableListOf<String>()
        fun flushCode() {
            if (codeLines.isNotEmpty()) out += Block.Code(codeLines.joinToString("\n"))
            codeLines.clear()
        }
        for ((index, raw) in markdown.lines().withIndex()) {
            val line = raw.trim()
            // 代码围栏只控制块级语义；围栏内正文是用户要看的内容，必须保留。
            if (line.startsWith("```")) {
                if (inCodeFence) {
                    // 收到未闭合 LRC 时按完整行展示，不让半个时间戳反复改变块类型。
                    if (codeLines.isEmpty() && markdown.lines().last() == raw) codeLines += raw
                    flushCode()
                }
                inCodeFence = !inCodeFence
                continue
            }
            if (inCodeFence) {
                if (index < markdown.lines().lastIndex || markdown.endsWith("\n") ||
                    Regex("""^\[\d{1,3}:\d{2}(?:[.:]\d{1,3})?]""").containsMatchIn(raw)
                ) codeLines += raw
                continue
            }
            when {
                line.isEmpty() || line == "---" || line == "***" -> Unit // 空行/分隔线不产生块
                line.startsWith("## ") -> out += Block.Section(line.removePrefix("## ").trim())
                line.startsWith("# ") -> out += Block.Section(line.removePrefix("# ").trim())
                line.startsWith("### ") -> out += Block.Group(line.removePrefix("### ").trim())
                line.startsWith("- ") || line.startsWith("* ") || line.startsWith("· ") ->
                    out += Block.Bullet(line.drop(2).trim())
                // 整行加粗（且括号外没有别的字）→ 分组标题
                line.length > 4 && line.startsWith("**") && line.endsWith("**") &&
                    !line.removePrefix("**").removeSuffix("**").contains("**") ->
                    out += Block.Group(line.removePrefix("**").removeSuffix("**").trim())
                // 形如「1. xxx」的编号条目也当条目处理
                line.matches(Regex("""\d+[.、)]\s+.*""")) ->
                    out += Block.Bullet(line.replaceFirst(Regex("""^\d+[.、)]\s+"""), ""))
                else -> out += Block.Paragraph(line)
            }
        }
        if (inCodeFence) flushCode()
        return out
    }

    /**
     * 行内 → 片段序列。识别 `**加粗**` / `*斜体*` / `` `等宽` `` 与 `[文字](链接)`；
     * 其余原样。不处理嵌套（本项目的来源文本用不到）。
     *
     * **未闭合的记号保持原样**：拾光的回复是打字机流式吐字，`**bol` 打到一半时
     * 必须显示 `**bol` 而不是把记号吃掉（否则字一多记号又集体"复活"，闪烁难看）。
     */
    fun spans(text: String): List<Span> {
        val out = mutableListOf<Span>()
        var i = 0
        val sb = StringBuilder()
        fun flush() { if (sb.isNotEmpty()) { out += Span(sb.toString()); sb.clear() } }
        while (i < text.length) {
            when {
                text.startsWith("**", i) -> {
                    val end = text.indexOf("**", i + 2)
                    if (end > i) { flush(); out += Span(text.substring(i + 2, end), bold = true); i = end + 2 }
                    else { sb.append(text[i]); i++ }
                }
                // 单星斜体：*X*（前后都不是星，闭合星存在且不是 ** 的开头）
                text[i] == '*' && text.length > i + 2 && text[i + 1] != '*' && text[i + 1] != ' ' -> {
                    val end = text.indexOf('*', i + 1)
                    if (end > i + 1 && end + 1 < text.length + 1 && (end + 1 == text.length || text[end + 1] != '*')) {
                        flush(); out += Span(text.substring(i + 1, end), italic = true); i = end + 1
                    } else { sb.append(text[i]); i++ }
                }
                text[i] == '`' -> {
                    val end = text.indexOf('`', i + 1)
                    if (end > i) { flush(); out += Span(text.substring(i + 1, end), mono = true); i = end + 1 }
                    else { sb.append(text[i]); i++ }
                }
                // 链接 [文字](url) → 只留文字
                text[i] == '[' -> {
                    val close = text.indexOf(']', i)
                    val open = if (close > 0) text.indexOf('(', close) else -1
                    val end = if (open == close + 1) text.indexOf(')', open) else -1
                    if (close > 0 && end > 0) { flush(); out += Span(text.substring(i + 1, close)); i = end + 1 }
                    else { sb.append(text[i]); i++ }
                }
                else -> { sb.append(text[i]); i++ }
            }
        }
        flush()
        return out
    }

    fun shouldCollapseLongCode(text: String): Boolean =
        text.lineSequence().count { Regex("""^\[\d{1,3}:\d{2}(?:[.:]\d{1,3})?]""").containsMatchIn(it) } >= 5

    /** 折叠态的可见预览：前 4 行原文，其余由箭头展开。 */
    fun collapsedCodePreview(text: String): String = text.lines().take(4).joinToString("\n")

    /** 段落行里若只有行内记号（没有块级语义），去掉 `**` 以免在正文里露出来。 */
    private fun stripInlineOnly(line: String): String =
        line.replace("**", "").replace("`", "")
}

/**
 * 把 [MarkdownLite] 解析出的块渲染成 Compose 文本。
 *
 * 尺寸按"弹层里读更新日志"的场景定：小节标题 13sp ExtraBold、分组 12.5sp Bold、
 * 正文/条目 12sp、行高 18sp —— 与「关于」页内嵌的更新日志同一套观感，两处不打架。
 * 拾光回复气泡用 [baseSize]/[baseLineHeight] 放大到 13.5sp/20sp（原来那套私有解析器的字号）。
 */
@Composable
fun MarkdownLiteText(
    markdown: String,
    modifier: Modifier = Modifier,
    textColor: Color = LocalOrganic.current.n700,
    /** 正文基准字号（sp）；标题/分组按同一比例放大。 */
    baseSize: Float = 12f,
    /** 正文行高（sp）。 */
    baseLineHeight: Float = 18f,
    /** 等宽片段的底色；null = 不加底（拾光气泡里 surface 就是气泡本身，再填会没差别）。 */
    monoBackground: Color? = LocalOrganic.current.surface,
) {
    val c = LocalOrganic.current
    val blocks = remember(markdown) { MarkdownLite.parse(markdown) }
    // 标题/分组按正文等比放大，保证"换个 baseSize 整体仍是同一套层级"
    val sectionSp = baseSize + 1f
    val groupSp = baseSize + 0.5f
    Column(modifier, verticalArrangement = Arrangement.spacedBy(5.dp)) {
        blocks.forEach { b ->
            when (b) {
                is MarkdownLite.Block.Section -> Text(
                    b.title,
                    style = body(sectionSp, FontWeight.ExtraBold, c.text),
                    modifier = Modifier.padding(top = 8.dp),
                )
                is MarkdownLite.Block.Group -> Text(
                    b.title,
                    style = body(groupSp, FontWeight.Bold, c.text),
                    modifier = Modifier.padding(top = 3.dp),
                )
                is MarkdownLite.Block.Bullet -> Row(
                    Modifier.padding(start = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.Top,
                ) {
                    Text("·", style = body(baseSize, FontWeight.Bold, c.n600))
                    MarkdownInline(b.text, textColor, Modifier.weight(1f), baseSize, baseLineHeight, monoBackground)
                }
                is MarkdownLite.Block.Code -> MarkdownCodeBlock(
                    b.text, textColor, baseSize, baseLineHeight, c.isDark,
                )
                is MarkdownLite.Block.Paragraph ->
                    MarkdownInline(b.text, textColor, Modifier.fillMaxWidth(), baseSize, baseLineHeight, monoBackground)
            }
        }
    }
}

/**
 * 长歌词默认显示前 4 行，右下角单箭头展开/收起；没有文字标签。
 * 流式期间保持同一个块，不逐行参与排版追赶。
 */
@Composable
private fun MarkdownCodeBlock(
    text: String,
    textColor: Color,
    baseSize: Float,
    baseLineHeight: Float,
    isDark: Boolean,
) {
    val collapsible = MarkdownLite.shouldCollapseLongCode(text)
    var expanded by rememberSaveable(collapsible) { mutableStateOf(false) }
    val lines = text.lines()
    val visible = if (collapsible && !expanded) MarkdownLite.collapsedCodePreview(text) else text
    val arrowRotation by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        label = "lyricsExpandArrow",
    )
    Column(
        Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (isDark) LocalOrganic.current.bg else Color(0xFFF2EAD8))
            .padding(horizontal = 10.dp, vertical = 8.dp),
    ) {
        Text(
            visible,
            style = body(baseSize, FontWeight.Normal, textColor).copy(
                fontFamily = FontFamily.Monospace,
                lineHeight = baseLineHeight.sp,
            ),
        )
        if (collapsible) Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.End,
        ) {
            androidx.compose.material3.Icon(
                imageVector = com.shiyin.music.ui.icons.Lucide.ChevronDown,
                contentDescription = if (expanded) "收起歌词" else "展开剩余 ${lines.size - 4} 行",
                tint = textColor,
                modifier = Modifier
                    .padding(top = 2.dp)
                    .clip(RoundedCornerShape(50))
                    .clickable { expanded = !expanded }
                    .padding(6.dp)
                    .graphicsLayer { rotationZ = arrowRotation },
            )
        }
    }
}

/** 一行内联文本：`**粗体**` / `*斜体*` / `` `等宽` `` 转成富文本，其余原样。 */
@Composable
private fun MarkdownInline(
    text: String,
    color: Color,
    modifier: Modifier = Modifier,
    baseSize: Float,
    baseLineHeight: Float,
    monoBackground: Color?,
) {
    val c = LocalOrganic.current
    val spans = remember(text) { MarkdownLite.spans(text) }
    val styled = buildAnnotatedString {
        spans.forEach { s ->
            val style = when {
                s.bold -> SpanStyle(fontWeight = FontWeight.Bold, color = c.text)
                s.italic -> SpanStyle(fontStyle = FontStyle.Italic, color = color)
                s.mono -> SpanStyle(
                    fontFamily = FontFamily.Monospace,
                    color = c.n800,
                    background = monoBackground ?: Color.Unspecified,
                )
                else -> SpanStyle(color = color)
            }
            withStyle(style) { append(s.text) }
        }
    }
    Text(
        styled,
        style = body(baseSize, FontWeight.Normal, color).copy(lineHeight = baseLineHeight.sp),
        modifier = modifier,
    )
}
