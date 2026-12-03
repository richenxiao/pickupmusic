package com.shiyin.music.ui.icons

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/**
 * Lucide icons used by the design, embedded as stroke path data
 * (stroke-width 2.75, round cap/join, 24x24 viewport, per handoff).
 */
private fun stroke(name: String, vararg paths: String, width: Float = 2.75f): ImageVector {
    val b = ImageVector.Builder(
        name = name, defaultWidth = 24.dp, defaultHeight = 24.dp,
        viewportWidth = 24f, viewportHeight = 24f,
    )
    for (d in paths) {
        b.addPath(
            pathData = addPathNodes(d),
            stroke = SolidColor(Color.White),
            strokeLineWidth = width,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
        )
    }
    return b.build()
}

private fun filled(name: String, vararg paths: String): ImageVector {
    val b = ImageVector.Builder(
        name = name, defaultWidth = 24.dp, defaultHeight = 24.dp,
        viewportWidth = 24f, viewportHeight = 24f,
    )
    for (d in paths) {
        b.addPath(pathData = addPathNodes(d), fill = SolidColor(Color.White))
    }
    return b.build()
}

object Lucide {
    val Music by lazy {
        stroke("music", "M9 18V5l12-2v13", "M6 18m-3 0a3 3 0 1 0 6 0a3 3 0 1 0 -6 0", "M18 16m-3 0a3 3 0 1 0 6 0a3 3 0 1 0 -6 0")
    }
    val Folder by lazy {
        stroke("folder", "M20 20a2 2 0 0 0 2-2V8a2 2 0 0 0-2-2h-7.9a2 2 0 0 1-1.69-.9L9.6 3.9A2 2 0 0 0 7.93 3H4a2 2 0 0 0-2 2v13a2 2 0 0 0 2 2Z")
    }
    val Trash by lazy {
        stroke("trash", "M3 6h18", "M19 6v14a2 2 0 0 1-2 2H7a2 2 0 0 1-2-2V6", "M8 6V4a2 2 0 0 1 2-2h4a2 2 0 0 1 2 2v2")
    }
    val Check by lazy { stroke("check", "M20 6 9 17l-5-5") }
    val CheckBold by lazy { stroke("checkBold", "M20 6 9 17l-5-5", width = 3.5f) }
    // v1.3.x 反馈:振假名"自动校验"图标——Check(单勾)语义太弱,用户仍觉得不符内容
    // (它是"逐行校对跑没跑"而非"确认成功")。BadgeCheck(徽章+勾=已验证)贴合。
    val BadgeCheck by lazy {
        stroke(
            "badgeCheck",
            "M3.85 8.62a4 4 0 0 1 4.78-4.77 4 4 0 0 1 6.74 0 4 4 0 0 1 4.78 4.78 4 4 0 0 1 0 6.74 4 4 0 0 1-4.77 4.78 4 4 0 0 1-6.74 0 4 4 0 0 1-4.78-4.78 4 4 0 0 1 0-6.74Z",
            "m9 12 2 2 4-4",
        )
    }
    // v1.3.x 反馈:歌词本翻译设置图标——Languages(双语对照:文A/字A)。
    val Languages by lazy {
        stroke("languages", "m5 8 6 6", "m4 14 6-6 2-3", "M2 5h12", "M7 2h1", "m22 22-5-10-5 10", "M14 18h6")
    }
    val Info by lazy {
        stroke("info", "M12 12m-10 0a10 10 0 1 0 20 0a10 10 0 1 0 -20 0", "M12 8v4", "M12 16h.01")
    }
    /** 圆角方形信息图标（i），用于「歌曲信息」入口。 */
    val InfoSquare by lazy {
        stroke(
            "infoSquare",
            "M6 3h12a3 3 0 0 1 3 3v12a3 3 0 0 1-3 3H6a3 3 0 0 1-3-3V6a3 3 0 0 1 3-3z",
            "M12 11v5",
            "M12 8h.01",
        )
    }
    val Settings by lazy {
        stroke(
            "settings",
            "M12.22 2h-.44a2 2 0 0 0-2 2v.18a2 2 0 0 1-1 1.73l-.43.25a2 2 0 0 1-2 0l-.15-.08a2 2 0 0 0-2.73.73l-.22.38a2 2 0 0 0 .73 2.73l.15.1a2 2 0 0 1 1 1.72v.51a2 2 0 0 1-1 1.74l-.15.09a2 2 0 0 0-.73 2.73l.22.38a2 2 0 0 0 2.73.73l.15-.08a2 2 0 0 1 2 0l.43.25a2 2 0 0 1 1 1.73V20a2 2 0 0 0 2 2h.44a2 2 0 0 0 2-2v-.18a2 2 0 0 1 1-1.73l.43-.25a2 2 0 0 1 2 0l.15.08a2 2 0 0 0 2.73-.73l.22-.39a2 2 0 0 0-.73-2.73l-.15-.08a2 2 0 0 1-1-1.74v-.5a2 2 0 0 1 1-1.74l.15-.09a2 2 0 0 0 .73-2.73l-.22-.38a2 2 0 0 0-2.73-.73l-.15.08a2 2 0 0 1-2 0l-.43-.25a2 2 0 0 1-1-1.73V4a2 2 0 0 0-2-2z",
            "M12 12m-3 0a3 3 0 1 0 6 0a3 3 0 1 0 -6 0",
        )
    }
    val Search by lazy { stroke("search", "M11 11m-8 0a8 8 0 1 0 16 0a8 8 0 1 0 -16 0", "m21 21-4.3-4.3") }
    val Globe by lazy {
        stroke(
            "globe",
            "M12 12m-10 0a10 10 0 1 0 20 0a10 10 0 1 0 -20 0",
            "M2 12h20",
            "M12 2a15.3 15.3 0 0 1 0 20",
            "M12 2a15.3 15.3 0 0 0 0 20",
        )
    }
    // AI/Agent 入口与对话发送用。Sparkles 四角星(6,8 主星 + 三颗小星),Send 纸飞机。
    val Sparkles by lazy { stroke("sparkles", "M9.937 15.5A2 2 0 0 0 8.5 14.063l-6.135-1.582a.5.5 0 0 1 0-.962L8.5 9.936A2 2 0 0 0 9.937 8.5l1.582-6.135a.5.5 0 0 1 .963 0L14.063 8.5A2 2 0 0 0 15.5 9.937l6.135 1.581a.5.5 0 0 1 0 .964L15.5 14.063a2 2 0 0 0-1.437 1.437l-1.582 6.135a.5.5 0 0 1-.963 0z", "M20 3v4", "M22 5h-4", "M4 17v2", "M3 18h2") }
    // v1.3.10 A19/P3:「拾光记忆」入口。记忆=认识你的事实,用 brain 比 sparkles 更贴切
    // (sparkles 已被 Agent 品牌入口占用)。
    val Brain by lazy {
        stroke(
            "brain",
            "M12 5a3 3 0 1 0-5.997.125 4 4 0 0 0-2.526 5.77 4 4 0 0 0 .556 6.588A4 4 0 1 0 12 18Z",
            "M12 5a3 3 0 1 1 5.997.125 4 4 0 0 1 2.526 5.77 4 4 0 0 1-.556 6.588A4 4 0 1 1 12 18Z",
            "M15 13a4.5 4.5 0 0 1-3-4 4.5 4.5 0 0 1-3 4",
            "M17.599 6.5a3 3 0 0 0 .399-1.375",
            "M6.003 5.125A3 3 0 0 0 6.401 6.5",
            "M3.477 10.896a4 4 0 0 1 .585-.396",
            "M19.938 10.5a4 4 0 0 1 .585.396",
            "M6 18a4 4 0 0 1-1.967-.516",
            "M19.967 17.484A4 4 0 0 1 18 18",
        )
    }
    val Send by lazy { stroke("send", "M14.536 21.686a.5.5 0 0 0 .908-.317l.586-7.426.585 7.426a.5.5 0 0 0 .908.317l5.878-5.878a.5.5 0 0 0 .146-.448l-1.085-6.477a.5.5 0 0 0-.746-.375l-13.5 6.75a.5.5 0 0 0 0 .866l3.59 2.157") }
    // Agent 输入区附件入口（图片/PDF 上传）。
    val Paperclip by lazy {
        stroke("paperclip", "m21.44 11.05-9.19 9.19a6 6 0 0 1-8.49-8.49l8.57-8.57A4 4 0 1 1 18 8.84l-8.59 8.57a2 2 0 0 1-2.83-2.83l8.49-8.48")
    }
    val Camera by lazy {
        stroke(
            "camera",
            "M14.5 4h-5L7 7H4a2 2 0 0 0-2 2v9a2 2 0 0 0 2 2h16a2 2 0 0 0 2-2V9a2 2 0 0 0-2-2h-3l-2.5-3z",
            "M12 13m-3 0a3 3 0 1 0 6 0a3 3 0 1 0 -6 0",
        )
    }
    // Agent 设置里"自动获取模型"的刷新按钮。
    val RefreshCw by lazy {
        stroke(
            "refreshCw",
            "M3 12a9 9 0 0 1 9-9 9.75 9.75 0 0 1 6.74 2.74L21 8",
            "M21 3v5h-5",
            "M21 12a9 9 0 0 1-9 9 9.75 9.75 0 0 1-6.74-2.74L3 16",
            "M8 16H3v5",
        )
    }
    val ChevronRight by lazy { stroke("chevR", "m9 18 6-6-6-6") }
    val ChevronLeft by lazy { stroke("chevL", "m15 18-6-6 6-6") }
    val ChevronDown by lazy { stroke("chevD", "m6 9 6 6 6-6") }
    val ChevronUp by lazy { stroke("chevU", "m18 15-6-6-6 6") }
    // v1.3.x 歌词本四项体验:歌词本返回/设置键去底色后视觉存在感偏弱,补加粗变体
    // (stroke 2.75→3.6 + 略放大)——只用于歌词本页,别处维持标准 2.75。
    val ChevronDownBold by lazy { stroke("chevD-b", "m6 9 6 6 6-6", width = 3.6f) }
    /** v1.3.2: 向上箭头(Agent 发送键,图1风格)。Lucide "arrow-up"。 */
    val ArrowUp by lazy { stroke("arrowUp", "M12 19V5", "m5 12 7-7 7 7") }
    val ArrowUpDown by lazy {
        stroke("arrowUpDown", "m21 16-4 4-4-4", "M17 20V4", "m3 8 4-4 4 4", "M7 4v16")
    }
    val LayoutGrid by lazy {
        stroke(
            "layoutGrid",
            "M4 3h5a1 1 0 0 1 1 1v5a1 1 0 0 1-1 1H4a1 1 0 0 1-1-1V4a1 1 0 0 1 1-1z",
            "M15 3h5a1 1 0 0 1 1 1v5a1 1 0 0 1-1 1h-5a1 1 0 0 1-1-1V4a1 1 0 0 1 1-1z",
            "M15 14h5a1 1 0 0 1 1 1v5a1 1 0 0 1-1 1h-5a1 1 0 0 1-1-1v-5a1 1 0 0 1 1-1z",
            "M4 14h5a1 1 0 0 1 1 1v5a1 1 0 0 1-1 1H4a1 1 0 0 1-1-1v-5a1 1 0 0 1 1-1z",
        )
    }
    val ListRows by lazy {
        stroke("listRows", "M3 12h.01", "M3 18h.01", "M3 6h.01", "M8 12h13", "M8 18h13", "M8 6h13")
    }
    val ListMusic by lazy {
        stroke("listMusic", "M21 15V6", "M18.5 18a2.5 2.5 0 1 0 0-5 2.5 2.5 0 0 0 0 5Z", "M12 12H3", "M16 6H3", "M12 18H3")
    }
    /** 字幕/歌词框：圆角框内两行文字，用于「打开歌词」。 */
    val Captions by lazy {
        stroke("captions", "M4 6h16a2 2 0 0 1 2 2v8a2 2 0 0 1-2 2H4a2 2 0 0 1-2-2V8a2 2 0 0 1 2-2Z", "M7 11h5", "M7 14h8")
    }
    /** 眼睛(明文),与 [EyeOff] 成对,用于密码框明/密文切换。 */
    val Eye by lazy {
        stroke(
            "eye",
            "M2.062 12.348a1 1 0 0 1 0-.696 10.75 10.75 0 0 1 19.876 0 1 1 0 0 1 0 .696 10.75 10.75 0 0 1-19.876 0",
            "M12 15a3 3 0 1 0 0-6 3 3 0 0 0 0 6Z",
        )
    }
    val EyeOff by lazy {
        stroke(
            "eyeOff",
            "M10.7 5C11.6 4.4 12.7 4 14 4c7 0 8 8 8 8a13 13 0 0 1-2.6 3.8",
            "M6.6 6.6A13 13 0 0 0 2 12s1 8 10 8c1.9 0 3.5-.5 4.9-1.3",
            "m2 2 20 20",
            "M9.9 9.9a3 3 0 0 0 4.2 4.2",
        )
    }
    val RotateCcw by lazy {
        stroke("rotateCcw", "M3 12a9 9 0 1 0 9-9 9.75 9.75 0 0 0-6.74 2.74L3 8", "M3 3v5h5")
    }
    val Brush by lazy {
        stroke(
            "brush",
            "m13 11 9-9",
            "M14.6 12.6c.8.8.9 2.1.2 3L10 22l-8-8 6.4-4.8c.9-.7 2.2-.6 3 .2Z",
            "m6.8 10.4 6.8 6.8",
        )
    }
    val Moon by lazy { stroke("moon", "M12 3a6 6 0 0 0 9 9 9 9 0 1 1-9-9Z") }

