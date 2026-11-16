package com.shiyin.music.anim

import android.Manifest
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.lifecycle.ViewModelProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import com.shiyin.music.MainActivity
import com.shiyin.music.MainViewModel
import com.shiyin.music.Tab
import com.shiyin.music.ui.AnimProbe
import com.shiyin.music.ui.components.ArtCache
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * 2026-11-16 真机反馈（占位封面）：无封面专辑的共享元素转场取证。
 *  ① 首页卡片封面 vs 专辑页封面：两条渲染路径与配色来源；
 *  ② 进入时封面是否飞（flight:state.art / detail:coverAlpha）；
 *  ③ 退出回首页、从专辑页切音乐库后是否有残留（像素差）。
 */
@RunWith(AndroidJUnit4::class)
class NoCoverFlightTest {

    @get:Rule(order = 0)
    val permission: GrantPermissionRule = GrantPermissionRule.grant(Manifest.permission.READ_MEDIA_AUDIO)

    @get:Rule(order = 1)
    val rule = createAndroidComposeRule<MainActivity>()

    private val ctx get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val out get() = File(ctx.getExternalFilesDir(null), "animshots").apply { mkdirs() }

    private fun pump(n: Int) = repeat(n) { rule.mainClock.advanceTimeByFrame() }

    /** PixelCopy 抓真实合成帧（view.draw 会丢掉共享转场 overlay 的 RenderNode 内容）。 */
    private fun grab(): Bitmap {
        val w = rule.activity.window
        val view = w.decorView
        val bmp = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        val latch = java.util.concurrent.CountDownLatch(1)
        val handler = android.os.Handler(android.os.Looper.getMainLooper())
        rule.runOnUiThread {
            android.view.PixelCopy.request(
                w, bmp,
                android.view.PixelCopy.OnPixelCopyFinishedListener { latch.countDown() },
                handler,
            )
        }
        latch.await(3, java.util.concurrent.TimeUnit.SECONDS)
        return bmp
    }

    private fun save(bmp: Bitmap, name: String) {
        File(out, name).outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        println("NCF 截图 $name")
    }

    /** [maxY] 用于把迷你播放条排除在"残留"判据外（进度/文案本来就一直在动）。 */
    private fun fullDiff(a: Bitmap, b: Bitmap, maxY: Int = Int.MAX_VALUE): Triple<Int, Int, IntArray> {
        var maxDiff = 0; var bad = 0
        var minx = a.width; var miny = a.height; var maxx = -1; var maxy = -1
        for (y in 0 until minOf(a.height, maxY)) for (x in 0 until a.width) {
            val p = a.getPixel(x, y); val q = b.getPixel(x, y)
            var d = 0
            for (sh in intArrayOf(0, 8, 16)) d = maxOf(d, kotlin.math.abs(((p shr sh) and 0xFF) - ((q shr sh) and 0xFF)))
            if (d > maxDiff) maxDiff = d
            if (d > 24) {
                bad++
                if (x < minx) minx = x; if (x > maxx) maxx = x
                if (y < miny) miny = y; if (y > maxy) maxy = y
            }
        }
        return Triple(maxDiff, bad, intArrayOf(minx, miny, maxx, maxy))
    }

    /** 区域内出现次数最多的颜色（占位封面的纯色底）。 */
    private fun dominantColor(bmp: Bitmap, l: Int, t: Int, r: Int, bo: Int): Int {
        val hist = HashMap<Int, Int>()
        for (y in t until bo) for (x in l until r) {
            val c = bmp.getPixel(x, y) or (0xFF shl 24)
            hist[c] = (hist[c] ?: 0) + 1
        }
        return hist.maxByOrNull { it.value }!!.key
    }

