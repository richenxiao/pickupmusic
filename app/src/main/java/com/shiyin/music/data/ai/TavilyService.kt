package com.shiyin.music.data.ai

import com.google.gson.JsonObject
import com.google.gson.JsonParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit

/**
 * v1.2.2 Agent 场景一:Tavily 联网搜索通道。独立于 LLM 服务商,返回网页搜索摘要,
 * 供 AgentService 塞进 LLM prompt 作为"官方曲目顺序"的事实依据——让 LLM 做映射而非凭
 * 空生成,降低幻觉。
 *
 * 免费额度 100 RPM,手动单次触发(1-3 次搜索)绰绰有余。
 * 失败/无结果 → null,AgentService 据此判 LOW confidence(信息不足)。
 *
 * v1.3.15 起还提供 [extract]:直接抽某个页面的正文。排序链路用它去拿**豆瓣专辑页的"曲目"段**
 * ——实测能把官方曲序原样抓下来,于是不必再让模型"照着一段搜索结果猜"。
 */
object TavilyService {

    private const val ENDPOINT = "https://api.tavily.com/search"
    private const val EXTRACT_ENDPOINT = "https://api.tavily.com/extract"
    private val JSON = "application/json".toMediaType()

    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        // 抽取整页正文比搜摘要慢,读超时放宽一倍
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    private val readerClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .build()

    /**
     * 失败、HTTP 非 2xx、无结果 → null。
     *
     * [includeAnswer] 为 true 时把 Tavily 的综合回答(answer 字段)拼在最前——
     * 专辑年表这类事实型查询,answer 常直接给出关键日期,比 3 条正文摘要更有用。
     *
     * [withUrls] 为 true 时把每条结果的 URL 也拼进文本(`【标题】(url)`)——
     * 豆瓣路线靠它从搜索结果里挖出专辑页链接。
     *
     * [includeDomains] 非空时只搜这些域名。⚠️ 实测教训:**别用它来限定豆瓣** ——
     * 搜索命中的是移动域名 `m.douban.com`,写死 `music.douban.com` 会把结果挡光。
     * 正确的做法是在**查询词**里带上"豆瓣音乐"关键词(见 AgentService)。
     */
    data class SearchSource(
        val title: String,
        val url: String,
        val content: String = "",
        /** 搜索页原始正文（受限截断），只用于本地证据核验，不整段展示。 */
        val rawContent: String = "",
    )

    data class SearchOutcome(
        val context: String?,
        val sources: List<SearchSource>,
    )

    private fun httpUrl(url: String): String? = validHttpUrl(url)

    /** 页面只发给 Tavily，应用不直连用户 URL；拒绝非 HTTP、带凭据和无效主机。 */
    internal fun validHttpUrl(url: String): String? {
        val value = url.trim()
        if (!value.startsWith("https://", true) && !value.startsWith("http://", true)) return null
        val uri = runCatching { java.net.URI(value) }.getOrNull() ?: return null
        if (uri.userInfo != null || uri.host.isNullOrBlank() || !uri.host.contains('.')) return null
        return value.take(2048)
    }

    internal fun cleanExtractedText(text: String, maxChars: Int = 24_000): String {
        // extract 通常已返回纯文本；这些保守规则也覆盖它偶尔带出的 HTML 外壳。
        val noBlocks = text.replace(Regex("(?is)<(script|style|noscript|iframe|svg|nav|footer)\\b[^>]*>.*?</\\1>"), "\n")
        val plain = if (noBlocks.contains('<')) {
            noBlocks.replace(Regex("(?i)<br\\s*/?>|</p>|</div>|</li>|</tr>"), "\n")
                .replace(Regex("<[^>]+>"), "")
        } else noBlocks
        return plain.lines().map { it.trimEnd() }
            .filterNot { line ->
                line.trim().matches(Regex("(?i)(?:广告|advertisement|subscribe to|sign up|accept cookies|cookie settings)"))
            }
            .joinToString("\n").trim().take(maxChars)
    }

