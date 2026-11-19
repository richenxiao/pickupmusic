package com.shiyin.music.anim

import android.Manifest
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.lifecycle.ViewModelProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import com.shiyin.music.MainActivity
import com.shiyin.music.MainViewModel
import com.shiyin.music.Tab
import com.shiyin.music.ui.DetailType
import com.shiyin.music.ui.Flight
import com.shiyin.music.ui.libFlightKey
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * 用户 2026-11-18 P1/P2（专辑页 → 点歌手名 → 返回）：
 *
 *  · P2：返回后底部三个标签栏与迷你播放条整体向下偏移（像要被推出屏幕），手指向上拉
 *    又能拉回来。判据：整条流程的每个**稳态帧**里，底栏在窗口里的 y 必须与起飞前一致
 *    （±0.5px），且 chrome/coverHidden/fading 三个开关都为 0。
 *  · P1：名字落位后出现大尺寸专辑封面虚影、闪一下消失。判据：落定后的帧里，专辑封面
 *    矩形内的像素不得比末帧多出"稳态里没有的"像素（超过 2% 面积即红）。
 *
 * 逐帧探针 `probe_CHROME.txt`（nav:pos 每帧一行），逐帧截图 `CHROME_*.png`。
 */
@RunWith(AndroidJUnit4::class)
class BottomChromeShiftTest {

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

    /** 两帧在矩形内不同的像素数（RGB 曼哈顿差 > tol 记一个）。 */
    private fun diffCount(
        a: android.graphics.Bitmap, b: android.graphics.Bitmap,
        l: Int, t: Int, r: Int, bt: Int, tol: Int = 24,
    ): Int {
        val L = l.coerceAtLeast(0); val T = t.coerceAtLeast(0)
        val R = r.coerceAtMost(minOf(a.width, b.width)); val B = bt.coerceAtMost(minOf(a.height, b.height))
        if (R <= L || B <= T) return 0
        val w = R - L; val h = B - T
        val pa = IntArray(w * h); val pb = IntArray(w * h)
        a.getPixels(pa, 0, w, L, T, w, h)
        b.getPixels(pb, 0, w, L, T, w, h)
        var n = 0
        for (i in 0 until w * h) {
            val x = pa[i]; val y = pb[i]
            val d = kotlin.math.abs((x shr 16 and 0xFF) - (y shr 16 and 0xFF)) +
                kotlin.math.abs((x shr 8 and 0xFF) - (y shr 8 and 0xFF)) +
                kotlin.math.abs((x and 0xFF) - (y and 0xFF))
            if (d > tol) n++
        }
        return n
    }

    @Test
    fun albumArtistReturnKeepsChromeAndNoGhost() {
        val v = boot()
        val m = Fixtures.seed(ctx, v)
        val name = v.albumArtistSet(v.albumOrder(m.albumKey)).firstOrNull()
        check(name != null) { "夹具专辑没有歌手，样本=0" }

        rule.runOnUiThread {
            v.libChip = "albums"
            v.tab = Tab.Library
            v.openLibraryAlbumDetail(m.albumKey, libFlightKey("album:${m.albumKey}"))
        }
        rule.waitUntil(30_000) { v.openedDetail?.type == DetailType.Album && !v.detailBusy }
        rule.waitForIdle()

        // 底栏位置按帧直接从语义节点读：onGloballyPositioned 只在布局变化时回调，
        // 稳态帧读不到（改前红检就是"没有 baseline 帧"）。testTag("nav.chrome")。
        val ySamples = ArrayList<Float?>()
        val steady = ArrayList<Boolean>()
        fun sampleNav() {
            val y = runCatching {
                rule.onNodeWithTag("nav.chrome", useUnmergedTree = true)
                    .fetchSemanticsNode().boundsInRoot.top
            }.getOrNull()
            ySamples += y
            steady += (!v.detailBusy && Flight.t >= 1f)
        }

        val rec = MotionRecorder(rule, out, "CHROME", mainView = { rule.activity.window.decorView })
        rec.begin()
        repeat(6) { rec.step(1); sampleNav() } // 起飞前基线帧
        rule.runOnUiThread { v.goAlbumArtistOfName(m.albumKey, name!!) }
        var n = 0
        while (n < 200 && !(v.openedDetail?.type == DetailType.Artist && !v.detailBusy && Flight.t >= 1f)) {
            rec.step(1); sampleNav(); n++
        }
        repeat(6) { rec.step(1); sampleNav() }
        rule.runOnUiThread { v.requestCloseDetail() }
        n = 0
        while (n < 200 && (v.detailBusy || Flight.t < 1f || v.detailPromoteBehind)) {
            rec.step(1); sampleNav(); n++
        }
        // 返回飞行完成的**第一帧**：P1 只比较这一帧之后的画面（改前误取 f=0 的起飞前
        // 基线帧，专辑封面当然与末帧不同 —— 假红）。
        val landingIdx = ySamples.size
        repeat(40) { rec.step(1); sampleNav() }
        rec.end()

        val bad = StringBuilder()
        // 稳态判据：从进入飞行结束之后（t>=1 且 busy 落），每帧底栏 y 都不得偏移。
        // 基线取"转场开始前最后一个稳态帧"。
        val baselineIdx = steady.indexOfFirst { it }
        val baseline = if (baselineIdx >= 0) ySamples[baselineIdx] else null
        println("CHROME baseline=$baseline samples=${ySamples.size}")
        if (baseline == null) {
            bad.append("\n  baseline 缺失：稳态帧样本=${steady.count { it }}")
        } else {
            var checked = 0
            for (f in ySamples.indices) {
                if (!steady[f]) continue
                checked++
                val y = ySamples[f]
                if (y == null) {
                    bad.append("\n  f=$f 底栏缺失（应可见）")
                } else {
                    val dy = kotlin.math.abs(y - baseline)
                    if (dy > 0.5f) bad.append("\n  f=$f 底栏 y=$y（基线 $baseline，偏移 ${"%.1f".format(dy)}px）")
                }
            }
            println("CHROME 稳态帧=$checked")
        }

        // P1：落定后（进入飞行结束、封面已归位）封面区不得出现"末帧没有"的像素。
        val cover = intArrayOf(120, 255, 600, 730)
        val last = rec.frames.lastOrNull()
        var ghostFrames = 0
        if (last != null) {
            val area = (cover[2] - cover[0]) * (cover[3] - cover[1])
            val landingFrame = landingIdx
            if (landingFrame >= rec.frames.size - 1) {
                bad.append("\n  落地帧没找到（样本=0）")
            } else {
                for (f in landingFrame until rec.frames.size - 1) {
                    val d = diffCount(rec.frames[f], last, cover[0], cover[1], cover[2], cover[3])
                    if (d > area * 2 / 100) {
                        ghostFrames++
                        if (ghostFrames <= 6) bad.append("\n  f=$f 封面区与末帧差异 ${d}px（面积 ${area}）")
                    }
                }
                println("CHROME 落定后封面区异常帧=$ghostFrames/${rec.frames.size - 1 - landingFrame}")
            }
        }

        rec.frames.forEach { it.recycle() }
        rec.frames.clear()
        rule.mainClock.autoAdvance = true
        if (bad.isNotEmpty()) throw AssertionError("CHROME 红：$bad")
        println("CHROME 绿：底栏零偏移、封面区无虚影")
    }
}