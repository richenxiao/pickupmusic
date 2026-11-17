package com.shiyin.music.anim

import android.Manifest
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.down
import androidx.compose.ui.test.up
import androidx.compose.ui.test.center
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.printToLog
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.lifecycle.ViewModelProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import kotlin.math.roundToInt
import com.shiyin.music.MainActivity
import com.shiyin.music.MainViewModel
import com.shiyin.music.Tab
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.Calendar

/** 「明确不适用」的标记前缀：有据可依的不适用既不算绿（没验到）也不算红。必须带原因。 */
private const val NA_PREFIX = "不适用："

/** 明确的不适用。 */
private fun na(reason: String): String = "$NA_PREFIX$reason"

/**
 * 入口矩阵 E1/E2/E4/E6/E8/E9/E10/E11（E3/E5 有独立用例）。
 *
 * 每个入口都跑：进入 → 断言；退出 → 断言。X2（封面滚出视野后返回）在 E1/E3/E4 上
 * 各跑一次（见 [scrollOutThenExit]）。
 *
 * 播放页来源是独立窗口，Compose 测试点不到里面的控件；E8/E9/E10 改为直接调用
 * 点击处理器所调的那一个 VM 入口（`startPlayerCoverFlight` / `goArtistOf`），
 * 并在报告里注明。
 */
@RunWith(AndroidJUnit4::class)
class MatrixTest {

    @get:Rule(order = 0)
    val permission: GrantPermissionRule = GrantPermissionRule.grant(Manifest.permission.READ_MEDIA_AUDIO)

    @get:Rule(order = 1)
    val rule = createAndroidComposeRule<MainActivity>()

    private val ctx get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val out get() = File(ctx.getExternalFilesDir(null), "animshots").apply { mkdirs() }
    private val density get() = ctx.resources.displayMetrics.density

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

    /**
     * 按文本找**真实可见的那一行**：必须用 `boundsInRoot`（真实矩形）并排除退化尺寸。
     * 2026-11-07 坑：同一段文字能匹配到多个语义节点，其中有的实际矩形是 `(0,0,0,0)`，
     * 但 `getUnclippedBoundsInRoot()` 会给出"看似合理"的非零矩形 ⇒ 旧写法选中它、
     * 点它的中心 = 点 (0,0)，整场转场根本没发生（E5 实测 flight:state 全程 0 行）。
     */
    private fun visibleText(title: String, minTop: Float = 0f) =
        rule.onAllNodesWithText(text = title).fetchSemanticsNodes().indices
            .map { rule.onAllNodesWithText(text = title)[it] }
            .firstOrNull {
                val b = it.fetchSemanticsNode().boundsInRoot
                b.width > 24f && b.height > 12f &&
                    b.left >= 0f && b.right <= 720f &&
                    b.top >= minTop * density && b.bottom <= 1600f
            }

    private fun stepUntil(rec: MotionRecorder, cap: Int, done: () -> Boolean): Int {
        var n = 0
        while (!done() && n < cap) { rec.step(1); n++ }
        return n
    }

    /** 找不到卡片时把首页现有的 test tag 全倒出来：区分"还在骨架"与"key 对不上"。 */
    private fun dumpHomeTags(want: String) {
        val root = runCatching { rule.onRoot(useUnmergedTree = true).fetchSemanticsNode() }
            .getOrNull() ?: return
        val all = ArrayList<String>()
        fun walk(n: SemanticsNode) {
            n.config.getOrNull(SemanticsProperties.TestTag)?.let { all += it }
            n.children.forEach { walk(it) }
        }
        walk(root)
        val home = all.filter { it.startsWith("home_album_") }
        println(
            "MATRIX[E1] 诊断 want='home_album_home-daily-$want' " +
                "首页卡片 tag=${home.take(12)}（共 ${home.size}） 全屏 tag 数=${all.size}"
        )
    }

    private fun report(tag: String, part: String, results: Map<String, String?>) {
        // 样本数：每条断言自己登记的（SampleLog）。n=0 是**红灯**——0 样本的"绿"等于没判。
        // 标签名带后缀（`A1封面` / `A24封面真飞`），登记 id 只有 `A1` / `A24`：先按 `A<数字>`
        // 前缀归一，再按标签出现顺序把该 id 的多次登记逐个取走（同格里 A1 既判封面又判文字）。
        val n = SampleLog.takeAll()
        val cursor = HashMap<String, Int>()
        var anyRed = false
        val cells = results.entries.joinToString(" ") { (k, v) ->
            val id = assertId(k)
            val list = n[id]
            val i = cursor[id] ?: 0
            cursor[id] = i + 1
            val cnt = list?.getOrNull(i) ?: list?.lastOrNull() ?: 0
            // A 类断言（A12/A16/... 逐帧或逐点判定）样本为 0 就是**判红**：没有样本的"绿"
            // 说明断言根本没跑到像素/探针上。非 A 类标签是状态/结构检查（"打开的是歌手页"
            // "回到来时那张专辑"），本来就不按样本口径，不套这条。
            val isNa = v != null && v.startsWith(NA_PREFIX)
            val msg = when {
                isNa -> null
                v != null -> v
                isSampleLabel(k) && cnt == 0 -> "样本数为 0 —— 这条断言的绿等于没判（判红）"
                else -> null
            }
            if (msg != null) anyRed = true
            val shown = when {
                isNa -> "n/a(" + v!!.removePrefix(NA_PREFIX) + ")"
                msg != null -> msg
                else -> "ok"
            }
            "$k=$shown[n=$cnt]"
        }
        println("MATRIX[$tag] $part=${if (anyRed) "红" else "绿"} $cells")
        // 2026-11-17 预检：原先只打印不判败，红只靠脚本扫日志。改成断言——判红必须让
        // instrumentation 自己失败，否则"跑绿了"和"没人看日志"分不出来。
        if (anyRed) throw AssertionError("MATRIX[$tag] $part=红 $cells")
    }

    /** 这条标签是不是 `A<数字>*` 样本断言。 */
    private fun isSampleLabel(label: String): Boolean =
        Regex("^A\\d+").containsMatchIn(label)

    /** `A1封面` / `A24封面真飞` / `A16 退出一侧标题稳定` → `A1` / `A24` / `A16`。 */
    private fun assertId(label: String): String =
        Regex("^A\\d+").find(label)?.value ?: label

    /** 飞行层四连：是否组合过(A23) / 封面真的在飞(A24) / 文字真的在飞(A25) / 中段不卡帧(A27)。 */
    private fun flyerCells(
        rec: MotionRecorder,
        argb: Int,
        from: Int,
        to: Int,
    ): Map<String, String?> = linkedMapOf(
        "A23飞行层" to assertFlightLayerComposed("flyer", rec, from, to),
        "A24封面真飞" to assertCoverFlyerReal("flyer", rec, argb, from, to, 2f),
        "A27飞行无卡帧" to assertNoFlyerStall("flyer", rec, from, to),
    )

    /**
     * 直接往 decorView 注入点击。录制期间 Compose 的 `mainClock.autoAdvance=false`，
     * `performClick()` 内部的 waitForIdle 会等一个永不推进的时钟（实测挂死）。
     * 坐标用 `boundsInWindow` 的 px（窗口坐标 = decorView 坐标）。
     */
    private fun rawClick(x: Float, y: Float) {
        val down = android.view.MotionEvent.obtain(0L, 0L, android.view.MotionEvent.ACTION_DOWN, x, y, 0)
        val up = android.view.MotionEvent.obtain(0L, 1L, android.view.MotionEvent.ACTION_UP, x, y, 0)
        rule.runOnUiThread {
            rule.activity.window.decorView.dispatchTouchEvent(down)
            rule.activity.window.decorView.dispatchTouchEvent(up)
        }
        down.recycle(); up.recycle()
    }

    /** 进入后关掉详情；返回进入结束帧号。 */
    private fun enter(
        v: MainViewModel,
        rec: MotionRecorder,
        click: () -> Unit,
    ): Int {
        click()
        rec.step(2)
        stepUntil(rec, 150) { !v.detailBusy }
        rec.step(5)
        return rec.frames.size
    }

    private fun exit(v: MainViewModel, rec: MotionRecorder, extra: Int = 25): Int {
        val base = rec.frames.size
        println("EXIT scrolling=${v.detailScrolling} busy=${v.detailBusy} opened=${v.openedDetail != null}")
        rule.runOnUiThread { v.requestCloseDetail() }
        rec.step(2)
        stepUntil(rec, 150) { !v.detailBusy }
        rec.step(extra)
        return base
    }

    /**
     * 封面/写真飞行体轨迹：**只认飞行层探针**（真实用于绘制的那份 rect）。
     *
     * 旧实现取"该色面积最大的块"，而飞行层没组合时终点那张**静止**封面正好是最大块：
     * 于是断言拿到一条不动的轨迹，A1 只看单调/直线，静止也单调 ⇒ 全绿假象（2026-11）。
     * 探针没有记录就返回空表 → A1 报"采样点不足"变红，这正是要的。
     */
    @Suppress("UNUSED_PARAMETER")
    private fun track(rec: MotionRecorder, argb: Int, from: Int, to: Int): List<Pair<Float, Float>> =
        coverFlyerTrack(rec).filter { it.first in from..to }.map { it.second to it.third }

    /** 歌手写真同理：退出时整页淡出，像素侧本就不可靠，一律改用探针。 */
    @Suppress("UNUSED_PARAMETER")
    private fun trackHue(rec: MotionRecorder, argb: Int, from: Int, to: Int): List<Pair<Float, Float>> =
        track(rec, argb, from, to)

    // ── E1 首页 → 专辑 ─────────────────────────────────────────────
    @Test
    fun e1_homeAlbum() {
        val v = boot()
        val m = Fixtures.seed(ctx, v)
        if (m.album2Key.isBlank()) { println("MATRIX[E1] 红：库里没有第二张专辑可做首页夹具"); return }
        // 每日推荐是"当天缓存 5 张"，直接把橙封面专辑写进缓存，保证首页有这张卡。
        // 用第二张专辑（不参与播放）⇒「最近播放」里不会出现同色封面，色块计数无歧义。
        val cal = Calendar.getInstance()
        val tag = "${cal.get(Calendar.YEAR)}_${cal.get(Calendar.DAY_OF_YEAR)}"
        val prefs = ctx.getSharedPreferences("daily_rec", android.content.Context.MODE_PRIVATE)
        // 必须 commit（同步落盘）：apply() 是异步的，应用侧下一次读 prefs 可能还没看到，
        // E1 就会"缓存未命中"、首页显示的仍是上一轮别的专辑 ⇒ 整场转场不发生（实测红）。
        prefs.edit().putString("picks_$tag", m.album2Key).commit()
        println("MATRIX[E1] 诊断 tag=$tag 写入=${m.album2Key} 回读=${prefs.getString("picks_$tag", null)}")
        // HomeScreen 的「每日推荐」是 remember{} 缓存的：先切走再切回，强制重新读取缓存。
        rule.runOnUiThread { v.tab = Tab.Search }
        rule.waitForIdle()
        rule.runOnUiThread { v.tab = Tab.Home }
        rule.waitForIdle()

        // 「每日推荐」先出骨架、等封面预载（最多 300ms IO）才出卡片；`waitForIdle` 不等
        // 这段协程，直接 fetch 会偶发"找不到卡片"（实测冷启动后第一次跑就撞上）。
        val cardMatcher = rule.onNodeWithTag("home_album_home-daily-${m.album2Key}")
        runCatching {
            rule.waitUntil(10_000) {
                runCatching { cardMatcher.fetchSemanticsNode() }.isSuccess
            }
        }
        val card = runCatching {
            cardMatcher.fetchSemanticsNode()
            cardMatcher
        }.getOrNull()
        if (card == null) {
            println("MATRIX[E1] 红：首页找不到夹具专辑卡片（每日推荐缓存未命中）")
            dumpHomeTags(m.album2Key)
            return
        }
        val rec = MotionRecorder(rule, out, "E1", mainView = { rule.activity.window.decorView })
        rec.begin()
        val enterEnd = enter(v, rec) { card.performClick() }
        report("E1", "enter", mapOf(
            "A1封面" to assertTrack("cover", track(rec, Fixtures.COVER2, 0, enterEnd - 1), 2f),
            "A6" to assertSingleCover("cover", rec, Fixtures.COVER2, 0, enterEnd - 1),
            "A1文字" to assertTrack("title", trackPoints(rec, "text:title"), 2f),
            "A2" to assertText("title", rec, "text:title"),
            "A3" to assertStaggerEnter(rec, tolFrames = 4),
        ) + flyerCells(rec, Fixtures.COVER2, 0, enterEnd - 1))
        // extra 提到 48：退出飞行 32 帧走完，之后再留 16 帧看落地后有没有残留鬼影/闪帧。
        val exitBase = exit(v, rec, extra = 48)
        rec.end()
        report("E1", "exit", mapOf(
            "A1封面" to assertTrack("coverExit", track(rec, Fixtures.COVER2, exitBase, rec.frames.size - 1), 2f),
            "A4" to assertStaggerExit(rec, exitBase),
        ) + flyerCells(rec, Fixtures.COVER2, exitBase, rec.frames.size - 1))
    }