    /**
     * v1.4.0: 「主题/外观」（Lucide 官方 `palette` 路径，含四个色点）。
     *
     * 为什么不用已有的 [Brush]：本仓的 Brush **不是官方 `brush` 路径**（是手搓的斜扫形状），
     * 20dp 下看起来像扫把，不能当主题图标。这里按官方定义补一个语义正确的。
     * 四个 `h.01` 是官方那几个 r=.5 的小圆点——靠 round cap 渲染成点。
     */
    val Palette by lazy {
        stroke(
            "palette",
            // 官方 icons/palette.svg 的当前路径（2026-10 核对自 lucide-icons/lucide 主仓；
            // 旧版是 "M12 2C6.5 2 2 6.5 2 12s…"，已废弃，别再用）。四个点是官方那四个 r=.5 圆。
            "M12 22a1 1 0 0 1 0-20 10 9 0 0 1 10 9 5 5 0 0 1-5 5h-2.25a1.75 1.75 0 0 0-1.4 2.8l.3.4a1.75 1.75 0 0 1-1.4 2.8z",
            "M13.5 6.5h.01",
            "M17.5 10.5h.01",
            "M6.5 12.5h.01",
            "M8.5 7.5h.01",
        )
    }

    /** v1.4.0: 主题三态里的「浅色」段（Lucide sun：圆 + 8 条光线）。 */
    val Sun by lazy {
        stroke(
            "sun",
            "M12 12m-4 0a4 4 0 1 0 8 0a4 4 0 1 0 -8 0",
            "M12 2v2", "M12 20v2",
            "M4.93 4.93l1.41 1.41", "M17.66 17.66l1.41 1.41",
            "M2 12h2", "M20 12h2",
            "M6.34 17.66l-1.41 1.41", "M19.07 4.93l-1.41 1.41",
        )
    }
    val Infinity by lazy {
        stroke("infinity", "M12 12c-2-2.67-4-4-6-4a4 4 0 1 0 0 8c2 0 4-1.33 6-4Zm0 0c2 2.67 4 4 6 4a4 4 0 0 0 0-8c-2 0-4 1.33-6 4Z")
    }
    val Mic by lazy {
        stroke("mic", "M12 8a3 3 0 0 0 3-3V3a3 3 0 0 0-6 0v2a3 3 0 0 0 3 3Z", "M19 5a7 7 0 0 1-14 0", "M12 12v9")
    }
    val Clock by lazy { stroke("clock", "M12 12m-10 0a10 10 0 1 0 20 0a10 10 0 1 0 -20 0", "M12 6v6l4 2") }
    val Shuffle by lazy {
        stroke(
            "shuffle",
            "m18 14 4 4-4 4",
            "m18 2 4 4-4 4",
            "M2 18h1.973a4 4 0 0 0 3.3-1.7l5.454-8.6a4 4 0 0 1 3.3-1.7H22",
            "M2 6h1.972a4 4 0 0 1 3.6 2.2",
            "M22 18h-6.041a4 4 0 0 1-3.3-1.8l-.359-.45",
        )
    }
    val Repeat by lazy {
        stroke("repeat", "m17 2 4 4-4 4", "M3 11v-1a4 4 0 0 1 4-4h14", "m7 22-4-4 4-4", "M21 13v1a4 4 0 0 1-4 4H3")
    }

