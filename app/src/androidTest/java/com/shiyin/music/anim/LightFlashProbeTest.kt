package com.shiyin.music.anim

import android.Manifest
import android.graphics.Bitmap
import androidx.compose.ui.test.junit4.createAndroidComposeRule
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
 * 2026-11-14 用户复测未过：**浅色主题**下三条路径"闪白"。
 *
 * 之前所有闪白检测都跑在深色主题（用户报的歌手名变色在深色下复现），
 * 而浅色主题整屏就是奶油底 #f5ead8（亮度≈235）——"闪白"= 屏幕短暂变亮，
 * 近白阈值检测器必须换个口径：按**奶油色占比** + 逐帧亮度跃变来判，
 * 而不是"出现纯白像素"。
 *
 * 本用例只做**取证**（不判定产品对错）：把 5 条入口的逐帧亮度/奶油占比打出来，
 * 供定位"点击后→起飞前"那几帧到底亮了多少、是谁亮的。
 */
@RunWith(AndroidJUnit4::class)
class LightFlashProbeTest {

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

    private fun seed(v: MainViewModel) = Fixtures.seed(ctx, v)

    /** 单帧指标：平均亮度、奶油色占比（#f5ead8 ±14）、暗像素占比（文字/深色内容）。 */
    private fun frameStats(b: Bitmap): Triple<Float, Float, Float> {
        val w = b.width; val h = b.height
        val px = IntArray(w * h)
        b.getPixels(px, 0, w, 0, 0, w, h)
        var sum = 0.0; var cream = 0; var dark = 0; var total = 0
        var y = 0
        while (y < h) {
            var x = 0
            while (x < w) {
                val p = px[y * w + x]
                val r = p shr 16 and 0xFF; val g = p shr 8 and 0xFF; val bl = p and 0xFF
                val lum = (r * 299 + g * 587 + bl * 114) / 1000.0
                sum += lum
                if (abs(r - 245) <= 14 && abs(g - 234) <= 14 && abs(bl - 216) <= 14) cream++
                if (lum < 110.0) dark++
                total++
                x += 4
            }
            y += 4
        }
        return Triple((sum / total).toFloat(), cream.toFloat() / total, dark.toFloat() / total)
    }

    /** 打印一段帧序列的亮度/奶油占比与逐帧差，标出跃变帧。 */
    private fun dump(tag: String, frames: List<Bitmap>, from: Int, to: Int) {
        val stats = (from until minOf(to, frames.size)).map { frameStats(frames[it]) }
        println("PROBE[$tag] 帧 亮度 奶油% 暗% Δ亮度 Δ奶油 Δ暗")
        stats.forEachIndexed { i, t ->
            val f = from + i
            val lum = t.first; val cream = t.second; val dark = t.third
            val dLum = if (i == 0) 0f else lum - stats[i - 1].first
            val dCream = if (i == 0) 0f else cream - stats[i - 1].second
            val dDark = if (i == 0) 0f else dark - stats[i - 1].third
            val mark = if (i > 0 && (abs(dLum) > 6f || abs(dCream) > 0.12f || abs(dDark) > 0.03f)) "  <<<" else ""
            println("PROBE[$tag] f=$f lum=%.1f cream=%.3f dark=%.3f dLum=%+.1f dCream=%+.3f dDark=%+.3f%s"
                .format(lum, cream, dark, dLum, dCream, dDark, mark))
        }
    }

    private fun runEntry(
        tag: String,
        v: MainViewModel,
        before: Int = 0,
        trigger: () -> Unit,
    ): List<Bitmap> {
        val rec = MotionRecorder(rule, out, tag, mainView = { rule.activity.window.decorView })
        rec.begin()
        rec.step(6)
        val base = rec.frames.size
        trigger()
        // 点击后 2 帧内 busy 才置位；先录 40 帧覆盖"点击→起飞→半程"。
        rec.step(40)
        var n = 0
        while (v.detailBusy && n < 150) { rec.step(1); n++ }
        rec.step(8)
        val end = rec.frames.size
        dump(tag, rec.frames, maxOf(0, base - 2), end)
        // 文字飞行体是否**每帧都在画** + 详情侧真实标题的 alpha：两者同时缺 = 标题行空白帧。
        val flyFrames = rec.series("text:title").map { it.frame }.toSet()
        val detAlpha = rec.series("detail:title").associate { it.frame to (it.values["alpha"] ?: -1f) }
        for (f in maxOf(0, base - 2) until end) {
            println("PROBE[$tag] TEXT f=$f flyer=${f in flyFrames} detailTitleAlpha=${
                "%.2f".format(detAlpha[f] ?: -9f)
            }")
        }
        println("PROBE[$tag] base=$base end=$end busy=${v.detailBusy} opened=${v.openedDetail?.flightKey}")
        rec.end()
        return rec.frames
    }

