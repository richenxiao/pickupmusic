package com.shiyin.music.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * lib() 缓存失效机制的回归锁：任一派生输入换了对象，缓存必须立即失效；
 * 全部输入引用不变时必须命中缓存（不重复计算）。
 *
 * MainViewModel 本身依赖 Android（AndroidViewModel / Room），JVM 单测起不来，
 * 所以把"引用快照 + 缓存命中"抽成 [LibInputs] / [LibRefCache] / [SortedRefCache]
 * 三个纯 Kotlin 类，由 lib()/sortedSongs() 直接使用；这里逐个输入验证。
 */
class LibInputsTest {

    /** 一套"当前输入"，每个字段都能换成一个内容相同、对象不同"的新版本"。 */
    private class Inputs {
        var tracks: List<Any> = arrayListOf("t1", "t2")
        var ignored: Set<Any> = hashSetOf("ignored")
        var trash: List<Any> = arrayListOf("trash")
        var aliases: Map<Any, Any> = hashMapOf("from" to "to")
        var albumOverrides: Map<Any, Any> = hashMapOf(1L to "album")
        var albumInfoOverrides: Map<Any, Any> = hashMapOf(2L to "albumInfo")
        var trackInfoOverrides: Map<Any, Any> = hashMapOf(3L to "trackInfo")
        var albumMoves: Map<Any, Any> = hashMapOf(4L to 5L)
        var albumSplits: Map<Any, Any> = hashMapOf(6L to "split")
        var splitTracks: List<Any> = arrayListOf("splitTrack")
        var splitBySource: Map<Any, Any> = hashMapOf(7L to arrayListOf("rows"))

        fun snapshot() = LibInputs(
            tracks = tracks,
            ignored = ignored,
            trash = trash,
            aliases = aliases,
            albumOverrides = albumOverrides,
            albumInfoOverrides = albumInfoOverrides,
            trackInfoOverrides = trackInfoOverrides,
            albumMoves = albumMoves,
            albumSplits = albumSplits,
            splitTracks = splitTracks,
            splitBySource = splitBySource,
        )
    }

    private fun replaceEachInput(): List<Pair<String, (Inputs) -> Unit>> = listOf(
        "tracks" to { b -> b.tracks = ArrayList(b.tracks) },
        "ignored" to { b -> b.ignored = HashSet(b.ignored) },
        "trash" to { b -> b.trash = ArrayList(b.trash) },
        "aliases" to { b -> b.aliases = HashMap(b.aliases) },
        "albumOverrides" to { b -> b.albumOverrides = HashMap(b.albumOverrides) },
        "albumInfoOverrides" to { b -> b.albumInfoOverrides = HashMap(b.albumInfoOverrides) },
        "trackInfoOverrides" to { b -> b.trackInfoOverrides = HashMap(b.trackInfoOverrides) },
        "albumMoves" to { b -> b.albumMoves = HashMap(b.albumMoves) },
        "albumSplits" to { b -> b.albumSplits = HashMap(b.albumSplits) },
        "splitTracks" to { b -> b.splitTracks = ArrayList(b.splitTracks) },
        "splitBySource" to { b -> b.splitBySource = HashMap(b.splitBySource) },
    )

    @Test
    fun `same references match`() {
        val inputs = Inputs()
        val a = inputs.snapshot()
        val b = inputs.snapshot()
        assertTrue(a.matches(b))
    }

    @Test
    fun `every input replacement invalidates the cache`() {
        for ((name, mutate) in replaceEachInput()) {
            val inputs = Inputs()
            val before = inputs.snapshot()
            mutate(inputs)
            val after = inputs.snapshot()
            assertFalse("替换 $name 后必须判定为变化", before.matches(after))
        }
    }

    @Test
    fun `lib cache recomputes only when an input object changes`() {
        val inputs = Inputs()
        val cache = LibRefCache<Int>()
        var computed = 0

        assertEquals(1, cache.getOrCompute(inputs.snapshot()) { ++computed })
        // 引用未变：不重算
        assertEquals(1, cache.getOrCompute(inputs.snapshot()) { ++computed })
        assertEquals(1, computed)

        // 逐个输入换新对象：每次都必须重算
        for ((_, mutate) in replaceEachInput()) {
            val expected = computed + 1
            mutate(inputs)
            assertEquals(expected, cache.getOrCompute(inputs.snapshot()) { ++computed })
            assertEquals(expected, computed)
        }
    }

    @Test
    fun `sorted cache keys on lib result reference and sort flag`() {
        val cache = SortedRefCache<String>()
        val libA = arrayListOf("b", "a")
        val libB = arrayListOf("b", "a") // 内容相同、对象不同
        var computed = 0

        cache.getOrCompute(libA, false) { "az=false#$computed" }
        assertEquals(0, computed)

        // 同一个 lib 结果 + 同一排序方向：命中
        cache.getOrCompute(libA, false) { "recomputed#${++computed}" }
        assertEquals(0, computed)

        // 换排序方向：重算
        cache.getOrCompute(libA, true) { "az=true#${++computed}" }
        assertEquals(1, computed)

        // lib() 返回了新对象（输入变化）：重算
        cache.getOrCompute(libB, true) { "az=true#${++computed}" }
        assertEquals(2, computed)
    }
}