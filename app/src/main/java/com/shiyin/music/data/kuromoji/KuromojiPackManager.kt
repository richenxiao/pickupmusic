package com.shiyin.music.data.kuromoji

import android.content.Context
import com.shiyin.music.data.pack.FetchResult
import com.shiyin.music.data.pack.FetchSpec
import com.shiyin.music.data.pack.PackFetcher
import com.shiyin.music.data.pack.PackFiles
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipFile

/** Kuromoji IPADIC 外置词典的配置与安装清单（版本/大小/哈希的唯一来源）。 */
object KuromojiPack {
    const val VERSION = "0.9.0"

    /**
     * 官方 Maven Central 的 kuromoji-ipadic-0.9.0.jar；下载包 13,343,016 B。
     * sha256 是对该 artifact 的完整校验（安装前必须先过这一关）。
     */
    const val DOWNLOAD_BYTES = 13_343_016L
    const val DOWNLOAD_SHA256 =
        "24909fd751c0b439f7af5131b080eb65bc85062f0c4977ca4a71c76abe74e0b6"

    /** 8 个 .bin 解压后的总字节数（页面“实际安装占用”用它）。 */
    const val INSTALLED_BYTES = 33_426_790L

    val urls: List<String> = listOf(
        "https://repo1.maven.org/maven2/com/atilika/kuromoji/kuromoji-ipadic/0.9.0/kuromoji-ipadic-0.9.0.jar",
        "https://repo.maven.apache.org/maven2/com/atilika/kuromoji/kuromoji-ipadic/0.9.0/kuromoji-ipadic-0.9.0.jar",
    )

    data class Entry(val bytes: Long, val sha256: String, val name: String)

    /** 安装目录里的 8 个文件；name 是落盘文件名，也是上游 resolver 请求的 basename。 */
    val DICTIONARY_FILES: List<Entry> = listOf(
        Entry(398_718L, "01c110da81135a32205da569b0378cab327b804c82341651bc55bd54b9d13370", "characterDefinitions.bin"),
        Entry(3_463_720L, "e5901a20a644adb0b1cc6b19029af47492aa51e8221547dbf3b500ce86206929", "connectionCosts.bin"),
        Entry(5_649_577L, "80d1c8ce6000d261351f4798e9bd38bc207b3c3c2a59b6caee63b42629dcb26c", "doubleArrayTrie.bin"),
        Entry(9_411_048L, "b5bd52a59ebe3901a06ae149637ac57c8f31af79e3f6458b6eeb77d163266464", "tokenInfoDictionary.bin"),
        Entry(8_987_055L, "48fd13fc57f7071cf3a5b7544475e4dc293993666e35129827cc1abcc18c6ac0", "tokenInfoFeaturesMap.bin"),
        Entry(2_734L, "4a84a0c91ef03dd8f4484318ed5230e0b56baa087460a4dfa27c202ffadd2478", "tokenInfoPartOfSpeechMap.bin"),
        Entry(5_511_352L, "626185aa6d0aba1760ea23d40a818b48bcefe3250f89823da3bf87aa33d4063d", "tokenInfoTargetMap.bin"),
        Entry(2_586L, "ab1cc944ebc5d38a2e1558c7c09a1b3277f27f3613465c14c49115870d127987", "unknownDictionary.bin"),
    )

    fun humanBytes(bytes: Long): String =
        "%.1f MB".format(bytes / 1_000_000.0)
}

/**
 * Kuromoji 词典包的唯一状态写者。
 *
 * 状态：Absent / Downloading / Verifying / Installed / Failed / Damaged / Deleting。
 * 安装目录 [installDir] 只有在 8 个文件全部按大小+sha256 校验通过后才对业务可见；
 * 下载/删除互斥；进程被杀后靠 SharedPreferences 里的 intent + 磁盘对账恢复。
 */
class KuromojiPackManager(context: Context) {

    enum class State { Absent, Downloading, Verifying, Installed, Failed, Damaged, Deleting }

