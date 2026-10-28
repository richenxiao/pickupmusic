package com.shiyin.music.ui.components

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 2026-10-28 用户实测「更换专辑封面」弹窗的排序问题：
 * 正确封面被资源站标成**单曲**，于是被排到很后面，前面全是**完全无关的专辑封面**。
 *
 * 这里只测纯排序逻辑（泛型 + 取名/取类型 lambda），不碰 iTunes / Android。
 */
class CoverCandidateRankingTest {

    private data class Cand(val name: String, val type: String)

    private fun rank(album: String, title: String, vararg c: Cand): List<String> =
        rankCoverCandidates(album, title, c.toList(), { it.name }, { it.type }).map { it.name }

    /**
     * **用户报的核心场景**：正确的那张名字完全对得上，但被标成 Single；
     * 另一张名字八竿子打不着，却是正牌 Album。原来 Album 优先级更高 ⇒ 错误封面赢。
     */
    @Test
    fun nameMatchBeatsUnrelatedAlbum() {
        val got = rank(
            "F.T.W", "传奇继续",
            Cand("blame Summer ep", "Album"),      // 无关，但类型是专辑 → 旧规则下排第一
            Cand("F.T.W - Single", "Single"),      // 正确，却因为被标成单曲而沉底
        )
        assertEquals(listOf("F.T.W - Single", "blame Summer ep"), got)
    }

    /** 类型仍然有效 —— 但只在**名字分相同**时才轮到它当判据。 */
    @Test
    fun typeBreaksTiesOnly() {
        val typed = rankCoverCandidates(
            "Interact", "Interact",
            listOf(Cand("Interact", "Single"), Cand("Interact", "Album")),
            { it.name }, { it.type },
        )
        assertEquals("Album", typed.first().type)
    }

    /** 精确匹配 > 前缀 > 包含（`xxx - Single` / `xxx (Deluxe)` 落在前缀档）。 */
    @Test
    fun exactBeatsPrefixBeatsContains() {
        val got = rank(
            "Moon", "Moon",
            Cand("Moonlight Sessions", "Album"),   // 前缀 → 80
            Cand("Moon", "Single"),                // 精确 → 100
            Cand("Full Moon Party", "Album"),      // 包含 → 60
        )
        assertEquals(listOf("Moon", "Moonlight Sessions", "Full Moon Party"), got)
    }

    /** 专辑名对不上时，退而比**曲名**（iTunes 的单曲 collectionName 常常就是曲名）。 */
    @Test
    fun fallsBackToTrackTitle() {
        val got = rank(
            "某张专辑", "Meidai",
            Cand("Some Unrelated Album", "Album"),
            Cand("Meidai - Single", "Single"),
        )
        assertEquals(listOf("Meidai - Single", "Some Unrelated Album"), got)
    }

    /** 繁简/全半角/大小写差异不该影响匹配（走 FuzzySearch.normalize）。 */
    @Test
    fun normalizationApplies() {
        val got = rank(
            "Ｆ．Ｔ．Ｗ", "传奇继续",
            Cand("Unrelated", "Album"),
            Cand("f.t.w", "Single"),
        )
        assertEquals(listOf("f.t.w", "Unrelated"), got)
    }

    /** 全都不沾边时保持原顺序（排序必须稳定，否则每次进弹窗顺序都在跳）。 */
    @Test
    fun allUnrelatedKeepsOriginalOrder() {
        val got = rank(
            "Zzz", "Yyy",
            Cand("aaa", "Single"),
            Cand("bbb", "Single"),
            Cand("ccc", "Single"),
        )
        assertEquals(listOf("aaa", "bbb", "ccc"), got)
    }

    /** 空 / 单元素不该出问题。 */
    @Test
    fun degenerateInputs() {
        assertEquals(emptyList<String>(), rank("A", "B"))
        assertEquals(listOf("only"), rank("A", "B", Cand("only", "Album")))
    }
}
