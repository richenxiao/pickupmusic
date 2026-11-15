package com.shiyin.music.anim

import android.Manifest
import android.graphics.Bitmap
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.test.junit4.createAndroidComposeRule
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
import kotlin.math.abs

/**
 * 2026-11-16 歌手名飞行**证据采集（只测不改）**：
 *  ① 逐帧字重/颜色是否连续：细/粗两层 alpha（text:title:scale 的 lightA/heavyA）
 *     与飞行体颜色（text:title 的 cr/cg/cb）在整段飞行里单调、无回跳，给出最大单帧步长；
 *  ② 起点字重影帧数：飞行体停在起点附近（p≤0.05）时，起点名字矩形内的墨量与
 *     静止态基线的比值；>1.05 计一帧重影（两份同色字叠画）。
 *
 * 进入与退出各测一遍（专辑页 → 歌手页 → 返回）。
 */
@RunWith(AndroidJUnit4::class)
class ArtistFlightEvidenceTest {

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

    /** 矩形内墨量（连续量，不受抗锯齿阈值影响）。 */
    private fun ink(bmp: Bitmap, r: Rect): Float {
        val l = r.left.toInt().coerceAtLeast(0)
        val t = r.top.toInt().coerceAtLeast(0)
        val rr = r.right.toInt().coerceAtMost(bmp.width)
        val bb = r.bottom.toInt().coerceAtMost(bmp.height)
        if (rr <= l || bb <= t) return 0f
        val w = rr - l; val h = bb - t
        val px = IntArray(w * h)
        bmp.getPixels(px, 0, w, l, t, w, h)
        var m = 0f
        for (p in px) {
            val s = (p shr 16 and 0xFF) + (p shr 8 and 0xFF) + (p and 0xFF)
            m += (691 - s).coerceAtLeast(0)
        }
        return m
    }

    private fun capture(): Bitmap {
        val view = rule.activity.window.decorView
        var bmp: Bitmap? = null
        rule.runOnUiThread {
            bmp = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
            view.draw(android.graphics.Canvas(bmp!!))
        }
        return bmp!!
    }

    private data class Stats(
        val weight: String,
        val color: String,
        val ghost: String,
    )

    /** 同一帧同一 key 可能因多次绘制写多行，取每帧最后一行。 */
    private fun lastPerFrame(rec: MotionRecorder, key: String): List<AnimProbe.Row> {
        val m = LinkedHashMap<Int, AnimProbe.Row>()
        rec.rows.filter { it.key == key }.forEach { m[it.frame] = it }
        return m.values.sortedBy { it.frame }
    }

    private fun analyze(
        rec: MotionRecorder,
        originRect: Rect,
        baseline: Float,
        originAtEnd: Boolean,
    ): Stats {
        // ── 字重：两层 alpha 各自单调（方向由首末帧决定，进入/退出相反） ──
        val scaleRows = lastPerFrame(rec, "text:title:scale")
        fun layerBack(name: String): Pair<Float, Float> {
            val vs = scaleRows.mapNotNull { it.values[name] }
            if (vs.size < 2) return 0f to 0f
            val dir = if (vs.last() >= vs.first()) 1f else -1f
            var back = 0f
            var maxStep = 0f
            for (i in 1 until vs.size) {
                val d = (vs[i] - vs[i - 1]) * dir
                if (d < -0.001f) back = minOf(back, d)
                maxStep = maxOf(maxStep, abs(vs[i] - vs[i - 1]))
            }
            return back to maxStep
        }
        val (lightBack, lightMaxStep) = layerBack("lightA")
        val (heavyBack, heavyMaxStep) = layerBack("heavyA")
        val weight = "细体回跳=$lightBack 粗体回跳=$heavyBack 细体最大步=%.3f 粗体最大步=%.3f 样本=%d"
            .format(lightMaxStep, heavyMaxStep, scaleRows.size)

        // ── 颜色：逐帧相对终态的距离必须单调收敛（允许 1/255 噪声） ──
        val rows = lastPerFrame(rec, "text:title")
        var colorBack = 0f
        var colorMaxStep = 0f
        for (i in 1 until rows.size) {
            val c0 = rows[i - 1].values
            val c1 = rows[i].values
            val d = abs((c1["cr"] ?: 0f) - (c0["cr"] ?: 0f)) +
                abs((c1["cg"] ?: 0f) - (c0["cg"] ?: 0f)) +
                abs((c1["cb"] ?: 0f) - (c0["cb"] ?: 0f))
            colorMaxStep = maxOf(colorMaxStep, d)
        }
        val lastC = rows.lastOrNull()?.values
        val firstC = rows.firstOrNull()?.values
        if (firstC != null && lastC != null) {
            // 每帧应朝终点方向推进：只统计"往回走"的最大量（取每通道）
            for (i in 1 until rows.size) {
                val c0 = rows[i - 1].values
                val c1 = rows[i].values
                for (k in listOf("cr", "cg", "cb")) {
                    val v0 = c0[k] ?: 0f
                    val v1 = c1[k] ?: 0f
                    val end = lastC[k] ?: 0f
                    val toward = abs(end - v1)
                    val before = abs(end - v0)
                    val back = toward - before
                    if (back > 1f / 255f) colorBack = maxOf(colorBack, back)
                }
            }
        }
        val color = "颜色回跳=%.4f 最大单帧色差=%.4f 样本=%d"
            .format(colorBack, colorMaxStep, rows.size)

        // ── 起点重影：飞行体在起点附近（p≤0.05）时起点名字墨量 / 静止基线 ──
        var ghost = 0
        var maxRatio = 0f
        var originRows = 0
        for (f in 0 until rec.frames.size) {
            val p = rec.rows.lastOrNull { it.frame == f && it.key == "text:title" }?.values?.get("p")
                ?: continue
            // 进入：起点 = 专辑页名字（p 从 0 起）；退出：起点 = 写真大字（p 从 1 起）。
            val atOrigin = if (originAtEnd) p >= 0.95f else p <= 0.05f
            if (!atOrigin) continue
            originRows++
            val base = baseline.coerceAtLeast(1f)
            val r = ink(rec.frames[f], originRect) / base
            if (r > maxRatio) maxRatio = r
            if (r > 1.05f) ghost++
        }
        val ghostStr = "起点帧=$originRows 重影帧=$ghost 最大墨量比=%.3f 基线=%.0f"
            .format(maxRatio, baseline)
        return Stats(weight, color, ghostStr)
    }

