package com.shiyin.music.data.lyrics

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * [FeatNotation] 的剥离规则锁定。
 *
 * 这一层的判据是**双向**的：既要剥掉真正的出场歌手尾巴，又**绝不能**误剥歌名本身
 * （误剥会把两首不同的歌判成同一首，比漏召回更糟）。三个反例是硬要求。
 */
class FeatNotationTest {

    // ── 该剥的 ────────────────────────────────────────────────────────────────

    @Test
    fun `括号全角出场歌手`() {
        assertEquals("AAA", FeatNotation.strip("AAA（feat. XXX）"))
        assertEquals("AAA", FeatNotation.strip("AAA(feat.XXX)"))
    }

    @Test
    fun `括号半角出场歌手`() {
        assertEquals("AAA", FeatNotation.strip("AAA (feat. XXX)"))
        assertEquals("AAA", FeatNotation.strip("AAA [feat. XXX]"))
        assertEquals("AAA", FeatNotation.strip("AAA 【feat. XXX】"))
    }

    @Test
    fun `无括号的出场歌手尾巴`() {
        assertEquals("AAA", FeatNotation.strip("AAA feat. XXX"))
        assertEquals("AAA", FeatNotation.strip("AAA featuring XXX"))
        assertEquals("AAA", FeatNotation.strip("AAA FEAT. XXX"))
    }

    @Test
    fun `ft 带点才算`() {
        assertEquals("AAA", FeatNotation.strip("AAA ft. XXX"))
        assertEquals("AAA", FeatNotation.strip("AAA FT. XXX"))
        // 裸 ft 不剥（"ft" 没有点 ⇒ 不是标记）
        assertEquals("AAA ft XXX", FeatNotation.strip("AAA ft XXX"))
    }

    @Test
    fun `全角点与全角冒号`() {
        assertEquals("AAA", FeatNotation.strip("AAA feat．XXX"))
        assertEquals("AAA", FeatNotation.strip("AAA feat：XXX"))
        assertEquals("AAA", FeatNotation.strip("AAA（feat：XXX）"))
    }

    @Test
    fun `多个标记只取最左那个`() {
        assertEquals("AAA", FeatNotation.strip("AAA feat. XXX feat. YYY"))
    }

    @Test
    fun `首尾空白会被 trim`() {
        assertEquals("AAA", FeatNotation.strip("  AAA feat. XXX  "))
    }

    // ── 绝不能剥的（反例，硬要求）────────────────────────────────────────────

    @Test
    fun `反例 Dance with Me——不剥 with`() {
        assertEquals("Dance with Me", FeatNotation.strip("Dance with Me"))
        // with 在任何位置都不是标记
        assertEquals("AAA with XXX", FeatNotation.strip("AAA with XXX"))
    }

    @Test
    fun `反例 六英尺——ft 前面是数字，是长度单位`() {
        assertEquals("6 ft. apart", FeatNotation.strip("6 ft. apart"))
        assertEquals("Song 6 ft. XXX", FeatNotation.strip("Song 6 ft. XXX"))
    }

    @Test
    fun `反例 Featuring You——标记前面没内容`() {
        assertEquals("Featuring You", FeatNotation.strip("Featuring You"))
        assertEquals("Feat. Me", FeatNotation.strip("Feat. Me"))
    }

    @Test
    fun `标记必须是独立词——不误伤词中的 ft`() {
        assertEquals("Left Behind", FeatNotation.strip("Left Behind"))
        assertEquals("Softly", FeatNotation.strip("Softly"))
        assertEquals("Aftermath", FeatNotation.strip("Aftermath"))
    }

    @Test
    fun `空串与纯空白`() {
        assertEquals("", FeatNotation.strip(""))
        assertEquals("", FeatNotation.strip("   "))
    }

    @Test
    fun `剥完为空时原样返回——不产出空标题`() {
        // "feat. XXX" 整串都是标记：剥完是空的，此时宁可原样返回
        assertEquals("feat. XXX", FeatNotation.strip("feat. XXX"))
    }
}
