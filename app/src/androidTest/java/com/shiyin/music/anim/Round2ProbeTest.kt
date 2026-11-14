package com.shiyin.music.anim

import android.Manifest
import android.graphics.Bitmap
import androidx.compose.ui.test.junit4.createAndroidComposeRule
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
 * 2026-11-15 第二轮验收取证。
 *
 * 三个待定位问题：
 *  ① 播放页 → 专辑：整段转场"闪白"（不是阴影残留）。播放页是**独立窗口**，
 *    主窗口 decorView 截不到它，只能用 uiAutomation.takeScreenshot() 拿合成帧。
 *  ② 搜索 → 歌手 / 音乐库 → 歌手：飞行文字整段抽动（≠ 起飞首帧双写）。
 *  ③ 歌手写真落地后压暗才"补完"一帧。
 *
 * 本用例只取证，不判定产品对错。
 */
@RunWith(AndroidJUnit4::class)
class Round2ProbeTest {

    @get:Rule(order = 0)
    val permission: GrantPermissionRule = GrantPermissionRule.grant(Manifest.permission.READ_MEDIA_AUDIO)

    @get:Rule(order = 1)
    val rule = createAndroidComposeRule<MainActivity>()

    private val inst get() = InstrumentationRegistry.getInstrumentation()
    private val ctx get() = inst.targetContext
    private val out get() = File(ctx.getExternalFilesDir(null), "animshots").apply { mkdirs() }
    private val density get() = ctx.resources.displayMetrics.density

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

    private fun anchorStr(a: com.shiyin.music.ui.TextAnchor?): String =
        if (a == null) "null" else "%.1f,%.1f,%.1fx%.1f,%.2fsp,avail=%.0f,max=%d".format(
            a.x, a.y, a.width, a.height, a.fontSizeSp, a.availWidthPx, a.maxLines,
        )

    /** 飞行探针的逐帧表：p / x / y / 字号比 / 前缀长度 / 段数 / 终态行数。 */
    private fun dumpFlyer(tag: String, rec: MotionRecorder, key: String = "text:title") {
        val rows = rec.series(key)
        println("PROBE[$tag] FLYER 帧 p x y sx sy n segs termLines tw th")
        var prevX = Float.NaN; var prevY = Float.NaN; var prevS = Float.NaN
        for (r in rows) {
            val p = r.values["p"] ?: -9f
            val x = r.values["x"] ?: -9f
            val y = r.values["y"] ?: -9f
            val sx = r.values["sx"] ?: -9f
            val sy = r.values["sy"] ?: -9f
            val n = r.values["prefixLenUsed"] ?: -1f
            val segs = r.values["segN"] ?: -1f
            val tl = r.values["termLineCount"] ?: -1f
            val tw = r.values["tw"] ?: -1f
            val th = r.values["th"] ?: -1f
            val dy = if (prevY.isNaN()) 0f else y - prevY
            val dx = if (prevX.isNaN()) 0f else x - prevX
            val ds = if (prevS.isNaN()) 0f else sx - prevS
            println(
                "PROBE[$tag] FLYER f=${r.frame} p=%.3f x=%.1f y=%.1f dx=%+.1f dy=%+.1f sx=%.3f dsx=%+.4f sy=%.3f n=%.0f segs=%.0f tLines=%.0f tw=%.0f th=%.0f"
                    .format(p, x, y, dx, dy, sx, ds, sy, n, segs, tl, tw, th),
            )
            prevX = x; prevY = y; prevS = sx
        }
    }