    // ── 1. 首页专辑卡 → 专辑详情（进入）────────────────────────────────
    @Test
    fun homeAlbumEnter() {
        val v = boot()
        val m = seed(v)
        rule.runOnUiThread { v.tab = Tab.Home }
        runCatching { rule.waitForIdle() }
        val tag = "home_album_home-daily-${m.album2Key}"
        val ok = runCatching {
            rule.waitUntil(8_000) {
                runCatching { rule.onNodeWithTag(tag).fetchSemanticsNode() }.isSuccess
            }
            true
        }.getOrDefault(false)
        if (!ok) { println("PROBE[home] SKIP: 找不到 $tag"); return }
        runEntry("home", v) {
            rule.runOnUiThread {
                v.openHomeAlbumDetail(m.album2Key, "home-daily-${m.album2Key}")
            }
        }
    }

    // ── 2. 音乐库专辑行 → 专辑详情（进入）───────────────────────────────
    @Test
    fun libraryAlbumEnter() {
        val v = boot()
        val m = seed(v)
        rule.runOnUiThread { v.tab = Tab.Library; v.libChip = "albums" }
        runCatching { rule.waitForIdle() }
        runEntry("lib", v) {
            rule.runOnUiThread {
                v.openLibraryAlbumDetail(m.albumKey, com.shiyin.music.ui.libFlightKey("album:${m.albumKey}"))
            }
        }
    }

    // ── 3. 歌手页 → 专辑：进入 + 退出 ───────────────────────────────────
    @Test
    fun artistAlbumBoth() {
        val v = boot()
        val m = seed(v)
        rule.runOnUiThread { v.tab = Tab.Library; v.libChip = "artists" }
        runCatching { rule.waitForIdle() }
        val artistName = m.artists.firstOrNull() ?: "Dirty Moss"
        rule.runOnUiThread {
            v.openLibraryArtistDetail(artistName, com.shiyin.music.ui.libFlightKey(artistName), 56f, 28f)
        }
        runCatching { rule.waitUntil(4_000) { v.detailBusy } }
        rule.waitUntil(15_000) { v.openedDetail != null && !v.detailBusy }

        runEntry("art->alb", v) {
            rule.runOnUiThread { v.openAlbumFromArtistFlight(m.albumKey, 106f, 8f) }
        }
        // 退出：回到歌手页（promote）
        val rec = MotionRecorder(rule, out, "artexit", mainView = { rule.activity.window.decorView })
        rec.begin()
        rec.step(6)
        val base = rec.frames.size
        rule.runOnUiThread { v.requestCloseDetail() }
        rec.step(1) { f, _ ->
            println("PROBE[alb->art] VM f=$f opened=${v.openedDetail?.type} promote=${v.detailPromoteBehind} busy=${v.detailBusy}")
        }
        var n = 0
        while ((v.detailBusy || v.openedDetail?.type != com.shiyin.music.ui.DetailType.Artist) && n < 300) {
            rec.step(1) { f, _ ->
                println("PROBE[alb->art] VM f=$f opened=${v.openedDetail?.type} promote=${v.detailPromoteBehind} busy=${v.detailBusy}")
            }
            n++
        }
        rec.step(8)
        dump("alb->art", rec.frames, maxOf(0, base - 2), rec.frames.size)
        val ts = rec.series("flight:state").associate { it.frame to (it.values["t1"] ?: -1f) }
        val sc = rec.series("overlay:scrim").associate { it.frame to (it.values["alpha"] ?: -1f) }
        val pa = rec.series("page:alpha").associate { it.frame to it.values }
        for (f in maxOf(0, base - 2) until rec.frames.size) {
            val p = pa[f]
            println("PROBE[alb->art] ST f=$f t1=%.3f scrim=%.3f pageA=%.2f stack=%.0f prom=%.0f".format(
                ts[f] ?: -9f, sc[f] ?: -9f,
                p?.get("a") ?: -9f, p?.get("stack") ?: -9f, p?.get("prom") ?: -9f,
            ))
        }
        println("PROBE[alb->art] base=$base end=${rec.frames.size} opened=${v.openedDetail?.flightKey}")
        rec.end()
    }

