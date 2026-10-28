package com.shiyin.music.data.lyrics

import com.google.gson.JsonParser
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runInterruptible
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlin.math.abs

/**
 * Online lyric matching, per handoff: query by title + artist (+album) + duration
 * with a ±2s duration tolerance. Sources rotate LRCLIB → 网易云音乐.
 */
object LyricsFetcher {
    // v1.3.10 需求 A30:加 LrcShare(api.lrcshare.com)——覆盖两个内置源搜不到的冷门歌。
    // 放在最后 = 兜底(不顶替前两个,只补它们搜不到的)。
    // ⚠️ 2026-10-24 站方改版:接口不再是"无 key 的 GET" —— 必须带**使用者自己申请的**
    // X-API-Key(且要先拉 /v1/catalog 换会话令牌)。未配 Key ⇒ 整源不可用:一个请求都不发。
    // Key 只存在用户设置里:站方明确要求"不要把 Key 硬编码到开源仓库的公开代码中"。
    /** **内置**源(静态清单)。用户开关/自定义源见 [activeSources]。 */
    val SOURCES = listOf("LRCLIB", "网易云音乐", LRCSHARE)

    const val LRCSHARE = "LrcShare"

    /**
     * v1.3.10 需求 A29:当前**实际可用**的源 = 内置(去掉用户关掉的) + 用户自定义源。
     * 取歌词链路(自动匹配级联 / 来源菜单)一律用这个,不再直接用 [SOURCES]。
     *
     * 2026-10-24:[LRCSHARE] 还要求已配置 API Key。没配就当它不存在 —— 否则用户库里
     * **每一首**前两个源没命中的歌都会去撞一个必然 401 的接口(既白费又扰人)。
     */
    fun activeSources(): List<String> {
        val available = SOURCES.filterNot { it in LyricsSourceConfig.disabledBuiltins }
            .filterNot { it == LRCSHARE && !LrcShareApi.hasKey() } +
            LyricsSourceConfig.customSources.map { it.name }
        // 2026-10-27：用户可在「歌词源管理」里调**查询顺序**，最上面 = 优先查询
        // （详见 [LyricsSourceConfig.order]）。空表 = 从未设置过 ⇒ 保持内置顺序（老行为不变）。
        val order = LyricsSourceConfig.order
        if (order.isEmpty()) return available
        val rank = order.withIndex().associate { (i, name) -> name to i }
        // `sortedBy` 是**稳定**排序：未登记的名字 rank 取 MAX ⇒ 保持彼此原有相对顺序、
        // 整体追加到末尾（新加的内置源 / 新建的自定义源不会插队）。
        return available.sortedBy { rank[it] ?: Int.MAX_VALUE }
    }

    /** 该名字对应的自定义源定义(内置源/未知名字 → null)。 */
    private fun customSource(name: String): CustomLyricsSourceDef? =
        LyricsSourceConfig.customSources.firstOrNull { it.name == name }
    private const val UA = "Shiyin/1.0 (Android local music player)"
    // v1.3.x 2s→5s:±2s 把"搜到正确歌曲"误判为无结果(真机实测网易云明明有歌词却报
    // 无——本地 tag/VBR 头时长与官方曲库录制时长差 3-5s 是常态:intro 差异、首段静音、
    // ms→s 截断舍入再吃 ±1s)。放宽后:搜到正确歌曲不再被时长门否决。5s 仍显著低于
    // live/广播剪辑/混音版与原版的典型时长差(≥8s),不会误配到错误版本。
    private const val DURATION_TOLERANCE_SEC = 5

    /** 括号补充说明(「晴天 (Live)」「歌名【remix】」)——归一时剥掉,只编译一次。 */
    private val BRACKET_SUFFIX = Regex("[(（\\[【].*?[)）\\]】]")

    /** Returns raw lyric text (LRC or plain) or null when no match. */
    suspend fun fetch(source: String, title: String, artist: String, album: String, durationSec: Long): String? =
        // 2026-10-27（J1）：**必须是 runInterruptible，不能是 withContext**。
        // 所有取词都是**阻塞式 HttpURLConnection**，协程取消**不会中断 socket**；
        // 外层那个 `withTimeoutOrNull(4000)` 因此形同虚设 —— 更糟的是，卡住的那一层
        // 因为"子协程还没结束"而**连超时都返回不了**（ScopeCoroutine 完成要等子协程），
        // 于是 `awaitAll()` 被最慢的源拖死。这正是"网易云明明有也要十几秒"的根因。
        // runInterruptible 在取消/超时时**真的 interrupt 线程** ⇒ socket 抛
        // InterruptedIOException ⇒ 超时是真超时、取消是真取消（退避重试里的
        // `Thread.sleep` 同样会被打断）。
        runInterruptible(Dispatchers.IO) {
            fetchBlocking(source, title, artist, album, durationSec)
        }

    /** [fetch] 的阻塞实现（runInterruptible 要求块内不可挂起）。 */
    private fun fetchBlocking(
        source: String,
        title: String,
        artist: String,
        album: String,
        durationSec: Long,
    ): String? =
        try {
            when (source) {
                "LRCLIB" -> fetchLrclib(title, artist, album, durationSec)
                "网易云音乐" -> fetchNetease(title, artist, durationSec)
                LRCSHARE -> fetchLrcShare(title, artist, album, durationSec)
                // v1.3.10 需求 A29:用户自定义源(URL 模板 + JSON 路径)
                else -> customSource(source)?.let { fetchCustom(it, title, artist, album) }
            }
        } catch (e: CancellationException) {
            throw e          // 取消必须往上抛——不能被下面的"吞异常"吃掉
        } catch (e: InterruptedException) {
            // 同上：runInterruptible 的 interrupt 会让 Thread.sleep 抛这个，
            // 吞掉等于取消失效（并发级联要等它把退避重试跑完）。
            throw CancellationException("interrupted")
        } catch (e: Exception) {
            // 2026-10-28：**被中断的 HTTP 请求也必须往上抛**。
            // 症状（用户实测）：并发自动匹配要 11s，而单点网易云只要 1s。
            // 根因：拿到结果后 `jobs.forEach { it.cancel() }` 会 interrupt 线程，
            // socket 抛 InterruptedIOException —— 但**中断信号在 [httpEx] 的
            // `catch (_: Exception)` 里就被吞成了 `0 to null`**（真正的堵点在那里，
            // 见下方 [isInterruptedIo] 的注释），于是 fetchLrclib 的 4 个**串行**
            // 请求（精确 / 去 feat / 搜索 / 去 artist 过滤）继续一个接一个发完，
            // 而 coroutineScope 必须等所有子任务结束才返回 ⇒ 总耗时 = 最慢那个源
            // 的完整链路，而不是最快那个源的响应时间。这里做同一判断兜底。
            if (isInterruptedIo(e)) throw CancellationException("interrupted by lyrics cascade")
            null
        }

