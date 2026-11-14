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
        // 选曲数最多的专辑，**清掉夹具覆盖**，强制使用真实内嵌封面 + 真实歌手写真。
        val tracks = v.tracksRaw.filter { it.albumId > 0 }
        val group = tracks.groupBy { it.albumId }.maxByOrNull { it.value.size }!!
        val t = group.value.first()
        val albumId = t.albumId
        val albumName = t.album
        val artistName = t.artist.ifBlank { "Unknown" }
        val albKey = albumKeyOf(albumName, artistName, albumId)
        runBlocking {
            val dao = AppDatabase.get(ctx).dao()
            dao.deleteAlbumInfoOverride(albumId)
            dao.deleteArtistImageOverride(artistName)
        }
        com.shiyin.music.ui.components.ArtCache.clearAll(ctx)
        com.shiyin.music.ui.components.ArtCache.invalidateAlbum(ctx, albumId)

        rule.runOnUiThread { v.tab = Tab.Library; v.libChip = "artists" }
        runCatching { rule.waitForIdle() }
        runCatching { rule.waitUntil(10_000) { visibleText(artistName) != null } }
        if (!clickText(artistName)) { println("REAL 红: 找不到/点不到歌手行"); return }
        runCatching { rule.waitUntil(15_000) { v.detailBusy } }
        rule.waitUntil(15_000) { v.openedDetail != null && !v.detailBusy }

        val scrolled = runCatching {
            rule.onNodeWithTag("artist_detail_list")
                .performScrollToNode(androidx.compose.ui.test.hasTestTag("artist_album_rail"))
            rule.onNodeWithTag("artist_album_rail")
                .performScrollToNode(androidx.compose.ui.test.hasTestTag("artist_album_$albKey"))
            true
        }.getOrDefault(false)
        if (!scrolled) { println("REAL 红: 歌手页专辑栏里没有 $albKey"); return }
        val card = runCatching { rule.onNodeWithTag("artist_album_$albKey") }.getOrNull()
        if (card == null) { println("REAL 红: 找不到专辑卡"); return }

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
        runCatching {
            rule.onNodeWithTag("artist_album_rail")
                .performScrollToNode(androidx.compose.ui.test.hasTestTag("artist_album_"))
        }
        val card2 = runCatching { rule.onNodeWithTag("artist_album_") }.getOrNull()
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
        } else {
            println("REALW 热缓存: 找不到专辑卡，跳过")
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
            ctrlSpike == null -> println("REAL 红: 检测器盲区（正控未判出白块）")
            spike == null -> println("REAL 绿: 真实封面+真实点击下无近白尖峰（颜色见上）")
            else -> println("REAL 红: 第${spike}帧近白尖峰（%.2f%%）".format(stats[spike].second * 100))
        }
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
