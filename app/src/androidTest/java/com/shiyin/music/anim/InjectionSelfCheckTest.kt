package com.shiyin.music.anim

import android.Manifest
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.lifecycle.ViewModelProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.rule.GrantPermissionRule
import com.shiyin.music.MainActivity
import com.shiyin.music.MainViewModel
import com.shiyin.music.Tab
import com.shiyin.music.ui.AnimProbe
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * 第 3 节自检：逐个注入已知坏行为，检测器必须每一种都报红且指明是哪条断言。
 *
 * **每个注入一个独立用例**：每个用例拿全新 Activity，不需要"把 app 复位到列表根"。
 * （此前用一个用例循环：case 之间要 reset，`waitForIdle()` 在 autoAdvance=true 且
 * 仍有挂起帧请求时会一直等下去 —— 实测卡死过一次，屏幕停在注入块那一帧。）
 */
@RunWith(AndroidJUnit4::class)
class InjectionSelfCheckTest {

    @get:Rule(order = 0)
    val permission: GrantPermissionRule = GrantPermissionRule.grant(Manifest.permission.READ_MEDIA_AUDIO)

    @get:Rule(order = 1)
    val rule = createAndroidComposeRule<MainActivity>()

    private val ctx get() = androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().targetContext
    private val out get() = java.io.File(ctx.getExternalFilesDir(null), "animshots").apply { mkdirs() }

    private fun bootAndOpen(name: String, bit: Int) {
        val v = ViewModelProvider(rule.activity)[MainViewModel::class.java]
        rule.runOnUiThread {
            v.finishScan()
            if (!v.hasMediaPermission) v.onPermissionGranted()
        }
        rule.waitForIdle()
        rule.waitUntil(60_000) { v.tracksRaw.isNotEmpty() }
        val m = Fixtures.seed(ctx, v)
        rule.runOnUiThread { v.tab = Tab.Library }
        rule.waitForIdle()

        val row = rule.onAllNodesWithText(text = m.albumTitle).fetchSemanticsNodes().indices
            .map { rule.onAllNodesWithText(text = m.albumTitle)[it] }
            .firstOrNull {
                val r = it.getUnclippedBoundsInRoot()
                r.left.value >= 0f && r.right.value <= 360f && r.top.value >= 0f && r.bottom.value <= 800f
            }
        if (row == null) {
            println("INJ[$name] SKIP：视口内找不到 '${m.albumTitle}'")
            return
        }

        val rec = MotionRecorder(rule, out, "INJ_${name.substringBefore(' ')}")
        AnimProbe.injection = bit
        AnimProbe.injectColor = if (bit == AnimProbe.INJ_DOUBLE_COVER) Fixtures.COVER else 0
        // 卡死取证：主线程一旦被阻塞，用例永远不会往下走，只能靠旁路线程把栈掏出来。
        // 不需要 root —— 栈由本进程内的看门狗自己读，文件落外部私有目录，adb pull 可取。
        val dog = HangWatchdog(name, ctx)
        dog.start()
        try {
            rec.begin()
            row.performClick()
            rec.step(2)
            var n = 0
            while (v.detailBusy && n < 150) { rec.step(1); n++ }
            rec.step(5)
            rec.end()
        } finally {
            dog.cancel()
        }
        AnimProbe.injection = 0
        AnimProbe.injectColor = 0

        val pts = rec.frames.indices.mapNotNull { f ->
            findBlocks(rec.frames[f], Fixtures.COVER).maxByOrNull { it.area }?.let { it.cx to it.cy }
        }
        val a1 = assertTrack("cover", pts, 2f)
        val a1t = assertTrack("title", trackPoints(rec, "text:title"), 2f)
        val a2 = assertText("title", rec, "text:title")
        val a3 = assertStaggerEnter(rec, tolFrames = 4)
        val a5 = assertLanding(rec, "text:title")
        val a6 = assertSingleCover("cover", rec, Fixtures.COVER, 0, rec.frames.size - 1)
        val a11 = assertHandoff(rec, "text:title", "detail:title")
        val a11n = rec.series("text:title").size + rec.series("detail:title").size
        // A23 是"飞行层是否组合过"的地基判据：正常注入下它必须**保持绿**（红说明注入
        // 顺手把飞行层整个打掉了，那这条注入就不能用来分辨别的断言）。
        val a23 = assertFlightLayerComposed("base", rec, 0, rec.frames.size - 1)
        val fstateN = rec.series("flight:state").size
        val hits = buildList {
            if (a1 != null) add("A1封面")
            if (a1t != null) add("A1文字")
            if (a2 != null) add("A2")
            if (a3 != null) add("A3")
            if (a5 != null) add("A5")
            if (a6 != null) add("A6")
            if (a11 != null) add("A11")
        }
        println(
            "INJ[$name] 抓到=$hits${if (hits.isEmpty()) " **没抓到**" else ""}\n" +
                "     A1封面=$a1\n     A1文字=$a1t\n     A2=$a2\n     A3=$a3\n     A5=$a5\n     A6=$a6\n" +
                "     A11=$a11 (样本=$a11n)\n     A23飞行层=$a23 (样本=$fstateN)"
        )
    }

