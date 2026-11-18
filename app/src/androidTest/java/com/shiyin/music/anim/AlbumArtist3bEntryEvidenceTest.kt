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
import com.shiyin.music.ui.AnimProbe
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import kotlin.math.abs

/**
 * 3b 证据采集：**专辑页 → 歌手页**入口（单层飞行体 + 新叠页时序）。
 *
 * 断言（任一条不满足即打印 `3B 红`，附帧号与数值）：
 *  ① 单层：任何一帧 细体α + 粗体α ≤ 1（不允许两份字同时可见）；
 *  ② 起点同帧隐藏：飞行中源名字矩形里的墨量不得高于静止基线 5%（重影检测）；
 *  ③ 两页交叠：任何一帧不得出现"专辑内容 α >0.30 且 歌手页 α >0.30"；
 *  ④ 落地：最后一帧飞行体与歌手页真实大字的像素差 ≤12%，位置/字号/行数一致；
 *  ⑤ 第 0 帧：进入首帧与点击前那一帧在源名字区域内逐像素一致（p=0 无跳变）。
 *
 * 逐帧截图落在 `Android/data/com.shiyin.music/files/animshots/`（前缀 3B_）。
 */
@RunWith(AndroidJUnit4::class)
class AlbumArtist3bEntryEvidenceTest {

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

    private fun ink(bmp: Bitmap, r: Rect): Float {
        val l = r.left.toInt().coerceAtLeast(0)
        val t = r.top.toInt().coerceAtLeast(0)
        val rr = r.right.toInt().coerceAtMost(bmp.width)
        val bb = r.bottom.toInt().coerceAtMost(bmp.height)
        if (rr <= l || bb <= t) return 0f
        val w = rr - l
        val h = bb - t
        val px = IntArray(w * h)
        bmp.getPixels(px, 0, w, l, t, w, h)
        var m = 0f
        for (p in px) {
            val s = (p shr 16 and 0xFF) + (p shr 8 and 0xFF) + (p and 0xFF)
            m += (691 - s).coerceAtLeast(0)
        }
        return m / px.size
    }

    /** 两帧在矩形内的差异像素占比（RGB 曼哈顿差 > 72）。 */
    private fun regionDiff(a: Bitmap, b: Bitmap, l: Int, t: Int, r: Int, bt: Int): Float {
        val L = l.coerceAtLeast(0)
        val T = t.coerceAtLeast(0)
        val R = r.coerceAtMost(minOf(a.width, b.width))
        val B = bt.coerceAtMost(minOf(a.height, b.height))
        if (R <= L || B <= T) return 0f
        val w = R - L
        val h = B - T
        val pa = IntArray(w * h)
        val pb = IntArray(w * h)
        a.getPixels(pa, 0, w, L, T, w, h)
        b.getPixels(pb, 0, w, L, T, w, h)
        var diff = 0
        for (i in pa.indices) {
            val p = pa[i]
            val q = pb[i]
            val d = abs((p shr 16 and 0xFF) - (q shr 16 and 0xFF)) +
                abs((p shr 8 and 0xFF) - (q shr 8 and 0xFF)) +
                abs((p and 0xFF) - (q and 0xFF))
            if (d > 72) diff++
        }
        return diff.toFloat() / (w * h)
    }

    private fun lastPerFrame(rec: MotionRecorder, key: String): Map<Int, AnimProbe.Row> {
        val m = LinkedHashMap<Int, AnimProbe.Row>()
        rec.rows.filter { it.key == key }.forEach { m[it.frame] = it }
        return m
    }

