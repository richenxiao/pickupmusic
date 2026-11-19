package com.shiyin.music.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

/**
 * 歌手名飞行锚点：按「实体 + 角色」登记（如 `artist|杨丞琳|album` / `artist|杨丞琳|hero`），
 * 不按文字内容/位置匹配。进入与退出用同一对锚点、方向相反。
 *
 * 与 [TextAnchor] 的区别：这里带上**这一端真实字形参数**（字重/颜色/行高/行数/可用宽度）。
 * 飞行体按**终点字号**只排版一次，两端外观差异全部由 位移/缩放/透明度/字重交叉 表达。
 */
data class ArtistNameAnchor(
    val rect: Rect,
    val fontSizeSp: Float,
    val color: Color,
    val weight: FontWeight,
    val lineHeightSp: Float? = null,
    val maxLines: Int = 1,
    val availWidthPx: Float = rect.width,
    /**
     * 这一端真实文字节点的完整样式（`TextLayoutResult.layoutInput.style`）。
     * null = 未知，飞行体退回 `body()`。见 [TextAnchor.style] 的说明（2026-11-17 落地跳变）。
     */
    val style: androidx.compose.ui.text.TextStyle? = null,
)

/** 锚点角色。 */
object ArtistRole {
    /** 专辑详情页头部的歌手名（多创作者时每位一条）。 */
    const val Album = "album"
    /** 播放页的歌手名。 */
    const val Player = "player"
    /** 歌手页写真左下角的大字标题。 */
    const val Hero = "hero"
}

/**
 * 歌手名飞行层（ScaleToBounds 思路的手写实现）：
 *
 *  1. **只排版一次**：按终态（目标字号 + 目标可用宽度 + 目标行数）分别量一次细体、粗体
 *     两层 TextLayoutResult，动画期间不再测量、不再走 Compose 排版，只在 Canvas 上
 *     `drawText` + 变换。
 *  2. 几何按两锚点矩形插值，每层各自缩放到当前矩形（宽度对齐）；颜色按 p 线性插值。
 *     **旧路径**：细体→粗体按同一进度交叉淡入淡出（alpha 1-p / p）。
 *     **单层路径**（[singleLayer]，3b 专辑页→歌手页）：任何一帧只有一层字、字重在中点
 *     一次性切换，不做交叉 —— 飞行期间不存在"两份字"叠影。
 *  3. p=1 时粗体层 scale=1、alpha=1、颜色=终点真实色、排版=终点真实排版 ⇒ 与目标页稳态
 *     逐像素一致，交接同帧完成。
 *  4. 进入/退出共用：调用方始终传「源（列表侧）→ 目标（详情侧）」与 [Flight.geometryP]，
 *     退出时 p 由 1→0，实现自然反向。
 */
