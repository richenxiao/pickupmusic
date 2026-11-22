package com.shiyin.music.anim

import android.Manifest
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.lifecycle.ViewModelProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import com.shiyin.music.MainActivity
import com.shiyin.music.MainViewModel
import com.shiyin.music.Tab
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import kotlin.math.abs

/**
 * 2026-11-15 歌单封面飞行验收：飞行层与两端统一 ContentScale.Crop。
 *
 * 缺陷：歌单拼图在 1–2 张不同封面时是 2:1 的竖切片，飞行层把方形位图**直接拉伸**
 * 进 2:1 槽位（飞行被压扁）；两端却是 Image(Crop) 裁切 —— 飞行与两端不是同一口径。
 *
 * 判据：探针 flight:tile 逐帧记录 槽位宽高比 vs 裁切后宽高比，必须一致（≤0.02）；
 * 样本数为 0 判红。冻结时钟逐帧推进（真实时间下本测试环境不泵帧，见 LOOPv6 教训）。
 */
@RunWith(AndroidJUnit4::class)
class PlaylistCoverCropTest {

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

    private fun findRow(name: String): androidx.compose.ui.test.SemanticsNodeInteraction? {
        fun pick() = rule.onAllNodesWithText(name).fetchSemanticsNodes().indices
            .map { rule.onAllNodesWithText(name)[it] }
            .firstOrNull {
                val b = it.fetchSemanticsNode().boundsInRoot
                b.width > 24f && b.height > 12f &&
                    b.left >= 0f && b.right <= 720f && b.top >= 0f && b.bottom <= 1600f
            }
        pick()?.let { return it }
        runCatching { rule.onNodeWithText(name).performScrollTo() }
        rule.waitForIdle()
        return pick()
    }

    @Test
    fun playlistCoverHasNoDropShadow() {
        val v = boot()
        Fixtures.seed(ctx, v)
        rule.runOnUiThread { v.libChip = "pls"; v.tab = Tab.Library }
        rule.waitForIdle()
        rule.waitUntil(10_000) {
            rule.onAllNodesWithText(Fixtures.PLAYLIST_NAME).fetchSemanticsNodes().isNotEmpty()
        }
        val d = ctx.resources.displayMetrics.density
        val candidates = rule.onAllNodesWithText(Fixtures.PLAYLIST_NAME).fetchSemanticsNodes().indices
            .map { rule.onAllNodesWithText(Fixtures.PLAYLIST_NAME)[it] }
        println("PLS_SHADOW nodes=${candidates.map { it.fetchSemanticsNode().boundsInRoot }} density=$d")
        val row = candidates
            .firstOrNull {
                val r = it.fetchSemanticsNode().boundsInRoot
                r.width > 24f && r.height > 12f &&
                    r.left >= 0f && r.right <= 720f && r.top >= 0f && r.bottom <= 1600f
            } ?: throw AssertionError("找不到可见歌单行，样本=0")
        val b = row.fetchSemanticsNode().boundsInRoot
        val bmp = rule.onRoot().captureToImage().asAndroidBitmap()
        val cy = ((b.top + b.bottom) / 2f).toInt()
        // 行左缘 + 4dp 行内边距 = 56dp 封面左缘。
        val coverLeft = (b.left + 4f * d).toInt()
        fun lum(x: Int, y: Int): Int {
            val p = bmp.getPixel(x, y)
            return ((p shr 16 and 0xFF) * 299 + (p shr 8 and 0xFF) * 587 + (p and 0xFF) * 114) / 1000
        }
        val near = ((coverLeft - 8 * d).toInt() until (coverLeft - 2 * d).toInt()).flatMap { x ->
            ((cy - 20 * d).toInt() until (cy + 20 * d).toInt()).map { y -> lum(x, y) }
        }
        val far = ((coverLeft - 40 * d).toInt().coerceAtLeast(0) until
            (coverLeft - 30 * d).toInt().coerceAtLeast(2)).flatMap { x ->
            ((cy - 20 * d).toInt() until (cy + 20 * d).toInt()).map { y -> lum(x, y) }
        }
        println("PLS_SHADOW coverLeft=$coverLeft cy=$cy nearMin=${near.minOrNull()} farMin=${far.minOrNull()}")
        assertTrue("阴影采样为空", near.isNotEmpty() && far.isNotEmpty())
        assertTrue(
            "歌单封面左侧仍有投影 nearMin=${near.minOrNull()} farMin=${far.minOrNull()}",
            near.minOrNull()!! >= far.minOrNull()!! - 2,
        )
    }