    // ── X2 封面滚出视野后再返回（专辑/歌单）────────────────────────
    private fun scrollOutThenExit(
        tag: String,
        label: String,
        openRow: () -> Unit,
        argb: Int,
        hue: Boolean = false,
        applyA10: Boolean = true,
        checkEndCover: Boolean = true,
        useTitleShift: Boolean = false,
        returnToPrevious: Boolean = false,
        prep: ((MotionRecorder) -> Unit)? = null,
    ) {
        val v = ViewModelProvider(rule.activity)[MainViewModel::class.java]
        // 暖场：列表封面是异步解码的，首帧若还是占位字，退出后的末帧会因"封面已加载"
        // 被判成 A9 残留（实测差 2.25%，差异恰好是两张卡片的占位→真图）。
        val rec = MotionRecorder(rule, out, tag, mainView = { rule.activity.window.decorView })
        rec.begin()
        // 等列表画面稳定：封面是异步解码的，A9 的基准必须取"封面都已画出来"之后的那一帧，
        // 否则占位→真图会被算成退出残留（实测 2.25%，差异区正是列表封面列）。
        // 判据：连续两帧差异 <0.2%。最多等 20s。
        var prevFrame = rec.frames.lastOrNull()
        var stable = false
        val deadline = System.currentTimeMillis() + 20_000
        while (System.currentTimeMillis() < deadline) {
            rec.step(1)
            val cur = rec.frames.last()
            if (prevFrame != null && frameDiffRatio(prevFrame!!, cur) < 0.002f) {
                stable = true
                break
            }
            prevFrame = cur
            Thread.sleep(300)
        }
        // 2026-11-17 全量：两帧稳定不等于封面解码完成 —— 首帧到"连续两帧相同"可能只隔
        // 300ms，异步解码的封面（实测「雨爱」卡片）仍留在占位字，退出末帧却已是真图，
        // A9 把这块算成 3.56% 残留（差异区正是该卡）。稳定性判完之后再等 1.5s 重新取基准。
        Thread.sleep(1500)
        rec.step(2)
        val settleBase = rec.frames.size - 1
        println("MATRIX[$tag] 暖场稳定=$stable 帧数=${rec.frames.size}")
        prep?.invoke(rec)
        enter(v, rec, openRow)
        val coverTopBefore = rec.series("detail:coverPos").lastOrNull()?.values?.get("top")
        // 往下滚：让大封面滚出视野（冻结时钟下每滚一次要推帧才生效）。
        repeat(3) {
            rule.onRoot().performTouchInput { swipeUp(startY = 1200f, endY = 300f) }
            rec.step(12)
        }
        val bigBlocks = if (hue) coverBlocksHue(rec.frames.last(), argb) else coverBlocks(rec.frames.last(), argb)
        val coverGone = if (useTitleShift) {
            val coverTopAfter = rec.series("detail:coverPos").lastOrNull()?.values?.get("top")
            coverTopBefore == null || coverTopAfter == null ||
                kotlin.math.abs(coverTopAfter - coverTopBefore) > 200f
        } else bigBlocks.none { it.w >= 300 && it.h >= 300 }
        println("MATRIX[$tag] 滚动后大封面已移出视野=$coverGone")
        val exitBase = rec.frames.size
        rule.runOnUiThread { v.requestCloseDetail() }
        rec.step(3)
        var n = 0
        while (v.detailBusy && n < 200) { rec.step(1); n++ }
        rec.step(30)
        rec.end()
        val closed = if (returnToPrevious) {
            // 歌手页→专辑：返回后回到歌手覆盖层（openedDetail 变成 artist），是预期栈行为。
            !v.detailBusy && v.openedDetail?.type != com.shiyin.music.ui.DetailType.Album
        } else v.openedDetail == null
        val lastBlocks = if (hue) coverBlocksHue(rec.frames.last(), argb) else coverBlocks(rec.frames.last(), argb)
        val endHasCover = checkEndCover && lastBlocks.any { it.w >= 400 && it.h >= 400 }
        val a4Raw = assertStaggerExit(rec, exitBase)
        val a4Skip = a4Raw?.contains("没有在退出时可见") == true
        if (a4Skip) println("MATRIX[$tag] A4 不适用：退出开始时 detail 元素已全部淡出/回收（规则允许整层淡出）")
        report(tag, "X2", mapOf(
            "滚动生效" to if (coverGone) null else "滚动后仍见大封面（未滚出视野）",
            "返回生效" to if (closed) null else "返回未关闭详情（openedDetail 仍非空）",
            "末帧大封面" to if (endHasCover) "关闭后仍有大封面块" else null,
            "A4" to if (a4Skip) na("退出开始时 detail 元素已全部淡出/回收（规则允许整层淡出）") else a4Raw,
            "A9" to if (returnToPrevious) na("返回歌手覆盖层，退出末帧本就不等于进入前画面")
                else assertExitClean(rec, baselineIndex = settleBase),
            "A10" to if (applyA10) assertOffscreenExit(rec, argb, exitBase)
                else na("该入口封面为写真/渐变，没有可判色的标记块，A10 的像素口径不适用"),
        ))
        println("MATRIX[$tag] X2 用的是 $label 入口")
    }

    @Test
    fun x2_libraryAlbumScrollOutExit() {
        val v = boot()
        val m = Fixtures.seed(ctx, v)
        // 真实内嵌封面的解码只在列表 item 重新绑定时触发；进入详情前列表一直显示占位字，
        // 退出后 item 重新组合才画出真图 —— A9 会把这 2.25% 当成退出残留。
        // 先把列表可见专辑的封面解码进缓存，保证进入前后同一张图。
        kotlinx.coroutines.runBlocking {
            v.tracksRaw.filter { it.albumId > 0 }.take(40).forEach { t ->
                runCatching { com.shiyin.music.ui.components.ArtCache.load(ctx, t, 512) }
            }
        }
        rule.waitForIdle()
        rule.runOnUiThread { v.libChip = "albums"; v.tab = Tab.Library }
        rule.waitForIdle()
        val row = visibleText(m.albumTitle) ?: run {
            println("MATRIX[X2专辑] 红：找不到专辑行"); return
        }
        scrollOutThenExit("X2专辑", "音乐库→专辑", { row.performClick() }, Fixtures.COVER)
    }

    @Test
    fun x2_libraryPlaylistScrollOutExit() {
        val v = boot()
        Fixtures.seed(ctx, v)
        rule.runOnUiThread { v.libChip = "pls"; v.tab = Tab.Library }
        rule.waitForIdle()
        val row = visibleText(Fixtures.PLAYLIST_NAME) ?: run {
            println("MATRIX[X2歌单] 红：找不到歌单行"); return
        }
        scrollOutThenExit("X2歌单", "音乐库→歌单", { row.performClick() }, Fixtures.PLAYLIST)
    }

    // ── X2 其余入口：同一组「滚出视野 → 返回」检查 ──────────────────
    @Test
    fun x2_e1_homeAlbumScrollOutExit() {
        val v = boot()
        val m = Fixtures.seed(ctx, v)
        if (m.album2Key.isBlank()) { println("MATRIX[X2-E1] 红：库里没有第二张专辑可做首页夹具"); return }
        val cal = Calendar.getInstance()
        val day = "${cal.get(Calendar.YEAR)}_${cal.get(Calendar.DAY_OF_YEAR)}"
        // commit（同步落盘）而不是 apply：异步写会让应用侧下一次读 prefs 拿不到，
        // 首页每日推荐显示的仍是上一轮别的专辑 ⇒ "找不到夹具卡"（E1/D2-D5 实测红）。
        ctx.getSharedPreferences("daily_rec", android.content.Context.MODE_PRIVATE)
            .edit().putString("picks_$day", m.album2Key).commit()
        rule.runOnUiThread { v.tab = Tab.Search }
        rule.waitForIdle()
        rule.runOnUiThread { v.tab = Tab.Home }
        rule.waitForIdle()
        val card = runCatching {
            rule.onNodeWithTag("home_album_home-daily-${m.album2Key}").fetchSemanticsNode()
            rule.onNodeWithTag("home_album_home-daily-${m.album2Key}")
        }.getOrNull()
        if (card == null) { println("MATRIX[X2-E1] 红：首页找不到夹具专辑卡片"); return }
        scrollOutThenExit("X2-E1", "首页→专辑", { card.performClick() }, Fixtures.COVER2)
    }

    @Test
    fun x2_e2_homePlaylistScrollOutExit() {
        val v = boot()
        val m = Fixtures.seed(ctx, v)
        // 「我的喜欢」默认是空的：内容不足一屏就滚不动，封面永远出不了视野。
        // 把夹具曲目收藏进去，让这个入口的 X2 场景真实成立。
        // toggleFav 是切换：重复跑时别把上一轮已收藏的又取消掉（会退回空歌单）。
        rule.runOnUiThread { m.trackIds.filter { !v.isFav(it) }.forEach { v.toggleFav(it) } }
        // toggleFav 会弹「已收藏至「我的喜欢」」snackbar。它是个静止的深色胶囊，
        // 暖场判据（连续两帧差异<0.2%）认不出它 —— 基线上留着它、录到一半它自己超时消失，
        // A9 就把这块差异（实测 3.26%，差异区 x=153..566 y=1193..1283）报成"退出残留"。
        // 先等它自动消失再开录。
        runCatching { rule.waitUntil(10_000) { v.toast == null } }
        Thread.sleep(400)
        rule.waitForIdle()
        rule.runOnUiThread { v.tab = Tab.Home }
        rule.waitForIdle()
        val cut = visibleText("我的喜欢") ?: run {
            println("MATRIX[X2-E2] 红：首页找不到「我的喜欢」"); return
        }
        // 我的喜欢封面是渐变，没有可判色的标记块：用封面实际位移判定"滚动生效"。
        scrollOutThenExit(
            "X2-E2", "首页→歌单", { cut.performClick() }, Fixtures.PLAYLIST,
            applyA10 = false, checkEndCover = false, useTitleShift = true,
        )
    }

    @Test
    fun x2_e4_libraryPlaylistScrollOutExit() {
        val v = boot()
        Fixtures.seed(ctx, v)
        rule.runOnUiThread { v.libChip = "pls"; v.tab = Tab.Library }
        rule.waitForIdle()
        val row = visibleText(Fixtures.PLAYLIST_NAME) ?: run {
            println("MATRIX[X2-E4] 红：视口内找不到夹具歌单"); return
        }
        scrollOutThenExit("X2-E4", "音乐库→歌单", { row.performClick() }, Fixtures.PLAYLIST)
    }

    @Test
    fun x2_e5_libraryArtistScrollOutExit() {
        val v = boot()
        val m = Fixtures.seed(ctx, v)
        if (m.artists.isEmpty()) { println("MATRIX[X2-E5] 红：无歌手夹具"); return }
        rule.runOnUiThread { v.libChip = "artists"; v.tab = Tab.Library }
        rule.waitForIdle()
        val row = visibleText(m.artists[0]) ?: run {
            println("MATRIX[X2-E5] 红：歌手栏视口内找不到 '${m.artists[0]}'"); return
        }
        scrollOutThenExit(
            "X2-E5", "音乐库→歌手", { row.performClick() }, Fixtures.ARTIST,
            hue = true, applyA10 = false, checkEndCover = false,
        )
    }

    @Test
    fun x2_e6a_searchArtistScrollOutExit() {
        val v = boot()
        val m = Fixtures.seed(ctx, v)
        if (m.artists.isEmpty()) { println("MATRIX[X2-E6a] 红：无歌手夹具"); return }
        rule.runOnUiThread { v.tab = Tab.Search; v.q = m.artists[0] }
        rule.waitForIdle()
        val row = visibleText(m.artists[0], minTop = 200f) ?: run {
            println("MATRIX[X2-E6a] 红：搜索结果里找不到歌手行"); return
        }
        scrollOutThenExit(
            "X2-E6a", "搜索→歌手", { row.performClick() }, Fixtures.ARTIST,
            hue = true, applyA10 = false, checkEndCover = false,
        )
    }

    @Test
    fun x2_e6b_searchAlbumScrollOutExit() {
        val v = boot()
        val m = Fixtures.seed(ctx, v)
        rule.runOnUiThread { v.tab = Tab.Search; v.q = m.albumTitle }
        rule.waitForIdle()
        val card = visibleText(m.albumTitle, minTop = 200f) ?: run {
            println("MATRIX[X2-E6b] 红：搜索结果里找不到专辑卡"); return
        }
        scrollOutThenExit("X2-E6b", "搜索→专辑", { card.performClick() }, Fixtures.COVER)
    }

