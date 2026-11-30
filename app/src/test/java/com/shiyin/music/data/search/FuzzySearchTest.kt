package com.shiyin.music.data.search

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FuzzySearchTest {

    @Test
    fun `标题括注合作歌手与别名不影响按主歌名检索`() {
        val track = com.google.gson.Gson().fromJson(
            """{"id":9,"title":"发不了了 (feat. Ijapa)","artist":"九维","album":"趣味小常识","folder":"Music"}""",
            com.shiyin.music.data.Track::class.java,
        ) as com.shiyin.music.data.Track
        assertEquals(9L, FuzzySearch.search(listOf(track), "发不了了").single().track.id)
        val aliasTrack = com.google.gson.Gson().fromJson(
            """{"id":9,"title":"发不了了 alias.北京停水","artist":"九维","album":"趣味小常识","folder":"Music"}""",
            com.shiyin.music.data.Track::class.java,
        ) as com.shiyin.music.data.Track
        assertEquals(9L, FuzzySearch.search(listOf(aliasTrack), "北京停水").single().track.id)
        val featAliasTrack = com.google.gson.Gson().fromJson(
            """{"id":9,"title":"发不了了 alias.北京停水 (feat. Ijapa)","artist":"九维","album":"趣味小常识","folder":"Music"}""",
            com.shiyin.music.data.Track::class.java,
        ) as com.shiyin.music.data.Track
        assertEquals(9L, FuzzySearch.search(listOf(featAliasTrack), "北京停水").single().track.id)
        assertEquals(9L, FuzzySearch.search(listOf(track), "趣味小常识").single().track.id)
    }

    private fun ranges(q: String, f: String): List<IntRange> =
        FuzzySearch.match(q, f)?.ranges ?: emptyList()

    // ── 繁简互通 ──────────────────────────────────────────────────────────
    @Test
    fun traditionalMatchesSimplified() {
        assertNotNull(FuzzySearch.match("藤井风", "藤井風"))
        assertNotNull(FuzzySearch.match("藤井風", "藤井风"))
    }

    @Test
    fun traditionalInsideField() {
        val m = FuzzySearch.match("雲門", "云门舞集")
        assertNotNull(m)
        assertEquals(listOf(0..1), m!!.ranges)
    }

    @Test
    fun commonCharsMap() {
        assertNotNull(FuzzySearch.match("音乐", "音樂"))
        assertNotNull(FuzzySearch.match("快乐", "快樂"))
        assertNotNull(FuzzySearch.match("张学友", "張學友"))
    }

    // ── 空格灵活 ──────────────────────────────────────────────────────────
    @Test
    fun spacesInQueryAreIgnored() {
        assertNotNull(FuzzySearch.match("藤井 风", "藤井风"))
        assertNotNull(FuzzySearch.match("藤井 风", "藤井 風"))
    }

    @Test
    fun spacesInFieldAreIgnored() {
        assertNotNull(FuzzySearch.match("藤井风", "藤井 风"))
        assertNotNull(FuzzySearch.match("周杰伦", "周杰伦 最伟大的作品"))
    }

    @Test
    fun multiTokenOrdered() {
        assertNotNull(FuzzySearch.match("杰伦 稻香", "周杰伦 - 稻香"))
        assertNull(FuzzySearch.match("稻香 杰伦", "周杰伦 - 稻香")) // 顺序敏感
    }

    // ── 英文错字容错（编辑距离） ──────────────────────────────────────────
    @Test
    fun englishTypoTolerance() {
        val m = FuzzySearch.match("weekend", "weeknd")
        assertNotNull(m)
        assertTrue(m!!.score < 800) // 走的是模糊分支而非精确包含
    }

    @Test
    fun transpositionCountsAsOneEdit() {
        assertNotNull(FuzzySearch.match("the", "teh"))
    }

    @Test
    fun tooFarApartRejected() {
        assertNull(FuzzySearch.match("abcdef", "qwerty"))
        assertNull(FuzzySearch.match("zz", "weeknd"))
    }

    @Test
    fun singleLetterNoTolerance() {
        assertNull(FuzzySearch.match("a", "b"))
    }

    // ── 中文错字 ──────────────────────────────────────────────────────────
    @Test
    fun chineseTypoTolerance() {
        assertNotNull(FuzzySearch.match("张雪友", "张学友"))
        assertNotNull(FuzzySearch.match("周杰伦", "周杰倫"))
    }

    // ── 高亮区间坐标 ──────────────────────────────────────────────────────
    @Test
    fun rangesPointIntoOriginalString() {
        // 字段含空格时，命中区间的坐标应落在原始字符串上
        val f = "藤井 風"
        val r = ranges("藤井风", f)
        assertEquals(listOf(0..3), r) // 含中间空格（索引 2）
        assertEquals(f, f.substring(r[0].first, r[0].last + 1))
    }

    @Test
    fun rangesForFuzzyMatchCoverTheWord() {
        val r = ranges("weekend", "Weeknd")
        assertEquals("Weeknd".substring(r[0].first, r[0].last + 1), "Weeknd")
    }

    // ── 归一化 ────────────────────────────────────────────────────────────
    @Test
    fun normalizePipeline() {
        assertEquals("藤井风", FuzzySearch.normalize("藤井 風"))
        assertEquals("zhoujielun", FuzzySearch.normalize("Zhou Jie Lun"))
    }

    // v1.5.0 搜索第二轮（A43）：用户纠偏——「允许模糊搜索，只是反对标注太散开」。
    // 所以 2 字中文查询恢复容错（「伤心」能模糊命中「心雨」），靠高亮收窄解决观感问题。
    // 第一轮的「不再容错」已被推翻。
    @Test
    fun shortCjkTokenFuzzyMatchesSharedChar() {
        assertNotNull(FuzzySearch.match("伤心", "心雨"))
        assertNotNull(FuzzySearch.match("伤心", "伤跡"))
        assertNotNull(FuzzySearch.match("伤心", "悲伤"))
        // 精确子串命中不受影响
        assertNotNull(FuzzySearch.match("伤心", "伤心早餐店"))
    }

    @Test
    fun shortCjkTokenStillMatchesSubstring() {
        assertNotNull(FuzzySearch.match("伤心", "伤心早餐店"))
    }
}
