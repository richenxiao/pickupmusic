package com.shiyin.music.data.kuromoji

import com.atilika.kuromoji.dict.CharacterDefinitions
import com.atilika.kuromoji.dict.ConnectionCosts
import com.atilika.kuromoji.dict.InsertedDictionary
import com.atilika.kuromoji.dict.TokenInfoDictionary
import com.atilika.kuromoji.dict.UnknownDictionary
import com.atilika.kuromoji.ipadic.Tokenizer
import com.atilika.kuromoji.trie.DoubleArrayTrie
import com.atilika.kuromoji.util.ResourceResolver
import kotlinx.coroutines.delay
import java.io.File
import java.io.FileInputStream
import java.io.IOException
import java.io.InputStream
import java.util.concurrent.atomic.AtomicInteger

/**
 * Kuromoji 实例的持有器：只从外置词典目录加载，支持 release 后再重建。
 *
 * 删除词典时必须先 [blockNewRequests] → 等 in-flight 分词结束 → [release]，
 * 然后才能删文件。分词器本身没有 close()，release 通过丢引用让 GC 回收词表。
 */
class KuromojiPackEngine(
    private val installDir: File,
    /** 只有“已安装且校验通过”才允许加载；损坏/下载中/删除中一律拒绝，避免加载半成品。 */
    private val canLoad: () -> Boolean = { true },
    private val onLoadFailed: () -> Unit,
) {
    private val lock = Any()
    @Volatile private var tokenizer: Tokenizer? = null
    @Volatile private var accepting = true
    private val active = AtomicInteger(0)

    fun blockNewRequests() { accepting = false }
    fun allowRequests() { accepting = true }

    /** 包不可用/正在删除 → null；block 执行期间会计入活跃数，删除流程会等它结束。 */
    fun <T> withTokenizer(block: (Tokenizer) -> T): T? {
        active.incrementAndGet()
        try {
            if (!accepting || !canLoad()) return null
            val t = acquire() ?: return null
            return block(t)
        } finally {
            active.decrementAndGet()
        }
    }

    fun release() {
        synchronized(lock) { tokenizer = null }
    }

    /** 删除前等待在途分词结束；超时返回 false，调用方不得继续删文件。 */
    suspend fun awaitIdle(timeoutMs: Long = 5_000): Boolean {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (active.get() > 0 && System.currentTimeMillis() < deadline) delay(10)
        return active.get() == 0
    }

    private fun acquire(): Tokenizer? {
        tokenizer?.let { return it }
        synchronized(lock) {
            tokenizer?.let { return it }
            if (!accepting) return null
            if (!dictionaryLooksPresent(installDir)) return null
            return try {
                ExternalTokenizerBuilder(installDir).build().also { tokenizer = it }
            } catch (t: Throwable) {
                runCatching { onLoadFailed() }
                null
            }
        }
    }

    private fun dictionaryLooksPresent(dir: File): Boolean =
        dir.isDirectory && KuromojiPack.DICTIONARY_FILES.all { File(dir, it.name).isFile }

    /**
     * 上游 [Tokenizer.Builder.loadDictionaries] 把 `SimpleResourceResolver` 写死；
     * 这里照抄同一套加载顺序，只把资源来源换成外置目录，并在 finally 关闭全部句柄。
     */
    private class ExternalTokenizerBuilder(private val dir: File) : Tokenizer.Builder() {
        override fun loadDictionaries() {
            penalties = arrayListOf(2, 3000, 7, 1700)
            val opened = ArrayList<InputStream>(8)
            resolver = ResourceResolver { resourceName ->
                val name = resourceName.substringAfterLast('/')
                val f = File(dir, name)
                if (!f.isFile) throw IOException("Dictionary file missing: $name")
                FileInputStream(f).also { opened += it }
            }
            try {
                doubleArrayTrie = DoubleArrayTrie.newInstance(resolver)
                connectionCosts = ConnectionCosts.newInstance(resolver)
                tokenInfoDictionary = TokenInfoDictionary.newInstance(resolver)
                characterDefinitions = CharacterDefinitions.newInstance(resolver)
                unknownDictionary = UnknownDictionary.newInstance(
                    resolver, characterDefinitions, totalFeatures,
                )
                insertedDictionary = InsertedDictionary(totalFeatures)
            } catch (e: Exception) {
                throw RuntimeException("Could not load dictionaries.", e)
            } finally {
                for (s in opened) runCatching { s.close() }
            }
        }
    }
}

/** 供 [com.shiyin.music.data.lyrics.FuriganaTokenizer] 读取的进程级入口（由 PackManager 注入）。 */
object KuromojiEngineProvider {
    @Volatile
    var engine: KuromojiPackEngine? = null
}