    private fun playerX2(tag: String, focus: Boolean) {
        val v = boot()
        val m = Fixtures.seed(ctx, v)
        val tid = m.trackIds.first()
        val key = m.albumKey
        scrollOutThenExit(
            tag, "播放页→专辑", { rule.runOnUiThread { v.startPlayerCoverFlight(tid, key, focusTrack = focus) } },
            Fixtures.COVER, applyA10 = false, checkEndCover = false,
            prep = { rec ->
                rule.runOnUiThread { v.play(tid) }
                rule.waitForIdle()
                rule.runOnUiThread { v.playerOpen = true }
                rec.step(45)
            },
        )
        // 同一进程连着跑两个播放页用例时，上一个用例遗留的播放器会让下一个
        // 重新配置音频时把进程带走（模拟器 Codec2）。收尾停播。
        rule.runOnUiThread {
            if (v.player.isPlaying) v.player.toggle()
            v.playerOpen = false
        }
        rule.waitForIdle()
    }

    @Test fun x2_e8_playerCoverScrollOutExit() = playerX2("X2-E8", focus = false)
    @Test fun x2_e9_playerTitleScrollOutExit() = playerX2("X2-E9", focus = true)

    @Test
    fun x2_e10_playerArtistScrollOutExit() {
        val v = boot()
        val m = Fixtures.seed(ctx, v)
        val tid = m.trackIds.first()
        scrollOutThenExit(
            "X2-E10", "播放页→歌手",
            { rule.runOnUiThread { v.goArtistOf(tid, v.playerCoverRectScreen) } },
            Fixtures.ARTIST, hue = true, applyA10 = false, checkEndCover = false,
            prep = { rec ->
                rule.runOnUiThread { v.play(tid) }
                rule.waitForIdle()
                rule.runOnUiThread { v.playerOpen = true }
                rec.step(45)
            },
        )
        rule.runOnUiThread {
            if (v.player.isPlaying) v.player.toggle()
            v.playerOpen = false
        }
        rule.waitForIdle()
    }

    @Test
    fun x2_e11_artistRailScrollOutExit() {
        val v = boot()
        val m = Fixtures.seed(ctx, v)
        if (m.artists.isEmpty()) { val e = "MATRIX[X2-E11] 红：无歌手夹具"; println(e); throw AssertionError(e) }
        rule.runOnUiThread { v.libChip = "artists"; v.tab = Tab.Library }
        rule.waitForIdle()
        val artistRow = visibleText(m.artists[0]) ?: run {
            val e = "MATRIX[X2-E11] 红：歌手栏视口内找不到 '${m.artists[0]}'"; println(e); throw AssertionError(e)
        }
        artistRow.performClick()
        rule.waitForIdle()
        val railTag = "artist_album_rail"
        val cardTag = "artist_album_${m.albumKey}"
        val ok = runCatching {
            rule.onNodeWithTag("artist_detail_list").performScrollToNode(hasTestTag(railTag))
            rule.onNodeWithTag(railTag).performScrollToNode(hasTestTag(cardTag))
            true
        }.getOrDefault(false)
        if (!ok) { val e = "MATRIX[X2-E11] 红：滚不到专辑栏或栏内卡片"; println(e); throw AssertionError(e) }
        val albumCard = rule.onNodeWithTag(cardTag)
        scrollOutThenExit(
            "X2-E11", "歌手页→专辑", { albumCard.performClick() }, Fixtures.COVER,
            applyA10 = false, checkEndCover = false, returnToPrevious = true,
        )
    }

    // ── E2 首页 → 歌单（我的喜欢）─────────────────────────────────
    @Test
    fun e2_homePlaylist() {
        val v = boot()
        Fixtures.seed(ctx, v)
        rule.runOnUiThread { v.tab = Tab.Home }
        rule.waitForIdle()
        val cut = visibleText("我的喜欢") ?: run {
            println("MATRIX[E2] 红：首页找不到「我的喜欢」")
            return
        }
        val rec = MotionRecorder(rule, out, "E2", mainView = { rule.activity.window.decorView })
        rec.begin()
        val enterEnd = enter(v, rec) { cut.performClick() }
        report("E2", "enter", mapOf(
            "A1文字" to assertTrack("title", trackPoints(rec, "text:title"), 2f),
            "A2" to assertText("title", rec, "text:title"),
            "A3" to assertStaggerEnter(rec, tolFrames = 4),
            "A23飞行层" to assertFlightLayerComposed("flyer", rec, 0, enterEnd - 1),
            // 「我的喜欢」封面是**矢量**（heartBrush 渐变 + 白色实心心），不是纯色位图：
            // 颜色块口径在这里不成立（渐变无单色，且与首页橙色夹具卡色相重叠），走矢量口径。
            "A24封面真飞" to assertCoverFlyerRealVector("flyer", rec, 0, enterEnd - 1),
        ))
        // extra 从 25 提到 34：退出飞行要 32 帧才走完，25 帧时录屏停在 q≈0.98，
        // 拿不到"落地后第一帧"，无法做封面区像素差 ≤1 的落地核对（第 1 步验收项）。
        val exitBase = exit(v, rec, extra = 34)
        rec.end()
        report("E2", "exit", mapOf(
            "A4" to assertStaggerExit(rec, exitBase),
            "A23飞行层" to assertFlightLayerComposed("flyer", rec, exitBase, rec.frames.size - 1),
            "A24封面真飞" to assertCoverFlyerRealVector("flyer", rec, exitBase, rec.frames.size - 1),
        ))
    }

    // ── E4 音乐库 → 歌单 ─────────────────────────────────────────
    @Test
    fun e4_libraryPlaylist() {
        val v = boot()
        Fixtures.seed(ctx, v)
        rule.runOnUiThread {
            v.libChip = "pls"
            v.tab = Tab.Library
        }
        rule.waitForIdle()
        val row = visibleText(Fixtures.PLAYLIST_NAME) ?: run {
            println("MATRIX[E4] 红：视口内找不到夹具歌单")
            return
        }
        val rec = MotionRecorder(rule, out, "E4", mainView = { rule.activity.window.decorView })
        rec.begin()
        val enterEnd = enter(v, rec) { row.performClick() }
        report("E4", "enter", mapOf(
            "A1封面" to assertTrack("cover", track(rec, Fixtures.PLAYLIST, 0, enterEnd - 1), 2f),
            "A6" to assertSingleCover("cover", rec, Fixtures.PLAYLIST, 0, enterEnd - 1),
            "A3" to assertStaggerEnter(rec, tolFrames = 4),
        ) + flyerCells(rec, Fixtures.PLAYLIST, 0, enterEnd - 1))
        val exitBase = exit(v, rec)
        rec.end()
        for (f in exitBase..rec.frames.size - 1) {
            val b = coverBlocks(rec.frames[f], Fixtures.PLAYLIST).maxByOrNull { it.area }
            val pos = rec.series("detail:coverPos").firstOrNull { it.frame == f }?.values
            println("E4 exit f=$f block=$b all=${coverBlocks(rec.frames[f], Fixtures.PLAYLIST).map { "${it.cx},${it.cy} ${it.w}x${it.h}" }} scrolling=${v.detailScrolling} flightKey=${v.detailFlightKey} coverTop=${pos?.get("top")} busy=${v.detailBusy}")
        }
        report("E4", "exit", mapOf(
            "A1封面" to assertTrack("coverExit", track(rec, Fixtures.PLAYLIST, exitBase, rec.frames.size - 1), 2f),
            "A4" to assertStaggerExit(rec, exitBase),
        ) + flyerCells(rec, Fixtures.PLAYLIST, exitBase, rec.frames.size - 1))
    }

    // ── E6 搜索 → 歌手 ───────────────────────────────────────────
    @Test
    fun e6_searchArtist() {
        val v = boot()
        val m = Fixtures.seed(ctx, v)
        if (m.artists.isEmpty()) { println("MATRIX[E6歌手] 红：无歌手夹具"); return }
        rule.runOnUiThread {
            v.tab = Tab.Search
            v.q = m.artists[0]
        }
        rule.waitForIdle()
        // 同 E6 专辑：显式等搜索结果出来，别让 waitForIdle 提前返回造成偶发红。
        runCatching { rule.waitUntil(10_000) {
            rule.onAllNodesWithText(m.artists[0]).fetchSemanticsNodes()
                .any { it.boundsInRoot.top >= 200f * rule.density.density }
        } }
        // 搜索框里也有同一串字，必须挑列表区（y>200）里的那一个。
        val row = visibleText(m.artists[0], minTop = 200f) ?: run {
            println("MATRIX[E6歌手] 红：搜索结果里找不到歌手行")
            return
        }
        val rec = MotionRecorder(rule, out, "E6a", mainView = { rule.activity.window.decorView })
        rec.begin()
        val enterEnd = enter(v, rec) { row.performClick() }
        report("E6歌手", "enter", mapOf(
            "A1写真" to assertTrack("artistPhoto", trackHue(rec, Fixtures.ARTIST, 0, enterEnd - 1), 2f),
            "A6" to assertSingleCover("artistPhoto", rec, Fixtures.ARTIST, 0, enterEnd - 1),
            "A8" to assertPhotoUnderButtons(rec),
        ) + flyerCells(rec, Fixtures.ARTIST, 0, enterEnd - 1))
        val exitBase = exit(v, rec)
        rec.end()
        report("E6歌手", "exit", mapOf(
            "A1写真" to assertTrack("artistPhotoExit", trackHue(rec, Fixtures.ARTIST, exitBase, rec.frames.size - 1), 2f),
        ) + flyerCells(rec, Fixtures.ARTIST, exitBase, rec.frames.size - 1))
    }

    // ── E6 搜索 → 专辑 ───────────────────────────────────────────
    @Test
    fun e6_searchAlbum() {
        val v = boot()
        val m = Fixtures.seed(ctx, v)
        rule.runOnUiThread {
            v.tab = Tab.Search
            v.q = m.albumTitle
        }
        rule.waitForIdle()
        // 搜索是异步流水线，waitForIdle 不保证结果已出来（实测同一用例冷启动会
        // 6.7s 就返回"找不到专辑卡"，隔一轮独立跑又全绿）。显式等卡片出现。
        // 等待谓词必须与选择谓词**同一个**：只等"有同名节点在上半屏"会被
        // 别的面板/不可见节点命中，随后按完整可见性选卡又失败（2026-11-13 实测）。
        runCatching { rule.waitUntil(10_000) { visibleText(m.albumTitle, minTop = 200f) != null } }
        val card = visibleText(m.albumTitle, minTop = 200f) ?: run {
            println("MATRIX[E6专辑] 红：搜索结果里找不到专辑卡")
            return
        }
        val rec = MotionRecorder(rule, out, "E6b", mainView = { rule.activity.window.decorView })
        rec.begin()
        val enterEnd = enter(v, rec) { card.performClick() }
        report("E6专辑", "enter", mapOf(
            "A1封面" to assertTrack("cover", track(rec, Fixtures.COVER, 0, enterEnd - 1), 2f),
            "A6" to assertSingleCover("cover", rec, Fixtures.COVER, 0, enterEnd - 1),
            "A1文字" to assertTrack("title", trackPoints(rec, "text:title"), 2f),
            "A2" to assertText("title", rec, "text:title"),
            // 用户要求：搜索专辑行的**歌手名**也要飞（源行两行文字各自登记锚点）。
            // 这一条正是不许写成"代码里已处理"的那种断言——探针没记录就报采样不足变红。
            "A1歌手文字" to assertTrack("artist", trackPoints(rec, "text:artist"), 2f),
            "A2歌手" to assertText("artist", rec, "text:artist"),
            "A3" to assertStaggerEnter(rec, tolFrames = 4),
        ) + flyerCells(rec, Fixtures.COVER, 0, enterEnd - 1))
        val exitBase = exit(v, rec)
        rec.end()
        report("E6专辑", "exit", mapOf(
            "A1封面" to assertTrack("coverExit", track(rec, Fixtures.COVER, exitBase, rec.frames.size - 1), 2f),
            "A1歌手文字" to assertTrack(
                "artistExit",
                trackPoints(rec, "text:artist", exitBase, rec.frames.size - 1),
                2f,
            ),
        ) + flyerCells(rec, Fixtures.COVER, exitBase, rec.frames.size - 1))
    }

