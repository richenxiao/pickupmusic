package com.shiyin.music.perf

import android.app.Application
import android.content.Context
import android.os.Trace
import android.view.View
import android.view.Window
import androidx.metrics.performance.JankStats
import androidx.metrics.performance.PerformanceMetricsState
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger

/**
 * 真机动画性能取证（androidx.metrics JankStats）。
 *
 * 为什么必须有：转场的"卡顿/停帧"在**虚拟时钟**下根本不存在 —— 测试台的
 * `mainClock.autoAdvance=false` 让组合瞬间完成，"目标页没就绪"这种状态永远不会出现。
 * 所以凡涉及卡顿的结论，只能来自真机帧数据，不能来自 instrumentation。
 *
 * 三份证据（都落在 `filesDir/anim/jank.log`，设置页可导出）：
 *  · `JANK ...`  —— 超过 16.7ms 的帧，带 `transition=<入口>:<阶段>` 标签；
 *  · `TRANS ...` —— 每次转场的阶段切换（起播/落定/就绪等待），两条 JANK 之间能对上号；
 *  · `Trace` 异步段 `anim:<入口>` —— 供 Perfetto/systrace 对照（同步段不能跨挂起点，
 *    这里全部用 begin/endAsyncSection）。
 *
 * 打开方式：release 构建里也生效（只写本地私有目录，无网络、无遥测）。
 */
object AnimPerf {

    /** 判卡阈值：一帧 16.7ms（60Hz）。 */
    private const val JANK_MS = 16.7f

    /** 日志上限，超过就截掉前半 —— 手机长期带着跑也不会撑爆。 */
    private const val MAX_BYTES = 2_000_000L

    private val fmt = SimpleDateFormat("HH:mm:ss.SSS", Locale.US)
    private val lock = Any()
    private val cookie = AtomicInteger(0)
    private val pendingLines = java.util.concurrent.ConcurrentLinkedQueue<String>()
    @Volatile private var writeQueued = false
    private val logExecutor = java.util.concurrent.Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "anim-perf-log").apply { priority = Thread.MIN_PRIORITY; isDaemon = true }
    }

    @Volatile private var started = false
    @Volatile private var file: File? = null
    @Volatile private var jankStats: JankStats? = null
    @Volatile private var holder: PerformanceMetricsState.Holder? = null

    fun logFile(ctx: Context): File = File(File(ctx.filesDir, "anim").apply { mkdirs() }, "jank.log")

    /** 清空日志（导出前的"只留这一轮"由用户自己决定，这里只提供入口）。 */
    fun clear(ctx: Context) {
        pendingLines.clear()
        logExecutor.execute { runCatching { logFile(ctx).writeText("") } }
    }

    /** `Application.onCreate` 里调一次。 */
    fun install(app: Application) {
        if (started) return
        started = true
        file = logFile(app)
        rotateIfNeeded()
        writeLine(
            "=== AnimPerf 启动  ${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL}" +
                " / API ${android.os.Build.VERSION.SDK_INT} ==="
        )
    }

    /**
     * 在窗口上挂 JankStats。必须在 UI 线程、`decorView` 已就绪之后调。
     *
     * 用 `decorView` 而不是某个 Compose View：JankStats 按窗口统计帧，标签则从
     * 该层级里 `PerformanceMetricsState` 挂着的状态取（见 [tag]）。
     */
    fun track(window: Window, decorView: View) {
        if (jankStats != null) return
        holder = PerformanceMetricsState.getHolderForHierarchy(decorView)
        jankStats = runCatching {
            JankStats.createAndTrack(window) { frame ->
                val durMs = frame.frameDurationUiNanos / 1_000_000f
                if (frame.isJank || durMs > JANK_MS) {
                    val label = frame.states.firstOrNull { it.key == STATE_KEY }?.value ?: "-"
                    writeLine(
                        "JANK ${fmt.format(Date(frame.frameStartNanos / 1_000_000))}" +
                            " dur=${"%.1f".format(durMs)}ms" +
                            " over=${"%.1f".format(durMs - JANK_MS)}ms" +
                            " isJank=${frame.isJank}" +
                            " transition=$label"
                    )
                }
            }
        }.onFailure { writeLine("JankStats 挂载失败：$it") }.getOrNull()
    }

    private const val STATE_KEY = "transition"

    /**
     * 给当前转场打标签（进入 PerformanceMetricsState，随 janky 帧一起被记下来）。
     * 允许从任意线程调，但正常情况下都在主线程。
     */
    fun tag(entry: String, phase: String) {
        val v = "$entry:$phase"
        runCatching { holder?.state?.putState(STATE_KEY, v) }
        writeLine("TRANS $v")
    }

    fun clearTag() {
        runCatching { holder?.state?.putState(STATE_KEY, "-") }
    }

    /** 开始一段异步 Trace（跨挂起点安全）。返回 cookie，交给 [endTransition]。 */
    fun beginTransition(entry: String): Int {
        val c = cookie.incrementAndGet()
        runCatching { Trace.beginAsyncSection("anim:$entry", c) }
        return c
    }

    fun endTransition(entry: String, c: Int) {
        runCatching { Trace.endAsyncSection("anim:$entry", c) }
    }

    // ── 落盘 ─────────────────────────────────────────────────────────
    private fun rotateIfNeeded() {
        val f = file ?: return
        runCatching {
            if (f.exists() && f.length() > MAX_BYTES) {
                val txt = f.readText()
                f.writeText("=== （前段已截断，保留最近 $MAX_BYTES 字节）===\n" + txt.takeLast((MAX_BYTES / 2).toInt()))
            }
        }
    }

    private fun scheduleWrite() {
        if (writeQueued) return
        writeQueued = true
        logExecutor.execute {
            try {
                while (true) {
                    val next = pendingLines.poll() ?: break
                    runCatching { file?.appendText(next) }
                }
            } finally {
                writeQueued = false
                if (pendingLines.isNotEmpty()) scheduleWrite()
            }
        }
    }

    private fun writeLine(s: String) {
        if (file == null) return
        // 帧回调/点击路径只排队；磁盘 I/O 由单线程串行完成，避免日志反过来制造掉帧。
        val line = synchronized(lock) { "${fmt.format(Date())} $s\n" }
        pendingLines.offer(line)
        scheduleWrite()
    }
}
