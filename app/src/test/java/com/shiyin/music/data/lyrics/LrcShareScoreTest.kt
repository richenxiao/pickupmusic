package com.shiyin.music.data.lyrics

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * LrcShare 候选打分（[LyricsFetcher.scoreLrcShareCandidate]）的回归锁。
 *
 * 阈值 70 由调用方（`pickLrcShareCandidate`）施加，所以这里断言**分数本身**，
 * 并显式说明"过不过阈值"。核心回归：远端把合作者拆成独立记录时，旧的整串双向包含
 * 只能拿到标题分 50 ⇒ 正确歌词被判无。
 */
class LrcShareScoreTest {

    private fun score(
        remoteTitle: String, remoteArtists: String, remoteAlbum: String = "",
        title: String, artist: String, album: String = "",
    ) = LyricsFetcher.scoreLrcShareCandidate(remoteTitle, remoteArtists, remoteAlbum, title, artist, album)

    @Test
    fun `远端把合作者拆成两条记录——改前 50 分被误杀`() {
        val s = score("AAA", "AAA XXX", title = "AAA", artist = "AAA feat. XXX")
        assertNotNull(s)
        assertTrue("必须 ≥70（标题 50 + 歌手 30），改前是 50", s!! >= 70)
    }

    @Test
    fun `远端只有主歌手——本地带 feat 尾巴`() {
        // 本地 "AAA feat. XXX" 会被拆成 {aaa, xxx}（出场歌手也算一个词），
        // 远端只有 {aaa} ⇒ 集合不相等、但**有交集** ⇒ 30 档 ⇒ 50+30 = 80（过阈值）
        val s = score("AAA", "AAA", title = "AAA", artist = "AAA feat. XXX")
        assertEquals(80, s)
    }

    @Test
    fun `歌名带 feat 而远端不带`() {
        val s = score("AAA", "AAA", title = "AAA feat. XXX", artist = "AAA")
        assertEquals("归一后曲名相等 ⇒ 50 + 歌手 40", 90, s)
    }

    @Test
    fun `两边都带 feat 但出场歌手不同`() {
        val s = score("AAA feat. YYY", "AAA", title = "AAA feat. XXX", artist = "AAA")
        assertEquals("曲名归一后都是 aaa ⇒ 50；歌手都是 {aaa} ⇒ 40", 90, s)
    }

    @Test
    fun `同名异曲必须够不到阈值`() {
        val s = score("AAA", "CCC", title = "AAA", artist = "BBB")
        assertNotNull(s)
        assertTrue("歌手完全不沾 ⇒ 只有标题 50 < 70", s!! < 70)
    }

    @Test
    fun `标题完全不沾直接淘汰`() {
        assertNull(score("ZZZ", "AAA", title = "AAA", artist = "AAA"))
    }

    @Test
    fun `远端无歌手字段时只有标题分`() {
        val s = score("AAA", "", title = "AAA", artist = "AAA")
        assertEquals("缺歌手信息 ⇒ 50 < 70，不误配", 50, s)
    }

    @Test
    fun `专辑一致加 15`() {
        val without = score("AAA", "AAA", title = "AAA", artist = "AAA")
        val with = score("AAA", "AAA", "Album X", title = "AAA", artist = "AAA", album = "Album X")
        assertEquals(without!! + 15, with)
    }

    @Test
    fun `标题互相包含拿 40 档`() {
        val s = score("AAA BBB", "AAA", title = "AAA", artist = "AAA")
        assertEquals("标题包含 ⇒ 40 + 歌手 40", 80, s)
    }

    @Test
    fun `曲名反例不会被剥——with 不当出场歌手`() {
        // "AAA with XXX" 不该被当成 feat：曲名不同 ⇒ 只靠包含关系（"aaa" ⊂ "aaawithxxx"）拿 40
        val s = score("AAA with XXX", "AAA", title = "AAA", artist = "AAA")
        assertEquals("剥了 with 就会变成 90（完全相等），这里必须是 80", 80, s)
    }
}
