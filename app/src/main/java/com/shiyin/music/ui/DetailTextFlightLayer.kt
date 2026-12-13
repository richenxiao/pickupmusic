package com.shiyin.music.ui

import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import com.shiyin.music.ui.theme.OrganicColors

/**
 * 2026-12-11 解耦第 4 步：**文字飞行层单出口**。
 *
 * 过去宿主组合里三处分散的手写渲染（歌手名 [ArtistNameFlyer]、标题 [TextFlyer]、
 * 详情页歌手名 [TextFlyer]）各自内联在 DetailOverlayHost 里，判定与渲染交织。
 * 现在这层只负责"按宿主已经决策好的开关/锚点画"，开关从哪来由宿主的状态与
 * [DetailTransitionPlanner] 决定。
 *
 * 绘制顺序与层级与搬移前完全一致（歌手名 z=8；标题在歌手页也走 overlay z=8；
 * 详情歌手名留在普通层），不做任何视觉/时序改动。
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
internal fun DetailTextFlightLayer(
    phase: OverlayPhase,
    current: DetailRef,
    showTitleFlyer: Boolean,
    showArtistFlyer: Boolean,
    flyerEntering: Boolean,
    titleSrcOnScreen: Boolean,
    artistSrcOnScreen: Boolean,
    detailCoverOnScreen: Boolean,
    isArtistNameFlight: Boolean,
    artistNameSrcFinal: ArtistNameAnchor?,
    artistNameDstFinal: ArtistNameAnchor?,
    artistFlightName: String?,
    newAlbumArtistFlight: Boolean,
    onArtistNameFirstDraw: () -> Unit,
    srcTitleAnchor: TextAnchor?,
    tgtTitle: TextAnchor?,
    titleText: String,
    titlePrefixLen: Int,
    srcArtistAnchor: TextAnchor?,
    tgtArtist: TextAnchor?,
    artistText: String,
    artistPrefixLen: Int,
    hostOriginRoot: Offset,
    pageActive: Boolean,
    sharedScope: SharedTransitionScope,
    colors: OrganicColors,
    /**
     * 2026-12-13（#7 提前渲染）：飞行体的绘制期不透明度，与源行文字用同一个状态判定。
     * 源行在绘制期读 hiddenKey 决定 alpha；这里同样在**绘制期**读它。两边互补 ⇒ 不会
     * 同帧双画（落地重影），也不会"飞行体已起、源行文字还亮着"。
     * 2026-12-14：退出方向在同一窗口内淡出（见 AppRoot 调用点），不再整段 500ms 大字号。
     */
    titleAlphaNow: () -> Float = { 1f },
) {
    // 2026-11-15 残留收口：Idle 一律不画 —— 落地/取消/打断后即使 showTitleFlyer
    // 被竞态滞留，这里也画不出来（真机缺陷：专辑页残留小号专辑名黑字）。
    if (phase != OverlayPhase.Idle && showTitleFlyer && isArtistNameFlight) {
        // 歌手名：新引擎（ScaleToBounds 思路）—— 排版一次，只做位移/缩放/透明度，
        // 细体→粗体按同一 p 交叉、颜色随 p 插值；进入与退出共用同一对「实体+角色」锚点。
        val flyerLayer = with(sharedScope) {
            Modifier.renderInSharedTransitionScopeOverlay(
                zIndexInOverlay = 8f,
                renderInOverlay = { pageActive },
            )
        }
        Box(flyerLayer) {
            ArtistNameFlyer(
                src = artistNameSrcFinal!!,
                dst = artistNameDstFinal!!,
                text = artistFlightName ?: "",
                origin = hostOriginRoot,
                onFirstDraw = onArtistNameFirstDraw,
                // 3b：只有「专辑页→歌手页」走单层（其余入口仍是两层字重交叉）。
                singleLayer = newAlbumArtistFlight,
            )
        }
    } else if (phase != OverlayPhase.Idle &&
        showTitleFlyer && tgtTitle != null && srcTitleAnchor != null &&
        !isArtistNameFlight && (flyerEntering || (titleSrcOnScreen && detailCoverOnScreen))
    ) {
        val isArtist = current.type == DetailType.Artist
        // 歌手页的歌曲列表/按钮被提到了共享 overlay（z=2）；文字飞行层若留在
        // 普通层会被它们盖住（用户看到“只有图片在动”）。
        // z=8：必须在封面飞行层（z=7）**之上** —— 歌手名的落点在写真左下角，
        // 全程与写真矩形重叠，低于 7 会被写真盖住（用户实测 2026-11-13；
        // HTML 预览里文字飞行体也是后创建、压在封面飞行体之上）。返回键 z=10 仍最顶。
        val flyerLayer = if (isArtist)
            with(sharedScope) {
                Modifier.renderInSharedTransitionScopeOverlay(
                    zIndexInOverlay = 8f,
                    renderInOverlay = { pageActive },
                )
            }
        else Modifier
        Box(flyerLayer.graphicsLayer { alpha = titleAlphaNow().coerceIn(0f, 1f) }) {
            TextFlyer(
                label = "title",
                src = srcTitleAnchor,
                tgt = tgtTitle!!,
                text = titleText,
                // 歌手名的**另一端颜色**必须与那一端真实文字一致，否则落地会闪一下：
                // 专辑页头部那颗是强调色（详情打开态），播放页那颗是次要灰。
                // 之前一律用 c.text（黑）⇒ 退出时"白 → 黑 → 落地变橙"（用户实测）。
                srcColor = when {
                    !isArtist -> colors.text
                    current.flightKey.startsWith("album-artist-") -> colors.a700
                    current.flightKey.startsWith("player-artist-") &&
                        Flight.reverse -> colors.a700
                    else -> colors.n600
                },
                // 歌手名落点是写真左下角的白色大字（§4.3/§5.2），颜色要连续渐变到白。
                tgtColor = if (isArtist) Color.White else colors.text,
                weight = FontWeight.SemiBold,
                origin = hostOriginRoot,
                entering = flyerEntering,
                prefixLen = titlePrefixLen,
                // 与两端真实文字同字重：首页专辑卡是 Bold；源端真实样式
                // 尚未登记前才回退到旧默认，不能一律按 SemiBold 测量。
                sourceWeight = srcTitleAnchor.style?.fontWeight ?: FontWeight.SemiBold,
            )
        }
    }
    if (phase != OverlayPhase.Idle &&
        showArtistFlyer && tgtArtist != null && srcArtistAnchor != null &&
        (flyerEntering || (artistSrcOnScreen && detailCoverOnScreen))
    ) {
        Box {
            TextFlyer(
                label = "artist",
                src = srcArtistAnchor,
                tgt = tgtArtist!!,
                text = artistText,
                srcColor = colors.n600,
                tgtColor = colors.a700,
                weight = FontWeight.Medium,
                origin = hostOriginRoot,
                entering = flyerEntering,
                // 与标题同一套预览口径：飞行体只画"起点放得下的那截"。超出的尾部
                // 交给详情端歌手名自己画（artistFly 通道：前缀透明 + 尾部按 tailAlpha
                // 淡入淡出），于是长歌手名不再等落地才卡一下变 `…`。
                prefixLen = artistPrefixLen,
                // 退出落地帧画在卡片歌手名上：用源端真实样式（Medium 11sp），
                // 否则落地那一帧字重从 Medium 跳到 SemiBold 回退值，撤层时抖一下。
                sourceWeight = srcArtistAnchor.style?.fontWeight ?: FontWeight.SemiBold,
            )
        }
    }
}