    /** `maxY` 以上与 [color] 相近（容差 [tol]）的像素数。 */
    private fun countColor(bmp: Bitmap, color: Int, maxY: Int, tol: Int = 4): Int {
        var n = 0
        for (y in 0 until minOf(bmp.height, maxY)) for (x in 0 until bmp.width) {
            val p = bmp.getPixel(x, y) or (0xFF shl 24)
            var d = 0
            for (sh in intArrayOf(0, 8, 16)) {
                d = maxOf(d, kotlin.math.abs(((p shr sh) and 0xFF) - ((color shr sh) and 0xFF)))
            }
            if (d <= tol) n++
        }
        return n
    }

    private fun tap(x: Float, y: Float) {
        val down = android.view.MotionEvent.obtain(0L, 0L, android.view.MotionEvent.ACTION_DOWN, x, y, 0)
        val up = android.view.MotionEvent.obtain(0L, 1L, android.view.MotionEvent.ACTION_UP, x, y, 0)
        rule.runOnUiThread {
            rule.activity.window.decorView.dispatchTouchEvent(down)
            rule.activity.window.decorView.dispatchTouchEvent(up)
        }
        down.recycle(); up.recycle()
    }

    @Test
    fun noCoverAlbumFlightEvidence() {
        Thread.sleep(1000)
        val v = ViewModelProvider(rule.activity)[MainViewModel::class.java]
        rule.runOnUiThread {
            v.finishScan()
            if (!v.hasMediaPermission) v.onPermissionGranted()
        }
        rule.waitForIdle()
        rule.waitUntil(60_000) { v.tracksRaw.isNotEmpty() }

        // 找一个**确实没有封面**的专辑（ArtCache 任何尺寸都取不到位图）。
        val noCover = v.tracksRaw
            .filter { it.albumId > 0 && it.album.isNotBlank() }
            .groupBy { it.albumId }
            .entries
            .firstOrNull { (_, ts) -> kotlinx.coroutines.runBlocking { ArtCache.load(ctx, ts.first(), 212) } == null }?.value?.first()
        if (noCover == null) {
            println("NCF 红：库里没有无封面专辑，样本数为 0 = 红灯")
            throw AssertionError("NCF 红：样本数为 0")
        }
        val albumKey = com.shiyin.music.data.albumKeyOf(noCover.album, noCover.artist, noCover.albumId)
        println("NCF 专辑=${noCover.album} key=$albumKey id=${noCover.albumId} track=${noCover.title}")

        // 放进最近播放，回到首页，用首页卡片作为入口。
        rule.runOnUiThread { v.play(noCover.id) }
        rule.waitForIdle()
        rule.runOnUiThread { v.tab = Tab.Home; v.refreshHomeRecentOrder() }
        rule.waitForIdle()
        AnimProbe.enabled = true
        rule.mainClock.autoAdvance = false
        pump(4)
        val base = grab(); save(base, "ncf_home_base.png")

        val card = rule.onNodeWithTag("home_album_home-recent-$albumKey")
        val node = runCatching { card.fetchSemanticsNode() }.getOrNull()
        if (node == null) {
            println("NCF 红：首页找不到该专辑卡片；改走 VM 打开（仍测飞行的 rest 路径）")
            rule.runOnUiThread { v.openAlbum(albumKey) }
        } else {
            runCatching { card.performScrollTo() }
            rule.waitForIdle()
            // 重新取一次基准（滚动后首页内容位置可能变）。
            rule.runOnUiThread { }
            pump(2)
            val pt = card.fetchSemanticsNode().boundsInWindow.center
            tap(pt.x, pt.y)
        }
        var sawPlaceholderFlight = false
        for (i in 1..64) {
            pump(1)
            val fs = AnimProbe.rows().lastOrNull { it.key == "flight:state" }?.values ?: emptyMap()
            val ca = AnimProbe.rows().lastOrNull { it.key == "detail:coverAlpha" }?.values ?: emptyMap()
            val fc = AnimProbe.rows().lastOrNull { it.key == "flight:cover" }?.values ?: emptyMap()
            val fp = AnimProbe.rows().lastOrNull { it.key == "flight:placeholder" }?.values ?: emptyMap()
            if (fs["fa"] == 1f && fs["ph"] == 1f && fs["art"] == 0f) sawPlaceholderFlight = true
            if (i == 8 || i == 16) println("NCF cover probe: cover=$fc ph=$fp")
            if (i % 4 == 0 || (fs["t1"] ?: 0f) < 1f) {
                println(
                    "NCF enter f=$i t=${fs["t1"]} armed=${fs["fa"]} art=${fs["art"]} ph=${fs["ph"]} ch=${fs["ch"]} " +
                        "coverAlpha=${ca["alpha"]}",
                )
            }
            if (i == 8 || i == 16 || i == 24) save(grab(), "ncf_enter_${i}f.png")
            if ((fs["t1"] ?: 0f) >= 1f && i > 8) break
        }
        // 进入收尾（stagger/busy 释放）必须在真实时钟下跑完，否则 close 会被 detailBusy 拒绝。
        rule.mainClock.autoAdvance = true
        rule.waitForIdle()
        rule.waitUntil(15_000) { !v.detailBusy }
        Thread.sleep(300)
        rule.waitForIdle()
        save(grab(), "ncf_album_landed.png")
        println("NCF landed opened=${v.openedDetail?.type}/${v.openedDetail?.id} busy=${v.detailBusy}")

        // 退出回首页：逐帧采样（真机观感是"退场中途停留很久"），并测总时长。
        val t0 = System.nanoTime()
        rule.runOnUiThread { v.requestCloseDetail() }
        println("NCF closeReq -> opened=${v.openedDetail} busy=${v.detailBusy}")
        val marks = longArrayOf(100, 300, 700, 1200, 1800, 2500)
        var mi = 0
        while (true) {
            val el = (System.nanoTime() - t0) / 1_000_000
            if (mi < marks.size && el >= marks[mi]) {
                save(grab(), "ncf_exit_${marks[mi]}ms.png")
                val fs = AnimProbe.rows().lastOrNull { it.key == "flight:state" }?.values ?: emptyMap()
                println("NCF exit @${el}ms t1=${fs["t1"]} art=${fs["art"]} ph=${fs["ph"]} ch=${fs["ch"]} busy=${v.detailBusy} opened=${v.openedDetail}")
                mi++
            }
            if (!v.detailBusy && el > 150) break
            if (el > 5000) { println("NCF 红：退出 5s 未完成"); break }
            Thread.sleep(30)
            rule.waitForIdle()
        }
        println("NCF exit 完成耗时=${(System.nanoTime() - t0) / 1_000_000}ms")
        Thread.sleep(400)
        rule.waitForIdle()
        val afterExit = grab(); save(afterExit, "ncf_after_exit.png")
        val (mx, bad, bb) = fullDiff(base, afterExit)
        // 迷你条以上区域（y<1200）必须与进入前逐像素一致；迷你条自身只因进度/文案
        // 变化产生差异，不计入残留。
        val (_, cleanBad, cleanBox) = fullDiff(base, afterExit, 1200)
        println("NCF exit 残留 maxDiff=$mx bad=$bad bbox=${bb.contentToString()} cleanBad=$cleanBad cleanBox=${cleanBox.contentToString()} opened=${v.openedDetail} busy=${v.detailBusy} tab=${v.tab}")
        AnimProbe.enabled = false
        // 进入必须由占位封面飞行体承载（无位图时 art=0/ph=1），且退出后不留残余。
        if (!sawPlaceholderFlight) throw AssertionError("NCF 红：进入飞行没有画占位封面（ph=1 从未出现）")
        if (cleanBad > 5_000) throw AssertionError("NCF 红：退出残留 cleanBad=$cleanBad cleanBox=${cleanBox.contentToString()}")
    }

