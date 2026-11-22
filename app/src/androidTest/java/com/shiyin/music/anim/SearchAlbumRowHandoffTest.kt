package com.shiyin.music.anim

import android.Manifest
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.getBoundsInRoot
import androidx.lifecycle.ViewModelProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import com.shiyin.music.MainActivity
import com.shiyin.music.MainViewModel
import com.shiyin.music.Tab
import com.shiyin.music.data.albumKeyOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/**
 * 搜索页专辑退出：专辑名尚未飞回行位置时，同一行的副标题/箭头不得提前出现。
 * 判据读真正驱动行文字绘制的 alpha，并用故障注入证明检测器能抓旧缺陷；
 * 飞行中 >0 样本，样本 0 判红。
 */
@RunWith(AndroidJUnit4::class)
class SearchAlbumRowHandoffTest {
    @get:Rule(order = 0)
    val permission = GrantPermissionRule.grant(Manifest.permission.READ_MEDIA_AUDIO)
    @get:Rule(order = 1)
    val rule = createAndroidComposeRule<MainActivity>()
    private val ctx get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun rowTextStaysHiddenUntilTitleReturns() = rowTextStaysHiddenUntilTitleReturns(false)

    /** 去掉整行隐藏 modifier，只保留原本就有的 VM key：检测器仍必须报红。 */
    @Test
    fun detectorRejectsUnhiddenRowText() {
        val thrown = runCatching { rowTextStaysHiddenUntilTitleReturns(true) }.exceptionOrNull()
        assertTrue("注入旧行为后检测器没有抓到提前显示", thrown is AssertionError)
        println("SRH 自检红=${thrown?.message}")
    }

    private fun rowTextStaysHiddenUntilTitleReturns(injectEarlyReveal: Boolean) {
        val v = ViewModelProvider(rule.activity)[MainViewModel::class.java]
        rule.runOnUiThread {
            v.finishScan()
            if (!v.hasMediaPermission) v.onPermissionGranted()
        }
        rule.waitUntil(60_000) { v.tracksRaw.isNotEmpty() }
        val marker = Fixtures.seed(ctx, v)
        val track = v.albumOrder(marker.albumKey).first()
        rule.runOnUiThread { v.tab = Tab.Search; v.q = marker.albumTitle }
        val key = "search-result-album-${albumKeyOf(track.album, track.artist, track.albumId)}"
        rule.waitUntil(10_000) { v.titleAnchorOf(key) != null && v.artistAnchorOf(key) != null }
        println("SRH 定位 title=${v.titleAnchorOf(key)} subtitle=${v.artistAnchorOf(key)}")
        com.shiyin.music.ui.AnimProbe.enabled = true
        com.shiyin.music.ui.AnimProbe.injection =
            if (injectEarlyReveal) com.shiyin.music.ui.AnimProbe.INJ_SEARCH_ROW_EARLY else 0
        com.shiyin.music.ui.AnimProbe.clear()
        rule.runOnUiThread { v.openSearchAlbumDetail(marker.albumKey, key) }
        rule.waitUntil(30_000) { v.openedDetail != null && !v.detailBusy }

        val rec = MotionRecorder(
            rule, File(ctx.getExternalFilesDir(null), "animshots").apply { mkdirs() },
            "SRH", mainView = { rule.activity.window.decorView },
        )
        rec.begin()
        rec.step(3)
        rule.runOnUiThread { v.requestCloseDetail() }
        var inFlight = 0
        var earlyReveal = 0
        var alphaSamples = 0
        var alphaViolations = 0
        var frame = rec.frames.size
        while (frame < 120) {
            rec.step(1)
            if (com.shiyin.music.ui.Flight.running && com.shiyin.music.ui.Flight.t < 1f) {
                inFlight++
                if (v.detailTextHiddenKey != key) earlyReveal++
                val alphas = com.shiyin.music.ui.AnimProbe.rows()
                    .filter { it.key == "search:row-text" && it.text == key && it.frame == frame }
                alphaSamples += alphas.size
                if (alphas.any { (it.values["alpha"] ?: 1f) != 0f }) alphaViolations++
                println("SRH f=$frame t=${com.shiyin.music.ui.Flight.t} hidden=${v.detailTextHiddenKey} alpha=$alphas")
            }
            frame++
            if (!v.detailBusy && v.openedDetail == null && !com.shiyin.music.ui.Flight.running && frame > 20) break
        }
        val probeRows = com.shiyin.music.ui.AnimProbe.rowsOf("search:row-text")
        println("SRH 探针总行数=${probeRows.size} 样例=${probeRows.take(8)}")
        println("SRH 退出飞行样本=$inFlight 提前显示=$earlyReveal alpha违例=$alphaViolations/$alphaSamples")
        com.shiyin.music.ui.AnimProbe.injection = 0
        com.shiyin.music.ui.AnimProbe.enabled = false
        assertTrue("没有退出飞行样本，样本=0", inFlight > 0)
        assertTrue("没有采到行文字 alpha，检测器是盲区", alphaSamples > 0)
        assertEquals("专辑名未回到搜索行时整行文字已经显示", 0, earlyReveal)
        assertEquals("实际行文字 alpha 在飞行中提前变为非零", 0, alphaViolations)
        rec.end()
        assertEquals("落地后整行文字必须交还", null, v.detailTextHiddenKey)
    }
}