    /**
     * v1.3.10 需求 A25:单曲循环图标(Lucide `repeat-1`)。
     * 旧实现是"Repeat 图标上叠一个 9sp 的 '1' Text"——居中叠字既糊又土(真机实测嫌丑)。
     * 官方 repeat-1 = repeat 的四条路径 + 中间的「1」(`M11 10h1v4`)。
     */
    val Repeat1 by lazy {
        stroke(
            "repeat-1",
            "m17 2 4 4-4 4", "M3 11v-1a4 4 0 0 1 4-4h14", "m7 22-4-4 4-4", "M21 13v1a4 4 0 0 1-4 4H3", "M11 10h1v4",
        )
    }
    val Sliders by lazy {
        stroke(
            "sliders",
            "M21 4h-7", "M10 4H3", "M21 12h-9", "M8 12H3", "M21 20h-5", "M12 20H3",
            "M14 2v4", "M8 10v4", "M16 18v4",
        )
    }
    // v1.3.x 歌词本四项体验:同 ChevronDownBold——设置键加粗变体,只用于歌词本页。
    val SlidersBold by lazy {
        stroke(
            "sliders-b",
            "M21 4h-7", "M10 4H3", "M21 12h-9", "M8 12H3", "M21 20h-5", "M12 20H3",
            "M14 2v4", "M8 10v4", "M16 18v4",
            width = 3.6f,
        )
    }
    // v1.3.x 虚影三稿曾加过 ChevronDownFilled/SlidersFilled 实心图标(方案 A),
    // 终版定调"去掉圆形底色、图标原样悬浮"后删除——描边图标直接用回
    // ChevronDown/Sliders。
    val Close by lazy { stroke("close", "M18 6 6 18", "m6 6 12 12") }
    val Home by lazy {
        stroke(
            "home",
            "M15 21v-8a1 1 0 0 0-1-1h-4a1 1 0 0 0-1 1v8",
            "M3 10a2 2 0 0 1 .709-1.528l7-5.999a2 2 0 0 1 2.582 0l7 5.999A2 2 0 0 1 21 10v9a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2z",
        )
    }
    val Library by lazy { stroke("library", "m16 6 4 14", "M12 6v14", "M8 8v12", "M4 4v16") }
    val Heart by lazy {
        stroke("heart", "M19 14c1.49-1.46 3-3.21 3-5.5A5.5 5.5 0 0 0 16.5 3c-1.76 0-3 .5-4.5 2-1.5-1.5-2.74-2-4.5-2A5.5 5.5 0 0 0 2 8.5c0 2.3 1.5 4.05 3 5.5l7 7Z")
    }
    val HeartFilled by lazy {
        filled("heartF", "M19 14c1.49-1.46 3-3.21 3-5.5A5.5 5.5 0 0 0 16.5 3c-1.76 0-3 .5-4.5 2-1.5-1.5-2.74-2-4.5-2A5.5 5.5 0 0 0 2 8.5c0 2.3 1.5 4.05 3 5.5l7 7Z")
    }
    val Plus by lazy { stroke("plus", "M5 12h14", "M12 5v14") }
    // v1.3.9: Agent 回复操作栏(复制/重试) + 对话收藏。
    val Copy by lazy {
        stroke("copy",
            "M10 8m0 0a2 2 0 0 1 2-2h8a2 2 0 0 1 2 2v8a2 2 0 0 1-2 2h-8a2 2 0 0 1-2-2z",
            "M6 18H4a2 2 0 0 1-2-2V4a2 2 0 0 1 2-2h10a2 2 0 0 1 2 2v2")
    }
    val Pin by lazy {
        stroke("pin", "M12 17v5", "M9 10.76a2 2 0 0 1-1.11 1.79l-1.78.9A2 2 0 0 0 5 15.24V16a1 1 0 0 0 1 1h12a1 1 0 0 0 1-1v-.76a2 2 0 0 0-1.11-1.79l-1.78-.9A2 2 0 0 1 15 10.76V7h1a2 2 0 0 0 0-4H8a2 2 0 0 0 0 4h1z")
    }
    val PinFilled by lazy {
        filled("pinF", "M9 10.76a2 2 0 0 1-1.11 1.79l-1.78.9A2 2 0 0 0 5 15.24V16a1 1 0 0 0 1 1h12a1 1 0 0 0 1-1v-.76a2 2 0 0 0-1.11-1.79l-1.78-.9A2 2 0 0 1 15 10.76V7h1a2 2 0 0 0 0-4H8a2 2 0 0 0 0 4h1z", "M12 17v5")
    }
    // v1.3.9: Agent 中间过程记录的「动作类型」图标——不同类型不同图标,
    // 图标切换本身就是"这是一条新的独立记录"的信号(参照 DeepSeek 的结构)。
    /** 思考:方盒(立方体)。 */
    val Box by lazy {
        stroke("box",
            "M21 8a2 2 0 0 0-1-1.73l-7-4a2 2 0 0 0-2 0l-7 4A2 2 0 0 0 3 8v8a2 2 0 0 0 1 1.73l7 4a2 2 0 0 0 2 0l7-4A2 2 0 0 0 21 16Z",
            "m3.3 7 8.7 5 8.7-5", "M12 22V12")
    }
    /** 浏览页面:文档。 */
    val FileText by lazy {
        stroke("fileText",
            "M15 2H6a2 2 0 0 0-2 2v16a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2V7Z",
            "M14 2v4a2 2 0 0 0 2 2h4", "M16 13H8", "M16 17H8", "M10 9H8")
    }

