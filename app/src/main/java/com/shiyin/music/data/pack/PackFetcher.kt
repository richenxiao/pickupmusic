package com.shiyin.music.data.pack

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/** 一个外置资源包的下载描述（版本/大小/哈希必须由配置提供，不在运行时猜）。 */
data class FetchSpec(
    val id: String,
    val urls: List<String>,
    val expectedBytes: Long,
    val expectedSha256: String,
)

sealed interface FetchResult {
    data class Ok(val file: File) : FetchResult
    data class Err(val message: String) : FetchResult
}

/**
 * 外置资源下载器：多源顺序重试 + Range 断点续传 + 4 段并发 + sha256 校验。
 *
 * 与具体业务无关：只把文件取到 [workDir]/<id>.download 并校验，不负责安装/状态。
 * .part 文件在失败时保留，下次调用从已写字节继续。
 */
class PackFetcher(private val workDir: File) {

    suspend fun fetch(
        spec: FetchSpec,
        onProgress: (Long, Long, String) -> Unit = { _, _, _ -> },
        onPhase: (String, String) -> Unit = { _, _ -> },
    ): FetchResult = withContext(Dispatchers.IO) {
        workDir.mkdirs()
        val errors = ArrayList<String>(spec.urls.size)
        for (url in spec.urls) {
            val host = hostOf(url)
            try {
                onPhase("正在连接", host)
                val merged = fetchFromUrl(spec, url, onProgress, onPhase)
                if (merged == null) {
                    errors += "$host：未取到完整文件"
                    continue
                }
                onPhase("校验完整性", host)
                if (!PackFiles.verifySha256(merged, spec.expectedSha256)) {
                    merged.delete()
                    errors += "$host：sha256 校验失败"
                    continue
                }
                return@withContext FetchResult.Ok(merged)
            } catch (t: Throwable) {
                if (t is kotlinx.coroutines.CancellationException) throw t
                errors += "$host：${t.javaClass.simpleName}"
            }
        }
        FetchResult.Err("所有下载源都失败：" + errors.joinToString("；"))
    }

    private suspend fun fetchFromUrl(
        spec: FetchSpec,
        url: String,
        onProgress: (Long, Long, String) -> Unit,
        onPhase: (String, String) -> Unit,
    ): File? = coroutineScope {
        val host = hostOf(url)
        fun progress() {
            val got = (0 until SEGMENTS).sumOf { i ->
                partFile(spec, i).let { if (it.isFile) it.length() else 0L }
            }
            onProgress(got, spec.expectedBytes, host)
        }

        onPhase("测试源（是否支持断点续传）", host)
        val rangesOk = runCatching { probeRanges(url) }.getOrDefault(false)
        if (!rangesOk) {
            // 单连接整取只用 part0；此前分段尝试留下的 part1..3 必须清掉，
            // 否则拼装时会把旧段接在完整文件后面 → 长度不符 → 换源永远失败。
            for (i in 1 until SEGMENTS) partFile(spec, i).delete()
            onPhase("单连接下载", host)
            val ok = fetchOneRange(url, partFile(spec, 0), 0L, spec.expectedBytes - 1, ::progress)
            if (!ok) return@coroutineScope null
        } else {
            onPhase("已连接，开始下载", host)
            val per = (spec.expectedBytes + SEGMENTS - 1) / SEGMENTS
            val jobs = (0 until SEGMENTS).map { i ->
                val start = i.toLong() * per
                val end = minOf(start + per, spec.expectedBytes) - 1
                if (start > end) null else async {
                    fetchOneRange(url, partFile(spec, i), start, end, ::progress)
                }
            }.filterNotNull()
            if (!jobs.awaitAll().all { it }) return@coroutineScope null
        }

        val merged = File(workDir, spec.id + ".download")
        merged.delete()
        runCatching {
            merged.outputStream().buffered(1 shl 16).use { out ->
                for (i in 0 until SEGMENTS) {
                    val part = partFile(spec, i)
                    if (!part.isFile) continue
                    part.inputStream().buffered(1 shl 16).use { it.copyTo(out) }
                }
            }
        }.onFailure { return@coroutineScope null }
        // 只有拼装成功且长度正确才丢 part；拼坏了保留，下次还能续。
        val sizeOk = merged.length() == spec.expectedBytes
        if (sizeOk) {
            for (i in 0 until SEGMENTS) partFile(spec, i).delete()
        }
        progress()
        return@coroutineScope if (sizeOk) merged else { merged.delete(); null }
    }

    private fun partFile(spec: FetchSpec, index: Int): File =
        File(workDir, "${spec.id}.part$index")

    private fun probeRanges(url: String): Boolean {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 15_000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "PickUpMusic/1.0")
            setRequestProperty("Range", "bytes=0-0")
        }
        return try {
            conn.responseCode == HttpURLConnection.HTTP_PARTIAL
        } finally {
            runCatching { conn.inputStream?.close() }
            runCatching { conn.disconnect() }
        }
    }

    /** 从 part 已有长度继续写；服务器回 200 说明忽略 Range，只能从头。 */
    private fun fetchOneRange(
        url: String,
        part: File,
        start: Long,
        end: Long,
        onTick: () -> Unit,
    ): Boolean {
        var have = if (part.isFile) part.length() else 0L
        val want = end - start + 1
        if (have > want) { part.delete(); have = 0L }
        if (have == want) return true
        val from = start + have
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 20_000
            readTimeout = 20_000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "PickUpMusic/1.0")
            setRequestProperty("Accept-Encoding", "identity")
            setRequestProperty("Range", "bytes=$from-$end")
        }
        return try {
            val code = conn.responseCode
            if (code !in 200..299) return false
            val append = have > 0L && code == HttpURLConnection.HTTP_PARTIAL
            if (have > 0L && !append) { part.delete(); have = 0L }
            conn.inputStream.use { input ->
                java.io.FileOutputStream(part, append).buffered(1 shl 16).use { out ->
                    val buf = ByteArray(1 shl 16)
                    var sinceTick = 0L
                    while (true) {
                        val n = input.read(buf)
                        if (n <= 0) break
                        out.write(buf, 0, n)
                        sinceTick += n
                        if (sinceTick >= 262_144L) { sinceTick = 0; onTick() }
                    }
                }
            }
            onTick()
            part.length() == want
        } catch (t: Throwable) {
            if (t is kotlinx.coroutines.CancellationException) throw t
            onTick()
            false
        } finally {
            runCatching { conn.disconnect() }
        }
    }

    private fun hostOf(url: String): String =
        runCatching { URL(url).host }.getOrDefault(url)

    companion object {
        const val SEGMENTS = 4
    }
}