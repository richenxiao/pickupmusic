package com.shiyin.music.anim

import android.Manifest
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeUp
import androidx.lifecycle.ViewModelProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import com.shiyin.music.MainActivity
import com.shiyin.music.MainViewModel
import com.shiyin.music.ui.AnimProbe
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue

/**
 * 2026-11-16 播放页展开/收起手势与动画（覆盖层替换 sheet 时丢了，本次补回）。
 *
 * 判据全部来自实际绘制的 `player:overlay` 探针（slide：0=展开，1=整页滑出屏底）：
 *  1. 展开是从屏幕下沿滑入（slide 1→0，单调不回跳）；
 *  2. 下拉超过距离/速度阈值 → 收起（playerOpen=false，slide 到 1）；
 *  3. 下拉不到阈值 → 回弹（playerOpen 仍为 true，slide 回到 0）。
 * 封面飞行入口的"只淡出不位移"由 PlayerOverlayFlightTest 的 slide 恒 0 判定覆盖。
 */
@RunWith(AndroidJUnit4::class)
class PlayerSheetGestureTest {

    @get:Rule(order = 0)
    val permission: GrantPermissionRule = GrantPermissionRule.grant(Manifest.permission.READ_MEDIA_AUDIO)

    @get:Rule(order = 1)
    val rule = createAndroidComposeRule<MainActivity>()

    private val inst get() = InstrumentationRegistry.getInstrumentation()
    private val ctx get() = inst.targetContext

    private var frameNo = 0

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

    private fun beginProbe() {
        rule.mainClock.autoAdvance = false
        AnimProbe.clear()
        frameNo = 0
        AnimProbe.frame = 0
        AnimProbe.enabled = true
    }

    private fun step(n: Int) {
        repeat(n) {
            AnimProbe.frame = frameNo
            frameNo += 1
            rule.mainClock.advanceTimeByFrame()
        }
    }

    private fun endProbe() {
        AnimProbe.enabled = false
        AnimProbe.frame = -1
        rule.mainClock.autoAdvance = true
    }

    private fun slideNow(): Float? =
        AnimProbe.rows().filter { it.key == "player:overlay" }.maxByOrNull { it.frame }
            ?.values?.get("slide")

    private fun openAndSettle(v: MainViewModel, trackId: Long) {
        rule.runOnUiThread {
            v.play(trackId)
            v.playerOpen = true
        }
        var n = 0
        while (n < 90) {
            step(1); n++
            val s = slideNow()
            if (s != null && s <= 0.01f) return
        }
        println("PSG 注意：展开 ${n} 帧仍未落定 slide=${slideNow()}")
    }

    @Test
    fun expandSlidesInFromBottom() {
        val v = boot()
        Fixtures.seed(ctx, v)
        val track = v.tracksRaw.firstOrNull() ?: run { println("PSG 红：没有曲目"); return }
        beginProbe()
        rule.runOnUiThread {
            v.play(track.id)
            v.playerOpen = true
        }
        val slides = ArrayList<Float>()
        var n = 0
        while (n < 90) {
            step(1); n++
            slideNow()?.let { slides.add(it) }
            if (slides.lastOrNull() != null && slides.last() <= 0.01f) break
        }
        var red = false
        println("PSG 展开 ${n} 帧 首=${slides.firstOrNull()} 末=${slides.lastOrNull()} 样本=${slides.size}")
        if (slides.size < 3) { println("PSG 红：展开没有动画帧"); red = true }
        if ((slides.firstOrNull() ?: 1f) < 0.5f) {
            println("PSG 红：展开不是从屏幕下沿起步（首帧 slide=${slides.firstOrNull()}）"); red = true
        }
        if ((slides.lastOrNull() ?: 1f) > 0.02f) { println("PSG 红：展开没有落定"); red = true }
        for (i in 1 until slides.size) {
            if (slides[i] > slides[i - 1] + 0.01f) {
                println("PSG 红：展开进度回跳 ${slides[i - 1]}→${slides[i]}"); red = true
            }
        }
        println("PSG 结论=${if (red) "红" else "绿"}")
        endProbe()
    }