    // v1.5–v1.8 additions
    val MoreVertical by lazy {
        filled(
            "moreV",
            "M12 5m-1.7 0a1.7 1.7 0 1 0 3.4 0a1.7 1.7 0 1 0 -3.4 0",
            "M12 12m-1.7 0a1.7 1.7 0 1 0 3.4 0a1.7 1.7 0 1 0 -3.4 0",
            "M12 19m-1.7 0a1.7 1.7 0 1 0 3.4 0a1.7 1.7 0 1 0 -3.4 0",
        )
    }
    val CirclePlus by lazy {
        stroke("circlePlus", "M12 12m-10 0a10 10 0 1 0 20 0a10 10 0 1 0 -20 0", "M8 12h8", "M12 8v8", width = 2.5f)
    }
    val CircleFilled by lazy { filled("circleF", "M12 12m-10 0a10 10 0 1 0 20 0a10 10 0 1 0 -20 0") }
    val CheckSmall by lazy { stroke("checkSmall", "M16.5 8.5 10.5 15 7.5 12") }
    val ListPlus by lazy {
        stroke("listPlus", "M11 12H3", "M16 6H3", "M16 18H3", "M18 9v6", "M21 12h-6")
    }
    val ListQueue by lazy {
        stroke("listQueue", "M12 12H3", "M16 6H3", "M12 18H3", "m16 12 5 3-5 3v-6")
    }
    val Disc by lazy {
        stroke("disc", "M12 12m-10 0a10 10 0 1 0 20 0a10 10 0 1 0 -20 0", "M12 12m-3 0a3 3 0 1 0 6 0a3 3 0 1 0 -6 0")
    }
    val Gauge by lazy {
        stroke("gauge", "M12 14a4 4 0 1 0 0-8 4 4 0 0 0 0 8ZM9.14 9.14 4.5 4.5M12 14l4-4")
    }
    val User by lazy { stroke("user", "M12 8m-5 0a5 5 0 1 0 10 0a5 5 0 1 0 -10 0", "M20 21a8 8 0 0 0-16 0") }
    val Users by lazy {
        stroke("users", "M18 21a8 8 0 0 0-16 0", "M10 8m-5 0a5 5 0 1 0 10 0a5 5 0 1 0 -10 0", "M22 20c0-3.37-2-6.5-4-8a5 5 0 0 0-.45-8.3")
    }

