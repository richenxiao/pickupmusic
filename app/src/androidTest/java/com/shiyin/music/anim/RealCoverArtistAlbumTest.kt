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
import com.shiyin.music.data.albumKeyOf
import com.shiyin.music.data.db.AppDatabase
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import kotlin.math.abs

/**
 * E 用例（2026-11-14 用户报告）：**真实位图封面（冷缓存）+ 真实点击** 的
 * 歌手页 → 专辑 进入/退出，检查整屏近白尖峰（闪白）并逐帧输出 text:title 颜色探针。
 *
 * 与 [ArtistBugRegressionTest] 的差异：
 *  · 上一版用夹具纯色封面、VM 命令驱动；本版用库里**真实嵌入封面**、点击驱动；
 *  · 冷缓存（ArtCache.clearAll + 清掉该专辑/歌手的自定义覆盖），强制飞行期间解码位图；
 *  · 这正是用户看到"专辑页两部分闪白光"的条件（真实封面解码 + 真实点击时序）。
 */
@RunWith(AndroidJUnit4::class)
class RealCoverArtistAlbumTest {

    @get:Rule(order = 0)
    val permission: GrantPermissionRule = GrantPermissionRule.grant(Manifest.permission.READ_MEDIA_AUDIO)

    @get:Rule(order = 1)
    val rule = createAndroidComposeRule<MainActivity>()

    private val ctx get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val out get() = File(ctx.getExternalFilesDir(null), "animshots").apply { mkdirs() }

