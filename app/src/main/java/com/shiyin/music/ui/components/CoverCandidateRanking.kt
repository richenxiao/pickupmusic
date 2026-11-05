package com.shiyin.music.ui.components

import com.shiyin.music.data.search.FuzzySearch

/**
 * 封面候选排序 —— **先看名字像不像，再看类型**。
 *
 * ### 为什么必须改（2026-10-28 用户实测）
 *
 * 用户在「更换专辑封面」弹窗里看到：他要的那张被资源站标成了**单曲**，
 * 于是被排到很后面，**前面全是完全无关的专辑封面**。用户原话：
 * 「即使资源方标识错误，但是是否可以调整识别率，就是名字的匹配度优化排列？」
 *
 * 两个结构性原因（都在原代码里可查）：
 *
 * 1. `loadCandidates` 原本**完全不排序** —— 顺序就是"先把 `entity=album` 的结果
 *    放进来、再把 `entity=song` 的结果追加在后"。而 iTunes 正是把同名单曲
 *    归到 `entity=song`，所以**正确封面在结构上必然沉底**，跟它像不像毫无关系。
 * 2. 选最优的 `pickBestCoverCandidate` 是"先按类型挑专辑/合辑、再谈名字"，
 *    于是"名字八竿子打不着的正牌专辑"会盖过"名字完全一致的单曲"。
 *
 * 现在统一成：**名字匹配度是主判据**（[nameScore]），类型只在名字分**相同**时
 * 做次级判据（[typeRank]）。这样即使资源站把类型标错，名字对得上就浮上来。
 *
 * ### 为什么是泛型 + 取字段的 lambda
 * 纯粹为了能在 JVM 单测里直接喂假数据 —— 本函数不依赖 Android、不依赖 [ArtCache]，
 * 加载它不会触发 `ArtCache` 的初始化。
 */
internal fun <T> rankCoverCandidates(
    album: String,
    title: String,
    candidates: List<T>,
    nameOf: (T) -> String,
    typeOf: (T) -> String,
    artistOf: (T) -> String = { "" },
    artist: String = "",
): List<T> {
    if (candidates.size < 2) return candidates
    val a = FuzzySearch.normalize(album)
    val t = FuzzySearch.normalize(title)
    return candidates.withIndex()
        .sortedWith(
            compareByDescending<IndexedValue<T>> { nameScore(nameOf(it.value), a, t) }
                // 名字分相同（=同名专辑/同名单曲）时才轮到歌手：资源站别的歌手的同名专辑
                // 名字分一样、类型也一样，旧规则下纯看返回顺序 ⇒ 会顶掉正确封面。
                .thenByDescending { artistTier(artistOf(it.value), artist) }
                .thenByDescending { typeRank(typeOf(it.value)) }
                // 同分保持原顺序：排序必须稳定，否则每次进弹窗顺序都在跳。
                .thenBy { it.index },
        )
        .map { it.value }
}

/**
 * **可采纳**的候选，按 [rankCoverCandidates] 排好序：名字对不上的一律剔除。
 *
 * ### 为什么必须加这道门槛（2026-11-05 用户实测「W.T.F / 龍胆紫」）
 *
 * 用户报：自动识别把**别的歌手**的专辑封面盖到了这张专辑上，而弹窗里排前面的
 * 才是他要的那两张。实测 iTunes 四个区域商店对「W.T.F 龍胆紫」的返回：
 * CN/CN 0 条、JP 5 条且**全是 RADWIMPS**（`NINGEN GOKKO - Single`、
 * `Utakata-Uta - Single`…），名字与「W.T.F」毫无重合。旧逻辑"挑不出就取第一个"
 * 于是把 RADWIMPS 的封面盖了上去 —— 这正是用户说的"选了其他作者的是错误的"。
 *
 * 判据只有一条：**名字要对得上**（专辑名或曲名，见 [nameScore]）。对不上就返回空，
 * 宁可不给封面，也不要把别人的封面盖上。资源站把正解标成 Single 不影响 ——
 * 类型从来不参与这个门槛（[typeRank] 只在名字分相同时当次级判据）。
 */
internal fun <T> adoptableCoverCandidates(
    album: String,
    title: String,
    candidates: List<T>,
    nameOf: (T) -> String,
    typeOf: (T) -> String,
    artistOf: (T) -> String = { "" },
    artist: String = "",
): List<T> {
    val a = FuzzySearch.normalize(album)
    val t = FuzzySearch.normalize(title)
    return rankCoverCandidates(album, title, candidates, nameOf, typeOf, artistOf, artist)
        .filter { nameScore(nameOf(it), a, t) > 0 }
}

/**
 * 歌手对不对得上：3 = 完全一致，2 = 一方包含另一方，1 = 多歌手串里任一项对得上，
 * 0 = 对不上/任一为空（**不加分也不惩罚**，保持"没有歌手信息时按名字排"的老行为）。
 *
 * 只在名字分相同时才作为判据，所以它不会推翻 2026-10-28 定下的"名字为主"规则。
 */
private fun artistTier(candidate: String, local: String): Int {
    if (candidate.isBlank() || local.isBlank()) return 0
    val c = FuzzySearch.normalize(candidate)
    val l = FuzzySearch.normalize(local)
    if (c.isEmpty() || l.isEmpty()) return 0
    if (c == l) return 3
    if (c.contains(l) || l.contains(c)) return 2
    val parts = local.split('/', ',', '&', '、', ';', '·').map { FuzzySearch.normalize(it) }
    return if (parts.any { it.isNotBlank() && (c.contains(it) || it.contains(c)) }) 1 else 0
}

/**
 * 名字像不像：0 = 完全不沾边，越大越像。取"与专辑名"和"与曲名"里更像的那一个 ——
 * 很多单曲候选的 `collectionName` 其实就是**曲名**（`xxx - Single`），
 * 只比专辑名会把它们全判成 0 分。
 */
private fun nameScore(candidateName: String, album: String, title: String): Int {
    if (candidateName.isBlank()) return 0
    val c = FuzzySearch.normalize(candidateName)
    if (c.isEmpty()) return 0
    return maxOf(oneScore(c, album), oneScore(c, title))
}

/** 归一化后（小写 / 全角转半角 / 去空格 / 繁转简）的单向比较。 */
private fun oneScore(c: String, target: String): Int {
    if (target.isBlank()) return 0
    return when {
        c == target -> 100
        // "xxx - Single" / "xxx (Deluxe Edition)" / "xxx EP" 都会走到这里
        c.startsWith(target) || target.startsWith(c) -> 80
        c.contains(target) || target.contains(c) -> 60
        else -> 0
    }
}

/**
 * 类型**只做次级判据**（名字分相同时才轮到它）。
 *
 * 注意这里刻意**没有**把 Single 判成负分或者直接排除：v9 的老规则是
 * "专辑一律优先于单曲"，那正是用户这次报的 bug。
 */
private fun typeRank(type: String): Int = when (type) {
    "Album" -> 3
    "Compilation" -> 2
    "EP" -> 1
    else -> 0 // "Single" / 空 / 其他
}
