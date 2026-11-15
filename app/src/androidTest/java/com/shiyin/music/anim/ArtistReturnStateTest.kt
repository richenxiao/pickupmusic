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
import com.shiyin.music.data.db.AlbumInfoOverrideEntity
import com.shiyin.music.data.db.AppDatabase
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import kotlin.math.abs

/**
 * 2026-11-15 多创作者专辑返回：A 的名字落地后 B 的名字会"闪一下"。
 *
 * 取证口径（只测不改）：逐帧采样**每位创作者名字矩形内实际绘制的墨迹**
 * （暗像素数量 + 暗像素均值 RGB），外加飞行层探针。判据：
 *  - 未被飞的 B：墨迹数量与颜色必须单调收敛到稳态，**不允许**中途跳变后再回跳；
 *  - 被飞的 A：落地帧与 B 的稳态同色。
 */
@RunWith(AndroidJUnit4::class)
class ArtistReturnStateTest {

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

    private fun openAlbum(v: MainViewModel, m: Fixtures.Marker) {
        rule.runOnUiThread {
            v.libChip = "albums"
            v.tab = Tab.Library
            v.openLibraryAlbumDetail(
                m.albumKey, com.shiyin.music.ui.libFlightKey("album:${m.albumKey}"),
            )
        }
        rule.waitUntil(30_000) {
            v.openedDetail?.type == com.shiyin.music.ui.DetailType.Album && !v.detailBusy
        }
        rule.waitForIdle()
    }

    private fun stepUntil(rec: MotionRecorder, cap: Int, done: () -> Boolean): Int {
        var n = 0
        while (n < cap && !done()) { rec.step(1); n++ }
        return n
    }

    private data class Ink(val count: Int, val mass: Float, val r: Float, val g: Float, val b: Float)

    /**
     * 名字矩形内"墨迹"：
     *  - count：亮度低于阈值（墨迹几何覆盖，受抗锯齿阈值影响，仅作参考）；
     *  - mass：Σ(底色亮度和 - 像素亮度和)，**连续**量，不受阈值离散化影响 ——
     *    判"有没有闪"以它为准（合成层的栅格化差异不会让它跳变）。
     */
    private fun ink(bmp: Bitmap, r: Rect): Ink {
        val l = r.left.toInt().coerceAtLeast(0)
        val t = r.top.toInt().coerceAtLeast(0)
        val rr = (r.right.toInt() + 2).coerceAtMost(bmp.width)
        val bb = (r.bottom.toInt() + 2).coerceAtMost(bmp.height)
        if (rr <= l || bb <= t) return Ink(0, 0f, 0f, 0f, 0f)
        val w = rr - l; val h = bb - t
        val px = IntArray(w * h)
        bmp.getPixels(px, 0, w, l, t, w, h)
        var n = 0; var sr = 0L; var sg = 0L; var sb = 0L
        var mass = 0f
        for (p in px) {
            val r0 = p shr 16 and 0xFF
            val g0 = p shr 8 and 0xFF
            val b0 = p and 0xFF
            // 米色底 ~ (245,232,214)，亮度和 691。
            mass += (691 - (r0 + g0 + b0)).coerceAtLeast(0)
            // 名字为中灰/棕色，任一分量明显低于底色即算墨迹。
            if (r0 + g0 + b0 < 600) {
                n++; sr += r0; sg += g0; sb += b0
            }
        }
        return if (n == 0) Ink(0, mass, 0f, 0f, 0f)
        else Ink(n, mass, sr.toFloat() / n, sg.toFloat() / n, sb.toFloat() / n)
    }