    @Test
    fun tabSwitchKeepsNoAlbumGhost() {
        Thread.sleep(1000)
        val v = ViewModelProvider(rule.activity)[MainViewModel::class.java]
        rule.runOnUiThread {
            v.finishScan()
            if (!v.hasMediaPermission) v.onPermissionGranted()
        }
        rule.waitForIdle()
        rule.waitUntil(60_000) { v.tracksRaw.isNotEmpty() }
        val noCover = v.tracksRaw
            .filter { it.albumId > 0 && it.album.isNotBlank() }
            .groupBy { it.albumId }.entries
            .firstOrNull { (_, ts) -> kotlinx.coroutines.runBlocking { ArtCache.load(ctx, ts.first(), 212) } == null }?.value?.first()
        if (noCover == null) { println("NCTS 红：样本数为 0"); throw AssertionError("NCTS 红") }
        val albumKey = com.shiyin.music.data.albumKeyOf(noCover.album, noCover.artist, noCover.albumId)
        println("NCTS 专辑=${noCover.album}")
        rule.runOnUiThread { v.play(noCover.id); v.tab = Tab.Home; v.refreshHomeRecentOrder() }
        rule.waitForIdle()
        AnimProbe.enabled = true
        val card = rule.onNodeWithTag("home_album_home-recent-$albumKey")
        runCatching { card.performScrollTo() }
        rule.waitForIdle()
        val pt = card.fetchSemanticsNode().boundsInWindow.center
        tap(pt.x, pt.y)
        rule.waitForIdle()
        rule.waitUntil(15_000) { !v.detailBusy }
        Thread.sleep(300); rule.waitForIdle()
        val fs = AnimProbe.rows().lastOrNull { it.key == "flight:state" }?.values ?: emptyMap()
        println("NCTS 落定 tab=${v.tab} detailHome=${v.detailFor(Tab.Home)?.flightKey} ph=${fs["ph"]} art=${fs["art"]}")
        val base = grab(); save(base, "ncts_album_base.png")
        rule.onNodeWithTag("nav_library").performClick()
        println("NCTS 点击后同帧 tab=${v.tab} detailHome=${v.detailFor(Tab.Home)?.flightKey} busy=${v.detailBusy}")
        // 逐帧推进：历史采样只抓切换前后两帧（sleep 期间测试时钟不推进），
        // 看不到"专辑页随旧页滑出"的过程。这里按帧抓，coverPx 按帧判。
        // 用户拍板的行为：切页途中**专辑页整块跟着旧页滑走**（不能半路露出首页
        // 列表），落定后才丢弃。专辑大封面 ≈480×480≈23 万像素；首页小卡 ≈7.7 万。
        val coverColor = dominantColor(base, 220, 380, 500, 620)
        rule.mainClock.autoAdvance = false
        pump(2)
        val frames = LinkedHashMap<Int, Bitmap>()
        var albumSeenInSlide = false
        for (i in 1..30) {
            pump(1)
            val b = grab()
            frames[i] = b
            val n = countColor(b, coverColor, 1247)
            if (n >= 150_000) albumSeenInSlide = true
            if (i % 4 == 0 || i <= 3) {
                save(b, "ncts_f${i}.png")
                println(
                    "NCTS f=$i coverPx=$n tab=${v.tab} detailHome=${v.detailFor(Tab.Home)?.flightKey} " +
                        "detailLib=${v.detailFor(Tab.Library)?.flightKey} busy=${v.detailBusy}",
                )
            }
            if (i == 30 && n > 120_000) {
                throw AssertionError("NCTS 红：切页落定后专辑页还在屏上（coverPx=$n）")
            }
        }
        // 切页开头必须看到**整块专辑页**随旧页滑出（≈21 万像素）；露出首页列表时只有 8 万。
        if (!albumSeenInSlide) {
            throw AssertionError("NCTS 红：切页途中没有整块专辑页，旧页直接变回了首页列表")
        }
        rule.mainClock.autoAdvance = true
        rule.waitForIdle(); Thread.sleep(300); rule.waitForIdle()
        val after = grab(); save(after, "ncts_after.png")
        val (mx, bad, bb) = fullDiff(base, after)
        println("NCTS 切页后残留 maxDiff=$mx bad=$bad bbox=${bb.contentToString()} tab=${v.tab}")
        AnimProbe.enabled = false
        val (_, ghostBad, ghostBox) = fullDiff(base, frames.getValue(30))
        println("NCTS ghost@f30 bad=$ghostBad bbox=${ghostBox.contentToString()}")
        if (ghostBad < 100_000) throw AssertionError("NCTS 红：30 帧后画面仍是专辑详情页（bad=$ghostBad）")

        // ── 返回腿：在音乐库点「首页」回到首页 —— 首页必须干净：
        // 专辑详情页不得复活（切页时已丢弃），页面上不得再有它的痕迹。
        AnimProbe.enabled = true
        val t1 = System.nanoTime()
        rule.onNodeWithTag("nav_home").performClick()
        for (ms in longArrayOf(120, 300, 600)) {
            while ((System.nanoTime() - t1) / 1_000_000 < ms) Thread.sleep(10)
            save(grab(), "ncts_backhome_${ms}ms.png")
            println(
                "NCTS backHome @${ms}ms tab=${v.tab} detailHome=${v.detailFor(Tab.Home)?.flightKey} " +
                    "detailLib=${v.detailFor(Tab.Library)?.flightKey} busy=${v.detailBusy}",
            )
        }
        rule.waitForIdle(); Thread.sleep(500); rule.waitForIdle()
        val homeBack = grab(); save(homeBack, "ncts_backhome.png")
        AnimProbe.enabled = false
        if (v.detailFor(Tab.Home) != null || v.detailFor(Tab.Library) != null) {
            throw AssertionError("NCTS 红：回首页后详情还活着 detailHome=${v.detailFor(Tab.Home)?.flightKey}")
        }
        val (_, homeBad, homeBox) = fullDiff(base, homeBack)
        println("NCTS backHome 画面与专辑基准差 bad=$homeBad bbox=${homeBox.contentToString()}")
        if (homeBad < 100_000) throw AssertionError("NCTS 红：回首页后画面仍是专辑详情页（bad=$homeBad）")
    }

