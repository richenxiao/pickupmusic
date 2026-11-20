package com.shiyin.music.anim

import android.Manifest
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.ViewModelProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import com.shiyin.music.MainActivity
import com.shiyin.music.MainViewModel
import com.shiyin.music.Tab
import com.shiyin.music.ui.AnimProbe
import com.shiyin.music.ui.DetailType
import com.shiyin.music.ui.Flight
import com.shiyin.music.ui.libFlightKey
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * 返回键退出迟滞（用户 2026-11-18："明明退出执行后的短时间内就应该快速淡出，跟原页面的
 * 其他元素一样，但现在就是切换到别的页面了，他还得等一会才消失"）。
 *
 * 判据：**转场 t=0.24（d=500ms ⇒ 120ms）时，返回键的绘制 alpha 必须 ≤0.10**。
 * 取 0.24 的依据是被接受过的专辑页修法（`exitDelayF=0f, exitDurF=0.18f`：90ms 淡完），
 * 到 120ms 已经留了一帧余量。
 *
 * 三页各一条：
 *  · 专辑页退出（专辑→音乐库）——已修过的对照组，必须绿；
 *  · 歌手页退出（歌手→专辑，提升返回）——本次用户截图的路径；
 *  · 歌单页退出（歌单→音乐库）——用户几天前报过的那条，从未修过。
 *
 * 逐帧截图 `Android/data/com.shiyin.music/files/animshots/BBE_*.png`，
 * 探针 `probe_BBE_<页>.txt`。
 */
@RunWith(AndroidJUnit4::class)
class BackButtonExitFadeTest {

    @get:Rule(order = 0)
    val permission: GrantPermissionRule = GrantPermissionRule.grant(Manifest.permission.READ_MEDIA_AUDIO)

    @get:Rule(order = 1)
    val rule = createAndroidComposeRule<MainActivity>()

    private val inst get() = InstrumentationRegistry.getInstrumentation()
    private val ctx get() = inst.targetContext
    private val out get() = File(ctx.getExternalFilesDir(null), "animshots").apply { mkdirs() }

    private fun boot(): MainViewModel {
        val v = ViewModelProvider(rule.activity)[MainViewModel::class.java]
        rule.runOnUiThread {
            v.finishScan()
            if (!v.hasMediaPermission) v.onPermissionGranted()
        }
        rule.waitForIdle()
        rule.waitUntil(60_000) { v.tracksRaw.isNotEmpty() }
        rule.runOnUiThread { v.setThemeMode("light") }
        runCatching { rule.waitUntil(10_000) { !v.darkTheme } }
        return v
    }

    private fun perFrame(rec: MotionRecorder, key: String): Map<Int, AnimProbe.Row> {
        val m = HashMap<Int, AnimProbe.Row>()
        rec.rows.filter { it.key == key }.forEach { m[it.frame] = it }
        return m
    }

    /** 矩形内"深色像素"个数（返回键箭头/c.text 远低于米白底）。 */
    private fun darkCount(bmp: android.graphics.Bitmap, l: Int, t: Int, r: Int, b: Int, lum: Int = 110): Int {
        val L = l.coerceAtLeast(0); val T = t.coerceAtLeast(0)
        val R = r.coerceAtMost(bmp.width); val B = b.coerceAtMost(bmp.height)
        if (R <= L || B <= T) return 0
        val w = R - L; val h = B - T
        val px = IntArray(w * h)
        bmp.getPixels(px, 0, w, L, T, w, h)
        var n = 0
        for (p in px) {
            val y = ((p shr 16 and 0xFF) * 299 + (p shr 8 and 0xFF) * 587 + (p and 0xFF) * 114) / 1000
            if (y < lum) n++
        }
        return n
    }

    private data class ExitRun(
        val tag: String,
        val probeKey: String?,
        val rows: List<Triple<Int, Float, Float>>, // frame, t, buttonAlpha
        val red: String?,
    )

