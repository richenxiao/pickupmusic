package com.shiyin.music.ui.components

/**
 * 按内容字节数限容的线程安全 LRU。用于位图缓存，也把容量规则留给 JVM 测试。
 *
 * 单条内容超过上限时不保留；put 同 key 会先扣掉旧值，不能把它重复计入总字节。
 */
internal class ByteBoundedLruCache<K, V>(
    private val maxBytes: Int,
    private val sizeOf: (V) -> Int,
) {
    private val entries = LinkedHashMap<K, V>(16, 0.75f, true)
    private var bytes = 0L

    val totalBytes: Long get() = synchronized(entries) { bytes }
    val size: Int get() = synchronized(entries) { entries.size }

    operator fun get(key: K): V? = synchronized(entries) { entries[key] }

    fun put(key: K, value: V) {
        synchronized(entries) {
            entries.remove(key)?.let { bytes -= sizeOf(it).coerceAtLeast(0) }
            entries[key] = value
            bytes += sizeOf(value).coerceAtLeast(0)
            val it = entries.iterator()
            while (bytes > maxBytes && it.hasNext()) {
                val old = it.next()
                bytes -= sizeOf(old.value).coerceAtLeast(0)
                it.remove()
            }
        }
    }

    fun keysNewestFirst(): List<K> = synchronized(entries) { entries.keys.reversed() }

    fun newestValueWhere(predicate: (K) -> Boolean): V? = synchronized(entries) {
        entries.keys.lastOrNull(predicate)?.let(entries::get)
    }

    fun keys(): Set<K> = synchronized(entries) { entries.keys.toSet() }

    fun remove(key: K) {
        synchronized(entries) {
            entries.remove(key)?.let { bytes -= sizeOf(it).coerceAtLeast(0) }
        }
    }

    fun evictAll() = synchronized(entries) {
        entries.clear()
        bytes = 0L
    }
}

/** 写真与候选封面的内存键必须和磁盘尺寸桶一致，不能让缩略图覆盖高清图。 */
internal fun candidateCacheKey(artUrl: String, bucket: Int): String = "$artUrl@$bucket"
