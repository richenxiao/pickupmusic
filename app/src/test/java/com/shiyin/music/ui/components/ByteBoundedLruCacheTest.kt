package com.shiyin.music.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ByteBoundedLruCacheTest {
    @Test
    fun `容量按内容字节计算且淘汰最久未访问项`() {
        val cache = ByteBoundedLruCache<String, ByteArray>(10) { it.size }
        cache.put("large", ByteArray(7))
        cache.put("small", ByteArray(2))
        cache["large"]
        cache.put("new", ByteArray(4))
        assertNull(cache["small"])
        assertNull(cache["large"])
        assertEquals(4, cache.totalBytes)
        assertEquals(setOf("new"), cache.keys())
    }

    @Test
    fun `同 key 替换不会重复计费`() {
        val cache = ByteBoundedLruCache<String, ByteArray>(10) { it.size }
        cache.put("same", ByteArray(7))
        cache.put("same", ByteArray(3))
        assertEquals(3, cache.totalBytes)
        assertEquals(1, cache.size)
    }

    @Test
    fun `超限单条不保留且清空归零`() {
        val cache = ByteBoundedLruCache<String, ByteArray>(10) { it.size }
        cache.put("huge", ByteArray(11))
        assertNull(cache["huge"])
        assertEquals(0, cache.totalBytes)
        cache.put("small", ByteArray(2))
        cache.evictAll()
        assertEquals(0, cache.totalBytes)
        assertEquals(0, cache.size)
    }

    @Test
    fun `同 URL 跨尺寸回退选择最近使用的候选`() {
        val cache = ByteBoundedLruCache<String, String>(100) { it.length }
        val artUrl = "https://img.example/artist.jpg"
        cache.put(candidateCacheKey(artUrl, 160), "thumbnail")
        cache.put(candidateCacheKey(artUrl, 1024), "hero")
        cache.put(candidateCacheKey("https://img.example/other.jpg", 160), "other")
        assertEquals("hero", cache.newestValueWhere { it.startsWith("$artUrl@") })
        assertEquals("hero", cache[candidateCacheKey(artUrl, 1024)])
        cache.put(candidateCacheKey(artUrl, 160), "thumbnail-new")
        assertEquals("thumbnail-new", cache.newestValueWhere { it.startsWith("$artUrl@") })
    }

    @Test
    fun `写真不同尺寸桶互不覆盖`() {
        val thumbnail = candidateCacheKey("https://img.example/artist.jpg", 160)
        val hero = candidateCacheKey("https://img.example/artist.jpg", 1024)
        assertEquals(false, thumbnail == hero)
    }
}