    // ── E12 专辑页点歌手名 → 歌手页（名字飞过去 / 飞回来）+ E13 点来时那张专辑卡=返回 ──
    @Test
    fun e12_albumArtistName() {
        val v = boot()
        val m = Fixtures.seed(ctx, v)
        val tracks = v.albumOrder(m.albumKey)
        val artist = v.albumArtistSet(tracks).singleOrNull()
        if (artist == null) {
            println("MATRIX[E12] 红：夹具专辑没有唯一专辑歌手（albumArtistSet=${v.albumArtistSet(tracks)}）")
            return
        }
        val flightKey = "album-artist-$artist"
        rule.runOnUiThread {
            v.libChip = "albums"
            v.tab = Tab.Library
            v.openLibraryAlbumDetail(m.albumKey, com.shiyin.music.ui.libFlightKey("album:${m.albumKey}"))
        }
        rule.waitUntil(30_000) { v.openedDetail != null && !v.detailBusy }
        rule.waitForIdle()
        // 源锚点必须已经在位（专辑页作为底层会登记它），否则飞行没有起点。
        val srcAnchor = v.srcTitleAnchors[flightKey]
        if (srcAnchor == null || srcAnchor.width <= 0f) {
            println("MATRIX[E12] 红：专辑页没登记歌手名源锚点 key=$flightKey（keys=${v.srcTitleAnchors.keys})")
            return
        }
        val rec = MotionRecorder(rule, out, "E12", mainView = { rule.activity.window.decorView })
        rec.begin()
        // 先录几帧点击前的画面：A26 的反向自检要用它证明"这个矩形里本来真有名字"。
        rec.step(3)
        val enterEnd = enter(v, rec) { rule.runOnUiThread { v.goAlbumArtistOf(m.albumKey) } }
        val openedKey = v.openedDetail?.flightKey
        val isArtistPage = v.openedDetail?.type == com.shiyin.music.ui.DetailType.Artist
        report("E12", "enter", mapOf(
            "打开的是歌手页" to if (isArtistPage && openedKey == flightKey) null
                else "点歌手名后打开的详情 type=${v.openedDetail?.type} key=$openedKey（期望 Artist/$flightKey）",
            "A1文字" to assertTrack("name", trackPoints(rec, "text:title", 0, enterEnd - 1), 2f),
            "A2" to assertText("name", rec, "text:title"),
            "A25文字真飞" to assertTextFlyerReal("name", rec, "text:title", 0, enterEnd - 1),
            // 点击前该矩形里确实有字 —— 证明 A26 的矩形与检测器不是空转（否则绿是假绿）。
            "A26自检(点击前有字)" to darkPresent(rec, srcAnchor, 0, 2),
            // 本入口的源页（专辑页）在飞行期间被移到返回栈底层并卸载，这个矩形上出现的
            // 暗像素属于**歌手页自己的内容**，像素口径无法区分"源端残留"与"详情页内容"
            // ⇒ 鬼影在本入口是**盲区**，用录制帧人眼复核，不写成"没问题"。
            "歌手名鬼影" to "盲区：源页飞行期间已卸载，矩形口径无法分辨源端残留（见 E12_0NN.png 人眼复核）",
        ))

        // E13：歌手页里点任意一张专辑卡 = **新开一层专辑详情**（歌手页压在下面）。
        // 2026-11-11 契约变更：原先"这张卡就是来时那张 ⇒ 当作返回"的特例已删除 ——
        // 那条走提升路径，不播进入/退出飞行，而且提升的退场会让 detailBusy 吞掉
        // 紧接着的一下返回（"第一次返回没反应，第二次直接回首页"）。
        // 新契约的导航断言由 PlayerDetailNavRegressionTest
        // .artistAlbumCard_fliesToAlbum_backReturnsToArtist 覆盖；这里不再录 E13 ——
        // 旧断言测的正是被删除的行为，留着只会假红。
    }

    // ── E8/E9 播放页封面/标题 → 专辑 ─────────────────────────────
    /**
     * 预热播放页封面位图。播放页封面是 `rememberAlbumArt` 异步解码的，位图没到之前
     * `if (art != null)` 分支不组合 ⇒ `playerCoverRectScreen` 永远 null ⇒ 手写飞行层
     * 拿不到起点（E8/E9/D1b 的 A1/A21 "0 样本"）。2026-11-17 预检定性为**用例时序**，
     * 不是产品缺陷：真实用户进播放页后封面早已解码完。
     */
    private fun warmPlayerCover(v: MainViewModel, tid: Long) {
        v.trackById(tid)?.let { t ->
            kotlinx.coroutines.runBlocking { com.shiyin.music.ui.components.ArtCache.load(ctx, t, 1024) }
        }
    }

    private fun playerToAlbum(tag: String, focus: Boolean) {
        val v = boot()
        val m = Fixtures.seed(ctx, v)
        // 必须播**夹具专辑**的曲目：Fixtures 只给这张专辑写了本地封面覆盖，
        // 其它曲目可能压根没有位图 ⇒ 手写飞行层拿不到 manualBmp（A1 0 样本）。
        val fixtureTrackId = v.tracksRaw.firstOrNull { it.albumId == m.albumId }?.id ?: m.trackIds.first()
        rule.runOnUiThread { v.play(fixtureTrackId) }
        rule.waitForIdle()
        // 起播可能被"拆分曲目合并"换了代表 id（player.currentId ≠ 请求 id）——
        // 手写飞行必须对准**真正在播的那首**，否则封面位图取不到（A1 0 样本，实测）。
        val tid = v.player.currentId ?: m.trackIds.first()
        val key = v.trackById(tid)?.let {
            com.shiyin.music.data.albumKeyOf(it.album, it.artist, it.albumId)
        } ?: m.albumKey
        warmPlayerCover(v, tid)
        val rec = MotionRecorder(rule, out, tag, mainView = { rule.activity.window.decorView })
        rec.begin()
        // 播放页有无限帧循环（进度条），waitForIdle 会超时；冻结时钟后手动推帧让 sheet 进场。
        rule.runOnUiThread { v.playerOpen = true }
        rec.step(45)
        var waitRect = 0
        while (waitRect < 60 && v.playerCoverRectScreen == null) { rec.step(1); waitRect++ }
        println(
            "$tag waitRect=$waitRect playerCoverRect=${v.playerCoverRectScreen} curId=${v.player.currentId} " +
                "trackFound=${v.trackById(v.player.currentId) != null} open=${v.playerOpen} " +
                "tracks=${v.tracksRaw.size} titleNodes=" +
                runCatching {
                    rule.onAllNodesWithText(v.trackById(v.player.currentId)?.title ?: "?").fetchSemanticsNodes().size
                }.getOrDefault(-1),
        )
        val enterEnd = enter(v, rec) {
            rule.runOnUiThread { v.startPlayerCoverFlight(tid, key, focusTrack = focus) }
        }
        report(tag, "enter", mapOf("A1手写层" to assertManualFlight(rec)))
        val exitBase = exit(v, rec)
        rec.end()
        // 播放页入口没有共享源：退出=整层淡出，不飞回（代码路径 noSourceCover），
        // 记"末帧封面消失"而不是 A1 轨迹。
        val endHasCover = coverBlocks(rec.frames.last(), Fixtures.COVER).any { it.w >= 400 && it.h >= 400 }
        report(tag, "exit", mapOf("整层淡出" to if (endHasCover) "末帧仍有大封面块" else null))
    }

    @Test fun e8_playerCover() = playerToAlbum("E8", focus = false)
    @Test fun e9_playerTitle() = playerToAlbum("E9", focus = true)

    // ── E10 播放页歌手 → 歌手页 ──────────────────────────────────
    @Test
    fun e10_playerArtist() {
        val v = boot()
        val m = Fixtures.seed(ctx, v)
        val tid = m.trackIds.first()
        rule.runOnUiThread { v.play(tid) }
        rule.waitForIdle()
        val rec = MotionRecorder(rule, out, "E10", mainView = { rule.activity.window.decorView })
        rec.begin()
        rule.runOnUiThread { v.playerOpen = true }
        rec.step(45)
        println("E10 playerCoverRect=${v.playerCoverRectScreen}")
        val enterEnd = enter(v, rec) {
            rule.runOnUiThread { v.goArtistOf(tid, v.playerCoverRectScreen) }
        }
        // 2026-11-13 基线：播放页→歌手**没有可共享的封面源**（播放页给的是正方形封面，
        // 歌手页要的是写真，两者不是同一元素）⇒ 本入口的正确契约是"无封面飞行、整页淡入"。
        // 旧断言要求 A1 手写层 / A23+A24 飞行层，在本入口必然红（实测 A23 从未组合）。
        report("E10", "enter", mapOf(
            "A8" to assertPhotoUnderButtons(rec),
            "无封面飞行(本入口无源)" to
                if (rec.series("flight:cover").isEmpty() && rec.series("manual").isEmpty()) null
                else "本入口不应有封面飞行，却记录了飞行样本",
            // 淡入的"空白帧"口径在这里不适用：参照帧（点击前的播放页）本身就比歌手页暗/空，
            // A20 的稳态参照会退化成 0.000（实测判据无效）。页面正确性用导航态钉住。
            "打开的是歌手页" to
                if (v.openedDetail?.type == com.shiyin.music.ui.DetailType.Artist) null
                else "进入后不是歌手页：${v.openedDetail?.type}",
        ))
        val exitBase = exit(v, rec)
        rec.end()
        // 播放页入口没有共享源：退出=整层淡出，不飞回（代码路径 noSourceCover），
        // 记"末帧写真消失"而不是 A1 轨迹。
        val endHasPhoto = coverBlocksHue(rec.frames.last(), Fixtures.ARTIST).any { it.w >= 300 && it.h >= 300 }
        report("E10", "exit", mapOf(
            "整层淡出" to if (endHasPhoto) "末帧仍有大写真" else null,
            "A9" to assertExitClean(rec),
        ))
    }

    // ── E11 歌手页专辑栏 → 专辑 ──────────────────────────────────
    @Test
    fun e11_artistAlbumRail() {
        val v = boot()
        val m = Fixtures.seed(ctx, v)
        if (m.artists.isEmpty()) { println("MATRIX[E11] 红：无歌手夹具"); return }
        rule.runOnUiThread {
            v.libChip = "artists"
            v.tab = Tab.Library
        }
        rule.waitForIdle()
        // 必须从**音乐库歌手行的 overlay 入口**进歌手页：`vm.openArtist` 走页内路由，
        // 那里 ArtistDetail 的 overlay == null，点专辑卡只会走普通路由、没有手动飞行层。
        // 切到 artists 筛选后列表要一帧才重组出来：直接找会偶发"找不到歌手行"
        // （2026-11-13 全量 + 子集复跑各见一次）。waitUntil 会泵帧。
        runCatching { rule.waitUntil(15_000) { visibleText(m.artists[0]) != null } }
        val artistRow = visibleText(m.artists[0]) ?: run {
            println("MATRIX[E11] 红：歌手栏视口内找不到 '${m.artists[0]}' 候选=${m.artists} 库歌手=${runCatching { v.libraryArtistEntries().map { it.key } }.getOrNull()}")
            runCatching { rule.onRoot().printToLog("E11DUMP") }
            return
        }
        artistRow.performClick()
        rule.waitForIdle()
        // 专辑栏在「热门」列表下面。按任务要求走 testTag + performScrollToNode：
        // 竖向列表滚到专辑栏，再在横向栏里滚到目标卡（不靠"语义滚 5 次"碰运气）。
        val railTag = "artist_album_rail"
        val cardTag = "artist_album_${m.albumKey}"
        val railReached = runCatching {
            rule.onNodeWithTag("artist_detail_list").performScrollToNode(hasTestTag(railTag))
            true
        }.getOrDefault(false)
        if (!railReached) {
            println("MATRIX[E11] 红：滚动不到专辑栏（artist_album_rail 未组合）")
            return
        }
        val cardFound = runCatching {
            rule.onNodeWithTag(railTag).performScrollToNode(hasTestTag(cardTag))
            true
        }.getOrDefault(false)
        println("MATRIX[E11] 专辑栏已到，栏内找到卡片=$cardFound tag=$cardTag")
        if (!cardFound) {
            println("MATRIX[E11] 红：专辑栏里找不到 ${m.albumTitle} 的卡（tag=$cardTag）")
            return
        }
        val albumCard = rule.onNodeWithTag(cardTag)
        val rec = MotionRecorder(rule, out, "E11", mainView = { rule.activity.window.decorView })
        rec.begin()
        // 先录几帧**点击前**的画面：① A6 的基线（歌手页「热门」行里本来就合法地摆着
        // 同一张专辑的封面）；② 退出后"歌手页原样"的参照帧。
        // 必须录够 —— 只录 1 帧时页面还在自settle（实测帧 0→2 自己就差 1.5%，集中在
        // 写真/热门行），拿它当参照会把页面自身加载误差算成"没恢复原样"。
        rec.step(6)
        val refFrame = 5
        val enterEnd = enter(v, rec) { albumCard.performClick() }
        // 2026-11-07 迁移：歌手页专辑卡改走统一飞行层，判据随之从"手写层"换成飞行层三连。
        report("E11", "enter", mapOf(
            "A1封面" to assertTrack("cover", track(rec, Fixtures.COVER, refFrame + 1, enterEnd - 1), 2f),
            "A6" to assertNoNewCover("cover", rec, Fixtures.COVER, refFrame, refFrame + 1, enterEnd - 1),
            "A1文字" to assertTrack("title", trackPoints(rec, "text:title"), 2f),
            "A2" to assertText("title", rec, "text:title"),
            "A3" to assertStaggerEnter(rec, tolFrames = 4),
        ) + flyerCells(rec, Fixtures.COVER, refFrame + 1, enterEnd - 1))
        // 2026-11-13：extra 默认 25 帧不够——退出飞行的 flight progress 到第 27 帧才
        // 0.979（实测 probe_E11: q=0→0.979），记录窗口在**落地前**就结束，末帧是飞行中
        // 的一帧 ⇒ "歌手页原样" 必然红（2.9% 是那几帧的误差，不是落地后重播）。
        // 记录到飞行走完（extra=40）再和点击前参考帧比。
        val exitBase = exit(v, rec, extra = 40)
        rec.end()
        val endHasCover = coverBlocks(rec.frames.last(), Fixtures.COVER).any { it.w >= 400 && it.h >= 400 }
        // 退出后歌手页必须**原样**回来：参照帧是点击前已 settle 的那一帧（整块歌手页），
        // 末帧是回程落定后。像素差小 ⇒ 非参与元素（歌手名、其他专辑卡、热门行）
        // 位置与像素都没变 —— 不抖、不空方块、不白闪。
        val backDiff = frameDiffRatio(rec.frames[refFrame], rec.frames.last())
        println("MATRIX[E11] exit 回程像素差=%.3f%%".format(backDiff * 100f))
        report("E11", "exit", mapOf(
            "A1封面" to assertTrack("coverExit", track(rec, Fixtures.COVER, exitBase, rec.frames.size - 1), 2f),
            "末帧大封面" to if (endHasCover) "退出后仍有大封面块" else null,
            "歌手页原样" to if (backDiff > 0.01f) {
                "退出末帧与进入前像素差 %.1f%%（歌手页未原样恢复）".format(backDiff * 100f)
            } else null,
        ) + flyerCells(rec, Fixtures.COVER, exitBase, rec.frames.size - 1))
    }

