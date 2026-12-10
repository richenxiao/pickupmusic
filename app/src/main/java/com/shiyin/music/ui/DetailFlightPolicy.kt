package com.shiyin.music.ui

/**
 * 详情转场的**元素开关**——每个入口在**这一处**声明本次转场飞哪些元素，
 * 进入与退出共用同一判定。新增入口只加一行，不要在 AppRoot 的进出块里
 * 各自散写 `startsWith`（2026-12-10 用户："这些转场逻辑是不是可以像组件
 * 一样复用开关？"——这里就是那个开关）。
 *
 * 背景：详情转场的引擎（统一时钟 Flight + 详情宿主里的飞行层）是同一套；
 * 各入口**本来**就走同一套引擎，只是"飞哪些元素"过去散落在各处按 key
 * 特判，进入/退出还可能不一致（歌手页↔专辑曾进入不飞名、退出却飞名）。
 * 把开关收口到这里之后，每个入口的行为只由本文件一行决定。
 */
object DetailFlightPolicy {

    /**
     * 本次转场是否装"标题飞行体"（专辑名/歌单名等）。
     *
     * 2026-12-10 用户拍板（两段口径合并）：
     *  · 进入专辑页：歌手页 ↔ 专辑**不飞名字**（"专辑名字是不会进入专辑页的"；
     *    早前"名字乱飞、不想再花时间优化"）。
     *  · 退出专辑页回**专辑栏**：名字**和封面一起**落回专辑栏那一行
     *    （"只有退出专辑页到专辑栏页面时才会和专辑封面一起返回落地"）。
     *
     * 所以歌手页↔专辑入口按方向区分：进入不飞、退出飞。其余入口两个方向都飞。
     */
    fun fliesTitle(flightKey: String, exiting: Boolean): Boolean =
        !flightKey.startsWith("artist-album-") || exiting

    /**
     * 退出时详情侧真实标题是否从**起飞帧**就隐藏。
     *
     * 飞标题时由飞行体承载（隐藏，原逻辑）；不飞标题时也必须隐藏 ——
     * 否则退出淡出期间真实标题与下层页面的文字交叉叠着淡（用户复报⑥：
     * "退出的过程中专辑的名字会闪"）。隐藏后随页面整体淡出，不留残影。
     */
    fun hideDetailTitleOnExit(flightKey: String, manualCover: Boolean, manualNoSheet: Boolean): Boolean =
        !manualCover || manualNoSheet || !fliesTitle(flightKey, exiting = true)
}