    /**
     * 冻结时钟后点击系统返回，逐帧记录 [probeKey] 的绘制 alpha 与统一时钟 t。
     */
    private fun recordExit(
        v: MainViewModel,
        tag: String,
        probeKey: String?,
        /** 返回键所在矩形（l,t,r,b）。t≥0.9 时与末帧（页面已撤）比深色像素 —— 探针在
         *  "alpha 挂在共享 overlay 注册之外"时会骗人（歌单页实测：探针 0、屏幕满不透明）。 */
        pixelRect: IntArray? = null,
        /** 落定后继续录多少帧（>20 时打印落定后的控件探针，查"落地后信息过一会才出"）。 */
        postFrames: Int = 6,
    ): ExitRun {
        rule.runOnUiThread { check(!v.detailBusy) { "$tag 起飞前 detailBusy=true" } }
        val rec = MotionRecorder(rule, out, "BBE_$tag", mainView = { rule.activity.window.decorView })
        rec.begin()
        rec.step(3) // 静止参照帧
        rule.runOnUiThread { v.requestCloseDetail() }
        var waitFrames = 0
        while (waitFrames < 40 && !v.detailBusy && Flight.t >= 1f) {
            rec.step(1); waitFrames++
        }
        var flyFrames = 0
        while (flyFrames < 120 && (v.detailBusy || Flight.t < 1f)) {
            rec.step(1); flyFrames++
        }
        rec.step(postFrames)
        rec.end()

        var landingRed: String? = null
        if (postFrames > 20) {
            // 落定后控件探针（查"歌手名/按钮落地后 1s 才出现"）。
            val keys = listOf("artist:btn", "artist:back", "artist:titleOn", "detail:title", "host:state")
            val tables = keys.associateWith { perFrame(rec, it) }
            val sb2 = StringBuilder("BBE[$tag] 落定后：\n")
            for (f in 0 until rec.frames.size) {
                val t = tables["host:state"]?.get(f)?.values?.get("t") ?: continue
                if (t < 0.99f) continue
                sb2.append("  f=%d t=%.2f".format(f, t))
                for (k in keys.dropLast(1)) {
                    val row = tables[k]?.get(f)
                    val v = row?.values?.get("alpha") ?: row?.values?.get("on")
                    sb2.append(" | %s=%s".format(k, v?.let { "%.2f".format(it) } ?: "无"))
                }
                sb2.append("\n")
            }
            println(sb2.toString())

            // 用户 2026-11-18："刚落地时歌手名、按钮全都不显示，过 1s 才加载处理"。
            // 判据：专辑页已经淡完（pageA≤0.02）、还没翻页（phase=Exiting）的那些帧里，
            // 露出来的歌手页必须**已经**有大字（artist:titleOn 是画在 pageActive 门**里面**
            // 的那一笔；外层 artist:btn/back 的探针在门外面，底层页上照样发 alpha=1，
            // 拿它判会假绿 —— 实测红检跑出 17/17 全绿才发现）。
            // 没有这一笔 = 用户看到的空白落地。
            var visibleFrames = 0
            var lastWindowFrame = -1
            for (f in 0 until rec.frames.size) {
                val hs = tables["host:state"]?.get(f)?.values ?: continue
                val phase = hs["phase"] ?: continue
                val pageA = hs["pageA"] ?: continue
                if (phase != 2f || pageA > 0.02f) continue
                visibleFrames++
                lastWindowFrame = f
            }
            // graphicsLayer 闭包只在**重绘**时跑：静态大字整段可能只留一条记录（实测 f=3、f=42
            // 各一条），所以按"窗口内**出现过**"判定，不要求逐帧都有。
            val firstTitleOn = (0 until rec.frames.size).firstOrNull {
                tables["artist:titleOn"]?.containsKey(it) == true
            } ?: Int.MAX_VALUE
            println(
                "BBE[$tag] 落地窗口：专辑已淡完/未翻页=${visibleFrames}帧（到 f=$lastWindowFrame），" +
                    "歌手大字首次组合=${if (firstTitleOn == Int.MAX_VALUE) "整段没有" else "f=$firstTitleOn"}",
            )
            if (visibleFrames == 0) {
                landingRed = "$tag 红（落地窗口）：样本=0（没有\"专辑已淡完、未翻页\"的帧）"
            } else if (firstTitleOn > lastWindowFrame) {
                landingRed = "$tag 红（落地窗口）：这 ${visibleFrames} 帧里歌手页大字没组合出来 —— 落地时名字/按钮不在"
            }
        }

        val host = perFrame(rec, "host:state")
        val btn = if (probeKey != null) perFrame(rec, probeKey) else emptyMap()
        // alpha=0 的 graphicsLayer 不触发绘制 ⇒ 探针断档。探针开始于某一帧之后就没行了
        // 只能说明"已经画到完全透明"，按 0 计；整段都没探针才是异常。
        val firstBtnFrame = btn.keys.minOrNull() ?: Int.MAX_VALUE
        val rows = ArrayList<Triple<Int, Float, Float>>()
        for (f in 0 until rec.frames.size) {
            val t = host[f]?.values?.get("t") ?: continue
            val a = btn[f]?.values?.get("alpha")
                ?: if (f > firstBtnFrame) 0f else -1f
            rows.add(Triple(f, t, a))
        }
        println(
            "BBE[$tag] 探针=$probeKey 等待=${waitFrames}帧 飞行=${flyFrames}帧 总=${rec.frames.size}帧 " +
                "样本=${rows.size}",
        )
        val sb = StringBuilder("BBE[$tag] 表：")
        var lastF = -99
        for ((f, t, a) in rows) {
            if (f - lastF >= 2 || t > 0.9f) {
                sb.append("\n  f=%d t=%.3f(%.0fms) btnA=%s".format(f, t, t * 500, if (a < 0f) "无" else "%.2f".format(a)))
                lastF = f
            }
        }
        println(sb.toString())

        // 判据：t=0.24（120ms）时按钮必须基本不可见。
        // probeKey=null ⇒ 只跑像素判据（改前结构里按钮根本没有"绘制 alpha"可读）。
        val at = if (probeKey != null) rows.firstOrNull { it.second >= 0.24f && it.first >= 3 } else null
        if (tag == "artist") {
            val belowBack = perFrame(rec, "album:back").entries.firstOrNull { it.key >= 3 }
            val backInk = rec.frames.getOrNull(3)?.let { darkCount(it, 40, 150, 150, 235) }
            val landedInk = rec.frames.lastOrNull()?.let { darkCount(it, 40, 150, 150, 235) }
            println("BBE[artist] 底层返回键首段 ink=$backInk 落定 ink=$landedInk probe=${belowBack?.value}")
            org.junit.Assert.assertNotNull("歌手页退回专辑页时，底层返回键应在退出首段立即可见", belowBack)
            org.junit.Assert.assertEquals("底层返回键不应等待封面或名字落地", 1f, belowBack?.value?.values?.get("alpha") ?: 0f, 0.001f)
            org.junit.Assert.assertTrue("返回键在首段未绘制，ink=$backInk", (backInk ?: 0) > 25)
        }
        var red = if (probeKey == null) null else when {
            at == null -> "$tag 红：录制窗口内 t 未到 0.24（样本=${rows.size}）"
            at.third < 0f -> "$tag 红：t=%.3f 时没有 $probeKey 探针（按钮不在组合里？）".format(at.second)
            at.third > 0.10f -> "$tag 红：t=%.3f（%.0fms）时按钮 alpha=%.2f，仍未淡出"
                .format(at.second, at.second * 500, at.third)
            else -> null
        }
        // 像素判据（探针的兜底）：t≥0.9 的返回键矩形内深色像素不得多于"页面已撤"的末帧。
        if (pixelRect != null && rec.frames.isNotEmpty()) {
            val target = rows.firstOrNull { it.second >= 0.90f }
            if (target == null) {
                red = (red?.plus(" | ") ?: "") + "$tag 红（像素）：录制内没有 t≥0.9 的帧"
            } else {
                val lastIdx = rec.frames.size - 1
                val a = darkCount(rec.frames[target.first], pixelRect[0], pixelRect[1], pixelRect[2], pixelRect[3])
                val b = darkCount(rec.frames[lastIdx], pixelRect[0], pixelRect[1], pixelRect[2], pixelRect[3])
                println(
                    "BBE[$tag] 像素：f=%d(t=%.2f) 返回键矩形深色像素=%d；末帧=%d"
                        .format(target.first, target.second, a, b),
                )
                if (a > b + 25) {
                    red = (red?.plus(" | ") ?: "") +
                        "$tag 红（像素）：t=%.2f 时返回键矩形仍有 %d 个深色像素（末帧 %d）—— 屏幕上没淡出"
                            .format(target.second, a, b)
                }
            }
        }
        val gone = rows.firstOrNull { it.third in 0f..0.05f && it.first >= 3 }
        println(
            "BBE[$tag] 按钮降到≤0.05 的时刻=" +
                (gone?.let { "%.0fms".format(it.second * 500) } ?: "录制内未降到 0.05") +
                "；t=%.2f 时 alpha=%s".format(
                    at?.second ?: -1f,
                    at?.third?.let { "%.2f".format(it) } ?: "无",
                ),
        )
        if (landingRed != null) red = (red?.plus(" | ") ?: "") + landingRed
        rec.frames.forEach { it.recycle() }
        rec.frames.clear()
        rule.mainClock.autoAdvance = true
        return ExitRun(tag, probeKey, rows, red)
    }