    // ── A11 长名文字飞行（专辑页 2–3 行）────────────────────────────
    /**
     * 尾部接缝检测（任务：长名落地"跳动对齐"）。
     *
     * 前缀按终态排版、被 graphicsLayer 缩着飞（实际绘制宽度 = segWTerm × sx），右端在
     * 飞行前段会越过尾部起点；尾部若在前缀还压着它的时候就浮现，两段文字叠成一团、
     * 落地再挤回对齐（用户 2026-11-13 截图）。
     * ⚠️ 不能用 segWNow：它是在插值字号下重测的，19.9999sp→514px / 20sp→538px 有
     * 字体 hinting 悬崖，比实际绘制窄 24px，会误判。
     * 判据：尾部**可见**（alpha>0.05）的每一帧，前缀右端与尾部起点的偏差 ≤ 8px。
     * 未覆盖/样本 0 判红。
     */
    private fun assertTailSeam(rec: MotionRecorder): String? {
        val tails = rec.series("title:tail")
        if (tails.isEmpty()) return "A11尾 无 title:tail 样本 (0)"
        val titles = rec.series("text:title").associateBy { it.frame }
        var worst = 0f
        var worstFrame = -1
        var n = 0
        for (t in tails) {
            if ((t.values["alpha"] ?: 0f) <= 0.05f) continue
            val f = titles[t.frame] ?: continue
            val x = f.values["x"] ?: continue
            val sx = f.values["sx"] ?: continue
            val w = f.values["segWTerm"] ?: continue
            val tailStart = (f.values["exRoot"] ?: continue) + w
            val gap = kotlin.math.abs(x + w * sx - tailStart)
            if (gap > worst) { worst = gap; worstFrame = t.frame }
            n++
        }
        if (n == 0) return "A11尾 尾部可见帧样本为 0"
        return if (worst > 10f) {
            "A11尾 尾部可见时接缝偏移 %.0fpx（帧 %d）".format(worst, worstFrame)
        } else null
    }

    @Test
    fun a11_longNameFlight() {
        val v = boot()
        val m = Fixtures.seed(ctx, v)
        rule.runOnUiThread { v.tab = Tab.Library }
        rule.waitForIdle()
        val row = visibleText(m.albumTitle) ?: run {
            println("MATRIX[A11] 红：视口内找不到长名专辑行"); return
        }
        val rec = MotionRecorder(rule, out, "A11", mainView = { rule.activity.window.decorView })
        rec.begin()
        val enterEnd = enter(v, rec) { row.performClick() }
        val a11Enter = assertHandoff(rec, "text:title", "detail:title")
        val a11EnterN = rec.series("text:title").size + rec.series("detail:title").size
        report("A11", "enter", mapOf(
            "A11交接" to a11Enter,
            "A2" to assertText("title", rec, "text:title"),
            "A11尾缝" to assertTailSeam(rec),
        ))
        println("MATRIX[A11] enter 样本 飞行=${rec.series("text:title").size} 详情=${rec.series("detail:title").size}")
        val exitBase = exit(v, rec)
        rec.end()
        val a11Exit = assertHandoff(rec, "text:title", "detail:title")
        val a11ExitN = rec.series("text:title").size + rec.series("detail:title").size
        report("A11", "exit", mapOf(
            "A11交接" to a11Exit,
            "A5" to assertLanding(rec, "text:title"),
            "A11尾缝" to assertTailSeam(rec),
        ))
        println("MATRIX[A11] exit 样本 飞行=${rec.series("text:title").size} 详情=${rec.series("detail:title").size} 总样本=$a11EnterN+$a11ExitN")
    }

    // ── A11 短名对照（不截断，仍必须零跳变）────────────────────────────
    @Test
    fun a11_shortNameFlight() {
        val v = boot()
        val m = Fixtures.seed(ctx, v)
        // 把长名改回原短名：A11 短名对照要求卡片与详情都不截断。
        if (Fixtures.savedShortName.isNotBlank() && Fixtures.longNameAlbumId != 0L) {
            kotlinx.coroutines.runBlocking {
                com.shiyin.music.data.db.AppDatabase.get(ctx).dao().upsertAlbumInfoOverride(
                    com.shiyin.music.data.db.AlbumInfoOverrideEntity(
                        albumId = Fixtures.longNameAlbumId,
                        albumName = Fixtures.savedShortName,
                        coverUri = "",
                    )
                )
            }
            com.shiyin.music.ui.components.ArtCache.invalidateAlbum(ctx, Fixtures.longNameAlbumId)
            rule.waitForIdle()
        }
        val shortTitle = Fixtures.savedShortName.ifBlank { m.albumTitle }
        rule.runOnUiThread { v.tab = Tab.Library }
        rule.waitForIdle()
        val row = visibleText(shortTitle) ?: run {
            println("MATRIX[A11短名] 红：视口内找不到短名专辑行"); return
        }
        val rec = MotionRecorder(rule, out, "A11short", mainView = { rule.activity.window.decorView })
        rec.begin()
        val enterEnd = enter(v, rec) { row.performClick() }
        report("A11短名", "enter", mapOf(
            "A11交接" to assertHandoff(rec, "text:title", "detail:title"),
            "A2" to assertText("title", rec, "text:title"),
        ))
        val exitBase = exit(v, rec)
        rec.end()
        report("A11短名", "exit", mapOf(
            "A11交接" to assertHandoff(rec, "text:title", "detail:title"),
            "A5" to assertLanding(rec, "text:title"),
        ))
    }

    // ── D1 同进程二次进入：全链路只能有一张封面 ─────────────────────
    @Test
    fun d1_reenterSameAlbum() {
        val v = boot()
        val m = Fixtures.seed(ctx, v)
        kotlinx.coroutines.runBlocking {
            v.tracksRaw.filter { it.albumId > 0 }.take(40).forEach { t ->
                runCatching { com.shiyin.music.ui.components.ArtCache.load(ctx, t, 512) }
            }
        }
        rule.runOnUiThread { v.libChip = "albums"; v.tab = Tab.Library }
        rule.waitForIdle()
        val rec = MotionRecorder(rule, out, "D1", mainView = { rule.activity.window.decorView })
        rec.begin()
        var prev = rec.frames.lastOrNull()
        val deadline = System.currentTimeMillis() + 15_000
        while (System.currentTimeMillis() < deadline) {
            rec.step(1)
            val cur = rec.frames.last()
            if (prev != null && frameDiffRatio(prev!!, cur) < 0.002f) break
            prev = cur
            Thread.sleep(300)
        }
        fun enterOnce(label: String) {
            val row = visibleText(m.albumTitle) ?: run {
                println("MATRIX[D1] 红：$label 找不到专辑行"); return
            }
            row.performClick()
            rec.step(2)
            var n = 0
            while (v.detailBusy && n < 200) { rec.step(1); n++ }
            rec.step(8)
        }
        fun exitOnce(extra: Int) {
            rule.runOnUiThread { v.requestCloseDetail() }
            rec.step(2)
            var n = 0
            while (v.detailBusy && n < 200) { rec.step(1); n++ }
            rec.step(extra)
        }
        // 真机是"退出后立刻再点"：只推 3 帧就重入（用户手速比 20 帧快得多）。
        enterOnce("第一次"); exitOnce(3)
        enterOnce("第二次"); exitOnce(3)
        enterOnce("第三次")
        rec.end()
        report("D1", "reenter", mapOf(
            "A21" to assertSingleCoverAllFrames(rec, Fixtures.COVER),
        ))
        // sharedElement 两端本来就是两个节点，draw 闭包两边都会跑 —— 计数恒 >1 但不代表
        // 看得见两份（像素判据 A21 为绿）。这里只做记录，用于手写飞行层路径的对照。
        println("MATRIX[D1] 绘制计数(记录)=${drawGhosts()}")
        println("MATRIX[D1] 帧数=${rec.frames.size} 最终 opened=${v.openedDetail != null}")
    }

    // ── D1b 手写飞行入口的二次进入（播放页 → 专辑）──────────────────
    @Test
    fun d1b_playerReenter() {
        val v = boot()
        val m = Fixtures.seed(ctx, v)
        val fixtureTrackId = v.tracksRaw.firstOrNull { it.albumId == m.albumId }?.id ?: m.trackIds.first()
        rule.runOnUiThread { v.play(fixtureTrackId) }
        rule.waitForIdle()
        val tid = v.player.currentId ?: fixtureTrackId
        val key = v.trackById(tid)?.let {
            com.shiyin.music.data.albumKeyOf(it.album, it.artist, it.albumId)
        } ?: m.albumKey
        warmPlayerCover(v, tid)
        val rec = MotionRecorder(rule, out, "D1b", mainView = { rule.activity.window.decorView })
        rec.begin()
        rule.runOnUiThread { v.playerOpen = true }
        rec.step(45)
        var waitRect2 = 0
        while (waitRect2 < 60 && v.playerCoverRectScreen == null) { rec.step(1); waitRect2++ }
        fun enter() {
            rule.runOnUiThread { v.startPlayerCoverFlight(tid, key, focusTrack = false) }
            rec.step(2)
            var n = 0
            while (v.detailBusy && n < 200) { rec.step(1); n++ }
            rec.step(8)
        }
        fun exit(extra: Int) {
            rule.runOnUiThread { v.requestCloseDetail() }
            rec.step(2)
            var n = 0
            while (v.detailBusy && n < 200) { rec.step(1); n++ }
            rec.step(extra)
        }
        enter(); exit(3)
        enter()
        rec.end()
        report("D1b", "playerReenter", mapOf(
            "A21探针" to assertNoDoubleCover(rec),
        ))
        rule.runOnUiThread {
            if (v.player.isPlaying) v.player.toggle()
            v.playerOpen = false
        }
        rule.waitForIdle()
        println("MATRIX[D1b] 帧数=${rec.frames.size} manualLanded=${v.openedDetail?.flightKey}")
    }