    @Test fun baseline() = bootAndOpen("BASELINE 不注入（必须全绿）", 0)
    @Test fun m1_titleDetour() = bootAndOpen("M1 歌手名轨迹偏离60dp", AnimProbe.INJ_TITLE_DETOUR)
    @Test fun m2_fontJump() = bootAndOpen("M2 字号中点跳到终点值", AnimProbe.INJ_TITLE_FONT_JUMP)
    @Test fun m3_detailAlphaEarly() = bootAndOpen("M3 详情元素第0帧alpha=1", AnimProbe.INJ_DETAIL_ALPHA_EARLY)
    @Test fun m4_doubleCover() = bootAndOpen("M4 飞行期间双封面", AnimProbe.INJ_DOUBLE_COVER)
    @Test fun m5_landingJump() = bootAndOpen("M5 落地交接突变20dp", AnimProbe.INJ_LANDING_JUMP)
    @Test fun m6_otherRowAlpha0() = bootAndOpenArtist("M6 进入时别行被隐藏", AnimProbe.INJ_OTHER_ROW_ALPHA0)
    @Test fun m7_photoAboveButtons() = bootAndOpenArtist("M7 写真压到按钮之上", AnimProbe.INJ_PHOTO_ABOVE_BUTTONS)
    @Test fun m11_terminalFontSmall() = bootAndOpen("M11 终态字号小8%", AnimProbe.INJ_TERMINAL_FONT_SMALL)
    @Test fun m12_singleLine() = bootAndOpen("M12 飞行期间单行落地才换行", AnimProbe.INJ_SINGLE_LINE)

    /**
     * M20：关掉飞行层（`flySrc` 恒 null）。这正是 2026-11 那轮"封面根本没飞、断言却全绿"
     * 的复现。判据：A23 必须报"飞行层从未组合"；同时把**旧口径**（像素最大色块 + A1）
     * 一起打出来 —— 它对这种注入天然免疫，这就是旧绿灯不可信的直接证据。
     */
    @Test
    fun m20_flyerOff() {
        val (v, row) = bootSeedRow() ?: run {
            println("INJ[M20] SKIP：找不到专辑行"); return
        }
        val (rec, enterBase) = enterScrollExit(v, row, "INJ_M20", AnimProbe.INJ_FLYER_OFF, Fixtures.COVER)
        val a23 = assertFlightLayerComposed("M20", rec, 0, enterBase - 1)
        val a24 = assertCoverFlyerReal("M20", rec, Fixtures.COVER, 0, enterBase - 1, 2f)
        val a23x = assertFlightLayerComposed("M20exit", rec, enterBase, rec.frames.size - 1)
        val hits = buildList {
            if (a23 != null) add("A23")
            if (a24 != null) add("A24")
            if (a23x != null) add("A23退出")
        }
        println(
            "INJ[M20 关掉飞行层] 抓到=$hits${if (hits.isEmpty()) " **没抓到**" else ""}\n" +
                "     A23=$a23\n     A24=$a24\n     A23退出=$a23x"
        )
        val oldPts = (0 until enterBase).mapNotNull { f ->
            findBlocks(rec.frames[f], Fixtures.COVER).maxByOrNull { it.area }?.let { it.cx to it.cy }
        }
        println(
            "INJ[M20] 旧口径对照（像素最大色块，不参与判定）样本=${oldPts.size} A1=${assertTrack("old", oldPts, 2f)}"
        )
    }