    /**
     * 线程被中断（[runInterruptible] 的取消）在阻塞 IO 上的表现。
     *
     * ⚠️ `SocketTimeoutException` **也**是 `InterruptedIOException` 的子类，
     * 但它表示"这次请求正常超时"，属于既有的"没拿到正文"路径，**绝不能当成取消** ——
     * 否则一次慢响应就会把整条兜底链（LRCLIB 那 4 步）掐断，退化成"没有歌词"。
     */
    private fun isInterruptedIo(e: Throwable): Boolean =
        e is java.nio.channels.ClosedByInterruptException ||
            Thread.currentThread().isInterrupted ||
            (e is java.io.InterruptedIOException && e !is java.net.SocketTimeoutException)

    private fun http(
        url: String,
        referer: String? = null,
        headers: List<Pair<String, String>> = emptyList(),
    ): String? = httpEx(url, headers, referer).second.let { body ->
        if (body != null) body else null
    }

    /**
     * 带**状态码**的 GET。大多数源只关心"成不成"，但 LrcShare 必须区分：
     * 419 = 会话过期（重拉目录重试），429 = 被限流（**本次放弃、不退避重试**，站方明确要求）。
     * 网络异常 → `(0, null)`，与"非 2xx"对调用方是同一种结果（拿不到正文）。
     */
    private fun httpEx(
        url: String,
        headers: List<Pair<String, String>> = emptyList(),
        referer: String? = null,
    ): Pair<Int, String?> {
        // 2026-10-28 取消检查点：**必须在发请求之前查**。
        // socket 读并不保证响应 interrupt —— 被 cancel 时它可能"正常"跑完，
        // 异常一次都不抛，但**中断标志位会留着**。只看 catch 的话，
        // 串行链（LRCLIB 有 4 步）会若无其事地继续发下一个请求，
        // 整批又要等它跑完。这里每个请求入口都验一次标志位，链才会真的断。
        if (Thread.currentThread().isInterrupted) {
            throw CancellationException("interrupted before lyrics HTTP")
        }
        val conn = URL(url).openConnection() as HttpURLConnection
        return try {
            // 2026-10-27：**这两个值就是"歌词识别要等多久"的真正上限**。
            // 原为 8000/8000 ⇒ 某个源卡住时最坏 8~16s；而 `matchOnline` 里那个
            // `withTimeoutOrNull(4000)` **取消不了阻塞式的 HttpURLConnection 读**
            // （协程取消不会中断 socket）⇒ 超时形同虚设，并发批次 `awaitAll()` 会一直
            // 等到它自己结束 —— 用户实测"网易云明明有也要 8-10s"正是这么来的。
            // 压到 3000/4000：让**阻塞调用本身**有界，与"每个源最多 4s"的设计意图对齐
            // （读 4000 略等于 perSourceMs；歌词响应就是几十 KB，4s 足够）。
            // 2026-10-28 再压到 1500/2500：真机实测证明 `withTimeoutOrNull(4000)` 与
            // `runInterruptible` 的取消**对阻塞 socket 读都不生效**（Android 的
            // HttpURLConnection 读不响应 Thread.interrupt，见下方 catch 的注释）——
            // 也就是说**这里才是唯一真实的延迟上限**，得由它兜住。
            // 1500 + 2500 = 4000，正好对齐 perSourceMs。
            // ⚠️ 副作用：网络很慢时可能把本来能成功的匹配判成超时。若真机出现
            // "以前能匹配到、现在匹配不到"，把这两个值退回 3000/4000 即可。
            conn.connectTimeout = 1500
            conn.readTimeout = 2500
            conn.setRequestProperty("User-Agent", UA)
            if (referer != null) conn.setRequestProperty("Referer", referer)
            // v1.3.10 需求 A29:自定义源的附加请求头(如鉴权)——用户填的,原样带上
            for ((k, v) in headers) runCatching { conn.setRequestProperty(k, v) }
            val code = conn.responseCode
            val body = if (code in 200..299) conn.inputStream.bufferedReader().readText() else null
            code to body
        } catch (e: Exception) {
            // 2026-10-28：**这里才是中断信号被吞掉的地方，也就是"并发比单源还慢"的真正堵点。**
            // 原本是 `catch (_: Exception) { 0 to null }`：被 cancel 的源只是拿到一次
            // "请求失败"，然后**继续**发下一个串行请求（LRCLIB 一共有 4 个：
            // 精确 / 去 feat / 搜索 / 去 artist 过滤），而 `coroutineScope` 要等所有
            // 子任务结束才返回 —— 网易云 618ms 就命中了，整批却要等 LRCLIB 跑完 4 步
            // （用户实测 11s）。取消必须原样往上抛，`async` 才会真的结束。
            if (isInterruptedIo(e)) throw CancellationException("interrupted during lyrics HTTP")
            0 to null
        } finally {
            conn.disconnect()
        }
    }