    // ── 歌手页专辑卡 → 专辑：源位不得残留空心框（2026-11-14 修复的回归取证）──
    @Test
    fun artistCardFlight() {
        val v = boot()
        val m = seed(v)
        rule.runOnUiThread { v.tab = Tab.Library; v.libChip = "artists" }
        runCatching { rule.waitForIdle() }
        val artistName = m.artists.firstOrNull() ?: "Dirty Moss"
        rule.runOnUiThread {
            v.openLibraryArtistDetail(artistName, com.shiyin.music.ui.libFlightKey(artistName), 56f, 28f)
        }
        runCatching { rule.waitUntil(4_000) { v.detailBusy } }
        rule.waitUntil(15_000) { v.openedDetail != null && !v.detailBusy }
        runCatching {
            rule.onNodeWithTag("artist_detail_list")
                .performScrollToNode(androidx.compose.ui.test.hasTestTag("artist_album_rail"))
        }
        runCatching { rule.waitForIdle() }
        rule.waitUntil(8_000) { v.flightSrcRects.keys.any { it.startsWith("artist-album-") } }
        println("PROBE[artcard] KEYS=" + v.flightSrcRects.keys.filter { it.startsWith("artist-album-") })
        val rec = MotionRecorder(rule, out, "artcard", mainView = { rule.activity.window.decorView })
        rec.begin()
        rec.step(6)
        val src = v.flightSrcRects.entries.firstOrNull { it.key.startsWith("artist-album-") }
        println("PROBE[artcard] SRC=${src?.key} ${src?.value}")
        rule.runOnUiThread {
            v.openAlbumFromArtistFlight(m.albumKey, 106f, 8f)
        }
        rec.step(30)
        println("PROBE[artcard] end busy=${v.detailBusy} open=${v.openedDetail?.flightKey}")
        rec.end()
        // 再退两步：专辑 → 歌手（提升），然后歌手 → tab（退出），录后者的压暗渐变。
        rule.runOnUiThread { v.requestCloseDetail() }
        runCatching {
            rule.waitUntil(8_000) {
                !v.detailBusy && v.openedDetail?.type == com.shiyin.music.ui.DetailType.Artist
            }
        }
        val rec2 = MotionRecorder(rule, out, "artistExit", mainView = { rule.activity.window.decorView })
        rec2.begin()
        rec2.step(6)
        rule.runOnUiThread { v.requestCloseDetail() }
        rec2.step(40)
        println("PROBE[artcard] exit end busy=${v.detailBusy} open=${v.openedDetail?.flightKey}")
        rec2.end()
    }

    // ── 歌手页退出：写真底部压暗必须随统一时钟退回 0（不得瞬间消失）────
    @Test
    fun artistExitRamp() {
        val v = boot()
        val m = seed(v)
        rule.runOnUiThread { v.tab = Tab.Library; v.libChip = "artists" }
        runCatching { rule.waitForIdle() }
        val name = m.artists.firstOrNull() ?: "Dirty Moss"
        rule.runOnUiThread {
            v.openLibraryArtistDetail(name, com.shiyin.music.ui.libFlightKey(name), 56f, 28f)
        }
        runCatching { rule.waitUntil(4_000) { v.detailBusy } }
        rule.waitUntil(15_000) { v.openedDetail != null && !v.detailBusy }
        val rec = MotionRecorder(rule, out, "artexit2", mainView = { rule.activity.window.decorView })
        rec.begin()
        rec.step(6)
        rule.runOnUiThread { v.requestCloseDetail() }
        rec.step(40)
        rec.end()
    }

    // ── 4. 专辑页 → 歌手名（进入）──────────────────────────────────────
    @Test
    fun albumArtistEnter() {
        val v = boot()
        val m = seed(v)
        rule.runOnUiThread { v.tab = Tab.Library; v.libChip = "albums" }
        runCatching { rule.waitForIdle() }
        rule.runOnUiThread {
            v.openLibraryAlbumDetail(m.albumKey, com.shiyin.music.ui.libFlightKey("album:${m.albumKey}"))
        }
        runCatching { rule.waitUntil(4_000) { v.detailBusy } }
        rule.waitUntil(15_000) { v.openedDetail != null && !v.detailBusy }
        runEntry("alb->artist", v) {
            rule.runOnUiThread { v.goAlbumArtistOf(m.albumKey) }
        }
    }