    // ── M8/M9/M10：退出一侧（需要跑完整"进入→退出"）───────────────
    private fun bootSeedRow(): Pair<MainViewModel, androidx.compose.ui.test.SemanticsNodeInteraction>? {
        val v = ViewModelProvider(rule.activity)[MainViewModel::class.java]
        rule.runOnUiThread {
            v.finishScan()
            if (!v.hasMediaPermission) v.onPermissionGranted()
        }
        rule.waitForIdle()
        rule.waitUntil(60_000) { v.tracksRaw.isNotEmpty() }
        val m = Fixtures.seed(ctx, v)
        rule.runOnUiThread { v.tab = Tab.Library }
        rule.waitForIdle()
        val row = rule.onAllNodesWithText(text = m.albumTitle).fetchSemanticsNodes().indices
            .map { rule.onAllNodesWithText(text = m.albumTitle)[it] }
            .firstOrNull {
                val r = it.getUnclippedBoundsInRoot()
                r.left.value >= 0f && r.right.value <= 360f && r.top.value >= 0f && r.bottom.value <= 800f
            }
        return if (row == null) null else v to row
    }

    /** 进入→（可选滚动）→退出，返回 (rec, exitBase)。 */
    private fun enterScrollExit(
        v: MainViewModel,
        row: androidx.compose.ui.test.SemanticsNodeInteraction,
        tag: String,
        bit: Int,
        injectColor: Int,
        scrolls: Int = 0,
    ): Pair<MotionRecorder, Int> {
        val rec = MotionRecorder(rule, out, tag)
        AnimProbe.injection = bit
        AnimProbe.injectColor = injectColor
        val dog = HangWatchdog(tag, ctx)
        dog.start()
        var exitBase: Int
        try {
            rec.begin()
            row.performClick()
            rec.step(2)
            var n = 0
            while (v.detailBusy && n < 150) { rec.step(1); n++ }
            rec.step(5)
            repeat(scrolls) {
                rule.onRoot().performTouchInput {
                    swipeUp(startY = 1200f, endY = 300f)
                }
                rec.step(12)
            }
            exitBase = rec.frames.size
            rule.runOnUiThread { v.requestCloseDetail() }
            rec.step(2)
            var k = 0
            while (v.detailBusy && k < 200) { rec.step(1); k++ }
            rec.step(30)
            rec.end()
        } finally {
            dog.cancel()
        }
        AnimProbe.injection = 0
        AnimProbe.injectColor = 0
        return rec to exitBase
    }

    @Test
    fun m8_bgEarly() {
        val (v, row) = bootSeedRow() ?: run {
            println("INJ[M8] SKIP：找不到专辑行"); return
        }
        val (rec, exitBase) = enterScrollExit(v, row, "INJ_M8", AnimProbe.INJ_BG_EARLY, 0)
        val a4 = assertExitOrder(rec, exitBase)
        val n = rec.value("overlay:scrim", "alpha").count { it.first >= exitBase }
        println("INJ[M8 退出时背景第0帧就淡] 抓到=${if (a4 != null) "[A4]" else "**没抓到**"} 样本=$n\n     A4=$a4")
    }

