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
import com.shiyin.music.data.albumKeyOf
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import kotlin.math.abs

/**
 * 任务 A（2026-11-17）：名字落地瞬间字体样式跳变。
 *
 * 判据：飞行层仍在画的**最后一帧** vs 飞行层撤走后的**第一帧**，在落点名字矩形内逐像素比。
 * 同一名字、同一字号/字重/位置，只允许抗锯齿级残差；字体族不同会整块字形轮廓不一致。
 *
 * 必须用真实字体 + 真实名字（库里有大写 M 的歌手），不走无位图夹具/FALLBACK：
 *  · 搜索页 → 歌手（TextFlyer 路径）
 *  · 专辑页 → 歌手（ArtistNameFlyer 路径）
 */
@RunWith(AndroidJUnit4::class)
class NameLandingStyleTest {

    @get:Rule(order = 0)
    val permission: GrantPermissionRule = GrantPermissionRule.grant(Manifest.permission.READ_MEDIA_AUDIO)

    @get:Rule(order = 1)
    val rule = createAndroidComposeRule<MainActivity>()

    private val ctx get() = InstrumentationRegistry.getInstrumentation().targetContext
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

    private fun pickName(v: MainViewModel): String {
        val names = v.libraryArtistEntries().map { it.key }
        println("NLS 歌手候选=$names")
        return names.firstOrNull { it.contains('M') } ?: names.firstOrNull()
            ?: throw AssertionError("NLS 红：库里没有歌手")
    }

    private fun regionDiffPct(a: Bitmap, b: Bitmap, r: Rect): Float {
        val l = r.left.toInt().coerceAtLeast(0)
        val t = r.top.toInt().coerceAtLeast(0)
        val rr = (r.right.toInt() + 10).coerceAtMost(minOf(a.width, b.width))
        val bb = (r.bottom.toInt() + 10).coerceAtMost(minOf(a.height, b.height))
        if (rr <= l || bb <= t) return 0f
        val w = rr - l; val h = bb - t
        val pa = IntArray(w * h); val pb = IntArray(w * h)
        a.getPixels(pa, 0, w, l, t, w, h)
        b.getPixels(pb, 0, w, l, t, w, h)
        var diff = 0
        for (i in pa.indices) {
            val p = pa[i]; val q = pb[i]
            val d = abs((p shr 16 and 0xFF) - (q shr 16 and 0xFF)) +
                abs((p shr 8 and 0xFF) - (q shr 8 and 0xFF)) + abs((p and 0xFF) - (q and 0xFF))
            if (d > 72) diff++
        }
        return diff.toFloat() / (w * h)
    }

    /** 触发后推进：先让飞行时钟起来，再推到飞行层撤走（draw=0）并多走几帧稳态。 */
    private fun runFlight(rec: MotionRecorder) {
        rec.step(2)
        var n = 0
        while (n < 240 && com.shiyin.music.ui.Flight.t < 1f) { rec.step(1); n++ }
        n = 0
        while (n < 240) {
            val row = rec.series("host:titleFlyer").lastOrNull { it.frame == rec.frames.size - 1 }
            val drew = (row?.values?.get("draw") ?: 0f) > 0.5f
            if (!drew && com.shiyin.music.ui.Flight.t >= 1f) break
            rec.step(1); n++
        }
        rec.step(8)
    }

    private fun landingFrames(rec: MotionRecorder): Pair<Int, Int> {
        val draws = rec.series("host:titleFlyer")
            .filter { (it.values["draw"] ?: 0f) > 0.5f }
            .map { it.frame }
        val lastDraw = draws.maxOrNull()
            ?: throw AssertionError("NLS 红：飞行层从未画过（host:titleFlyer.draw 样本 0）")
        val landing = rec.series("host:titleFlyer")
            .filter { it.frame > lastDraw && (it.values["draw"] ?: 1f) < 0.5f }
            .minOfOrNull { it.frame } ?: (lastDraw + 1).also {
            // 专辑页→歌手走 ArtistNameFlyer：收拾完 overlay 宿主可能整段离开组合，
            // 探针不再出 draw=0 的行。落地帧就是飞行层撤走后的下一帧。
            println("NLS 提示：未录到 draw=0 行，落地帧按 末帧+1=$it 计")
        }
        val landing2 = landing.coerceAtMost(rec.frames.lastIndex)
        return lastDraw to landing2
    }