    /**
     * v1.3.10 需求 A29:自定义源取歌词(两阶段,与内置源同构):
     *  ① 搜索 URL 模板(`{title}`/`{artist}`/`{album}` 占位)→ JSON → [CustomLyricsSourceDef.idJsonPath] 取 id
     *  ② 歌词 URL 模板(`{id}`/`{title}`/`{artist}` 占位)→ JSON → [CustomLyricsSourceDef.lyricJsonPath] 取歌词
     *
     * 任何一步失败都返回 null(掉给下一个源)。日志**只记哪一步失败**,不打整段响应
     * (用户自定义接口可能返回隐私内容,不进日志)。
     */
    private fun fetchCustom(
        def: CustomLyricsSourceDef, title: String, artist: String, album: String,
    ): String? {
        val hdrs = CustomLyricsSourceCodec.parseHeaders(def.headers)
        val vars = mapOf("title" to title, "artist" to artist, "album" to album)
        val searchUrl = CustomLyricsSourceCodec.fillTemplate(def.searchUrl, vars)
        val searchBody = http(searchUrl, referer = null, headers = hdrs)
        if (searchBody == null) {
            android.util.Log.i("Lyrics", "自定义源 ${def.name}: 搜索请求失败")
            return null
        }
        val id = runCatching {
            CustomLyricsSourceCodec.resolvePath(JsonParser.parseString(searchBody), def.idJsonPath)
        }.getOrNull()
        if (id.isNullOrBlank()) {
            android.util.Log.i("Lyrics", "自定义源 ${def.name}: idJsonPath「${def.idJsonPath}」没取到 id")
            return null
        }
        val lyricUrl = CustomLyricsSourceCodec.fillTemplate(def.lyricUrl, vars + ("id" to id))
        val lyricBody = http(lyricUrl, referer = null, headers = hdrs)
        if (lyricBody == null) {
            android.util.Log.i("Lyrics", "自定义源 ${def.name}: 歌词请求失败")
            return null
        }
        val text = runCatching {
            CustomLyricsSourceCodec.resolvePath(JsonParser.parseString(lyricBody), def.lyricJsonPath)
        }.getOrNull()
        if (text.isNullOrBlank()) {
            android.util.Log.i("Lyrics", "自定义源 ${def.name}: lyricJsonPath「${def.lyricJsonPath}」没取到歌词")
            return null
        }
        android.util.Log.i("Lyrics", "自定义源 ${def.name}: 取到 ${text.length} 字")
        return text
    }

    private fun enc(s: String) = URLEncoder.encode(s, "UTF-8")

    private fun pickLyric(o: JSONObject): String? {
        val synced = o.optString("syncedLyrics").takeIf { it.isNotBlank() && it != "null" }
        val plain = o.optString("plainLyrics").takeIf { it.isNotBlank() && it != "null" }
        return synced ?: plain
    }

    /**
     * LRCLIB 那几跳并行的线程池。守护线程 + 复用，避免每首歌都新建线程；
     * **不 shutdown**（object 与进程同生命周期）—— 被丢下的跳会一直跑到自己的
     * socket 超时为止，之后线程回池复用。线程上限由 cached pool 按需伸缩。
     */
    private val LRCLIB_POOL = java.util.concurrent.Executors.newCachedThreadPool { r ->
        Thread(r, "lyrics-lrclib").apply { isDaemon = true }
    }

    /**
     * 包一层 [Callable]，顺手清掉可能从池里**上一轮任务**继承下来的中断位。
     * （`cancel(true)` 打的中断位如果残留到下一个任务，[httpEx] 入口的取消检查点
     * 会把一个正常的请求误判成"已取消" ⇒ 本来能匹配到的歌变成没有歌词。）
     */
    private fun <T> lrclibBranch(body: () -> T): java.util.concurrent.Callable<T> =
        java.util.concurrent.Callable {
            Thread.interrupted()
            body()
        }

    private fun fetchLrclib(title: String, artist: String, album: String, durationSec: Long): String? {
        // Exact match endpoint first.
        val albumParam = if (album.isNotBlank() && album != "—") "&album_name=${enc(album)}" else ""
        val exactUrl = { t: String ->
            "https://lrclib.net/api/get?track_name=${enc(t)}&artist_name=${enc(artist)}" +
                albumParam + "&duration=$durationSec"
        }
        // 2026-10-26：精确接口按**原始串**匹配，本地曲名带 `AAA（feat. XXX）` / `AAA feat. XXX`
        // 而库里只记 `AAA` 时直接 0 条。剥掉出场歌手尾巴**再试一次同样的精确接口**——
        // 只试一次，且不改变后面搜索兜底的顺序与判据。
        val stripped = FeatNotation.strip(title)

        // ⚠️ 2026-10-28：这 4 跳**彼此独立**，原本却是一个等一个串行发 —— 只要某一跳挂住，
        // 整条链耗时就是 4 跳之和。真机实测（模拟器 emulator-5554）：
        //   matchOnline 10:13:09.924 → 网易云音乐 1487ms 命中(带轴) → LRCLIB 5954ms 才结束
        // 而 LRCLIB 这几跳本可以同时发。改并行后最坏耗时从"4 跳之和"降到"最慢那一跳"：
        //   改前 LRCLIB = 5954ms；改后连测 4 首 = 680 / 611 / 415 / 402ms
        //   （同一份日志里网易云是 657 / 592 / 405 / 392ms —— 现在两个源基本同时结束）
        //
        // ⚠️ 对 LRCLIB 的请求数**不再是"命中即停"**：串行版第一跳命中就只发 1 个请求，
        // 并行版 4 个都会发出去（拿到结果后 `cancel(true)` 只能尽力而为，且中断对阻塞
        // socket 读无效）。失败路径的请求数不变；命中路径会从 1 个变成 4 个。
        // 如果哪天要省这点请求量，可改成"先并行前两跳、都没命中再并行后两跳"的两段式
        // （最坏从 1 跳变 2 跳，仍在 1s 量级）。
        //
        // 取结果的**优先级仍按原顺序**（精确原串 → 精确去 feat → 搜索带 artist → 搜索不带），
        // 所以匹配语义与串行版完全一致，只是不再互相等待。
        val branches: List<java.util.concurrent.Callable<String?>> = listOf(
            lrclibBranch { http(exactUrl(title))?.let { pickLyric(JSONObject(it)) } },
            lrclibBranch {
                if (stripped == title) null
                else http(exactUrl(stripped))?.let { pickLyric(JSONObject(it)) }
            },
            lrclibBranch { searchLrclib(title, artist, durationSec, requireArtistMatch = false) },
            lrclibBranch { searchLrclib(title, artist, durationSec, requireArtistMatch = true, dropArtistFilter = true) },
        )
        val futures = branches.map { LRCLIB_POOL.submit(it) }
        return try {
            for (f in futures) {
                val hit = try {
                    f.get()
                } catch (e: java.util.concurrent.ExecutionException) {
                    // 真正被取消的那一跳要把取消原样往上抛（fetchBlocking 靠它结束本级联）；
                    // 其余异常按"这一跳没结果"处理，与串行版的 catch 语义一致。
                    (e.cause as? CancellationException)?.let { throw it }
                    null
                } catch (e: InterruptedException) {
                    Thread.currentThread().interrupt()
                    throw CancellationException("interrupted while awaiting lrclib branch")
                }
                if (hit != null) return hit
            }
            null
        } finally {
            // 要么已按优先级拿到结果，要么全部跳都没结果 —— 两种情况都不必再等剩下的。
            // 清不干净也没关系：那些跳受 socket 超时约束，最多多跑一跳的时间。
            futures.forEach { if (!it.isDone) it.cancel(true) }
        }
    }

