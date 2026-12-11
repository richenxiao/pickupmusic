package com.shiyin.music.ui

/**
 * 2026-12-11 解耦第 2 步：**转场键名解析与歌手名锚点选择**（纯函数）。
 *
 * 过去这套"按 flightKey 解析实体/角色、按实体+角色挑锚点"的判定散在 AppRoot 与
 * MainViewModel 两侧（宿主进出块各写一段 `startsWith`）。收口到这里之后：
 *  · 宿主/VM 只负责持有状态与执行，解析口径只有一处；
 *  · 新增入口 = 在这里加一行解析，而不是去进出块里各自补分支。
 *
 * 本文件不持有任何状态，输入输出都是值 —— 行为与搬移前逐点一致。
 */
object FlightKeys {

    /** 歌手名飞行 flightKey → 实体名（`album-artist-<名>` / `player-artist-<名>`）。 */
    fun artistNameOf(flightKey: String?): String? = when {
        flightKey == null -> null
        flightKey.startsWith("album-artist-") -> flightKey.removePrefix("album-artist-")
        flightKey.startsWith("player-artist-") -> flightKey.removePrefix("player-artist-")
        else -> null
    }

    /** 歌手名飞行 flightKey → 源端角色（专辑页 / 播放页）。 */
    fun artistSrcRoleOf(flightKey: String?): String? = when {
        flightKey == null -> null
        flightKey.startsWith("album-artist-") -> ArtistRole.Album
        flightKey.startsWith("player-artist-") -> ArtistRole.Player
        else -> null
    }

    /**
     * 歌手页入口的实体名（覆盖面比 [artistNameOf] 宽）：
     * 专辑/播放页点名字、搜索结果、音乐库歌手入口都走同一套名字飞行引擎。
     * `lib-` 的飞行键是库条目 key（`lib-artist:<名字>`），剥前缀会剩整串条目 key，
     * 所以直接用实体 id（它就是真实歌手名）。
     *
     * 调用方需先确认详情类型是 Artist。
     */
    fun artistNameForArtistDetail(flightKey: String, id: String): String? = when {
        flightKey.startsWith("album-artist-") -> flightKey.removePrefix("album-artist-")
        flightKey.startsWith("player-artist-") -> flightKey.removePrefix("player-artist-")
        flightKey.startsWith("search-top-artist-") -> flightKey.removePrefix("search-top-artist-")
        flightKey.startsWith("lib-") -> id
        else -> null
    }

    /** 歌手名锚点归档键：按「实体 + 角色」登记，不按位置/文字匹配。 */
    fun artistNameAnchorKey(name: String, role: String) = "artist|${name.trim()}|$role"

    /**
     * 进入方向：优先当前页面的同角色锚点，播放页入口回落到关闭前取走的快照。
     * `lookup` 即按（实体, 角色）查锚点；`pendingSrc` 是播放页关闭前那份起点快照。
     */
    fun artistAnchorEntering(
        name: String,
        role: String,
        lookup: (String, String) -> ArtistNameAnchor?,
        pendingSrc: Pair<String, ArtistNameAnchor>?,
    ): ArtistNameAnchor? =
        lookup(name, role) ?: pendingSrc?.takeIf { it.first == name }?.second

    /**
     * 退出方向：只认**当前可见页面**上的同名锚点（专辑页优先，其次播放页）。
     * 都找不到 = 不飞（由整层淡出接管）。
     */
    fun artistAnchorExiting(
        name: String,
        lookup: (String, String) -> ArtistNameAnchor?,
    ): ArtistNameAnchor? =
        lookup(name, ArtistRole.Album) ?: lookup(name, ArtistRole.Player)
}
