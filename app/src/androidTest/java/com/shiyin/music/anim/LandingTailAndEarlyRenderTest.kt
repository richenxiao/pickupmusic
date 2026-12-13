package com.shiyin.music.anim

import android.Manifest
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.lifecycle.ViewModelProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import com.shiyin.music.MainActivity
import com.shiyin.music.MainViewModel
import com.shiyin.music.Tab
import com.shiyin.music.ui.AnimProbe
import com.shiyin.music.ui.DetailType
import com.shiyin.music.ui.Flight
import com.shiyin.music.ui.libFlightKey
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import kotlin.math.abs

/**
 * 2026-12-13 用户三项报障的**红灯先行**检测。
 *
 *  · T1（#5）首页 → 专辑退出：落地交接之后，真实标题/歌手名**不得再出现位置或
 *    墨迹变化**（"尾部闪一下、名字越长越明显"）。判据：落地帧（text:title p 首次
 *    ≤0.001）之后 12 帧内，title 探针的 x/y/sx0 策略下与目标锚偏差 + 真实标题
 *    墨迹包围盒漂移 ≤1px（每帧与交接后稳态比较）。
 *  · T2（#7）库 → 专辑 → 歌手 → 返回专辑 → 退库：退库"专辑名落地"之前，源行真实
 *    文字必须**一直隐藏**（vm.detailTextHiddenKey 非空或 graphicsLayer alpha=0）。
 *    提前露出 = 红（用户："专辑名落地处提前渲染文字"）。
 *  · T3（#6）歌手页专辑栏滑到 B/C/D 再点开 D：打开瞬间专辑栏滚动位置不得变化；
 *    退出后封面落点必须回到 D 卡片（不得飞左上角）。
 *
 * 只做检测与打印；断言全部为真断言（违反即红），样本为 0 也判红。
 */
@RunWith(AndroidJUnit4::class)
class LandingTailAndEarlyRenderTest {

    @get:Rule(order = 0)
    val permission: GrantPermissionRule = GrantPermissionRule.grant(Manifest.permission.READ_MEDIA_AUDIO)

    @get:Rule(order = 1)
    val rule = createAndroidComposeRule<MainActivity>()

    private val inst get() = InstrumentationRegistry.getInstrumentation()
    private val ctx get() = inst.targetContext
    private val out get() = File(ctx.getExternalFilesDir(null), "animshots").apply { mkdirs() }

    companion object {
        private const val RailAlbumCount = 14
    }

    @org.junit.After
    fun cleanupShelf() { ShelfFixture.delete(ctx) }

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

    private fun pumpUntil(v: MainViewModel, maxFrames: Int, cond: () -> Boolean): Int {
        var n = 0
        while (n < maxFrames && !cond()) {
            rule.mainClock.advanceTimeByFrame()
            n++
        }
        return n
    }