    @Test
    fun m9_residual() {
        val (v, row) = bootSeedRow() ?: run {
            println("INJ[M9] SKIP：找不到专辑行"); return
        }
        val (rec, _) = enterScrollExit(v, row, "INJ_M9", AnimProbe.INJ_RESIDUAL, Fixtures.COVER)
        val a9 = assertExitClean(rec)
        println("INJ[M9 退出后留残影] 抓到=${if (a9 != null) "[A9]" else "**没抓到**"} 样本=${rec.frames.size}\n     A9=$a9")
    }

    @Test
    fun m10_clampEdge() {
        val (v, row) = bootSeedRow() ?: run {
            println("INJ[M10] SKIP：找不到专辑行"); return
        }
        val (rec, exitBase) = enterScrollExit(
            v, row, "INJ_M10", AnimProbe.INJ_CLAMP_EDGE, Fixtures.COVER, scrolls = 3,
        )
        val a10 = assertOffscreenExit(rec, Fixtures.COVER, exitBase)
        val n = rec.series("detail:coverPos").size
        println("INJ[M10 屏外退出封面被夹边] 抓到=${if (a10 != null) "[A10]" else "**没抓到**"} 样本=$n\n     A10=$a10")
    }

    /** M6/M7 走歌手栏入口：需要两行带纯色写真的歌手（青=被点、绿=参照）。 */
    private fun bootAndOpenArtist(name: String, bit: Int) {
        val v = ViewModelProvider(rule.activity)[MainViewModel::class.java]
        rule.runOnUiThread {
            v.finishScan()
            if (!v.hasMediaPermission) v.onPermissionGranted()
        }
        rule.waitForIdle()
        rule.waitUntil(60_000) { v.tracksRaw.isNotEmpty() }
        val m = Fixtures.seed(ctx, v)
        if (m.artists.size < 2) {
            println("INJ[$name] SKIP：歌手栏不足两位（${m.artists}）")
            return
        }
        rule.runOnUiThread {
            v.libChip = "artists"
            v.tab = Tab.Library
        }
        rule.waitForIdle()

        fun visibleText(t: String) =
            rule.onAllNodesWithText(text = t).fetchSemanticsNodes().indices
                .map { rule.onAllNodesWithText(text = t)[it] }
                .firstOrNull {
                    val r = it.getUnclippedBoundsInRoot()
                    r.left.value >= 0f && r.right.value <= 360f && r.top.value >= 0f && r.bottom.value <= 800f
                }

        val row = visibleText(m.artists[0])
        if (row == null) {
            println("INJ[$name] SKIP：视口内找不到 '${m.artists[0]}'")
            return
        }

        val rec = MotionRecorder(rule, out, "INJ_${name.substringBefore(' ')}")
        AnimProbe.injection = bit
        AnimProbe.injectColor = 0
        val dog = HangWatchdog(name, ctx)
        dog.start()
        try {
            rec.begin()
            row.performClick()
            rec.step(2)
            var n = 0
            while (v.detailBusy && n < 150) { rec.step(1); n++ }
            rec.step(5)
            rec.end()
        } finally {
            dog.cancel()
        }
        AnimProbe.injection = 0

        val a7 = assertOtherRowStatic(rec, Fixtures.ARTIST2, 0, rec.frames.size - 1, 2f)
        val a8 = assertPhotoUnderButtons(rec)
        val hits = buildList {
            if (a7 != null) add("A7")
            if (a8 != null) add("A8")
        }
        println(
            "INJ[$name] 抓到=$hits${if (hits.isEmpty()) " **没抓到**" else ""}\n" +
                "     A7=$a7\n     A8=$a8"
        )
    }