@Composable
fun ArtistNameFlyer(
    src: ArtistNameAnchor,
    dst: ArtistNameAnchor,
    text: String,
    origin: Offset,
    probeKey: String = "text:title",
    onFirstDraw: () -> Unit = {},
    /**
     * 单层模式（3b：专辑页 → 歌手页）：整段只画**一层字**，不做字重交叉淡化。
     *
     * 两端仍分别用源端/落点端的真实字重（0 进度与起点逐像素一致、1 进度与落点一致）；
     * 字重只在几何中点一次性切换，任何一帧都不存在"两份字"叠影。字号/位置/颜色
     * 仍随进度连续插值。false = 旧路径（其余三个入口），行为完全不变。
     */
    singleLayer: Boolean = false,
) {
    // 进度在**本组合作用域内**读：宿主每帧重组的根因就是"宿主在组合期读 Flight"。
    // 读进飞行体自己这层，每帧只有飞行体（Canvas + 探针）重组，详情页/宿主不参与。
    // 仍是组合期读（与封面共享元素同一帧口径，D3 的下限依赖这个相位）。
    val progress: Float = Flight.geometryP
    if (text.isEmpty() || dst.rect.width <= 0f || dst.rect.height <= 0f) return
    val measurer = rememberTextMeasurer()
    val availW = (if (dst.availWidthPx > 0f) dst.availWidthPx else dst.rect.width)
        .roundToInt().coerceAtLeast(1)
    val maxLines = dst.maxLines.coerceAtLeast(1)

    // 必须与目标页真实 Text 的**同一套样式**：Material3 Text 会把显式参数合并到
    // LocalTextStyle（字距等来自主题），直接手搓 TextStyle 会差一点字距 ⇒ 终帧宽度
    // 与真实文字不一致（实测 292 vs 303px，交接帧出现两套字重/字距叠影）。
    val themed = androidx.compose.material3.LocalTextStyle.current
    fun layoutFor(weight: FontWeight, style: androidx.compose.ui.text.TextStyle): TextLayoutResult =
        measurer.measure(
            text = AnnotatedString(text),
            style = style.copy(fontSize = dst.fontSizeSp.sp, fontWeight = weight, color = Color.Black)
                .let { if (dst.lineHeightSp != null) it.copy(lineHeight = dst.lineHeightSp.sp) else it },
            overflow = TextOverflow.Ellipsis,
            softWrap = true,
            maxLines = maxLines,
            constraints = Constraints(maxWidth = availW),
        )

    // 两层各量一次；key 全部是这一端的真实排版参数，飞行期间不重排。
    // 细体层用**源端真实样式**（专辑页/播放页的歌手名都是显式 body() = Figtree），
    // 粗体层用详情页大字那套（Material3 Text 参数合并到 LocalTextStyle）。两端各用
    // 自己的字族，落地交接才不会换字体。
    // 两端用**各自真实文字节点**的样式（fontFamily/字距等全带上，2026-11-17 落地跳变修复）：
    // 起点端是列表/专辑页那行小字，终点端是歌手页大字（它没显式 fontFamily ⇒ 主题默认字体）。
    // 拿不到真实样式时才退回旧口径（body() / LocalTextStyle）。
    val srcStyle = src.style ?: com.shiyin.music.ui.components.body(dst.fontSizeSp, src.weight, Color.Black)
    val dstStyle = dst.style ?: themed
    val light = remember(measurer, text, dst.fontSizeSp, dst.lineHeightSp, maxLines, availW, src.weight) {
        layoutFor(src.weight, srcStyle)
    }
    val heavy = remember(measurer, text, dst.fontSizeSp, dst.lineHeightSp, maxLines, availW, dst.weight) {
        layoutFor(dst.weight, dstStyle)
    }

    // 终帧交给**与目标页同一个 Text** 绘制：drawText 与 Text 的栅格化在个别字形上
    // 仍差 1px（实测交接帧 20.8% 像素差），只有同一组合路径才能做到逐像素一致。
    val landedSrc = progress.coerceIn(0f, 1f) <= 0.005f
    if (landedSrc) {
        // 退出终帧：与**源端真实 Text** 同一组合路径（专辑页/播放页的歌手名），
        // 保证飞回落地那一帧与静态名字逐像素一致。
        val d = androidx.compose.ui.platform.LocalDensity.current
        val wDp = with(d) { (if (src.availWidthPx > 0f) src.availWidthPx else src.rect.width).toDp() }
        androidx.compose.foundation.layout.Box(
            Modifier
                .offset {
                    androidx.compose.ui.unit.IntOffset(
                        (src.rect.left - origin.x).roundToInt(),
                        (src.rect.top - origin.y).roundToInt(),
                    )
                }
                .then(if (wDp.value > 0f) Modifier.width(wDp) else Modifier)
        ) {
            androidx.compose.material3.Text(
                AnnotatedString(text),
                // 源端真实样式：行高若源端没显式指定，这里也**不能**补一个近似值
                // （补 1.1× 会让节点内基线偏移，交接帧字形边缘 AA 不一致）。
                // 2026-11-17：整份样式取自源端真实文字节点（fontFamily 等不再手搓）。
                style = (src.style ?: com.shiyin.music.ui.components.body(
                    src.fontSizeSp, src.weight, src.color,
                )).copy(fontSize = src.fontSizeSp.sp, color = src.color).let {
                    if (src.lineHeightSp != null) it.copy(lineHeight = src.lineHeightSp.sp) else it
                },
                softWrap = false,
                maxLines = src.maxLines.coerceAtLeast(1),
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (AnimProbe.enabled) {
            val sx = src.rect.left - origin.x
            val sy = src.rect.top - origin.y
            AnimProbe.record(
                probeKey,
                mapOf(
                    "p" to progress, "x" to sx, "y" to sy,
                    "cr" to src.color.red, "cg" to src.color.green, "cb" to src.color.blue,
                    "sx" to 1f, "sy" to 1f,
                    "ex" to (dst.rect.left - origin.x), "ey" to (dst.rect.top - origin.y),
                    "sx0" to sx, "sy0" to sy,
                    "exRoot" to dst.rect.left, "eyRoot" to dst.rect.top,
                    "tw" to dst.rect.width, "th" to dst.rect.height,
                    "termLineCount" to 1f, "lineCount" to 1f,
                    "fontSizeSp" to src.fontSizeSp,
                    "lineHeightSp" to (src.lineHeightSp ?: -1f),
                    "landed" to 1f,
                ),
                text,
            )
        }
        return
    }

    val landed = progress.coerceIn(0f, 1f) >= 0.995f
    if (landed) {
        val d = androidx.compose.ui.platform.LocalDensity.current
        val wDp = with(d) { (if (dst.availWidthPx > 0f) dst.availWidthPx else dst.rect.width).toDp() }
        androidx.compose.foundation.layout.Box(
            Modifier
                .offset {
                    androidx.compose.ui.unit.IntOffset(
                        (dst.rect.left - origin.x).roundToInt(),
                        (dst.rect.top - origin.y).roundToInt(),
                    )
                }
                .then(if (wDp.value > 0f) Modifier.width(wDp) else Modifier)
        ) {
            androidx.compose.material3.Text(
                AnnotatedString(text),
                // 与歌手页真实大字用**完全相同的样式**（2026-11-17：直接取该节点
                // layoutInput.style —— 它没有显式 fontFamily，是主题默认字体；
                // 以前这里只传参数、由 Material3 合并 LocalTextStyle，飞行体却用 Figtree
                // 排版，落地那一帧整块换字体）。
                style = dst.style?.copy(
                    fontSize = dst.fontSizeSp.sp,
                    fontWeight = dst.weight,
                    color = dst.color,
                    lineHeight = (dst.lineHeightSp ?: dst.fontSizeSp * 1.1f).sp,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Start,
                ) ?: androidx.compose.ui.text.TextStyle(
                    color = dst.color,
                    fontWeight = dst.weight,
                    fontSize = dst.fontSizeSp.sp,
                    lineHeight = (dst.lineHeightSp ?: dst.fontSizeSp * 1.1f).sp,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Start,
                ),
                softWrap = true,
                maxLines = maxLines,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (AnimProbe.enabled) {
            val dw = dst.rect.left - origin.x
            val dt = dst.rect.top - origin.y
            AnimProbe.record(
                probeKey,
                mapOf(
                    "p" to progress, "x" to dw, "y" to dt,
                    "cr" to dst.color.red, "cg" to dst.color.green, "cb" to dst.color.blue,
                    "sx" to 1f, "sy" to 1f,
                    "ex" to dw, "ey" to dt, "sx0" to (src.rect.left - origin.x),
                    "sy0" to (src.rect.top - origin.y),
                    "exRoot" to dst.rect.left, "eyRoot" to dst.rect.top,
                    "tw" to dst.rect.width, "th" to dst.rect.height,
                    "termLineCount" to 1f, "lineCount" to 1f,
                    "fontSizeSp" to dst.fontSizeSp, "lineHeightSp" to (dst.lineHeightSp ?: -1f),
                    "landed" to 1f,
                ),
                text,
            )
        }
        return
    }

    // 首帧画完之后才允许源端隐藏原文字（先画后藏，不重影）。
    LaunchedEffect(Unit) {
        withFrameNanos { }
        onFirstDraw()
    }

    val p = progress.coerceIn(0f, 1f)
    // 两锚点矩形插值（root 坐标 → 宿主内容坐标）。
    val left = (src.rect.left + (dst.rect.left - src.rect.left) * p) - origin.x
    val top = (src.rect.top + (dst.rect.top - src.rect.top) * p) - origin.y
    val w = src.rect.width + (dst.rect.width - src.rect.width) * p
    val h = src.rect.height + (dst.rect.height - src.rect.height) * p
    val color = androidx.compose.ui.graphics.lerp(src.color, dst.color, p)
    val scaleNow = (h / heavy.size.height.toFloat().coerceAtLeast(1f)).coerceAtLeast(0.01f)
    // 单层模式（3b）：同一时刻只有一层 alpha=1、另一层 0 —— 不做交叉，
    // 字重在中点一次性切换；任何一帧都只有一份字。旧路径：1-p / p 交叉。
    val lightA = if (singleLayer) { if (p < 0.5f) 1f else 0f } else 1f - p
    val heavyA = if (singleLayer) 1f - lightA else p

    if (AnimProbe.enabled) {
        AnimProbe.record(
            probeKey + ":scale",
            mapOf(
                "p" to p,
                "left" to left, "top" to top, "w" to w, "h" to h,
                "s" to scaleNow,
                "lightA" to lightA, "heavyA" to heavyA,
                "lightW" to light.size.width.toFloat(), "heavyW" to heavy.size.width.toFloat(),
            ),
        )
    }

    Canvas(Modifier.fillMaxSize()) {
        val pNow = progress.coerceIn(0f, 1f)
        fun layer(lay: TextLayoutResult, alpha: Float, snap: Boolean) {
            if (alpha <= 0.001f) return
            // 终帧（p≈1）必须**逐像素**等于目标页稳态：宽度锚点与实测排版宽度可能差
            // 1–2px（不同测量路径的取整），按比例缩放会把右端推开一点点，交接帧出现
            // 两套字叠影。落定端直接取 scale=1、左上角取锚点。
            val sx = if (snap) 1f
            else (w / lay.size.width.toFloat().coerceAtLeast(1f)).coerceAtLeast(0.01f)
            val sy = if (snap) 1f
            else (h / lay.size.height.toFloat().coerceAtLeast(1f)).coerceAtLeast(0.01f)
            withTransform({
                translate(left, top)
                scale(sx, sy, pivot = Offset.Zero)
            }) {
                drawText(
                    textLayoutResult = lay,
                    color = color,
                    topLeft = Offset.Zero,
                    alpha = alpha,
                )
            }
        }
        // 细体（源字重）→ 粗体（详情字重）。
        // 旧路径：两层按同一 p 交叉淡入淡出（飞行中短暂"两份字"）。
        // 新路径（单层）：alphas 恒为 (1,0)/(0,1) —— 任何一帧只有一份字。
        layer(light, lightA, snap = pNow <= 0.001f)
        layer(heavy, heavyA, snap = pNow >= 0.995f)

        // 探针口径与旧文字飞行体（text:title）兼容：
        //  x/y = 首行块左上的宿主坐标；sx = 有效字号比；exRoot/eyRoot/tw/th 供 A11 交接比对。
        if (AnimProbe.enabled) {
            AnimProbe.record(
                probeKey,
                mapOf(
                    "p" to pNow,
                    "x" to left,
                    "y" to top,
                    "cr" to color.red, "cg" to color.green, "cb" to color.blue,
                    "sx" to scaleNow,
                    "sy" to scaleNow,
                    "ex" to (dst.rect.left - origin.x),
                    "ey" to (dst.rect.top - origin.y),
                    "sx0" to (src.rect.left - origin.x),
                    "sy0" to (src.rect.top - origin.y),
                    "exRoot" to dst.rect.left,
                    "eyRoot" to dst.rect.top,
                    "tw" to dst.rect.width,
                    "th" to dst.rect.height,
                    "termLineCount" to heavy.lineCount.toFloat(),
                    "lineCount" to heavy.lineCount.toFloat(),
                    "fontSizeSp" to (dst.fontSizeSp * scaleNow),
                    "lineHeightSp" to (dst.lineHeightSp ?: -1f),
                    "landed" to 0f,
                ),
                text,
            )
        }
    }
}