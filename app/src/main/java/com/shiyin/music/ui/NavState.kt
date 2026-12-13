package com.shiyin.music.ui

/**
 * v1.3.3 返回恢复:导航/UI 状态快照的独立类型文件。
 * 放顶层(不嵌在 MainViewModel 里)——KSP 对 VM 嵌套 data class 的符号扫描
 * 在 util.kt:264 崩(IllegalStateException,无错误信息),拆顶层文件后扫描路径
 * 独立、更简单,避开该 KSP 解析 bug。
 */

/** 歌手页局部 UI 状态快照(ArtistDetail 的展开/滚动位)——v1.3.3 返回恢复。 */
data class ArtistUiState(
    val showAllAlbums: Boolean = false,
    val songCap: Int = 5,
    val firstVisibleIndex: Int = 0,
    val firstVisibleOffset: Int = 0,
    /** 2026-12-12：横向专辑栏滚动位置（px）。下钻专辑再返回时必须回到用户离开时
     *  那一屏（B/C/D），否则卡片先重置为 A/B/C、退出时 D 的封面只能飞向"左上角
     *  的重置位"（用户实测）。 */
    val albumRailScrollPx: Int = 0,
    /** 2026-12-13：展开全部（ArtistAlbumList）纵向列表的滚动位。从展开列表里靠下的
     *  专辑（歌手作品多时）点进专辑再返回时，列表过去会重建回顶部，返回的封面就没有
     *  落点（用户："打开下面的专辑再返回就默认在顶了"）。同 albumRailScrollPx 一体保存。 */
    val albumListFirstIndex: Int = 0,
    val albumListFirstOffset: Int = 0,
)
