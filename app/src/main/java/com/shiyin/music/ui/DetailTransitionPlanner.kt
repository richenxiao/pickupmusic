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
 */
object DetailTransitionPlanner {

    /** root 坐标矩形 → 宿主内容坐标（文字/封面飞行层相对 host 内容原点）。 */
    private fun toHost(r: Rect, hostOrigin: Offset): Rect = Rect(
        r.left - hostOrigin.x,
        r.top - hostOrigin.y,
        r.right - hostOrigin.x,
        r.bottom - hostOrigin.y,
    )

    /**
     * 进入计划。字段即宿主要写入的状态：
     *  · [flyTo]            —— 封面飞行体起点/终点（宿主坐标；null = 不飞封面）
     *  · [fliesTitle]       —— 本入口是否飞标题（元素开关）
     *  · [hideDetailTitle]  —— 详情侧真实标题是否从第一次组合就隐藏
     *  · [showTitleFlyer]/[showArtistFlyer] —— 是否组合文字/歌手名飞行体
     */
    data class EnterPlan(
        val flyTo: Rect?,
        val fliesTitle: Boolean,
        val hideDetailTitle: Boolean,
        val showTitleFlyer: Boolean,
        val showArtistFlyer: Boolean,
    )

    fun planEnter(
        flightKey: String,
        manualCover: Boolean,
        manualNoSheet: Boolean,
        /** M20 注入：直接掐掉飞行层（flySrc 恒 null，两端静态元素不再隐藏）。 */
        flyerDisabled: Boolean,
        /** 按"可见那一侧"解析好的源封面矩形（root 坐标）；宿主已用 artistAnchorKey 选过边。 */
        srcCoverRoot: Rect?,
        /** host 内容原点（root 坐标）。 */
        hostOrigin: Offset,
        titleAnchorPresent: Boolean,
        /** 进入方向歌手名锚点查询（实体, 角色）。 */
        artistNameAnchorEntering: (String, String) -> ArtistNameAnchor?,
        artistAnchorPresent: Boolean,
    ): EnterPlan {
        val flySrc = if (flyerDisabled) null else srcCoverRoot?.let { toHost(it, hostOrigin) }
        // 2026-12-10 用户拍板：歌手页 ↔ 专辑**只飞封面，不飞名字**。元素开关统一由
        // DetailFlightPolicy 判定（进入/退出同源，不再各自散写）。专辑页真实标题
        // 与普通页面一样随布局直接出现。
        val fliesTitle = DetailFlightPolicy.fliesTitle(flightKey)
        // 详情端两行字**从第一次组合就**进入"由飞行层承载"状态：隐藏真实标题的前缀、
        // 由飞行体画它。原先这条在 LaunchedEffect(open) 里置位，点击帧的真实标题
        // 还是 alpha=1（实测第 6 帧 alpha=1、第 7 帧才 0）—— 观感就是"标题先出现在
        // 终点、再跳回起点飞"（E2）。
        // 只对**飞标题**的入口隐藏：飞 = 由飞行体承载（藏真身）；不飞 = 真实标题按
        // 普通布局直接显示。2026-12-10 回归：这里曾写成 && !fliesTitle，把首页等
        // 飞标题入口的真实标题提前显示了（未落地名字已在位）。
        val hideDetailTitle = (!manualCover || manualNoSheet) && fliesTitle
        val artistNameFound = FlightKeys.artistNameOf(flightKey)?.let { n ->
            FlightKeys.artistSrcRoleOf(flightKey)?.let { r ->
                artistNameAnchorEntering(n, r) != null
            }
        } == true
        val showTitleFlyer = fliesTitle && (titleAnchorPresent || artistNameFound)

        return EnterPlan(
            flyTo = flySrc,
            fliesTitle = fliesTitle,
            hideDetailTitle = hideDetailTitle,
            showTitleFlyer = showTitleFlyer,
            showArtistFlyer = artistAnchorPresent,
        )
    }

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
        var flySrc = srcCoverRoot?.let { toHost(it, hostOrigin) }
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