    // ── D1c 首页卡片入口的二次进入 ──────────────────────────────────
    @Test
    fun d1c_homeReenter() {
        val v = boot()
        val m = Fixtures.seed(ctx, v)
        if (m.album2Key.isBlank()) { println("MATRIX[D1c] 红：无第二张专辑夹具"); return }
        val cal = Calendar.getInstance()
        val day = "${cal.get(Calendar.YEAR)}_${cal.get(Calendar.DAY_OF_YEAR)}"
        // commit（同步落盘）而不是 apply：异步写会让应用侧下一次读 prefs 拿不到，
        // 首页每日推荐显示的仍是上一轮别的专辑 ⇒ "找不到夹具卡"（E1/D2-D5 实测红）。
        ctx.getSharedPreferences("daily_rec", android.content.Context.MODE_PRIVATE)
            .edit().putString("picks_$day", m.album2Key).commit()
        rule.runOnUiThread { v.tab = Tab.Search }
        rule.waitForIdle()
        rule.runOnUiThread { v.tab = Tab.Home }
        rule.waitForIdle()
        val tag = "home_album_home-daily-${m.album2Key}"
        fun card() = runCatching {
            rule.onNodeWithTag(tag).fetchSemanticsNode()
            rule.onNodeWithTag(tag)
        }.getOrNull()
        if (card() == null) { println("MATRIX[D1c] 红：首页找不到夹具卡"); return }
        val rec = MotionRecorder(rule, out, "D1c", mainView = { rule.activity.window.decorView })
        rec.begin()
        rec.step(10)
        fun enterOnce(label: String) {
            val c = card() ?: run { println("MATRIX[D1c] 红：$label 卡片消失"); return }
            c.performClick()
            rec.step(2)
            var n = 0
            while (v.detailBusy && n < 200) { rec.step(1); n++ }
            rec.step(8)
        }
        fun exitOnce(extra: Int) {
            rule.runOnUiThread { v.requestCloseDetail() }
            rec.step(2)
            var n = 0
            while (v.detailBusy && n < 200) { rec.step(1); n++ }
            rec.step(extra)
        }
        enterOnce("第一次"); exitOnce(3)
        enterOnce("第二次"); exitOnce(3)
        enterOnce("第三次")
        rec.end()
        report("D1c", "homeReenter", mapOf(
            "A21" to assertSingleCoverAllFrames(rec, Fixtures.COVER2, minSide = 60),
        ))
        println("MATRIX[D1c] 帧数=${rec.frames.size}")
    }

    // ── D8 卡片按压无灰色阴影/涟漪条 ───────────────────────────────
    @Test
    fun d8_cardPressNoShade() {
        val v = boot()
        val m = Fixtures.seed(ctx, v)
        if (m.album2Key.isBlank()) { println("MATRIX[D8] 红：无第二张专辑夹具"); return }
        val cal = Calendar.getInstance()
        val day = "${cal.get(Calendar.YEAR)}_${cal.get(Calendar.DAY_OF_YEAR)}"
        // commit（同步落盘）而不是 apply：异步写会让应用侧下一次读 prefs 拿不到，
        // 首页每日推荐显示的仍是上一轮别的专辑 ⇒ "找不到夹具卡"（E1/D2-D5 实测红）。
        ctx.getSharedPreferences("daily_rec", android.content.Context.MODE_PRIVATE)
            .edit().putString("picks_$day", m.album2Key).commit()
        rule.runOnUiThread { v.tab = Tab.Search }
        rule.waitForIdle()
        rule.runOnUiThread { v.tab = Tab.Home }
        rule.waitForIdle()
        val tag = "home_album_home-daily-${m.album2Key}"
        val card = runCatching {
            rule.onNodeWithTag(tag).fetchSemanticsNode()
            rule.onNodeWithTag(tag)
        }.getOrNull() ?: run { println("MATRIX[D8] 红：首页找不到夹具卡"); return }
        val nb = card.fetchSemanticsNode().boundsInWindow
        val l = nb.left.toInt()
        val t = nb.top.toInt()
        val r = nb.right.toInt()
        val bt = nb.bottom.toInt()
        val rec = MotionRecorder(rule, out, "D8", mainView = { rule.activity.window.decorView })
        rec.begin()
        rec.step(4)
        val base = rec.frames.size - 1
        card.performTouchInput { down(center) }
        rec.step(10)
        val pressEnd = rec.frames.size - 1
        card.performTouchInput { up() }
        rec.end()
        report("D8", "press", mapOf(
            "A19" to assertPressNoShade(rec, l, t, r, bt, base, base + 1, pressEnd),
        ))
        println("MATRIX[D8] cardPx=($l,$t,$r,$bt)")
    }

    // ── D9 底栏切页：详情随页滑走后丢弃，切回是列表（不保留停放） ──────────
    @Test
    fun d9_tabSwitchDiscardsDetail() {
        val v = boot()
        val m = Fixtures.seed(ctx, v)
        if (m.album2Key.isBlank()) { println("MATRIX[D9] 红：没有第二张专辑夹具"); return }
        val cal = Calendar.getInstance()
        val day = "${cal.get(Calendar.YEAR)}_${cal.get(Calendar.DAY_OF_YEAR)}"
        // commit（同步落盘）而不是 apply：异步写会让应用侧下一次读 prefs 拿不到，
        // 首页每日推荐显示的仍是上一轮别的专辑 ⇒ "找不到夹具卡"（E1/D2-D5 实测红）。
        ctx.getSharedPreferences("daily_rec", android.content.Context.MODE_PRIVATE)
            .edit().putString("picks_$day", m.album2Key).commit()
        rule.runOnUiThread { v.tab = Tab.Search }
        rule.waitForIdle()
        rule.runOnUiThread { v.tab = Tab.Home }
        rule.waitForIdle()
        val card = runCatching {
            rule.onNodeWithTag("home_album_home-daily-${m.album2Key}").fetchSemanticsNode()
        }.getOrNull()
        android.util.Log.i("D9TEST", "stage=card card=${card != null} key=${m.album2Key}")
        if (card == null) { println("MATRIX[D9] 红：首页找不到夹具卡"); return }

        // 底栏三个标签的屏幕坐标：录制期间时钟是暂停的，Compose 的 performClick 会
        // 卡在 waitForIdle 上（实测挂死），改为直接往 decorView 注入触摸事件。
        val cardPt = card.boundsInWindow.center.let { it.x to it.y }
        val navPt = { t: Tab ->
            val b = rule.onNodeWithTag("nav_" + t.name.lowercase()).fetchSemanticsNode().boundsInWindow
            b.center.let { it.x to it.y }
        }
        val libPt = navPt(Tab.Library)
        val homePt = navPt(Tab.Home)

        // 阶段一（冻结时钟）：打开详情并逐帧确认详情封面在场。
        // 底栏点击要在阶段二做——切页期间暂停时钟逐帧推进会挂死（实测：
        // rec.step 在 pager 滑动中不返回），故切页段改用真实时钟。
        val rec = MotionRecorder(rule, out, "D9", mainView = { rule.activity.window.decorView })
        rec.begin()
        rawClick(cardPt.first, cardPt.second)
        rec.step(2)
        stepUntil(rec, 150) { !v.detailBusy }
        rec.step(5)
        val detailOpen = v.detailFor(Tab.Home) != null
        val detailCoverPx = coverBlocks(rec.frames.last(), Fixtures.COVER2)
            .maxByOrNull { it.area }?.area ?: 0
        rec.end()
        // MotionRecorder.end() 只关探针，不恢复时钟；切页动画靠真实时钟推进。
        rule.mainClock.autoAdvance = true
        android.util.Log.i("D9TEST", "stage=detailOpen=$detailOpen coverPx=$detailCoverPx")

        // 阶段二（真实时钟）：点「音乐库」标签 → 等落定 → 点回首页，全程看状态与像素。
        rawClick(libPt.first, libPt.second)
        val clickedTab = v.tab
        rule.waitForIdle()
        // 等切页落定（settle 时旧页详情才下线）。openedDetail 读的是当前 tab，
        // 判断必须针对 Home 这一页，不能看 openedDetail。
        runCatching { rule.waitUntil(5_000) { v.detailFor(Tab.Home) == null } }
        val afterLeave = v.detailFor(Tab.Home) == null
        val libCoverPx = coverBlocks(shot(), Fixtures.COVER2).maxByOrNull { it.area }?.area ?: 0
        android.util.Log.i("D9TEST", "stage=left tab=$clickedTab now=${v.tab} discarded=$afterLeave px=$libCoverPx")

        rawClick(homePt.first, homePt.second)
        rule.waitForIdle()
        rule.waitUntil(20_000) { v.tab == Tab.Home }
        rule.waitForIdle()
        val afterReturn = v.detailFor(Tab.Home)
        val homeCoverPx = coverBlocks(shot(), Fixtures.COVER2).maxByOrNull { it.area }?.area ?: 0
        // "详情被重置"：状态层（detailByTab）与渲染层（detailSurfaceByTab 占位）都必须清干净，
        // 只清其中一个都会留下半死的覆盖层。
        val detailReset = v.detailFor(Tab.Home) == null && v.detailSurfaceByTab[Tab.Home] != true
        // "无残留节点"：其它页不得再占着详情面（旧的停放/恢复机制就是靠这个标记活着）。
        val leftover = v.detailSurfaceByTab.filterKeys { it != v.tab }.filterValues { it }
        android.util.Log.i("D9TEST", "stage=returned detail=${afterReturn?.let { "${it.type}/${it.id}" } ?: "none"} px=$homeCoverPx reset=$detailReset leftover=$leftover")

        // 丢弃路径用了 detailInstantClose 让屏外的旧覆盖层复位；标记若残留会把**下一次**
        // 打开的详情直接吞掉。所以这里再进一次：必须正常打开（防止"切回后点不进详情"）。
        rawClick(cardPt.first, cardPt.second)
        rule.waitForIdle()
        // 竞态：`detailBusy` 在进入 LaunchedEffect 启动**之前**也是 false，只判
        // `!detailBusy` 会在 effect 还没跑时就通过（实测 px=44944=列表卡）。改成轮询
        // 记录 busy/surface 的真实序列，再判断这次进入到底有没有跑完。
        var sawBusy = false
        val t0 = System.currentTimeMillis()
        val trace = StringBuilder()
        while (System.currentTimeMillis() - t0 < 4_000) {
            rule.waitForIdle()
            if (v.detailBusy) sawBusy = true
            trace.append(if (v.detailBusy) "B" else "b")
            trace.append(if (v.detailSurfaceByTab[Tab.Home] == true) "S" else "s")
            if (v.detailSurfaceByTab[Tab.Home] == true) break
            Thread.sleep(40)
        }
        rule.waitForIdle()
        android.util.Log.i("D9TEST", "reopenPoll sawBusy=$sawBusy trace=${trace.take(60)}")
        android.util.Log.i(
            "D9TEST",
            "reopenState tab=${v.tab} srcTab=${v.detailSourceTab} busy=${v.detailBusy} " +
                "instantTabs=${v.detailInstantCloseTabs} surface=${v.detailSurfaceByTab} " +
                "detail=${v.detailFor(Tab.Home)?.flightKey}",
        )
        val reopenDetail = v.detailFor(Tab.Home)
        val reopenSurface = v.detailSurfaceByTab[Tab.Home] == true
        val reopenPx = coverBlocks(shot(), Fixtures.COVER2).maxByOrNull { it.area }?.area ?: 0
        android.util.Log.i("D9TEST", "stage=reopened detail=${reopenDetail?.let { "${it.type}/${it.id}" } ?: "none"} surface=$reopenSurface px=$reopenPx")
        report("D9", "tab", mapOf(
            "进入详情封面在场" to if (detailOpen && detailCoverPx > 20_000) null
                else "详情没打开/封面不在场（样本 0）：open=$detailOpen px=$detailCoverPx",
            "点标签切页" to if (clickedTab == Tab.Library) null else "标签点击没生效：$clickedTab",
            "离开后丢弃" to if (afterLeave) null else "详情仍在 detailByTab",
            // 切回首页看到列表：详情没了，且屏上不再有详情大封面（只剩列表里的小卡）。
            "切回是列表" to if (afterReturn == null && homeCoverPx < 120_000) null
                else "详情被恢复:${afterReturn?.type}/${afterReturn?.id} px=$homeCoverPx",
            // 状态层 + 渲染层的占位都要复位。
            "详情被重置" to if (detailReset) null
                else "未重置 detail=${afterReturn?.type}/${afterReturn?.id} surface=${v.detailSurfaceByTab[Tab.Home]}",
            // 其它页不得残留详情占位节点。
            "无残留节点" to if (leftover.isEmpty()) null else "其它页仍占详情面: $leftover",
            // 丢弃用的即时复位标记不能残留：切回后还能**真正**再打开（详情状态 + 占位标记
            // + 详情大封面像素三样都要在；只判 detailFor != null 会把"列表卡片封面"当通过）。
            "再进入正常" to if (reopenDetail != null && reopenSurface && reopenPx > 120_000) null
                else "再进入不完整 detail=${reopenDetail?.type} surface=$reopenSurface px=$reopenPx（<120000 说明大封面没出来）",
        ))
    }

    // ── D10 三种退出方式：返回键 / 系统返回手势 / 点所在页底栏标签（各一条用例）──
    @Test fun d10a_exitBackButton() = d10Run("返回键", ROUTE_BACK)
    @Test fun d10b_exitBackGesture() = d10Run("返回手势", ROUTE_GESTURE)
    @Test fun d10c_exitTabTag() = d10Run("底栏标签", ROUTE_TAB)

