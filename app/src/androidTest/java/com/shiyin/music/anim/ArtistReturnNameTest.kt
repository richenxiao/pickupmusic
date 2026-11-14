package com.shiyin.music.anim

import android.Manifest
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

/**
 * 2026-11-15 A4：专辑页 → 歌手页 → 返回专辑页，专辑页上的**歌手名**逐帧取证。
 *
 * 用户真机录屏现象（修前）：
 *  ① 飞行字为橙棕 a700(140,73,26)，落地交接瞬间专辑页目标字是灰 n600(130,121,106)，
 *     约 0.2s 后再渐变回橙 —— 落地处颜色突变。
 *  ② 飞行期间目标位置的静态歌手名未被隐藏，与飞行字同屏错开几像素 = 重影。
 *
 * 本用例盯的是**专辑页上的歌手名**（detail:artist 探针：alpha + rgb + 颜色进度 cp），
 * 不是歌手页写真上的大字。红绿如实输出，不断言失败退出（取证用例）。
 */
@RunWith(AndroidJUnit4::class)
class ArtistReturnNameTest {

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

    @Test
    fun albumArtistReturn() {
        val v = boot()
        val m = Fixtures.seed(ctx, v)
        rule.runOnUiThread { v.tab = Tab.Library; v.libChip = "albums" }
        rule.waitForIdle()

        val tracks = v.albumOrder(m.albumKey)
        val artists = v.albumArtistSet(tracks).filter { it.isNotBlank() }
        println("PROBE[A4] album=${m.albumKey} artists=$artists")
        if (artists.size != 1) {
            println("PROBE[A4] 红：夹具专辑不是单一歌手，album-artist 飞行通道不存在")
            return
        }
        val name = artists.first()
        val aKey = "album-artist-$name"

        val rec = MotionRecorder(rule, out, "A4", mainView = { rule.activity.window.decorView })
        rec.begin()
        rec.step(3)

        // 专辑 → 歌手（enter）
        rule.runOnUiThread {
            v.openLibraryAlbumDetail(m.albumKey, com.shiyin.music.ui.libFlightKey("album:${m.albumKey}"))
        }
        rec.step(2)
        var n = 0
        while (v.detailBusy && n < 150) { rec.step(1); n++ }
        rec.step(6)
        println("PROBE[A4] enter 用 $n 帧 landed opened=${v.openedDetail?.type}/${v.openedDetail?.flightKey}")

        rule.runOnUiThread { v.goAlbumArtistOf(m.albumKey) }
        rec.step(2)
        n = 0
        while (v.detailBusy && n < 150) { rec.step(1); n++ }
        rec.step(6)
        println("PROBE[A4] toArtist 用 $n 帧 opened=${v.openedDetail?.type}/${v.openedDetail?.flightKey}")

        // 歌手 → 专辑（exit，缺陷窗口）
        val exitStart = rec.frames.size
        rule.runOnUiThread { v.requestCloseDetail() }
        val flightFrames = ArrayList<Int>()
        n = 0
        repeat(80) {
            rec.step(1)
            n++
            val t = com.shiyin.music.ui.Flight.t
            val fk = com.shiyin.music.ui.Flight.key
            if (fk == aKey && t > 0f && t < 1f) flightFrames += rec.frames.size - 1
            if (!v.detailBusy && !v.detailPromoteBehind && n > 6) return@repeat
        }
        rec.step(8)
        val exitEnd = rec.frames.size
        println("PROBE[A4] exitStart=$exitStart exitEnd=$exitEnd flightFrames=${flightFrames.size} " +
            "opened=${v.openedDetail?.type}/${v.openedDetail?.flightKey}")

        // ── 判读 ──
        val rows = rec.series("detail:artist").filter { it.frame >= exitStart }
        var bad = 0
        var landingRow: com.shiyin.music.ui.AnimProbe.Row? = null
        for (r in rows) {
            val a = r.values["alpha"] ?: continue
            val cr = r.values["cr"] ?: -1f
            val cg = r.values["cg"] ?: -1f
            val cb = r.values["cb"] ?: -1f
            val cp = r.values["cp"] ?: -1f
            val inFlight = r.frame in flightFrames
            val tag = when {
                inFlight && a > 0.01f -> { bad++; "红-飞行中目标可见" }
                !inFlight && a > 0.5f && (cr < 136f || cg > 80f) -> { bad++; "红-落地后是灰" }
                !inFlight && a > 0.5f -> if (landingRow == null) { landingRow = r; "落" } else "稳"
                else -> "隐"
            }
            println("PROBE[A4] f=${r.frame} alpha=%.2f rgb=(%.0f,%.0f,%.0f) cp=%.2f %s"
                .format(a, cr, cg, cb, cp, tag))
        }
        // 交接：飞行体最后一帧与目标名字重现帧不能有空洞（也不能长期叠两层）
        val flyerRows = rec.series("text:title").filter { it.frame >= exitStart }
        val flyerLast = flyerRows.maxByOrNull { it.frame }?.frame
        println("PROBE[A4] flyerLast=$flyerLast landing=${landingRow?.frame}")
        if (landingRow == null) { println("PROBE[A4] 红：返回后专辑页歌手名没有回来"); bad++ }
        if (flyerLast != null && landingRow != null && landingRow.frame - flyerLast > 2) {
            println("PROBE[A4] 红：飞行体消失到目标出现空了 ${landingRow.frame - flyerLast} 帧"); bad++
        }
        println("PROBE[A4] 判=${if (bad == 0) "绿" else "红 bad=$bad"}")
        rec.end()
    }

