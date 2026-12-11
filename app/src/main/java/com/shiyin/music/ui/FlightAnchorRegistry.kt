package com.shiyin.music.ui

import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.geometry.Rect

/**
 * 2026-12-11 解耦合第 1 步：**转场锚点注册表**。
 *
 * 所有"源端几何"登记都归这里，不再散落在 MainViewModel 的各个字段上：
 *  · [srcCoverRects]   封面/写真矩形（root 坐标，参与转场的卡片/行/详情自己常驻登记）
 *  · [entryRects]      每层**进入时**的源矩形快照（源页被占位销毁后退出仍可回飞）
 *  · [titleAnchors]    专辑名/歌单名等标题锚点（按 flightKey 归档，点击帧直接取）
 *  · [artistAnchors]   专辑页歌手名锚点
 *  · [artistNameAnchors] 歌手页大字「实体+角色」锚点（进入/退出共用一对，方向相反）
 *
 * 写入方是各页面元素（onGloballyPositioned 常驻登记），读取方是转场宿主
 * （DetailOverlayHost）。MainViewModel 以**同名别名**暴露（见其 flightSrcRects /
 * srcTitleAnchors 等 getter），所以本步是纯所有权搬移，调用点与行为零变化。
 */
class FlightAnchorRegistry {

    val srcCoverRects = mutableStateMapOf<String, Rect>()
    val entryRects = HashMap<String, Rect>()
    val titleAnchors = mutableStateMapOf<String, TextAnchor>()
    val artistAnchors = mutableStateMapOf<String, TextAnchor>()
    val artistNameAnchors = mutableStateMapOf<String, ArtistNameAnchor>()

    fun titleAnchorOf(flightKey: String?): TextAnchor? =
        if (flightKey == null) null else titleAnchors[flightKey]

    fun artistAnchorOf(flightKey: String?): TextAnchor? =
        if (flightKey == null) null else artistAnchors[flightKey]

    /**
     * 2026-12-11：`artist-album-*` 的两套锚点（专辑栏子页行 / 歌手页 2 列专辑卡）
     * 用命名空间隔离。日志实测两侧曾在转场里每帧交替覆写同一个 key（rowTitle y=358
     * 与 cardTitle y=971 同帧轮写）⇒ 飞行体目标在两个位置间跳（"乱飞/剧烈抖动"）。
     * 行侧写 `artist-album-row-<专辑>`；卡片侧仍写规范 key。**所有读锚点的地方
     * 必须经本函数选边**：专辑栏开着 = 行锚（退场要落回行），否则 = 卡片锚。
     */
    fun resolvedTitleKey(flightKey: String, artistAlbumListOpen: Boolean): String =
        if (flightKey.startsWith("artist-album-") && artistAlbumListOpen)
            "artist-album-row-" + flightKey.removePrefix("artist-album-")
        else flightKey
}
