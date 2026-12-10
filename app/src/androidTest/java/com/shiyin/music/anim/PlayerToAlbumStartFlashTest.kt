package com.shiyin.music.anim

import android.Manifest
import android.graphics.Bitmap
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.lifecycle.ViewModelProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import com.shiyin.music.MainActivity
import com.shiyin.music.MainViewModel

import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * 2026-12-09 用户：播放页 → 点封面 → 专辑页，「过渡动画**一开始**就闪一下奶白」。
 *
 * 根因（代码）：飞行体原先只由详情宿主绘制，宿主在舞台里、位于播放页(z=20)之下。
 * 点封面后 sheet 先把大封面藏掉（alpha=0 → 封面位露出 PlayerScreen 自己的奶白底），
 * 飞行体却被整页奶油盖住看不见；等 sheet 按飞行时钟淡完（≈250ms），飞行体已经飞到
 * 半路 —— 观感就是「先闪一下奶白，封面再凭空出现在途中」。
 *
 * 判据（确定帧，MotionRecorder）：
 *  · 正控：点击前播放页必须已经布局封面（playerCoverRectScreen 已上报）；
 *  · 点击后 10 帧（≈160ms）内：全屏奶油占比不得接近整屏（闪白，基线上限 0.90）。
 */
@RunWith(AndroidJUnit4::class)
class PlayerToAlbumStartFlashTest {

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
        rule.waitForIdle()
        return v
    }

    private data class Fr(val f: Int, val cream: Int, val magenta: Int, val washed: Int, val total: Int) {
        val creamR: Float get() = cream.toFloat() / total
        val magentaR: Float get() = magenta.toFloat() / total
        val washedR: Float get() = washed.toFloat() / total
    }

    private fun stat(f: Int, b: Bitmap): Fr {
        val w = b.width; val h = b.height
        val px = IntArray(w * h)
        b.getPixels(px, 0, w, 0, 0, w, h)
        var cream = 0; var magenta = 0; var washed = 0; var total = 0
        var y = 0
        while (y < h) {
            var x = 0
            while (x < w) {
                val p = px[y * w + x]
                val r = p shr 16 and 0xFF; val g = p shr 8 and 0xFF; val bl = p and 0xFF
                if (kotlin.math.abs(r - 245) <= 18 && kotlin.math.abs(g - 234) <= 18 &&
                    kotlin.math.abs(bl - 216) <= 18
                ) cream++
                if (r > 180 && g < 140 && bl > 180) magenta++
                // "洗白的品红"：半透明 sheet 底下的静态封面透过来的颜色（红蓝高、绿中档）。
                // 饱和封面 g≈0、奶油底 R-G≈11，都不会落进这条带 —— 它只在
                // 「目标页静态封面提前露出、被淡出中的 sheet 洗过」时出现。
                if (r > 200 && bl > 200 && g in 30..170 && r - g > 70) washed++
                total++
                x += 3
            }
            y += 3
        }
        return Fr(f, cream, magenta, washed, total)
    }

    private fun dumpBlocks(tag: String, f: Int, b: Bitmap, clickFrame: Int) {
        val blocks = findBlocks(b, 0xFFFF00FF.toInt(), 60, 400)
        val desc = if (blocks.isEmpty()) "none" else blocks.joinToString(" | ") {
            "(%.0f,%.0f %dx%d)".format(it.cx, it.cy, it.w, it.h)
        }
        println(
            "BLOCKS %s f=%02d n=%d %s%s".format(
                tag, f, blocks.size, desc, if (f == clickFrame) "  <<<点击" else "",
            ),
        )
    }

    private fun dumpSimple(tag: String, r: Fr, mark: Boolean) {
        println(
            "STARTFLASH %s f=%02d cream=%.3f magenta=%.3f%s".format(
                tag, r.f, r.creamR, r.magentaR, if (mark) "  <<<" else "",
            ),
        )
    }

    /**
     * 用户复报：闪白没了，但封面"掉落"到专辑页时，专辑页静态封面提前渲染（双封面/鬼影）。
     * 判据：飞行期间同一帧出现 **两块** 大封面色块 = 目标页静态封面提前露出。
     * 大封面 = min(w,h) ≥ 250px；底栏 614×36 那种细条不算。
     */
    @Test
    fun 飞行期间不得同时出现飞行封面与专辑静态封面() {
        val v = boot()
        val marker = Fixtures.seed(ctx, v)
        rule.waitForIdle()
        val track = v.tracksRaw.firstOrNull {
            com.shiyin.music.data.albumKeyOf(it.album, it.artist, it.albumId) == marker.albumKey
        }
        assertTrue("夹具专辑没有曲目", track != null)
        track!!

        rule.runOnUiThread {
            v.libChip = "albums"; v.tab = com.shiyin.music.Tab.Library
            v.play(track.id); v.playerOpen = true
        }
        val rec = MotionRecorder(rule, out, "DB", mainView = { rule.activity.window.decorView })
        rec.begin()
        var w = 0
        while (w < 300 && v.playerCoverRectScreen == null) {
            rec.step(1); w++
        }
        rec.step(6)
        val clickFrame = rec.frames.size
        rule.runOnUiThread { v.startPlayerCoverFlight(track.id, marker.albumKey) }
        var n = 0
        // 400 帧预算：10× 系统动画缩放下飞行约 310 帧，120 不够看完整段。
        while (n < 400 && (v.detailBusy || com.shiyin.music.ui.Flight.t < 1f)) {
            rec.step(1); n++
        }
        rec.step(12)
        rec.end()
        rec.frames.forEachIndexed { i, b -> dumpBlocks("DB", i, b, clickFrame) }
        val probe = rec.series("player:sharedFlight").filter { it.frame >= clickFrame - 2 }
        probe.forEach { println("SHARED f=%02d %s".format(it.frame, it.values)) }
        // 断言：点击后到落定前，任何一帧的**大封面块**都不得超过 1 块。
        var maxLarge = 0
        var maxLargeFrame = -1
        rec.frames.forEachIndexed { i, b ->
            if (i < clickFrame) return@forEachIndexed
            val large = findBlocks(b, 0xFFFF00FF.toInt(), 60, 400)
                .count { minOf(it.w, it.h) >= 250 }
            if (large > maxLarge) { maxLarge = large; maxLargeFrame = i }
        }
        assertTrue(
            "飞行期间出现双封面：f=$maxLargeFrame 有 $maxLarge 块大封面" +
                "（专辑静态封面提前露出，用户复报的\"鬼影\"）",
            maxLarge <= 1,
        )
        rec.frames.forEach { it.recycle() }
        rec.frames.clear()
    }

    @Test
    fun 播放页点封面进入专辑_过渡一开始封面位不得先露底色() {
        val v = boot()
        val marker = Fixtures.seed(ctx, v)
        rule.waitForIdle()
        val track = v.tracksRaw.firstOrNull {
            com.shiyin.music.data.albumKeyOf(it.album, it.artist, it.albumId) == marker.albumKey
        }
        assertTrue("夹具专辑没有曲目", track != null)
        track!!

        // 1) 复刻用户路径：从音乐库直接播放一首带封面的歌、展开播放页（**不**先打开专辑详情，
        //    否则点封面走的是「反向飞回已开详情」路径，不是用户报障的「前向打开专辑」路径）。
        rule.runOnUiThread {
            v.libChip = "albums"; v.tab = com.shiyin.music.Tab.Library
        }
        rule.waitForIdle()
        rule.runOnUiThread { v.play(track.id); v.playerOpen = true }
        val rec = MotionRecorder(rule, out, "SF", mainView = { rule.activity.window.decorView })
        rec.begin()
        var w = 0
        while (w < 300 && v.playerCoverRectScreen == null) {
            rec.step(1); w++
        }
        println(
            "STARTFLASH 展开 playerOpen=${v.playerOpen} currentId=${v.player.currentId} " +
                "coverRect=${v.playerCoverRectScreen} frames=$w track=${track.id} album=${track.album} " +
                "opened=${v.openedDetail?.flightKey}",
        )
        rec.step(6)
        val clickFrame = rec.frames.size
        // 正控：点击前播放页封面必须已经布局并上报。
        assertTrue(
            "播放页封面没有布局：playerOpen=${v.playerOpen} currentId=${v.player.currentId}",
            v.playerCoverRectScreen != null,
        )
        val base = stat(clickFrame - 1, rec.frames[clickFrame - 1])
        println("STARTFLASH baseline cream=%.3f magenta=%.3f".format(base.creamR, base.magentaR))

        rule.runOnUiThread { v.startPlayerCoverFlight(track.id, marker.albumKey) }
        var n = 0
        while (n < 120 && (v.detailBusy || com.shiyin.music.ui.Flight.t < 1f)) {
            rec.step(1); n++
        }
        rec.step(10)
        rec.end()

        val rows = rec.frames.mapIndexed { i, b -> stat(i, b) }
        rows.forEach { dumpSimple("SF", it, it.f >= clickFrame && it.f <= clickFrame + 10) }
        val window = rows.filter { it.f in clickFrame..(clickFrame + 10) }
        assertTrue("没有录到点击后的帧", window.isNotEmpty())
        val maxCream = window.maxOf { it.creamR }
        val minMagenta = window.minOf { it.magentaR }
        println(
            "STARTFLASH 点击帧=$clickFrame 窗内 maxCream=%.3f minMagenta=%.3f".format(
                maxCream, minMagenta,
            ),
        )
        assertTrue(
            "闪白：点击后 10 帧内全屏奶油占比冲到 %.1f%%（基线 %.1f%%）".format(
                maxCream * 100, base.creamR * 100,
            ),
            maxCream < 0.90f,
        )
        rec.frames.forEach { it.recycle() }
        rec.frames.clear()
    }

    /**
     * 用户："无论是播放页跳转到专辑页还是歌手页，还是从专辑页跳转到歌手页，它都会闪一下。"
     * 前向播放页→专辑已由上面的修复覆盖；这里用同一判据量**专辑→歌手**详情转场。
     */
    @Test
    fun 专辑点歌手名进入歌手页_转场期间不得整屏奶油() {
        val v = boot()
        val marker = Fixtures.seed(ctx, v)
        rule.waitForIdle()
        val artistName = marker.artists.firstOrNull()
        assertTrue("夹具没有歌手", artistName != null)

        // 1) 音乐库 → 专辑详情。
        rule.runOnUiThread {
            v.libChip = "albums"; v.tab = com.shiyin.music.Tab.Library
            v.openLibraryAlbumDetail(
                marker.albumKey,
                com.shiyin.music.ui.libFlightKey("album:${marker.albumKey}"),
            )
        }
        rule.waitUntil(30_000) {
            v.openedDetail?.type == com.shiyin.music.ui.DetailType.Album && !v.detailBusy
        }
        runCatching { rule.waitForIdle() }

        val rec = MotionRecorder(rule, out, "AA", mainView = { rule.activity.window.decorView })
        rec.begin()
        rec.step(6)
        val clickFrame = rec.frames.size
        val base = stat(clickFrame - 1, rec.frames[clickFrame - 1])
        println("STARTFLASH AA baseline cream=%.3f magenta=%.3f".format(base.creamR, base.magentaR))

        rule.runOnUiThread { v.goAlbumArtistOfName(marker.albumKey, artistName!!) }
        var n = 0
        while (n < 120 && (v.detailBusy || com.shiyin.music.ui.Flight.t < 1f)) {
            rec.step(1); n++
        }
        rec.step(10)
        rec.end()

        val rows = rec.frames.mapIndexed { i, b -> stat(i, b) }
        rows.forEach { dumpSimple("AA", it, it.f in clickFrame..(clickFrame + 10)) }
        val window = rows.filter { it.f in clickFrame..(clickFrame + 10) }
        val maxCream = window.maxOf { it.creamR }
        println("STARTFLASH AA 点击帧=$clickFrame maxCream=%.3f".format(maxCream))
        assertTrue(
            "专辑→歌手闪白：点击后 10 帧内奶油占比 %.1f%%（基线 %.1f%%）".format(
                maxCream * 100, base.creamR * 100,
            ),
            maxCream < 0.90f,
        )
        rec.frames.forEach { it.recycle() }
        rec.frames.clear()
    }

    /** 用户："播放页跳转到歌手页……也会闪一下"。同一判据量这条入口。 */
    @Test
    fun 播放页点歌手名进入歌手页_转场期间不得整屏奶油() {
        val v = boot()
        val marker = Fixtures.seed(ctx, v)
        rule.waitForIdle()
        val artistName = marker.artists.firstOrNull()
        assertTrue("夹具没有歌手", artistName != null)
        // 找一首单歌手、且属于夹具歌手栏里那位的曲目（goArtistOf 走单歌手分支）。
        val track = v.tracksRaw.firstOrNull { t ->
            com.shiyin.music.data.MediaScanner.splitArtists(t.artist).singleOrNull() == artistName
        }
        assertTrue("没有唱 ${artistName} 的曲目", track != null)

        rule.runOnUiThread {
            v.libChip = "albums"; v.tab = com.shiyin.music.Tab.Library
            v.play(track!!.id); v.playerOpen = true
        }
        val rec = MotionRecorder(rule, out, "PA", mainView = { rule.activity.window.decorView })
        rec.begin()
        var w = 0
        while (w < 300 && v.playerCoverRectScreen == null) {
            rec.step(1); w++
        }
        rec.step(6)
        val clickFrame = rec.frames.size
        val base = stat(clickFrame - 1, rec.frames[clickFrame - 1])
        println("STARTFLASH PA baseline cream=%.3f magenta=%.3f opened=${v.openedDetail?.flightKey}".format(base.creamR, base.magentaR))

        rule.runOnUiThread { v.goArtistOf(track!!.id, v.playerCoverRectScreen) }
        var n = 0
        while (n < 120 && (v.detailBusy || com.shiyin.music.ui.Flight.t < 1f)) {
            rec.step(1); n++
        }
        rec.step(10)
        rec.end()

        val rows = rec.frames.mapIndexed { i, b -> stat(i, b) }
        rows.forEach { dumpSimple("PA", it, it.f in clickFrame..(clickFrame + 10)) }
        val window = rows.filter { it.f in clickFrame..(clickFrame + 10) }
        val maxCream = window.maxOf { it.creamR }
        println("STARTFLASH PA 点击帧=$clickFrame maxCream=%.3f".format(maxCream))
        assertTrue(
            "播放页→歌手闪白：点击后 10 帧内奶油占比 %.1f%%（基线 %.1f%%）".format(
                maxCream * 100, base.creamR * 100,
            ),
            maxCream < 0.90f,
        )
        rec.frames.forEach { it.recycle() }
        rec.frames.clear()
    }

    /**
     * 用户复报路径：先打开专辑页（如点专辑里的歌播放）→ 展开播放页 → 再点封面进专辑页。
     * 这时专辑详情**已经开着**，点封面走"反向飞回已开详情"分支（playerReturnToExistingDetail）。
     * 这条分支之前没改：飞行体仍画在详情宿主里（位于播放页之下），sheet 封面先藏，
     * 飞行体被 sheet 盖住 —— 封面位会空一帧奶白。
     */
    @Test
    fun 播放页反向飞回已开专辑_过渡一开始封面位不得空() {
        val v = boot()
        val marker = Fixtures.seed(ctx, v)
        rule.waitForIdle()
        val track = v.tracksRaw.firstOrNull {
            com.shiyin.music.data.albumKeyOf(it.album, it.artist, it.albumId) == marker.albumKey
        }
        assertTrue("夹具专辑没有曲目", track != null)
        track!!

        // 1) 音乐库 → 专辑页（保持打开），播放其中一首并展开播放页。
        rule.runOnUiThread {
            v.libChip = "albums"; v.tab = com.shiyin.music.Tab.Library
            v.openLibraryAlbumDetail(
                marker.albumKey,
                com.shiyin.music.ui.libFlightKey("album:${marker.albumKey}"),
            )
        }
        rule.waitUntil(30_000) {
            v.openedDetail?.type == com.shiyin.music.ui.DetailType.Album && !v.detailBusy
        }
        runCatching { rule.waitForIdle() }
        rule.runOnUiThread { v.play(track.id); v.playerOpen = true }
        val rec = MotionRecorder(rule, out, "RV", mainView = { rule.activity.window.decorView })
        rec.begin()
        var w = 0
        while (w < 300 && v.playerCoverRectScreen == null) {
            rec.step(1); w++
        }
        rec.step(6)
        val clickFrame = rec.frames.size
        val base = stat(clickFrame - 1, rec.frames[clickFrame - 1])
        println(
            "STARTFLASH RV baseline cream=%.3f magenta=%.3f opened=${v.openedDetail?.flightKey}".format(
                base.creamR, base.magentaR,
            ),
        )

        rule.runOnUiThread { v.startPlayerCoverFlight(track.id, marker.albumKey) }
        var n = 0
        while (n < 120 && (v.detailBusy || com.shiyin.music.ui.Flight.t < 1f ||
                v.playerReturnToExistingDetail)
        ) {
            rec.step(1, onFrame = { f, _ ->
                println(
                    "RVSTATE f=%02d hidden=${v.playerCoverHidden} ret=${v.playerReturnToExistingDetail} " +
                        "fading=${v.playerFlightFading} busy=${v.detailBusy} open=${v.playerOpen} " +
                        "scrollTop=${v.playerReverseScrollTop} detailHidden=${v.detailCoverHiddenByPlayer}",
                )
            }); n++
        }
        rec.step(10)
        rec.end()

        rec.frames.forEachIndexed { i, b -> dumpBlocks("RV", i, b, clickFrame) }
        val rows = rec.frames.mapIndexed { i, b -> stat(i, b) }
        rows.forEach { dumpSimple("RV", it, it.f in clickFrame..(clickFrame + 10)) }
        val window = rows.filter { it.f in clickFrame..(clickFrame + 10) }
        val maxCream = window.maxOf { it.creamR }
        val minMagenta = window.minOf { it.magentaR }
        println("STARTFLASH RV 点击帧=$clickFrame maxCream=%.3f minMagenta=%.3f".format(maxCream, minMagenta))
        assertTrue(
            "反向飞回已开专辑：点击后 10 帧内封面丢失（min magenta=%.3f），奶油 %.1f%%".format(
                minMagenta, maxCream * 100,
            ),
            minMagenta > 0.01f || maxCream < 0.90f,
        )
        // 用户复报②：「封面在掉落专辑页时，专辑页封面会提前渲染」——反向路径里
        // detailCoverHiddenByPlayer 要等反向效果跑完取图/滚动才置位，sheet 淡出期间
        // 专辑静态封面已经透出来（实测 f11：被洗白的品红占 13.8% 屏）。点击后任何一帧
        // 都不允许出现这种"被 sheet 洗过的封面色"。
        val maxWashed = rows.filter { it.f > clickFrame }.maxOf { it.washedR }
        val worstF = rows.filter { it.f > clickFrame }.maxBy { it.washedR }.f
        println("STARTFLASH RV 洗白封面 maxWashed=%.3f @f=%02d".format(maxWashed, worstF))
        assertTrue(
            "专辑静态封面提前渲染：f=%02d 被 sheet 洗白的封面色占 %.1f%% 屏".format(worstF, maxWashed * 100),
            maxWashed < 0.05f,
        )
        // 「时小时大」检测：点击后封面主块只能连续缩小（大封面飞成小封面），任何相邻帧
        // 变宽 >8px = 层间接力跳变（共享层随 sheet 关闭被撤、宿主层以另一套进度接力）。
        var prevW = -1f
        var jumpAt = -1
        var jumpDelta = 0f
        rec.frames.forEachIndexed { i, b ->
            if (i <= clickFrame) return@forEachIndexed
            val big = findBlocks(b, 0xFFFF00FF.toInt(), 60, 400)
                .filter { minOf(it.w, it.h) >= 250 }
                .maxByOrNull { it.w * it.h }
            val w = big?.w?.toFloat() ?: run { prevW = -1f; return@forEachIndexed }
            if (prevW > 0f && w - prevW > 8f && jumpAt < 0) { jumpAt = i; jumpDelta = w - prevW }
            prevW = w
        }
        assertTrue(
            "封面飞行中突然变大：f=$jumpAt 宽度 +%.0fpx（层间接力跳变）".format(jumpDelta),
            jumpAt < 0,
        )
        rec.frames.forEach { it.recycle() }
        rec.frames.clear()
    }

    /**
     * 2026-12-10 用户复报③：播放页→专辑修好后，「再退出」回到歌手页时，播放页大封面
     * （624×624）**永久悬停在原位不消失**。共享飞行层挂到根级后，若反向效果在武装
     * 与起飞之间被打断（back 落在 withFrameNanos 前 / 落定清理被取消），active 停在
     * true、started 停在 false —— 层按 p=0 在源矩形原地画，永不退场（旧实现层挂在
     * sheet 里，关窗会连带销毁，把问题盖住了）。
     *
     * 路径复刻用户操作：歌手页 → 打开专辑 → 播放 → 展开播放页 → 点封面（反向飞回）
     * → 落定 → 返回（专辑退出、歌手页升位）→ 画面上不得残留大封面块。
     */
    @Test
    fun 反向飞回落定后返回歌手页_不得留下悬停封面() {
        val v = boot()
        val marker = Fixtures.seed(ctx, v)
        rule.waitForIdle()
        val track = v.tracksRaw.firstOrNull {
            com.shiyin.music.data.albumKeyOf(it.album, it.artist, it.albumId) == marker.albumKey
        }
        assertTrue("夹具专辑没有曲目", track != null)
        track!!

        // 1) 进歌手页（从音乐库直开，不带播放页封面飞行）。
        val artistName = com.shiyin.music.data.MediaScanner.splitArtists(track.artist).singleOrNull()
        assertTrue("夹具曲目不是单歌手", artistName != null)
        rule.runOnUiThread { v.goArtistOf(track.id) }
        rule.waitUntil(30_000) {
            v.openedDetail?.type == com.shiyin.music.ui.DetailType.Artist && !v.detailBusy
        }
        runCatching { rule.waitForIdle() }

        // 2) 歌手页点专辑卡 → 专辑页（behind=歌手页，返回时升位）。
        rule.runOnUiThread { v.openAlbumFromArtistFlight(marker.albumKey) }
        rule.waitUntil(30_000) {
            v.openedDetail?.type == com.shiyin.music.ui.DetailType.Album && !v.detailBusy
        }
        rule.waitForIdle()

        // 3) 播放并展开播放页。
        rule.runOnUiThread { v.play(track.id); v.playerOpen = true }
        val rec = MotionRecorder(rule, out, "EX", mainView = { rule.activity.window.decorView })
        rec.begin()
        var w = 0
        while (w < 300 && v.playerCoverRectScreen == null) {
            rec.step(1); w++
        }
        assertTrue("播放页封面没有布局", v.playerCoverRectScreen != null)
        rec.step(6)

        // 4) 点封面：反向飞回已开专辑。
        rule.runOnUiThread { v.startPlayerCoverFlight(track.id, marker.albumKey) }
        var n = 0
        while (n < 200 && (v.detailBusy || com.shiyin.music.ui.Flight.t < 1f ||
                v.playerReturnToExistingDetail)
        ) {
            rec.step(1); n++
        }
        rec.step(10)

        // 5) 返回：专辑退出 → 歌手页升位。
        rule.runOnUiThread { v.requestCloseDetail() }
        var m = 0
        while (m < 300 && (v.detailBusy || v.detailPromoteBehind)) {
            rec.step(1); m++
        }
        rec.step(24)
        rec.end()

        // 判据：退出后的最后 20 帧不得出现大封面块（≥250px）——悬停的飞行层就是一块
        // 624×624 品红。歌手页自己的专辑卡是 212，不会被算进来。
        val tail = rec.frames.drop((rec.frames.size - 20).coerceAtLeast(0))
        var worst = -1
        var worstF = -1
        tail.forEachIndexed { i, b ->
            val f = rec.frames.size - tail.size + i
            val big = findBlocks(b, 0xFFFF00FF.toInt(), 60, 400)
                .filter { minOf(it.w, it.h) >= 250 }
            if (big.isNotEmpty() && worst < 0) { worst = big.size; worstF = f }
        }
        println(
            "STARTFLASH EX 结束态 opened=${v.openedDetail?.type} ret=${v.playerReturnToExistingDetail} " +
                "frames=${rec.frames.size} 悬停大封面帧=$worstF",
        )
        assertTrue(
            "退出后封面悬停：f=$worstF 仍画着大封面块（共享飞行层 active 卡死）",
            worst < 0,
        )
        rec.frames.forEach { it.recycle() }
        rec.frames.clear()
    }

    /**
     * 同上悬停问题的**打断版**：点封面后 3–4 帧内立即返回。共享飞行层在这条路径上
     * 会先武装（active=true）再等落点/等滚回顶部才起飞（started=true）；武装与起飞
     * 之间被打断、且没有任何一条退出路径清掉 active ⇒ 层以 p=0 永久悬停在播放页
     * 封面原位（用户 18:23 截图）。两条入口各来一次：反向（专辑已开）与前向（从歌手
     * 页面上的播放页点封面开专辑）。
     */
    @Test
    fun 点封面后立即返回_不得留下悬停封面() {
        val v = boot()
        val marker = Fixtures.seed(ctx, v)
        rule.waitForIdle()
        val track = v.tracksRaw.firstOrNull {
            com.shiyin.music.data.albumKeyOf(it.album, it.artist, it.albumId) == marker.albumKey
        }
        assertTrue("夹具专辑没有曲目", track != null)
        track!!

        fun settleAll(tag: String) {
            var n = 0
            while (n < 400) {
                rule.mainClock.advanceTimeByFrame(); n++
                if (!v.detailBusy && !v.detailPromoteBehind && n > 30) break
            }
            repeat(20) { rule.mainClock.advanceTimeByFrame() }
            runCatching { rule.waitForIdle() }
            println("STARTFLASH IT settle($tag) opened=${v.openedDetail?.type} ret=${v.playerReturnToExistingDetail} open=${v.playerOpen}")
        }

        fun assertNoStuckCover(tag: String) {
            val view = rule.activity.window.decorView
            val bmp = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
            val canvas = android.graphics.Canvas(bmp)
            rule.runOnUiThread { view.draw(canvas) }
            val big = findBlocks(bmp, 0xFFFF00FF.toInt(), 60, 400).filter { minOf(it.w, it.h) >= 250 }
            println(
                "STARTFLASH IT [$tag] 大封面块=${big.size} " +
                    big.joinToString(" | ") { "(%.0f,%.0f %dx%d)".format(it.cx, it.cy, it.w, it.h) },
            )
            bmp.recycle()
            assertTrue("$tag：返回后大封面仍悬停（${big.size} 块）", big.isEmpty())
        }

        fun closeDetailUntilGone(tag: String) {
            rule.runOnUiThread { v.requestCloseDetail() }
            settleAll(tag)
            // back 落在 detailBusy/飞行中会被拒 —— 用户快速连按也会再按，这里补按直到真关掉。
            var guard = 0
            while (guard < 4 && v.openedDetail != null) {
                guard++
                rule.runOnUiThread { v.requestCloseDetail() }
                settleAll("$tag-retry$guard")
            }
        }

        // ── 变体 1：专辑已开（反向往回）→ 点封面后 3 帧立即返回 ─────────────────
        rule.runOnUiThread {
            v.libChip = "albums"; v.tab = com.shiyin.music.Tab.Library
            v.openLibraryAlbumDetail(
                marker.albumKey,
                com.shiyin.music.ui.libFlightKey("album:${marker.albumKey}"),
            )
        }
        rule.waitUntil(30_000) {
            v.openedDetail?.type == com.shiyin.music.ui.DetailType.Album && !v.detailBusy
        }
        rule.waitForIdle()
        rule.runOnUiThread { v.play(track.id); v.playerOpen = true }
        var w = 0
        while (w < 300 && v.playerCoverRectScreen == null) {
            rule.mainClock.advanceTimeByFrame(); w++
        }
        repeat(6) { rule.mainClock.advanceTimeByFrame() }
        rule.runOnUiThread { v.startPlayerCoverFlight(track.id, marker.albumKey) }
        repeat(3) { rule.mainClock.advanceTimeByFrame() }
        closeDetailUntilGone("V1")
        assertNoStuckCover("反向-立即返回")

        // 归位：把播放页关掉、回到干净页面。
        rule.runOnUiThread {
            if (v.playerOpen) v.playerCloseRitual?.invoke()
            if (v.openedDetail != null) v.requestCloseDetail()
        }
        settleAll("V1-clean")

        // ── 变体 2：从歌手页的播放页点封面（前向开专辑）→ 立即返回 ─────────────
        val artistName = com.shiyin.music.data.MediaScanner.splitArtists(track.artist).singleOrNull()
        rule.runOnUiThread { v.goArtistOf(track.id) }
        rule.waitUntil(30_000) {
            v.openedDetail?.type == com.shiyin.music.ui.DetailType.Artist && !v.detailBusy
        }
        runCatching { rule.waitForIdle() }
        rule.runOnUiThread { v.play(track.id); v.playerOpen = true }
        var w2 = 0
        while (w2 < 300 && v.playerCoverRectScreen == null) {
            rule.mainClock.advanceTimeByFrame(); w2++
        }
        repeat(6) { rule.mainClock.advanceTimeByFrame() }
        println("STARTFLASH IT V2 artist=${artistName} opened=${v.openedDetail?.flightKey}")
        rule.runOnUiThread { v.startPlayerCoverFlight(track.id, marker.albumKey) }
        repeat(3) { rule.mainClock.advanceTimeByFrame() }
        closeDetailUntilGone("V2")
        assertNoStuckCover("前向-立即返回")
    }

    /**
     * 2026-12-10 用户复报④（截图：两颗返回键 + 两个 Dirty Moss 叠在一起）：
     * 歌手页展开「专辑」列表子页时元素混乱。根因：歌手页的返回键（z=10）与标题（z=5/8.5）
     * 在覆盖层模式下通过 renderInSharedTransitionScopeOverlay 画在共享 overlay 里，
     * **不吃**父页容器 -0.3w×列表进度的位移 —— 子页滑上来后，父页这两件顶层元素原地
     * 不动，与子页自己的返回键/标题重叠。
     *
     * 判据（探针）：列表展开并落定后，artist:back 与 detail:title 的最后一帧 alpha
     * 必须让位到 ~0；画面判据：父标题原区域不得再有文字（深色像素占比 < 0.3%）。
     */
    @Test
    fun 歌手页展开专辑列表_父页返回键与标题必须让位() {
        val v = boot()
        val marker = Fixtures.seed(ctx, v)
        rule.waitForIdle()
        val track = v.tracksRaw.firstOrNull {
            com.shiyin.music.data.albumKeyOf(it.album, it.artist, it.albumId) == marker.albumKey
        }
        assertTrue("夹具专辑没有曲目", track != null)
        val artistName = com.shiyin.music.data.MediaScanner.splitArtists(track!!.artist).singleOrNull()
        assertTrue("夹具曲目不是单歌手", artistName != null)

        rule.runOnUiThread { v.openArtistDetailDirect(artistName!!) }
        rule.waitUntil(30_000) {
            v.openedDetail?.type == com.shiyin.music.ui.DetailType.Artist && !v.detailBusy
        }
        runCatching { rule.waitForIdle() }

        val rec = MotionRecorder(rule, out, "AL", mainView = { rule.activity.window.decorView })
        rec.begin()
        rec.step(6)
        rule.runOnUiThread { v.artistAlbumListOpen = true }
        rec.step(90) // spring 落定
        rec.end()

        val back = rec.series("artist:back").lastOrNull()
        val title = rec.series("detail:title").lastOrNull()
        println("STARTFLASH AL back=${back?.values} title=${title?.values}")
        val backA = back?.values?.get("alpha") ?: 1f
        val titleA = title?.values?.get("alpha") ?: 1f
        assertTrue("父页返回键没有让位：alpha=%.2f".format(backA), backA < 0.05f)
        assertTrue("父页标题没有让位：alpha=%.2f".format(titleA), titleA < 0.05f)

        // 关闭列表后父页必须完整复位（防"让位后没人复位/位移卡住"——用户复报⑤
        // 第二张图：歌手名被推出屏幕左缘、只剩 "Moss"）。归位判据用**画面**：
        // 展开态大标题的左缘必须回到正常边距（≈32px），而不是被 -0.3w 推到 0。
        // （探针不可用：让位期间该层按语义根本不组合，恢复后也拿不到连续行。）
        rule.runOnUiThread { v.closeArtistAlbumList() }
        rec.step(100)
        rec.end()
        val last = rec.frames.last()
        // 标题在写真上是**白字**（cyan 底 lum≈178，白 lum≈255）——按近白找字形左缘。
        var firstLightX = -1
        for (y in 470 until 550) {
            for (x in 0 until 300) {
                val p = last.getPixel(x, y)
                val r = p shr 16 and 0xFF; val g = p shr 8 and 0xFF; val b = p and 0xFF
                if (r > 230 && g > 230 && b > 230) {
                    if (firstLightX < 0 || x < firstLightX) firstLightX = x
                }
            }
        }
        println("STARTFLASH AL 关闭后标题左缘 x=$firstLightX")
        assertTrue(
            "关闭列表后歌手名没有复位：标题左缘 x=$firstLightX（0≈被 -0.3w 推出屏）",
            firstLightX in 8..90,
        )

        rec.frames.forEach { it.recycle() }
        rec.frames.clear()
    }

    /**
     * 2026-12-10 用户要求：歌手页点专辑卡进专辑，**返回时封面要落回专辑卡**
     * （此前只飞名字）。判据：退出窗口内必须出现中间尺寸（150–440px）的品红封面块
     * —— 卡片缩略图约 112、详情封面约 480；修复前封面不会出现在这两者之间
     * （不飞：480 → 112 直接跳）。
     */
    @Test
    fun 歌手页进专辑返回_封面必须落回专辑卡() {
        val v = boot()
        val marker = Fixtures.seed(ctx, v)
        rule.waitForIdle()
        val track = v.tracksRaw.firstOrNull {
            com.shiyin.music.data.albumKeyOf(it.album, it.artist, it.albumId) == marker.albumKey
        }
        assertTrue("夹具专辑没有曲目", track != null)
        val artistName = com.shiyin.music.data.MediaScanner.splitArtists(track!!.artist).singleOrNull()
        assertTrue("夹具曲目不是单歌手", artistName != null)

        rule.runOnUiThread { v.openArtistDetailDirect(artistName!!) }
        rule.waitUntil(30_000) {
            v.openedDetail?.type == com.shiyin.music.ui.DetailType.Artist && !v.detailBusy
        }
        runCatching { rule.waitForIdle() }
        // 复刻用户路径：歌手页 →「专辑」列表子页 → 点列表里的专辑行。
        // 行缩略图（56dp）在组合时登记 flightSrcRects —— 返回飞行就落回这张卡。
        rule.runOnUiThread { v.artistAlbumListOpen = true }
        repeat(50) { rule.mainClock.advanceTimeByFrame() }
        runCatching { rule.waitForIdle() }
        rule.runOnUiThread { v.openAlbumFromArtistFlight(marker.albumKey) }
        rule.waitUntil(30_000) {
            v.openedDetail?.type == com.shiyin.music.ui.DetailType.Album && !v.detailBusy
        }
        runCatching { rule.waitForIdle() }

        val rec = MotionRecorder(rule, out, "RB", mainView = { rule.activity.window.decorView })
        rec.begin()
        rec.step(8)
        println(
            "STARTFLASH RB 键集=" + v.flightSrcRects.keys.joinToString(",") +
                " 关页key=" + v.openedDetail?.flightKey,
        )
        rule.runOnUiThread { v.requestCloseDetail() }
        var n = 0
        while (n < 150 && (v.detailBusy || v.detailPromoteBehind)) {
            rec.step(1); n++
        }
        rec.step(20)
        rec.end()

        var midFrames = 0
        var maxW = 0f
        rec.frames.forEachIndexed { i, b ->
            val blocks = findBlocks(b, 0xFFFF00FF.toInt(), 60, 400)
                .filter { minOf(it.w, it.h) >= 60 }
            val desc = blocks.joinToString(" | ") { "(%.0f,%.0f %dx%d)".format(it.cx, it.cy, it.w, it.h) }
            if (i % 2 == 0) println("BLOCKS RB f=%02d n=%d %s".format(i, blocks.size, desc))
            if (i % 4 == 0) {
                val st = stat(i, b)
                println("STARTFLASH RBEXIT cream f=%02d %.3f".format(i, st.creamR))
            }
            if (i < 4) return@forEachIndexed // 起飞前的静止态
            val mid = blocks.any { minOf(it.w, it.h).toFloat() in 150f..440f }
            if (mid) midFrames++
            blocks.forEach { maxW = maxOf(maxW, minOf(it.w, it.h).toFloat()) }
        }
        // 操作栏（⋮ 随机 ▶）时间线：退出段任何时刻都必须可见（用户：落地后闪一下）。
        rec.series("artist:btn").forEach { r ->
            println("BTN f=%02d alpha=%.2f".format(r.frame, r.values["alpha"] ?: -1f))
        }
        println("STARTFLASH RB midFrames=$midFrames maxCover=${"%.0f".format(maxW)} clickedAt=8")
        assertTrue(
            "返回时封面没有落回动画：中间尺寸帧=$midFrames（修复前封面从 480 直接跳到 112）",
            midFrames >= 3,
        )
        rec.frames.forEach { it.recycle() }
        rec.frames.clear()
    }

    /**
     * 用户复报⑦：专辑列表行点进专辑，**起飞时源位底部有黑色框框**。
     * 此前只测了返回方向，进入方向从未逐帧取证。这里走**真实点击**（点列表行
     * 的文字节点，事件走行的 clickable，与手指一致），录进入全程：
     * 每帧统计"近黑大块"（连通域，≥40×40）—— 黑框会在起飞帧暴露位置与尺寸。
     */
    @Test
    fun 专辑列表行点进专辑_进入方向逐帧取证() {
        val v = boot()
        val marker = Fixtures.seed(ctx, v)
        rule.waitForIdle()
        val track = v.tracksRaw.firstOrNull {
            com.shiyin.music.data.albumKeyOf(it.album, it.artist, it.albumId) == marker.albumKey
        }
        assertTrue("夹具专辑没有曲目", track != null)
        val artistName = com.shiyin.music.data.MediaScanner.splitArtists(track!!.artist).singleOrNull()
        assertTrue("夹具曲目不是单歌手", artistName != null)

        rule.runOnUiThread { v.openArtistDetailDirect(artistName!!) }
        rule.waitUntil(30_000) {
            v.openedDetail?.type == com.shiyin.music.ui.DetailType.Artist && !v.detailBusy
        }
        runCatching { rule.waitForIdle() }
        rule.runOnUiThread { v.artistAlbumListOpen = true }
        repeat(50) { rule.mainClock.advanceTimeByFrame() }
        runCatching { rule.waitForIdle() }

        val rec = MotionRecorder(rule, out, "EN", mainView = { rule.activity.window.decorView })
        rec.begin()
        rec.step(4)
        // 真实点击：点列表行里的专辑名文字（maxLines=1 省略号，用子串匹配）。
        val clicked = runCatching {
            rule.onNodeWithText(
                track.album.take(10), substring = true, useUnmergedTree = true,
            ).performClick()
            true
        }.getOrDefault(false)
        println("STARTFLASH EN 真实点击=$clicked opened=${v.openedDetail?.flightKey}")
        var n = 0
        while (n < 200 && (v.detailBusy || com.shiyin.music.ui.Flight.t < 1f)) {
            rec.step(1); n++
        }
        rec.step(10)
        rec.end()

        // 近黑大块检测：起飞阶段源行位置若有"黑框"会以 ≥40×40 的连通域出现。
        rec.frames.forEachIndexed { i, b ->
            val blacks = findBlocks(b, 0xFF000000.toInt(), 48, 1600)
                .filter { it.w >= 40 && it.h >= 40 }
            if (blacks.isNotEmpty()) {
                println(
                    "BLACK %02d %s".format(
                        i,
                        blacks.joinToString(" | ") { "(%.0f,%.0f %dx%d)".format(it.cx, it.cy, it.w, it.h) },
                    ),
                )
            }
        }
        println("STARTFLASH EN done frames=${rec.frames.size}")
        rec.frames.forEach { it.recycle() }
        rec.frames.clear()
    }

    /**
     * 2026-12-10 回归（用户截图：首页点专辑，封面还在半空，专辑名/歌手名已经端坐在
     * 落点上）——进入块的隐藏条件被写成 `&& !fliesTitle`，把飞标题入口的真实标题
     * 提前显示了。判据：飞行中段（封面块 ≥300 且未落定）专辑标题区不得有**深墨**
     * （lum<70 —— 被奶油遮罩洗过的下层文字是浅灰，不会误伤）；落定后标题必须在位。
     */
    @Test
    fun 首页点专辑进入_落地前名字不得已在位() {
        val v = boot()
        val marker = Fixtures.seed(ctx, v)
        rule.waitForIdle()
        val track = v.tracksRaw.firstOrNull {
            com.shiyin.music.data.albumKeyOf(it.album, it.artist, it.albumId) == marker.albumKey
        }
        assertTrue("夹具专辑没有曲目", track != null)
        track!!

        rule.runOnUiThread {
            val key = "home-daily-aid:${track.albumId}"
            if (v.flightSrcRects[key] == null) {
                // 首页没有这张卡（推荐位随日期变）时退回最近播放 key。
                v.tab = com.shiyin.music.Tab.Home
            }
            val k = if (v.flightSrcRects[key] != null) key else "home-recent-aid:${track.albumId}"
            v.openHomeAlbumDetail(marker.albumKey, k)
        }
        val rec = MotionRecorder(rule, out, "HM", mainView = { rule.activity.window.decorView })
        rec.begin()
        var n = 0
        while (n < 200 && (v.detailBusy || com.shiyin.music.ui.Flight.t < 1f)) {
            rec.step(1); n++
        }
        rec.step(12)
        rec.end()

        // 标题区：先用**落定帧**测出真实标题的墨迹包围盒（x 30-520, y 650-950 内找
        // 近黑像素），再要求飞行中段这**同一个盒子**里没有墨迹 —— 飞行体途中经过
        // 别处不算违规，只有"端坐在落点上"才算（用户原话：没落地名字就在位置上了）。
        fun darkBox(b: Bitmap): IntArray? {
            var minX = Int.MAX_VALUE; var minY = Int.MAX_VALUE
            var maxX = -1; var maxY = -1
            for (y in 650 until 950) {
                for (x in 30 until 520) {
                    val p = b.getPixel(x, y)
                    val r = p shr 16 and 0xFF; val g = p shr 8 and 0xFF; val bl = p and 0xFF
                    if ((r * 299 + g * 587 + bl * 114) / 1000 < 70) {
                        if (x < minX) minX = x; if (x > maxX) maxX = x
                        if (y < minY) minY = y; if (y > maxY) maxY = y
                    }
                }
            }
            return if (maxX < 0) null else intArrayOf(minX, minY, maxX, maxY)
        }
        fun inkIn(b: Bitmap, box: IntArray): Int {
            var c = 0
            for (y in box[1] - 4..box[3] + 4) {
                if (y !in 0 until b.height) continue
                for (x in box[0] - 4..box[2] + 4) {
                    if (x !in 0 until b.width) continue
                    val p = b.getPixel(x, y)
                    val r = p shr 16 and 0xFF; val g = p shr 8 and 0xFF; val bl = p and 0xFF
                    if ((r * 299 + g * 587 + bl * 114) / 1000 < 70) c++
                }
            }
            return c
        }
        val restBox = darkBox(rec.frames.last())
        println(
            "STARTFLASH HM 落定标题盒=${restBox?.joinToString(",")} frames=${rec.frames.size}",
        )
        assertTrue("落定后没有找到专辑标题墨迹", restBox != null)
        var maxInk = 0
        var maxInkF = -1
        rec.frames.forEachIndexed { i, b ->
            // 只查飞行**前半程**（首 8 帧遮罩未铺满；后半程飞行体合法地接近落点）。
            if (i < 8 || i > rec.frames.size / 2) return@forEachIndexed
            val c = inkIn(b, restBox!!)
            if (c > maxInk) { maxInk = c; maxInkF = i }
        }
        println("STARTFLASH HM 前半程落点盒内最大墨迹=$maxInk @f=$maxInkF")
        assertTrue(
            "落地前专辑名已在落点：f=$maxInkF 落点盒内墨迹=$maxInk（飞行体此时还在半路）",
            maxInk <= 40,
        )
        rec.frames.forEach { it.recycle() }
        rec.frames.clear()
    }
}