    // ── 歌手管理四件套（定稿 图标审计）─────────────────────────────
    // 用户口径：「我强调很多次了，图标尽量不要一样，给我更换」+「每个入口的图标必须与该功能
    // 语义直接相关，不接受"大概沾边"」。四个都是**新增**，path data 取自 lucide.dev，
    // 一律按本文件 stroke() 写法（24×24 / stroke 2.75 / round cap-join），圆与矩形转成 path
    // （圆 = `M{cx} {cy}m-{r} 0a{r} {r} 0 1 0 {2r} 0a{r} {r} 0 1 0 -{2r} 0`，与既有 Users 同式）。

    /** 一群歌手 —— 设置主页「歌手管理」入口。**不用麦克风**（伴唱已占用）。 */
    val UsersRound by lazy {
        stroke("usersRound", "M18 21a8 8 0 0 0-16 0", "M10 8m-5 0a5 5 0 1 0 10 0a5 5 0 1 0 -10 0", "M22 20c0-3.37-2-6.5-4-8a5 5 0 0 0-.45-8.3")
    }

    /** 把某位歌手"排除在外" —— 隐藏客串歌手。 */
    val UserRoundX by lazy {
        stroke(
            "userRoundX",
            "m16.5 16.5 5 5",
            "M2 21a8 8 0 0 1 11.531-7.18",
            "m21.5 16.5-5 5",
            "M10 8m-5 0a5 5 0 1 0 10 0a5 5 0 1 0 -10 0",
        )
    }

    /** 两条线并成一条 —— 歌手合并。 */
    val Merge by lazy {
        stroke("merge", "m8 6 4-4 4 4", "M12 2v10.3a4 4 0 0 1-1.172 2.872L4 22", "m20 22-5-5")
    }

    /**
     * 相片 —— 歌手写真源。
     *
     * ⚠️ 用户明令："写真源必须是**相片**类图标（photo、image、photo_library 等），
     * **不能是绘画/画笔/调色盘**"（此前误用了 `Palette`，与「系统主题」那行撞车）。
     */
    val Photo by lazy {
        stroke(
            "photo",
            "M5 3h14a2 2 0 0 1 2 2v14a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2z",
            "M9 9m-2 0a2 2 0 1 0 4 0a2 2 0 1 0 -4 0",
            "m21 15-3.086-3.086a2 2 0 0 0-2.828 0L6 21",
        )
    }

    val Smartphone by lazy {
        stroke("smartphone", "M7 2h10a2 2 0 0 1 2 2v16a2 2 0 0 1-2 2H7a2 2 0 0 1-2-2V4a2 2 0 0 1 2-2z", "M12 18h.01")
    }
    val Headphones by lazy {
        stroke("headphones", "M3 14h3a2 2 0 0 1 2 2v3a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-7a9 9 0 0 1 18 0v7a2 2 0 0 1-2 2h-1a2 2 0 0 1-2-2v-3a2 2 0 0 1 2-2h3")
    }
    val Speaker by lazy {
        stroke("speaker", "M6 2h12a2 2 0 0 1 2 2v16a2 2 0 0 1-2 2H6a2 2 0 0 1-2-2V4a2 2 0 0 1 2-2z", "M12 6h.01", "M12 14m-4 0a4 4 0 1 0 8 0a4 4 0 1 0 -8 0", "M12 14h.01")
    }
    // v1.3.x 播放设置专用(需求方明确要求不复用图标):Volume2/AudioLines/SlidersVertical/Layers,
    // 与 Lucide 官方 24x24 路径一致,描边风格同本项目 stroke()。
    val Volume2 by lazy {
        stroke(
            "volume2",
            "M11 5 6 9H2v6h4l5 4V5z",
            "M15.54 8.46a5 5 0 0 1 0 7.07",
            "M19.07 4.93a10 10 0 0 1 0 14.14",
        )
    }
    val AudioLines by lazy {
        stroke(
            "audioLines",
            "M2 10v3", "M6 6v11", "M10 3v18", "M14 8v7", "M18 5v13", "M22 10v3",
        )
    }
    val SlidersVertical by lazy {
        stroke(
            "slidersVertical",
            "M4 21v-7", "M4 10V3", "M12 21v-9", "M12 8V3", "M20 21v-5", "M20 12V3",
            "M2 14h4", "M10 8h4", "M18 16h4",
        )
    }
    val Layers by lazy {
        stroke(
            "layers",
            "m12.83 2.18a2 2 0 0 0-1.66 0L2.6 6.08a1 1 0 0 0 0 1.83l8.58 3.91a2 2 0 0 0 1.66 0l8.58-3.9a1 1 0 0 0 0-1.83Z",
            "m22 17.65-9.17 4.16a2 2 0 0 1-1.66 0L2 17.65",
            "m22 12.65-9.17 4.16a2 2 0 0 1-1.66 0L2 12.65",
        )
    }
    val Tv by lazy {
        stroke("tv", "M4 7h16a2 2 0 0 1 2 2v11a2 2 0 0 1-2 2H4a2 2 0 0 1-2-2V9a2 2 0 0 1 2-2z", "M17 2 12 7 7 2")
    }
    val GripLines by lazy { stroke("gripLines", "M4 7h16", "M4 12h16", "M4 17h16", width = 2.5f) }
    val Minus by lazy { stroke("minus", "M5 12h14", width = 3f) }
    val Shield by lazy {
        stroke("shield", "M20 13c0 5-3.5 7.5-7.66 8.95a1 1 0 0 1-.67-.01C7.5 20.5 4 18 4 13V6a1 1 0 0 1 1-1c2 0 4.5-1.2 6.24-2.72a1.17 1.17 0 0 1 1.52 0C14.51 3.81 17 5 19 5a1 1 0 0 1 1 1z")
    }
    val CircleInfo by lazy {
        stroke("circleInfo", "M12 12m-10 0a10 10 0 1 0 20 0a10 10 0 1 0 -20 0", "M12 16v-4", "M12 8h.01")
    }

