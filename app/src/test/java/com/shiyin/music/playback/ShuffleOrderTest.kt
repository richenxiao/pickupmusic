package com.shiyin.music.playback

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** [ShuffleOrder] 的纯逻辑单测（不依赖 Media3 / 设备）。 */
class ShuffleOrderTest {

    private val natural5 = listOf(10L, 20L, 30L, 40L, 50L)

    @Test
    fun `起播曲恒在首位`() {
        for (start in natural5) {
            for (seed in 0L..20L) {
                val out = ShuffleOrder.startFirstPermutation(natural5, start, seed)
                assertEquals("seed=$seed 起播曲 $start 必须在首位", start, out.first())
            }
        }
    }

    @Test
    fun `是完整排列——无遗漏无重复`() {
        for (start in natural5) {
            for (seed in 0L..50L) {
                val out = ShuffleOrder.startFirstPermutation(natural5, start, seed)
                assertEquals("长度必须与输入一致", natural5.size, out.size)
                assertEquals("多重集必须相等", natural5.sorted(), out.sorted())
                assertEquals("不得有重复项", out.size, out.toSet().size)
            }
        }
    }

    @Test
    fun `固定种子可复现`() {
        val a = ShuffleOrder.startFirstPermutation(natural5, 30L, 12345L)
        val b = ShuffleOrder.startFirstPermutation(natural5, 30L, 12345L)
        assertEquals("同种子必须同结果", a, b)
    }

    @Test
    fun `不同种子能给出不同排列`() {
        // 5 个元素共 24 种排列：抽若干种子，至少要出现两种不同结果
        // （不断言"任意两个种子都不同"——小表上偶合是正常的）。
        val seen = (0L..30L).map { ShuffleOrder.startFirstPermutation(natural5, 30L, it) }.toSet()
        assertTrue("30 个种子只给出一种排列，说明打乱没生效", seen.size > 1)
    }

    @Test
    fun `空队列原样返回`() {
        assertEquals(emptyList<Long>(), ShuffleOrder.startFirstPermutation(emptyList(), null, 1L))
        assertEquals(emptyList<Long>(), ShuffleOrder.startFirstPermutation(emptyList(), 7L, 1L))
    }

    @Test
    fun `单曲队列原样返回`() {
        assertEquals(listOf(42L), ShuffleOrder.startFirstPermutation(listOf(42L), 42L, 1L))
        assertEquals(listOf(42L), ShuffleOrder.startFirstPermutation(listOf(42L), null, 1L))
    }

    @Test
    fun `起播曲不在表里时——整表打乱且仍是完整排列`() {
        val out = ShuffleOrder.startFirstPermutation(natural5, 999L, 7L)
        assertEquals(natural5.size, out.size)
        assertEquals(natural5.sorted(), out.sorted())
        assertTrue("表里没有的起播曲不该被前置进来", 999L !in out)
    }

    @Test
    fun `重复 id 只剔除被选中的那一个`() {
        val dup = listOf(1L, 2L, 2L, 3L)
        val out = ShuffleOrder.startFirstPermutation(dup, 2L, 3L)
        assertEquals(2L, out.first())
        // 起播曲被前置的是"被选中那一次"，另一个 2 仍在（只是不再断言位置——它参与打乱）
        assertEquals(2, out.count { it == 2L })
        assertEquals(dup.sorted(), out.sorted())
    }

    @Test
    fun `元素多于一时结果不该等于自然顺序`() {
        // 用一组固定种子，要求至少有一个不是自然顺序（防止实现退化成"原样返回"）
        val same = (0L..30L).count {
            ShuffleOrder.startFirstPermutation(natural5, null, it) == natural5
        }
        assertNotEquals("30 个种子全部等于自然顺序，打乱没生效", 31, same)
    }
}
