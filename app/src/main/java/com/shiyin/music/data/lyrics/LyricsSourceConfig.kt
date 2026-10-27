package com.shiyin.music.data.lyrics

/**
 * v1.3.10 需求 A29:歌词源的**运行时配置**。
 *
 * 与写真源 [com.shiyin.music.data.image.ImageSourceConfig] 同模式:设置在 VM 里变更后推到这里,
 * 取歌词链路(LyricsFetcher)零依赖地读——不需要把 SettingsStore 塞进每一层。
 */
object LyricsSourceConfig {

    /** 被用户关掉的内置源名(如 "LRCLIB" / "网易云音乐" / "LrcShare")。 */
    @Volatile
    var disabledBuiltins: Set<String> = emptySet()

    /** 用户自定义源(设置页"歌词源管理"里添加)。 */
    @Volatile
    var customSources: List<CustomLyricsSourceDef> = emptyList()

    /**
     * 2026-10-27：歌词源的**查询顺序**（用户在「歌词源管理」里调，**最上面 = 优先查询**）。
     *
     * 起因（用户实测）："歌词识别速度更慢了，有些网易云就有的资源也要转 8s-10s，而我自己选择
     * 网易云直接秒匹配"。根因不是并行与否——默认顺序把 **LRCLIB 排第一**，国内访问它慢，
     * 每次都先在那里等完才轮到网易云；而手动选网易云是**跳过 LRCLIB** ⇒ 秒中。
     * 所以"顺序"就是那个杠杆：让用户把常用的源提到最前。
     *
     * 空表 = 尚未设置过 ⇒ 保持原来的内置顺序（**老用户行为不变**）。
     * 表里没登记的源（新加的内置源 / 新建的自定义源）按原相对顺序**追加到末尾**。
     */
    @Volatile
    var order: List<String> = emptyList()
}
