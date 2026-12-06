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
 * 2026-12-06 用户报障②：专辑页 → 首页，专辑名"落地完了还是会缩一下"。
 *
 * 先取证：进入/退出各录一段 ProbeBytes（探针序列），落地后 30 帧内 text:title 的
 * 样本数、p、x/y 变化；并用落点矩形区域的墨迹包围盒逐帧比较，找"落地后又动"的帧。
 */
@RunWith(AndroidJUnit4::class)
class HomeLandingShrinkProbeTest {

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
    fun homeExitTitleStableAfterLanding() {
        val v = boot()
        val m = Fixtures.seed(ctx, v)
        // 让夹具专辑进入「最近播放」：播它一首，再刷首页顺序快照。
        val t1 = m.trackIds.first()
        rule.runOnUiThread { v.play(t1) }
        rule.waitUntil(20_000) { v.recentIds.firstOrNull() == t1 }
        rule.runOnUiThread { v.refreshHomeRecentOrder(); v.tab = Tab.Home }
        rule.waitForIdle()
        var w = 0
        while (w < 120 && !v.srcTitleAnchors.keys.any { it.startsWith("home-recent-") }) {
            rule.mainClock.advanceTimeByFrame(); w++
        }
        val key = v.srcTitleAnchors.keys.firstOrNull { it.startsWith("home-recent-") }
        println("HLS 首页卡片键=$key 全部keys=${v.srcTitleAnchors.keys.toList()}")
        if (key == null) { println("HLS 红：首页没有登记卡片标题锚"); return }
        val anchor = v.titleAnchorOf(key)
        println("HLS 首页标题锚=$anchor")
        if (anchor == null || anchor.width <= 0f) { println("HLS 红：首页标题锚无效"); return }

        rule.runOnUiThread { v.openHomeAlbumDetail(key.removePrefix("home-recent-"), key) }
        rule.waitUntil(30_000) { v.openedDetail?.flightKey == key && !v.detailBusy }
        rule.waitForIdle()
        var settle = 0
        while (settle < 120 && com.shiyin.music.ui.Flight.t < 1f) {
            rule.mainClock.advanceTimeByFrame(); settle++
        }
        rule.waitForIdle()
        println("HLS 进入落定 detail=${v.openedDetail?.flightKey}")

        val rec = MotionRecorder(rule, out, "HLS", mainView = { rule.activity.window.decorView })
        rec.begin()
        rec.step(3)
        val base = rec.frames.size
        rule.runOnUiThread { v.requestCloseDetail() }
        var n = 0
        while (n < 200 && (v.detailBusy || com.shiyin.music.ui.Flight.t < 1f || v.openedDetail != null)) {
            rec.step(1); n++
        }
        rec.step(40)
        rec.end()
        println("HLS 退出用帧=$n 总帧=${rec.frames.size}")

        // 退出方向飞行的探针：落地方向 p 从 1→0；末帧应落在卡片左上角（sx0/sy0）。
        val titles = rec.series("text:title")
        println("HLS text:title样本=${titles.size}")
        titles.take(4).forEach { println("HLS title ${it.frame} ${it.values}") }
        titles.takeLast(8).forEach { println("HLS title末 ${it.frame} ${it.values}") }
        // 落地后 20 帧里是否还有样本（有=飞行层仍在画，撤层晚于落地）
        val lastP = titles.lastOrNull { (it.values["p"] ?: 1f) > 0.001f }
        println("HLS 最后飞行帧=${lastP?.frame} p=${lastP?.values?.get("p")}")
        rec.frames.forEach { it.recycle() }; rec.frames.clear()
        rule.mainClock.autoAdvance = true
    }
}
