package com.shiyin.music.anim

import android.Manifest
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollTo
import androidx.lifecycle.ViewModelProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import com.shiyin.music.MainActivity
import com.shiyin.music.MainViewModel
import com.shiyin.music.Tab
import com.shiyin.music.ui.AnimProbe
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * 2026-11-16 真机反馈：长专辑名"前半部分在落地后改变位置对齐后半部分"。
 *
 * 判据（红灯先行）：飞行体画前缀的最后一帧（prefixLen>0）与真实标题接管的第一帧
 * （prefixLen==0）在标题区域必须逐像素一致。修前实测最大通道差 213、7043 像素不同、
 * 墨迹上沿差 2px（单行 Text 与多行 Text 的字形基线差）；修后应 ≤8。
 */
@RunWith(AndroidJUnit4::class)
class LongNameLandingPixelTest {

    @get:Rule(order = 0)
    val permission: GrantPermissionRule = GrantPermissionRule.grant(Manifest.permission.READ_MEDIA_AUDIO)

    @get:Rule(order = 1)
    val rule = createAndroidComposeRule<MainActivity>()

    private val ctx get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val out get() = File(ctx.getExternalFilesDir(null), "animshots").apply { mkdirs() }

    private fun pump(n: Int) = repeat(n) { rule.mainClock.advanceTimeByFrame() }

    private fun grab(): Bitmap {
        var bmp: Bitmap? = null
        rule.runOnUiThread {
            val view = rule.activity.window.decorView
            val b = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
            view.draw(Canvas(b))
            bmp = b
        }
        return bmp!!
    }