    data class ExtractOutcome(
        val sources: List<SearchSource> = emptyList(),
        val error: String? = null,
    ) {
        val context: String? = sources.joinToString("\n\n---\n\n") {
            "【${it.title.ifBlank { it.url }}】(${it.url})\n${it.rawContent}"
        }.ifBlank { null }
    }

    /** 保留真实来源元数据；不把标题/URL 丢进一段无法核验的纯文本。 */
    suspend fun searchWithSources(
        apiKey: String,
        query: String,
        includeAnswer: Boolean = false,
    ): SearchOutcome? = withContext(Dispatchers.IO) {
        if (apiKey.isBlank()) return@withContext null
        try {
            val body = JsonObject().apply {
                addProperty("api_key", apiKey)
                addProperty("query", query)
                addProperty("search_depth", "basic")
                addProperty("max_results", 5)
                addProperty("include_answer", includeAnswer)
                addProperty("include_images", false)
                addProperty("include_raw_content", true)
            }.toString()
            val req = Request.Builder().url(ENDPOINT)
                .header("Content-Type", "application/json").post(body.toRequestBody(JSON)).build()
            val resp = client.newCall(req).execute()
            val respBody = resp.body?.string() ?: return@withContext null
            if (!resp.isSuccessful) return@withContext null
            val json = JsonParser.parseString(respBody).asJsonObject
            val answer = json.get("answer")?.takeIf { it.isJsonPrimitive }?.asString.orEmpty()
            val sources = json.get("results")?.takeIf { it.isJsonArray }?.asJsonArray
                ?.mapNotNull { el ->
                    if (!el.isJsonObject) return@mapNotNull null
                    val o = el.asJsonObject
                    val url = o.get("url")?.takeIf { it.isJsonPrimitive }?.asString?.let(::httpUrl)
                        ?: return@mapNotNull null
                    SearchSource(
                        title = o.get("title")?.takeIf { it.isJsonPrimitive }?.asString.orEmpty(),
                        url = url,
                        content = o.get("content")?.takeIf { it.isJsonPrimitive }?.asString.orEmpty(),
                        rawContent = o.get("raw_content")?.takeIf { it.isJsonPrimitive }?.asString.orEmpty().take(24_000),
                    )
                }.orEmpty()
            val context = buildString {
                if (includeAnswer && answer.isNotBlank()) append("【综合回答】\n").append(answer)
                sources.forEach { source ->
                    if (source.content.isBlank()) return@forEach
                    if (isNotEmpty()) append("\n\n---\n\n")
                    append("【").append(source.title).append("】(").append(source.url).append(")\n")
                    append(source.content)
                }
            }.ifBlank { null }
            SearchOutcome(context, sources)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            android.util.Log.w("Tavily", "search failed: ${e.javaClass.simpleName} ${e.message}")
            null
        }
    }

