package com.shiyin.music.anim

import android.Manifest
import android.graphics.Bitmap
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.lifecycle.ViewModelProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import com.shiyin.music.MainActivity
import com.shiyin.music.MainViewModel
import com.shiyin.music.Tab
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import kotlin.math.abs

/**
 * 用户 2026-11-14 在模拟器上报的三条歌手相关缺陷（任务 1）。
 *
 *  a) 歌手页→专辑 进入/退出两段都闪白光（整屏亮度 + 近白像素占比尖峰）。
 *  b) 歌手名飞到歌手页时颜色闪动（橙→白→橙）；飞行中必须单调渐变、落地等于终点色且不再变。
 *  c) A歌手页→专辑XXX→点歌手名A→歌手页→返回→返回→返回：应依次回 XXX、A、列表。
 *  d) 退出的飞行体不得飞向与起终点无关的位置；起点锚点不存在时只能整体淡出。
 *
 * 红 → 登记 expected-red 并标注预计修复 Phase；绿 → 说明用例没抓到。
 */
@RunWith(AndroidJUnit4::class)
class ArtistBugRegressionTest {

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
        return v
    }

    private fun visibleText(title: String) =
        rule.onAllNodesWithText(text = title).fetchSemanticsNodes().indices
            .map { rule.onAllNodesWithText(text = title)[it] }
            .firstOrNull {
                val r = it.getUnclippedBoundsInRoot()
                r.left.value >= 0f && r.right.value <= 360f && r.top.value >= 0f && r.bottom.value <= 800f
            }

    private fun seed(v: MainViewModel) = Fixtures.seed(ctx, v)

    /** 用户报告发生在深色主题下（橙色 a700 在深色里是浅橙）；测试固定为深色再跑。 */
    private fun forceDark(v: MainViewModel) {
        rule.runOnUiThread { v.setThemeMode("dark") }
        runCatching { rule.waitUntil(10_000) { v.darkTheme } }
    }

    /** 进入歌手页（从音乐库歌手行）并等落定。 */
    private fun enterArtist(v: MainViewModel): String {
        rule.runOnUiThread { v.tab = Tab.Library; v.libChip = "artists" }
        runCatching { rule.waitForIdle() }
        val artistName = Fixtures.seed(ctx, v).artists.firstOrNull() ?: "Dirty Moss"
        runCatching { rule.waitUntil(10_000) { visibleText(artistName) != null } }
        return artistName
    }

    private fun openAlbumFromArtistPage(v: MainViewModel): Boolean {
        val scrolled = runCatching {
            rule.onNodeWithTag("artist_detail_list")
                .performScrollToNode(androidx.compose.ui.test.hasTestTag("artist_album_rail"))
            rule.onNodeWithTag("artist_album_rail")
                .performScrollToNode(androidx.compose.ui.test.hasTestTag("artist_album_${Fixtures.seed(ctx, v).albumKey}"))
            true
        }.getOrDefault(false)
        val card = if (scrolled) runCatching {
            rule.onNodeWithTag("artist_album_${Fixtures.seed(ctx, v).albumKey}")
        }.getOrNull() else null
        if (card == null) return false
        card.performClick()
        return true
    }

    // ── (a) 歌手页→专辑：进入与退出两段都不得闪白 ─────────────────────
    @Test
    fun a_noWhiteFlashArtistAlbumEnterExit() {
        val v = boot()
        val m = seed(v)
        forceDark(v)
        val artistName = m.artists.firstOrNull() ?: "Dirty Moss"
        rule.runOnUiThread { v.tab = Tab.Library; v.libChip = "artists" }
        runCatching { rule.waitForIdle() }
        // 直接用 VM 命令进歌手页（点行在本环境有"首点被吞"的既有脆弱性，与缺陷无关）
        rule.runOnUiThread {
            // 入口的真实 flightKey = libFlightKey(歌手 key)（LibraryScreen 点击行时用它），
            // 用 "la-*" 会让源锚点对不上 ⇒ 文字飞行根本不发生（探针 0 样本）。
            v.openLibraryArtistDetail(
                artistName, com.shiyin.music.ui.libFlightKey(artistName), 56f, 28f,
            )
        }
        runCatching { rule.waitUntil(4_000) { v.detailBusy } }
        rule.waitUntil(15_000) { v.openedDetail != null && !v.detailBusy }

        val rec = MotionRecorder(rule, out, "BUGA", mainView = { rule.activity.window.decorView })
        rec.begin()
        rec.step(2)
        rule.runOnUiThread { v.openAlbumFromArtistFlight(m.albumKey, 56f, 28f) }
        var n = 0
        while (!v.detailBusy && n < 20) { rec.step(1); n++ }
        n = 0
        while (v.detailBusy && n < 150) { rec.step(1); n++ }
        rec.step(20)                       // 落地后观察
        val enterEnd = rec.frames.size
        rule.runOnUiThread { v.requestCloseDetail() }
        n = 0
        while ((v.detailBusy || v.openedDetail?.type != com.shiyin.music.ui.DetailType.Artist) && n < 300) {
            rec.step(1); n++
        }
        rec.step(20)                       // 退出落地后观察
        rec.end()

        val stats = rec.frames.map { whiteStats(it) }
        val spike = whiteSpike(stats)
        // 正控：把一帧的中段涂白 20% 屏，同一检测器必须判红。
        val ctrl = rec.frames[rec.frames.size / 2].copy(Bitmap.Config.ARGB_8888, true)
        val c = android.graphics.Canvas(ctrl)
        c.drawRect(0f, ctrl.height * 0.4f, ctrl.width.toFloat(), ctrl.height * 0.6f,
            android.graphics.Paint().apply { color = android.graphics.Color.WHITE })
        val ctrlStats = stats.toMutableList()
        ctrlStats[stats.size / 2] = whiteStats(ctrl)
        val ctrlSpike = whiteSpike(ctrlStats)
        println("BUG-A 帧数=${stats.size} 进入段结束帧=$enterEnd 近白尖峰=$spike 正控尖峰=$ctrlSpike")
        println("BUG-A 最大近白=%.2f%% 最大亮度=%.1f".format(
            stats.maxOf { it.second } * 100, stats.maxOf { it.first }))
        if (ctrlSpike == null) { println("BUG-A 红: 检测器盲区（正控未判出白块）"); return }
        println("BUG-A ${if (spike == null) "绿" else "红: 第${spike}帧闪白"}")
    }

    /** (meanLum, whiteRatio)。降采样 step=4 以控制耗时。 */
    private fun whiteStats(b: Bitmap): Pair<Float, Float> {
        val w = b.width; val h = b.height
        val px = IntArray(w * h)
        b.getPixels(px, 0, w, 0, 0, w, h)
        var sum = 0.0; var white = 0; var total = 0
        var y = 0
        while (y < h) {
            var x = 0
            while (x < w) {
                val p = px[y * w + x]
                val r = p shr 16 and 0xFF; val g = p shr 8 and 0xFF; val bl = p and 0xFF
                sum += (r * 299 + g * 587 + bl * 114) / 1000.0
                if (r >= 235 && g >= 235 && bl >= 235) white++
                total++
                x += 4
            }
            y += 4
        }
        return (sum / total).toFloat() to white.toFloat() / total
    }

    /** 近白占比相对前后帧出现尖峰（+2% 且 ≥1.6× 邻域）⇒ 返回帧号。 */
    private fun whiteSpike(stats: List<Pair<Float, Float>>): Int? {
        for (i in 2 until stats.size - 2) {
            val near = maxOf(stats[i - 2].second, stats[i + 2].second)
            if (stats[i].second > 0.02f && stats[i].second > near * 1.6f + 0.01f) return i
        }
        return null
    }

    // ── (b) 歌手名颜色：飞行单调、落地等于终点色且不再变 ───────────────
    // 用户场景 = **专辑页点歌手名 → 歌手页**（起点色是专辑页那颗橙色 a700）。
    // 飞行体 label="title"（AppRoot: isArtist 时名字走 title 通道）。
    @Test
    fun b_artistNameColorContinuous() {
        val v = boot()
        val m = seed(v)
        forceDark(v)
        rule.runOnUiThread { v.tab = Tab.Library; v.libChip = "albums" }
        runCatching { rule.waitForIdle() }
        rule.runOnUiThread { v.openLibraryAlbumDetail(m.albumKey, "lib-album:${m.albumKey}") }
        runCatching { rule.waitUntil(4_000) { v.detailBusy } }
        rule.waitUntil(15_000) { v.openedDetail != null && !v.detailBusy }

        val rec = MotionRecorder(rule, out, "BUGB", mainView = { rule.activity.window.decorView })
        rec.begin()
        rec.step(2)
        rule.runOnUiThread { v.goAlbumArtistOf(m.albumKey) }
        var n = 0
        while (!v.detailBusy && n < 20) { rec.step(1); n++ }
        n = 0
        while (v.detailBusy && n < 150) { rec.step(1); n++ }
        rec.step(45)
        rec.end()

        val rows = rec.series("text:title")
        if (rows.size < 4) { println("BUG-B 红: 颜色探针样本不足(${rows.size})"); return }
        val cols = rows.mapNotNull { r ->
            val cr = r.values["cr"] ?: return@mapNotNull null
            val cg = r.values["cg"] ?: return@mapNotNull null
            val cb = r.values["cb"] ?: return@mapNotNull null
            Triple(cr, cg, cb)
        }
        if (cols.size < 4) { println("BUG-B 红: 颜色探针样本不足"); return }

        // ① 飞行中单调趋向终点色（不得回升/单帧突变）。
        val last = cols.last()
        var worstBack = 0f
        var worstStep = 0f
        var prev = dist(cols.first(), last)
        for (c in cols.drop(1)) {
            val d = dist(c, last)
            if (d > prev + 0.02f) worstBack = maxOf(worstBack, d - prev)
            if (prev - d > prev * 0.35f) worstStep = maxOf(worstStep, prev - d)
            prev = d
        }

        // ② 落地后：名字区域内"文字像素"的稳定颜色必须与飞行体末端色一致；
        //    若先白后橙（用户报的闪色）则两者不一致。
        val land = rows.last()
        val band = textBandColor(rec.frames, land.frame + 1, land.frame + 40,
            land.values["exRoot"] ?: 0f, land.values["eyRoot"] ?: 0f,
            land.values["tw"] ?: 0f, land.values["th"] ?: 0f)
        val early = textBandColor(rec.frames, land.frame + 1, land.frame + 8,
            land.values["exRoot"] ?: 0f, land.values["eyRoot"] ?: 0f,
            land.values["tw"] ?: 0f, land.values["th"] ?: 0f)
        val landDiff = if (band == null) -1f else dist(last, band)
        val flipDiff = if (band == null || early == null) -1f else dist(early, band)
        println(
            "BUG-B 飞行帧=${cols.size} 末端色=(%.2f,%.2f,%.2f) 落地稳定色=%s 回退=%.3f 突变=%.3f 落地差=%.3f 首尾差=%.3f"
                .format(last.first, last.second, last.third, band, worstBack, worstStep, landDiff, flipDiff)
        )
        val red = worstBack > 0.05f || worstStep > 0.02f || (landDiff > 0.18f) || (flipDiff > 0.18f)
        println("BUG-B ${if (!red) "绿" else "红: 颜色不连续/落地闪色"}")
    }

    private fun dist(a: Triple<Float, Float, Float>, b: Triple<Float, Float, Float>) =
        abs(a.first - b.first) + abs(a.second - b.second) + abs(a.third - b.third)

    /** 名字矩形内"文字像素"的平均色（排除写真/背景：青色与低亮度像素不算）。 */
    private fun textBandColor(
        frames: List<Bitmap>, from: Int, to: Int, x: Float, y: Float, w: Float, h: Float,
    ): Triple<Float, Float, Float>? {
        var r = 0.0; var g = 0.0; var b = 0.0; var n = 0
        for (fi in from..to) {
            if (fi !in frames.indices) continue
            val bmp = frames[fi]
            val l = (x - 4).toInt().coerceAtLeast(0)
            val t = (y - 4).toInt().coerceAtLeast(0)
            val rr = (x + w + 4).toInt().coerceAtMost(bmp.width)
            val bb = (y + h + 4).toInt().coerceAtMost(bmp.height)
            if (rr <= l || bb <= t) continue
            val px = IntArray((rr - l) * (bb - t))
            bmp.getPixels(px, 0, rr - l, l, t, rr - l, bb - t)
            for (p in px) {
                val cr = p shr 16 and 0xFF; val cg = p shr 8 and 0xFF; val cb = p and 0xFF
                // 排除青色写真（g、b 高且 r 低）与暗部。
                if (cr < 90) continue
                if (cg > 200 && cb > 200 && cr < 120) continue
                r += cr; g += cg; b += cb; n++
            }
        }
        if (n < 50) return null
        return Triple((r / n / 255.0).toFloat(), (g / n / 255.0).toFloat(), (b / n / 255.0).toFloat())
    }

    // ── (c) 返回栈顺序：XXX、A、列表 ────────────────────────────────
    @Test
    fun c_returnStackOrder() {
        val v = boot()
        val m = seed(v)
        val artist = m.artists.firstOrNull() ?: "Dirty Moss"
        rule.runOnUiThread { v.tab = Tab.Library }
        rule.waitForIdle()

        rule.runOnUiThread { v.openLibraryArtistDetail(artist, "la-$artist", 56f, 28f) }
        runCatching { rule.waitUntil(4_000) { v.detailBusy } }
        rule.waitUntil(15_000) { v.openedDetail != null && !v.detailBusy }

        rule.runOnUiThread { v.openAlbumFromArtistFlight(m.albumKey, 56f, 28f) }
        runCatching { rule.waitUntil(4_000) { v.detailBusy } }
        rule.waitUntil(15_000) { v.openedDetail?.type == com.shiyin.music.ui.DetailType.Album && !v.detailBusy }

        rule.runOnUiThread { v.goAlbumArtistOf(m.albumKey) }
        runCatching { rule.waitUntil(4_000) { v.detailBusy } }
        rule.waitUntil(15_000) { v.openedDetail?.type == com.shiyin.music.ui.DetailType.Artist && !v.detailBusy }

        val seen = ArrayList<String?>()
        repeat(3) {
            rule.runOnUiThread { v.requestCloseDetail() }
            runCatching { rule.waitUntil(15_000) { v.detailBusy } }
            rule.waitUntil(15_000) { !v.detailBusy }
            // 升位写回 setDetail 后要再走一次重组，宿主才看到"新前台"。
            rule.waitForIdle()
            seen += v.openedDetail?.flightKey
        }
        // 歌手页里点开的专辑层 key 带 `artist-album-` 前缀（openAlbumFromArtistFlight）。
        val albumLayerKey = "artist-album-${m.albumKey}"
        println("BUG-C 返回序列=$seen（期望 [$albumLayerKey, la-${artist}, null]）")
        val ok = seen == listOf(albumLayerKey, "la-$artist", null)
        println("BUG-C ${if (ok) "绿" else "红: 栈被压成单槽"}")
    }

    // ── (d) 无起点退出：只允许整体淡出，不得飞 ────────────────────────
    @Test
    fun d_noOriginExitDoesNotFly() {
        val v = boot()
        val m = seed(v)
        rule.runOnUiThread { v.tab = Tab.Library }
        rule.waitForIdle()
        // 无源直开（direct 入口，没有任何卡片起点锚）。
        rule.runOnUiThread { v.openAlbumDetailDirect(m.albumKey) }
        runCatching { rule.waitUntil(4_000) { v.detailBusy } }
        runCatching { rule.waitUntil(15_000) { v.openedDetail != null && !v.detailBusy } }
        if (v.openedDetail == null) { println("BUG-D 红: direct 入口没打开"); return }
        val key = v.openedDetail!!.flightKey

        val rec = MotionRecorder(rule, out, "BUGD", mainView = { rule.activity.window.decorView })
        rec.begin()
        rec.step(2)
        rule.runOnUiThread { v.requestCloseDetail() }
        var n = 0
        while ((v.detailBusy || v.openedDetail != null) && n < 300) { rec.step(1); n++ }
        rec.step(10)
        rec.end()

        val exiting = rec.series("flight:state").filter {
            (it.values["rev"] ?: 0f) > 0.5f || (it.values["t1"] ?: 1f) < 0.999f
        }
        val flyer = rec.series("flight:cover")
        val noAnchor = v.titleAnchorOf(key) == null
        println("BUG-D key=$key 无源锚=$noAnchor 退出飞行帧=${exiting.size} 飞行体帧=${flyer.size}")
        val ok = noAnchor && exiting.isEmpty() && flyer.isEmpty()
        println("BUG-D ${if (ok) "绿: 无起点未飞，整层淡出" else "红: 无起点仍发生飞行"}")
    }
}