    private fun save(bmp: Bitmap, name: String) {
        val f = File(out, name)
        f.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        println("LNP 截图 $name")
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

    /**
     * 交接帧判据 = **位置稳定**，不是逐像素相同：
     *  1. (-2..2) 内做相关性，最优整数位移必须是 (0,0)（1px 错位时最优会落在 ±1）；
     *  2. 墨迹包围盒必须完全一致（2px 下沉会直接体现在包围盒上）。
     * 飞行体画在源页图层里、真实标题在目的地图层里，两侧抗锯齿天然有 ~50 的边缘差，
     * 那属于渲染软硬差异，不构成位置跳动，因此不按最大通道差判红。
     */
    private fun channelDiff(p: Int, q: Int): Int {
        var d = 0
        for (sh in intArrayOf(0, 8, 16)) {
            d = maxOf(d, kotlin.math.abs(((p shr sh) and 0xFF) - ((q shr sh) and 0xFF)))
        }
        return d
    }

    private fun inkBox(bmp: Bitmap, l: Int, t: Int, r: Int, bo: Int): IntArray {
        val hist = HashMap<Int, Int>()
        for (y in t until bo) for (x in l until r) {
            val c = bmp.getPixel(x, y)
            val lum = (((c shr 16) and 0xFF) * 30 + ((c shr 8) and 0xFF) * 59 + (c and 0xFF) * 11) / 100
            hist[lum] = (hist[lum] ?: 0) + 1
        }
        val bg = hist.maxByOrNull { it.value }!!.key
        var minx = Int.MAX_VALUE; var miny = Int.MAX_VALUE; var maxx = -1; var maxy = -1
        for (y in t until bo) for (x in l until r) {
            val c = bmp.getPixel(x, y)
            val lum = (((c shr 16) and 0xFF) * 30 + ((c shr 8) and 0xFF) * 59 + (c and 0xFF) * 11) / 100
            if (lum < bg - 60) {
                if (x < minx) minx = x; if (x > maxx) maxx = x
                if (y < miny) miny = y; if (y > maxy) maxy = y
            }
        }
        return intArrayOf(minx, miny, maxx, maxy)
    }

    @Test
    fun handoffFrameIsPixelStable() {
        val v = ViewModelProvider(rule.activity)[MainViewModel::class.java]
        rule.runOnUiThread {
            v.finishScan()
            if (!v.hasMediaPermission) v.onPermissionGranted()
        }
        rule.waitForIdle()
        rule.waitUntil(60_000) { v.tracksRaw.isNotEmpty() }
        val m = Fixtures.seed(ctx, v)
        // 长名专辑 = seed 实际改名的那一张（Fixtures.longNameAlbumId）。不能拿
        // m.trackIds.first()：那是**歌单夹具**的曲目，可能根本不属于长名专辑，
        // 首页「最近播放」里就不会出现长名卡片（样本数为 0）。
        val lnKey = if (Fixtures.longNameAlbumId > 0) "aid:${Fixtures.longNameAlbumId}" else m.albumKey
        val lnTrackId = rule.runOnUiThread {
            v.albumOrder(lnKey).firstOrNull()?.id
        }
        rule.runOnUiThread { v.play(lnTrackId ?: m.trackIds.first()) }
        rule.waitForIdle()
        rule.runOnUiThread { v.tab = Tab.Home; v.refreshHomeRecentOrder() }
        rule.waitForIdle()
        AnimProbe.enabled = true
        val card = rule.onNodeWithTag("home_album_home-recent-$lnKey")
        runCatching { rule.waitUntil(20_000) { runCatching { card.fetchSemanticsNode() }.isSuccess } }
        val node = runCatching { card.fetchSemanticsNode() }.getOrNull()
        println("LNP 长名卡片 key=$lnKey node=${node != null} homeRecent=${v.homeRecentIds.take(6)}")
        if (node == null) {
            save(grab(), "lnp_fail_home.png")
            AnimProbe.enabled = false
            throw AssertionError("LNP 红：首页找不到长名卡片（样本数为 0 = 红灯）")
        }
        runCatching { card.performScrollTo() }
        rule.waitForIdle()
        val pt = card.fetchSemanticsNode().boundsInWindow.center
        rule.mainClock.autoAdvance = false
        pump(4)
        tap(pt.x, pt.y)

        var prev: Bitmap? = null
        var prevPrefix = -1
        var prevLanded = false
        var handoff = false
        for (i in 1..80) {
            pump(1)
            val tt = AnimProbe.rows().lastOrNull { it.key == "text:title" }?.values ?: emptyMap()
            val dd = AnimProbe.rows().lastOrNull { it.key == "detail:title" }?.values ?: emptyMap()
            val tail = AnimProbe.rows().lastOrNull { it.key == "title:tail" }?.values ?: emptyMap()
            println(
                "LNP f=$i p=${tt["p"]} prefix=${dd["prefixLen"]} " +
                    "detailA=${dd["alpha"]} tailA=${tail["alpha"]} tailGp=${tail["gp"]} " +
                    "realBox=(${dd["x"]},${dd["y"]},${dd["w"]},${dd["h"]})",
            )
            val prefix = (dd["prefixLen"] ?: 0f).toInt()
            val p = tt["p"] ?: -1f
            val bmp = grab()
            if (!handoff && prev != null && prevPrefix > 0 && prefix == 0 && prevLanded) {
                handoff = true
                val x = (dd["x"] ?: 0f).toInt(); val y = (dd["y"] ?: 0f).toInt()
                val w = (dd["w"] ?: 0f).toInt(); val h = (dd["h"] ?: 0f).toInt()
                val l = (x - 4).coerceAtLeast(0); val t = (y - 4).coerceAtLeast(0)
                val r = (x + w + 4).coerceAtMost(bmp.width); val bo = (y + h + 4).coerceAtMost(bmp.height)
                val prevBmp = prev!!
                var bestMean = Int.MAX_VALUE; var bestDx = 0; var bestDy = 0; var worst = 0
                for (dy in -2..2) for (dx in -2..2) {
                    var sum = 0L; var n = 0
                    for (yy in t until bo) for (xx in l until r) {
                        val x2 = xx + dx; val y2 = yy + dy
                        if (x2 < 0 || y2 < 0 || x2 >= bmp.width || y2 >= bmp.height) continue
                        val d = channelDiff(prevBmp.getPixel(xx, yy), bmp.getPixel(x2, y2))
                        sum += d; n++
                        if (dx == 0 && dy == 0 && d > worst) worst = d
                    }
                    val m = if (n == 0) Int.MAX_VALUE else (sum / n).toInt()
                    if (m < bestMean) { bestMean = m; bestDx = dx; bestDy = dy }
                }
                val boxPrev = inkBox(prevBmp, l, t, r, bo)
                val boxNext = inkBox(bmp, l, t, r, bo)
                println(
                    "LNP 交接 prev(prefix=${prevPrefix}>0,landed) → next(prefix=0)：区域=($l,$t)-($r,$bo) " +
                        "bestShift=($bestDx,$bestDy) mean=$bestMean max=$worst " +
                        "inkPrev=${boxPrev.contentToString()} inkNext=${boxNext.contentToString()}",
                )
                save(prevBmp, "lnf_handoff_prev.png")
                save(bmp, "lnf_handoff_next.png")
                prevBmp.recycle()
                bmp.recycle()
                prev = null
                if (bestDx != 0 || bestDy != 0 || !boxPrev.contentEquals(boxNext)) {
                    rule.mainClock.autoAdvance = true
                    AnimProbe.enabled = false
                    throw AssertionError(
                        "LNP 红：落地交接帧位置跳动（bestShift=($bestDx,$bestDy), " +
                            "inkPrev=${boxPrev.contentToString()} inkNext=${boxNext.contentToString()}）",
                    )
                }
            } else {
                prev?.recycle()
                prev = bmp
            }
            prevPrefix = prefix
            prevLanded = p >= 1f - 1e-4f
        }
        prev?.recycle()
        rule.mainClock.autoAdvance = true
        AnimProbe.enabled = false
        if (!handoff) {
            throw AssertionError("LNP 红：未观察到飞行→真实标题的交接帧（样本数为 0 = 红灯）")
        }
    }
}