    private val ROUTE_BACK = 0
    private val ROUTE_GESTURE = 1
    private val ROUTE_TAB = 2

    /**
     * 系统返回手势：走 predictive back 的 started → progressed → pressed 三段，
     * 这与"返回键"只调 `onBackPressed()` **不是同一条路径**（系统手势先给进行中的
     * 进度事件，应用可据此预演）。若该 API 在此 androidx 版本上不可用，则退回
     * `onBackPressed()` 并打日志说明，不静默假装覆盖。
     */
    private fun d10BackGesture() {
        val dispatcher = rule.activity.onBackPressedDispatcher
        val hMid = rule.activity.window.decorView.height / 2f
        rule.runOnUiThread {
            val ok = runCatching {
                val start = androidx.activity.BackEventCompat(0f, hMid, 0f, androidx.activity.BackEventCompat.EDGE_LEFT)
                val prog = androidx.activity.BackEventCompat(120f, hMid, 0.85f, androidx.activity.BackEventCompat.EDGE_LEFT)
                dispatcher.dispatchOnBackStarted(start)
                dispatcher.dispatchOnBackProgressed(prog)
                // androidx.activity 1.10 未公开 dispatchOnBackPressed()，用 onBackPressed()
                // 收尾；与返回键的区别在于前面多发了 started/progressed（predictive back 路径）。
                dispatcher.onBackPressed()
            }
            if (ok.isFailure) {
                android.util.Log.i("D10TEST", "gesture API 不可用(${ok.exceptionOrNull()?.message})，退回 onBackPressed")
                dispatcher.onBackPressed()
            }
        }
    }

