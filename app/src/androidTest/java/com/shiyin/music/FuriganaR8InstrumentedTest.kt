package com.shiyin.music

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.shiyin.music.data.kuromoji.KuromojiPack
import com.shiyin.music.data.kuromoji.KuromojiPackEngine
import com.shiyin.music.data.kuromoji.KuromojiPackManager
import com.shiyin.music.data.lyrics.FuriganaEngine
import com.shiyin.music.data.lyrics.FuriganaToken
import com.shiyin.music.data.lyrics.FuriganaTokenizer
import com.shiyin.music.ui.components.RubySegment
import org.junit.Assert.assertTrue
import org.junit.Assume
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * v1.2.0 阶段一回归（v1.6.0 改为外置词典）：在模拟器/真机上、走 release 变体（经 R8）
 * 验证 Kuromoji 振假名加载与分词未受 R8 裁剪影响。
 *
 * 词表不再在 APK 里，因此本测试先把词典包装到 `filesDir/kuromoji-ipadic`
 * （未安装时尝试真实下载；无网络则跳过，另有一条“无词典降级”断言永远执行）。
 */
@RunWith(AndroidJUnit4::class)
class FuriganaR8InstrumentedTest {

    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

    private fun installedDir() = File(context.filesDir, "kuromoji-ipadic")

    private fun packPresent(): Boolean = installedDir().let { dir ->
        KuromojiPack.DICTIONARY_FILES.all { File(dir, it.name).isFile }
    }

    /** 未安装则尝试真实下载（13.3MB）；安装成功返回 true。 */
    private fun ensurePack(): Boolean {
        if (packPresent()) return true
        val manager = KuromojiPackManager(context)
        manager.startDownload()
        val deadline = System.currentTimeMillis() + 180_000
        while (System.currentTimeMillis() < deadline) {
            when (manager.state.value.state) {
                KuromojiPackManager.State.Installed -> return true
                KuromojiPackManager.State.Failed,
                KuromojiPackManager.State.Damaged -> return false
                else -> Thread.sleep(500)
            }
        }
        return false
    }

    private fun externalEngine(): FuriganaEngine {
        val engine = KuromojiPackEngine(installedDir()) {}
        return object : FuriganaEngine {
            override fun tokenize(text: String): List<FuriganaToken>? =
                engine.withTokenizer { tokenizer ->
                    runCatching {
                        tokenizer.tokenize(text)
                            .map { FuriganaToken(it.surface, it.reading, it.isKnown) }
                            .filter { it.surface.isNotEmpty() }
                    }.getOrNull()
                }
        }
    }

    private fun segments(line: String): List<RubySegment> = FuriganaTokenizer.toSegments(
        line, lineOverrides = null, externalEvidence = null,
        correction = null, jmdict = null,
        engine = if (packPresent()) externalEngine() else null,
    )

    @Test
    fun kuromoji_loadsDictionaryAndTokenizesKanji() {
        Assume.assumeTrue("Kuromoji 词典包未安装且无网络，跳过 R8 加载断言", ensurePack())
        // 真正从 filesDir 加载 IPADIC 词表（反射路径）。
        val segs = segments("音楽")

        assertTrue("segments should not be empty", segs.isNotEmpty())
        val surface = segs.joinToString("") { it.surface }
        assertTrue("surface should reconstruct '音楽' but was '$surface'", surface == "音楽")
        // 若 Kuromoji 被 R8 伤到，tokenize 返回 null → 退化为几何段无 reading → 此断言失败。
        val hasReading = segs.any { !it.reading.isNullOrBlank() }
        assertTrue("at least one segment should carry a furigana reading", hasReading)
    }

    @Test
    fun kuromoji_handlesMixedLineWithoutCrash() {
        Assume.assumeTrue("Kuromoji 词典包未安装且无网络，跳过混合行分词断言", ensurePack())
        val line = "今日は音楽を聴く"
        val segs = segments(line)
        assertTrue("mixed line surface should reconstruct input", segs.joinToString("") { it.surface } == line)
        assertTrue("mixed line should carry at least one reading", segs.any { !it.reading.isNullOrBlank() })
    }

    @Test
    fun noDictionary_degradesToGeometryWithoutWrongReadings() {
        // 不依赖词典包：无论装没装，缺失引擎时只能几何分段，绝不猜测读音。
        val line = "音楽を聴く"
        val segs = FuriganaTokenizer.toSegments(
            line, lineOverrides = null, externalEvidence = null,
            correction = null, jmdict = null, engine = null,
        )
        assertTrue("surface should reconstruct input", segs.joinToString("") { it.surface } == line)
        assertTrue("no readings without dictionary", segs.all { it.reading == null })
    }

    @Test
    fun gson_jsonParser_parsesItunesStyleJsonUnderR8() {
        val json = """{"resultCount":1,"results":[{"artworkUrl100":"https://example/cover.jpg","collectionName":"音楽","collectionType":"Album"}]}"""
        val obj = com.google.gson.JsonParser.parseString(json).asJsonObject
        val results = obj.getAsJsonArray("results")
        assertTrue("results array present", results != null && results!!.size() == 1)
        val art = results!![0].asJsonObject.get("artworkUrl100")?.asString
        assertTrue("artworkUrl100 parsed: $art", art == "https://example/cover.jpg")
    }
}