    /**
     * v1.8 brand mark: a clay bowl catching a falling sound seed with two
     * concentric sound arcs above. 48 viewBox, mono, tinted at use site.
     */
    val Logo by lazy {
        val b = ImageVector.Builder(
            name = "shiyinLogo", defaultWidth = 48.dp, defaultHeight = 48.dp,
            viewportWidth = 48f, viewportHeight = 48f,
        )
        b.addPath(
            pathData = addPathNodes("M10 27 C10 35.5 16 41 24 41 C32 41 38 35.5 38 27 C38 25.9 37.1 25 36 25 L12 25 C10.9 25 10 25.9 10 27 Z"),
            fill = SolidColor(Color.White),
        )
        b.addPath(
            pathData = addPathNodes("M24 19m-4.6 0a4.6 4.6 0 1 0 9.2 0a4.6 4.6 0 1 0 -9.2 0"),
            fill = SolidColor(Color.White),
        )
        for (d in listOf("M18 13 A8.5 8.5 0 0 1 30 13", "M14.8 9.8 A13 13 0 0 1 33.2 9.8")) {
            b.addPath(
                pathData = addPathNodes(d),
                stroke = SolidColor(Color.White),
                strokeLineWidth = 2.6f,
                strokeLineCap = StrokeCap.Round,
            )
        }
        b.build()
    }

    // Filled transport glyphs
    val Play by lazy { filled("play", "M6 3 L20 12 L6 21 Z") }

    /** v1.3.x: 描边版 play——设置列表等"图标全是描边"的场景用,与 Lucide 官方
     *  play 路径一致(填充版 Play 只用于彩色圆钮上的白色三角)。 */
    val PlayOutline by lazy { stroke("playOutline", "M6 3 20 12 6 21Z") }

    /** v1.3.x: 打轴模式入口(锚定/对准语义,与每行的锚定 Clock 按钮区分)。 */
    val Crosshair by lazy {
        stroke(
            "crosshair",
            "M22 12h-4", "M6 12H2", "M12 6V2", "M12 22v-4",
            "M12 12m-10 0a10 10 0 1 0 20 0a10 10 0 1 0 -20 0",
        )
    }
    val Pause by lazy {
        filled("pause", "M7 4h2a1 1 0 0 1 1 1v14a1 1 0 0 1-1 1H7a1 1 0 0 1-1-1V5a1 1 0 0 1 1-1z", "M15 4h2a1 1 0 0 1 1 1v14a1 1 0 0 1-1 1h-2a1 1 0 0 1-1-1V5a1 1 0 0 1 1-1z")
    }
    val SkipBack by lazy {
        filled("skipBack", "M19 20 L9 12 L19 4 Z", "M5.5 4h.5a1 1 0 0 1 1 1v14a1 1 0 0 1-1 1h-.5a1 1 0 0 1-1-1V5a1 1 0 0 1 1-1z")
    }
    val SkipForward by lazy {
        filled("skipFwd", "M5 4 L15 12 L5 20 Z", "M18 4h.5a1 1 0 0 1 1 1v14a1 1 0 0 1-1 1H18a1 1 0 0 1-1-1V5a1 1 0 0 1 1-1z")
    }
    val Menu by lazy { stroke("menu", "M4 6h16", "M4 12h16", "M4 18h16", width = 2.5f) }
    /** v1.3.5: 首页专用汉堡——三条线比标准 Menu 更长(20)、间距更大(y=4/12/20,跨 16
     *  而非 12)、线更粗(3),在小圆按钮里视觉量级与"下午好"大标题相称(定调:
     *  线要拉开,视觉不协调)。 */
    val MenuWide by lazy { stroke("menuWide", "M3 4h18", "M3 12h18", "M3 20h18", width = 3f) }
    val Download by lazy { stroke("download", "M21 15v4a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-4", "m7 10 5 5 5-5", "M12 15V3") }
    // v4: sidebar icons
    val History by lazy { stroke("history", "M12 8v4l3 3", "M12 22a10 10 0 1 0 -10 -10", "M3 12H2") }
    val BarChart by lazy { stroke("barChart", "M4 20h16", "M9 20V8", "M15 20V4", "M4 20h16", "M9 20V8", "M15 20V4") }
    val Bell by lazy { stroke("bell", "M18 8A6 6 0 0 0 6 8c0 7-3 9-3 9h18s-3-2-3-9", "M13.73 21a2 2 0 0 1-3.46 0") }

    // v4.3: bluetooth icon for BT-audio device indication
    val Bluetooth by lazy { stroke("bluetooth", "m7 7 10 10-5 5V2l5 5L7 17") }

    /** v1.3.x 写真源"修改键"按钮(统一图标设计语言,替代纯文字按钮)。Lucide "pencil"。 */
    val Pencil by lazy { stroke("pencil", "M21.174 6.812a1 1 0 0 0-3.986-3.987L3.642 16.374a3 3 0 0 0-.748 1.5l-.403 2.124a1 1 0 0 0 1.165 1.165l2.124-.403a3 3 0 0 0 1.5-.748Z", "m15 5 4 4") }

    /** v1.3.x 识别缓存专用(存储/数据库语义),与文件夹管理(Folder)去重。Lucide "database"。 */
    val Database by lazy { stroke("database", "M12 5c-5 0-9 1.2-9 2.7v10.6c0 1.5 4 2.7 9 2.7s9-1.2 9-2.7V7.7c0-1.5-4-2.7-9-2.7z", "M3 8c0 1.5 4 2.7 9 2.7s9-1.2 9-2.7", "M3 12.7c0 1.5 4 2.7 9 2.7s9-1.2 9-2.7") }