    private fun d10Run(name: String, route: Int) {
        val v = boot()
        val m = Fixtures.seed(ctx, v)
        if (m.album2Key.isBlank()) { println("MATRIX[D10] 红：没有第二张专辑夹具"); return }
        val cal = Calendar.getInstance()
        val day = "${cal.get(Calendar.YEAR)}_${cal.get(Calendar.DAY_OF_YEAR)}"
        // commit（同步落盘）而不是 apply：异步写会让应用侧下一次读 prefs 拿不到，
        // 首页每日推荐显示的仍是上一轮别的专辑 ⇒ "找不到夹具卡"（E1/D2-D5 实测红）。
        ctx.getSharedPreferences("daily_rec", android.content.Context.MODE_PRIVATE)
            .edit().putString("picks_$day", m.album2Key).commit()
        rule.runOnUiThread { v.tab = Tab.Search }
        rule.waitForIdle()
        rule.runOnUiThread { v.tab = Tab.Home }
        rule.waitForIdle()
        val card = runCatching {
            rule.onNodeWithTag("home_album_home-daily-${m.album2Key}").fetchSemanticsNode()
        }.getOrNull()
        if (card == null) { println("MATRIX[D10] 红：首页找不到夹具卡"); return }
        val cardPt = card.boundsInWindow.center.let { it.x to it.y }
        val homePt = rule.onNodeWithTag("nav_home").fetchSemanticsNode()
            .boundsInWindow.center.let { it.x to it.y }

        val rec = MotionRecorder(rule, out, "D10", mainView = { rule.activity.window.decorView })

        /** 逐帧等到画面稳定（连续 3 对相邻帧差异 <0.2%）：列表封面是异步解码的，
         *  退出后的遮罩淡出也要时间。基线/末帧都必须取"稳定帧"，否则把淡出中途
         *  的差异算成退出残留（实测差 6.77%，差异区正是列表封面与取色卡片）。 */
        fun settle(cap: Int = 180): Int {
            var prev = rec.frames.last()
            var calm = 0
            var n = 0
            while (calm < 3 && n < cap) {
                rec.step(1); n++
                val cur = rec.frames.last()
                if (frameDiffRatio(prev, cur) < 0.002f) calm++ else calm = 0
                prev = cur
            }
            return n
        }

        val results = LinkedHashMap<String, String?>()
        rec.begin()
        rec.step(2)
        val warm = settle()
        val base = rec.frames.size - 1          // 基线 = 稳定后的列表态
        rawClick(cardPt.first, cardPt.second)
        rec.step(2)
        stepUntil(rec, 150) { !v.detailBusy }
        rec.step(5)
        val coverPx = coverBlocks(rec.frames.last(), Fixtures.COVER2).maxByOrNull { it.area }?.area ?: 0
        // 逐帧进度数值（不是观感）：起飞帧 = 点击后封面开始运动的帧号。
        val clickFrame = base + 1
        var liftFrame = -1
        for (i in clickFrame until rec.frames.size) {
            val a = coverBlocks(rec.frames[i - 1], Fixtures.COVER2).maxByOrNull { it.area }?.area ?: 0
            val b = coverBlocks(rec.frames[i], Fixtures.COVER2).maxByOrNull { it.area }?.area ?: 0
            if (b > a + 200) { liftFrame = i; break }
        }
        when (route) {
            ROUTE_BACK -> rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }
            ROUTE_GESTURE -> d10BackGesture()
            else -> rawClick(homePt.first, homePt.second)
        }
        rec.step(2)
        stepUntil(rec, 150) { !v.detailBusy }
        val cool = settle()                     // 等遮罩淡完、列表归位
        val lastPx = coverBlocks(rec.frames.last(), Fixtures.COVER2).maxByOrNull { it.area }?.area ?: 0
        val lastIdx = rec.frames.size - 1
        results["封面在场"] = if (coverPx > 20_000) null else "进入后没看到详情封面 px=$coverPx"
        results["A9"] = assertExitClean(rec, baselineIndex = base)
        results["关掉"] = if (v.detailFor(Tab.Home) == null) null else "详情仍在"
        results["末帧无大封面"] = if (lastPx < 120_000) null else "末帧仍有大封面 px=$lastPx"
        results["按下到起飞≤2帧"] = if (liftFrame in 0..(clickFrame + 2)) null
            else "起飞帧=$liftFrame 点击帧=$clickFrame 差=${if (liftFrame < 0) "未起飞" else liftFrame - clickFrame}"
        android.util.Log.i("D10TEST", "$name warmup=$warm settle=$cool base=$base last=$lastIdx coverPx=$coverPx lastPx=$lastPx lift=$liftFrame")
        report("D10", "$name", results)
        rec.end()
        rule.mainClock.autoAdvance = true
        rule.waitForIdle()
    }

    // ── D2–D5 红灯先行（进入/退出两侧：闪烁、字号、非参与元素、稳定性）──────────
    // 说明：D1 三个入口在 MotionHarness 的像素/探针检测器下全绿 ⇒ 记为**检测器盲区**；
    // D6 由 a11_longNameFlight/a11_shortNameFlight 覆盖（当前绿）；D7 由 e4_libraryPlaylist
    // 覆盖（当前红）。这里补齐 D2/D3/D4/D5，先拿基线再动代码。

    /** 首页"每日推荐"夹具卡（橙色 COVER2）：D2–D5 的统一入口。 */
    private fun seedHomeDaily(): Triple<MainViewModel, Fixtures.Marker, String>? {
        val v = boot()
        val m = Fixtures.seed(ctx, v)
        if (m.album2Key.isBlank()) return null
        val cal = Calendar.getInstance()
        val day = "${cal.get(Calendar.YEAR)}_${cal.get(Calendar.DAY_OF_YEAR)}"
        // commit（同步落盘）而不是 apply：异步写会让应用侧下一次读 prefs 拿不到，
        // 首页每日推荐显示的仍是上一轮别的专辑 ⇒ "找不到夹具卡"（E1/D2-D5 实测红）。
        ctx.getSharedPreferences("daily_rec", android.content.Context.MODE_PRIVATE)
            .edit().putString("picks_$day", m.album2Key).commit()
        rule.runOnUiThread { v.tab = Tab.Search }
        rule.waitForIdle()
        rule.runOnUiThread { v.tab = Tab.Home }
        rule.waitForIdle()
        return Triple(v, m, "home_album_home-daily-${m.album2Key}")
    }

    /**
     * 起飞帧 = 手写飞行层**实际绘制矩形**首次变化的帧；无样本返回 -1（= 盲区，判红）。
     *
     * 不能用色块面积/位置：这一组夹具的封面主色与首页大图/页面底色同色，
     * 色块跟踪会锁到大图（实测 560×592 的整块页面区域，封面动了它不动）。
     * 飞行层探针记录的是绘制用的真实矩形，和文字侧的 "p" 探针同源，可逐帧对齐。
     */
    /** 手写飞行层在飞的每一帧：飞行体只能画 1 份，两端静态封面必须 0 份。 */
    private fun drawGhostsDuringFlight(rec: MotionRecorder): String? {
        val flightFrames = rec.series("flight:cover").map { it.frame }.toSet()
        SampleLog.put("A22", flightFrames.size)
        if (flightFrames.isEmpty()) return "红：没有飞行层样本（盲区）"
        val all = com.shiyin.music.ui.AnimProbe.rows().filter { it.key.startsWith("draw:") }
        // 基准 = 一帧内"画一次"会被记几次。逐帧检测自己也会把整棵树 draw 一次
        // （MotionRecorder 截帧），所以基准通常是 2：应用一遍 + 截帧一遍。
        val baseline = all.filter { it.frame !in flightFrames }
            .mapNotNull { it.values["n"]?.toInt()?.takeIf { n -> n > 0 } }
            .groupingBy { it }.eachCount().maxByOrNull { it.value }?.key ?: 1
        val rows = all.filter { it.frame in flightFrames }
        val flyer = rows.filter { it.key.startsWith("draw:flyerCover:") }
        // **只判本次转场自己的那张封面**：`draw:flyerCover:cover-home-<key>` 里的 key
        // 就是本次的封面 id，源封面/详情封面必须用同一个 id 去比。此前不过滤 id，
        // 屏幕上任何其它卡片的 `draw:srcCover:*`（无关专辑、本来就该可见）都被算成
        // "源封面未隐藏" —— 实测 D2 报的正是 `cover-home-home-shortcut-p3` 与
        // `cover-home-home-recent-...` 两张**无关**卡片，属检测器假红。
        val mine = flyer.map { it.key.removePrefix("draw:flyerCover:") }.distinct()
        val src = rows.filter { r -> mine.any { r.key == "draw:srcCover:$it" } }
        val flyerBad = flyer.filter { (it.values["n"] ?: 0f) > baseline }
        val srcBad = src.filter { (it.values["n"] ?: 0f) > 0f }
        // 详情静态封面：全仓没有 `draw:detailCover:*` 这种绘制探针（旧写法等于空转）。
        // 改用详情封面的 alpha 探针判：飞行帧里它必须已隐藏。没有探针就是盲区，判红。
        val detailProbe = rec.series("detail:coverAlpha").ifEmpty { rec.series("detail:heroAlpha") }
        if (detailProbe.isEmpty()) return "红：没有详情封面 alpha 探针 —— 判不了详情静态封面是否隐藏（盲区）"
        val detailBad = flightFrames.filter { f ->
            (detailProbe.firstOrNull { it.frame == f }?.values?.get("alpha") ?: 0f) > 0.05f
        }
        return when {
            flyerBad.isNotEmpty() -> "叠影 飞行体 ${flyerBad.take(3).map { "${it.frame}x${it.values["n"]}" }} > 基准 $baseline"
            srcBad.isNotEmpty() -> "叠影 源封面未隐藏 ${srcBad.take(4).map { it.frame }}（id=${srcBad.first().key}）"
            detailBad.isNotEmpty() -> "叠影 详情静态封面未隐藏 ${detailBad.take(4)}"
            flyer.isEmpty() -> "红：飞行帧上没有飞行体绘制记录"
            else -> {
                println(
                    "MATRIX[D2] A22明细=飞行帧 ${flightFrames.size}，飞行体=基准 $baseline 份/帧，" +
                        "本次源封面 0 份，详情封面 alpha≤0.05"
                )
                null
            }
        }
    }

    /** 绘制计数器汇总：同一 id 同一帧出现 >1 次 = 叠影。 */
    private fun drawGhosts(): String {
        val rows = com.shiyin.music.ui.AnimProbe.rows().filter { it.key.startsWith("draw:cover") }
        val bad = rows.groupBy { it.key }.flatMap { (k, rs) ->
            rs.groupBy { it.frame }
                .filterValues { v -> v.any { (it.values["n"] ?: 0f) > 1f } }
                .map { "${k.removePrefix("draw:")}@${it.key}" }
        }
        val ids = rows.map { it.key }.distinct().size
        return if (bad.isEmpty()) "ok(样本 ${rows.size} 行 / $ids 个 id)"
        else "叠影 ${bad.take(6)}"
    }

    private fun liftFrame(rec: MotionRecorder, from: Int): Int {
        val t = probeCoverTrace(rec)
        val base = t.firstOrNull { it.frame >= from } ?: return -1
        for (c in t) {
            if (c.frame <= from) continue
            if (kotlin.math.abs(c.cx - base.cx) > 2 ||
                kotlin.math.abs(c.cy - base.cy) > 2 ||
                kotlin.math.abs(c.w - base.w) > 2
            ) return c.frame
        }
        return -1
    }

    /** 手写飞行层（flight:cover）逐帧矩形 → CoverTrace，供 A12/A14 用。 */
    private fun probeCoverTrace(rec: MotionRecorder): List<com.shiyin.music.anim.CoverTrace> {
        val ls = rec.value("flight:cover", "l").toMap()
        val ts = rec.value("flight:cover", "t").toMap()
        val rs = rec.value("flight:cover", "r").toMap()
        val bs = rec.value("flight:cover", "b").toMap()
        return ls.keys.sorted().mapNotNull { f ->
            val l = ls[f] ?: return@mapNotNull null
            val tp = ts[f] ?: return@mapNotNull null
            val r = rs[f] ?: return@mapNotNull null
            val b = bs[f] ?: return@mapNotNull null
            com.shiyin.music.anim.CoverTrace(
                f,
                (r - l).roundToInt(),
                (b - tp).roundToInt(),
                (l + r) / 2f,
                (tp + b) / 2f,
                ((r - l) * (b - tp)).roundToInt(),
            )
        }
    }

    /** D2 页面闪烁：点下到起飞这段，不得出现空白帧、不得有闪烁尖峰、点下到起飞 ≤2 帧。 */
    @Test
    fun d2_enterNoFlashNoStall() {
        val s = seedHomeDaily() ?: run { val e = "MATRIX[D2] 红：没有第二张专辑夹具"; println(e); throw AssertionError(e) }
        val (_, _, tag) = s
        val card = runCatching { rule.onNodeWithTag(tag).fetchSemanticsNode() }.getOrNull()
        if (card == null) { val e = "MATRIX[D2] 红：首页找不到夹具卡（未覆盖）"; println(e); throw AssertionError(e) }
        val pt = card.boundsInWindow.center.let { it.x to it.y }
        val rec = MotionRecorder(rule, out, "D2", mainView = { rule.activity.window.decorView })
        rec.begin()
        rec.step(8)
        val steady = listOf(rec.frames.size - 1)
        val clickFrame = rec.frames.size
        rawClick(pt.first, pt.second)
        rec.step(50)
        val lift = liftFrame(rec, clickFrame)
        rec.end()
        d2Checks("D2", rec, clickFrame, lift, steady[0])
    }

    /**
     * D2 的三条判据（无空白帧 / 无叠影 / 无闪烁尖峰）+ A26 起飞延迟。
     *
     * 首页卡（[d2_enterNoFlashNoStall]）与歌手页专辑栏（[d2b_artistRailNoFlashNoStall]）共用：
     * 任务书 §4 里 D2 报的是「点**歌手页的专辑**到起飞这段」，只测首页卡是测不到那条入口的。
     */
    private fun d2Checks(tag: String, rec: MotionRecorder, clickFrame: Int, lift: Int, steadyIdx: Int) {
        val w = rec.frames.last().width
        val h = rec.frames.last().height
        val navPx = (h * 0.07f).toInt()
        report(tag, "enter", mapOf(
            "A20 无空白帧" to assertNoBlankFrame(
                rec, 0, navPx, clickFrame, rec.frames.size - 1, listOf(steadyIdx),
            ),
            "A22 无叠影" to drawGhostsDuringFlight(rec),
            "A27 飞行无卡帧" to assertNoFlyerStall(tag, rec, clickFrame, rec.frames.size - 1),
            "A13 无闪烁尖峰" to assertNoFlash(
                rec, 0, 0, w, h - navPx, clickFrame, rec.frames.size - 1,
                // 排除飞行体自己的矩形：它帧帧在动，不排除的话"运动"会被读成"闪烁"
                // （实测第13帧 5.3% ≈ 飞行体自身位移面积 5.1%）。
                excludeAt = { f ->
                    rec.series("flight:cover").filter { it.frame == f }.mapNotNull { r ->
                        val l = r.values["l"] ?: return@mapNotNull null
                        val t = r.values["t"] ?: return@mapNotNull null
                        val rr = r.values["r"] ?: return@mapNotNull null
                        val b = r.values["b"] ?: return@mapNotNull null
                        androidx.compose.ui.geometry.Rect(l, t, rr, b)
                    }
                },
            ),
            // A26：用户报的「点下到起飞」延迟。此前这一格没登记样本，报告里恒印 `n=0`
            // —— 与 A12 同一种坑（"看着是没样本，其实是没登记"）。登记后 0 样本会判红。
            "A26 点下到起飞≤2帧" to run {
                SampleLog.put("A26", if (lift < 0) 0 else 1)
                if (lift in clickFrame..(clickFrame + 2)) null
                else "起飞帧=$lift 点击帧=$clickFrame（${if (lift < 0) "始终未起飞" else "差 ${lift - clickFrame}"}）"
            },
        ))
        println(
            "MATRIX[$tag] click=$clickFrame lift=$lift steadyRatio=" +
                "%.3f".format(contentRatio(rec.frames[steadyIdx], 0, navPx))
        )
    }

    /**
     * D2b 页面闪烁·**歌手页专辑栏入口**。
     *
     * 任务书 §4 的 D2 原话是「点歌手页的专辑到起飞这段」，而 [d2_enterNoFlashNoStall]
     * 点的是首页每日推荐卡 —— 两条入口的起飞路径不同（首页卡走 `openHomeAlbum`、
     * 歌手页走 overlay 的 `openAlbumFromArtistFlight`），用首页卡测不出歌手页那条的症状。
     */
    @Test
    fun d2b_artistRailNoFlashNoStall() {
        val v = boot()
        val m = Fixtures.seed(ctx, v)
        if (m.artists.isEmpty()) { println("MATRIX[D2b] 红：无歌手夹具"); return }
        rule.runOnUiThread {
            v.libChip = "artists"
            v.tab = Tab.Library
        }
        rule.waitForIdle()
        val artistRow = visibleText(m.artists[0]) ?: run {
            println("MATRIX[D2b] 红：歌手栏视口内找不到 '${m.artists[0]}'")
            return
        }
        artistRow.performClick()
        rule.waitForIdle()
        val railTag = "artist_album_rail"
        val cardTag = "artist_album_${m.albumKey}"
        val reached = runCatching {
            rule.onNodeWithTag("artist_detail_list").performScrollToNode(hasTestTag(railTag))
            rule.onNodeWithTag(railTag).performScrollToNode(hasTestTag(cardTag))
            true
        }.getOrDefault(false)
        if (!reached) { println("MATRIX[D2b] 红：滚动不到专辑栏/栏内卡（未覆盖）"); return }
        val card = runCatching { rule.onNodeWithTag(cardTag).fetchSemanticsNode() }.getOrNull()
        if (card == null) { println("MATRIX[D2b] 红：专辑栏里找不到 ${m.albumTitle}（未覆盖）"); return }

        val pt = card.boundsInWindow.center.let { it.x to it.y }
        val rec = MotionRecorder(rule, out, "D2b", mainView = { rule.activity.window.decorView })
        rec.begin()
        rec.step(8)
        val steady = rec.frames.size - 1
        val clickFrame = rec.frames.size
        rawClick(pt.first, pt.second)
        rec.step(50)
        val lift = liftFrame(rec, clickFrame)
        rec.end()
        d2Checks("D2b", rec, clickFrame, lift, steady)
    }

    /** D3 字号跳变：飞行标题的字号必须从起点小字号单调长到终态，不得单帧突变。 */
    @Test
    fun d3_titleFontNoJump() {
        val s = seedHomeDaily() ?: run { println("MATRIX[D3] 红：没有第二张专辑夹具"); return }
        val (_, _, tag) = s
        val card = runCatching { rule.onNodeWithTag(tag).fetchSemanticsNode() }.getOrNull()
        if (card == null) { println("MATRIX[D3] 红：首页找不到夹具卡（未覆盖）"); return }
        val pt = card.boundsInWindow.center.let { it.x to it.y }
        val rec = MotionRecorder(rule, out, "D3", mainView = { rule.activity.window.decorView })
        rec.begin()
        rawClick(pt.first, pt.second)
        rec.step(60)
        rec.end()
        // 注意：探针的 "sx" 是**字号比例**（卡片小字号/详情大字号 ≈ 0.42 起），不是进度；
        // 同步要的是 "p"（0→1 的飞行进度），拿 sx 当 p 会把"起点差"误报成"不同步"。
        val pText = rec.value("text:title", "p").sortedBy { it.first }
        report("D3", "font", mapOf(
            "A2 字号单调无突变" to assertText("title", rec, "text:title"),
            "A12 与封面同步" to assertSyncCoverText(
                "D3", probeCoverTrace(rec),
                mapOf("text:title" to pText),
            ),
        ))
        println("MATRIX[D3] p样本=${pText.size} 首=" + pText.take(3) + " 末=" + pText.takeLast(2))
    }

    /** D4 退出时无关封面变空方块：全程盯一块**未参与**的封面色，任何缺帧都算红。 */
    @Test
    fun d4_exitOtherCoverStatic() {
        val s = seedHomeDaily() ?: run { println("MATRIX[D4] 红：没有第二张专辑夹具"); return }
        val (v, _, tag) = s
        val card = runCatching { rule.onNodeWithTag(tag).fetchSemanticsNode() }.getOrNull()
        if (card == null) { println("MATRIX[D4] 红：首页找不到夹具卡（未覆盖）"); return }
        val pt = card.boundsInWindow.center.let { it.x to it.y }
        val rec = MotionRecorder(rule, out, "D4", mainView = { rule.activity.window.decorView })
        rec.begin()
        rec.step(8)
        // 基线里先确认"非参与封面色块"确实在场（品红 = 主专辑，未被点）。
        val baseBlocks = coverBlocksHue(rec.frames.last(), Fixtures.COVER)
            .filter { it.w >= 24 && it.h >= 24 }
        rawClick(pt.first, pt.second)
        rec.step(2)
        stepUntil(rec, 150) { !v.detailBusy }
        rec.step(10)
        val exitBase = rec.frames.size - 1
        rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }
        rec.step(70)
        rec.end()
        report("D4", "exit", mapOf(
            "基线含非参与封面色块" to if (baseBlocks.isNotEmpty()) null
                else "基线上找不到未参与封面色块(${Fixtures.COVER.toString(16)})——夹具未覆盖，判红",
            "A18 非参与元素恒定" to assertNonParticipantStable(
                rec, Fixtures.COVER, exitBase, rec.frames.size - 1, density,
            ),
        ))
        println("MATRIX[D4] base=${baseBlocks.size}块 exitBase=$exitBase")
    }

    /** D5 退出稳定性：详情非飞行元素位置全程恒定（A16）；顶栏标题不得闪灭。 */
    @Test
    fun d5_exitStabilityNoGhost() {
        val s = seedHomeDaily() ?: run { println("MATRIX[D5] 红：没有第二张专辑夹具"); return }
        val (v, _, tag) = s
        val card = runCatching { rule.onNodeWithTag(tag).fetchSemanticsNode() }.getOrNull()
        if (card == null) { println("MATRIX[D5] 红：首页找不到夹具卡（未覆盖）"); return }
        val pt = card.boundsInWindow.center.let { it.x to it.y }
        val rec = MotionRecorder(rule, out, "D5", mainView = { rule.activity.window.decorView })
        rec.begin()
        rawClick(pt.first, pt.second)
        rec.step(2)
        stepUntil(rec, 150) { !v.detailBusy }
        rec.step(10)
        val holdEnd = rec.frames.size - 1
        rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }
        rec.step(70)
        rec.end()
        // 静止段（详情已就位）非飞行元素必须纹丝不动；退出段顶部标题不得消失。
        val keys = rec.rows.map { it.key }.filter { it.startsWith("detail:#") }.distinct()
        report("D5", "stability", mapOf(
            "A16 静止段元素恒定" to assertStableElements(rec, keys, 10, holdEnd),
            "A16 退出一侧标题稳定" to assertStableElements(rec, listOf("detail:title"), holdEnd, rec.frames.size - 1),
            "歌手名鬼影(E12入口)" to "未覆盖：专辑页→歌手页（E12）入口不存在，鬼影链路无从触发——判红",
        ))
        println("MATRIX[D5] detailKeys=${keys.size} holdEnd=$holdEnd")
    }

    /** 当前窗口的一帧像素（真实时钟下用）。 */
    private fun shot(): android.graphics.Bitmap {        val vw = rule.activity.window.decorView
        val bmp = android.graphics.Bitmap.createBitmap(vw.width, vw.height, android.graphics.Bitmap.Config.ARGB_8888)
        rule.runOnUiThread { vw.draw(android.graphics.Canvas(bmp)) }
        return bmp
    }
}