    data class Snapshot(
        val state: State = State.Absent,
        val installedBytes: Long = 0L,
        val progress: Float = 0f,
        val phase: String = "",
        val error: String? = null,
        /** 上次失败的是删除（UI 提供“重试删除”而不是“重试下载”）。 */
        val deleteFailed: Boolean = false,
    )

    private val app = context.applicationContext
    private val installDir = File(app.filesDir, "kuromoji-ipadic")
    private val stagingDir = File(app.filesDir, "kuromoji-ipadic.staging")
    private val downloadDir = File(app.filesDir, "pack-downloads/kuromoji")
    private val prefs = app.getSharedPreferences("kuromoji_pack", Context.MODE_PRIVATE)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val opLock = Mutex()
    private var job: Job? = null

    /** 下载开始前的状态；取消时立即恢复（IO 读阻塞最多要等读超时才抛取消）。 */
    @Volatile private var prevSnapshot: Snapshot? = null

    /**
     * 文件变动代数：startDownload/delete 递增；启动校验的结果只认同代，
     * 避免"校验在飞、用户已开始重新下载"时旧校验覆盖新状态。
     */
    @Volatile private var opGen = 0L

    /**
     * 持久化排障日志（release 包非 debuggable，logcat 取不到）：
     * 追加写到外部私有目录，用户可在 文件管理 Android/data/.../files/pack_logs/ 里读到。
     * 只记状态迁移与关键事件，不含任何内容数据；超 64KB 截掉旧半段。
     */
    private val logFile: File? =
        app.getExternalFilesDir("pack_logs")?.let { File(it, "kuromoji_pack.log") }

    private fun packLog(msg: String) {
        val f = logFile ?: return
        scope.launch {
            runCatching {
                f.parentFile?.mkdirs()
                if (f.isFile && f.length() > 64 * 1024) {
                    val tail = f.readText().takeLast(32 * 1024)
                    f.writeText(tail)
                }
                val ts = SimpleDateFormat("MM-dd HH:mm:ss.SSS", Locale.US).format(Date())
                f.appendText("$ts $msg\n")
            }
        }
    }

    private val _state = MutableStateFlow(Snapshot())
    val state: StateFlow<Snapshot> = _state.asStateFlow()

    private val engine = KuromojiPackEngine(installDir, { isUsable() }) { onLoadFailed() }
    val packEngine: KuromojiPackEngine get() = engine

    init {
        KuromojiEngineProvider.engine = engine
        reconcile()
    }

    fun startDownload() {
        val cur = _state.value.state
        if (cur == State.Downloading || cur == State.Verifying || cur == State.Deleting) return
        if (!opLock.tryLock()) return
        opGen++
        packLog("startDownload gen=$opGen")
        val prev = _state.value
        prevSnapshot = prev
        job = scope.launch {
            try {
                setState(State.Downloading, null)
                val spec = FetchSpec(
                    id = "kuromoji-ipadic-${KuromojiPack.VERSION}",
                    urls = KuromojiPack.urls,
                    expectedBytes = KuromojiPack.DOWNLOAD_BYTES,
                    expectedSha256 = KuromojiPack.DOWNLOAD_SHA256,
                )
                val fetcher = PackFetcher(downloadDir)
                val result = fetcher.fetch(
                    spec,
                    onProgress = { got, total, host ->
                        _state.value = _state.value.copy(
                            progress = if (total > 0) (got.toDouble() / total).toFloat().coerceIn(0f, 1f) else 0f,
                            phase = if (host.isBlank()) "下载中" else "下载中 · $host",
                        )
                    },
                    onPhase = { phase, host ->
                        _state.value = _state.value.copy(phase = if (host.isBlank()) phase else "$phase · $host")
                    },
                )
                when (result) {
                    is FetchResult.Err -> setState(State.Failed, result.message)
                    is FetchResult.Ok -> {
                        setState(State.Verifying)
                        val ok = installFromJar(result.file)
                        PackFiles.deleteQuietly(result.file)
                        if (ok) {
                            setState(State.Installed)
                        } else {
                            setState(State.Damaged, "安装校验失败，请重新下载")
                        }
                    }
                }
            } catch (c: CancellationException) {
                setState(prev.state, prev.error, prev.deleteFailed)
                throw c
            } catch (t: Throwable) {
                setState(State.Failed, t.message ?: "下载失败")
            } finally {
                prevSnapshot = null
                opLock.unlock()
            }
        }
    }

