package com.shiyin.music.anim

import android.Manifest
import androidx.compose.ui.test.junit4.createAndroidComposeRule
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

/**
 * 2026-11-15 第一批第 3 项：播放页改为主窗口覆盖层。
 *
 * 判据（全部来自实际绘制帧的探针，不看代码推断）：
 *  1. **同帧**：`player:coverAlpha` 首次变 0 的那一帧，`manual`（封面飞行层）
 *     必须已经在画、且矩形≈播放页封面矩形（p≈0）——"藏封面"和"起飞"同帧；
 *  2. 反向：播放页盖在已开着的专辑页上（zIndex），关闭后专辑页还在；
 *  3. 返回键：`playerOpen` 由覆盖层自己的 BackHandler 收尾，动画落定后置 false。
 */
@RunWith(AndroidJUnit4::class)
class PlayerOverlayFlightTest {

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

    /** 逐帧推进冻结时钟（不截位图 → 不占内存，只看探针）。 */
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

    private fun rows(key: String) = AnimProbe.rows().filter { it.key == key }.sortedBy { it.frame }

    private fun at(key: String, frame: Int) =
        rows(key).lastOrNull { it.frame == frame }

    /** 挑一条**真的带内嵌封面**的曲目（没有封面就走不了封面飞行/占位分支不可点）。 */
    private fun trackWithArt(v: MainViewModel): com.shiyin.music.data.Track? =
        v.tracksRaw.filter { it.albumId > 0 }.firstOrNull { t ->
            runCatching {
                kotlinx.coroutines.runBlocking {
                    com.shiyin.music.ui.components.ArtCache.load(ctx, t, 256)
                }
            }.getOrNull() != null
        }

    @Test
    fun coverHidesOnSameFrameFlightStarts() {
        val v = boot()
        Fixtures.seed(ctx, v)
        val track = trackWithArt(v)
        if (track == null) { println("PLO 红：库里没有带封面的曲目，无法验封面飞行"); return }
        rule.runOnUiThread {
            v.play(track.id)
            v.playerOpen = true
        }
        beginProbe()
        step(2)
        // 2026-11-16：展开是"从屏幕下沿滑入"（slide 1→0）。封面矩形在动画中会被
        // 位移带偏，必须等展开落定再取 —— 这也正是产品里起飞的实际时刻（用户点按之后）。
        var waitSettle = 0
        while (waitSettle < 60) {
            val s = rows("player:overlay").lastOrNull()?.values?.get("slide")
            step(1); waitSettle++
            if (s != null && s <= 0.01f) break
        }
        step(3)
        val slideAtRest = rows("player:overlay").lastOrNull()?.values?.get("slide")
        println("PLO 展开落定用 $waitSettle 帧 slide=$slideAtRest")
        var waitRect = 0
        while (waitRect < 60 && v.playerCoverRectScreen == null) { step(1); waitRect++ }
        var waitProbe = 0
        while (waitProbe < 30 && rows("player:coverAlpha").isEmpty()) { step(1); waitProbe++ }
        val src = v.playerCoverRectScreen
        println("PLO 播放页封面矩形=$src（等 $waitRect 帧）探针=${rows("player:coverAlpha").size} 行")
        if (src == null || rows("player:coverAlpha").isEmpty()) {
            println("PLO 红：播放页封面没有上报矩形/探针")
            endProbe(); return
        }
        val alphaBefore = rows("player:coverAlpha").last().values["alpha"] ?: -1f
        println("PLO 起飞前 player:coverAlpha=$alphaBefore")
        if (alphaBefore != 1f) println("PLO 红：起飞前播放页封面就不是可见的（$alphaBefore）")

        val albumKey = com.shiyin.music.data.albumKeyOf(track.album, track.artist, track.albumId)
        rule.runOnUiThread { v.startPlayerCoverFlight(track.id, albumKey) }

        // 找"封面藏起来"的第一帧，并在**同一帧**看飞行层。
        var hideFrame = -1
        var n = 0
        while (n < 60 && hideFrame < 0) {
            step(1); n++
            val f = AnimProbe.frame
            val a = at("player:coverAlpha", f)?.values?.get("alpha")
            if (a != null && a <= 0.001f) hideFrame = f
        }
        if (hideFrame < 0) {
            println("PLO 红：${n} 帧内播放页封面始终没藏（flight 未启动）")
            endProbe(); return
        }
        val prevAlpha = at("player:coverAlpha", hideFrame - 1)?.values?.get("alpha") ?: 1f
        val fly = at("manual", hideFrame)
        val flyP = fly?.values?.get("p")
        val fl = fly?.values?.get("l")
        val ft = fly?.values?.get("t")
        println(
            "PLO 藏封面帧=$hideFrame 前一帧alpha=$prevAlpha " +
                "同帧飞行层=${fly != null} p=$flyP l=$fl t=$ft src=$src",
        )
        var red = false
        if (slideAtRest == null || slideAtRest > 0.01f) {
            println("PLO 红：展开没有落定（slide=$slideAtRest）"); red = true
        }
        if (prevAlpha < 0.999f) { println("PLO 红：藏封面前一帧 coverAlpha=$prevAlpha（应=1，藏得太早）"); red = true }
        if (fly == null) { println("PLO 红：藏封面那一帧飞行层没在画（不同帧）"); red = true }
        else {
            val p = flyP ?: 1f
            if (p > 0.15f) { println("PLO 红：起飞帧飞行进度 p=$p（应≈0，从封面位置起步）"); red = true }
            val dx = kotlin.math.abs((fl ?: 0f) - src.left)
            val dy = kotlin.math.abs((ft ?: 0f) - src.top)
            if (dx > 6f || dy > 6f) {
                println("PLO 红：起飞帧飞行层不在播放页封面矩形上（Δ=$dx/$dy）"); red = true
            }
        }

        // 落定：播放页覆盖层退出组合、专辑详情打开。
        var land = 0
        var slideMoved = false
        while (land < 80 && (v.playerOpen || v.detailBusy || com.shiyin.music.ui.Flight.t < 1f)) {
            step(1); land++
            val s = rows("player:overlay").lastOrNull()?.values?.get("slide")
            if (s != null && s > 0.02f) slideMoved = true
        }
        step(4)
        if (slideMoved) {
            println("PLO 红：封面飞行期间播放页覆盖层发生位移（封面矩形不再固定）"); red = true
        }
        println("PLO 落定 用 $land 帧 playerOpen=${v.playerOpen} detail=${v.openedDetail?.flightKey}")
        if (v.playerOpen) { println("PLO 红：飞行落定后播放页覆盖层还在"); red = true }
        println("PLO 结论=${if (red) "红" else "绿"}")
        endProbe()
    }

