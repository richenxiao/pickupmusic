package com.shiyin.music.data.db

/**
 * v1.5.0 A60：备份内容的**分类**（拍板的两级结构）。
 *
 * 设计要点（定稿）：
 * - **每项显示大小，用户自己决定承担哪些体积**——"大小因人而异看待"；
 * - 重做成本高的数据必须有选择权：翻译烧 token（要钱）、歌词/假名重抓很麻烦（要时间）；
 * - 相关项归一个父类（如 拾光 Agent → 聊天记录 / 记忆）。
 */
enum class BackupGroup(val title: String) {
    LIBRARY("曲库整理"),
    LYRICS("歌词与注音"),
    AGENT("拾光 Agent"),
    IMAGES("封面与写真"),
    SETTINGS("设置与凭据"),
}

enum class BackupCategory(val id: String, val group: BackupGroup, val label: String) {
    /**
     * 专辑/单曲的信息修正（专辑名·歌手·封面·类型、单曲改名、单曲迁专辑、整轨拆分）。
     *
     * 2026-12-08 用户："管理和修正太过模糊，我需要你分成具体的" —— 原来这 **一项**
     * 同时管着曲目信息修正、歌手合并、歌单、曲序、忽略文件夹、回收站六类资产，用户
     * 无法只带歌单不带回收站。现已拆成 EDITS / ARTISTS / PLAYLISTS / ORDERS /
     * FOLDERS / TRASH 六项；`edits` 这个 id 保留给"曲目信息修正"，旧备份包兼容。
     */
    EDITS("edits", BackupGroup.LIBRARY, "曲目信息修正"),

    /** 歌手合并、别名与曲目-歌手归属（合并过的歌手不能靠重扫找回）。 */
    ARTISTS("artists", BackupGroup.LIBRARY, "歌手合并与别名"),

    /** 歌单本体与成员（含内置「我的喜欢」）—— 用户整理最久的资产。 */
    PLAYLISTS("playlists", BackupGroup.LIBRARY, "歌单"),

    /** 专辑内手动曲序与歌手页专辑排序。 */
    ORDERS("orders", BackupGroup.LIBRARY, "曲序与排序"),

    /** 用户配置的"不扫描的文件夹"。 */
    FOLDERS("folders", BackupGroup.LIBRARY, "忽略的文件夹"),

    /** 回收站里已删除曲目的记录。 */
    TRASH("trash", BackupGroup.LIBRARY, "回收站"),

    /** 播放次数与播放记录、Token 用量——纯统计，可选。 */
    STATS("stats", BackupGroup.LIBRARY, "播放统计"),

    /** 用户导入/确认过的歌词（不可能靠重扫找回）。 */
    LYRICS("lyrics", BackupGroup.LYRICS, "歌词"),

    /** AI 译文——重建要再烧一次 token。 */
    TRANSLATION("translation", BackupGroup.LYRICS, "翻译"),

    /** 振假名读法（用户校对 + 已抓到的外部读法证据）——重建要再抓一遍。 */
    READING("reading", BackupGroup.LYRICS, "振假名注音"),

    /** 拾光聊天记录（用户点名）。 */
    CHAT("chat", BackupGroup.AGENT, "聊天记录"),

    /** 拾光长期记忆（"她认识你什么"）。 */
    MEMORY("memory", BackupGroup.AGENT, "长期记忆"),

    /** 用户手动导入的封面/写真**图片本体**（自动获取的只存链接，见 [SOURCES]）。 */
    IMAGES("images", BackupGroup.IMAGES, "手动导入的图片"),

    /** 自动获取的封面/写真的**来源链接**与取色（恢复后按链接重取，不必重新找图）。 */
    SOURCES("sources", BackupGroup.IMAGES, "图片来源链接"),

    /** 全部设置项（含均衡器、曲库固定项、自定义歌词源…）。 */
    SETTINGS("settings", BackupGroup.SETTINGS, "应用设置"),

    /** API Key / WebDAV 凭据。⚠️ 含密钥，导出时界面必须提醒。 */
    SECRETS("secrets", BackupGroup.SETTINGS, "API Key 与凭据"),
    ;

    companion object {
        /** 默认全选；不想上传密钥时由用户显式关闭 [SECRETS]。 */
        val ALL: Set<String> = entries.map { it.id }.toSet()

        /**
         * 敏感分类：导出包**含明文密钥**，界面要提醒"勿放公开位置"。
         */
        val SENSITIVE: Set<String> = setOf(SECRETS.id)

        fun byId(id: String): BackupCategory? = entries.firstOrNull { it.id == id }
    }
}