    fun cancelDownload() {
        val j = job ?: return
        // 先把 UI 状态恢复，再取消协程：阻塞中的 read 可能还要等超时才退出。
        prevSnapshot?.let { setState(it.state, it.error, it.deleteFailed) }
        j.cancel()
    }

    fun retry() = startDownload()

    fun delete() {
        if (_state.value.state == State.Deleting) return
        opGen++
        packLog("delete() called gen=$opGen from=${_state.value.state}")
        scope.launch {
            job?.cancelAndJoin()
            if (!opLock.tryLock()) opLock.lock()
            try {
                setState(State.Deleting)
                engine.blockNewRequests()
                val idle = engine.awaitIdle(5_000)
                if (!idle) {
                    engine.allowRequests()
                    setState(State.Failed, "识别任务未结束，删除已取消", deleteFailed = true)
                    return@launch
                }
                engine.release()
                val removed = PackFiles.deleteQuietly(installDir) &&
                    PackFiles.deleteQuietly(stagingDir) &&
                    PackFiles.deleteQuietly(downloadDir)
                if (!removed) {
                    engine.allowRequests()
                    setState(State.Failed, "删除失败，请重试", deleteFailed = true)
                    return@launch
                }
                engine.allowRequests()
                setState(State.Absent)
            } catch (c: CancellationException) {
                throw c
            } catch (t: Throwable) {
                engine.allowRequests()
                setState(State.Failed, t.message ?: "删除失败，请重试", deleteFailed = true)
            } finally {
                opLock.unlock()
            }
        }
    }

    /** 当前是否允许业务加载（只有 Installed 且文件在场）。 */
    fun isUsable(): Boolean =
        _state.value.state == State.Installed && installDir.isDirectory

    private fun reconcile() {
        val saved = runCatching {
            State.valueOf(prefs.getString("state", "") ?: "")
        }.getOrNull()
        val savedError = prefs.getString("error", null)
        val savedDeleteFailed = prefs.getBoolean("delete_failed", false)
        packLog(
            "reconcile saved=$saved dir=${installDir.isDirectory} " +
                "dirBytes=${PackFiles.dirBytes(installDir)} files=${installDir.list()?.size ?: -1}",
        )
        when (saved) {
            State.Downloading -> setState(State.Failed, "上次下载未完成，可重试")
            State.Verifying -> if (installDir.isDirectory) verifyInstalled() else setState(
                State.Failed, "上次校验未完成，可重试",
            )
            State.Deleting -> delete()
            State.Installed -> if (installDir.isDirectory) verifyInstalled() else setState(State.Absent)
            State.Damaged -> setState(State.Damaged, savedError ?: "词典文件损坏")
            State.Failed -> setState(State.Failed, savedError, deleteFailed = savedDeleteFailed)
            else -> if (installDir.isDirectory) verifyInstalled() else setState(State.Absent)
        }
    }

    private fun verifyInstalled() {
        setState(State.Verifying)
        val gen = opGen
        scope.launch {
            // 启动校验与首屏 IO/解码并发，读失败可能是暂时抖动：
            // IoError 一律隔 1s 复核一次，两次都读不上才视为不可用；哈希不符一次即损坏。
            var vr = verifyFiles()
            if (vr == VerifyResult.IoError) {
                packLog("verify io-error, retry in 1s gen=$gen")
                delay(1_000)
                vr = verifyFiles()
            }
            if (gen != opGen) {
                packLog("verify result discarded (gen $gen stale, now $opGen): $vr")
                return@launch
            }
            packLog("verify result=$vr")
            when (vr) {
                VerifyResult.Ok -> setState(State.Installed)
                VerifyResult.Corrupt -> setState(State.Damaged, "词典文件损坏，请重新下载")
                VerifyResult.IoError -> setState(State.Damaged, "词典文件读取失败，请重新下载")
            }
        }
    }

