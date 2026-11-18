package com.shiyin.music.data.lyrics

import com.atilika.kuromoji.ipadic.Tokenizer

/**
 * JVM 单测专用引擎：直接构造 Kuromoji 默认 [Tokenizer]。
 *
 * 业务代码不得这么做（v1.6.0 起词表外置、统一走 `KuromojiEngineProvider`）；
 * 但单测运行时 kuromoji-ipadic jar 仍在 test classpath 上，用它保持原有断言口径。
 */
internal object JvmKuromojiEngine : FuriganaEngine {
    private val tokenizer by lazy { Tokenizer() }

    override fun tokenize(text: String): List<FuriganaToken>? = runCatching {
        tokenizer.tokenize(text)
            .map { FuriganaToken(it.surface, it.reading, it.isKnown) }
            .filter { it.surface.isNotEmpty() }
    }.getOrNull()
}