    private companion object {
        /**
         * 固定夹具身份（2026-11-17 预检）：每次安装都写同一份数据，入口不再随设备曲库而变。
         * 名字里不放 `·`/`,`/`&` 等分隔符——`MediaScanner.splitArtists` 会把它们当多歌手拆开，
         * 拆分后的名字与夹具名对不上（实测 "ZZ·FIXTURE·歌手" 拆成 "ZZ·FI"、"ZZFIXTUREARTIST" 拆成 "ZZFI"——
         * 可见 `x` 本身也被当分隔符）。
         */
        const val FIX_ALBUM = "ZZALBUMALPHA"
        const val FIX_ARTIST = "ZZALPHAARTIST"
        val FIX_TITLES = listOf("ZZTRACKONE", "ZZTRACKTWO", "ZZTRACKTHREE")
        /** 固定 DATE_ADDED（2030 前后），让夹具在「最近添加」排序里恒居首位。 */
        const val FIX_DATE_ADDED = 1_900_000_000L
    }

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
                (r.right.value - r.left.value) >= 1f && (r.bottom.value - r.top.value) >= 1f && r.left.value >= 0f && r.right.value <= 360f && r.top.value >= 0f && r.bottom.value <= 800f
            }

    /** 真实触摸注入（px 坐标），与手工 adb tap 同一条链路。 */
    private fun rawClick(x: Float, y: Float) {
        val down = android.view.MotionEvent.obtain(0L, 0L, android.view.MotionEvent.ACTION_DOWN, x, y, 0)
        val up = android.view.MotionEvent.obtain(0L, 1L, android.view.MotionEvent.ACTION_UP, x, y, 0)
        rule.runOnUiThread {
            rule.activity.window.decorView.dispatchTouchEvent(down)
            rule.activity.window.decorView.dispatchTouchEvent(up)
        }
        down.recycle(); up.recycle()
    }

    /** 点一次；节点在每次点击前重新查询（上一轮的引用会失效，BUG-9 同因）。 */
    private fun clickText(title: String, tries: Int = 3): Boolean {
        repeat(tries) {
            val n = visibleText(title) ?: run { runCatching { rule.waitForIdle() }; return@repeat }
            val pt = runCatching { n.fetchSemanticsNode().boundsInWindow.center }.getOrNull()
            if (pt != null) rawClick(pt.x, pt.y) else n.performClick()
            return true
        }
        return false
    }

    @Test
    fun e1_realCoverArtistAlbumEnterExit() {
        val v = boot()
        // 2026-11-17 预检：固定夹具。原先按「曲数最多的专辑」选入口，选到哪张随设备曲库
        // 而变，出生提交与当前提交的两次跑就不是同一份数据。现在由本用例自己往
        // MediaStore 写三首固定曲目（固定歌手/专辑/曲名/内嵌封面位图），每次安装同样数据。
        seedFixedAlbum(ctx)
        rule.runOnUiThread { v.rescanSilently() }
        rule.waitUntil(60_000) { v.tracksRaw.any { it.album == FIX_ALBUM } }
        val tracks = v.tracksRaw.filter { it.albumId > 0 }
        val group = tracks.filter { it.album == FIX_ALBUM && it.artist == FIX_ARTIST }
        if (group.size != FIX_TITLES.size) {
            throw AssertionError("REAL 红：固定夹具曲目数=${group.size}（应 ${FIX_TITLES.size}）")
        }
        val t = group.first()
        val albumId = t.albumId
        val albumName = t.album
        val artistName = t.artist
        val albKey = albumKeyOf(albumName, artistName, albumId)
        runBlocking {
            val dao = AppDatabase.get(ctx).dao()
            dao.deleteAlbumInfoOverride(albumId)
            dao.deleteArtistImageOverride(artistName)
        }
        com.shiyin.music.ui.components.ArtCache.clearAll(ctx)
        com.shiyin.music.ui.components.ArtCache.invalidateAlbum(ctx, albumId)

        // 固定夹具曲目的 DATE_ADDED 是固定的很新值 ⇒ 按"最近添加"排序时恒在首位；
        // 设备上若残留了 A-Z 排序设置，夹具会被排到列表末尾而不可见（实测红）。
        rule.runOnUiThread { v.libSortAz = false; v.tab = Tab.Library; v.libChip = "artists" }
        runCatching { rule.waitForIdle() }
        val entries = v.libraryArtistEntries()
        println(
            "REAL 诊断 libChip=${v.libChip} tracks=${v.tracksRaw.size} artists=${entries.size} " +
                "hasFix=${entries.any { it.key == artistName }} 前3=${entries.take(3).map { it.key }}",
        )
        runCatching { rule.waitUntil(10_000) { visibleText(artistName) != null } }
        if (!clickText(artistName)) { throw AssertionError("REAL 红: 找不到/点不到歌手行 '$artistName'") }
        runCatching { rule.waitUntil(15_000) { v.detailBusy } }
        rule.waitUntil(15_000) { v.openedDetail != null && !v.detailBusy }

        val scrolled = runCatching {
            rule.onNodeWithTag("artist_detail_list")
                .performScrollToNode(androidx.compose.ui.test.hasTestTag("artist_album_rail"))
            rule.onNodeWithTag("artist_album_rail")
                .performScrollToNode(androidx.compose.ui.test.hasTestTag("artist_album_$albKey"))
            true
        }.getOrDefault(false)
        if (!scrolled) { throw AssertionError("REAL 红: 歌手页专辑栏里没有 $albKey") }
        val card = runCatching { rule.onNodeWithTag("artist_album_$albKey") }.getOrNull()
            ?: throw AssertionError("REAL 红: 找不到专辑卡")

        val rec = MotionRecorder(rule, out, "REAL", mainView = { rule.activity.window.decorView })
        rec.begin()
        rec.step(2)
        card.performClick()
        var n = 0
        while (!v.detailBusy && n < 20) { rec.step(1); n++ }
        n = 0
        while (v.detailBusy && n < 150) { rec.step(1); n++ }
        rec.step(20)
        rule.runOnUiThread { v.requestCloseDetail() }
        n = 0
        while ((v.detailBusy || v.openedDetail?.type != com.shiyin.music.ui.DetailType.Artist) && n < 300) {
            rec.step(1); n++
        }
        rec.step(20)
        rec.end()

        // 热缓存再进一次（不清 ArtCache，封面已解码）：同一入口同一交互。
        // 2026-11-17 预检：旧写法用 `hasTestTag("artist_album_")` 前缀去找卡——hasTestTag 是
        // **全等**匹配，永远找不到 ⇒ 热缓存这一段长期被静默跳过（"样本数为 0"的老坑）。
        // 改为与上面同一个已知 tag 重新查询节点。
        val card2 = runCatching {
            rule.onNodeWithTag("artist_album_rail")
                .performScrollToNode(androidx.compose.ui.test.hasTestTag("artist_album_$albKey"))
            rule.onNodeWithTag("artist_album_$albKey")
        }.getOrNull()
        if (card2 == null) throw AssertionError("REAL 红: 热缓存段找不到专辑卡")
        if (card2 != null) {
            val rec2 = MotionRecorder(rule, out, "REALW", mainView = { rule.activity.window.decorView })
            rec2.begin()
            rec2.step(2)
            card2.performClick()
            var m = 0
            while (!v.detailBusy && m < 20) { rec2.step(1); m++ }
            m = 0
            while (v.detailBusy && m < 150) { rec2.step(1); m++ }
            rec2.step(20)
            rule.runOnUiThread { v.requestCloseDetail() }
            m = 0
            while ((v.detailBusy || v.openedDetail?.type != com.shiyin.music.ui.DetailType.Artist) && m < 300) {
                rec2.step(1); m++
            }
            rec2.step(20)
            rec2.end()
            val s2 = rec2.frames.map { whiteStats(it) }
            val sp2 = whiteSpike(s2)
            println("REALW 热缓存 帧数=${s2.size} 最大近白=%.2f%% 尖峰=$sp2".format(s2.maxOf { it.second } * 100))
            if (sp2 != null) {
                throw AssertionError("REALW 红: 热缓存第${sp2}帧近白尖峰（%.2f%%）".format(s2[sp2].second * 100))
            }
        }

        // text:title 颜色探针逐帧输出（cr/cg/cb）。
        val cols = rec.series("text:title")
        println("REAL 颜色探针帧数=${cols.size}")
        cols.forEach { r ->
            println("REAL col frame=${r.frame} p=%.3f cr=%.3f cg=%.3f cb=%.3f".format(
                r.values["p"] ?: -1f, r.values["cr"] ?: -1f,
                r.values["cg"] ?: -1f, r.values["cb"] ?: -1f,
            ))
        }

        val stats = rec.frames.map { whiteStats(it) }
        val spike = whiteSpike(stats)
        val ctrl = rec.frames[rec.frames.size / 2].copy(Bitmap.Config.ARGB_8888, true)
        android.graphics.Canvas(ctrl).drawRect(
            0f, ctrl.height * 0.4f, ctrl.width.toFloat(), ctrl.height * 0.6f,
            android.graphics.Paint().apply { color = android.graphics.Color.WHITE },
        )
        val ctrlStats = stats.toMutableList()
        ctrlStats[stats.size / 2] = whiteStats(ctrl)
        val ctrlSpike = whiteSpike(ctrlStats)
        println("REAL 帧数=${stats.size} 最大近白=%.2f%% 最大亮度=%.1f 尖峰=$spike 正控=$ctrlSpike".format(
            stats.maxOf { it.second } * 100, stats.maxOf { it.first }))
        when {
            ctrlSpike == null -> throw AssertionError("REAL 红: 检测器盲区（正控未判出白块）")
            spike == null -> println("REAL 绿: 真实封面+真实点击下无近白尖峰（颜色见上）")
            else -> throw AssertionError("REAL 红: 第${spike}帧近白尖峰（%.2f%%）".format(stats[spike].second * 100))
        }
    }

    /**
     * 固定夹具：往 MediaStore 写三首固定曲目（同名歌手/专辑/曲名 + 内嵌 PNG 封面位图）。
     *
     * 为什么必须写进 MediaStore 而不是只做覆盖：本用例要的是**真实内嵌封面**这条路
     * （ArtCache 走 `contentResolver.loadThumbnail(track.uri)`），覆盖层（album_info_override）
     * 是另一条分支。写真实的 MP3 字节（ID3v2.3 + APIC + 静音 MPEG 帧）才能既固定又走原路径。
     *
     * 幂等：先删同名旧夹具再插；DATE_ADDED 固定为夹具时间戳，保证歌手栏顺序也固定。
     * 用例结束（含失败）由 [cleanupFixedAlbum] 删干净——否则夹具会留进后续用例的曲库，
     * 下一次全量跑就跟基线不是同一份数据了。
     */
    private fun seedFixedAlbum(ctx: android.content.Context) {
        val resolver = ctx.contentResolver
        val coll = android.provider.MediaStore.Audio.Media
            .getContentUri(android.provider.MediaStore.VOLUME_EXTERNAL_PRIMARY)
        deleteFixedAlbum(ctx)
        FIX_TITLES.forEachIndexed { i, title ->
            val values = android.content.ContentValues().apply {
                put(android.provider.MediaStore.Audio.Media.DISPLAY_NAME, "zz_fixture_${i + 1}.mp3")
                put(android.provider.MediaStore.Audio.Media.TITLE, title)
                put(android.provider.MediaStore.Audio.Media.ARTIST, FIX_ARTIST)
                put(android.provider.MediaStore.Audio.Media.ALBUM, FIX_ALBUM)
                put(android.provider.MediaStore.Audio.Media.ALBUM_ARTIST, FIX_ARTIST)
                put(android.provider.MediaStore.Audio.Media.TRACK, i + 1)
                put(android.provider.MediaStore.Audio.Media.MIME_TYPE, "audio/mpeg")
                put(android.provider.MediaStore.Audio.Media.RELATIVE_PATH, "Music/ZZFixture")
                put(android.provider.MediaStore.Audio.Media.IS_MUSIC, 1)
                put(android.provider.MediaStore.Audio.Media.DATE_ADDED, FIX_DATE_ADDED)
                put(android.provider.MediaStore.Audio.Media.IS_PENDING, 1)
            }
            val uri = resolver.insert(coll, values) ?: throw AssertionError("REAL 红: 夹具插入 MediaStore 失败")
            resolver.openOutputStream(uri)?.use { it.write(buildFixtureMp3(title, i + 1)) }
                ?: throw AssertionError("REAL 红: 夹具写不出字节流")
            val done = android.content.ContentValues().apply {
                put(android.provider.MediaStore.Audio.Media.IS_PENDING, 0)
            }
            resolver.update(uri, done, null, null)
        }
    }

    private fun deleteFixedAlbum(ctx: android.content.Context) {
        runCatching {
            ctx.contentResolver.delete(
                android.provider.MediaStore.Audio.Media
                    .getContentUri(android.provider.MediaStore.VOLUME_EXTERNAL_PRIMARY),
                "${android.provider.MediaStore.Audio.Media.ALBUM}=? AND ${android.provider.MediaStore.Audio.Media.ARTIST}=?",
                arrayOf(FIX_ALBUM, FIX_ARTIST),
            )
        }
    }

    /** 用例结束（含失败）清掉固定夹具，别让它污染后续用例 / 下一次全量的曲库。 */
    @org.junit.After
    fun cleanupFixedAlbum() {
        deleteFixedAlbum(ctx)
    }

    /** 512×512 固定图案封面（四象限 + 同心圆，非纯色、无近白）。 */
    private fun buildFixtureCoverPng(): ByteArray {
        val bmp = Bitmap.createBitmap(512, 512, Bitmap.Config.ARGB_8888)
        val c = android.graphics.Canvas(bmp)
        val p = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
        val quad = intArrayOf(
            0xFF1E3A8A.toInt(), 0xFFFF6B35.toInt(), 0xFFFACC15.toInt(), 0xFF10B981.toInt(),
        )
        for (i in 0 until 4) {
            p.color = quad[i]
            val l = (i % 2) * 256f
            val t = (i / 2) * 256f
            c.drawRect(l, t, l + 256f, t + 256f, p)
        }
        p.style = android.graphics.Paint.Style.STROKE
        p.strokeWidth = 28f
        p.color = 0xFF111827.toInt()
        c.drawCircle(256f, 256f, 170f, p)
        val out = java.io.ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
        bmp.recycle()
        return out.toByteArray()
    }

    /** ID3v2.3 帧（v2.3 用普通 32 位大端长度）。 */
    private fun id3Frame(id: String, payload: ByteArray): ByteArray {
        val n = payload.size
        return id.toByteArray(Charsets.ISO_8859_1) +
            byteArrayOf((n shr 24).toByte(), (n shr 16).toByte(), (n shr 8).toByte(), n.toByte()) +
            byteArrayOf(0, 0) + payload
    }

    /** 最小可解析 MP3：ID3v2.3（TIT2/TPE1/TALB/TRCK/APIC）+ 静音 MPEG-1 L3 帧。 */
    private fun buildFixtureMp3(title: String, trackNo: Int): ByteArray {
        fun text(s: String) = byteArrayOf(3) + s.toByteArray(Charsets.UTF_8)
        val png = buildFixtureCoverPng()
        val apic = byteArrayOf(3) +
            "image/png".toByteArray(Charsets.ISO_8859_1) + byteArrayOf(0) +
            byteArrayOf(3) + byteArrayOf(0) + png
        val frames = id3Frame("TIT2", text(title)) +
            id3Frame("TPE1", text(FIX_ARTIST)) +
            id3Frame("TALB", text(FIX_ALBUM)) +
            id3Frame("TRCK", text(trackNo.toString())) +
            id3Frame("APIC", apic)
        val tagSize = frames.size + 1024
        val header = byteArrayOf(
            'I'.code.toByte(), 'D'.code.toByte(), '3'.code.toByte(), 3, 0, 0,
            ((tagSize shr 21) and 0x7F).toByte(), ((tagSize shr 14) and 0x7F).toByte(),
            ((tagSize shr 7) and 0x7F).toByte(), (tagSize and 0x7F).toByte(),
        )
        // MPEG-1 Layer III / 44.1kHz / 128kbps / 无 CRC / 无 padding / 立体声 → 每帧 417B。
        val frame = ByteArray(417).also {
            it[0] = 0xFF.toByte(); it[1] = 0xFB.toByte(); it[2] = 0x90.toByte(); it[3] = 0x00
        }
        val out = java.io.ByteArrayOutputStream()
        out.write(header); out.write(frames); out.write(ByteArray(1024))
        repeat(40) { out.write(frame) }
        return out.toByteArray()
    }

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

    private fun whiteSpike(stats: List<Pair<Float, Float>>): Int? {
        for (i in 2 until stats.size - 2) {
            val near = maxOf(stats[i - 2].second, stats[i + 2].second)
            if (stats[i].second > 0.02f && stats[i].second > near * 1.6f + 0.01f) return i
        }
        return null
    }
}