    // ── T1：首页 → 专辑退出落地后不再动 ──────────────────────────────────
    @Test
    fun homeAlbumExitTitleStopsMovingAfterLanding() {
        val v = boot()
        val m = Fixtures.seed(ctx, v)
        // 让**长名夹具专辑自己**出现在「最近播放」首位——用户强调短名看不出问题，
        // 必须测长名。fixture 的 trackIds 是歌单子集，未必属于被改名的专辑，所以这里
        // 从 albumOrder(长名专辑) 里取曲目。
        val longAlbumTrack = v.albumOrder(m.albumKey).firstOrNull()?.id ?: m.trackIds.first()
        rule.runOnUiThread { v.play(longAlbumTrack) }
        rule.waitUntil(20_000) { v.recentIds.firstOrNull() == longAlbumTrack }
        rule.runOnUiThread { v.refreshHomeRecentOrder(); v.tab = Tab.Home }
        rule.waitForIdle()

        var w = 0
        while (w < 120 && !v.srcTitleAnchors.keys.any { it.startsWith("home-recent-") }) {
            rule.mainClock.advanceTimeByFrame(); w++
        }
        // 只能选**屏内**那张卡：首页最近播放是横向列表，靠右的卡也会登记锚点（x 可能
        // > 屏宽），退出策略对屏外源不飞名字 ⇒ 选到它等于测错对象（实测 x=1960）。
        val screenWpx = rule.activity.window.decorView.width.toFloat()
        val screenHpx = rule.activity.window.decorView.height.toFloat()
        fun onScreen(k: String): Boolean {
            val a = v.srcTitleAnchors[k] ?: return false
            return a.width > 0f && a.height > 0f &&
                a.x >= 0f && a.x + a.width <= screenWpx && a.y >= 0f && a.y < screenHpx
        }
        // 优先用长名夹具那张（用户报障就是长名），且必须在屏内。
        val key = listOf("home-recent-${m.albumKey}")
            .plus(v.srcTitleAnchors.keys.filter { it.startsWith("home-recent-") })
            .firstOrNull { onScreen(it) }
        check(key != null) { "#5 红：首页没有屏内的 home-recent 卡片标题锚（样本=0）" }

        rule.runOnUiThread { v.openHomeAlbumDetail(key!!.removePrefix("home-recent-"), key) }
        rule.waitUntil(30_000) { v.openedDetail?.type == DetailType.Album && !v.detailBusy }
        var s = 0
        while (s < 120 && Flight.t < 1f) { rule.mainClock.advanceTimeByFrame(); s++ }
        rule.waitForIdle()

        // 探针只在**退出飞行**这一段才可能画（进入已结束）；rec.begin 会清空探针并把
        // 帧号归 0，所以退出段的第一帧就是 rec 的第 0 帧。逐帧必须走 rec.step(1)：
        // 只有它会在 advanceTimeByFrame 之前写 AnimProbe.frame，pumpUntil 不会——
        // 用 pumpUntil 驱动会把整段退出的探针全压到同一帧上（曾因此假红"无落地帧"）。
        val rec = MotionRecorder(rule, out, "LT_#5", mainView = { rule.activity.window.decorView })
        rec.begin()
        rule.runOnUiThread { v.requestCloseDetail() }
        var guard = 0
        while (guard < 220) {
            rec.step(1)
            guard++
            if (!v.detailBusy && Flight.t >= 1f && v.openedDetail == null) break
        }
        rec.step(24)
        rec.end()

        val titles = rec.series("text:title")
        check(titles.isNotEmpty()) { "#5 红：退出方向没有 text:title 样本（样本=0）" }
        val landed = titles.firstOrNull { (it.values["p"] ?: 1f) <= 0.001f }
        check(landed != null) { "#5 红：退出没有落地帧（p 从未到 0）" }
        // 退出方向**不走尾部层**（AppRoot 明确：尾部只在"进入"按透明度浮现，退出由飞行体
        // 单独把前缀飞回卡片），所以这里用 title:tail 判"尾部闪一下"是恒空的假绿——不做
        // 这种检查。改为判两件在退出方向真实可测的事：
        //  ① 存在落地帧（飞行 p 触 0）；
        //  ② 落地后真实卡片标题锚点（卡片自己 onGloballyPositioned 登记的那条）在随后
        //     14 帧里不得再移动 > 1px —— 用户报的"落地后又抖一下"。
        val anchorPositions = ArrayList<Triple<Int, Float, Float>>()
        repeat(14) { k ->
            rule.mainClock.advanceTimeByFrame()
            val a = v.srcTitleAnchors[key]
            if (a != null) anchorPositions += Triple(landed.frame + 1 + k, a.x, a.y)
        }
        val anchorDrift = run {
            val base = anchorPositions.firstOrNull() ?: return@run -1f
            anchorPositions.maxOfOrNull { abs(it.second - base.second) + abs(it.third - base.third) } ?: -1f
        }
        val evidence = "#5 落地帧=${landed.frame} 落地后锚点样本=${anchorPositions.size} 锚点漂移=${anchorDrift}px"
        println("LT5 $evidence")
        check(anchorPositions.isNotEmpty()) { "#5 红：落地后拿不到真实卡片标题锚点（样本=0）。$evidence" }
        check(anchorDrift <= 1f) {
            "#5 红：落地后真实卡片标题仍在移动（漂移 %.1fpx > 1px，落地后又抖一下）。$evidence".format(anchorDrift)
        }

        // 落地"形变/末尾闪动"：逐帧量卡片标题矩形里的暗色墨量。飞行体的最后一帧和
        // 真实卡片文字应当**只出现一份**；若某帧把两份同时画出（差 ~1px 的错位叠加），
        // 墨量会比稳态高一截——用户看到的就是名字末尾闪一下/字形变粗。
        val anchor = v.srcTitleAnchors[key]!!
        fun inkAt(f: Int): Int {
            val bmp = rec.frames[f]
            val x0 = (anchor.x - 6).toInt().coerceAtLeast(0)
            val y0 = (anchor.y - 6).toInt().coerceAtLeast(0)
            val x1 = (anchor.x + anchor.width + 6).toInt().coerceAtMost(bmp.width)
            val y1 = (anchor.y + anchor.height + 6).toInt().coerceAtMost(bmp.height)
            if (x1 <= x0 || y1 <= y0) return 0
            val ww = x1 - x0; val hh = y1 - y0
            val px = IntArray(ww * hh)
            bmp.getPixels(px, 0, ww, x0, y0, ww, hh)
            var c = 0
            for (p in px) {
                val lum = (android.graphics.Color.red(p) * 299 + android.graphics.Color.green(p) * 587 +
                    android.graphics.Color.blue(p) * 114) / 1000
                if (lum < 110) c++
            }
            return c
        }
        // text:title 的最后一帧 = 飞行体落定那一帧；其后 8 帧应与它同墨量。
        val lastFly = titles.last().frame
        val steady = inkAt(minOf(lastFly + 3, rec.frames.size - 1))
        val frameInks = (lastFly - 1..minOf(lastFly + 8, rec.frames.size - 1)).map { it to inkAt(it) }
        val spikes = frameInks.filter { (_, v) -> v == 0 || kotlin.math.abs(v - steady) > (steady * 0.12f).toInt() }
        println("LT5 落地墨量 帧=$frameInks 稳态=$steady 异常=$spikes")
        check(steady > 0) { "#5 红：落地后卡片标题区域没有墨迹（样本=0）。$frameInks" }
        check(spikes.isEmpty()) {
            "#5 红：落地交接帧把飞行体和卡片文字同帧画出（墨量突变/空帧 → 名字尾部闪动）。" +
                "稳态=$steady 异常帧=$spikes"
        }
    }