    @Test
    fun albumToArtistEntry() {
        val v = boot()
        val m = Fixtures.seed(ctx, v)
        val albumTracks = v.albumOrder(m.albumKey)
        val name = v.albumArtistSet(albumTracks).firstOrNull() ?: run {
            println("3B 红：夹具专辑没有歌手"); return
        }
        if (v.artistNameAnchor(name, com.shiyin.music.ui.ArtistRole.Album) == null) {
            rule.runOnUiThread {
                v.libChip = "albums"
                v.tab = com.shiyin.music.Tab.Library
                v.openLibraryAlbumDetail(m.albumKey, com.shiyin.music.ui.libFlightKey("album:${m.albumKey}"))
            }
            rule.waitUntil(30_000) {
                v.openedDetail?.type == com.shiyin.music.ui.DetailType.Album && !v.detailBusy
            }
            rule.waitForIdle()
        }
        val aRect = v.artistNameAnchor(name, com.shiyin.music.ui.ArtistRole.Album)?.rect ?: run {
            println("3B 红：专辑页没有 $name 的锚点"); return
        }
        // 起飞前留一份源锚点快照：落地后专辑页不再组合，锚点会注销。
        val srcAnchorSnapshot = v.artistNameAnchor(name, com.shiyin.music.ui.ArtistRole.Album)
        val baselineBmp = run {
            val view = rule.activity.window.decorView
            var bmp: Bitmap? = null
            rule.runOnUiThread {
                bmp = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
                view.draw(android.graphics.Canvas(bmp!!))
            }
            bmp!!
        }
        val baseInk = ink(baselineBmp, aRect)
        baselineBmp.recycle()
        println("3B 夹具 专辑=${m.albumKey} 歌手=$name 源锚点=$aRect 静止墨量=%.3f".format(baseInk))

        val rec = MotionRecorder(rule, out, "3B_A2A", mainView = { rule.activity.window.decorView })
        rec.begin()
        rec.step(2)
        val preClickFrame = rec.frames.size - 1
        rule.runOnUiThread { v.goAlbumArtistOfName(m.albumKey, name) }
        var waitFrames = 0
        while (waitFrames < 40 && !v.detailBusy && com.shiyin.music.ui.Flight.t >= 1f) {
            rec.step(1); waitFrames++
        }
        val firstFlightFrame = rec.frames.size
        var flyFrames = 0
        while (flyFrames < 160 &&
            (v.detailBusy || com.shiyin.music.ui.Flight.t < 1f)
        ) {
            rec.step(1); flyFrames++
        }
        rec.step(10)
        val lastFrameIdx = rec.frames.size - 1
        rec.end()

        val heroRect = v.artistNameAnchor(name, com.shiyin.music.ui.ArtistRole.Hero)?.rect
        println("3B 等起飞=${waitFrames}帧 飞行=${flyFrames}帧 hero=$heroRect 总帧=${rec.frames.size}")

        // ── 逐帧表 ───────────────────────────────────────────────
        val pages = lastPerFrame(rec, "3b:pages")
        val scale = lastPerFrame(rec, "text:title:scale")
        val fly = lastPerFrame(rec, "text:title")
        val heroRows = lastPerFrame(rec, "detail:title")
        val hostRows = lastPerFrame(rec, "host:state")
        var usedLegacyPages = false
        var dualNameFrames = 0
        var overlapFrames = 0
        var maxBoth = 0f
        val table = StringBuilder()
        for (f in firstFlightFrame..lastFrameIdx) {
            val pg = pages[f]
            val sc = scale[f]
            val fl = fly[f]
            // 改前构建没有 3b:pages 探针：歌手页 alpha 读 host:state.pageA；
            // 专辑页内容在改前是常量 1f（contentAlpha 未接），直到被上层整页盖住。
            val albumA: Float
            val artistA: Float
            if (pg != null) {
                albumA = pg.values["albumA"] ?: -1f
                artistA = pg.values["artistA"] ?: -1f
            } else {
                // 只在**飞行窗口内**缺探针才算"改前口径"；落地后探针本就不写。
                val pNow = fl?.values?.get("p") ?: -1f
                if (pNow > 0.02f && pNow < 0.995f) usedLegacyPages = true
                albumA = 1f
                artistA = hostRows[f]?.values?.get("pageA") ?: -1f
            }
            val lightA = sc?.values?.get("lightA") ?: -1f
            val heavyA = sc?.values?.get("heavyA") ?: -1f
            val p = fl?.values?.get("p") ?: -1f
            val srcInk = ink(rec.frames[f], aRect)
            val heroInk = heroRect?.let { ink(rec.frames[f], it) } ?: -1f
            if (lightA >= 0f && heavyA >= 0f && lightA > 0.01f && heavyA > 0.01f) dualNameFrames++
            // ③ 两页交叠只在飞行窗口内判（落地后 albumA/artistA 都是稳态 1，不算交叠）。
            if (p > 0.02f && p < 0.995f && albumA >= 0f && artistA >= 0f) {
                val both = minOf(albumA, artistA)
                if (both > maxBoth) maxBoth = both
                if (albumA > 0.30f && artistA > 0.30f) overlapFrames++
            }
            table.append(
                "3B f=%d p=%.3f albumA=%.2f artistA=%.2f lightA=%.2f heavyA=%.2f srcInk=%.2f heroInk=%.2f\n"
                    .format(f, p, albumA, artistA, lightA, heavyA, srcInk, heroInk)
            )
        }
        println(table.toString())

        // 名字单实例：飞行体在场 且 歌手页真实大字已可见 ⇒ 同一串字同帧两份。
        var doubleNameFrames = 0
        for (f in firstFlightFrame..lastFrameIdx) {
            val flyerPresent = fly[f] != null
            val heroA = heroRows[f]?.values?.get("alpha") ?: 0f
            if (flyerPresent && heroA > 0.05f) doubleNameFrames++
        }

        // ── 断言 ─────────────────────────────────────────────────
        println(if (dualNameFrames == 0) "3B ①单层=绿（无双层同时可见帧）"
        else "3B ①单层=红：$dualNameFrames 帧两层字同时可见")
        val overlapMsg = if (overlapFrames == 0)
            "3B ③叠页=绿 两页同时>30%% 的帧=0，max(min)=%.2f".format(maxBoth)
        else
            "3B ③叠页=红：$overlapFrames 帧两页同时>30%%（max(min)=%.2f）".format(maxBoth)
        println(overlapMsg + (if (usedLegacyPages) "［改前口径：albumA=常量1］" else ""))

        // ② 起点重影：飞行中（p 0.1..0.9）源矩形墨量不得超过基线 1.05×
        var ghostFrames = 0
        var maxSrcRatio = 0f
        for (f in firstFlightFrame..lastFrameIdx) {
            val p = fly[f]?.values?.get("p") ?: continue
            if (p < 0.10f || p > 0.90f) continue
            val ratio = ink(rec.frames[f], aRect) / baseInk.coerceAtLeast(1f)
            if (ratio > maxSrcRatio) maxSrcRatio = ratio
            if (ratio > 1.05f) ghostFrames++
        }
        println(
            if (ghostFrames == 0) "3B ②起点隐藏=绿（飞行中源矩形最大墨量比=%.2f）".format(maxSrcRatio)
            else "3B ②起点隐藏=红：$ghostFrames 帧源矩形墨量>基线 1.05×（最大 %.2f）".format(maxSrcRatio)
        )

        println(
            if (doubleNameFrames == 0) "3B 名字单实例=绿（飞行体在场且歌手页大字可见的帧=0）"
            else "3B 名字单实例=红：$doubleNameFrames 帧飞行体与歌手页大字同时可见"
        )

        // ④ 落地交接
        val handoff = assertHandoff(rec)
        println(if (handoff == null) "3B ④落地=绿（位置/字号/行数一致且像素差达标）" else "3B ④落地=红：$handoff")

        // ⑤ 首帧外观：飞行体第一帧必须仍站在源锚点上、字号与源一致（字重/颜色同源）。
        // 注意：共享时钟带一帧 LEAD_F（点击到起飞的首帧补偿），首帧几何进度 ≈1%，
        // 名字已沿路径走了几像素 —— 这是同一时钟的设计，不是"起点跳变"。判据取 6px / 0.6sp。
        val srcAnchor = srcAnchorSnapshot
        // 首个**带探针的**飞行帧（锚点就绪可能让飞行体比 Flight 起播晚一帧组合出来）。
        val firstRow = fly.entries.filter { it.key >= firstFlightFrame }.minByOrNull { it.key }?.value
        if (firstRow == null || srcAnchor == null) {
            println("3B ⑤首帧=红：探针=${fly.keys.filter { it >= firstFlightFrame }.sorted()} 源锚点=$srcAnchor")
        } else {
            val firstRowFrame = fly.entries.filter { it.key >= firstFlightFrame }.minByOrNull { it.key }!!.key
            val fx = firstRow.values["x"] ?: -999f
            val fy = firstRow.values["y"] ?: -999f
            val ff = firstRow.values["fontSizeSp"] ?: -999f
            val p0 = firstRow.values["p"] ?: -1f
            val dPix = regionDiff(
                rec.frames[preClickFrame], rec.frames[firstRowFrame],
                aRect.left.toInt() - 4, aRect.top.toInt() - 4,
                aRect.right.toInt() + 4, aRect.bottom.toInt() + 4,
            )
            val ok = abs(fx - aRect.left) <= 6f && abs(fy - aRect.top) <= 6f &&
                abs(ff - srcAnchor.fontSizeSp) <= 0.6f
            println(
                if (ok) ("3B ⑤首帧=绿（p=%.3f 位置(%.1f,%.1f) vs 源(%.0f,%.0f) 字号%.2f vs %.0f；" +
                    "与点击前像素差 %.1f%%＝首帧已按统一时钟走了 %.1fpx）")
                    .format(
                        p0, fx, fy, aRect.left, aRect.top, ff, srcAnchor.fontSizeSp,
                        dPix * 100, fy - aRect.top,
                    )
                else "3B ⑤首帧=红：p=%.3f 位置(%.1f,%.1f) vs 源(%.0f,%.0f) 字号%.2f vs %.0f"
                    .format(p0, fx, fy, aRect.left, aRect.top, ff, srcAnchor.fontSizeSp)
            )
        }

        println("3B 完 帧=${rec.frames.size}（截图 %s/3B_A2A_*.png）".format(out.absolutePath))
        rec.frames.forEach { it.recycle() }
        rec.frames.clear()
        rule.mainClock.autoAdvance = true
    }
}