    /**
     * M20b：关掉飞行层（`flySrc` 恒 null），走**「我的喜欢」矢量封面**那条路。
     *
     * 为什么单独一条：`assertCoverFlyerRealVector` 是给矢量封面新加的 A24 变体，
     * 必须能证明它抓得到"封面没飞"；M20 走的是专辑纯色位图路径，证明不了这一条。
     * 判据：A23 报"飞行层从未组合"、矢量 A24 报"探针样本不足"。
     */
    @Test
    fun m20b_flyerOffFavorite() {
        val v = ViewModelProvider(rule.activity)[MainViewModel::class.java]
        rule.runOnUiThread {
            v.finishScan()
            if (!v.hasMediaPermission) v.onPermissionGranted()
        }
        rule.waitForIdle()
        rule.waitUntil(60_000) { v.tracksRaw.isNotEmpty() }
        Fixtures.seed(ctx, v)
        rule.runOnUiThread { v.tab = Tab.Home }
        rule.waitForIdle()
        val cut = rule.onAllNodesWithText("我的喜欢").fetchSemanticsNodes().indices
            .map { rule.onAllNodesWithText("我的喜欢")[it] }
            .firstOrNull {
                val b = it.fetchSemanticsNode().boundsInRoot
                b.width > 24f && b.height > 12f &&
                    b.left >= 0f && b.right <= 720f && b.top >= 0f && b.bottom <= 1600f
            }
        if (cut == null) {
            println("INJ[M20b] SKIP：首页找不到「我的喜欢」")
            return
        }

        val rec = MotionRecorder(rule, out, "INJ_M20b")
        AnimProbe.injection = AnimProbe.INJ_FLYER_OFF
        try {
            rec.begin()
            cut.performClick()
            rec.step(2)
            var n = 0
            while (v.detailBusy && n < 150) { rec.step(1); n++ }
            rec.step(5)
            rec.end()
        } finally {
            AnimProbe.injection = 0
        }
        val a23 = assertFlightLayerComposed("M20b", rec, 0, rec.frames.size - 1)
        val a24 = assertCoverFlyerRealVector("M20b", rec, 0, rec.frames.size - 1)
        val hits = buildList {
            if (a23 != null) add("A23")
            if (a24 != null) add("A24矢量")
        }
        println(
            "INJ[M20b 关掉飞行层（我的喜欢·矢量封面）] 抓到=$hits${if (hits.isEmpty()) " **没抓到**" else ""}\n" +
                "     A23=$a23\n     A24矢量=$a24"
        )
    }
}

/**
 * 看门狗：超时就把 **主线程栈** 打到 logcat 和文件。
 *
 * 用来定位"M4 注入后用例永不返回"这类主线程阻塞 —— 没有 root 时 `kill -3` 拿不到 ANR trace，
 * 但同进程的旁路线程可以直接读 `Looper.getMainLooper().thread.stackTrace`。
 */
private class HangWatchdog(
    private val name: String,
    private val ctx: android.content.Context,
    private val timeoutMs: Long = 20_000,
) {
    @Volatile private var done = false
    private var thread: Thread? = null

    fun start() {
        thread = Thread({
            val deadline = System.currentTimeMillis() + timeoutMs
            while (!done && System.currentTimeMillis() < deadline) {
                // interrupt 是 cancel() 的常规路径：这里必须吞掉，否则未捕获异常会
                // 直接把被测进程打崩（实测过一次：整个 instrumentation 报 Process crashed）。
                try { Thread.sleep(100) } catch (_: InterruptedException) { return@Thread }
            }
            if (done) return@Thread
            val st = android.os.Looper.getMainLooper().thread.stackTrace
            val text = buildString {
                appendLine("WATCHDOG[$name] ${timeoutMs}ms 未完成，主线程栈：")
                st.forEach { appendLine("    at $it") }
            }
            text.lineSequence().forEach { println("WATCHDOG| $it") }
            runCatching {
                val dir = java.io.File(ctx.getExternalFilesDir(null), "animshots").apply { mkdirs() }
                java.io.File(dir, "hang_${name.replace(Regex("[^A-Za-z0-9_]+"), "_")}.txt")
                    .writeText(text)
                println("WATCHDOG| 栈已写入 ${dir.absolutePath}")
            }.onFailure { println("WATCHDOG| 写文件失败: $it") }
        }, "hang-watchdog-$name").apply {
            isDaemon = true
            start()
        }
    }

    @Suppress("unused")
    fun cancel() {
        done = true
        thread?.interrupt()
    }
}