    /**
     * LRCLIB 搜索 + 打分。
     * @param requireArtistMatch 结果侧歌手是否必须命中（本地归一后双向包含）。
     *   [dropArtistFilter]=true 时必开 —— 服务端不再帮我们过滤，必须本地把关，
     *   否则同名异曲会被选中。
     * @param dropArtistFilter 请求里**不带** artist_name。
     */
    private fun searchLrclib(
        title: String,
        artist: String,
        durationSec: Long,
        requireArtistMatch: Boolean,
        dropArtistFilter: Boolean = false,
    ): String? {
        val url = if (dropArtistFilter)
            "https://lrclib.net/api/search?track_name=${enc(title)}"
        else
            "https://lrclib.net/api/search?track_name=${enc(title)}&artist_name=${enc(artist)}"
        val body = http(url) ?: return null
        val arr = JSONArray(body)
        val artistKey = if (requireArtistMatch)
            com.shiyin.music.data.search.FuzzySearch.normalize(artist) else ""
        var best: String? = null
        var bestScore = Long.MAX_VALUE
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            val lyric = pickLyric(o) ?: continue
            if (requireArtistMatch && artistKey.isNotBlank()) {
                // FuzzySearch.normalize 做全角→半角 + 繁→简 + 去空格 + 小写
                val retArtist = com.shiyin.music.data.search.FuzzySearch
                    .normalize(o.optString("artistName"))
                val hit = retArtist.isNotBlank() &&
                    (retArtist.contains(artistKey) || artistKey.contains(retArtist))
                if (!hit) continue
            }
            val d = o.optLong("duration", -1)
            val diff = if (d >= 0 && durationSec > 0) abs(d - durationSec) else Long.MAX_VALUE / 2
            val syncedBonus = if (o.optString("syncedLyrics").isNotBlank() && o.optString("syncedLyrics") != "null") 0 else 1000
            val score = diff + syncedBonus
            if (diff <= DURATION_TOLERANCE_SEC && score < bestScore) {
                bestScore = score
                best = lyric
            }
        }
        if (best == null && arr.length() > 0) {
            // No duration-close hit: accept the top result only if we had no duration info.
            if (durationSec <= 0 && !requireArtistMatch) best = pickLyric(arr.getJSONObject(0))
        }
        return best
    }

    private fun fetchNetease(title: String, artist: String, durationSec: Long): String? {
        val q = enc("$title $artist".trim())
        android.util.Log.i("Lyrics", "netease 查询: title=$title artist=$artist dur=${durationSec}s")
        // v1.3.9: 网易云会**限流**(实测返回 {"msg":"操作频繁，请稍候再试","code":405}),
        // 也可能因网络抖动返回空数组。原实现把这两种情况都当成"没有这首歌"直接 return null
        // → 用户看到"无歌词",而歌其实在网易云有词(中文歌主要靠这个源,LRCLIB 覆盖不到)。
        // 现在:识别错误/空返回 → 退避重试(0.4s / 1.2s),仍失败才放弃。
        var songs: JSONArray? = null
        for (attempt in 0..2) {
            val body = http(
                "https://music.163.com/api/search/get/web?s=$q&type=1&limit=10&offset=0",
                referer = "https://music.163.com",
            )
            val root = body?.let { runCatching { JSONObject(it) }.getOrNull() }
            val arr = root?.optJSONObject("result")?.optJSONArray("songs")
            android.util.Log.i(
                "Lyrics",
                "netease 第${attempt + 1}次: bodyLen=${body?.length ?: -1} songs=${arr?.length() ?: -1} " +
                    "code=${root?.optInt("code", 0) ?: 0} msg=${root?.optString("msg")?.take(40) ?: "-"}",
            )
            if (arr != null && arr.length() > 0) { songs = arr; break }
            if (attempt < 2) Thread.sleep(if (attempt == 0) 400L else 1200L)
        }
        val songList = songs ?: run {
            android.util.Log.w("Lyrics", "netease 无候选(全部尝试失败)")
            return null
        }
        // v1.3.x 鉴权(实测反馈⑧:同名不同歌手的两首歌会互相污染候选,
        // 旧实现只按时长差挑 bestId——同名不同歌手的版本时长恰好更接近时就配错)。
        // v1.3.9:候选构造与选择抽成 internal 纯函数,单测用**真实抓包数据**覆盖
        // (见 LyricsMatchTest)——此前这段逻辑只能靠线上复现,回归一次修一次。
        val cands = (0 until songList.length()).mapNotNull { i ->
            val s = songList.getJSONObject(i)
            val names = (s.optJSONArray("artists") ?: return@mapNotNull null).let { arr ->
                (0 until arr.length()).mapNotNull { k ->
                    arr.getJSONObject(k).optString("name").takeIf { it.isNotBlank() }
                }
            }
            val retTitle = s.optString("name").takeIf { it.isNotBlank() } ?: return@mapNotNull null
            candidateOf(
                id = s.optLong("id", -1), retNames = names, retTitle = retTitle,
                retDurSec = s.optLong("duration", -1) / 1000,
                artist = artist, title = title, durationSec = durationSec,
            )
        }
        val picked = selectNeteaseCandidate(cands, artist, durationSec) ?: run {
            android.util.Log.w(
                "Lyrics",
                "netease 候选全被拒: ${cands.joinToString("; ") { "id=${it.id} ah=${it.artistHit} th=${it.titleHit} ex=${it.exactTitleHit} sim=${it.artistSimilar} diff=${it.diff}" }}",
            )
            return null
        }
        android.util.Log.i("Lyrics", "netease 选中 id=${picked.id} diff=${picked.diff}")
        // v1.3.x yrc:部分新歌歌词只有逐字格式(yrc 字段),lrc 为空串——
        // 客户端展示的滚动歌词来自 yrc,只读 lrc 会把"明明有歌词"误报为无结果
        // (实测:个别曲目 lv=1 时 lrc 为空串且无 yrc 字段)。yv=1/yrv=1 请求 yrc,
        // lrc 空时解析 yrc 转标准 LRC。
        // v1.3.9: lv 参数改 -1。PC 端差分测试锁定:同一首歌、同样参数,仅 lv 不同——
        // lv=1 时 lrc="" 且无 yrc 字段(实测《开波》id=2130715020,以及《虎头奔》),
        // lv=-1 时完整歌词;UA 换 Mozilla/5.0 不影响(排除 UA 嫌疑)。
        // 即部分歌曲 lv=1 连 yrc 兜底都拿不到,这类歌此前彻底漏报"无歌词"。
        val lyricBody = http(
            "https://music.163.com/api/song/lyric?id=${picked.id}&lv=-1&kv=-1&tv=-1&yv=1&yrv=1",
            referer = "https://music.163.com",
        ) ?: return null
        val obj = JSONObject(lyricBody)
        val lrc = obj.optJSONObject("lrc")?.optString("lyric")?.takeIf { it.isNotBlank() }
        android.util.Log.i("Lyrics", "netease 歌词接口: lrc=${lrc?.length ?: 0}字 有无yrc=${obj.optJSONObject("yrc")?.optString("lyric")?.isNotBlank() == true}")
        if (lrc != null) return lrc
        val yrc = obj.optJSONObject("yrc")?.optString("lyric")?.takeIf { it.isNotBlank() } ?: return null
        return yrcToLrc(yrc) ?: return null
    }

    /**
     * v1.3.10 需求 A30:LrcShare(api.lrcshare.com)。2026-10-24 站方改版后是**四步**
     * (规则与理由见 [LrcShareApi] 的类注释):
     *  ⓪ **Key 未配置 ⇒ 直接返回,一个请求都不发**。Key 由使用者自己申请(站方明确禁止
     *     硬编码进公开仓库),没配就当这个源不存在(见 [activeSources])。
     *  ① GET /v1/catalog:全库可搜索文本(负向过滤用)+ session_token(24h),缓存 24h;
     *  ② 本地负向过滤:目录里连一个匹配键都找不到 ⇒ 搜索必然 0 结果,跳过不发请求;
     *  ③ GET /v1/search?type=song&title=…&artist=…(结构化,不把 title+artist 拼成 keyword)
     *     → 候选按 title/artist/album 归一化打分,阈值拦"同名异曲"(不盲目取第一条);
     *  ④ GET /v1/lyric/{id}?lyric_format=line → LRC → [LrcShareAttribution.clean] 去署名。
     *
     * 会话过期(419)自动重拉目录重试**一次**;被限流(429)**本次放弃、不退避重试**(站方要求)。
     * 其余失败(网络/无候选/无歌词)一律 null:丢给下一个源,不把异常或半截结果透出去。
     */
    private fun fetchLrcShare(title: String, artist: String, album: String, durationSec: Long): String? {
        if (!LrcShareApi.hasKey()) {
            android.util.Log.i("Lyrics", "lrcshare 跳过:未配置 API Key")
            return null
        }
        // ① 目录(Catalog-First)。拿不到目录就没有会话令牌,搜索也用不了 ⇒ 本次放弃。
        if (!LrcShareApi.sessionValid(System.currentTimeMillis()) &&
            !refreshLrcShareCatalog(System.currentTimeMillis())
        ) return null
        // ② 负向过滤。只用来**省请求**:目录拿不到/过期时 [LrcShareApi.catalogMayContain] 一律放行。
        if (!LrcShareApi.catalogMayContain(title, artist, System.currentTimeMillis())) {
            android.util.Log.i("Lyrics", "lrcshare 跳过:目录里没有「$title / $artist」")
            return null
        }
        // ③ 结构化搜索：**先整串查（原行为），0 条才退主歌手重查一次**（见 lrcShareArtistVariants）
        val items = firstNonEmptyQuery(lrcShareArtistVariants(artist)) { artistParam ->
            val q = buildString {
                append("${LrcShareApi.HOST}/v1/search?type=song")
                append("&title=${enc(title)}")
                // LrcShare 支持重复 artist 参数(AND)。只按明确的合作分隔符拆——
                // 不拆 "/":AC/DC 这类乐队名不能误拆(规格 V)。
                for (a in artistParam.split(Regex("""\s*[,,&、]\s*""")).map { it.trim() }.filter { it.isNotBlank() }
                    .ifEmpty { listOf(artistParam.trim()) }
                ) append("&artist=${enc(a)}")
            }
            val (searchCode, searchBody) = lrcShareGetWithSessionRetry(q)
            when {
                // 限流 ⇒ **硬失败**：立刻收手，**不退查**（退查只会把请求量放大一倍）
                searchCode == 429 -> {
                    android.util.Log.i("Lyrics", "lrcshare 被限流(429):本次放弃,不退避重试、也不退查")
                    null
                }
                searchBody == null -> {
                    android.util.Log.i("Lyrics", "lrcshare 搜索失败: HTTP $searchCode")
                    null
                }
                else -> runCatching { JSONObject(searchBody).optJSONObject("data")?.optJSONArray("items") }
                    .getOrNull()?.let { arr -> (0 until arr.length()).mapNotNull { arr.optJSONObject(it) } }
            }
        }
        android.util.Log.i("Lyrics", "lrcshare 搜索: 候选 ${items?.size ?: 0}")
        // 空结果是**正常业务结果**(小众人工曲库,命中本就是概率事件)——静默掉给下一个源
        if (items.isNullOrEmpty()) return null
        val picked = pickLrcShareCandidate(items, title, artist, album) ?: return null
        val id = picked.optString("id").takeIf { it.isNotBlank() } ?: return null
        android.util.Log.i("Lyrics", "lrcshare 选中 id=$id")
        // ④ 取歌词
        val (lyricCode, lyricBody) =
            lrcShareGetWithSessionRetry("${LrcShareApi.HOST}/v1/lyric/$id?lyric_format=line")
        if (lyricBody == null) {
            android.util.Log.i("Lyrics", "lrcshare 歌词接口失败: HTTP $lyricCode")
            return null
        }
        val lrc = runCatching { JSONObject(lyricBody).optJSONObject("data")?.optString("lrc") }
            .getOrNull()?.takeIf { it.isNotBlank() } ?: return null
        android.util.Log.i("Lyrics", "lrcshare 歌词接口: ${lrc.length}字")
        return LrcShareAttribution.clean(lrc, title, artist).takeIf { it.isNotBlank() }
    }

    /** 拉一次目录(带 Key):全库文本 + session_token。失败 = 本次取词放弃。 */
    private fun refreshLrcShareCatalog(nowMs: Long): Boolean {
        val (code, body) = lrcShareGet("${LrcShareApi.HOST}/v1/catalog", nowMs)
        if (body == null) {
            android.util.Log.i("Lyrics", "lrcshare 目录拉取失败: HTTP $code")
            return false
        }
        val parsed = LrcShareApi.parseCatalog(body) ?: run {
            android.util.Log.i("Lyrics", "lrcshare 目录响应里没有 text/session_token")
            return false
        }
        LrcShareApi.putCatalog(parsed.first, parsed.second, nowMs)
        android.util.Log.i("Lyrics", "lrcshare 目录就绪: 文本 ${parsed.first.length} 字")
        return true
    }

    /**
     * 带 Key(+会话)的 LrcShare GET,并遵守站方要求的请求间隔。
     * @return (HTTP 码, 正文);网络异常 = `(0, null)`
     */
    private fun lrcShareGet(url: String, nowMs: Long): Pair<Int, String?> {
        val wait = LrcShareApi.throttleWaitMs(nowMs)
        if (wait > 0) runCatching { Thread.sleep(wait) }
        val headers = ArrayList<Pair<String, String>>(2)
        headers += "X-API-Key" to LrcShareApi.apiKey
        LrcShareApi.sessionTokenOrNull()?.let { headers += "X-LrcShare-Session" to it }
        LrcShareApi.markRequest(System.currentTimeMillis())
        return httpEx(url, headers)
    }

    /** 会话过期(419)⇒ 重拉一次目录再来。**只重试一次**,不连环撞站方。 */
    private fun lrcShareGetWithSessionRetry(url: String): Pair<Int, String?> {
        val first = lrcShareGet(url, System.currentTimeMillis())
        if (first.first != 419) return first
        android.util.Log.i("Lyrics", "lrcshare 会话过期(419) ⇒ 重拉目录后重试一次")
        LrcShareApi.invalidateSession()
        if (!refreshLrcShareCatalog(System.currentTimeMillis())) return first
        return lrcShareGet(url, System.currentTimeMillis())
    }

    /**
     * LrcShare 搜索的**歌手查询候选**（纯逻辑，单测直接打这里）：
     * ① 原行为：整串（请求侧再按 `,,&、` 拆成多个 AND 参数）；
     * ② 退查：**只用主歌手** —— 剥掉出场歌手尾巴（`AAA feat. XXX` → `AAA`），
     *    再取第一个合作分隔符之前的部分（`AAA, XXX` → `AAA`）。刻意不拆 `/`（AC/DC）。
     * 两者相同则只留一个 ⇒ 不会产生第二次请求。
     *
     * 第 ② 个什么时候用：见 [firstNonEmptyQuery] —— 整串查 **0 条**才退查。
     * 起因：站方库常不记 featuring，本地带 `feat.` 时整串查直接 0 条。
     */
    internal fun lrcShareArtistVariants(artist: String): List<String> {
        val full = artist.trim()
        val main = FeatNotation.strip(full).split(Regex("""\s*[,,&、]\s*"""))
            .firstOrNull()?.trim().orEmpty()
        return listOfNotNull(
            full.takeIf { it.isNotBlank() },
            main.takeIf { it.isNotBlank() && it != full },
        ).distinct()
    }

    /**
     * 从"已到达的源结果"里按**源顺序**（= 优先级）取第一个。
     *
     * 2026-10-27（J1）：并发拉取后"谁先返回谁先进表"，**到达顺序与优先级无关**，
     * 所以必须拿 [order] 重新排一遍再取 —— 否则会退化成"最快的源赢"，与
     * "源顺序 = 优先级"的语义相反。空表返回 null（调用方据此判"全都没结果"）。
     */
    internal fun pickBySourceOrder(order: List<String>, arrived: Map<String, String>): Pair<String, String>? =
        order.firstOrNull { arrived.containsKey(it) }?.let { it to arrived.getValue(it) }

    /**
     * 依次试每个查询串，**返回第一个非空结果**。查询函数由调用方注入 ⇒ 单测里换成假实现
     * 就能覆盖全部分支（不引入新的 mock server 依赖）。
     *
     * 三条语义都要紧：
     *  · 命中即返回 ⇒ **不退查**（不多发请求，站方有 WAF：100 次/10 秒封 IP）；
     *  · 0 条 ⇒ 试下一个（**最多一次**退查，不无限重试）；
     *  · `query` 返回 **null = 硬失败**（限流 429 / 网络错）⇒ 返回 null **立即收手**，
     *    **不**退查 —— 限流时退查会把请求量放大一倍，正是要避免的。
     */
    internal fun <T> firstNonEmptyQuery(
        variants: List<String>,
        query: (String) -> List<T>?,
    ): List<T>? {
        for (v in variants) {
            val r = query(v) ?: return null
            if (r.isNotEmpty()) return r
        }
        return null
    }

    /**
     * LrcShare 候选挑选：逐条打分（[scoreLrcShareCandidate]），取最高分，
     * **够不到阈值 70 就判无**（不盲目取第一条，规格 VI）——阈值 = 标题命中 + 歌手命中。
     *
     * 入参用 `List<JSONObject>` 而不是 `JSONArray`：打分本身已抽成不碰 JSON 的纯函数，
     * 这里只做"取字段"的搬运，顺带让抽出来的部分能在 JVM 单测里跑
     * （`org.json` 在单测里是空壳）。
     */
    private fun pickLrcShareCandidate(items: List<JSONObject>, title: String, artist: String, album: String): JSONObject? {
        var best: JSONObject? = null
        var bestScore = -1
        for (it in items) {
            val rn = it.optJSONArray("artists")?.let { arr ->
                (0 until arr.length())
                    .mapNotNull { k -> arr.optJSONObject(k)?.optString("name") }
                    .joinToString(" ")
            } ?: ""
            val score = scoreLrcShareCandidate(
                remoteTitle = it.optString("title"),
                remoteArtists = rn,
                remoteAlbum = it.optJSONObject("album")?.optString("name").orEmpty(),
                title = title,
                artist = artist,
                album = album,
            ) ?: continue          // 标题不沾 ⇒ 淘汰
            if (score > bestScore) { bestScore = score; best = it }
        }
        return best?.takeIf { bestScore >= 70 }
    }

    /**
     * LrcShare 候选的**纯打分**（不碰 JSON，可直接单测）。
     *
     * 分档（阈值 70 = 标题命中 + 歌手命中，缺一不可）：
     *  · 标题：归一后**完全相等 +50**；互相包含 **+40**；都不沾 → 返回 null **淘汰**；
     *  · 歌手：拆成集合比对 —— 集合相等 **+40**；**有交集 +30**（主歌手命中即算）；
     *    词级互相包含 **+30**（保底，等价于旧"双向包含"但作用在拆分后的词上）；全不中 +0；
     *  · 专辑：一致 +15（加分项，很多冷门曲没有专辑名）。
     *
     * 为什么歌手改成集合：远端常把合作者拆成独立记录 `["AAA","XXX"]`，本地 tag 常是
     * 一整串 `"AAA feat. XXX"`。旧的**整串双向包含**在这种形状下两边互不包含 ⇒ 只有标题分
     * 50，够不到阈值 70 ⇒ **正确歌词被判无**。拆成集合取交集就没有这个问题，且"主歌手命中
     * 即 ≥30"正是我们要的语义。
     */
    internal fun scoreLrcShareCandidate(
        remoteTitle: String,
        remoteArtists: String,
        remoteAlbum: String,
        title: String,
        artist: String,
        album: String,
    ): Int? {
        val tN = normText(title)
        val rt = normText(remoteTitle)
        if (rt.isBlank() || tN.isBlank()) return null
        var score = when {
            rt == tN -> 50
            rt.contains(tN) || tN.contains(rt) -> 40
            else -> return null
        }
        val aTokens = artistTokens(artist)
        val rTokens = artistTokens(remoteArtists)
        score += when {
            rTokens.isEmpty() -> 0
            rTokens == aTokens -> 40
            aTokens.any { it in rTokens } -> 30
            aTokens.any { a -> rTokens.any { r -> r.contains(a) || a.contains(r) } } -> 30
            else -> 0
        }
        val alN = normText(album)
        val al = normText(remoteAlbum)
        if (alN.isNotBlank() && al.isNotBlank() && (al == alN || al.contains(alN) || alN.contains(al))) {
            score += 15
        }
        return score
    }

    /**
     * v1.3.9: 网易云候选——构造与选择抽成 internal 纯函数,便于用**真实抓包数据**单测
     * (这段逻辑此前只能靠线上复现,修一次回归一次)。
     *
     * @param diff 时长差(未知时长时为 MAX_VALUE/2,不参与"贴近"判定)
     * @param artistHit 歌手名命中(去标点后双向包含,任一返回歌手名成立即可)
     * @param titleHit 歌名弱命中(取前 6 字双向包含)
     * @param exactTitleHit 歌名归一后**完全相等**
     * @param artistSimilar 与任一返回歌手名有 ≥3 字符公共前缀(受控兜底的安全闸)
     */
    internal data class LyricCandidate(
        val id: Long,
        val diff: Long,
        val artistHit: Boolean,
        val titleHit: Boolean,
        val exactTitleHit: Boolean,
        val artistSimilar: Boolean,
    )

    /** 用一条搜索结果的字段构造候选。 */
    internal fun candidateOf(
        id: Long,
        retNames: List<String>,
        retTitle: String,
        retDurSec: Long,
        artist: String,
        title: String,
        durationSec: Long,
    ): LyricCandidate {
        val artistNorm = normText(artist)
        val artistKey = normArtist(artist)
        val retNameNorm = retNames.joinToString(" ") { normText(it) }
        // v1.3.9: 歌手比较**去标点**后再双向包含——原实现保留 '/'、'-' 等符号,
        // 「PlayerJ/步步高先生」这类多歌手串与返回的「Player J / 步步高先生」
        // 拼串对不上;更致命的变体是「play J」vs「Player J」:归一化后
        // playj / playerj 双向都不包含 → 歌手闸门拒光候选 → 明明有歌词却报无。
        val artistHit = (artistKey.isNotBlank() && retNames.any { n ->
            val k = normArtist(n)
            k.isNotBlank() && (k.contains(artistKey) || artistKey.contains(k))
        }) || (artistNorm.isNotBlank() &&
            (retNameNorm.contains(artistNorm) || artistNorm.contains(retNameNorm)))
        val retTitleNorm = normText(retTitle)
        val titleNorm = normText(title)
        val diff = if (durationSec > 0 && retDurSec > 0) abs(retDurSec - durationSec) else Long.MAX_VALUE / 2
        return LyricCandidate(
            id = id,
            diff = diff,
            artistHit = artistHit,
            titleHit = retTitleNorm.contains(titleNorm.take(6)) || titleNorm.contains(retTitleNorm.take(6)),
            exactTitleHit = retTitleNorm == titleNorm,
            artistSimilar = artistKey.isNotBlank() && retNames.any { n ->
                commonPrefixLen(normArtist(n), artistKey) >= 3
            },
        )
    }

    /**
     * 选出最终候选(含时长闸门)。优先级:
     *  1. 歌手+歌名都命中 → 取时长最接近;
     *  2. 仅歌手命中 → 时长最接近;
     *  3. 本地**无歌手信息**时 → 仅歌名命中 → 时长最接近(兜底,不能空手);
     *  4. **受控兜底**(v1.3.9 新增):歌手名是变体写法(play J / Player J、aka 名、
     *     中英文名混用)时前三档全落空 → 归一化歌名**完全相等**、时长差 ≤5s、
     *     且与返回歌手名有公共前缀的候选**有且仅有一个**时接受。
     *     唯一性 + 公共前缀共同挡住"同名不同歌"(两位歌手各有一首同名歌)。
     * 最后:本地有时长且选中候选时长差 >10s → 拒绝(live/混音版风险)。
     */
    internal fun selectNeteaseCandidate(
        cands: List<LyricCandidate>,
        artist: String,
        durationSec: Long,
    ): LyricCandidate? {
        val artistNorm = normText(artist)
        val picked = cands.filter { it.artistHit && it.titleHit }.minByOrNull { it.diff }
            ?: cands.filter { it.artistHit }.minByOrNull { it.diff }
            ?: if (artistNorm.isBlank()) cands.filter { it.titleHit }.minByOrNull { it.diff } else null
            ?: cands.filter { it.exactTitleHit && it.diff <= 5 && it.artistSimilar }.let { exact ->
                if (exact.size == 1) exact.first() else null
            }
        if (picked == null || picked.id < 0) return null
        if (durationSec > 0 && picked.diff > 10 && picked.diff != Long.MAX_VALUE / 2) return null
        return picked
    }

    /**
     * 归一化:剥括号补充说明(「晴天 (Live)」→「晴天」),再交给 FuzzySearch.normalize
     * 做**全角→半角 + 繁体→简体 + 去空格 + 小写**。
     *
     * ⚠️ 必须复用 FuzzySearch 而不是自己 lowercase():歌手/歌名里繁简/全半角差异
     * 「Jay Chou vs 周杰倫」这类差异只靠小写消不掉,而匹配的 artistHit 是硬闸门——
     * 归一旦对不上,整首歌词就永远搜不到(实测回归)。
     * 正则提成 object 级常量:原实现每次调用都 Pattern.compile 两遍,
     * 20 条候选 × 多个字段 ≈ 每搜一次 200+ 次编译。
     */
    /**
     * 归一化。internal：歌词匹配的单测直接打这里（行为不因可见性改变）。
     *
     * 顺序：**先剥括号**（`AAA（feat. X）` 整段没了）→ **再剥无括号的 feat. 尾巴**
     * （`AAA feat. X`）→ 最后走共享 normalize。两处都走 [FeatNotation] 这一个实现，
     * 不再各写一套正则。
     */
    internal fun normText(s: String): String =
        com.shiyin.music.data.search.FuzzySearch.normalize(
            FeatNotation.strip(BRACKET_SUFFIX.replace(s, "")),
        )

    /**
     * v1.3.9: 歌手名的**去标点**归一——在 [normText] 基础上再剥掉所有非字母数字字符
     * (保留 CJK,`isLetterOrDigit` 对中文为 true)。
     * 动机:多歌手串与变体写法里,分隔符差异(「PlayerJ/步步高先生」vs「Player J, 步步高先生」)
     * 会让双向包含判定失败 → 歌手闸门拒光候选 → 有歌词却报无。
     */
    internal fun normArtist(s: String): String =
        normText(s).filter { it.isLetterOrDigit() }

    /** 多歌手串的分隔符：`/ , & ; 、` 与 `feat./ft./featuring`（出场歌手不是主歌手）。 */
    private val ARTIST_SEP = Regex(
        """\s*[/,，、;&＆]\s*|\s+(?:feat|featuring|ft)[.．]?\s+""",
        RegexOption.IGNORE_CASE,
    )

    /**
     * 歌手串 → **归一化后的名字集合**（拆分再归一，顺序无关）。
     *
     * 为什么要拆：远端常把合作者拆成独立记录（`["AAA","XXX"]`），本地 tag 常写成
     * 一整串（`"AAA feat. XXX"`）。整串双向包含在这种形状下必定失败 ⇒ 改用集合比对
     * （见 [scoreLrcShareCandidate]）。主歌手 = 集合里的第一个（[artist] 拆分的首项）。
     */
    internal fun artistTokens(raw: String): Set<String> =
        raw.split(ARTIST_SEP).map { normArtist(it) }.filter { it.isNotBlank() }.toSet()

    /** 两串的公共前缀长度(受控兜底的"歌手相似"判据)。 */
    private fun commonPrefixLen(a: String, b: String): Int {
        val n = minOf(a.length, b.length)
        var i = 0
        while (i < n && a[i] == b[i]) i++
        return i
    }

    /**
     * v1.3.x: 网易云逐字歌词(yrc)转标准 LRC。
     * yrc 行格式: [行起始ms,行持续ms](字起始ms,字持续ms,0)字(字起始ms,字持续ms,0)字…
     * 行头 [start,dur] 是行时间轴,后续每个 (start,dur,0) 后跟该字文本(可含空格)。
     * 转换: 取行起始 ms 作为 LRC 时间戳,把行内所有 (…) 标记剥掉、字文本顺序拼接。
     */
    private fun yrcToLrc(yrc: String): String? {
        val out = StringBuilder()
        val lineTag = Regex("""^\[(\d+),(\d+)\]""")
        val wordTag = Regex("""\((\d+),(\d+),\d+\)""")
        var anyLine = false
        for (line in yrc.lines()) {
            val trimmed = line.trim()
            if (trimmed.isEmpty()) continue
            val m = lineTag.find(trimmed) ?: continue
            val startMs = m.groupValues[1].toLong()
            // 剥行头后按 (start,dur,0) 标记切分,标记间的文本就是字内容
            val rest = trimmed.substring(m.range.last + 1)
            val text = wordTag.replace(rest, "").trim()
            if (text.isEmpty()) continue
            val min = startMs / 60_000
            val sec = (startMs % 60_000) / 1000
            val cs = (startMs % 1000) / 10
            out.append('[').append(min).append(':')
                .append(if (sec < 10) "0$sec" else "$sec").append('.')
                .append(if (cs < 10) "0$cs" else "$cs").append(']').append(text).append('\n')
            anyLine = true
        }
        return if (anyLine) out.toString() else null
    }
}