    suspend fun search(
        apiKey: String,
        query: String,
        includeAnswer: Boolean = false,
        includeDomains: List<String> = emptyList(),
        withUrls: Boolean = false,
    ): String? = withContext(Dispatchers.IO) {
        if (apiKey.isBlank()) return@withContext null
        try {
            val body = JsonObject().apply {
                addProperty("api_key", apiKey)
                addProperty("query", query)
                // v1.3.2: basic + 3 条——advanced 深度搜索单次常要 5-15s,是排序链路最大的
                // 耗时点;曲目顺序这种检索 basic 足够,3 条正文信息量已够 LLM 参考。
                addProperty("search_depth", "basic")
                addProperty("max_results", 3)
                // 只要正文摘要,不要图片,省 token;answer 由调用方决定(事实型查询值得要)
                addProperty("include_answer", includeAnswer)
                addProperty("include_images", false)
                if (includeDomains.isNotEmpty()) {
                    add("include_domains", com.google.gson.JsonArray().apply {
                        includeDomains.forEach { add(it) }
                    })
                }
            }.toString()

            val req = Request.Builder()
                .url(ENDPOINT)
                .header("Content-Type", "application/json")
                .post(body.toRequestBody(JSON))
                .build()

            val resp = client.newCall(req).execute()
            val respBody = resp.body?.string() ?: return@withContext null
            if (!resp.isSuccessful) return@withContext null
            val json = JsonParser.parseString(respBody).asJsonObject
            val sb = StringBuilder()
            if (includeAnswer) {
                json.get("answer")?.asString?.takeIf { it.isNotBlank() }?.let {
                    sb.append("【综合回答】\n").append(it)
                }
            }
            // results 可能为 null(如只返回了 answer)——answer 已拼进 sb 时不算空结果
            json.getAsJsonArray("results")?.let { results ->
                for (i in 0 until results.size()) {
                    val o = results[i].asJsonObject
                    val title = o.get("title")?.asString ?: ""
                    val content = o.get("content")?.asString ?: ""
                    val url = o.get("url")?.asString ?: ""
                    if (content.isNotBlank()) {
                        if (sb.isNotEmpty()) sb.append("\n\n---\n\n")
                        sb.append("【").append(title).append("】")
                        if (withUrls && url.isNotBlank()) sb.append("(").append(url).append(")")
                        sb.append("\n").append(content)
                    }
                }
            }
            sb.toString().ifBlank { null }
        } catch (e: kotlinx.coroutines.CancellationException) {
            // 取消必须原样穿透：runCatching/catch(Exception) 会把 CancellationException
            // 一起吞掉，让"用户已经停止/切歌"的任务继续跑（AgentTools 的取消语义依赖这里）。
            throw e
        } catch (e: Exception) {
            android.util.Log.w("Tavily", "search failed: ${e.javaClass.simpleName} ${e.message}")
            null
        }
    }

    /**
     * v1.3.15: 抽取指定页面的正文(Tavily `/extract`)。
     *
     * 用途:**直接拿豆瓣专辑页的"曲目"段**(实测《龙年》能原样抓下 14 首官方曲序)。
     * 失败/无内容 → null。
     */
    suspend fun extractDetailed(
        apiKey: String,
        urls: List<String>,
        depth: String = "advanced",
        tavilyCall: (suspend (String, List<String>) -> ExtractOutcome)? = null,
        readerCall: (suspend (String) -> String)? = null,
    ): ExtractOutcome {
        val valid = urls.mapNotNull(::validHttpUrl).distinct().take(2)
        if (valid.isEmpty()) return ExtractOutcome(error = "没有可读取的有效 http/https 链接。")
        val first = tavilyCall?.invoke(apiKey, valid) ?: extractFromTavily(apiKey, valid, depth)
        if (first.sources.isNotEmpty()) return first
        // Tavily 抽不到 JS 页面时经渲染服务再读一次；保存的证据仍归属于原网页，
        // 不把代理服务地址当作歌词来源。错误提示/限流页绝不作为正文返回。
        var lastError: String? = null
        for (url in valid) {
            val reader = try {
                withContext(Dispatchers.IO) {
                    (readerCall ?: { readerUrl -> readRenderedPage(readerUrl) })("https://r.jina.ai/$url")
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: java.net.SocketTimeoutException) {
                lastError = "渲染读取超时，将尝试其他来源。"
                null
            } catch (_: java.io.IOException) {
                lastError = "渲染服务连接失败，将尝试其他来源。"
                null
            } catch (_: Exception) {
                lastError = "渲染读取失败，将尝试其他来源。"
                null
            } ?: continue
            val raw = cleanExtractedText(reader).take(24_000)
            val errorCode = Regex("Target URL returned error (\\d{3})").find(raw)?.groupValues?.get(1)
            if (errorCode != null || raw.contains("Too many requests", true) ||
                raw.trim().startsWith("{") && raw.contains("\"error\"")) {
                return ExtractOutcome(error = if (errorCode == "429" || raw.contains("Too many requests", true)) {
                    "目标站点返回 429，当前请求被限流；未读到正文，将尝试其他来源。"
                } else "目标站点拒绝访问${errorCode?.let { "（HTTP $it）" }.orEmpty()}；将尝试其他来源。")
            }
            if (raw.isNotBlank()) {
                return ExtractOutcome(listOf(SearchSource(url.substringAfter("://").substringBefore('/'), url, rawContent = raw)))
            }
        }
        return first.copy(error = lastError ?: first.error ?: "网页读取失败，将尝试其他来源。")
    }

    private fun readRenderedPage(url: String): String {
        val req = Request.Builder().url(url).header("Accept", "text/plain").build()
        return readerClient.newCall(req).execute().use { resp ->
            val body = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) "Target URL returned error ${resp.code}"
            else body.take(32_000)
        }
    }

