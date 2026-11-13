package com.shiyin.music.ui.detail.state

import com.shiyin.music.Tab
import com.shiyin.music.ui.DetailRef

/**
 * 详情的**起点**（架构 v1.1 §5.2，不变量 I6）：sealed，无几何默认值。
 *
 * 与 [DetailRef] 的关系：现有 `DetailRef` 把"目标 + 起点 + 渲染参数"混在一个类里，
 * 且 `startWidthPx/startRadiusDp` 带默认值（28f 是歌手头像参数，歌单漏传就变圆形——
 * 2026-11-13 用户实测）。这里把起点抽成显式类型：
 *  · [Card] 必须给出源元素宽高与圆角（调用方从源布局取，**没有默认值**）；
 *  · [PlayerWindow] 的起点几何来自播放页窗口的实时矩形，类型上不携带几何；
 *  · [None] 表示无可见源（直显入口）。
 */
sealed interface FlightOrigin {
    /** 列表/网格/卡片入口：源元素是屏上一个真实的卡片方块。 */
    data class Card(
        val flightKey: String,
        val startWidthPx: Float,
        val startRadiusDp: Float,
        /** 源卡片是否有标题文字参与飞行（所有卡片入口都是 true）。 */
        val titleFlies: Boolean,
        /** 源行是否还有独立的歌手名参与飞行（首页/搜索卡片为 true）。 */
        val artistFlies: Boolean,
    ) : FlightOrigin

    /** 播放页入口：起点是播放页那个窗口里的封面/歌手名，几何运行时给。 */
    data class PlayerWindow(
        val flightKey: String,
        /** 封面飞行用的曲目；只飞名字的入口（播放页→歌手）为 null。 */
        val trackId: Long?,
        /** 手写飞行来自歌手页专辑卡时不为 true（不隐藏/关闭播放页）。 */
        val manualNoSheet: Boolean,
    ) : FlightOrigin

    /** 无可见源：直显（最近播放/你的更新/曲目菜单等）。 */
    data object None : FlightOrigin
}

/**
 * 现有 [DetailRef] → [FlightOrigin] 的**单点映射**（Phase 1.3 接入时用；此处仅供单测）。
 *
 * 分类依据是入口族在 flightKey 上既有的前缀约定（与入口审计一致），不是新发明的协议：
 * `player-*` = 播放页窗口；`direct-*` = 无源直显；其余 = 卡片。
 */
fun originOf(r: DetailRef): FlightOrigin = when {
    r.flightKey.startsWith("player-") ->
        FlightOrigin.PlayerWindow(r.flightKey, r.coverTrackId, r.manualNoSheet)
    r.flightKey.startsWith("direct-") -> FlightOrigin.None
    else -> FlightOrigin.Card(
        flightKey = r.flightKey,
        startWidthPx = r.startWidthPx,
        startRadiusDp = r.startRadiusDp,
        titleFlies = true,
        artistFlies = r.artistFlies,
    )
}

/** 供渲染层按 tab 判定"这一份详情是否属于当前页"（与 per-tab 语义同源）。 */
fun DetailRef.belongsTo(tab: Tab): Boolean = sourceTab == tab