    /**
     * A24 正控（色相口径改动后）：歌手页落定后写真是**被压暗**的纯色块。
     * 合成一组"探针在动、像素没动"的 flight:cover 行 —— A24 必须判红（像素没跟着飞），
     * 且**不能**是"找不到色块"那种红（那就说明色相口径把压暗块丢了）。
     */
    @Test
    fun a24DarkenedBlockPositiveControl() {
        val v = boot()
        val m = Fixtures.seed(ctx, v)
        val name = m.artists.firstOrNull() ?: m.artistName
        rule.runOnUiThread { v.tab = Tab.Library; v.libChip = "artists" }
        rule.waitForIdle()
        val key = com.shiyin.music.ui.libFlightKey("artist:$name")
        runCatching { rule.waitUntil(8_000) { v.titleAnchorOf(key) != null } }
        rule.runOnUiThread { v.openLibraryArtistDetail(name, key, 56f, 28f) }
        var n = 0
        rule.mainClock.autoAdvance = true
        while (v.detailBusy && n < 150) { rule.mainClock.advanceTimeByFrame(); n++ }
        rule.waitForIdle()
        println("PROBE[A24ctrl] opened=${v.openedDetail?.type} name=$name")

        val rec = MotionRecorder(rule, out, "A24ctrl", mainView = { rule.activity.window.decorView })
        rec.begin()
        // 探针假位移：rect 每帧右移 8px；写真像素块静止不动。
        repeat(10) {
            val off = it * 8f
            com.shiyin.music.ui.AnimProbe.record(
                "flight:cover",
                mapOf("l" to (40f + off), "t" to 120f, "r" to (640f + off), "b" to 720f),
            )
            rec.step(1)
        }
        val verdict = assertCoverFlyerReal("ctrl", rec, Fixtures.ARTIST, 0, rec.frames.size - 1, 2f)
        println("PROBE[A24ctrl] verdict=$verdict")
        val ok = verdict != null &&
            !verdict.contains("找不到") && !verdict.contains("样本不足") &&
            !verdict.contains("没动")
        println("PROBE[A24ctrl] 判=${if (ok) "绿（压暗块被色相口径找到，且正确判红）" else "红（口径问题：$verdict）"}")
        rec.end()
    }
}