    // ── ② 搜索 → 歌手 ─────────────────────────────────────────────────
    @Test
    fun searchArtistEnter() {
        val v = boot()
        val m = seed(v)
        val all = v.libraryArtistEntries().map { it.key }
        println("PROBE[searchArtist] ARTISTS=" + all.map { "$it(${it.length})" })
        val name = all.maxByOrNull { it.length } ?: "Dirty Moss"
        println("PROBE[searchArtist] PICK=$name len=${name.length}")
        rule.runOnUiThread { v.tab = Tab.Search; v.q = name }
        runCatching { rule.waitForIdle() }
        val key = "search-top-artist-$name"
        val ok = runCatching { rule.waitUntil(8_000) { v.titleAnchorOf(key) != null } }.isSuccess
        println("PROBE[searchArtist] anchorReady=$ok anchor=${anchorStr(v.titleAnchorOf(key))} q=${v.q}")
        if (!ok) return
        val rec = MotionRecorder(rule, out, "searchArtist", mainView = { rule.activity.window.decorView })
        rec.begin()
        rec.step(6)
        val base = rec.frames.size
        rule.runOnUiThread { v.openSearchArtistDetail(name, key, 56f * density, 28f) }
        var lastAnchor: String? = anchorStr(v.titleAnchorOf(key))
        repeat(55) { i ->
            rec.step(1) { f, _ ->
                val a = anchorStr(v.titleAnchorOf(key))
                val ft = com.shiyin.music.ui.Flight.t
                println("PROBE[searchArtist] SRC f=$f t=%.3f anchor=$a busy=${v.detailBusy} hidden=${v.detailTextHiddenKey} aHidden=${v.detailArtistTextHiddenKey} fk=${v.detailFlightKey}".format(ft))
                if (a != lastAnchor) {
                    println("PROBE[searchArtist] SRC_CHANGED f=$f old=$lastAnchor new=$a")
                    lastAnchor = a
                }
            }
        }
        dumpFlyer("searchArtist", rec)
        println("PROBE[searchArtist] base=$base end=${rec.frames.size} opened=${v.openedDetail?.flightKey}")
        rec.end()
    }

    // ── ② 音乐库列表行 → 歌手 ─────────────────────────────────────────
    @Test
    fun libArtistEnter() {
        val v = boot()
        val m = seed(v)
        val all = v.libraryArtistEntries().map { it.key }
        println("PROBE[libArtist] ARTISTS=" + all.map { "$it(${it.length})" })
        val name = all.maxByOrNull { it.length } ?: "Dirty Moss"
        println("PROBE[libArtist] PICK=$name len=${name.length}")
        rule.runOnUiThread { v.tab = Tab.Library; v.libChip = "artists" }
        runCatching { rule.waitForIdle() }
        val key = com.shiyin.music.ui.libFlightKey("artist:$name")
        val ok = runCatching { rule.waitUntil(8_000) { v.titleAnchorOf(key) != null } }.isSuccess
        println("PROBE[libArtist] anchorReady=$ok key=$key anchor=${anchorStr(v.titleAnchorOf(key))}")
        if (!ok) return
        val rec = MotionRecorder(rule, out, "libArtist", mainView = { rule.activity.window.decorView })
        rec.begin()
        rec.step(6)
        val base = rec.frames.size
        rule.runOnUiThread { v.openLibraryArtistDetail(name, key, 56f, 28f) }
        var lastAnchor: String? = anchorStr(v.titleAnchorOf(key))
        repeat(55) { i ->
            rec.step(1) { f, _ ->
                val a = anchorStr(v.titleAnchorOf(key))
                val ft = com.shiyin.music.ui.Flight.t
                println("PROBE[libArtist] SRC f=$f t=%.3f anchor=$a busy=${v.detailBusy} hidden=${v.detailTextHiddenKey} aHidden=${v.detailArtistTextHiddenKey} fk=${v.detailFlightKey}".format(ft))
                if (a != lastAnchor) {
                    println("PROBE[libArtist] SRC_CHANGED f=$f old=$lastAnchor new=$a")
                    lastAnchor = a
                }
            }
        }
        dumpFlyer("libArtist", rec)
        println("PROBE[libArtist] base=$base end=${rec.frames.size} opened=${v.openedDetail?.flightKey}")
        rec.end()
    }


    // ── ② 长名（模拟真实设备上的长歌手名）：尾部层通道开启后是否抽动 ────────
    private val LONG_ARTIST = "Dirty Moss 超长名字测试用例二三行真的很长很长再长一点吧"