    private suspend fun extractFromTavily(
        apiKey: String, urls: List<String>, depth: String,
    ): ExtractOutcome = withContext(Dispatchers.IO) {
        if (apiKey.isBlank()) return@withContext ExtractOutcome(error = "未配置 Tavily Key，无法读取网页。")
        val valid = urls.mapNotNull(::validHttpUrl).distinct().take(2)
        if (valid.isEmpty()) return@withContext ExtractOutcome(error = "没有可读取的有效 http/https 链接。")
        try {
            val body = JsonObject().apply {
                addProperty("api_key", apiKey)
                add("urls", com.google.gson.JsonArray().apply { valid.forEach { add(it) } })
                addProperty("extract_depth", if (depth == "basic") "basic" else "advanced")
                addProperty("include_images", false)
            }.toString()
            val req = Request.Builder().url(EXTRACT_ENDPOINT)
                .header("Content-Type", "application/json").post(body.toRequestBody(JSON)).build()
            val resp = client.newCall(req).execute()
            val respBody = resp.body?.string() ?: return@withContext ExtractOutcome(error = "网页读取没有返回内容。")
            if (!resp.isSuccessful) {
                android.util.Log.w("Tavily", "extract http=${resp.code}")
                return@withContext ExtractOutcome(error = "网页读取失败（HTTP ${resp.code}），没有获取到内容。")
            }
            val json = JsonParser.parseString(respBody).asJsonObject
            val sources = json.get("results")?.takeIf { it.isJsonArray }?.asJsonArray
                ?.mapNotNull { el ->
                    if (!el.isJsonObject) return@mapNotNull null
                    val o = el.asJsonObject
                    val url = o.get("url")?.takeIf { it.isJsonPrimitive }?.asString?.let(::validHttpUrl)
                        ?: return@mapNotNull null
                    val raw = o.get("raw_content")?.takeIf { it.isJsonPrimitive }?.asString.orEmpty()
                        .let(::cleanExtractedText)
                    if (raw.isBlank()) return@mapNotNull null
                    SearchSource(url.substringAfter("://").substringBefore('/'), url, rawContent = raw)
                }.orEmpty()
            val failed = json.get("failed_results")?.takeIf { it.isJsonArray }?.asJsonArray?.size() ?: 0
            if (sources.isEmpty()) ExtractOutcome(error = "网页没有提取到可读正文${if (failed > 0) "，目标链接读取失败" else ""}。")
            else ExtractOutcome(sources)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: java.net.SocketTimeoutException) {
            ExtractOutcome(error = "网页读取超时，没有获取到内容。")
        } catch (e: java.io.IOException) {
            android.util.Log.w("Tavily", "extract network: ${e.javaClass.simpleName}")
            ExtractOutcome(error = "网络连接失败，网页没有读取成功。")
        } catch (e: Exception) {
            android.util.Log.w("Tavily", "extract failed: ${e.javaClass.simpleName}")
            ExtractOutcome(error = "网页内容解析失败，没有获取到有效正文。")
        }
    }

    suspend fun extract(apiKey: String, urls: List<String>, depth: String = "advanced"): String? =
        extractDetailed(apiKey, urls, depth).context
}