    @Test
    fun flightContinuityEvidence() {
        val v = boot()
        val m = Fixtures.seed(ctx, v)
        val artists = v.libraryArtistEntries().map { it.key }
        val albumTracks = v.albumOrder(m.albumKey)
        val names = v.albumArtistSet(albumTracks)
        val name = names.firstOrNull() ?: run { println("AFE 红：夹具专辑没有歌手"); return }
        if (v.artistNameAnchor(name, com.shiyin.music.ui.ArtistRole.Album) == null) {
            rule.runOnUiThread {
                v.libChip = "albums"; v.tab = Tab.Library
                v.openLibraryAlbumDetail(m.albumKey, com.shiyin.music.ui.libFlightKey("album:${m.albumKey}"))
            }
            rule.waitUntil(30_000) { v.openedDetail?.type == com.shiyin.music.ui.DetailType.Album && !v.detailBusy }
            rule.waitForIdle()
        }
        val aRect = v.artistNameAnchor(name, com.shiyin.music.ui.ArtistRole.Album)?.rect
            ?: run { println("AFE 红：专辑页没有 $name 的锚点（artists=$artists）"); return }
        // 静止基线：起飞前的名字墨量。
        val baseBmp = capture()
        val baseline = ink(baseBmp, aRect)
        baseBmp.recycle()
        println("AFE 专辑=${m.albumKey} 歌手=$name 锚点=$aRect 基线墨量=%.0f".format(baseline))

        // ── 进入 ──
        val recIn = MotionRecorder(rule, out, "AFE_IN", mainView = { rule.activity.window.decorView })
        recIn.begin()
        recIn.step(2)
        rule.runOnUiThread { v.goAlbumArtistOfName(m.albumKey, name) }
        var n = 0
        var w0 = 0
        while (w0 < 40 && !v.detailBusy && com.shiyin.music.ui.Flight.t >= 1f) { recIn.step(1); w0++ }
        while (n < 160 && (v.detailBusy || com.shiyin.music.ui.Flight.t < 1f)) { recIn.step(1); n++ }
        recIn.step(8)
        val inStats = analyze(recIn, aRect, baseline, originAtEnd = false)
        println("AFE 进入 等起飞=$w0 帧 飞行=$n 帧 字重[${inStats.weight}] 颜色[${inStats.color}] 重影[${inStats.ghost}]")
        recIn.end()
        val inFrames = recIn.frames.size
        recIn.frames.forEach { it.recycle() }; recIn.frames.clear()

        // ── 退出 ──
        rule.waitForIdle()
        val hero = v.artistNameAnchor(name, com.shiyin.music.ui.ArtistRole.Hero)?.rect
            ?: run { println("AFE 红：歌手页没有 hero 锚点"); return }
        val heroBmp = capture()
        val heroBase = ink(heroBmp, hero)
        heroBmp.recycle()
        println("AFE hero=$hero 静止基线=%.0f".format(heroBase))
        val recOut = MotionRecorder(rule, out, "AFE_OUT", mainView = { rule.activity.window.decorView })
        recOut.begin()
        recOut.step(2)
        rule.runOnUiThread { v.requestCloseDetail() }
        var w1 = 0
        while (w1 < 40 && !v.detailBusy && com.shiyin.music.ui.Flight.t >= 1f) { recOut.step(1); w1++ }
        var m2 = 0
        while (m2 < 160 && (v.detailBusy || com.shiyin.music.ui.Flight.t < 1f ||
                v.openedDetail?.type != com.shiyin.music.ui.DetailType.Album)
        ) { recOut.step(1); m2++ }
        recOut.step(8)
        val outStats = analyze(recOut, hero, heroBase, originAtEnd = true)
        println("AFE 退出 等起飞=$w1 帧 飞行=$m2 帧 字重[${outStats.weight}] 颜色[${outStats.color}] 重影[${outStats.ghost}]")
        println("AFE 结论 进入帧=$inFrames 退出帧=${recOut.frames.size} 专辑=$aRect hero=$hero")
        recOut.end()
        recOut.frames.forEach { it.recycle() }; recOut.frames.clear()
        rule.mainClock.autoAdvance = true
        println("AFE 完")
    }
}