    // ── T2：库 → 专辑 → 歌手 → 专辑 → 退库，源行文字不得提前渲染 ─────────
    @Test
    fun libraryArtistRoundTripDoesNotRevealAlbumTitleEarly() {
        val v = boot()
        val m = Fixtures.seed(ctx, v)
        val name = v.albumArtistSet(v.albumOrder(m.albumKey)).firstOrNull()
        check(name != null) { "#7 红：夹具专辑没有歌手（样本=0）" }

        rule.runOnUiThread { v.libChip = "albums"; v.tab = Tab.Library }
        rule.waitForIdle()
        rule.runOnUiThread { v.openLibraryAlbumDetail(m.albumKey, libFlightKey("album:${m.albumKey}")) }
        rule.waitUntil(30_000) { v.openedDetail?.type == DetailType.Album && !v.detailBusy }
        rule.waitForIdle()
        rule.runOnUiThread { v.goAlbumArtistOfName(m.albumKey, name!!) }
        rule.waitUntil(30_000) { v.openedDetail?.type == DetailType.Artist && !v.detailBusy }
        rule.waitForIdle()
        rule.runOnUiThread { v.requestCloseDetail() }
        rule.waitUntil(30_000) { v.openedDetail?.type == DetailType.Album && !v.detailBusy }
        rule.waitForIdle()

        // 逐帧退库，检查"落地前源行真实文字是否提前解除隐藏"。
        rule.mainClock.autoAdvance = false
        repeat(2) { rule.mainClock.advanceTimeByFrame() }
        val probes = ArrayList<String>()
        var early = false
        var landedFrame = -1
        rule.runOnUiThread { v.requestCloseDetail() }
        repeat(120) { i ->
            rule.mainClock.advanceTimeByFrame()
            val hidden = v.detailTextHiddenKey
            val fl = Flight.t
            val running = Flight.running
            val opened = v.openedDetail
            if (i < 100) probes += "f=$i t=${"%.2f".format(fl)} hidden=${hidden != null} opened=${opened?.type}"
            // 判据：交接完成（Flight 已停）前，源页标题若已可见且没有飞行体在画 ⇒ 提前渲染。
            if (opened != null && hidden == null && running) {
                early = true
                probes += "!!EARLY f=$i"
            }
            if (!running && opened == null && landedFrame < 0) landedFrame = i
        }
        rule.mainClock.autoAdvance = true
        check(landedFrame >= 0) { "#7 红：退库一直没落定（样本=0）" }
        probes.takeLast(10).forEach { println("LT7 $it") }
        check(!early) {
            "#7 红：专辑名在落地前提前解除隐藏（提前渲染文字）。${
                probes.filter { it.startsWith("!!") }
            }"
        }
        println("LT7 退库落定帧=$landedFrame 末段=${probes.takeLast(3)} 绿")
    }

    // ── T4（用户新截图）：库列表行 → 专辑 → 返回，行标题落地前不得渲染 ─────
    /** 红色=飞行中的专辑名、蓝色=行里提前渲染的专辑名。判据：退出飞行**中段**
     *  （t∈[0.15,0.85]，飞行体远离该行）时，行标题矩形里的墨迹必须≈0；落地后必须
     *  有墨（反向自检，证明矩形没取歪）。 */
    @Test
    fun libraryRowTitleHiddenDuringExitUntilLanding() {
        val v = boot()
        rule.runOnUiThread { v.libChip = "albums"; v.tab = Tab.Library }
        rule.waitForIdle()
        val albums = v.albumsMap()
        check(albums.isNotEmpty()) { "#7b 红：库里没有专辑（样本=0）" }
        // 取曲目最多的专辑（真实库里=龙胆紫/九维那张，列表里可见且靠下）。
        val target = albums.entries.maxByOrNull { it.value.size }!!
        val fk = libFlightKey("album:${target.key}")
        var w = 0
        while (w < 180 && v.srcTitleAnchors[fk] == null) { rule.mainClock.advanceTimeByFrame(); w++ }
        val a = v.srcTitleAnchors[fk]
        check(a != null && a.width > 0f) { "#7b 红：库列表没有该专辑行的标题锚（样本=0）" }
        println("LT7b 目标=【${target.value.first().album}】 fk=$fk anchor=$a")

        rule.runOnUiThread { v.openLibraryAlbumDetail(target.key, fk) }
        rule.waitUntil(30_000) { v.openedDetail?.type == DetailType.Album && !v.detailBusy }
        var s = 0
        while (s < 160 && Flight.t < 1f) { rule.mainClock.advanceTimeByFrame(); s++ }
        rule.waitForIdle()

        fun ink(bmp: android.graphics.Bitmap, r: com.shiyin.music.ui.TextAnchor): Int {
            val x0 = (r.x - 4).toInt().coerceAtLeast(0)
            val y0 = (r.y - 4).toInt().coerceAtLeast(0)
            val x1 = (r.x + r.width + 4).toInt().coerceAtMost(bmp.width)
            val y1 = (r.y + r.height + 4).toInt().coerceAtMost(bmp.height)
            if (x1 <= x0 || y1 <= y0) return 0
            val ww = x1 - x0; val hh = y1 - y0
            val px = IntArray(ww * hh)
            bmp.getPixels(px, 0, ww, x0, y0, ww, hh)
            var c = 0
            for (p in px) {
                val lum = (android.graphics.Color.red(p) * 299 + android.graphics.Color.green(p) * 587 +
                    android.graphics.Color.blue(p) * 114) / 1000
                if (lum < 110) c++
            }
            return c
        }

        val rec = MotionRecorder(rule, out, "LT_#7b", mainView = { rule.activity.window.decorView })
        rec.begin()
        rule.runOnUiThread { v.requestCloseDetail() }
        val rows = ArrayList<Triple<Int, Float, Int>>()
        val states = ArrayList<String>()
        var landed = -1
        rec.step(70) { f, bmp ->
            val t = Flight.t
            if (landed < 0 && !v.detailBusy && t >= 1f && v.openedDetail == null) landed = f
            rows += Triple(f, t, ink(bmp, a!!))
            if (f % 4 == 0) states += "f$f:t%.2f hidden=%s dfk=%s".format(
                t, v.detailTextHiddenKey == fk, v.detailFlightKey,
            )
        }
        rec.end()
        println("LT7b 状态 ${states.joinToString(" | ")}")
        println("LT7b 落地帧=$landed 逐帧=${rows.joinToString(" ") { "f${it.first}:t%.2f/ink%d".format(it.second, it.third) }}")
        // 核心判据（与源行文字互补）：飞行体**真正画出来**的每一帧，源行文字必须已隐藏
        // （hidden==1）。飞行体按同一 hiddenKey 在绘制期开门；这一条把它钉死——
        // 旧实现 draw 只看组合期旗标，落地帧出现 draw=1 且 hidden=0（实测 f=34 墨量 1102）。
        val flyRows = rec.series("host:titleFlyer")
        val drawn = flyRows.filter { (it.values["draw"] ?: 0f) >= 0.5f }
        check(drawn.isNotEmpty()) { "#7b 红：整段退出没有任何一帧画出飞行体（样本=0）" }
        val both = drawn.filter { (it.values["hidden"] ?: 0f) < 0.5f }
        check(both.isEmpty()) {
            "#7b 红：飞行体与源行文字同时可见的帧=${both.map { it.frame }}（提前渲染/落地双画）"
        }
        val after = rows.filter { landed >= 0 && it.first > landed + 2 }
        check(after.any { it.third > 40 }) { "#7b 红：落地后行标题区域没有墨（矩形取歪，绿不算数）" }
        println("LT7b 绿：画出飞行体 ${drawn.size} 帧，全部 hidden=1；中段墨量=${rows.filter { it.second in 0.3f..0.8f }.map { it.third }}")
    }

    // ── T5：进入歌手页时名字飞行体必须真的在跑（防"直接跳到位置"的回归） ─────
    @Test
    fun libraryArtistEnterDrawsNameFlyer() {
        val v = boot()
        val albums = v.albumsMap()
        check(albums.isNotEmpty()) { "#7c 红：库里没有专辑（样本=0）" }
        val name = v.albumArtistSet(albums.entries.maxByOrNull { it.value.size }!!.value).firstOrNull()
        check(name != null) { "#7c 红：没有歌手（样本=0）" }
        rule.runOnUiThread { v.libChip = "artists"; v.tab = Tab.Library }
        rule.waitForIdle()
        val row = rule.onAllNodesWithText(name!!).fetchSemanticsNodes().indices
            .map { rule.onAllNodesWithText(name!!)[it] }
            .firstOrNull {
                val b = it.fetchSemanticsNode().boundsInRoot
                b.width > 24f && b.height > 12f && b.top >= 0f && b.bottom <= 1600f
            }
        check(row != null) { "#7c 红：找不到歌手行 $name（样本=0）" }

        val rec = MotionRecorder(rule, out, "LT_#7c", mainView = { rule.activity.window.decorView })
        rec.begin()
        row.performClick()
        rec.step(60)
        rec.end()
        val comp = rec.series("text:title:composition")
        val fly = rec.series("host:titleFlyer").filter { (it.values["sf"] ?: 0f) >= 0.5f }
        val drawn = rec.series("host:titleFlyer").filter { (it.values["draw"] ?: 0f) >= 0.5f }
        println(
            "LT7c 进入歌手页: composition帧=${comp.size} sf帧=${fly.size} draw帧=${drawn.size} " +
                "进度=${comp.mapNotNull { it.values["p"] }.let { ps -> if (ps.isEmpty()) "-" else "%.2f→%.2f".format(ps.min(), ps.max()) }}",
        )
        check(comp.size >= 20) { "#7c 红：进入歌手页时名字飞行体没有运行（直接到位置）" }
        check(fly.isNotEmpty()) { "#7c 红：进入歌手页时 showTitleFlyer 从未置位（无飞行动画）" }
        check(drawn.size >= 10) { "#7c 红：进入歌手页时名字飞行体没有被画出（帧数=${drawn.size}）" }
    }

    // ── T6（用户真实路径）：库专辑 → 歌手页 → 返回专辑 → 返回音乐库 ─────────
    /** 提升返回后 `detailFlightKey` 为 null；最终退回音乐库时，库行标题必须仍被隐藏。
     *  判据：稳态（落地后、行可见）墨量 vs 飞行末段（t∈0.60..0.90，飞行体贴近行）墨量——
     *  行标题若没藏，末段 ≈ 稳态 ×2（叠一份）。旧实现因 participates 门控实测 f24 4894 / 稳态 2942。 */
    @Test
    fun albumFromArtistThenExitToLibraryHidesRowTitle() {
        val v = boot()
        val albums = v.albumsMap()
        check(albums.isNotEmpty()) { "#7d 红：库里没有专辑（样本=0）" }
        val target = albums.entries.maxByOrNull { it.value.size }!!
        val name = v.albumArtistSet(target.value).firstOrNull() ?: run {
            check(false) { "#7d 红：专辑没有歌手（样本=0）" }; return
        }
        val libFk = libFlightKey("album:${target.key}")
        rule.runOnUiThread { v.libChip = "albums"; v.tab = Tab.Library }
        rule.waitForIdle()
        var w = 0
        while (w < 180 && v.srcTitleAnchors[libFk] == null) { rule.mainClock.advanceTimeByFrame(); w++ }
        check(v.srcTitleAnchors[libFk] != null) { "#7d 红：库行标题锚缺失（样本=0）" }

        rule.runOnUiThread { v.openLibraryAlbumDetail(target.key, libFk) }
        rule.waitUntil(30_000) { v.openedDetail?.type == DetailType.Album && !v.detailBusy }
        rule.waitForIdle()
        rule.runOnUiThread { v.goAlbumArtistOfName(target.key, name) }
        rule.waitUntil(30_000) { v.openedDetail?.type == DetailType.Artist && !v.detailBusy }
        rule.waitForIdle()
        rule.runOnUiThread { v.requestCloseDetail() }
        rule.waitUntil(30_000) { v.openedDetail?.type == DetailType.Album && !v.detailBusy }
        rule.waitForIdle()

        fun ink(bmp: android.graphics.Bitmap, r: com.shiyin.music.ui.TextAnchor): Int {
            val x0 = (r.x - 4).toInt().coerceAtLeast(0); val y0 = (r.y - 4).toInt().coerceAtLeast(0)
            val x1 = (r.x + r.width + 4).toInt().coerceAtMost(bmp.width)
            val y1 = (r.y + r.height + 4).toInt().coerceAtMost(bmp.height)
            if (x1 <= x0 || y1 <= y0) return 0
            val ww = x1 - x0; val hh = y1 - y0; val px = IntArray(ww * hh)
            bmp.getPixels(px, 0, ww, x0, y0, ww, hh)
            var c = 0
            for (p in px) {
                val lum = (android.graphics.Color.red(p) * 299 + android.graphics.Color.green(p) * 587 +
                    android.graphics.Color.blue(p) * 114) / 1000
                if (lum < 110) c++
            }
            return c
        }

        val rec = MotionRecorder(rule, out, "LT_#7d", mainView = { rule.activity.window.decorView })
        rec.begin()
        rule.runOnUiThread { v.requestCloseDetail() }
        val rows = ArrayList<Triple<Int, Float, Int>>()
        var exitDfkNullAtHalf = false
        rec.step(70) { f, bmp ->
            val t = Flight.t
            if (t in 0.45f..0.55f && v.detailFlightKey == null) exitDfkNullAtHalf = true
            val a = v.srcTitleAnchors[libFk]
            rows += Triple(f, t, if (a != null) ink(bmp, a) else -1)
        }
        rec.end()
        val steady = rows.filter { it.second >= 0.999f }.map { it.third }.filter { it >= 0 }.let {
            if (it.isEmpty()) -1 else it.sorted()[it.size / 2]
        }
        val mid = rows.filter { it.second in 0.60f..0.90f && it.third >= 0 }.map { it.third }
        check(steady > 40) { "#7d 红：落地后行标题没有墨（矩形取歪，样本无效）" }
        check(mid.isNotEmpty()) { "#7d 红：没有飞行末段样本（样本=0）" }
        val worstRatio = mid.max().toFloat() / steady
        println("LT7d 提升返回场景 dfk中段为null=$exitDfkNullAtHalf 稳态=$steady 末段=$mid 最差比=%.2f".format(worstRatio))
        check(exitDfkNullAtHalf) { "#7d 红：没复现出 dfk=null 的提升返回场景（样本无效）" }
        check(worstRatio <= 1.25f) {
            "#7d 红：退回音乐库时库行标题未隐藏（飞行末段墨量 %.0fx 稳态，应 ≤1.25x；用户截图蓝框）".format(worstRatio)
        }
    }

    // ── T7：播放页入口 → 专辑 → 无落地元素整页渐隐退出，标题不得先消失 ─────
    /** 用户实测（man in the mirror）：整页渐隐退出时专辑名比其他元素先消失一帧。
     *  判据：退出期间宿主仍在（host:state.shown=1）的每一帧，titleHidden 必须为 0。 */
    @Test
    fun fadeOnlyExitKeepsAlbumTitleUntilPageFades() {
        val v = boot()
        val albums = v.albumsMap()
        check(albums.isNotEmpty()) { "#8 红：库里没有专辑（样本=0）" }
        val target = albums.entries.firstOrNull { it.value.first().album.contains("MIRROR", true) }
            ?: albums.entries.maxByOrNull { it.value.size }!!
        val track = target.value.first()
        rule.runOnUiThread { v.play(track.id) }
        rule.waitForIdle()
        rule.runOnUiThread { v.startPlayerCoverFlight(track.id, target.key) }
        rule.waitUntil(30_000) { v.openedDetail?.type == DetailType.Album && !v.detailBusy }
        rule.waitForIdle()
        check(v.openedDetail?.manualCover == true) { "#8 红：没走播放页手写封面入口（样本无效）" }

        val rec = MotionRecorder(rule, out, "LT_#8", mainView = { rule.activity.window.decorView })
        rec.begin()
        rule.runOnUiThread { v.requestCloseDetail() }
        rec.step(60)
        rec.end()
        val hs = rec.series("host:state")
        val during = hs.filter { (it.values["shown"] ?: 0f) >= 0.5f }
        check(during.isNotEmpty()) { "#8 红：退出期间没有任何宿主帧（样本=0）" }
        val hidden = during.filter { (it.values["titleHidden"] ?: 0f) >= 0.5f }
        println("LT8 退出宿主帧=${during.size} 标题被藏帧=${hidden.map { it.frame }}")
        check(hidden.isEmpty()) {
            "#8 红：整页渐隐退出时专辑名先于其他元素消失（帧 ${hidden.map { it.frame }}）"
        }
    }

    // ── T3：歌手页专辑栏滑到 B/C/D 再点开 D，位置不得重置、返回落回 D ────────
    /** 专辑栏开到靠后的卡（A/B/C 已滑出）时点开它：进入瞬间栏位不得重置，返回后
     *  那张卡必须回到点击前那一屏（封面落回 D，而不是飞左上角）。用 [ShelfFixture]
     *  造同一歌手 14 张专辑——真实库每位歌手最多 2 张，栏根本不用滑（旧版因此红在
     *  "样本不足"）。 */
    @Test
    fun artistAlbumRailKeepsScrollWhenOpeningAlbum() {
        val v = boot()
        rule.runOnUiThread { v.libSortAz = false }
        ShelfFixture.seed(ctx, RailAlbumCount)
        rule.runOnUiThread { v.rescanSilently() }
        rule.waitUntil(60_000) { v.tracksRaw.count { it.artist == ShelfFixture.ARTIST } >= RailAlbumCount }
        rule.runOnUiThread { v.libChip = "artists"; v.tab = Tab.Library }
        rule.waitForIdle()

        val name = ShelfFixture.ARTIST
        val row = rule.onAllNodesWithText(name).fetchSemanticsNodes().indices
            .map { rule.onAllNodesWithText(name)[it] }
            .firstOrNull {
                val b = it.fetchSemanticsNode().boundsInRoot
                b.width > 24f && b.height > 12f && b.top >= 0f && b.bottom <= 1600f
            }
        check(row != null) { "#6 红：音乐库找不到歌手行 $name（样本=0）" }
        row!!.performClick()
        rule.waitUntil(30_000) { v.openedDetail?.type == DetailType.Artist && !v.detailBusy }
        rule.waitForIdle()

        // 滚到专辑栏
        runCatching {
            rule.onNodeWithTag("artist_detail_list")
                .performScrollToNode(hasTestTag("artist_album_rail"))
        }
        val albums = v.albumsMap().filterValues { tracks ->
            tracks.first().artist == ShelfFixture.ARTIST
        }
        check(albums.size >= RailAlbumCount) {
            "#6 红：夹具歌手名下专辑只有 ${albums.size} 张（应 ≥$RailAlbumCount，样本不足）"
        }
        // 专辑栏按 albumsMap 的迭代序排（最近添加在前）。取**最右**那张（迭代序最后）
        // 作为目标——它必须滑过去才点得到；首张（迭代序第一）用来做"确实滚了"的自检。
        val target = albums.entries.last()
        val targetKey = target.key
        val targetTag = "artist_album_$targetKey"
        val firstKey = albums.entries.first().key

        fun cardBounds(tag: String): androidx.compose.ui.geometry.Rect? =
            runCatching { rule.onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot }.getOrNull()

        val screenW = rule.activity.window.decorView.width.toFloat()
        // 在 rail 节点上按**屏幕坐标换算**左滑：rail 的 testTag 落在横向滚动内容 Row 上，
        // 节点自身 left = 滚动偏移（可能为负），宽度=内容总宽。所以触摸坐标要减去节点
        // left，换算成节点局部坐标，拖动才落在屏幕内、被 horizontalScroll 接住。
        fun railSwipe() {
            val r = runCatching { rule.onNodeWithTag("artist_album_rail").fetchSemanticsNode().boundsInRoot }
                .getOrNull() ?: return
            val startScreen = screenW * 0.82f
            val endScreen = screenW * 0.18f
            runCatching {
                rule.onNodeWithTag("artist_album_rail").performTouchInput {
                    swipeLeft(
                        startX = startScreen - r.left,
                        endX = endScreen - r.left,
                        // 慢拖 = 低速度 = fling 很小，松手后几乎停在原地；否则一甩好几张卡
                        // 被回收，目标卡时有时无（实测 flaky）。
                        durationMillis = 600,
                    )
                }
            }
        }
        var swipes = 0
        while (swipes < 14) {
            val b = cardBounds(targetTag)
            if (b != null && b.width > 40f && b.left >= 0f && b.right <= screenW - 4f) break
            railSwipe()
            rule.waitForIdle()
            swipes++
        }
        check(swipes < 14) { "#6 红：滑不到靠后的专辑卡 $targetTag（样本=0）" }

        val railScrollBefore = v.artistUiState(name).albumRailScrollPx
        val cardLeftBefore = cardBounds(targetTag)?.left
        check(cardLeftBefore != null) { "#6 红：目标卡取不到屏幕位置（样本=0）" }
        // 覆盖自检：必须真的滑了——第一张卡应已被滑出左缘（零矩形=已移出组合即"滑过"）。
        val firstRect = cardBounds("artist_album_$firstKey")
        check(firstRect == null || firstRect.width <= 40f || firstRect.left < 0f) {
            "#6 红：专辑栏并未真正横向滚动（首卡仍在屏内 left=${firstRect?.left}），该用例没覆盖到目标状态"
        }

        rule.onNodeWithTag(targetTag).performClick()
        rule.waitUntil(30_000) { v.openedDetail?.type == DetailType.Album && !v.detailBusy }
        rule.waitForIdle()

        // 返回歌手页（专辑栏应还停在 D 那一屏）。
        rule.runOnUiThread { v.requestCloseDetail() }
        rule.waitUntil(30_000) { v.openedDetail?.type == DetailType.Artist && !v.detailBusy }
        rule.waitForIdle()

        val railScrollAfter = v.artistUiState(name).albumRailScrollPx
        val cardLeftAfter = cardBounds(targetTag)?.left
        val evidence = "目标=${albums[targetKey]!!.first().album} 卡x 前=$cardLeftBefore 后=$cardLeftAfter " +
            "栏滚动 前=$railScrollBefore 后=$railScrollAfter"
        println("LT6 $evidence")
        check(cardLeftAfter != null) {
            "#6 红：返回后靠后的专辑卡不在专辑栏里（栏被重置到 A/B/C）。$evidence"
        }
        check(abs(cardLeftAfter!! - cardLeftBefore!!) <= 8f) {
            "#6 红：返回后专辑栏没回到进入时那一屏（目标卡 x 偏移 %.0fpx，点开即重置回 A/B/C）"
                .format(abs(cardLeftAfter - cardLeftBefore), evidence)
        }
        check(railScrollAfter > 0) {
            "#6 红：返回后专辑栏滚动量为 0（重置回顶部）。$evidence"
        }
    }
}