    // ── 图标审查·阶段二（定稿 逐项选定）──────────────────────────────
    // path data 取自 **lucide-static 1.61.0**（ISC，Copyright (c) 2026 Lucide Icons and Contributors），
    // 一律按本文件 `stroke()` 写法：24×24 viewport / stroke-width 2.75 / round cap-join。
    // ⚠️ **circle 与 rect 已转成等价 path** —— `stroke()` 只吃 path data，喂 `<circle>` 会崩。
    //    圆的写法与既有 `Music`/`Users` 同式：`M{cx} {cy}m-{r} 0a{r} {r} 0 1 0 {2r} 0a{r} {r} 0 1 0 -{2r} 0`。

    /** 人声话筒 —— 「伴唱」相关（对话筒而不是音符）。 */
    val MicVocal by lazy {
        stroke(
            "micVocal",
            "m11 7.601-5.994 8.19a1 1 0 0 0 .1 1.298l.817.818a1 1 0 0 0 1.314.087L15.09 12",
            "M16.5 21.174C15.5 20.5 14.372 20 13 20c-2.058 0-3.928 2.356-6 2-2.072-.356-2.775-3.369-1.5-4.5",
            "M16 7m-5 0a5 5 0 1 0 10 0a5 5 0 1 0 -10 0", // <circle cx=16 cy=7 r=5> 转换
        )
    }

    /** 磁带 —— 复古模式（pitch 随速度联动）。 */
    val CassetteTape by lazy {
        stroke(
            "cassetteTape",
            "M4 4h16a2 2 0 0 1 2 2v12a2 2 0 0 1-2 2H4a2 2 0 0 1-2-2V6a2 2 0 0 1 2-2z", // <rect x=2 y=4 w=20 h=16 rx=2> 转换
            "M8 10m-2 0a2 2 0 1 0 4 0a2 2 0 1 0 -4 0",   // <circle cx=8 cy=10 r=2> 转换
            "M8 12h8",
            "M16 10m-2 0a2 2 0 1 0 4 0a2 2 0 1 0 -4 0",  // <circle cx=16 cy=10 r=2> 转换
            "m6 20 .7-2.9A1.4 1.4 0 0 1 8.1 16h7.8a1.4 1.4 0 0 1 1.4 1l.7 3",
        )
    }

    /** 方框 + 笔 —— 「编辑/重命名」。 */
    val SquarePen by lazy {
        stroke(
            "squarePen",
            "M12 3H5a2 2 0 0 0-2 2v14a2 2 0 0 0 2 2h14a2 2 0 0 0 2-2v-7",
            "M18.375 2.625a1 1 0 0 1 3 3l-9.013 9.014a2 2 0 0 1-.853.505l-2.873.84a.5.5 0 0 1-.62-.62l.84-2.873a2 2 0 0 1 .506-.852z",
        )
    }

    /** 文件夹 + 进入箭头 —— 「批量迁移歌曲」（搬进别的歌单/文件夹）。 */
    val FolderInput by lazy {
        stroke(
            "folderInput",
            "M2 9V5a2 2 0 0 1 2-2h3.9a2 2 0 0 1 1.69.9l.81 1.2a2 2 0 0 0 1.67.9H20a2 2 0 0 1 2 2v10a2 2 0 0 1-2 2H4a2 2 0 0 1-2-2v-1",
            "M2 13h10",
            "m9 16 3-3-3-3",
        )
    }

    /** 分叉 —— 「专辑整轨拆分为单曲」。 */
    val Split by lazy {
        stroke(
            "split",
            "M16 3h5v5",
            "M8 3H3v5",
            "M12 22v-8.3a4 4 0 0 0-1.172-2.872L3 3",
            "m15 9 6-6",
        )
    }

    /** 人像 + 齿轮 —— 「管理归属」（管理这位歌手）。 */
    val UserRoundCog by lazy {
        stroke(
            "userRoundCog",
            "m14.305 19.53.923-.382",
            "m15.228 16.852-.923-.383",
            "m16.852 15.228-.383-.923",
            "m16.852 20.772-.383.924",
            "m19.148 15.228.383-.923",
            "m19.53 21.696-.382-.924",
            "M2 21a8 8 0 0 1 10.434-7.62",
            "m20.772 16.852.924-.383",
            "m20.772 19.148.924.383",
            "M10 8m-5 0a5 5 0 1 0 10 0a5 5 0 1 0 -10 0",  // <circle cx=10 cy=8 r=5> 转换
            "M18 18m-3 0a3 3 0 1 0 6 0a3 3 0 1 0 -6 0",   // <circle cx=18 cy=18 r=3> 转换
        )
    }

    /** 打开的书 —— 「歌词本」（比书架更贴"翻开的歌词"）。 */
    val BookText by lazy {
        stroke(
            "bookText",
            "M4 19.5v-15A2.5 2.5 0 0 1 6.5 2H19a1 1 0 0 1 1 1v18a1 1 0 0 1-1 1H6.5a1 1 0 0 1 0-5H20",
            "M8 11h8",
            "M8 7h6",
        )
    }

    /** 扫描框 + 文字 —— 「自动匹配歌词」（扫描文本）。 */
    val ScanText by lazy {
        stroke(
            "scanText",
            "M3 7V5a2 2 0 0 1 2-2h2",
            "M17 3h2a2 2 0 0 1 2 2v2",
            "M21 17v2a2 2 0 0 1-2 2h-2",
            "M7 21H5a2 2 0 0 1-2-2v-2",
            "M7 8h8",
            "M7 12h10",
            "M7 16h6",
        )
    }

    /** 咖啡 —— 「请开发者喝杯咖啡吧」。 */
    val Coffee by lazy {
        stroke(
            "coffee",
            "M10 2v2",
            "M14 2v2",
            "M16 8a1 1 0 0 1 1 1v8a4 4 0 0 1-4 4H7a4 4 0 0 1-4-4V9a1 1 0 0 1 1-1h14a4 4 0 1 1 0 8h-1",
            "M6 2v2",
        )
    }