    @Test
    fun searchLongNameEnter() {
        val v = boot()
        seed(v)
        rule.runOnUiThread { v.mergeArtist("Dirty Moss", LONG_ARTIST) }
        runCatching { rule.waitUntil(10_000) { v.artistsMap().keys.contains(LONG_ARTIST) } }
        // 合并后的新名字没有写真覆盖，补一张（否则飞行体无图、整页像是空的）
        runCatching {
            val f = File(ctx.filesDir, "fixtures/artist.png")
            if (f.exists()) kotlinx.coroutines.runBlocking {
                com.shiyin.music.data.db.AppDatabase.get(ctx).dao().upsertArtistImageOverride(
                    com.shiyin.music.data.db.ArtistImageOverrideEntity(
                        LONG_ARTIST, android.net.Uri.fromFile(f).toString(), 1L,
                    ),
                )
            }
            com.shiyin.music.ui.components.ArtCache.clearAll(ctx)
            rule.waitForIdle()
        }
        rule.runOnUiThread { v.tab = Tab.Search; v.q = "Dirty" }
        runCatching { rule.waitForIdle() }
        val key = "search-top-artist-$LONG_ARTIST"
        val ok = runCatching { rule.waitUntil(8_000) { v.titleAnchorOf(key) != null } }.isSuccess
        println("PROBE[searchLong] anchorReady=$ok anchor=${anchorStr(v.titleAnchorOf(key))} len=${LONG_ARTIST.length}")
        if (ok) {
            val rec = MotionRecorder(rule, out, "searchLong", mainView = { rule.activity.window.decorView })
            rec.begin()
            rec.step(6)
            val base = rec.frames.size
            rule.runOnUiThread { v.openSearchArtistDetail(LONG_ARTIST, key, 56f * density, 28f) }
            repeat(60) {
                rec.step(1) { f, _ ->
                    println("PROBE[searchLong] SRC f=$f t=%.3f hidden=${v.detailTextHiddenKey} fk=${v.detailFlightKey}".format(com.shiyin.music.ui.Flight.t))
                }
            }
            dumpFlyer("searchLong", rec)
            for (r in rec.series("title:tail")) println("PROBE[searchLong] TAIL f=${r.frame} ${r.values}")
            for (r in rec.series("detail:title")) println("PROBE[searchLong] DTITLE f=${r.frame} ${r.values}")
            println("PROBE[searchLong] base=$base end=${rec.frames.size}")
            rec.end()
        }
        rule.runOnUiThread { v.unmergeArtist("Dirty Moss") }
    }

    @Test
    fun libLongNameEnter() {
        val v = boot()
        seed(v)
        rule.runOnUiThread { v.mergeArtist("Dirty Moss", LONG_ARTIST) }
        runCatching { rule.waitUntil(10_000) { v.artistsMap().keys.contains(LONG_ARTIST) } }
        // 合并后的新名字没有写真覆盖，补一张（否则飞行体无图、整页像是空的）
        runCatching {
            val f = File(ctx.filesDir, "fixtures/artist.png")
            if (f.exists()) kotlinx.coroutines.runBlocking {
                com.shiyin.music.data.db.AppDatabase.get(ctx).dao().upsertArtistImageOverride(
                    com.shiyin.music.data.db.ArtistImageOverrideEntity(
                        LONG_ARTIST, android.net.Uri.fromFile(f).toString(), 1L,
                    ),
                )
            }
            com.shiyin.music.ui.components.ArtCache.clearAll(ctx)
            rule.waitForIdle()
        }
        rule.runOnUiThread { v.tab = Tab.Library; v.libChip = "artists" }
        runCatching { rule.waitForIdle() }
        val key = com.shiyin.music.ui.libFlightKey("artist:$LONG_ARTIST")
        val ok = runCatching { rule.waitUntil(8_000) { v.titleAnchorOf(key) != null } }.isSuccess
        println("PROBE[libLong] anchorReady=$ok anchor=${anchorStr(v.titleAnchorOf(key))} len=${LONG_ARTIST.length}")
        if (ok) {
            val rec = MotionRecorder(rule, out, "libLong", mainView = { rule.activity.window.decorView })
            rec.begin()
            rec.step(6)
            val base = rec.frames.size
            rule.runOnUiThread { v.openLibraryArtistDetail(LONG_ARTIST, key, 56f, 28f) }
            repeat(60) {
                rec.step(1) { f, _ ->
                    println("PROBE[libLong] SRC f=$f t=%.3f hidden=${v.detailTextHiddenKey} fk=${v.detailFlightKey}".format(com.shiyin.music.ui.Flight.t))
                }
            }
            dumpFlyer("libLong", rec)
            for (r in rec.series("title:tail")) println("PROBE[libLong] TAIL f=${r.frame} ${r.values}")
            for (r in rec.series("detail:title")) println("PROBE[libLong] DTITLE f=${r.frame} ${r.values}")
            println("PROBE[libLong] base=$base end=${rec.frames.size}")
            rec.end()
        }
        rule.runOnUiThread { v.unmergeArtist("Dirty Moss") }
    }