    @Test
    fun returnFromArtistKeepsOtherCreatorNameStable() {
        val v = boot()
        val m = Fixtures.seed(ctx, v)
        val libArtists = v.libraryArtistEntries().map { it.key }
        if (libArtists.size < 3) { println("ARS 红：库里歌手不足 3 位"); return }
        val a = libArtists[0]
        val b = libArtists.first { it != a }
        val albumId = v.albumOrder(m.albumKey).firstOrNull()?.albumId
        if (albumId == null) { println("ARS 红：找不到夹具专辑"); return }
        kotlinx.coroutines.runBlocking {
            AppDatabase.get(ctx).dao().upsertAlbumInfoOverride(
                AlbumInfoOverrideEntity(
                    albumId = albumId,
                    albumName = Fixtures.LONG_NAME,
                    artistName = "$a, $b",
                ),
            )
        }
        rule.waitUntil(15_000) { v.albumArtistSet(v.albumOrder(m.albumKey)).contains(b) }
        openAlbum(v, m)
        rule.waitUntil(10_000) {
            v.artistNameAnchor(a, com.shiyin.music.ui.ArtistRole.Album) != null &&
                v.artistNameAnchor(b, com.shiyin.music.ui.ArtistRole.Album) != null
        }
        val aRect = v.artistNameAnchor(a, com.shiyin.music.ui.ArtistRole.Album)!!.rect
        val bRect = v.artistNameAnchor(b, com.shiyin.music.ui.ArtistRole.Album)!!.rect
        println("ARS A=$a $aRect  B=$b $bRect")

        // 进入 A 的歌手页（走真实入口），等落定。
        rule.runOnUiThread { v.goAlbumArtistOfName(m.albumKey, a) }
        var n = 0
        while (n < 160 && (v.detailBusy || com.shiyin.music.ui.Flight.t < 1f)) {
            rule.mainClock.advanceTimeByFrame(); n++
        }
        rule.waitForIdle()
        println("ARS 进入完成 用 $n 帧 opened=${v.openedDetail?.type}/${v.openedDetail?.id}")

        // 录返回：只关心专辑页上两位名字的实际绘制。
        println(
            "ARS 退出前锚点 Album(A)=${v.artistNameAnchor(a, com.shiyin.music.ui.ArtistRole.Album)} " +
                "Album(B)=${v.artistNameAnchor(b, com.shiyin.music.ui.ArtistRole.Album)} " +
                "Hero(A)=${v.artistNameAnchor(a, com.shiyin.music.ui.ArtistRole.Hero)} " +
                "promoteBehind=${v.detailPromoteBehind} stackBelow=${v.detailStackBelow}",
        )
        val rec = MotionRecorder(rule, out, "ARS", mainView = { rule.activity.window.decorView })
        rec.begin()
        rec.step(2)
        rule.runOnUiThread { v.requestCloseDetail() }
        rec.step(2)
        val steps = stepUntil(rec, 140) {
            !v.detailBusy && com.shiyin.music.ui.Flight.t >= 1f &&
                v.openedDetail?.type == com.shiyin.music.ui.DetailType.Album
        }
        rec.step(8)
        val total = rec.frames.size
        println("ARS 返回 用 $steps 帧 总帧=$total opened=${v.openedDetail?.type}")

        val table = StringBuilder()
        val aInk = ArrayList<Ink>()
        val bInk = ArrayList<Ink>()
        val flying = BooleanArray(total)
        rec.series("text:title").forEach { r -> if (r.frame in 0 until total) flying[r.frame] = true }
        for (f in 0 until total) {
            val ia = ink(rec.frames[f], aRect)
            val ib = ink(rec.frames[f], bRect)
            aInk.add(ia); bInk.add(ib)
            val fly = rec.series("text:title").lastOrNull { it.frame == f }
            table.append(
                "%d A(n=%d m=%.0f %.0f,%.0f,%.0f) B(n=%d m=%.0f %.0f,%.0f,%.0f) fly=%s p=%s\n".format(
                    f, ia.count, ia.mass, ia.r, ia.g, ia.b,
                    ib.count, ib.mass, ib.r, ib.g, ib.b,
                    if (fly != null) "Y" else "-", fly?.values?.get("p"),
                ),
            )
        }
        File(out, "ARS_table.txt").writeText(table.toString())
        println("ARS 逐帧表已写 ${File(out, "ARS_table.txt")}")

        // 判据只看**飞行窗口**（前 5 帧是退出前的歌手页，量到的是另一页的像素，无效）。
        val f0 = flying.indexOfFirst { it }
        var red = false
        if (f0 < 0) { println("ARS 红：没有飞行窗口"); red = true }
        val window = if (f0 >= 0) f0 until total else IntRange.EMPTY
        val maxB = window.maxOfOrNull { bInk[it].mass } ?: 0f
        for (i in window.drop(1)) {
            val m0 = bInk[i - 1].mass
            val m1 = bInk[i].mass
            // 连续墨量下调超过 8% ⇒ 未飞的名字被"抽暗"了（闪的回跳半边）。
            if (m0 > maxB * 0.2f && m1 < m0 * 0.92f) {
                println("ARS 红：B 墨量在第 $i 帧下调 ${m0.toInt()}→${m1.toInt()}（max=$maxB）")
                red = true
            }
            // 闪的定义：前后都有字，中间整帧没有。
            if (i + 1 < total && m1 < maxB * 0.02f &&
                m0 > maxB * 0.3f && bInk[i + 1].mass > maxB * 0.3f
            ) {
                println("ARS 红：B 在第 $i 帧整帧消失（${m0.toInt()}→0→${bInk[i + 1].mass.toInt()}）")
                red = true
            }
        }
        // 颜色连续性（信息项）：窗内逐帧均值色相对终态的偏差。
        val bFinal = bInk.lastOrNull()?.takeIf { it.count > 100 }
        if (bFinal != null) {
            var maxD = 0f
            for (i in window) {
                val c = bInk[i]
                if (c.count < 100) continue
                val d = abs(c.r - bFinal.r) + abs(c.g - bFinal.g) + abs(c.b - bFinal.b)
                if (d > maxD) maxD = d
            }
            println("ARS B 窗内颜色最大偏离终态 Δ=$maxD")
        }
        // A 落地帧：飞行体终态 + 真身同帧 = 双画。墨量比稳态高 50% 以上才算真双画。
        val landFrame = window.lastOrNull { flying[it] }
        val steady = aInk[total - 1].mass
        if (landFrame != null && steady > 0f) {
            val r = aInk[landFrame].mass / steady
            println("ARS A 落地帧墨量/稳态=${"%.2f".format(r)}（≥1.5 判双画）")
            if (r >= 1.5f) { println("ARS 红：A 落地帧双画"); red = true }
        }
        // A 的飞行样本必须存在（否则本用例没覆盖到"落地"）。
        val flyRows = rec.series("text:title").filter { it.frame < total }
        println("ARS 飞行样本=${flyRows.size} 首帧p=${flyRows.firstOrNull()?.values?.get("p")} 末帧p=${flyRows.lastOrNull()?.values?.get("p")}")
        if (flyRows.isEmpty()) { println("ARS 红：返回没有飞行样本"); red = true }
        println("ARS 结论=${if (red) "红" else "绿"}")

        rec.end()
        rec.frames.forEach { it.recycle() }
        rec.frames.clear()
        rule.mainClock.autoAdvance = true
    }
}