    private fun openAlbum(v: MainViewModel, key: String) {
        rule.runOnUiThread {
            v.libChip = "albums"
            v.tab = Tab.Library
            v.openLibraryAlbumDetail(key, libFlightKey("album:$key"))
        }
        rule.waitUntil(30_000) { v.openedDetail?.type == DetailType.Album && !v.detailBusy }
        rule.waitForIdle()
    }

    private fun closeAndSettle(v: MainViewModel) {
        rule.runOnUiThread { v.requestCloseDetail() }
        rule.waitUntil(30_000) { v.openedDetail == null && !v.detailBusy }
        rule.waitForIdle()
    }

    @Test
    fun backButtonFadesOutFastOnExit() {
        val v = boot()
        val m = Fixtures.seed(ctx, v)
        val reds = ArrayList<String>()

        // ① 专辑页退出（对照组：已修过）
        openAlbum(v, m.albumKey)
        reds += recordExit(v, "album", "detail:#0", intArrayOf(40, 150, 150, 235))
            .red?.let { listOf(it) } ?: emptyList()
        closeAndSettle(v)

        // ② 歌手页退出：专辑页 → 歌手页 → 返回（提升返回，用户截图路径）
        openAlbum(v, m.albumKey)
        val name = v.albumArtistSet(v.albumOrder(m.albumKey)).firstOrNull()
        if (name == null) {
            println("BBE 红：夹具专辑没有歌手，歌手页样本=0")
            reds += "artist 红：夹具专辑没有歌手"
        } else {
            rule.runOnUiThread { v.goAlbumArtistOfName(m.albumKey, name) }
            rule.waitUntil(30_000) { v.openedDetail?.type == DetailType.Artist && !v.detailBusy }
            rule.waitForIdle()
            reds += recordExit(v, "artist", "artist:back").red?.let { listOf(it) } ?: emptyList()
            closeAndSettle(v)
        }

        // ③ 歌单页退出
        rule.runOnUiThread {
            v.tab = Tab.Library
            v.openLibraryPlaylistDetail(m.playlistId, libFlightKey("pl:${m.playlistId}"))
        }
        rule.waitUntil(30_000) { v.openedDetail?.type == DetailType.Playlist && !v.detailBusy }
        rule.waitForIdle()
        reds += recordExit(v, "playlist", "detail:#0", intArrayOf(45, 205, 150, 285))
            .red?.let { listOf(it) } ?: emptyList()
        closeAndSettle(v)

        // ④ 歌手页 → 点专辑卡（专辑叠在歌手页上）→ 返回。退的是**专辑页**，而提升路径上
        // 专辑页的 phase 被强制成 Idle（整页由 pageAlphaNow 淡出），返回键在共享 overlay
        // 里、不在这条 alpha 里 ⇒ 改前一直满不透明到页面撤掉（实测 t=0.93 仍 118 个深色像素）。
        // 修法：AlbumOverlaySpec.backAlpha + 注册**之内**的一层 graphicsLayer。
        if (name != null) {
            openAlbum(v, m.albumKey)
            rule.runOnUiThread { v.goAlbumArtistOfName(m.albumKey, name) }
            rule.waitUntil(30_000) { v.openedDetail?.type == DetailType.Artist && !v.detailBusy }
            rule.waitForIdle()
            val startW = 106f * ctx.resources.displayMetrics.density
            rule.runOnUiThread { v.openAlbumFromArtistFlight(m.albumKey, startW, 8f) }
            rule.waitUntil(30_000) { v.openedDetail?.type == DetailType.Album && !v.detailBusy }
            rule.waitForIdle()
            reds += recordExit(
                v, "artist-album", "album:back", intArrayOf(40, 150, 150, 235),
                postFrames = 90,
            ).red?.let { listOf(it) } ?: emptyList()
            closeAndSettle(v)   // 专辑已退回歌手页（recordExit 点的那一下）→ 再把歌手页关掉
        }

        println(if (reds.isEmpty()) "BBE 全绿：四页返回键均在 120ms 内淡出" else "BBE 红：\n" + reds.joinToString("\n"))
        if (reds.isNotEmpty()) throw AssertionError(reds.joinToString(" | "))
    }
}