    private enum class VerifyResult { Ok, Corrupt, IoError }

    private fun verifyFiles(): VerifyResult {
        if (!installDir.isDirectory) return VerifyResult.Corrupt
        for (entry in KuromojiPack.DICTIONARY_FILES) {
            val f = File(installDir, entry.name)
            if (!f.isFile || f.length() != entry.bytes) return VerifyResult.Corrupt
            val got = PackFiles.sha256(f) ?: return VerifyResult.IoError
            if (!got.equals(entry.sha256, ignoreCase = true)) return VerifyResult.Corrupt
        }
        return if (PackFiles.dirBytes(installDir) == KuromojiPack.INSTALLED_BYTES) {
            VerifyResult.Ok
        } else {
            VerifyResult.Corrupt
        }
    }

    private suspend fun installFromJar(jar: File): Boolean = withContext(Dispatchers.IO) {
        PackFiles.deleteQuietly(stagingDir)
        if (!stagingDir.mkdirs()) return@withContext false
        val prefix = "com/atilika/kuromoji/ipadic/"
        val ok = runCatching {
            ZipFile(jar).use { zip ->
                for (entry in KuromojiPack.DICTIONARY_FILES) {
                    val ze = zip.getEntry(prefix + entry.name) ?: return@runCatching false
                    val dst = File(stagingDir, entry.name)
                    zip.getInputStream(ze).use { input ->
                        dst.outputStream().buffered(1 shl 16).use { input.copyTo(it) }
                    }
                    if (dst.length() != entry.bytes) return@runCatching false
                    if (!PackFiles.verifySha256(dst, entry.sha256)) return@runCatching false
                }
                true
            }
        }.getOrDefault(false)
        if (!ok) {
            PackFiles.deleteQuietly(stagingDir)
            return@withContext false
        }
        if (PackFiles.dirBytes(stagingDir) != KuromojiPack.INSTALLED_BYTES) {
            PackFiles.deleteQuietly(stagingDir)
            return@withContext false
        }
        if (!PackFiles.replaceDir(stagingDir, installDir)) {
            PackFiles.deleteQuietly(stagingDir)
            return@withContext false
        }
        true
    }

    private fun onLoadFailed() {
        if (_state.value.state != State.Installed) return
        // 不轻信一次加载失败：内存压力等暂时因素也会导致 build 抛错。
        // 只有文件完整性此刻也过不去，才认定损坏；文件完好则保持 Installed，下次用到再试。
        packLog("engine load failed; re-verifying files")
        scope.launch {
            val vr = verifyFiles()
            packLog("load-fail re-verify=$vr")
            if (vr == VerifyResult.Ok && _state.value.state == State.Installed) {
                setState(State.Installed)
            } else if (_state.value.state == State.Installed) {
                setState(State.Damaged, "词典加载失败，请重新下载")
            }
        }
    }

    private fun setState(state: State, error: String? = null, deleteFailed: Boolean = false) {
        _state.value = Snapshot(
            state = state,
            installedBytes = if (state == State.Installed) KuromojiPack.INSTALLED_BYTES else 0L,
            progress = if (state == State.Installed) 1f else 0f,
            phase = "",
            error = error,
            deleteFailed = deleteFailed,
        )
        runCatching {
            prefs.edit()
                .putString("state", state.name)
                .putString("error", error)
                .putBoolean("delete_failed", deleteFailed)
                .apply()
        }
        packLog("state -> $state${error?.let { " err=$it" } ?: ""}")
    }
}