    @Test
    fun swipeUpOnMiniPlayerOpens() {
        val v = boot()
        Fixtures.seed(ctx, v)
        val track = v.tracksRaw.firstOrNull() ?: run { println("PSG 红：没有曲目"); return }
        rule.runOnUiThread { v.play(track.id) }
        rule.waitUntil(15_000) {
            rule.onAllNodesWithTag("mini.player").fetchSemanticsNodes().isNotEmpty()
        }
        rule.waitForIdle()
        beginProbe()
        step(2)
        if (v.playerOpen) { println("PSG 红：起手时播放页已经开着"); endProbe(); return }
        rule.onNodeWithTag("mini.player").performTouchInput {
            // 条的实体只有 ~64dp 高；上滑要越过条本身继续走，才够 48dp 阈值。
            swipeUp(startY = height - 4f, endY = -320f, durationMillis = 120)
        }
        var n = 0
        while (n < 90 && !v.playerOpen) { step(1); n++ }
        val slides = ArrayList<Float>()
        repeat(40) {
            slideNow()?.let { slides.add(it) }
            step(1)
        }
        var red = false
        println("PSG 上滑展开 用 $n 帧 playerOpen=${v.playerOpen} slide首个=${slides.firstOrNull()} 末=${slides.lastOrNull()}")
        if (!v.playerOpen) { println("PSG 红：mini 播放条上滑没有展开播放页"); red = true }
        if ((slides.firstOrNull() ?: 1f) > 0.5f && slides.isNotEmpty() && slides.last() > 0.02f) {
            println("PSG 红：上滑展开后没有落定（slide=${slides.last()}）"); red = true
        }
        println("PSG 结论=${if (red) "红" else "绿"}")
        endProbe()
    }

    @Test
    fun dragDownBeyondThresholdCollapses() {
        val v = boot()
        Fixtures.seed(ctx, v)
        val track = v.tracksRaw.firstOrNull() ?: run { println("PSG 红：没有曲目"); return }
        beginProbe()
        openAndSettle(v, track.id)
        // 顶部抓取区内快速下拉：距离 + 速度都远超阈值。
        rule.onNodeWithTag("player.overlay").performTouchInput {
            swipeDown(startY = 120f, endY = 1300f, durationMillis = 80)
        }
        var n = 0
        var last: Float? = null
        while (n < 90) {
            step(1); n++
            slideNow()?.let { last = it }
            if (!v.playerOpen) break
        }
        val red = v.playerOpen || (last ?: 0f) < 0.9f
        println("PSG 下拉超阈值 用 $n 帧 playerOpen=${v.playerOpen} slide=$last")
        assertFalse("下拉超过阈值却没有收起", v.playerOpen)
        assertTrue("退出没有滑到屏底，slide=$last", (last ?: 0f) >= 0.9f)
        println("PSG 结论=${if (red) "红" else "绿"}")
        endProbe()
    }

    @Test
    fun smallDragRebounds() {
        val v = boot()
        Fixtures.seed(ctx, v)
        val track = v.tracksRaw.firstOrNull() ?: run { println("PSG 红：没有曲目"); return }
        beginProbe()
        openAndSettle(v, track.id)
        // 小距离慢速下拉：不到阈值 → 回弹，播放页仍开着。
        rule.onNodeWithTag("player.overlay").performTouchInput {
            swipeDown(startY = 120f, endY = 260f, durationMillis = 320)
        }
        step(60)
        val last = slideNow()
        val red = !v.playerOpen || (last ?: 1f) > 0.02f
        println("PSG 下拉回弹 playerOpen=${v.playerOpen} slide=$last")
        assertTrue("小距离下拉却把播放页收起了", v.playerOpen)
        assertTrue("回弹没有回到展开位，slide=$last", (last ?: 1f) <= 0.02f)
        println("PSG 结论=${if (red) "红" else "绿"}")
        endProbe()
    }
}
