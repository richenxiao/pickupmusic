package com.shiyin.music.playback

/**
 * 「随机播放」的顺序生成——**纯逻辑，可单测**（不碰 Media3）。
 *
 * 为什么不用 Media3 自带的 shuffle：本项目播放侧是 `MediaController → MediaSessionService`
 * （跨进程），`Player` 接口上**只有 `setShuffleModeEnabled`，没有 `setShuffleOrder`**
 * （javap 实证），拿不到"起播曲排第一"的自定义 ShuffleOrder。而 Media3 自带的随机是一个
 * 全排列、`next` 沿排列走到末尾在 `REPEAT_MODE_OFF` 下就停 ⇒ **起播曲在排列里位置之前的
 * 那些歌这一轮播不到**。所以顺序改由 App 自己生成：**队列顺序本身就是随机顺序**。
 *
 * 由此得到一个额外好处：队首恰是起播曲 ⇒ 既有的"播到底回绕到第 0 首"逻辑自动变成
 * "回到这一轮的开头"，而不是回到自然顺序的第一首。
 */
object ShuffleOrder {

    /**
     * 生成"**起播曲居首**"的完整排列。
     *
     * @param natural 自然顺序。调用方必须已经过 `collapseSplitRuns`——只含各 run 的
     *   **代表条目**，否则会把同一整轨文件的各段拆散。
     * @param startId 起播曲 id。为 null、或不在 [natural] 里时，退化为"整表打乱"（不前置）。
     * @param seed    打乱种子。固定种子 ⇒ 结果可复现（便于单测与"关掉再打开"复现同一轮）。
     * @return 与输入**等长的完整排列**（无遗漏、无重复——重复 id 也只剔除被选中的那一个）。
     */
    fun startFirstPermutation(natural: List<Long>, startId: Long?, seed: Long): List<Long> {
        if (natural.size <= 1) return natural
        // 只剔除**被选中的那一次出现**（自然顺序理论上不该有重复 id，但不假设它没有）。
        val idx = if (startId == null) -1 else natural.indexOf(startId)
        val rest = ArrayList<Long>(natural.size)
        for (i in natural.indices) if (i != idx) rest.add(natural[i])
        // Fisher–Yates：从后往前，每个位置与它之前的随机位置交换。
        val rnd = java.util.Random(seed)
        for (i in rest.size - 1 downTo 1) {
            val j = rnd.nextInt(i + 1)
            val t = rest[i]; rest[i] = rest[j]; rest[j] = t
        }
        return if (idx >= 0) listOf(natural[idx]) + rest else rest
    }
}
