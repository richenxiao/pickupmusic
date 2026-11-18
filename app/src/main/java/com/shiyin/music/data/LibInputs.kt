package com.shiyin.music.data

/**
 * `MainViewModel.lib()` 派生输入的**引用快照**。
 *
 * 这些输入（曲库原始列表、忽略/回收站、别名、各类覆盖、迁移、拆分）都是
 * `mutableStateOf` 持有、**整体替换**的不可变集合（代码里没有任何原地 add/put/remove），
 * 所以"引用换了" ⇔ "内容可能变了"。引用比较是 O(1)，且不可能漏失效 ——
 * 早先的版本号计数器要靠每个赋值点手动 +1，漏一处界面就不刷新；更早的内容 hash
 * 方案每次调用都要排序全部 override map，是列表重组的大头。
 *
 * 故意**不**实现 equals：结构相等的两份新集合也算"换了对象"，宁可多算一次，
 * 不能漏算。
 */
internal class LibInputs(
    val tracks: List<*>,
    val ignored: Set<*>,
    val trash: List<*>,
    val aliases: Map<*, *>,
    val albumOverrides: Map<*, *>,
    val albumInfoOverrides: Map<*, *>,
    val trackInfoOverrides: Map<*, *>,
    val albumMoves: Map<*, *>,
    val albumSplits: Map<*, *>,
    val splitTracks: List<*>,
    val splitBySource: Map<*, *>,
) {
    /** 所有输入的对象引用都与 [other] 相同时返回 true（= 可以复用上次结果）。 */
    fun matches(other: LibInputs): Boolean =
        tracks === other.tracks &&
            ignored === other.ignored &&
            trash === other.trash &&
            aliases === other.aliases &&
            albumOverrides === other.albumOverrides &&
            albumInfoOverrides === other.albumInfoOverrides &&
            trackInfoOverrides === other.trackInfoOverrides &&
            albumMoves === other.albumMoves &&
            albumSplits === other.albumSplits &&
            splitTracks === other.splitTracks &&
            splitBySource === other.splitBySource
}

/** [LibInputs] 驱动的缓存：输入引用全都没变才复用上次结果，否则重算。 */
internal class LibRefCache<V> {
    private var stamp: LibInputs? = null
    private var cached: V? = null

    fun getOrCompute(inputs: LibInputs, compute: () -> V): V {
        val s = stamp
        val hit = cached
        if (s != null && hit != null && s.matches(inputs)) return hit
        val fresh = compute()
        stamp = inputs
        cached = fresh
        return fresh
    }
}

/**
 * `sortedSongs()` 的缓存键：**(lib() 返回的那个列表对象, 排序方向)**。
 *
 * lib() 在输入未变时返回同一个列表对象，因此引用相等就是"曲库内容没变"；
 * 排序方向单独比较。两者都没变才复用排序结果。
 */
internal class SortedRefCache<V> {
    private var base: Any? = null
    private var az: Boolean = false
    private var cached: V? = null
    private var hasEntry = false

    fun getOrCompute(baseNow: Any, azNow: Boolean, compute: () -> V): V {
        val hit = cached
        if (hasEntry && hit != null && base === baseNow && az == azNow) return hit
        return compute().also {
            base = baseNow
            az = azNow
            cached = it
            hasEntry = true
        }
    }
}