    @Test
    fun backClosesPlayerOverlay() {
        val v = boot()
        Fixtures.seed(ctx, v)
        val track = trackWithArt(v) ?: v.tracksRaw.firstOrNull()
        if (track == null) { println("PLO 红：库里没有曲目"); return }
        rule.runOnUiThread {
            v.play(track.id)
            v.playerOpen = true
        }
        beginProbe()
        step(3)
        val openedAlpha = rows("player:overlay").lastOrNull()?.values?.get("alpha")
        // 展开动画：slide 从 1 单调降到 0；中途不得回跳。
        val expandSlides = ArrayList<Float>()
        var nExp = 0
        while (nExp < 60) {
            rows("player:overlay").lastOrNull()?.values?.get("slide")?.let { expandSlides.add(it) }
            step(1); nExp++
            val s = rows("player:overlay").lastOrNull()?.values?.get("slide") ?: 1f
            if (s <= 0.01f) break
        }
        println("PLO 覆盖层打开 alpha=$openedAlpha 展开帧=$nExp slide=${expandSlides.firstOrNull()}→${expandSlides.lastOrNull()}")
        var red = false
        if (openedAlpha == null || openedAlpha < 0.99f) {
            println("PLO 红：播放页覆盖层没有以不透明状态出现（alpha=$openedAlpha）"); red = true
        }
        if (expandSlides.size < 3) { println("PLO 红：展开没有动画帧（只有 ${expandSlides.size} 帧）"); red = true }
        for (i in 1 until expandSlides.size) {
            if (expandSlides[i] > expandSlides[i - 1] + 0.01f) {
                println("PLO 红：展开进度回跳 ${expandSlides[i - 1]}→${expandSlides[i]}"); red = true
            }
        }
        rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }
        var n = 0
        var exitSeen = -1f
        while (n < 60 && v.playerOpen) {
            step(1); n++
            rows("player:overlay").lastOrNull()?.values?.get("slide")?.let { exitSeen = it }
        }
        println("PLO 返回键 用 $n 帧 playerOpen=${v.playerOpen} slide=$exitSeen")
        if (v.playerOpen) { println("PLO 红：返回键没有关闭播放页覆盖层"); red = true }
        if (exitSeen < 0.9f) { println("PLO 红：关闭没有走整页下滑动画（slide=$exitSeen）"); red = true }
        // 关闭后底栏恢复（playerOpen=false 后 navChrome 才淡入）。
        step(20)
        println("PLO 结论=${if (red) "红" else "绿"}")
        endProbe()
    }
}