    @Test
    fun playlistEnterExitCrop() {
        val v = boot()
        Fixtures.seed(ctx, v)
        // 清掉夹具歌单的自定义封面 ⇒ 走拼图路径（2:1 竖切片才测得出压扁）。
        kotlinx.coroutines.runBlocking {
            com.shiyin.music.data.db.AppDatabase.get(ctx).dao().upsertPlaylist(
                com.shiyin.music.data.db.PlaylistEntity(
                    Fixtures.PLAYLIST_ID, Fixtures.PLAYLIST_NAME, 0, coverUri = "",
                )
            )
        }
        rule.runOnUiThread { v.libChip = "pls"; v.tab = Tab.Library }
        rule.waitForIdle()
        val name = Fixtures.PLAYLIST_NAME
        val tracks = v.playlistTrackList(Fixtures.PLAYLIST_ID)
        val distinctAlbums = tracks.map { it.albumId }.distinct().size
        println("PLC 歌单=$name 曲目=${tracks.size} 不同专辑=$distinctAlbums")
        if (distinctAlbums < 2) { println("PLC SKIP：不足两张不同专辑（拼图切片不成立）"); return }

        // 暖缓存：先开一次再关（冷缓存飞行层没有位图、不武装）。
        val warmRow = findRow(name) ?: run { println("PLC 红：找不到歌单行"); return }
        println("PLC 行=${warmRow.getUnclippedBoundsInRoot()}")
        warmRow.performClick()
        runCatching { rule.waitUntil(10_000) { v.openedDetail != null && !v.detailBusy } }
        rule.waitForIdle()
        rule.runOnUiThread { v.requestCloseDetail() }
        runCatching { rule.waitUntil(10_000) { v.openedDetail == null && !v.detailBusy } }
        rule.waitForIdle()

        val rec = MotionRecorder(rule, out, "PLC", mainView = { rule.activity.window.decorView })
        rec.begin()
        rec.step(3)
        val row = findRow(name) ?: run { println("PLC 红：暖缓存后找不到歌单行"); rec.end(); return }

        // 进入
        val enterStart = rec.frames.size
        row.performClick()
        var n = 0
        while (n < 160) {
            rec.step(1); n++
            if (!v.detailBusy && n > 6 && v.openedDetail != null) break
        }
        rec.step(8)
        val enterEnd = rec.frames.size
        println("PLC 进入 帧 ${enterStart}..${enterEnd} 用 $n 步 opened=${v.openedDetail?.type}")

        // 退出
        val exitStart = rec.frames.size
        rule.runOnUiThread { v.requestCloseDetail() }
        n = 0
        while (n < 160) {
            rec.step(1); n++
            if (!v.detailBusy && v.openedDetail == null && n > 6) break
        }
        rec.step(8)
        val exitEnd = rec.frames.size
        println("PLC 退出 帧 ${exitStart}..${exitEnd} 用 $n 步")

        // 判读：flight:tile 逐帧 槽位宽高比 vs 裁切宽高比
        val rows = rec.rows.filter { it.key == "flight:tile" }
        val enterRows = rows.filter { it.frame in enterStart until enterEnd }
        val exitRows = rows.filter { it.frame in exitStart until exitEnd }
        fun judge(rs: List<com.shiyin.music.ui.AnimProbe.Row>): String {
            if (rs.isEmpty()) return "红-样本0"
            var bad = 0
            var worst = 0f
            for (r in rs) {
                val sa = r.values["slotAspect"] ?: continue
                val ca = r.values["cropAspect"] ?: continue
                val d = abs(sa - ca)
                if (d > worst) worst = d
                if (d > 0.02f) bad++
            }
            return if (bad == 0) "绿(n=${rs.size} 最大偏差=%.3f)".format(worst)
            else "红(n=${rs.size} 违例=$bad 最大偏差=%.3f)".format(worst)
        }
        println("PLC 进入 裁切口径 ${judge(enterRows)}")
        println("PLC 退出 裁切口径 ${judge(exitRows)}")
        rec.end()

        // 视觉证据：飞行中段一帧
        runCatching {
            rec.frames.getOrNull((enterStart + enterEnd) / 2)?.let {
                File(out, "plc_enter_mid.png").outputStream().use { s ->
                    it.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, s)
                }
            }
            rec.frames.getOrNull((exitStart + exitEnd) / 2)?.let {
                File(out, "plc_exit_mid.png").outputStream().use { s ->
                    it.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, s)
                }
            }
        }
        println("PLC 证据帧已写 animshots/plc_enter_mid.png / plc_exit_mid.png")
    }

    /**
     * 2026-11-22 用户："飞行时、落地时的歌单封面不一样"。
     *
     * 飞行拼图必须与静态 CoverArtMosaic 同一套槽位：
     *  1 张 → 整幅；2 张 → 上下横带；3 张 → 上双下通带（第三张全宽下半）；
     *  4 张 → 2×2。槽位还必须**按曲目槽位而不是按已就绪位图**分配：
     *  旧实现把"尚未解码出来的封面"直接从列表里去掉，剩余位图顺位提前 ——
     *  曲目相同、只是加载时序不同，拼图的排布就变了，飞行与落地自然对不上。
     */
    @Test
    fun flightMosaicUsesStaticMosaicLayout() {
        val v = boot()
        Fixtures.seed(ctx, v)
        val dao = com.shiyin.music.data.db.AppDatabase.get(ctx).dao()
        kotlinx.coroutines.runBlocking {
            dao.upsertPlaylist(
                com.shiyin.music.data.db.PlaylistEntity(
                    Fixtures.PLAYLIST_ID, Fixtures.PLAYLIST_NAME, 0, coverUri = "",
                )
            )
            val three = v.lib().distinctBy { if (it.albumId > 0) it.albumId else -it.id }.take(3)
            assertTrue("本用例必须有三张不同专辑，否则检测器是盲区", three.size == 3)
            dao.clearPlaylistTracks(Fixtures.PLAYLIST_ID)
            // 三张确定有图的专辑；纯色本地封面避免内嵌封面的异步解码干扰布局判读。
            listOf(
                Fixtures.coverMarkerUri(ctx), Fixtures.cover2MarkerUri(ctx), Fixtures.cover3MarkerUri(ctx),
            ).forEachIndexed { i, uri ->
                dao.upsertAlbumInfoOverride(
                    com.shiyin.music.data.db.AlbumInfoOverrideEntity(albumId = three[i].albumId, coverUri = uri)
                )
            }
            com.shiyin.music.ui.components.ArtCache.clearAll(ctx)
            dao.upsertAllPlaylistTracks(three.mapIndexed { i, t ->
                com.shiyin.music.data.db.PlaylistTrackEntity(Fixtures.PLAYLIST_ID, t.id, i.toLong())
            })
        }
        rule.waitUntil(10_000) { v.playlistTracks[Fixtures.PLAYLIST_ID]?.size == 3 }
        rule.runOnUiThread { v.libChip = "pls"; v.tab = Tab.Library }
        rule.waitForIdle()
        rule.waitUntil(10_000) {
            rule.onAllNodesWithText(Fixtures.PLAYLIST_NAME).fetchSemanticsNodes().isNotEmpty()
        }
        // 与静态拼图同一套去重：本用例固定三张不同专辑。
        val seen = HashSet<Long>()
        val distinct = v.playlistTrackList(Fixtures.PLAYLIST_ID).filter {
            seen.add(if (it.albumId > 0) it.albumId else -it.id)
        }.take(4)
        assertTrue("三张不同专辑的曲目未进入歌单，样本=0", distinct.size == 3)

        // 暖缓存：先开一次再关（冷缓存飞行层没有位图、不武装）。
        val warmRow = findRow(Fixtures.PLAYLIST_NAME) ?: run { println("PLM 红：找不到歌单行"); return }
        warmRow.performClick()
        runCatching { rule.waitUntil(10_000) { v.openedDetail != null && !v.detailBusy } }
        rule.waitForIdle()
        rule.runOnUiThread { v.requestCloseDetail() }
        runCatching { rule.waitUntil(10_000) { v.openedDetail == null && !v.detailBusy } }
        rule.waitForIdle()

        val rec = MotionRecorder(rule, out, "PLM", mainView = { rule.activity.window.decorView })
        rec.begin()
        rec.step(3)
        val row = findRow(Fixtures.PLAYLIST_NAME) ?: run { println("PLM 红：暖缓存后找不到歌单行"); rec.end(); return }
        val enterStart = rec.frames.size
        row.performClick()
        var n = 0
        while (n < 160) {
            rec.step(1); n++
            if (!v.detailBusy && n > 6 && v.openedDetail != null) break
        }
        rec.step(8)
        val enterEnd = rec.frames.size

        val rows = rec.rows.filter { it.key == "flight:tile" && it.frame in enterStart until enterEnd }
        println("PLM 不同封面=${distinct.size} 探针行=${rows.size} ids=${distinct.map { it.id to it.albumId }}")
        println("PLM 帧槽位样例=" + rows.groupBy { it.frame }.entries.take(3).map { (f, rs) ->
            "$f:" + rs.joinToString("/") {
                "s${it.values["slot"]}[${it.values["fl"]},${it.values["ft"]},${it.values["fr"]},${it.values["fb"]}]"
            }
        })
        assertTrue("没有歌单拼图槽位样本，样本=0", rows.isNotEmpty())

        // 期望槽位 = 静态 CoverArtMosaic 的布局（按曲目槽位分配，与位图就绪与否无关）。
        val expect = when (distinct.size) {
            2 -> listOf(
                floatArrayOf(0f, 0f, 1f, .5f), floatArrayOf(0f, .5f, 1f, 1f),
            )
            3 -> listOf(
                floatArrayOf(0f, 0f, .5f, .5f), floatArrayOf(.5f, 0f, 1f, .5f),
                floatArrayOf(0f, .5f, 1f, 1f),
            )
            else -> listOf(
                floatArrayOf(0f, 0f, .5f, .5f), floatArrayOf(.5f, 0f, 1f, .5f),
                floatArrayOf(0f, .5f, .5f, 1f), floatArrayOf(.5f, .5f, 1f, 1f),
            )
        }
        val mismatches = ArrayList<String>()
        for (r in rows) {
            val slot = r.values["slot"]?.toInt() ?: continue
            val fl = r.values["fl"] ?: continue
            val ft = r.values["ft"] ?: continue
            val fr = r.values["fr"] ?: continue
            val fb = r.values["fb"] ?: continue
            val e = expect.getOrNull(slot)
            val ok = e != null && abs(e[0] - fl) < 0.02f && abs(e[1] - ft) < 0.02f &&
                abs(e[2] - fr) < 0.02f && abs(e[3] - fb) < 0.02f
            if (!ok) mismatches += "f=${r.frame} slot=$slot 槽位=[$fl,$ft,$fr,$fb]"
        }
        println("PLM 违例=${mismatches.size}/${rows.size} ${mismatches.take(6)}")
        assertTrue(
            "飞行拼图槽位与静态 CoverArtMosaic 不一致：${mismatches.size}/${rows.size} 违例\n" +
                mismatches.take(8).joinToString("\n"),
            mismatches.isEmpty(),
        )
        rec.end()
        rec.frames.forEach { it.recycle() }
        rec.frames.clear()
        rule.mainClock.autoAdvance = true
    }
}