    @Test
    fun backButtonExitLeavesNoResidue() {
        Thread.sleep(1000)
        val v = ViewModelProvider(rule.activity)[MainViewModel::class.java]
        rule.runOnUiThread {
            v.finishScan()
            if (!v.hasMediaPermission) v.onPermissionGranted()
        }
        rule.waitForIdle()
        rule.waitUntil(60_000) { v.tracksRaw.isNotEmpty() }
        val noCover = v.tracksRaw
            .filter { it.albumId > 0 && it.album.isNotBlank() }
            .groupBy { it.albumId }.entries
            .firstOrNull { (_, ts) -> kotlinx.coroutines.runBlocking { ArtCache.load(ctx, ts.first(), 212) } == null }?.value?.first()
        if (noCover == null) { println("NCBK 红：样本数为 0"); throw AssertionError("NCBK 红") }
        val albumKey = com.shiyin.music.data.albumKeyOf(noCover.album, noCover.artist, noCover.albumId)
        println("NCBK 专辑=${noCover.album}")
        rule.runOnUiThread { v.play(noCover.id); v.tab = Tab.Home; v.refreshHomeRecentOrder() }
        rule.waitForIdle()
        AnimProbe.enabled = true
        val homeBase = grab(); save(homeBase, "ncbk_home_base.png")
        val card = rule.onNodeWithTag("home_album_home-recent-$albumKey")
        runCatching { card.performScrollTo() }
        rule.waitForIdle()
        val pt = card.fetchSemanticsNode().boundsInWindow.center
        tap(pt.x, pt.y)
        rule.waitForIdle()
        rule.waitUntil(15_000) { !v.detailBusy }
        Thread.sleep(300); rule.waitForIdle()
        save(grab(), "ncbk_album_landed.png")
        // 返回键：详情页左上角 38dp 圆形按钮（start=20dp, top=status+22dp）。
        // 直接点坐标（返回键无 testTag，且在共享 overlay 层里拿不到语义）。
        tap(93f, 189f)
        rule.waitForIdle()
        val t0 = System.nanoTime()
        for (ms in longArrayOf(16, 33, 50, 80, 120, 200, 300, 500, 800)) {
            while ((System.nanoTime() - t0) / 1_000_000 < ms) Thread.sleep(5)
            save(grab(), "ncbk_exit_${ms}ms.png")
            val fs = AnimProbe.rows().lastOrNull { it.key == "flight:state" }?.values ?: emptyMap()
            val fp = AnimProbe.rows().lastOrNull { it.key == "flight:placeholder" }?.values ?: emptyMap()
            println(
                "NCBK exit @${ms}ms fs=$fs phRow=$fp " +
                    "busy=${v.detailBusy} opened=${v.detailFor(Tab.Home)?.flightKey} tab=${v.tab}",
            )
        }
        rule.waitUntil(15_000) { !v.detailBusy }
        Thread.sleep(500); rule.waitForIdle()
        val after = grab(); save(after, "ncbk_after.png")
        val (mx, bad, bb) = fullDiff(homeBase, after)
        val (_, cleanBad, cleanBox) = fullDiff(homeBase, after, 1200)
        println("NCBK 退出残留 maxDiff=$mx bad=$bad bbox=${bb.contentToString()} cleanBad=$cleanBad cleanBox=${cleanBox.contentToString()} tab=${v.tab} albumKey=${v.albumKey}")
        AnimProbe.enabled = false
        if (cleanBad > 5_000) throw AssertionError("NCBK 红：退出残留 cleanBad=$cleanBad cleanBox=${cleanBox.contentToString()}")
    }