    // ── 5. 播放页封面 → 专辑详情（进入）────────────────────────────────
    @Test
    fun playerCoverEnter() {
        val v = boot()
        val m = seed(v)
        val tid = m.trackIds.first()
        rule.runOnUiThread { v.play(tid) }
        rule.waitForIdle()
        val rec = MotionRecorder(rule, out, "player", mainView = { rule.activity.window.decorView })
        rec.begin()
        rule.runOnUiThread { v.playerOpen = true }
        rec.step(45)
        println("PROBE[player] coverRect=${v.playerCoverRectScreen}")
        val base = rec.frames.size
        rule.runOnUiThread { v.startPlayerCoverFlight(tid, m.albumKey, focusTrack = false) }
        rec.step(45)
        var n = 0
        while (v.detailBusy && n < 150) { rec.step(1); n++ }
        rec.step(10)
        dump("player", rec.frames, maxOf(0, base - 2), rec.frames.size)
        println("PROBE[player] base=$base end=${rec.frames.size}")
        rec.end()
    }

    // ── 6. 播放页入口的**退出**（无源整层淡出）────────────────────────
    @Test
    fun playerCoverExit() {
        val v = boot()
        val m = seed(v)
        val tid = m.trackIds.first()
        rule.runOnUiThread { v.play(tid) }
        rule.waitForIdle()
        rule.runOnUiThread { v.playerOpen = true }
        runCatching { rule.waitForIdle() }
        rule.runOnUiThread { v.startPlayerCoverFlight(tid, m.albumKey, focusTrack = false) }
        runCatching { rule.waitUntil(4_000) { v.detailBusy } }
        rule.waitUntil(15_000) { v.openedDetail != null && !v.detailBusy }
        val rec = MotionRecorder(rule, out, "playerExit", mainView = { rule.activity.window.decorView })
        rec.begin()
        rec.step(6)
        val base = rec.frames.size
        rule.runOnUiThread { v.requestCloseDetail() }
        rec.step(45)
        var n = 0
        while (v.detailBusy && n < 200) { rec.step(1); n++ }
        rec.step(10)
        dump("playerExit", rec.frames, maxOf(0, base - 2), rec.frames.size)
        println("PROBE[playerExit] base=$base end=${rec.frames.size}")
        rec.end()
    }

    // ── 7. 音乐库专辑行的**退出**（普通入口）──────────────────────────
    @Test
    fun libraryAlbumExit() {
        val v = boot()
        val m = seed(v)
        rule.runOnUiThread { v.tab = Tab.Library; v.libChip = "albums" }
        runCatching { rule.waitForIdle() }
        rule.runOnUiThread {
            v.openLibraryAlbumDetail(m.albumKey, com.shiyin.music.ui.libFlightKey("album:${m.albumKey}"))
        }
        runCatching { rule.waitUntil(4_000) { v.detailBusy } }
        rule.waitUntil(15_000) { v.openedDetail != null && !v.detailBusy }
        val rec = MotionRecorder(rule, out, "libExit", mainView = { rule.activity.window.decorView })
        rec.begin()
        rec.step(6)
        val base = rec.frames.size
        rule.runOnUiThread { v.requestCloseDetail() }
        rec.step(45)
        var n = 0
        while (v.detailBusy && n < 200) { rec.step(1); n++ }
        rec.step(10)
        dump("libExit", rec.frames, maxOf(0, base - 2), rec.frames.size)
        val hs = rec.series("host:state").associate { it.frame to it.values }
        val coverA = rec.series("detail:coverAlpha").associate { it.frame to (it.values["alpha"] ?: -1f) }
        val item0 = rec.series("detail:#0").associate { it.frame to (it.values["alpha"] ?: -1f) }
        val item2 = rec.series("detail:#2").associate { it.frame to (it.values["alpha"] ?: -1f) }
        for (f in maxOf(0, base - 4) until rec.frames.size) {
            val h = hs[f]
            println("PROBE[libExit] HS f=$f phase=%.0f shown=%.0f surface=%.0f pageA=%.2f scrim=%.2f t=%.2f coverA=%.2f it0=%.2f it2=%.2f".format(
                h?.get("phase") ?: -9f, h?.get("shown") ?: -9f, h?.get("surface") ?: -9f,
                h?.get("pageA") ?: -9f, h?.get("scrim") ?: -9f, h?.get("t") ?: -9f,
                coverA[f] ?: -9f, item0[f] ?: -9f, item2[f] ?: -9f,
            ))
        }
        println("PROBE[libExit] base=$base end=${rec.frames.size}")
        rec.end()
    }
}