    private fun assertNoLandingJump(
        tag: String,
        rec: MotionRecorder,
        region: Rect,
        name: String,
    ) {
        val (lastDraw, landing) = landingFrames(rec)
        // 落点矩形是名字自身；左右/上下各留 10px 覆盖抗锯齿与布局取整。
        val p1 = regionDiffPct(rec.frames[lastDraw], rec.frames[landing], region)
        val p2 = regionDiffPct(rec.frames[lastDraw], rec.frames.last(), region)
        println(
            "NLS[$tag] 名字=$name 飞行末帧=$lastDraw 落地首帧=$landing 稳态=${rec.frames.lastIndex} " +
                "差(末帧↔落地)=${"%.2f".format(p1 * 100)}% 差(末帧↔稳态)=${"%.2f".format(p2 * 100)}% 区域=$region",
        )
        // 留证：把两帧裁到名字附近另存，人工可直接看字形。
        runCatching {
            val pad = 24
            val l = (region.left.toInt() - pad).coerceAtLeast(0)
            val t = (region.top.toInt() - pad).coerceAtLeast(0)
            val r = (region.right.toInt() + pad).coerceAtMost(rec.frames[0].width)
            val b = (region.bottom.toInt() + pad).coerceAtMost(rec.frames[0].height)
            File(out, "NLS_${tag}_lastflight.png").outputStream().use {
                Bitmap.createBitmap(rec.frames[lastDraw], l, t, r - l, b - t).compress(
                    Bitmap.CompressFormat.PNG, 100, it,
                )
            }
            File(out, "NLS_${tag}_landing.png").outputStream().use {
                Bitmap.createBitmap(rec.frames[landing], l, t, r - l, b - t).compress(
                    Bitmap.CompressFormat.PNG, 100, it,
                )
            }
        }
        if (p1 > 0.01f || p2 > 0.01f) {
            throw AssertionError(
                "NLS[$tag] 红：落地瞬间字形跳变（末帧↔落地 %.2f%%、末帧↔稳态 %.2f%%）"
                    .format(p1 * 100, p2 * 100),
            )
        }
    }

    @Test
    fun searchToArtistNoLandingJump() {
        val v = boot()
        val name = pickName(v)
        rule.runOnUiThread { v.tab = Tab.Search; v.q = name }
        runCatching { rule.waitForIdle() }
        val key = "search-top-artist-$name"
        val ok = runCatching { rule.waitUntil(10_000) { v.titleAnchorOf(key) != null } }.isSuccess
        if (!ok) throw AssertionError("NLS 红：搜索结果没有 $name 的名字锚点")
        val rec = MotionRecorder(rule, out, "NLS_SEARCH", mainView = { rule.activity.window.decorView })
        rec.begin()
        rec.step(3)
        rule.runOnUiThread { v.openSearchArtistDetail(name, key, 56f * 2.75f, 28f) }
        runFlight(rec)
        rec.end()
        val hero = v.artistNameAnchor(name, com.shiyin.music.ui.ArtistRole.Hero)
            ?: throw AssertionError("NLS 红：歌手页没登记 $name 的 Hero 锚点")
        assertNoLandingJump("SEARCH", rec, hero.rect, name)
    }

    @Test
    fun albumToArtistNoLandingJump() {
        val v = boot()
        val name = pickName(v)
        val t = v.tracksRaw.firstOrNull { t ->
            t.albumId > 0 && v.albumArtistSet(v.albumOrder(albumKeyOf(t.album, t.artist, t.albumId)))
                .contains(name)
        } ?: throw AssertionError("NLS 红：找不到 $name 的专辑")
        val albKey = albumKeyOf(t.album, t.artist, t.albumId)
        rule.runOnUiThread {
            v.libChip = "albums"; v.tab = Tab.Library
            v.openLibraryAlbumDetail(albKey, com.shiyin.music.ui.libFlightKey("album:$albKey"))
        }
        rule.waitUntil(30_000) {
            v.openedDetail?.type == com.shiyin.music.ui.DetailType.Album && !v.detailBusy
        }
        rule.waitUntil(10_000) {
            v.artistNameAnchor(name, com.shiyin.music.ui.ArtistRole.Album) != null
        }
        rule.waitForIdle()
        val rec = MotionRecorder(rule, out, "NLS_ALBUM", mainView = { rule.activity.window.decorView })
        rec.begin()
        rec.step(3)
        rule.runOnUiThread { v.goAlbumArtistOfName(albKey, name) }
        runFlight(rec)
        rec.end()
        val hero = v.artistNameAnchor(name, com.shiyin.music.ui.ArtistRole.Hero)
            ?: throw AssertionError("NLS 红：歌手页没登记 $name 的 Hero 锚点")
        assertNoLandingJump("ALBUM", rec, hero.rect, name)
    }
}