    @Test
    fun coverAlbumTabSwitchBaseline() {
        Thread.sleep(1000)
        val v = ViewModelProvider(rule.activity)[MainViewModel::class.java]
        rule.runOnUiThread {
            v.finishScan()
            if (!v.hasMediaPermission) v.onPermissionGranted()
        }
        rule.waitForIdle()
        rule.waitUntil(60_000) { v.tracksRaw.isNotEmpty() }
        val withArt = v.tracksRaw.filter { it.albumId > 0 && it.album.isNotBlank() }
            .groupBy { it.albumId }.entries
            .firstOrNull { (_, ts) -> kotlinx.coroutines.runBlocking { ArtCache.load(ctx, ts.first(), 212) } != null }?.value?.first()
        if (withArt == null) { println("NCFC 红：库里没有有封面专辑"); return }
        val albumKey = com.shiyin.music.data.albumKeyOf(withArt.album, withArt.artist, withArt.albumId)
        println("NCFC 专辑=${withArt.album}")
        rule.runOnUiThread { v.openAlbum(albumKey) }
        rule.waitForIdle(); rule.waitUntil(15_000) { !v.detailBusy }
        Thread.sleep(300); rule.waitForIdle()
        println("NCFC 点击前 tab=${v.tab} albumKey=${v.albumKey} detailLib=${v.detailFor(Tab.Library)?.flightKey} busy=${v.detailBusy}")
        val tt0 = System.nanoTime()
        rule.onNodeWithTag("nav_library").performClick()
        println("NCFC 点击后同帧 tab=${v.tab} albumKey=${v.albumKey} busy=${v.detailBusy}")
        for (ms in longArrayOf(60, 120, 200, 300, 450, 600, 800, 1000, 1400)) {
            while ((System.nanoTime() - tt0) / 1_000_000 < ms) Thread.sleep(10)
            val hits = runCatching { rule.onAllNodesWithText("音乐库").fetchSemanticsNodes().size }.getOrDefault(-1)
            val albHits = runCatching { rule.onAllNodesWithText(withArt.album).fetchSemanticsNodes().size }.getOrDefault(-1)
            println("NCFC tab @${ms}ms tab=${v.tab} albumKey=${v.albumKey} busy=${v.detailBusy} libTitle=$hits albTitle=$albHits")
            save(grab(), "ncfc_tab_${ms}ms.png")
        }
        rule.waitForIdle(); Thread.sleep(800); rule.waitForIdle()
        save(grab(), "ncfc_after_tab.png")
        println("NCFC 结束 tab=${v.tab} albumKey=${v.albumKey} busy=${v.detailBusy}")
    }
}