    /**
     * 播客 —— 播放速度「现代模式」档（定稿 定）。
     *
     * 理由（用户认同）：副标题本来就写着"播客效果"，图标与文字一致不用猜；
     * 播客类应用的倍速正是"变速不变调"的典型场景；与「复古＝磁带」构成
     * **旧媒体 ↔ 新媒体**的一对，一眼能分清。备选 `disc-3` 被否（与「原曲」的圆盘几乎一样）。
     */
    val Podcast by lazy {
        stroke(
            "podcast",
            "M12 17v4",
            // ⚠️ 弧参数必须**显式空格分隔**（2026-10-22 真机报障"现代模式图标显示不全"）：
            // 官方 lucide 源里是紧凑写法 "a6 6 0 00-3-5.197"（两个 flag 连写、且 flag
            // 紧跟负号）。Compose 的 PathParser 对这种写法解析失败 —— 用 JVM 实测
            // addPathNodes 后整条弧被**静默丢弃**，只剩 MoveTo，于是四道电波全不画。
            "M18 11a6 6 0 0 0 -3 -5.197",
            "M2 11a10 10 0 0 1 5 -8.662",
            "M22 11a10 10 0 0 0 -5 -8.662",
            "M6 11a6 6 0 0 1 3 -5.197",
            "M9 21h6",
            // <rect x=10 y=9 width=4 height=8 rx=2> —— 胶囊，转成 4 段 arc（stroke() 不吃 <rect>）
            "M12 9a2 2 0 0 1 2 2v4a2 2 0 0 1-2 2a2 2 0 0 1-2-2v-4a2 2 0 0 1 2-2z",
        )
    }

    // ── 图标审查阶段二 · 第 2 轮（定稿 在第二轮对照页上选定）──────────────

    /** 高音谱号 —— 播放页菜单「升降 Key」（原 `SlidersBold`，滑块读起来像 EQ/设置）。 */
    val ClefTreble by lazy {
        stroke(
            "clefTreble",
            "M10.586 21.414a2 2 0 0 0 3.378-1.791L11.036 4.377a2 2 0 1 1 3.378 1.037C12.414 7.414 7 8 7 13a5 5 0 0 0 5 5 5 4 0 0 0 5-4 3 3 0 0 0-3-3 3 2 0 0 0-3 2",
        )
    }

    /** 人像 + 放大镜 —— 歌手页「选择写真」（原 `User`；"给这位歌手找图"）。 */
    val UserRoundSearch by lazy {
        stroke(
            "userRoundSearch",
            "M10 8m-5 0a5 5 0 1 0 10 0a5 5 0 1 0 -10 0",   // <circle cx=10 cy=8 r=5> 转换
            "M2 21a8 8 0 0 1 10.434-7.62",
            "M18 18m-3 0a3 3 0 1 0 6 0a3 3 0 1 0 -6 0",     // <circle cx=18 cy=18 r=3> 转换
            "m22 22-1.9-1.9",
        )
    }

    /**
     * 快进（**描边版**）—— 歌词本设置「歌词制作人行略过翻译」（"跳过"）。
     *
     * ⚠️ 名字带 `Outline` 是因为项目里**已有一个填充版的 `SkipForward`**（第 468 行，
     * kebab 名 `skipFwd`，用在播放控制上）。那一版是实心的，塞进设置行会重演
     * "填充图标混进描边图标"的老问题，所以这里另加一个 Lucide 官方描边版。
     */
    val SkipForwardOutline by lazy {
        stroke(
            "skipForwardOutline",
            "M21 4v16",
            "M6.029 4.285A2 2 0 0 0 3 6v12a2 2 0 0 0 3.029 1.715l9.997-5.998a2 2 0 0 0 .003-3.432z",
        )
    }

    /** 三个立方体 —— 歌词源管理「内置歌词源（逐行）」。 */
    val Boxes by lazy {
        stroke(
            "boxes",
            "M2.97 12.92A2 2 0 0 0 2 14.63v3.24a2 2 0 0 0 .97 1.71l3 1.8a2 2 0 0 0 2.06 0L12 19v-5.5l-5-3-4.03 2.42Z",
            "m7 16.5-4.74-2.85",
            "m7 16.5 5-3",
            "M7 16.5v5.17",
            "M12 13.5V19l3.97 2.38a2 2 0 0 0 2.06 0l3-1.8a2 2 0 0 0 .97-1.71v-3.24a2 2 0 0 0-.97-1.71L17 10.5l-5 3Z",
            "m17 16.5-5-3",
            "m17 16.5 4.74-2.85",
            "M17 16.5v5.17",
            "M7.97 4.42A2 2 0 0 0 7 6.13v4.37l5 3 5-3V6.13a2 2 0 0 0-.97-1.71l-3-1.8a2 2 0 0 0-2.06 0l-3 1.8Z",
            "M12 8 7.26 5.15",
            "m12 8 4.74-2.85",
            "M12 13.5V8",
        )
    }

    /** 文件 + 齿轮 —— 歌词源管理「自定义歌词源」（可自己配的源）。 */
    val FileCog by lazy {
        stroke(
            "fileCog",
            "M15 8a1 1 0 0 1-1-1V2a2.4 2.4 0 0 1 1.704.706l3.588 3.588A2.4 2.4 0 0 1 20 8z",
            "M20 8v12a2 2 0 0 1-2 2h-4.182",
            "m3.305 19.53.923-.382",
            "M4 10.592V4a2 2 0 0 1 2-2h8",
            "m4.228 16.852-.924-.383",
            "m5.852 15.228-.383-.923",
            "m5.852 20.772-.383.924",
            "m8.148 15.228.383-.923",
            "m8.53 21.696-.382-.924",
            "m9.773 16.852.922-.383",
            "m9.773 19.148.922.383",
            "M7 18m-3 0a3 3 0 1 0 6 0a3 3 0 1 0 -6 0",      // <circle cx=7 cy=18 r=3> 转换
        )
    }
}
