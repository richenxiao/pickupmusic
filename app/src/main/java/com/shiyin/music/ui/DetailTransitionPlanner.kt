package com.shiyin.music.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect

/**
 * 2026-12-11 解耦第 3 步：**转场计划生成器**。
 *
 * 宿主（DetailOverlayHost）过去在"同步进入 / 同步退出"两个块里各自现算
 * "飞哪些元素、藏哪些文字、从哪飞到哪、用哪个锚点"。这些判定彼此纠缠，
 * 改一个入口要同时改两处，且很容易漏掉方向差异。
 *
 * 这里把判定收成**纯函数**：输入都是值（或只读查询），输出一个计划数据类；
 * 宿主只负责把计划落到 Compose 状态/统一时钟上。视觉与时序仍由宿主执行，
 * 本文件不碰任何状态。
 *
 * 搬迁约定：逐块搬、每块验证；先 [planExit]，再 [planEnter]。
 */
object DetailTransitionPlanner {

    /**
     * 退出计划。字段即宿主要写入的状态：
     *  · [flyFrom]/[flyTo]  —— 封面飞行体的起止矩形（宿主坐标系；null = 不飞封面）
     *  · [tgtCover]         —— 提升返回时可能被清空的封面终点（原 tgtCover）
     *  · [anchorKey]        —— 起飞帧锁存的标题目标锚点 key（行/卡片命名空间已选边）
     *  · [titleAnchor]      —— 上述 key 对应的标题锚点快照（null = 没有标题锚点）
     *  · [hideDetailTitle]  —— 详情侧真实标题是否从起飞帧隐藏（= 是否飞标题）
     *  · [showTitleFlyer]/[showArtistFlyer] —— 是否组合文字/歌手名飞行体
     *  · [hideSourceTitle]  —— 源页标题是否隐藏（vm.detailTextHiddenKey）
     *
     * 判定与搬移前逐点一致：
     *  · 起点矩形优先取"当前可见那一侧"的封面，其次规范 key，最后进入快照；
     *  · 提升返回（promoteBehind）时，终点缺失或可疑（宽度 ≥ 屏宽 90%）则整段不飞；
     *  · 标题飞行体只在"飞标题"入口且目标锚点存在（标题锚或退出方向歌手名锚）时组合；
     *  · 源页标题在封面已滚出详情时仍隐藏（名字不参与过渡，不能等到落地才刷新）。
     */
    data class ExitPlan(
        val flyFrom: Rect?,
        val flyTo: Rect?,
        val tgtCover: Rect?,
        val anchorKey: String,
        val titleAnchor: TextAnchor?,
        val hideDetailTitle: Boolean,
        val showTitleFlyer: Boolean,
        val showArtistFlyer: Boolean,
        val hideSourceTitle: Boolean,
    )

    fun planExit(
        flightKey: String,
        detailType: DetailType,
        /** 按"可见那一侧"解析好的源封面矩形（root 坐标）；宿主已用 artistAnchorKey 选过边。 */
        srcCoverRoot: Rect?,
        /** host 内容原点（root 坐标），用于把 root 矩形换算到宿主坐标。 */
        hostOrigin: Offset,
        /** 宿主当前 flyDst（详情封面最后实测矩形，宿主坐标）。 */
        flyDst: Rect?,
        /** 宿主当前 tgtCover。 */
        tgtCover: Rect?,
        promoteBehind: Boolean,
        rootWidth: Int,
        rootHeight: Int,
        resolveAnchorKey: (String) -> String,
        titleAnchorOf: (String?) -> TextAnchor?,
        artistNameAnchorExiting: (String) -> ArtistNameAnchor?,
        artistAnchorPresent: Boolean,
    ): ExitPlan {
        val toHost: (Rect) -> Rect = { r ->
            Rect(
                r.left - hostOrigin.x,
                r.top - hostOrigin.y,
                r.right - hostOrigin.x,
                r.bottom - hostOrigin.y,
            )
        }
        var flySrc = srcCoverRoot?.let(toHost)
        var dst = flyDst
        var tgt = tgtCover
        // 2026-12-07 的旧病灶仍要防：写真矩形 0,0,720,640 曾泄漏成起点 → 封面整屏
        // 闪一下。封面宽不可能接近整屏（实测 480 vs 720），按此丢弃可疑矩形。
        if (promoteBehind && (dst == null || dst.width >= rootWidth * 0.9f)) {
            tgt = null
            dst = null
            flySrc = null
        }

        val fliesTitle = DetailFlightPolicy.fliesTitle(flightKey)
        val hideDetailTitle = DetailFlightPolicy.hideDetailTitleOnExit(flightKey)
        // 起飞帧锁存目标锚点 key（见宿主 exitAnchorKey / exitTitleAnchor 注释）：
        // 整段飞行既不按开合状态改道，也不追着正在滑出的行跑。
        val anchorKey = resolveAnchorKey(flightKey)
        val titleAnchor = titleAnchorOf(anchorKey)
        val artistNameFound = FlightKeys.artistNameOf(flightKey)
            ?.let { artistNameAnchorExiting(it) } != null
        // 与进入侧同一个教训：这两个开关若留给 LaunchedEffect 去置位，退出第 1–3 帧
        // 真实标题已藏、飞行体还没组合 ⇒ 标题行整段空白。
        val showTitleFlyer = fliesTitle && (titleAnchor != null || artistNameFound)
        // 同进入侧：源页文字的隐藏与飞行体组合同帧写入，避免"两边文字同时亮一帧"。
        // 封面已滚出详情时只飞封面；源页专辑名不参与过渡，不能藏到落地后刷新。
        val coverOnScreen = tgt != null &&
            tgt.width > 0f && tgt.height > 0f && tgt.bottom > 0f && tgt.top < rootHeight
        val hideSourceTitle = fliesTitle &&
            (tgt == null || coverOnScreen || detailType == DetailType.Artist)

        return ExitPlan(
            flyFrom = dst,
            flyTo = flySrc,
            tgtCover = tgt,
            anchorKey = anchorKey,
            titleAnchor = titleAnchor,
            hideDetailTitle = hideDetailTitle,
            showTitleFlyer = showTitleFlyer,
            showArtistFlyer = artistAnchorPresent,
            hideSourceTitle = hideSourceTitle,
        )
    }
}