    // ── ③ 歌手写真落地前后：写真底部亮度 + 压暗探针 ────────────────────
    @Test
    fun artistLandingScrim() {
        val v = boot()
        val m = seed(v)
        val all = v.libraryArtistEntries().map { it.key }
        println("PROBE[libArtist] ARTISTS=" + all.map { "$it(${it.length})" })
        val name = all.maxByOrNull { it.length } ?: "Dirty Moss"
        println("PROBE[libArtist] PICK=$name len=${name.length}")
        rule.runOnUiThread { v.tab = Tab.Library; v.libChip = "artists" }
        runCatching { rule.waitForIdle() }
        val key = com.shiyin.music.ui.libFlightKey("artist:$name")
        runCatching { rule.waitUntil(8_000) { v.titleAnchorOf(key) != null } }
        val rec = MotionRecorder(rule, out, "artistLand", mainView = { rule.activity.window.decorView })
        rec.begin()
        rec.step(6)
        val base = rec.frames.size
        rule.runOnUiThread { v.openLibraryArtistDetail(name, key, 56f, 28f) }
        repeat(55) { i ->
            rec.step(1) { f, bmp ->
                val ft = com.shiyin.music.ui.Flight.t
                // 写真底部压暗带：屏幕底部 25% 那条渐变的中点附近采样
                val y = (bmp.height * 0.52f).toInt()
                val x = bmp.width / 2
                val px = bmp.getPixel(x, y)
                val lum = (android.graphics.Color.red(px) * 299 +
                    android.graphics.Color.green(px) * 587 + android.graphics.Color.blue(px) * 114) / 1000
                // 再做一条更靠下的采样（压暗最深的地方）
                val y2 = (bmp.height * 0.58f).toInt().coerceAtMost(bmp.height - 1)
                val px2 = bmp.getPixel(x, y2)
                val lum2 = (android.graphics.Color.red(px2) * 299 +
                    android.graphics.Color.green(px2) * 587 + android.graphics.Color.blue(px2) * 114) / 1000
                println("PROBE[artistLand] f=$f t=%.3f lum_mid=$lum lum_low=$lum2 busy=${v.detailBusy} opened=${v.openedDetail?.type}".format(ft))
            }
        }
        val hero = rec.series("detail:heroAlpha").associate { it.frame to (it.values["alpha"] ?: -1f) }
        val hstate = rec.series("host:state").associate { it.frame to it.values }
        for (f in maxOf(0, base - 2) until rec.frames.size) {
            val h = hstate[f]
            println("PROBE[artistLand] HS f=$f t=%.3f phase=%.0f scrim=%.3f hero=%.1f busy=${v.detailBusy}".format(
                h?.get("t") ?: -9f, h?.get("phase") ?: -9f, h?.get("scrim") ?: -9f, hero[f] ?: -9f,
            ))
        }
        println("PROBE[artistLand] base=$base end=${rec.frames.size}")
        rec.end()
    }

    /** 平均亮度 / 近白（>244）占比 / 奶油色占比。 */
    private fun stats(b: Bitmap): Triple<Float, Float, Float> {
        val w = b.width; val h = b.height
        val px = IntArray(w * h)
        b.getPixels(px, 0, w, 0, 0, w, h)
        var sum = 0.0; var white = 0; var cream = 0; var total = 0
        var y = 0
        while (y < h) {
            var x = 0
            while (x < w) {
                val p = px[y * w + x]
                val r = p shr 16 and 0xFF; val g = p shr 8 and 0xFF; val bl = p and 0xFF
                val lum = (r * 299 + g * 587 + bl * 114) / 1000.0
                sum += lum
                if (lum > 244.0) white++
                if (abs(r - 245) <= 14 && abs(g - 234) <= 14 && abs(bl - 216) <= 14) cream++
                total++
                x += 4
            }
            y += 4
        }
        return Triple((sum / total).toFloat(), white.toFloat() / total, cream.toFloat() / total)
    }
}